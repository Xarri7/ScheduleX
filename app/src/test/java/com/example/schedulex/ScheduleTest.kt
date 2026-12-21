package com.example.schedulex

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ScheduleTest {
    private val monday = LocalDate.of(2026, 12, 7)
    private fun now(hour: Int, minute: Int = 0) = monday.atTime(hour, minute)
    private val lessons = listOf(Lesson(title = "A", day = 1, start = 540, end = 630),
        Lesson(title = "B", day = 1, start = 645, end = 735))
    @Test fun startIsInclusiveAndEndExclusive() {
        assertNotNull(scheduleStatus(lessons, now(9)).current)
        assertNull(scheduleStatus(lessons, now(10, 30)).current)
        assertEquals("Перемена", scheduleStatus(lessons, now(10, 30)).label)
    }
    @Test fun endOfDayFindsNextWeek() {
        val result = scheduleStatus(lessons, now(15))
        assertEquals("Занятия окончены", result.label)
        assertEquals(monday.plusDays(7), result.focus!!.date)
    }
    @Test fun emptyAndWeekend() {
        assertNull(scheduleStatus(emptyList(), now(12)).focus)
        assertEquals("Выходной день", scheduleStatus(lessons, monday.plusDays(6).atNoon()).label)
    }
    @Test fun parityAndFlip() {
        val parity = weekParity(monday)
        val only = listOf(Lesson(title = "Odd", day = 1, parity = parity))
        assertNotNull(scheduleStatus(only, now(9)).current)
        assertNull(scheduleStatus(only, now(9), true).current)
        assertEquals(monday.plusWeeks(1), scheduleStatus(only, now(9), true).focus!!.date)
    }
    @Test fun timeValidation() {
        assertEquals(570, parseClock("09:30"))
        assertNull(parseClock("24:00"))
        assertNull(parseClock("12:60"))
        assertFalse(Lesson(title = "A", start = 600, end = 500).valid())
    }
    @Test fun pairBoundariesPreserveUnrelatedLessonsAndLongClasses() {
        val first = Lesson(title="A",start=540,end=585)
        val second = first.copy(start=590,end=635)
        val variants = listOf(second.copy(title="B"), second.copy(teacher="Иванов"), second.copy(room="26"),
            second.copy(groupName="Д 25К"), second.copy(start=600,end=645), second.copy(end=680))
        variants.forEach { assertEquals(2, dailyPairs(listOf(first,it),monday).size) }
        val sequence = (0..3).map { first.copy(start=540+50*it,end=585+50*it) }
        assertEquals(2, dailyPairs(sequence,monday).size)
        assertEquals(1, dailyPairs(listOf(lessons.first()),monday).size)
        assertEquals(now(9,50), scheduleStatus(sequence,now(9,47)).focus?.start)
        assertEquals(now(10,40), widgetPresentation(sequence,WidgetDesign(mode="Next Lesson"),now(9,20)).focus?.start)
    }
    @Test fun isoYearBoundary() {
        assertEquals(1, weekParity(LocalDate.of(2027, 1, 1)))
        assertEquals(1, weekParity(LocalDate.of(2027, 1, 4)))
    }
    @Test fun countdownNeverNegative() {
        assertEquals("00:00:00", remaining(now(9), now(10)))
        assertEquals("00:30:00", remaining(now(10, 30), now(10)))
    }
    private fun LocalDate.atNoon(): LocalDateTime = atTime(12, 0)
}
