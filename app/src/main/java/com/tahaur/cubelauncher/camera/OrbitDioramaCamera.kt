package com.tahaur.cubelauncher.camera

import kotlin.math.cos
import kotlin.math.sin

/**
 * 360-degree spherical orbit and pinch-to-zoom overview camera for the floating island.
 */
class OrbitDioramaCamera {

    var yawDegrees: Float = DEFAULT_YAW
        private set
    var pitchDegrees: Float = DEFAULT_PITCH
        private set
    var distance: Float = DEFAULT_DISTANCE
        private set

    var targetCenterX: Float = 0.0f

    fun onOrbitDrag(deltaPixelsX: Float, deltaPixelsY: Float) {
        yawDegrees = (yawDegrees - deltaPixelsX * ORBIT_SENSITIVITY) % 360.0f
        pitchDegrees = (pitchDegrees + deltaPixelsY * PITCH_SENSITIVITY).coerceIn(MIN_PITCH, MAX_PITCH)
    }

    fun onPinchZoom(scaleFactor: Float) {
        if (scaleFactor <= 0.0f) return
        distance = (distance / scaleFactor).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    fun computeEyeAndTarget(
        outEye: FloatArray,
        outTarget: FloatArray,
        distanceMultiplier: Float = 1.0f
    ) {
        val yawRad = Math.toRadians(yawDegrees.toDouble())
        val pitchRad = Math.toRadians(pitchDegrees.toDouble())

        val effectiveDistance = distance * distanceMultiplier
        val horiz = effectiveDistance * cos(pitchRad).toFloat()
        outEye[0] = targetCenterX + horiz * sin(yawRad).toFloat()
        outEye[1] = TARGET_Y + effectiveDistance * sin(pitchRad).toFloat()
        outEye[2] = TARGET_Z + horiz * cos(yawRad).toFloat()

        outTarget[0] = targetCenterX
        outTarget[1] = TARGET_Y
        outTarget[2] = TARGET_Z
    }

    private companion object {
        const val TARGET_X = 0.0f
        const val TARGET_Y = 0.2f
        const val TARGET_Z = -1.0f

        const val DEFAULT_YAW = 30.0f
        const val DEFAULT_PITCH = 32.0f
        const val DEFAULT_DISTANCE = 11.5f

        const val MIN_PITCH = 12.0f
        const val MAX_PITCH = 80.0f
        const val MIN_DISTANCE = 5.5f
        const val MAX_DISTANCE = 18.0f

        const val ORBIT_SENSITIVITY = 0.28f
        const val PITCH_SENSITIVITY = 0.22f
    }
}
