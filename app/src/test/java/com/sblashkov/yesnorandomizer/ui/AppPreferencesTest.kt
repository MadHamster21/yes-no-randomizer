package com.sblashkov.yesnorandomizer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AppPreferencesTest {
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
  fun synthesizedDieClickStartsAndEndsQuietlyWithBoundedAmplitude() {
    val pcm = generateDieClickPcm(44_100)
    assertTrue("Click waveform should be ~42 ms", pcm.size in 1500..2200)
    assertEquals(0, pcm.first().toInt())
    assertEquals(0, pcm.last().toInt())
    val peak = pcm.maxOf { abs(it.toInt()) }
    assertTrue("Click must be audible but subtle: peak=$peak", peak in 3_000..22_000)
  }
}
