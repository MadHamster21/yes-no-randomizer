package com.sblashkov.yesnorandomizer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import org.junit.Assert.assertTrue
import org.junit.Test

class AppColorContrastTest {
  @Test
  fun actionAndResultTextHaveNormalTextContrastInBothThemes() {
    for (darkTheme in listOf(false, true)) {
      val scheme = appColorScheme(darkTheme)
      val theme = if (darkTheme) "Dark" else "Light"
      val pairs = mapOf(
        "Decide label" to (scheme.onSecondary to scheme.secondary),
        "Primary button label" to (scheme.onPrimary to scheme.primary),
        "Text actions" to (scheme.primary to scheme.background),
        "History result" to (scheme.primary to scheme.surfaceContainerHighest),
        "History metadata" to (scheme.onSurfaceVariant to scheme.surfaceContainerHighest),
        "Main title and text" to (scheme.onBackground to scheme.background),
        "Settings and menu text" to (scheme.onSurface to scheme.surfaceContainer),
        "Selected weight label" to (scheme.onSecondaryContainer to scheme.secondaryContainer)
      )
      for ((use, colors) in pairs) {
        assertContrast("$theme $use", colors.first, colors.second)
      }
      for (slot in DiePaletteSlot.entries) {
        val (face, text) = slot.faceColors(scheme)
        assertContrast("$theme die face ${slot.name}", text, face)
        assertContrast("$theme floating answer ${slot.name}", face, scheme.background)
      }
    }
  }

  private fun assertContrast(use: String, foreground: Color, background: Color) {
    val first = foreground.luminance()
    val second = background.luminance()
    val ratio = (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
    assertTrue("$use contrast is $ratio", ratio >= 4.5f)
  }
}
