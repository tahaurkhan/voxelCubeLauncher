package com.tahaur.cubelauncher.gl

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Single 36-vertex unit cube mesh ([-0.5, 0.5]^3) with interleaved
 * position (3), normal (3), and UV (2) attributes stored in a VAO + VBO.
 */
class CubeMesh {

    private val vaoId: Int
    private val vboId: Int

    init {
        val vertexBuffer: FloatBuffer = ByteBuffer
            .allocateDirect(CUBE_VERTICES.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(CUBE_VERTICES)
        vertexBuffer.position(0)

        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            CUBE_VERTICES.size * Float.SIZE_BYTES,
            vertexBuffer,
            GLES30.GL_STATIC_DRAW
        )

        // location 0: position (vec3)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 0)

        // location 1: normal (vec3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 3 * Float.SIZE_BYTES)

        // location 2: texCoord (vec2)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, STRIDE_BYTES, 6 * Float.SIZE_BYTES)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, VERTEX_COUNT)
        GLES30.glBindVertexArray(0)
    }

    fun drawFrontFace() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindVertexArray(0)
    }

    fun drawOtherFaces() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 6, VERTEX_COUNT - 6)
        GLES30.glBindVertexArray(0)
    }

    fun drawSideFaces() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 24)
        GLES30.glBindVertexArray(0)
    }

    fun drawTopFace() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 24, 6)
        GLES30.glBindVertexArray(0)
    }

    fun drawBottomFace() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 30, 6)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
    }

    private companion object {
        const val VERTEX_COUNT = 36
        const val FLOATS_PER_VERTEX = 8
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES

        // 6 faces * 2 triangles * 3 vertices (CCW outward winding)
        val CUBE_VERTICES = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f,  0.5f,   0f,  0f,  1f,   0f, 1f,
             0.5f, -0.5f,  0.5f,   0f,  0f,  1f,   1f, 1f,
             0.5f,  0.5f,  0.5f,   0f,  0f,  1f,   1f, 0f,
            -0.5f, -0.5f,  0.5f,   0f,  0f,  1f,   0f, 1f,
             0.5f,  0.5f,  0.5f,   0f,  0f,  1f,   1f, 0f,
            -0.5f,  0.5f,  0.5f,   0f,  0f,  1f,   0f, 0f,

            // Back (-Z)
             0.5f, -0.5f, -0.5f,   0f,  0f, -1f,   0f, 1f,
            -0.5f, -0.5f, -0.5f,   0f,  0f, -1f,   1f, 1f,
            -0.5f,  0.5f, -0.5f,   0f,  0f, -1f,   1f, 0f,
             0.5f, -0.5f, -0.5f,   0f,  0f, -1f,   0f, 1f,
            -0.5f,  0.5f, -0.5f,   0f,  0f, -1f,   1f, 0f,
             0.5f,  0.5f, -0.5f,   0f,  0f, -1f,   0f, 0f,

            // Left (-X)
            -0.5f, -0.5f, -0.5f,  -1f,  0f,  0f,   0f, 1f,
            -0.5f, -0.5f,  0.5f,  -1f,  0f,  0f,   1f, 1f,
            -0.5f,  0.5f,  0.5f,  -1f,  0f,  0f,   1f, 0f,
            -0.5f, -0.5f, -0.5f,  -1f,  0f,  0f,   0f, 1f,
            -0.5f,  0.5f,  0.5f,  -1f,  0f,  0f,   1f, 0f,
            -0.5f,  0.5f, -0.5f,  -1f,  0f,  0f,   0f, 0f,

            // Right (+X)
             0.5f, -0.5f,  0.5f,   1f,  0f,  0f,   0f, 1f,
             0.5f, -0.5f, -0.5f,   1f,  0f,  0f,   1f, 1f,
             0.5f,  0.5f, -0.5f,   1f,  0f,  0f,   1f, 0f,
             0.5f, -0.5f,  0.5f,   1f,  0f,  0f,   0f, 1f,
             0.5f,  0.5f, -0.5f,   1f,  0f,  0f,   1f, 0f,
             0.5f,  0.5f,  0.5f,   1f,  0f,  0f,   0f, 0f,

            // Top (+Y)
            -0.5f,  0.5f,  0.5f,   0f,  1f,  0f,   0f, 1f,
             0.5f,  0.5f,  0.5f,   0f,  1f,  0f,   1f, 1f,
             0.5f,  0.5f, -0.5f,   0f,  1f,  0f,   1f, 0f,
            -0.5f,  0.5f,  0.5f,   0f,  1f,  0f,   0f, 1f,
             0.5f,  0.5f, -0.5f,   0f,  1f,  0f,   1f, 0f,
            -0.5f,  0.5f, -0.5f,   0f,  1f,  0f,   0f, 0f,

            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f,   0f, -1f,  0f,   0f, 1f,
             0.5f, -0.5f, -0.5f,   0f, -1f,  0f,   1f, 1f,
             0.5f, -0.5f,  0.5f,   0f, -1f,  0f,   1f, 0f,
            -0.5f, -0.5f, -0.5f,   0f, -1f,  0f,   0f, 1f,
             0.5f, -0.5f,  0.5f,   0f, -1f,  0f,   1f, 0f,
            -0.5f, -0.5f,  0.5f,   0f, -1f,  0f,   0f, 0f
        )
    }
}
