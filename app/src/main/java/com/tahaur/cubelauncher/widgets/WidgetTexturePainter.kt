package com.tahaur.cubelauncher.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders off-screen widget bitmaps sized (256 * spanX) x (256 * spanY)
 * for multi-ratio cubic widgets.
 */
class WidgetTexturePainter {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
    }

    fun paintWidget(
        blockType: String,
        spanX: Int,
        spanY: Int,
        snapshot: WidgetSnapshot,
        reuseBitmap: Bitmap? = null
    ): Bitmap {
        val width = (BASE_PX * spanX).coerceAtLeast(BASE_PX)
        val height = (BASE_PX * spanY).coerceAtLeast(BASE_PX)
        val bitmap = if (reuseBitmap != null &&
            reuseBitmap.width == width &&
            reuseBitmap.height == height &&
            !reuseBitmap.isRecycled
        ) {
            reuseBitmap
        } else {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }

        val canvas = Canvas(bitmap)
        when (blockType) {
            "WIDGET_TORCH" -> drawTorch(canvas, width, height, snapshot)
            "WIDGET_ANALOG_CLOCK" -> drawAnalogClock(canvas, width, height, snapshot)
            "WIDGET_DIGITAL_CLOCK" -> drawDigitalClock(canvas, width, height, snapshot)
            "WIDGET_JUKEBOX" -> drawJukebox(canvas, width, height, snapshot)
            "WIDGET_SEARCH", "WIDGET_SEARCH_4" -> drawSearchBar(canvas, width, height)
            "WIDGET_WEATHER" -> drawWeatherBoard(canvas, width, height, snapshot)
            else -> drawFrame(canvas, width, height, "#FF3A4458", "#FF1E2430")
        }
        return bitmap
    }

    private fun drawFrame(
        canvas: Canvas,
        w: Int,
        h: Int,
        borderColorHex: String,
        innerColorHex: String
    ) {
        fillPaint.color = Color.parseColor(borderColorHex)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fillPaint)

        fillPaint.color = Color.argb(65, 255, 255, 255)
        canvas.drawRect(0f, 0f, w.toFloat(), 5f, fillPaint)
        canvas.drawRect(0f, 0f, 5f, h.toFloat(), fillPaint)

        fillPaint.color = Color.parseColor(innerColorHex)
        canvas.drawRect(16f, 16f, w - 16f, h - 16f, fillPaint)
    }

    private fun drawTorch(canvas: Canvas, w: Int, h: Int, s: WidgetSnapshot) {
        val border = if (s.isTorchOn) "#FFFFB300" else "#FF4E5666"
        drawFrame(canvas, w, h, border, "#FF181B22")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = w / 2f
        val cy = h * 0.44f
        paint.color = if (s.isTorchOn) Color.parseColor("#FFFFD54F") else Color.parseColor("#FF546E7A")
        canvas.drawCircle(cx, cy, 48f, paint)

        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 26f
        canvas.drawText(if (s.isTorchOn) "TORCH ON" else "TORCH OFF", cx, cy + 8f, paint)

        paint.color = if (s.batteryPercent > 20) Color.parseColor("#FF69F0AE") else Color.parseColor("#FFFF5252")
        paint.textSize = 30f
        canvas.drawText("${s.batteryPercent}%", cx, h - 34f, paint)
    }

    private fun drawAnalogClock(canvas: Canvas, w: Int, h: Int, s: WidgetSnapshot) {
        drawFrame(canvas, w, h, "#FF8D6E63", "#FF1E2229")
        val cx = w / 2f
        val cy = h / 2f
        val radius = 84f

        fillPaint.color = Color.parseColor("#FF2A303B")
        canvas.drawCircle(cx, cy, radius, fillPaint)
        strokePaint.strokeWidth = 6f
        strokePaint.color = Color.parseColor("#FFE0E6F0")
        canvas.drawCircle(cx, cy, radius, strokePaint)

        val secAngle = Math.toRadians((s.second * 6.0) - 90.0)
        val minAngle = Math.toRadians((s.minute * 6.0) - 90.0)
        val hourAngle = Math.toRadians(((s.hour % 12) * 30.0 + s.minute * 0.5) - 90.0)

        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeWidth = 8f
        strokePaint.color = Color.WHITE
        canvas.drawLine(cx, cy, cx + (46f * cos(hourAngle)).toFloat(), cy + (46f * sin(hourAngle)).toFloat(), strokePaint)

        strokePaint.strokeWidth = 5f
        strokePaint.color = Color.parseColor("#FF69F0AE")
        canvas.drawLine(cx, cy, cx + (66f * cos(minAngle)).toFloat(), cy + (66f * sin(minAngle)).toFloat(), strokePaint)

        strokePaint.strokeWidth = 2.5f
        strokePaint.color = Color.parseColor("#FFFF5252")
        canvas.drawLine(cx, cy, cx + (72f * cos(secAngle)).toFloat(), cy + (72f * sin(secAngle)).toFloat(), strokePaint)
    }

    private fun drawDigitalClock(canvas: Canvas, w: Int, h: Int, s: WidgetSnapshot) {
        drawFrame(canvas, w, h, "#FF42A5F5", "#FF141923")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        paint.color = Color.WHITE
        paint.textSize = 86f
        canvas.drawText(s.timeText, w / 2f, h * 0.55f, paint)

        paint.color = Color.parseColor("#FF90CAF9")
        paint.textSize = 32f
        canvas.drawText(s.dateText, w / 2f, h * 0.80f, paint)
    }

    private fun drawJukebox(canvas: Canvas, w: Int, h: Int, s: WidgetSnapshot) {
        drawFrame(canvas, w, h, "#FF8D5524", "#FF241712")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Disc icon on left
        val discCx = 92f
        val discCy = h / 2f
        paint.color = if (s.isMusicPlaying) Color.parseColor("#FF69F0AE") else Color.parseColor("#FF78909C")
        canvas.drawCircle(discCx, discCy, 52f, paint)
        paint.color = Color.parseColor("#FF1A1412")
        canvas.drawCircle(discCx, discCy, 16f, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 34f
        canvas.drawText(if (s.isMusicPlaying) "▶ PLAYING" else "❚❚ PAUSED", 172f, h * 0.42f, paint)

        paint.color = Color.parseColor("#FFFFD54F")
        paint.textSize = 26f
        canvas.drawText(s.trackTitle, 172f, h * 0.65f, paint)

        paint.color = Color.parseColor("#FFB0BEC5")
        paint.textSize = 18f
        canvas.drawText("Tap: Play  •  2x: Next  •  Hold: App", 172f, h * 0.83f, paint)
    }

    private fun drawSearchBar(canvas: Canvas, w: Int, h: Int) {
        drawFrame(canvas, w, h, "#FF5C6BC0", "#FF181C24")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pill = RectF(34f, 44f, w - 34f, h - 44f)
        paint.color = Color.parseColor("#FF282E3B")
        canvas.drawRoundRect(pill, 48f, 48f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.parseColor("#FF82B1FF")
        canvas.drawRoundRect(pill, 48f, 48f, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#FFE8EEF7")
        paint.textSize = 44f
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText("🔍  Search Google...", 72f, h / 2f + 15f, paint)
    }

    private fun drawWeatherBoard(canvas: Canvas, w: Int, h: Int, s: WidgetSnapshot) {
        drawFrame(canvas, w, h, "#FF26A69A", "#FF13222A")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Sun / cloud emblem
        paint.color = Color.parseColor("#FFFFCA28")
        canvas.drawCircle(w * 0.28f, h * 0.34f, 64f, paint)

        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 92f
        canvas.drawText(s.weatherTemp, w * 0.46f, h * 0.40f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.parseColor("#FF80CBC4")
        paint.textSize = 42f
        canvas.drawText(s.weatherCondition, w / 2f, h * 0.65f, paint)

        paint.color = Color.parseColor("#FFB0BEC5")
        paint.textSize = 26f
        canvas.drawText("${s.weatherCity} • Tap to refresh", w / 2f, h * 0.84f, paint)
    }

    private companion object {
        const val BASE_PX = 256
    }
}
