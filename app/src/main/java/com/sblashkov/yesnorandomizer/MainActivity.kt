package com.sblashkov.yesnorandomizer

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.PictureInPictureUiState
import android.app.RemoteAction
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sblashkov.yesnorandomizer.history.DecisionHistoryStore
import com.sblashkov.yesnorandomizer.history.FAVORITE_ROLL_LIMIT
import com.sblashkov.yesnorandomizer.history.HistoryOutcome
import com.sblashkov.yesnorandomizer.history.ResultCard
import com.sblashkov.yesnorandomizer.history.ResultCardVisual
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.mode.DecisionTool
import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.tallyEntries
import com.sblashkov.yesnorandomizer.review.ReviewPromptController
import com.sblashkov.yesnorandomizer.translation.GoogleTranslationAttribution
import com.sblashkov.yesnorandomizer.translation.QuestionTranslationDownloadDialog
import com.sblashkov.yesnorandomizer.translation.QuestionTranslationStatus
import com.sblashkov.yesnorandomizer.translation.QuestionTranslationSupport
import com.sblashkov.yesnorandomizer.translation.QuestionViewModel
import com.sblashkov.yesnorandomizer.ui.ActivePresetPill
import com.sblashkov.yesnorandomizer.ui.AnswerWheel
import com.sblashkov.yesnorandomizer.ui.AppNavigation
import com.sblashkov.yesnorandomizer.ui.AppSettings
import com.sblashkov.yesnorandomizer.ui.DECISION_ROUTE
import com.sblashkov.yesnorandomizer.ui.DecideButtonMode
import com.sblashkov.yesnorandomizer.ui.DecisionHistoryScreen
import com.sblashkov.yesnorandomizer.ui.DecisionLayout
import com.sblashkov.yesnorandomizer.ui.DiceColors
import com.sblashkov.yesnorandomizer.ui.DiceLabels
import com.sblashkov.yesnorandomizer.ui.DiceSnapshot
import com.sblashkov.yesnorandomizer.ui.DieEditorScreen
import com.sblashkov.yesnorandomizer.ui.DieModePickerDialog
import com.sblashkov.yesnorandomizer.ui.FEEDBACK_EMAIL
import com.sblashkov.yesnorandomizer.ui.HISTORY_ROUTE
import com.sblashkov.yesnorandomizer.ui.LanguagePicker
import com.sblashkov.yesnorandomizer.ui.MORE_APPS_URL
import com.sblashkov.yesnorandomizer.ui.PRIVACY_POLICY_URL
import com.sblashkov.yesnorandomizer.ui.RollTallySheet
import com.sblashkov.yesnorandomizer.ui.RollTallySummary
import com.sblashkov.yesnorandomizer.ui.SETTINGS_ROUTE
import com.sblashkov.yesnorandomizer.ui.SettingsButton
import com.sblashkov.yesnorandomizer.ui.SettingsScreen
import com.sblashkov.yesnorandomizer.ui.ShakeToRollEffect
import com.sblashkov.yesnorandomizer.ui.ToolModeSwitcher
import com.sblashkov.yesnorandomizer.ui.WheelEditorScreen
import com.sblashkov.yesnorandomizer.ui.WheelEliminationDock
import com.sblashkov.yesnorandomizer.ui.WheelModePickerDialog
import com.sblashkov.yesnorandomizer.ui.WheelNoteDialog
import com.sblashkov.yesnorandomizer.ui.WheelSnapshot
import com.sblashkov.yesnorandomizer.ui.WheelStageCaption
import com.sblashkov.yesnorandomizer.ui.openDieEditor
import com.sblashkov.yesnorandomizer.ui.openWheelEditor
import com.sblashkov.yesnorandomizer.ui.readAppSettings
import com.sblashkov.yesnorandomizer.ui.rememberPresetAnswerDiceState
import com.sblashkov.yesnorandomizer.ui.rememberPresetAnswerWheelState
import com.sblashkov.yesnorandomizer.ui.theme.YesnorandomizerTheme
import com.sblashkov.yesnorandomizer.ui.writeHapticsEnabled
import com.sblashkov.yesnorandomizer.ui.writeRollSpeed
import com.sblashkov.yesnorandomizer.ui.writeShakeEnabled
import com.sblashkov.yesnorandomizer.ui.writeShakeSensitivity
import com.sblashkov.yesnorandomizer.ui.writeSoundEnabled
import com.sblashkov.yesnorandomizer.widget.DecisionAccent
import com.sblashkov.yesnorandomizer.widget.DecisionAppWidgetProvider
import com.sblashkov.yesnorandomizer.widget.DecisionTileService
import com.sblashkov.yesnorandomizer.widget.EXTRA_FOCUS_QUESTION
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import com.sblashkov.yesnorandomizer.widget.QuickDecisionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import android.graphics.drawable.Icon as AndroidIcon

class MainActivity : ComponentActivity() {
  private var showPictureInPicture by mutableStateOf(false)
  private var isEnteringPictureInPicture by mutableStateOf(false)
  private var answerBounds: Rect? = null
  private var refreshActionBitmap: Bitmap? = null
  private var resumeSyncSequence by mutableIntStateOf(0)
  private var pendingFocusQuestion = false
  private var pendingHideImeOnFocus = false
  private var dieWindowFocused by mutableStateOf(false)

