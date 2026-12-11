package com.tahaur.cubelauncher.camera

import android.opengl.GLES30
import android.opengl.Matrix
import com.tahaur.cubelauncher.gl.CubeMesh
import com.tahaur.cubelauncher.gl.ShaderProgram
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Blocky Minecraft-style first-person hand pinned to the bottom-right viewport.
 * Renders in its own depth-cleared pass with walking bobbing, punch swing, and held block in Build Mode.
 */
class FirstPersonHand {

    private val handProjection = FloatArray(16)
    private val baseTransform = FloatArray(16)
    private val partModel = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var bobPhase: Float = 0.0f
    private var bobIntensity: Float = 0.0f

    private var swingProgress: Float = 0.0f
    private var isSwinging: Boolean = false

    private var viewportAspect: Float = 1.0f

    fun onViewportChanged(width: Int, height: Int) {
        viewportAspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(handProjection, 0, HAND_FOV_DEGREES, viewportAspect, 0.05f, 10.0f)
    }

    fun triggerSwing() {
        isSwinging = true
        swingProgress = 0.0f
    }

    fun update(dtSeconds: Float, cameraSpeed: Float) {
        val targetIntensity = (cameraSpeed / REFERENCE_WALK_SPEED).coerceIn(0.0f, 1.0f)
        val lerpRate = if (targetIntensity > bobIntensity) 10.0f else 7.0f
        bobIntensity += (targetIntensity - bobIntensity) * (1.0f - exp(-lerpRate * dtSeconds))

        if (bobIntensity > 0.005f) {
            bobPhase += dtSeconds * (BOB_BASE_FREQ + cameraSpeed * BOB_SPEED_FREQ)
            if (bobPhase > TWO_PI) {
                bobPhase -= TWO_PI
            }
        }

        if (isSwinging) {
            swingProgress += dtSeconds / SWING_DURATION_SEC
            if (swingProgress >= 1.0f) {
                swingProgress = 0.0f
                isSwinging = false
            }
        }
    }

    fun draw(
        shaderProgram: ShaderProgram,
        cubeMesh: CubeMesh,
        mvpMatrixLocation: Int,
        baseColorLocation: Int,
        useTextureLocation: Int,
        isBuildMode: Boolean = false,
        heldFrontTexId: Int = 0,
        heldSideTexId: Int = 0
    ) {
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)

        val bobX = cos(bobPhase) * 0.024f * bobIntensity
        val bobY = abs(sin(bobPhase)) * 0.032f * bobIntensity

        val swingAngle = if (isSwinging) sin(swingProgress * PI.toFloat()) * -38.0f else 0.0f
        val swingForward = if (isSwinging) sin(swingProgress * PI.toFloat()) * 0.16f else 0.0f

        val halfHeight = abs(HAND_OFFSET_Z) *
            kotlin.math.tan(Math.toRadians(HAND_FOV_DEGREES * 0.5)).toFloat()
        val halfWidth = halfHeight * viewportAspect
        val handX = halfWidth * 0.62f
        val handY = -halfHeight * 0.72f

        Matrix.setIdentityM(baseTransform, 0)
        Matrix.translateM(
            baseTransform, 0,
            handX + bobX,
            handY + bobY,
            HAND_OFFSET_Z + swingForward
        )
        Matrix.rotateM(baseTransform, 0, -24.0f, 0.0f, 1.0f, 0.0f)
        Matrix.rotateM(baseTransform, 0, 22.0f + swingAngle, 1.0f, 0.0f, 0.0f)
        Matrix.rotateM(baseTransform, 0, -14.0f, 0.0f, 0.0f, 1.0f)

        shaderProgram.setInt(useTextureLocation, 0)

        // Forearm / hand block (skin tone)
        drawPart(
            shaderProgram = shaderProgram,
            cubeMesh = cubeMesh,
            mvpMatrixLocation = mvpMatrixLocation,
            baseColorLocation = baseColorLocation,
            localX = 0.0f,
            localY = 0.0f,
            localZ = 0.0f,
            scaleX = 0.28f,
            scaleY = 0.28f,
            scaleZ = 0.85f,
            r = 0.86f,
            g = 0.67f,
            b = 0.54f
        )

        // Sleeve cuff block
        drawPart(
            shaderProgram = shaderProgram,
            cubeMesh = cubeMesh,
            mvpMatrixLocation = mvpMatrixLocation,
            baseColorLocation = baseColorLocation,
            localX = 0.0f,
            localY = 0.0f,
            localZ = 0.34f,
            scaleX = 0.32f,
            scaleY = 0.32f,
            scaleZ = 0.32f,
            r = 0.18f,
            g = 0.52f,
            b = 0.68f
        )

        // Held block in Build Mode
        if (isBuildMode && (heldFrontTexId != 0 || heldSideTexId != 0)) {
            System.arraycopy(baseTransform, 0, partModel, 0, 16)
            Matrix.translateM(partModel, 0, -0.06f, 0.20f, -0.36f)
            Matrix.rotateM(partModel, 0, 18.0f, 0.0f, 1.0f, 0.0f)
            Matrix.scaleM(partModel, 0, 0.28f, 0.28f, 0.28f)
            Matrix.multiplyMM(mvpMatrix, 0, handProjection, 0, partModel, 0)
            shaderProgram.setMatrix4fv(mvpMatrixLocation, mvpMatrix)

            if (heldFrontTexId != 0) {
                shaderProgram.setInt(useTextureLocation, 1)
                shaderProgram.setVector4f(baseColorLocation, 1.0f, 1.0f, 1.0f, 1.0f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, heldFrontTexId)
                cubeMesh.drawFrontFace()
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, heldSideTexId)
                cubeMesh.drawOtherFaces()
            } else {
                shaderProgram.setInt(useTextureLocation, 1)
                shaderProgram.setVector4f(baseColorLocation, 0.72f, 0.92f, 1.0f, 1.0f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, heldSideTexId)
                cubeMesh.draw()
            }
        }
    }

    private fun drawPart(
        shaderProgram: ShaderProgram,
        cubeMesh: CubeMesh,
        mvpMatrixLocation: Int,
        baseColorLocation: Int,
        localX: Float,
        localY: Float,
        localZ: Float,
        scaleX: Float,
        scaleY: Float,
        scaleZ: Float,
        r: Float,
        g: Float,
        b: Float
    ) {
        System.arraycopy(baseTransform, 0, partModel, 0, 16)
        Matrix.translateM(partModel, 0, localX, localY, localZ)
        Matrix.scaleM(partModel, 0, scaleX, scaleY, scaleZ)
        Matrix.multiplyMM(mvpMatrix, 0, handProjection, 0, partModel, 0)

        shaderProgram.setMatrix4fv(mvpMatrixLocation, mvpMatrix)
        shaderProgram.setVector4f(baseColorLocation, r, g, b, 1.0f)
        cubeMesh.draw()
    }

    private companion object {
        const val HAND_FOV_DEGREES = 52.0f
        const val HAND_OFFSET_Z = -1.35f

        const val REFERENCE_WALK_SPEED = 4.5f
        const val BOB_BASE_FREQ = 5.5f
        const val BOB_SPEED_FREQ = 1.6f
        const val SWING_DURATION_SEC = 0.15f
        const val TWO_PI = (2.0 * PI).toFloat()
    }
}
