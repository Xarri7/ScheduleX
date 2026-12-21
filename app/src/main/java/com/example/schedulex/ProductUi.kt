package com.example.schedulex

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
fun ProductApp(vm: ScheduleViewModel = viewModel(), startInStudio: Boolean = false) {
    val all by vm.lessons.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val error by vm.message.collectAsStateWithLifecycle()
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    val accent = Color(prefs.accent)
    val dark = settings.theme == 2 || (settings.theme == 0 && isSystemInDarkTheme())
    val palette = productColorScheme(settings, prefs)
    val background = palette.background
    var screen by rememberSaveable { mutableIntStateOf(if (startInStudio) 2 else 0) }
    var selectedDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var editor by rememberSaveable { mutableStateOf<Long?>(null) }
    var chooseLesson by rememberSaveable { mutableStateOf<Long?>(null) }
    fun editPair(pair: Occurrence) {
        if (isTeacherAudience(prefs.group)) return
        if (pair.second == null) editor = pair.lesson.id else chooseLesson = pair.lesson.id
    }
    var query by rememberSaveable { mutableStateOf("") }
    var browseTeachers by rememberSaveable(prefs.group) { mutableStateOf(isTeacherAudience(prefs.group)) }
    val teacherMode = isTeacherAudience(prefs.group)
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
        while (true) { now = LocalDateTime.now(); delay(1000) }
    } }
    val haptic = LocalHapticFeedback.current
    fun navigate(value: Int) { if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); screen = value }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::export) }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::import) }
    val date = LocalDate.parse(selectedDate)
    val lessons = remember(all, prefs.group) { audienceLessons(all, prefs.group) }
    val nearestDate = remember(lessons, now.toLocalDate()) {
        lessons.mapNotNull { lesson ->
            runCatching { LocalDate.parse(lesson.weekStart).plusDays(lesson.day - 1L) }.getOrNull()
        }.minByOrNull { kotlin.math.abs(it.toEpochDay() - now.toLocalDate().toEpochDay()) }
    }
    val actual = remember(lessons, date, settings.flipped) { dailyPairs(lessonsForDate(lessons, date, settings.flipped), date) }
    val status = scheduleStatus(lessons, now, settings.flipped)
    val today = status.pairs.filter { it.date == now.toLocalDate() }
    MaterialTheme(colorScheme = palette, typography = Typography(), shapes = Shapes(large = RoundedCornerShape(30.dp))) {
        val view = LocalView.current
        SideEffect { (view.context as? android.app.Activity)?.window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
            }
        } }
        val snack = remember { SnackbarHostState() }
        val studioState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        LaunchedEffect(error, editor) { if (editor == null) error?.let { snack.showSnackbar(it); vm.message.value = null } }
        Scaffold(containerColor = background, snackbarHost = { SnackbarHost(snack) }, bottomBar = {
            Row(Modifier.navigationBarsPadding().padding(horizontal = 22.dp, vertical = 10.dp).fillMaxWidth()
                .clip(RoundedCornerShape(30.dp)).background(palette.surface.copy(alpha = .95f)).border(1.dp, palette.onSurface.copy(alpha = .07f), RoundedCornerShape(30.dp)).padding(6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("День", "Профили", "Виджеты", "Настройки").forEachIndexed { index, title ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (screen == index) accent.copy(alpha = .18f) else Color.Transparent)
                        .clickable { navigate(index) }.padding(vertical = 17.dp), contentAlignment = Alignment.Center) {
                        Text(title, fontSize = 12.sp, fontWeight = if (screen == index) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }) { inset ->
            AnimatedContent(screen, transitionSpec = {
                if (prefs.animations) (fadeIn(tween(220)) + slideInHorizontally(spring(stiffness = Spring.StiffnessLow)) { it / 12 })
                    .togetherWith(fadeOut(tween(120)))
                else EnterTransition.None.togetherWith(ExitTransition.None)
            }, label = "destination") { destination ->
                if (destination == 2) {
                    studioState.SaveableStateProvider("widgetStudio") {
                        Box(Modifier.fillMaxSize().padding(inset).consumeWindowInsets(inset).imePadding(), contentAlignment = Alignment.TopCenter) {
                            WidgetStudio(all, prefs.group, accent, settings.flipped)
                        }
                    }
                    return@AnimatedContent
                }
                LazyColumn(Modifier.padding(inset).consumeWindowInsets(inset).imePadding().fillMaxHeight().widthIn(max = 840.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("SCHEDULE / X", letterSpacing = 3.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.onSurfaceVariant)
                                Text(listOf("Твой учебный день", "Выбери расписание", "Widget Studio", "Личное пространство")[destination],
                                    fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            }
                        }
                    }
                    when (destination) {
                        0 -> {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(now.format(DateTimeFormatter.ofPattern("d MMMM • EEEE", java.util.Locale.forLanguageTag("ru"))), fontSize = 13.sp)
                                    Surface(onClick = { navigate(1) }, shape = RoundedCornerShape(16.dp), color = accent.copy(alpha = .16f)) {
                                        Text(audienceLabel(prefs.group) + " ↗", modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                    }
                                }
                            }
                            item {
                                if (status.focus == null && today.isEmpty() && nearestDate != null &&
                                    lessons.none { it.weekStart.isBlank() || it.weekStart == now.toLocalDate().with(DayOfWeek.MONDAY).toString() }) {
                                    Surface(shape = RoundedCornerShape(28.dp), color = accent.copy(alpha = .14f)) {
                                        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("На эту неделю данных нет", style = MaterialTheme.typography.titleLarge)
                                            Text("Можно открыть ближайший день из расписания или загрузить новый PDF.", style = MaterialTheme.typography.bodyMedium)
                                            Button(onClick = { selectedDate = nearestDate.toString() }) {
                                                Text("Открыть " + nearestDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
                                            }
                                        }
                                    }
                                } else LiveHero(status, now, accent, dark, prefs.animations, teacherMode)
                            }
                            status.followingPairs.firstOrNull()?.let { next ->
                                item {
                                    Surface(shape = RoundedCornerShape(24.dp), color = palette.surface, onClick = {
                                        selectedDate = next.date.toString(); editPair(next)
                                    }) {
                                        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            Text(clock(next.lesson.start), fontSize = 22.sp, fontWeight = FontWeight.Light, color = palette.primary)
                                            Column(Modifier.weight(1f)) {
                                                Text("ДАЛЕЕ · ${next.date.format(DateTimeFormatter.ofPattern("dd.MM"))}", fontSize = 10.sp, letterSpacing = 1.sp, color = palette.onSurfaceVariant)
                                                Text(next.lesson.widgetTitle(prefs.group), fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
                                                Text("Ауд. ${next.lesson.room.ifBlank { "—" }}  ↗", fontSize = 12.sp, color = palette.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                val left = today.count { it.end.isAfter(now) }
                                val end = today.maxOfOrNull { it.end }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Metric("$left", "Осталось пар", Modifier.weight(1f))
                                    Metric(if (end != null && left > 0) remaining(end, now).substringBeforeLast(":") else "—", "до конца дня", Modifier.weight(1f))
                                }
                            }
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(date.format(DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.forLanguageTag("ru"))), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                                    if (!teacherMode) TextButton(enabled = ready, onClick = { editor = 0L }) { Text("+ Пара") }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    val monday = date.with(DayOfWeek.MONDAY)
                                    (0..6).forEach { i ->
                                        val d = monday.plusDays(i.toLong())
                                        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (d == date) accent.copy(alpha = .22f) else Color.Transparent)
                                            .clickable { selectedDate = d.toString() }.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(dayNames[i], fontSize = 11.sp)
                                            Text(d.dayOfMonth.toString(), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    TextButton(onClick = { selectedDate = date.minusWeeks(1).toString() }) { Text("← Неделя") }
                                    TextButton(onClick = { selectedDate = LocalDate.now().toString() }) { Text("Сегодня") }
                                    TextButton(onClick = { selectedDate = date.plusWeeks(1).toString() }) { Text("Неделя →") }
                                }
                            }
                            if (actual.isEmpty()) item { Text("В расписании на этот день нет занятий.", color = palette.onSurfaceVariant, lineHeight = 26.sp, modifier = Modifier.padding(vertical = 24.dp)) }
                            items(actual, key = { it.lesson.id }) { pair ->
                                val lesson = pair.lesson
                                val active = status.current?.let { pair.includes(it) } == true
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(enabled = !teacherMode) { editPair(pair) }.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    Column(Modifier.width(50.dp)) { Text(clock(lesson.start), fontWeight = FontWeight.Bold, fontSize = 14.sp); Text(clock((pair.second ?: lesson).end), fontSize = 12.sp, color = palette.onSurfaceVariant) }
                                    Box(Modifier.width(3.dp).height(70.dp).clip(CircleShape).background(if (active) accent else palette.onSurface.copy(alpha = .12f)))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(if (teacherMode) lesson.title.removeSuffix(" · ${lesson.groupName}") else lesson.title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                        Text(if (teacherMode) "Группа · ${lesson.groupName}" else lesson.teacher.ifBlank { "Преподаватель не указан" }, fontSize = 13.sp, color = palette.onSurfaceVariant)
                                        Text("Ауд. ${lesson.room.ifBlank { "—" }}${if (active) "  •  Сейчас" else ""}", color = palette.primary, fontSize = 12.sp)
                                        pair.second?.let { Text("Перемена ${clock(lesson.end)}–${clock(it.start)}", fontSize = 12.sp, color = palette.onSurfaceVariant) }
                                    }
                                }
                            }
                        }
                        1 -> {
                            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(!browseTeachers, { browseTeachers = false; query = "" }, label = { Text("Студент") })
                                FilterChip(browseTeachers, { browseTeachers = true; query = "" }, label = { Text("Преподаватель") })
                            } }
                            item { OutlinedTextField(query, { query = it }, label = { Text(if (browseTeachers) "Фамилия преподавателя" else "Поиск группы") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), singleLine = true) }
                            if (browseTeachers) item { Text("Для полного расписания импортируйте PDF в режиме преподавателя: так сохранятся все группы. Изменять занятия можно в профиле исходной группы.", fontSize = 13.sp) }
                            val groups = (if (browseTeachers) teacherAudiences(all) else all.map { it.groupName }).distinct().filter { matchesAudience(it, query) }
                                .sortedWith(compareByDescending<String> { it in prefs.favorites }.thenBy { it })
                            items(groups) { group ->
                                Surface(shape = RoundedCornerShape(24.dp), color = palette.surface, onClick = { vm.preferences(prefs.copy(group = group)); navigate(0) }) {
                                    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) { Text(audienceLabel(group), fontSize = 22.sp, fontWeight = FontWeight.SemiBold); Text(if (group == prefs.group) "Выбранный профиль" else "Открыть расписание", fontSize = 12.sp) }
                                        TextButton(onClick = { vm.preferences(prefs.copy(favorites = if (group in prefs.favorites) prefs.favorites - group else prefs.favorites + group)) }) { Text(if (group in prefs.favorites) "★" else "☆", fontSize = 26.sp) }
                                    }
                                }
                            }
                            if (groups.isEmpty()) item { Text("Ничего не найдено. Проверьте написание или импортируйте PDF.", fontSize = 14.sp, color = palette.onSurfaceVariant) }
                        }
                        3 -> {
                            item { Text("Внешний вид", fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Авто", "Светлая", "Тёмная").forEachIndexed { i, name -> FilterChip(settings.theme == i, { vm.changeSettings(settings.copy(theme = i)) }, label = { Text(name) }) } }
                                ProductToggle("AMOLED", prefs.amoled) { vm.preferences(prefs.copy(amoled = it)) }
                                ProductToggle("Анимации", prefs.animations) { vm.preferences(prefs.copy(animations = it)) }
                                ProductToggle("Тактильный отклик", prefs.haptics) { vm.preferences(prefs.copy(haptics = it)) }
                                Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    listOf(0xFF86DCC0, 0xFFBBA8FF, 0xFFF1BD86, 0xFF91C8ED).forEach { color ->
                                        Box(Modifier.size(42.dp).clip(CircleShape).background(Color(color)).border(if (prefs.accent == color) 3.dp else 0.dp, palette.onSurface, CircleShape).clickable { vm.preferences(prefs.copy(accent = color)) })
                                    }
                                }
                            }
                            item { PdfImportPanel(vm) }
                            item {
                                Text("Данные и резервная копия", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                                TextButton(onClick = { export.launch("ScheduleX-backup.json") }) { Text("Экспорт JSON →") }
                                TextButton(onClick = { json.launch(arrayOf("application/json", "text/*")) }) { Text("Импорт JSON →") }
                                ProductToggle("Инвертировать чётность недели", settings.flipped) { vm.changeSettings(settings.copy(flipped = it)) }
                            }
                            item { Text("HyperOS и фоновые обновления", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                                Text("Разрешите автозапуск ScheduleX и выберите «Без ограничений» в настройках батареи. Android может задерживать фоновые задачи. Виджеты обновляются после изменений и периодически, без непрерывной анимации.", modifier = Modifier.padding(top = 12.dp), fontSize = 14.sp, lineHeight = 22.sp) }
                        }
                    }
                }
            }
        }
        chooseLesson?.let { id ->
            actual.firstOrNull { it.lesson.id == id && !teacherMode }?.let { pair ->
                AlertDialog(onDismissRequest = { chooseLesson = null }, title = { Text("Какой урок изменить?") },
                    text = { Column {
                        listOfNotNull(pair.lesson, pair.second).forEachIndexed { index, slot ->
                            TextButton(onClick = { chooseLesson = null; editor = slot.id }, modifier = Modifier.fillMaxWidth()) {
                                Text("${index + 1}-й урок  ·  ${clock(slot.start)}–${clock(slot.end)}")
                            }
                        }
                    } }, confirmButton = { TextButton(onClick = { chooseLesson = null }) { Text("Отмена") } })
            }
        }
        editor?.let { id ->
            val lesson = all.firstOrNull { it.id == id } ?: Lesson(title = "", day = date.dayOfWeek.value, groupName = prefs.group, weekStart = date.with(DayOfWeek.MONDAY).toString())
            LessonEditor(lesson, error, { editor = null; vm.message.value = null }, { vm.save(it) { editor = null } }, { vm.delete(id); editor = null })
        }
        pending?.let { data -> AlertDialog(onDismissRequest = { vm.pendingImport.value = null }, title = { Text("Восстановить резервную копию?") },
            text = { Text("Все текущие занятия будут заменены: ${data.first.size} записей. Сначала сохраните резервную копию.") },
            confirmButton = { TextButton(onClick = vm::confirmImport) { Text("Восстановить") } },
            dismissButton = { TextButton(onClick = { vm.pendingImport.value = null }) { Text("Отмена") } }) }
    }
}
@Composable private fun ProductToggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(value, change) }
}
@Composable private fun Metric(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).padding(20.dp)) {
        Text(value, fontSize = 30.sp, fontWeight = FontWeight.Light); Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun LiveHero(status: ScheduleStatus, now: LocalDateTime, accent: Color, dark: Boolean, animations: Boolean, teacherMode: Boolean) {
    val focus = status.focus
    val fraction = status.focusPair?.progress(now) ?: 0f
    val progress by animateFloatAsState(fraction, if (animations) spring(stiffness = Spring.StiffnessLow) else snap(), label = "lesson-progress")
    Column(Modifier.fillMaxWidth().animateContentSize(if (animations) spring(stiffness = Spring.StiffnessLow) else snap()).shadow(18.dp, RoundedCornerShape(32.dp), ambientColor = accent.copy(alpha = .14f), spotColor = accent.copy(alpha = .14f))
        .clip(RoundedCornerShape(32.dp)).background(Brush.linearGradient(listOf(if (dark) Color(0xFF253E3A) else Color(0xFFE1EFE7), if (dark) Color(0xFF1D2A2C) else Color(0xFFF8FBF8))))
        .border(1.dp, accent.copy(alpha = .22f), RoundedCornerShape(32.dp)).padding(26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("●  " + status.label.uppercase(), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, letterSpacing = 1.sp, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            if (teacherMode && focus != null) Text(focus.lesson.groupName, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.widthIn(max = 140.dp).background(accent.copy(alpha = .26f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 5.dp))
        }
        val subject = focus?.lesson?.let { if (teacherMode) it.title.removeSuffix(" · ${it.groupName}") else it.title }
        Text(subject ?: "Можно выдохнуть", fontSize = if ((subject?.length ?: 0) > 32) 25.sp else 31.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
        focus?.let {
            if (!teacherMode) Text(it.lesson.teacher.ifBlank { "Следующее занятие" }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val pair = status.focusPair ?: it
            Text("${it.date.format(DateTimeFormatter.ofPattern("dd.MM"))}  /  ${clock(pair.lesson.start)}—${clock((pair.second ?: pair.lesson).end)}  /  Ауд. ${it.lesson.room.ifBlank { "—" }}", fontSize = 12.sp)
            if (pair.second != null) Text(when {
                status.resuming -> "Перемена до ${clock(pair.second.start)}"
                status.current == null -> "Два урока · перемена в ${clock(pair.lesson.end)}"
                it.lesson == pair.lesson -> "1-й урок из 2"
                else -> "2-й урок из 2"
            }, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(remaining(if (status.current != null) it.end else it.start, now), fontFamily = FontFamily.Monospace, fontSize = 34.sp, fontWeight = FontWeight.Light)
                Text(when {
                    status.resuming -> "до 2-го урока"
                    status.current == null -> "до начала"
                    pair.second != null && it.lesson == pair.lesson -> "до перемены"
                    else -> "до конца пары"
                }, fontSize = 11.sp, modifier = Modifier.padding(bottom = 7.dp))
            }
            if (status.current != null || status.resuming) Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(accent.copy(alpha = .15f))) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(accent))
            }
        }
    }
}
