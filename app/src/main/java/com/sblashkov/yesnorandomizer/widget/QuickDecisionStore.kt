package com.sblashkov.yesnorandomizer.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.sblashkov.yesnorandomizer.APP_PREFS_NAME
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.localizedAppContext
import com.sblashkov.yesnorandomizer.mode.CustomDieRecord
import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.MAX_CUSTOM_DICE
import com.sblashkov.yesnorandomizer.mode.MAX_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MAX_OPTION_WEIGHT
import com.sblashkov.yesnorandomizer.mode.MIN_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MIN_OPTION_WEIGHT
import com.sblashkov.yesnorandomizer.mode.MODE_CLASSIC_D6
import com.sblashkov.yesnorandomizer.mode.MODE_YES_NO_MAYBE
import com.sblashkov.yesnorandomizer.mode.OUTCOME_D6_PREFIX
import com.sblashkov.yesnorandomizer.mode.OUTCOME_MAYBE
import com.sblashkov.yesnorandomizer.translation.QuestionSnapshot
import java.util.Locale
import kotlin.random.Random

internal const val MODE_YES_NO = "yes_no"
internal const val OUTCOME_YES = "yes"
internal const val OUTCOME_NO = "no"
internal const val ACTIVE_MODE_PREF_KEY = "active_mode_pref"

internal enum class DecisionAccent(val id: String) {
  NEUTRAL("neutral"),
  PRIMARY("primary"),
  TERTIARY("tertiary"),
  SECONDARY("secondary"),
  VIOLET("violet"),
  EMERALD("emerald"),
  AMBER("amber");

  companion object {
    fun fromId(id: String?): DecisionAccent = entries.firstOrNull { it.id == id } ?: NEUTRAL
  }
}

