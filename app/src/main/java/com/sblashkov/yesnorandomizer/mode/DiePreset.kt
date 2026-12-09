package com.sblashkov.yesnorandomizer.mode

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.widget.DecisionAccent
import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.OUTCOME_NO
import com.sblashkov.yesnorandomizer.widget.OUTCOME_YES
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import java.util.Locale
import kotlin.random.Random

internal const val MIN_DIE_OPTIONS = 2
internal const val MAX_DIE_OPTIONS = 6
internal const val MIN_OPTION_WEIGHT = 1
internal const val MAX_OPTION_WEIGHT = 5

internal const val MODE_YES_NO_MAYBE = "yes_no_maybe"
internal const val MODE_CLASSIC_D6 = "classic_d6"
internal const val OUTCOME_MAYBE = "maybe"
internal const val OUTCOME_D6_PREFIX = "d6_"

internal enum class DiePaletteSlot(val accent: DecisionAccent) {
  SLOT_0(DecisionAccent.PRIMARY),
  SLOT_1(DecisionAccent.TERTIARY),
  SLOT_2(DecisionAccent.SECONDARY),
  SLOT_3(DecisionAccent.VIOLET),
  SLOT_4(DecisionAccent.EMERALD),
  SLOT_5(DecisionAccent.AMBER);

  fun cubeFaceColors(
    isDark: Boolean,
    primaryArgb: Int,
    onPrimaryArgb: Int,
    tertiaryArgb: Int,
    onTertiaryArgb: Int
  ): Pair<Int, Int> = when (this) {
    SLOT_0 -> primaryArgb to onPrimaryArgb
    SLOT_1 -> tertiaryArgb to onTertiaryArgb
    SLOT_2 ->
      if (isDark) 0xFF22D3EE.toInt() to 0xFF083344.toInt()
      else 0xFF0891B2.toInt() to 0xFFFFFFFF.toInt()

    SLOT_3 ->
      if (isDark) 0xFFC084FC.toInt() to 0xFF2E1065.toInt()
      else 0xFF7C3AED.toInt() to 0xFFFFFFFF.toInt()

    SLOT_4 ->
      if (isDark) 0xFF34D399.toInt() to 0xFF022C22.toInt()
      else 0xFF059669.toInt() to 0xFFFFFFFF.toInt()

    SLOT_5 ->
      if (isDark) 0xFFFBBF24.toInt() to 0xFF451A03.toInt()
      else 0xFFD97706.toInt() to 0xFFFFFFFF.toInt()
  }

  fun swatchColor(isDark: Boolean, primary: Color, tertiary: Color): Color = when (this) {
    SLOT_0 -> primary
    SLOT_1 -> tertiary
    SLOT_2 -> if (isDark) Color(0xFF22D3EE) else Color(0xFF0891B2)
    SLOT_3 -> if (isDark) Color(0xFFC084FC) else Color(0xFF7C3AED)
    SLOT_4 -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    SLOT_5 -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
  }

  companion object {
    fun fromIndex(index: Int): DiePaletteSlot = entries[index.mod(entries.size)]
  }
}

internal data class DieOption(
  val key: String,
  val label: String,
  val weight: Int = 1,
  val paletteSlot: DiePaletteSlot = DiePaletteSlot.SLOT_0,
  val isBuiltInLabel: Boolean = false
) {
  val clampedWeight: Int
    get() = weight.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT)

  fun cubeDisplayLabel(locale: Locale): String =
    if (isBuiltInLabel) label.uppercase(locale) else label
}

internal data class DiePreset(
  val id: String,
  val title: String,
  val options: List<DieOption>,
  val isBuiltIn: Boolean
) {
  val hasCustomWeights: Boolean
    get() = options.any { it.clampedWeight != 1 }

  val isDefaultEqualYesNo: Boolean
    get() = id == MODE_YES_NO && options.size == 2 &&
        options[0].clampedWeight == options[1].clampedWeight
}

internal data class CustomDieRecord(
  val id: String,
  val title: String,
  val options: List<DieOption>
) {
  fun toPreset(): DiePreset = DiePreset(
    id = id,
    title = title,
    options = options,
    isBuiltIn = false
  )
}

