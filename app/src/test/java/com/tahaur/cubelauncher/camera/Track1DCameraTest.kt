package com.tahaur.cubelauncher.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Track1DCameraTest {

    @Test
    fun onDrag_movesCameraAlongXAxis() {
        val camera = Track1DCamera(minX = -7f, maxX = 7f)
        camera.onDrag(deltaXWorld = 2.5f, dtSeconds = 0.016f)
        assertEquals(-2.5f, camera.cameraX, 1e-4f)
        assertTrue(camera.currentSpeed > 0f)
    }

    @Test
    fun onDrag_clampsToLeftAndRightBoundaries() {
        val camera = Track1DCamera(minX = -5f, maxX = 5f)

        camera.onDrag(deltaXWorld = 20f, dtSeconds = 0.016f)
        assertEquals(-5f, camera.cameraX, 1e-4f)

        camera.onDrag(deltaXWorld = -30f, dtSeconds = 0.016f)
        assertEquals(5f, camera.cameraX, 1e-4f)
    }

    @Test
    fun multiPageIslandBounds_allowMovingAcrossPagesAndClamping() {
        val pageCount = 3
        val minIsland = -7f
        val maxIsland = 7f + (pageCount - 1) * Track1DCamera.ISLAND_STRIDE
        val camera = Track1DCamera(minX = minIsland, maxX = maxIsland)

        assertEquals(25f, maxIsland, 1e-4f)

        // Fling right (negative flingVelocityWorld moves camera +X)
        camera.onFling(flingVelocityWorld = -20f)
        repeat(10) {
            camera.update(0.05f)
        }
        assertTrue(camera.cameraX > 0f)
        assertTrue(camera.cameraX <= maxIsland)

        // Force past max bound and verify clamping
        camera.onDrag(deltaXWorld = -100f, dtSeconds = 0.016f)
        assertEquals(maxIsland, camera.cameraX, 1e-4f)
    }

    @Test
    fun setBoundsAndRecenter_respectsUpdatedLimits() {
        val camera = Track1DCamera(minX = -10f, maxX = 10f)
        camera.onDrag(deltaXWorld = -8f, dtSeconds = 0.016f)
        assertEquals(8f, camera.cameraX, 1e-4f)

        camera.setBounds(minX = -4f, maxX = 4f)
        assertEquals(4f, camera.cameraX, 1e-4f)

        camera.recenter()
        assertEquals(0f, camera.cameraX, 1e-4f)
        assertEquals(0f, camera.currentSpeed, 1e-4f)
    }
}
