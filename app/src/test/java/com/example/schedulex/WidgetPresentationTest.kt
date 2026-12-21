package com.example.schedulex

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import androidx.datastore.preferences.core.*

class WidgetPresentationTest {
    private val now = LocalDateTime.of(2026,11,30,9,30)
    private val lessons = listOf(Lesson(id=1,title="Первая",start=540,end=585),
        Lesson(id=2,title="Вторая",start=600,end=645))
    @Test fun nextCountsToStartEvenWhileAnotherLessonIsActive() {
        val state = widgetPresentation(lessons,WidgetDesign(mode="Next Lesson"),now)
        assertEquals("Вторая",state.focus?.lesson?.title)
        assertEquals("До начала · 30 мин",state.countdown)
        assertNull(state.progress)
    }
    @Test fun currentCountsToEnd() {
        val state = widgetPresentation(lessons,WidgetDesign(mode="Current Lesson"),now)
        assertEquals("До перемены · 15 мин",state.countdown)
        assertEquals(2f/3f,state.progress!!,.001f)
    }
    @Test fun newWidgetsUseBellCountdownAndSavedModesRemainUnchanged() {
        val fresh = widgetDesign(emptyPreferences())
        assertEquals("Smart", WidgetDesign().mode)
        assertEquals("Smart", fresh.mode)
        assertEquals("До перемены · 15 мин", widgetPresentation(lessons,fresh,now).countdown)
        val saved = widgetDesign(preferencesOf(stringPreferencesKey("mode") to "Next Lesson"))
        assertEquals("Next Lesson", saved.mode)
        assertEquals("Вторая", widgetPresentation(lessons,saved,now).focus?.lesson?.title)
    }
    @Test fun breakDoesNotInventCurrentLesson() {
        val state = widgetPresentation(lessons,WidgetDesign(mode="Current Lesson"),now.withMinute(50))
        assertNull(state.focus)
        assertEquals("Перемена",state.label)
        assertEquals("",state.countdown)
    }
    @Test fun smartSwitchesBetweenLessonBreakAndLastBell() {
        val design = WidgetDesign(mode="Smart")
        val active = widgetPresentation(lessons,design,now)
        assertEquals("До перемены",active.primaryCaption)
        assertEquals("15 мин",active.primaryValue)
        assertEquals("Звонок в 09:45",active.bellTime)
        val pause = widgetPresentation(lessons,design,now.withMinute(50))
        assertEquals("До пары · 10 мин",pause.countdown)
        assertEquals("Перемена",pause.label)
        val last = widgetPresentation(lessons,design,now.withHour(10).withMinute(10))
        assertEquals("До конца дня",last.primaryCaption)
        assertEquals(1,last.completed)
        assertEquals(2,last.total)
    }
    @Test fun tomorrowShowsIntervalAndDateInsteadOfFalseBreak() {
        val state=widgetPresentation(lessons,WidgetDesign(mode="Smart"),now.minusDays(1))
        assertEquals("Завтра",state.dateLabel)
        assertEquals("09:00–09:45",state.primaryValue)
        assertEquals(0,state.completed)
    }
    @Test fun adjacentLessonsAreNotCalledABreak() {
        val continuous=listOf(lessons[0],lessons[1].copy(start=585))
        assertEquals("До следующей пары",widgetPresentation(continuous,WidgetDesign(mode="Smart"),now).primaryCaption)
    }
    @Test fun fullDayIncludesFinishedAndTimelineDoesNot() {
        val time = now.withHour(10).withMinute(10)
        assertEquals(2,widgetPresentation(lessons,WidgetDesign(mode="Full Day"),time).rows.size)
        assertEquals(listOf("Вторая"),widgetPresentation(lessons,WidgetDesign(mode="Timeline"),time).rows.map { it.lesson.title })
    }
    @Test fun importedWeekReplacesRecurringSchedule() {
        val imported = Lesson(id=3,title="Замена",weekStart="2026-11-30")
        assertEquals("Замена",scheduleStatus(lessons+imported,now).current?.lesson?.title)
    }
    @Test fun groupsRemainIndependent() {
        val other = Lesson(title="Другая группа",groupName="Д 25К")
        assertEquals("Другая группа",widgetPresentation(lessons+other,WidgetDesign(group="Д 25К",mode="Current Lesson"),now).focus?.lesson?.title)
        assertEquals("Нет расписания",widgetPresentation(lessons,WidgetDesign(group="Нет"),now).label)
    }
    @Test fun configurationsDecodeIndependently() {
        val a=preferencesOf(stringPreferencesKey("group") to "Д 25К", booleanPreferencesKey("gradient") to true, booleanPreferencesKey("twelveHour") to true)
        val b=preferencesOf(stringPreferencesKey("group") to "ПС 25", booleanPreferencesKey("room") to false)
        assertEquals("Д 25К",widgetDesign(a).group)
        assertTrue(widgetDesign(a).gradient)
        assertFalse(widgetDesign(b).gradient)
        assertFalse(widgetDesign(b).room)
        assertEquals("9:00 AM",widgetClock(540,true))
        assertEquals("09:00",widgetClock(540,false))
    }
}
