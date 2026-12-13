package com.camstage.engine.renderer

import android.opengl.*
import android.opengl.EGL14.*
import android.view.Surface

internal class EglCore {
    val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private var context: EGLContext = EGL_NO_CONTEXT
    private var parking: EGLSurface = EGL_NO_SURFACE
    init {
        val version = IntArray(2)
        check(eglInitialize(display,version,0,version,1))
        try {
            val configs = arrayOfNulls<EGLConfig>(1)
            val attrs = intArrayOf(EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
                EGL_RENDERABLE_TYPE,0x40,EGL_SURFACE_TYPE,EGL_WINDOW_BIT or EGL_PBUFFER_BIT,0x3142,1,EGL_NONE)
            check(eglChooseConfig(display,attrs,0,configs,0,1,version,0) && version[0]>0)
            config = configs[0]!!
            context = eglCreateContext(display,config,EGL_NO_CONTEXT,intArrayOf(EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE),0)
            check(context != EGL_NO_CONTEXT)
            parking = eglCreatePbufferSurface(display,config,intArrayOf(EGL_WIDTH,1,EGL_HEIGHT,1,EGL_NONE),0)
            check(parking != EGL_NO_SURFACE)
            current()
        } catch (failure: RuntimeException) {
            release()
            throw failure
        }
    }
    fun window(surface: Surface) = eglCreateWindowSurface(display,config,surface,intArrayOf(EGL_NONE),0)
    fun current(surface: EGLSurface = parking) = check(eglMakeCurrent(display,surface,surface,context))
    fun destroy(surface: EGLSurface) { current(); eglDestroySurface(display,surface) }
    fun release() {
        eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT)
        if (parking != EGL_NO_SURFACE) eglDestroySurface(display,parking)
        if (context != EGL_NO_CONTEXT) eglDestroyContext(display,context)
        eglTerminate(display); eglReleaseThread()
    }
}
