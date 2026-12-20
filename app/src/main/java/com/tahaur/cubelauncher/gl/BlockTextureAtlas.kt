package com.tahaur.cubelauncher.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.opengl.GLES30
import android.opengl.GLUtils
import android.text.TextPaint
import android.text.TextUtils
import com.tahaur.cubelauncher.data.InstalledApp
import com.tahaur.cubelauncher.data.prefs.EnvironmentTheme
import com.tahaur.cubelauncher.widgets.WidgetSnapshot
import com.tahaur.cubelauncher.widgets.WidgetTexturePainter
import java.util.concurrent.ConcurrentHashMap

/**
 * Generates off-screen 256x256 Canvas textures for installed apps and
 * proportional (256*spanX) x (256*spanY) textures for multi-ratio widgets.
 */
class BlockTextureAtlas {

    private data class WidgetTextureEntry(
        val texId: Int,
        val bitmap: Bitmap,
        var lastVersion: Long
    )

    private val textureCache = ConcurrentHashMap<String, Int>()
    private val bitmapCache = ConcurrentHashMap<String, Bitmap>()
    private val appLookup = ConcurrentHashMap<String, InstalledApp>()
    private val widgetTextureCache = ConcurrentHashMap<Long, WidgetTextureEntry>()
    private val widgetPainter = WidgetTexturePainter()

    var sideFrameTextureId: Int = 0
        private set
    var baseplateTopTextureId: Int = 0
        private set
    var baseplateSideTextureId: Int = 0
        private set
    var baseplateBottomTextureId: Int = 0
        private set

    fun registerApps(apps: List<InstalledApp>) {
        apps.forEach { app ->
            appLookup[app.packageName] = app
        }
    }

    /**
     * Must be called on the GL thread (e.g. in onSurfaceCreated).
     */
    fun initDefaultTextures(theme: EnvironmentTheme = EnvironmentTheme.GRASS_ISLAND) {
        resetForNewContext()
        val frameBitmap = createVoxelFrameBitmap(theme.frameBorderHex, theme.frameInnerHex)
        sideFrameTextureId = uploadBitmapToGl(frameBitmap)
        frameBitmap.recycle()

        val (topBmp, sideBmp, bottomBmp) = createBaseplateBitmaps(theme)
        baseplateTopTextureId = uploadPixelArtBitmapToGl(topBmp)
        baseplateSideTextureId = uploadPixelArtBitmapToGl(sideBmp)
        baseplateBottomTextureId = uploadPixelArtBitmapToGl(bottomBmp)
        topBmp.recycle()
        sideBmp.recycle()
        bottomBmp.recycle()
    }

    /**
     * Clears stale GL texture IDs when an EGL context is recreated.
     */
    fun resetForNewContext() {
        textureCache.clear()
        widgetTextureCache.values.forEach { entry ->
            if (!entry.bitmap.isRecycled) entry.bitmap.recycle()
        }
        widgetTextureCache.clear()
        sideFrameTextureId = 0
        baseplateTopTextureId = 0
        baseplateSideTextureId = 0
        baseplateBottomTextureId = 0
    }

    /**
     * Updates the reusable side/top/back voxel frame texture and baseplate textures to match [theme].
     * Must be called on the GL thread.
     */
    fun updateSideFrameTheme(theme: EnvironmentTheme) {
        if (sideFrameTextureId == 0 || baseplateTopTextureId == 0 ||
            baseplateSideTextureId == 0 || baseplateBottomTextureId == 0
        ) {
            initDefaultTextures(theme)
            return
        }
        val frameBitmap = createVoxelFrameBitmap(theme.frameBorderHex, theme.frameInnerHex)
        updateTextureSubImage(sideFrameTextureId, frameBitmap)
        frameBitmap.recycle()

        val (topBmp, sideBmp, bottomBmp) = createBaseplateBitmaps(theme)
        updateTextureSubImage(baseplateTopTextureId, topBmp)
        updateTextureSubImage(baseplateSideTextureId, sideBmp)
        updateTextureSubImage(baseplateBottomTextureId, bottomBmp)
        topBmp.recycle()
        sideBmp.recycle()
        bottomBmp.recycle()
    }

