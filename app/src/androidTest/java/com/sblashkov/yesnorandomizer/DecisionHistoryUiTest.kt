package com.sblashkov.yesnorandomizer

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.history.ResultCard
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.history.displayLabel
import com.sblashkov.yesnorandomizer.translation.QuestionSnapshot
import com.sblashkov.yesnorandomizer.ui.ROLL_SPEED_PREF_KEY
import com.sblashkov.yesnorandomizer.ui.RollSpeed
import com.sblashkov.yesnorandomizer.ui.writeRollSpeed
import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DecisionHistoryUiTest {
  @get:Rule(order = 0)
  internal val cleanPrefs = CleanDecisionPrefsRule()

  @get:Rule(order = 1)
  val compose = createAndroidComposeRule<MainActivity>()

  private fun openHistory() {
    compose.onNodeWithTag("decision-history").performScrollTo().performClick()
    compose.onNodeWithTag("decision-history-screen").assertIsDisplayed()
    compose.onNodeWithTag("decide-button").assertDoesNotExist()
  }

  @Test
  fun completedRollKeepsTheQuestionItStartedWithAndHistoryCanBeFavoritedRerolledAndCleared() {
    val question = "Coffee today? ☕"
    val nextQuestion = "Tea instead?"
    val history = DecisionHistoryStore(compose.activity)
    val decisions = QuickDecisionStore(compose.activity)
    openHistory()
    compose.onNodeWithText(compose.activity.getString(R.string.history_empty)).assertIsDisplayed()
    compose.onNodeWithTag("history-close").performClick()
    assertTrue(history.read().recent.isEmpty())

    compose.onNode(hasSetTextAction()).performTextReplacement(question)
    compose.waitForIdle()
    compose.mainClock.autoAdvance = false
    try {
      compose.onNodeWithTag("decide-button").performScrollTo().performClick()
      compose.mainClock.advanceTimeBy(80)
      compose.onNode(hasSetTextAction()).performTextReplacement(nextQuestion)
      compose.mainClock.advanceTimeBy(4000)
    } finally {
      compose.mainClock.autoAdvance = true
    }

    val first = history.read().recent.single()
    assertEquals(question, first.question)
    assertEquals(nextQuestion, decisions.readSharedQuestion())
    assertEquals(RollMethod.RANDOM, first.method)

    openHistory()
    compose.onNodeWithText(question).assertIsDisplayed()
    compose.onNodeWithTag("history-entry-menu").performClick()
    compose.onNodeWithText(compose.activity.getString(R.string.history_share)).assertIsDisplayed()
    compose.onNodeWithTag("history-favorite-action").performClick()
    compose.onNodeWithTag("history-favorites-tab").performClick()
    compose.onNodeWithText(question).assertIsDisplayed()
    assertEquals(listOf(first), history.read().favorites)
    compose.activityRule.scenario.recreate()
    compose.onNodeWithTag("decision-history-screen").assertIsDisplayed()
    compose.onNodeWithTag("history-favorites-tab").assertIsSelected()
    compose.onNodeWithText(question).assertIsDisplayed()
    compose.onNodeWithTag("history-entry-menu").performClick()
    compose.onNodeWithTag("history-reroll-action").performClick()
    compose.waitForIdle()
    compose.waitUntil(5000) { history.read().recent.size == 2 }
    assertEquals(question, decisions.readSharedQuestion())
    assertNotEquals(first.id, history.read().recent.first().id)

    openHistory()
    compose.onNodeWithTag("history-stats-toggle").performClick()
    compose.onNodeWithTag("history-stats").assertIsDisplayed()
    compose.onNodeWithTag("history-clear").performClick()
    compose.onNodeWithTag("history-confirm-clear").performClick()
    assertTrue(history.read().recent.isEmpty())
    assertTrue(history.read().favorites.isEmpty())
    compose.onAllNodesWithTag("history-entry").assertCountEquals(0)
    compose.onNodeWithTag("history-clear").assertDoesNotExist()
    assertEquals(2, decisions.readActiveState().rollCount)
    assertEquals(question, decisions.readSharedQuestion())
  }

  @Test
  fun historyShowsARollThatFinishesWhileTheScreenIsOpen() {
    val prefs = compose.activity.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
    val previousSpeed = prefs.getString(ROLL_SPEED_PREF_KEY, null)
    try {
      prefs.writeRollSpeed(RollSpeed.CLASSIC)
      compose.activityRule.scenario.recreate()
      val decide = compose.onNodeWithTag("decide-button").performScrollTo()
      compose.mainClock.autoAdvance = false
      decide.performClick()
      compose.mainClock.advanceTimeBy(100)
      compose.onNodeWithTag("decision-history").performSemanticsAction(SemanticsActions.OnClick)
      compose.mainClock.advanceTimeBy(100)
      compose.onNodeWithTag("decision-history-screen").assertIsDisplayed()
      compose.onAllNodesWithTag("history-entry").assertCountEquals(0)
      compose.mainClock.advanceTimeBy(4000)
      compose.onAllNodesWithTag("history-entry").assertCountEquals(1)
    } finally {
      compose.mainClock.autoAdvance = true
      prefs.edit().putString(ROLL_SPEED_PREF_KEY, previousSpeed).apply()
    }
  }

  @Test
  fun swipeHistoryStaysOutOfRandomStatsAndRegeneratesAReadablePng() {
    val history = DecisionHistoryStore(compose.activity)
    val store = QuickDecisionStore(compose.activity)
    val original = "هل نطلب بيتزا؟ 🍕"
    compose.runOnIdle {
      store.writeQuestionSnapshot(QuestionSnapshot("Order pizza?", original, translated = true))
    }
    compose.waitForIdle()
    compose.onNodeWithTag("answer-dice").performScrollTo().performTouchInput { swipeRight() }
    compose.waitUntil(5000) { history.read().recent.isNotEmpty() }
    val recorded = history.read().recent.single()
    assertEquals(original, recorded.question)
    assertEquals(RollMethod.SWIPE, recorded.method)
    assertEquals(store.readActiveState().outcomeKey, recorded.outcome.key)
    assertEquals(0, history.read().statsFor(store.readActivePreset()).total)

    val intent = ResultCard.createShareIntent(compose.activity, recorded)
    assertEquals(Intent.ACTION_SEND, intent.action)
    assertEquals("image/png", intent.type)
    assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    val uri =
      checkNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
    assertEquals("${compose.activity.packageName}.result-cards", uri.authority)
    assertEquals(uri, intent.clipData!!.getItemAt(0).uri)
    assertTrue(intent.getStringExtra(Intent.EXTRA_TEXT)!!.contains(original))
    assertTrue(
      intent.getStringExtra(Intent.EXTRA_TEXT)!!
        .contains(recorded.outcome.displayLabel(compose.activity))
    )
    val bitmap = checkNotNull(compose.activity.contentResolver.openInputStream(uri))
      .use { checkNotNull(BitmapFactory.decodeStream(it)) }
    try {
      assertEquals(1080, bitmap.width)
      assertEquals(1080, bitmap.height)
      assertNotEquals(bitmap.getPixel(15, 15), bitmap.getPixel(540, 720))
    } finally {
      bitmap.recycle()
    }
  }

  @Test
  fun customHistorySurvivesPresetEditsAndRerollRestoresItsMode() {
    val history = DecisionHistoryStore(compose.activity)
    val store = QuickDecisionStore(compose.activity)
    val question = "Weekend plans?"
    val custom =
      checkNotNull(store.saveCustomPreset(null, "Weekend 🗓", listOf("Park" to 1, "Museum" to 1)))
    compose.runOnIdle {
      store.setActiveModeId(custom.id)
      store.writeSharedQuestion(question)
      store.rollActivePreset { 0 }
      store.saveCustomPreset(custom.id, "New title", listOf("Hike" to 1, "Museum" to 1))
      store.setActiveModeId(MODE_YES_NO)
    }
    openHistory()
    compose.onNodeWithText("Weekend 🗓", substring = true).assertIsDisplayed()
    compose.onNodeWithText("Park").assertIsDisplayed()
    compose.onNodeWithTag("history-entry-menu").performClick()
    compose.onNodeWithTag("history-reroll-action").performClick()
    compose.waitForIdle()
    compose.waitUntil(5000) { history.read().recent.size == 2 }
    assertEquals(custom.id, store.activeModeId())
    assertEquals(custom.id, history.read().recent.first().modeId)
    assertEquals("New title", history.read().recent.first().customModeTitle)
    assertEquals(question, history.read().recent.first().question)
  }
}
