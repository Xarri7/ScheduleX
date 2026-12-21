package com.example.schedulex

import java.time.LocalDateTime
import java.time.Duration
import java.time.format.DateTimeFormatter

val widgetModes = linkedMapOf("Smart" to "Авто · звонок", "Next Lesson" to "Следующая", "Current Lesson" to "Текущая",
    "Full Day" to "Весь день", "Timeline" to "Шкала", "Minimal" to "Минимум", "Countdown" to "Отсчёт")

data class WidgetPresentation(val label: String, val focus: Occurrence?, val countdown: String,
    val progress: Float?, val rows: List<Occurrence>,
    val primaryValue: String = "", val primaryCaption: String = "",
    val dateLabel: String = "", val bellTime: String = "",
    val completed: Int = 0, val total: Int = 0,
    val countdownTarget: LocalDateTime? = null)

fun widgetPresentation(lessons: List<Lesson>, d: WidgetDesign, now: LocalDateTime, flipped: Boolean = false): WidgetPresentation {
    val group = audienceLessons(lessons, d.group)
    val status = scheduleStatus(group, now, flipped)
    val focus = when(d.mode) {
        "Next Lesson" -> if (status.current != null || status.resuming) status.followingPairs.firstOrNull() else status.focusPair
        "Current Lesson" -> status.current
        else -> status.focus
    }
    val active = focus != null && focus == status.current
    val today = status.pairs.filter { it.date == now.toLocalDate() }
    val nextToday = status.upcoming.firstOrNull { it.date == now.toLocalDate() }
    val inBreak = status.current == null && status.label == "Перемена"
    val caption = when {
        active && nextToday == null -> "До конца дня"
        active && nextToday != null && !nextToday.start.isAfter(focus!!.end) -> "До следующей пары"
        active -> "До перемены"
        status.resuming && focus == status.focus -> "До 2-го урока"
        inBreak && focus?.date == now.toLocalDate() -> "До пары"
        else -> "До начала"
    }
    val target = focus?.let { if (active) it.end else it.start }
    val mins = target?.let { (Duration.between(now, it).seconds.coerceAtLeast(0) + 59) / 60 }
    val countdown = mins?.let {
        caption + " · " + when {
            it >= 1440 -> "${it / 1440} д ${it % 1440 / 60} ч"
            it >= 60 -> "${it / 60} ч ${it % 60} мин"
            else -> "$it мин"
        }
    } ?: ""
    val rows = when(d.mode) {
        "Full Day" -> today
        "Timeline" -> today.filter { it.end.isAfter(now) }
        "Minimal" -> emptyList()
        else -> if (d.upcoming) status.pairs.filter { it.start.isAfter(now) && (focus == null || !it.includes(focus)) } else emptyList()
    }
    val label = when {
        group.isEmpty() || (today.isEmpty() && status.focus == null && group.none {
            it.weekStart.isBlank() || it.weekStart == now.toLocalDate().with(java.time.DayOfWeek.MONDAY).toString()
        }) -> "Нет расписания"
        d.mode == "Next Lesson" && focus != null -> "Следующая пара"
        d.mode == "Current Lesson" && focus == null -> status.label
        d.mode == "Full Day" -> "Расписание дня"
        d.mode == "Timeline" -> "Линия дня"
        else -> status.label
    }
    val dateLabel = focus?.date?.let {
        when (it) {
            now.toLocalDate() -> "Сегодня"
            now.toLocalDate().plusDays(1) -> "Завтра"
            else -> it.format(DateTimeFormatter.ofPattern("EEE, dd.MM", java.util.Locale.forLanguageTag("ru")))
        }
    } ?: ""
    val showCountdown = active || inBreak || d.mode == "Countdown"
    val displayDay = if (d.mode == "Full Day" || d.mode == "Timeline") now.toLocalDate() else focus?.date ?: now.toLocalDate()
    val dayLessons = status.pairs.filter { it.date == displayDay }
    val completed = if (displayDay == now.toLocalDate()) today.count { !it.end.isAfter(now) } else 0
    return WidgetPresentation(label, focus, countdown,
        if (d.progress && (active || (status.resuming && focus == status.focus))) status.focusPair?.progress(now) else null, rows,
        primaryValue = if (showCountdown && mins != null) countdown.substringAfter(" · ") else focus?.let {
            val pair = if (it == status.focus) status.focusPair ?: it else it
            "${widgetClock(pair.lesson.start,d.twelveHour)}–${widgetClock((pair.second ?: pair.lesson).end,d.twelveHour)}"
        } ?: "—",
        primaryCaption = if (showCountdown && focus != null) caption else dateLabel,
        dateLabel = dateLabel,
        bellTime = target?.let { "Звонок в ${widgetClock(it.hour * 60 + it.minute,d.twelveHour)}" } ?: "",
        completed = completed, total = dayLessons.size, countdownTarget = target)
}

fun subjectSymbol(title: String): String = when {
    title.contains("матем",true) || title.contains("алгеб",true) -> "∑"
    title.contains("программ",true) || title.contains("информ",true) -> "</>"
    title.contains("истор",true) -> "⌛"
    title.contains("язык",true) -> "Aa"
    title.contains("физ",true) -> "φ"
    else -> title.trim().firstOrNull()?.uppercase() ?: "•"
}

fun widgetClock(minutes: Int, twelveHour: Boolean): String =
    java.time.LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofPattern(if (twelveHour) "h:mm a" else "HH:mm", java.util.Locale.US))
