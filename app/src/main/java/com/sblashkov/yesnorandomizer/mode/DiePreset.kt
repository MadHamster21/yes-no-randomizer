package com.sblashkov.yesnorandomizer.mode

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
internal const val CUBE_FACE_COUNT = 6
internal const val MIN_OPTION_WEIGHT = 1
internal const val MAX_OPTION_WEIGHT = 5
internal const val MAX_CUSTOM_DICE = 3

internal const val MODE_YES_NO_MAYBE = "yes_no_maybe"
internal const val MODE_CLASSIC_D6 = "classic_d6"
internal const val OUTCOME_MAYBE = "maybe"
internal const val OUTCOME_D6_PREFIX = "d6_"

internal enum class DecisionTool(val id: String) {
  DICE("dice"),
  WHEEL("wheel");

  companion object {
    fun fromId(id: String?): DecisionTool = entries.firstOrNull { it.id == id } ?: DICE
  }
}

internal enum class DiePaletteSlot(val accent: DecisionAccent) {
  SLOT_0(DecisionAccent.PRIMARY),
  SLOT_1(DecisionAccent.TERTIARY),
  SLOT_2(DecisionAccent.SECONDARY),
  SLOT_3(DecisionAccent.VIOLET),
  SLOT_4(DecisionAccent.EMERALD),
  SLOT_5(DecisionAccent.AMBER),
  SLOT_6(DecisionAccent.ROSEWOOD),
  SLOT_7(DecisionAccent.SLATE),
  SLOT_8(DecisionAccent.OLIVE),
  SLOT_9(DecisionAccent.PLUM),
  SLOT_10(DecisionAccent.CERULEAN),
  SLOT_11(DecisionAccent.WALNUT);

  fun faceColors(scheme: ColorScheme): Pair<Color, Color> {
    val isDark = scheme.background.luminance() < 0.5f
    return when (this) {
      SLOT_0 -> scheme.primary to scheme.onPrimary
      SLOT_1 -> scheme.tertiary to scheme.onTertiary
      SLOT_2 -> scheme.secondary to scheme.onSecondary
      SLOT_3 -> if (isDark) Color(0xFFD7BDF6) to Color(0xFF352151)
      else Color(0xFF634A88) to Color.White

      SLOT_4 -> if (isDark) Color(0xFFA4D3AA) to Color(0xFF183C28)
      else Color(0xFF24664C) to Color.White

      SLOT_5 -> if (isDark) Color(0xFFF5CE82) to Color(0xFF482D12)
      else Color(0xFF805016) to Color.White

      SLOT_6 -> if (isDark) Color(0xFFF2B5C7) to Color(0xFF4C162A)
      else Color(0xFF943B5C) to Color.White

      SLOT_7 -> if (isDark) Color(0xFFB8CEE8) to Color(0xFF172B44)
      else Color(0xFF3E597A) to Color.White

      SLOT_8 -> if (isDark) Color(0xFFC6DB98) to Color(0xFF24350C)
      else Color(0xFF4D6326) to Color.White

      SLOT_9 -> if (isDark) Color(0xFFE6B5E2) to Color(0xFF42163F)
      else Color(0xFF7D3B79) to Color.White

      SLOT_10 -> if (isDark) Color(0xFF94CEF0) to Color(0xFF0B324A)
      else Color(0xFF14628A) to Color.White

      SLOT_11 -> if (isDark) Color(0xFFD8C0B2) to Color(0xFF39261C)
      else Color(0xFF6B5141) to Color.White
    }
  }

  fun swatchColor(scheme: ColorScheme): Color = faceColors(scheme).first

  companion object {
    fun fromIndex(index: Int): DiePaletteSlot = entries[index.mod(entries.size)]
    fun fromDiceIndex(index: Int): DiePaletteSlot = entries[index.mod(MAX_DIE_OPTIONS)]
    fun forAccent(accent: DecisionAccent): DiePaletteSlot? =
      entries.firstOrNull { it.accent == accent }
  }
}

