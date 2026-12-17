package com.sblashkov.yesnorandomizer.widget

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.service.quicksettings.TileService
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
import com.sblashkov.yesnorandomizer.MainActivity
import com.sblashkov.yesnorandomizer.applySavedAppLanguage
import com.sblashkov.yesnorandomizer.ui.RollTallySheet
import com.sblashkov.yesnorandomizer.ui.readAppSettings
import com.sblashkov.yesnorandomizer.ui.theme.YesnorandomizerTheme

internal const val EXTRA_SHOW_OPEN_APP = "com.sblashkov.yesnorandomizer.EXTRA_SHOW_OPEN_APP"

class RollTallyActivity : ComponentActivity() {
  private var showOpenApp by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    applySavedAppLanguage()
    super.onCreate(savedInstanceState)
    showOpenApp = intent.action == TileService.ACTION_QS_TILE_PREFERENCES ||
        intent.getBooleanExtra(EXTRA_SHOW_OPEN_APP, false)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    val store = QuickDecisionStore(this)
    val settings = getSharedPreferences(APP_PREFS_NAME, MODE_PRIVATE).readAppSettings()
    setContent {
      val locales = LocalConfiguration.current.locales
      var preset by remember(locales) { mutableStateOf(store.readActivePreset(this)) }
      var tally by remember { mutableStateOf(store.readActiveState(preset.id)) }
      var eliminationEnabled by remember {
        mutableStateOf(preset.isWheel && store.isEliminationEnabled(preset.id))
      }
      var eliminatedKeys by remember {
        mutableStateOf(if (preset.isWheel) store.readEliminatedKeys(preset.id) else emptySet())
      }
      DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
          val latestPreset = store.readActivePreset(this@RollTallyActivity)
          preset = latestPreset
          tally = store.readActiveState(latestPreset.id)
          eliminationEnabled = latestPreset.isWheel && store.isEliminationEnabled(latestPreset.id)
          eliminatedKeys =
            if (latestPreset.isWheel) store.readEliminatedKeys(latestPreset.id) else emptySet()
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
            onOpenApp = if (showOpenApp) ::openApp else null,
            eliminatedKeys = eliminatedKeys,
            eliminationEnabled = eliminationEnabled,
            onToggleElimination = if (preset.isWheel) {
              { enabled ->
                store.setEliminationEnabled(preset.id, enabled)
                eliminationEnabled = enabled
                eliminatedKeys = if (enabled) store.readEliminatedKeys(preset.id) else emptySet()
                DecisionAppWidgetProvider.updateAllWidgets(this@RollTallyActivity)
                DecisionTileService.requestTileRefresh(this@RollTallyActivity)
              }
            } else null,
            onRestoreEliminated = if (preset.isWheel) {
              {
                store.clearEliminatedKeys(preset.id)
                eliminatedKeys = emptySet()
                DecisionAppWidgetProvider.updateAllWidgets(this@RollTallyActivity)
                DecisionTileService.requestTileRefresh(this@RollTallyActivity)
              }
            } else null,
            onReset = {
              tally = store.resetActiveMode(preset.id)
              eliminatedKeys = emptySet()
              DecisionAppWidgetProvider.updateAllWidgets(this@RollTallyActivity)
              DecisionTileService.requestTileRefresh(this@RollTallyActivity)
            }
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    showOpenApp = intent.action == TileService.ACTION_QS_TILE_PREFERENCES ||
        intent.getBooleanExtra(EXTRA_SHOW_OPEN_APP, false)
  }

  private fun openApp() {
    startActivity(Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
          Intent.FLAG_ACTIVITY_SINGLE_TOP
    })
    finish()
  }
}
