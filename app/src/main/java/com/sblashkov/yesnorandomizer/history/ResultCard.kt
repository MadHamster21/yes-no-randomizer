package com.sblashkov.yesnorandomizer.history

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextDirectionHeuristics
import android.text.TextUtils
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.luminance
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.ui.DiceColors
import com.sblashkov.yesnorandomizer.ui.DiceFace
import com.sblashkov.yesnorandomizer.ui.DiceFaceSpec
import com.sblashkov.yesnorandomizer.ui.DiceLabels
import com.sblashkov.yesnorandomizer.ui.DiceSnapshot
import com.sblashkov.yesnorandomizer.widget.DecisionAccent
import com.sblashkov.yesnorandomizer.widget.QuickDecisionEngine
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ResultCardFileProvider : FileProvider()

internal fun HistoryOutcome.displayLabel(context: Context): String =
  QuickDecisionEngine.resolveOutcomeText(context, key, customLabel)

internal object ResultCard {
  private const val SIZE = 1080
  private const val FOLDER = "result-cards"
  private const val FOOTER = "yesno.apps.marserlabs.com"

  fun historySnapshot(
    context: Context,
    entry: DecisionHistoryEntry,
    preset: DiePreset?,
    scheme: ColorScheme
  ): DiceSnapshot {
    val colors = DiceColors.fromScheme(scheme)
    val archivedLabel = entry.outcome.customLabel
    val archivedPalette = DiePaletteSlot.entries.firstOrNull { it.accent == entry.accent }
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
    val [background, text] = (archivedPalette ?: DiePaletteSlot.SLOT_0).cubeFaceColors(
      scheme.background.luminance() < 0.5f,
      colors.yesColor, colors.onYesColor, colors.noColor, colors.onNoColor
    )
    val faces = DiceFace.entries.map {
      if (it == DiceFace.BACK) DiceFaceSpec(entry.outcome.displayLabel(context), background, text)
      else DiceFaceSpec("", colors.bodyColor, colors.bodyColor)
    }
    return DiceSnapshot(colors, DiceLabels("", "", faces), DiceFace.BACK.orientation)
  }

  fun createShareIntent(
    context: Context,
    question: String,
    outcome: HistoryOutcome,
    accent: DecisionAccent,
    die: DiceSnapshot
  ): Intent {
    val cache = File(context.cacheDir, FOLDER)
    val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
    cache.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    if (!cache.isDirectory && !cache.mkdirs() && !cache.isDirectory) {
      throw IOException("Result card cache unavailable")
    }

    val resultLabel = outcome.displayLabel(context)
    val file = File.createTempFile("decision-", ".png", cache)
    val bitmap = createBitmap(SIZE, SIZE)
    try {
      val renderedDie = die.render(context)
      try {
        draw(
          Canvas(bitmap),
          context.getString(R.string.app_name),
          resultLabel,
          question,
          accent,
          renderedDie
        )
      } finally {
        renderedDie?.recycle()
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
        Intent.EXTRA_TEXT, listOf(question, resultLabel, "https://$FOOTER")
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
    decisionAccent: DecisionAccent,
    die: Bitmap?
  ) {
    val accent = when (decisionAccent) {
      DecisionAccent.PRIMARY -> 0xFF1D4ED8
      DecisionAccent.TERTIARY -> 0xFFBE123C
      DecisionAccent.SECONDARY -> 0xFF155E75
      DecisionAccent.VIOLET -> 0xFF6D28D9
      DecisionAccent.EMERALD -> 0xFF065F46
      DecisionAccent.AMBER -> 0xFF92400E
      DecisionAccent.NEUTRAL -> 0xFF475569
    }.toInt()
    val navy = 0xFF101B38.toInt()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(
      0f, 0f, SIZE.toFloat(), SIZE.toFloat(),
      navy, ColorUtils.blendARGB(navy, accent, 0.33f), Shader.TileMode.CLAMP
    )
    canvas.drawPaint(paint)
    paint.shader = null

    drawText(canvas, title, 72f, 115f, 936, 48f, Color.WHITE, maxLines = 1, bold = true)

    val hasQuestion = question.isNotBlank()
    val centerY = if (hasQuestion) 442f else 541f
    if (die != null) {
      val scale = (if (hasQuestion) 443f else 482f) / maxOf(die.width, die.height)
      val halfWidth = die.width * scale / 2f
      val halfHeight = die.height * scale / 2f
      val centerX = SIZE / 2f
      paint.isFilterBitmap = true
      canvas.drawBitmap(
        die,
        null,
        RectF(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight),
        paint
      )
    } else {
      paint.color = accent
      canvas.drawRoundRect(272f, centerY - 124f, 808f, centerY + 124f, 40f, 40f, paint)
      drawText(canvas, outcome, 316f, centerY, 448, 70f, Color.WHITE, maxLines = 2, bold = true)
    }

    if (hasQuestion) {
      paint.color = 0xFFF8FAFF.toInt()
      canvas.drawRoundRect(72f, 694f, 1008f, 938f, 36f, 36f, paint)
      drawText(canvas, question, 120f, 815f, 840, 50f, navy, maxLines = 3)
    }
    drawText(canvas, FOOTER, 72f, 1007f, 936, 32f, 0xFFDCE6FC.toInt(), maxLines = 1)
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
    bold: Boolean = false
  ) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      this.textSize = textSize
      this.color = color
      typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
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
