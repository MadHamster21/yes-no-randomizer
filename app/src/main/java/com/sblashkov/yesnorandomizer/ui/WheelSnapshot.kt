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
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.WheelSlice
import kotlin.math.cos
import kotlin.math.sin

internal data class WheelSnapshot(
  val slices: List<WheelSlice>,
  val rotationDegrees: Float,
  val colorScheme: ColorScheme,
  val presetTitle: String? = null
) {
  /** Renders a transparent square bitmap of the Editorial Ceramic wheel for shareable result cards. */
  fun render(context: Context): Bitmap? {
    if (slices.isEmpty()) return null
    val typeface = runCatching {
      ResourcesCompat.getFont(context, R.font.nunito_extra_bold)
    }.getOrNull()
    val winnerIndex = WheelMechanics.sliceIndexAtRotation(slices, rotationDegrees)
    val bitmap = createBitmap(SIZE, SIZE)
    val canvas = Canvas(bitmap)
    WheelCanvasRenderer.drawWheel(
      canvas = canvas,
      sizePx = SIZE.toFloat(),
      slices = slices,
      pegAngles = WheelMechanics.pegAngles(slices),
      rotationDeg = rotationDegrees,
      pointerDeflectionDeg = 0f,
      colorScheme = colorScheme,
      typeface = typeface,
      isCompactPreview = false,
      highlightSliceIndex = winnerIndex
    )
    return bitmap
  }

  private companion object {
    const val SIZE = 768
  }
}

