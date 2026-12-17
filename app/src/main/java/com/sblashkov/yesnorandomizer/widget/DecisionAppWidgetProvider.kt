package com.sblashkov.yesnorandomizer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.core.net.toUri
import com.sblashkov.yesnorandomizer.MainActivity
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.localizedAppContext
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.tallyEntries
import com.sblashkov.yesnorandomizer.review.ReviewPromptController
import java.text.NumberFormat

internal const val EXTRA_FOCUS_QUESTION = "com.sblashkov.yesnorandomizer.EXTRA_FOCUS_QUESTION"

class DecisionAppWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray
  ) {
    val state = QuickDecisionStore(context).readActiveState()
    for (appWidgetId in appWidgetIds) {
      renderWidget(context, appWidgetManager, appWidgetId, state)
    }
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle
  ) {
    super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    val state = QuickDecisionStore(context).readActiveState()
    renderWidget(context, appWidgetManager, appWidgetId, state, newOptions)
  }

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ACTION_ROLL_WIDGET -> {
        val appWidgetId = intent.getIntExtra(
          AppWidgetManager.EXTRA_APPWIDGET_ID,
          AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
          val store = QuickDecisionStore(context)
          val activePreset = store.readActivePreset(context.localizedAppContext())
          if (store.isEliminationRoundComplete(activePreset)) {
            updateAllWidgets(context)
            DecisionTileService.requestTileRefresh(context)
            return
          }
          store.rollActiveMode()
          ReviewPromptController(context).onBackgroundRollCompleted()
          val needsWarmup = QuickFeedbackPlayer.playRollFeedback(context)
          updateAllWidgets(context)
          DecisionTileService.requestTileRefresh(context)
          if (needsWarmup) {
            val pending = goAsync()
            Handler(Looper.getMainLooper()).postDelayed({
              val _ = runCatching { pending.finish() }
            }, COLD_SOUND_KEEPALIVE_MS)
          }
        }
      }

      ACTION_RESTORE_WIDGET -> {
        val appWidgetId = intent.getIntExtra(
          AppWidgetManager.EXTRA_APPWIDGET_ID,
          AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
          val store = QuickDecisionStore(context)
          val activePreset = store.readActivePreset(context.localizedAppContext())
          if (activePreset.isWheel) {
            store.clearEliminatedKeys(activePreset.id)
          }
          val needsWarmup = QuickFeedbackPlayer.playRollFeedback(context)
          updateAllWidgets(context)
          DecisionTileService.requestTileRefresh(context)
          if (needsWarmup) {
            val pending = goAsync()
            Handler(Looper.getMainLooper()).postDelayed({
              val _ = runCatching { pending.finish() }
            }, COLD_SOUND_KEEPALIVE_MS)
          }
        }
      }

      Intent.ACTION_LOCALE_CHANGED -> {
        super.onReceive(context, intent)
        updateAllWidgets(context)
      }

      else -> super.onReceive(context, intent)
    }
  }

  internal enum class SizeTier {
    COMPACT,
    ROW,
    MEDIUM,
    WIDE
  }

  companion object {
    internal const val ACTION_ROLL_WIDGET = "com.sblashkov.yesnorandomizer.ACTION_ROLL_WIDGET"
    internal const val ACTION_RESTORE_WIDGET = "com.sblashkov.yesnorandomizer.ACTION_RESTORE_WIDGET"

    private const val COLD_SOUND_KEEPALIVE_MS = 160L
    private const val ACTION_ORDINAL_ROLL = 1
    private const val ACTION_ORDINAL_OPEN = 3
    private const val ACTION_ORDINAL_ASK = 4
    private const val ACTION_ORDINAL_TALLY = 5
    private const val ACTION_ORDINAL_RESTORE = 6
    private const val ACTION_ORDINAL_TALLY_OPEN = 7
    private const val TALL_WIDGET_MIN_HEIGHT_DP = 185

    internal fun resolveSizeTier(minWidthDp: Int, minHeightDp: Int): SizeTier = when {
      minWidthDp < 130 -> SizeTier.COMPACT
      minHeightDp < 145 -> SizeTier.ROW
      minWidthDp >= 250 -> SizeTier.WIDE
      else -> SizeTier.MEDIUM
    }

    internal fun updateAllWidgets(context: Context) {
      val appContext = context.applicationContext
      val manager = AppWidgetManager.getInstance(appContext)
      val component = ComponentName(appContext, DecisionAppWidgetProvider::class.java)
      val ids = manager.getAppWidgetIds(component)
      if (ids.isEmpty()) return
      val state = QuickDecisionStore(appContext).readActiveState()
      for (id in ids) {
        renderWidget(appContext, manager, id, state)
      }
    }

    internal fun renderWidget(
      context: Context,
      appWidgetManager: AppWidgetManager,
      appWidgetId: Int,
      state: QuickDecisionState,
      optionsOverride: Bundle? = null
    ) {
      val localizedContext = context.localizedAppContext()
      val store = QuickDecisionStore(context)
      val sharedQuestion = store.readSharedQuestion()
      val activePreset = store.readActivePreset(localizedContext)
      val eliminationEnabled = activePreset.isWheel && store.isEliminationEnabled(activePreset.id)
      val eliminatedKeys =
        if (eliminationEnabled) store.readEliminatedKeys(activePreset.id) else emptySet()

      fun build(tier: SizeTier, showTallyChips: Boolean = false) = buildTierViews(
        localizedContext,
        appWidgetId,
        state,
        tier,
        sharedQuestion,
        activePreset,
        showTallyChips,
        eliminationEnabled,
        eliminatedKeys
      )

      val remoteViews = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        RemoteViews(
          mapOf(
            SizeF(48f, 48f) to build(SizeTier.COMPACT),
            SizeF(130f, 48f) to build(SizeTier.ROW),
            SizeF(130f, 145f) to build(SizeTier.MEDIUM),
            SizeF(250f, 145f) to build(SizeTier.WIDE),
            SizeF(250f, TALL_WIDGET_MIN_HEIGHT_DP.toFloat()) to build(
              SizeTier.WIDE,
              showTallyChips = true
            )
          )
        )
      } else {
        val options = optionsOverride ?: appWidgetManager.getAppWidgetOptions(appWidgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        build(resolveSizeTier(minW, minH), minH >= TALL_WIDGET_MIN_HEIGHT_DP)
      }
      appWidgetManager.updateAppWidget(appWidgetId, remoteViews)
    }

    internal fun buildTierViews(
      localizedContext: Context,
      appWidgetId: Int,
      state: QuickDecisionState,
      tier: SizeTier,
      sharedQuestion: String = QuickDecisionStore(localizedContext).readSharedQuestion(),
      activePreset: DiePreset = QuickDecisionStore(localizedContext).readActivePreset(
        localizedContext
      ),
      showTallyChips: Boolean = false,
      eliminationEnabled: Boolean = activePreset.isWheel &&
          QuickDecisionStore(localizedContext).isEliminationEnabled(activePreset.id),
      eliminatedKeys: Set<String> = if (eliminationEnabled) {
        QuickDecisionStore(localizedContext).readEliminatedKeys(activePreset.id)
      } else emptySet()
    ): RemoteViews {
      val layoutRes = when (tier) {
        SizeTier.COMPACT -> R.layout.widget_decision_compact
        SizeTier.ROW -> R.layout.widget_decision_row
        SizeTier.MEDIUM -> R.layout.widget_decision_medium
        SizeTier.WIDE -> R.layout.widget_decision_wide
      }
      val views = RemoteViews(localizedContext.packageName, layoutRes)

      val activeSlot = state.displayedSlot and 1
      val activeSlotId =
        if (activeSlot == 0) R.id.widget_answer_slot_0 else R.id.widget_answer_slot_1
      val outgoingSlotId =
        if (activeSlot == 0) R.id.widget_answer_slot_1 else R.id.widget_answer_slot_0

      val activeText = QuickDecisionEngine.resolveOutcomeText(
        localizedContext,
        state.outcomeKey,
        state.customLabel
      )
      val outgoingText = QuickDecisionEngine.resolveOutcomeText(
        localizedContext,
        state.previousOutcomeKey,
        state.previousCustomLabel
      )

      views.setTextViewText(activeSlotId, activeText)
      views.setThemedTextColor(activeSlotId, resolveTextColor(state.accent))
      views.setTextViewText(outgoingSlotId, outgoingText)
      views.setThemedTextColor(outgoingSlotId, resolveTextColor(state.previousAccent))
      views.setDisplayedChild(R.id.widget_answer_flipper, activeSlot)

      val fullWidget = tier == SizeTier.COMPACT || tier == SizeTier.ROW
      val heroBg = resolveHeroBackground(state.accent, fullWidget)
      val heroTargetId =
        if (fullWidget) android.R.id.background else R.id.widget_answer_flipper
      views.setInt(heroTargetId, "setBackgroundResource", heroBg)

      val totalActiveOptions = activePreset.activeOptions.size
      val activeEliminatedCount = if (activePreset.isWheel && eliminationEnabled) {
        activePreset.activeOptions.count { it.key in eliminatedKeys }
      } else 0
      val remainingOptions = (totalActiveOptions - activeEliminatedCount).coerceAtLeast(0)
      val isRoundComplete =
        activePreset.isWheel && eliminationEnabled && totalActiveOptions > 0 && remainingOptions == 0
      val isFinalPick =
        activePreset.isWheel && eliminationEnabled && remainingOptions == 1 && totalActiveOptions > 1
      val decideButtonLabel = localizedContext.getString(
        when {
          isRoundComplete -> R.string.wheel_restore_short
          isFinalPick -> R.string.wheel_pick_last
          else -> R.string.decide_button_text
        }
      )

      val rollPendingIntent = broadcastPendingIntent(
        localizedContext,
        appWidgetId
      )
      val restorePendingIntent = restorePendingIntent(
        localizedContext,
        appWidgetId
      )
      val heroClickIntent = when {
        !isRoundComplete -> rollPendingIntent
        fullWidget -> tallyPendingIntent(localizedContext, appWidgetId, showOpenApp = true)
        else -> tallyPendingIntent(localizedContext, appWidgetId)
      }
      views.setOnClickPendingIntent(heroTargetId, heroClickIntent)

      when (tier) {
        SizeTier.COMPACT -> {
          if (activePreset.isWheel && eliminationEnabled) {
            views.setTextViewText(
              R.id.widget_roll_badge,
              localizedContext.getString(
                R.string.wheel_remaining_compact,
                remainingOptions,
                totalActiveOptions
              )
            )
            views.setViewVisibility(R.id.widget_roll_badge, View.VISIBLE)
          } else if (state.rollCount > 0) {
            views.setTextViewText(R.id.widget_roll_badge, "#${state.rollCount}")
            views.setViewVisibility(R.id.widget_roll_badge, View.VISIBLE)
          } else {
            views.setViewVisibility(R.id.widget_roll_badge, View.GONE)
          }
        }

        SizeTier.ROW -> Unit

        SizeTier.MEDIUM -> {
          val hasQuestion = sharedQuestion.isNotBlank()
          val showPresetFallback = activePreset.isWheel || !activePreset.isDefaultEqualYesNo
          val headerText = when {
            hasQuestion -> sharedQuestion
            showPresetFallback -> activePreset.title
            else -> localizedContext.getString(R.string.question_text_hint)
          }
          views.setTextViewText(R.id.widget_mode_title, headerText)
          views.setThemedTextColor(
            R.id.widget_mode_title,
            if (hasQuestion || showPresetFallback) R.color.widget_on_surface else R.color.widget_on_surface_variant
          )
          views.setOnClickPendingIntent(
            R.id.widget_mode_title,
            editQuestionPendingIntent(localizedContext, appWidgetId)
          )
          if (activePreset.isWheel && eliminationEnabled) {
            val compactLeft = localizedContext.getString(
              R.string.wheel_remaining_compact,
              remainingOptions,
              totalActiveOptions
            )
            val fullLeft = localizedContext.getString(
              R.string.wheel_remaining_left,
              remainingOptions,
              totalActiveOptions
            )
            views.setTextViewText(R.id.widget_roll_badge, "$compactLeft ▾")
            views.setContentDescription(
              R.id.widget_roll_badge,
              "${localizedContext.getString(R.string.wheel_tally_title)}, $fullLeft"
            )
            views.setOnClickPendingIntent(
              R.id.widget_roll_badge,
              tallyPendingIntent(localizedContext, appWidgetId)
            )
            views.setViewVisibility(R.id.widget_roll_badge, View.VISIBLE)
          } else if (state.rollCount > 0) {
            val numbers =
              NumberFormat.getIntegerInstance(localizedContext.resources.configuration.locales[0])
            views.setTextViewText(R.id.widget_roll_badge, "#${numbers.format(state.rollCount)} ▾")
            views.setContentDescription(
              R.id.widget_roll_badge,
              tallyDescription(localizedContext, state.rollCount, activePreset.isWheel)
            )
            views.setOnClickPendingIntent(
              R.id.widget_roll_badge,
              tallyPendingIntent(localizedContext, appWidgetId)
            )
            views.setViewVisibility(R.id.widget_roll_badge, View.VISIBLE)
          } else {
            views.setViewVisibility(R.id.widget_roll_badge, View.GONE)
          }
          views.setContentDescription(
            R.id.widget_open_app,
            localizedContext.getString(R.string.widget_open_app_label)
          )
          views.setOnClickPendingIntent(
            R.id.widget_open_app,
            openAppPendingIntent(localizedContext, appWidgetId)
          )
          views.setTextViewText(R.id.widget_decide_button, decideButtonLabel)
          views.setOnClickPendingIntent(
            R.id.widget_decide_button,
            if (isRoundComplete) restorePendingIntent else rollPendingIntent
          )
        }

        SizeTier.WIDE -> {
          views.setImageViewResource(
            R.id.widget_tool_icon,
            if (activePreset.isWheel) R.drawable.ic_widget_wheel else R.drawable.ic_widget_dice
          )
          val modeHeader = if (activePreset.id == MODE_YES_NO) {
            localizedContext.getString(R.string.app_launcher_name)
          } else {
            activePreset.title
          }
          views.setTextViewText(R.id.widget_mode_title, modeHeader)
          views.setContentDescription(
            R.id.widget_open_app,
            localizedContext.getString(R.string.widget_open_app_label)
          )
          views.setOnClickPendingIntent(
            R.id.widget_open_app,
            openAppPendingIntent(localizedContext, appWidgetId)
          )
          val hasQuestion = sharedQuestion.isNotBlank()
          val promptPlaceholder = localizedContext.getString(
            if (activePreset.isWheel) R.string.wheel_note_hint else R.string.question_text_hint
          )
          views.setTextViewText(
            R.id.widget_question_hint,
            if (hasQuestion) sharedQuestion else promptPlaceholder
          )
          views.setThemedTextColor(
            R.id.widget_question_hint,
            if (hasQuestion) R.color.widget_on_surface else R.color.widget_on_surface_variant
          )
          views.setOnClickPendingIntent(
            R.id.widget_question_hint,
            editQuestionPendingIntent(localizedContext, appWidgetId)
          )
          views.bindWideTally(
            localizedContext,
            appWidgetId,
            state,
            activePreset,
            showTallyChips,
            eliminationEnabled,
            remainingOptions,
            totalActiveOptions
          )
          views.setTextViewText(R.id.widget_decide_button, decideButtonLabel)
          views.setOnClickPendingIntent(
            R.id.widget_decide_button,
            if (isRoundComplete) restorePendingIntent else rollPendingIntent
          )
        }
      }

      return views
    }

    private fun RemoteViews.bindWideTally(
      context: Context,
      appWidgetId: Int,
      state: QuickDecisionState,
      preset: DiePreset,
      showChips: Boolean,
      eliminationEnabled: Boolean,
      remainingOptions: Int,
      totalActiveOptions: Int
    ) {
      val hasRolls = state.rollCount > 0
      val showElimination = preset.isWheel && eliminationEnabled
      if (showElimination) {
        val leftText = context.getString(
          R.string.wheel_remaining_left,
          remainingOptions,
          totalActiveOptions
        )
        setTextViewText(R.id.widget_tally_text, "$leftText ▾")
        setContentDescription(
          R.id.widget_tally_row,
          "${context.getString(R.string.wheel_tally_title)}, $leftText"
        )
        setOnClickPendingIntent(R.id.widget_tally_row, tallyPendingIntent(context, appWidgetId))
      } else {
        val total = context.resources.getQuantityString(
          if (preset.isWheel) R.plurals.wheel_tally_total else R.plurals.roll_tally_total,
          state.rollCount,
          state.rollCount
        )
        val idle = context.getString(
          if (preset.isWheel) R.string.widget_idle_hint_wheel else R.string.widget_idle_hint
        )
        setTextViewText(R.id.widget_tally_text, if (hasRolls) "$total ▾" else idle)
        setContentDescription(
          R.id.widget_tally_row,
          if (hasRolls) tallyDescription(context, state.rollCount, preset.isWheel) else null
        )
        setOnClickPendingIntent(
          R.id.widget_tally_row,
          if (hasRolls) tallyPendingIntent(context, appWidgetId) else null
        )
      }

      val rows = listOf(R.id.widget_tally_chips_first, R.id.widget_tally_chips_second)
      val entries = if (!preset.isWheel && hasRolls && showChips && preset.options.size <= 6) {
        preset.tallyEntries(state)
      } else {
        emptyList()
      }
      val numbers = NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
      for ([rowIndex, rowId] in rows.withIndex()) {
        removeAllViews(rowId)
        val rowEntries = entries.drop(rowIndex * 3).take(3)
        setViewVisibility(rowId, if (rowEntries.isEmpty()) View.GONE else View.VISIBLE)
        for ([column, entry] in rowEntries.withIndex()) {
          val index = ('①'.code + rowIndex * 3 + column).toChar()
          val accent = entry.option.paletteSlot.accent
          val chip = RemoteViews(context.packageName, R.layout.widget_tally_chip)
          chip.setTextViewText(R.id.widget_tally_chip, "$index ${numbers.format(entry.count)}")
          chip.setInt(
            R.id.widget_tally_chip,
            "setBackgroundResource",
            resolveHeroBackground(accent, compact = false)
          )
          chip.setThemedTextColor(R.id.widget_tally_chip, resolveTextColor(accent))
          addView(rowId, chip)
        }
      }
    }

    private fun tallyDescription(context: Context, count: Int, isWheel: Boolean = false): String {
      val title =
        context.getString(if (isWheel) R.string.wheel_tally_title else R.string.roll_tally_title)
      val total = context.resources.getQuantityString(
        if (isWheel) R.plurals.wheel_tally_total else R.plurals.roll_tally_total,
        count,
        count
      )
      return "$title, $total"
    }

    private fun tallyPendingIntent(
      context: Context,
      appWidgetId: Int,
      showOpenApp: Boolean = false
    ): PendingIntent {
      val ordinal = if (showOpenApp) ACTION_ORDINAL_TALLY_OPEN else ACTION_ORDINAL_TALLY
      val intent = Intent(context, RollTallyActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (showOpenApp) {
          putExtra(EXTRA_SHOW_OPEN_APP, true)
        }
        data = "yesnorandomizer://widget/$appWidgetId/$ordinal".toUri()
      }
      return PendingIntent.getActivity(
        context, (appWidgetId shl 3) or ordinal, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    private fun resolveHeroBackground(accent: DecisionAccent, compact: Boolean): Int =
      when (accent) {
        DecisionAccent.PRIMARY ->
          if (compact) R.drawable.widget_compact_yes_bg else R.drawable.widget_hero_yes_bg

        DecisionAccent.TERTIARY ->
          if (compact) R.drawable.widget_compact_no_bg else R.drawable.widget_hero_no_bg

        DecisionAccent.SECONDARY, DecisionAccent.CERULEAN ->
          if (compact) R.drawable.widget_compact_secondary_bg else R.drawable.widget_hero_secondary_bg

        DecisionAccent.VIOLET, DecisionAccent.PLUM ->
          if (compact) R.drawable.widget_compact_violet_bg else R.drawable.widget_hero_violet_bg

        DecisionAccent.EMERALD, DecisionAccent.OLIVE ->
          if (compact) R.drawable.widget_compact_emerald_bg else R.drawable.widget_hero_emerald_bg

        DecisionAccent.AMBER, DecisionAccent.WALNUT ->
          if (compact) R.drawable.widget_compact_amber_bg else R.drawable.widget_hero_amber_bg

        DecisionAccent.ROSEWOOD ->
          if (compact) R.drawable.widget_compact_no_bg else R.drawable.widget_hero_no_bg

        DecisionAccent.SLATE ->
          if (compact) R.drawable.widget_compact_yes_bg else R.drawable.widget_hero_yes_bg

        DecisionAccent.NEUTRAL ->
          if (compact) R.drawable.widget_compact_neutral_bg else R.drawable.widget_hero_neutral_bg
      }

    @ColorRes
    private fun resolveTextColor(accent: DecisionAccent): Int =
      when (accent) {
        DecisionAccent.PRIMARY, DecisionAccent.SLATE -> R.color.widget_yes_text
        DecisionAccent.TERTIARY, DecisionAccent.ROSEWOOD -> R.color.widget_no_text
        DecisionAccent.SECONDARY, DecisionAccent.CERULEAN -> R.color.widget_secondary_text
        DecisionAccent.VIOLET, DecisionAccent.PLUM -> R.color.widget_violet_text
        DecisionAccent.EMERALD, DecisionAccent.OLIVE -> R.color.widget_emerald_text
        DecisionAccent.AMBER, DecisionAccent.WALNUT -> R.color.widget_amber_text
        DecisionAccent.NEUTRAL -> R.color.widget_neutral_text
      }

    private fun RemoteViews.setThemedTextColor(viewId: Int, @ColorRes colorRes: Int) {
      // Resolve the resource in the launcher when it reapplies the widget after a theme change.
      // Older hosts use the theme-aware default in the layout.
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setColor(viewId, "setTextColor", colorRes)
      }
    }

    private fun broadcastPendingIntent(
      context: Context,
      appWidgetId: Int
    ): PendingIntent {
      val intent = Intent(context, DecisionAppWidgetProvider::class.java).apply {
        this.action = ACTION_ROLL_WIDGET

        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        data = "yesnorandomizer://widget/$appWidgetId/$ACTION_ORDINAL_ROLL".toUri()
      }
      return PendingIntent.getBroadcast(
        context,
        (appWidgetId shl 3) or ACTION_ORDINAL_ROLL,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    private fun restorePendingIntent(
      context: Context,
      appWidgetId: Int
    ): PendingIntent {
      val intent = Intent(context, DecisionAppWidgetProvider::class.java).apply {
        this.action = ACTION_RESTORE_WIDGET
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        data = "yesnorandomizer://widget/$appWidgetId/$ACTION_ORDINAL_RESTORE".toUri()
      }
      return PendingIntent.getBroadcast(
        context,
        (appWidgetId shl 3) or ACTION_ORDINAL_RESTORE,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    internal fun editQuestionPendingIntent(
      context: Context,
      appWidgetId: Int
    ): PendingIntent {
      val intent = Intent(context, WidgetQuestionActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        data = "yesnorandomizer://widget-question/$appWidgetId".toUri()
      }
      return PendingIntent.getActivity(
        context,
        (appWidgetId shl 3) or ACTION_ORDINAL_ASK,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    private fun openAppPendingIntent(
      context: Context,
      instanceId: Int
    ): PendingIntent {
      val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_NEW_TASK
        data = "yesnorandomizer://open/$instanceId/$ACTION_ORDINAL_OPEN".toUri()
      }
      return PendingIntent.getActivity(
        context,
        (instanceId shl 3) or ACTION_ORDINAL_OPEN,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }
  }
}