internal object DieMechanics {
  fun builtInPresets(
    localizedContext: Context,
    weightOverrides: Map<String, List<Int>> = emptyMap()
  ): List<DiePreset> {
    val yesLabel = localizedContext.getString(R.string.yes_value)
    val noLabel = localizedContext.getString(R.string.no_value)
    val maybeLabel = localizedContext.getString(R.string.maybe_value)

    fun weightFor(modeId: String, index: Int): Int =
      weightOverrides[modeId]?.getOrNull(index)?.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT) ?: 1

    val yesNo = DiePreset(
      id = MODE_YES_NO,
      title = localizedContext.getString(R.string.die_preset_yes_no),
      options = listOf(
        DieOption(
          key = OUTCOME_YES,
          label = yesLabel,
          weight = weightFor(MODE_YES_NO, 0),
          paletteSlot = DiePaletteSlot.SLOT_0,
          isBuiltInLabel = true
        ),
        DieOption(
          key = OUTCOME_NO,
          label = noLabel,
          weight = weightFor(MODE_YES_NO, 1),
          paletteSlot = DiePaletteSlot.SLOT_1,
          isBuiltInLabel = true
        )
      ),
      isBuiltIn = true
    )

    val yesNoMaybe = DiePreset(
      id = MODE_YES_NO_MAYBE,
      title = localizedContext.getString(R.string.die_preset_yes_no_maybe),
      options = listOf(
        DieOption(
          key = OUTCOME_YES,
          label = yesLabel,
          weight = weightFor(MODE_YES_NO_MAYBE, 0),
          paletteSlot = DiePaletteSlot.SLOT_0,
          isBuiltInLabel = true
        ),
        DieOption(
          key = OUTCOME_NO,
          label = noLabel,
          weight = weightFor(MODE_YES_NO_MAYBE, 1),
          paletteSlot = DiePaletteSlot.SLOT_1,
          isBuiltInLabel = true
        ),
        DieOption(
          key = OUTCOME_MAYBE,
          label = maybeLabel,
          weight = weightFor(MODE_YES_NO_MAYBE, 2),
          paletteSlot = DiePaletteSlot.SLOT_2,
          isBuiltInLabel = true
        )
      ),
      isBuiltIn = true
    )

    val classicD6 = DiePreset(
      id = MODE_CLASSIC_D6,
      title = localizedContext.getString(R.string.die_preset_classic_d6),
      options = (1..6).map { pip ->
        DieOption(
          key = "$OUTCOME_D6_PREFIX$pip",
          label = pip.toString(),
          weight = weightFor(MODE_CLASSIC_D6, pip - 1),
          paletteSlot = DiePaletteSlot.fromIndex(pip - 1),
          isBuiltInLabel = true
        )
      },
      isBuiltIn = true
    )

