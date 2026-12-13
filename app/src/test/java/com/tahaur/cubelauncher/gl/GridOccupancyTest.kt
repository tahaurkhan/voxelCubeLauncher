package com.tahaur.cubelauncher.gl

import com.tahaur.cubelauncher.data.db.WorldBlockEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridOccupancyTest {

    private val minX = -7
    private val maxX = 7
    private val maxStackY = 4

    private fun block(
        id: Long,
        x: Int,
        y: Int,
        z: Int,
        spanX: Int = 1,
        spanY: Int = 1,
        spanZ: Int = 1
    ) = WorldBlockEntity(
        id = id,
        pageIndex = 0,
        x = x,
        y = y,
        z = z,
        spanX = spanX,
        spanY = spanY,
        spanZ = spanZ,
        blockType = "APP",
        packageName = "com.example.app$id"
    )

    @Test
    fun validMultiSpanPlacement_returnsTrueWhenWithinBoundsAndUnoccupied() {
        val existing = listOf(block(1L, x = -2, y = 0, z = 0))
        // 3x1x1 widget at x=0..2, y=0, z=0
        val valid = GridOccupancy.isVolumeValidForPlacement(
            x = 0, y = 0, z = 0,
            spanX = 3, spanY = 1, spanZ = 1,
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = existing
        )
        assertTrue(valid)
    }

    @Test
    fun outOfIslandBounds_returnsFalse() {
        // Extends past maxX (6 + 3 - 1 = 8 > 7)
        val exceedsRight = GridOccupancy.isVolumeValidForPlacement(
            x = 6, y = 0, z = 0,
            spanX = 3, spanY = 1, spanZ = 1,
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = emptyList()
        )
        assertFalse(exceedsRight)

        // Exceeds Z range (-2..0)
        val exceedsZ = GridOccupancy.isVolumeValidForPlacement(
            x = 0, y = 0, z = 1,
            spanX = 1, spanY = 1, spanZ = 1,
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = emptyList()
        )
        assertFalse(exceedsZ)
    }

    @Test
    fun heightCapValidation_rejectsAboveMaxStackYOrBelowZero() {
        val atCap = GridOccupancy.isVolumeValidForPlacement(
            x = 0, y = 3, z = 0,
            spanX = 2, spanY = 2, spanZ = 1, // y=3..4 (within 0..4)
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = emptyList()
        )
        assertTrue(atCap)

        val aboveCap = GridOccupancy.isVolumeValidForPlacement(
            x = 0, y = 4, z = 0,
            spanX = 2, spanY = 2, spanZ = 1, // y=4..5 (exceeds 4)
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = emptyList()
        )
        assertFalse(aboveCap)

        val belowFloor = GridOccupancy.isVolumeValidForPlacement(
            x = 0, y = -1, z = 0,
            spanX = 1, spanY = 1, spanZ = 1,
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = emptyList()
        )
        assertFalse(belowFloor)
    }

    @Test
    fun multiBlockOverlap_rejectsCollisionUnlessIgnoredId() {
        val existing = listOf(
            block(id = 42L, x = 1, y = 0, z = -1, spanX = 2, spanY = 2, spanZ = 1)
        )

        // Overlaps (2, 1, -1)
        val overlaps = GridOccupancy.isVolumeValidForPlacement(
            x = 2, y = 1, z = -1,
            spanX = 2, spanY = 1, spanZ = 1,
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = existing
        )
        assertFalse(overlaps)

        // Moving block 42 onto a footprint overlapping its old position is allowed when ignored
        val selfMove = GridOccupancy.isVolumeValidForPlacement(
            x = 2, y = 0, z = -1,
            spanX = 2, spanY = 2, spanZ = 1,
            minIslandX = minX, maxIslandX = maxX, maxStackY = maxStackY,
            blocks = existing,
            ignoreBlockId = 42L
        )
        assertTrue(selfMove)
    }
}
