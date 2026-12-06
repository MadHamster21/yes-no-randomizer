package com.sblashkov.yesnorandomizer.widget

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.TextPaint
import android.text.TextUtils
import android.util.DisplayMetrics
import androidx.core.graphics.createBitmap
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

    if (!state.hasAnswer) {
      val defaultTitle =
        "${localized.getString(R.string.yes_value)} / ${localized.getString(R.string.no_value)}"
      tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_dice)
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
      // Render the localized answer + roll counter directly into the 24dp monochrome tile icon
      // so compact 1x1 Quick Settings tiles (top shelf / Android 16 icon-only tiles) display
      // the generated response instead of a static die icon.
      tile.icon = Icon.createWithBitmap(createAnswerTileBitmap(answerText, state.rollCount))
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
    private const val ICON_SIZE_PX = 96
    private const val MAX_TEXT_WIDTH_PX = 92f

    internal fun createAnswerTileBitmap(answerText: String, rollCount: Int): Bitmap {
      val bitmap = createBitmap(ICON_SIZE_PX, ICON_SIZE_PX).apply {
        density = DisplayMetrics.DENSITY_XXXHIGH
      }
      val canvas = Canvas(bitmap)

      val word = answerText.trim().ifEmpty { "?" }
      val wordPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = -0.02f
      }

      var fontSize = 52f
      wordPaint.textSize = fontSize
      while (fontSize > 18f && wordPaint.measureText(word) > MAX_TEXT_WIDTH_PX) {
        fontSize -= 1f
        wordPaint.textSize = fontSize
      }
      val fittedWord = if (wordPaint.measureText(word) > MAX_TEXT_WIDTH_PX) {
        TextUtils.ellipsize(word, wordPaint, MAX_TEXT_WIDTH_PX, TextUtils.TruncateAt.END).toString()
      } else {
        word
      }

      val wordBounds = Rect()
      wordPaint.getTextBounds(fittedWord, 0, fittedWord.length, wordBounds)
      val hasRollBadge = rollCount > 0
      val targetCenterY = if (hasRollBadge) 35f else 48f
      val wordBaseline = targetCenterY - wordBounds.exactCenterY()
      canvas.drawText(fittedWord, ICON_SIZE_PX / 2f, wordBaseline, wordPaint)

      if (hasRollBadge) {
        val badge = "#$rollCount"
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
          color = Color.argb(220, 255, 255, 255)
          textAlign = Paint.Align.CENTER
          typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
          textSize = 23f
        }
        val fittedBadge = if (badgePaint.measureText(badge) > MAX_TEXT_WIDTH_PX) {
          TextUtils.ellipsize(badge, badgePaint, MAX_TEXT_WIDTH_PX, TextUtils.TruncateAt.END)
            .toString()
        } else {
          badge
        }
        val badgeBounds = Rect()
        badgePaint.getTextBounds(fittedBadge, 0, fittedBadge.length, badgeBounds)
        val badgeBaseline = 76f - badgeBounds.exactCenterY()
        canvas.drawText(fittedBadge, ICON_SIZE_PX / 2f, badgeBaseline, badgePaint)
      }

      return bitmap
    }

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
