package com.sblashkov.yesnorandomizer

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.core.content.IntentCompat
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.history.ResultCard
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.history.displayLabel
import com.sblashkov.yesnorandomizer.translation.QuestionSnapshot
import com.sblashkov.yesnorandomizer.ui.DiceColors
import com.sblashkov.yesnorandomizer.ui.DiceFace
import com.sblashkov.yesnorandomizer.ui.DiceLabels
import com.sblashkov.yesnorandomizer.ui.DiceSnapshot
import com.sblashkov.yesnorandomizer.ui.ROLL_SPEED_PREF_KEY
import com.sblashkov.yesnorandomizer.ui.RollSpeed
import com.sblashkov.yesnorandomizer.ui.writeRollSpeed
import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class DecisionHistoryUiTest {
  @get:Rule(order = 0)
  internal val cleanPrefs = CleanDecisionPrefsRule()

  @get:Rule(order = 1)
  val compose = createAndroidComposeRule<MainActivity>()

  private fun openHistory() {
    compose.onNodeWithTag("decision-history").performClick()
    compose.onNodeWithTag("decision-history-screen").assertIsDisplayed()
    compose.onNodeWithTag("decide-button").assertDoesNotExist()
  }

  private fun replaceQuestionAndDismissIme(text: String) {
    val field = compose.onNode(hasSetTextAction())
    field.performTextReplacement(text)
    field.performImeAction()
    compose.runOnIdle {
      val window = compose.activity.window
      WindowCompat.getInsetsController(window, window.decorView)
        .hide(WindowInsetsCompat.Type.ime())
    }
    compose.waitUntil(5000) {
      ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
        ?.isVisible(WindowInsetsCompat.Type.ime()) != true
    }
    compose.waitForIdle()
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

    replaceQuestionAndDismissIme(question)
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
    compose.onNodeWithTag("history-favorite-action").assertIsOff().performClick().assertIsOn()
    val favoritesTab = compose.onNodeWithTag("history-favorites-tab").performClick()
    compose.onNodeWithText(question).assertIsDisplayed()
    val tabsBottom = favoritesTab.getUnclippedBoundsInRoot().bottom
    val firstCardTop = compose.onNodeWithTag("history-entry").getUnclippedBoundsInRoot().top
    assertTrue(
      "The first favorite needs space below the tab divider",
      (firstCardTop - tabsBottom).value >= 7.9f
    )
    assertEquals(listOf(first), history.read().favorites)
    compose.activityRule.scenario.recreate()
    compose.onNodeWithTag("decision-history-screen").assertIsDisplayed()
    compose.onNodeWithTag("history-favorites-tab").assertIsSelected()
    compose.onNodeWithText(question).assertIsDisplayed()
    compose.onNodeWithTag("history-favorite-action").assertIsOn()
    compose.onNodeWithTag("history-share-action").assertIsDisplayed()
    compose.onNodeWithTag("history-reroll-action").assertIsDisplayed().performClick()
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
  @SdkSuppress(minSdkVersion = 26)
  fun mainShareSendsTheCompletedRollWithItsOriginalQuestion() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val chooser = AtomicReference<Intent>()
    val monitor = object : Instrumentation.ActivityMonitor() {
      override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
        if (intent.action != Intent.ACTION_CHOOSER) return null
        chooser.set(intent)
        return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
      }
    }
    instrumentation.addMonitor(monitor)
    try {
      val share = compose.onNodeWithTag("share-answer")
      share.assertIsNotEnabled()
      val original = "Coffee today?"
      replaceQuestionAndDismissIme(original)
      compose.onNodeWithTag("decide-button").performScrollTo().performClick()
      compose.waitForIdle()
      replaceQuestionAndDismissIme("Tea instead?")
      share.performScrollTo().performClick()
      compose.waitUntil(5000) { chooser.get() != null }

      val send = checkNotNull(
        IntentCompat.getParcelableExtra(chooser.get(), Intent.EXTRA_INTENT, Intent::class.java)
      )
      val entry = DecisionHistoryStore(compose.activity).read().recent.single()
      assertEquals(Intent.ACTION_SEND, send.action)
      assertEquals("image/png", send.type)
      assertEquals(
        listOf(original, entry.outcome.displayLabel(compose.activity)),
        send.getStringExtra(Intent.EXTRA_TEXT)!!.lines().take(2)
      )
      compose.onNodeWithTag("decision-history-screen").assertDoesNotExist()
    } finally {
      instrumentation.removeMonitor(monitor)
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

    val snapshot = ResultCard.historySnapshot(
      compose.activity, recorded, store.readActivePreset(), lightColorScheme()
    )
    val intent = ResultCard.createShareIntent(
      compose.activity, recorded.question, recorded.outcome, recorded.accent, snapshot
    )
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
  fun offscreenShareDieKeepsTheFaceColorAndTransparentCorners() {
    val context = compose.activity
    val colors = DiceColors.fromScheme(
      lightColorScheme(
        primary = Color(0xFF0060DD),
        tertiary = Color(0xFFDA2020)
      )
    )
    val snapshot = DiceSnapshot(colors, DiceLabels.from(context), DiceFace.BACK.orientation)
    val image = checkNotNull(snapshot.render(context))
    try {
      assertEquals(0, android.graphics.Color.alpha(image.getPixel(0, 0)))
      val pixels = IntArray(image.width * image.height)
      image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
      val redPixels = pixels.count { pixel ->
        val red = android.graphics.Color.red(pixel)
        android.graphics.Color.alpha(pixel) == 255 && red > 120 &&
            red > android.graphics.Color.blue(pixel) * 2
      }
      assertTrue(
        "The red result face must fill a substantial part of the rendered die",
        redPixels > pixels.size / 8
      )
    } finally {
      image.recycle()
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
    compose.onNodeWithTag("history-share-action").assertIsDisplayed()
    compose.onNodeWithTag("history-reroll-action").performClick()
    compose.waitForIdle()
    compose.waitUntil(5000) { history.read().recent.size == 2 }
    assertEquals(custom.id, store.activeModeId())
    assertEquals(custom.id, history.read().recent.first().modeId)
    assertEquals("New title", history.read().recent.first().customModeTitle)
    assertEquals(question, history.read().recent.first().question)
  }

  @Test
  fun resultCardMatchesLightAndDarkThemesAndAppLinkExcludesPrivacyPage() {
    val context = compose.activity
    val store = QuickDecisionStore(context)
    val history = DecisionHistoryStore(context)
    compose.runOnIdle {
      store.writeSharedQuestion("Should we watch a movie tonight or read a book instead?")
      store.rollActivePreset { 0 }
    }
    val recorded = history.read().recent.single()
    val preset = store.readActivePreset()

    fun renderLuminances(darkTheme: Boolean): Pair<Double, Double> {
      val scheme = if (darkTheme) darkColorScheme() else lightColorScheme()
      val snapshot = ResultCard.historySnapshot(context, recorded, preset, scheme)
      val intent = ResultCard.createShareIntent(
        context, recorded.question, recorded.outcome, recorded.accent, snapshot, darkTheme
      )
      val uri =
        checkNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
      val bitmap = checkNotNull(context.contentResolver.openInputStream(uri))
        .use { checkNotNull(BitmapFactory.decodeStream(it)) }
      return try {
        val bg = ColorUtils.calculateLuminance(bitmap.getPixel(15, 15))
        val card = ColorUtils.calculateLuminance(bitmap.getPixel(540, 720))
        bg to card
      } finally {
        bitmap.recycle()
      }
    }

    val [lightBg, lightCard] = renderLuminances(darkTheme = false)
    val [darkBg, darkCard] = renderLuminances(darkTheme = true)
    assertTrue("Light share card background should be light ($lightBg)", lightBg > 0.7)
    assertTrue("Light share question card should be light ($lightCard)", lightCard > 0.85)
    assertTrue("Dark share card background should be dark ($darkBg)", darkBg < 0.1)
    assertTrue("Dark share question card should be dark ($darkCard)", darkCard < 0.15)

    fun resolvesToMainActivity(url: String): Boolean {
      val intent = Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(context.packageName)
      val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.queryIntentActivities(intent, 0)
      }
      return activities.any { it.activityInfo.name == MainActivity::class.java.name }
    }

    assertTrue(resolvesToMainActivity("https://yesno.apps.marserlabs.com/"))
    assertFalse(resolvesToMainActivity("https://yesno.apps.marserlabs.com/privacy"))
  }
}
