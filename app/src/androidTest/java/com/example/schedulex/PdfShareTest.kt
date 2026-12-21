package com.example.schedulex

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking
import java.io.File

class PdfShareTest {
    private val uri = Uri.parse("content://test.schedule/doc/one")
    @Test fun acceptsStreamAndClipData() {
        assertEquals(uri, sharedPdfUri(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri)))
        val clipped = Intent(Intent.ACTION_SEND).setType("application/pdf").apply { clipData=ClipData.newRawUri("PDF",uri) }
        assertEquals(uri,sharedPdfUri(clipped))
        assertEquals(uri,sharedPdfUri(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/pdf")))
    }
    @Test fun rejectsFilePathsMissingStreamsAndMultipleDocuments() {
        val invalid=listOf(
            Intent(Intent.ACTION_SEND).setType("application/pdf"),
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM,uri),
            Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,Uri.parse("file:///data/data/private.pdf")),
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/pdf").putParcelableArrayListExtra(Intent.EXTRA_STREAM,arrayListOf(uri,uri))
        )
        invalid.forEach { assertTrue(runCatching { sharedPdfUri(it) }.isFailure) }
    }
    @Test fun registeredAsPdfShareTarget() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val intent=Intent(Intent.ACTION_SEND).setType("application/pdf").setPackage(context.packageName)
        val result=context.packageManager.resolveActivity(intent,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(PdfShareActivity::class.java.name,result?.activityInfo?.name)
    }
    @Test fun realPdfWorksWithAndroidPdfBox() = runBlocking {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val file=File.createTempFile("college-share-test-",".pdf",context.cacheDir)
        try {
            instrumentation.context.assets.open("college-2026-11-30.pdf").use { input -> file.outputStream().use { input.copyTo(it) } }
            val draft=CollegePdfReader.read(context,Uri.fromFile(file))
            assertEquals(20,draft.groups.size)
            val lesson=draft.lessons.first { it.groupName=="Д 25К" && it.day==1 && it.start==540 }
            assertEquals("ПМ 2. Технология разработки программного обеспечения",lesson.title)
            assertEquals("Абдрахманова С.В.",lesson.teacher)
            assertEquals("26",lesson.room)
        } finally { file.delete() }
    }
}
