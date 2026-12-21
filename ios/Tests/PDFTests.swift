import XCTest
@testable import ScheduleCore

final class PDFTests: XCTestCase {
    let repo = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()

    func check(_ draft: CollegeDraft) throws {
        XCTAssertEqual(draft.groups.count, 20)
        XCTAssertEqual(draft.week, "2026-11-30")
        let monday = draft.lessons.filter { $0.group == "Д 25К" && $0.day == 1 }.sorted { $0.start < $1.start }
        XCTAssertEqual(monday.map(\.start), [540,590,650,700,760,810,860,910])
        XCTAssertEqual(monday.first?.room, "26")
        XCTAssertEqual(monday.first?.teacher, "Абдрахманова С.В.")
        XCTAssertTrue(monday.first?.title.contains("Технология") == true)
        XCTAssertTrue(draft.warnings.contains { $0.contains("2026-11-26") })
        let other = Lesson(title: "Тест", group: "Д 25К", week: "2026-12-07")
        let b = try draft.merging(Backup(lessons: [other]), selected: ["Д 25К"])
        let date = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 11, day: 30)))
        let schedule = b.schedule(Profile(name: "Д 25К"))
        XCTAssertEqual(schedule.sessions(date).count, 4)
        XCTAssertEqual(schedule.live(date.at(560)).bell?.time, date.at(585))
        XCTAssertEqual(schedule.live(date.at(587)).bell?.time, date.at(590))
        XCTAssertEqual(monday.dropFirst(4).first?.teacher, "Исаева Ə.Ү.")
        XCTAssertTrue(b.lessons.contains { $0.day == 3 && $0.start == 955 && $0.title == "Классный час" })
        XCTAssertTrue(b.lessons.contains(other))
        XCTAssertThrowsError(try draft.merging(b, selected: ["Д 25К"]))
    }

    func testGeometry() throws {
        let input = try String(contentsOf: repo.appendingPathComponent("app/src/test/resources/college-2026-11-30.tsv"), encoding: .utf8)
        var page = Grid()
        for line in input.split(whereSeparator: \.isNewline) {
            let p = line.components(separatedBy: "\t")
            guard p.count == 5 else { continue }
            let x = Double(p[1])!, y = Double(p[2])!, w = Double(p[3])!
            if p[0] == "G" {
                page.glyphs.append(Glyph(x: x, y: y, width: w, value: String(decoding: Data(base64Encoded: p[4])!, as: UTF8.self)))
            } else if let h = Double(p[4]) {
                if abs(x-w) < 0.4 && abs(y-h) > 2 { page.columns.append(x) }
                if abs(y-h) < 0.4 && abs(x-w) > 2 { page.lines.append((min(x,w),max(x,w),y)) }
            }
        }
        try check(CollegeTable.parse([page]))
    }
    func testNamesAndEmpty() {
        XCTAssertEqual(CollegeTable.group("д 25к"),"Д 25К")
        XCTAssertNotEqual(CollegeTable.group("д 25к"),CollegeTable.group("д 25K"))
        XCTAssertThrowsError(try CollegeTable.parse([Grid()]))
    }
    #if canImport(PDFKit)
    func testApplePDFKit() throws {
        let data = try Data(contentsOf: repo.appendingPathComponent("app/src/androidTest/assets/college-2026-11-30.pdf"))
        try check(CollegePDF.read(data))
    }
    #endif
}
