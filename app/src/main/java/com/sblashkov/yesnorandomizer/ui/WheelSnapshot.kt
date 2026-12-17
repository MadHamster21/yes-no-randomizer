package com.sblashkov.yesnorandomizer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.WheelPeg
import com.sblashkov.yesnorandomizer.mode.WheelSlice
import kotlin.math.cos
import kotlin.math.sin

internal data class WheelSnapshot(
  val slices: List<WheelSlice>,
  val rotationDegrees: Float,
  val colorScheme: ColorScheme,
  val presetTitle: String? = null,
  val isRtl: Boolean = false
) {
  /** Renders a transparent square bitmap of the Editorial Ceramic wheel for shareable result cards. */
  fun render(context: Context): Bitmap? {
    if (slices.isEmpty()) return null
    val typeface = runCatching {
      ResourcesCompat.getFont(context, R.font.nunito_extra_bold)
    }.getOrNull()
    val winnerIndex = WheelMechanics.sliceIndexAtRotation(slices, rotationDegrees)
    val hasWinner = winnerIndex in slices.indices && slices.size > 1
    val bitmap = createBitmap(SIZE, SIZE)
    val canvas = Canvas(bitmap)
    WheelCanvasRenderer.drawWheel(
      canvas = canvas,
      sizePx = SIZE.toFloat(),
      slices = slices,
      pegs = WheelMechanics.wheelPegs(slices),
      unitNotches = WheelMechanics.unitNotchAngles(slices),
      rotationDeg = rotationDegrees,
      pointerDeflectionDeg = 0f,
      colorScheme = colorScheme,
      typeface = typeface,
      isCompactPreview = false,
      isRtl = isRtl,
      highlightSliceIndex = winnerIndex,
      spotlightProgress = if (hasWinner) 0.42f else 0f,
      gleamProgress = if (hasWinner) 0.18f else 0f
    )
    return bitmap
  }

  private companion object {
    const val SIZE = 768
  }
}

internal object WheelCanvasRenderer {
  private const val OUTER_RADIUS_FRACTION = 0.452f
  private const val SLICE_RADIUS_FRACTION = 0.885f
  private const val HUB_RADIUS_FRACTION = 0.168f
  private const val COMPACT_HUB_RADIUS_FRACTION = 0.165f
  private const val LABEL_OUTER_RADIUS_FRACTION = 0.875f
  private const val MIN_LABEL_SWEEP_DEG = 7.2f

  private data class FittedSliceLabel(
    val text: String,
    val fontSize: Float,
    val hidden: Boolean,
    val truncated: Boolean
  )

  /**
   * Returns true iff the winning wedge's radial label would be ellipsized or omitted
   * at the wheel's rendered pixel diameter (driving the zero-shift floating callout).
   */
  fun winnerLabelNeedsCallout(
    sizePx: Float,
    slices: List<WheelSlice>,
    winnerIndex: Int,
    typeface: Typeface?
  ): Boolean {
    if (sizePx <= 4f || winnerIndex !in slices.indices) return false
    val outerR = sizePx * OUTER_RADIUS_FRACTION
    val sliceR = outerR * SLICE_RADIUS_FRACTION
    val hubR = outerR * HUB_RADIUS_FRACTION
    val textPaint = createLabelPaint(typeface)
    (val hidden, val truncated) = fitSliceLabel(
      slice = slices[winnerIndex],
      totalSlices = slices.size,
      sliceR = sliceR,
      hubR = hubR,
      sizePx = sizePx,
      isCompactPreview = false,
      textPaint = textPaint
    )
    return hidden || truncated
  }

