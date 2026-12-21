package com.example.schedulex

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

internal fun Modifier.drawStudioLight(accent: Color) = drawWithCache {
    val glow = Brush.radialGradient(listOf(accent.copy(alpha = .86f), Color.Transparent),
        center = Offset(size.width * .08f, size.height * .88f), radius = size.maxDimension * .65f)
    val ribbon = Brush.linearGradient(listOf(Color.White.copy(alpha = .26f), Color.Transparent),
        Offset(size.width * .56f, 0f), Offset(size.width * .85f, size.height))
    onDrawBehind {
        drawRect(glow)
        drawCircle(ribbon, size.width * .64f, Offset(size.width, size.height * 1.28f))
    }
}

@Composable
internal fun StudioSegments(names: List<String>, selected: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(colors.onSurface.copy(alpha = .055f)).padding(4.dp)) {
        names.forEachIndexed { index, name ->
            val active = selected == index
            val fill by animateColorAsState(if (active) colors.surface else Color.Transparent, label = "selection")
            Box(Modifier.weight(1f).clip(CircleShape).background(fill).clickable { select(index) }
                .heightIn(min = 38.dp).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                Text(name, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) colors.primary else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun StudioControls(section: Int, d: WidgetDesign, options: List<String>, busy: Boolean, change: (WidgetDesign) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(26.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (section) {
            0 -> {
                val material = if (d.frosted) 2 else if (d.gradient) 1 else 0
                StudioSegments(listOf("Сплошной", "Градиент", "Стекло"), material) {
                    change(d.copy(frosted = it == 2, gradient = it == 1))
                }
                if (d.frosted) {
                    Text("Матовое стекло", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    StudioSlider("Матовость", d.frost) { change(d.copy(frost = it)) }
                    StudioSlider("Блик", d.sheen) { change(d.copy(sheen = it)) }
                }
                StudioSlider("Непрозрачность", d.opacity, .15f..1f) { change(d.copy(opacity = it)) }
                StudioSlider("Скругление", d.radius, 0f..32f, "dp") { change(d.copy(radius = it)) }
                Text(if (d.frosted) "Стекло пропускает цвет обоев. Лаунчер не размывает их за виджетом."
                    else "Размеры сверху меняют предпросмотр. Размер на рабочем столе задаёт лаунчер.",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            1 -> {
                StudioToggle("Системная тема", d.autoTheme) { change(d.copy(autoTheme = it)) }
                if (!d.autoTheme) {
                    val background = Color(d.background).luminance()
                    val foreground = Color(d.foreground).luminance()
                    if ((maxOf(background, foreground) + .05f) / (minOf(background, foreground) + .05f) < 4.5f) {
                        Surface(shape = RoundedCornerShape(16.dp), color = colors.secondaryContainer) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text("Текст сливается с фоном", style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = {
                                    change(if (background > .18f) d.copy(foreground = 0xFF101618, accent = 0xFF17564A)
                                        else d.copy(foreground = 0xFFFFFFFF, accent = 0xFF9EECD5))
                                }) { Text("Подобрать текст и акцент") }
                            }
                        }
                    }
                    StudioColor("Фон", d.background, listOf(0xFF1B2528, 0xFFF2F4F1, 0xFF272238, 0xFF000000, 0xFF253B50, 0xFF765020)) { change(d.copy(background = it)) }
                    StudioColor("Текст", d.foreground, listOf(0xFFF0F5F1, 0xFF202828, 0xFFFFE8C8, 0xFFCDDFFF)) { change(d.copy(foreground = it)) }
                }
                StudioColor("Акцент", d.accent, listOf(0xFF86DCC0, 0xFFBBA8FF, 0xFFF1BD86, 0xFF91C8ED, 0xFF256B5B)) { change(d.copy(accent = it)) }
                StudioSlider("Размер названия", d.fontSize, 12f..24f, "sp") { change(d.copy(fontSize = it)) }
                Text("На низком виджете название ограничено 16 sp.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            else -> {
                ProfilePicker(options, d.group, !busy) { change(d.copy(group = it)) }
                var expanded by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Режим · ${widgetModes[d.mode] ?: d.mode}  ▾")
                    }
                    DropdownMenu(expanded, { expanded = false }) {
                        widgetModes.forEach { (mode, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { change(d.copy(mode = mode)); expanded = false })
                        }
                    }
                }
                StudioToggle("Кабинет", d.room) { change(d.copy(room = it)) }
                StudioToggle("Преподаватель в высоком виджете", d.teacher) { change(d.copy(teacher = it)) }
                if (d.mode !in listOf("Minimal", "Full Day", "Timeline")) {
                    StudioToggle("Следующие пары", d.upcoming) { change(d.copy(upcoming = it)) }
                }
                StudioToggle("Прогресс пары", d.progress) { change(d.copy(progress = it)) }
                StudioToggle("Компактный список", d.dense) { change(d.copy(dense = it)) }
                StudioToggle("12-часовое время", d.twelveHour) { change(d.copy(twelveHour = it)) }
                StudioToggle("По нажатию открывать редактор", d.openStudio) { change(d.copy(openStudio = it)) }
                Text("Если после звонка таймер ушёл в минус, нажмите ↻ на виджете.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StudioToggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!value) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(value, onCheckedChange = null)
    }
}

@Composable
private fun StudioSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float> = 0f..1f,
                         unit: String = "%", change: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(if (unit == "%") "${(value * 100).roundToInt()}%" else "${value.roundToInt()} $unit",
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        Slider(value, { change(if (unit == "%") (it * 100).roundToInt() / 100f else it.roundToInt().toFloat()) },
            modifier = Modifier.semantics { contentDescription = label }, valueRange = range)
    }
}

@Composable
private fun StudioColor(label: String, selected: Long, choices: List<Long>, change: (Long) -> Unit) {
    val hex = "%06X".format(selected and 0xFFFFFF)
    var dialog by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium)
        TextButton(onClick = { dialog = true }) { Text("#$hex  ›") }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (choices + selected).distinct().forEach { value ->
            val color = Color(value)
            Box(Modifier.size(46.dp).clip(CircleShape)
                .semantics { contentDescription = "$label #%06X".format(value and 0xFFFFFF) }
                .clickable { change(value) }
                .then(if (value == selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                .padding(5.dp).background(color, CircleShape).border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .15f), CircleShape),
                contentAlignment = Alignment.Center) {
                if (value == selected) Text("✓", color = if (color.luminance() > .4f) Color.Black else Color.White)
            }
        }
    }
    if (dialog) {
        var text by rememberSaveable(selected) { mutableStateOf(hex) }
        val valid = text.matches(Regex("[0-9a-fA-F]{6}"))
        AlertDialog(onDismissRequest = { dialog = false }, title = { Text("$label · HEX") },
            text = { OutlinedTextField(text, { text = it.trim().removePrefix("#").take(6) }, singleLine = true,
                prefix = { Text("#") }, isError = !valid, label = { Text("Код цвета") }) },
            confirmButton = { TextButton(enabled = valid, onClick = { change(0xFF000000 or text.toLong(16)); dialog = false }) { Text("Применить") } },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text("Отмена") } })
    }
}
