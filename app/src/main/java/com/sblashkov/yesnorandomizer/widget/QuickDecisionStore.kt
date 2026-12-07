package com.sblashkov.yesnorandomizer.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.sblashkov.yesnorandomizer.APP_PREFS_NAME
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.translation.QuestionSnapshot
import kotlin.random.Random

internal const val MODE_YES_NO = "yes_no"
internal const val OUTCOME_YES = "yes"
internal const val OUTCOME_NO = "no"
internal const val ACTIVE_MODE_PREF_KEY = "active_mode_pref"

internal enum class DecisionAccent(val id: String) {
  NEUTRAL("neutral"),
  PRIMARY("primary"),
  TERTIARY("tertiary");

  companion object {
    fun fromId(id: String?): DecisionAccent = entries.firstOrNull { it.id == id } ?: NEUTRAL
  }
}

/**
 * Shared decision state scoped by [modeId] across the Main App, Floating PiP, Home Screen Widgets,
 * and Quick Settings Tile.
 *
 * Designed around modeId + outcomeKey + optional customLabel so future modes (Custom 6-Face Die,
 * Spin the Wheel, Coin Flip) and dedicated preset widgets each get their own isolated state while
 * keeping all surfaces of the active mode in lockstep.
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
  val displayedSlot: Int = 0,
  val revision: Long = 0L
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
    val nextKey = if (chooseBoolean()) OUTCOME_YES else OUTCOME_NO
    return recordOutcome(current, nextKey, activeModeId)
  }

  fun recordOutcome(
    current: QuickDecisionState,
    outcomeKey: String,
    activeModeId: String = MODE_YES_NO,
    customLabel: String? = null
  ): QuickDecisionState {
    val isYes = outcomeKey == OUTCOME_YES
    val nextAccent = if (isYes) DecisionAccent.PRIMARY else DecisionAccent.TERTIARY
    val sameMode = current.modeId == activeModeId
    val baseYes = if (sameMode) current.yesCount else 0
    val baseNo = if (sameMode) current.noCount else 0
    val baseRolls = if (sameMode) current.rollCount else 0
    return QuickDecisionState(
      modeId = activeModeId,
      outcomeKey = outcomeKey,
      customLabel = customLabel,
      accent = nextAccent,
      previousOutcomeKey = current.outcomeKey,
      previousCustomLabel = current.customLabel,
      previousAccent = current.accent,
      rollCount = baseRolls + 1,
      yesCount = baseYes + if (isYes) 1 else 0,
      noCount = baseNo + if (isYes) 0 else 1,
      displayedSlot = 1 - (current.displayedSlot and 1),
      revision = current.revision + 1L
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
      displayedSlot = 1 - (current.displayedSlot and 1),
      revision = current.revision + 1L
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

  fun readActiveState(modeId: String = activeModeId()): QuickDecisionState {
    migrateLegacyPerSurfaceSlotsIfNeeded(modeId)
    return readSlot(modeSlot(modeId), modeId)
  }

  fun rollActiveMode(
    modeId: String = activeModeId(),
    chooseBoolean: () -> Boolean = Random::nextBoolean
  ): QuickDecisionState {
    migrateLegacyPerSurfaceSlotsIfNeeded(modeId)
    val slot = modeSlot(modeId)
    val next = QuickDecisionEngine.rollNext(readSlot(slot, modeId), modeId, chooseBoolean)
    writeSlot(slot, next)
    return next
  }

  fun recordAppOutcome(
    outcomeKey: String,
    modeId: String = activeModeId()
  ): QuickDecisionState {
    migrateLegacyPerSurfaceSlotsIfNeeded(modeId)
    val slot = modeSlot(modeId)
    val next = QuickDecisionEngine.recordOutcome(readSlot(slot, modeId), outcomeKey, modeId)
    writeSlot(slot, next)
    return next
  }

  fun resetActiveMode(modeId: String = activeModeId()): QuickDecisionState {
    migrateLegacyPerSurfaceSlotsIfNeeded(modeId)
    val slot = modeSlot(modeId)
    val next = QuickDecisionEngine.reset(readSlot(slot, modeId), modeId)
    writeSlot(slot, next)
    return next
  }

  fun readSharedQuestion(): String =
    widgetPrefs.getString(SHARED_QUESTION_KEY, null).orEmpty()

  fun readQuestionRevision(): Long =
    widgetPrefs.getLong(SHARED_QUESTION_REVISION_KEY, 0L)

  fun readQuestionSnapshot(): QuestionSnapshot {
    val text = readSharedQuestion()
    val original = widgetPrefs.getString(SHARED_QUESTION_ORIGINAL_KEY, null)
    return QuestionSnapshot(text, original ?: text, translated = original != null)
  }

  fun writeSharedQuestion(text: String): Long {
    if (text == readSharedQuestion()) return readQuestionRevision()
    return writeQuestionSnapshot(QuestionSnapshot(text))
  }

  fun writeQuestionSnapshot(question: QuestionSnapshot): Long {
    val currentRevision = readQuestionRevision()
    if (readQuestionSnapshot() == question) return currentRevision
    val nextRevision = currentRevision + 1L
    widgetPrefs.edit {
      putString(SHARED_QUESTION_KEY, question.text)
      putString(SHARED_QUESTION_ORIGINAL_KEY, question.original.takeIf { question.translated })
      putLong(SHARED_QUESTION_REVISION_KEY, nextRevision)
    }
    return nextRevision
  }

  fun registerChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
    widgetPrefs.registerOnSharedPreferenceChangeListener(listener)
  }

  fun unregisterChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
    widgetPrefs.unregisterOnSharedPreferenceChangeListener(listener)
  }

  private fun migrateLegacyPerSurfaceSlotsIfNeeded(modeId: String) {
    val targetSlot = modeSlot(modeId)
    if (widgetPrefs.contains("${targetSlot}_rolls")) return

    val allKeys = widgetPrefs.all.keys
    val legacyRollKeys = allKeys.filter { key ->
      key.endsWith("_rolls") && (key.startsWith("widget_") || key == "qs_tile_rolls")
    }
    if (legacyRollKeys.isEmpty()) return

    val bestLegacySlot = legacyRollKeys
      .map { it.removeSuffix("_rolls") }
      .maxByOrNull { slot -> widgetPrefs.getInt("${slot}_rolls", 0) }

    if (bestLegacySlot != null && widgetPrefs.getInt("${bestLegacySlot}_rolls", 0) > 0) {
      val migrated = readSlot(bestLegacySlot, modeId).copy(modeId = modeId, revision = 1L)
      writeSlot(targetSlot, migrated)
    }
    widgetPrefs.edit {
      for (key in allKeys.filter { it.startsWith("widget_") || it.startsWith("qs_tile_") }) {
        remove(key)
      }
    }
  }

  private fun modeSlot(modeId: String): String = "mode_$modeId"

  private fun readSlot(slot: String, defaultModeId: String): QuickDecisionState =
    QuickDecisionState(
      modeId = widgetPrefs.getString("${slot}_mode", null) ?: defaultModeId,
      outcomeKey = widgetPrefs.getString("${slot}_outcome", null),
      customLabel = widgetPrefs.getString("${slot}_label", null),
      accent = DecisionAccent.fromId(widgetPrefs.getString("${slot}_accent", null)),
      previousOutcomeKey = widgetPrefs.getString("${slot}_prev_outcome", null),
      previousCustomLabel = widgetPrefs.getString("${slot}_prev_label", null),
      previousAccent = DecisionAccent.fromId(widgetPrefs.getString("${slot}_prev_accent", null)),
      rollCount = widgetPrefs.getInt("${slot}_rolls", 0),
      yesCount = widgetPrefs.getInt("${slot}_yes", 0),
      noCount = widgetPrefs.getInt("${slot}_no", 0),
      displayedSlot = widgetPrefs.getInt("${slot}_slot", 0) and 1,
      revision = widgetPrefs.getLong("${slot}_rev", 0L)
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
    putLong("${slot}_rev", state.revision)
  }

  companion object {
    internal const val WIDGET_PREFS_NAME = "decision_widget_prefs"
    private const val SHARED_QUESTION_KEY = "shared_question_text"
    private const val SHARED_QUESTION_ORIGINAL_KEY = "shared_question_original"
    private const val SHARED_QUESTION_REVISION_KEY = "shared_question_revision"
  }
}
