package com.sblashkov.yesnorandomizer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class AppPreferencesTest {
  @Test
  fun defaultAppSettingsEnableClassicSpeedSoundAndHaptics() {
    (val rollSpeed, val soundEnabled, val hapticsEnabled) = AppSettings()
    assertEquals(RollSpeed.CLASSIC, rollSpeed)
    assertTrue(soundEnabled)
    assertTrue(hapticsEnabled)
  }

  @Test
  fun rollSpeedLookupResolvesKnownIdsAndFallsBackToClassic() {
    assertEquals(RollSpeed.QUICK, RollSpeed.fromId("quick"))
    assertEquals(RollSpeed.CLASSIC, RollSpeed.fromId("classic"))
    assertEquals(RollSpeed.INSTANT, RollSpeed.fromId("instant"))
    assertEquals(RollSpeed.CLASSIC, RollSpeed.fromId(null))
    assertEquals(RollSpeed.CLASSIC, RollSpeed.fromId("unknown"))
  }

  @Test
  fun rollSpeedDurationsFollowExpectedOrdering() {
    assertEquals(listOf(RollSpeed.INSTANT, RollSpeed.QUICK, RollSpeed.CLASSIC), RollSpeed.entries)
    assertEquals(0, RollSpeed.INSTANT.durationMillis)
    assertTrue(RollSpeed.QUICK.durationMillis in 500..1500)
    assertTrue(RollSpeed.CLASSIC.durationMillis > RollSpeed.QUICK.durationMillis)
  }

  @Test
  fun bundledDiceLandWavIsValidSingleClickWithCleanZeroTail() {
    val wav = File("src/main/res/raw/dice_land.wav")
    assertTrue("dice_land.wav must exist at ${wav.absolutePath}", wav.isFile)
    val bytes = wav.readBytes()
    assertTrue(bytes.size > 44)
    assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
    assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
    val header = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals(1, header.getShort(20).toInt()) // PCM
    assertEquals(1, header.getShort(22).toInt()) // Mono
    assertEquals(44_100, header.getInt(24)) // 44.1 kHz
    assertEquals(16, header.getShort(34).toInt()) // 16-bit

    val pcmBuffer = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN)
    val sampleCount = (bytes.size - 44) / 2
    val samples = ShortArray(sampleCount) { pcmBuffer.getShort() }
    assertEquals(0, samples.first().toInt())
    assertEquals(0, samples.last().toInt())
    // Trailing 20 ms must be exact zero silence so SoundPool never truncates mid-wave.
    for (i in sampleCount - 882 until sampleCount) {
      assertEquals(0, samples[i].toInt())
    }
    val peak = samples.maxOf { abs(it.toInt()) }
    assertTrue("Click peak must be clearly audible yet non-clipping: $peak", peak in 10_000..30_000)
  }
}
