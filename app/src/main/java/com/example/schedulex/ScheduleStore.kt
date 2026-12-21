package com.example.schedulex

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "settings")
data class Settings(@PrimaryKey val id: Int = 1, val theme: Int = 0, val widgetTheme: Int = 0, val flipped: Boolean = false)

@Entity(tableName = "imports")
data class ImportRecord(@PrimaryKey val key: String, val groupName: String, val week: String, val timestamp: Long, val snapshot: String)

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM imports ORDER BY timestamp DESC") fun history(): Flow<List<ImportRecord>>
    @Query("SELECT * FROM imports WHERE `key` = :key") suspend fun imported(key: String): ImportRecord?
    @Insert suspend fun record(record: ImportRecord)
    @Query("DELETE FROM lessons WHERE groupName = :group AND weekStart = :week") suspend fun clearWeek(group: String, week: String)
    @Query("SELECT * FROM lessons ORDER BY day, start") fun observe(): Flow<List<Lesson>>
    @Query("SELECT * FROM lessons ORDER BY day, start") suspend fun all(): List<Lesson>
    @Upsert suspend fun save(lesson: Lesson)
    @Insert suspend fun insert(lessons: List<Lesson>)
    @Query("DELETE FROM lessons WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM lessons") suspend fun clear()
    @Query("SELECT * FROM settings WHERE id = 1") fun observeSettings(): Flow<Settings?>
    @Query("SELECT * FROM settings WHERE id = 1") suspend fun settings(): Settings?
    @Upsert suspend fun saveSettings(settings: Settings)
}
@Database(entities = [Lesson::class, Settings::class, ImportRecord::class], version = 2, exportSchema = false)
abstract class ScheduleDatabase : RoomDatabase() {
    abstract fun dao(): ScheduleDao
    companion object {
        @Volatile private var instance: ScheduleDatabase? = null
        fun get(context: Context): ScheduleDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ScheduleDatabase::class.java, "schedule.db").addMigrations(object : androidx.room.migration.Migration(1, 2) {
                override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE lessons ADD COLUMN groupName TEXT NOT NULL DEFAULT 'Моя группа'")
                    db.execSQL("ALTER TABLE lessons ADD COLUMN weekStart TEXT NOT NULL DEFAULT ''")
                    db.execSQL("CREATE TABLE IF NOT EXISTS imports (`key` TEXT NOT NULL PRIMARY KEY, groupName TEXT NOT NULL, week TEXT NOT NULL, timestamp INTEGER NOT NULL, snapshot TEXT NOT NULL)")
                }
            }).build().also { instance = it }
        }
    }
}
class ScheduleRepository(context: Context) {
    private val db = ScheduleDatabase.get(context)
    val dao = db.dao()
    suspend fun initialize() = db.withTransaction {
        if (dao.settings() == null) {
            dao.saveSettings(Settings())
            dao.insert(demoLessons())
        }
    }
    suspend fun importWeek(draft: PdfDraft, group: String) = db.withTransaction {
        val key = draft.hash + "|" + group + "|" + draft.week
        require(dao.imported(key) == null) { "Этот файл для выбранной группы и недели уже импортирован" }
        val selected = draft.lessons.filter { it.groupName == group }
        require(selected.isNotEmpty() && selected.all { it.valid() }) { "Проверьте занятия перед сохранением" }
        dao.record(ImportRecord(key, group, draft.week, System.currentTimeMillis(), ScheduleJson.encode(selected, false)))
        dao.clearWeek(group, draft.week)
        dao.insert(selected.map { it.copy(id = 0) })
    }
    suspend fun importAllGroups(draft: PdfDraft) = db.withTransaction {
        val pending = draft.groups.filter { group -> draft.lessons.any { it.groupName == group } && dao.imported(draft.hash + "|" + group + "|" + draft.week) == null }
        require(pending.isNotEmpty()) { "Этот документ уже импортирован" }
        pending.forEach { importWeek(draft, it) }
    }
    suspend fun replace(lessons: List<Lesson>, flipped: Boolean) = db.withTransaction {
        require(lessons.size <= 5000 && lessons.all { it.valid() }) { "Некорректные занятия" }
        dao.clear()
        dao.insert(lessons.map { it.copy(id = 0) })
        dao.saveSettings((dao.settings() ?: Settings()).copy(flipped = flipped))
    }
}

