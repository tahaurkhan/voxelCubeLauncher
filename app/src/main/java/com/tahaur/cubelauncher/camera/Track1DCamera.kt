package com.tahaur.cubelauncher.camera

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * 1D X-axis track camera with smooth velocity inertia, multi-page island offsets,
 * and hard island-edge clamping.
 */
class Track1DCamera(
    private var minX: Float = -7.0f,
    private var maxX: Float = 7.0f
) {
    var cameraX: Float = 0.0f
        private set

    private var velocityX: Float = 0.0f
    private var lastStepSpeed: Float = 0.0f
    var onSnapTick: (() -> Unit)? = null

    /** Instantaneous horizontal speed in world units/sec (used for hand walk bobbing). */
    val currentSpeed: Float
        get() = maxOf(abs(velocityX), lastStepSpeed)

    fun setBounds(minX: Float, maxX: Float) {
        this.minX = minX
        this.maxX = maxOf(minX, maxX)
        cameraX = cameraX.coerceIn(this.minX, this.maxX)
    }

    fun recenter() {
        cameraX = 0.0f.coerceIn(minX, maxX)
        velocityX = 0.0f
        lastStepSpeed = 0.0f
    }

    /**
     * Applies a horizontal drag delta in world units.
     * Dragging finger right (positive deltaXWorld) slides the camera left (-X).
     */
    fun onDrag(deltaXWorld: Float, dtSeconds: Float) {
        velocityX = 0.0f
        val prevX = cameraX
        cameraX = (cameraX - deltaXWorld).coerceIn(minX, maxX)
        checkSnapTick(prevX, cameraX)
        val safeDt = dtSeconds.coerceAtLeast(1f / 120f)
        lastStepSpeed = abs(cameraX - prevX) / safeDt
    }

    /**
     * Applies a release fling velocity in world units/sec (same sign convention as drag).
     */
    fun onFling(flingVelocityWorld: Float) {
        velocityX = (-flingVelocityWorld).coerceIn(-MAX_FLING_SPEED, MAX_FLING_SPEED)
    }

    fun stopInertia() {
        velocityX = 0.0f
        lastStepSpeed = 0.0f
    }

    fun update(dtSeconds: Float) {
        if (abs(velocityX) > VELOCITY_EPSILON) {
            val prevX = cameraX
            cameraX = (cameraX + velocityX * dtSeconds).coerceIn(minX, maxX)
            checkSnapTick(prevX, cameraX)
            if (cameraX == minX || cameraX == maxX) {
                velocityX = 0.0f
            } else {
                velocityX *= exp(-INERTIA_DAMPING * dtSeconds)
            }
            lastStepSpeed = abs(cameraX - prevX) / dtSeconds.coerceAtLeast(1f / 120f)
        } else {
            velocityX = 0.0f
            lastStepSpeed *= exp(-IDLE_SPEED_DECAY * dtSeconds)
            if (lastStepSpeed < 0.01f) lastStepSpeed = 0.0f
        }
    }

    private fun checkSnapTick(prevX: Float, newX: Float) {
        if (prevX == newX) return
        val hitMin = prevX > minX && newX == minX
        val hitMax = prevX < maxX && newX == maxX
        val prevPage = (prevX / ISLAND_STRIDE).roundToInt()
        val newPage = (newX / ISLAND_STRIDE).roundToInt()
        if (hitMin || hitMax || prevPage != newPage) {
            onSnapTick?.invoke()
        }
    }

    fun computeViewMatrix(outViewMatrix: FloatArray) {
        Matrix.setLookAtM(
            outViewMatrix, 0,
            cameraX, EYE_Y, EYE_Z,
            cameraX, LOOK_Y, LOOK_Z,
            0.0f, 1.0f, 0.0f
        )
    }

    companion object {
        const val ISLAND_STRIDE = 9.0f
        const val EYE_Y = 1.15f
        const val EYE_Z = 7.8f
        const val LOOK_Y = 0.20f
        const val LOOK_Z = -4.5f

        private const val INERTIA_DAMPING = 5.5f
        const val IDLE_SPEED_DECAY = 14.0f
        const val VELOCITY_EPSILON = 0.015f
        const val MAX_FLING_SPEED = 24.0f
    }
}
