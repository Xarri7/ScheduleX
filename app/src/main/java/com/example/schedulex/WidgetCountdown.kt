package com.example.schedulex

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.compose.ui.unit.dp
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * The launcher's native Chronometer ticks while visible without waking our process every second.
 * A delayed boundary update can leave this counter negative: it deliberately does not pretend the
 * previous lesson is still running. Alarm/worker updates must replace the lesson and countdown base.
 * Chronometer uses MM:SS below one hour, and H:MM:SS above it; the preview matches that convention.
 */
@Composable
fun LiveWidgetCountdown(
    context: Context,
    target: LocalDateTime,
    color: Color,
    fontSize: Float,
    format: String = "%s"
) {
    val zone = ZoneId.systemDefault()
    val now = LocalDateTime.now(zone)
    val remaining = Duration.between(now.atZone(zone).toInstant(), target.atZone(zone).toInstant()).toMillis()
    if (abs(remaining) > Duration.ofDays(14).toMillis()) {
        // A weekly schedule has no live target beyond this horizon. Keep a readable static fallback.
        Text(format.replace("%s", liveCountdownText(target, now)),
            style = TextStyle(color = ColorProvider(color), fontSize = fontSize.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        return
    }
    val views = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
        setChronometerCountDown(R.id.widget_countdown, true)
        setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + remaining, format, true)
        setTextColor(R.id.widget_countdown, color.toArgb())
        setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_SP, fontSize)
    }
    // Some launchers measure the RemoteViews wrapper at the full remaining column height.
    // Reserve only a single line so the caption, bell time and progress stay visible.
    AndroidRemoteViews(views, modifier = GlanceModifier.fillMaxWidth()
        .height((fontSize * context.resources.configuration.fontScale * 1.3f + 1f).dp))
}

/** Display-only version of Android's Chronometer convention for a Compose preview. */
fun liveCountdownText(target: LocalDateTime, now: LocalDateTime): String {
    // Integer division matches Chronometer, including subsecond values around zero.
    val seconds = Duration.between(now, target).toMillis() / 1000
    val magnitude = abs(seconds)
    val body = if (magnitude >= 3600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", magnitude / 3600, magnitude % 3600 / 60, magnitude % 60)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", magnitude / 60, magnitude % 60)
    }
    return if (seconds < 0) "−$body" else body
}
