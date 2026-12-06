package com.sblashkov.yesnorandomizer.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.sblashkov.yesnorandomizer.APP_PREFS_NAME
import com.sblashkov.yesnorandomizer.R
import kotlin.random.Random

internal const val MODE_YES_NO = "yes_no"
internal const val OUTCOME_YES = "yes"
internal const val OUTCOME_NO = "no"
internal const val ACTIVE_MODE_PREF_KEY = "active_mode_pref"
internal const val QS_TILE_SLOT_ID = "qs_tile"

internal enum class DecisionAccent(val id: String) {
  NEUTRAL("neutral"),
  PRIMARY("primary"),
  TERTIARY("tertiary");

  companion object {
    fun fromId(id: String?): DecisionAccent = entries.firstOrNull { it.id == id } ?: NEUTRAL
  }
}

/**
 * Per-surface decision state (independent per widget instance or Quick Settings tile).
 *
 * Designed around modeId + outcomeKey + optional customLabel so future modes (Custom 6-Face Die,
 * Spin the Wheel, Coin Flip) and Phase 2.3 History/Stats plug in without changing widget layouts
 * or ViewFlipper animation plumbing.
 */
internal data class QuickDecisionState(
  val modeId: String = MODE_YES_NO,
  val outcomeKey: String? = null,
  val customLabel: String? = null,
  val accent: DecisionAccent = DecisionAccent.NEUTRAL,
  val previousOutcomeKey: String? = null,
  val previousCustomLabel: String? = null,
  val previousAccent: DecisionAccent = DecisionAccent.NEUTRAL,
  val rollCount: Int = 0,
  val yesCount: Int = 0,
  val noCount: Int = 0,
  val displayedSlot: Int = 0
) {
  val hasAnswer: Boolean
    get() = outcomeKey != null || !customLabel.isNullOrBlank()
}

internal object QuickDecisionEngine {
  fun rollNext(
    current: QuickDecisionState,
    activeModeId: String = MODE_YES_NO,
    chooseBoolean: () -> Boolean = Random::nextBoolean
  ): QuickDecisionState {
    // When more modes arrive in Phase 2/3, dispatch on activeModeId here.
    val isYes = chooseBoolean()
    val nextKey = if (isYes) OUTCOME_YES else OUTCOME_NO
    val nextAccent = if (isYes) DecisionAccent.PRIMARY else DecisionAccent.TERTIARY
    val sameMode = current.modeId == activeModeId
    val baseYes = if (sameMode) current.yesCount else 0
    val baseNo = if (sameMode) current.noCount else 0
    val baseRolls = if (sameMode) current.rollCount else 0
    return QuickDecisionState(
      modeId = activeModeId,
      outcomeKey = nextKey,
      customLabel = null,
      accent = nextAccent,
      previousOutcomeKey = current.outcomeKey,
      previousCustomLabel = current.customLabel,
      previousAccent = current.accent,
      rollCount = baseRolls + 1,
      yesCount = baseYes + if (isYes) 1 else 0,
      noCount = baseNo + if (isYes) 0 else 1,
      displayedSlot = 1 - (current.displayedSlot and 1)
    )
  }

  fun reset(
    current: QuickDecisionState,
    activeModeId: String = current.modeId
  ): QuickDecisionState {
    if (!current.hasAnswer && current.rollCount == 0) return current.copy(modeId = activeModeId)
    return QuickDecisionState(
      modeId = activeModeId,
      outcomeKey = null,
      customLabel = null,
      accent = DecisionAccent.NEUTRAL,
      previousOutcomeKey = current.outcomeKey,
      previousCustomLabel = current.customLabel,
      previousAccent = current.accent,
      rollCount = 0,
      yesCount = 0,
      noCount = 0,
      displayedSlot = 1 - (current.displayedSlot and 1)
    )
  }

  fun resolveOutcomeText(
    localizedContext: Context,
    outcomeKey: String?,
    customLabel: String?
  ): String {
    if (!customLabel.isNullOrBlank()) return customLabel
    return when (outcomeKey) {
      OUTCOME_YES -> localizedContext.getString(R.string.yes_value).uppercase()
      OUTCOME_NO -> localizedContext.getString(R.string.no_value).uppercase()
      else -> "?"
    }
  }
}

internal class QuickDecisionStore(context: Context) {
  private val appContext = context.applicationContext
  private val widgetPrefs: SharedPreferences =
    appContext.getSharedPreferences(WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
  private val appPrefs: SharedPreferences =
    appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)

  fun activeModeId(): String =
    appPrefs.getString(ACTIVE_MODE_PREF_KEY, null) ?: MODE_YES_NO

  fun readWidget(appWidgetId: Int): QuickDecisionState = readSlot(widgetKey(appWidgetId))

