package com.camstage.engine.renderer

import android.opengl.GLES30.*
import com.camstage.core.model.CameraLayoutMath
import com.camstage.core.model.CameraOverlayConfig

private const val HANDLE_VERTEX = """#version 300 es
uniform vec2 center, halfSize, viewport;
uniform float density;
out vec2 local;
void main() {
    // Eight instances on a 3x3 grid, skipping the center.
    int i = gl_InstanceID < 4 ? gl_InstanceID : gl_InstanceID + 1;
    vec2 anchor = center + vec2(i % 3 - 1, i / 3 - 1) * halfSize;
    vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1);
    local = (2.0 * corner - 1.0) * (5.0 * density + 1.0);
    gl_Position = vec4((anchor + local) * 2.0 / viewport - 1.0, 0., 1.);
}
"""

private const val HANDLE_FRAGMENT = """#version 300 es
precision highp float;
uniform float density;
in vec2 local;
out vec4 color;
void main() {
    float d = length(local);
    float white = 1.0 - smoothstep(-0.5, 0.5, d - 3.0 * density);
    float coverage = 1.0 - smoothstep(-0.5, 0.5, d - 5.0 * density);
    color = vec4(vec3(white), coverage);
}
"""

/** Only used with the preview EGL window current, after the composite blit. */
internal class CameraHandlesPass {
    private val shader = Program(HANDLE_FRAGMENT, HANDLE_VERTEX)

    fun render(config: CameraOverlayConfig, width: Int, height: Int, density: Float) {
        val box = CameraLayoutMath.stageViewportRect(config, width.toFloat(), height.toFloat())
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        shader.use()
        glUniform2f(shader.loc("center"), box.x, height - box.y)
        glUniform2f(shader.loc("halfSize"), box.halfWidth, box.halfHeight)
        glUniform2f(shader.loc("viewport"), width.toFloat(), height.toFloat())
        glUniform1f(shader.loc("density"), density)
        glEnable(GL_BLEND)
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, 8)
        glDisable(GL_BLEND)
    }

    fun release() = shader.release()
}
