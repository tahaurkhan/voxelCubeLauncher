package com.tahaur.cubelauncher.gl

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.tahaur.cubelauncher.camera.CameraController
import com.tahaur.cubelauncher.data.InstalledApp
import com.tahaur.cubelauncher.data.db.WorldBlockEntity
import com.tahaur.cubelauncher.data.prefs.EnvironmentTheme
import com.tahaur.cubelauncher.widgets.WidgetDataProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * OpenGL ES 3.0 renderer for VoxelCubeLauncher.
 * Renders a high-contrast sky gradient with 4 distant clouds, an expanded 15x1x3
 * single-island baseplate, inside-block app textures, multi-ratio widgets, and Build Mode ghosts.
 */
class VoxelRenderer : GLSurfaceView.Renderer {

    data class BuildCallbacks(
        val onLaunchApp: (String) -> Unit,
        val onPlaceBlock: (x: Int, y: Int, z: Int) -> Unit,
        val onMoveBlock: (blockId: Long, x: Int, y: Int, z: Int) -> Unit,
        val onRequestBreakConfirmation: (WorldBlockEntity) -> Unit,
        val onHapticSnap: () -> Unit = {},
        val onHapticPageSnap: () -> Unit = {},
        val onHapticInvalid: () -> Unit = {}
    )

    private data class CloudSpec(
        val x: Float,
        val y: Float,
        val z: Float,
        val sx: Float,
        val sy: Float,
        val sz: Float
    )

    private lateinit var shaderProgram: ShaderProgram
    private lateinit var skyShaderProgram: ShaderProgram
    private lateinit var cubeMesh: CubeMesh
    val textureAtlas = BlockTextureAtlas()

    private var skyVaoId: Int = 0
    private var skyVboId: Int = 0
    private var skyTopLoc: Int = -1
    private var skyBottomLoc: Int = -1

    private var gridVaoId: Int = 0
    private var gridVboId: Int = 0
    private var gridVertexCount: Int = 0

    private var outlineVaoId: Int = 0
    private var outlineVboId: Int = 0

    private val cameraController = CameraController()

    private var mvpMatrixLocation: Int = -1
    private var baseColorLocation: Int = -1
    private var useTextureLocation: Int = -1
    private var textureSamplerLocation: Int = -1

    private var viewportWidth: Int = 1
    private var viewportHeight: Int = 1

    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameNanos: Long = 0L

    private val distantClouds = listOf(
        CloudSpec(x = -9.5f, y = 6.2f, z = -20.0f, sx = 4.6f, sy = 0.7f, sz = 2.2f),
        CloudSpec(x = -1.0f, y = 7.1f, z = -24.0f, sx = 5.8f, sy = 0.8f, sz = 2.5f),
        CloudSpec(x = 7.5f,  y = 6.4f, z = -19.0f, sx = 4.2f, sy = 0.65f, sz = 2.0f),
        CloudSpec(x = 14.5f, y = 7.3f, z = -25.0f, sx = 5.4f, sy = 0.75f, sz = 2.4f)
    )

    private val nightStars: List<Triple<Float, Float, Float>> = List(34) { idx ->
        val sx = -14.0f + ((idx * 73) % 290) / 10.0f
        val sy = 2.6f + ((idx * 41) % 65) / 10.0f
        val sz = -22.0f - ((idx * 19) % 70) / 10.0f
        Triple(sx, sy, sz)
    }

    @Volatile
    var worldBlocks: List<WorldBlockEntity> = emptyList()

    @Volatile
    private var baseplateWidth: Int = 15

    private val minIslandX: Int
        get() = -(baseplateWidth / 2)

    private val maxIslandX: Int
        get() = minIslandX + baseplateWidth - 1

    @Volatile
    private var gridDirty: Boolean = false

    fun setBaseplateWidth(width: Int) {
        val clamped = width.coerceIn(15, 20)
        if (baseplateWidth != clamped) {
            baseplateWidth = clamped
            gridDirty = true
            cameraController.track1DCamera.setBounds(minIslandX.toFloat(), maxIslandX.toFloat())
        }
    }

