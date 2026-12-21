package com.example.schedulex

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import androidx.work.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class ScheduleWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = ScheduleRepository(context)
        repo.initialize()
        val defaultGroup = ProductPreferenceStore(context).flow.first().group
        val initial = repo.dao.all()
        val initialSettings = repo.dao.settings() ?: Settings()
        val lessonFlow = repo.dao.observe()
        val settingsFlow = repo.dao.observeSettings().map { it ?: Settings() }
        provideContent {
            val lessons by lessonFlow.collectAsState(initial)
            val settings by settingsFlow.collectAsState(initialSettings)
            val revision = currentState<Preferences>()[longPreferencesKey("updated")] ?: 0L
            val now = remember(revision, lessons, settings) { LocalDateTime.now() }
            val design = widgetDesign(currentState<Preferences>(), defaultGroup)
            val model = widgetPresentation(lessons, design, now, settings.flipped)
            val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val bg = (if (design.autoTheme) if (dark) Color(0xFF182124) else Color(0xFFF5F7F5) else Color(design.background)).copy(alpha = design.opacity)
            val foreground = if (design.autoTheme) if (dark) Color.White else Color(0xFF172522) else Color(design.foreground)
            val fg = ColorProvider(foreground)
            val accent = ColorProvider(Color(design.accent))
            val size = LocalSize.current
            val wide = size.width >= 250.dp
            val tall = size.height >= 250.dp
            val intent = android.content.Intent(context, MainActivity::class.java).putExtra("studio", design.openStudio)
            val background = when {
                design.frosted -> {
                    val glass = remember(bg, design.accent, design.opacity, size, design.radius, design.frost, design.sheen) {
                        frostedWidgetBackground(bg, Color(design.accent), design.opacity, size.width.value, size.height.value, design.radius, design.frost, design.sheen)
                    }
                    GlanceModifier.background(ImageProvider(glass))
                }
                design.gradient -> GlanceModifier.background(ImageProvider(remember(bg, design.accent) { widgetGradient(bg, Color(design.accent), design.opacity) }))
                else -> GlanceModifier.background(bg)
            }
            Row(GlanceModifier.fillMaxSize().then(background).appWidgetBackground().cornerRadius(design.radius.dp)
                .clickable(actionStartActivity(intent)).padding(if (wide) 14.dp else 10.dp)) {
                Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(model.label.uppercase(), modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        Box(GlanceModifier.size(24.dp).clickable(actionRunCallback<RefreshWidgetAction>()), contentAlignment = Alignment.Center) {
                            Text("↻", style = TextStyle(color = accent, fontSize = 18.sp))
                        }
                    }
                    Spacer(GlanceModifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (wide && design.mode != "Minimal") {
                            Box(GlanceModifier.size(30.dp).background(Color(design.accent).copy(alpha=.18f)).cornerRadius(10.dp), contentAlignment = Alignment.Center) {
                                Text(subjectSymbol(model.focus?.lesson?.title ?: ""), style = TextStyle(color = fg, fontSize = 17.sp, fontWeight = FontWeight.Bold))
                            }
                            Spacer(GlanceModifier.width(8.dp))
                        }
                        Column(GlanceModifier.defaultWeight()) {
                            Text(model.focus?.lesson?.widgetTitle(design.group) ?: audienceLabel(design.group), style = TextStyle(color = fg, fontSize = design.fontSize.coerceAtMost(if (tall) 24f else 16f).sp, fontWeight = FontWeight.Bold), maxLines = 2)
                            if (design.room && model.focus != null) Text("каб. ${model.focus.lesson.room.ifBlank { "—" }}", style = TextStyle(color = fg, fontSize = 10.sp), maxLines = 1)
                        }
                    }
                    if (design.teacher && tall && model.focus?.lesson?.teacher?.isNotBlank() == true) {
                        Spacer(GlanceModifier.height(6.dp))
                        Text(model.focus.lesson.teacher, style = TextStyle(color = fg, fontSize = 11.sp), maxLines = 2)
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    val primaryIsTimer = model.countdownTarget != null && model.primaryValue == model.countdown.substringAfter(" · ")
                    // Glance supports at most ten direct children per Column.
                    Column(GlanceModifier.fillMaxWidth()) {
                        if (primaryIsTimer) LiveWidgetCountdown(context, model.countdownTarget!!, foreground, if (wide) 22f else 18f)
                        else if (model.focus != null) Text(model.primaryValue, style = TextStyle(color = fg, fontSize = if (model.primaryValue.length > 13) 15.sp else if (wide) 22.sp else 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        if (model.primaryCaption.isNotBlank()) Text(model.primaryCaption, style = TextStyle(color = accent, fontSize = 11.sp), maxLines = 1)
                        if (!primaryIsTimer && model.countdownTarget != null) {
                            LiveWidgetCountdown(context, model.countdownTarget, foreground, 10f, model.countdown.substringBefore(" · ") + " · %s")
                        } else if (model.bellTime.isNotBlank() && size.height >= 155.dp) {
                            Text(model.bellTime, style = TextStyle(color = fg, fontSize = 10.sp), maxLines = 1)
                        }
                        if (model.progress != null) {
                            Spacer(GlanceModifier.height(5.dp))
                            LinearProgressIndicator(progress = model.progress, modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                                color = accent, backgroundColor = ColorProvider(foreground.copy(alpha = .16f)))
                        }
                        if (wide && tall && model.total > 0) {
                            Spacer(GlanceModifier.height(8.dp))
                            Text("Пар: ${model.completed}/${model.total} · ${model.dateLabel}", style = TextStyle(color = accent, fontSize = 9.sp), maxLines = 1)
                        }
                    }
                }
                if (wide && design.mode != "Minimal" && model.rows.isNotEmpty()) {
                    Spacer(GlanceModifier.width(12.dp))
                    Column(GlanceModifier.width((size.width.value * .38f).dp).fillMaxHeight()
                        .background(foreground.copy(alpha=if (design.frosted) .055f else .09f)).cornerRadius(18.dp).padding(10.dp)) {
                        Text(if (design.mode == "Full Day") "ВЕСЬ ДЕНЬ" else if (design.mode == "Timeline") "ЛИНИЯ ДНЯ" else "ДАЛЕЕ",
                            style = TextStyle(color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        if (tall) {
                            androidx.glance.appwidget.lazy.LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                                items(model.rows.size) { index -> ReferenceLessonRow(model.rows[index], design, fg, now) }
                            }
                        } else {
                            model.rows.take(if (size.height >= 155.dp) 3 else 2).forEach { ReferenceLessonRow(it, design, fg, now) }
                        }
                    }
                }
            }
        }
    }
    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        val views = RemoteViews(context.packageName, android.R.layout.simple_list_item_1)
        views.setTextViewText(android.R.id.text1, "ScheduleX: откройте приложение")
        views.setOnClickPendingIntent(android.R.id.text1, android.app.PendingIntent.getActivity(context, 0,
            android.content.Intent(context, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT))
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, views)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        refreshWidgets(context)
    }
}

