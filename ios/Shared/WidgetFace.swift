import SwiftUI
import WidgetKit

struct Design: Codable, Equatable {
    var profile: Profile?
    var palette = 0
    var style = 2
    var mode = 0
    var frost = 0.55
    var shine = 0.38
    var scale = 1.0
    var detail = true
    var room = true
    var progress = true
    var upcoming = true
    var accent: Color { [Color.mint, .orange, .cyan, .pink][palette] }
}

struct Panel: View {
    let design: Design
    var body: some View {
        ZStack {
            Color(red: 0.055, green: 0.078, blue: 0.12)
            if design.style > 0 {
                LinearGradient(colors: [design.accent.opacity(design.style == 1 ? 0.43 : 0.2), .clear],
                               startPoint: .topLeading, endPoint: .bottomTrailing)
            }
            if design.style == 2 {
                Rectangle().fill(.white.opacity(design.frost * 0.13))
                LinearGradient(colors: [.white.opacity(design.shine * 0.3), .clear, .clear],
                               startPoint: .topLeading, endPoint: .bottom)
                RoundedRectangle(cornerRadius: 22).stroke(.white.opacity(design.shine * 0.55))
            }
        }
    }
}

struct WidgetFace: View {
    let design: Design
    let family: WidgetFamily
    let live: Live
    let profile: Profile
    private var small: Bool { family == .systemSmall }
    private var large: Bool { family == .systemLarge }
    private var featured: Session? {
        if design.mode == 1 && live.active { return live.future.dropFirst().first }
        if design.mode == 2 { return live.today.first }
        return live.focus
    }
    private var rows: [Session] {
        let items = design.mode == 2 ? live.today : live.future
        return Array(items.dropFirst(design.mode == 1 && live.active ? 2 : 1).prefix(large ? 4 : 2))
    }
    private var main: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(design.mode == 1 ? "Следующая пара" : design.mode == 2 ? "Сегодня" : live.label)
                .font(.caption.bold()).foregroundStyle(design.accent)
            if let pair = featured {
                let row = pair.lesson
                Text(row.title).font(.system(size: 16 * design.scale, weight: .bold)).lineLimit(2)
                let detail = design.detail ? (profile.teaching ? row.group : row.teacher) : ""
                let room = design.room && !row.room.isEmpty ? "каб. " + row.room : ""
                if !detail.isEmpty || !room.isEmpty {
                    Text([room, detail].filter { !$0.isEmpty }.joined(separator: " · ")).font(.caption2).opacity(0.85)
                }
                if design.mode == 0, let bell = live.bell {
                    Text(bell.label).font(.caption2)
                    Text(timerInterval: live.now...bell.time, countsDown: true)
                        .font(.system(size: 21 * design.scale, weight: .bold)).monospacedDigit()
                    if design.progress && pair.start <= live.now {
                        ProgressView(value: pair.progress(live.now)).tint(design.accent)
                    }
                } else {
                    Text(pair.start, format: .dateTime.weekday().hour().minute()).font(.headline)
                    Text("до \(clock(pair.slots.last!.end))").font(.caption)
                }
            } else { Text("Нет занятий").font(.headline) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
    private var list: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(profile.name).font(.caption.bold()).foregroundStyle(design.accent)
            ForEach(Array(rows.enumerated()), id: \.offset) { _, item in
                VStack(alignment: .leading, spacing: 1) {
                    Text(item.lesson.title).font(.caption.bold())
                    HStack {
                        Text(item.start, format: .dateTime.weekday().hour().minute())
                        if design.room { Text(item.lesson.room) }
                    }.font(.caption2).opacity(0.8)
                }
            }
        }.frame(maxWidth: .infinity, alignment: .leading)
    }
    var body: some View {
        let stack = large ? AnyLayout(VStackLayout(alignment: .leading)) : AnyLayout(HStackLayout())
        stack {
            main
            if !small && design.upcoming && !rows.isEmpty {
                list.padding(9).background(.white.opacity(0.07), in: RoundedRectangle(cornerRadius: 14))
            }
        }.foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.75)
    }
}
