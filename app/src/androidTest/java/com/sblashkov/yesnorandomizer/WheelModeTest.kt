package com.sblashkov.yesnorandomizer

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class WheelModeTest {
  @get:Rule(order = 0)
  internal val cleanPrefs = CleanDecisionPrefsRule()

  @get:Rule(order = 1)
  val compose = createAndroidComposeRule<MainActivity>()

  private fun switchToolViaMenu(targetTag: String) {
    compose.onNodeWithTag("tool-mode-switcher").assertIsDisplayed().performClick()
    compose.onNodeWithTag("tool-mode-menu").assertIsDisplayed()
    compose.onNodeWithTag(targetTag).assertIsDisplayed().performClick()
    compose.waitForIdle()
  }

  @Test
  fun modeSwitcherDropdownPullDownAndEliminationZeroShift() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)

    // Fresh launch displays the one-time Wheel discovery hint.
    compose.onNodeWithTag("wheel-discovery-hint").assertIsDisplayed()

    // Switch to Wheel via compact top-bar icon dropdown.
    switchToolViaMenu("tool-switch-wheel")

    assertEquals(DecisionTool.WHEEL, store.activeTool())
    assertEquals(MODE_WHEEL_FOOD, store.activeModeId())
    assertEquals(DecisionTool.DICE, store.previousTool())
    assertTrue(store.hasSeenWheelHint())
    compose.onNodeWithTag("wheel-discovery-hint").assertDoesNotExist()
    compose.onNodeWithTag("answer-wheel").assertIsDisplayed()
    compose.onNodeWithTag("wheel-mode-button").assertIsDisplayed()
    compose.onNodeWithTag("wheel-stage-caption").assertIsDisplayed()
    compose.onNodeWithTag("wheel-add-note-button").assertIsDisplayed()
    compose.onNodeWithTag("question-field").assertDoesNotExist()

    // Switch starter wheel to Movie night and turn Elimination mode ON inside the Wheel Picker.
    compose.onNodeWithTag("wheel-mode-button").performClick()
    compose.onNodeWithTag("wheel-mode-dialog").assertIsDisplayed()
    compose.onNodeWithTag("select-wheel-$MODE_WHEEL_MOVIE").performClick()
    compose.waitForIdle()
    assertEquals(MODE_WHEEL_MOVIE, store.activeModeId())

    // Pull-down gesture on the Tool icon quick-switches to Dice (MRU) without opening the menu,
    // and pulling down again quick-switches right back to Wheel remembering Movie night!
    compose.onNodeWithTag("tool-mode-switcher").performTouchInput {
      swipeDown(startY = centerY, endY = bottom + 90f, durationMillis = 150)
    }
    compose.waitForIdle()
    assertEquals(DecisionTool.DICE, store.activeTool())
    assertEquals(MODE_YES_NO, store.activeModeId())
    compose.onNodeWithTag("answer-dice").assertIsDisplayed()

    compose.onNodeWithTag("tool-mode-switcher").performTouchInput {
      swipeDown(startY = centerY, endY = bottom + 90f, durationMillis = 150)
    }
    compose.waitForIdle()
    assertEquals(DecisionTool.WHEEL, store.activeTool())
    assertEquals(MODE_WHEEL_MOVIE, store.activeModeId())
    compose.onNodeWithTag("answer-wheel").assertIsDisplayed()

    // Toggle Elimination mode ON in the Wheel Picker sheet.
    compose.onNodeWithTag("wheel-mode-button").performClick()
    compose.onNodeWithTag("wheel-elimination-toggle").assertIsDisplayed().performClick()
    compose.onNodeWithTag("wheel-mode-close").performClick()
    compose.waitForIdle()
    assertTrue(store.isEliminationEnabled(MODE_WHEEL_MOVIE))

    // Spin 0: fixed split ceramic dock mounts Restore from the start (disabled at 0 out).
    val wheelBoundsBefore = compose.onNodeWithTag("answer-wheel").getUnclippedBoundsInRoot()
    val dockBoundsBefore = compose.onNodeWithTag("wheel-elimination-dock")
      .assertIsDisplayed()
      .getUnclippedBoundsInRoot()
    compose.onNodeWithTag("wheel-restore-eliminated")
      .assertIsDisplayed()
      .assertIsNotEnabled()

    // Spin 1 -> Restore becomes enabled with ZERO layout shift on wheel or dock!
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(1, store.readActiveState(MODE_WHEEL_MOVIE).rollCount)
    assertEquals(1, store.readEliminatedKeys(MODE_WHEEL_MOVIE).size)
    compose.onNodeWithTag("wheel-restore-eliminated")
      .assertIsDisplayed()
      .assertIsEnabled()
    val wheelBoundsAfter = compose.onNodeWithTag("answer-wheel").getUnclippedBoundsInRoot()
    val dockBoundsAfter = compose.onNodeWithTag("wheel-elimination-dock").getUnclippedBoundsInRoot()
    assertTrue(
      "Wheel must not shift vertically during elimination ($wheelBoundsBefore vs $wheelBoundsAfter)",
      abs(wheelBoundsBefore.top.value - wheelBoundsAfter.top.value) <= 1f &&
          abs(wheelBoundsBefore.bottom.value - wheelBoundsAfter.bottom.value) <= 1f
    )
    assertTrue(
      "Elimination dock must not shift vertically during elimination ($dockBoundsBefore vs $dockBoundsAfter)",
      abs(dockBoundsBefore.top.value - dockBoundsAfter.top.value) <= 1f
    )

    // Spin 2 -> 2 eliminated
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(2, store.readActiveState(MODE_WHEEL_MOVIE).rollCount)
    assertEquals(2, store.readEliminatedKeys(MODE_WHEEL_MOVIE).size)

    // Restore brings all slices back and returns Restore cleanly to disabled (still mounted!).
    compose.onNodeWithTag("wheel-restore-eliminated").performScrollTo().performClick()
    compose.waitForIdle()
    assertTrue(store.readEliminatedKeys(MODE_WHEEL_MOVIE).isEmpty())
    compose.onNodeWithTag("wheel-restore-eliminated")
      .assertIsDisplayed()
      .assertIsNotEnabled()
  }

  @Test
  fun perToolQuestionsStayIsolatedAndWheelNoteDialogPreservesZeroWheelShift() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)

    // Type a question in Dice mode.
    compose.onNodeWithTag("question-field").performTextInput("Buy headphones?")
    compose.waitForIdle()
    assertEquals("Buy headphones?", store.readSharedQuestion(DecisionTool.DICE))

    // Switch to Wheel -> Dice question does NOT leak; quiet "+ Add a note" trigger is shown.
    switchToolViaMenu("tool-switch-wheel")
    compose.onNodeWithTag("question-field").assertDoesNotExist()
    val wheelBoundsEmpty = compose.onNodeWithTag("answer-wheel").getUnclippedBoundsInRoot()

    // Tap "+ Add a note" -> typing then tapping Cancel discards the draft cleanly!
    compose.onNodeWithTag("wheel-add-note-button").assertIsDisplayed().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("wheel-note-dialog").assertIsDisplayed()
    compose.onNodeWithTag("question-field").assertIsDisplayed().performTextInput("Discard me")
    compose.onNodeWithTag("wheel-note-cancel").assertIsDisplayed().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("wheel-note-dialog").assertDoesNotExist()
    compose.onNodeWithTag("wheel-note-pill").assertDoesNotExist()
    assertEquals("", store.readSharedQuestion(DecisionTool.WHEEL))

    // Tap "+ Add a note" again -> save with OK without shifting the wheel and hide IME!
    compose.onNodeWithTag("wheel-add-note-button").assertIsDisplayed().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("wheel-note-dialog").assertIsDisplayed()
    compose.onNodeWithTag("question-field").assertIsDisplayed()
      .performTextInput("Friday team lunch")
    compose.onNodeWithTag("wheel-note-done").performClick()
    compose.waitForIdle()
    compose.waitUntil(5_000) {
      ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
        ?.isVisible(WindowInsetsCompat.Type.ime()) != true
    }

    assertEquals("Friday team lunch", store.readSharedQuestion(DecisionTool.WHEEL))
    assertEquals("Buy headphones?", store.readSharedQuestion(DecisionTool.DICE))
    compose.onNodeWithTag("wheel-note-pill").assertIsDisplayed()
      .assertTextContains("Friday team lunch")
    val wheelBoundsFilled = compose.onNodeWithTag("answer-wheel").getUnclippedBoundsInRoot()
    assertTrue(
      "Wheel must not shift when saving a note ($wheelBoundsEmpty vs $wheelBoundsFilled)",
      abs(wheelBoundsEmpty.top.value - wheelBoundsFilled.top.value) <= 1f &&
          abs(wheelBoundsEmpty.bottom.value - wheelBoundsFilled.bottom.value) <= 1f
    )

    // Switch back to Dice -> Dice question is preserved intact.
    switchToolViaMenu("tool-switch-dice")
    compose.onNodeWithTag("question-field").assertTextContains("Buy headphones?")

    // Switch back to Wheel -> note pill stays visible, then clears cleanly with 0px shift.
    switchToolViaMenu("tool-switch-wheel")
    compose.onNodeWithTag("wheel-note-pill").assertIsDisplayed()
      .assertTextContains("Friday team lunch")
    compose.onNodeWithTag("wheel-note-clear").performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("wheel-note-pill").assertDoesNotExist()
    compose.onNodeWithTag("wheel-add-note-button").assertIsDisplayed()
    val wheelBoundsCleared = compose.onNodeWithTag("answer-wheel").getUnclippedBoundsInRoot()
    assertTrue(
      "Wheel must not shift when clearing a note ($wheelBoundsEmpty vs $wheelBoundsCleared)",
      abs(wheelBoundsEmpty.top.value - wheelBoundsCleared.top.value) <= 1f &&
          abs(wheelBoundsEmpty.bottom.value - wheelBoundsCleared.bottom.value) <= 1f
    )
  }

  @Test
  fun duplicateStarterAndCreateCustomWheelWithBulkPasteToggleWeightAndCap() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)

    // Switch to Wheel and duplicate Quick break starter.
    switchToolViaMenu("tool-switch-wheel")
    compose.onNodeWithTag("wheel-mode-button").performClick()
    compose.onNodeWithTag("custom-wheels-count").assertTextContains("0/$MAX_CUSTOM_WHEELS")
    compose.onNodeWithTag("duplicate-wheel-$MODE_WHEEL_BREAK").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag("wheel-editor-screen").assertIsDisplayed()
    compose.onNodeWithTag("wheel-preview").assertIsDisplayed()
    compose.onNodeWithTag("wheel-editor-save").assertIsEnabled()

    // Enable Elimination mode as the custom wheel's default inside the Wheel Editor.
    compose.onNodeWithTag("wheel-editor-elimination-toggle").performClick()

    // Toggle off first option and bump weight of second option to 2x.
    compose.onNodeWithTag("wheel-slice-toggle-0").performClick()
    compose.onNodeWithTag("wheel-weight-inc-1").performClick()
    compose.onNodeWithTag("wheel-weight-val-1").assertTextContains("2×")
    compose.onNodeWithTag("wheel-slice-share-0").assertTextContains("Off")

    // Bulk paste 2 extra options.
    compose.onNodeWithTag("wheel-bulk-paste-button").performClick()
    compose.onNodeWithTag("wheel-bulk-paste-dialog").assertIsDisplayed()
    compose.onNodeWithTag("wheel-bulk-paste-input").performTextInput("Tea\nYoga")
    compose.onNodeWithTag("wheel-bulk-paste-confirm").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag("wheel-editor-save").performClick()
    compose.waitForIdle()

    val savedWheels = store.readWheelPresets(compose.activity).filterNot { it.isBuiltIn }
    assertEquals(1, savedWheels.size)
    (val id, val title, val options) = savedWheels.first()
    assertTrue(
      "Duplicated wheel must have distinct title, got $title",
      title.contains("copy", ignoreCase = true)
    )
    assertTrue(
      "Custom wheel must persist Elimination toggle from editor", store.isEliminationEnabled(
        id
      )
    )
    assertEquals(8, options.size)
    assertEquals(false, options[0].enabled)
    assertEquals(2, options[1].weight)
    assertEquals("Tea", options[6].label)
    assertEquals("Yoga", options[7].label)

    // Fill remaining 2 custom wheel slots up to the Free cap (3/3).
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
    // 4th custom wheel is rejected by the Free cap.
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
    compose.onNodeWithTag("custom-wheels-count")
      .assertTextContains("$MAX_CUSTOM_WHEELS/$MAX_CUSTOM_WHEELS")
    compose.onNodeWithTag("new-custom-wheel-button").assertIsNotEnabled()
    compose.onNodeWithTag("custom-wheels-limit-note").assertIsDisplayed()
  }

  @Test
  fun wheelFitsSafeBoundsShowsCalloutForLongLabelsAndSyncsAllSurfaces() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)
    switchToolViaMenu("tool-switch-wheel")

    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(1, store.readActiveState(MODE_WHEEL_FOOD).rollCount)

    val safe = compose.onNodeWithTag("safe-content").getUnclippedBoundsInRoot()
    for (tag in listOf(
      "tool-mode-switcher",
      "wheel-mode-button",
      "answer-wheel",
      "wheel-stage-caption",
      "decision-tally-text",
      "decide-button"
    )) {
      val bounds = compose.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
      assertTrue(
        "$tag must fit horizontally ($bounds within $safe)",
        bounds.left.value >= safe.left.value - 1 && bounds.right.value <= safe.right.value + 1
      )
    }

    // Verify History recorded the Wheel spin and renders a Wheel visual share card.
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

    // Verify Widget & Quick Settings tile reflect synced Wheel spin wording & elimination counts cleanly.
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val context: Context = compose.activity.localizedAppContext()
      val state = store.readActiveState(MODE_WHEEL_FOOD)
      (val isActive, val iconAnswerText, val subtitle) = DecisionTileService.resolveTilePresentation(
        context,
        state,
        "",
        preset
      )
      assertTrue(isActive)
      assertEquals(state.customLabel, iconAnswerText)
      assertEquals("1 spin", subtitle)

      val inflated = DecisionAppWidgetProvider
        .buildTierViews(context, 702, state, SizeTier.WIDE, showTallyChips = true)
        .apply(context, FrameLayout(context))
      val modeTitle = inflated.findViewById<TextView>(R.id.widget_mode_title).text.toString()
      val tallyText = inflated.findViewById<TextView>(R.id.widget_tally_text).text.toString()
      assertEquals(preset.title, modeTitle)
      assertEquals("1 spin ▾", tallyText)

      // When Elimination is enabled with 1 eliminated option, Tile, Wide, and Medium widgets show remaining counts.
      val elimKey = state.outcomeKey!!
      val tileElim = DecisionTileService.resolveTilePresentation(
        context,
        state,
        "",
        preset,
        eliminationEnabled = true,
        eliminatedKeys = setOf(elimKey)
      )
      assertEquals("5 / 6 left", tileElim.subtitle)

      val wideElim = DecisionAppWidgetProvider
        .buildTierViews(
          context,
          703,
          state,
          SizeTier.WIDE,
          showTallyChips = true,
          eliminationEnabled = true,
          eliminatedKeys = setOf(elimKey)
        )
        .apply(context, FrameLayout(context))
      assertEquals(
        "5 / 6 left ▾",
        wideElim.findViewById<TextView>(R.id.widget_tally_text).text.toString()
      )

      val mediumElim = DecisionAppWidgetProvider
        .buildTierViews(
          context,
          704,
          state,
          SizeTier.MEDIUM,
          eliminationEnabled = true,
          eliminatedKeys = setOf(elimKey)
        )
        .apply(context, FrameLayout(context))
      assertEquals(
        "5/6 ▾",
        mediumElim.findViewById<TextView>(R.id.widget_roll_badge).text.toString()
      )
      assertEquals(
        preset.title,
        mediumElim.findViewById<TextView>(R.id.widget_mode_title).text.toString()
      )
    }

    // Verify floating callout appears automatically for truncated long labels without layout shift.
    val longWheel = store.saveCustomWheel(
      existingId = null,
      rawTitle = "Long Labels",
      rawSlices = listOf(
        WheelSliceDraft("Extraordinarily Delicious Homemade Margherita Pizza"),
        WheelSliceDraft("Unbelievably Fresh Spicy Salmon Avocado Poke Bowl"),
        WheelSliceDraft("Slow-Simmered Tonkotsu Ramen With Chashu Pork")
      )
    )
    assertNotNull(longWheel)
    store.setActiveModeId(longWheel!!.id)
    compose.waitForIdle()
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("wheel-winner-callout").assertIsDisplayed()
  }

  @Test
  fun eliminationRoundLocksOnFinalWinnerAndRequiresManualRestoreAcrossSurfaces() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)

    // Create a crisp 2-option wheel with Elimination enabled so we reach 0/2 left cleanly.
    val twoOptionWheel = checkNotNull(
      store.saveCustomWheel(
        existingId = null,
        rawTitle = "Final Duel",
        rawSlices = listOf(
          WheelSliceDraft("Alpha"),
          WheelSliceDraft("Beta")
        )
      )
    )
    store.setEliminationEnabled(twoOptionWheel.id, true)
    store.setActiveModeId(twoOptionWheel.id)
    compose.waitForIdle()

    val decideBoundsBefore = compose.onNodeWithTag("decide-button").getUnclippedBoundsInRoot()

    // Spin 1 -> 1 / 2 left: primary CTA & widgets truthfully morph to "The winner is…" with 0px shift!
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(1, store.readActiveState(twoOptionWheel.id).rollCount)
    assertEquals(1, store.readEliminatedKeys(twoOptionWheel.id).size)
    assertFalse(store.isEliminationRoundComplete(twoOptionWheel))
    compose.onNodeWithTag("decide-button").assertTextContains("The winner is…")
    val pickLastBounds = compose.onNodeWithTag("decide-button").getUnclippedBoundsInRoot()
    assertTrue(
      "Primary CTA must not shift when morphing Decide! -> The winner is… ($decideBoundsBefore vs $pickLastBounds)",
      abs(decideBoundsBefore.top.value - pickLastBounds.top.value) <= 1f &&
          abs(decideBoundsBefore.bottom.value - pickLastBounds.bottom.value) <= 1f
    )
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val context: Context = compose.activity.localizedAppContext()
      val state = store.readActiveState(twoOptionWheel.id)
      val oneElim = store.readEliminatedKeys(twoOptionWheel.id)
      val wideFinalPick = DecisionAppWidgetProvider
        .buildTierViews(
          context,
          708,
          state,
          SizeTier.WIDE,
          activePreset = twoOptionWheel,
          eliminationEnabled = true,
          eliminatedKeys = oneElim
        )
        .apply(context, FrameLayout(context))
      assertEquals(
        "The winner is…",
        wideFinalPick.findViewById<TextView>(R.id.widget_decide_button).text.toString()
      )
    }

    // Spin 2 ("The winner is…" Curtain Close -> Crowned Bloom) -> 0 / 2 left, locked on sole winner!
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(2, store.readActiveState(twoOptionWheel.id).rollCount)
    assertEquals(2, store.readEliminatedKeys(twoOptionWheel.id).size)
    assertTrue(store.isEliminationRoundComplete(twoOptionWheel))

    // Stage caption switches to "Round complete" and berry Decide! button morphs to "Restore" with 0px shift.
    compose.onNodeWithTag("wheel-stage-caption").assertTextContains("Round complete")
    compose.onNodeWithTag("decide-button").assertTextContains("Restore")
    val decideBoundsAfter = compose.onNodeWithTag("decide-button").getUnclippedBoundsInRoot()
    assertTrue(
      "Primary CTA must not shift when morphing Decide! -> Restore ($decideBoundsBefore vs $decideBoundsAfter)",
      abs(decideBoundsBefore.top.value - decideBoundsAfter.top.value) <= 1f &&
          abs(decideBoundsBefore.bottom.value - decideBoundsAfter.bottom.value) <= 1f
    )

    // Tapping the locked wheel must NOT auto-reset or spin.
    compose.onNodeWithTag("answer-wheel").performClick()
    compose.waitForIdle()
    assertEquals(2, store.readActiveState(twoOptionWheel.id).rollCount)
    assertEquals(2, store.readEliminatedKeys(twoOptionWheel.id).size)

    // Headless surfaces must NOT auto-reset at 0/2 left, and must expose Restore actions cleanly.
    val beforeHeadlessRoll = store.readActiveState(twoOptionWheel.id)
    val afterBlockedRoll = store.rollActivePreset()
    assertEquals(beforeHeadlessRoll.rollCount, afterBlockedRoll.rollCount)
    assertEquals(2, store.readEliminatedKeys(twoOptionWheel.id).size)

    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val context: Context = compose.activity.localizedAppContext()
      val state = store.readActiveState(twoOptionWheel.id)
      val allElimKeys = store.readEliminatedKeys(twoOptionWheel.id)
      val tileDone = DecisionTileService.resolveTilePresentation(
        context,
        state,
        "",
        twoOptionWheel,
        eliminationEnabled = true,
        eliminatedKeys = allElimKeys
      )
      assertEquals("Tap to restore", tileDone.subtitle)

      val wideDone = DecisionAppWidgetProvider
        .buildTierViews(
          context,
          705,
          state,
          SizeTier.WIDE,
          activePreset = twoOptionWheel,
          eliminationEnabled = true,
          eliminatedKeys = allElimKeys
        )
        .apply(context, FrameLayout(context))
      assertEquals(
        "Restore",
        wideDone.findViewById<TextView>(R.id.widget_decide_button).text.toString()
      )

      val mediumDone = DecisionAppWidgetProvider
        .buildTierViews(
          context,
          706,
          state,
          SizeTier.MEDIUM,
          activePreset = twoOptionWheel,
          eliminationEnabled = true,
          eliminatedKeys = allElimKeys
        )
        .apply(context, FrameLayout(context))
      assertEquals(
        "Restore",
        mediumDone.findViewById<TextView>(R.id.widget_decide_button).text.toString()
      )

      val compactDone = DecisionAppWidgetProvider
        .buildTierViews(
          context,
          707,
          state,
          SizeTier.COMPACT,
          activePreset = twoOptionWheel,
          eliminationEnabled = true,
          eliminatedKeys = allElimKeys
        )
        .apply(context, FrameLayout(context))
      assertEquals(
        "0/2",
        compactDone.findViewById<TextView>(R.id.widget_roll_badge).text.toString()
      )
    }

    // Tapping the morphed primary "Restore" button restores slices WITHOUT auto-spinning!
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertTrue(store.readEliminatedKeys(twoOptionWheel.id).isEmpty())
    assertEquals(2, store.readActiveState(twoOptionWheel.id).rollCount)
    compose.onNodeWithTag("decide-button").assertTextContains("Decide!")

    // The next deliberate tap spins cleanly again!
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(3, store.readActiveState(twoOptionWheel.id).rollCount)
    assertEquals(1, store.readEliminatedKeys(twoOptionWheel.id).size)

    // Resetting tally also clears eliminated keys so state never desyncs.
    store.resetActiveMode(twoOptionWheel.id)
    assertTrue(store.readEliminatedKeys(twoOptionWheel.id).isEmpty())
  }
}
