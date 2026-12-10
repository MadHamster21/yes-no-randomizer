package com.sblashkov.yesnorandomizer.widget

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.core.view.WindowCompat
import com.sblashkov.yesnorandomizer.APP_PREFS_NAME
import com.sblashkov.yesnorandomizer.applySavedAppLanguage
import com.sblashkov.yesnorandomizer.ui.RollTallySheet
import com.sblashkov.yesnorandomizer.ui.readAppSettings
import com.sblashkov.yesnorandomizer.ui.theme.YesnorandomizerTheme

class RollTallyActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    applySavedAppLanguage()
    super.onCreate(savedInstanceState)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    val store = QuickDecisionStore(this)
    val settings = getSharedPreferences(APP_PREFS_NAME, MODE_PRIVATE).readAppSettings()
    setContent {
      val locales = LocalConfiguration.current.locales
      var preset by remember(locales) { mutableStateOf(store.readActivePreset(this)) }
      var tally by remember { mutableStateOf(store.readActiveState(preset.id)) }
      DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
          preset = store.readActivePreset(this@RollTallyActivity)
          tally = store.readActiveState(preset.id)
        }
        store.registerChangeListener(listener)
        onDispose { store.unregisterChangeListener(listener) }
      }
      YesnorandomizerTheme {
        SoundEffectOnInteraction(enabled = settings.soundEnabled) {
          RollTallySheet(
            preset = preset,
            state = tally,
            onDismiss = ::finish,
            onReset = {
              tally = store.resetActiveMode(preset.id)
              DecisionAppWidgetProvider.updateAllWidgets(this@RollTallyActivity)
              DecisionTileService.requestTileRefresh(this@RollTallyActivity)
            }
          )
        }
      }
    }
  }
}
