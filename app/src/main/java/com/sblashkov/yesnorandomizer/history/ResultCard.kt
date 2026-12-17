package com.sblashkov.yesnorandomizer.history

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.ui.AnswerWheelState
import com.sblashkov.yesnorandomizer.ui.DiceColors
import com.sblashkov.yesnorandomizer.ui.DiceFace
import com.sblashkov.yesnorandomizer.ui.DiceFaceSpec
import com.sblashkov.yesnorandomizer.ui.DiceLabels
import com.sblashkov.yesnorandomizer.ui.DiceSnapshot
import com.sblashkov.yesnorandomizer.ui.WheelSnapshot
import com.sblashkov.yesnorandomizer.ui.theme.appColorScheme
import com.sblashkov.yesnorandomizer.widget.DecisionAccent
import com.sblashkov.yesnorandomizer.widget.QuickDecisionEngine
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ResultCardFileProvider : FileProvider()

internal fun HistoryOutcome.displayLabel(context: Context): String =
  QuickDecisionEngine.resolveOutcomeText(context, key, customLabel)

internal sealed interface ResultCardVisual {
  fun render(context: Context): Bitmap?
  val showOutcomePill: Boolean
  val presetSubtitle: String?

  data class Dice(val snapshot: DiceSnapshot) : ResultCardVisual {
    override fun render(context: Context): Bitmap? = snapshot.render(context)
    override val showOutcomePill: Boolean = false
    override val presetSubtitle: String? = null
  }

  data class Wheel(val snapshot: WheelSnapshot) : ResultCardVisual {
    override fun render(context: Context): Bitmap? = snapshot.render(context)
    override val showOutcomePill: Boolean = true
    override val presetSubtitle: String? = snapshot.presetTitle
  }
}

internal object ResultCard {
  private const val SIZE = 1080
  private const val FOLDER = "result-cards"
  private const val FOOTER = "yesno.apps.marserlabs.com"

  fun historyVisual(
    context: Context,
    entry: DecisionHistoryEntry,
    preset: DiePreset?,
    scheme: ColorScheme
  ): ResultCardVisual {
    if (preset?.isWheel == true || WheelMechanics.isBuiltInWheelId(entry.modeId)) {
      return ResultCardVisual.Wheel(historyWheelSnapshot(context, entry, preset, scheme))
    }
    return ResultCardVisual.Dice(historySnapshot(context, entry, preset, scheme))
  }

  private fun historyWheelSnapshot(
    context: Context,
    entry: DecisionHistoryEntry,
    preset: DiePreset?,
    scheme: ColorScheme
  ): WheelSnapshot {
    val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val archivedLabel = entry.outcome.customLabel
    val archivedPalette = DiePaletteSlot.forAccent(entry.accent) ?: DiePaletteSlot.SLOT_0
    if (preset != null && preset.isWheel) {
      val updatedOptions = preset.options.map { option ->
        if (option.key == entry.outcome.key) {
          option.copy(
            label = archivedLabel ?: option.label,
            paletteSlot = archivedPalette,
            enabled = true
          )
        } else {
          option
        }
      }
      val hasOutcome = updatedOptions.any { it.key == entry.outcome.key }
      val finalOptions = if (hasOutcome) {
        updatedOptions
      } else {
        updatedOptions + DieOption(
          key = entry.outcome.key,
          label = entry.outcome.displayLabel(context),
          weight = 1,
          paletteSlot = archivedPalette,
          isBuiltInLabel = false,
          enabled = true
        )
      }
      val slices = WheelMechanics.computeSlices(finalOptions)
      val rotation = AnswerWheelState.rotationForOptionKey(slices, entry.outcome.key)
      return WheelSnapshot(
        slices = slices,
        rotationDegrees = rotation,
        colorScheme = scheme,
        presetTitle = preset.title,
        isRtl = isRtl
      )
    }
    // Deleted wheel: show a clean single-outcome ceramic wheel matching the archived winner.
    val soloOption = DieOption(
      key = entry.outcome.key,
      label = entry.outcome.displayLabel(context),
      weight = 1,
      paletteSlot = archivedPalette,
      isBuiltInLabel = false,
      enabled = true
    )
    val slices = WheelMechanics.computeSlices(listOf(soloOption))
    return WheelSnapshot(
      slices = slices,
      rotationDegrees = 0f,
      colorScheme = scheme,
      presetTitle = entry.customModeTitle,
      isRtl = isRtl
    )
  }

