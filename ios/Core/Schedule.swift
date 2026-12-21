import Foundation

var calendar: Calendar {
    var result = Calendar(identifier: .iso8601)
    result.timeZone = .current
    return result
}

extension Date {
    var monday: Date { calendar.dateInterval(of: .weekOfYear, for: self)!.start }
    var weekday: Int { (calendar.component(.weekday, from: self) + 5) % 7 + 1 }
    func addingDays(_ n: Int) -> Date { calendar.date(byAdding: .day, value: n, to: self)! }
    func at(_ minute: Int) -> Date {
        calendar.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: self)!
    }
    var key: String {
        let c = calendar.dateComponents([.year, .month, .day], from: self)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }
}

func clock(_ minutes: Int) -> String { String(format: "%02d:%02d", minutes / 60, minutes % 60) }

struct Lesson: Codable, Hashable {
    var title = ""
    var teacher = ""
    var room = ""
    var group = "Моя группа"
    var week = ""
    var day = 1
    var start = 540
    var end = 585
    var parity = 0

    var valid: Bool {
        guard !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, title.utf16.count <= 120,
              teacher.utf16.count <= 120, room.utf16.count <= 60, !group.isEmpty,
              (1...7).contains(day), (0...2).contains(parity), start >= 0, end > start, end < 1440
        else { return false }
        if week.isEmpty { return true }
        let parts = week.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3, (1900...2200).contains(parts[0]), (1...12).contains(parts[1]), (1...31).contains(parts[2]),
              let date = calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2])) else { return false }
        return date.monday.key == week
    }

    func pairs(with other: Lesson) -> Bool {
        end - start == 45 && other.end - other.start == 45 && other.start - end == 5 &&
        title == other.title && group == other.group && teacher == other.teacher && room == other.room &&
        day == other.day && week == other.week && parity == other.parity
    }
}

struct Profile: Codable, Hashable {
    var name: String
    var teaching = false
    static func normalized(_ text: String) -> String {
        text.lowercased().filter { !$0.isWhitespace && $0 != "." }
    }
    func accepts(_ lesson: Lesson) -> Bool {
        teaching ? Self.normalized(lesson.teacher) == Self.normalized(name) : lesson.group == name
    }
}

struct Session: Identifiable {
    let date: Date
    var slots: [Lesson]
    var id: [Lesson] { slots }
    var lesson: Lesson { slots[0] }
    var start: Date { date.at(lesson.start) }
    var end: Date { date.at(slots.last!.end) }
    func progress(_ now: Date) -> Double {
        let elapsed = slots.reduce(0.0) { total, row in
            total + max(0, min(now, date.at(row.end)).timeIntervalSince(date.at(row.start)))
        }
        return elapsed / Double(slots.reduce(0) { $0 + ($1.end - $1.start) * 60 })
    }
}

struct Live {
    let today: [Session]
    let future: [Session]
    let now: Date
    var focus: Session? { future.first }
    var remaining: Int { today.filter { $0.end > now }.count }
    var active: Bool { focus?.slots.contains { now >= focus!.date.at($0.start) && now < focus!.date.at($0.end) } == true }
    var label: String {
        if active { return "Сейчас идёт" }
        if today.isEmpty { return focus == nil ? "Нет занятий" : "Выходной" }
        if remaining == 0 { return "Занятия окончены" }
        return now >= today[0].start ? "Перемена" : "Следующая пара"
    }
    var bell: (label: String, time: Date)? {
        guard let pair = focus else { return nil }
        if now < pair.start { return ("До пары", pair.start) }
        if now < pair.date.at(pair.lesson.end) && pair.slots.count == 2 {
            return ("До перемены", pair.date.at(pair.lesson.end))
        }
        if !active { return ("До продолжения", pair.date.at(pair.slots.last!.start)) }
        return (remaining == 1 ? "До конца дня" : "До конца пары", pair.end)
    }
}

