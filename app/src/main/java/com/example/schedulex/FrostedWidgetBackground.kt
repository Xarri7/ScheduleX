package com.example.schedulex

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A translucent matte-glass decoration, not a blur of the user's wallpaper.
 * The longest edge is 512 pixels: even a square costs at most 1 MiB in ARGB_8888,
 * keeping the RemoteViews bitmap budget bounded independently of launcher dimensions.
 * Preview and Glance share the same renderer. No wallpaper access is needed.
 */
fun frostedWidgetBackground(
    background: Color,
    accent: Color,
    opacity: Float,
    widthDp: Float,
    heightDp: Float,
    radiusDp: Float,
    frost: Float = .65f,
    sheen: Float = .55f
): Bitmap {
    val logicalWidth = (widthDp.takeIf { it.isFinite() && it > 0f } ?: 320f).coerceAtLeast(1f)
    val logicalHeight = (heightDp.takeIf { it.isFinite() && it > 0f } ?: 180f).coerceAtLeast(1f)
    val scale = 512f / max(logicalWidth, logicalHeight)
    val width = (logicalWidth * scale).roundToInt().coerceIn(1, 512)
    val height = (logicalHeight * scale).roundToInt().coerceIn(1, 512)
    val alpha = opacity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
    val radius = (radiusDp.takeIf { it.isFinite() } ?: 24f)
        .coerceIn(0f, min(logicalWidth, logicalHeight) / 2f) * scale
    val dark = background.luminance() < .45f
    val diffusion = frost.coerceIn(0f, 1f)
    val light = sheen.coerceIn(0f, 1f)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    if (alpha == 0f) return bitmap

    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
    val outline = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(outline)

    // The tint supplies contrast; the delicate highlights provide depth without a loud gradient.
    paint.color = background.copy(alpha = (.46f + .48f * diffusion) * alpha).toArgb()
    canvas.drawRect(bounds, paint)
    paint.alpha = 255
    paint.shader = LinearGradient(
        0f, 0f, width * .55f, height.toFloat(),
        intArrayOf(
            Color.White.copy(alpha = (if (dark) .29f else .52f) * alpha * light).toArgb(),
            Color.White.copy(alpha = .035f * alpha * light).toArgb(),
            android.graphics.Color.TRANSPARENT
        ), floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP
    )
    canvas.drawRect(bounds, paint)
    paint.shader = RadialGradient(
        width * .98f, height * .99f, max(width, height) * .8f,
        accent.copy(alpha = (if (dark) .19f else .14f) * alpha * diffusion).toArgb(),
        android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP
    )
    canvas.drawRect(bounds, paint)
    // One tiled draw on every slider change instead of thousands of individual points.
    paint.shader = BitmapShader(grainTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    paint.alpha = (alpha * diffusion * 15).roundToInt()
    canvas.drawRect(bounds, paint)

    // Keep the thin rim inside the shape, including at very small launcher sizes.
    val stroke = min(max(scale * .65f, .6f), min(width, height) * .5f)
    val inset = stroke / 2f
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.alpha = 255
    paint.shader = LinearGradient(
        0f, 0f, width.toFloat(), height.toFloat(),
        intArrayOf(
            Color.White.copy(alpha = (.1f + .76f * light) * alpha).toArgb(),
            (if (dark) Color.White else Color.Black).copy(alpha = .055f * alpha).toArgb(),
            accent.copy(alpha = (.1f + .42f * light) * alpha).toArgb()
        ), floatArrayOf(0f, .56f, 1f), Shader.TileMode.CLAMP
    )
    canvas.drawRoundRect(RectF(inset, inset, width - inset, height - inset),
        (radius - inset).coerceAtLeast(0f), (radius - inset).coerceAtLeast(0f), paint)
    canvas.restore()
    return bitmap
}

private val grainTile by lazy {
    val random = java.util.Random(0x5343484544554C45L)
    val pixels = IntArray(96 * 96) {
        val gray = random.nextInt(256)
        android.graphics.Color.rgb(gray, gray, gray)
    }
    Bitmap.createBitmap(pixels, 96, 96, Bitmap.Config.ARGB_8888)
}
