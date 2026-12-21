package com.example.schedulex

import java.time.LocalDate
import java.time.DayOfWeek
import java.util.Locale
import kotlin.math.abs

data class PdfGlyph(val x: Float, val y: Float, val width: Float, val text: String)
data class PdfRule(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
data class PdfPageGeometry(val glyphs: List<PdfGlyph>, val rules: List<PdfRule>)
data class PdfDraft(val lessons: List<Lesson>, val groups: List<String>, val warnings: List<String>, val week: String, val hash: String = "")
fun normalizeGroup(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)
    .uppercase(Locale.ROOT).replace(Regex("[\\s\\p{Z}]+"), "").replace(Regex("(?<=\\p{L})(?=\\d)"), " ")
object CollegeTableParser {
    private val groupPattern = Regex("^[\\p{L}]{1,8}\\s*\\d{2}(?:[\\p{L}]|\\s*/\\s*\\d{1,2})?$")
    private val interval = Regex("(\\d{1,2})[.:](\\d{2})\\s*[-–—]\\s*(\\d{1,2})[.:](\\d{2})")
    private val datePattern = Regex("(\\d{2})\\.(\\d{2})\\.(\\d{4})")
    private fun clustered(values: List<Float>): List<Float> = values.sorted().fold(mutableListOf()) { out, value ->
        if (out.isEmpty() || value - out.last() > .65f) out.add(value); out
    }
    private fun text(glyphs: List<PdfGlyph>): String {
        val rows = mutableListOf<MutableList<PdfGlyph>>()
        glyphs.sortedBy { it.y }.forEach { g ->
            val row = rows.lastOrNull()
            if (row == null || abs(row.first().y - g.y) > .7f) rows.add(mutableListOf(g)) else row.add(g)
        }
        return rows.joinToString(" ") { row ->
            val sorted = row.sortedBy { it.x }
            buildString { sorted.forEachIndexed { i, g ->
                if (i > 0 && g.x - (sorted[i-1].x + sorted[i-1].width) > .8f) append(' ')
                append(g.text)
            } }
        }.replace(Regex("\\s+"), " ").trim()
    }
    fun parse(pages: List<PdfPageGeometry>): PdfDraft {
        val warnings = mutableListOf<String>()
        val lessons = mutableListOf<Lesson>()
        val groups = linkedSetOf<String>()
        var week: LocalDate? = null
        var dayIndex = 0
        pages.forEach { page ->
            val vertical = page.rules.filter { abs(it.x1 - it.x2) < .4f && abs(it.y1 - it.y2) > 2 }
            val horizontal = page.rules.filter { abs(it.y1 - it.y2) < .4f && abs(it.x1 - it.x2) > 2 }
            val xs = clustered(vertical.map { it.x1 })
            require(xs.size >= 3) { "Границы таблицы не найдены. Нужен PDF с текстом и линиями таблицы." }
            fun region(left: Float, right: Float, top: Float, bottom: Float) =
                page.glyphs.filter { it.x + it.width / 2 > left && it.x + it.width / 2 < right && it.y > top + .2f && it.y <= bottom }
            val headers = mutableListOf<Triple<Float, Int, String>>()
            xs.zipWithNext().forEachIndexed { col, pair ->
                val center = (pair.first + pair.second) / 2
                val ys = clustered(horizontal.filter { center in minOf(it.x1,it.x2)..maxOf(it.x1,it.x2) }.map { it.y1 })
                ys.zipWithNext().forEach { (top,bottom) ->
                    val value = text(region(pair.first,pair.second,top,bottom))
                    if (groupPattern.matches(value)) headers.add(Triple(top,col,normalizeGroup(value)))
                }
            }
            val headerRows = clustered(headers.map { it.first })
            require(headerRows.isNotEmpty()) { "Заголовки групп не обнаружены" }
            val allText = text(page.glyphs.filter { it.y < headerRows.first() + 10 })
            datePattern.find(allText)?.let { match ->
                val found = runCatching { LocalDate.of(match.groupValues[3].toInt(), match.groupValues[2].toInt(), match.groupValues[1].toInt()) }.getOrNull()
                if (found != null && week == null) week = found.with(DayOfWeek.MONDAY)
            }
            require(week != null) { "Не найдена дата недели в заголовке" }
            headerRows.forEachIndexed { block, top ->
                val bottom = headerRows.getOrNull(block+1) ?: (horizontal.maxOfOrNull { it.y1 } ?: Float.MAX_VALUE)
                val columns = headers.filter { abs(it.first-top) < .7f }
                val firstGroupCol = columns.minOf { it.second }
                val times = mutableListOf<Triple<Float,Int,Int>>()
                // Time intervals must come from the cells to the left of group columns.
                val timeGlyphs = page.glyphs.filter { it.x < xs[firstGroupCol] && it.y > top && it.y < bottom }
                val baselines = clustered(timeGlyphs.map { it.y })
                baselines.forEach { y ->
                    val value = text(timeGlyphs.filter { abs(it.y-y) < .7f })
                    interval.find(value)?.let {
                        val start = it.groupValues[1].toInt()*60+it.groupValues[2].toInt()
                        val end = it.groupValues[3].toInt()*60+it.groupValues[4].toInt()
                        if (start < end && end < 1440) times.add(Triple(y,start,end))
                    }
                }
                val day = ++dayIndex
                if (day > 7) { warnings.add("Больше семи блоков дней: проверьте документ"); return@forEachIndexed }
                val date = week!!.plusDays((day-1).toLong())
                val dateText = text(timeGlyphs)
                datePattern.findAll(dateText).forEach {
                    val printed = "${it.groupValues[3]}-${it.groupValues[2]}-${it.groupValues[1]}"
                    if (printed != date.toString()) warnings.add("Блок $day: дата $printed противоречит неделе ${week}. Использована дата $date — подтвердите её.")
                }
                columns.forEach { (_,col,group) ->
                    groups.add(group)
                    val left = xs[col]; val right = xs[col+1]; val center = (left+right)/2
                    val ys = clustered(horizontal.filter { center in minOf(it.x1,it.x2)..maxOf(it.x1,it.x2) && it.y1 >= top-.7f && it.y1 <= bottom+.7f }.map { it.y1 })
                    ys.zipWithNext().forEach { (cellTop,cellBottom) ->
                        val raw = text(region(left,right,cellTop,cellBottom))
                        if (raw.isBlank() || groupPattern.matches(raw)) return@forEach
                        val slots = times.filter { it.first > cellTop && it.first <= cellBottom }
                        val declaredHours = Regex("(\\d+)\\s*час", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.get(1)?.toIntOrNull()
                        if (declaredHours != null && declaredHours > slots.size) {
                            warnings.add("$group, день $day: «$raw» указывает $declaredHours часов, но ячейка покрывает ${slots.size} учебных интервала. Уточните время практики перед сохранением.")
                        }
                        if (slots.isEmpty()) { if (raw.contains("ЛИНЕЙКА",true) || raw.contains("классн",true)) warnings.add("$group, день $day: «$raw» без временного интервала — требуется ручное добавление"); return@forEach }
                        val teacher = Regex("\\(([^)]+)\\)").findAll(raw).joinToString("; ") { it.groupValues[1] }.take(120)
                        val room = Regex("(\\d+[\\p{L}]?)\\s*каб",RegexOption.IGNORE_CASE).findAll(raw).joinToString(", ") { it.groupValues[1] }.take(60)
                        val title = raw.replace(Regex("\\([^)]*\\)"), "").replace(Regex("\\d+[\\p{L}]?\\s*каб\\.?",RegexOption.IGNORE_CASE), "").trim().take(120)
                        // Keep each real teaching interval: internal breaks must not become class time.
                        slots.forEach { (_,start,end) -> lessons.add(Lesson(title = title.ifBlank { raw.take(120) }, teacher = teacher, room = room,
                            day = day, start = start, end = end, groupName = group, weekStart = week.toString())) }
                    }
                }
            }
        }
        require(lessons.isNotEmpty()) { "В таблице не распознаны занятия с временем" }
        warnings.add("Объединённые ячейки разделены по реальным учебным интервалам; внутренние перемены сохранены.")
        return PdfDraft(lessons.distinct(), groups.toList(), warnings.distinct(), week.toString())
    }
}
