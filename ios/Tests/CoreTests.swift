import Foundation
import XCTest
@testable import ScheduleCore

final class CoreTests: XCTestCase {
    let monday = calendar.date(from: DateComponents(year: 2026, month: 11, day: 30))!
    let student = Profile(name: "Д 25К")
    let teacher = Profile(name: "Ким А.А.", teaching: true)
    let row = Lesson(title: "Физика", teacher: "Ким А. А.", room: "26", group: "Д 25К")
    var backup: Backup {
        var second = row
        second.start = 590
        second.end = 635
        return Backup(lessons: [second, row])
    }
    func testBellAndBreak() {
        let s = backup.schedule(student)
        XCTAssertEqual(s.sessions(monday).count, 1)
        XCTAssertEqual(s.live(monday.at(540)).bell?.time, monday.at(585))
        let pause = s.live(monday.at(585))
        XCTAssertEqual(pause.label, "Перемена")
        XCTAssertEqual(pause.bell?.time, monday.at(590))
        XCTAssertEqual(pause.focus?.progress(monday.at(589)), 0.5)
        XCTAssertEqual(s.live(monday.at(590)).bell?.time, monday.at(635))
        XCTAssertEqual(s.live(monday.at(635)).remaining, 0)
    }
    func testTeacher() {
        var extra = row
        extra.group = "Д 25Р"
        let b = Backup(lessons: [row, extra])
        XCTAssertEqual(b.schedule(teacher).sessions(monday).first?.lesson.group, "Д 25К, Д 25Р")
        XCTAssertEqual(b.schedule(student).sessions(monday).first?.lesson.group, "Д 25К")
    }
    func testParityAndOverride() {
        var dated = row
        dated.week = "2026-11-30"
        dated.day = 2
        var repeatRow = row
        repeatRow.parity = 2
        let b = Backup(lessons: [repeatRow, dated])
        XCTAssertTrue(b.schedule(student).sessions(monday).isEmpty)
        XCTAssertEqual(b.schedule(student).sessions(monday.addingDays(1)).count, 1)
        XCTAssertEqual(b.schedule(student).sessions(monday.addingDays(7)).count, 1)
    }
    func testPlan() {
        let plan = Semester(from: monday, until: monday.addingDays(6), total: 40, initial: 3)
        XCTAssertEqual(plan.hours(in: backup.schedule(teacher), now: monday.at(585)), 4)
        XCTAssertEqual(plan.hours(in: backup.schedule(teacher), now: monday.at(635)), 5)
    }
    func testAndroid() throws {
        let data = Data(#"{"version":1,"lessons":[{"group":"Д 25К","day":1,"title":"Қазақ тілі","room":"1","teacher":"","start":540,"end":585,"parity":0}]}"#.utf8)
        let b = try Backup.read(data)
        XCTAssertEqual(b.lessons.first?.week, "")
        XCTAssertEqual(try Backup.read(JSONEncoder().encode(b)).lessons, b.lessons)
    }
    func testInvalid() throws {
        var b = backup
        b.lessons[0].end = 1
        XCTAssertThrowsError(try Backup.read(JSONEncoder().encode(b)))
        XCTAssertThrowsError(try Backup.read(Data("{}".utf8)))
        XCTAssertNil(Backup().schedule(student).live(monday).bell)
    }
}
