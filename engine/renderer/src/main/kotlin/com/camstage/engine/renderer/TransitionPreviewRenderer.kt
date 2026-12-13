package com.camstage.engine.renderer

import android.graphics.Bitmap
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import com.camstage.core.model.TransitionType
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** A separate, on-demand context. No camera, audio, project or encoder resources. */
class TransitionPreviewRenderer(private val slides: List<Bitmap>) : GLSurfaceView.Renderer {
    private data class Frame(val from: Int, val to: Int, val type: TransitionType, val direction: Int, val progress: Float)
    @Volatile private var frame = Frame(0, 0, TransitionType.CRISP_INSTANT_CUT, 1, 1f)
    private lateinit var shader: Program
    private lateinit var textures: IntArray
    private var aspect = 16f / 9f

    fun setFrame(from: Int, to: Int, type: TransitionType, direction: Int, progress: Float) {
        frame = Frame(from, to, type, direction, progress)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Bitmap rows start at the top. Stage textures instead arrive via an FBO.
        shader = Program(TRANSITION, """#version 300 es
            out vec2 uv;
            void main() {
                vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                gl_Position = vec4(p * 2. - 1., 0., 1.);
                uv = vec2(p.x, 1. - p.y);
            }
        """)
        textures = IntArray(slides.size) { index ->
            texture().also { GLUtils.texImage2D(GL_TEXTURE_2D, 0, slides[index], 0) }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        glViewport(0, 0, width, height)
        aspect = width.toFloat() / height.coerceAtLeast(1)
    }

    override fun onDrawFrame(gl: GL10?) {
        val current = frame
        shader.use()
        shader.sampler("uFromTex", textures[current.from])
        shader.sampler("uToTex", textures[current.to], 1)
        glUniform1f(shader.loc("uProgress"), current.progress)
        glUniform1f(shader.loc("uDirection"), current.direction.toFloat())
        glUniform1f(shader.loc("uAspect"), aspect)
        glUniform1i(shader.loc("style"), current.type.ordinal)
        shader.draw()
    }
}
