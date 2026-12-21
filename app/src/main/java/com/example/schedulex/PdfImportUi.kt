package com.example.schedulex

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable fun PdfImportPanel(vm: ScheduleViewModel) {
    val draft by vm.pdfDraft.collectAsStateWithLifecycle()
    val busy by vm.pdfBusy.collectAsStateWithLifecycle()
    val all by vm.lessons.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var group by rememberSaveable(draft?.hash) {
        mutableStateOf(draft?.groups?.firstOrNull { it == "Д 25К" } ?: draft?.groups?.firstOrNull().orEmpty())
    }
    var showDetails by rememberSaveable(draft?.hash) { mutableStateOf(false) }
    var teacherMode by rememberSaveable(draft?.hash) { mutableStateOf(false) }
    var acknowledged by rememberSaveable(draft?.hash, group) { mutableStateOf(false) }
    val saving by vm.pdfSaving.collectAsStateWithLifecycle()
    var editIndex by remember { mutableStateOf<Int?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importPdf) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Импорт PDF колледжа", fontSize = 22.sp)
        Text("Текст и границы ячеек анализируются на устройстве. Сначала проверьте результат.", fontSize = 13.sp)
        Button(onClick = { picker.launch(arrayOf("application/pdf")) }, enabled = !busy && !saving) { Text(if (busy) "Анализ документа…" else "Выбрать PDF") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        draft?.let { d ->
            val teachers = remember(d.lessons) { teacherAudiences(d.lessons) }
            val selectedRows = remember(d.lessons, group) { d.lessons.withIndex().filter { it.value.belongsTo(group) } }
            Text("Неделя с ${d.week}  ·  ${d.groups.size} групп", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!teacherMode, { if (teacherMode) { teacherMode = false; group = d.groups.firstOrNull { it == "Д 25К" } ?: d.groups.firstOrNull().orEmpty() } }, enabled = !saving, label = { Text("Студент") })
                FilterChip(teacherMode, { if (!teacherMode) { teacherMode = true; group = teachers.firstOrNull().orEmpty() } }, enabled = !saving && teachers.isNotEmpty(), label = { Text("Преподаватель") })
            }
            if (teacherMode) Text("Будут сохранены все группы документа за эту неделю. Проверьте изменения; другие недели сохраняются.", fontSize = 13.sp)
            ProfilePicker(if (teacherMode) teachers else d.groups, group, !saving) { group = it }
            val (dates, details) = d.warnings.partition { it.startsWith("Блок ") || it.startsWith("Больше семи") }
            if (dates.isNotEmpty()) Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Проверьте даты", style = MaterialTheme.typography.titleSmall)
                    dates.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (details.isNotEmpty()) {
                TextButton(onClick = { showDetails = !showDetails }) {
                    Text(if (showDetails) "Скрыть замечания" else "Замечания по документу · ${details.size}  ↓")
                }
                if (showDetails) Column(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    details.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            val pending = remember(d, history, group) {
                d.lessons.map { it.groupName }.toSet().filter { name ->
                    (teacherMode || name == group) && history.none { it.key == "${d.hash}|$name|${d.week}" }
                }.toSet()
            }
            val incoming = remember(d, pending) { d.lessons.filter { it.groupName in pending }.map { it.copy(id = 0) }.toSet() }
            val old = remember(all, pending, d.week) { all.filter { it.groupName in pending && it.weekStart == d.week }.map { it.copy(id = 0) }.toSet() }
            val added = (incoming - old).size
            val removed = (old - incoming).size
            if (selectedRows.isEmpty()) Text("Для этого профиля нет занятий. Выберите другой.")
            else if (pending.isEmpty()) Text("Это расписание уже сохранено. Открыть его можно в разделе «Профили».")
            else {
                val count = remember(d.lessons, group) {
                    val monday = java.time.LocalDate.parse(d.week)
                    audienceLessons(d.lessons, group).groupBy { it.day }.entries.sumOf { (day, slots) ->
                        dailyPairs(slots.sortedBy { it.start }, monday.plusDays(day - 1L)).size
                    }
                }
                Text("Пар за неделю — $count" + if (teacherMode) "  ·  Групп к сохранению — ${pending.size}" else "")
            }
            Text("Записи в файле · новых или изменённых — $added, удалённых или заменённых — $removed")
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                selectedRows.forEach { (index, lesson) ->
                    Surface(onClick = { editIndex = index }, enabled = !saving, shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .4f), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${dayNames[lesson.day-1]}  ${clock(lesson.start)}–${clock(lesson.end)}")
                            Text(lesson.title); Text("${lesson.groupName} • ${lesson.teacher} • ${lesson.room}", fontSize = 12.sp)
                        }
                    }
                }
            }
            Text("Для проверки показаны отдельные уроки. Нажмите на урок, чтобы исправить его.", fontSize = 13.sp)
            Row { Checkbox(acknowledged, { acknowledged = it }, enabled = !saving); Text("Проверены группа, занятия и даты. Подтверждаю предупреждения.") }
            Button(onClick = { vm.acceptPdf(group) }, enabled = !saving && acknowledged && incoming.isNotEmpty() && selectedRows.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(if (saving) "Сохраняем…" else if (teacherMode) "Сохранить неделю всех групп" else "Сохранить неделю группы")
            }
            TextButton(onClick = { vm.pdfDraft.value = null }, enabled = !saving) { Text("Отменить импорт") }
        }
        if (history.isNotEmpty()) {
            Text("История импортов", fontSize = 18.sp)
            history.take(10).forEach { Text("${it.groupName} • неделя ${it.week}", fontSize = 13.sp) }
        }
    }
    editIndex?.let { index -> draft?.lessons?.getOrNull(index)?.let { lesson ->
        LessonEditor(lesson, null, { editIndex = null }, { revised ->
            vm.pdfDraft.value = draft!!.copy(lessons = draft!!.lessons.toMutableList().apply { set(index,revised) })
            acknowledged = false
            editIndex = null
        }, { vm.pdfDraft.value = draft!!.copy(lessons = draft!!.lessons.filterIndexed { i,_ -> i != index }); acknowledged = false; editIndex = null })
    } }
}
