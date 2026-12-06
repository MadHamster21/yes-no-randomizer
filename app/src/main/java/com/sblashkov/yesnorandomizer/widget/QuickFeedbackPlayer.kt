package com.sblashkov.yesnorandomizer.widget

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.sblashkov.yesnorandomizer.APP_PREFS_NAME
import com.sblashkov.yesnorandomizer.ui.DiceSoundPlayer
import com.sblashkov.yesnorandomizer.ui.readAppSettings

/**
 * Plays the user's configured landing click sound and haptic pulse from widget or Quick Settings
 * actions where no foreground Activity/View is attached.
 */
internal object QuickFeedbackPlayer {
  private val lock = Any()
  private var soundPlayer: DiceSoundPlayer? = null

  /**
   * Triggers configured landing feedback and returns true if SoundPool was cold-loaded and the
   * caller's BroadcastReceiver should briefly stay alive (~140 ms) so onLoadComplete can fire.
   */
  fun playRollFeedback(context: Context): Boolean {
    val appContext = context.applicationContext
    (val soundEnabled, val hapticsEnabled) = appContext
      .getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
      .readAppSettings()

    if (hapticsEnabled) {
      triggerHaptic(appContext)
    }

    if (!soundEnabled) return false
    val player = synchronized(lock) {
      soundPlayer ?: DiceSoundPlayer(appContext).also { soundPlayer = it }
    }
    val wasCold = !player.isLoaded
    player.playLanding()
    return wasCold
  }

  private fun triggerHaptic(context: Context) {
    val _ = runCatching {
      val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }
      if (vibrator == null || !vibrator.hasVibrator()) return
      when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
          vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        }

        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
          vibrator.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
        }

        else -> {
          @Suppress("DEPRECATION")
          vibrator.vibrate(18L)
        }
      }
    }
  }
}
