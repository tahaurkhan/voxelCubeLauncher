package com.tahaur.cubelauncher.ui

import com.tahaur.cubelauncher.data.db.WorldBlockEntity

/**
 * Pure grid helpers for baseplate bounds, shrink impact checks, and auto-placing apps
 * from the InventoryDrawer onto the nearest free cell.
 */
object BaseplatePlacementHelper {

    private val Z_ROW_PRIORITY = listOf(0, -1, -2)

    fun boundsForWidth(width: Int): IntRange {
        val clamped = width.coerceIn(15, 20)
        val minX = -(clamped / 2)
        val maxX = minX + clamped - 1
        return minX..maxX
    }

    fun blocksOutsideWidth(blocks: List<WorldBlockEntity>, targetWidth: Int): List<WorldBlockEntity> {
        val bounds = boundsForWidth(targetWidth)
        return blocks.filter { b ->
            b.x < bounds.first || (b.x + b.spanX - 1) > bounds.last
        }
    }

    fun findFirstAvailableBaseplateCell(
        existingBlocks: List<WorldBlockEntity>,
        baseplateWidth: Int
    ): Pair<Int, Int>? {
        val bounds = boundsForWidth(baseplateWidth)
        val xOrder = buildList {
            if (0 in bounds) add(0)
            for (offset in 1..baseplateWidth) {
                if (-offset in bounds) add(-offset)
                if (offset in bounds) add(offset)
            }
        }
        for (z in Z_ROW_PRIORITY) {
            for (x in xOrder) {
                val occupied = existingBlocks.any { b ->
                    x in b.x until (b.x + b.spanX) &&
                        0 in b.y until (b.y + b.spanY) &&
                        z in b.z until (b.z + b.spanZ)
                }
                if (!occupied) {
                    return x to z
                }
            }
        }
        return null
    }
}
