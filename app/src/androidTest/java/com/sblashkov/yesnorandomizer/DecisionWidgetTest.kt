package com.sblashkov.yesnorandomizer

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.ViewFlipper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider.SizeTier
import com.sblashkov.yesnorandomizer.widget.EXTRA_SYNC_OUTCOME
import com.sblashkov.yesnorandomizer.widget.OUTCOME_NO
import com.sblashkov.yesnorandomizer.widget.QuickDecisionEngine
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DecisionWidgetTest {
  @get:Rule
  val compose = createEmptyComposeRule()

  private val appContext: Context
    get() = ApplicationProvider.getApplicationContext()

  @Before
  fun clearPrefs() {
    appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
  }

  @After
  fun restorePrefs() {
    appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun allThreeTiersInflateReapplyAndAnimateFlipperAcrossRepeatedYesRolls() {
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
          val reset = root.findViewById<TextView>(R.id.widget_reset_tally)
          assertTrue(tally.text.toString().contains("2 Yes"))
          assertEquals(View.VISIBLE, reset.visibility)

          state = QuickDecisionEngine.reset(state)
          DecisionAppWidgetProvider.buildTierViews(localized, 101, state, tier)
            .reapply(localized, root)
          assertEquals(View.GONE, reset.visibility)
          assertEquals("?", root.findViewById<TextView>(R.id.widget_answer_slot_1).text.toString())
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
        localized.getString(R.string.widget_reset_label),
        root.findViewById<TextView>(R.id.widget_reset_tally).text.toString()
      )
    }
  }

  @Test
  fun openingAppFromWidgetSyncsCubeToWidgetOutcome() {
    val intent = Intent(appContext, MainActivity::class.java).apply {
      putExtra(EXTRA_SYNC_OUTCOME, OUTCOME_NO)
    }
    ActivityScenario.launch<MainActivity>(intent).use { scenario ->
      compose.waitForIdle()
      lateinit var expectedNo: String
      scenario.onActivity { expectedNo = it.getString(R.string.no_value) }
      val description = compose.onNodeWithTag("answer-dice")
        .fetchSemanticsNode()
        .config[SemanticsProperties.StateDescription]
      assertEquals(expectedNo, description)
    }
  }
}
