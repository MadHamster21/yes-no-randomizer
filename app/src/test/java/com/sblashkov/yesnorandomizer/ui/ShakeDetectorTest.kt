package com.sblashkov.yesnorandomizer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class ShakeDetectorTest {
  @Test
  fun sensitivityControlsTheForceRequiredForAnOpposingPair() {
    assertTrue(shake(ShakeSensitivity.HIGH, 9f))
    assertFalse(shake(ShakeSensitivity.MEDIUM, 9f))
    assertTrue(shake(ShakeSensitivity.MEDIUM, 12f))
    assertFalse(shake(ShakeSensitivity.LOW, 12f))
    assertTrue(shake(ShakeSensitivity.LOW, 16f))
    assertEquals(ShakeSensitivity.HIGH, ShakeSensitivity.fromId("high"))
    assertEquals(ShakeSensitivity.MEDIUM, ShakeSensitivity.fromId("unknown"))
  }

  @Test
  fun slowTiltWalkingMotionAndSingleOrUnrelatedImpactsDoNotRoll() {
    val detector = ShakeDetector(ShakeSensitivity.HIGH)
    for (time in 0L..2000L step 20) {
      val angle = (time / 2000.0 * Math.PI).toFloat()
      assertFalse(
        detector.update(
          time,
          sin(angle) * GRAVITY,
          sin(time / 100f) * 2f,
          cos(angle) * GRAVITY
        )
      )
    }
    for (time in 2020L..2400L step 20) assertFalse(detector.update(time, 0f, 0f, -GRAVITY))
    assertFalse(detector.update(2420, 20f, 0f, -GRAVITY))
    assertFalse(detector.update(2500, 22f, 0f, -GRAVITY))
    assertFalse(detector.update(2600, 0f, 20f, -GRAVITY))
    assertFalse(detector.update(3200, -22f, 0f, -GRAVITY))
  }

  @Test
  fun sustainedShakingOnlyRollsOnceUntilThereIsAQuietPause() {
    val detector = ShakeDetector(ShakeSensitivity.MEDIUM)
    assertFalse(detector.update(0, 0f, 0f, GRAVITY))
    assertFalse(detector.update(100, 19f, 0f, GRAVITY))
    assertTrue(detector.update(200, -19f, 0f, GRAVITY))
    for (time in 300L..1600L step 100) {
      assertFalse(detector.update(time, if (time % 200 == 0L) -19f else 19f, 0f, GRAVITY))
    }
    for (time in 1620L..2220L step 20) assertFalse(detector.update(time, 0f, 0f, GRAVITY))
    assertFalse(detector.update(2240, 0f, 19f, GRAVITY))
    assertTrue(detector.update(2340, 0f, -19f, GRAVITY))
  }

  private fun shake(sensitivity: ShakeSensitivity, force: Float): Boolean {
    val detector = ShakeDetector(sensitivity)
    assertFalse(detector.update(0, GRAVITY, 0f, 0f))
    assertFalse(detector.update(20, GRAVITY, 0f, force))
    return detector.update(120, GRAVITY, 0f, -force)
  }

  private companion object {
    const val GRAVITY = 9.81f
  }
}
