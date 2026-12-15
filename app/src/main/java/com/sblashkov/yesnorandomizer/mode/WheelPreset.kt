package com.sblashkov.yesnorandomizer.mode

import android.content.Context
import com.sblashkov.yesnorandomizer.R
import kotlin.math.floor

internal const val MIN_WHEEL_OPTIONS = 2
internal const val MAX_WHEEL_OPTIONS = 50
internal const val MIN_WHEEL_WEIGHT = 1
internal const val MAX_WHEEL_WEIGHT = 10
internal const val MAX_CUSTOM_WHEELS = 3

internal const val MODE_WHEEL_FOOD = "wheel_food"
internal const val MODE_WHEEL_MOVIE = "wheel_movie"
internal const val MODE_WHEEL_BREAK = "wheel_break"

internal data class WheelSlice(
  val option: DieOption,
  val startAngleDeg: Float,
  val sweepAngleDeg: Float,
  val weightFraction: Float
) {
  val midAngleDeg: Float
    get() = startAngleDeg + sweepAngleDeg / 2f
}

internal data class WheelSliceDraft(
  val label: String,
  val weight: Int = 1,
  val enabled: Boolean = true
)

internal data class CustomWheelRecord(
  val id: String,
  val title: String,
  val options: List<DieOption>
) {
  fun toPreset(): DiePreset = DiePreset(
    id = id,
    title = title,
    options = options,
    isBuiltIn = false,
    tool = DecisionTool.WHEEL
  )
}

internal object WheelMechanics {
  private val BULLET_PREFIX = Regex("""^\s*(?:[-•*–—]+|\d+[.)])\s*""")
  private val SPLIT_DELIMITERS = Regex("""[\r\n,;]+""")

  fun isBuiltInWheelId(modeId: String): Boolean =
    modeId == MODE_WHEEL_FOOD || modeId == MODE_WHEEL_MOVIE || modeId == MODE_WHEEL_BREAK

  fun builtInWheels(localizedContext: Context): List<DiePreset> {
    fun buildWheel(id: String, titleRes: Int, optionResIds: List<Int>): DiePreset = DiePreset(
      id = id,
      title = localizedContext.getString(titleRes),
      options = optionResIds.mapIndexed { index, resId ->
        DieOption(
          key = "${id}_opt_${index + 1}",
          label = localizedContext.getString(resId),
          weight = 1,
          paletteSlot = DiePaletteSlot.fromIndex(index),
          isBuiltInLabel = false,
          enabled = true
        )
      },
      isBuiltIn = true,
      tool = DecisionTool.WHEEL
    )

    val food = buildWheel(
      id = MODE_WHEEL_FOOD,
      titleRes = R.string.wheel_preset_food_title,
      optionResIds = listOf(
        R.string.wheel_food_pizza,
        R.string.wheel_food_ramen,
        R.string.wheel_food_tacos,
        R.string.wheel_food_sushi,
        R.string.wheel_food_burger,
        R.string.wheel_food_salad
      )
    )
    val movie = buildWheel(
      id = MODE_WHEEL_MOVIE,
      titleRes = R.string.wheel_preset_movie_title,
      optionResIds = listOf(
        R.string.wheel_movie_comedy,
        R.string.wheel_movie_scifi,
        R.string.wheel_movie_thriller,
        R.string.wheel_movie_drama,
        R.string.wheel_movie_action,
        R.string.wheel_movie_animation
      )
    )
    val quickBreak = buildWheel(
      id = MODE_WHEEL_BREAK,
      titleRes = R.string.wheel_preset_break_title,
      optionResIds = listOf(
        R.string.wheel_break_walk,
        R.string.wheel_break_coffee,
        R.string.wheel_break_stretch,
        R.string.wheel_break_read,
        R.string.wheel_break_nap,
        R.string.wheel_break_music
      )
    )
    return listOf(food, movie, quickBreak)
  }

  /**
   * Filters [options] down to currently spin-eligible slices (enabled and not eliminated).
   * Always guarantees at least one option when [options] is non-empty.
   */
  fun eligibleOptions(
    options: List<DieOption>,
    eliminatedKeys: Set<String> = emptySet()
  ): List<DieOption> {
    val active = options.filter { it.enabled }
    val pool = active.ifEmpty { options }
    if (eliminatedKeys.isEmpty()) return pool
    val remaining = pool.filterNot { it.key in eliminatedKeys }
    return remaining.ifEmpty { pool }
  }

