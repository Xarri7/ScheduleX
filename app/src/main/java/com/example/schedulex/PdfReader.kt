package com.example.schedulex

import android.content.Context
import android.graphics.Path
import android.graphics.PointF
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.text.*
import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImage
import com.tom_roush.pdfbox.cos.COSName
import kotlinx.coroutines.*
import java.security.MessageDigest

object CollegePdfReader {
    suspend fun read(context: Context, uri: Uri): PdfDraft = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(context.applicationContext)
        val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= 20_000_000) { "PDF больше 20 МБ" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        require(bytes.take(1024).toByteArray().toString(Charsets.ISO_8859_1).contains("%PDF-")) { "Файл не является PDF." }
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        PDDocument.load(bytes).use { doc ->
            require(!doc.isEncrypted) { "Защищённые PDF не поддерживаются" }
            require(doc.numberOfPages in 1..20) { "Допустимо от 1 до 20 страниц" }
            val pages = (0 until doc.numberOfPages).map { index ->
                ensureActive()
                val page = doc.getPage(index)
                require(page.rotation == 0) { "Поворот страницы не поддерживается: сохраните PDF без вращения" }
                val glyphs = mutableListOf<PdfGlyph>()
                val stripper = object : PDFTextStripper() {
                    override fun processTextPosition(t: TextPosition) {
                        glyphs.add(PdfGlyph(t.xDirAdj, t.yDirAdj, t.widthDirAdj, t.unicode))
                    }
                }
                stripper.startPage = index + 1; stripper.endPage = index + 1
                stripper.getText(doc)
                require(glyphs.isNotEmpty()) { "PDF содержит скан без текстового слоя. Нужен текстовый PDF." }
                val engine = GridEngine(page)
                engine.processPage(page)
                PdfPageGeometry(glyphs, engine.rules)
            }
            CollegeTableParser.parse(pages).copy(hash = hash)
        }
    }
}
private class GridEngine(private val pdfPage: PDPage) : PDFGraphicsStreamEngine(pdfPage) {
    val rules = mutableListOf<PdfRule>()
    private val pending = mutableListOf<PdfRule>()
    private var point = PointF()
    private var origin = PointF()
    override fun getCurrentPoint(): PointF = point
    private fun add(a: PointF, b: PointF) {
        pending.add(PdfRule(a.x - pdfPage.cropBox.lowerLeftX, pdfPage.cropBox.upperRightY-a.y,
            b.x - pdfPage.cropBox.lowerLeftX, pdfPage.cropBox.upperRightY-b.y))
    }
    override fun moveTo(x: Float, y: Float) { point = PointF(x,y); origin = PointF(x,y) }
    override fun lineTo(x: Float, y: Float) { val next = PointF(x,y); add(point,next); point = next }
    override fun appendRectangle(a: PointF, b: PointF, c: PointF, d: PointF) { add(a,b);add(b,c);add(c,d);add(d,a);point=a;origin=a }
    override fun curveTo(x1: Float,y1: Float,x2: Float,y2: Float,x3: Float,y3: Float) { point=PointF(x3,y3) }
    override fun closePath() { add(point,origin);point=origin }
    override fun endPath() { pending.clear() }
    override fun strokePath() { rules.addAll(pending);pending.clear() }
    // Background rectangles are not table borders (especially in merged cells).
    override fun fillPath(windingRule: Path.FillType) {
        val rgb = graphicsState.nonStrokingColor.toRGB()
        // This college export paints black borders in batches and light cell backgrounds separately.
        if ((rgb shr 16 and 255) < 128 && (rgb shr 8 and 255) < 128 && (rgb and 255) < 128) rules.addAll(pending)
        pending.clear()
    }
    override fun fillAndStrokePath(windingRule: Path.FillType) { strokePath() }
    override fun clip(windingRule: Path.FillType) {}
    override fun drawImage(image: PDImage) {}
    override fun shadingFill(name: COSName) {}
}
