package com.sblashkov.yesnorandomizer.widget

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.localizedAppContext
import com.sblashkov.yesnorandomizer.review.ReviewPromptController

class DecisionTileService : TileService() {

  override fun onStartListening() {
    super.onStartListening()
    val state = QuickDecisionStore(this).readQuickSettingsTile()
    renderTile(state)
  }

  override fun onClick() {
    super.onClick()
    val updated = QuickDecisionStore(this).rollQuickSettingsTile()
    ReviewPromptController(this).onBackgroundRollCompleted()
    val _ = QuickFeedbackPlayer.playRollFeedback(this)
    renderTile(updated)
  }

  private fun renderTile(state: QuickDecisionState) {
    val tile = qsTile ?: return
    val localized = localizedAppContext()
    tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_dice)

    if (!state.hasAnswer) {
      val defaultTitle =
        "${localized.getString(R.string.yes_value)} / ${localized.getString(R.string.no_value)}"
      tile.state = Tile.STATE_INACTIVE
      tile.label = defaultTitle
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        tile.subtitle = localized.getString(R.string.qs_tile_subtitle_idle)
      }
      tile.contentDescription = defaultTitle
    } else {
      val answerText = QuickDecisionEngine.resolveOutcomeText(
        localized,
        state.outcomeKey,
        state.customLabel
      )
      tile.state = Tile.STATE_ACTIVE
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        tile.label = answerText
        tile.subtitle = localized.getString(R.string.qs_tile_subtitle_rolled, state.rollCount)
      } else {
        tile.label = "$answerText (#${state.rollCount})"
      }
      tile.contentDescription = "$answerText (#${state.rollCount})"
    }

    tile.updateTile()
  }

  companion object {
    internal fun requestTileRefresh(context: Context) {
      val appContext = context.applicationContext
      val _ = runCatching {
        requestListeningState(
          appContext,
          ComponentName(appContext, DecisionTileService::class.java)
        )
      }
    }
  }
}
