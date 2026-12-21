import SwiftUI
import WidgetKit
import AppIntents

enum Slot: String, AppEnum {
    case first, second, third
    static var typeDisplayRepresentation: TypeDisplayRepresentation = "Вариант"
    static var caseDisplayRepresentations: [Slot: DisplayRepresentation] = [
        .first: "№ 1", .second: "№ 2", .third: "№ 3"
    ]
    var index: Int { self == .first ? 0 : self == .second ? 1 : 2 }
}

struct ChooseDesign: WidgetConfigurationIntent {
    static var title: LocalizedStringResource = "Вариант из редактора"
    @Parameter(title: "Вариант", default: .first) var slot: Slot
}

struct Entry: TimelineEntry {
    var date: Date
    var live: Live
    var profile: Profile
    var design: Design
}

struct Provider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> Entry {
        let demo = Library.demo
        return Entry(date: .now, live: demo.schedule.live(.now), profile: demo.profile, design: Design())
    }

    func snapshot(for configuration: ChooseDesign, in context: Context) async -> Entry {
        context.isPreview ? placeholder(in: context) : entries(configuration.slot.index).first!
    }

    private func entries(_ index: Int) -> [Entry] {
        let value = Library.shared == nil ? Library() : ((try? Library.load()) ?? Library())
        let design = value.designs?[index] ?? Design(palette: value.tint)
        let profile = design.profile ?? value.profile
        let schedule = value.backup.schedule(profile)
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
            Entry(date: $0, live: schedule.live($0), profile: profile, design: design)
        }
    }

    func timeline(for configuration: ChooseDesign, in context: Context) async -> Timeline<Entry> {
        Timeline(entries: entries(configuration.slot.index), policy: .atEnd)
    }
}

@main
struct ScheduleWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "ScheduleX", intent: ChooseDesign.self, provider: Provider()) { entry in
            WidgetContent(entry: entry)
                .containerBackground(for: .widget) {
                    Panel(design: entry.design)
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
        WidgetFace(design: entry.design, family: family, live: entry.live, profile: entry.profile)
    }
}
