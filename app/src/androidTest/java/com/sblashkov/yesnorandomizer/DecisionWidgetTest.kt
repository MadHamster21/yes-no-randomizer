package com.sblashkov.yesnorandomizer

import android.app.LocaleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.util.TypedValue
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.ViewFlipper
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.MODE_YES_NO_MAYBE
import com.sblashkov.yesnorandomizer.mode.OUTCOME_MAYBE
import com.sblashkov.yesnorandomizer.ui.theme.appColorScheme
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider.SizeTier
import com.sblashkov.yesnorandomizer.widget.DecisionTileService
import com.sblashkov.yesnorandomizer.widget.QuickDecisionEngine
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import com.sblashkov.yesnorandomizer.widget.WidgetQuestionActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class DecisionWidgetTest {
  @get:Rule
  val compose = createEmptyComposeRule()

  private val appContext: Context
    get() = ApplicationProvider.getApplicationContext()
  private var previousLocales = LocaleList.getEmptyLocaleList()

  @Before
  fun clearPrefs() {
    if (Build.VERSION.SDK_INT >= 33) {
      val manager = appContext.getSystemService(LocaleManager::class.java)
      previousLocales = manager.applicationLocales
      manager.applicationLocales = LocaleList.getEmptyLocaleList()
    }
    appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    appContext.getSharedPreferences(QuickDecisionStore.WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
      .edit().clear().commit()
    DecisionHistoryStore(appContext).clear()
  }

  @After
  fun restorePrefs() {
    if (Build.VERSION.SDK_INT >= 33) {
      appContext.getSystemService(LocaleManager::class.java).applicationLocales = previousLocales
    }
    appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    appContext.getSharedPreferences(QuickDecisionStore.WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
      .edit().clear().commit()
  }

  @Test
  fun upgradingUsesTheLargestLegacyTallyOnlyOnceAndKeepsTheQuestion() {
    val store = QuickDecisionStore(appContext)
    store.writeSharedQuestion("Take the train?")
    val prefs =
      appContext.getSharedPreferences(QuickDecisionStore.WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit()
      .putInt("widget_16_rolls", 2)
      .putInt("qs_tile_rolls", 5)
      .putInt("qs_tile_yes", 3)
      .putInt("qs_tile_no", 2)
      .putString("qs_tile_outcome", "no")
      .apply()
    (val outcomeKey, val rollCount, val yesCount, val noCount) = store.readActiveState()
    assertEquals(5, rollCount)
    assertEquals(3, yesCount)
    assertEquals(2, noCount)
    assertEquals("no", outcomeKey)
    assertFalse(prefs.contains("qs_tile_rolls"))
    assertFalse(prefs.contains("widget_16_rolls"))
    store.resetActiveMode()
    assertEquals(0, QuickDecisionStore(appContext).readActiveState().rollCount)
    assertEquals("Take the train?", store.readSharedQuestion())
  }

  @Test
  fun widgetRollAndTallyPendingIntentsShareTheResultAndHistory() {
    val provider = ComponentName(appContext, DecisionAppWidgetProvider::class.java)
    assertFalse(appContext.packageManager.getReceiverInfo(provider, 0).exported)
    val store = QuickDecisionStore(appContext)
    fun clickWidget(id: Int, tier: SizeTier = SizeTier.WIDE) {
      InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val context = appContext.localizedAppContext()
        val widget = DecisionAppWidgetProvider.buildTierViews(
          context,
          331,
          store.readActiveState(),
          tier
        )
          .apply(context, FrameLayout(context))
        assertTrue(widget.findViewById<View>(id).performClick())
      }
    }
    ActivityScenario.launch(MainActivity::class.java).use {
      clickWidget(R.id.widget_decide_button)
      compose.waitUntil(5000) { store.readActiveState().rollCount == 1 }
      val recorded = DecisionHistoryStore(appContext).read().recent.single()
      assertEquals(store.readActiveState().outcomeKey, recorded.outcome.key)
      clickWidget(R.id.widget_tally_row)
      compose.onNodeWithTag("roll-tally-total").assertTextContains("1 roll")
      compose.onNodeWithTag("decision-tally-reset").performScrollTo().performClick()
      compose.onNodeWithTag("decision-tally-reset-cancel").performClick()
      compose.onNodeWithTag("roll-tally-total").assertTextContains("1 roll")
      assertEquals(1, store.readActiveState().rollCount)
      compose.onNodeWithTag("decision-tally-reset").performScrollTo().performClick()
      compose.onNodeWithTag("decision-tally-reset-confirm").performClick()
      compose.waitUntil(5000) { store.readActiveState().rollCount == 0 }
      assertEquals(listOf(recorded), DecisionHistoryStore(appContext).read().recent)
      compose.onNodeWithTag("roll-tally-close").performClick()
      clickWidget(android.R.id.background, SizeTier.ROW)
      compose.waitUntil(5000) { store.readActiveState().rollCount == 1 }
    }
  }

  @Test
  fun allFourTiersInflateReapplyAndAnimateFlipperAcrossRepeatedYesRolls() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val localized = appContext.localizedAppContext()
      val host = FrameLayout(localized)

      for (tier in SizeTier.entries) {
        var state = QuickDecisionState()
        val initialRv = DecisionAppWidgetProvider.buildTierViews(localized, 101, state, tier)
        val root = initialRv.apply(localized, host)
        host.removeAllViews()
        host.addView(root)

        val flipper = root.findViewById<ViewFlipper>(R.id.widget_answer_flipper)
        assertNotNull("Missing ViewFlipper in $tier", flipper)
        assertNotNull("Missing inAnimation in $tier", flipper.inAnimation)
        assertNotNull("Missing outAnimation in $tier", flipper.outAnimation)
        assertEquals(0, flipper.displayedChild)
        assertEquals("?", root.findViewById<TextView>(R.id.widget_answer_slot_0).text.toString())

        // Roll #1: YES -> switches displayedChild 0 -> 1 on live view via reapply()
        state = QuickDecisionEngine.rollNext(state) { true }
        DecisionAppWidgetProvider.buildTierViews(localized, 101, state, tier)
          .reapply(localized, root)
        assertEquals(1, flipper.displayedChild)
        assertEquals("YES", root.findViewById<TextView>(R.id.widget_answer_slot_1).text.toString())
        assertEquals("?", root.findViewById<TextView>(R.id.widget_answer_slot_0).text.toString())

        // Roll #2: YES again -> switches displayedChild 1 -> 0 while keeping YES in both slots
        state = QuickDecisionEngine.rollNext(state) { true }
        DecisionAppWidgetProvider.buildTierViews(localized, 101, state, tier)
          .reapply(localized, root)
        assertEquals(0, flipper.displayedChild)
        assertEquals("YES", root.findViewById<TextView>(R.id.widget_answer_slot_0).text.toString())
        assertEquals("YES", root.findViewById<TextView>(R.id.widget_answer_slot_1).text.toString())

        if (tier == SizeTier.WIDE) {
          val tally = root.findViewById<TextView>(R.id.widget_tally_text)
          val summary = root.findViewById<View>(R.id.widget_tally_row)
          assertEquals("2 rolls ▾", tally.text.toString())
          assertTrue(summary.hasOnClickListeners())

          state = QuickDecisionEngine.reset(state)
          DecisionAppWidgetProvider.buildTierViews(localized, 101, state, tier)
            .reapply(localized, root)
          assertEquals(localized.getString(R.string.widget_idle_hint), tally.text.toString())
          assertEquals("?", root.findViewById<TextView>(R.id.widget_answer_slot_1).text.toString())
        }
      }
    }
  }

  @Test
  fun cachedWidgetViewsUseTheHostThemeWhenInflated() {
    fun themedContext(nightMode: Int): Context = appContext.createConfigurationContext(
      Configuration(appContext.resources.configuration).apply {
        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
      }
    )

    val light = themedContext(Configuration.UI_MODE_NIGHT_NO)
    val dark = themedContext(Configuration.UI_MODE_NIGHT_YES)
    for ((darkTheme, host) in listOf(false to light, true to dark)) {
      val container = host.getColor(R.color.decide_button_container)
      val content = host.getColor(R.color.decide_button_content)
      val scheme = appColorScheme(darkTheme)
      assertTrue("Decide label contrast", ColorUtils.calculateContrast(content, container) >= 4.5)
      assertTrue("Decide uses a dedicated accent", DiePaletteSlot.entries.none {
        it.swatchColor(scheme).toArgb() == container
      })
    }
    val first = QuickDecisionEngine.rollNext(QuickDecisionState()) { true }
    val state = QuickDecisionEngine.rollNext(first) { false }
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      for (tier in SizeTier.entries) {
        val views = DecisionAppWidgetProvider.buildTierViews(light, 101, state, tier, "Try again?")
        for (host in listOf(light, dark)) {
          val root = views.apply(host, FrameLayout(host))
          val answer = root.findViewById<TextView>(R.id.widget_answer_slot_0)
          val previous = root.findViewById<TextView>(R.id.widget_answer_slot_1)
          val answerColor = if (modern) R.color.widget_no_text else R.color.widget_neutral_text
          val previousColor = if (modern) R.color.widget_yes_text else R.color.widget_neutral_text
          assertEquals("$tier answer", host.getColor(answerColor), answer.currentTextColor)
          assertEquals(
            "$tier previous answer",
            host.getColor(previousColor),
            previous.currentTextColor
          )
          val questionId = when (tier) {
            SizeTier.MEDIUM -> R.id.widget_mode_title
            SizeTier.WIDE -> R.id.widget_question_hint
            else -> continue
          }
          val questionColor =
            if (modern) R.color.widget_on_surface else R.color.widget_on_surface_variant
          assertEquals(
            "$tier question",
            host.getColor(questionColor),
            root.findViewById<TextView>(questionId).currentTextColor
          )
          assertEquals(
            "$tier Decide label",
            host.getColor(R.color.decide_button_content),
            root.findViewById<TextView>(R.id.widget_decide_button).currentTextColor
          )
        }
      }
    }
  }

  @Test
  fun sixLongOptionsHaveAStableLegendAndOnlyTallWidgetsShowChips() {
    val store = QuickDecisionStore(appContext)
    val labels = listOf(
      "Walk to the lakeside market",
      "Try the new neighborhood café",
      "Spend the afternoon at the museum",
      "Take the train to the coast",
      "Cook dinner with friends",
      "Visit the botanical garden"
    )
    val preset = checkNotNull(store.saveCustomPreset(null, "Weekend plans", labels.map { it to 1 }))
    store.setActiveModeId(preset.id)
    store.recordAppOptionOutcome(preset.options[4], preset.id)
    val state = store.recordAppOptionOutcome(preset.options[4], preset.id)

    ActivityScenario.launch(MainActivity::class.java).use {
      compose.onNodeWithTag("decision-tally-text").performScrollTo().performClick()
      compose.onNodeWithTag("roll-tally-total").assertTextContains("2 rolls")
      for (label in labels) compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
      compose.onNodeWithTag("roll-tally-close").performScrollTo().performClick()
    }

    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val context = appContext.localizedAppContext()
      fun views(tall: Boolean) = DecisionAppWidgetProvider.buildTierViews(
        context, 331, state, SizeTier.WIDE, activePreset = preset, showTallyChips = tall
      )

      val root = views(tall = true).apply(context, FrameLayout(context))
      val first = root.findViewById<ViewGroup>(R.id.widget_tally_chips_first)
      val second = root.findViewById<ViewGroup>(R.id.widget_tally_chips_second)
      assertEquals(3, first.childCount)
      assertEquals(3, second.childCount)
      assertEquals("① 0", (first.getChildAt(0) as TextView).text.toString())
      assertEquals("⑤ 2", (second.getChildAt(1) as TextView).text.toString())
      views(tall = false).reapply(context, root)
      assertEquals(View.GONE, first.visibility)
      assertEquals(View.GONE, second.visibility)
      assertEquals(0, first.childCount)
      assertEquals(0, second.childCount)
    }
  }

  @Test
  fun singleRow1x2AndVertical1x2WidgetsGiveAnswerLabelGenerousUnsquashedBounds() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val localized = appContext.createConfigurationContext(
        Configuration(appContext.resources.configuration).apply { setLocale(Locale.GERMAN) }
      )
      val state = QuickDecisionEngine.recordOutcome(
        QuickDecisionState(modeId = MODE_YES_NO_MAYBE), OUTCOME_MAYBE, MODE_YES_NO_MAYBE
      )
      val expectedAnswer =
        QuickDecisionEngine.resolveOutcomeText(localized, state.outcomeKey, state.customLabel)
      val metrics = localized.resources.displayMetrics
      fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), metrics)
          .roundToInt()

      val cases = listOf(
        Triple(130, 48, SizeTier.ROW),     // Minimum short horizontal widget
        Triple(180, 108, SizeTier.ROW),     // 1-row x 2-col horizontal ("1x2")
        Triple(80, 210, SizeTier.COMPACT),  // 1-col x 2-row vertical ("1x2")
        Triple(180, 190, SizeTier.MEDIUM)   // 2x2 standard card
      )

      for ([widthDp, heightDp, expectedTier] in cases) {
        val resolved = DecisionAppWidgetProvider.resolveSizeTier(widthDp, heightDp)
        assertEquals(expectedTier, resolved)

        val host = FrameLayout(localized)
        val root = DecisionAppWidgetProvider
          .buildTierViews(localized, 105, state, resolved)
          .apply(localized, host)
        val wSpec = MeasureSpec.makeMeasureSpec(dp(widthDp), MeasureSpec.EXACTLY)
        val hSpec = MeasureSpec.makeMeasureSpec(dp(heightDp), MeasureSpec.EXACTLY)
        root.measure(wSpec, hSpec)
        root.layout(0, 0, dp(widthDp), dp(heightDp))

        val answerView = root.findViewById<TextView>(R.id.widget_answer_slot_1)
        assertEquals(expectedAnswer, answerView.text.toString())
        assertTrue(
          "Answer width too narrow (${answerView.width}px) in $resolved (${widthDp}x${heightDp}dp)",
          answerView.width >= dp(48)
        )
        assertTrue(
          "Answer height squashed (${answerView.height}px) in $resolved (${widthDp}x${heightDp}dp)",
          answerView.height >= dp(40)
        )
        if (resolved == SizeTier.ROW) {
          assertTrue("The row answer gets the full card width", answerView.width >= dp(widthDp - 8))
          assertEquals(0, answerView.layout.getEllipsisCount(0))
          assertNull(root.findViewById<View>(R.id.widget_decide_button))
          assertNull(root.findViewById<View>(R.id.widget_open_app))
        }
      }
    }
  }

  @Test
  fun widgetHonorsSavedInAppLanguageIndependentlyOfSystemLocale() {
    appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(LANGUAGE_PREF_KEY, "ru")
      .commit()

    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val localized = appContext.localizedAppContext()
      val host = FrameLayout(localized)
      val state = QuickDecisionEngine.rollNext(QuickDecisionState()) { true }
      val root = DecisionAppWidgetProvider
        .buildTierViews(localized, 202, state, SizeTier.WIDE)
        .apply(localized, host)

      assertEquals("ДА", root.findViewById<TextView>(R.id.widget_answer_slot_1).text.toString())
      assertEquals(
        localized.getString(R.string.decide_button_text),
        root.findViewById<TextView>(R.id.widget_decide_button).text.toString()
      )
      assertEquals(
        "1 бросок ▾",
        root.findViewById<TextView>(R.id.widget_tally_text).text.toString()
      )
    }
  }

  @Test
  fun questionSyncsTwoWaysBetweenMainActivityAndWidgetQuestionOverlay() {
    // 1. Typing in MainActivity syncs the question to QuickDecisionStore & widget RemoteViews
    ActivityScenario.launch(MainActivity::class.java).use {
      compose.waitForIdle()
      compose.onNode(hasSetTextAction()).performTextInput("Order sushi tonight?")
      compose.waitForIdle()
    }

    val store = QuickDecisionStore(appContext)
    assertEquals("Order sushi tonight?", store.readSharedQuestion())

    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val localized = appContext.localizedAppContext()
      val host = FrameLayout(localized)
      val wideRoot = DecisionAppWidgetProvider
        .buildTierViews(localized, 303, QuickDecisionState(), SizeTier.WIDE)
        .apply(localized, host)
      assertEquals(
        "Order sushi tonight?",
        wideRoot.findViewById<TextView>(R.id.widget_question_hint).text.toString()
      )
      val mediumRoot = DecisionAppWidgetProvider
        .buildTierViews(localized, 304, QuickDecisionState(), SizeTier.MEDIUM)
        .apply(localized, host)
      assertEquals(
        "Order sushi tonight?",
        mediumRoot.findViewById<TextView>(R.id.widget_mode_title).text.toString()
      )
    }

    // 2. Editing the question in WidgetQuestionActivity updates the store and syncs back to MainActivity
    val overlayIntent = Intent(appContext, WidgetQuestionActivity::class.java)
    ActivityScenario.launch<WidgetQuestionActivity>(overlayIntent).use {
      compose.waitForIdle()
      compose.onNodeWithTag("widget-question-clear").performClick()
      compose.onNodeWithTag("widget-question-input").performTextInput("Bring an umbrella?")
      compose.onNodeWithTag("widget-question-save").performClick()
    }

    assertEquals("Bring an umbrella?", store.readSharedQuestion())

    ActivityScenario.launch(MainActivity::class.java).use {
      compose.waitForIdle()
      val syncedInApp = compose.onNode(hasSetTextAction())
        .fetchSemanticsNode()
        .config[SemanticsProperties.EditableText]
        .text
      assertEquals("Bring an umbrella?", syncedInApp)
    }
  }

  @Test
  fun globalStateSyncsAnswerTallyQuestionAndResetAcrossWidgetTileAndMainApp() {
    val store = QuickDecisionStore(appContext)
    store.writeSharedQuestion("Take the train?")
    store.rollActiveMode { true }   // #1: YES
    store.rollActiveMode { false }  // #2: NO

    // Plain launcher open (no special intent extras needed) restores global NO + #2 tally + question
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      compose.waitForIdle()
      lateinit var expectedNo: String
      scenario.onActivity { expectedNo = it.getString(R.string.no_value) }

      val description = compose.onNodeWithTag("answer-dice")
        .fetchSemanticsNode()
        .config[SemanticsProperties.StateDescription]
      assertEquals(expectedNo, description)

      val questionInApp = compose.onNode(hasSetTextAction())
        .fetchSemanticsNode()
        .config[SemanticsProperties.EditableText]
        .text
      assertEquals("Take the train?", questionInApp)

      fun assertTallyTotal(count: Int) {
        val localized = appContext.localizedAppContext()
        val total = localized.resources.getQuantityString(R.plurals.roll_tally_total, count, count)
        val title = localized.getString(R.string.roll_tally_title)
        assertEquals(
          listOf("$title, $total"),
          compose.onNodeWithTag("decision-tally-text").performScrollTo().assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        )
      }
      assertTallyTotal(2)

      compose.onNodeWithTag("decide-button").performScrollTo().performClick()
      compose.waitForIdle()
      assertEquals(3, store.readActiveState().rollCount)
      assertTallyTotal(3)

      // Rolling via Quick Settings while MainActivity stays RESUMED updates MainActivity live to #4
      InstrumentationRegistry.getInstrumentation().runOnMainSync {
        store.rollActiveMode { true }
      }
      compose.waitForIdle()
      lateinit var expectedYes: String
      scenario.onActivity { expectedYes = it.getString(R.string.yes_value) }
      assertEquals(
        expectedYes,
        compose.onNodeWithTag("answer-dice")
          .fetchSemanticsNode()
          .config[SemanticsProperties.StateDescription]
      )
      assertTallyTotal(4)

      compose.onNodeWithTag("decision-tally-text").performScrollTo().performClick()
      compose.onNodeWithTag("roll-tally-total").assertTextContains("4 rolls")
      compose.onNodeWithTag("decision-tally-reset").performScrollTo().performClick()
      assertEquals(4, store.readActiveState().rollCount)
      compose.onNodeWithTag("decision-tally-reset-confirm").performClick()
      compose.onNodeWithTag("roll-tally-total").assertTextContains("0 rolls")
      compose.onNodeWithTag("roll-tally-close").performClick()
      compose.waitForIdle()
      assertEquals(0, store.readActiveState().rollCount)
      assertEquals(0, compose.onAllNodesWithTag("decision-tally-text").fetchSemanticsNodes().size)
    }
  }

  @Test
  fun quickSettingsAnswerTileBitmapRendersDistinctMonochromeFramesFor1x1Tiles() {
    val yesRoll1 = DecisionTileService.createAnswerTileBitmap("YES", 1)
    val yesRoll2 = DecisionTileService.createAnswerTileBitmap("YES", 2)
    val noRoll3 = DecisionTileService.createAnswerTileBitmap("NO", 3)

    // Corners remain transparent so SystemUI SRC_IN tinting masks only the glyphs
    assertEquals(0, yesRoll1.getPixel(0, 0) ushr 24)

    var opaqueTopHalf = 0
    var opaqueBottomHalf = 0
    for (y in 0 until yesRoll1.height) {
      for (x in 0 until yesRoll1.width) {
        if ((yesRoll1.getPixel(x, y) ushr 24) > 32) {
          if (y < yesRoll1.height / 2) opaqueTopHalf++ else opaqueBottomHalf++
        }
      }
    }
    assertTrue("Expected answer glyph pixels in top half", opaqueTopHalf > 100)
    assertTrue("Expected #N roll counter pixels in bottom half", opaqueBottomHalf > 40)
    assertFalse("Repeated YES rolls must differ via #1 vs #2 badge", yesRoll1.sameAs(yesRoll2))
    assertFalse("YES and NO icons must differ", yesRoll1.sameAs(noRoll3))
  }

  @Test
  fun quickSettings1x2PresentationShowsSingleLineQuestionAndYesNoTallyWithoutRedundancy() {
    val localized = appContext.localizedAppContext()

    // Idle without question
    (val isActive, val iconAnswerText, val label, val subtitle) = DecisionTileService.resolveTilePresentation(
      localized,
      QuickDecisionState(),
      ""
    )
    assertFalse(isActive)
    assertNull(iconAnswerText)
    assertEquals("Yes / No", label)
    assertEquals(localized.getString(R.string.qs_tile_subtitle_idle), subtitle)

    // Idle with question (normalizes newlines to single line)
    (val label1 = label, val subtitle1 = subtitle) = DecisionTileService.resolveTilePresentation(
      localized,
      QuickDecisionState(),
      "  Order\nsushi tonight?  "
    )
    assertEquals("Order sushi tonight?", label1)
    assertEquals(localized.getString(R.string.qs_tile_subtitle_idle), subtitle1)

    // Rolled (2 Yes, 1 No) without question -> left icon has NO, right side shows app name + tally
    var rolled = QuickDecisionEngine.rollNext(QuickDecisionState()) { true }
    rolled = QuickDecisionEngine.rollNext(rolled) { true }
    rolled = QuickDecisionEngine.rollNext(rolled) { false }

    (val isActive1 = isActive, val iconAnswerText1 = iconAnswerText, val label2 = label, val subtitle2 = subtitle) = DecisionTileService.resolveTilePresentation(
      localized,
      rolled,
      ""
    )
    assertTrue(isActive1)
    assertEquals("NO", iconAnswerText1)
    assertEquals(localized.getString(R.string.app_launcher_name), label2)
    assertEquals("3 rolls", subtitle2)

    // Rolled with question -> left icon has NO, right side shows question + tally
    (val isActive2 = isActive, val iconAnswerText2 = iconAnswerText, val label3 = label, val subtitle3 = subtitle) = DecisionTileService.resolveTilePresentation(
      localized,
      rolled,
      "Order sushi tonight?"
    )
    assertTrue(isActive2)
    assertEquals("NO", iconAnswerText2)
    assertEquals("Order sushi tonight?", label3)
    assertEquals("3 rolls", subtitle3)
  }
}
