package com.tahaur.cubelauncher.camera

import android.opengl.Matrix

/**
 * Unified camera state machine smoothly transitioning between 1D Track and 360° Orbit Diorama.
 */
class CameraController {

    enum class Mode {
        TRACK_1D,
        ORBIT_DIORAMA
    }

    var mode: Mode = Mode.TRACK_1D
        private set

    val track1DCamera = Track1DCamera()
    val orbitDioramaCamera = OrbitDioramaCamera()

    private var transitionProgress: Float = 0.0f // 0f = TRACK_1D, 1f = ORBIT_DIORAMA

    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val viewProjectionMatrix = FloatArray(16)

    private val orbitEye = FloatArray(3)
    private val orbitTarget = FloatArray(3)

    private var viewportWidth: Int = 1
    private var viewportHeight: Int = 1
    private var viewportAspect: Float = 1.0f

    val currentSpeed: Float
        get() = if (mode == Mode.TRACK_1D && transitionProgress < 0.1f) {
            track1DCamera.currentSpeed
        } else {
            0.0f
        }

    fun setMode(newMode: Mode) {
        if (mode == newMode) return
        mode = newMode
        track1DCamera.stopInertia()
    }

    fun toggleMode(): Mode {
        val next = if (mode == Mode.TRACK_1D) Mode.ORBIT_DIORAMA else Mode.TRACK_1D
        setMode(next)
        return next
    }

    fun onViewportChanged(width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        viewportAspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val effectiveFov = if (viewportAspect < 1.0f) {
            val portraitFactor = (1.0f / viewportAspect.coerceAtLeast(0.45f)).coerceIn(1.0f, 2.2f)
            (FOV_DEGREES + (portraitFactor - 1.0f) * 14.0f).coerceAtMost(62.0f)
        } else {
            FOV_DEGREES
        }
        Matrix.perspectiveM(projectionMatrix, 0, effectiveFov, viewportAspect, NEAR_PLANE, FAR_PLANE)
    }

    fun onSingleFingerDrag(deltaPixelsX: Float, deltaPixelsY: Float, dtSeconds: Float) {
        when (mode) {
            Mode.TRACK_1D -> {
                val deltaWorld = (deltaPixelsX / viewportWidth.toFloat()) * WORLD_SPAN_AT_FRONT_ROW
                track1DCamera.onDrag(deltaWorld, dtSeconds)
            }
            Mode.ORBIT_DIORAMA -> {
                orbitDioramaCamera.onOrbitDrag(deltaPixelsX, deltaPixelsY)
            }
        }
    }

    fun onSingleFingerFling(velocityPixelsX: Float) {
        if (mode == Mode.TRACK_1D) {
            val velocityWorld = (velocityPixelsX / viewportWidth.toFloat()) * WORLD_SPAN_AT_FRONT_ROW
            track1DCamera.onFling(velocityWorld)
        }
    }

    fun onPinchZoom(scaleFactor: Float, cumulativeScale: Float): Mode? {
        if (mode == Mode.TRACK_1D) {
            if (cumulativeScale > PINCH_OUT_SWITCH_THRESHOLD) {
                setMode(Mode.ORBIT_DIORAMA)
                return Mode.ORBIT_DIORAMA
            }
            return null
        }
        if (cumulativeScale < PINCH_IN_SWITCH_THRESHOLD) {
            setMode(Mode.TRACK_1D)
            return Mode.TRACK_1D
        }
        orbitDioramaCamera.onPinchZoom(scaleFactor)
        return null
    }

    fun stopInertia() {
        track1DCamera.stopInertia()
    }

    fun update(dtSeconds: Float) {
        track1DCamera.update(dtSeconds)

        val targetProgress = if (mode == Mode.ORBIT_DIORAMA) 1.0f else 0.0f
        if (transitionProgress != targetProgress) {
            val step = dtSeconds / TRANSITION_DURATION_SEC
            transitionProgress = if (targetProgress > transitionProgress) {
                (transitionProgress + step).coerceAtMost(1.0f)
            } else {
                (transitionProgress - step).coerceAtLeast(0.0f)
            }
        }

        val smoothT = transitionProgress * transitionProgress * (3.0f - 2.0f * transitionProgress)

        val portraitPullback = if (viewportAspect < 1.0f) {
            ((1.0f - viewportAspect) * 3.2f).coerceIn(0.0f, 1.8f)
        } else {
            0.0f
        }
        val trackEyeX = track1DCamera.cameraX
        val trackEyeY = Track1DCamera.EYE_Y + portraitPullback * 0.18f
        val trackEyeZ = Track1DCamera.EYE_Z + portraitPullback
        val trackLookX = track1DCamera.cameraX
        val trackLookY = Track1DCamera.LOOK_Y - portraitPullback * 0.05f
        val trackLookZ = Track1DCamera.LOOK_Z

        val orbitDistanceMultiplier = if (viewportAspect < 1.0f) {
            (1.0f + (1.0f - viewportAspect) * 0.65f).coerceIn(1.0f, 1.45f)
        } else {
            1.0f
        }
        orbitDioramaCamera.targetCenterX = 0.0f
        orbitDioramaCamera.computeEyeAndTarget(orbitEye, orbitTarget, orbitDistanceMultiplier)

        val eyeX = lerp(trackEyeX, orbitEye[0], smoothT)
        val eyeY = lerp(trackEyeY, orbitEye[1], smoothT)
        val eyeZ = lerp(trackEyeZ, orbitEye[2], smoothT)

        val lookX = lerp(trackLookX, orbitTarget[0], smoothT)
        val lookY = lerp(trackLookY, orbitTarget[1], smoothT)
        val lookZ = lerp(trackLookZ, orbitTarget[2], smoothT)

        Matrix.setLookAtM(
            viewMatrix, 0,
            eyeX, eyeY, eyeZ,
            lookX, lookY, lookZ,
            0.0f, 1.0f, 0.0f
        )
        Matrix.multiplyMM(viewProjectionMatrix, 0, projectionMatrix, 0, viewMatrix, 0)
    }

    fun getViewProjectionMatrix(): FloatArray = viewProjectionMatrix

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private companion object {
        const val FOV_DEGREES = 45.0f
        const val NEAR_PLANE = 0.1f
        const val FAR_PLANE = 100.0f
        const val WORLD_SPAN_AT_FRONT_ROW = 6.5f
        const val TRANSITION_DURATION_SEC = 0.42f
        const val PINCH_OUT_SWITCH_THRESHOLD = 1.22f
        const val PINCH_IN_SWITCH_THRESHOLD = 0.72f
    }
}
