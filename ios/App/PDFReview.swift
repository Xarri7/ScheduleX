import SwiftUI

struct PDFReview: View {
    @Environment(\.dismiss) private var dismiss
    @State var document: CollegeDraft
    @Binding var library: Library
    let saved: (Date) -> Void
    @State private var group = ""
    @State private var all = false
    @State private var confirm = false
    @State private var error: String?
    @State private var acknowledged = false

    private var selection: Set<String> {
        all ? Set(document.lessons.map(\.group)) : [group]
    }

    var body: some View {
        NavigationStack {
            List {
                Section("Неделя с \(document.week)") {
                    Picker("Группа для просмотра", selection: $group) {
                        ForEach(document.groups, id: \.self) { Text($0).tag($0) }
                    }
                    Toggle("Сохранить все группы", isOn: $all)
                    Text("Уроков к импорту · \(document.lessons.filter { selection.contains($0.group) }.count)")
                }
                if !document.warnings.isEmpty {
                    Section("Требуют проверки") {
                        DisclosureGroup("Замечания · \(document.warnings.count)") {
                            ForEach(Array(document.warnings.enumerated()), id: \.offset) { item in Text(item.element).font(.footnote) }
                        }
                        Toggle("Даты и интервалы проверены", isOn: $acknowledged)
                    }
                }
                ForEach(1...7, id: \.self) { day in
                    let indices = document.lessons.indices.filter {
                        document.lessons[$0].group == group && document.lessons[$0].day == day
                    }
                    if !indices.isEmpty {
                        Section(["Пн","Вт","Ср","Чт","Пт","Сб","Вс"][day-1]) {
                            ForEach(indices, id: \.self) { i in
                                let row = document.lessons[i]
                                NavigationLink {
                                    PDFCorrection(row: $document.lessons[i])
                                } label: {
                                    VStack(alignment: .leading) {
                                        Text("\(clock(row.start)) – \(clock(row.end))").monospacedDigit().foregroundStyle(row.valid ? Color.secondary : .red)
                                        Text(row.title).font(.headline)
                                        Text("\(row.teacher) · \(row.room)").font(.caption)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("Проверка PDF")
            .onAppear {
                if group.isEmpty {
                    group = document.groups.contains(library.profile.name) ? library.profile.name : document.groups.first ?? ""
                    all = library.profile.teaching
                }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Отмена") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Сохранить") { confirm = true }.disabled(!document.warnings.isEmpty && !acknowledged)
                }
            }
            .confirmationDialog("Заменить неделю с \(document.week) для \(all ? "всех групп с занятиями" : group)?",
                                isPresented: $confirm, titleVisibility: .visible) {
                Button("Применить", role: .destructive) {
                    do {
                        let next = try document.merging(library.backup, selected: selection)
                        let fmt = DateFormatter()
                        fmt.locale = Locale(identifier: "en_US_POSIX")
                        fmt.dateFormat = "yyyy-MM-dd"
                        guard let date = fmt.date(from: document.week) else { throw PDFIssue("Ошибка даты.") }
                        library.backup = next
                        if !all || !library.profile.teaching {
                            library.profile = Profile(name: selection.contains(group) ? group : selection.sorted()[0])
                        }
                        saved(date)
                        dismiss()
                    } catch { self.error = error.localizedDescription }
                }
            }
            .alert("Проверка", isPresented: Binding(get: { error != nil }, set: { _ in error = nil })) {
                Button("Закрыть") {}
            } message: { Text(error ?? "") }
        }
    }
}

private struct PDFCorrection: View {
    @Binding var row: Lesson
    func time(_ path: WritableKeyPath<Lesson,Int>) -> Binding<Date> {
        Binding(get: { Date().at(row[keyPath: path]) }, set: {
            row[keyPath: path] = calendar.component(.hour, from: $0)*60 + calendar.component(.minute, from: $0)
        })
    }
    var body: some View {
        Form {
            TextField("Предмет", text: $row.title)
            TextField("Преподаватель", text: $row.teacher)
            TextField("Кабинет", text: $row.room)
            DatePicker("Начало", selection: time(\.start), displayedComponents: .hourAndMinute)
            DatePicker("Конец", selection: time(\.end), displayedComponents: .hourAndMinute)
            if !row.valid { Text("Проверьте название и время.").foregroundStyle(.red) }
        }.navigationTitle("Урок · \(row.group)")
    }
}
