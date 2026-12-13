package com.camstage.engine.renderer

import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES30.*
import com.camstage.core.model.*

private const val CAMERA = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
in vec2 uv;
out vec4 color;
uniform samplerExternalOES feed;
uniform sampler2D backdrop;
uniform mat4 transform;
uniform vec2 center, crop, halfSize;
uniform int sides;
uniform float flip, mirrorX;
uniform float radius, thickness, phase, fade;
uniform vec3 firstColor, secondColor, thirdColor, matte;
uniform int mode, rotation, blurred;
void main() {
    vec2 delta = gl_FragCoord.xy - center;
    vec2 p = delta * flip;
    float dist = length(p) - radius;
    if (sides == 4) {
        vec2 q = abs(p) - halfSize;
        dist = length(max(q,0.)) + min(max(q.x,q.y),0.);
    } else if (sides >= 3 && length(p) > .0001) {
        float halfAngle = 3.14159265 / float(sides);
        float a = mod(atan(p.x,p.y),2.*halfAngle)-halfAngle;
        float along = max(0.,abs(length(p)*sin(a))-radius*sin(halfAngle));
        float normal = length(p)*cos(a)-radius*cos(halfAngle);
        dist = length(vec2(along,normal))*sign(normal);
    }
    float mask = 1. - smoothstep(-.8,.8,dist);
    vec3 bg = blurred == 1 ? texture(backdrop, uv).rgb : matte;
    if (mask <= 0.) {
        color = vec4(bg, fade);
        return;
    }
    vec2 v = p / (2.*halfSize);
    v.x *= mirrorX;
    if (rotation == 1) v = vec2(v.y,-v.x);
    if (rotation == 2) v = -v;
    if (rotation == 3) v = vec2(-v.y,v.x);
    vec2 coord = (transform * vec4(.5 + v*crop, 0., 1.)).xy;
    vec3 face = texture(feed, coord).rgb;
    float t = clamp(.5 + dot(delta / halfSize,vec2(.353553)),0.,1.);
    vec3 ring = firstColor;
    if (mode == 1) ring = mix(firstColor,secondColor,t);
    if (mode == 2) ring = t < .5 ? mix(firstColor,secondColor,2.*t) : mix(secondColor,thirdColor,2.*t-1.);
    if (mode == 3) {
        float angle = atan(delta.y,delta.x) - phase*6.283185;
        ring = .55 + .45*cos(angle+vec3(0.,-2.094395,2.094395));
    }
    float edge = thickness == 0. ? 0. : smoothstep(-thickness-.8,-thickness+.8,dist);
    float alpha = mask + (1.-mask)*fade;
    color = vec4((mix(face,ring,edge)*mask + bg*(1.-mask)*fade)/alpha,alpha);
}
"""

internal class CameraPass {
    private val shader = Program(CAMERA)
    private val epoch = System.nanoTime()

    fun render(feed: FrontCameraSource.Feed, config: CameraOverlayConfig, master: StageCompositeFbo,
               blur: Program, temp: StageCompositeFbo, background: StageCompositeFbo,
               fade: Float, hasSlide: Boolean, time: Long): Boolean {
        if (!config.isCameraEnabled || !feed.update()) return false
        val useBlur = hasSlide && fade > 0 && config.fullScreenBackground == FullScreenCameraBackground.BLURRED_CURRENT_SLIDE
        if (useBlur) {
            blur.use()
            temp.bind()
            blur.sampler("src", master.color)
            glUniform2f(blur.loc("scaleUV"), 1f, 1f)
            glUniform2f(blur.loc("stepUV"), 2f/temp.width, 0f)
            blur.draw()
            background.bind()
            blur.sampler("src", temp.color)
            glUniform2f(blur.loc("stepUV"), 0f, 2f/background.height)
            blur.draw()
        }
        master.bind()
        shader.use()
        shader.sampler("feed", feed.id, 0, GL_TEXTURE_EXTERNAL_OES)
        shader.sampler("backdrop", background.color, 1)
        glUniformMatrix4fv(shader.loc("transform"), 1, false, feed.transform, 0)
        // SurfaceTexture includes the producer's sensor transform. Crop in its input axes.
        val swapped = kotlin.math.abs(feed.transform[1]) > kotlin.math.abs(feed.transform[0])
        val ratio = feed.size.width.toFloat() / feed.size.height
        val aspect = if (swapped) 1f / ratio else ratio
        val circle = CameraLayoutMath.pixels(config, master.width, master.height)
        val box = if (config.polygonSides == 4) CameraLayoutMath.stageViewportRect(
            config, master.width.toFloat(), master.height.toFloat()) else null
        val hw = box?.halfWidth ?: circle.radius
        val hh = box?.halfHeight ?: circle.radius
        val target = if (feed.rotation % 2 == 0) hw/hh else hh/hw
        glUniform2f(shader.loc("crop"), minOf(1f, target/aspect), minOf(1f, aspect/target))
        glUniform2f(shader.loc("halfSize"), hw, hh)
        glUniform1i(shader.loc("sides"), config.polygonSides)
        glUniform1f(shader.loc("flip"), if (config.rotationDegrees == 180f) -1f else 1f)
        glUniform1f(shader.loc("mirrorX"), if (feed.mirror) -1f else 1f)
        glUniform1i(shader.loc("rotation"), feed.rotation)
        glUniform2f(shader.loc("center"), box?.x ?: circle.x, master.height - (box?.y ?: circle.y))
        glUniform1f(shader.loc("radius"), circle.radius)
        glUniform1f(shader.loc("thickness"), minOf(hw, hh) * config.borderWidthFraction)
        glUniform1f(shader.loc("phase"), (((time-epoch)*1e-9*config.rgbSpeed)%1).toFloat())
        glUniform1f(shader.loc("fade"), fade)
        glUniform1i(shader.loc("blurred"), if (useBlur) 1 else 0)
        glUniform1i(shader.loc("mode"), config.borderMode.ordinal)
        fun color(name: String, argb: Long) {
            glUniform3f(shader.loc(name), (argb shr 16 and 255)/255f, (argb shr 8 and 255)/255f, (argb and 255)/255f)
        }
        color("firstColor", if (config.borderMode == CameraBorderMode.SOLID) config.solidColorArgb else config.gradientColor1Argb)
        color("secondColor", config.gradientColor2Argb)
        color("thirdColor", config.gradientColor3Argb)
        color("matte", config.fullScreenBackground.argb)
        glEnable(GL_BLEND)
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        shader.draw()
        glDisable(GL_BLEND)
        return true
    }
    fun release() = shader.release()
}