  fun drawWheel(
    canvas: Canvas,
    sizePx: Float,
    slices: List<WheelSlice>,
    pegs: List<WheelPeg>,
    unitNotches: List<Float> = emptyList(),
    rotationDeg: Float,
    pointerDeflectionDeg: Float,
    colorScheme: ColorScheme,
    typeface: Typeface?,
    isCompactPreview: Boolean,
    isRtl: Boolean = false,
    highlightSliceIndex: Int = -1,
    spotlightProgress: Float = 0f,
    gleamProgress: Float = 0f,
    sliceLabelAlphas: Map<String, Float> = emptyMap(),
    spokeAlpha: Float = 1f,
    finaleHeroSlice: WheelSlice? = null,
    finaleHeroProgress: Float = 0f
  ) {
    if (sizePx <= 4f) return
    val isDark = colorScheme.background.luminance() < 0.5f
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val outerR = sizePx * OUTER_RADIUS_FRACTION
    val sliceR = outerR * SLICE_RADIUS_FRACTION
    val hubR = outerR * if (isCompactPreview) COMPACT_HUB_RADIUS_FRACTION else HUB_RADIUS_FRACTION
    val pegTrackR = outerR * 0.943f
    // Canonical 0° lands at 9 o'clock (180°) in LTR and mirrors cleanly to 3 o'clock (0°) in RTL.
    val baseOffsetDeg = if (isRtl) 0f else 180f

    val hasValidSlice = highlightSliceIndex in slices.indices
    val hasValidHighlight = hasValidSlice && slices.size > 1
    val effectiveSpotlight = if (hasValidHighlight) spotlightProgress.coerceIn(0f, 1f) else 0f
    val effectiveFinalRim =
      if (hasValidSlice && slices.size == 1) spotlightProgress.coerceIn(0f, 1f) else 0f
    val effectiveGleam = if (hasValidSlice) gleamProgress.coerceIn(0f, 1f) else 0f

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 1. Soft studio drop shadow beneath the ceramic bezel.
    val shadowY = cy + outerR * 0.024f
    val shadowOuter = outerR * 1.072f
    paint.style = Paint.Style.FILL
    paint.color = Color.WHITE
    paint.shader = RadialGradient(
      cx,
      shadowY,
      shadowOuter,
      intArrayOf(
        Color.argb(if (isDark) 115 else 40, 18, 16, 14),
        Color.argb(if (isDark) 60 else 18, 18, 16, 14),
        Color.TRANSPARENT
      ),
      floatArrayOf(0.76f, 0.91f, 1.0f),
      Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, shadowY, shadowOuter, paint)
    paint.shader = null

    // 2. Sculpted glazed stoneware outer bezel ring.
    val bezelStart = if (isDark) Color.rgb(68, 79, 104) else Color.rgb(255, 253, 249)
    val bezelEnd = if (isDark) Color.rgb(33, 39, 53) else Color.rgb(232, 224, 211)
    paint.color = Color.WHITE
    paint.shader = LinearGradient(
      cx - outerR,
      cy - outerR,
      cx + outerR,
      cy + outerR,
      bezelStart,
      bezelEnd,
      Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy, outerR, paint)
    paint.shader = null

    // Crisp outer ceramic rim hairline + subtle dark-mode catchlight.
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = (sizePx * 0.0045f).coerceIn(1.2f, 3.2f)
    paint.color = if (isDark) Color.argb(145, 136, 152, 186) else Color.argb(112, 178, 166, 149)
    canvas.drawCircle(cx, cy, outerR - paint.strokeWidth / 2f, paint)

    // Recessed inner dish groove framing the matte enamel disc.
    paint.strokeWidth = (sizePx * 0.0068f).coerceIn(1.5f, 4.4f)
    paint.color = if (isDark) Color.argb(175, 14, 18, 28) else Color.argb(72, 146, 134, 118)
    canvas.drawCircle(cx, cy, sliceR + paint.strokeWidth * 0.35f, paint)
    paint.style = Paint.Style.FILL

    // 3. Matte enamel wedges with smooth studio spotlight desaturation + matte veil on non-winners.
    val arcRect = RectF(cx - sliceR, cy - sliceR, cx + sliceR, cy + sliceR)
    val hsl = FloatArray(3)
    if (slices.isEmpty()) {
      paint.color = colorScheme.surfaceContainerHighest.toArgb()
      canvas.drawCircle(cx, cy, sliceR, paint)
    } else if (slices.size == 1) {
      val [bg, _] = slices[0].option.paletteSlot.faceColors(colorScheme)
      paint.color = bg.toArgb()
      canvas.drawCircle(cx, cy, sliceR, paint)
    } else {
      val veilColor = if (isDark) Color.rgb(14, 20, 34) else Color.rgb(251, 248, 242)
      val veilRatio = (if (isDark) 0.46f else 0.34f) * effectiveSpotlight
      for ([index, slice] in slices.withIndex()) {
        val [bg, _] = slice.option.paletteSlot.faceColors(colorScheme)
        val baseArgb = bg.toArgb()
        paint.color = if (effectiveSpotlight > 0.005f && index != highlightSliceIndex) {
          ColorUtils.colorToHSL(baseArgb, hsl)
          hsl[1] = (hsl[1] * (1f - 0.55f * effectiveSpotlight)).coerceIn(0f, 1f)
          val desaturated = ColorUtils.HSLToColor(hsl)
          ColorUtils.blendARGB(desaturated, veilColor, veilRatio)
        } else {
          baseArgb
        }
        val startCanvasDeg = rotationDeg + slice.startAngleDeg + baseOffsetDeg
        canvas.drawArc(arcRect, startCanvasDeg, slice.sweepAngleDeg + 0.35f, true, paint)
      }
    }

    // Gentle matte studio shading across the disc (preserves WCAG text contrast).
    paint.color = Color.WHITE
    paint.shader = RadialGradient(
      cx,
      cy,
      sliceR,
      intArrayOf(
        Color.argb(if (isDark) 10 else 15, 255, 255, 255),
        Color.TRANSPARENT,
        Color.argb(20, 0, 0, 0)
      ),
      floatArrayOf(0f, 0.70f, 1.0f),
      Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy, sliceR, paint)
    paint.shader = null

    // Soft ceramic glaze gleam wash over the winning wedge (or full 360° final winner disc).
    if (effectiveGleam > 0.005f) {
      paint.style = Paint.Style.FILL
      paint.color = if (isDark) {
        Color.argb((74 * effectiveGleam).toInt(), 255, 246, 224)
      } else {
        Color.argb((64 * effectiveGleam).toInt(), 255, 252, 244)
      }
      if (slices.size == 1) {
        canvas.drawCircle(cx, cy, sliceR, paint)
      } else {
        (val startAngleDeg, val sweepAngleDeg) = slices[highlightSliceIndex]
        val startCanvasDeg = rotationDeg + startAngleDeg + baseOffsetDeg
        canvas.drawArc(arcRect, startCanvasDeg, sweepAngleDeg, true, paint)
      }
    }

    // Celebratory luminous inner rim around the full 360° final winner disc during settle.
    if (effectiveFinalRim > 0.005f) {
      val rimStroke = (sizePx * 0.0085f).coerceIn(2.2f, 6.0f)
      val inset = rimStroke * 0.55f
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = rimStroke
      paint.color = if (isDark) {
        Color.argb((225 * effectiveFinalRim).toInt(), 246, 230, 188)
      } else {
        Color.argb((215 * effectiveFinalRim).toInt(), 255, 249, 238)
      }
      canvas.drawCircle(cx, cy, sliceR - inset, paint)
      paint.style = Paint.Style.FILL
    }

    // Crisp cloisonné ceramic spoke dividers starting cleanly outside the center hub.
    val clampedSpokeAlpha = spokeAlpha.coerceIn(0f, 1f)
    if (slices.size > 1 && clampedSpokeAlpha > 0.005f) {
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = when {
        slices.size > 36 -> (sizePx * 0.0022f).coerceIn(0.8f, 1.6f)
        slices.size > 20 -> (sizePx * 0.0035f).coerceIn(1.0f, 2.4f)
        else -> (sizePx * 0.0052f).coerceIn(1.3f, 3.4f)
      }
      paint.color = if (isDark) {
        Color.argb((225 * clampedSpokeAlpha).toInt(), 36, 42, 56)
      } else {
        Color.argb((235 * clampedSpokeAlpha).toInt(), 248, 244, 237)
      }
      val spokeStartR = hubR * 0.92f
      for (slice in slices) {
        val rad = Math.toRadians((rotationDeg + slice.startAngleDeg + baseOffsetDeg).toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        canvas.drawLine(
          cx + spokeStartR * cosR,
          cy + spokeStartR * sinR,
          cx + sliceR * cosR,
          cy + sliceR * sinR,
          paint
        )
      }

      // Sculpted outer-rim unit notches for weighted slices (prominent rim ticks, strictly outside label clearance).
      if (unitNotches.isNotEmpty()) {
        paint.strokeWidth = if (unitNotches.size > 18) {
          (sizePx * 0.0050f).coerceIn(1.6f, 3.6f)
        } else {
          (sizePx * 0.0068f).coerceIn(2.2f, 5.0f)
        }
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = if (isDark) {
          Color.argb((205 * clampedSpokeAlpha).toInt(), 36, 42, 56)
        } else {
          Color.argb((215 * clampedSpokeAlpha).toInt(), 248, 244, 237)
        }
        val notchStartR = sliceR * 0.892f
        for (notchDeg in unitNotches) {
          val rad = Math.toRadians((rotationDeg + notchDeg + baseOffsetDeg).toDouble())
          val cosR = cos(rad).toFloat()
          val sinR = sin(rad).toFloat()
          canvas.drawLine(
            cx + notchStartR * cosR,
            cy + notchStartR * sinR,
            cx + sliceR * cosR,
            cy + sliceR * sinR,
            paint
          )
        }
        paint.strokeCap = Paint.Cap.BUTT
      }

      // Luminous inner-arc rim & spoke framing on the winning wedge during spotlight.
      if (effectiveSpotlight > 0.005f) {
        (val startAngleDeg, val sweepAngleDeg) = slices[highlightSliceIndex]
        val startCanvasDeg = rotationDeg + startAngleDeg + baseOffsetDeg
        val endCanvasDeg = startCanvasDeg + sweepAngleDeg
        val rimStroke = (sizePx * 0.0085f).coerceIn(2.2f, 6.0f)
        val inset = rimStroke * 0.55f
        val rimRect = RectF(
          cx - sliceR + inset,
          cy - sliceR + inset,
          cx + sliceR - inset,
          cy + sliceR - inset
        )
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = rimStroke
        paint.color = if (isDark) {
          Color.argb((225 * effectiveSpotlight).toInt(), 246, 230, 188)
        } else {
          Color.argb((215 * effectiveSpotlight).toInt(), 255, 249, 238)
        }
        canvas.drawArc(
          rimRect,
          startCanvasDeg + 0.4f,
          (sweepAngleDeg - 0.8f).coerceAtLeast(0.5f),
          false,
          paint
        )

        // Subtle luminous side-edge framing along the winning wedge's two spokes.
        paint.strokeWidth = (sizePx * 0.0048f).coerceIn(1.4f, 3.4f)
        paint.color = if (isDark) {
          Color.argb((175 * effectiveSpotlight).toInt(), 246, 230, 188)
        } else {
          Color.argb((185 * effectiveSpotlight).toInt(), 255, 250, 240)
        }
        for (edgeDeg in listOf(startCanvasDeg, endCanvasDeg)) {
          val rad = Math.toRadians(edgeDeg.toDouble())
          val cosR = cos(rad).toFloat()
          val sinR = sin(rad).toFloat()
          canvas.drawLine(
            cx + spokeStartR * cosR,
            cy + spokeStartR * sinR,
            cx + (sliceR - inset) * cosR,
            cy + (sliceR - inset) * sinR,
            paint
          )
        }
        paint.strokeCap = Paint.Cap.BUTT
      }
      paint.style = Paint.Style.FILL
    }

    // 4. Smart horizontal-at-pointer radial typography inside wedges (plus crowned hero bloom on 2->1 finale).
    drawSliceLabels(
      canvas = canvas,
      cx = cx,
      cy = cy,
      sliceR = sliceR,
      hubR = hubR,
      sizePx = sizePx,
      slices = slices,
      rotationDeg = rotationDeg,
      baseOffsetDeg = baseOffsetDeg,
      colorScheme = colorScheme,
      typeface = typeface,
      isCompactPreview = isCompactPreview,
      highlightSliceIndex = highlightSliceIndex,
      spotlightProgress = effectiveSpotlight,
      sliceLabelAlphas = sliceLabelAlphas,
      finaleHeroSlice = finaleHeroSlice,
      finaleHeroProgress = finaleHeroProgress
    )

    // 5. Perimeter brushed-brass pegs along the ceramic bezel track (boundary 1.0x, unit 0.78x).
    val basePegRadius = when {
      pegs.size > 32 -> (sizePx * 0.0075f).coerceIn(1.4f, 4.5f)
      pegs.size > 18 -> (sizePx * 0.0092f).coerceIn(1.7f, 5.5f)
      else -> (sizePx * 0.0110f).coerceIn(2.0f, 6.6f)
    }
    val pegShadowColor = if (isDark) Color.argb(145, 8, 10, 16) else Color.argb(72, 90, 76, 56)
    val pegFillColor = if (isDark) Color.rgb(214, 188, 132) else Color.rgb(194, 157, 92)
    val pegGleamColor = Color.argb(220, 255, 250, 236)
    for ((val angleDeg, val isBoundary) in pegs) {
      val pegRadius = if (isBoundary) basePegRadius else basePegRadius * 0.78f
      val rad = Math.toRadians((rotationDeg + angleDeg + baseOffsetDeg).toDouble())
      val px = cx + pegTrackR * cos(rad).toFloat()
      val py = cy + pegTrackR * sin(rad).toFloat()
      paint.color = pegShadowColor
      canvas.drawCircle(px, py + pegRadius * 0.32f, pegRadius * 1.05f, paint)
      paint.color = pegFillColor
      canvas.drawCircle(px, py, pegRadius, paint)
      paint.color = pegGleamColor
      canvas.drawCircle(px - pegRadius * 0.28f, py - pegRadius * 0.28f, pegRadius * 0.34f, paint)
    }

    // 6. Solid glazed ceramic center hub with brushed brass studio boss.
    paint.color = Color.WHITE
    paint.shader = RadialGradient(
      cx,
      cy + hubR * 0.14f,
      hubR * 1.24f,
      intArrayOf(
        Color.argb(if (isDark) 150 else 64, 14, 12, 10),
        Color.TRANSPARENT
      ),
      floatArrayOf(0.72f, 1.0f),
      Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy + hubR * 0.14f, hubR * 1.24f, paint)
    paint.shader = null

    val hubTop = if (isDark) Color.rgb(74, 85, 110) else Color.rgb(255, 254, 251)
    val hubBottom = if (isDark) Color.rgb(38, 45, 60) else Color.rgb(232, 224, 211)
    paint.color = Color.WHITE
    paint.shader = LinearGradient(
      cx - hubR,
      cy - hubR,
      cx + hubR,
      cy + hubR,
      hubTop,
      hubBottom,
      Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy, hubR, paint)
    paint.shader = null

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = (sizePx * 0.004f).coerceIn(1.0f, 2.8f)
    paint.color = if (isDark) Color.argb(155, 142, 158, 190) else Color.argb(120, 178, 166, 149)
    canvas.drawCircle(cx, cy, hubR - paint.strokeWidth * 0.5f, paint)

    // Tactile concentric stoneware ring.
    paint.strokeWidth = (sizePx * 0.003f).coerceIn(0.9f, 2.2f)
    paint.color = if (isDark) Color.argb(105, 214, 188, 132) else Color.argb(95, 186, 152, 92)
    canvas.drawCircle(cx, cy, hubR * 0.68f, paint)

    // Brushed warm brass center cap harmonizing with the perimeter pegs & pointer rivet.
    paint.style = Paint.Style.FILL
    val bossR = hubR * 0.31f
    paint.color = Color.WHITE
    paint.shader = LinearGradient(
      cx - bossR,
      cy - bossR,
      cx + bossR,
      cy + bossR,
      if (isDark) Color.rgb(232, 206, 148) else Color.rgb(214, 178, 108),
      if (isDark) Color.rgb(168, 140, 84) else Color.rgb(160, 124, 62),
      Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy, bossR, paint)
    paint.shader = null

    paint.color = Color.argb(185, 255, 250, 236)
    canvas.drawCircle(cx - bossR * 0.28f, cy - bossR * 0.28f, bossR * 0.28f, paint)

    // 7. Precision watch-bezel studio pawl at 9 o'clock (LTR) or 3 o'clock (RTL).
    drawSidePointer(
      canvas = canvas,
      cx = cx,
      cy = cy,
      outerR = outerR,
      sizePx = sizePx,
      deflectionDeg = pointerDeflectionDeg,
      isDark = isDark,
      isRtl = isRtl
    )
  }

  private fun createLabelPaint(typeface: Typeface?): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
      this.typeface = typeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      isFakeBoldText = typeface == null
    }