  fun rollWidget(
    appWidgetId: Int,
    chooseBoolean: () -> Boolean = Random::nextBoolean
  ): QuickDecisionState {
    val slot = widgetKey(appWidgetId)
    val next = QuickDecisionEngine.rollNext(readSlot(slot), activeModeId(), chooseBoolean)
    writeSlot(slot, next)
    return next
  }

  fun resetWidget(appWidgetId: Int): QuickDecisionState {
    val slot = widgetKey(appWidgetId)
    val next = QuickDecisionEngine.reset(readSlot(slot), activeModeId())
    writeSlot(slot, next)
    return next
  }

  fun deleteWidget(appWidgetId: Int) {
    val prefix = "${widgetKey(appWidgetId)}_"
    widgetPrefs.edit {
      for (key in widgetPrefs.all.keys.filter { it.startsWith(prefix) }) {
        remove(key)
      }
    }
  }

  fun readQuickSettingsTile(): QuickDecisionState = readSlot(QS_TILE_SLOT_ID)

  fun rollQuickSettingsTile(
    chooseBoolean: () -> Boolean = Random::nextBoolean
  ): QuickDecisionState {
    val next = QuickDecisionEngine.rollNext(
      readSlot(QS_TILE_SLOT_ID),
      activeModeId(),
      chooseBoolean
    )
    writeSlot(QS_TILE_SLOT_ID, next)
    return next
  }

  fun readSharedQuestion(): String =
    widgetPrefs.getString(SHARED_QUESTION_KEY, null).orEmpty()

  fun writeQuestionFromApp(text: String) {
    widgetPrefs.edit {
      putString(SHARED_QUESTION_KEY, text)
      putBoolean(QUESTION_PENDING_APP_SYNC_KEY, false)
    }
  }

  fun writeQuestionFromWidget(text: String) {
    widgetPrefs.edit {
      putString(SHARED_QUESTION_KEY, text)
      putBoolean(QUESTION_PENDING_APP_SYNC_KEY, true)
    }
  }

  fun consumePendingQuestionForApp(): String? {
    if (!widgetPrefs.getBoolean(QUESTION_PENDING_APP_SYNC_KEY, false)) return null
    val text = readSharedQuestion()
    widgetPrefs.edit {
      putBoolean(QUESTION_PENDING_APP_SYNC_KEY, false)
    }
    return text
  }

  fun acknowledgeAppQuestionSynced() {
    if (widgetPrefs.getBoolean(QUESTION_PENDING_APP_SYNC_KEY, false)) {
      widgetPrefs.edit {
        putBoolean(QUESTION_PENDING_APP_SYNC_KEY, false)
      }
    }
  }

  private fun widgetKey(appWidgetId: Int): String = "widget_$appWidgetId"

  private fun readSlot(slot: String): QuickDecisionState = QuickDecisionState(
    modeId = widgetPrefs.getString("${slot}_mode", null) ?: MODE_YES_NO,
    outcomeKey = widgetPrefs.getString("${slot}_outcome", null),
    customLabel = widgetPrefs.getString("${slot}_label", null),
    accent = DecisionAccent.fromId(widgetPrefs.getString("${slot}_accent", null)),
    previousOutcomeKey = widgetPrefs.getString("${slot}_prev_outcome", null),
    previousCustomLabel = widgetPrefs.getString("${slot}_prev_label", null),
    previousAccent = DecisionAccent.fromId(widgetPrefs.getString("${slot}_prev_accent", null)),
    rollCount = widgetPrefs.getInt("${slot}_rolls", 0),
    yesCount = widgetPrefs.getInt("${slot}_yes", 0),
    noCount = widgetPrefs.getInt("${slot}_no", 0),
    displayedSlot = widgetPrefs.getInt("${slot}_slot", 0) and 1
  )

  private fun writeSlot(slot: String, state: QuickDecisionState) = widgetPrefs.edit {
    putString("${slot}_mode", state.modeId)
    putString("${slot}_outcome", state.outcomeKey)
    putString("${slot}_label", state.customLabel)
    putString("${slot}_accent", state.accent.id)
    putString("${slot}_prev_outcome", state.previousOutcomeKey)
    putString("${slot}_prev_label", state.previousCustomLabel)
    putString("${slot}_prev_accent", state.previousAccent.id)
    putInt("${slot}_rolls", state.rollCount)
    putInt("${slot}_yes", state.yesCount)
    putInt("${slot}_no", state.noCount)
    putInt("${slot}_slot", state.displayedSlot and 1)
  }

  companion object {
    internal const val WIDGET_PREFS_NAME = "decision_widget_prefs"
    private const val SHARED_QUESTION_KEY = "shared_question_text"
    private const val QUESTION_PENDING_APP_SYNC_KEY = "shared_question_pending_app_sync"
  }
}