  /**
   * Computes clockwise wheel slice geometry starting at `0°` (12 o'clock / top pointer).
   * Adjacent slices never share identical palette colors when wrapping around 360° if >= 2 colors exist.
   */
  fun computeSlices(
    options: List<DieOption>,
    eliminatedKeys: Set<String> = emptySet()
  ): List<WheelSlice> {
    val eligible = eligibleOptions(options, eliminatedKeys)
    if (eligible.isEmpty()) return emptyList()
    val totalWeight = eligible.sumOf { it.clampedWeight(MAX_WHEEL_WEIGHT) }.coerceAtLeast(1)
    var cursor = 0f
    return eligible.mapIndexed { index, option ->
      val w = option.clampedWeight(MAX_WHEEL_WEIGHT)
      val fraction = w.toFloat() / totalWeight.toFloat()
      val sweep = if (index == eligible.lastIndex) (360f - cursor).coerceAtLeast(0.01f) else fraction * 360f
      val adjustedOption = if (index == eligible.lastIndex && eligible.size > 2 &&
        option.paletteSlot == eligible.first().paletteSlot
      ) {
        // Avoid two identical colors touching across the 12 o'clock seam.
        val prevSlot = eligible[index - 1].paletteSlot
        val altSlot = DiePaletteSlot.entries.firstOrNull {
          it != eligible.first().paletteSlot && it != prevSlot
        } ?: option.paletteSlot
        option.copy(paletteSlot = altSlot)
      } else {
        option
      }
      val slice = WheelSlice(
        option = adjustedOption,
        startAngleDeg = cursor,
        sweepAngleDeg = sweep,
        weightFraction = fraction
      )
      cursor += sweep
      slice
    }
  }

  /**
   * Returns the normalized wheel angle `[0, 360)` currently sitting under the fixed top pointer
   * when the wheel itself is rotated clockwise by [wheelRotationDeg].
   */
  fun pointerWheelAngle(wheelRotationDeg: Float): Float {
    val mod = wheelRotationDeg % 360f
    val normalized = if (mod < 0f) mod + 360f else mod
    val pointerAngle = (360f - normalized) % 360f
    return if (pointerAngle < 0f) pointerAngle + 360f else pointerAngle
  }

  /** Returns the index in [slices] currently directly under the 12 o'clock pointer. */
  fun sliceIndexAtRotation(slices: List<WheelSlice>, wheelRotationDeg: Float): Int {
    if (slices.isEmpty()) return -1
    val angle = pointerWheelAngle(wheelRotationDeg)
    for (i in slices.indices) {
      val s = slices[i]
      if (angle >= s.startAngleDeg && angle < s.startAngleDeg + s.sweepAngleDeg) {
        return i
      }
    }
    return slices.lastIndex
  }

  /**
   * Computes a strictly forward (clockwise) target wheel rotation that lands cleanly inside [slice]
   * after at least [extraSpins] full turns. [positionFraction] in `0.18..0.82` avoids border ambiguity.
   */
  fun targetRotationForSlice(
    currentRotationDeg: Float,
    slice: WheelSlice,
    extraSpins: Int = 5,
    positionFraction: Float = 0.5f
  ): Float {
    val clampedPos = positionFraction.coerceIn(0.18f, 0.82f)
    val landingAngleOnWheel = slice.startAngleDeg + slice.sweepAngleDeg * clampedPos
    val desiredMod = ((360f - landingAngleOnWheel) % 360f + 360f) % 360f
    val currentMod = ((currentRotationDeg % 360f) + 360f) % 360f
    var delta = desiredMod - currentMod
    if (delta <= 0f) delta += 360f
    val spins = extraSpins.coerceAtLeast(0)
    return currentRotationDeg + spins * 360f + delta
  }

  /**
   * Computes the peg positions (in degrees `[0, 360)` on the wheel rim) used for both visual pegs
   * and tick audio/haptic triggers. Adds balanced midpoint pegs when there are fewer than 6 slices
   * so 2- or 3-option wheels still deliver satisfying rhythmic clicks.
   */
  fun pegAngles(slices: List<WheelSlice>): List<Float> {
    if (slices.isEmpty()) return emptyList()
    val angles = mutableListOf<Float>()
    val subdivide = when {
      slices.size <= 2 -> 4
      slices.size <= 4 -> 2
      else -> 1
    }
    for (slice in slices) {
      for (step in 0 until subdivide) {
        angles.add((slice.startAngleDeg + slice.sweepAngleDeg * (step.toFloat() / subdivide)) % 360f)
      }
    }
    return angles.sorted()
  }

