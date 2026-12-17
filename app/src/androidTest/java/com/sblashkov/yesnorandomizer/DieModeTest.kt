package com.sblashkov.yesnorandomizer

import android.content.Context
import android.os.Handler
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.mode.MAX_CUSTOM_DICE
import com.sblashkov.yesnorandomizer.mode.MODE_CLASSIC_D6
import com.sblashkov.yesnorandomizer.mode.MODE_YES_NO_MAYBE
import com.sblashkov.yesnorandomizer.ui.DiceLabels
import com.sblashkov.yesnorandomizer.ui.DiceTextureView
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider.SizeTier
import com.sblashkov.yesnorandomizer.widget.DecisionTileService
import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class DieModeTest {
  @get:Rule(order = 0)
  internal val cleanPrefs = CleanDecisionPrefsRule()

  @get:Rule(order = 1)
  val compose = createAndroidComposeRule<MainActivity>()

  private fun Any.field(name: String): Any =
    javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this)!!

  private fun findDiceView(): DiceTextureView {
    var found: DiceTextureView? = null
    fun visit(view: View) {
      if (view is DiceTextureView) found = view
      if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
    }
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      visit(compose.activity.window.decorView)
    }
    return checkNotNull(found)
  }

  private fun glLabels(view: DiceTextureView): DiceLabels {
    val result = AtomicReference<DiceLabels>()
    val done = CountDownLatch(1)
    assertTrue((view.field("handler") as Handler).post {
      try {
        val cube = view.field("renderer").field("cube")
        result.set(cube.field("labels") as DiceLabels)
      } finally {
        done.countDown()
      }
    })
    assertTrue(done.await(5, TimeUnit.SECONDS))
    return checkNotNull(result.get())
  }

  @Test
  fun presetIsStartAlignedBesideSettingsAndBuiltInDiceKeepSeparateTallies() {
    compose.waitForIdle()
    val switcherBounds =
      compose.onNodeWithTag("tool-mode-switcher").assertIsDisplayed().getUnclippedBoundsInRoot()
    val historyBounds =
      compose.onNodeWithTag("decision-history").assertIsDisplayed().getUnclippedBoundsInRoot()
    val settingsBounds = compose.onNodeWithTag("settings-button").getUnclippedBoundsInRoot()
    val modeBounds =
      compose.onNodeWithTag("die-mode-button").assertIsDisplayed().getUnclippedBoundsInRoot()
    val diceBounds =
      compose.onNodeWithTag("answer-dice").assertIsDisplayed().getUnclippedBoundsInRoot()
    compose.onNodeWithTag("language-picker").assertDoesNotExist()

    assertTrue(
      "Top bar must order Switcher, Preset pill, History, and Settings without overlap " +
          "($switcherBounds vs $modeBounds vs $historyBounds vs $settingsBounds)",
      switcherBounds.right <= modeBounds.left + 1.dpValue &&
          modeBounds.right <= historyBounds.left + 1.dpValue &&
          historyBounds.right <= settingsBounds.left + 1.dpValue
    )
    assertTrue(
      "Preset pill must sit cleanly above the die ($modeBounds vs $diceBounds)",
      modeBounds.bottom <= diceBounds.top + 1.dpValue
    )

    // Roll once in default Yes / No mode -> tally #1
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)
    assertEquals(1, store.readActiveState(MODE_YES_NO).rollCount)

    // Switch to Yes / No / Maybe -> isolated mode starts at 0 rolls and updates GL atlas to 6 customFaces
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("die-mode-dialog").assertIsDisplayed()
    compose.onNodeWithTag("select-die-$MODE_YES_NO_MAYBE").performClick()
    compose.waitForIdle()

    assertEquals(MODE_YES_NO_MAYBE, store.activeModeId())
    assertEquals(0, store.readActiveState(MODE_YES_NO_MAYBE).rollCount)
    compose.waitUntil(5_000) { glLabels(findDiceView()).customFaces.size == 6 }

    // Switch to Classic 1–6 Die and roll -> renders authentic 1..6 dotted pips on GL atlas
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("edit-die-$MODE_YES_NO").assertDoesNotExist()
    compose.onNodeWithTag("edit-die-$MODE_YES_NO_MAYBE").assertDoesNotExist()
    compose.onNodeWithTag("edit-die-$MODE_CLASSIC_D6").assertDoesNotExist()
    compose.onNodeWithTag("select-die-$MODE_CLASSIC_D6").performClick()
    compose.waitForIdle()
    compose.waitUntil(5_000) {
      glLabels(findDiceView()).customFaces.map { it.pipCount } == listOf(1, 6, 2, 5, 3, 4)
    }

    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()

    val landedPip = compose.onNodeWithTag("answer-dice")
      .fetchSemanticsNode()
      .config[SemanticsProperties.StateDescription]
    assertTrue(
      "Expected 1..6 pip answer, got $landedPip",
      landedPip in setOf("1", "2", "3", "4", "5", "6")
    )
    compose.onNodeWithTag("decision-tally-text").performScrollTo().performClick()
    compose.onNodeWithTag("roll-tally-total").assertTextContains("1 roll")
    compose.onNodeWithTag("roll-tally-close").performScrollTo().performClick()

    // Verify 4x2 Wide Widget and Quick Settings presentation reflect the active 1–6 Die roll
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val context: Context = compose.activity.localizedAppContext()
      val state = store.readActiveState()
      val wideRoot = DecisionAppWidgetProvider
        .buildTierViews(context, 701, state, SizeTier.WIDE, showTallyChips = true)
        .apply(context, FrameLayout(context))
      assertEquals(
        context.getString(R.string.die_preset_classic_d6),
        wideRoot.findViewById<TextView>(R.id.widget_mode_title).text.toString()
      )
      assertEquals(
        "1 roll ▾",
        wideRoot.findViewById<TextView>(R.id.widget_tally_text).text.toString()
      )

      (val isActive, val iconAnswerText, val subtitle) = DecisionTileService.resolveTilePresentation(
        context,
        state,
        ""
      )
      assertTrue(isActive)
      assertEquals(landedPip, iconAnswerText)
      assertEquals("1 roll", subtitle)
    }

    // Switching back to Yes / No restores its untouched #1 roll count and standard Yes/No GL atlas
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("select-die-$MODE_YES_NO").performClick()
    compose.waitForIdle()
    assertEquals(1, store.readActiveState(MODE_YES_NO).rollCount)
    compose.waitUntil(5_000) { glLabels(findDiceView()).customFaces.isEmpty() }
  }

  @Test
  fun creatingWeightedCustomDieUpdates3dCubeRollsAndDeletesCleanlyBackToYesNo() {
    compose.waitForIdle()
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("new-custom-die-button").performScrollTo().performClick()
    compose.onNodeWithTag("die-editor-screen").assertIsDisplayed()

    compose.onNodeWithTag("die-name-input").performTextInput("Lunch")
    compose.onNodeWithTag("die-option-input-0").performTextInput("Pizza")
    compose.onNodeWithTag("die-weight-0-4").performScrollTo().performClick()
    compose.onNodeWithTag("die-option-input-1").performScrollTo().performTextInput("Sushi")
    compose.onNodeWithTag("die-add-option-button").performScrollTo().performClick()
    compose.onNodeWithTag("die-option-input-2").performScrollTo().performTextInput("Tacos")
    compose.onNodeWithTag("die-editor-save").performClick()
    compose.waitForIdle()

    val store = QuickDecisionStore(compose.activity)
    (val id, val title) = store.readActivePreset(compose.activity)
    assertEquals("Lunch", title)
    compose.onNodeWithTag("die-mode-button").assertTextContains("Lunch")

    // Verify 6 physical OpenGL faces distribute 4x Pizza, 1x Sushi, 1x Tacos
    compose.waitUntil(5_000) {
      val faces = glLabels(findDiceView()).customFaces
      faces.size == 6 && faces.count { it.label == "Pizza" } == 4
    }
    val glFaceCounts = glLabels(findDiceView()).customFaces.groupingBy { it.label }.eachCount()
    assertEquals(mapOf("Pizza" to 4, "Sushi" to 1, "Tacos" to 1), glFaceCounts)

    // Roll in-app and verify custom answer commits across App, Widget, and Quick Settings
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()

    val landed = compose.onNodeWithTag("answer-dice")
      .fetchSemanticsNode()
      .config[SemanticsProperties.StateDescription]
    assertTrue(
      "Expected custom lunch option, got $landed",
      landed in setOf("Pizza", "Sushi", "Tacos")
    )
    assertEquals(1, store.readActiveState(id).rollCount)

    // Delete the custom die (with confirmation) -> falls back cleanly to Yes / No
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("delete-die-$id").performScrollTo().performClick()
    compose.onNodeWithTag("delete-die-confirm").assertIsDisplayed().performClick()
    compose.onNodeWithTag("die-mode-close").performClick()
    compose.waitForIdle()

    assertEquals(MODE_YES_NO, store.activeModeId())
    compose.onNodeWithTag("die-mode-button")
      .assertTextContains(compose.activity.getString(R.string.die_preset_yes_no))
  }

  @Test
  fun dieEditorRestoresDraftAndConfirmsBeforeDiscardingIt() {
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("new-custom-die-button").performScrollTo().performClick()
    compose.onNodeWithTag("die-name-input").performTextInput("Weekend")
    compose.onNodeWithTag("die-option-input-0").performScrollTo().performTextInput("Walk")
    compose.onNodeWithTag("die-weight-0-3").performScrollTo().performClick()

    compose.activityRule.scenario.recreate()
    compose.onNodeWithTag("die-editor-screen").assertIsDisplayed()
    compose.onNodeWithTag("die-name-input").performScrollTo()
      .assertTextContains("Weekend")
    compose.onNodeWithTag("die-option-input-0").performScrollTo()
      .assertTextContains("Walk")
    compose.onNodeWithTag("die-weight-0-3").performScrollTo().assertIsSelected()

    compose.onNodeWithTag("die-editor-cancel").performClick()
    compose.onNodeWithTag("die-discard-confirm").assertIsDisplayed().performClick()
    compose.onNodeWithTag("die-mode-dialog").assertIsDisplayed()
    assertEquals(MODE_YES_NO, QuickDecisionStore(compose.activity).activeModeId())
  }

  @Test
  fun dieEditorEnforcesSixFaceDivisorsHidesImpossibleChipsAndShowsLive3dPreview() {
    compose.waitForIdle()
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("new-custom-die-button").performScrollTo().performClick()
    compose.onNodeWithTag("die-editor-screen").assertIsDisplayed()
    compose.onNodeWithTag("die-preview-cube").assertIsDisplayed()
    compose.onNodeWithTag("die-weights-status").assertTextContains("6/6", substring = true)

    // 2 options: 1x + 1x (sum=2 -> 3+3 faces, 50% each) is valid once labeled
    compose.onNodeWithTag("die-option-input-0").performScrollTo().performTextInput("Coffee")
    compose.onNodeWithTag("die-option-input-1").performScrollTo().performTextInput("Tea")
    compose.onNodeWithTag("die-option-share-0").assertTextEquals("50%")
    compose.onNodeWithTag("die-editor-save").assertIsEnabled()

    // Tapping 3x on option 0 makes 3+1=4 (invalid on a 6-face cube) -> disables Save with guidance
    compose.onNodeWithTag("die-weight-0-3").performScrollTo().performClick()
    compose.onNodeWithTag("die-weights-status").assertTextContains("4/6", substring = true)
    compose.onNodeWithTag("die-editor-save").assertIsNotEnabled()

    // Adding a 3rd option hides impossible 5x chip (max=4 for 3 options), sum=3+1+1=5 -> still invalid
    compose.onNodeWithTag("die-add-option-button").performScrollTo().performClick()
    compose.onNodeWithTag("die-weight-0-5").assertDoesNotExist()
    compose.onNodeWithTag("die-option-input-2").performScrollTo().performTextInput("Matcha")
    compose.onNodeWithTag("die-weights-status").assertTextContains("5/6", substring = true)
    compose.onNodeWithTag("die-editor-save").assertIsNotEnabled()

    // Raising option 1 to 2x reaches 3+2+1=6 -> valid (50% / 33% / 17%) and re-enables Save!
    compose.onNodeWithTag("die-weight-1-2").performScrollTo().performClick()
    compose.onNodeWithTag("die-weights-status").assertTextContains("6/6", substring = true)
    compose.onNodeWithTag("die-option-share-0").assertTextEquals("50%")
    compose.onNodeWithTag("die-option-share-1").assertTextEquals("33%")
    compose.onNodeWithTag("die-option-share-2").assertTextEquals("17%")
    compose.onNodeWithTag("die-editor-save").assertIsEnabled()

    // Store also rejects invalid totals directly
    val store = QuickDecisionStore(compose.activity)
    assertNull(
      store.saveCustomPreset(
        existingId = null,
        rawTitle = "Invalid Four",
        rawOptions = listOf("A" to 1, "B" to 1, "C" to 1, "D" to 1)
      )
    )
  }

  @Test
  fun customDiceCapEnforcesLimitShowsCounterAndReEnablesAfterDelete() {
    compose.waitForIdle()
    val store = QuickDecisionStore(compose.activity)

    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("custom-dice-count").performScrollTo()
      .assertTextEquals("0/$MAX_CUSTOM_DICE")
    compose.onNodeWithTag("new-custom-die-button").performScrollTo().assertIsEnabled()
    compose.onNodeWithTag("custom-dice-limit-note").assertDoesNotExist()
    compose.onNodeWithTag("die-mode-close").performClick()

    // Seed up to the cap; 4th new die is rejected while editing an existing die still succeeds.
    val created = (1..MAX_CUSTOM_DICE).map { index ->
      val preset = store.saveCustomPreset(
        existingId = null,
        rawTitle = "Custom $index",
        rawOptions = listOf("A" to 1, "B" to 1)
      )
      assertNotNull(preset)
      preset!!
    }
    assertNull(
      store.saveCustomPreset(
        existingId = null,
        rawTitle = "Overflow",
        rawOptions = listOf("A" to 1, "B" to 1)
      )
    )
    assertNotNull(
      store.saveCustomPreset(
        existingId = created.first().id,
        rawTitle = "Custom 1 Edited",
        rawOptions = listOf("A" to 2, "B" to 1)
      )
    )

    compose.activityRule.scenario.recreate()
    compose.onNodeWithTag("die-mode-button").performClick()
    compose.onNodeWithTag("custom-dice-count").performScrollTo()
      .assertTextEquals("$MAX_CUSTOM_DICE/$MAX_CUSTOM_DICE")
    compose.onNodeWithTag("new-custom-die-button").performScrollTo().assertIsNotEnabled()
    compose.onNodeWithTag("custom-dice-limit-note").performScrollTo().assertIsDisplayed()

    // Deleting one custom die frees a slot and hides the limit explainer.
    compose.onNodeWithTag("delete-die-${created.last().id}").performScrollTo().performClick()
    compose.onNodeWithTag("delete-die-confirm").assertIsDisplayed().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("custom-dice-count").performScrollTo()
      .assertTextEquals("${MAX_CUSTOM_DICE - 1}/$MAX_CUSTOM_DICE")
    compose.onNodeWithTag("new-custom-die-button").performScrollTo().assertIsEnabled()
    compose.onNodeWithTag("custom-dice-limit-note").assertDoesNotExist()
  }

  private val Int.dpValue
    get() = androidx.compose.ui.unit.Dp(this.toFloat())
}
