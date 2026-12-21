package com.example.schedulex

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.temporal.WeekFields

@Entity(tableName = "lessons")
data class Lesson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val teacher: String = "",
    val room: String = "",
    val day: Int = 1,
    val start: Int = 540,
    val end: Int = 630,
    val parity: Int = 0,
    val groupName: String = "Моя группа",
    val weekStart: String = ""
)

fun lessonsForDate(lessons: List<Lesson>, date: LocalDate, flipped: Boolean): List<Lesson> {
    val week = date.with(DayOfWeek.MONDAY).toString()
    val weekLessons = lessons.filter { it.weekStart == week }
    val source = if (weekLessons.isNotEmpty()) weekLessons else lessons.filter { it.weekStart.isBlank() }
    return source.filter { it.day == date.dayOfWeek.value && (it.parity == 0 || it.parity == weekParity(date, flipped)) }.sortedBy { it.start }
}

fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
fun parseClock(value: String): Int? {
    val parts = value.split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return if (h in 0..23 && m in 0..59) h * 60 + m else null
}
fun weekParity(date: LocalDate, flipped: Boolean = false): Int {
    val odd = date.get(WeekFields.ISO.weekOfWeekBasedYear()) % 2 == 1
    return if (odd.xor(flipped)) 1 else 2
}
fun Lesson.valid(): Boolean = title.isNotBlank() && title.length <= 120 &&
    teacher.length <= 120 && room.length <= 60 && day in 1..7 &&
    start in 0..1439 && end in 1..1439 && end > start && parity in 0..2

// Keep the source records intact for editing and for alarms at every bell.
data class Occurrence(val lesson: Lesson, val date: LocalDate, val second: Lesson? = null) {
    val start: LocalDateTime get() = date.atStartOfDay().plusMinutes(lesson.start.toLong())
    val end: LocalDateTime get() = date.atStartOfDay().plusMinutes((second ?: lesson).end.toLong())
    fun includes(slot: Occurrence) = date == slot.date && (lesson == slot.lesson || second == slot.lesson)

    fun progress(now: LocalDateTime): Float {
        val elapsed = java.time.Duration.between(start, now).seconds
        val pause = second?.let { (it.start - lesson.end) * 60L } ?: 0L
        val paused = (elapsed - (lesson.end - lesson.start) * 60L).coerceIn(0L, pause)
        return ((elapsed - paused).toFloat() / (java.time.Duration.between(start, end).seconds - pause)).coerceIn(0f, 1f)
    }
}

private fun Lesson.canPairWith(next: Lesson): Boolean =
    end - start == 45 && next.end - next.start == 45 && next.start - end == 5 &&
        day == next.day && weekStart == next.weekStart && parity == next.parity &&
        groupName == next.groupName && title == next.title && teacher == next.teacher && room == next.room

/** Input is the time-ordered list of visible lessons for a single date. */
fun dailyPairs(slots: List<Lesson>, date: LocalDate): List<Occurrence> = buildList {
    var index = 0
    while (index < slots.size) {
        val first = slots[index++]
        val second = slots.getOrNull(index)?.takeIf { first.canPairWith(it) }
        if (second != null) index++
        add(Occurrence(first, date, second))
    }
}

data class ScheduleStatus(val label: String, val current: Occurrence?, val upcoming: List<Occurrence>,
    val pairs: List<Occurrence>) {
    val focus: Occurrence? get() = current ?: upcoming.firstOrNull()
    val focusPair: Occurrence? = focus?.let { slot -> pairs.firstOrNull { it.includes(slot) } }
    val resuming: Boolean = current == null && focusPair?.second != null && focusPair.second == focus?.lesson
    val followingPairs: List<Occurrence> = pairs.filter { pair -> focusPair != null && pair.start > focusPair.start }
}
fun scheduleStatus(lessons: List<Lesson>, now: LocalDateTime, flipped: Boolean = false): ScheduleStatus {
    val pairs = mutableListOf<Occurrence>()
    val occurrences = (0L..14L).flatMap { offset ->
        val date = now.toLocalDate().plusDays(offset)
        val slots = lessonsForDate(lessons, date, flipped)
        pairs.addAll(dailyPairs(slots, date))
        slots.map { Occurrence(it, date) }
    }.sortedBy { it.start }
    val current = occurrences.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
    val upcoming = occurrences.filter { it.start.isAfter(now) }
    val today = occurrences.filter { it.date == now.toLocalDate() }
    val label = when {
        current != null -> "Сейчас идёт"
        today.isEmpty() -> "Выходной день"
        today.all { !it.end.isAfter(now) } -> "Занятия окончены"
        today.any { !it.end.isAfter(now) } -> "Перемена"
        else -> "Следующая пара"
    }
    return ScheduleStatus(label, current, upcoming, pairs)
}
fun remaining(target: LocalDateTime, now: LocalDateTime): String {
    val seconds = java.time.Duration.between(now, target).seconds.coerceAtLeast(0)
    return if (seconds >= 86400) "${seconds / 86400} д ${seconds % 86400 / 3600} ч"
    else "%02d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)
}
val dayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
val fullDays = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
fun demoLessons(): List<Lesson> = (1..5).flatMap { day ->
    listOf(
        Lesson(title = listOf("Математика", "Программирование", "Физика", "Английский язык", "Алгоритмы")[day - 1], teacher = "А. В. Смирнова", room = "304", day = day),
        Lesson(title = "Практикум", teacher = "Д. И. Волков", room = "212", day = day, start = 645, end = 735),
        Lesson(title = "Информатика", teacher = "Е. А. Ким", room = "108", day = day, start = 780, end = 870, parity = 1),
        Lesson(title = "Проектная работа", teacher = "Е. А. Ким", room = "110", day = day, start = 780, end = 870, parity = 2)
    )
}