    return listOf(yesNo, yesNoMaybe, classicD6)
  }

  fun previewYesNoPreset(): DiePreset = DiePreset(
    id = MODE_YES_NO,
    title = "Yes / No",
    options = listOf(
      DieOption(OUTCOME_YES, "Yes", 1, DiePaletteSlot.SLOT_0, isBuiltInLabel = true),
      DieOption(OUTCOME_NO, "No", 1, DiePaletteSlot.SLOT_1, isBuiltInLabel = true)
    ),
    isBuiltIn = true
  )

  /**
   * Distributes the 6 physical OpenGL cube faces [FRONT, BACK, TOP, BOTTOM, LEFT, RIGHT] across
   * [preset]'s 2..6 options so every option receives at least 1 physical face on the 3D cube and
   * extra faces are allocated proportionally to option weights.
   */
  fun allocateSixFaces(preset: DiePreset): List<DieOption> {
    val options = preset.options
    require(options.size in MIN_DIE_OPTIONS..MAX_DIE_OPTIONS) {
      "Die preset must have between $MIN_DIE_OPTIONS and $MAX_DIE_OPTIONS options"
    }

    // Standard right-handed 1-6 die: opposite faces sum to 7 (FRONT=1/BACK=6, TOP=2/BOTTOM=5, LEFT=3/RIGHT=4).
    if (preset.id == MODE_CLASSIC_D6 && options.size == 6) {
      return listOf(options[0], options[5], options[1], options[4], options[2], options[3])
    }

    val counts = IntArray(options.size) { 1 }
    val extraFaces = 6 - options.size
    repeat(extraFaces) {
      val bestIndex = options.indices.maxWith(
        compareBy<Int> { options[it].clampedWeight.toDouble() / counts[it] }
          .thenBy { options[it].clampedWeight }
          .thenBy { -it }
      )
      counts[bestIndex]++
    }

    // Equal 2-option dice keep the classic alternating [FRONT/TOP/LEFT = opt0, BACK/BOTTOM/RIGHT = opt1] layout.
    if (options.size == 2 && counts[0] == 3 && counts[1] == 3) {
      return listOf(options[0], options[1], options[0], options[1], options[0], options[1])
    }

    // Place pairs on opposite cube faces [(FRONT, BACK), (TOP, BOTTOM), (LEFT, RIGHT)] so identical
    // labels/colors avoid sharing adjacent 3D edges whenever possible.
    val assigned = arrayOfNulls<DieOption>(6)
    val remaining = counts.copyOf()
    var nextOppositePair = 0
    for (optionIndex in options.indices) {
      while (remaining[optionIndex] >= 2 && nextOppositePair < 3) {
        assigned[nextOppositePair * 2] = options[optionIndex]
        assigned[nextOppositePair * 2 + 1] = options[optionIndex]
        remaining[optionIndex] -= 2
        nextOppositePair++
      }
    }
    var slot = 0
    for (optionIndex in options.indices) {
      while (remaining[optionIndex] > 0) {
        while (slot < 6 && assigned[slot] != null) slot++
        if (slot < 6) {
          assigned[slot] = options[optionIndex]
          slot++
        }
        remaining[optionIndex]--
      }
    }
    return assigned.map { checkNotNull(it) }
  }

  fun chooseWeightedOption(
    options: List<DieOption>,
    nextRandomInt: (Int) -> Int = Random::nextInt
  ): DieOption {
    require(options.isNotEmpty()) { "Options must not be empty" }
    val totalWeight = options.sumOf { it.clampedWeight }
    var remaining = nextRandomInt(totalWeight).coerceIn(0, totalWeight - 1)
    for (option in options) {
      val w = option.clampedWeight
      if (remaining < w) return option
      remaining -= w
    }
    return options.last()
  }

  fun formatTallySummary(
    preset: DiePreset,
    state: QuickDecisionState,
    includeTotalPrefix: Boolean
  ): String {
    if (state.rollCount <= 0) return ""
    val options = preset.options
    val entries = if (options.size <= 3) {
      options.map { (val key, val label) -> formatOptionTally(label, state.countForOutcome(key)) }
    } else {
      val nonZero = options
        .mapIndexed { index, option -> Triple(index, option, state.countForOutcome(option.key)) }
        .filter { [_, _, count] -> count > 0 }
        .sortedWith(compareByDescending<Triple<Int, DieOption, Int>> { it.third }.thenBy { it.first })
        .map { [_, option, count] -> formatOptionTally(option.label, count) }
      nonZero.ifEmpty {
        options.take(2).map { (val key, val label) ->
          formatOptionTally(label, state.countForOutcome(key))
        }
      }
    }
    val joined = entries.joinToString(" · ")
    return if (includeTotalPrefix) "#${state.rollCount} · $joined" else joined
  }

  private fun formatOptionTally(label: String, count: Int): String {
    val trimmed = label.trim()
    // Pure numeric face labels (such as 1..6) use "4: 2" so "2 4" never reads like "24".
    return if (trimmed.isNotEmpty() && trimmed.all(Char::isDigit)) {
      "$trimmed: $count"
    } else {
      "$count $trimmed"
    }
  }

  fun autoTitleForOptions(labels: List<String>): String =
    labels.take(3).joinToString(" / ")

  fun serializeCustomPresets(records: List<CustomDieRecord>): String =
    records.joinToString("\n") { (val id, val title, val options) ->
      val header = "${escapeField(id)}|${escapeField(title)}"
      val encodedOptions = options.joinToString(";") { opt ->
        "${escapeField(opt.key)}|${escapeField(opt.label)}|${opt.clampedWeight}|${opt.paletteSlot.ordinal}"
      }
      "$header;$encodedOptions"
    }

  fun deserializeCustomPresets(encoded: String?): List<CustomDieRecord> {
    if (encoded.isNullOrBlank()) return emptyList()
    return encoded.lineSequence()
      .filter { it.isNotBlank() }
      .mapNotNull { line ->
        val segments = line.split(';')
        if (segments.size < 1 + MIN_DIE_OPTIONS) return@mapNotNull null
        val headerParts = segments.first().split('|')
        if (headerParts.size < 2) return@mapNotNull null
        val id = unescapeField(headerParts[0]).trim()
        val rawTitle = unescapeField(headerParts[1]).trim()
        if (id.isEmpty()) return@mapNotNull null

        val parsedOptions = segments.drop(1)
          .take(MAX_DIE_OPTIONS)
          .mapIndexedNotNull { idx, seg ->
            val parts = seg.split('|')
            if (parts.size < 2) return@mapIndexedNotNull null
            val key = unescapeField(parts[0]).trim().ifEmpty { "opt_$idx" }
            val label = unescapeField(parts[1]).trim()
            if (label.isEmpty()) return@mapIndexedNotNull null
            val weight = parts.getOrNull(2)?.toIntOrNull()
              ?.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT) ?: 1
            val slotIndex = parts.getOrNull(3)?.toIntOrNull() ?: idx
            DieOption(
              key = key,
              label = label,
              weight = weight,
              paletteSlot = DiePaletteSlot.fromIndex(slotIndex),
              isBuiltInLabel = false
            )
          }

        if (parsedOptions.size < MIN_DIE_OPTIONS) return@mapNotNull null
        val title = rawTitle.ifEmpty { autoTitleForOptions(parsedOptions.map { it.label }) }
        CustomDieRecord(id = id, title = title, options = parsedOptions)
      }
      .toList()
  }

  fun serializeCounts(counts: Map<String, Int>): String =
    counts.entries
      .filter { [key, count] -> key.isNotEmpty() && count > 0 }
      .joinToString(";") { [key, count] -> "${escapeField(key)}|$count" }

  fun deserializeCounts(encoded: String?): Map<String, Int> {
    if (encoded.isNullOrBlank()) return emptyMap()
    val result = LinkedHashMap<String, Int>()
    for (entry in encoded.split(';')) {
      if (entry.isBlank()) continue
      val parts = entry.split('|')
      if (parts.size != 2) continue
      val key = unescapeField(parts[0])
      val count = parts[1].toIntOrNull() ?: continue
      if (key.isNotEmpty() && count > 0) {
        result[key] = count
      }
    }
    return result
  }

  fun serializeWeights(weights: List<Int>): String =
    weights.joinToString(",") { it.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT).toString() }

  fun deserializeWeights(encoded: String?): List<Int> {
    if (encoded.isNullOrBlank()) return emptyList()
    return encoded.split(',')
      .mapNotNull { it.trim().toIntOrNull()?.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT) }
  }

  private fun escapeField(raw: String): String = buildString(raw.length) {
    for (ch in raw) {
      when (ch) {
        '%' -> append("%25")
        '|' -> append("%7C")
        ';' -> append("%3B")
        '\n' -> append("%0A")
        '\r' -> append("%0D")
        else -> append(ch)
      }
    }
  }

  private fun unescapeField(encoded: String): String = buildString(encoded.length) {
    var i = 0
    while (i < encoded.length) {
      if (encoded[i] == '%' && i + 2 < encoded.length) {
        val code = encoded.substring(i + 1, i + 3).toIntOrNull(16)
        if (code != null) {
          append(code.toChar())
          i += 3
          continue
        }
      }
      append(encoded[i])
      i++
    }
  }
}
