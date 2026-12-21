import Foundation
import SwiftUI

struct Library: Codable, Equatable {
    var backup = Backup()
    var profile = Profile(name: "Д 25К")
    var plans: [Profile: Semester] = [:]
    var tint = 0
    var designs: [Int: Design]?
    var accent: Color { [Color.mint, .orange, .indigo, .pink][tint] }
    var schedule: Schedule { backup.schedule(profile) }
    static var shared: URL? {
        guard let group = Bundle.main.object(forInfoDictionaryKey: "ScheduleGroup") as? String else { return nil }
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)
    }
    static var file: URL {
        (shared ?? URL.documentsDirectory).appendingPathComponent("ScheduleX.store")
    }
    static func load() throws -> Library {
        if !FileManager.default.fileExists(atPath: file.path) { return demo }
        return try JSONDecoder().decode(Self.self, from: Data(contentsOf: file))
    }
    func save() throws {
        try JSONEncoder().encode(self).write(to: Self.file, options: .atomic)
    }
    static var demo: Library {
        var value = Library()
        for day in 1...5 {
            for (start, name, teacher, room) in [(540,"Программирование","А. Ким","26"),
                (590,"Программирование","А. Ким","26"), (650,"Математика","И. Волкова","304"),
                (760,"Қазақ тілі","Д. Омарова","12")] {
                value.backup.lessons.append(Lesson(title: name, teacher: teacher, room: room,
                    group: value.profile.name, day: day, start: start, end: start + 45))
            }
        }
        return value
    }
}

struct BellView: View {
    let live: Live
    let profile: Profile
    let accent: Color

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(live.label.uppercased()).foregroundStyle(accent)
                Spacer()
                Text(profile.name).foregroundStyle(.secondary)
            }.font(.caption.bold()).lineLimit(1)
            if let session = live.focus, let bell = live.bell {
                let item = session.lesson
                Text(item.title).font(.headline).lineLimit(2)
                Text([profile.teaching ? item.group : item.teacher, item.room.isEmpty ? "" : "каб. " + item.room]
                    .filter { !$0.isEmpty }.joined(separator: " · "))
                    .font(.caption).lineLimit(1)
                HStack {
                    Text(bell.label).font(.caption)
                    Text(timerInterval: live.now...bell.time, countsDown: true)
                        .font(.title3.bold()).monospacedDigit().multilineTextAlignment(.trailing)
                }
                if session.start <= live.now {
                    ProgressView(value: session.progress(live.now)).tint(accent)
                } else {
                    Text(session.start, format: .dateTime.weekday().day().month().hour().minute()).font(.caption)
                }
            } else {
                Text("Нет ближайших пар").font(.headline)
            }
        }
    }
}
