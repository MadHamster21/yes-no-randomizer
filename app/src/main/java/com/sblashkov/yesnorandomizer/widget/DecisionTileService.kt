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
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.review.ReviewPromptController

internal data class QuickTilePresentation(
  val isActive: Boolean,
  val iconAnswerText: String?,
  val label: String,
  val subtitle: String,
  val legacySingleLineLabel: String,
  val contentDescription: String
)

class DecisionTileService : TileService() {

  override fun onStartListening() {
    super.onStartListening()
    val store = QuickDecisionStore(this)
    renderTile(store.readActiveState(), store.readSharedQuestion())
  }

  override fun onClick() {
    super.onClick()
    val store = QuickDecisionStore(this)
    val activePreset = store.readActivePreset(localizedAppContext())
    val updated = if (store.isEliminationRoundComplete(activePreset)) {
      store.clearEliminatedKeys(activePreset.id)
      store.readActiveState(activePreset.id)
    } else {
      val rolled = store.rollActiveMode()
      ReviewPromptController(this).onBackgroundRollCompleted()
      rolled
    }
    val _ = QuickFeedbackPlayer.playRollFeedback(this)
    renderTile(updated, store.readSharedQuestion())
    DecisionAppWidgetProvider.updateAllWidgets(this)
  }

  private fun renderTile(state: QuickDecisionState, sharedQuestion: String) {
    val tile = qsTile ?: return
    val localized = localizedAppContext()
    val store = QuickDecisionStore(this)
    val activePreset = store.readActivePreset(localized)
    val eliminationEnabled = activePreset.isWheel && store.isEliminationEnabled(activePreset.id)
    val eliminatedKeys =
      if (eliminationEnabled) store.readEliminatedKeys(activePreset.id) else emptySet()
    (val isActive, val iconAnswerText, val label, val subtitle, val legacySingleLineLabel, val contentDescription) = resolveTilePresentation(
      localized,
      state,
      sharedQuestion,
      activePreset,
      eliminationEnabled,
      eliminatedKeys
    )

    tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.icon = if (iconAnswerText != null) {
      Icon.createWithBitmap(createAnswerTileBitmap(iconAnswerText, state.rollCount))
    } else {
      val iconRes = if (activePreset.isWheel) R.drawable.ic_wheel else R.drawable.ic_qs_dice
      Icon.createWithResource(this, iconRes)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      tile.label = label
      tile.subtitle = subtitle
    } else {
      tile.label = legacySingleLineLabel
    }
    tile.contentDescription = contentDescription

    tile.updateTile()
  }

  companion object {
    private const val ICON_SIZE_PX = 96
    private const val MAX_TEXT_WIDTH_PX = 92f
    private val WHITESPACE_REGEX = Regex("\\s+")

    internal fun resolveTilePresentation(
      localizedContext: Context,
      state: QuickDecisionState,
      sharedQuestion: String,
      activePreset: DiePreset = QuickDecisionStore(localizedContext).readActivePreset(
        localizedContext
      ),
      eliminationEnabled: Boolean = activePreset.isWheel &&
          QuickDecisionStore(localizedContext).isEliminationEnabled(activePreset.id),
      eliminatedKeys: Set<String> = if (eliminationEnabled) {
        QuickDecisionStore(localizedContext).readEliminatedKeys(activePreset.id)
      } else emptySet()
    ): QuickTilePresentation {
      val singleLineQuestion = sharedQuestion.replace(WHITESPACE_REGEX, " ").trim()
      val hasQuestion = singleLineQuestion.isNotEmpty()
      val totalActive = activePreset.activeOptions.size
      val activeEliminated = if (activePreset.isWheel && eliminationEnabled) {
        activePreset.activeOptions.count { it.key in eliminatedKeys }
      } else 0
      val remaining = (totalActive - activeEliminated).coerceAtLeast(0)

      if (!state.hasAnswer) {
        val defaultTitle = activePreset.title
        val idleSubtitle = localizedContext.getString(
          if (activePreset.isWheel) R.string.qs_tile_subtitle_idle_wheel else R.string.qs_tile_subtitle_idle
        )
        val label = if (hasQuestion) singleLineQuestion else defaultTitle
        return QuickTilePresentation(
          isActive = false,
          iconAnswerText = null,
          label = label,
          subtitle = idleSubtitle,
          legacySingleLineLabel = label,
          contentDescription = if (hasQuestion) "$singleLineQuestion · $idleSubtitle" else defaultTitle
        )
      }

      val answerText = QuickDecisionEngine.resolveOutcomeText(
        localizedContext,
        state.outcomeKey,
        state.customLabel
      )
      val tallyText = localizedContext.resources.getQuantityString(
        if (activePreset.isWheel) R.plurals.wheel_tally_total else R.plurals.roll_tally_total,
        state.rollCount,
        state.rollCount
      )
      val subtitleText = if (activePreset.isWheel && eliminationEnabled) {
        if (totalActive > 0 && remaining == 0) {
          localizedContext.getString(R.string.qs_tile_subtitle_restore_wheel)
        } else {
          localizedContext.getString(R.string.wheel_remaining_left, remaining, totalActive)
        }
      } else {
        tallyText
      }
      val fallbackLabel = if (activePreset.id == MODE_YES_NO) {
        localizedContext.getString(R.string.app_launcher_name)
      } else {
        activePreset.title
      }
      val primaryLabel = if (hasQuestion) singleLineQuestion else fallbackLabel
      val legacyLabel = "$answerText · $subtitleText"
      val detailSummary = if (subtitleText == tallyText) tallyText else "$subtitleText · $tallyText"
      val description = if (hasQuestion) {
        "$answerText · $singleLineQuestion · $detailSummary"
      } else {
        "$answerText · $detailSummary"
      }

      return QuickTilePresentation(
        isActive = true,
        iconAnswerText = answerText,
        label = primaryLabel,
        subtitle = subtitleText,
        legacySingleLineLabel = legacyLabel,
        contentDescription = description
      )
    }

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
