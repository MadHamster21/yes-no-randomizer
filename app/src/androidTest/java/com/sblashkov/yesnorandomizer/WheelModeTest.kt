package com.sblashkov.yesnorandomizer

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.history.ResultCard
import com.sblashkov.yesnorandomizer.history.ResultCardVisual
import com.sblashkov.yesnorandomizer.mode.DecisionTool
import com.sblashkov.yesnorandomizer.mode.MAX_CUSTOM_WHEELS
import com.sblashkov.yesnorandomizer.mode.MODE_WHEEL_BREAK
import com.sblashkov.yesnorandomizer.mode.MODE_WHEEL_FOOD
import com.sblashkov.yesnorandomizer.mode.MODE_WHEEL_MOVIE
import com.sblashkov.yesnorandomizer.mode.WheelSliceDraft
import com.sblashkov.yesnorandomizer.ui.theme.appColorScheme
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider.SizeTier
import com.sblashkov.yesnorandomizer.widget.DecisionTileService
import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WheelModeTest {
  @get:Rule(order = 0)
  internal val cleanPrefs = CleanDecisionPrefsRule()

  @get:Rule(order = 1)
  val compose = createAndroidComposeRule<MainActivity>()

  @Test
  fun modeSwitcherRemembersLastPresetPerToolAndSpinsWithElimination() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)

    // Switch to Wheel via top-bar segmented switcher
    compose.onNodeWithTag("tool-switch-wheel").assertIsDisplayed().performClick()
    compose.waitForIdle()

    assertEquals(DecisionTool.WHEEL, store.activeTool())
    assertEquals(MODE_WHEEL_FOOD, store.activeModeId())
    compose.onNodeWithTag("tool-switch-wheel").assertIsSelected()
    compose.onNodeWithTag("answer-wheel").assertIsDisplayed()
    compose.onNodeWithTag("wheel-mode-button").assertIsDisplayed()
    compose.onNodeWithTag("wheel-winner-banner").assertIsDisplayed()

    // Switch starter wheel to Movie night
    compose.onNodeWithTag("wheel-mode-button").performClick()
    compose.onNodeWithTag("wheel-mode-dialog").assertIsDisplayed()
    compose.onNodeWithTag("select-wheel-$MODE_WHEEL_MOVIE").performClick()
    compose.waitForIdle()
    assertEquals(MODE_WHEEL_MOVIE, store.activeModeId())

    // Switch back to Dice, then back to Wheel -> remembers Movie night!
    compose.onNodeWithTag("tool-switch-dice").performClick()
    compose.waitForIdle()
    assertEquals(MODE_YES_NO, store.activeModeId())
    compose.onNodeWithTag("answer-dice").assertIsDisplayed()

    compose.onNodeWithTag("tool-switch-wheel").performClick()
    compose.waitForIdle()
    assertEquals(MODE_WHEEL_MOVIE, store.activeModeId())

    // Enable Elimination mode, spin twice, verify Restore (2) appears and clears on click
    compose.onNodeWithTag("wheel-elimination-toggle").performScrollTo().performClick()
    compose.waitForIdle()
    assertTrue(store.isEliminationEnabled(MODE_WHEEL_MOVIE))

    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(1, store.readActiveState(MODE_WHEEL_MOVIE).rollCount)
    assertEquals(1, store.readEliminatedKeys(MODE_WHEEL_MOVIE).size)
    compose.onNodeWithTag("wheel-restore-eliminated").assertIsDisplayed()

    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(2, store.readActiveState(MODE_WHEEL_MOVIE).rollCount)
    assertEquals(2, store.readEliminatedKeys(MODE_WHEEL_MOVIE).size)

    // Restore brings all eliminated slices back
    compose.onNodeWithTag("wheel-restore-eliminated").performScrollTo().performClick()
    compose.waitForIdle()
    assertTrue(store.readEliminatedKeys(MODE_WHEEL_MOVIE).isEmpty())
    compose.onNodeWithTag("wheel-restore-eliminated").assertDoesNotExist()
  }

  @Test
  fun duplicateStarterAndCreateCustomWheelWithBulkPasteToggleWeightAndCap() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)

    // Switch to Wheel and duplicate Quick break starter
    compose.onNodeWithTag("tool-switch-wheel").performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("wheel-mode-button").performClick()
    compose.onNodeWithTag("custom-wheels-count").assertTextContains("0/$MAX_CUSTOM_WHEELS")
    compose.onNodeWithTag("duplicate-wheel-$MODE_WHEEL_BREAK").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag("wheel-editor-screen").assertIsDisplayed()
    compose.onNodeWithTag("wheel-preview").assertIsDisplayed()
    compose.onNodeWithTag("wheel-editor-save").assertIsEnabled()

    // Toggle off first option and bump weight of second option to 2x
    compose.onNodeWithTag("wheel-slice-toggle-0").performClick()
    compose.onNodeWithTag("wheel-weight-inc-1").performClick()
    compose.onNodeWithTag("wheel-weight-val-1").assertTextContains("2×")
    compose.onNodeWithTag("wheel-slice-share-0").assertTextContains("Off")

    // Bulk paste 2 extra options
    compose.onNodeWithTag("wheel-bulk-paste-button").performClick()
    compose.onNodeWithTag("wheel-bulk-paste-dialog").assertIsDisplayed()
    compose.onNodeWithTag("wheel-bulk-paste-input").performTextInput("Tea\nYoga")
    compose.onNodeWithTag("wheel-bulk-paste-confirm").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag("wheel-editor-save").performClick()
    compose.waitForIdle()

    val savedWheels = store.readWheelPresets(compose.activity).filterNot { it.isBuiltIn }
    assertEquals(1, savedWheels.size)
    val custom = savedWheels.first()
    assertTrue("Duplicated wheel must have distinct title, got ${custom.title}", custom.title.contains("copy", ignoreCase = true))
    assertEquals(8, custom.options.size)
    assertEquals(false, custom.options[0].enabled)
    assertEquals(2, custom.options[1].weight)
    assertEquals("Tea", custom.options[6].label)
    assertEquals("Yoga", custom.options[7].label)

    // Fill remaining 2 custom wheel slots up to the Free cap (3/3)
    assertNotNull(
      store.saveCustomWheel(
        null,
        "Team Picker",
        listOf(WheelSliceDraft("Alice"), WheelSliceDraft("Bob"), WheelSliceDraft("Cara"))
      )
    )
    assertNotNull(
      store.saveCustomWheel(
        null,
        "Chore Wheel",
        listOf(WheelSliceDraft("Dishes"), WheelSliceDraft("Laundry"))
      )
    )
    // 4th custom wheel is rejected by the Free cap
    assertEquals(
      null,
      store.saveCustomWheel(
        null,
        "Overflow",
        listOf(WheelSliceDraft("A"), WheelSliceDraft("B"))
      )
    )

    compose.onNodeWithTag("wheel-mode-button").performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("custom-wheels-count").assertTextContains("$MAX_CUSTOM_WHEELS/$MAX_CUSTOM_WHEELS")
    compose.onNodeWithTag("new-custom-wheel-button").assertIsNotEnabled()
    compose.onNodeWithTag("custom-wheels-limit-note").assertIsDisplayed()
  }

  @Test
  fun wheelFitsSafeBoundsAndSyncsWithWidgetTileHistoryAndShareCard() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)
    compose.onNodeWithTag("tool-switch-wheel").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(1, store.readActiveState(MODE_WHEEL_FOOD).rollCount)

    val safe = compose.onNodeWithTag("safe-content").getUnclippedBoundsInRoot()
    for (tag in listOf("tool-mode-switcher", "wheel-mode-button", "answer-wheel", "wheel-winner-banner", "decide-button")) {
      val bounds = compose.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
      assertTrue(
        "$tag must fit horizontally ($bounds within $safe)",
        bounds.left.value >= safe.left.value - 1 && bounds.right.value <= safe.right.value + 1
      )
    }

    // Verify History recorded the Wheel spin and renders a Wheel visual share card
    val history = DecisionHistoryStore(compose.activity).read()
    assertEquals(1, history.recent.size)
    val entry = history.recent.first()
    assertEquals(MODE_WHEEL_FOOD, entry.modeId)

    val preset = store.readActivePreset(compose.activity)
    val visual = ResultCard.historyVisual(
      compose.activity,
      entry,
      preset,
      appColorScheme(darkTheme = false)
    )
    assertTrue("Wheel history entry must produce a Wheel visual", visual is ResultCardVisual.Wheel)
    val bmp = visual.render(compose.activity)
    assertNotNull("WheelSnapshot must render a non-null bitmap", bmp)
    bmp?.recycle()

    // Verify Widget & Quick Settings tile reflect the synced Wheel answer cleanly
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val context: Context = compose.activity.localizedAppContext()
      val state = store.readActiveState(MODE_WHEEL_FOOD)
      val tile = DecisionTileService.resolveTilePresentation(context, state, "", preset)
      assertTrue(tile.isActive)
      assertEquals(state.customLabel, tile.iconAnswerText)

      val inflated = DecisionAppWidgetProvider
        .buildTierViews(context, 702, state, SizeTier.WIDE, showTallyChips = true)
        .apply(context, FrameLayout(context))
      val modeTitle = inflated.findViewById<TextView>(R.id.widget_mode_title).text.toString()
      assertEquals(preset.title, modeTitle)
    }
  }
}