internal data class DieOption(
  val key: String,
  val label: String,
  val weight: Int = 1,
  val paletteSlot: DiePaletteSlot = DiePaletteSlot.SLOT_0,
  val isBuiltInLabel: Boolean = false,
  val pipCount: Int? = null,
  val enabled: Boolean = true
) {
  val clampedWeight: Int
    get() = weight.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT)

  fun clampedWeight(maxWeight: Int): Int = weight.coerceIn(MIN_OPTION_WEIGHT, maxWeight)

  fun cubeDisplayLabel(locale: Locale): String =
    if (isBuiltInLabel) label.uppercase(locale) else label
}

internal data class DiePreset(
  val id: String,
  val title: String,
  val options: List<DieOption>,
  val isBuiltIn: Boolean,
  val tool: DecisionTool = DecisionTool.DICE
) {
  val isWheel: Boolean
    get() = tool == DecisionTool.WHEEL

  val maxOptionWeight: Int
    get() = if (isWheel) MAX_WHEEL_WEIGHT else MAX_OPTION_WEIGHT

  val activeOptions: List<DieOption>
    get() = options.filter { it.enabled }.ifEmpty { options }

  val hasCustomWeights: Boolean
    get() = options.any { it.clampedWeight(maxOptionWeight) != 1 }

  val isDefaultEqualYesNo: Boolean
    get() = !isWheel && id == MODE_YES_NO && options.size == 2 &&
        options[0].clampedWeight == options[1].clampedWeight
}

internal data class TallyEntry(val option: DieOption, val count: Int)