  /**
   * Counts how many rim pegs crossed the fixed 12 o'clock pointer between [previousRotationDeg]
   * and [currentRotationDeg] (supports both clockwise and counter-clockwise drags).
   */
  fun countPegCrossings(
    pegAnglesDeg: List<Float>,
    previousRotationDeg: Float,
    currentRotationDeg: Float
  ): Int {
    if (pegAnglesDeg.isEmpty() || previousRotationDeg == currentRotationDeg) return 0
    val delta = currentRotationDeg - previousRotationDeg
    if (kotlin.math.abs(delta) >= 360f) {
      val fullTurns = floor(kotlin.math.abs(delta) / 360f).toInt()
      val remainderPrev = previousRotationDeg + fullTurns * 360f * if (delta > 0f) 1f else -1f
      return fullTurns * pegAnglesDeg.size +
          countPegCrossings(pegAnglesDeg, remainderPrev, currentRotationDeg)
    }
    val startPtr = pointerWheelAngle(previousRotationDeg)
    val endPtr = pointerWheelAngle(currentRotationDeg)
    var count = 0
    for (peg in pegAnglesDeg) {
      val crossed = if (delta > 0f) {
        // Clockwise wheel rotation moves the top pointer counter-clockwise across wheel coordinates.
        if (endPtr <= startPtr) peg in endPtr..startPtr && peg != startPtr
        else (peg <= startPtr && peg != startPtr) || peg >= endPtr
      } else {
        // Counter-clockwise wheel rotation moves the top pointer clockwise across wheel coordinates.
        if (endPtr >= startPtr) peg in startPtr..endPtr && peg != startPtr
        else (peg >= startPtr && peg != startPtr) || peg <= endPtr
      }
      if (crossed) count++
    }
    return count
  }

  /**
   * Parses pasted bulk text (newline, comma, or semicolon separated) into cleaned option labels,
   * stripping common bullet/numbered prefixes and capping at [maxCount].
   */
  fun parseBulkOptions(rawText: String, maxCount: Int = MAX_WHEEL_OPTIONS): List<String> {
    if (rawText.isBlank() || maxCount <= 0) return emptyList()
    return SPLIT_DELIMITERS.split(rawText)
      .map { it.replace(BULLET_PREFIX, "").trim() }
      .filter { it.isNotEmpty() }
      .take(maxCount)
  }

  fun serializeCustomWheels(records: List<CustomWheelRecord>): String =
    records.joinToString("\n") { record ->
      val header = "${escapeField(record.id)}|${escapeField(record.title)}"
      val encodedOptions = record.options.joinToString(";") { opt ->
        val enabledFlag = if (opt.enabled) 1 else 0
        "${escapeField(opt.key)}|${escapeField(opt.label)}|${opt.clampedWeight(MAX_WHEEL_WEIGHT)}|${opt.paletteSlot.ordinal}|$enabledFlag"
      }
      "$header;$encodedOptions"
    }

  fun deserializeCustomWheels(encoded: String?): List<CustomWheelRecord> {
    if (encoded.isNullOrBlank()) return emptyList()
    return encoded.lineSequence()
      .filter { it.isNotBlank() }
      .mapNotNull { line ->
        val segments = line.split(';')
        if (segments.size < 1 + MIN_WHEEL_OPTIONS) return@mapNotNull null
        val headerParts = segments.first().split('|')
        if (headerParts.size < 2) return@mapNotNull null
        val id = unescapeField(headerParts[0]).trim()
        val rawTitle = unescapeField(headerParts[1]).trim()
        if (id.isEmpty()) return@mapNotNull null

        val parsedOptions = segments.drop(1)
          .take(MAX_WHEEL_OPTIONS)
          .mapIndexedNotNull { idx, seg ->
            val parts = seg.split('|')
            if (parts.size < 2) return@mapIndexedNotNull null
            val key = unescapeField(parts[0]).trim().ifEmpty { "wopt_${idx + 1}" }
            val label = unescapeField(parts[1]).trim()
            if (label.isEmpty()) return@mapIndexedNotNull null
            val weight = parts.getOrNull(2)?.toIntOrNull()
              ?.coerceIn(MIN_WHEEL_WEIGHT, MAX_WHEEL_WEIGHT) ?: 1
            val slotIndex = parts.getOrNull(3)?.toIntOrNull() ?: idx
            val enabled = parts.getOrNull(4)?.toIntOrNull()?.let { it != 0 } ?: true
            DieOption(
              key = key,
              label = label,
              weight = weight,
              paletteSlot = DiePaletteSlot.fromIndex(slotIndex),
              isBuiltInLabel = false,
              enabled = enabled
            )
          }

        if (parsedOptions.size < MIN_WHEEL_OPTIONS) return@mapNotNull null
        val title = rawTitle.ifEmpty {
          DieMechanics.autoTitleForOptions(parsedOptions.map { it.label })
        }
        CustomWheelRecord(id = id, title = title, options = parsedOptions)
      }
      .toList()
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