object ScheduleJson {
    fun encode(lessons: List<Lesson>, flipped: Boolean): String = JSONObject().put("version", 1)
        .put("flipped", flipped).put("lessons", JSONArray().apply {
            lessons.forEach { l -> put(JSONObject().put("title", l.title).put("teacher", l.teacher)
                .put("group", l.groupName).put("week", l.weekStart).put("room", l.room).put("day", l.day).put("start", l.start).put("end", l.end).put("parity", l.parity)) }
        }).toString(2)
    fun decode(text: String): Pair<List<Lesson>, Boolean> {
        val root = JSONObject(text)
        require(root.getInt("version") == 1) { "Неподдерживаемая версия JSON" }
        val array = root.getJSONArray("lessons")
        require(array.length() <= 5000) { "Максимум 5000 занятий" }
        val lessons = (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Lesson(title = o.getString("title"), teacher = o.getString("teacher"), room = o.getString("room"),
                day = o.getInt("day"), start = o.getInt("start"), end = o.getInt("end"), parity = o.getInt("parity"), groupName = o.optString("group", "Моя группа"), weekStart = o.optString("week", ""))
                .also { require(it.valid()) { "Ошибка в занятии ${i + 1}" } }
        }
        return lessons to root.optBoolean("flipped", false)
    }
}

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ScheduleRepository(application)
    private val preferenceStore = ProductPreferenceStore(application)
    val preferences = preferenceStore.flow.stateIn(viewModelScope, SharingStarted.Eagerly, ProductPreferences())
    fun preferences(value: ProductPreferences) = task { preferenceStore.save(value); refreshWidgets(getApplication()) }
    val lessons = repository.dao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = repository.dao.observeSettings().map { it ?: Settings() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())
    val history = repository.dao.history().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pdfDraft = MutableStateFlow<PdfDraft?>(null)
    val pdfBusy = MutableStateFlow(false)
    val pdfSaving = MutableStateFlow(false)
    fun importPdf(uri: Uri) {
        if (pdfBusy.value || pdfSaving.value) return
        pdfBusy.value = true
        pdfDraft.value = null
        message.value = null
        task {
            try { pdfDraft.value = CollegePdfReader.read(getApplication(), uri) }
            catch (e: CancellationException) { throw e }
            catch (_: SecurityException) { message.value = "Доступ к PDF истёк. Отправьте документ повторно или выберите файл." }
            catch (e: IllegalArgumentException) { message.value = e.message ?: "Некорректный PDF." }
            catch (_: Exception) { message.value = "Не удалось прочитать PDF. Проверьте файл или отправьте его повторно." }
            finally { pdfBusy.value = false }
        }
    }
    fun acceptPdf(group: String) {
        if (pdfSaving.value) return
        val draft = pdfDraft.value ?: return
        pdfSaving.value = true
        task {
            try {
                if (isTeacherAudience(group)) repository.importAllGroups(draft) else repository.importWeek(draft, group)
                preferenceStore.save(preferences.value.copy(group = group))
                pdfDraft.value = null; message.value = "Расписание: ${audienceLabel(group)} сохранено"
                refreshWidgets(getApplication())
            } finally { pdfSaving.value = false }
        }
    }
    val ready = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val pendingImport = MutableStateFlow<Pair<List<Lesson>, Boolean>?>(null)
    init { task { repository.initialize(); ready.value = true; scheduleWidgetWork(application); refreshWidgets(application) } }
    internal fun task(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message.value = e.message ?: "Не удалось выполнить действие" }
        }
    }
    fun save(lesson: Lesson, done: () -> Unit) = task {
        require(lesson.valid()) { "Проверьте название и время занятия" }
        val conflicts = repository.dao.all().any { it.id != lesson.id && it.groupName == lesson.groupName && it.weekStart == lesson.weekStart && it.day == lesson.day &&
            (it.parity == 0 || lesson.parity == 0 || it.parity == lesson.parity) && it.start < lesson.end && lesson.start < it.end }
        require(!conflicts) { "В это время уже есть занятие" }
        repository.dao.save(lesson); done(); refreshWidgets(getApplication())
    }
    fun delete(id: Long) = task { repository.dao.delete(id); refreshWidgets(getApplication()) }
    fun changeSettings(value: Settings) = task { repository.dao.saveSettings(value); refreshWidgets(getApplication()) }
    fun export(uri: Uri) = task {
        withContext(Dispatchers.IO) {
            val json = ScheduleJson.encode(repository.dao.all(), repository.dao.settings()?.flipped ?: false)
            requireNotNull(getApplication<Application>().contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(json) }
        }
        message.value = "Расписание экспортировано"
    }
    fun import(uri: Uri) = task {
        pendingImport.value = withContext(Dispatchers.IO) {
            requireNotNull(getApplication<Application>().contentResolver.openInputStream(uri)).use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (output.size() <= 5_000_000) {
                    val count = stream.read(buffer, 0, minOf(buffer.size, 5_000_001 - output.size()))
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
                val bytes = output.toByteArray()
                require(bytes.size <= 5_000_000) { "Файл слишком большой (максимум 5 МБ)" }
                ScheduleJson.decode(bytes.toString(Charsets.UTF_8))
            }
        }
    }
    fun confirmImport() = task {
        pendingImport.value?.let { repository.replace(it.first, it.second) }
        pendingImport.value = null; message.value = "Расписание импортировано"; refreshWidgets(getApplication())
    }
}