  private fun supportsPictureInPicture(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

  @RequiresApi(Build.VERSION_CODES.O)
  private fun buildPictureInPictureParams(actionMode: DecideButtonMode): PictureInPictureParams {
    val params = PictureInPictureParams.Builder().setAspectRatio(Rational(1, 1))
    val isRestore = actionMode == DecideButtonMode.RESTORE
    val actionName = if (isRestore) ACTION_RESTORE_WHEEL else ACTION_NEW_ANSWER
    val requestCode = if (isRestore) 1 else 0
    val actionIntent = PendingIntent.getBroadcast(
      this, requestCode, Intent(actionName).setPackage(packageName),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val actionLabel = getString(
      when (actionMode) {
        DecideButtonMode.RESTORE -> R.string.wheel_restore_short
        DecideButtonMode.PICK_LAST -> R.string.wheel_pick_last
        DecideButtonMode.DECIDE -> R.string.pip_new_answer
      }
    )
    refreshActionBitmap?.let { bitmap ->
      params.setActions(
        listOf(
          RemoteAction(
            AndroidIcon.createWithBitmap(bitmap), actionLabel, actionLabel, actionIntent
          )
        )
      )
    }
    answerBounds?.takeUnless { it.isEmpty }?.let { params.setSourceRectHint(it) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      // A static answer is pinned only on request; use a crossfade when resizing text.
      params.setAutoEnterEnabled(false).setSeamlessResizeEnabled(false)
    }
    return params.build()
  }

  private fun pinAnswer(actionMode: DecideButtonMode = DecideButtonMode.DECIDE) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !supportsPictureInPicture()) return

    // Hide the answer during the system's crop/resize animation, including on
    // versions without the early onPictureInPictureUiStateChanged callback.
    isEnteringPictureInPicture = true
    val entered = try {
      enterPictureInPictureMode(buildPictureInPictureParams(actionMode))
    } catch (_: IllegalStateException) {
      false
    }
    if (!entered) {
      isEnteringPictureInPicture = false
      Toast.makeText(this, R.string.pip_unavailable, Toast.LENGTH_LONG).show()
    }
  }

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    showPictureInPicture = isInPictureInPictureMode
    // This callback marks the end of the entry animation. Compose can now lay
    // out the answer in the final PiP bounds instead of the full-screen crop.
    isEnteringPictureInPicture = false
  }

  override fun onPictureInPictureUiStateChanged(pipState: PictureInPictureUiState) {
    super.onPictureInPictureUiStateChanged(pipState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
      pipState.isTransitioningToPip
    ) {
      isEnteringPictureInPicture = true
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    // Set the locale before the activity is created.
    applySavedAppLanguage()
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) {
      consumeExternalLaunchIntent(intent)
    }
    showPictureInPicture = isInPictureInPictureMode
    // Bar backgrounds and cutout behavior come from the versioned window theme.
    // Avoid the deprecated bar-color setters in Activity.enableEdgeToEdge().
    WindowCompat.setDecorFitsSystemWindows(window, false)
    updateSystemBarAppearance()
    setContent {
      YesnorandomizerTheme {
        Surface(
          modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background
        ) {
          YesNoScreen()
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    consumeExternalLaunchIntent(intent)
    resumeSyncSequence++
  }

  override fun onResume() {
    super.onResume()
    resumeSyncSequence++
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    dieWindowFocused = hasFocus
    if (hasFocus) {
      resumeSyncSequence++
      if (pendingHideImeOnFocus) {
        pendingHideImeOnFocus = false
        hideSoftKeyboardNow()
      }
    }
  }

  private fun hideSoftKeyboardNow() {
    val decor = window.decorView
    WindowCompat.getInsetsController(window, decor).hide(WindowInsetsCompat.Type.ime())
    getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(decor.windowToken, 0)
  }

  private fun scheduleHideSoftKeyboardAfterDialog() {
    pendingHideImeOnFocus = true
    hideSoftKeyboardNow()
    window.decorView.post { hideSoftKeyboardNow() }
    window.decorView.postDelayed({ hideSoftKeyboardNow() }, 90L)
  }

  private fun consumeExternalLaunchIntent(launchIntent: Intent?) {
    if (launchIntent == null) return
    val focusQuestion = launchIntent.getBooleanExtra(EXTRA_FOCUS_QUESTION, false)
    launchIntent.removeExtra(EXTRA_FOCUS_QUESTION)
    if (focusQuestion) {
      pendingFocusQuestion = true
    }
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    // Also apply the locale on configuration changes.
    applySavedAppLanguage()
    updateSystemBarAppearance()
  }

  private fun updateSystemBarAppearance() {
    val isDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
    WindowCompat.getInsetsController(window, window.decorView).apply {
      isAppearanceLightStatusBars = !isDark
      isAppearanceLightNavigationBars = !isDark
    }
  }

  @Composable
  fun YesNoScreen() {
    val isInPreview = LocalInspectionMode.current
    val navController = rememberNavController()
    val navEntry by navController.currentBackStackEntryAsState()
    val onDecisionScreen = isInPreview || navEntry?.destination?.route == DECISION_ROUTE
    var previewQuestion by rememberSaveable { mutableStateOf("") }
    val questionModel = if (isInPreview) null else viewModel<QuestionViewModel>()
    val questionState = questionModel?.state
    val question = questionState?.question?.text ?: previewQuestion
    var presetVersion by remember { mutableIntStateOf(0) }
    val allPresets = remember(
      isInPreview,
      LocalConfiguration.current.locales,
      presetVersion,
      resumeSyncSequence
    ) {
      if (isInPreview) listOf(DieMechanics.previewYesNoPreset())
      else QuickDecisionStore(this@MainActivity).readAllPresets(this@MainActivity)
    }
    val dicePresets = remember(allPresets) {
      allPresets.filter { it.tool == DecisionTool.DICE }
    }
    val wheelPresets = remember(allPresets) {
      allPresets.filter { it.tool == DecisionTool.WHEEL }
    }
    val activePreset = remember(allPresets, presetVersion, resumeSyncSequence) {
      if (isInPreview) allPresets.first()
      else {
        val activeId = QuickDecisionStore(this@MainActivity).activeModeId()
        allPresets.firstOrNull { it.id == activeId } ?: allPresets.first()
      }
    }
    val activeTool = activePreset.tool
    val previousTool = remember(presetVersion, resumeSyncSequence, isInPreview) {
      if (isInPreview) null else QuickDecisionStore(this@MainActivity).previousTool()
    }
    var hasSeenWheelHint by remember {
      mutableStateOf(
        if (isInPreview) true else QuickDecisionStore(this@MainActivity).hasSeenWheelHint()
      )
    }
    var showWheelNoteDialog by rememberSaveable { mutableStateOf(false) }
    val initialGlobal = remember {
      if (isInPreview) QuickDecisionState()
      else QuickDecisionStore(this@MainActivity).readActiveState(activePreset.id)
    }
    var tallyState by remember { mutableStateOf(initialGlobal) }
    var lastSyncedRevision by rememberSaveable { mutableLongStateOf(initialGlobal.revision) }
    var lastSyncedModeId by rememberSaveable { mutableStateOf(initialGlobal.modeId) }
    var eliminationEnabled by remember {
      mutableStateOf(
        if (isInPreview || !activePreset.isWheel) false
        else QuickDecisionStore(this@MainActivity).isEliminationEnabled(activePreset.id)
      )
    }
    var eliminatedKeys by remember {
      mutableStateOf(
        if (isInPreview || !activePreset.isWheel) emptySet()
        else QuickDecisionStore(this@MainActivity).readEliminatedKeys(activePreset.id)
      )
    }
    val reviewController = remember(isInPreview) {
      if (isInPreview) null else ReviewPromptController(this)
    }
    val decisionStore = remember { if (isInPreview) null else QuickDecisionStore(this) }
    val historyStore = remember { if (isInPreview) null else DecisionHistoryStore(this) }
    var rollQuestion by remember { mutableStateOf("") }

    fun handleCommittedDecision(
      rolledPreset: DiePreset,
      committedOption: com.sblashkov.yesnorandomizer.mode.DieOption,
      method: RollMethod
    ) {
      if (decisionStore != null) {
        val updated = decisionStore.recordAppOptionOutcome(
          option = committedOption,
          modeId = rolledPreset.id,
          question = rollQuestion,
          method = method
        )
        if (rolledPreset.isWheel && decisionStore.isEliminationEnabled(rolledPreset.id)) {
          eliminatedKeys = decisionStore.recordEliminatedKey(rolledPreset.id, committedOption.key)
        }
        tallyState = updated
        lastSyncedRevision = updated.revision
        lastSyncedModeId = updated.modeId
        DecisionAppWidgetProvider.updateAllWidgets(this)
        DecisionTileService.requestTileRefresh(this)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
          navController.currentDestination?.route == DECISION_ROUTE &&
          !showPictureInPicture && !isEnteringPictureInPicture
        ) {
          reviewController?.onRollLanded(this, resolveVersionCode())
        } else {
          reviewController?.onBackgroundRollCompleted()
        }
      }
    }

    val initialDicePreset = remember {
      if (activePreset.tool == DecisionTool.DICE) activePreset
      else dicePresets.firstOrNull() ?: activePreset
    }
    val initialWheelPreset = remember {
      if (activePreset.tool == DecisionTool.WHEEL) activePreset
      else wheelPresets.firstOrNull() ?: activePreset
    }

    val diceState = rememberPresetAnswerDiceState(
      initialPreset = initialDicePreset,
      initialOutcomeKey = if (activePreset.tool == DecisionTool.DICE) initialGlobal.outcomeKey else null,
      onRollStarted = { rollQuestion = decisionStore?.readQuestionSnapshot()?.original.orEmpty() },
      onOptionCommitted = ::handleCommittedDecision
    )

    val wheelState = rememberPresetAnswerWheelState(
      initialPreset = initialWheelPreset,
      initialOutcomeKey = if (activePreset.tool == DecisionTool.WHEEL) initialGlobal.outcomeKey else null,
      initialEliminatedKeys = eliminatedKeys,
      onSpinStarted = { rollQuestion = decisionStore?.readQuestionSnapshot()?.original.orEmpty() },
      onOptionCommitted = ::handleCommittedDecision
    )

    val isBusy =
      if (activeTool == DecisionTool.WHEEL) wheelState.isSpinning else diceState.isRolling

    if (!isInPreview) {
      DisposableEffect(diceState, wheelState) {
        val observer = LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_STOP) {
            diceState.settleForBackground()
            wheelState.settleForBackground()
          }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
      }
    }

    LaunchedEffect(activePreset) {
      if (activePreset.isWheel) {
        val storeElimEnabled = decisionStore?.isEliminationEnabled(activePreset.id) ?: false
        val storeElimKeys = decisionStore?.readEliminatedKeys(activePreset.id).orEmpty()
        eliminationEnabled = storeElimEnabled
        eliminatedKeys = storeElimKeys
        (val id, val options) = wheelState.activePreset
        val structureUnchanged = id == activePreset.id && options == activePreset.options
        wheelState.syncPreset(
          preset = activePreset,
          eliminated = storeElimKeys,
          desiredOutcomeKey = tallyState.outcomeKey,
          snapToDesiredOutcome = !structureUnchanged
        )
      } else {
        eliminationEnabled = false
        eliminatedKeys = emptySet()
        val existing = diceState.activePreset
        val structureUnchanged = existing != null &&
            existing.id == activePreset.id &&
            existing.options.map { it.key to it.clampedWeight } ==
            activePreset.options.map { it.key to it.clampedWeight }
        diceState.syncPreset(
          preset = activePreset,
          desiredOutcomeKey = tallyState.outcomeKey,
          snapToDesiredOutcome = !structureUnchanged
        )
      }
    }

    val scrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val questionFocusRequester = remember { FocusRequester() }
    val resultFocusRequester = remember { FocusRequester() }
    val legacyFocus = Build.VERSION.SDK_INT < Build.VERSION_CODES.P
    var showDiePicker by rememberSaveable { mutableStateOf(false) }
    var showWheelPicker by rememberSaveable { mutableStateOf(false) }
    var showRollTally by rememberSaveable { mutableStateOf(false) }
    val shareScope = rememberCoroutineScope()
    var preparingCard by remember { mutableStateOf(false) }
    val diceScheme = MaterialTheme.colorScheme

    fun shareResultCard(
      outcome: HistoryOutcome,
      accent: DecisionAccent,
      visual: ResultCardVisual,
      question: () -> String
    ) {
      if (preparingCard) return
      val origin = navController.currentBackStackEntry
      val darkTheme = diceScheme.background.luminance() < 0.5f
      preparingCard = true
      shareScope.launch {
        try {
          val send = withContext(Dispatchers.IO) {
            ResultCard.createShareIntent(
              this@MainActivity,
              question(),
              outcome,
              accent,
              visual,
              darkTheme = darkTheme
            )
          }
          if (navController.currentBackStackEntry === origin &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            !showPictureInPicture && !isEnteringPictureInPicture
          ) {
            startActivity(Intent.createChooser(send, getString(R.string.history_share)))
          }
        } catch (_: IOException) {
          Toast.makeText(this@MainActivity, R.string.history_share_failed, Toast.LENGTH_SHORT)
            .show()
        } catch (_: ActivityNotFoundException) {
          Toast.makeText(this@MainActivity, R.string.history_share_failed, Toast.LENGTH_SHORT)
            .show()
        } finally {
          preparingCard = false
        }
      }
    }

    fun refreshSurfacesForActiveMode(snapStage: Boolean) {
      if (isInPreview) return
      val store = QuickDecisionStore(this@MainActivity)
      presetVersion++
      questionModel?.syncFromStoreIfChanged()
      val updatedPreset = store.readActivePreset(this@MainActivity)
      val updatedState = store.readActiveState(updatedPreset.id)
      tallyState = updatedState
      lastSyncedRevision = updatedState.revision
      lastSyncedModeId = updatedState.modeId
      if (updatedPreset.isWheel) {
        val updatedElimEnabled = store.isEliminationEnabled(updatedPreset.id)
        val updatedElimKeys = store.readEliminatedKeys(updatedPreset.id)
        eliminationEnabled = updatedElimEnabled
        eliminatedKeys = updatedElimKeys
        wheelState.syncPreset(
          preset = updatedPreset,
          eliminated = updatedElimKeys,
          desiredOutcomeKey = updatedState.outcomeKey,
          snapToDesiredOutcome = snapStage
        )
      } else {
        eliminationEnabled = false
        eliminatedKeys = emptySet()
        showWheelNoteDialog = false
        diceState.syncPreset(
          preset = updatedPreset,
          desiredOutcomeKey = updatedState.outcomeKey,
          snapToDesiredOutcome = snapStage
        )
      }
      DecisionAppWidgetProvider.updateAllWidgets(this@MainActivity)
      DecisionTileService.requestTileRefresh(this@MainActivity)
    }

    fun updateWheelElimination(enabled: Boolean) {
      decisionStore?.setEliminationEnabled(activePreset.id, enabled)
      eliminationEnabled = enabled
      eliminatedKeys = if (enabled) {
        decisionStore?.readEliminatedKeys(activePreset.id).orEmpty()
      } else emptySet()
      wheelState.syncPreset(
        preset = activePreset,
        eliminated = eliminatedKeys,
        desiredOutcomeKey = tallyState.outcomeKey,
        snapToDesiredOutcome = !enabled
      )
      DecisionAppWidgetProvider.updateAllWidgets(this@MainActivity)
      DecisionTileService.requestTileRefresh(this@MainActivity)
    }

    if (!isInPreview) {
      DisposableEffect(Unit) {
        val store = QuickDecisionStore(this@MainActivity)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
          resumeSyncSequence++
        }
        store.registerChangeListener(listener)
        onDispose { store.unregisterChangeListener(listener) }
      }
    }

    LaunchedEffect(resumeSyncSequence, onDecisionScreen) {
      val focusQuestion = onDecisionScreen && pendingFocusQuestion
      if (focusQuestion) pendingFocusQuestion = false
      if (!isInPreview) {
        questionModel?.syncFromStoreIfChanged()
        val store = QuickDecisionStore(this@MainActivity)
        val currentModeId = store.activeModeId()
        val currentPreset = store.readActivePreset(this@MainActivity)
        val latest = store.readActiveState(currentModeId)
        tallyState = latest
        val modeChanged = currentModeId != lastSyncedModeId
        if (currentPreset.isWheel) {
          val latestElimEnabled = store.isEliminationEnabled(currentModeId)
          val latestElimKeys = store.readEliminatedKeys(currentModeId)
          val elimChanged =
            latestElimEnabled != eliminationEnabled || latestElimKeys != eliminatedKeys
          eliminationEnabled = latestElimEnabled
          eliminatedKeys = latestElimKeys
          if (modeChanged || latest.revision != lastSyncedRevision || elimChanged) {
            lastSyncedModeId = currentModeId
            lastSyncedRevision = latest.revision
            if (latest.outcomeKey != null || modeChanged || elimChanged) {
              wheelState.syncPreset(
                preset = currentPreset,
                eliminated = latestElimKeys,
                desiredOutcomeKey = latest.outcomeKey,
                snapToDesiredOutcome = (!wheelState.isSpinning && !wheelState.isMorphing) || modeChanged
              )
            }
          }
        } else {
          eliminationEnabled = false
          eliminatedKeys = emptySet()
          if (modeChanged || latest.revision != lastSyncedRevision) {
            lastSyncedModeId = currentModeId
            lastSyncedRevision = latest.revision
            if (latest.outcomeKey != null || modeChanged) {
              diceState.syncPreset(
                preset = currentPreset,
                desiredOutcomeKey = latest.outcomeKey,
                snapToDesiredOutcome = true
              )
            } else if (diceState.isRolling) {
              diceState.syncPreset(
                preset = currentPreset,
                desiredOutcomeKey = diceState.activeOption?.key,
                snapToDesiredOutcome = true
              )
            }
          }
        }
      }
      if (focusQuestion) {
        if (activeTool == DecisionTool.WHEEL) {
          showWheelNoteDialog = true
        } else {
          val _ = runCatching {
            questionFocusRequester.requestFocus()
            keyboardController?.show()
          }
        }
      }
    }
    val currentLanguage = remember(LocalConfiguration.current.locales, resumeSyncSequence) {
      if (isInPreview) "en" else resolveSavedAppLanguage()
    }
    var previousLanguage by remember { mutableStateOf(currentLanguage) }
    var appSettings by remember {
      mutableStateOf(
        if (isInPreview) AppSettings()
        else getSharedPreferences(PREFS_NAME, MODE_PRIVATE).readAppSettings()
      )
    }

    val wheelTotalActive =
      if (activeTool == DecisionTool.WHEEL) activePreset.activeOptions.size else 0
    val wheelEliminatedCount = if (activeTool == DecisionTool.WHEEL && eliminationEnabled) {
      activePreset.activeOptions.count { it.key in eliminatedKeys }
    } else 0
    val wheelRemaining = (wheelTotalActive - wheelEliminatedCount).coerceAtLeast(0)
    val isWheelRoundComplete = activeTool == DecisionTool.WHEEL &&
        eliminationEnabled &&
        wheelTotalActive > 0 &&
        wheelRemaining == 0
    val isWheelFinalPick = activeTool == DecisionTool.WHEEL &&
        eliminationEnabled &&
        wheelRemaining == 1 &&
        wheelTotalActive > 1
    val primaryActionMode = when {
      isWheelRoundComplete -> DecideButtonMode.RESTORE
      isWheelFinalPick -> DecideButtonMode.PICK_LAST
      else -> DecideButtonMode.DECIDE
    }

    fun prepareEliminatedKeysForNextSpin(preset: DiePreset): Set<String> {
      if (!preset.isWheel || decisionStore == null || !decisionStore.isEliminationEnabled(preset.id)) {
        return emptySet()
      }
      return decisionStore.readEliminatedKeys(preset.id)
    }

    fun triggerDecision(preset: DiePreset = activePreset, method: RollMethod = RollMethod.RANDOM) {
      if (!hasSeenWheelHint) {
        hasSeenWheelHint = true
        decisionStore?.markWheelHintSeen()
      }
      if (preset.isWheel) {
        if (decisionStore?.isEliminationRoundComplete(preset) == true) return
        val effectiveEliminated = prepareEliminatedKeysForNextSpin(preset)
        val eligible = WheelMechanics.eligibleOptions(preset.options, effectiveEliminated)
        val selectedOption = DieMechanics.chooseWeightedOption(
          options = eligible,
          maxWeight = preset.maxOptionWeight
        )
        wheelState.spinToOption(
          selectedOption = selectedOption,
          speed = appSettings.rollSpeed,
          method = method,
          nextEliminatedKeys = effectiveEliminated
        )
      } else {
        diceState.rollToOption(
          selectedOption = DieMechanics.chooseWeightedOption(preset.options),
          durationMillis = appSettings.rollSpeed.durationMillis,
          method = method
        )
      }
    }

    val sensorManager = remember(isInPreview) {
      if (isInPreview) null else getSystemService(SensorManager::class.java)
    }
    val accelerometer =
      remember(sensorManager) { sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val keyboardOpen =
      appSettings.shakeEnabled && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    ShakeToRollEffect(
      manager = sensorManager,
      accelerometer = accelerometer,
      lifecycle = lifecycle,
      enabled = onDecisionScreen && appSettings.shakeEnabled && dieWindowFocused && !keyboardOpen &&
          !showPictureInPicture && !isEnteringPictureInPicture && !isWheelRoundComplete,
      sensitivity = appSettings.shakeSensitivity
    ) {
      if (onDecisionScreen && hasWindowFocus() && !showPictureInPicture &&
        !isEnteringPictureInPicture && !isBusy && !isWheelRoundComplete
      ) {
        focusManager.clearFocus()
        triggerDecision(method = RollMethod.SHAKE)
      }
    }
    if (onDecisionScreen && questionModel != null &&
      questionState?.status == QuestionTranslationStatus.DownloadRequired
    ) {
      SoundEffectOnInteraction(enabled = appSettings.soundEnabled) {
        QuestionTranslationDownloadDialog(
          questionModel::approveDownload,
          questionModel::declineDownload
        )
      }
    }
    val appVersion = remember(isInPreview) {
      if (isInPreview) "" else resolveVersionName()
    }

    LaunchedEffect(reviewController) {
      reviewController?.onAppOpened()
    }

    LaunchedEffect(questionModel, currentLanguage) {
      if (previousLanguage == currentLanguage) questionModel?.updateSelectedLanguage(currentLanguage)
      else if (!isInPreview) {
        questionModel?.changeLanguage(currentLanguage)
        DecisionAppWidgetProvider.updateAllWidgets(this@MainActivity)
        DecisionTileService.requestTileRefresh(this@MainActivity)
      }
      previousLanguage = currentLanguage
    }

    // Use Google's Material Refresh icon for the native PiP RemoteAction. The
    // painter is rasterized once because RemoteAction accepts a native Bitmap.
    val refreshPainter = rememberVectorPainter(Icons.Default.Refresh)
    val refreshBitmap = remember(refreshPainter) { renderActionIcon(refreshPainter) }
    SideEffect { refreshActionBitmap = refreshBitmap }

    // Keep PiP RemoteAction synced between "New answer", "Pick last", and "Restore" during Elimination mode.
    LaunchedEffect(showPictureInPicture, primaryActionMode, refreshBitmap) {
      if (!isInPreview && showPictureInPicture && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val _ = runCatching {
          setPictureInPictureParams(buildPictureInPictureParams(primaryActionMode))
        }
      }
    }

    // Keep the receiver alive while the activity is paused in PiP, and release
    // it with this screen. The PendingIntent lets System UI invoke this private action.
    if (!isInPreview) {
      DisposableEffect(diceState, wheelState) {
        val receiver = object : BroadcastReceiver() {
          override fun onReceive(context: Context, intent: Intent) {
            if (!isInPictureInPictureMode || isEnteringPictureInPicture) return
            when (intent.action) {
              ACTION_RESTORE_WHEEL -> {
                val store = QuickDecisionStore(this@MainActivity)
                val preset = store.readActivePreset(this@MainActivity)
                if (preset.isWheel) {
                  store.clearEliminatedKeys(preset.id)
                  eliminatedKeys = emptySet()
                  val currentState = store.readActiveState(preset.id)
                  wheelState.syncPreset(
                    preset = preset,
                    eliminated = emptySet(),
                    desiredOutcomeKey = currentState.outcomeKey,
                    snapToDesiredOutcome = true
                  )
                  DecisionAppWidgetProvider.updateAllWidgets(this@MainActivity)
                  DecisionTileService.requestTileRefresh(this@MainActivity)
                }
              }

              ACTION_NEW_ANSWER -> {
                val store = QuickDecisionStore(this@MainActivity)
                val preset = store.readActivePreset(this@MainActivity)
                if (store.isEliminationRoundComplete(preset)) return
                val selectedOption = if (preset.isWheel) {
                  val currentElim = if (store.isEliminationEnabled(preset.id)) {
                    store.readEliminatedKeys(preset.id)
                  } else emptySet()
                  val chosen = DieMechanics.chooseWeightedOption(
                    options = WheelMechanics.eligibleOptions(preset.options, currentElim),
                    maxWeight = preset.maxOptionWeight
                  )
                  wheelState.syncPreset(
                    preset,
                    currentElim,
                    desiredOutcomeKey = null,
                    snapToDesiredOutcome = true
                  )
                  wheelState.spinToOption(
                    selectedOption = chosen,
                    speed = appSettings.rollSpeed,
                    animate = false,
                    nextEliminatedKeys = currentElim
                  )
                  if (store.isEliminationEnabled(preset.id)) {
                    eliminatedKeys = store.recordEliminatedKey(preset.id, chosen.key)
                  }
                  chosen
                } else {
                  val chosen = DieMechanics.chooseWeightedOption(preset.options)
                  // Update the shared result and landing immediately; the cube is hidden.
                  if (diceState.activePreset != preset) {
                    diceState.syncPreset(
                      preset,
                      desiredOutcomeKey = null,
                      snapToDesiredOutcome = true
                    )
                  }
                  diceState.rollToOption(chosen, animate = false)
                  chosen
                }
                val updated = store.recordAppOptionOutcome(selectedOption, preset.id)
                reviewController?.onBackgroundRollCompleted()
                tallyState = updated
                lastSyncedRevision = updated.revision
                lastSyncedModeId = updated.modeId
                DecisionAppWidgetProvider.updateAllWidgets(this@MainActivity)
                DecisionTileService.requestTileRefresh(this@MainActivity)
              }
            }
          }
        }
        ContextCompat.registerReceiver(
          this@MainActivity,
          receiver,
          IntentFilter().apply {
            addAction(ACTION_NEW_ANSWER)
            addAction(ACTION_RESTORE_WHEEL)
          },
          ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { unregisterReceiver(receiver) }
      }
    }

    // Keep the screen state above this branch so entering/exiting PiP retains the roll.
    if (isEnteringPictureInPicture && !isInPreview) {
      Box(
        Modifier
          .fillMaxSize()
          .testTag("pip-transition")
      )
      return
    }
    if (showPictureInPicture && !isInPreview) {
      val colorScheme = MaterialTheme.colorScheme
      val currentOption =
        if (activeTool == DecisionTool.WHEEL) wheelState.activeOption else diceState.activeOption
      val animKey =
        if (activeTool == DecisionTool.WHEEL) wheelState.answerGeneration else diceState.answerGeneration
      val slot = currentOption?.paletteSlot
        ?: if (diceState.answer == R.string.yes_value) DiePaletteSlot.SLOT_0 else DiePaletteSlot.SLOT_1
      val pipContextLabel =
        if (question.isBlank() && (activePreset.isWheel || !activePreset.isDefaultEqualYesNo)) {
          activePreset.title
        } else null
      val pipStatusLabel = if (activeTool == DecisionTool.WHEEL && eliminationEnabled) {
        val totalActive = activePreset.activeOptions.size
        val activeEliminatedCount = activePreset.activeOptions.count { it.key in eliminatedKeys }
        val remaining = (totalActive - activeEliminatedCount).coerceAtLeast(0)
        stringResource(R.string.wheel_remaining_left, remaining, totalActive)
      } else null
      PinnedAnswer(
        question = question,
        answerLabel = currentOption?.label ?: stringResource(diceState.answer),
        answerColor = slot.swatchColor(colorScheme),
        translatedQuestion = questionState?.question?.translated == true,
        contextLabel = pipContextLabel,
        statusLabel = pipStatusLabel,
        toolIconRes = if (activeTool == DecisionTool.WHEEL) R.drawable.ic_wheel else R.drawable.ic_qs_dice,
        animationKey = animKey,
        modifier = Modifier.fillMaxSize()
      )
      return
    }

    // When Sound effects is off, suppress Compose interaction clicks across the app
    // and its dialogs too; when on, normal controls follow Android Touch sounds while
    // Decide! stays silent on tap and plays only the die landing click on settle.
    val platformHaptics = LocalHapticFeedback.current
    val hostView = LocalView.current
    val effectiveHaptics = remember(appSettings.hapticsEnabled, platformHaptics) {
      if (appSettings.hapticsEnabled) platformHaptics else NoOpHapticFeedback
    }

    var restorePulseTrigger by remember { mutableIntStateOf(0) }

    fun restoreWheelEliminated() {
      decisionStore?.clearEliminatedKeys(activePreset.id)
      eliminatedKeys = emptySet()
      if (appSettings.hapticsEnabled) {
        val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          HapticFeedbackConstants.CONFIRM
        } else {
          HapticFeedbackConstants.CONTEXT_CLICK
        }
        hostView.performHapticFeedback(haptic)
      }
      wheelState.animateRestoreEliminated(activePreset, appSettings.rollSpeed)
      DecisionAppWidgetProvider.updateAllWidgets(this@MainActivity)
      DecisionTileService.requestTileRefresh(this@MainActivity)
    }

    fun signalRoundCompleteLocked() {
      restorePulseTrigger++
      if (appSettings.hapticsEnabled) {
        val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          HapticFeedbackConstants.REJECT
        } else {
          HapticFeedbackConstants.CLOCK_TICK
        }
        hostView.performHapticFeedback(haptic)
      }
    }
    CompositionLocalProvider(LocalHapticFeedback provides effectiveHaptics) {
      SoundEffectOnInteraction(enabled = appSettings.soundEnabled) {
        val decisionContent: @Composable () -> Unit = {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .safeDrawingPadding()
              .testTag("safe-content")
          ) {
            if (onDecisionScreen && showDiePicker) {
              DieModePickerDialog(
                activePresetId = activePreset.id,
                allPresets = dicePresets,
                onSelectPreset = { presetId ->
                  showDiePicker = false
                  decisionStore?.setActiveModeId(presetId)
                  refreshSurfacesForActiveMode(snapStage = true)
                },
                onEditPreset = { navController.openDieEditor(it) },
                onNewCustomPreset = { navController.openDieEditor() },
                onDeleteCustomPreset = { presetId ->
                  decisionStore?.deleteCustomPreset(presetId)
                  refreshSurfacesForActiveMode(snapStage = true)
                },
                onDismiss = { showDiePicker = false }
              )
            }
            if (onDecisionScreen && showWheelPicker) {
              WheelModePickerDialog(
                activePresetId = activePreset.id,
                wheelPresets = wheelPresets,
                eliminationEnabled = eliminationEnabled,
                onToggleElimination = ::updateWheelElimination,
                onSelectPreset = { presetId ->
                  showWheelPicker = false
                  decisionStore?.setActiveModeId(presetId)
                  refreshSurfacesForActiveMode(snapStage = true)
                },
                onDuplicatePreset = { starterId ->
                  showWheelPicker = false
                  navController.openWheelEditor(duplicateFromId = starterId)
                },
                onEditPreset = { navController.openWheelEditor(presetId = it) },
                onNewCustomWheel = { navController.openWheelEditor() },
                onDeleteCustomWheel = { presetId ->
                  decisionStore?.deleteCustomWheel(presetId)
                  refreshSurfacesForActiveMode(snapStage = true)
                },
                onDismiss = { showWheelPicker = false }
              )
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                ToolModeSwitcher(
                  activeTool = activeTool,
                  previousTool = previousTool,
                  enabled = !isBusy,
                  showWheelHint = !hasSeenWheelHint && !isInPreview,
                  hapticsEnabled = appSettings.hapticsEnabled,
                  onSelectTool = { targetTool ->
                    if (!isInPreview && targetTool != activeTool) {
                      focusManager.clearFocus()
                      keyboardController?.hide()
                      showWheelNoteDialog = false
                      decisionStore?.switchTool(targetTool)
                      if (targetTool == DecisionTool.WHEEL) {
                        hasSeenWheelHint = true
                      }
                      refreshSurfacesForActiveMode(snapStage = true)
                    }
                  },
                  onDismissWheelHint = {
                    hasSeenWheelHint = true
                    decisionStore?.markWheelHintSeen()
                  }
                )
                ActivePresetPill(
                  activePreset = activePreset,
                  enabled = !isBusy,
                  onClick = {
                    if (!isInPreview) {
                      focusManager.clearFocus()
                      keyboardController?.hide()
                      if (!hasSeenWheelHint) {
                        hasSeenWheelHint = true
                        decisionStore?.markWheelHintSeen()
                      }
                      if (activeTool == DecisionTool.WHEEL) {
                        showWheelPicker = true
                      } else {
                        showDiePicker = true
                      }
                    }
                  },
                  modifier = Modifier.weight(1f, fill = false)
                )
              }
              if (!isInPreview) {
                IconButton(
                  onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    navController.navigate(HISTORY_ROUTE) { launchSingleTop = true }
                  },
                  modifier = Modifier.testTag("decision-history")
                ) {
                  Icon(
                    painter = painterResource(R.drawable.ic_history),
                    contentDescription = stringResource(R.string.history_title)
                  )
                }
              }
              SettingsButton {
                if (!isInPreview) {
                  focusManager.clearFocus()
                  keyboardController?.hide()
                  navController.navigate(SETTINGS_ROUTE) { launchSingleTop = true }
                }
              }
            }

            if (showRollTally && onDecisionScreen) {
              RollTallySheet(
                preset = activePreset,
                state = tallyState,
                onDismiss = { showRollTally = false },
                canReset = !isBusy,
                eliminatedKeys = eliminatedKeys,
                eliminationEnabled = eliminationEnabled,
                onToggleElimination = if (activePreset.isWheel) ::updateWheelElimination else null,
                onRestoreEliminated = if (activePreset.isWheel) ::restoreWheelEliminated else null,
                onReset = {
                  if (decisionStore == null) {
                    tallyState = QuickDecisionState()
                    eliminatedKeys = emptySet()
                  } else {
                    val updated = decisionStore.resetActiveMode(activePreset.id)
                    tallyState = updated
                    eliminatedKeys = emptySet()
                    lastSyncedRevision = updated.revision
                    if (activePreset.isWheel) {
                      wheelState.syncPreset(
                        preset = activePreset,
                        eliminated = emptySet(),
                        desiredOutcomeKey = null,
                        snapToDesiredOutcome = true
                      )
                    }
                    DecisionAppWidgetProvider.updateAllWidgets(this@MainActivity)
                    DecisionTileService.requestTileRefresh(this@MainActivity)
                  }
                }
              )
            }

            if (showWheelNoteDialog && onDecisionScreen && activeTool == DecisionTool.WHEEL) {
              WheelNoteDialog(
                note = question,
                presetTitle = activePreset.title,
                onNoteChange = {
                  if (questionModel == null) previewQuestion = it else questionModel.edit(it)
                },
                questionSupport = if (questionState != null) {
                  {
                    QuestionTranslationSupport(
                      questionState,
                      onShowOriginal = { questionModel.showOriginal() },
                      onRetry = { questionModel.changeLanguage(currentLanguage) },
                      onTranslate = questionModel::translateQuestion
                    )
                  }
                } else null,
                onDismiss = {
                  showWheelNoteDialog = false
                  focusManager.clearFocus(force = true)
                  keyboardController?.hide()
                  scheduleHideSoftKeyboardAfterDialog()
                }
              )
            }

            val stageModifier = Modifier
              .then(
                if (legacyFocus) Modifier
                  .focusRequester(resultFocusRequester)
                  .focusable() else Modifier
              )
              .onGloballyPositioned { coordinates ->
                (val left, val top, val right, val bottom) = coordinates.boundsInWindow()
                answerBounds = Rect(
                  left.toInt(),
                  top.toInt(),
                  right.toInt(),
                  bottom.toInt()
                )
              }

            val hasCommittedWheelResult =
              activeTool == DecisionTool.WHEEL &&
                  tallyState.outcomeKey != null &&
                  tallyState.modeId == activePreset.id
            val isRtlLayout = LocalLayoutDirection.current == LayoutDirection.Rtl

            DecisionLayout(
              question = question,
              onQuestionChange = {
                if (!hasSeenWheelHint && it.isNotEmpty()) {
                  hasSeenWheelHint = true
                  decisionStore?.markWheelHintSeen()
                }
                if (questionModel == null) previewQuestion = it else questionModel.edit(it)
              },
              soundEnabled = appSettings.soundEnabled,
              hapticsEnabled = appSettings.hapticsEnabled,
              tallyTotal = tallyState.rollCount,
              tallyEntries = activePreset.tallyEntries(tallyState),
              showTallyLabels = activePreset.isBuiltIn && !activePreset.isWheel && activePreset.options.size <= 3,
              onShowTally = {
                focusManager.clearFocus()
                keyboardController?.hide()
                showRollTally = true
              },
              questionSupport = if (questionState != null) {
                {
                  QuestionTranslationSupport(
                    questionState,
                    onShowOriginal = { questionModel.showOriginal() },
                    onRetry = { questionModel.changeLanguage(currentLanguage) },
                    onTranslate = questionModel::translateQuestion
                  )
                }
              } else null,
              diceState = diceState,
              isBusy = isBusy,
              decideButtonMode = primaryActionMode,
              decideIconRes = if (activeTool == DecisionTool.WHEEL) R.drawable.ic_wheel else R.drawable.ic_qs_dice,
              questionLabelRes = if (activeTool == DecisionTool.WHEEL) R.string.wheel_note_hint else R.string.question_text_hint,
              compactNoteMode = activeTool == DecisionTool.WHEEL,
              translatedNote = questionState?.question?.translated == true,
              onOpenNoteEditor = {
                focusManager.clearFocus()
                showWheelNoteDialog = true
              },
              onClearNote = {
                if (questionModel == null) previewQuestion = "" else questionModel.edit("")
              },
              stageVisual = if (activeTool == DecisionTool.WHEEL) {
                { wheelSize ->
                  AnswerWheel(
                    state = wheelState,
                    onHubTap = {
                      if (!isBusy) {
                        focusManager.clearFocus()
                        WindowCompat.getInsetsController(window, window.decorView)
                          .hide(WindowInsetsCompat.Type.ime())
                        if (isWheelRoundComplete) {
                          signalRoundCompleteLocked()
                        } else {
                          triggerDecision()
                        }
                      }
                    },
                    onDragStartEliminatedKeys = {
                      prepareEliminatedKeysForNextSpin(activePreset)
                    },
                    hasCommittedResult = hasCommittedWheelResult,
                    interactionLocked = isWheelRoundComplete,
                    finalPickMode = isWheelFinalPick,
                    onLockedAttempt = ::signalRoundCompleteLocked,
                    rollSpeed = appSettings.rollSpeed,
                    modifier = stageModifier
                      .size(wheelSize)
                      .testTag("answer-wheel"),
                    soundEnabled = appSettings.soundEnabled,
                    hapticsEnabled = appSettings.hapticsEnabled
                  )
                }
              } else null,
              stageFooter = if (activeTool == DecisionTool.WHEEL) {
                {
                  WheelStageCaption(
                    hasCommittedResult = hasCommittedWheelResult,
                    isSpinning = wheelState.isSpinning,
                    willEliminateNext = eliminationEnabled &&
                        hasCommittedWheelResult &&
                        !isWheelFinalPick &&
                        wheelState.activeOption?.key in eliminatedKeys,
                    roundFinished = isWheelRoundComplete
                  )
                }
              } else null,
              stageUtilityBar = if (activeTool == DecisionTool.WHEEL) {
                {
                  if (eliminationEnabled) {
                    WheelEliminationDock(
                      remainingCount = wheelRemaining,
                      totalActiveCount = wheelTotalActive,
                      eliminatedCount = wheelEliminatedCount,
                      enabled = !isBusy,
                      onOpenTally = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showRollTally = true
                      },
                      onRestoreEliminated = ::restoreWheelEliminated,
                      pulseRestoreTrigger = restorePulseTrigger
                    )
                  } else if (tallyState.rollCount > 0) {
                    RollTallySummary(
                      total = tallyState.rollCount,
                      entries = activePreset.tallyEntries(tallyState),
                      showLabels = false,
                      onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showRollTally = true
                      },
                      isWheel = true
                    )
                  }
                }
              } else null,
              extraStageHeight = if (activeTool == DecisionTool.WHEEL) 26.dp else 0.dp,
              onDecide = {
                // Before Android 9 the window can restore focus to the question when it is cleared.
                if (!legacyFocus || !resultFocusRequester.requestFocus()) {
                  focusManager.clearFocus()
                }
                WindowCompat.getInsetsController(window, window.decorView)
                  .hide(WindowInsetsCompat.Type.ime())
                if (isWheelRoundComplete) {
                  restoreWheelEliminated()
                } else {
                  triggerDecision()
                }
              },
              scrollState = scrollState,
              modifier = Modifier.weight(1f),
              questionModifier = Modifier.focusRequester(questionFocusRequester),
              diceModifier = stageModifier.testTag("answer-dice")
            ) {
              if (!isInPreview) {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(
                    8.dp,
                    Alignment.CenterHorizontally
                  )
                ) {
                  // Keep this control in the layout during every roll to avoid recentering.
                  if (supportsPictureInPicture()) {
                    TextButton(
                      enabled = !isBusy,
                      onClick = {
                        focusManager.clearFocus()
                        pinAnswer(actionMode = primaryActionMode)
                      },
                      modifier = Modifier.testTag("pin-answer")
                    ) {
                      Icon(
                        painter = painterResource(R.drawable.ic_pip),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                      )
                      Spacer(Modifier.width(6.dp))
                      Text(stringResource(R.string.pip_button_text))
                    }
                  }
                  val outcomeKey = tallyState.outcomeKey
                  val displayedOptionKey = if (activeTool == DecisionTool.WHEEL) {
                    wheelState.activeOption?.key
                  } else {
                    diceState.activeOption?.key
                  }
                  val shareDescription = stringResource(R.string.history_share)
                  TextButton(
                    enabled = !preparingCard && !isBusy && outcomeKey != null &&
                        tallyState.modeId == activePreset.id && displayedOptionKey == outcomeKey,
                    onClick = {
                      val result = tallyState
                      result.outcomeKey?.let { key ->
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        val visual = if (activeTool == DecisionTool.WHEEL) {
                          ResultCardVisual.Wheel(
                            WheelSnapshot(
                              slices = wheelState.slices,
                              rotationDegrees = wheelState.rotationDegrees,
                              colorScheme = diceScheme,
                              presetTitle = activePreset.title,
                              isRtl = isRtlLayout
                            )
                          )
                        } else {
                          ResultCardVisual.Dice(
                            DiceSnapshot(
                              DiceColors.fromScheme(diceScheme),
                              DiceLabels.forPreset(
                                this@MainActivity,
                                diceState.activePreset,
                                diceScheme
                              ),
                              diceState.orientation
                            )
                          )
                        }
                        shareResultCard(
                          HistoryOutcome(key, result.customLabel),
                          result.accent,
                          visual
                        ) {
                          historyStore?.read()?.questionFor(result).orEmpty()
                        }
                      }
                    },
                    modifier = Modifier
                      .semantics { contentDescription = shareDescription }
                      .testTag("share-answer")
                  ) {
                    Icon(
                      imageVector = Icons.Default.Share,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.share_button_text))
                  }
                }
              }
            }
          }
        }
        if (isInPreview) {
          decisionContent()
        } else {
          AppNavigation(
            controller = navController,
            decision = decisionContent,
            settings = {
              val prefs = remember { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }
              SettingsScreen(
                settings = appSettings,
                appVersion = appVersion,
                onRollSpeedChange = { speed ->
                  appSettings = appSettings.copy(rollSpeed = speed)
                  prefs.writeRollSpeed(speed)
                },
                onSoundEnabledChange = { enabled ->
                  appSettings = appSettings.copy(soundEnabled = enabled)
                  prefs.writeSoundEnabled(enabled)
                },
                onHapticsEnabledChange = { enabled ->
                  appSettings = appSettings.copy(hapticsEnabled = enabled)
                  prefs.writeHapticsEnabled(enabled)
                },
                shakeAvailable = accelerometer != null,
                onShakeEnabledChange = { enabled ->
                  appSettings = appSettings.copy(shakeEnabled = enabled)
                  prefs.writeShakeEnabled(enabled)
                },
                onShakeSensitivityChange = { sensitivity ->
                  appSettings = appSettings.copy(shakeSensitivity = sensitivity)
                  prefs.writeShakeSensitivity(sensitivity)
                },
                onSendFeedback = { openFeedbackEmail(appVersion) },
                onOpenPrivacyPolicy = ::openPrivacyPolicy,
                onOpenMoreApps = ::openMoreApps,
                onBack = { navController.popBackStack() },
                onAddWidget = { requestPinDecisionWidget() },
                translationEnabled = questionState?.translationEnabled ?: true,
                onTranslationEnabledChange = questionModel?.let { it::setTranslationEnabled },
                appLanguage = {
                  LanguagePicker(
                    languages = languageNames,
                    selected = appLanguageOverride(),
                    onSelect = { languageCode ->
                      if (languageCode == currentLanguage) questionModel?.changeLanguage(
                        currentLanguage
                      )
                      selectAppLanguage(languageCode)
                      applySavedAppLanguage()
                      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        // Update Compose on Android versions without per-app locales.
                        window.decorView.layoutDirection = resources.configuration.layoutDirection
                        window.decorView.dispatchConfigurationChanged(Configuration(resources.configuration))
                      }
                      resumeSyncSequence++
                    }
                  )
                }
              )
            },
            history = {
              val store = checkNotNull(historyStore)
              var history by remember(resumeSyncSequence, tallyState.revision) {
                mutableStateOf(store.read())
              }
              DecisionHistoryScreen(
                history = history,
                activePreset = activePreset,
                presets = allPresets,
                canRoll = !isBusy,
                onBack = { navController.popBackStack() },
                onFavorite = { id ->
                  val updated = store.toggleFavorite(id)
                  if (updated == history && history.favorites.size >= FAVORITE_ROLL_LIMIT) {
                    Toast.makeText(
                      this@MainActivity,
                      getString(R.string.history_favorite_limit, FAVORITE_ROLL_LIMIT),
                      Toast.LENGTH_SHORT
                    ).show()
                  }
                  history = updated
                },
                onReroll = { (val modeId, val question1 = question) ->
                  val preset = allPresets.firstOrNull { it.id == modeId }
                  if (preset != null && !isBusy) {
                    navController.popBackStack()
                    focusManager.clearFocus()
                    if (preset.id != activePreset.id) {
                      decisionStore?.setActiveModeId(preset.id)
                      refreshSurfacesForActiveMode(snapStage = true)
                    }
                    if (preset.isWheel && decisionStore?.isEliminationRoundComplete(preset) == true) {
                      decisionStore.clearEliminatedKeys(preset.id)
                      eliminatedKeys = emptySet()
                    }
                    questionModel?.edit(question1)
                    triggerDecision(preset)
                  }
                },
                onShare = { entry ->
                  val preset = allPresets.firstOrNull { it.id == entry.modeId }
                  val visual =
                    ResultCard.historyVisual(this@MainActivity, entry, preset, diceScheme)
                  shareResultCard(entry.outcome, entry.accent, visual) { entry.question }
                },
                onClear = {
                  store.clear()
                  history = store.read()
                }
              )
            },
            dieEditor = { presetId ->
              val preset = dicePresets.firstOrNull { it.id == presetId }
              if (presetId != null && (preset == null || preset.isBuiltIn)) {
                LaunchedEffect(presetId) { navController.popBackStack() }
              } else {
                DieEditorScreen(
                  existingPreset = preset,
                  onCancel = { navController.popBackStack() },
                  onSaveCustom = { id, title, options ->
                    decisionStore?.let { store ->
                      val saved = store.saveCustomPreset(id, title, options)
                      if (saved != null) {
                        if (id == null) {
                          store.setActiveModeId(saved.id)
                          showDiePicker = false
                        }
                        refreshSurfacesForActiveMode(snapStage = true)
                        navController.popBackStack()
                      }
                    }
                  }
                )
              }
            },
            wheelEditor = { presetId, duplicateFromId ->
              val existing = wheelPresets.firstOrNull { it.id == presetId }
              val duplicate = wheelPresets.firstOrNull { it.id == duplicateFromId }
              if ((presetId != null && (existing == null || existing.isBuiltIn)) ||
                (duplicateFromId != null && duplicate == null)
              ) {
                LaunchedEffect(presetId, duplicateFromId) { navController.popBackStack() }
              } else {
                val initialElimination = (existing ?: duplicate)?.let {
                  decisionStore?.isEliminationEnabled(it.id)
                } ?: false
                WheelEditorScreen(
                  existingPreset = existing,
                  duplicateFrom = duplicate,
                  initialEliminationEnabled = initialElimination,
                  soundEnabled = appSettings.soundEnabled,
                  hapticsEnabled = appSettings.hapticsEnabled,
                  onCancel = { navController.popBackStack() },
                  onSaveWheel = { id, title, slices, elimEnabled ->
                    decisionStore?.let { store ->
                      val saved = store.saveCustomWheel(id, title, slices)
                      if (saved != null) {
                        store.setEliminationEnabled(saved.id, elimEnabled)
                        if (id == null) {
                          store.setActiveModeId(saved.id)
                          showWheelPicker = false
                        }
                        refreshSurfacesForActiveMode(snapStage = true)
                        navController.popBackStack()
                      }
                    }
                  }
                )
              }
            }
          )
        }
      }
    }
  }

  private fun renderActionIcon(painter: Painter): Bitmap {
    val size = 48
    val image = ImageBitmap(size, size)
    CanvasDrawScope().draw(
      density = androidx.compose.ui.unit.Density(1f),
      layoutDirection = LayoutDirection.Ltr,
      canvas = Canvas(image),
      size = Size(size.toFloat(), size.toFloat())
    ) {
      with(painter) {
        draw(
          size = Size(size.toFloat(), size.toFloat()),
          colorFilter = ColorFilter.tint(Color.White)
        )
      }
    }
    return image.asAndroidBitmap()
  }

  private fun resolveVersionName(): String = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
      @Suppress("DEPRECATION")
      packageManager.getPackageInfo(packageName, 0)
    }
    info.versionName.orEmpty()
  }.getOrDefault("")

  private fun resolveVersionCode(): Long = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
      @Suppress("DEPRECATION")
      packageManager.getPackageInfo(packageName, 0)
    }
    PackageInfoCompat.getLongVersionCode(info)
  }.getOrDefault(0L)

  private fun requestPinDecisionWidget() {
    val manager = AppWidgetManager.getInstance(this)
    val provider = ComponentName(this, DecisionAppWidgetProvider::class.java)
    val pinned = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      manager.isRequestPinAppWidgetSupported
    ) {
      runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
    } else {
      false
    }
    if (!pinned) {
      Toast.makeText(this, R.string.add_widget_unsupported, Toast.LENGTH_LONG).show()
    }
  }

  private fun openPrivacyPolicy() {
    val _ = runCatching {
      startActivity(Intent(Intent.ACTION_VIEW, PRIVACY_POLICY_URL.toUri()))
    }.onFailure {
      Toast.makeText(this, R.string.privacy_policy_unavailable, Toast.LENGTH_LONG).show()
    }
  }

  private fun openMoreApps() {
    val _ = runCatching {
      startActivity(Intent(Intent.ACTION_VIEW, MORE_APPS_URL.toUri()))
    }.onFailure {
      Toast.makeText(this, R.string.more_apps_unavailable, Toast.LENGTH_LONG).show()
    }
  }

  private fun openFeedbackEmail(versionName: String) {
    val label = getString(R.string.app_name)
    val subject = if (versionName.isBlank()) label else "$label ($versionName)"
    val mailto = "mailto:$FEEDBACK_EMAIL?subject=${Uri.encode(subject)}".toUri()
    val _ = runCatching {
      startActivity(Intent(Intent.ACTION_SENDTO, mailto))
    }.onFailure {
      Toast.makeText(this, R.string.feedback_unavailable, Toast.LENGTH_LONG).show()
    }
  }

  @Preview(showBackground = true)
  @Composable
  fun DefaultPreview() {
    YesnorandomizerTheme {
      YesNoScreen()
    }
  }

  private companion object {
    const val ACTION_NEW_ANSWER = "com.sblashkov.yesnorandomizer.NEW_ANSWER"
    const val ACTION_RESTORE_WHEEL = "com.sblashkov.yesnorandomizer.RESTORE_WHEEL"
    const val PREFS_NAME = APP_PREFS_NAME
    val languageNames = SUPPORTED_LANGUAGES
  }
}

