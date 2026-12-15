package com.sblashkov.yesnorandomizer.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import com.sblashkov.yesnorandomizer.R

/**
 * Plays crisp preloaded peg ticks while spinning and a warm settle click on stop,
 * honoring Android ringer mode and throttling rapid ticks cleanly.
 */
internal class WheelSoundPlayer(context: Context) {
  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(AudioManager::class.java)
  private val lock = Any()
  private var soundPool: SoundPool? = null
  private var tickSoundId = 0
  private var landSoundId = 0
  private var tickLoaded = false
  private var landLoaded = false
  private var lastTickUptimeMs = 0L
  private var closed = false

  init {
    val _ = runCatching {
      val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        .build()
      pool.setOnLoadCompleteListener { _, sampleId, status ->
        if (status != 0) return@setOnLoadCompleteListener
        synchronized(lock) {
          if (closed) return@synchronized
          if (sampleId == tickSoundId) tickLoaded = true
          if (sampleId == landSoundId) landLoaded = true
        }
      }
      soundPool = pool
      tickSoundId = pool.load(appContext, R.raw.wheel_tick, 1)
      landSoundId = pool.load(appContext, R.raw.dice_land, 1)
    }
  }

  /** Plays a peg tick; [speedFactor] in 0f..1f adds subtle organic pitch lift at higher speed. */
  fun playTick(speedFactor: Float = 0.5f) {
    if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
    val now = SystemClock.uptimeMillis()
    val pool: SoundPool
    val id: Int
    synchronized(lock) {
      if (closed || !tickLoaded) return
      if (now - lastTickUptimeMs < MIN_TICK_GAP_MS) return
      lastTickUptimeMs = now
      pool = soundPool ?: return
      id = tickSoundId
      if (id == 0) return
    }
    val rate = 0.94f + speedFactor.coerceIn(0f, 1f) * 0.16f
    val volume = 0.50f + speedFactor.coerceIn(0f, 1f) * 0.20f
    val _ = runCatching { pool.play(id, volume, volume, 1, 0, rate) }
  }

  fun playSettle() {
    if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
    val pool: SoundPool
    val id: Int
    synchronized(lock) {
      if (closed || !landLoaded) return
      pool = soundPool ?: return
      id = landSoundId
      if (id == 0) return
    }
    val _ = runCatching { pool.play(id, LAND_VOLUME, LAND_VOLUME, 2, 0, 1.0f) }
  }

  fun close() {
    val poolToRelease: SoundPool?
    synchronized(lock) {
      closed = true
      tickLoaded = false
      landLoaded = false
      poolToRelease = soundPool
      soundPool = null
      tickSoundId = 0
      landSoundId = 0
    }
    val _ = runCatching { poolToRelease?.release() }
  }

  private companion object {
    const val MIN_TICK_GAP_MS = 28L
    const val LAND_VOLUME = 0.85f
  }
}
