package com.sblashkov.yesnorandomizer.ui

import android.content.SharedPreferences
import androidx.core.content.edit

internal enum class RollSpeed(val id: String, val durationMillis: Int) {
  INSTANT("instant", 0),
  QUICK("quick", 1000),
  CLASSIC("classic", 2500);

  companion object {
    fun fromId(id: String?): RollSpeed = entries.firstOrNull { it.id == id } ?: CLASSIC
  }
}

internal data class AppSettings(
  val rollSpeed: RollSpeed = RollSpeed.CLASSIC,
  val soundEnabled: Boolean = true,
  val hapticsEnabled: Boolean = true,
  val shakeEnabled: Boolean = false,
  val shakeSensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM
)

internal fun SharedPreferences.readAppSettings(): AppSettings = AppSettings(
  rollSpeed = RollSpeed.fromId(getString(ROLL_SPEED_PREF_KEY, null)),
  soundEnabled = getBoolean(SOUND_ENABLED_PREF_KEY, true),
  hapticsEnabled = getBoolean(HAPTICS_ENABLED_PREF_KEY, true),
  shakeEnabled = getBoolean(SHAKE_ENABLED_PREF_KEY, false),
  shakeSensitivity = ShakeSensitivity.fromId(getString(SHAKE_SENSITIVITY_PREF_KEY, null))
)

internal fun SharedPreferences.writeRollSpeed(speed: RollSpeed) = edit {
  putString(ROLL_SPEED_PREF_KEY, speed.id)
}

internal fun SharedPreferences.writeSoundEnabled(enabled: Boolean) = edit {
  putBoolean(SOUND_ENABLED_PREF_KEY, enabled)
}

internal fun SharedPreferences.writeHapticsEnabled(enabled: Boolean) = edit {
  putBoolean(HAPTICS_ENABLED_PREF_KEY, enabled)
}

internal fun SharedPreferences.writeShakeEnabled(enabled: Boolean) = edit {
  putBoolean(SHAKE_ENABLED_PREF_KEY, enabled)
}

internal fun SharedPreferences.writeShakeSensitivity(sensitivity: ShakeSensitivity) = edit {
  putString(SHAKE_SENSITIVITY_PREF_KEY, sensitivity.id)
}

internal const val ROLL_SPEED_PREF_KEY = "roll_speed_pref"
internal const val SOUND_ENABLED_PREF_KEY = "sound_enabled_pref"
internal const val HAPTICS_ENABLED_PREF_KEY = "haptics_enabled_pref"
internal const val SHAKE_ENABLED_PREF_KEY = "shake_enabled_pref"
internal const val SHAKE_SENSITIVITY_PREF_KEY = "shake_sensitivity_pref"