internal fun DiePreset.tallyEntries(state: QuickDecisionState): List<TallyEntry> =
  options.map { TallyEntry(it, state.countForOutcome(it.key)) }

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
          weight = 1,
          paletteSlot = DiePaletteSlot.fromIndex(pip - 1),
          isBuiltInLabel = true,
          pipCount = pip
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
   * Exact divisors of 6 that map cleanly onto a 6-sided physical cube without rounding:
   * sum=2 -> 3× each, sum=3 -> 2× each, sum=6 -> 1× each.
   */
  fun isValidWeightTotal(totalWeight: Int): Boolean =
    totalWeight == 2 || totalWeight == 3 || totalWeight == CUBE_FACE_COUNT

  /**
   * Highest weight a single option can hold in a valid [optionCount]-option 6-sided cube
   * while leaving at least 1 face for every other option (7 - optionCount).
   */
  fun maxWeightForOptionCount(optionCount: Int): Int =
    (CUBE_FACE_COUNT - (optionCount.coerceIn(MIN_DIE_OPTIONS, MAX_DIE_OPTIONS) - 1))
      .coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT)

  /**
   * Exact face count (out of 6) each option receives when [weights] form a valid cube divisor
   * (sum in {2, 3, 6}); returns null when weights are under-filled (4, 5) or over-filled (> 6).
   */
  fun exactFaceCounts(weights: List<Int>): List<Int>? {
    if (weights.size !in MIN_DIE_OPTIONS..MAX_DIE_OPTIONS) return null
    val clamped = weights.map { it.coerceIn(MIN_OPTION_WEIGHT, MAX_OPTION_WEIGHT) }
    val total = clamped.sum()
    if (!isValidWeightTotal(total)) return null
    val factor = CUBE_FACE_COUNT / total
    return clamped.map { it * factor }
  }

  /**
   * Builds a 6-face preview layout for the live 3D Die Editor cube.
   * - Valid sums (2, 3, 6): exact fair 6-face allocation (all non-null).
   * - Under-filled sums (4, 5): places real faces fairly and leaves 1..2 open `null` ('?') slots.
   * - Over-filled sums (> 6): falls back to proportional 6-face preview while Save stays guarded.
   */
  fun previewSixFaces(options: List<DieOption>): List<DieOption?> {
    require(options.size in MIN_DIE_OPTIONS..MAX_DIE_OPTIONS)
    val clampedWeights = options.map { it.clampedWeight }
    val total = clampedWeights.sum()
    if (isValidWeightTotal(total)) {
      val exact = checkNotNull(exactFaceCounts(clampedWeights)).toIntArray()
      return placeFairlyOnSixFaces(options, exact)
    }
    if (total < CUBE_FACE_COUNT) {
      // Reserve open slots as a trailing null bucket placed symmetrically (opposite poles for 2 open slots).
      val withOpen: List<DieOption?> = options + listOf<DieOption?>(null)
      val counts = IntArray(options.size + 1) { idx ->
        if (idx < options.size) clampedWeights[idx] else CUBE_FACE_COUNT - total
      }
      return placeFairlyOnSixFaces(withOpen, counts)
    }
    val proportionalCounts = proportionalFaceCounts(options)
    return placeFairlyOnSixFaces(options, proportionalCounts)
  }

  /**
   * Distributes the 6 physical OpenGL cube faces [FRONT, BACK, TOP, BOTTOM, LEFT, RIGHT] across
   * [preset]'s 2..6 options so every option receives at least 1 physical face on the 3D cube and
   * pairs / 4-face bands stay geometrically fair (opposite faces, equatorial bands).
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

    val exact = exactFaceCounts(options.map { it.clampedWeight })?.toIntArray()
    val counts = exact ?: proportionalFaceCounts(options)
    return placeFairlyOnSixFaces(options, counts).map { checkNotNull(it) }
  }

  private fun proportionalFaceCounts(options: List<DieOption>): IntArray {
    val counts = IntArray(options.size) { 1 }
    val extraFaces = CUBE_FACE_COUNT - options.size
    repeat(extraFaces) {
      val bestIndex = options.indices.maxWith(
        compareBy<Int> { options[it].clampedWeight.toDouble() / counts[it] }
          .thenBy { options[it].clampedWeight }
          .thenBy { -it }
      )
      counts[bestIndex]++
    }
    return counts
  }

  private fun <T> placeFairlyOnSixFaces(items: List<T>, counts: IntArray): List<T> {
    // Equal 2-option dice keep the classic alternating [FRONT/TOP/LEFT = opt0, BACK/BOTTOM/RIGHT = opt1] layout.
    if (items.size == 2 && counts[0] == 3 && counts[1] == 3) {
      return listOf(items[0], items[1], items[0], items[1], items[0], items[1])
    }

    // Place pairs on opposite cube faces [(FRONT, BACK), (TOP, BOTTOM), (LEFT, RIGHT)] so identical
    // labels/colors sit directly opposite and 4-face options wrap cleanly in a 4-face equatorial band.
    val assigned = arrayOfNulls<Any?>(CUBE_FACE_COUNT)
    val occupied = BooleanArray(CUBE_FACE_COUNT)
    val remaining = counts.copyOf()
    var nextOppositePair = 0
    for (optionIndex in items.indices) {
      while (remaining[optionIndex] >= 2 && nextOppositePair < 3) {
        assigned[nextOppositePair * 2] = items[optionIndex]
        assigned[nextOppositePair * 2 + 1] = items[optionIndex]
        occupied[nextOppositePair * 2] = true
        occupied[nextOppositePair * 2 + 1] = true
        remaining[optionIndex] -= 2
        nextOppositePair++
      }
    }
    var slot = 0
    for (optionIndex in items.indices) {
      while (remaining[optionIndex] > 0) {
        while (slot < CUBE_FACE_COUNT && occupied[slot]) slot++
        if (slot < CUBE_FACE_COUNT) {
          assigned[slot] = items[optionIndex]
          occupied[slot] = true
          slot++
        }
        remaining[optionIndex]--
      }
    }
    @Suppress("UNCHECKED_CAST")
    return List(CUBE_FACE_COUNT) { idx -> assigned[idx] as T }
  }

  fun chooseWeightedOption(
    options: List<DieOption>,
    maxWeight: Int = MAX_OPTION_WEIGHT,
    nextRandomInt: (Int) -> Int = Random::nextInt
  ): DieOption {
    require(options.isNotEmpty()) { "Options must not be empty" }
    val totalWeight = options.sumOf { it.clampedWeight(maxWeight) }
    var remaining = nextRandomInt(totalWeight).coerceIn(0, totalWeight - 1)
    for (option in options) {
      val w = option.clampedWeight(maxWeight)
      if (remaining < w) return option
      remaining -= w
    }
    return options.last()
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