    fun recenterCamera() {
        cameraController.track1DCamera.recenter()
    }

    @Volatile
    var isBuildMode: Boolean = false
        private set

    fun setBuildMode(enabled: Boolean) {
        isBuildMode = enabled
        if (!enabled) {
            movingBlock = null
            ghostWorldCell = null
        }
    }

    @Volatile
    var heldHotbarPackage: String? = null

    @Volatile
    var heldHotbarIsWidget: Boolean = false

    @Volatile
    var heldSpanX: Int = 1

    @Volatile
    var heldSpanY: Int = 1

    @Volatile
    var heldSpanZ: Int = 1

    @Volatile
    var widgetDataProvider: WidgetDataProvider? = null

    @Volatile
    var callbacks: BuildCallbacks? = null

    @Volatile
    var onCameraModeChanged: ((CameraController.Mode) -> Unit)? = null

    @Volatile
    private var activeTheme: EnvironmentTheme = EnvironmentTheme.GRASS_ISLAND

    @Volatile
    private var themeDirty: Boolean = false

    private var movingBlock: WorldBlockEntity? = null
    private var ghostWorldCell: GridVector3i? = null
    private var ghostSpanX: Int = 1
    private var ghostSpanY: Int = 1
    private var ghostSpanZ: Int = 1
    private var ghostValid: Boolean = false
    private var ghostExpireNanos: Long = 0L

    private var pressedBlockId: Long = -1L
    private var pressedDepth: Float = 0.0f
    private var isPressActive: Boolean = false

    val currentCameraMode: CameraController.Mode
        get() = cameraController.mode

    fun setEnvironmentTheme(theme: EnvironmentTheme) {
        if (activeTheme != theme) {
            activeTheme = theme
            themeDirty = true
        }
    }

    fun setInstalledApps(apps: List<InstalledApp>) {
        textureAtlas.registerApps(apps)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val version = GLES30.glGetString(GLES30.GL_VERSION)
        Log.i(TAG, "OpenGL ES initialized: $version")

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        shaderProgram = ShaderProgram(
            ShaderProgram.DEFAULT_VERTEX_SHADER,
            ShaderProgram.DEFAULT_FRAGMENT_SHADER
        )
        skyShaderProgram = ShaderProgram(SKY_VERTEX_SHADER, SKY_FRAGMENT_SHADER)
        cubeMesh = CubeMesh()
        textureAtlas.initDefaultTextures(activeTheme)
        initSkyQuad()
        initGridLines()
        initCubeOutline()

        skyTopLoc = skyShaderProgram.getUniformLocation("uTopColor")
        skyBottomLoc = skyShaderProgram.getUniformLocation("uBottomColor")

        mvpMatrixLocation = shaderProgram.getUniformLocation("uMvpMatrix")
        baseColorLocation = shaderProgram.getUniformLocation("uBaseColor")
        useTextureLocation = shaderProgram.getUniformLocation("uUseTexture")
        textureSamplerLocation = shaderProgram.getUniformLocation("uTexture")

        GLES30.glClearColor(activeTheme.skyR, activeTheme.skyG, activeTheme.skyB, 1.0f)
        themeDirty = false
        gridDirty = false

        cameraController.track1DCamera.setBounds(minIslandX.toFloat(), maxIslandX.toFloat())
        cameraController.track1DCamera.onSnapTick = {
            callbacks?.onHapticPageSnap?.invoke()
        }
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        cameraController.onViewportChanged(viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNanos = System.nanoTime()
        val dtSeconds = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.0f, 0.05f)
        }
        lastFrameNanos = nowNanos

        cameraController.update(dtSeconds)

        if (isPressActive) {
            pressedDepth = (pressedDepth + dtSeconds * 18.0f).coerceAtMost(1.0f)
        } else if (pressedDepth > 0.0f) {
            pressedDepth = (pressedDepth - dtSeconds * 12.0f).coerceAtLeast(0.0f)
            if (pressedDepth == 0.0f) {
                pressedBlockId = -1L
            }
        }

        if (movingBlock == null && ghostWorldCell != null && nowNanos > ghostExpireNanos) {
            ghostWorldCell = null
        }

