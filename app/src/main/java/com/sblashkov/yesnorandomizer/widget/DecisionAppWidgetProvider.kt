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
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.sblashkov.yesnorandomizer.MainActivity
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.localizedAppContext
import com.sblashkov.yesnorandomizer.review.ReviewPromptController

internal const val EXTRA_SYNC_OUTCOME = "com.sblashkov.yesnorandomizer.EXTRA_SYNC_OUTCOME"
internal const val EXTRA_FOCUS_QUESTION = "com.sblashkov.yesnorandomizer.EXTRA_FOCUS_QUESTION"
internal const val EXTRA_FROM_WIDGET = "com.sblashkov.yesnorandomizer.EXTRA_FROM_WIDGET"

class DecisionAppWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray
  ) {
    val store = QuickDecisionStore(context)
    for (appWidgetId in appWidgetIds) {
      renderWidget(context, appWidgetManager, appWidgetId, store.readWidget(appWidgetId))
    }
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle
  ) {
    super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    val state = QuickDecisionStore(context).readWidget(appWidgetId)
    renderWidget(context, appWidgetManager, appWidgetId, state, newOptions)
  }

  override fun onDeleted(context: Context, appWidgetIds: IntArray) {
    super.onDeleted(context, appWidgetIds)
    val store = QuickDecisionStore(context)
    for (appWidgetId in appWidgetIds) {
      store.deleteWidget(appWidgetId)
    }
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
          val updated = store.rollWidget(appWidgetId)
          ReviewPromptController(context).onBackgroundRollCompleted()
          val needsWarmup = QuickFeedbackPlayer.playRollFeedback(context)
          val manager = AppWidgetManager.getInstance(context)
          renderWidget(context, manager, appWidgetId, updated)
          if (needsWarmup) {
            val pending = goAsync()
            Handler(Looper.getMainLooper()).postDelayed({
              val _ = runCatching { pending.finish() }
            }, COLD_SOUND_KEEPALIVE_MS)
          }
        }
      }

      ACTION_RESET_WIDGET -> {
        val appWidgetId = intent.getIntExtra(
          AppWidgetManager.EXTRA_APPWIDGET_ID,
          AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
          val updated = QuickDecisionStore(context).resetWidget(appWidgetId)
          val manager = AppWidgetManager.getInstance(context)
          renderWidget(context, manager, appWidgetId, updated)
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
    internal const val ACTION_RESET_WIDGET = "com.sblashkov.yesnorandomizer.ACTION_RESET_WIDGET"

    private const val COLD_SOUND_KEEPALIVE_MS = 160L
    private const val ACTION_ORDINAL_ROLL = 1
    private const val ACTION_ORDINAL_RESET = 2
    private const val ACTION_ORDINAL_OPEN = 3
    private const val ACTION_ORDINAL_ASK = 4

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
      val store = QuickDecisionStore(appContext)
      for (id in ids) {
        renderWidget(appContext, manager, id, store.readWidget(id))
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
      val sharedQuestion = QuickDecisionStore(context).readSharedQuestion()
      val remoteViews = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val compact =
          buildTierViews(localizedContext, appWidgetId, state, SizeTier.COMPACT, sharedQuestion)
        val row =
          buildTierViews(localizedContext, appWidgetId, state, SizeTier.ROW, sharedQuestion)
        val medium =
          buildTierViews(localizedContext, appWidgetId, state, SizeTier.MEDIUM, sharedQuestion)
        val wide =
          buildTierViews(localizedContext, appWidgetId, state, SizeTier.WIDE, sharedQuestion)
        RemoteViews(
          mapOf(
            SizeF(48f, 48f) to compact,
            SizeF(130f, 48f) to row,
            SizeF(130f, 145f) to medium,
            SizeF(250f, 145f) to wide
          )
        )
      } else {
        val options = optionsOverride ?: appWidgetManager.getAppWidgetOptions(appWidgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        buildTierViews(
          localizedContext,
          appWidgetId,
          state,
          resolveSizeTier(minW, minH),
          sharedQuestion
        )
      }
      appWidgetManager.updateAppWidget(appWidgetId, remoteViews)
    }

    internal fun buildTierViews(
      localizedContext: Context,
      appWidgetId: Int,
      state: QuickDecisionState,
      tier: SizeTier,
      sharedQuestion: String = QuickDecisionStore(localizedContext).readSharedQuestion()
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
      views.setTextColor(activeSlotId, resolveTextColor(localizedContext, state.accent))
      views.setTextViewText(outgoingSlotId, outgoingText)
      views.setTextColor(outgoingSlotId, resolveTextColor(localizedContext, state.previousAccent))
      views.setDisplayedChild(R.id.widget_answer_flipper, activeSlot)

      val heroBg = resolveHeroBackground(state.accent, compact = tier == SizeTier.COMPACT)
      val heroTargetId =
        if (tier == SizeTier.COMPACT) android.R.id.background else R.id.widget_answer_flipper
      views.setInt(heroTargetId, "setBackgroundResource", heroBg)

      val rollPendingIntent = broadcastPendingIntent(
        localizedContext,
        appWidgetId,
        ACTION_ROLL_WIDGET,
        ACTION_ORDINAL_ROLL
      )
      views.setOnClickPendingIntent(heroTargetId, rollPendingIntent)

      when (tier) {
        SizeTier.COMPACT -> {
          if (state.rollCount > 0) {
            views.setTextViewText(R.id.widget_roll_badge, "#${state.rollCount}")
            views.setViewVisibility(R.id.widget_roll_badge, View.VISIBLE)
          } else {
            views.setViewVisibility(R.id.widget_roll_badge, View.GONE)
          }
        }

        SizeTier.ROW -> {
          views.setContentDescription(
            R.id.widget_open_app,
            localizedContext.getString(R.string.widget_open_app_label)
          )
          views.setOnClickPendingIntent(
            R.id.widget_open_app,
            openAppPendingIntent(
              localizedContext,
              appWidgetId,
              state.outcomeKey,
              focusQuestion = false,
              actionOrdinal = ACTION_ORDINAL_OPEN
            )
          )
          views.setTextViewText(
            R.id.widget_decide_button,
            localizedContext.getString(R.string.decide_button_text)
          )
          views.setOnClickPendingIntent(R.id.widget_decide_button, rollPendingIntent)
        }

        SizeTier.MEDIUM -> {
          val hasQuestion = sharedQuestion.isNotBlank()
          views.setTextViewText(
            R.id.widget_mode_title,
            if (hasQuestion) sharedQuestion else localizedContext.getString(R.string.question_text_hint)
          )
          views.setTextColor(
            R.id.widget_mode_title,
            ContextCompat.getColor(
              localizedContext,
              if (hasQuestion) R.color.widget_on_surface else R.color.widget_on_surface_variant
            )
          )
          views.setOnClickPendingIntent(
            R.id.widget_mode_title,
            editQuestionPendingIntent(localizedContext, appWidgetId)
          )
          if (state.rollCount > 0) {
            views.setTextViewText(R.id.widget_roll_badge, "#${state.rollCount}")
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
            openAppPendingIntent(
              localizedContext,
              appWidgetId,
              state.outcomeKey,
              focusQuestion = false,
              actionOrdinal = ACTION_ORDINAL_OPEN
            )
          )
          views.setTextViewText(
            R.id.widget_decide_button,
            localizedContext.getString(R.string.decide_button_text)
          )
          views.setOnClickPendingIntent(R.id.widget_decide_button, rollPendingIntent)
        }

        SizeTier.WIDE -> {
          views.setTextViewText(
            R.id.widget_mode_title,
            localizedContext.getString(R.string.app_name)
          )
          views.setContentDescription(
            R.id.widget_open_app,
            localizedContext.getString(R.string.widget_open_app_label)
          )
          views.setOnClickPendingIntent(
            R.id.widget_open_app,
            openAppPendingIntent(
              localizedContext,
              appWidgetId,
              state.outcomeKey,
              focusQuestion = false,
              actionOrdinal = ACTION_ORDINAL_OPEN
            )
          )
          val hasQuestion = sharedQuestion.isNotBlank()
          views.setTextViewText(
            R.id.widget_question_hint,
            if (hasQuestion) sharedQuestion else localizedContext.getString(R.string.question_text_hint)
          )
          views.setTextColor(
            R.id.widget_question_hint,
            ContextCompat.getColor(
              localizedContext,
              if (hasQuestion) R.color.widget_on_surface else R.color.widget_on_surface_variant
            )
          )
          views.setOnClickPendingIntent(
            R.id.widget_question_hint,
            editQuestionPendingIntent(localizedContext, appWidgetId)
          )
          if (state.rollCount > 0) {
            val yesWord = localizedContext.getString(R.string.yes_value)
            val noWord = localizedContext.getString(R.string.no_value)
            views.setTextViewText(
              R.id.widget_tally_text,
              "${state.yesCount} $yesWord · ${state.noCount} $noWord"
            )
            views.setTextViewText(
              R.id.widget_reset_tally,
              localizedContext.getString(R.string.widget_reset_label)
            )
            views.setViewVisibility(R.id.widget_reset_tally, View.VISIBLE)
            views.setOnClickPendingIntent(
              R.id.widget_reset_tally,
              broadcastPendingIntent(
                localizedContext,
                appWidgetId,
                ACTION_RESET_WIDGET,
                ACTION_ORDINAL_RESET
              )
            )
          } else {
            views.setTextViewText(
              R.id.widget_tally_text,
              localizedContext.getString(R.string.widget_idle_hint)
            )
            views.setViewVisibility(R.id.widget_reset_tally, View.GONE)
          }
          views.setTextViewText(
            R.id.widget_decide_button,
            localizedContext.getString(R.string.decide_button_text)
          )
          views.setOnClickPendingIntent(R.id.widget_decide_button, rollPendingIntent)
        }
      }

      return views
    }

    private fun resolveHeroBackground(accent: DecisionAccent, compact: Boolean): Int =
      when (accent) {
        DecisionAccent.PRIMARY ->
          if (compact) R.drawable.widget_compact_yes_bg else R.drawable.widget_hero_yes_bg
        DecisionAccent.TERTIARY ->
          if (compact) R.drawable.widget_compact_no_bg else R.drawable.widget_hero_no_bg
        DecisionAccent.NEUTRAL ->
          if (compact) R.drawable.widget_compact_neutral_bg else R.drawable.widget_hero_neutral_bg
      }

    private fun resolveTextColor(context: Context, accent: DecisionAccent): Int {
      val colorRes = when (accent) {
        DecisionAccent.PRIMARY -> R.color.widget_yes_text
        DecisionAccent.TERTIARY -> R.color.widget_no_text
        DecisionAccent.NEUTRAL -> R.color.widget_neutral_text
      }
      return ContextCompat.getColor(context, colorRes)
    }

    private fun broadcastPendingIntent(
      context: Context,
      appWidgetId: Int,
      action: String,
      actionOrdinal: Int
    ): PendingIntent {
      val intent = Intent(context, DecisionAppWidgetProvider::class.java).apply {
        this.action = action
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        data = "yesnorandomizer://widget/$appWidgetId/$actionOrdinal".toUri()
      }
      return PendingIntent.getBroadcast(
        context,
        (appWidgetId shl 3) or actionOrdinal,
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

    internal fun openAppPendingIntent(
      context: Context,
      instanceId: Int,
      outcomeKey: String?,
      focusQuestion: Boolean,
      actionOrdinal: Int
    ): PendingIntent {
      val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_NEW_TASK
        putExtra(EXTRA_FROM_WIDGET, true)
        if (outcomeKey != null) {
          putExtra(EXTRA_SYNC_OUTCOME, outcomeKey)
        }
        if (focusQuestion) {
          putExtra(EXTRA_FOCUS_QUESTION, true)
        }
        data = "yesnorandomizer://open/$instanceId/$actionOrdinal/${outcomeKey.orEmpty()}".toUri()
      }
      return PendingIntent.getActivity(
        context,
        (instanceId shl 3) or actionOrdinal,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }
  }
}
