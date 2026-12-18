package com.sblashkov.yesnorandomizer

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.LocaleManager
import android.app.UiAutomation
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ViewFlipper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.history.ResultCard
import com.sblashkov.yesnorandomizer.mode.MODE_CLASSIC_D6
import com.sblashkov.yesnorandomizer.mode.MODE_WHEEL_FOOD
import com.sblashkov.yesnorandomizer.mode.WheelSliceDraft
import com.sblashkov.yesnorandomizer.ui.RollSpeed
import com.sblashkov.yesnorandomizer.ui.theme.appColorScheme
import com.sblashkov.yesnorandomizer.ui.writeRollSpeed
import com.sblashkov.yesnorandomizer.ui.writeShakeEnabled
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider
import com.sblashkov.yesnorandomizer.widget.DecisionTileService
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
    val sampleOptions = listOf("🍕" to 3, "🍜" to 2, "🌮" to 1)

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

    fun saveWidget(
      file: File,
      tier: DecisionAppWidgetProvider.SizeTier = DecisionAppWidgetProvider.SizeTier.WIDE,
      widthDp: Int = 400,
      heightDp: Int = 220,
      showTallyChips: Boolean = true
    ) {
      compose.runOnIdle {
        val localized = compose.activity
        val density = localized.resources.displayMetrics.density
        val width = (widthDp * density).roundToInt()
        val height = (heightDp * density).roundToInt()
        val state = decisions.readActiveState().copy(displayedSlot = 0)
        val widget = DecisionAppWidgetProvider.buildTierViews(
          localizedContext = localized,
          appWidgetId = 0,
          state = state,
          tier = tier,
          showTallyChips = showTallyChips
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

    fun saveQsTile(file: File) {
      compose.runOnIdle {
        val localized = compose.activity
        val state = decisions.readActiveState()
        val sharedQuestion = decisions.readSharedQuestion()
        val preset = decisions.readActivePreset(localized)
        (val iconAnswerText, val label, val subtitle) = DecisionTileService.resolveTilePresentation(
          localized, state, sharedQuestion, preset
        )
        val w = 888
        val h = 290
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val isRtl = localized.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        try {
          val canvas = Canvas(bitmap)
          val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE6FD")
          }
          val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#B5C9F6")
          }
          val rect = RectF(2f, 2f, w - 2f, h - 2f)
          canvas.drawRoundRect(rect, 80f, 80f, bgPaint)
          canvas.drawRoundRect(rect, 80f, 80f, strokePaint)

          val iconSize = 156f
          val iconLeft = if (isRtl) w - 52f - iconSize else 52f
          val iconTop = (h - iconSize) / 2f
          val answerText = iconAnswerText ?: "?"
          val tileBmp = DecisionTileService.createAnswerTileBitmap(answerText, state.rollCount)
          try {
            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
              colorFilter =
                PorterDuffColorFilter(Color.parseColor("#162B5C"), PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(
              tileBmp,
              null,
              RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize),
              iconPaint
            )
          } finally {
            tileBmp.recycle()
          }

          val textStart = if (isRtl) 52f else iconLeft + iconSize + 36f
          val textWidth = w - 52f - iconSize - 36f - 52f
          val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#162B5C")
            textSize = 54f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
          }
          val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#36508A")
            textSize = 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
          }
          val fittedLabel = TextUtils.ellipsize(
            label, labelPaint, textWidth, TextUtils.TruncateAt.END
          ).toString()
          val fittedSub = TextUtils.ellipsize(
            subtitle, subPaint, textWidth, TextUtils.TruncateAt.END
          ).toString()
          val textX = if (isRtl) w - 52f - iconSize - 36f else textStart
          canvas.drawText(fittedLabel, textX, 134f, labelPaint)
          canvas.drawText(fittedSub, textX, 198f, subPaint)

          file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
          bitmap.recycle()
        }
      }
    }

    fun saveShareCard(file: File, darkTheme: Boolean = false) {
      compose.runOnIdle {
        val localized = compose.activity
        val entry = DecisionHistoryStore(localized).read().recent.first()
        val preset = decisions.readAllPresets(localized).firstOrNull { it.id == entry.modeId }
          ?: decisions.readActivePreset(localized)
        val scheme = appColorScheme(darkTheme = darkTheme)
        val visual = ResultCard.historyVisual(localized, entry, preset, scheme)
        val intent = ResultCard.createShareIntent(
          localized, entry.question, entry.outcome, entry.accent, visual, darkTheme = darkTheme
        )
        val uri = checkNotNull(
          IntentCompat.getParcelableExtra(
            intent,
            android.content.Intent.EXTRA_STREAM,
            Uri::class.java
          )
        )
        checkNotNull(localized.contentResolver.openInputStream(uri)).use { input ->
          file.outputStream().use { out -> input.copyTo(out) }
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
        var customPresetId = ""
        var customWheelId = ""
        compose.runOnIdle {
          decisions.markWheelHintSeen()
          decisions.setActiveModeId(MODE_YES_NO)
          decisions.saveBuiltInWeights(MODE_YES_NO, listOf(1, 1))
          decisions.resetActiveMode(MODE_YES_NO)
          decisions.resetActiveMode(MODE_CLASSIC_D6)
          decisions.setEliminationEnabled(MODE_WHEEL_FOOD, false)
          decisions.resetActiveMode(MODE_WHEEL_FOOD)
          DecisionHistoryStore(context).clear()
          context.getSharedPreferences(APP_PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .writeRollSpeed(RollSpeed.CLASSIC)
          val existingCustom = decisions.readAllPresets()
            .firstOrNull { preset -> !preset.isWheel && preset.options.map { option -> option.label } == sampleOptions.map { it.first } }
          val savedCustom = checkNotNull(
            decisions.saveCustomPreset(existingCustom?.id, "", sampleOptions)
          )
          customPresetId = savedCustom.id
        }
        setTheme(false)
        if (compose.onAllNodesWithTag("wheel-discovery-hint-dismiss").fetchSemanticsNodes()
            .isNotEmpty()
        ) {
          compose.onNodeWithTag("wheel-discovery-hint-dismiss").activate()
          compose.waitForIdle()
        }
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
        compose.onNodeWithTag("roll-speed-instant").performScrollTo().activate()
        compose.waitForIdle()
        compose.onNodeWithTag("settings-close").activate()

        // Seed a localized custom weighted wheel (with varied 3x/2x/1x weights so rim notches shine in preview!).
        compose.runOnIdle {
          val localized = compose.activity
          val weightedFoodSlices = listOf(
            WheelSliceDraft(localized.getString(R.string.wheel_food_pizza), weight = 3),
            WheelSliceDraft(localized.getString(R.string.wheel_food_ramen), weight = 2),
            WheelSliceDraft(localized.getString(R.string.wheel_food_tacos), weight = 2),
            WheelSliceDraft(localized.getString(R.string.wheel_food_sushi), weight = 1),
            WheelSliceDraft(localized.getString(R.string.wheel_food_burger), weight = 1)
          )
          val customTitle = "★ ${localized.getString(R.string.wheel_preset_food_title)}"
          val existingCustomWheel =
            decisions.readWheelPresets(localized).firstOrNull { !it.isBuiltIn }
          val savedWheel = checkNotNull(
            decisions.saveCustomWheel(existingCustomWheel?.id, customTitle, weightedFoodSlices)
          )
          customWheelId = savedWheel.id
        }

        // --- v3.9 Spin the Wheel captures (Hero Wheel, Wheel Picker, Weighted Editor, Elimination, Spin Tally, Wheel Widget & Share Card) ---
        compose.onNodeWithTag("tool-mode-switcher").activate()
        compose.onNodeWithTag("tool-switch-wheel").activate()
        compose.waitUntil(5_000) {
          compose.onAllNodesWithTag("answer-wheel").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        // Spin 3 times on built-in "What to eat?" (instant speed), then advance past the 500ms spotlight so all 6 glazes shine at 100%!
        repeat(3) {
          compose.onNodeWithTag("decide-button").performScrollTo().activate()
          compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        SystemClock.sleep(600)
        save(File(folder, "wheel-light.png"))

        // Wheel picker sheet + Weighted Custom Wheel Editor (with live preview & rim notches!).
        compose.onNodeWithTag("wheel-mode-button").activate()
        save(File(folder, "wheel-modes.png"), dialogTag = "wheel-mode-dialog")
        compose.onNodeWithTag("edit-wheel-$customWheelId").activate()
        save(File(folder, "wheel-editor.png"), dialogTag = "wheel-editor-screen")
        compose.onNodeWithTag("wheel-editor-cancel").activate()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("wheel-mode-dialog").fetchSemanticsNodes().isEmpty()) {
          compose.onNodeWithTag("wheel-mode-button").activate()
          compose.waitForIdle()
        }
        // Enable Elimination mode on "What to eat?", spin twice -> 4 / 6 left + "Out next spin" + Restore dock!
        compose.onNodeWithTag("wheel-elimination-toggle").activate()
        compose.waitForIdle()
        compose.onNodeWithTag("wheel-mode-close").activate()
        compose.waitForIdle()
        repeat(2) {
          compose.onNodeWithTag("decide-button").performScrollTo().activate()
          compose.waitForIdle()
        }
        save(File(folder, "wheel-elim.png"))
        saveWidget(
          File(folder, "widget-wheel.png"),
          tier = DecisionAppWidgetProvider.SizeTier.WIDE,
          widthDp = 400,
          heightDp = 220,
          showTallyChips = true
        )
        saveShareCard(File(folder, "sharecard-wheel.png"), darkTheme = false)
        compose.onNodeWithTag("decision-tally-text").activate()
        save(File(folder, "wheel-tally.png"), dialogTag = "roll-tally-sheet")
        compose.onNodeWithTag("roll-tally-close").activate()
        compose.waitForIdle()

        // Switch back to 3D Dice for Yes/No, Classic 1-6, History, Settings, Dark & PiP!
        compose.onNodeWithTag("tool-mode-switcher").activate()
        compose.onNodeWithTag("tool-switch-dice").activate()
        compose.waitUntil(5_000) {
          compose.onAllNodesWithTag("answer-dice").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()

        compose.onNode(hasSetTextAction()).performTextReplacement(item.getString("question"))
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.runOnIdle {
          val window = compose.activity.window
          WindowCompat.getInsetsController(window, window.decorView)
            .hide(WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5_000) {
          ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) != true
        }
        // Build a lively Yes/No tally (Yes 2, No 1 -> landing on YES) for the 3D Die & widget cards.
        showResult(false)
        showResult(true)
        showResult(true)
        save(File(folder, "light.png"))
        saveWidget(
          File(folder, "widget.png"),
          tier = DecisionAppWidgetProvider.SizeTier.WIDE,
          widthDp = 400,
          heightDp = 220,
          showTallyChips = true
        )
        saveWidget(
          File(folder, "widget-compact.png"),
          tier = DecisionAppWidgetProvider.SizeTier.ROW,
          widthDp = 220,
          heightDp = 72,
          showTallyChips = false
        )
        saveQsTile(File(folder, "qs-tile.png"))
        saveShareCard(File(folder, "sharecard.png"), darkTheme = false)

        // Capture 1-6 Die hero + Roll tally sheet with a sensible number-die question in History.
        val d6Question = item.optString("d6Question", "")
        compose.onNode(hasSetTextAction()).performTextReplacement(d6Question)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.runOnIdle {
          val window = compose.activity.window
          WindowCompat.getInsetsController(window, window.decorView)
            .hide(WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5_000) {
          ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) != true
        }
        compose.onNodeWithTag("die-mode-button").activate()
        compose.onNodeWithTag("select-die-$MODE_CLASSIC_D6").activate()
        compose.runOnIdle {
          decisions.rollActivePreset { 5 }
          decisions.rollActivePreset { 3 }
        }
        compose.waitUntil(5_000) {
          compose.onNodeWithTag("answer-dice").fetchSemanticsNode()
            .config[SemanticsProperties.StateDescription] == "4"
        }
        save(File(folder, "d6.png"))
        compose.onNodeWithTag("decision-tally-text").activate()
        save(File(folder, "tally.png"), dialogTag = "roll-tally-sheet")
        compose.onNodeWithTag("roll-tally-close").activate()

        // Return to Yes/No and restore the Yes/No question before History, Modes & Dark captures.
        compose.onNodeWithTag("die-mode-button").activate()
        compose.onNodeWithTag("select-die-$MODE_YES_NO").activate()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextReplacement(item.getString("question"))
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.runOnIdle {
          val window = compose.activity.window
          WindowCompat.getInsetsController(window, window.decorView)
            .hide(WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5_000) {
          ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) != true
        }
        compose.onNodeWithTag("decision-history").activate()
        compose.onNodeWithTag("history-stats-toggle").activate()
        compose.onNodeWithTag("history-stats").assertIsDisplayed()
        compose.onAllNodesWithTag("history-favorite-action")[0].activate()
        save(File(folder, "history.png"), dialogTag = "decision-history-screen")
        compose.onNodeWithTag("history-close").activate()

        // Capture Die Mode bottom sheet + full Custom Die Editor showing weighted emoji options.
        compose.onNodeWithTag("die-mode-button").activate()
        save(File(folder, "modes.png"), dialogTag = "die-mode-dialog")
        compose.onNodeWithTag("edit-die-$customPresetId").activate()
        save(File(folder, "editor.png"), dialogTag = "die-editor-screen")
        compose.onNodeWithTag("die-editor-cancel").activate()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("die-mode-close").fetchSemanticsNodes().isNotEmpty()) {
          compose.onNodeWithTag("die-mode-close").activate()
        }

        // Capture grouped Settings screen (back on Classic speed!) + 18-language picker dialog.
        compose.onNodeWithTag("settings-button").activate()
        compose.onNodeWithTag("roll-speed-classic").performScrollTo().activate()
        compose.waitForIdle()
        save(File(folder, "settings.png"), dialogTag = "settings-screen")
        compose.onNodeWithTag("language-picker").performScrollTo().activate()
        save(File(folder, "languages.png"), dialogTag = "language-list")
        compose.onNode(hasText(compose.activity.getString(android.R.string.cancel))).activate()
        compose.onNodeWithTag("settings-close").activate()
        if (extras) {
          instrumentation.sendStatus(
            0,
            Bundle().apply { putString("stream", "Captured extras $locale\n") })
          continue
        }
        setTheme(true)
        showResult(false)
        save(File(folder, "dark.png"))
        saveWidget(
          File(folder, "widget-dark.png"),
          tier = DecisionAppWidgetProvider.SizeTier.WIDE,
          widthDp = 400,
          heightDp = 220,
          showTallyChips = true
        )
        saveWidget(
          File(folder, "widget-compact-dark.png"),
          tier = DecisionAppWidgetProvider.SizeTier.ROW,
          widthDp = 220,
          heightDp = 72,
          showTallyChips = false
        )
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
      context.getSharedPreferences(APP_PREFS_NAME, android.content.Context.MODE_PRIVATE).apply {
        writeShakeEnabled(false)
        writeRollSpeed(RollSpeed.CLASSIC)
      }
      shell("cmd uimode night $originalNight")
      instrumentation.runOnMainSync { localeManager.applicationLocales = originalLocales }
      automation.serviceInfo = originalServiceInfo
    }
  }
}