  private fun fitSliceLabel(
    slice: WheelSlice,
    totalSlices: Int,
    sliceR: Float,
    hubR: Float,
    sizePx: Float,
    isCompactPreview: Boolean,
    textPaint: TextPaint
  ): FittedSliceLabel {
    val label = slice.option.label.trim()
    if (label.isEmpty()) {
      return FittedSliceLabel(text = "", fontSize = 0f, hidden = true, truncated = false)
    }

    if (totalSlices == 1) {
      val maxWidth = sliceR * 1.38f
      var fontSize = sizePx * 0.082f
      textPaint.textSize = fontSize
      while (fontSize > sizePx * 0.036f && textPaint.measureText(label) > maxWidth) {
        fontSize -= 1.5f
        textPaint.textSize = fontSize
      }
      val fitted = if (textPaint.measureText(label) > maxWidth) {
        TextUtils.ellipsize(label, textPaint, maxWidth, TextUtils.TruncateAt.END).toString()
      } else {
        label
      }
      return FittedSliceLabel(
        text = fitted,
        fontSize = fontSize,
        hidden = false,
        truncated = fitted != label
      )
    }

    if (slice.sweepAngleDeg < MIN_LABEL_SWEEP_DEG) {
      return FittedSliceLabel(text = "", fontSize = 0f, hidden = true, truncated = true)
    }

    val isDense = totalSlices >= 8
    val rInner = hubR + sliceR * if (isDense) 0.11f else 0.095f
    val rOuter = sliceR * LABEL_OUTER_RADIUS_FRACTION
    val availLen = (rOuter - rInner).coerceAtLeast(10f)
    val rChordSample = rInner + availLen * if (isDense) 0.42f else 0.30f
    val minReadable = sizePx * if (isCompactPreview) 0.044f else 0.028f
    val maxCap = sizePx * if (totalSlices <= 4) 0.062f else 0.052f

    val halfSweepRad = Math.toRadians(slice.sweepAngleDeg.coerceAtMost(76f) / 2.0)
    val chordHeight = (2.0 * rChordSample * sin(halfSweepRad)).toFloat() * 0.66f
    val targetMax = minOf(maxCap, chordHeight)
    if (targetMax < minReadable) {
      return FittedSliceLabel(text = "", fontSize = 0f, hidden = true, truncated = true)
    }

    var fontSize = targetMax
    textPaint.textSize = fontSize
    while (fontSize > minReadable && textPaint.measureText(label) > availLen) {
      fontSize -= 1f
      textPaint.textSize = fontSize
    }
    val fitted = if (textPaint.measureText(label) > availLen) {
      TextUtils.ellipsize(label, textPaint, availLen, TextUtils.TruncateAt.END).toString()
    } else {
      label
    }
    return FittedSliceLabel(
      text = fitted,
      fontSize = fontSize,
      hidden = false,
      truncated = fitted != label
    )
  }

