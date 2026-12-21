package com.example.schedulex

import android.appwidget.AppWidgetManager
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class WidgetRenderingTest {
    @Test fun frostAndHighlightAreIndependentAndStable() {
        fun render(frost: Float, sheen: Float) = frostedWidgetBackground(
            Color(0xFF182124), Color(0xFF86DCC0), 1f, 320f, 180f, 26f, frost, sheen)
        val clear = render(0f, 0f)
        val matte = render(1f, 0f)
        val lit = render(1f, 1f)
        val repeat = render(1f, 1f)
        try {
            assertTrue(AndroidColor.alpha(matte.getPixel(240, 150)) > AndroidColor.alpha(clear.getPixel(240, 150)))
            assertTrue(AndroidColor.red(lit.getPixel(64, 30)) > AndroidColor.red(matte.getPixel(64, 30)))
            assertTrue(lit.sameAs(repeat))
        } finally { listOf(clear, matte, lit, repeat).forEach { it.recycle() } }
    }

    @Test fun frostedBackgroundIsBoundedRoundedAndTranslucent() {
        val bitmap = frostedWidgetBackground(Color(0xFF272238), Color(0xFFBBA8FF), .7f, 400f, 200f, 28f)
        try {
            assertEquals(512, bitmap.width)
            assertEquals(256, bitmap.height)
            assertTrue(bitmap.allocationByteCount <= 1024 * 1024)
            assertEquals(0, AndroidColor.alpha(bitmap.getPixel(0, 0)))
            assertTrue(AndroidColor.alpha(bitmap.getPixel(256, 128)) in 1..254)
        } finally { bitmap.recycle() }
    }

    @Test fun allThreeSystemWidgetProvidersAreRegistered() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val providers = AppWidgetManager.getInstance(context).installedProviders
            .filter { it.provider.packageName == context.packageName }
        assertEquals(setOf(ScheduleWidgetReceiver::class.java.name, WideWidgetReceiver::class.java.name,
            LargeWidgetReceiver::class.java.name), providers.map { it.provider.className }.toSet())
        providers.forEach { assertTrue(it.minWidth > 0); assertTrue(it.minHeight > 0) }
    }
}
