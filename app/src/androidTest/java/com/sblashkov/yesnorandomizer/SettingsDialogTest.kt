package com.sblashkov.yesnorandomizer

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sblashkov.yesnorandomizer.ui.HAPTICS_ENABLED_PREF_KEY
import com.sblashkov.yesnorandomizer.ui.ROLL_SPEED_PREF_KEY
import com.sblashkov.yesnorandomizer.ui.SHAKE_ENABLED_PREF_KEY
import com.sblashkov.yesnorandomizer.ui.SHAKE_SENSITIVITY_PREF_KEY
import com.sblashkov.yesnorandomizer.ui.SOUND_ENABLED_PREF_KEY
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsDialogTest {
  @get:Rule
  val compose = createAndroidComposeRule<MainActivity>()

  private fun prefs() = compose.activity.getSharedPreferences(
    "yesnorandomizer_prefs", Context.MODE_PRIVATE
  )

  private fun translationPrefs() = compose.activity.getSharedPreferences(
    "question_translation", Context.MODE_PRIVATE
  )

  @Before
  fun resetPreferences() {
    prefs().edit()
      .remove(ROLL_SPEED_PREF_KEY)
      .remove(SOUND_ENABLED_PREF_KEY)
      .remove(HAPTICS_ENABLED_PREF_KEY)
      .remove(SHAKE_ENABLED_PREF_KEY)
      .remove(SHAKE_SENSITIVITY_PREF_KEY)
      .commit()
    translationPrefs().edit().clear().commit()
    compose.activityRule.scenario.recreate()
    compose.waitForIdle()
  }

  @After
  fun restorePreferences() {
    prefs().edit()
      .remove(ROLL_SPEED_PREF_KEY)
      .remove(SOUND_ENABLED_PREF_KEY)
      .remove(HAPTICS_ENABLED_PREF_KEY)
      .remove(SHAKE_ENABLED_PREF_KEY)
      .remove(SHAKE_SENSITIVITY_PREF_KEY)
      .commit()
    translationPrefs().edit().clear().commit()
  }

  @Test
  fun shakeIsOptInAndKeepsItsSensitivityWhenDisabledAndReenabled() {
    compose.onNodeWithTag("settings-button").performClick()
    val toggle = compose.onNodeWithTag("shake-to-roll-toggle").performScrollTo().assertIsOff()
    compose.onNodeWithTag("shake-sensitivity-medium").assertDoesNotExist()
    val sensor = compose.activity.getSystemService(SensorManager::class.java)
      ?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    if (sensor == null) {
      toggle.assertIsNotEnabled()
      return
    }

    toggle.performClick()
    compose.onNodeWithTag("shake-sensitivity-medium").performScrollTo().assertIsSelected()
    compose.onNodeWithTag("shake-sensitivity-high").performScrollTo().performClick()
    compose.onNodeWithTag("settings-close").performClick()
    compose.activityRule.scenario.recreate()
    compose.onNodeWithTag("settings-button").performClick()
    toggle.performScrollTo().assertIsOn().performClick()
    compose.onNodeWithTag("shake-sensitivity-high").assertDoesNotExist()
    toggle.performScrollTo().performClick()
    compose.onNodeWithTag("shake-sensitivity-high").performScrollTo().assertIsSelected()
  }

  @Test
  fun settingsScreenRestoresItsDestinationAndPersistsControlsAcrossRecreation() {
    compose.onNodeWithTag("language-picker").assertDoesNotExist()
    compose.openAppLanguagePicker()
    compose.onNodeWithTag("language-list").assertIsDisplayed()
    compose.onNodeWithText(compose.activity.getString(android.R.string.cancel)).performClick()
    compose.activityRule.scenario.recreate()
    compose.waitForIdle()

    compose.onNodeWithTag("settings-screen").assertIsDisplayed()
    compose.onNodeWithTag("decide-button").assertDoesNotExist()
    compose.onNodeWithTag("roll-speed-classic").assertIsSelected()
    val instantBounds = compose.onNodeWithTag("roll-speed-instant").getUnclippedBoundsInRoot()
    val quickBounds = compose.onNodeWithTag("roll-speed-quick").getUnclippedBoundsInRoot()
    val classicBounds = compose.onNodeWithTag("roll-speed-classic").getUnclippedBoundsInRoot()
    assertTrue(
      "Roll speeds must appear in monotonic order (Instant -> Quick -> Classic)",
      instantBounds.top < quickBounds.top && quickBounds.top < classicBounds.top
    )
    compose.onNodeWithTag("sound-effects-toggle").assertIsOn()
    compose.onNodeWithTag("haptics-toggle").performScrollTo().assertIsOn()
    compose.onNodeWithTag("enable-question-translation").performScrollTo().assertIsOn()

    for (tag in listOf("add-widget", "send-feedback", "privacy-policy", "more-apps")) {
      val node = compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
      (val top, val bottom) = node.getUnclippedBoundsInRoot()
      assertTrue("$tag height must be at least 48 dp", (bottom - top).value >= 47.9f)
    }
    compose.onNodeWithTag("settings-version")
      .performScrollTo()
      .assertIsDisplayed()
      .assertTextContains("Marser Labs", substring = true)

    compose.onNodeWithTag("roll-speed-instant").performScrollTo().performClick()
    compose.onNodeWithTag("sound-effects-toggle").performScrollTo().performClick()
    compose.onNodeWithTag("haptics-toggle").performScrollTo().performClick()
    compose.onNodeWithTag("enable-question-translation").performScrollTo().performClick()
    compose.onNodeWithTag("settings-close").performClick()

    compose.activityRule.scenario.recreate()
    compose.waitForIdle()

    // Instant roll settles without locking the button while the test clock is frozen.
    compose.mainClock.autoAdvance = false
    compose.onNodeWithTag("decide-button").performScrollTo().performClick()
    compose.onNodeWithTag("decide-button").assertIsEnabled()
    val pin = compose.onNodeWithTag("pin-answer")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    ) {
      pin.assertIsEnabled()
    } else {
      pin.assertDoesNotExist()
    }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    compose.onNodeWithTag("settings-button").performClick()
    compose.onNodeWithTag("roll-speed-instant").assertIsSelected()
    compose.onNodeWithTag("sound-effects-toggle").assertIsOff()
    compose.onNodeWithTag("haptics-toggle").performScrollTo().assertIsOff()
    compose.onNodeWithTag("enable-question-translation").performScrollTo().assertIsOff()
    compose.onNodeWithTag("settings-close").performClick()
  }
}
