package com.sblashkov.yesnorandomizer

import android.app.UiModeManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.widget.OUTCOME_NO
import com.sblashkov.yesnorandomizer.widget.OUTCOME_YES
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DecisionContinuityTest {
  @get:Rule(order = 0)
  internal val cleanPrefs = CleanDecisionPrefsRule()

  @get:Rule(order = 1)
  val compose = createAndroidComposeRule<MainActivity>()
  private val question = "Should I take a walk?"

  private fun roll(text: String = question): Boolean {
    compose.onNode(hasSetTextAction()).performTextInput(text)
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    return answer() == compose.activity.getString(R.string.yes_value)
  }

  private fun answer() = compose.onNodeWithTag("answer-dice").fetchSemanticsNode()
    .config[SemanticsProperties.StateDescription]

  private fun assertDecision(isYes: Boolean, expectedQuestion: String = question) {
    assertEquals(
      expectedQuestion,
      compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        .config[SemanticsProperties.EditableText].text
    )
    assertEquals(
      compose.activity.getString(if (isYes) R.string.yes_value else R.string.no_value),
      answer()
    )
    compose.onNodeWithTag("decide-button").assertIsEnabled()
    assertFloatAction()
  }

  private fun assertFloatAction() {
    val pin = compose.onNodeWithTag("pin-answer")
    if (Build.VERSION.SDK_INT >= 26 &&
      compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    ) pin.assertIsEnabled() else pin.assertDoesNotExist()
  }

  @Test
  fun appStartsWithAnAnswerAndFloatActionOnSupportedDevices() {
    val initialAnswer = answer()
    assertTrue(
      "The initial die face must show Yes or No",
      initialAnswer == compose.activity.getString(R.string.yes_value) ||
          initialAnswer == compose.activity.getString(R.string.no_value)
    )
    assertFloatAction()
  }

  @Test
  fun initialRandomAnswerSurvivesActivityRecreation() {
    val initialAnswer = answer()
    compose.activityRule.scenario.recreate()
    compose.waitForIdle()
    assertEquals(initialAnswer, answer())
    assertFloatAction()
  }

  @Test
  fun questionAndAnswerSurviveActivityRecreation() {
    val isYes = roll()
    compose.activityRule.scenario.recreate()
    compose.waitForIdle()
    assertDecision(isYes)
  }

  @Test
  fun recreationDuringRollSettlesTheSelectedAnswer() {
    compose.onNode(hasSetTextAction()).performTextInput(question)
    // Commit the text input before freezing frames to hold the roll in flight.
    compose.waitForIdle()
    assertEquals(
      question,
      compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        .config[SemanticsProperties.EditableText].text
    )
    compose.mainClock.autoAdvance = false
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.mainClock.advanceTimeBy(100)
    compose.onNodeWithTag("decide-button").assertIsNotEnabled()
    val isYes = answer() == compose.activity.getString(R.string.yes_value)
    // Recreate the actual Android Activity; a frozen clock intentionally keeps
    // the original animation in flight until the Activity is destroyed.
    compose.activityRule.scenario.recreate()
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
    assertDecision(isYes)
    val store = QuickDecisionStore(compose.activity)
    assertEquals(1, store.readActiveState().rollCount)
    assertEquals(if (isYes) OUTCOME_YES else OUTCOME_NO, store.readActiveState().outcomeKey)
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag("decide-button").assertIsEnabled()
    assertEquals(2, store.readActiveState().rollCount)
  }

  @Test
  fun newerExternalDecisionSupersedesAnUnfinishedRoll() {
    val store = QuickDecisionStore(compose.activity)
    compose.mainClock.autoAdvance = false
    try {
      compose.onNodeWithTag("decide-button").performScrollTo().performClick()
      compose.mainClock.advanceTimeBy(100)
      compose.onNodeWithTag("decide-button").assertIsNotEnabled()
      val externalYes = answer() != compose.activity.getString(R.string.yes_value)
      compose.runOnUiThread { store.rollActiveMode { externalYes } }
      compose.mainClock.advanceTimeBy(4000)
      assertDecision(externalYes, expectedQuestion = "")
      assertEquals(1, store.readActiveState().rollCount)
    } finally {
      compose.mainClock.autoAdvance = true
    }
  }

  @Test
  fun unfinishedRollContinuesWhileSettingsIsOpen() {
    val store = QuickDecisionStore(compose.activity)
    compose.mainClock.autoAdvance = false
    try {
      compose.onNodeWithTag("decide-button").performScrollTo().performClick()
      compose.mainClock.advanceTimeBy(100)
      compose.onNodeWithTag("decide-button").assertIsNotEnabled()
      val isYes = answer() == compose.activity.getString(R.string.yes_value)

      compose.onNodeWithTag("settings-button").performClick()
      compose.mainClock.advanceTimeBy(100)
      compose.onNodeWithTag("settings-screen").assertIsDisplayed()
      assertEquals(0, store.readActiveState().rollCount)

      compose.mainClock.advanceTimeBy(4000)
      assertEquals(1, store.readActiveState().rollCount)
      compose.onNodeWithTag("settings-close").performClick()
      compose.mainClock.advanceTimeBy(100)
      assertDecision(isYes, expectedQuestion = "")
    } finally {
      compose.mainClock.autoAdvance = true
    }
  }

  @Test
  fun questionAndAnswerSurviveRotationInBothDirections() {
    val isYes = roll()
    val original = compose.activity.requestedOrientation
    try {
      for (orientation in listOf(
        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
      )) {
        compose.runOnIdle { compose.activity.requestedOrientation = orientation }
        compose.waitUntil(5_000) {
          val view = compose.activity.window.decorView
          (view.width > view.height) == (orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        }
        compose.waitForIdle()
        assertDecision(isYes)
      }
    } finally {
      compose.runOnIdle { compose.activity.requestedOrientation = original }
    }
  }

  @Test
  fun languageChangeTranslatesTheSameAnswerAndKeepsLanguageNeutralQuestion() {
    val neutralQuestion = "42?"
    val isYes = roll(neutralQuestion)
    try {
      compose.openAppLanguagePicker()
      compose.onNodeWithTag("language-list").performScrollToNode(hasText("🇪🇸 Español"))
      compose.onNode(hasText("🇪🇸 Español") and hasAnyAncestor(hasTestTag("language-list")))
        .performClick()
      compose.waitUntil(5_000) { compose.activity.getString(R.string.decide_button_text) == "¡Decidir!" }
      compose.onNodeWithTag("settings-close").performClick()
      compose.waitForIdle()
      assertDecision(isYes, neutralQuestion)
    } finally {
      compose.openAppLanguagePicker()
      compose.onNodeWithTag("language-list")
        .performScrollToNode(hasText("English (US)", substring = true))
      compose.onNode(
        hasText(
          "English (US)",
          substring = true
        ) and hasAnyAncestor(hasTestTag("language-list"))
      ).performClick()
      compose.waitUntil(5_000) { compose.activity.getString(R.string.decide_button_text) == "Decide!" }
      compose.onNodeWithTag("settings-close").performClick()
    }
    assertDecision(isYes, neutralQuestion)
  }

  @Test
  fun themeChangeKeepsQuestionAndAnswer() {
    assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
    val isYes = roll()
    val manager = compose.activity.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
    val original = when (manager.nightMode) {
      UiModeManager.MODE_NIGHT_YES -> "yes"
      UiModeManager.MODE_NIGHT_NO -> "no"
      UiModeManager.MODE_NIGHT_CUSTOM -> "custom"
      else -> "auto"
    }

    fun setNightMode(mode: String) {
      val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation
        .executeShellCommand("cmd uimode night $mode")
      val _ = ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }
    try {
      for (night in listOf("yes", "no")) {
        setNightMode(night)
        val expected = if (night == "yes") Configuration.UI_MODE_NIGHT_YES
        else Configuration.UI_MODE_NIGHT_NO
        compose.waitUntil(5_000) {
          compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == expected
        }
        compose.waitForIdle()
        assertDecision(isYes)
      }
    } finally {
      setNightMode(original)
    }
  }
}