  private fun drawSliceLabels(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    sliceR: Float,
    hubR: Float,
    sizePx: Float,
    slices: List<WheelSlice>,
    rotationDeg: Float,
    baseOffsetDeg: Float,
    colorScheme: ColorScheme,
    typeface: Typeface?,
    isCompactPreview: Boolean,
    highlightSliceIndex: Int,
    spotlightProgress: Float,
    sliceLabelAlphas: Map<String, Float>,
    finaleHeroSlice: WheelSlice? = null,
    finaleHeroProgress: Float = 0f
  ) {
    if (slices.isEmpty() && finaleHeroSlice == null) return
    if (isCompactPreview && slices.size > 14) return

    val textPaint = createLabelPaint(typeface)

    fun drawCrownedHeroLabel(slice: WheelSlice, progress: Float) {
      val clamped = progress.coerceIn(0f, 1f)
      if (clamped <= 0.01f) return
      (val text, val fontSize, val hidden) = fitSliceLabel(
        slice,
        1,
        sliceR,
        hubR,
        sizePx,
        isCompactPreview,
        textPaint
      )
      if (hidden) return
      val [_, fg] = slice.option.paletteSlot.faceColors(colorScheme)
      textPaint.color = ColorUtils.setAlphaComponent(fg.toArgb(), (255 * clamped).toInt())
      textPaint.textSize = fontSize
      textPaint.textAlign = Paint.Align.CENTER
      val textCenterY = cy - (hubR + sliceR) * 0.48f
      val riseOffset = (1f - clamped) * (sizePx * 0.020f)
      val scale = 0.92f + 0.08f * clamped
      val baseline = textCenterY - (textPaint.ascent() + textPaint.descent()) / 2f
      canvas.withSave {
        translate(0f, riseOffset)
        scale(scale, scale, cx, textCenterY)
        drawText(text, cx, baseline, textPaint)
      }
    }

    if (slices.size == 1 && finaleHeroSlice == null) {
      val slice = slices[0]
      val labelAlpha = (sliceLabelAlphas[slice.option.key] ?: 1f).coerceIn(0f, 1f)
      drawCrownedHeroLabel(slice, labelAlpha)
      return
    }

    val isDense = slices.size >= 8
    val rInner = hubR + sliceR * if (isDense) 0.11f else 0.095f
    val rOuter = sliceR * LABEL_OUTER_RADIUS_FRACTION
    val availLen = (rOuter - rInner).coerceAtLeast(10f)
    val rTextCenter = rInner + availLen * 0.52f

    for ([index, slice] in slices.withIndex()) {
      val morphAlpha = (sliceLabelAlphas[slice.option.key] ?: 1f).coerceIn(0f, 1f)
      if (morphAlpha <= 0.01f) continue
      (val text, val fontSize, val hidden) = fitSliceLabel(
        slice = slice,
        totalSlices = slices.size,
        sliceR = sliceR,
        hubR = hubR,
        sizePx = sizePx,
        isCompactPreview = isCompactPreview,
        textPaint = textPaint
      )
      if (hidden) continue

      val [_, fg] = slice.option.paletteSlot.faceColors(colorScheme)
      val baseFg = fg.toArgb()
      val spotlightScale = if (spotlightProgress > 0.005f && index != highlightSliceIndex) {
        (1f - 0.38f * spotlightProgress).coerceIn(0.56f, 1f)
      } else {
        1f
      }
      val combinedAlpha = (255f * spotlightScale * morphAlpha).toInt().coerceIn(0, 255)
      textPaint.color = ColorUtils.setAlphaComponent(baseFg, combinedAlpha)
      textPaint.textSize = fontSize

      val midCanvasDeg = ((rotationDeg + slice.midAngleDeg + baseOffsetDeg) % 360f + 360f) % 360f
      // Left-side 9 o'clock (180°) and right-side 3 o'clock (0°) both resolve dead-horizontal (drawDeg = 0°)!
      val flip = midCanvasDeg > 90f && midCanvasDeg < 270f
      val drawDeg = if (flip) midCanvasDeg + 180f else midCanvasDeg
      val baselineY = -(textPaint.ascent() + textPaint.descent()) / 2f

      val drawX: Float
      if (isDense) {
        // Anchor dense-wheel labels cleanly to the wider outer ring so text never jams the narrow hub throat.
        textPaint.textAlign = if (flip) Paint.Align.LEFT else Paint.Align.RIGHT
        drawX = if (flip) -rOuter else rOuter
      } else {
        textPaint.textAlign = Paint.Align.CENTER
        drawX = if (flip) -rTextCenter else rTextCenter
      }

      canvas.withRotation(degrees = drawDeg, pivotX = cx, pivotY = cy) {
        drawText(text, cx + drawX, cy + baselineY, textPaint)
      }
    }
    if (finaleHeroSlice != null && finaleHeroProgress > 0.01f) {
      drawCrownedHeroLabel(finaleHeroSlice, finaleHeroProgress)
    }
  }