internal object WheelCanvasRenderer {
  fun drawWheel(
    canvas: Canvas,
    sizePx: Float,
    slices: List<WheelSlice>,
    pegAngles: List<Float>,
    rotationDeg: Float,
    pointerDeflectionDeg: Float,
    colorScheme: ColorScheme,
    typeface: Typeface?,
    isCompactPreview: Boolean,
    highlightSliceIndex: Int = -1
  ) {
    if (sizePx <= 4f) return
    val isDark = colorScheme.background.luminance() < 0.5f
    val cx = sizePx / 2f
    val cy = sizePx / 2f + sizePx * 0.026f
    val outerR = sizePx * 0.452f
    val sliceR = outerR * 0.885f
    val hubR = outerR * if (isCompactPreview) 0.175f else 0.188f
    val pegTrackR = outerR * 0.943f

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 1. Soft studio drop shadow beneath the ceramic bezel.
    val shadowY = cy + outerR * 0.026f
    val shadowOuter = outerR * 1.075f
    paint.style = Paint.Style.FILL
    paint.color = Color.WHITE
    paint.shader = RadialGradient(
      cx,
      shadowY,
      shadowOuter,
      intArrayOf(
        Color.argb(if (isDark) 115 else 42, 18, 16, 14),
        Color.argb(if (isDark) 62 else 20, 18, 16, 14),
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

    // 3. Matte enamel wedges.
    val arcRect = RectF(cx - sliceR, cy - sliceR, cx + sliceR, cy + sliceR)
    if (slices.isEmpty()) {
      paint.color = colorScheme.surfaceContainerHighest.toArgb()
      canvas.drawCircle(cx, cy, sliceR, paint)
    } else if (slices.size == 1) {
      val (bg, _) = slices[0].option.paletteSlot.faceColors(colorScheme)
      paint.color = bg.toArgb()
      canvas.drawCircle(cx, cy, sliceR, paint)
    } else {
      val hasHighlight = highlightSliceIndex in slices.indices
      for ((index, slice) in slices.withIndex()) {
        val (bg, _) = slice.option.paletteSlot.faceColors(colorScheme)
        val baseArgb = bg.toArgb()
        paint.color = if (hasHighlight && index != highlightSliceIndex) {
          val veilColor = if (isDark) Color.rgb(16, 22, 36) else Color.rgb(245, 240, 232)
          ColorUtils.blendARGB(baseArgb, veilColor, if (isDark) 0.14f else 0.09f)
        } else {
          baseArgb
        }
        val startCanvasDeg = rotationDeg + slice.startAngleDeg - 90f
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
        Color.argb(if (isDark) 20 else 20, 0, 0, 0)
      ),
      floatArrayOf(0f, 0.70f, 1.0f),
      Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy, sliceR, paint)
    paint.shader = null

    // Crisp cloisonné ceramic spoke dividers starting cleanly outside the center hub.
    if (slices.size > 1) {
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = when {
        slices.size > 36 -> (sizePx * 0.0022f).coerceIn(0.8f, 1.6f)
        slices.size > 20 -> (sizePx * 0.0035f).coerceIn(1.0f, 2.4f)
        else -> (sizePx * 0.0052f).coerceIn(1.3f, 3.4f)
      }
      paint.color = if (isDark) Color.argb(225, 36, 42, 56) else Color.argb(235, 248, 244, 237)
      val spokeStartR = hubR * 0.92f
      for (slice in slices) {
        val rad = Math.toRadians((rotationDeg + slice.startAngleDeg - 90f).toDouble())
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
      paint.style = Paint.Style.FILL
    }

    // 4. Smart radial typography inside wedges.
    drawSliceLabels(
      canvas = canvas,
      cx = cx,
      cy = cy,
      sliceR = sliceR,
      hubR = hubR,
      sizePx = sizePx,
      slices = slices,
      rotationDeg = rotationDeg,
      colorScheme = colorScheme,
      typeface = typeface,
      isCompactPreview = isCompactPreview
    )

    // 5. Perimeter brushed-brass divider pegs along the ceramic bezel track.
    val pegRadius = when {
      pegAngles.size > 32 -> (sizePx * 0.0075f).coerceIn(1.4f, 4.5f)
      pegAngles.size > 18 -> (sizePx * 0.0092f).coerceIn(1.7f, 5.5f)
      else -> (sizePx * 0.0110f).coerceIn(2.0f, 6.6f)
    }
    val pegShadowColor = if (isDark) Color.argb(145, 8, 10, 16) else Color.argb(72, 90, 76, 56)
    val pegFillColor = if (isDark) Color.rgb(214, 188, 132) else Color.rgb(194, 157, 92)
    val pegGleamColor = Color.argb(220, 255, 250, 236)
    for (pegDeg in pegAngles) {
      val rad = Math.toRadians((rotationDeg + pegDeg - 90f).toDouble())
      val px = cx + pegTrackR * cos(rad).toFloat()
      val py = cy + pegTrackR * sin(rad).toFloat()
      paint.color = pegShadowColor
      canvas.drawCircle(px, py + pegRadius * 0.32f, pegRadius * 1.05f, paint)
      paint.color = pegFillColor
      canvas.drawCircle(px, py, pegRadius, paint)
      paint.color = pegGleamColor
      canvas.drawCircle(px - pegRadius * 0.28f, py - pegRadius * 0.28f, pegRadius * 0.34f, paint)
    }

    // 6. Solid glazed ceramic center hub with brushed brass studio boss (reset alpha=255!).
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
    val bossR = hubR * 0.30f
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

    // 7. Pivoting sculpted studio dial pointer at 12 o'clock.
    drawTopPointer(
      canvas = canvas,
      cx = cx,
      cy = cy,
      outerR = outerR,
      sizePx = sizePx,
      deflectionDeg = pointerDeflectionDeg,
      isDark = isDark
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
    colorScheme: ColorScheme,
    typeface: Typeface?,
    isCompactPreview: Boolean
  ) {
    if (slices.isEmpty()) return
    if (isCompactPreview && slices.size > 14) return

    val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
      this.typeface = typeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      isFakeBoldText = typeface == null
    }

    if (slices.size == 1) {
      val slice = slices[0]
      val (_, fg) = slice.option.paletteSlot.faceColors(colorScheme)
      textPaint.color = fg.toArgb()
      textPaint.textAlign = Paint.Align.CENTER
      val maxWidth = sliceR * 1.38f
      var fontSize = sizePx * 0.082f
      textPaint.textSize = fontSize
      while (fontSize > sizePx * 0.036f && textPaint.measureText(slice.option.label) > maxWidth) {
        fontSize -= 1.5f
        textPaint.textSize = fontSize
      }
      val fitted = TextUtils.ellipsize(
        slice.option.label,
        textPaint,
        maxWidth,
        TextUtils.TruncateAt.END
      ).toString()
      val textCenterY = cy - (hubR + sliceR) * 0.48f
      val baseline = textCenterY - (textPaint.ascent() + textPaint.descent()) / 2f
      canvas.drawText(fitted, cx, baseline, textPaint)
      return
    }

    val isDense = slices.size >= 8
    val rInner = hubR + sliceR * if (isDense) 0.13f else 0.11f
    val rOuter = sliceR * 0.855f
    val availLen = (rOuter - rInner).coerceAtLeast(10f)
    val rTextCenter = rInner + availLen * 0.52f
    val rChordSample = rInner + availLen * if (isDense) 0.42f else 0.30f
    val minReadable = sizePx * if (isCompactPreview) 0.044f else 0.028f
    val maxCap = sizePx * if (slices.size <= 4) 0.062f else 0.052f

    for (slice in slices) {
      if (slice.sweepAngleDeg < 7.2f) continue
      val label = slice.option.label.trim()
      if (label.isEmpty()) continue

      val halfSweepRad = Math.toRadians(slice.sweepAngleDeg.coerceAtMost(76f) / 2.0)
      val chordHeight = (2.0 * rChordSample * sin(halfSweepRad)).toFloat() * 0.66f
      val targetMax = minOf(maxCap, chordHeight)
      if (targetMax < minReadable) continue

      val (_, fg) = slice.option.paletteSlot.faceColors(colorScheme)
      textPaint.color = fg.toArgb()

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

      val midCanvasDeg = ((rotationDeg + slice.midAngleDeg - 90f) % 360f + 360f) % 360f
      // Deadzone around 12 o'clock (270°) & 6 o'clock (90°) stabilizes reading direction for settled winners.
      val flip = midCanvasDeg > 95f && midCanvasDeg < 265f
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
        drawText(fitted, cx + drawX, cy + baselineY, textPaint)
      }
    }
  }

  private fun drawTopPointer(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    outerR: Float,
    sizePx: Float,
    deflectionDeg: Float,
    isDark: Boolean
  ) {
    // Anchor right on the ceramic outer rim and stop tip cleanly outside label clearance.
    val pivotY = cy - outerR * 0.985f
    val halfShoulder = outerR * 0.082f
    val tipY = pivotY + outerR * 0.194f

    val path = Path().apply {
      moveTo(cx, tipY)
      cubicTo(
        cx - halfShoulder * 0.36f,
        pivotY + outerR * 0.115f,
        cx - halfShoulder,
        pivotY + halfShoulder * 0.65f,
        cx - halfShoulder,
        pivotY
      )
      arcTo(
        RectF(cx - halfShoulder, pivotY - halfShoulder, cx + halfShoulder, pivotY + halfShoulder),
        180f,
        180f,
        false
      )
      cubicTo(
        cx + halfShoulder,
        pivotY + halfShoulder * 0.65f,
        cx + halfShoulder * 0.36f,
        pivotY + outerR * 0.115f,
        cx,
        tipY
      )
      close()
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.withRotation(degrees = deflectionDeg, pivotX = cx, pivotY = pivotY) {
      // Soft drop shadow beneath pointer.
      save()
      translate(0f, sizePx * 0.007f)
      paint.style = Paint.Style.FILL
      paint.color = Color.argb(if (isDark) 135 else 68, 12, 12, 16)
      drawPath(path, paint)
      restore()

      // High-contrast sculpted dial needle.
      val pointerBody = if (isDark) Color.rgb(246, 241, 232) else Color.rgb(33, 38, 48)
      val pointerRim = if (isDark) {
        ColorUtils.setAlphaComponent(Color.rgb(20, 24, 34), 220)
      } else {
        ColorUtils.setAlphaComponent(Color.WHITE, 235)
      }
      paint.style = Paint.Style.FILL
      paint.color = pointerBody
      drawPath(path, paint)

      paint.style = Paint.Style.STROKE
      paint.strokeWidth = (sizePx * 0.0042f).coerceIn(1.2f, 3.0f)
      paint.strokeJoin = Paint.Join.ROUND
      paint.color = pointerRim
      drawPath(path, paint)

      // Brushed warm brass pivot rivet.
      paint.style = Paint.Style.FILL
      paint.color = if (isDark) Color.rgb(212, 182, 120) else Color.rgb(204, 167, 98)
      drawCircle(cx, pivotY, halfShoulder * 0.44f, paint)
      paint.color = Color.argb(215, 255, 250, 236)
      drawCircle(
        cx - halfShoulder * 0.12f,
        pivotY - halfShoulder * 0.12f,
        halfShoulder * 0.15f,
        paint
      )
    }
  }
}
