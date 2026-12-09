package com.sblashkov.yesnorandomizer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal data class DiceSnapshot(
  val colors: DiceColors,
  val labels: DiceLabels,
  val orientation: DiceOrientation
) {
  /** Render on a background thread with no current GL context. */
  fun render(context: Context): Bitmap? {
    val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    if (display == EGL14.EGL_NO_DISPLAY ||
      !EGL14.eglInitialize(display, null, 0, null, 0)
    ) return null

    var glContext = EGL14.EGL_NO_CONTEXT
    var surface = EGL14.EGL_NO_SURFACE
    try {
      val configs = arrayOfNulls<EGLConfig>(1)
      val count = IntArray(1)
      check(
        EGL14.eglChooseConfig(
          display,
          intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE
          ),
          0, configs, 0, configs.size, count, 0
        ) && count[0] > 0
      )
      val config = checkNotNull(configs[0])
      glContext = EGL14.eglCreateContext(
        display, config, EGL14.EGL_NO_CONTEXT,
        intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
      )
      check(glContext != EGL14.EGL_NO_CONTEXT)
      surface = EGL14.eglCreatePbufferSurface(
        display, config,
        intArrayOf(EGL14.EGL_WIDTH, SIZE, EGL14.EGL_HEIGHT, SIZE, EGL14.EGL_NONE), 0
      )
      check(surface != EGL14.EGL_NO_SURFACE)
      check(EGL14.eglMakeCurrent(display, surface, surface, glContext))

      val renderer = DiceRenderer(
        context, colors.copy(background = Color.TRANSPARENT),
        initialOrientation = orientation.matrix(),
        labels = labels
      )
      renderer.onSurfaceCreated(null, null)
      renderer.onSurfaceChanged(null, SIZE, SIZE)
      renderer.onDrawFrame(null)
      return readDieBitmap()
    } catch (error: RuntimeException) {
      Log.w("DiceSnapshot", "Could not render the share die", error)
      return null
    } finally {
      EGL14.eglMakeCurrent(
        display,
        EGL14.EGL_NO_SURFACE,
        EGL14.EGL_NO_SURFACE,
        EGL14.EGL_NO_CONTEXT
      )
      if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
      if (glContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, glContext)
      EGL14.eglTerminate(display)
      EGL14.eglReleaseThread()
    }
  }

  private fun readDieBitmap(): Bitmap? {
    val rgba =
      ByteBuffer.allocateDirect(SIZE * SIZE * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
    GLES20.glReadPixels(0, 0, SIZE, SIZE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rgba)
    check(GLES20.glGetError() == GLES20.GL_NO_ERROR)
    val pixels = IntArray(SIZE * SIZE)
    var left = SIZE
    var top = SIZE
    var right = -1
    var bottom = -1
    for (y in 0 until SIZE) {
      // GL's rows start at the bottom, while Bitmap's start at the top.
      val sourceRow = (SIZE - 1 - y) * SIZE
      for (x in 0 until SIZE) {
        val pixel = rgba.getInt((sourceRow + x) * Int.SIZE_BYTES)
        val alpha = pixel ushr 24
        if (alpha == 0) continue
        pixels[y * SIZE + x] = Color.argb(
          alpha, pixel and 0xff, (pixel ushr 8) and 0xff, (pixel ushr 16) and 0xff
        )
        left = minOf(left, x)
        top = minOf(top, y)
        right = maxOf(right, x)
        bottom = y
      }
    }
    if (right < left) return null
    return Bitmap.createBitmap(
      pixels, top * SIZE + left, SIZE, right - left + 1, bottom - top + 1, Bitmap.Config.ARGB_8888
    )
  }

  private companion object {
    const val SIZE = 896
  }
}
