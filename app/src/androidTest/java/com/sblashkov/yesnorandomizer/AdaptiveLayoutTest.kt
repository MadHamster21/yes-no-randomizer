package com.sblashkov.yesnorandomizer

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run on the compact phone and tablet viewport matrix, at default font scale. */
@RunWith(AndroidJUnit4::class)
class AdaptiveLayoutTest {
  @get:Rule(order = 0)
  internal val cleanPrefs = CleanDecisionPrefsRule()

  @get:Rule(order = 1)
  val compose = createAndroidComposeRule<MainActivity>()

  @Test
  fun completeDecisionFitsTheUsableWindowWithoutScrolling() {
    compose.waitForIdle()
    compose.onNodeWithTag("decide-button").performClick()
    compose.waitUntil(5_000) {
      ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
        ?.isVisible(WindowInsetsCompat.Type.ime()) != true
    }
    compose.waitForIdle()
    val safe = compose.onNodeWithTag("safe-content").getUnclippedBoundsInRoot()
    val tags = mutableListOf(
      "decision-form",
      "decide-button",
      "answer-dice",
      "decision-tally-row",
      "decision-tally-text",
      "decision-tally-reset",
      "share-answer"
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    ) {
      tags += "pin-answer"
    }
    for (tag in tags) {
      val node = compose.onNodeWithTag(tag).assertIsDisplayed()
      val bounds = node.getUnclippedBoundsInRoot()
      assertTrue(
        "$tag must fit horizontally: $bounds within $safe",
        bounds.left.value >= safe.left.value - 1 && bounds.right.value <= safe.right.value + 1
      )
      assertTrue(
        "$tag must fit vertically: $bounds within $safe",
        bounds.top.value >= safe.top.value - 1 && bounds.bottom.value <= safe.bottom.value + 1
      )
    }
    (val left, val right) = compose.onNodeWithTag("decision-form").getUnclippedBoundsInRoot()
    assertTrue(
      "The tablet form must not stretch wider than 480 dp",
      (right - left).value <= 481
    )
    val width = safe.right - safe.left
    val height = safe.bottom - safe.top
    if (width.value >= 600 && width > height) {
      compose.onNodeWithTag("wide-decision-layout").assertExists()
      val dice = compose.onNodeWithTag("answer-dice").getUnclippedBoundsInRoot()
      assertTrue("Landscape form and answer must sit side by side", right <= dice.left)
    }
  }
}
