package com.tahaur.cubelauncher.gl

import com.tahaur.cubelauncher.data.db.WorldBlockEntity

/**
 * Pure-Kotlin integer-grid placement bounds, height-cap, and multi-block overlap validator.
 */
object GridOccupancy {

    const val MIN_Z = -2
    const val MAX_Z = 0

    fun isVolumeValidForPlacement(
        x: Int,
        y: Int,
        z: Int,
        spanX: Int,
        spanY: Int,
        spanZ: Int,
        minIslandX: Int,
        maxIslandX: Int,
        maxStackY: Int,
        blocks: List<WorldBlockEntity>,
        ignoreBlockId: Long = -1L
    ): Boolean {
        if (spanX <= 0 || spanY <= 0 || spanZ <= 0) return false
        for (cx in x until (x + spanX)) {
            for (cy in y until (y + spanY)) {
                for (cz in z until (z + spanZ)) {
                    if (cx !in minIslandX..maxIslandX || cy !in 0..maxStackY || cz !in MIN_Z..MAX_Z) {
                        return false
                    }
                    val occupied = blocks.any { b ->
                        b.id != ignoreBlockId &&
                            cx in b.x until (b.x + b.spanX) &&
                            cy in b.y until (b.y + b.spanY) &&
                            cz in b.z until (b.z + b.spanZ)
                    }
                    if (occupied) return false
                }
            }
        }
        return true
    }
}
