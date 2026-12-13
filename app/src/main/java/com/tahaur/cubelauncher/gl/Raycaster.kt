package com.tahaur.cubelauncher.gl

import android.opengl.Matrix
import kotlin.math.floor
import kotlin.math.sqrt

data class GridVector3i(val x: Int, val y: Int, val z: Int) {
    operator fun plus(other: GridVector3i): GridVector3i {
        return GridVector3i(x + other.x, y + other.y, z + other.z)
    }
}

data class RaycastBlock(
    val id: Long,
    val x: Int,
    val y: Int,
    val z: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val spanZ: Int = 1
)

data class HitResult(
    val blockId: Long,
    val hitFaceNormal: GridVector3i,
    val adjacentGridCell: GridVector3i,
    val hitUvU: Float = 0.5f,
    val hitUvV: Float = 0.5f
)

/**
 * Screen-to-world raycaster performing discrete integer-grid AABB slab intersection.
 */
object Raycaster {

    fun raycast(
        screenX: Float,
        screenY: Float,
        viewportWidth: Int,
        viewportHeight: Int,
        viewProjectionMatrix: FloatArray,
        blocks: List<RaycastBlock>
    ): HitResult? {
        if (viewportWidth <= 0 || viewportHeight <= 0 || blocks.isEmpty()) return null

        val invVP = FloatArray(16)
        if (!Matrix.invertM(invVP, 0, viewProjectionMatrix, 0)) {
            return null
        }

        val ndcX = (2.0f * screenX) / viewportWidth.toFloat() - 1.0f
        val ndcY = 1.0f - (2.0f * screenY) / viewportHeight.toFloat()

        val nearPoint = floatArrayOf(ndcX, ndcY, -1.0f, 1.0f)
        val farPoint = floatArrayOf(ndcX, ndcY, 1.0f, 1.0f)
        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)

        Matrix.multiplyMV(nearWorld, 0, invVP, 0, nearPoint, 0)
        Matrix.multiplyMV(farWorld, 0, invVP, 0, farPoint, 0)

        if (nearWorld[3] == 0.0f || farWorld[3] == 0.0f) return null

        val ox = nearWorld[0] / nearWorld[3]
        val oy = nearWorld[1] / nearWorld[3]
        val oz = nearWorld[2] / nearWorld[3]

        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]

        var dx = fx - ox
        var dy = fy - oy
        var dz = fz - oz
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-6f) return null
        dx /= len
        dy /= len
        dz /= len

        return raycastWorldRay(ox, oy, oz, dx, dy, dz, blocks)
    }

    /**
     * Performs discrete integer-grid AABB slab intersection for a normalized world-space ray.
     */
    fun raycastWorldRay(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
        blocks: List<RaycastBlock>
    ): HitResult? {
        if (blocks.isEmpty()) return null
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-6f) return null
        val ndx = dx / len
        val ndy = dy / len
        val ndz = dz / len

        var closestT = Float.MAX_VALUE
        var bestHit: HitResult? = null

        for (block in blocks) {
            val minX = block.x - 0.5f
            val maxX = block.x + block.spanX - 0.5f
            val minY = block.y - 0.5f
            val maxY = block.y + block.spanY - 0.5f
            val minZ = block.z - 0.5f
            val maxZ = block.z + block.spanZ - 0.5f

            val hit = intersectAabb(
                ox, oy, oz,
                ndx, ndy, ndz,
                minX, maxX, minY, maxY, minZ, maxZ
            ) ?: continue

            val t = hit.t
            if (t < closestT) {
                closestT = t
                val hx = ox + ndx * t
                val hy = oy + ndy * t
                val hz = oz + ndz * t

                val hitCellX = floor(hx + 0.5f).toInt().coerceIn(block.x, block.x + block.spanX - 1)
                val hitCellY = floor(hy + 0.5f).toInt().coerceIn(block.y, block.y + block.spanY - 1)
                val hitCellZ = floor(hz + 0.5f).toInt().coerceIn(block.z, block.z + block.spanZ - 1)

                val hitCell = GridVector3i(hitCellX, hitCellY, hitCellZ)
                val u = ((hx - minX) / (maxX - minX)).coerceIn(0.0f, 1.0f)
                val v = (1.0f - (hy - minY) / (maxY - minY)).coerceIn(0.0f, 1.0f)
                bestHit = HitResult(
                    blockId = block.id,
                    hitFaceNormal = hit.normal,
                    adjacentGridCell = hitCell + hit.normal,
                    hitUvU = u,
                    hitUvV = v
                )
            }
        }

        return bestHit
    }

    private data class SlabHit(val t: Float, val normal: GridVector3i)

    private fun intersectAabb(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        minX: Float, maxX: Float,
        minY: Float, maxY: Float,
        minZ: Float, maxZ: Float
    ): SlabHit? {
        var tMin = 0.0f
        var tMax = Float.MAX_VALUE
        var nx = 0
        var ny = 0
        var nz = 0

        // X slab
        if (kotlin.math.abs(dx) < 1e-6f) {
            if (ox < minX || ox > maxX) return null
        } else {
            val invD = 1.0f / dx
            var t1 = (minX - ox) * invD
            var t2 = (maxX - ox) * invD
            var sign = -1
            if (t1 > t2) {
                val tmp = t1; t1 = t2; t2 = tmp
                sign = 1
            }
            if (t1 > tMin) {
                tMin = t1
                nx = sign; ny = 0; nz = 0
            }
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return null
        }

        // Y slab
        if (kotlin.math.abs(dy) < 1e-6f) {
            if (oy < minY || oy > maxY) return null
        } else {
            val invD = 1.0f / dy
            var t1 = (minY - oy) * invD
            var t2 = (maxY - oy) * invD
            var sign = -1
            if (t1 > t2) {
                val tmp = t1; t1 = t2; t2 = tmp
                sign = 1
            }
            if (t1 > tMin) {
                tMin = t1
                nx = 0; ny = sign; nz = 0
            }
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return null
        }

        // Z slab
        if (kotlin.math.abs(dz) < 1e-6f) {
            if (oz < minZ || oz > maxZ) return null
        } else {
            val invD = 1.0f / dz
            var t1 = (minZ - oz) * invD
            var t2 = (maxZ - oz) * invD
            var sign = -1
            if (t1 > t2) {
                val tmp = t1; t1 = t2; t2 = tmp
                sign = 1
            }
            if (t1 > tMin) {
                tMin = t1
                nx = 0; ny = 0; nz = sign
            }
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return null
        }

        return if (tMin > 0.0f) {
            SlabHit(tMin, GridVector3i(nx, ny, nz))
        } else {
            null
        }
    }
}