  fun historySnapshot(
    context: Context,
    entry: DecisionHistoryEntry,
    preset: DiePreset?,
    scheme: ColorScheme
  ): DiceSnapshot {
    val colors = DiceColors.fromScheme(scheme)
    val archivedLabel = entry.outcome.customLabel
    val archivedPalette = DiePaletteSlot.forAccent(entry.accent)
    if (preset != null) {
      val faceIndex = DieMechanics.allocateSixFaces(preset)
        .indexOfFirst { it.key == entry.outcome.key }
      if (faceIndex >= 0) {
        val die = if (archivedLabel == null) preset else preset.copy(options = preset.options.map {
          if (it.key == entry.outcome.key) {
            it.copy(label = archivedLabel, paletteSlot = archivedPalette ?: it.paletteSlot)
          } else it
        })
        return DiceSnapshot(
          colors, DiceLabels.forPreset(context, die, scheme),
          DiceFace.entries[faceIndex].orientation
        )
      }
    }

    // For a deleted preset or option the archived result still identifies the face.
    val [background, text] = (archivedPalette ?: DiePaletteSlot.SLOT_0).faceColors(scheme)
    val faces = DiceFace.entries.map {
      if (it == DiceFace.BACK) {
        DiceFaceSpec(entry.outcome.displayLabel(context), background.toArgb(), text.toArgb())
      } else DiceFaceSpec("", colors.bodyColor, colors.bodyColor)
    }
    return DiceSnapshot(colors, DiceLabels("", "", faces), DiceFace.BACK.orientation)
  }

  fun createShareIntent(
    context: Context,
    question: String,
    outcome: HistoryOutcome,
    accent: DecisionAccent,
    die: DiceSnapshot,
    darkTheme: Boolean = false
  ): Intent = createShareIntent(
    context = context,
    question = question,
    outcome = outcome,
    accent = accent,
    visual = ResultCardVisual.Dice(die),
    darkTheme = darkTheme
  )

