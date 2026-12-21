package com.example.schedulex

private const val TEACHER_PREFIX = "@teacher:"
fun isTeacherAudience(value: String) = value.startsWith(TEACHER_PREFIX)
fun audienceLabel(value: String) = value.removePrefix(TEACHER_PREFIX)
fun teacherAudience(value: String) = TEACHER_PREFIX + value.trim()
private fun teacherKey(value: String) = value.filterNot { it.isWhitespace() || it == '.' }.lowercase()
fun matchesAudience(value: String, query: String) =
    teacherKey(audienceLabel(value)).contains(teacherKey(query))

fun Lesson.belongsTo(profile: String): Boolean = if (isTeacherAudience(profile))
    teacher.isNotBlank() && teacherKey(teacher) == teacherKey(audienceLabel(profile))
else groupName == profile

fun Lesson.widgetTitle(profile: String): String =
    if (isTeacherAudience(profile)) "$groupName · ${title.removeSuffix(" · $groupName")}" else title
fun teacherAudiences(lessons: List<Lesson>) = lessons.map { it.teacher.trim() }.filter { it.isNotBlank() }
    .distinctBy(::teacherKey).sorted().map(::teacherAudience)
fun audienceLessons(lessons: List<Lesson>, audience: String): List<Lesson> {
    if (!isTeacherAudience(audience)) return lessons.filter { it.groupName == audience }
    val selected = lessons.filter { it.belongsTo(audience) }
    // Merge only identical teaching slots: simultaneous different rooms/subjects remain visible.
    return selected.groupBy { listOf(it.weekStart, it.day, it.start, it.end, it.parity, it.title, it.room) }
        .values.map { rows ->
            val groups = rows.map { it.groupName }.distinct().sorted().joinToString(", ")
            rows.first().copy(title = rows.first().title + " · " + groups, groupName = groups)
        }
}