/**
 * Shared decision state scoped by [modeId] across the Main App, Floating PiP, Home Screen Widgets,
 * and Quick Settings Tile.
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
  val optionCounts: Map<String, Int> = emptyMap(),
  val displayedSlot: Int = 0,
  val revision: Long = 0L
) {
  val hasAnswer: Boolean
    get() = outcomeKey != null || !customLabel.isNullOrBlank()

  fun countForOutcome(key: String): Int =
    optionCounts[key] ?: when (key) {
      OUTCOME_YES -> yesCount
      OUTCOME_NO -> noCount
      else -> 0
    }
}

internal object QuickDecisionEngine {
  fun rollNext(
    current: QuickDecisionState,
    activeModeId: String = MODE_YES_NO,
    chooseBoolean: () -> Boolean = Random::nextBoolean
  ): QuickDecisionState {
    val nextKey = if (chooseBoolean()) OUTCOME_YES else OUTCOME_NO
    return recordOutcome(current, nextKey, activeModeId)
  }

  fun rollNextPreset(
    current: QuickDecisionState,
    preset: DiePreset,
    nextRandomInt: (Int) -> Int = Random::nextInt
  ): QuickDecisionState {
    val chosen = DieMechanics.chooseWeightedOption(preset.options, nextRandomInt)
    return recordOptionOutcome(current, chosen, preset.id)
  }

  fun recordOptionOutcome(
    current: QuickDecisionState,
    option: DieOption,
    activeModeId: String
  ): QuickDecisionState = recordOutcome(
    current = current,
    outcomeKey = option.key,
    activeModeId = activeModeId,
    customLabel = option.label.takeUnless { option.isBuiltInLabel },
    accent = option.paletteSlot.accent
  )

  fun recordOutcome(
    current: QuickDecisionState,
    outcomeKey: String,
    activeModeId: String = MODE_YES_NO,
    customLabel: String? = null,
    accent: DecisionAccent? = null
  ): QuickDecisionState {
    val resolvedAccent = accent ?: defaultAccentForKey(outcomeKey)
    val sameMode = current.modeId == activeModeId
    val seededCounts = LinkedHashMap<String, Int>()
    if (sameMode) {
      seededCounts.putAll(current.optionCounts)
      if (current.yesCount > 0 && OUTCOME_YES !in seededCounts) {
        seededCounts[OUTCOME_YES] = current.yesCount
      }
      if (current.noCount > 0 && OUTCOME_NO !in seededCounts) {
        seededCounts[OUTCOME_NO] = current.noCount
      }
    }
    seededCounts[outcomeKey] = (seededCounts[outcomeKey] ?: 0) + 1
    val nextYes = seededCounts[OUTCOME_YES] ?: 0
    val nextNo = seededCounts[OUTCOME_NO] ?: 0
    val baseRolls = if (sameMode) current.rollCount else 0
    return QuickDecisionState(
      modeId = activeModeId,
      outcomeKey = outcomeKey,
      customLabel = customLabel,
      accent = resolvedAccent,
      previousOutcomeKey = current.outcomeKey,
      previousCustomLabel = current.customLabel,
      previousAccent = current.accent,
      rollCount = baseRolls + 1,
      yesCount = nextYes,
      noCount = nextNo,
      optionCounts = seededCounts,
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
      optionCounts = emptyMap(),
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
    val locale = localizedContext.resources.configuration.locales[0] ?: Locale.ROOT
    return when {
      outcomeKey == OUTCOME_YES -> localizedContext.getString(R.string.yes_value).uppercase(locale)
      outcomeKey == OUTCOME_NO -> localizedContext.getString(R.string.no_value).uppercase(locale)
      outcomeKey == OUTCOME_MAYBE ->
        localizedContext.getString(R.string.maybe_value).uppercase(locale)

      outcomeKey != null && outcomeKey.startsWith(OUTCOME_D6_PREFIX) ->
        outcomeKey.removePrefix(OUTCOME_D6_PREFIX).ifEmpty { "?" }

      else -> "?"
    }
  }

  private fun defaultAccentForKey(outcomeKey: String): DecisionAccent = when {
    outcomeKey == OUTCOME_YES -> DecisionAccent.PRIMARY
    outcomeKey == OUTCOME_NO -> DecisionAccent.TERTIARY
    outcomeKey == OUTCOME_MAYBE -> DecisionAccent.SECONDARY
    outcomeKey.startsWith(OUTCOME_D6_PREFIX) -> {
      val pip = outcomeKey.removePrefix(OUTCOME_D6_PREFIX).toIntOrNull() ?: 1
      DiePaletteSlot.fromIndex((pip - 1).coerceAtLeast(0)).accent
    }

    else -> DecisionAccent.PRIMARY
  }
}

internal class QuickDecisionStore(context: Context) {
  private val appContext = context.applicationContext
  private val widgetPrefs: SharedPreferences =
    appContext.getSharedPreferences(WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
  private val appPrefs: SharedPreferences =
    appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)

  fun activeModeId(): String {
    val raw = widgetPrefs.getString(ACTIVE_MODE_PREF_KEY, null)
      ?: appPrefs.getString(ACTIVE_MODE_PREF_KEY, null)
      ?: MODE_YES_NO
    if (raw == MODE_YES_NO || raw == MODE_YES_NO_MAYBE || raw == MODE_CLASSIC_D6) {
      return raw
    }
    return if (readCustomPresetRecords().any { it.id == raw }) raw else MODE_YES_NO
  }

  fun setActiveModeId(modeId: String) {
    widgetPrefs.edit {
      putString(ACTIVE_MODE_PREF_KEY, modeId)
    }
  }

  fun readAllPresets(
    localizedContext: Context = appContext.localizedAppContext()
  ): List<DiePreset> {
    val weightOverrides = mapOf(
      MODE_YES_NO to readBuiltInWeights(MODE_YES_NO),
      MODE_YES_NO_MAYBE to readBuiltInWeights(MODE_YES_NO_MAYBE),
      MODE_CLASSIC_D6 to readBuiltInWeights(MODE_CLASSIC_D6)
    ).filterValues { it.isNotEmpty() }
    val builtIns = DieMechanics.builtInPresets(localizedContext, weightOverrides)
    val customs = readCustomPresetRecords().map { it.toPreset() }
    return builtIns + customs
  }

  fun readActivePreset(
    localizedContext: Context = appContext.localizedAppContext()
  ): DiePreset {
    val all = readAllPresets(localizedContext)
    val currentId = activeModeId()
    return all.firstOrNull { it.id == currentId } ?: all.first()
  }

  fun saveBuiltInWeights(modeId: String, weights: List<Int>) {
    val normalized = weights.map { it.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT) }
    val isAllDefault = normalized.all { it == 1 }
    widgetPrefs.edit {
      if (isAllDefault) {
        remove("$BUILTIN_WEIGHTS_PREFIX$modeId")
      } else {
        putString("$BUILTIN_WEIGHTS_PREFIX$modeId", DieMechanics.serializeWeights(normalized))
      }
    }
  }

  fun saveCustomPreset(
    existingId: String?,
    rawTitle: String,
    rawOptions: List<Pair<String, Int>>
  ): DiePreset? {
    val cleaned = rawOptions
      .map { [label, weight] ->
        label.trim() to weight.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT)
      }
      .filter { [label, _] -> label.isNotEmpty() }
      .take(MAX_DIE_OPTIONS)
    if (cleaned.size < MIN_DIE_OPTIONS) return null

    val currentRecords = readCustomPresetRecords().toMutableList()
    val existingIndex = existingId?.let { id -> currentRecords.indexOfFirst { it.id == id } } ?: -1
    if (existingIndex < 0 && currentRecords.size >= MAX_CUSTOM_DICE) return null
    val existingRecord = currentRecords.getOrNull(existingIndex)

    val id = existingRecord?.id ?: nextCustomPresetId()
    val options = cleaned.mapIndexed { index, [label, weight] ->
      val preservedKey = existingRecord?.options?.getOrNull(index)?.key ?: "opt_${index + 1}"
      DieOption(
        key = preservedKey,
        label = label,
        weight = weight,
        paletteSlot = DiePaletteSlot.fromIndex(index),
        isBuiltInLabel = false
      )
    }
    val title = rawTitle.trim().ifEmpty {
      DieMechanics.autoTitleForOptions(options.map { it.label })
    }
    val updatedRecord = CustomDieRecord(id = id, title = title, options = options)
    if (existingIndex >= 0) {
      currentRecords[existingIndex] = updatedRecord
    } else {
      currentRecords.add(updatedRecord)
    }

    widgetPrefs.edit {
      putString(CUSTOM_PRESETS_KEY, DieMechanics.serializeCustomPresets(currentRecords))
      if (existingRecord != null) {
        // Refresh cached customLabel on active slot if the currently displayed option was renamed.
        val slot = modeSlot(id)
        val currentOutcome = widgetPrefs.getString("${slot}_outcome", null)
        if (currentOutcome != null) {
          val matching = options.firstOrNull { it.key == currentOutcome }
          if (matching != null) {
            putString("${slot}_label", matching.label)
            putString("${slot}_accent", matching.paletteSlot.accent.id)
          }
        }
      }
    }
    return updatedRecord.toPreset()
  }

  fun deleteCustomPreset(presetId: String) {
    val remaining = readCustomPresetRecords().filterNot { it.id == presetId }
    val slotPrefix = "${modeSlot(presetId)}_"
    val slotKeys = widgetPrefs.all.keys.filter { it.startsWith(slotPrefix) }
    val wasActive = widgetPrefs.getString(ACTIVE_MODE_PREF_KEY, null) == presetId
    widgetPrefs.edit {
      if (remaining.isEmpty()) {
        remove(CUSTOM_PRESETS_KEY)
      } else {
        putString(CUSTOM_PRESETS_KEY, DieMechanics.serializeCustomPresets(remaining))
      }
      for (key in slotKeys) remove(key)
      if (wasActive) putString(ACTIVE_MODE_PREF_KEY, MODE_YES_NO)
    }
  }

  fun readActiveState(modeId: String = activeModeId()): QuickDecisionState =
    synchronized(rollLock) {
      if (modeId == MODE_YES_NO) {
        migrateLegacyPerSurfaceSlotsIfNeeded(modeId)
      }
      readSlot(modeSlot(modeId), modeId)
    }

  fun rollActiveMode(): QuickDecisionState = rollActivePreset()

  fun rollActivePreset(nextRandomInt: (Int) -> Int = Random::nextInt): QuickDecisionState =
    synchronized(rollLock) {
      val preset = readActivePreset()
      val current = readActiveState(preset.id)
      val next = QuickDecisionEngine.rollNextPreset(current, preset, nextRandomInt)
      recordCompletedRoll(next, readQuestionSnapshot().original, RollMethod.RANDOM)
    }

  fun rollActiveMode(
    modeId: String = activeModeId(),
    chooseBoolean: () -> Boolean
  ): QuickDecisionState = synchronized(rollLock) {
    val next = QuickDecisionEngine.rollNext(readActiveState(modeId), modeId, chooseBoolean)
    recordCompletedRoll(next, readQuestionSnapshot().original, RollMethod.RANDOM)
  }

  fun recordAppOutcome(
    outcomeKey: String,
    modeId: String = activeModeId()
  ): QuickDecisionState = synchronized(rollLock) {
    val next = QuickDecisionEngine.recordOutcome(readActiveState(modeId), outcomeKey, modeId)
    recordCompletedRoll(next, readQuestionSnapshot().original, RollMethod.RANDOM)
  }

  fun recordAppOptionOutcome(
    option: DieOption,
    modeId: String = activeModeId(),
    question: String = readQuestionSnapshot().original,
    method: RollMethod = RollMethod.RANDOM
  ): QuickDecisionState = synchronized(rollLock) {
    val next = QuickDecisionEngine.recordOptionOutcome(readActiveState(modeId), option, modeId)
    recordCompletedRoll(next, question, method)
  }

  private fun recordCompletedRoll(
    next: QuickDecisionState,
    question: String,
    method: RollMethod
  ): QuickDecisionState {
    val title = readCustomPresetRecords().firstOrNull { it.id == next.modeId }?.title
    // Write history before publishing the tally change to the app, widgets, and tile.
    DecisionHistoryStore(appContext).append(next, title, question, method)
    writeSlot(modeSlot(next.modeId), next)
    return next
  }

  fun resetActiveMode(modeId: String = activeModeId()): QuickDecisionState =
    synchronized(rollLock) {
      val next = QuickDecisionEngine.reset(readActiveState(modeId), modeId)
      writeSlot(modeSlot(modeId), next)
      next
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

  private fun readCustomPresetRecords(): List<CustomDieRecord> =
    DieMechanics.deserializeCustomPresets(widgetPrefs.getString(CUSTOM_PRESETS_KEY, null))

  private fun readBuiltInWeights(modeId: String): List<Int> =
    DieMechanics.deserializeWeights(widgetPrefs.getString("$BUILTIN_WEIGHTS_PREFIX$modeId", null))

  private fun nextCustomPresetId(): String {
    val next = widgetPrefs.getInt(CUSTOM_ID_SEQ_KEY, 0) + 1
    widgetPrefs.edit { putInt(CUSTOM_ID_SEQ_KEY, next) }
    return "custom_$next"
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

  private fun readSlot(slot: String, defaultModeId: String): QuickDecisionState {
    val yes = widgetPrefs.getInt("${slot}_yes", 0)
    val no = widgetPrefs.getInt("${slot}_no", 0)
    val parsedCounts =
      DieMechanics.deserializeCounts(widgetPrefs.getString("${slot}_counts", null))
        .toMutableMap()
    if (yes > 0 && OUTCOME_YES !in parsedCounts) parsedCounts[OUTCOME_YES] = yes
    if (no > 0 && OUTCOME_NO !in parsedCounts) parsedCounts[OUTCOME_NO] = no
    return QuickDecisionState(
      modeId = widgetPrefs.getString("${slot}_mode", null) ?: defaultModeId,
      outcomeKey = widgetPrefs.getString("${slot}_outcome", null),
      customLabel = widgetPrefs.getString("${slot}_label", null),
      accent = DecisionAccent.fromId(widgetPrefs.getString("${slot}_accent", null)),
      previousOutcomeKey = widgetPrefs.getString("${slot}_prev_outcome", null),
      previousCustomLabel = widgetPrefs.getString("${slot}_prev_label", null),
      previousAccent = DecisionAccent.fromId(widgetPrefs.getString("${slot}_prev_accent", null)),
      rollCount = widgetPrefs.getInt("${slot}_rolls", 0),
      yesCount = yes,
      noCount = no,
      optionCounts = parsedCounts,
      displayedSlot = widgetPrefs.getInt("${slot}_slot", 0) and 1,
      revision = widgetPrefs.getLong("${slot}_rev", 0L)
    )
  }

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
    putString("${slot}_counts", DieMechanics.serializeCounts(state.optionCounts))
    putInt("${slot}_slot", state.displayedSlot and 1)
    putLong("${slot}_rev", state.revision)
  }

  companion object {
    private val rollLock = Any()
    internal const val WIDGET_PREFS_NAME = "decision_widget_prefs"
    private const val SHARED_QUESTION_KEY = "shared_question_text"
    private const val SHARED_QUESTION_ORIGINAL_KEY = "shared_question_original"
    private const val SHARED_QUESTION_REVISION_KEY = "shared_question_revision"
    private const val CUSTOM_PRESETS_KEY = "custom_die_presets_v1"
    private const val CUSTOM_ID_SEQ_KEY = "custom_die_id_seq"
    private const val BUILTIN_WEIGHTS_PREFIX = "builtin_weights_"
  }
}
