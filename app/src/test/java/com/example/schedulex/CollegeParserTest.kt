package com.example.schedulex
import org.junit.Test
import org.junit.Assert.*
import java.util.Base64
class CollegeParserTest {
    private fun fixture(): PdfPageGeometry {
        val glyphs = mutableListOf<PdfGlyph>(); val rules = mutableListOf<PdfRule>()
        requireNotNull(javaClass.getResourceAsStream("/college-2026-11-30.tsv")).bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val p = line.split('\t')
                when(p[0]) {
                    "G" -> glyphs.add(PdfGlyph(p[1].toFloat(),p[2].toFloat(),p[3].toFloat(),String(Base64.getDecoder().decode(p[4]), Charsets.UTF_8)))
                    "L" -> rules.add(PdfRule(p[1].toFloat(),p[2].toFloat(),p[3].toFloat(),p[4].toFloat()))
                }
            }
        }
        return PdfPageGeometry(glyphs,rules)
    }
    @Test fun realCollegePdf() {
        val draft = CollegeTableParser.parse(listOf(fixture()))
        assertEquals("2026-11-30",draft.week)
        assertTrue(draft.groups.contains("Д 25К"))
        assertEquals(20,draft.groups.size)
        val group = draft.lessons.filter { it.groupName == "Д 25К" }
        assertTrue(group.isNotEmpty())
        assertTrue(group.any { it.day == 1 && it.start == 540 && it.title.contains("Технология") && it.room.contains("26") })
        assertTrue(draft.warnings.any { it.contains("2026-11-26") })
        assertTrue(group.all { it.valid() })
        val monday = group.filter { it.day == 1 }.sortedBy { it.start }
        assertEquals(listOf(540,590,650,700,760,810,860,910), monday.map { it.start })
        assertTrue(monday.take(4).all { it.title == "ПМ 2. Технология разработки программного обеспечения" && it.teacher == "Абдрахманова С.В." && it.room == "26" })
        assertEquals(585, monday.first().end)
        assertTrue(monday.zipWithNext().all { (a,b) -> a.end < b.start })
        assertEquals("Исаева Ə.Ү.", monday[4].teacher)
        assertTrue(group.any { it.day == 3 && it.title == "Классный час" && it.start == 955 })
        assertTrue(draft.warnings.any { it.contains("Д 25К") && it.contains("8 часов") })
    }
    @Test fun differentAlphabetsRemainDifferent() {
        assertNotEquals(normalizeGroup("Д 25К"), normalizeGroup("Д 25K"))
        assertEquals(normalizeGroup("д  25к"),normalizeGroup("Д25К"))
        assertEquals("Д 25К", normalizeGroup("д\u00a025к"))
    }
    @Test fun realMondayCountsPairsWithoutLosingTheShortBreak() {
        val draft = CollegeTableParser.parse(listOf(fixture()))
        val day = java.time.LocalDate.parse(draft.week)
        val group = WidgetDesign(group = "Д 25К")
        val state = widgetPresentation(draft.lessons, group, day.atTime(9,20))
        assertEquals(4, state.total)
        assertEquals("До перемены", state.primaryCaption)
        assertEquals(day.atTime(9,45), state.countdownTarget)
        assertEquals(day.atTime(10,50), state.rows.first().start)
        val pause = widgetPresentation(draft.lessons, group, day.atTime(9,47))
        assertEquals(0, pause.completed)
        assertEquals(.5f, pause.progress!!, .001f)
        assertEquals("До 2-го урока", pause.primaryCaption)
        assertEquals(day.atTime(9,50), pause.countdownTarget)
        val second = widgetPresentation(draft.lessons, group, day.atTime(10,5))
        assertEquals(0, second.completed)
        assertEquals(2f / 3f, second.progress!!, .001f)
        assertEquals(1, widgetPresentation(draft.lessons, group, day.atTime(10,35)).completed)
        val full = widgetPresentation(draft.lessons, group.copy(mode="Full Day"), day.atTime(9,25))
        assertEquals(listOf(540,650,760,860), full.rows.map { it.lesson.start })
        assertEquals(day.atTime(10,35), full.rows.first().end)
        val wed = widgetPresentation(draft.lessons, group.copy(mode="Full Day"), day.plusDays(2).atTime(9,0))
        assertNull(wed.rows.first { it.lesson.title == "Классный час" }.second)
        val teacher = group.copy(group = teacherAudience("Абдрахманова С.В."))
        assertEquals(4, widgetPresentation(draft.lessons, teacher, day.atTime(9,20)).total)
    }
    @Test fun teacherProfileUsesRealPdfAcrossGroups() {
        val draft=CollegeTableParser.parse(listOf(fixture()))
        val name="Абдрахманова С.В."
        val source=draft.lessons.filter { it.teacher==name }
        val profile=audienceLessons(draft.lessons,teacherAudience(name))
        assertTrue(source.isNotEmpty())
        assertTrue(profile.isNotEmpty())
        source.forEach { original -> assertTrue(profile.any { it.day==original.day && it.start==original.start && it.end==original.end && it.room==original.room && it.title.contains(original.groupName) }) }
    }
    @Test(expected = IllegalArgumentException::class) fun emptyPdfRejected() { CollegeTableParser.parse(listOf(PdfPageGeometry(emptyList(),emptyList()))) }
}
