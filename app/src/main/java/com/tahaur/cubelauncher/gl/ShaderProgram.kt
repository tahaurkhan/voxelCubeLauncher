package com.tahaur.cubelauncher.gl

import android.opengl.GLES30
import android.util.Log

/**
 * Compiles and links an OpenGL ES 3.0 vertex + fragment shader pair,
 * logging any compile or link errors under tag [TAG].
 */
class ShaderProgram(
    vertexSource: String,
    fragmentSource: String
) {
    val programId: Int

    init {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)

        val program = GLES30.glCreateProgram()
        if (program == 0) {
            throw RuntimeException("Failed to create OpenGL ES program")
        }

        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val infoLog = GLES30.glGetProgramInfoLog(program)
            Log.e(TAG, "Program link failed: $infoLog")
            GLES30.glDeleteProgram(program)
            GLES30.glDeleteShader(vertexShader)
            GLES30.glDeleteShader(fragmentShader)
            throw RuntimeException("Program link failed: $infoLog")
        }

        GLES30.glDetachShader(program, vertexShader)
        GLES30.glDetachShader(program, fragmentShader)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)

        programId = program
    }

    fun use() {
        GLES30.glUseProgram(programId)
    }

    fun getUniformLocation(name: String): Int {
        return GLES30.glGetUniformLocation(programId, name)
    }

    fun setMatrix4fv(location: Int, matrix: FloatArray) {
        GLES30.glUniformMatrix4fv(location, 1, false, matrix, 0)
    }

    fun setVector4f(location: Int, r: Float, g: Float, b: Float, a: Float) {
        GLES30.glUniform4f(location, r, g, b, a)
    }

    fun setInt(location: Int, value: Int) {
        GLES30.glUniform1i(location, value)
    }

    fun delete() {
        GLES30.glDeleteProgram(programId)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            throw RuntimeException("Failed to create shader of type $type")
        }

        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)

        val compileStatus = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            val infoLog = GLES30.glGetShaderInfoLog(shader)
            val typeName = if (type == GLES30.GL_VERTEX_SHADER) "VERTEX" else "FRAGMENT"
            Log.e(TAG, "$typeName shader compile failed: $infoLog")
            GLES30.glDeleteShader(shader)
            throw RuntimeException("$typeName shader compile failed: $infoLog")
        }

        return shader
    }

    companion object {
        private const val TAG = "VoxelGL"

        const val DEFAULT_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aTexCoord;

uniform mat4 uMvpMatrix;

out vec3 vNormal;
out vec2 vTexCoord;

void main() {
    gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
    vNormal = aNormal;
    vTexCoord = aTexCoord;
}
"""

        const val DEFAULT_FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec3 vNormal;
in vec2 vTexCoord;

uniform vec4 uBaseColor;
uniform int uUseTexture;
uniform sampler2D uTexture;

out vec4 fragColor;

void main() {
    float light = 0.62;
    if (vNormal.y > 0.5) {
        light = 1.00;
    } else if (vNormal.z > 0.5) {
        light = 0.88;
    } else if (abs(vNormal.x) > 0.5) {
        light = 0.75;
    }

    vec4 base = uBaseColor;
    if (uUseTexture == 1) {
        vec4 texColor = texture(uTexture, vTexCoord);
        base = vec4(texColor.rgb * uBaseColor.rgb, texColor.a * uBaseColor.a);
    }
    fragColor = vec4(base.rgb * light, base.a);
}
"""
    }
}
