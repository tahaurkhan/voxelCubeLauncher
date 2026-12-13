package com.tahaur.cubelauncher.gl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RaycasterTest {

    private val originCube = RaycastBlock(id = 1L, x = 0, y = 0, z = 0)

    @Test
    fun raycastWorldRay_hitsTopFace() {
        val hit = Raycaster.raycastWorldRay(
            ox = 0f, oy = 5f, oz = 0f,
            dx = 0f, dy = -1f, dz = 0f,
            blocks = listOf(originCube)
        )
        assertNotNull(hit)
        assertEquals(1L, hit!!.blockId)
        assertEquals(GridVector3i(0, 1, 0), hit.hitFaceNormal)
        assertEquals(GridVector3i(0, 1, 0), hit.adjacentGridCell)
    }

    @Test
    fun raycastWorldRay_hitsFrontFace() {
        val hit = Raycaster.raycastWorldRay(
            ox = 0f, oy = 0f, oz = 5f,
            dx = 0f, dy = 0f, dz = -1f,
            blocks = listOf(originCube)
        )
        assertNotNull(hit)
        assertEquals(1L, hit!!.blockId)
        assertEquals(GridVector3i(0, 0, 1), hit.hitFaceNormal)
        assertEquals(GridVector3i(0, 0, 1), hit.adjacentGridCell)
    }

    @Test
    fun raycastWorldRay_hitsLeftAndRightFaces() {
        val leftHit = Raycaster.raycastWorldRay(
            ox = -5f, oy = 0f, oz = 0f,
            dx = 1f, dy = 0f, dz = 0f,
            blocks = listOf(originCube)
        )
        assertNotNull(leftHit)
        assertEquals(GridVector3i(-1, 0, 0), leftHit!!.hitFaceNormal)
        assertEquals(GridVector3i(-1, 0, 0), leftHit.adjacentGridCell)

        val rightHit = Raycaster.raycastWorldRay(
            ox = 5f, oy = 0f, oz = 0f,
            dx = -1f, dy = 0f, dz = 0f,
            blocks = listOf(originCube)
        )
        assertNotNull(rightHit)
        assertEquals(GridVector3i(1, 0, 0), rightHit!!.hitFaceNormal)
        assertEquals(GridVector3i(1, 0, 0), rightHit.adjacentGridCell)
    }

    @Test
    fun raycastWorldRay_selectsClosestBlockAlongRay() {
        val frontBlock = RaycastBlock(id = 10L, x = 0, y = 0, z = 0)
        val backBlock = RaycastBlock(id = 20L, x = 0, y = 0, z = -2)

        val hit = Raycaster.raycastWorldRay(
            ox = 0f, oy = 0f, oz = 5f,
            dx = 0f, dy = 0f, dz = -1f,
            blocks = listOf(backBlock, frontBlock)
        )
        assertNotNull(hit)
        assertEquals(10L, hit!!.blockId)
    }

    @Test
    fun raycastWorldRay_returnsNullWhenRayMissesAllBlocks() {
        val hit = Raycaster.raycastWorldRay(
            ox = 4f, oy = 4f, oz = 5f,
            dx = 0f, dy = 0f, dz = -1f,
            blocks = listOf(originCube)
        )
        assertNull(hit)
    }

    @Test
    fun raycastWorldRay_returnsNullWhenBlockListEmpty() {
        val hit = Raycaster.raycastWorldRay(
            ox = 0f, oy = 0f, oz = 5f,
            dx = 0f, dy = 0f, dz = -1f,
            blocks = emptyList()
        )
        assertNull(hit)
    }
}
