package com.camstage.engine.renderer

import android.opengl.GLES30.*

internal fun texture(target: Int = GL_TEXTURE_2D): Int {
    val ids = IntArray(1)
    glGenTextures(1, ids, 0)
    glBindTexture(target, ids[0])
    for (axis in intArrayOf(GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T)) glTexParameteri(target, axis, GL_CLAMP_TO_EDGE)
    for (filter in intArrayOf(GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER)) glTexParameteri(target, filter, GL_LINEAR)
    return ids[0]
}

internal class StageCompositeFbo(val width: Int, val height: Int) {
    val color = texture()
    val id: Int
    init {
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,width,height,0,GL_RGBA,GL_UNSIGNED_BYTE,null)
        val ids = IntArray(1)
        glGenFramebuffers(1,ids,0)
        id = ids[0]
        bind()
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,color,0)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE)
    }
    fun bind() { glBindFramebuffer(GL_FRAMEBUFFER,id); glViewport(0,0,width,height) }
    fun release() {
        glDeleteFramebuffers(1,intArrayOf(id),0)
        glDeleteTextures(1,intArrayOf(color),0)
    }
}

internal class Program(fragment: String, customVertex: String? = null) {
    val id = glCreateProgram()
    init {
        val vertex = customVertex ?: """#version 300 es
            out vec2 uv;
            void main(){
                uv=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
                gl_Position=vec4(uv*2.-1.,0.,1.);
            }
        """.trimIndent()
        try {
            for ((type,source) in listOf(GL_VERTEX_SHADER to vertex,GL_FRAGMENT_SHADER to fragment)) {
                val shader = glCreateShader(type)
                try {
                    glShaderSource(shader,source)
                    glCompileShader(shader)
                    val ok = IntArray(1)
                    glGetShaderiv(shader,GL_COMPILE_STATUS,ok,0)
                    check(ok[0] != 0) { glGetShaderInfoLog(shader) }
                    glAttachShader(id,shader)
                } finally { glDeleteShader(shader) }
            }
            glLinkProgram(id)
            val ok = IntArray(1)
            glGetProgramiv(id,GL_LINK_STATUS,ok,0)
            check(ok[0] != 0) { glGetProgramInfoLog(id) }
        } catch (e: Throwable) { glDeleteProgram(id); throw e }
    }
    fun use() = glUseProgram(id)
    private val locations = mutableMapOf<String,Int>()
    fun loc(name: String) = locations.getOrPut(name) { glGetUniformLocation(id,name) }
    fun sampler(name: String, tex: Int, unit: Int = 0, target: Int = GL_TEXTURE_2D) {
        glActiveTexture(GL_TEXTURE0+unit); glBindTexture(target,tex); glUniform1i(loc(name),unit)
    }
    fun draw() = glDrawArrays(GL_TRIANGLES,0,3)
    fun release() = glDeleteProgram(id)
}