@Composable
internal fun PinnedAnswer(
  question: String,
  @StringRes answer: Int,
  modifier: Modifier = Modifier,
  animationKey: Int = 0,
  translatedQuestion: Boolean = false
) {
  PinnedAnswer(
    question = question,
    answerLabel = stringResource(answer),
    answerColor = if (answer == R.string.yes_value) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.tertiary
    },
    modifier = modifier,
    animationKey = animationKey,
    translatedQuestion = translatedQuestion
  )
}

@Composable
internal fun PinnedAnswer(
  question: String,
  answerLabel: String,
  answerColor: Color,
  modifier: Modifier = Modifier,
  animationKey: Int = 0,
  translatedQuestion: Boolean = false,
  contextLabel: String? = null,
  statusLabel: String? = null,
  @DrawableRes toolIconRes: Int? = R.drawable.ic_qs_dice
) {
  Box(
    modifier = modifier.testTag("pinned-answer"),
    contentAlignment = Alignment.Center
  ) {
    if (toolIconRes != null) {
      Icon(
        painter = painterResource(toolIconRes),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(start = 10.dp, top = 8.dp)
          .size(14.dp)
          .testTag("pinned-tool-icon")
      )
    }
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 12.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      if (question.isNotBlank()) {
        Text(
          text = question,
          style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        if (translatedQuestion) {
          GoogleTranslationAttribution(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(4.dp))
      } else if (!contextLabel.isNullOrBlank()) {
        Text(
          text = contextLabel,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("pinned-context-label")
        )
        Spacer(Modifier.height(2.dp))
      }
      AnimatedContent(
        targetState = Triple(answerLabel, answerColor, animationKey),
        transitionSpec = {
          (fadeIn(animationSpec = tween(260)) +
              scaleIn(initialScale = 0.65f, animationSpec = tween(260)) +
              slideInVertically(animationSpec = tween(260)) { height -> height / 2 }) togetherWith
              (fadeOut(animationSpec = tween(180)) +
                  scaleOut(targetScale = 1.25f, animationSpec = tween(180)) +
                  slideOutVertically(animationSpec = tween(180)) { height -> -height / 3 })
        },
        label = "pinned-answer-change"
      ) { [label, color, _] ->
        Text(
          text = label,
          style = MaterialTheme.typography.headlineLarge,
          color = color,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("answer-text")
        )
      }
      if (!statusLabel.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = statusLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("pinned-status-label")
        )
      }
    }
  }
}

private object NoOpHapticFeedback : HapticFeedback {
  override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}
