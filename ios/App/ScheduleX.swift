import SwiftUI
import WidgetKit
import UniformTypeIdentifiers

@main
struct ScheduleXApp: App {
    var body: some Scene { WindowGroup { Dashboard() } }
}

struct JSONFile: FileDocument {
    static let readableContentTypes = [UTType.json]
    let data: Data
    init(_ backup: Backup) throws { data = try JSONEncoder().encode(backup) }
    init(configuration: ReadConfiguration) throws {
        guard let bytes = configuration.file.regularFileContents else { throw CocoaError(.fileReadCorruptFile) }
        data = bytes
    }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

struct Dashboard: View {
    @State private var library = Library()
    @State private var loaded = false
    @State private var date = Date()
    @State private var editing: Session?
    @State private var adding = false
    @State private var importing = false
    @State private var pdf = false
    @State private var readingPDF = false
    @State private var draft: CollegeDraft?
    @State private var exporting = false
    @State private var file: JSONFile?
    @State private var pending: Backup?
    @State private var error: String?
    @State private var query = ""
    #if DEBUG
    @State private var tab = ProcessInfo.processInfo.arguments.contains("-showStudio") ? 4 : 0
    #else
    @State private var tab = 0
    #endif
    @State private var followToday = true
    @Environment(\.scenePhase) private var phase

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack { dayView }.tabItem { Label("День", systemImage: "calendar") }.tag(0)
            NavigationStack { profiles }.tabItem { Label("Профиль", systemImage: "person.2") }.tag(1)
            NavigationStack { PlanView(library: $library).id(library.profile) }
                .tabItem { Label("Семестр", systemImage: "chart.bar") }.tag(2)
            NavigationStack { Studio(library: $library) }
                .tabItem { Label("Виджеты", systemImage: "square.grid.2x2") }.tag(4)
            NavigationStack { settings }.tabItem { Label("Ещё", systemImage: "slider.horizontal.3") }.tag(3)
        }
        .disabled(!loaded)
        .tint(library.accent)
        .environment(\.locale, Locale(identifier: "ru_RU"))
        .task {
            do { library = try Library.load(); loaded = true }
            catch { self.error = "Не удалось прочитать расписание. Данные сохранены без изменений." }
        }
        .onChange(of: phase) { _, current in
            if current == .active && followToday { date = Date() }
        }
        .onChange(of: library) { _, value in
            guard loaded else { return }
            do { try value.save(); WidgetCenter.shared.reloadAllTimelines() }
            catch { self.error = "Не удалось сохранить изменения на устройстве." }
        }
        .sheet(item: $editing) { pair in LessonEditor(library: $library, original: pair, date: date) }
        .sheet(isPresented: $adding) { LessonEditor(library: $library, original: nil, date: date) }
        .sheet(item: $draft) { document in
            PDFReview(document: document, library: $library) { monday in
                date = monday
                followToday = false
                tab = 0
            }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: pdf ? [.pdf] : [.json]) { result in
            do {
                let url = try result.get()
                if pdf { readPDF(url) } else { read(url) }
            } catch { self.error = error.localizedDescription }
        }
        .onOpenURL { url in if url.isFileURL && url.pathExtension.lowercased() == "pdf" { readPDF(url) } }
        .overlay { if readingPDF { ProgressView("Читаю таблицу…").padding(24).background(.regularMaterial, in: RoundedRectangle(cornerRadius: 22)) } }
        .fileExporter(isPresented: $exporting, document: file, contentType: .json, defaultFilename: "ScheduleX") {
            if case .failure(let failure) = $0 { error = failure.localizedDescription }
        }
        .alert("Заменить расписание?", isPresented: Binding(get: { pending != nil }, set: { if !$0 { pending = nil } }),
               presenting: pending) { value in
            Button("Заменить", role: .destructive) {
                library.backup = value
                if !value.profiles.contains(library.profile) {
                    library.profile = value.profiles.first ?? Profile(name: "Моя группа")
                }
                date = Date()
                followToday = true
                tab = 0
            }
            Button("Отмена", role: .cancel) {}
        } message: { value in
            Text("Записей в файле — \(value.lessons.count). Групп — \(value.profiles.filter { !$0.teaching }.count). Все прежние занятия будут заменены.")
        }
        .alert("ScheduleX", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
            Button("Закрыть") {}
        } message: { Text(error ?? "") }
    }

    private func readPDF(_ url: URL) {
        guard !readingPDF, draft == nil else { return }
        readingPDF = true
        Task {
            defer { readingPDF = false }
            do {
                draft = try await Task.detached(priority: .userInitiated) {
                    let access = url.startAccessingSecurityScopedResource()
                    defer { if access { url.stopAccessingSecurityScopedResource() } }
                    let file = try FileHandle(forReadingFrom: url)
                    defer { try? file.close() }
                    guard try file.seekToEnd() <= 20_000_000 else { throw PDFIssue("Размер PDF больше 20 МБ.") }
                    try file.seek(toOffset: 0)
                    return try CollegePDF.read(file.readToEnd() ?? Data())
                }.value
            } catch { self.error = error.localizedDescription }
        }
    }

    private func read(_ url: URL) {
        Task {
            do {
                pending = try await Task.detached(priority: .userInitiated) {
                    let access = url.startAccessingSecurityScopedResource()
                    defer { if access { url.stopAccessingSecurityScopedResource() } }
                    let file = try FileHandle(forReadingFrom: url)
                    defer { try? file.close() }
                    guard try file.seekToEnd() <= 8_388_608 else { throw CocoaError(.fileReadTooLarge) }
                    try file.seek(toOffset: 0)
                    return try Backup.read(file.readToEnd() ?? Data())
                }.value
            } catch { self.error = "Проверьте файл ScheduleX. Нужен JSON версии 1 размером до 8 МБ." }
        }
    }

    private var dayView: some View {
        let schedule = library.schedule
        let sessions = schedule.sessions(date)
        return ScrollView {
            VStack(spacing: 18) {
                HStack {
                    Button { tab = 1 } label: {
                        Label(library.profile.name, systemImage: library.profile.teaching ? "graduationcap" : "person.2.fill")
                            .font(.headline).lineLimit(1)
                    }
                    Spacer()
                    Button { date = Date(); followToday = true } label: { Text("Сегодня") }
                }
                TimelineView(.periodic(from: calendar.dateInterval(of: .minute, for: Date())!.start, by: 60)) { context in
                    let live = schedule.live(context.date)
                    VStack(alignment: .leading, spacing: 12) {
                        BellView(live: live, profile: library.profile, accent: library.accent)
                        if let last = live.today.last, live.remaining > 0 {
                            Divider()
                            HStack {
                                Text("Осталось пар · \(live.remaining)")
                                Spacer()
                                Text("До \(clock(last.slots.last!.end))")
                            }.font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    .padding(20)
                    .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 28))
                    .overlay(RoundedRectangle(cornerRadius: 28).stroke(.white.opacity(0.18)))
                    .onChange(of: context.date.key) { _, _ in if followToday { date = Date() } }
                }
                HStack {
                    Button { shift(-7) } label: { Image(systemName: "chevron.left").frame(width: 44, height: 44) }
                    Spacer()
                    Text(date, format: .dateTime.day().month(.wide).year()).font(.headline)
                    Spacer()
                    Button { shift(7) } label: { Image(systemName: "chevron.right").frame(width: 44, height: 44) }
                }
                HStack(spacing: 3) {
                    ForEach(0..<7, id: \.self) { index in
                        let day = date.monday.addingDays(index)
                        let chosen = day.key == date.key
                        Button { shift(day.weekday - date.weekday) } label: {
                            VStack(spacing: 5) {
                                Text(day, format: .dateTime.weekday(.abbreviated)).font(.caption2)
                                Text(day, format: .dateTime.day()).font(.headline)
                                Circle().fill(schedule.sessions(day).isEmpty ? Color.clear : (chosen ? .black : library.accent)).frame(width: 4, height: 4)
                            }
                            .frame(maxWidth: .infinity).padding(.vertical, 9)
                            .background(chosen ? library.accent : .clear, in: Capsule())
                            .foregroundStyle(chosen ? Color.black : Color.primary)
                        }
                    }
                }
                if sessions.isEmpty {
                    ContentUnavailableView("Свободный день", systemImage: "sun.max", description: Text("Добавьте занятие кнопкой «+»"))
                }
                ForEach(sessions) { session in
                    Button { editing = session } label: {
                        HStack(spacing: 14) {
                            VStack {
                                Text(clock(session.lesson.start)).bold()
                                Text(clock(session.slots.last!.end)).foregroundStyle(.secondary)
                            }.font(.subheadline.monospacedDigit())
                            RoundedRectangle(cornerRadius: 2).fill(library.accent).frame(width: 3)
                            VStack(alignment: .leading, spacing: 5) {
                                Text(session.lesson.title).font(.headline)
                                Text([library.profile.teaching ? session.lesson.group : session.lesson.teacher,
                                      session.lesson.room.isEmpty ? "" : "каб. " + session.lesson.room]
                                    .filter { !$0.isEmpty }.joined(separator: " · ")).font(.subheadline).foregroundStyle(.secondary)
                                if session.slots.count == 2 {
                                    Text("Перемена в \(clock(session.lesson.end))").font(.caption).foregroundStyle(library.accent)
                                }
                            }
                            Spacer()
                            Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                        }.padding().background(.thinMaterial, in: RoundedRectangle(cornerRadius: 20))
                    }.buttonStyle(.plain)
                }
            }.padding()
        }
        .background(LinearGradient(colors: [library.accent.opacity(0.21), .clear], startPoint: .topLeading, endPoint: .center).ignoresSafeArea())
        .navigationTitle("ScheduleX")
        .toolbar { Button("Добавить", systemImage: "plus") { adding = true } }
    }

    private func shift(_ days: Int) {
        withAnimation(.snappy) { date = date.addingDays(days); followToday = calendar.isDateInToday(date) }
    }

    private var profiles: some View {
        List {
            ForEach([false, true], id: \.self) { teaching in
                Section(teaching ? "Преподаватели" : "Группы") {
                    ForEach(library.backup.profiles.filter {
                        $0.teaching == teaching && (query.isEmpty || Profile.normalized($0.name).contains(Profile.normalized(query)))
                    }, id: \.self) { p in
                        Button {
                            library.profile = p
                            query = ""
                            tab = 0
                        } label: {
                            HStack {
                                Text(p.name).foregroundStyle(.primary)
                                Spacer()
                                if p == library.profile { Image(systemName: "checkmark") }
                            }
                        }
                    }
                }
            }
        }.searchable(text: $query).navigationTitle("Расписание")
    }

    private var settings: some View {
        Form {
            Section("Оформление приложения и виджета") {
                Picker("Акцент", selection: $library.tint) {
                    Text("Мята").tag(0)
                    Text("Янтарь").tag(1)
                    Text("Индиго").tag(2)
                    Text("Ягоды").tag(3)
                }
                if Library.shared == nil { Text("Для связи с виджетом настройте App Groups в Xcode.") }
            }
            Toggle("Инвертировать чётность недель", isOn: $library.backup.flipped)
            Section {
                Button("Импортировать PDF") { pdf = true; importing = true }.disabled(readingPDF)
                Button("Импортировать JSON") { pdf = false; importing = true }
                Button("Экспортировать JSON") {
                    do { file = try JSONFile(library.backup); exporting = true }
                    catch { self.error = error.localizedDescription }
                }
            } footer: { Text("JSON переносит занятия всех групп и чётность недель. Планы хранятся на устройстве отдельно.") }
        }.navigationTitle("Настройки")
    }
}