@Composable
private fun ReferenceLessonRow(item: Occurrence, design: WidgetDesign, fg: ColorProvider, now: LocalDateTime) {
    Column(GlanceModifier.fillMaxWidth().padding(top = if (design.dense) 5.dp else 8.dp)) {
        Text(item.lesson.widgetTitle(design.group), style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        val day = when (item.date) { now.toLocalDate() -> ""; now.toLocalDate().plusDays(1) -> "Завтра "; else -> item.date.format(DateTimeFormatter.ofPattern("dd.MM")) + " " }
        Text(day + widgetClock(item.lesson.start, design.twelveHour) + if (design.room) " · ${item.lesson.room.ifBlank { "—" }}" else "",
            style = TextStyle(color = fg, fontSize = 9.sp), maxLines = 1)
    }
}

open class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateReceiver().onReceive(context, android.content.Intent())
    }
}
private fun widgetGradient(bg: Color, accent: Color, opacity: Float): android.graphics.Bitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(320,320,android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(bg.toArgb())
    val paint = android.graphics.Paint().apply {
        shader = android.graphics.LinearGradient(0f,0f,320f,320f,
            accent.copy(alpha=.15f * opacity).toArgb(), android.graphics.Color.TRANSPARENT, android.graphics.Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f,0f,320f,320f,paint)
    return bitmap
}
class WideWidgetReceiver : ScheduleWidgetReceiver()
class LargeWidgetReceiver : ScheduleWidgetReceiver()

fun scheduleWidgetWork(context: Context) {
    WorkManager.getInstance(context).enqueueUniquePeriodicWork("schedule-widget", ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<WidgetWorker>(15, TimeUnit.MINUTES).build())
}
suspend fun refreshWidgets(context: Context) {
    for (id in GlanceAppWidgetManager(context).getGlanceIds(ScheduleWidget::class.java)) {
        updateAppWidgetState(context, id) { it[longPreferencesKey("updated")] = System.currentTimeMillis() }
        ScheduleWidget().update(context, id)
    }
    scheduleWidgetBoundary(context)
}
class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        refreshWidgets(applicationContext); Result.success()
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (_: Exception) { Result.retry() }
}