        val theme = activeTheme
        if (themeDirty) {
            themeDirty = false
            GLES30.glClearColor(theme.skyR, theme.skyG, theme.skyB, 1.0f)
            textureAtlas.updateSideFrameTheme(theme)
        }
        if (gridDirty) {
            gridDirty = false
            rebuildGridLines()
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Pass 0: High-contrast sky gradient quad
        drawSkyGradient(theme)

        // Pass 1: 3D World (clouds or night stars + dynamic baseplate + placed blocks)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        shaderProgram.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        shaderProgram.setInt(textureSamplerLocation, 0)

        val viewProjectionMatrix = cameraController.getViewProjectionMatrix()
        val blocksSnapshot = worldBlocks
        val widgetSnapshot = widgetDataProvider?.currentSnapshot()

        // Sky props: Stars + Moon for Obsidian night sky; distant clouds for Grass/Oak
        shaderProgram.setInt(useTextureLocation, 0)
        GLES30.glDepthMask(false)
        if (theme == EnvironmentTheme.DARK_OBSIDIAN) {
            // Voxel Moon
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 5.5f, 7.2f, -24.0f)
            Matrix.scaleM(modelMatrix, 0, 1.4f, 1.4f, 1.4f)
            Matrix.multiplyMM(mvpMatrix, 0, viewProjectionMatrix, 0, modelMatrix, 0)
            shaderProgram.setMatrix4fv(mvpMatrixLocation, mvpMatrix)
            shaderProgram.setVector4f(baseColorLocation, 1.0f, 0.96f, 0.80f, 0.95f)
            cubeMesh.draw()

            // Twinkling stars
            val timeSec = (nowNanos / 1_000_000_000.0)
            nightStars.forEachIndexed { idx, (sx, sy, sz) ->
                val twinkle = 0.60f + 0.40f * kotlin.math.sin(timeSec * 2.2 + idx * 1.3).toFloat()
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, sx, sy, sz)
                Matrix.scaleM(modelMatrix, 0, 0.13f, 0.13f, 0.13f)
                Matrix.multiplyMM(mvpMatrix, 0, viewProjectionMatrix, 0, modelMatrix, 0)
                shaderProgram.setMatrix4fv(mvpMatrixLocation, mvpMatrix)
                shaderProgram.setVector4f(baseColorLocation, 0.95f, 0.97f, 1.0f, twinkle)
                cubeMesh.draw()
            }
        } else {
            for (cloud in distantClouds) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cloud.x, cloud.y, cloud.z)
                Matrix.scaleM(modelMatrix, 0, cloud.sx, cloud.sy, cloud.sz)
                Matrix.multiplyMM(mvpMatrix, 0, viewProjectionMatrix, 0, modelMatrix, 0)
                shaderProgram.setMatrix4fv(mvpMatrixLocation, mvpMatrix)
                shaderProgram.setVector4f(baseColorLocation, 1.0f, 1.0f, 1.0f, 0.88f)
                cubeMesh.draw()
            }
        }
        GLES30.glDepthMask(true)

        // Dynamic 15..20 x 1 x 3 tiled baseplate at y = -1
        drawTexturedBaseplate(viewProjectionMatrix)

        if (isBuildMode && gridVaoId != 0) {
            shaderProgram.setInt(useTextureLocation, 0)
            shaderProgram.setMatrix4fv(mvpMatrixLocation, viewProjectionMatrix)
            shaderProgram.setVector4f(baseColorLocation, 1.0f, 1.0f, 1.0f, 0.45f)
            GLES30.glBindVertexArray(gridVaoId)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, gridVertexCount)
            GLES30.glBindVertexArray(0)
        }

        // Placed blocks & multi-ratio widgets
        for (block in blocksSnapshot) {
            if (movingBlock?.id == block.id) continue
            val pkg = block.packageName
            val press = if (block.id == pressedBlockId) pressedDepth else 0.0f
            val pressOffsetY = -0.14f * press
            val pressScale = 1.0f - 0.04f * press

            if (block.blockType == "APP" && pkg != null) {
                val frontTexId = textureAtlas.getOrCreateAppTexture(pkg)
                drawTexturedBlock(
                    viewProjectionMatrix, block.x, block.y, block.z,
                    block.spanX, block.spanY, block.spanZ,
                    frontTexId, textureAtlas.sideFrameTextureId,
                    pressOffsetY, pressScale
                )
            } else if (block.blockType.startsWith("WIDGET_") && widgetSnapshot != null) {
                val frontTexId = textureAtlas.getOrCreateWidgetTexture(
                    blockId = block.id,
                    blockType = block.blockType,
                    spanX = block.spanX,
                    spanY = block.spanY,
                    snapshot = widgetSnapshot
                )
                drawTexturedBlock(
                    viewProjectionMatrix, block.x, block.y, block.z,
                    block.spanX, block.spanY, block.spanZ,
                    frontTexId, textureAtlas.sideFrameTextureId,
                    pressOffsetY, pressScale
                )
            } else {
                shaderProgram.setInt(useTextureLocation, 0)
                drawBlockGeometry(
                    viewProjectionMatrix, block.x, block.y, block.z,
                    block.spanX, block.spanY, block.spanZ,
                    0.28f, 0.56f, 0.78f, 1.0f
                )
            }
        }

        // Pass 2: Build Ghost Pass (alpha blended)
        val ghost = ghostWorldCell
        if (isBuildMode && ghost != null) {
            val r = if (ghostValid) 0.1f else 0.95f
            val g = if (ghostValid) 0.95f else 0.15f
            val b = 0.15f

            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            shaderProgram.setInt(useTextureLocation, 0)
            GLES30.glDepthMask(false)
            drawBlockGeometry(
                viewProjectionMatrix, ghost.x, ghost.y, ghost.z,
                ghostSpanX, ghostSpanY, ghostSpanZ,
                r, g, b, 0.35f
            )
            if (outlineVaoId != 0) {
                val centerX = ghost.x + (ghostSpanX - 1) * 0.5f
                val centerY = ghost.y + (ghostSpanY - 1) * 0.5f
                val centerZ = ghost.z + (ghostSpanZ - 1) * 0.5f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, centerX, centerY, centerZ)
                Matrix.scaleM(modelMatrix, 0, ghostSpanX + 0.015f, ghostSpanY + 0.015f, ghostSpanZ + 0.015f)
                Matrix.multiplyMM(mvpMatrix, 0, viewProjectionMatrix, 0, modelMatrix, 0)
                shaderProgram.setMatrix4fv(mvpMatrixLocation, mvpMatrix)
                shaderProgram.setVector4f(baseColorLocation, r, g, b, 0.95f)
                GLES30.glBindVertexArray(outlineVaoId)
                GLES30.glDrawArrays(GLES30.GL_LINES, 0, OUTLINE_VERTEX_COUNT)
                GLES30.glBindVertexArray(0)
            }
            GLES30.glDepthMask(true)
        }
    }

    private fun drawSkyGradient(theme: EnvironmentTheme) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        skyShaderProgram.use()
        skyShaderProgram.setVector4f(skyTopLoc, theme.skyTopR, theme.skyTopG, theme.skyTopB, 1.0f)
        skyShaderProgram.setVector4f(skyBottomLoc, theme.skyR, theme.skyG, theme.skyB, 1.0f)
        GLES30.glBindVertexArray(skyVaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    fun onTouchDown(screenX: Float, screenY: Float) {
        cameraController.stopInertia()
        val blocksSnapshot = worldBlocks
        val hit = Raycaster.raycast(
            screenX = screenX,
            screenY = screenY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewProjectionMatrix = cameraController.getViewProjectionMatrix(),
            blocks = buildRaycastTargets(blocksSnapshot, includeBaseplate = false)
        )
        if (hit != null) {
            pressedBlockId = hit.blockId
            isPressActive = true
        } else {
            isPressActive = false
        }
    }

    fun onTouchRelease() {
        isPressActive = false
    }

    fun onDrag(deltaPixelsX: Float, deltaPixelsY: Float, dtSeconds: Float) {
        cameraController.onSingleFingerDrag(deltaPixelsX, deltaPixelsY, dtSeconds)
    }

    fun onPinchZoom(scaleFactor: Float, cumulativeScale: Float) {
        val switchedMode = cameraController.onPinchZoom(scaleFactor, cumulativeScale)
        if (switchedMode != null) {
            onCameraModeChanged?.invoke(switchedMode)
        }
    }

    fun setCameraMode(mode: CameraController.Mode) {
        cameraController.setMode(mode)
    }

    fun onFling(velocityPixelsX: Float) {
        cameraController.onSingleFingerFling(velocityPixelsX)
    }

    fun onSingleTap(screenX: Float, screenY: Float) {
        val blocksSnapshot = worldBlocks
        val targets = buildRaycastTargets(blocksSnapshot, includeBaseplate = isBuildMode)
        val hit = Raycaster.raycast(
            screenX = screenX,
            screenY = screenY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewProjectionMatrix = cameraController.getViewProjectionMatrix(),
            blocks = targets
        ) ?: return

        if (!isBuildMode) {
            val tappedBlock = blocksSnapshot.firstOrNull { it.id == hit.blockId } ?: return
            when {
                tappedBlock.blockType == "APP" && tappedBlock.packageName != null -> {
                    callbacks?.onLaunchApp?.invoke(tappedBlock.packageName)
                }
                tappedBlock.blockType == "WIDGET_TORCH" -> widgetDataProvider?.toggleTorch()
                tappedBlock.blockType == "WIDGET_JUKEBOX" -> widgetDataProvider?.togglePlayPause()
                tappedBlock.blockType == "WIDGET_SEARCH" || tappedBlock.blockType == "WIDGET_SEARCH_4" -> {
                    widgetDataProvider?.launchSearch()
                }
                tappedBlock.blockType == "WIDGET_WEATHER" -> widgetDataProvider?.refreshWeather()
            }
            return
        }

        val sx = heldSpanX.coerceAtLeast(1)
        val sy = heldSpanY.coerceAtLeast(1)
        val sz = heldSpanZ.coerceAtLeast(1)
        val target = computeSpanAnchor(hit.adjacentGridCell, hit.hitFaceNormal, sx, sy, sz)
        val valid = isVolumeValidForPlacement(
            target.x, target.y, target.z, sx, sy, sz, blocksSnapshot, ignoreBlockId = -1L
        )
        ghostWorldCell = target
        ghostSpanX = sx
        ghostSpanY = sy
        ghostSpanZ = sz
        ghostValid = valid
        ghostExpireNanos = System.nanoTime() + GHOST_FLASH_NANOS

        if (valid) {
            callbacks?.onHapticSnap?.invoke()
            callbacks?.onPlaceBlock?.invoke(target.x, target.y, target.z)
        } else {
            callbacks?.onHapticInvalid?.invoke()
        }
    }

    fun onDoubleTap(screenX: Float, screenY: Float) {
        val blocksSnapshot = worldBlocks
        val hit = Raycaster.raycast(
            screenX = screenX,
            screenY = screenY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewProjectionMatrix = cameraController.getViewProjectionMatrix(),
            blocks = buildRaycastTargets(blocksSnapshot, includeBaseplate = false)
        ) ?: return

        val tappedBlock = blocksSnapshot.firstOrNull { it.id == hit.blockId } ?: return
        if (!isBuildMode) {
            if (tappedBlock.blockType == "WIDGET_JUKEBOX") {
                widgetDataProvider?.nextTrack()
            }
            return
        }

        callbacks?.onRequestBreakConfirmation?.invoke(tappedBlock)
    }

    fun onLongPressStart(screenX: Float, screenY: Float): Boolean {
        val blocksSnapshot = worldBlocks
        val hit = Raycaster.raycast(
            screenX = screenX,
            screenY = screenY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewProjectionMatrix = cameraController.getViewProjectionMatrix(),
            blocks = buildRaycastTargets(blocksSnapshot, includeBaseplate = false)
        ) ?: return false

        val picked = blocksSnapshot.firstOrNull { it.id == hit.blockId } ?: return false
        if (!isBuildMode) {
            if (picked.blockType == "WIDGET_JUKEBOX") {
                widgetDataProvider?.openPreferredMusicApp()
                return true
            }
            return false
        }
        movingBlock = picked
        ghostWorldCell = GridVector3i(picked.x, picked.y, picked.z)
        ghostSpanX = picked.spanX
        ghostSpanY = picked.spanY
        ghostSpanZ = picked.spanZ
        ghostValid = true
        return true
    }

    fun onMoveDrag(screenX: Float, screenY: Float) {
        val dragged = movingBlock ?: return
        val blocksSnapshot = worldBlocks.filter { it.id != dragged.id }
        val hit = Raycaster.raycast(
            screenX = screenX,
            screenY = screenY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewProjectionMatrix = cameraController.getViewProjectionMatrix(),
            blocks = buildRaycastTargets(blocksSnapshot, includeBaseplate = true)
        ) ?: return

        val target = computeSpanAnchor(
            hit.adjacentGridCell, hit.hitFaceNormal,
            dragged.spanX, dragged.spanY, dragged.spanZ
        )
        val cellChanged = target != ghostWorldCell
        ghostWorldCell = target
        ghostSpanX = dragged.spanX
        ghostSpanY = dragged.spanY
        ghostSpanZ = dragged.spanZ
        ghostValid = isVolumeValidForPlacement(
            target.x, target.y, target.z,
            dragged.spanX, dragged.spanY, dragged.spanZ,
            blocksSnapshot, dragged.id
        )
        if (cellChanged && ghostValid) {
            callbacks?.onHapticSnap?.invoke()
        }
    }

    fun onMoveDragEnd() {
        val dragged = movingBlock
        val target = ghostWorldCell
        val valid = ghostValid
        movingBlock = null
        ghostWorldCell = null
        ghostValid = false

        if (dragged != null && target != null) {
            if (valid) {
                if (target.x != dragged.x || target.y != dragged.y || target.z != dragged.z) {
                    callbacks?.onHapticSnap?.invoke()
                    callbacks?.onMoveBlock?.invoke(dragged.id, target.x, target.y, target.z)
                }
            } else {
                callbacks?.onHapticInvalid?.invoke()
            }
        }
    }

    private fun computeSpanAnchor(
        adjacent: GridVector3i,
        normal: GridVector3i,
        spanX: Int,
        spanY: Int,
        spanZ: Int
    ): GridVector3i {
        val ax = if (normal.x < 0) adjacent.x - (spanX - 1) else adjacent.x
        val ay = if (normal.y < 0) adjacent.y - (spanY - 1) else adjacent.y
        val az = if (normal.z < 0) adjacent.z - (spanZ - 1) else adjacent.z
        return GridVector3i(ax, ay, az)
    }

    private fun buildRaycastTargets(
        blocks: List<WorldBlockEntity>,
        includeBaseplate: Boolean
    ): List<RaycastBlock> {
        val list = blocks.map { b ->
            RaycastBlock(b.id, b.x, b.y, b.z, b.spanX, b.spanY, b.spanZ)
        }.toMutableList()
        if (includeBaseplate) {
            list.add(RaycastBlock(BASEPLATE_ID, minIslandX, -1, -2, baseplateWidth, 1, 3))
        }
        return list
    }

    private fun isVolumeValidForPlacement(
        x: Int,
        y: Int,
        z: Int,
        spanX: Int,
        spanY: Int,
        spanZ: Int,
        blocks: List<WorldBlockEntity>,
        ignoreBlockId: Long
    ): Boolean {
        return GridOccupancy.isVolumeValidForPlacement(
            x = x,
            y = y,
            z = z,
            spanX = spanX,
            spanY = spanY,
            spanZ = spanZ,
            minIslandX = minIslandX,
            maxIslandX = maxIslandX,
            maxStackY = MAX_STACK_Y,
            blocks = blocks,
            ignoreBlockId = ignoreBlockId
        )
    }

    private fun initSkyQuad() {
        val quad = floatArrayOf(
            -1f, -1f, 0f,  0f, 0f, 1f,  0f, 0f,
             1f, -1f, 0f,  0f, 0f, 1f,  1f, 0f,
             1f,  1f, 0f,  0f, 0f, 1f,  1f, 1f,
            -1f, -1f, 0f,  0f, 0f, 1f,  0f, 0f,
             1f,  1f, 0f,  0f, 0f, 1f,  1f, 1f,
            -1f,  1f, 0f,  0f, 0f, 1f,  0f, 1f
        )
        val pair = createLineVao(quad)
        skyVaoId = pair.first
        skyVboId = pair.second
    }

    private fun rebuildGridLines() {
        if (gridVaoId != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(gridVaoId), 0)
            GLES30.glDeleteBuffers(1, intArrayOf(gridVboId), 0)
            gridVaoId = 0
            gridVboId = 0
        }
        initGridLines()
    }

    private fun initGridLines() {
        val lines = ArrayList<Float>()
        val y = -0.492f
        val minX = minIslandX
        val maxX = maxIslandX
        for (gx in minX..(maxX + 1)) {
            val fx = gx - 0.5f
            lines.addAll(listOf(fx, y, -2.5f, 0f, 1f, 0f, 0f, 0f))
            lines.addAll(listOf(fx, y,  0.5f, 0f, 1f, 0f, 0f, 0f))
        }
        for (gz in -2..1) {
            val fz = gz - 0.5f
            lines.addAll(listOf(minX - 0.5f, y, fz, 0f, 1f, 0f, 0f, 0f))
            lines.addAll(listOf(maxX + 0.5f, y, fz, 0f, 1f, 0f, 0f, 0f))
        }
        gridVertexCount = lines.size / 8
        val pair = createLineVao(lines.toFloatArray())
        gridVaoId = pair.first
        gridVboId = pair.second
    }

    private fun initCubeOutline() {
        val edges = floatArrayOf(
            -0.5f, -0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,   0.5f, -0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,
             0.5f, -0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,   0.5f, -0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,
             0.5f, -0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,  -0.5f, -0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,
            -0.5f, -0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,  -0.5f, -0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,
            -0.5f,  0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,   0.5f,  0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,
             0.5f,  0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,   0.5f,  0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,
             0.5f,  0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,  -0.5f,  0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,
            -0.5f,  0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,  -0.5f,  0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,  -0.5f,  0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,
             0.5f, -0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,   0.5f,  0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,
             0.5f, -0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,   0.5f,  0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,
            -0.5f, -0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f,  -0.5f,  0.5f,  0.5f, 0f, 1f, 0f, 0f, 0f
        )
        val pair = createLineVao(edges)
        outlineVaoId = pair.first
        outlineVboId = pair.second
    }

    private fun createLineVao(data: FloatArray): Pair<Int, Int> {
        val buffer = ByteBuffer.allocateDirect(data.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        buffer.position(0)

        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)

        val stride = 8 * Float.SIZE_BYTES
        GLES30.glBindVertexArray(vaos[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * Float.SIZE_BYTES, buffer, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * Float.SIZE_BYTES)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * Float.SIZE_BYTES)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
        return vaos[0] to vbos[0]
    }

    private fun drawBlockGeometry(
        viewProjectionMatrix: FloatArray,
        x: Int, y: Int, z: Int,
        spanX: Int, spanY: Int, spanZ: Int,
        r: Float, g: Float, b: Float, a: Float
    ) {
        setModelMvp(viewProjectionMatrix, x, y, z, spanX, spanY, spanZ)
        shaderProgram.setVector4f(baseColorLocation, r, g, b, a)
        cubeMesh.draw()
    }

    private fun drawTexturedBlock(
        viewProjectionMatrix: FloatArray,
        x: Int, y: Int, z: Int,
        spanX: Int, spanY: Int, spanZ: Int,
        frontTextureId: Int, sideTextureId: Int,
        offsetY: Float = 0.0f,
        scaleFactor: Float = 1.0f
    ) {
        setModelMvp(viewProjectionMatrix, x, y, z, spanX, spanY, spanZ, offsetY, scaleFactor)
        shaderProgram.setInt(useTextureLocation, 1)
        shaderProgram.setVector4f(baseColorLocation, 1.0f, 1.0f, 1.0f, 1.0f)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, frontTextureId)
        cubeMesh.drawFrontFace()

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sideTextureId)
        cubeMesh.drawOtherFaces()
    }

    private fun drawTexturedBaseplate(viewProjectionMatrix: FloatArray) {
        shaderProgram.setInt(useTextureLocation, 1)
        shaderProgram.setVector4f(baseColorLocation, 1.0f, 1.0f, 1.0f, 1.0f)

        val minX = minIslandX
        val maxX = maxIslandX

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureAtlas.baseplateTopTextureId)
        for (bx in minX..maxX) {
            for (bz in -2..0) {
                setModelMvp(viewProjectionMatrix, bx, -1, bz, 1, 1, 1)
                cubeMesh.drawTopFace()
            }
        }

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureAtlas.baseplateSideTextureId)
        for (bx in minX..maxX) {
            for (bz in -2..0) {
                setModelMvp(viewProjectionMatrix, bx, -1, bz, 1, 1, 1)
                cubeMesh.drawSideFaces()
            }
        }

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureAtlas.baseplateBottomTextureId)
        for (bx in minX..maxX) {
            for (bz in -2..0) {
                setModelMvp(viewProjectionMatrix, bx, -1, bz, 1, 1, 1)
                cubeMesh.drawBottomFace()
            }
        }
    }

    private fun setModelMvp(
        viewProjectionMatrix: FloatArray,
        x: Int, y: Int, z: Int,
        spanX: Int, spanY: Int, spanZ: Int,
        offsetY: Float = 0.0f,
        scaleFactor: Float = 1.0f
    ) {
        val centerX = x + (spanX - 1) * 0.5f
        val centerY = y + (spanY - 1) * 0.5f + offsetY
        val centerZ = z + (spanZ - 1) * 0.5f

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, centerX, centerY, centerZ)
        Matrix.scaleM(
            modelMatrix, 0,
            spanX.toFloat() * scaleFactor,
            spanY.toFloat() * scaleFactor,
            spanZ.toFloat() * scaleFactor
        )
        Matrix.multiplyMM(mvpMatrix, 0, viewProjectionMatrix, 0, modelMatrix, 0)
        shaderProgram.setMatrix4fv(mvpMatrixLocation, mvpMatrix)
    }

    fun release() {
        if (::shaderProgram.isInitialized) shaderProgram.delete()
        if (::skyShaderProgram.isInitialized) skyShaderProgram.delete()
        if (::cubeMesh.isInitialized) cubeMesh.release()
        textureAtlas.release()

        val vaos = intArrayOf(skyVaoId, gridVaoId, outlineVaoId).filter { it != 0 }.toIntArray()
        val vbos = intArrayOf(skyVboId, gridVboId, outlineVboId).filter { it != 0 }.toIntArray()
        if (vaos.isNotEmpty()) GLES30.glDeleteVertexArrays(vaos.size, vaos, 0)
        if (vbos.isNotEmpty()) GLES30.glDeleteBuffers(vbos.size, vbos, 0)
        skyVaoId = 0; skyVboId = 0
        gridVaoId = 0; gridVboId = 0
        outlineVaoId = 0; outlineVboId = 0
    }

    private companion object {
        const val TAG = "VoxelGL"
        const val BASEPLATE_ID = -1L
        const val MAX_STACK_Y = 3
        const val OUTLINE_VERTEX_COUNT = 24
        const val GHOST_FLASH_NANOS = 650_000_000L

        const val SKY_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 2) in vec2 aTexCoord;
out float vGrad;
void main() {
    gl_Position = vec4(aPosition.xy, 0.999, 1.0);
    vGrad = aTexCoord.y;
}
"""

        const val SKY_FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in float vGrad;
uniform vec4 uTopColor;
uniform vec4 uBottomColor;
out vec4 fragColor;
void main() {
    fragColor = mix(uBottomColor, uTopColor, clamp(vGrad, 0.0, 1.0));
}
"""
    }
}
