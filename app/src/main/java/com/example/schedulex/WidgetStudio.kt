package com.example.schedulex

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import androidx.glance.appwidget.*
import androidx.glance.appwidget.state.*
import kotlinx.coroutines.launch

data class WidgetDesign(
    val group: String = "Моя группа", val mode: String = "Smart",
    val background: Long = 0xFF1B2528, val foreground: Long = 0xFFF0F5F1,
    val accent: Long = 0xFF86DCC0, val opacity: Float = 1f, val fontSize: Float = 16f,
    val radius: Float = 24f, val teacher: Boolean = true, val room: Boolean = true,
    val upcoming: Boolean = true, val progress: Boolean = true,
    val autoTheme: Boolean = false, val twelveHour: Boolean = false,
    val dense: Boolean = false, val openStudio: Boolean = false,
    val gradient: Boolean = false,
    val frosted: Boolean = false,
    val frost: Float = .65f,
    val sheen: Float = .55f
) : java.io.Serializable
fun widgetDesign(p: Preferences, group: String = "Моя группа") = WidgetDesign(
    group = p[stringPreferencesKey("group")] ?: group, mode = p[stringPreferencesKey("mode")] ?: "Smart",
    background = p[longPreferencesKey("background")] ?: 0xFF1B2528,
    foreground = p[longPreferencesKey("foreground")] ?: 0xFFF0F5F1,
    accent = p[longPreferencesKey("accent")] ?: 0xFF86DCC0,
    opacity = p[floatPreferencesKey("opacity")] ?: 1f, fontSize = p[floatPreferencesKey("font")] ?: 16f,
    radius = p[floatPreferencesKey("radius")] ?: 24f,
    teacher = p[booleanPreferencesKey("teacher")] ?: true, room = p[booleanPreferencesKey("room")] ?: true,
    upcoming = p[booleanPreferencesKey("upcoming")] ?: true, progress = p[booleanPreferencesKey("progress")] ?: true,
    autoTheme = p[booleanPreferencesKey("autoTheme")] ?: false,
    twelveHour = p[booleanPreferencesKey("twelveHour")] ?: false,
    dense = p[booleanPreferencesKey("dense")] ?: false,
    openStudio = p[booleanPreferencesKey("openStudio")] ?: false,
    gradient = p[booleanPreferencesKey("gradient")] ?: false,
    frosted = p[booleanPreferencesKey("frosted")] ?: false,
    frost = p[floatPreferencesKey("frost")] ?: .65f,
    sheen = p[floatPreferencesKey("sheen")] ?: .55f
)
suspend fun saveWidgetDesign(context: Context, id: androidx.glance.GlanceId, d: WidgetDesign) {
    updateAppWidgetState(context, id) {
        it[stringPreferencesKey("group")] = d.group; it[stringPreferencesKey("mode")] = d.mode
        it[longPreferencesKey("background")] = d.background; it[longPreferencesKey("foreground")] = d.foreground
        it[longPreferencesKey("accent")] = d.accent; it[floatPreferencesKey("opacity")] = d.opacity
        it[floatPreferencesKey("font")] = d.fontSize; it[floatPreferencesKey("radius")] = d.radius
        it[booleanPreferencesKey("teacher")] = d.teacher; it[booleanPreferencesKey("room")] = d.room
        it[booleanPreferencesKey("upcoming")] = d.upcoming; it[booleanPreferencesKey("progress")] = d.progress
        it[booleanPreferencesKey("autoTheme")] = d.autoTheme
        it[booleanPreferencesKey("twelveHour")] = d.twelveHour
        it[booleanPreferencesKey("dense")] = d.dense
        it[booleanPreferencesKey("openStudio")] = d.openStudio
        it[booleanPreferencesKey("gradient")] = d.gradient
        it[booleanPreferencesKey("frosted")] = d.frosted
        it[floatPreferencesKey("frost")] = d.frost
        it[floatPreferencesKey("sheen")] = d.sheen
        it[longPreferencesKey("updated")] = System.currentTimeMillis()
    }
    ScheduleWidget().update(context, id)
}
@Composable
fun WidgetStudio(lessons: List<Lesson>, group: String, accent: Color, flipped: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var ids by remember { mutableStateOf<List<androidx.glance.GlanceId>>(emptyList()) }
    var selected by remember { mutableStateOf<androidx.glance.GlanceId?>(null) }
    var design by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(WidgetDesign(group = group)) }
    var saved by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(design) }
    var loadedId by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(-1) }
    var switchTo by remember { mutableStateOf<androidx.glance.GlanceId?>(null) }
    var notice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var size by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(1) }
    var now by remember { mutableStateOf(java.time.LocalDateTime.now()) }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(false) }
    var beforePin by rememberSaveable { mutableStateOf<IntArray?>(null) }
    val manager = remember(context) { GlanceAppWidgetManager(context) }
    val system = remember(context) { android.appwidget.AppWidgetManager.getInstance(context) }
    val formats = listOf("2 × 2", "4 × 2", "4 × 4")
    val receivers = listOf(ScheduleWidgetReceiver::class.java, WideWidgetReceiver::class.java, LargeWidgetReceiver::class.java)
    fun formatIndex(id: Int): Int {
        val receiver = system.getAppWidgetInfo(id)?.provider?.className
        return receivers.indexOfFirst { it.name == receiver }.let { if (it < 0) 1 else it }
    }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                ids = manager.getGlanceIds(ScheduleWidget::class.java)
                beforePin?.let { previous ->
                    ids.firstOrNull { manager.getAppWidgetId(it) !in previous }?.let { added ->
                        beforePin = null
                        if (design != saved && selected != null) switchTo = added else selected = added
                    }
                }
                if (selected !in ids) selected = ids.firstOrNull { manager.getAppWidgetId(it) == loadedId } ?: ids.firstOrNull()
                kotlinx.coroutines.delay(3000)
            }
        }
    }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                now = java.time.LocalDateTime.now()
                kotlinx.coroutines.delay(1000)
            }
        }
    }
    LaunchedEffect(selected) {
        selected?.let {
            val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(it)
            if (loadedId == widgetId) return@let
            busy = true
            try {
                val stored = widgetDesign(getAppWidgetState(context, androidx.glance.state.PreferencesGlanceStateDefinition, it), group)
                val keepDraft = loadedId == -1 && design != saved
                if (!keepDraft) design = stored
                saved = stored
                size = formatIndex(widgetId)
                notice = if (keepDraft) "Черновик готов к сохранению" else ""
                loadedId = widgetId
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { notice = "Не удалось прочитать настройки" }
            finally { busy = false }
        }
    }
    val dark = isSystemInDarkTheme()
    val bg = if (design.autoTheme) if (dark) Color(0xFF182124) else Color(0xFFF5F7F5) else Color(design.background)
    val fg = if (design.autoTheme) if (dark) Color.White else Color(0xFF172522) else Color(design.foreground)
    val model = remember(lessons, design.group, design.mode, design.upcoming, design.progress, design.twelveHour, now, flipped) {
        widgetPresentation(lessons, design, now, flipped)
    }
    switchTo?.let { target ->
        AlertDialog(onDismissRequest = { switchTo = null }, title = { Text("Переключить виджет?") },
            text = { Text("Несохранённое оформление текущего виджета будет потеряно.") },
            confirmButton = { TextButton(onClick = { selected = target; switchTo = null }) { Text("Переключить") } },
            dismissButton = { TextButton(onClick = { switchTo = null }) { Text("Остаться") } })
    }
    val options = remember(lessons, group) {
        (lessons.map { it.groupName }.distinct().sorted() + teacherAudiences(lessons) + group).distinct()
    }
    val dirty = design != saved
    val colors = MaterialTheme.colorScheme
    val pin = {
        val receiver = android.content.ComponentName(context, receivers[size])
        beforePin = ids.map { manager.getAppWidgetId(it) }.toIntArray()
        notice = if (system.isRequestPinAppWidgetSupported && system.requestPinAppWidget(receiver, null, null))
            "Подтвердите добавление на рабочий стол."
        else "Добавьте ScheduleX через меню виджетов рабочего стола."
    }
    val preview: @Composable () -> Unit = {
        StudioSegments(formats, size) { size = it }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF162E45), Color(0xFF605D96), Color(0xFFE3B2A1))))
            .drawStudioLight(accent).padding(14.dp), contentAlignment = Alignment.Center) {
            // Measure at the full widget size and reduce only the editor footprint.
            Box(Modifier.layout { measurable, constraints ->
                val width = (if (size == 0) 160.dp else 320.dp).roundToPx()
                val height = (if (size == 2) 340.dp else 180.dp).roundToPx()
                val scale = minOf(1f, constraints.maxWidth.toFloat() / width, 218.dp.toPx() / height)
                val child = measurable.measure(Constraints.fixed(width, height))
                layout((width * scale).toInt(), (height * scale).toInt()) {
                    child.placeWithLayer(0, 0) {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = scale
                    }
                }
            }) { ReferenceWidgetPreview(design, model, size, now, bg, fg) }
        }
    }
    BoxWithConstraints(Modifier.widthIn(max = 650.dp).fillMaxSize().padding(horizontal = 18.dp)) {
        val fixed = maxHeight >= (if (size == 2) 630.dp else 580.dp) &&
            androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.4f
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Widget Studio", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                if (selected != null) Box {
                    TextButton(onClick = { choosing = true }, enabled = !busy) {
                        Text("№${manager.getAppWidgetId(selected!!)}  ﹀")
                    }
                    DropdownMenu(choosing, { choosing = false }) {
                        ids.forEach { id ->
                            val number = manager.getAppWidgetId(id)
                            DropdownMenuItem(text = { Text("Виджет №$number   ·   ${formats[formatIndex(number)]}") }, onClick = {
                                choosing = false
                                if (dirty && id != selected) switchTo = id else selected = id
                            })
                        }
                    }
                }
                if (ids.isNotEmpty()) TextButton(onClick = pin, enabled = !busy) { Text("+ Новый") }
            }
            if (fixed) preview()
            if (fixed) StudioSegments(listOf("Фон", "Цвета", "Данные"), section) { section = it }
            key(section, fixed) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!fixed) {
                        preview()
                        StudioSegments(listOf("Фон", "Цвета", "Данные"), section) { section = it }
                    }
                    StudioControls(section, design, options, busy) { design = it; notice = "" }
                }
            }
            if (notice.isNotBlank()) Text(notice, style = MaterialTheme.typography.bodySmall, color = colors.primary)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { design = saved; notice = "" }, enabled = !busy && dirty) { Text("Отменить") }
                if (selected == null) {
                    Button(onClick = pin, modifier = Modifier.weight(1f)) { Text("Добавить ${formats[size]}") }
                } else {
                    Button(enabled = !busy && manager.getAppWidgetId(selected!!) == loadedId, onClick = {
                        val target = selected ?: return@Button
                        val snapshot = design
                        busy = true
                        scope.launch {
                            try {
                                saveWidgetDesign(context, target, snapshot)
                                saved = snapshot
                                notice = "Виджет №$loadedId обновлён"
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (e: Exception) { notice = "Не удалось сохранить оформление" }
                            finally { busy = false }
                        }
                    }, modifier = Modifier.weight(1f)) {
                        Text(if (busy) "Сохраняем…" else if (dirty) "Сохранить" else "Применить")
                    }
                }
            }
        }
    }
}