  fun createShareIntent(
    context: Context,
    question: String,
    outcome: HistoryOutcome,
    accent: DecisionAccent,
    visual: ResultCardVisual,
    darkTheme: Boolean = false
  ): Intent {
    val cache = File(context.cacheDir, FOLDER)
    val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
    cache.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    if (!cache.isDirectory && !cache.mkdirs() && !cache.isDirectory) {
      throw IOException("Result card cache unavailable")
    }

    val resultLabel = outcome.displayLabel(context)
    val displayTypeface = runCatching {
      ResourcesCompat.getFont(context, R.font.nunito_extra_bold)
    }.getOrNull()
    val file = File.createTempFile("decision-", ".png", cache)
    val bitmap = createBitmap(SIZE, SIZE)
    try {
      val renderedVisual = visual.render(context)
      try {
        draw(
          Canvas(bitmap),
          context.getString(R.string.app_name),
          resultLabel,
          question,
          visual.presetSubtitle,
          accent,
          renderedVisual,
          showOutcomePill = visual.showOutcomePill,
          darkTheme = darkTheme,
          displayTypeface = displayTypeface
        )
      } finally {
        renderedVisual?.recycle()
      }
      file.outputStream().use { stream ->
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
          throw IOException("Result card could not be encoded")
        }
      }
    } catch (failure: Exception) {
      file.delete()
      throw failure
    } finally {
      bitmap.recycle()
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.result-cards", file)
    return Intent(Intent.ACTION_SEND).apply {
      type = "image/png"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(
        Intent.EXTRA_TEXT, listOf(question, resultLabel, "https://$FOOTER/")
          .filter { it.isNotBlank() }
          .joinToString("\n")
          .take(4000))
      clipData = ClipData.newUri(context.contentResolver, "Decision card", uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }

  private fun draw(
    canvas: Canvas,
    title: String,
    outcome: String,
    question: String,
    presetSubtitle: String?,
    decisionAccent: DecisionAccent,
    visual: Bitmap?,
    showOutcomePill: Boolean,
    darkTheme: Boolean,
    displayTypeface: Typeface? = null
  ) {
    val palette = appColorScheme(darkTheme = darkTheme)
    val slot = DiePaletteSlot.forAccent(decisionAccent)
    val accent = (slot?.swatchColor(palette) ?: palette.onSurfaceVariant).toArgb()
    val baseBackground = palette.background.toArgb()
    val hasQuestion = question.isNotBlank()
    val centerX = SIZE / 2f
    val haloCenterY = if (showOutcomePill) {
      if (hasQuestion) 374f else 468f
    } else {
      if (hasQuestion) 442f else 541f
    }

    // Warm studio radial halo behind the ceramic centerpiece instead of a muddy diagonal wash.
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val haloColor = ColorUtils.blendARGB(baseBackground, accent, if (darkTheme) 0.22f else 0.08f)
    val outerBg = if (darkTheme) {
      ColorUtils.blendARGB(baseBackground, palette.surfaceContainerLowest.toArgb(), 0.25f)
    } else {
      baseBackground
    }
    paint.shader = RadialGradient(
      centerX,
      haloCenterY,
      SIZE * 0.62f,
      intArrayOf(haloColor, baseBackground, outerBg),
      floatArrayOf(0f, 0.66f, 1.0f),
      Shader.TileMode.CLAMP
    )
    canvas.drawPaint(paint)
    paint.shader = null

    val showSubtitle = showOutcomePill && !hasQuestion && !presetSubtitle.isNullOrBlank()
    if (showOutcomePill) {
      // Demote brand wordmark to a refined editorial eyebrow so the wheel and winner own the frame.
      drawText(
        canvas,
        title,
        72f,
        if (showSubtitle) 86f else 104f,
        936,
        32f,
        ColorUtils.setAlphaComponent(
          palette.onSurfaceVariant.toArgb(),
          if (darkTheme) 215 else 210
        ),
        maxLines = 1,
        bold = true,
        customTypeface = displayTypeface
      )
      if (showSubtitle) {
        drawText(
          canvas,
          presetSubtitle,
          72f,
          140f,
          936,
          44f,
          palette.onBackground.toArgb(),
          maxLines = 1,
          bold = true,
          customTypeface = displayTypeface
        )
      }
    } else {
      drawText(
        canvas,
        title,
        72f,
        115f,
        936,
        48f,
        palette.onBackground.toArgb(),
        maxLines = 1,
        bold = true,
        customTypeface = displayTypeface
      )
    }

    if (visual != null && showOutcomePill) {
      val wheelDiameter = if (hasQuestion) 404f else 532f
      val wheelCenterY = if (hasQuestion) 374f else 472f
      val halfW = wheelDiameter / 2f
      paint.isFilterBitmap = true
      canvas.drawBitmap(
        visual,
        null,
        RectF(centerX - halfW, wheelCenterY - halfW, centerX + halfW, wheelCenterY + halfW),
        paint
      )
      // Content-fit winner pill width instead of an overstretched full-width bar.
      val [pillBg, pillFg] = slot?.faceColors(palette) ?: (palette.primary to palette.onPrimary)
      val outcomeTextSize = if (hasQuestion) 46f else 56f
      val measurePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = outcomeTextSize
        typeface = displayTypeface ?: Typeface.create("sans-serif", Typeface.BOLD)
      }
      val measuredText = measurePaint.measureText(outcome.take(60))
      val pillWidth = (measuredText + 128f).coerceIn(300f, SIZE - 192f)
      val pillHalfW = pillWidth / 2f
      val pillCenterY = if (hasQuestion) 628f else 822f
      val pillHalfH = if (hasQuestion) 44f else 54f
      val pillRect = RectF(
        centerX - pillHalfW,
        pillCenterY - pillHalfH,
        centerX + pillHalfW,
        pillCenterY + pillHalfH
      )
      paint.style = Paint.Style.FILL
      paint.color = pillBg.toArgb()
      canvas.drawRoundRect(pillRect, pillHalfH, pillHalfH, paint)
      drawText(
        canvas,
        outcome,
        pillRect.left + 44f,
        pillCenterY,
        (pillWidth - 88f).toInt().coerceAtLeast(180),
        outcomeTextSize,
        pillFg.toArgb(),
        maxLines = 1,
        bold = true,
        customTypeface = displayTypeface
      )
    } else if (visual != null) {
      val centerY = if (hasQuestion) 442f else 541f
      val scale = (if (hasQuestion) 443f else 482f) / maxOf(visual.width, visual.height)
      val halfWidth = visual.width * scale / 2f
      val halfHeight = visual.height * scale / 2f
      paint.isFilterBitmap = true
      canvas.drawBitmap(
        visual,
        null,
        RectF(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight),
        paint
      )
    } else {
      val centerY = if (hasQuestion) 442f else 541f
      val [pillBg, pillFg] = slot?.faceColors(palette) ?: (palette.primary to palette.onPrimary)
      paint.color = pillBg.toArgb()
      canvas.drawRoundRect(272f, centerY - 124f, 808f, centerY + 124f, 40f, 40f, paint)
      drawText(
        canvas,
        outcome,
        316f,
        centerY,
        448,
        70f,
        pillFg.toArgb(),
        maxLines = 2,
        bold = true,
        customTypeface = displayTypeface
      )
    }

    if (hasQuestion) {
      val cardRect = RectF(72f, 694f, 1008f, 938f)
      paint.style = Paint.Style.FILL
      paint.color =
        if (darkTheme) palette.surfaceVariant.toArgb() else palette.surfaceContainerLowest.toArgb()
      canvas.drawRoundRect(cardRect, 36f, 36f, paint)
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = 3f
      paint.color =
        ColorUtils.setAlphaComponent(palette.outline.toArgb(), if (darkTheme) 76 else 56)
      canvas.drawRoundRect(cardRect, 36f, 36f, paint)
      paint.style = Paint.Style.FILL
      drawText(canvas, question, 120f, 815f, 840, 50f, palette.onSurface.toArgb(), maxLines = 3)
    }
    drawText(canvas, FOOTER, 72f, 1007f, 936, 32f, palette.onSurfaceVariant.toArgb(), maxLines = 1)
  }

  private fun drawText(
    canvas: Canvas,
    text: String,
    left: Float,
    centerY: Float,
    width: Int,
    textSize: Float,
    color: Int,
    maxLines: Int,
    bold: Boolean = false,
    customTypeface: Typeface? = null
  ) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      this.textSize = textSize
      this.color = color
      typeface = customTypeface
        ?: Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val clipped = text.take(1200)
    val layout = StaticLayout.Builder.obtain(clipped, 0, clipped.length, paint, width)
      .setAlignment(Layout.Alignment.ALIGN_CENTER)
      .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
      .setMaxLines(maxLines)
      .setEllipsize(TextUtils.TruncateAt.END)
      .build()
    canvas.withTranslation(left, centerY - layout.height / 2f) { layout.draw(this) }
  }
}
