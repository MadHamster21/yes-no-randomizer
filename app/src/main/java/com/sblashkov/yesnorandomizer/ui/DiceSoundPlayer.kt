package com.sblashkov.yesnorandomizer.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import com.sblashkov.yesnorandomizer.R

/** Plays a single preloaded die-landing click via SoundPool, honoring ringer mode. */
internal class DiceSoundPlayer(context: Context) {
  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(AudioManager::class.java)
  private val lock = Any()
  private var soundPool: SoundPool? = null
  private var soundId = 0
  private var loaded = false
  private var pendingPlay = false
  private var closed = false

  val isLoaded: Boolean
    get() = synchronized(lock) { loaded }

  init {
    val _ = runCatching {
      val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        .build()
      pool.setOnLoadCompleteListener { loadedPool, sampleId, status ->
        val playNow = synchronized(lock) {
          if (!closed && status == 0 && sampleId == soundId) {
            loaded = true
            pendingPlay.also { pendingPlay = false }
          } else {
            false
          }
        }
        if (playNow) {
          val _ = runCatching { loadedPool.play(sampleId, VOLUME, VOLUME, 1, 0, 1.0f) }
        }
      }
      soundPool = pool
      soundId = pool.load(appContext, R.raw.dice_land, 1)
    }
  }

  fun playLanding() {
    if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
    val pool: SoundPool
    val id: Int
    synchronized(lock) {
      if (closed) return
      pool = soundPool ?: return
      id = soundId
      if (id == 0) return
      if (!loaded) {
        pendingPlay = true
        return
      }
    }
    val _ = runCatching { pool.play(id, VOLUME, VOLUME, 1, 0, 1.0f) }
  }

  fun close() {
    val poolToRelease: SoundPool?
    synchronized(lock) {
      closed = true
      loaded = false
      pendingPlay = false
      poolToRelease = soundPool
      soundPool = null
      soundId = 0
    }
    val _ = runCatching { poolToRelease?.release() }
  }

  private companion object {
    const val VOLUME = 0.85f
  }
}
