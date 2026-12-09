package com.sblashkov.yesnorandomizer

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.LocaleManager
import android.app.UiAutomation
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Base64
import android.view.accessibility.AccessibilityNodeInfo
import android.view.View
import android.widget.FrameLayout
import android.widget.ViewFlipper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.ui.writeShakeEnabled
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider
import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import org.json.JSONArray
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.roundToInt

/** Opt-in store artwork capture of the rendered app and actual picture-in-picture window. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class StoreListingCapture {
  @get:Rule
  val compose = createAndroidComposeRule<MainActivity>()

  @Test
  fun captureLocalizedStoreInputs() {
    val args = InstrumentationRegistry.getArguments()
    assumeTrue("Only run explicitly for store artwork", args.containsKey("storeLocales"))
    val locales = JSONArray(
      String(
        Base64.decode(args.getString("storeLocales"), Base64.DEFAULT),
        Charsets.UTF_8
      )
    )
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val automation = instrumentation.uiAutomation
    val context = instrumentation.targetContext
    val localeManager = context.getSystemService(LocaleManager::class.java)
    val originalLocales = localeManager.applicationLocales
    val originalServiceInfo = automation.serviceInfo
    automation.serviceInfo = automation.serviceInfo.apply {
      flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
    }
    fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
      automation.executeShellCommand(command)
    ).use { String(it.readBytes()) }

    val originalNight = shell("cmd uimode night").trim().substringAfterLast(' ')
    val tablet = args.getString("storeTablet") == "true"
    val extras = args.getString("storeExtras") == "true"
    val output = File(context.getExternalFilesDir(null), "store-localized").apply { mkdirs() }
    val decisions = QuickDecisionStore(context)
    val sampleOptions = listOf("🍕" to 1, "🍜" to 1, "🌮" to 1)

    fun SemanticsNodeInteraction.activate() = performSemanticsAction(SemanticsActions.OnClick) {
      check(it())
    }

    fun setTheme(dark: Boolean) {
      shell("cmd uimode night ${if (dark) "yes" else "no"}")
      val expected = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
      compose.waitUntil(15_000) {
        compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == expected
      }
      compose.waitForIdle()
    }

    fun showResult(yes: Boolean) {
      compose.runOnIdle { decisions.rollActivePreset { bound -> if (yes) 0 else bound - 1 } }
      compose.waitUntil(5_000) {
        val answer = compose.onNodeWithTag("answer-dice").fetchSemanticsNode()
          .config[SemanticsProperties.StateDescription]
        answer == compose.activity.getString(if (yes) R.string.yes_value else R.string.no_value)
      }
    }

    fun save(file: File, floating: Boolean = false, dialogTag: String? = null) {
      compose.waitForIdle()
      if (dialogTag != null) compose.onNodeWithTag(dialogTag).assertIsDisplayed()
      SystemClock.sleep(400)
      val screenshot = checkNotNull(automation.takeScreenshot())
      if (tablet && !floating) {
        check(screenshot.width > screenshot.height) { "Tablet capture must be landscape" }
      }
      val rect = if (floating) {
        automation.windows.filter { it.root?.packageName == context.packageName }
          .map { window -> Rect().also { window.getBoundsInScreen(it) } }
          .filter { it.width() > 50 && it.height() > 50 }
          .minBy { it.width() * it.height() }
      } else {
        val insets = checkNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
          .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        Rect(
          insets.left,
          insets.top,
          screenshot.width - insets.right,
          screenshot.height - insets.bottom
        )
      }
      val crop = Bitmap.createBitmap(screenshot, rect.left, rect.top, rect.width(), rect.height())
      file.outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
      crop.recycle()
      screenshot.recycle()
    }

    fun saveWidget(file: File) {
      compose.runOnIdle {
        val localized = compose.activity
        val density = localized.resources.displayMetrics.density
        val width = (400 * density).roundToInt()
        val height = (180 * density).roundToInt()
        val state = decisions.readActiveState().copy(displayedSlot = 0)
        val widget = DecisionAppWidgetProvider.buildTierViews(
          localized,
          0,
          state,
          DecisionAppWidgetProvider.SizeTier.WIDE
        ).apply(localized, FrameLayout(localized))
        widget.findViewById<ViewFlipper>(R.id.widget_answer_flipper).apply {
          inAnimation = null
          outAnimation = null
          currentView.clearAnimation()
        }
        widget.measure(
          View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        widget.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
          widget.draw(Canvas(bitmap))
          file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
          bitmap.recycle()
        }
      }
    }

    try {
      if (tablet) {
        automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        compose.waitUntil(15_000) {
          compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
      }
      for (i in 0 until locales.length()) {
        val item = locales.getJSONObject(i)
        val locale = item.getString("locale")
        val folder = File(output, locale).apply { mkdirs() }
        compose.runOnIdle {
          decisions.setActiveModeId(MODE_YES_NO)
          decisions.saveBuiltInWeights(MODE_YES_NO, listOf(1, 1))
          decisions.resetActiveMode()
          DecisionHistoryStore(context).clear()
          if (decisions.readAllPresets()
              .none { it.options.map { option -> option.label } == sampleOptions.map { it.first } }
          ) {
            decisions.saveCustomPreset(null, "", sampleOptions)
          }
        }
        setTheme(false)
        compose.onNodeWithTag("settings-button").activate()
        compose.onNodeWithTag("language-picker").performScrollTo().activate()
        val label = hasText(item.getString("label"))
        compose.onNodeWithTag("language-list").performScrollToNode(label)
        compose.onNode(label and hasAnyAncestor(hasTestTag("language-list"))).activate()
        compose.waitUntil(15_000) {
          compose.activity.resolveSavedAppLanguage() == item.getString("appLocale") &&
              compose.activity.resources.configuration.locales[0].language ==
              java.util.Locale.forLanguageTag(item.getString("appLocale")).language
        }
        compose.waitForIdle()
        compose.onNodeWithTag("settings-close").activate()
        compose.onNode(hasSetTextAction()).performTextReplacement(item.getString("question"))
        compose.runOnIdle {
          val window = compose.activity.window
          WindowCompat.getInsetsController(window, window.decorView)
            .hide(WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5_000) {
          ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) != true
        }
        showResult(true)
        save(File(folder, "light.png"))
        saveWidget(File(folder, "widget.png"))
        compose.onNodeWithTag("settings-button").activate()
        compose.onNodeWithTag("language-picker").performScrollTo().activate()
        save(File(folder, "languages.png"), dialogTag = "language-list")
        compose.onNode(hasText(compose.activity.getString(android.R.string.cancel))).activate()
        compose.onNodeWithTag("settings-close").activate()
        compose.onNodeWithTag("die-mode-button").activate()
        save(File(folder, "modes.png"), dialogTag = "die-mode-dialog")
        compose.onNodeWithTag("die-mode-close").activate()
        compose.onNodeWithTag("decision-history").performScrollTo().activate()
        save(File(folder, "history.png"), dialogTag = "decision-history-dialog")
        compose.onNodeWithTag("history-close").activate()
        if (extras) {
          instrumentation.sendStatus(
            0,
            Bundle().apply { putString("stream", "Captured extras $locale\n") })
          continue
        }
        setTheme(true)
        showResult(false)
        save(File(folder, "dark.png"))
        compose.onNodeWithTag("settings-button").activate()
        compose.onNodeWithTag("shake-to-roll-toggle").performScrollTo().activate()
        compose.onNodeWithTag("shake-sensitivity-medium").performScrollTo()
        save(File(folder, "shake.png"), dialogTag = "settings-screen")
        compose.onNodeWithTag("shake-to-roll-toggle").performScrollTo().activate()
        compose.onNodeWithTag("settings-close").activate()
        compose.onNodeWithTag("pin-answer").performScrollTo().activate()
        SystemClock.sleep(3_500)
        instrumentation.runOnMainSync { assertTrue(compose.activity.isInPictureInPictureMode) }
        // The system transition runs in real time; Compose's test clock must
        // also advance before photographing the final floating content.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        fun hasText(node: AccessibilityNodeInfo, text: String): Boolean {
          if (node.text?.toString() == text) return true
          return (0 until node.childCount).any { child ->
            node.getChild(child)?.let { hasText(it, text) } == true
          }
        }
        // PiP pauses the Activity, so its Compose root is filtered from tests.
        // Confirm the actual system window contains the question and answer.
        compose.waitUntil(10_000) {
          automation.windows.mapNotNull { it.root }.any {
            it.packageName == context.packageName && hasText(it, item.getString("question")) &&
                hasText(it, compose.activity.getString(R.string.no_value))
          }
        }
        save(File(folder, "floating.png"), floating = true)
        shell("am start -W -n ${context.packageName}/${MainActivity::class.java.name}")
        SystemClock.sleep(2_000)
        compose.waitForIdle()
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "Captured $locale\n") })
      }
    } finally {
      // Close before restoring locale/theme so cleanup cannot recreate the
      // Activity while Compose's test rule is disposing its owner.
      compose.activityRule.scenario.close()
      context.getSharedPreferences(APP_PREFS_NAME, android.content.Context.MODE_PRIVATE)
        .writeShakeEnabled(false)
      shell("cmd uimode night $originalNight")
      instrumentation.runOnMainSync { localeManager.applicationLocales = originalLocales }
      automation.serviceInfo = originalServiceInfo
    }
  }
}