  /**
   * Precision horological watch-bezel pawl anchored at 9 o'clock (LTR, pointing right)
   * or mirrored cleanly to 3 o'clock (RTL, pointing left). Tip crosses the brass peg track
   * and kisses the enamel disc cleanly outside radial label clearance.
   */
  private fun drawSidePointer(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    outerR: Float,
    sizePx: Float,
    deflectionDeg: Float,
    isDark: Boolean,
    isRtl: Boolean
  ) {
    // dir = +1f at 9 o'clock (pointer points right, +x); dir = -1f at 3 o'clock (points left, -x).
    val dir = if (isRtl) -1f else 1f
    val pivotX = cx - dir * outerR * 0.985f
    val tipX = cx - dir * outerR * 0.804f
    val span = (tipX - pivotX) * dir // positive inward length (~0.181 * outerR)
    val halfHeel = outerR * 0.064f
    val shoulderX = pivotX + dir * (span * 0.30f)
    val shoulderHalfH = outerR * 0.056f
    val tipShoulderX = tipX - dir * (span * 0.09f)
    val tipHalfH = outerR * 0.011f

    val path = Path().apply {
      // Rounded bezel heel around the pivot rivet, tapering cleanly into a chamfered lancet pawl.
      val heelRect = RectF(
        pivotX - halfHeel,
        cy - halfHeel,
        pivotX + halfHeel,
        cy + halfHeel
      )
      if (!isRtl) {
        // Left semicircle (90° -> 270°) closing clockwise around the 9 o'clock outer edge.
        arcTo(heelRect, 90f, 180f, true)
      } else {
        // Right semicircle (-90° -> 90°) closing clockwise around the 3 o'clock outer edge.
        arcTo(heelRect, 270f, 180f, true)
      }
      if (!isRtl) {
        lineTo(shoulderX, cy - shoulderHalfH)
        lineTo(tipShoulderX, cy - tipHalfH)
        quadTo(tipX, cy, tipShoulderX, cy + tipHalfH)
        lineTo(shoulderX, cy + shoulderHalfH)
      } else {
        lineTo(shoulderX, cy + shoulderHalfH)
        lineTo(tipShoulderX, cy + tipHalfH)
        quadTo(tipX, cy, tipShoulderX, cy - tipHalfH)
        lineTo(shoulderX, cy - shoulderHalfH)
      }
      close()
    }

    // Subtle upper chamfer highlight facet for brushed watch-bezel depth.
    val facetPath = Path().apply {
      moveTo(pivotX + dir * (halfHeel * 0.35f), cy - halfHeel * 0.56f)
      lineTo(shoulderX, cy - shoulderHalfH * 0.72f)
      lineTo(tipX - dir * (span * 0.16f), cy - tipHalfH * 0.6f)
      lineTo(pivotX + dir * (halfHeel * 0.45f), cy)
      close()
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.withRotation(degrees = deflectionDeg, pivotX = pivotX, pivotY = cy) {
      // Directional studio drop shadow.
      withSave {
        translate(dir * sizePx * 0.002f, sizePx * 0.0075f)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(if (isDark) 140 else 70, 12, 12, 16)
        drawPath(path, paint)
      }

      // High-contrast sculpted dial clasp body.
      val topColor = if (isDark) Color.rgb(252, 248, 240) else Color.rgb(46, 52, 65)
      val bottomColor = if (isDark) Color.rgb(228, 220, 206) else Color.rgb(24, 28, 36)
      paint.style = Paint.Style.FILL
      paint.color = Color.WHITE
      paint.shader = LinearGradient(
        pivotX,
        cy - halfHeel,
        pivotX,
        cy + halfHeel,
        topColor,
        bottomColor,
        Shader.TileMode.CLAMP
      )
      drawPath(path, paint)
      paint.shader = null

      // Delicate upper chamfer catchlight.
      paint.color = if (isDark) Color.argb(80, 255, 255, 255) else Color.argb(36, 255, 255, 255)
      drawPath(facetPath, paint)

      // Crisp high-contrast outline hairline.
      val pointerRim = if (isDark) {
        ColorUtils.setAlphaComponent(Color.rgb(18, 22, 32), 220)
      } else {
        ColorUtils.setAlphaComponent(Color.WHITE, 238)
      }
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = (sizePx * 0.0040f).coerceIn(1.2f, 2.8f)
      paint.strokeJoin = Paint.Join.ROUND
      paint.color = pointerRim
      drawPath(path, paint)

      // Brushed warm brass pivot rivet matching perimeter pegs & center boss.
      paint.style = Paint.Style.FILL
      paint.color = if (isDark) Color.rgb(216, 186, 124) else Color.rgb(206, 169, 98)
      drawCircle(pivotX, cy, halfHeel * 0.44f, paint)
      paint.color = Color.argb(215, 255, 250, 236)
      drawCircle(
        pivotX - halfHeel * 0.12f,
        cy - halfHeel * 0.12f,
        halfHeel * 0.15f,
        paint
      )
    }
  }
}
