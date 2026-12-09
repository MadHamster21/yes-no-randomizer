package com.sblashkov.yesnorandomizer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import org.junit.rules.ExternalResource

/**
 * Ensures tests that launch [MainActivity] start with a clean global decision/question store
 * before [androidx.compose.ui.test.junit4.AndroidComposeTestRule] creates the Activity.
 */
internal class CleanDecisionPrefsRule : ExternalResource() {
  override fun before() = clearQuickPrefs()

  override fun after() = clearQuickPrefs()

  private fun clearQuickPrefs() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences(QuickDecisionStore.WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
    DecisionHistoryStore(context).clear()
  }
}
