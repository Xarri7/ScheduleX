package com.example.schedulex

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.*
import java.time.LocalDateTime
import java.time.ZoneId

class WidgetUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        scheduleWidgetWork(context)
        WorkManager.getInstance(context).enqueueUniqueWork("widget-boundary", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<WidgetWorker>().build())
    }
}

// Inexact alarms need no special permission and may be deferred by Doze.
suspend fun scheduleWidgetBoundary(context: Context) {
    val manager = context.getSystemService(AlarmManager::class.java)
    val pending = PendingIntent.getBroadcast(context, 40, Intent(context, WidgetUpdateReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val ids = androidx.glance.appwidget.GlanceAppWidgetManager(context).getGlanceIds(ScheduleWidget::class.java)
    if (ids.isEmpty()) { manager.cancel(pending); return }
    val repo = ScheduleRepository(context)
    val all = repo.dao.all()
    val flipped = repo.dao.settings()?.flipped ?: false
    val now = LocalDateTime.now()
    val next = all.groupBy { it.groupName }.values.flatMap { group ->
        val s = scheduleStatus(group, now, flipped)
        listOfNotNull(s.current?.end, s.upcoming.firstOrNull()?.start)
    }.filter { it.isAfter(now) }.minOrNull() ?: now.toLocalDate().plusDays(1).atStartOfDay()
    manager.setAndAllowWhileIdle(AlarmManager.RTC,
        next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pending)
}
