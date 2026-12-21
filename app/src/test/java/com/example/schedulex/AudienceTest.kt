package com.example.schedulex

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class AudienceTest {
    private val a = Lesson(id=1,title="Алгебра",teacher="Иванова А. Б.",groupName="А",room="26",end=585)
    private val b = a.copy(id=2,groupName="Б")
    @Test fun profileSearchKeepsScriptsSeparateAndIgnoresSpacing() {
        assertTrue(matchesAudience(teacherAudience(a.teacher), "иванова а.б"))
        assertTrue(matchesAudience("Д 25К", "д25к"))
        assertFalse(matchesAudience("Д 25К", "Д25K"))
        assertFalse(matchesAudience(teacherAudience(a.teacher), "@teacher"))
    }
    @Test fun groupNamesAreVisibleFirstOnTeacherWidget() {
        val teacher = teacherAudience(a.teacher)
        val row = audienceLessons(listOf(a, b), teacher).single()
        assertEquals("А, Б · Алгебра", row.widgetTitle(teacher))
        assertEquals("Алгебра", a.widgetTitle("А"))
    }
    @Test fun pastImportsAreNotPresentedAsAFreeDay() {
        val model = widgetPresentation(listOf(a.copy(weekStart = "2026-11-30")),
            WidgetDesign(group = teacherAudience(a.teacher)), LocalDateTime.of(2026,12,13,10,0))
        assertEquals("Нет расписания", model.label)
    }
    @Test fun studentsStayIsolated() {
        assertEquals(listOf(a),audienceLessons(listOf(a,b),"А"))
    }
    @Test fun teachersMergeOnlySameSubjectRoomAndTime() {
        val rows=audienceLessons(listOf(a,b,b.copy(id=3,room="27")),teacherAudience("ИВАНОВА А.Б."))
        assertEquals(2,rows.size)
        assertEquals("Алгебра · А, Б",rows.first().title)
    }
    @Test fun differentTeachersAndWeeksStaySeparate() {
        val rows=audienceLessons(listOf(a,b.copy(weekStart="2026-12-07"),a.copy(teacher="Другая А.Б.")),teacherAudience(a.teacher))
        assertEquals(2,rows.size)
        assertEquals(2,teacherAudiences(listOf(a,b,a.copy(teacher="Другая А.Б."))).size)
    }
    @Test fun teacherWidgetHasCurrentClassAndBell() {
        val state=widgetPresentation(listOf(a,b),WidgetDesign(group=teacherAudience(a.teacher)),LocalDateTime.of(2026,12,7,9,20))
        assertEquals("Алгебра · А, Б",state.focus?.lesson?.title)
        assertEquals("До конца дня",state.primaryCaption)
        assertEquals("25 мин",state.primaryValue)
    }
}
