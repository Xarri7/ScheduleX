import SwiftUI

struct LessonEditor: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var library: Library
    let original: Session?
    let date: Date
    @State private var draft: Lesson
    @State private var second: Bool
    @State private var deleting = false

    init(library: Binding<Library>, original: Session?, date: Date) {
        _library = library
        self.original = original
        self.date = date
        let p = library.wrappedValue.profile
        let week = date.monday.key
        let dated = library.wrappedValue.schedule.rows.contains { $0.week == week }
        let item = original?.lesson ?? Lesson(teacher: p.teaching ? p.name : "",
            group: p.teaching ? "" : p.name, week: dated ? week : "", day: date.weekday)
        _draft = State(initialValue: item)
        _second = State(initialValue: original?.slots.count == 2)
    }

    private var sources: [Lesson] {
        guard let original else { return [] }
        if !library.profile.teaching { return original.slots }
        return library.backup.lessons.filter { row in
            library.profile.accepts(row) && original.slots.contains {
                $0.start == row.start && $0.end == row.end && $0.title == row.title && $0.room == row.room &&
                $0.week == row.week && $0.day == row.day && $0.parity == row.parity
            }
        }
    }
    private var proposed: [Lesson] {
        var first = draft
        first.title = first.title.trimmingCharacters(in: .whitespacesAndNewlines)
        first.group = first.group.trimmingCharacters(in: .whitespacesAndNewlines)
        if second { first.end = first.start + 45 }
        var values = [first]
        if second {
            var next = first
            next.start += 50
            next.end += 50
            values.append(next)
        }
        return values
    }
    private var others: [Lesson] { library.backup.lessons.filter { !sources.contains($0) } }
    private var conflict: Bool {
        let rows = others
        return proposed.contains { item in
            rows.contains {
                ($0.group == item.group || (!item.teacher.isEmpty && Profile.normalized($0.teacher) == Profile.normalized(item.teacher))) &&
                $0.week == item.week && $0.day == item.day &&
                ($0.parity == item.parity || $0.parity == 0 || item.parity == 0) &&
                item.start < $0.end && item.end > $0.start
            }
        }
    }
    private func time(_ key: WritableKeyPath<Lesson, Int>) -> Binding<Date> {
        Binding(get: { date.at(draft[keyPath: key]) }, set: {
            draft[keyPath: key] = calendar.component(.hour, from: $0) * 60 + calendar.component(.minute, from: $0)
        })
    }
    var body: some View {
        NavigationStack {
            Form {
                if Set(sources.map(\.group)).count > 1 {
                    Text("Общее занятие нескольких групп. Для правки откройте профиль нужной группы.")
                } else {
                    Section("Занятие") {
                        TextField("Предмет", text: $draft.title)
                        TextField("Группа", text: $draft.group)
                        TextField("Преподаватель", text: $draft.teacher)
                        TextField("Кабинет", text: $draft.room)
                    }
                    Section {
                        DatePicker("Начало", selection: time(\.start), displayedComponents: .hourAndMinute)
                        Toggle("Два урока по 45 минут", isOn: $second)
                        if second {
                            Text("Перемена 5 мин · конец в \(clock(draft.start + 95))")
                        } else {
                            DatePicker("Конец", selection: time(\.end), displayedComponents: .hourAndMinute)
                        }
                        Picker("Повторять", selection: Binding(get: { draft.week.isEmpty ? draft.parity : 3 }, set: {
                            draft.week = $0 == 3 ? date.monday.key : ""
                            draft.parity = $0 == 3 ? 0 : $0
                        })) {
                            Text("Только эта неделя").tag(3)
                            Text("Каждую неделю").tag(0)
                            Text("По нечётным").tag(1)
                            Text("По чётным").tag(2)
                        }
                    } footer: { Text("Записи на конкретную неделю заменяют регулярное расписание группы на всю эту неделю.") }
                    if conflict { Text("В это время уже есть занятие.").foregroundStyle(.red) }
                    Button("Сохранить") {
                        library.backup.lessons = others + proposed
                        let row = proposed[0]
                        library.profile = library.profile.teaching && !row.teacher.isEmpty
                            ? Profile(name: row.teacher, teaching: true) : Profile(name: row.group)
                        dismiss()
                    }.disabled(!proposed.allSatisfy(\.valid) || conflict || others.count + proposed.count > 5000)
                    if original != nil {
                        Button("Удалить занятие", role: .destructive) { deleting = true }
                    }
                }
            }
            .navigationTitle(original == nil ? "Новое занятие" : "Изменить")
            .toolbar { Button("Закрыть") { dismiss() } }
            .confirmationDialog("Удалить занятие со всеми повторами?", isPresented: $deleting, titleVisibility: .visible) {
                Button("Удалить", role: .destructive) { library.backup.lessons = others; dismiss() }
            }
        }
    }
}

struct PlanView: View {
    @Binding var library: Library
    @State private var plan = Semester(from: Date().monday, until: Date().monday.addingDays(119), total: 120, initial: 0)
    @State private var hours = 0
    var body: some View {
        Form {
            Section(library.profile.name) {
                Text("\(hours) / \(plan.total) ч").font(.largeTitle.bold()).monospacedDigit()
                ProgressView(value: Double(min(hours, plan.total)), total: Double(plan.total))
                Text(hours > plan.total ? "Сверх плана · \(hours - plan.total) ч" : "Осталось · \(plan.total - hours) ч")
            }
            Section("План по расписанию") {
                DatePicker("С", selection: $plan.from, displayedComponents: .date)
                DatePicker("По", selection: $plan.until, in: plan.from...plan.from.addingDays(366), displayedComponents: .date)
                Picker("Предмет", selection: $plan.subject) {
                    Text("Все").tag("")
                    ForEach(Set(library.schedule.rows.map(\.title)).union([plan.subject]).filter { !$0.isEmpty }.sorted(), id: \.self) { Text($0).tag($0) }
                }
                if library.profile.teaching {
                    Picker("Группа", selection: $plan.group) {
                        Text("Все").tag("")
                        ForEach(Set(library.schedule.rows.map(\.group)).union([plan.group]).filter { !$0.isEmpty }.sorted(), id: \.self) { Text($0).tag($0) }
                    }
                }
                Stepper("Всего · \(plan.total) ч", value: $plan.total, in: 1...3000)
                Stepper("Уже было · \(plan.initial) ч", value: $plan.initial, in: 0...3000)
            }
            Button(library.plans[library.profile] == plan ? "План сохранён" : "Сохранить план") {
                library.plans[library.profile] = plan
            }.disabled(library.plans[library.profile] == plan)
        }
        .navigationTitle("Семестр")
        .onAppear { if let saved = library.plans[library.profile] { plan = saved } }
        .onChange(of: plan.from) { _, date in plan.until = max(date, min(plan.until, date.addingDays(366))) }
        .task(id: PlanCalculation(plan: plan, backup: library.backup)) {
            let snapshot = plan
            let schedule = library.schedule
            let result = await Task.detached { snapshot.hours(in: schedule, now: Date()) }.value
            if !Task.isCancelled { hours = result }
        }
    }
}

private struct PlanCalculation: Equatable {
    let plan: Semester
    let backup: Backup
}
