package com.sblashkov.yesnorandomizer.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** Synthesizes a subtle, zero-asset landing click that honors system ringer mode. */
internal class DiceSoundPlayer(context: Context) {
  private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
  private val lock = Any()
  private var track: AudioTrack? = null
  private var closed = false

  fun playLanding() {
    if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
    synchronized(lock) {
      if (closed) return
      runCatching {
        val player = track ?: createTrack().also { track = it } ?: return
        if (player.playState == AudioTrack.PLAYSTATE_PLAYING) {
          player.stop()
        }
        player.reloadStaticData()
        player.play()
      }
    }
  }

  fun close() {
    synchronized(lock) {
      closed = true
      runCatching { track?.release() }
      track = null
    }
  }

  private fun createTrack(): AudioTrack? {
    val pcm = generateDieClickPcm(SAMPLE_RATE)
    val bufferBytes = pcm.size * Short.SIZE_BYTES
    val audioTrack = AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(SAMPLE_RATE)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
      )
      .setBufferSizeInBytes(bufferBytes)
      .setTransferMode(AudioTrack.MODE_STATIC)
      .build()
    if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
      audioTrack.release()
      return null
    }
    audioTrack.write(pcm, 0, pcm.size)
    return audioTrack
  }

  private companion object {
    const val SAMPLE_RATE = 44_100
  }
}

internal fun generateDieClickPcm(sampleRate: Int = 44_100): ShortArray {
  val durationSeconds = 0.042
  val sampleCount = (sampleRate * durationSeconds).roundToInt().coerceAtLeast(1)
  val output = ShortArray(sampleCount)
  val attackSamples = (sampleRate * 0.0012).coerceAtLeast(1.0)
  for (i in 0 until sampleCount) {
    val t = i.toDouble() / sampleRate
    val attack = (i / attackSamples).coerceAtMost(1.0)
    // Short damped woody/ceramic knock: warm fundamental + crisp high transient.
    val body = sin(2.0 * PI * 320.0 * t) * exp(-t * 95.0)
    val click = sin(2.0 * PI * 1120.0 * t) * exp(-t * 260.0) * 0.55
    val tailFade = if (i > sampleCount - 64) (sampleCount - 1 - i) / 64.0 else 1.0
    val sample = (body + click) * attack * tailFade * 0.36
    output[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).roundToInt().toShort()
  }
  return output
}
