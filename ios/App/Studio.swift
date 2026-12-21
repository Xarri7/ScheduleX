import SwiftUI
import WidgetKit

struct Studio: View {
    @Binding var library: Library
    @State private var slot = 0
    @State private var family = WidgetFamily.systemMedium
    @State private var drafts = [Int: Design]()

    private var stored: Design { library.designs?[slot] ?? Design(palette: library.tint) }
    private var design: Design { drafts[slot] ?? stored }
    private var binding: Binding<Design> { Binding(get: { design }, set: { drafts[slot] = $0 }) }

    var body: some View {
        Form {
            Section {
                Picker("Вариант", selection: $slot) {
                    ForEach(0..<3) { Text("№ \($0+1)").tag($0) }
                }.pickerStyle(.segmented)
                TimelineView(.everyMinute) { time in
                    let profile = design.profile ?? library.profile
                    let live = library.backup.schedule(profile).live(time.date)
                    WidgetFace(design: design, family: family, live: live, profile: profile)
                        .padding(14)
                        .frame(maxWidth: family == .systemSmall ? 158 : 340)
                        .frame(height: family == .systemLarge ? 338 : 158)
                        .background(Panel(design: design))
                        .clipShape(RoundedRectangle(cornerRadius: 22))
                        .frame(maxWidth: .infinity)
                }
                Picker("Размер предпросмотра", selection: $family) {
                    Text("2×2").tag(WidgetFamily.systemSmall)
                    Text("4×2").tag(WidgetFamily.systemMedium)
                    Text("4×4").tag(WidgetFamily.systemLarge)
                }.pickerStyle(.segmented)
            } footer: {
                Text("Сохраните вариант. На экране «Домой» удерживайте виджет, нажмите «Изменить виджет» и выберите тот же номер.")
            }
            Section("Оформление") {
                Picker("Фон", selection: binding.style) {
                    Text("Тёмный").tag(0)
                    Text("Градиент").tag(1)
                    Text("Стекло").tag(2)
                }.pickerStyle(.segmented)
                Picker("Акцент", selection: binding.palette) {
                    ForEach(Array(["Мята","Янтарь","Лёд","Ягоды"].enumerated()), id: \.offset) { i, color in Text(color).tag(i) }
                }
                if design.style == 2 {
                    LabeledContent("Матовость") { Slider(value: binding.frost) }
                    LabeledContent("Блик") { Slider(value: binding.shine) }
                }
                LabeledContent("Текст") { Slider(value: binding.scale, in: 0.85...1.15) }
            }
            Section("Содержимое") {
                Picker("Расписание", selection: binding.profile) {
                    Text("Как в приложении").tag(nil as Profile?)
                    ForEach(library.backup.profiles, id: \.self) { p in Text(p.name).tag(Optional(p)) }
                }
                Picker("Режим", selection: binding.mode) {
                    Text("До звонка").tag(0)
                    Text("Следующая пара").tag(1)
                    Text("План дня").tag(2)
                }
                Toggle("Преподаватель или группа", isOn: binding.detail)
                Toggle("Кабинет", isOn: binding.room)
                if design.mode == 0 { Toggle("Прогресс", isOn: binding.progress) }
                if family != .systemSmall { Toggle("Список занятий", isOn: binding.upcoming) }
            }
        }
        .navigationTitle("Виджеты").navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("Отмена") { drafts[slot] = nil }.disabled(design == stored)
            }
            ToolbarItem(placement: .confirmationAction) {
                Button("Сохранить") {
                    var designs = library.designs ?? [:]
                    designs[slot] = design
                    library.designs = designs
                    drafts[slot] = nil
                }.disabled(design == stored)
            }
        }
    }
}
