package com.tahaur.cubelauncher.ui

import com.tahaur.cubelauncher.data.db.WorldBlockEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BaseplatePlacementHelperTest {

    private fun block(
        id: Long,
        x: Int,
        y: Int = 0,
        z: Int = 0,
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
    fun boundsForWidth_clampsAndCentersOddAndEvenWidths() {
        assertEquals(-7..7, BaseplatePlacementHelper.boundsForWidth(10))
        assertEquals(-7..7, BaseplatePlacementHelper.boundsForWidth(15))
        assertEquals(-8..7, BaseplatePlacementHelper.boundsForWidth(16))
        assertEquals(-10..9, BaseplatePlacementHelper.boundsForWidth(20))
        assertEquals(-10..9, BaseplatePlacementHelper.boundsForWidth(25))
    }

    @Test
    fun blocksOutsideWidth_detectsSingleAndMultiSpanEdgeBlocks() {
        val blocks = listOf(
            block(1L, x = -8, z = 0),              // outside width 15 (-7..7)
            block(2L, x = 0, z = 0),               // inside
            block(3L, x = 6, z = -1, spanX = 3),   // spans 6..8 -> outside width 15
            block(4L, x = 7, z = -2)               // on edge of width 15 -> inside
        )

        val outside15 = BaseplatePlacementHelper.blocksOutsideWidth(blocks, 15)
        assertEquals(listOf(1L, 3L), outside15.map { it.id })

        val outside16 = BaseplatePlacementHelper.blocksOutsideWidth(blocks, 16)
        assertEquals(listOf(3L), outside16.map { it.id })
    }

    @Test
    fun findFirstAvailableBaseplateCell_spiralsFromCenterAndFrontRow() {
        assertEquals(0 to 0, BaseplatePlacementHelper.findFirstAvailableBaseplateCell(emptyList(), 15))

        val withCenter = listOf(block(1L, x = 0, z = 0))
        assertEquals(-1 to 0, BaseplatePlacementHelper.findFirstAvailableBaseplateCell(withCenter, 15))

        val withCenterAndLeft = listOf(block(1L, x = 0, z = 0), block(2L, x = -1, z = 0))
        assertEquals(1 to 0, BaseplatePlacementHelper.findFirstAvailableBaseplateCell(withCenterAndLeft, 15))
    }

    @Test
    fun findFirstAvailableBaseplateCell_respectsMultiSpanAndIgnoresUpperLayers() {
        val blocks = listOf(
            block(1L, x = -1, y = 0, z = 0, spanX = 3, spanY = 1, spanZ = 1), // covers -1, 0, 1 on z=0
            block(2L, x = -2, y = 1, z = 0) // stacked at y=1, does not block y=0
        )
        assertEquals(-2 to 0, BaseplatePlacementHelper.findFirstAvailableBaseplateCell(blocks, 15))
    }

    @Test
    fun findFirstAvailableBaseplateCell_spillsToBackRowsAndReturnsNullWhenFull() {
        val frontRowFull = (-7..7).mapIndexed { idx, x -> block(idx.toLong(), x = x, z = 0) }
        assertEquals(0 to -1, BaseplatePlacementHelper.findFirstAvailableBaseplateCell(frontRowFull, 15))

        val allFull = buildList {
            var id = 1L
            for (z in listOf(0, -1, -2)) {
                for (x in -7..7) {
                    add(block(id++, x = x, z = z))
                }
            }
        }
        assertTrue(allFull.size == 45)
        assertNull(BaseplatePlacementHelper.findFirstAvailableBaseplateCell(allFull, 15))
    }
}
