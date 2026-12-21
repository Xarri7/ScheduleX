import Foundation

struct Glyph {
    let x, y, width: Double
    let value: String
}

struct Grid {
    var glyphs: [Glyph] = []
    var columns: [Double] = []
    var lines: [(left: Double, right: Double, y: Double)] = []
}

struct PDFIssue: LocalizedError {
    let errorDescription: String?
    init(_ text: String) { errorDescription = text }
}

struct CollegeDraft: Identifiable {
    let id = UUID()
    var lessons = [Lesson]()
    var groups = [String]()
    var warnings = [String]()
    var week = ""

    func merging(_ backup: Backup, selected: Set<String>) throws -> Backup {
        let incoming = lessons.filter { selected.contains($0.group) }
        guard !incoming.isEmpty, incoming.allSatisfy(\.valid), Set(incoming.map(\.group)) == selected
        else { throw PDFIssue("У выбранной группы нет корректных занятий.") }
        let old = backup.lessons.filter { selected.contains($0.group) && $0.week == week }
        guard Set(old) != Set(incoming) else { throw PDFIssue("Это расписание уже сохранено.") }
        var result = backup
        result.lessons.removeAll { selected.contains($0.group) && $0.week == week }
        result.lessons += incoming
        guard result.lessons.count <= 5000 else { throw PDFIssue("Максимум 5000 занятий.") }
        return result
    }
}