struct Backup: Codable, Equatable {
    var version = 1
    var flipped = false
    var lessons: [Lesson] = []

    static func read(_ data: Data) throws -> Self {
        guard data.count <= 8_388_608, var root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              var rows = root["lessons"] as? [[String: Any]], rows.count <= 5000 else { throw CocoaError(.fileReadCorruptFile) }
        for i in rows.indices {
            if rows[i]["week"] == nil { rows[i]["week"] = "" }
            if rows[i]["group"] == nil { rows[i]["group"] = "Моя группа" }
        }
        root["lessons"] = rows
        if root["flipped"] == nil { root["flipped"] = false }
        let value = try JSONDecoder().decode(Self.self, from: JSONSerialization.data(withJSONObject: root))
        guard value.version == 1, value.lessons.allSatisfy(\.valid) else { throw CocoaError(.fileReadCorruptFile) }
        return value
    }

    var profiles: [Profile] {
        var seen = Set<String>()
        let teachers = lessons.map(\.teacher).sorted().filter {
            !Profile.normalized($0).isEmpty && seen.insert(Profile.normalized($0)).inserted
        }
        return Set(lessons.map(\.group)).sorted().map { Profile(name: $0) }
            + teachers.map { Profile(name: $0, teaching: true) }
    }

    func schedule(_ profile: Profile) -> Schedule {
        Schedule(rows: lessons.filter(profile.accepts), flipped: flipped, teaching: profile.teaching)
    }
}

struct Schedule {
    let rows: [Lesson]
    let flipped: Bool
    let teaching: Bool

    func sessions(_ date: Date) -> [Session] {
        let monday = date.monday.key
        let parity = (calendar.component(.weekOfYear, from: date) % 2 == 1) != flipped ? 1 : 2
        let day = date.weekday
        let overrides = Set(rows.filter { $0.week == monday }.map(\.group))
        let selected = rows.filter {
            $0.day == day && ($0.parity == 0 || $0.parity == parity) &&
            $0.week == (overrides.contains($0.group) ? monday : "")
        }
        var merged = Set(selected)
        if teaching {
            let grouped = Dictionary(grouping: selected) { row -> Lesson in
                var key = row
                key.group = ""
                key.teacher = Profile.normalized(key.teacher)
                return key
            }
            merged = Set(grouped.values.map { values in
                var row = values[0]
                row.group = Set(values.map(\.group)).sorted().joined(separator: ", ")
                return row
            })
        }
        let sorted = merged.sorted { ($0.start, $0.group, $0.title, $0.room, $0.teacher) <
            ($1.start, $1.group, $1.title, $1.room, $1.teacher) }
        var result = [Session]()
        for row in sorted {
            if let last = result.last, last.slots.count == 1, last.lesson.pairs(with: row) {
                result[result.count - 1].slots.append(row)
            } else {
                result.append(Session(date: date, slots: [row]))
            }
        }
        return result
    }

    func live(_ now: Date) -> Live {
        let today = sessions(now)
        var future = today.filter { $0.end > now }
        for offset in 1...14 {
            if future.count >= 5 { break }
            future += sessions(now.addingDays(offset))
        }
        return Live(today: today, future: future, now: now)
    }
}

struct Semester: Codable, Equatable {
    var from: Date
    var until: Date
    var total: Int
    var initial: Int
    var subject = ""
    var group = ""

    func hours(in schedule: Schedule, now: Date) -> Int {
        var date = calendar.startOfDay(for: from)
        var count = initial
        while date <= min(until, now) {
            for slot in schedule.sessions(date).flatMap(\.slots) where date.at(slot.end) <= now {
                if !subject.isEmpty && subject != slot.title { continue }
                if !group.isEmpty && !slot.group.components(separatedBy: ", ").contains(group) { continue }
                count += max(1, (slot.end - slot.start + 22) / 45)
            }
            date = date.addingDays(1)
        }
        return count
    }
}
