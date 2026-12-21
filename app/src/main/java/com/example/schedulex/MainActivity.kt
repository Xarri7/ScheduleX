package com.example.schedulex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Duration
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ProductApp(startInStudio = intent.getBooleanExtra("studio", false)) }
    }
}

@Composable
fun ScheduleApp(vm: ScheduleViewModel = viewModel()) {
    val lessons by vm.lessons.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var day by rememberSaveable { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var parity by rememberSaveable { mutableIntStateOf(0) }
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) { now = LocalDateTime.now(); delay(1000) }
        }
    }
    val dark = when (settings.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val colors = if (dark) darkColorScheme(primary = Color(0xFFB9B0FF), background = Color(0xFF101116), surface = Color(0xFF1C1D25))
        else lightColorScheme(primary = Color(0xFF6053CF), background = Color(0xFFF6F6FA), surface = Color.White)
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::export) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::import) }
    MaterialTheme(colorScheme = colors, shapes = Shapes(medium = RoundedCornerShape(24.dp), large = RoundedCornerShape(28.dp))) {
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(message, editId) { if (editId == null) message?.let { snackbar.showSnackbar(it); vm.message.value = null } }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(tab == 0, { tab = 0 }, icon = { Text("◷", fontSize = 24.sp) }, label = { Text("Расписание") })
                    NavigationBarItem(tab == 1, { tab = 1 }, icon = { Text("☷", fontSize = 24.sp) }, label = { Text("Настройки") })
                }
            },
            floatingActionButton = { if (tab == 0 && ready) ExtendedFloatingActionButton(onClick = { editId = 0L }) { Text("+  Добавить пару") } }
        ) { padding ->
            AnimatedContent(tab, label = "screen") { page ->
                if (page == 0) {
                    val status = scheduleStatus(lessons, now, settings.flipped)
                    val selectedParity = if (parity == 0) weekParity(now.toLocalDate(), settings.flipped) else parity
                    val filtered = lessons.filter { it.day == day && (it.parity == 0 || it.parity == selectedParity) }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(300.dp),
                        modifier = Modifier.fillMaxSize().consumeWindowInsets(padding),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 16.dp, bottom = padding.calculateBottomPadding() + 100.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Text("ScheduleX", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                                Text(now.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", java.util.Locale("ru"))),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { StatusCard(status, now) }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    dayNames.forEachIndexed { i, name -> FilterChip(selected = day == i + 1, onClick = { day = i + 1 }, label = { Text(name) }) }
                                }
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Текущая неделя", "Нечётная", "Чётная").forEachIndexed { i, name ->
                                        FilterChip(parity == i, { parity = i }, label = { Text(name) })
                                    }
                                }
                                Text(fullDays[day - 1], style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                                Text("${filtered.size} занятий • ${if (selectedParity == 1) "нечётная" else "чётная"} неделя", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (!ready) item { CircularProgressIndicator() }
                        else if (filtered.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(28.dp)) {
                                Text("Время для себя", style = MaterialTheme.typography.titleLarge)
                                Text("На этот день занятий нет. Можно отдохнуть или добавить новую пару.", modifier = Modifier.padding(top = 8.dp))
                            } }
                        }
                        items(filtered, key = { it.id }) { lesson ->
                            Card(onClick = { editId = lesson.id }, modifier = Modifier.fillMaxWidth().animateContentSize(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${clock(lesson.start)} — ${clock(lesson.end)}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                    Text(lesson.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                    if (lesson.teacher.isNotBlank()) Text(lesson.teacher, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Кабинет ${lesson.room.ifBlank { "—" }}", style = MaterialTheme.typography.bodyMedium)
                                    Text(if (lesson.parity == 0) "Каждую неделю" else if (lesson.parity == 1) "Нечётная неделя" else "Чётная неделя", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Text("Настройки", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                        Text("Ваш ритм. Ваш стиль.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SettingChoices("Тема приложения", settings.theme) { vm.changeSettings(settings.copy(theme = it)) }
                        SettingChoices("Тема всех виджетов", settings.widgetTheme) { vm.changeSettings(settings.copy(widgetTheme = it)) }
                        Card { Column(Modifier.padding(20.dp)) {
                            Text("Учебная неделя", style = MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Поменять чётность местами", Modifier.weight(1f))
                                Switch(settings.flipped, { vm.changeSettings(settings.copy(flipped = it)) })
                            }
                            Text("По умолчанию используется номер недели ISO. Сейчас: ${if (weekParity(now.toLocalDate(), settings.flipped) == 1) "нечётная" else "чётная"}.",
                                style = MaterialTheme.typography.bodySmall)
                        } }
                        Text("Перенос расписания", style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = { export.launch("ScheduleX.json") }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Экспортировать JSON") }
                        OutlinedButton(onClick = { import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Импортировать JSON") }
                        Text("Виджет рабочего стола", style = MaterialTheme.typography.titleLarge)
                        Text("Зажмите свободное место на рабочем столе → Виджеты → ScheduleX. Доступны 2×2, 4×2 и 4×4; размер можно менять.")
                        Text("Фоновое обновление — примерно каждые 15 минут и после изменений. Android и энергосбережение HyperOS могут задерживать обновления. Для более регулярного обновления разрешите автозапуск и снимите ограничения батареи для ScheduleX.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Все данные хранятся на устройстве. Интернет, Root и Shizuku не требуются.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        editId?.let { id ->
            val lesson = lessons.firstOrNull { it.id == id } ?: Lesson(title = "", day = day, parity = parity)
            LessonEditor(lesson, message, { editId = null; vm.message.value = null }, { vm.message.value = null; vm.save(it) { editId = null } }, { vm.delete(id); editId = null })
        }
        pending?.let { data ->
            AlertDialog(onDismissRequest = { vm.pendingImport.value = null }, title = { Text("Заменить расписание?") },
                text = { Text("Будет загружено ${data.first.size} занятий. Текущее расписание будет заменено. При необходимости сначала экспортируйте его.") },
                confirmButton = { TextButton(onClick = vm::confirmImport) { Text("Импортировать") } },
                dismissButton = { TextButton(onClick = { vm.pendingImport.value = null }) { Text("Отмена") } })
        }
    }
}

@Composable
private fun StatusCard(status: ScheduleStatus, now: LocalDateTime) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(status.label.uppercase(), style = MaterialTheme.typography.labelLarge)
            val focus = status.focus
            Text(focus?.lesson?.title ?: "Планы пока свободны", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            focus?.let {
                Text("${it.date.format(DateTimeFormatter.ofPattern("dd.MM"))}  •  ${clock(it.lesson.start)} — ${clock(it.lesson.end)}  •  каб. ${it.lesson.room.ifBlank { "—" }}")
                val target = if (status.current != null) it.end else it.start
                Text(remaining(target, now), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Light)
                Text(if (status.current != null) "до конца занятия" else "до начала занятия", style = MaterialTheme.typography.bodySmall)
                status.current?.let { current ->
                    val progress = (Duration.between(current.start, now).seconds.toFloat() / Duration.between(current.start, current.end).seconds).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
@Composable
private fun SettingChoices(title: String, selected: Int, change: (Int) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Системная", "Светлая", "Тёмная").forEachIndexed { i, text ->
                FilterChip(selected == i, { change(i) }, label = { Text(text) })
            }
        }
    }
}
@Composable
internal fun LessonEditor(lesson: Lesson, saveError: String?, close: () -> Unit, save: (Lesson) -> Unit, delete: () -> Unit) {
    var title by rememberSaveable(lesson.id) { mutableStateOf(lesson.title) }
    var teacher by rememberSaveable(lesson.id) { mutableStateOf(lesson.teacher) }
    var room by rememberSaveable(lesson.id) { mutableStateOf(lesson.room) }
    var start by rememberSaveable(lesson.id) { mutableStateOf(clock(lesson.start)) }
    var end by rememberSaveable(lesson.id) { mutableStateOf(clock(lesson.end)) }
    var day by rememberSaveable(lesson.id) { mutableIntStateOf(lesson.day) }
    var parity by rememberSaveable(lesson.id) { mutableIntStateOf(lesson.parity) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text(if (lesson.id == 0L) "Новая пара" else "Редактировать пару") },
        text = {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it.take(120) }, label = { Text("Предмет") }, singleLine = true)
                OutlinedTextField(teacher, { teacher = it.take(120) }, label = { Text("Преподаватель") }, singleLine = true)
                OutlinedTextField(room, { room = it.take(60) }, label = { Text("Кабинет") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(start, { start = it.take(5) }, label = { Text("Начало") }, placeholder = { Text("09:00") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(end, { end = it.take(5) }, label = { Text("Конец") }, placeholder = { Text("10:30") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Text("День недели")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayNames.forEachIndexed { i, name -> FilterChip(day == i + 1, { day = i + 1 }, label = { Text(name) }) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Каждая", "Нечётная", "Чётная").forEachIndexed { i, name -> FilterChip(parity == i, { parity = i }, label = { Text(name) }) }
                }
                (error ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (lesson.id != 0L) TextButton(onClick = { deleting = true }) { Text("Удалить пару", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = {
            val s = parseClock(start); val e = parseClock(end)
            if (title.isBlank() || s == null || e == null || e <= s) error = "Укажите предмет и время ЧЧ:ММ. Конец должен быть позже начала."
            else save(lesson.copy(title = title.trim(), teacher = teacher.trim(), room = room.trim(), day = day, start = s, end = e, parity = parity))
        }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = close) { Text("Отмена") } })
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Удалить пару?") },
        text = { Text(lesson.title) }, confirmButton = { TextButton(onClick = delete) { Text("Удалить") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Отмена") } })
}