enum CollegeTable {
    static func group(_ value: String) -> String? {
        let s = value.precomposedStringWithCanonicalMapping.uppercased().filter { !$0.isWhitespace }
        guard s.range(of: #"^\p{L}{1,8}[0-9]{2}(?:\p{L}|/[0-9]{1,2})?$"#, options: .regularExpression) != nil,
              let index = s.firstIndex(where: \.isNumber) else { return nil }
        return String(s[..<index]) + " " + s[index...]
    }

    static func cluster(_ values: [Double]) -> [Double] {
        values.sorted().reduce(into: [Double]()) { out, v in
            if out.isEmpty || v - out.last! > 0.7 { out.append(v) }
        }
    }

    private static func text(_ glyphs: [Glyph]) -> String {
        var lines = [[Glyph]]()
        for g in glyphs.sorted(by: { $0.y < $1.y }) {
            if lines.isEmpty || g.y - lines.last![0].y > 0.7 { lines.append([]) }
            lines[lines.count - 1].append(g)
        }
        return lines.map { line in
            var result = ""
            var end = Double.infinity
            for g in line.sorted(by: { $0.x < $1.x }) {
                if g.x - end > 0.8 { result += " " }
                result += g.value
                end = g.x + g.width
            }
            return result
        }.joined(separator: " ").split(whereSeparator: \.isWhitespace).joined(separator: " ")
    }

    private static func matches(_ pattern: String, _ s: String) -> [[String]] {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else { return [] }
        let line = s as NSString
        return regex.matches(in: s, range: NSRange(location: 0, length: line.length)).map { match in
            (0..<match.numberOfRanges).map { line.substring(with: match.range(at: $0)) }
        }
    }

    static func parse(_ pages: [Grid]) throws -> CollegeDraft {
        var draft = CollegeDraft()
        var monday: Date?
        var day = 0
        let datePattern = #"(\d{2})\.(\d{2})\.(\d{4})"#
        let interval = #"([0-9]{1,2})[.:]([0-9]{2})\s*[-–—]\s*([0-9]{1,2})[.:]([0-9]{2})"#
        for page in pages {
            let xs = cluster(page.columns)
            guard (3...150).contains(xs.count), page.lines.count < 40000 else { throw PDFIssue("Не найдена сетка расписания.") }
            var cells = [(col: Int, top: Double, bottom: Double, value: String)]()
            for i in 0..<(xs.count - 1) {
                let mid = (xs[i] + xs[i+1]) / 2
                let ys = cluster(page.lines.filter { $0.left <= mid && mid <= $0.right }.map(\.y))
                let column = page.glyphs.filter { $0.x + $0.width / 2 > xs[i] && $0.x + $0.width / 2 < xs[i+1] }
                guard ys.count < 1500 else { throw PDFIssue("Слишком много строк.") }
                for (a,b) in zip(ys, ys.dropFirst()) {
                    let value = text(column.filter { $0.y > a + 0.12 && $0.y <= b })
                    if !value.isEmpty { cells.append((i,a,b,value)) }
                }
            }
            let headers = cells.filter { group($0.value) != nil }
            #if SWIFT_PACKAGE
            print("CELLS", cells.prefix(6), headers.count)
            print("GRID columns", xs)
            print("GRID headers", cells.filter { $0.top < 60 }.map(\.value))
            #endif
            let blocks = cluster(headers.map(\.top))
            guard let first = blocks.first else { throw PDFIssue("Не найдены заголовки групп.") }
            let topText = text(page.glyphs.filter { $0.y < first + 10 })
            if let d = matches(datePattern, topText).first {
                let fields = DateComponents(year: Int(d[3]), month: Int(d[2]), day: Int(d[1]))
                if let date = calendar.date(from: fields), date.key == "\(d[3])-\(d[2])-\(d[1])" {
                    if let monday, monday != date.monday { throw PDFIssue("В файле несколько недель. Импортируйте отдельно.") }
                    monday = date.monday
                }
            }
            guard let monday else { throw PDFIssue("В заголовке нет даты недели.") }
            draft.week = monday.key
            for (idx, top) in blocks.enumerated() {
                day += 1
                guard day <= 7 else { throw PDFIssue("Больше семи блоков дней.") }
                let bottom = idx + 1 < blocks.count ? blocks[idx+1] : Double.infinity
                let cols = headers.filter { abs($0.top - top) <= 0.7 }
                let left = xs[cols.map(\.col).min()!]
                let margin = page.glyphs.filter { $0.x < left && $0.y > top && $0.y < bottom }
                let date = monday.addingDays(day - 1)
                for d in matches(datePattern, text(margin)) {
                    let printed = "\(d[3])-\(d[2])-\(d[1])"
                    if printed != date.key { draft.warnings.append("В таблице \(printed). По заголовку — \(date.key). Проверьте дату.") }
                }
                var times = [(y: Double, start: Int, end: Int)]()
                for y in cluster(margin.map(\.y)) {
                    let line = text(margin.filter { abs($0.y - y) <= 0.7 })
                    guard let parts = matches(interval,line).first else { continue }
                    let values = parts.dropFirst().compactMap { Int($0) }
                    let start = values[0]*60 + values[1], end = values[2]*60 + values[3]
                    if start < end && end < 1440 && values[1] < 60 && values[3] < 60 { times.append((y,start,end)) }
                }
                guard !times.isEmpty else { throw PDFIssue("Не найдено время занятий за \(date.key).") }
                for header in cols {
                    guard let name = group(header.value) else { continue }
                    if !draft.groups.contains(name) { draft.groups.append(name) }
                    for cell in cells where cell.col == header.col && cell.top >= header.bottom - 0.7 && cell.top < bottom - 0.7 {
                        let raw = cell.value
                        let slots = times.filter { $0.y > cell.top && $0.y <= cell.bottom }
                        if slots.isEmpty {
                            draft.warnings.append("\(name) · \(date.key) · без времени — \(raw)")
                            continue
                        }
                        if let count = matches(#"(\d+)\s*час"#, raw).first, (Int(count[1]) ?? 0) > slots.count {
                            draft.warnings.append("\(name) · \(date.key) · \(raw) — интервалов в таблице \(slots.count)")
                        }
                        let people = #"\(([^)]+)\)"#, rooms = #"(\d+\p{L}?)\s*каб\.?"#
                        let teacher = matches(people, raw).map { $0[1] }.joined(separator: "; ")
                        let room = matches(rooms, raw).map { $0[1] }.joined(separator: ", ")
                        let title = raw.replacingOccurrences(of: people + "|" + rooms, with: "", options: [.regularExpression, .caseInsensitive])
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                        for slot in slots {
                            draft.lessons.append(Lesson(title: String((title.isEmpty ? raw : title).prefix(120)),
                                teacher: String(teacher.prefix(120)), room: String(room.prefix(60)), group: name,
                                week: monday.key, day: day, start: slot.start, end: slot.end))
                        }
                    }
                }
            }
        }
        var seen = Set<Lesson>()
        draft.lessons = draft.lessons.filter { seen.insert($0).inserted }
        guard !draft.lessons.isEmpty else { throw PDFIssue("Занятия с временем не найдены.") }
        return draft
    }
}