    /**
     * Returns the cached GL texture ID for [packageName], generating and uploading
     * the 256x256 inside-block texture on first access. Must be called on the GL thread.
     */
    fun getOrCreateAppTexture(packageName: String): Int {
        textureCache[packageName]?.let { return it }

        val app = appLookup[packageName] ?: return sideFrameTextureId
        val bitmap = bitmapCache.remove(packageName) ?: renderAppFaceBitmap(app.label, app.icon)

        val texId = uploadBitmapToGl(bitmap)
        if (!bitmap.isRecycled) bitmap.recycle()
        textureCache[packageName] = texId
        return texId
    }

    /**
     * Returns the cached GL texture ID for a widget block, allocating via glTexImage2D
     * on creation and selectively updating via glTexSubImage2D on state invalidation.
     */
    fun getOrCreateWidgetTexture(
        blockId: Long,
        blockType: String,
        spanX: Int,
        spanY: Int,
        snapshot: WidgetSnapshot
    ): Int {
        val targetW = (TEX_SIZE * spanX).coerceAtLeast(TEX_SIZE)
        val targetH = (TEX_SIZE * spanY).coerceAtLeast(TEX_SIZE)
        val existing = widgetTextureCache[blockId]
        if (existing != null && existing.bitmap.width == targetW && existing.bitmap.height == targetH) {
            if (existing.lastVersion != snapshot.stateVersion) {
                widgetPainter.paintWidget(blockType, spanX, spanY, snapshot, existing.bitmap)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, existing.texId)
                GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, existing.bitmap)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                existing.lastVersion = snapshot.stateVersion
            }
            return existing.texId
        }
        if (existing != null) {
            GLES30.glDeleteTextures(1, intArrayOf(existing.texId), 0)
            if (!existing.bitmap.isRecycled) existing.bitmap.recycle()
            widgetTextureCache.remove(blockId)
        }

        val bitmap = widgetPainter.paintWidget(blockType, spanX, spanY, snapshot)
        val texId = uploadBitmapToGl(bitmap)
        widgetTextureCache[blockId] = WidgetTextureEntry(texId, bitmap, snapshot.stateVersion)
        return texId
    }

    fun release() {
        val ids = textureCache.values.toMutableList()
        widgetTextureCache.values.forEach { entry ->
            ids.add(entry.texId)
            if (!entry.bitmap.isRecycled) entry.bitmap.recycle()
        }
        widgetTextureCache.clear()
        if (sideFrameTextureId != 0) {
            ids.add(sideFrameTextureId)
            sideFrameTextureId = 0
        }
        if (baseplateTopTextureId != 0) {
            ids.add(baseplateTopTextureId)
            baseplateTopTextureId = 0
        }
        if (baseplateSideTextureId != 0) {
            ids.add(baseplateSideTextureId)
            baseplateSideTextureId = 0
        }
        if (baseplateBottomTextureId != 0) {
            ids.add(baseplateBottomTextureId)
            baseplateBottomTextureId = 0
        }
        if (ids.isNotEmpty()) {
            GLES30.glDeleteTextures(ids.size, ids.toIntArray(), 0)
        }
        textureCache.clear()
        bitmapCache.values.forEach { if (!it.isRecycled) it.recycle() }
        bitmapCache.clear()
    }

    private fun renderAppFaceBitmap(label: String, icon: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(TEX_SIZE, TEX_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val borderColor = extractDominantColor(icon)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Outer 16px voxel border frame
        paint.color = borderColor
        canvas.drawRect(0f, 0f, TEX_SIZE.toFloat(), TEX_SIZE.toFloat(), paint)

        // Subtle voxel bevel highlight (top & left) and shadow (bottom & right)
        paint.color = Color.argb(70, 255, 255, 255)
        canvas.drawRect(0f, 0f, TEX_SIZE.toFloat(), 4f, paint)
        canvas.drawRect(0f, 0f, 4f, TEX_SIZE.toFloat(), paint)

        paint.color = Color.argb(90, 0, 0, 0)
        canvas.drawRect(0f, (TEX_SIZE - 4).toFloat(), TEX_SIZE.toFloat(), TEX_SIZE.toFloat(), paint)
        canvas.drawRect((TEX_SIZE - 4).toFloat(), 0f, TEX_SIZE.toFloat(), TEX_SIZE.toFloat(), paint)

        // Inner dark card surface
        paint.color = Color.parseColor("#FF1C2026")
        canvas.drawRect(
            BORDER_PX.toFloat(),
            BORDER_PX.toFloat(),
            (TEX_SIZE - BORDER_PX).toFloat(),
            (TEX_SIZE - BORDER_PX).toFloat(),
            paint
        )

        // Upper 75% region (y = 20..188): centered app icon rendered with explicit (0,0,size,size) bounds
        // for OEM adaptive icons (e.g., Samsung Calendar)
        val iconSize = 148
        val iconBitmap = Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888)
        val iconCanvas = Canvas(iconBitmap)
        val drawableCopy = icon.constantState?.newDrawable()?.mutate() ?: icon.mutate()
        drawableCopy.setBounds(0, 0, iconSize, iconSize)
        drawableCopy.draw(iconCanvas)

        val iconLeft = (TEX_SIZE - iconSize) / 2f
        val iconTop = 20f + (168f - iconSize) / 2f
        canvas.drawBitmap(iconBitmap, iconLeft, iconTop, null)
        iconBitmap.recycle()

        // Lower 25% region (y = 192..240): dark etched label strip (#CC121418)
        paint.color = Color.parseColor("#CC121418")
        canvas.drawRect(
            BORDER_PX.toFloat(),
            192f,
            (TEX_SIZE - BORDER_PX).toFloat(),
            (TEX_SIZE - BORDER_PX).toFloat(),
            paint
        )

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val maxTextWidth = (TEX_SIZE - BORDER_PX * 2 - 12).toFloat()
        val ellipsized = TextUtils.ellipsize(label, textPaint, maxTextWidth, TextUtils.TruncateAt.END)
        val textX = TEX_SIZE / 2f
        val fontMetrics = textPaint.fontMetrics
        val stripCenterY = (192f + (TEX_SIZE - BORDER_PX)) / 2f
        val textY = stripCenterY - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(ellipsized, 0, ellipsized.length, textX, textY, textPaint)

        return bitmap
    }

    private fun createVoxelFrameBitmap(
        borderHex: String = "#FF686E78",
        innerHex: String = "#FF505660"
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(TEX_SIZE, TEX_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()

        paint.color = Color.parseColor(borderHex)
        canvas.drawRect(0f, 0f, TEX_SIZE.toFloat(), TEX_SIZE.toFloat(), paint)

        paint.color = Color.parseColor(innerHex)
        canvas.drawRect(
            BORDER_PX.toFloat(),
            BORDER_PX.toFloat(),
            (TEX_SIZE - BORDER_PX).toFloat(),
            (TEX_SIZE - BORDER_PX).toFloat(),
            paint
        )

        paint.color = Color.argb(65, 255, 255, 255)
        canvas.drawRect(0f, 0f, TEX_SIZE.toFloat(), 6f, paint)
        canvas.drawRect(0f, 0f, 6f, TEX_SIZE.toFloat(), paint)

        paint.color = Color.argb(85, 0, 0, 0)
        canvas.drawRect(0f, (TEX_SIZE - 6).toFloat(), TEX_SIZE.toFloat(), TEX_SIZE.toFloat(), paint)
        canvas.drawRect((TEX_SIZE - 6).toFloat(), 0f, TEX_SIZE.toFloat(), TEX_SIZE.toFloat(), paint)

        return bitmap
    }

    private fun extractDominantColor(icon: Drawable): Int {
        val sample = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sample)
        val drawableCopy = icon.constantState?.newDrawable()?.mutate() ?: icon.mutate()
        drawableCopy.setBounds(0, 0, 16, 16)
        drawableCopy.draw(canvas)

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L

        for (y in 2 until 14) {
            for (x in 2 until 14) {
                val pixel = sample.getPixel(x, y)
                val alpha = Color.alpha(pixel)
                if (alpha > 128) {
                    rSum += Color.red(pixel)
                    gSum += Color.green(pixel)
                    bSum += Color.blue(pixel)
                    count++
                }
            }
        }
        sample.recycle()

        if (count == 0L) return Color.parseColor("#FF4A6FA5")
        val r = (rSum / count).toInt().coerceIn(36, 220)
        val g = (gSum / count).toInt().coerceIn(36, 220)
        val b = (bSum / count).toInt().coerceIn(36, 220)
        return Color.rgb(r, g, b)
    }

    private fun uploadBitmapToGl(bitmap: Bitmap): Int {
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        val texId = textures[0]
        if (texId == 0) return 0

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_LINEAR_MIPMAP_LINEAR
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }

    private fun uploadPixelArtBitmapToGl(bitmap: Bitmap): Int {
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        val texId = textures[0]
        if (texId == 0) return 0

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_NEAREST_MIPMAP_LINEAR
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER,
            GLES30.GL_NEAREST
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }

    private fun updateTextureSubImage(texId: Int, bitmap: Bitmap) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, bitmap)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun createBaseplateBitmaps(theme: EnvironmentTheme): Triple<Bitmap, Bitmap, Bitmap> {
        return when (theme) {
            EnvironmentTheme.GRASS_ISLAND -> Triple(
                createPixelGridBitmap { x, y -> grassTopPixel(x, y) },
                createPixelGridBitmap { x, y -> grassSidePixel(x, y) },
                createPixelGridBitmap { x, y -> dirtPixel(x, y, seed = 97) }
            )
            EnvironmentTheme.OAK_DESK -> Triple(
                createPixelGridBitmap { x, y -> oakPlankPixel(x, y, isBottom = false) },
                createPixelGridBitmap { x, y -> oakSidePixel(x, y) },
                createPixelGridBitmap { x, y -> oakPlankPixel(x, y, isBottom = true) }
            )
            EnvironmentTheme.DARK_OBSIDIAN -> Triple(
                createPixelGridBitmap { x, y -> obsidianPixel(x, y, seed = 31) },
                createPixelGridBitmap { x, y -> obsidianSidePixel(x, y) },
                createPixelGridBitmap { x, y -> obsidianPixel(x, y, seed = 73) }
            )
        }
    }

    private inline fun createPixelGridBitmap(pixelColor: (x: Int, y: Int) -> Int): Bitmap {
        val bitmap = Bitmap.createBitmap(PIXEL_ART_SIZE, PIXEL_ART_SIZE, Bitmap.Config.ARGB_8888)
        for (y in 0 until PIXEL_ART_SIZE) {
            for (x in 0 until PIXEL_ART_SIZE) {
                bitmap.setPixel(x, y, pixelColor(x, y))
            }
        }
        return bitmap
    }

    private fun grassTopPixel(x: Int, y: Int): Int {
        val h = pixelHash(x, y, 11)
        return GRASS_TOP_PALETTE[h % GRASS_TOP_PALETTE.size]
    }

    private fun grassSidePixel(x: Int, y: Int): Int {
        val overhang = GRASS_OVERHANG_DEPTH[x]
        return when {
            y < overhang - 1 -> {
                val h = pixelHash(x, y, 23)
                GRASS_TOP_PALETTE[h % GRASS_TOP_PALETTE.size]
            }
            y == overhang - 1 -> {
                // Darker grass tip along the overhang edge
                if (pixelHash(x, y, 29) % 3 == 0) COLOR_GRASS_SHADOW else COLOR_GRASS_MID
            }
            y == overhang -> {
                // Subtle shadow cast by grass overhang onto dirt
                COLOR_DIRT_SHADOW
            }
            else -> dirtPixel(x, y, seed = 41)
        }
    }

    private fun dirtPixel(x: Int, y: Int, seed: Int): Int {
        val h = pixelHash(x, y, seed)
        if (h % 17 == 0) return COLOR_DIRT_PEBBLE
        return DIRT_PALETTE[h % DIRT_PALETTE.size]
    }

    private fun oakPlankPixel(x: Int, y: Int, isBottom: Boolean): Int {
        val row = y % 4
        val plankIndex = y / 4
        val jointX = (plankIndex * 5 + 3) % PIXEL_ART_SIZE
        if (row == 3 || x == jointX) {
            return if (isBottom) COLOR_OAK_DARK_SEAM else COLOR_OAK_SEAM
        }
        val h = pixelHash(x, y, if (isBottom) 61 else 53)
        val palette = if (isBottom) OAK_DARK_PALETTE else OAK_PALETTE
        return palette[h % palette.size]
    }

    private fun oakSidePixel(x: Int, y: Int): Int {
        if (y == 3) return COLOR_OAK_SEAM
        if (y < 3) {
            val h = pixelHash(x, y, 59)
            return OAK_PALETTE[h % OAK_PALETTE.size]
        }
        return oakPlankPixel(x, y, isBottom = true)
    }

    private fun obsidianPixel(x: Int, y: Int, seed: Int): Int {
        val h = pixelHash(x, y, seed)
        val cluster = pixelHash(x / 2, y / 2, seed + 7)
        return when {
            cluster % 11 == 0 && h % 3 == 0 -> COLOR_OBSIDIAN_GLINT
            cluster % 5 == 0 -> COLOR_OBSIDIAN_CRYSTAL
            else -> OBSIDIAN_PALETTE[h % OBSIDIAN_PALETTE.size]
        }
    }

    private fun obsidianSidePixel(x: Int, y: Int): Int {
        val veinDepth = OBSIDIAN_VEIN_DEPTH[x]
        return when {
            y < veinDepth -> {
                if (pixelHash(x, y, 83) % 3 == 0) COLOR_OBSIDIAN_GLINT else COLOR_OBSIDIAN_CRYSTAL
            }
            y == veinDepth -> COLOR_OBSIDIAN_VEIN_EDGE
            else -> obsidianPixel(x, y, seed = 89)
        }
    }

    private fun pixelHash(x: Int, y: Int, seed: Int): Int {
        var h = (x * 374761393) xor (y * 668265263) xor (seed * 1442695041)
        h = (h xor (h ushr 13)) * 1274126177
        return (h xor (h ushr 16)) and 0x7FFFFFFF
    }

    private companion object {
        const val TEX_SIZE = 256
        const val BORDER_PX = 16
        const val PIXEL_ART_SIZE = 16

        val GRASS_OVERHANG_DEPTH = intArrayOf(4, 3, 5, 4, 3, 4, 5, 3, 4, 5, 4, 3, 4, 5, 3, 4)
        val OBSIDIAN_VEIN_DEPTH = intArrayOf(3, 2, 4, 3, 2, 3, 4, 2, 3, 4, 3, 2, 3, 4, 2, 3)

        val GRASS_TOP_PALETTE = intArrayOf(
            0xFF5C9E31.toInt(),
            0xFF6AB039.toInt(),
            0xFF4E8C28.toInt(),
            0xFF76BF43.toInt(),
            0xFF57962E.toInt(),
            0xFF83CC4E.toInt()
        )
        const val COLOR_GRASS_MID = 0xFF4A8525.toInt()
        const val COLOR_GRASS_SHADOW = 0xFF3A6B1C.toInt()

        val DIRT_PALETTE = intArrayOf(
            0xFF866043.toInt(),
            0xFF79553A.toInt(),
            0xFF6B4A31.toInt(),
            0xFF936B4C.toInt()
        )
        const val COLOR_DIRT_SHADOW = 0xFF593D28.toInt()
        const val COLOR_DIRT_PEBBLE = 0xFF7D7066.toInt()

        val OAK_PALETTE = intArrayOf(
            0xFFB88750.toInt(),
            0xFFA87944.toInt(),
            0xFFC4935A.toInt(),
            0xFF9E703E.toInt()
        )
        val OAK_DARK_PALETTE = intArrayOf(
            0xFF8B6034.toInt(),
            0xFF7A522B.toInt(),
            0xFF9C6D3C.toInt(),
            0xFF724B26.toInt()
        )
        const val COLOR_OAK_SEAM = 0xFF6E4B28.toInt()
        const val COLOR_OAK_DARK_SEAM = 0xFF52361B.toInt()

        val OBSIDIAN_PALETTE = intArrayOf(
            0xFF14101D.toInt(),
            0xFF1D152B.toInt(),
            0xFF100C17.toInt(),
            0xFF231836.toInt()
        )
        const val COLOR_OBSIDIAN_CRYSTAL = 0xFF3B235A.toInt()
        const val COLOR_OBSIDIAN_GLINT = 0xFF6D42A6.toInt()
        const val COLOR_OBSIDIAN_VEIN_EDGE = 0xFF27183D.toInt()
    }
}
