import SwiftUI
import WidgetKit

struct Entry: TimelineEntry {
    var date: Date
    var live: Live
    var profile: Profile
    var accent: Color
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry {
        let demo = Library.demo
        return Entry(date: .now, live: demo.schedule.live(.now), profile: demo.profile, accent: demo.accent)
    }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        completion(context.isPreview ? placeholder(in: context) : entries().first!)
    }

    private func entries() -> [Entry] {
        let value = Library.shared == nil ? Library() : ((try? Library.load()) ?? Library())
        let schedule = value.schedule
        let now = Date()
        let midnight = calendar.startOfDay(for: now.addingDays(1))
        var dates: Set<Date> = [now, midnight]
        for session in schedule.sessions(now) {
            for row in session.slots {
                for minute in [row.start, (row.start + row.end) / 2, row.end] where now.at(minute) > now {
                    dates.insert(now.at(minute))
                }
            }
        }
        return dates.sorted().prefix(60).map {
            Entry(date: $0, live: schedule.live($0), profile: value.profile, accent: value.accent)
        }
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        completion(Timeline(entries: entries(), policy: .atEnd))
    }
}

@main
struct ScheduleWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "ScheduleX", provider: Provider()) { entry in
            WidgetContent(entry: entry)
                .containerBackground(for: .widget) {
                    LinearGradient(colors: [entry.accent.opacity(0.24), .clear],
                                   startPoint: .topLeading, endPoint: .bottomTrailing)
                }
        }
        .configurationDisplayName("ScheduleX")
        .description("Занятия и время до звонка")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

struct WidgetContent: View {
    @Environment(\.widgetFamily) private var family
    let entry: Entry
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if family == .systemSmall {
                Text(entry.live.label).font(.caption.bold()).foregroundStyle(entry.accent)
                Text(entry.live.focus?.lesson.title ?? entry.profile.name).font(.headline).lineLimit(2)
                if let bell = entry.live.bell {
                    Text(bell.label).font(.caption)
                    Text(timerInterval: entry.date...bell.time, countsDown: true).font(.title3.bold()).monospacedDigit()
                }
            } else {
                BellView(live: entry.live, profile: entry.profile, accent: entry.accent)
            }
            if family == .systemLarge {
                Divider()
                ForEach(Array(entry.live.future.dropFirst().prefix(3).enumerated()), id: \.offset) { _, item in
                    HStack {
                        Text(item.start, format: .dateTime.weekday().hour().minute()).foregroundStyle(entry.accent)
                        Text(item.lesson.title).lineLimit(1)
                        Spacer()
                        Text(item.lesson.room)
                    }.font(.subheadline)
                }
            }
        }.frame(maxWidth: .infinity, alignment: .leading)
    }
}
