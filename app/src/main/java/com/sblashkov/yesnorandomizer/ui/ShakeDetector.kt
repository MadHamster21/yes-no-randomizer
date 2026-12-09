package com.sblashkov.yesnorandomizer.ui

import kotlin.math.exp

internal enum class ShakeSensitivity(val id: String, val threshold: Float) {
  LOW("low", 14f),
  MEDIUM("medium", 11f),
  HIGH("high", 8f);

  companion object {
    fun fromId(id: String?): ShakeSensitivity = entries.firstOrNull { it.id == id } ?: MEDIUM
  }
}

/** Recognizes deliberate back-and-forth acceleration in any orientation. */
internal class ShakeDetector(private val sensitivity: ShakeSensitivity) {
  private var gravity: Acceleration? = null
  private var lastSampleMs = 0L
  private var firstPeak: Acceleration? = null
  private var firstPeakMs = 0L
  private var lastShakeMs: Long? = null
  private var quietSinceMs: Long? = null

  fun update(timeMs: Long, x: Float, y: Float, z: Float): Boolean {
    if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return false
    val raw = Acceleration(x, y, z)
    val previousGravity = gravity
    val elapsed = timeMs - lastSampleMs
    if (previousGravity != null && elapsed <= 0) return false
    lastSampleMs = timeMs
    if (previousGravity == null || elapsed > MAX_SAMPLE_GAP_MS) {
      gravity = raw
      firstPeak = null
      quietSinceMs = null
      return false
    }

    val motion = raw - previousGravity
    // Estimate gravity with a time-based low-pass filter so the same thresholds
    // work across sensor rates and orientations.
    val gain = (1.0 - exp(-elapsed / GRAVITY_FILTER_MS)).toFloat()
    gravity = previousGravity + motion * gain
    val magnitudeSquared = motion.dot(motion)

    val previousShake = lastShakeMs
    if (previousShake != null) {
      if (magnitudeSquared > QUIET_ACCELERATION * QUIET_ACCELERATION) {
        quietSinceMs = null
      } else if (quietSinceMs == null) {
        quietSinceMs = timeMs
      }
      val quietSince = quietSinceMs
      if (timeMs - previousShake >= COOLDOWN_MS && quietSince != null &&
        timeMs - quietSince >= QUIET_WINDOW_MS
      ) {
        lastShakeMs = null
        quietSinceMs = null
      }
      return false
    }

    if (magnitudeSquared < sensitivity.threshold * sensitivity.threshold) return false
    val peak = firstPeak
    val separation = timeMs - firstPeakMs
    if (peak == null || separation > MAX_REVERSAL_MS) {
      firstPeak = motion
      firstPeakMs = timeMs
      return false
    }
    val dot = motion.dot(peak)
    // Require a reversal of at least 120 degrees, not just a second bump.
    if (separation < MIN_REVERSAL_MS || dot >= 0f ||
      dot * dot < 0.25f * magnitudeSquared * peak.dot(peak)
    ) return false

    firstPeak = null
    lastShakeMs = timeMs
    return true
  }

  private data class Acceleration(val x: Float, val y: Float, val z: Float) {
    operator fun minus(other: Acceleration) = Acceleration(x - other.x, y - other.y, z - other.z)
    operator fun plus(other: Acceleration) = Acceleration(x + other.x, y + other.y, z + other.z)
    operator fun times(scale: Float) = Acceleration(x * scale, y * scale, z * scale)
    fun dot(other: Acceleration): Float = x * other.x + y * other.y + z * other.z
  }

  private companion object {
    const val GRAVITY_FILTER_MS = 300.0
    const val MIN_REVERSAL_MS = 70L
    const val MAX_REVERSAL_MS = 420L
    const val MAX_SAMPLE_GAP_MS = 500L
    const val COOLDOWN_MS = 1000L
    const val QUIET_WINDOW_MS = 220L
    const val QUIET_ACCELERATION = 4f
  }
}
