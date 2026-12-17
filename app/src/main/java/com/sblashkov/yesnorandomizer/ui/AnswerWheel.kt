package com.sblashkov.yesnorandomizer.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.WheelSlice
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun AnswerWheel(
  state: AnswerWheelState,
  onHubTap: () -> Unit,
  onDragStartEliminatedKeys: () -> Set<String>,
  modifier: Modifier = Modifier,
  hasCommittedResult: Boolean = false,
  interactionLocked: Boolean = false,
  finalPickMode: Boolean = false,
  onLockedAttempt: () -> Unit = {},
  rollSpeed: RollSpeed = RollSpeed.CLASSIC,
  soundEnabled: Boolean = true,
  hapticsEnabled: Boolean = true
) {
  val context = LocalContext.current
  val view = LocalView.current
  val isInPreview = LocalInspectionMode.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val fontScale = LocalDensity.current.fontScale
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val colorScheme = MaterialTheme.colorScheme
  val typeface = remember(context) {
    runCatching { ResourcesCompat.getFont(context, R.font.nunito_extra_bold) }.getOrNull()
  }
  val displayFamily = remember { FontFamily(Font(R.font.nunito_extra_bold, FontWeight.ExtraBold)) }
  val soundPlayer = remember(context, isInPreview) {
    if (isInPreview) null else WheelSoundPlayer(context)
  }
  DisposableEffect(soundPlayer) {
    onDispose { soundPlayer?.close() }
  }

  val currentSoundEnabled by rememberUpdatedState(soundEnabled)
  val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
  val currentRollSpeed by rememberUpdatedState(rollSpeed)
  val currentInteractionLocked by rememberUpdatedState(interactionLocked)
  val currentFinalPickMode by rememberUpdatedState(finalPickMode)
  val currentOnLockedAttempt by rememberUpdatedState(onLockedAttempt)
  val currentOnHubTap by rememberUpdatedState(onHubTap)
  val currentEliminatedProvider by rememberUpdatedState(onDragStartEliminatedKeys)

  var deliveredTick by remember(state) { mutableIntStateOf(state.tickFeedback) }
  LaunchedEffect(state.tickFeedback) {
    if (deliveredTick != state.tickFeedback) {
      deliveredTick = state.tickFeedback
      if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        if (currentHapticsEnabled) {
          view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        if (currentSoundEnabled) {
          soundPlayer?.playTick(state.lastTickSpeedFactor)
        }
      }
    }
  }

  var deliveredSettle by remember(state) { mutableIntStateOf(state.settleFeedback) }
  LaunchedEffect(state.settleFeedback) {
    if (deliveredSettle != state.settleFeedback) {
      deliveredSettle = state.settleFeedback
      if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        if (currentHapticsEnabled) {
          val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
          } else {
            HapticFeedbackConstants.CONTEXT_CLICK
          }
          view.performHapticFeedback(haptic)
        }
        if (currentSoundEnabled) {
          soundPlayer?.playSettle()
        }
      }
    }
  }

  // Speed-calibrated on-wheel spotlight & glaze gleam that settles cleanly back to 100% brightness.
  val spotlightAnim = remember(state) { Animatable(0f) }
  val gleamAnim = remember(state) { Animatable(0f) }
  var lastSpotlightSettle by remember(state) { mutableIntStateOf(state.settleFeedback) }

  LaunchedEffect(state.settleFeedback, state.isSpinning, state.activePreset.id) {
    if (state.isSpinning) {
      spotlightAnim.snapTo(0f)
      gleamAnim.snapTo(0f)
      return@LaunchedEffect
    }
    if (state.settleFeedback == lastSpotlightSettle) {
      spotlightAnim.snapTo(0f)
      gleamAnim.snapTo(0f)
      return@LaunchedEffect
    }
    lastSpotlightSettle = state.settleFeedback
    spotlightAnim.snapTo(0f)
    gleamAnim.snapTo(0f)
    when (currentRollSpeed) {
      RollSpeed.INSTANT -> {
        spotlightAnim.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
        delay(80.milliseconds)
        spotlightAnim.animateTo(0f, tween(310, easing = LinearOutSlowInEasing))
      }

      RollSpeed.QUICK -> {
        spotlightAnim.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
        gleamAnim.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        gleamAnim.animateTo(0f, tween(200, easing = LinearOutSlowInEasing))
        delay(480.milliseconds)
        spotlightAnim.animateTo(0f, tween(370, easing = FastOutSlowInEasing))
      }

      RollSpeed.CLASSIC -> {
        spotlightAnim.animateTo(1f, tween(140, easing = FastOutSlowInEasing))
        repeat(2) {
          gleamAnim.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
          gleamAnim.animateTo(0f, tween(220, easing = LinearOutSlowInEasing))
        }
        delay(740.milliseconds)
        spotlightAnim.animateTo(0f, tween(440, easing = FastOutSlowInEasing))
      }
    }
  }

  var wheelSizePx by remember { mutableFloatStateOf(0f) }
  var dismissedCalloutGen by remember(state) { mutableIntStateOf(-1) }

  val accessibilityLabel = stringResource(R.string.wheel_result_accessibility)
  val spinActionLabel = stringResource(
    if (finalPickMode) R.string.wheel_pick_last else R.string.wheel_spin_action
  )
  val currentAnswer = if (hasCommittedResult) state.activeOption?.label.orEmpty() else ""
  val highlightIdx = if (hasCommittedResult && !state.isSpinning) {
    WheelMechanics.sliceIndexAtRotation(state.slices, state.rotationDegrees)
  } else {
    -1
  }

  val winnerOption = state.activeOption
  val showFloatingCallout = hasCommittedResult &&
      !state.isSpinning &&
      winnerOption != null &&
      winnerOption.label.isNotBlank() &&
      dismissedCalloutGen != state.answerGeneration &&
      wheelSizePx > 0f &&
      (fontScale >= 1.3f || WheelCanvasRenderer.winnerLabelNeedsCallout(
        sizePx = wheelSizePx,
        slices = state.slices,
        winnerIndex = highlightIdx,
        typeface = typeface
      ))

  Box(
    modifier = modifier
      .size(300.dp)
      .onSizeChanged { wheelSizePx = minOf(it.width, it.height).toFloat() }
      .wheelGestures(
        state = state,
        isLocked = { currentInteractionLocked },
        isFinalPick = { currentFinalPickMode },
        onLockedAttempt = { currentOnLockedAttempt() },
        onHubTap = { currentOnHubTap() },
        onDragStartEliminatedKeys = { currentEliminatedProvider() }
      )
      .semantics {
        contentDescription = accessibilityLabel
        if (currentAnswer.isNotEmpty()) stateDescription = currentAnswer
        liveRegion = LiveRegionMode.Polite
        onClick(label = spinActionLabel) {
          if (currentInteractionLocked) {
            currentOnLockedAttempt()
          } else {
            currentOnHubTap()
          }
          true
        }
      },
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val side = minOf(size.width, size.height)
      drawIntoCanvas { canvas ->
        WheelCanvasRenderer.drawWheel(
          canvas = canvas.nativeCanvas,
          sizePx = side,
          slices = state.slices,
          pegs = state.pegs,
          unitNotches = state.unitNotches,
          rotationDeg = state.rotationDegrees,
          pointerDeflectionDeg = state.pointerDeflectionDeg,
          colorScheme = colorScheme,
          typeface = typeface,
          isCompactPreview = false,
          isRtl = isRtl,
          highlightSliceIndex = highlightIdx,
          spotlightProgress = spotlightAnim.value,
          gleamProgress = gleamAnim.value,
          sliceLabelAlphas = state.sliceLabelAlphas,
          spokeAlpha = state.spokeAlpha,
          finaleHeroSlice = state.finaleHeroSlice,
          finaleHeroProgress = state.finaleHeroProgress
        )
      }
    }

    // Zero-shift floating ceramic callout only when the winning label was ellipsized/skipped or fontScale >= 1.3x.
    AnimatedVisibility(
      visible = showFloatingCallout,
      enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)),
      exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.96f, animationSpec = tween(120)),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
      if (winnerOption != null) {
        val [swatchBg, _] = winnerOption.paletteSlot.faceColors(colorScheme)
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
          border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.24f)),
          shadowElevation = 4.dp,
          modifier = Modifier
            .widthIn(max = 280.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { dismissedCalloutGen = state.answerGeneration }
            .testTag("wheel-winner-callout")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
          ) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(swatchBg)
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = winnerOption.label,
              style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = displayFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                textDirection = TextDirection.Content
              ),
              color = colorScheme.onSurface,
              textAlign = TextAlign.Center,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("wheel-winner-callout-text")
            )
          }
        }
      }
    }
  }
}

/**
 * Compact interactive ceramic preview wheel for the Wheel Editor: supports full 360° dragging,
 * tap-to-spin, and realistic coasting inertia physics with live peg-crossing haptics, tick audio,
 * and spring bezel-pawl kick (respecting [soundEnabled] and [hapticsEnabled]), with zero
 * decision-store or history side effects.
 */
@Composable
internal fun WheelPreviewCanvas(
  slices: List<WheelSlice>,
  modifier: Modifier = Modifier,
  soundEnabled: Boolean = true,
  hapticsEnabled: Boolean = true
) {
  val context = LocalContext.current
  val view = LocalView.current
  val isInPreview = LocalInspectionMode.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val colorScheme = MaterialTheme.colorScheme
  val scope = rememberCoroutineScope()
  val typeface = remember(context) {
    runCatching { ResourcesCompat.getFont(context, R.font.nunito_extra_bold) }.getOrNull()
  }
  val soundPlayer = remember(context, isInPreview) {
    if (isInPreview) null else WheelSoundPlayer(context)
  }
  DisposableEffect(soundPlayer) {
    onDispose { soundPlayer?.close() }
  }
  val pegs = remember(slices) { WheelMechanics.wheelPegs(slices) }
  val pegAngles = remember(pegs) { pegs.map { it.angleDeg } }
  val unitNotches = remember(slices) { WheelMechanics.unitNotchAngles(slices) }
  val currentPegAngles by rememberUpdatedState(pegAngles)
  val currentSound by rememberUpdatedState(soundEnabled)
  val currentHaptics by rememberUpdatedState(hapticsEnabled)

  var previewRotation by remember { mutableFloatStateOf(0f) }
  val previewDeflection = remember { Animatable(0f) }
  val previewJobs = remember { arrayOfNulls<Job>(2) }
  DisposableEffect(Unit) {
    onDispose {
      previewJobs[0]?.cancel()
      previewJobs[1]?.cancel()
    }
  }

  fun playPreviewTick(speedFactor: Float, spinDirection: Float) {
    if (currentHaptics) {
      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    if (currentSound) {
      soundPlayer?.playTick(speedFactor)
    }
    val kick = -(15f + speedFactor * 13f) * (if (spinDirection >= 0f) 1f else -1f)
    previewJobs[1]?.cancel()
    previewJobs[1] = scope.launch {
      previewDeflection.snapTo(kick)
      previewDeflection.animateTo(
        targetValue = 0f,
        animationSpec = spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium
        )
      )
    }
  }

  fun startPreviewCoast(angularVelocityDegPerSec: Float) {
    previewJobs[0]?.cancel()
    val clampedVel = angularVelocityDegPerSec.coerceIn(-2200f, 2200f)
    val absVel = abs(clampedVel)
    if (absVel < 75f) return
    val durationMs = (800 + (absVel / 2200f * 2000f).toInt()).coerceIn(800, 2800)
    val startRotation = previewRotation
    val targetRotation = startRotation + clampedVel * (durationMs / 1000f) * 0.42f
    val direction = sign(clampedVel)
    previewJobs[0] = scope.launch {
      var prev = startRotation
      val anim = Animatable(startRotation)
      anim.animateTo(
        targetValue = targetRotation,
        animationSpec = tween(durationMillis = durationMs, easing = PREVIEW_FLICK_EASING)
      ) {
        val current = value
        val frameDelta = current - prev
        val crossings = WheelMechanics.countPegCrossings(currentPegAngles, prev, current)
        previewRotation = current
        if (crossings > 0) {
          val speedFactor = (abs(frameDelta) / 14f).coerceIn(0.10f, 1f)
          playPreviewTick(speedFactor = speedFactor, spinDirection = direction)
        }
        prev = current
      }
      previewRotation = ((targetRotation % 360f) + 360f) % 360f
    }
  }

  val previewDescription = stringResource(R.string.wheel_preview_accessibility)

  Box(
    modifier = modifier
      .pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          previewJobs[0]?.cancel()
          val cx = size.width / 2f
          val cy = size.height / 2f
          var lastAngle = polarAngleDegrees(down.position.x - cx, down.position.y - cy)
          var cumulativeAngle = 0f
          var totalTravel = 0f
          var lastPos = down.position

          val timeSamples = LongArray(16)
          val angleSamples = FloatArray(16)
          var sampleCount = 0
          fun pushSample(uptimeMs: Long, angle: Float) {
            val idx = sampleCount % timeSamples.size
            timeSamples[idx] = uptimeMs
            angleSamples[idx] = angle
            sampleCount++
          }
          pushSample(down.uptimeMillis, 0f)

          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
              if (totalTravel <= touchSlop) {
                // Playful tap-to-spin impulse inside the editor preview.
                startPreviewCoast(950f + Random.nextFloat() * 450f)
              } else {
                val velocity = estimateAngularVelocity(timeSamples, angleSamples, sampleCount)
                startPreviewCoast(velocity)
              }
              break
            }
            val stepDist = hypot(change.position.x - lastPos.x, change.position.y - lastPos.y)
            totalTravel += stepDist
            lastPos = change.position

            val dx = change.position.x - cx
            val dy = change.position.y - cy
            if (hypot(dx, dy) > 8f) {
              val angle = polarAngleDegrees(dx, dy)
              val delta = shortestAngleDelta(lastAngle, angle)
              if (delta != 0f) {
                val prev = previewRotation
                val next = prev + delta
                previewRotation = next
                cumulativeAngle += delta
                pushSample(change.uptimeMillis, cumulativeAngle)
                val crossings = WheelMechanics.countPegCrossings(currentPegAngles, prev, next)
                if (crossings > 0) {
                  val speedFactor = (abs(delta) / 12f).coerceIn(0.12f, 1f)
                  playPreviewTick(speedFactor = speedFactor, spinDirection = sign(delta))
                }
              }
              lastAngle = angle
              change.consume()
            }
          }
        }
      }
      .semantics { contentDescription = previewDescription },
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val side = minOf(size.width, size.height)
      drawIntoCanvas { canvas ->
        WheelCanvasRenderer.drawWheel(
          canvas = canvas.nativeCanvas,
          sizePx = side,
          slices = slices,
          pegs = pegs,
          unitNotches = unitNotches,
          rotationDeg = previewRotation,
          pointerDeflectionDeg = previewDeflection.value,
          colorScheme = colorScheme,
          typeface = typeface,
          isCompactPreview = true,
          isRtl = isRtl
        )
      }
    }
  }
}

private val PREVIEW_FLICK_EASING = CubicBezierEasing(0.10f, 0.86f, 0.22f, 1.0f)

/**
 * Quiet fixed-height micro-caption directly under the wheel (0px layout jump across all states):
 * - Before spin 1: gentle flick/tap prompt.
 * - Elimination active on a settled winner: subtle "Out next spin" cue.
 * - Standard settled spins: clean empty air so the horizontal 9 o'clock wheel speaks for itself.
 */
@Composable
internal fun WheelStageCaption(
  hasCommittedResult: Boolean,
  isSpinning: Boolean,
  willEliminateNext: Boolean,
  roundFinished: Boolean = false,
  modifier: Modifier = Modifier
) {
  val captionText = when {
    !hasCommittedResult && !isSpinning -> stringResource(R.string.wheel_idle_prompt)
    roundFinished && hasCommittedResult && !isSpinning -> stringResource(R.string.wheel_round_complete)
    willEliminateNext && hasCommittedResult && !isSpinning -> stringResource(R.string.wheel_out_next_badge)
    else -> null
  }
  val captionColor = if (roundFinished && hasCommittedResult && !isSpinning) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.onSurfaceVariant
  }
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(22.dp)
      .padding(horizontal = 16.dp)
      .semantics(mergeDescendants = true) {}
      .testTag("wheel-stage-caption"),
    contentAlignment = Alignment.Center
  ) {
    if (captionText != null) {
      Text(
        text = captionText,
        style = MaterialTheme.typography.labelMedium,
        color = captionColor,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/**
 * Fixed-geometry split ceramic capsule for Elimination mode (`[ 4 / 6 left ▾ | ↻ Restore ]`).
 * Always mounted from Spin 0 with tabular numerals so the stage never shifts by even 1px.
 */
@Composable
internal fun WheelEliminationDock(
  remainingCount: Int,
  totalActiveCount: Int,
  eliminatedCount: Int,
  enabled: Boolean,
  onOpenTally: () -> Unit,
  onRestoreEliminated: () -> Unit,
  pulseRestoreTrigger: Int = 0,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  val restorePulseScale = remember { Animatable(1f) }
  LaunchedEffect(pulseRestoreTrigger) {
    if (pulseRestoreTrigger > 0) {
      restorePulseScale.snapTo(1f)
      restorePulseScale.animateTo(1.08f, tween(90, easing = FastOutSlowInEasing))
      restorePulseScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
  }
  val tallyTitle = stringResource(R.string.wheel_tally_title)
  val remainingLabel =
    stringResource(R.string.wheel_remaining_left, remainingCount, totalActiveCount)
  val restoreShort = stringResource(R.string.wheel_restore_short)
  val restoreAccessibility = if (eliminatedCount > 0) {
    stringResource(R.string.wheel_restore_eliminated, eliminatedCount)
  } else {
    restoreShort
  }
  val canRestore = enabled && eliminatedCount > 0
  val roundFinished = remainingCount == 0 && eliminatedCount > 0

  val tallyInteraction = remember { MutableInteractionSource() }
  val restoreInteraction = remember { MutableInteractionSource() }

  Box(
    modifier = modifier
      .height(48.dp)
      .testTag("wheel-elimination-dock"),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = CircleShape,
      color = colors.surfaceContainerLow,
      border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.22f)),
      modifier = Modifier
        .matchParentSize()
        .padding(vertical = 4.dp)
    ) {}
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier = Modifier
          .height(48.dp)
          .clickable(
            interactionSource = tallyInteraction,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClickLabel = tallyTitle
          ) {
            onOpenTally()
          }
          .semantics { contentDescription = "$tallyTitle, $remainingLabel" }
          .testTag("decision-tally-text"),
        contentAlignment = Alignment.Center
      ) {
        Row(
          modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
            .indication(tallyInteraction, ripple())
            .padding(start = 14.dp, end = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Text(
            text = remainingLabel,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = colors.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics {}
          )
          Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
          )
        }
      }

      Box(
        modifier = Modifier
          .width(1.dp)
          .height(18.dp)
          .background(colors.outline.copy(alpha = 0.22f))
      )

      val restoreContainer = if (roundFinished) colors.primaryContainer else Color.Transparent
      val restoreContent = when {
        roundFinished -> colors.onPrimaryContainer
        canRestore -> colors.onSurface
        else -> colors.onSurfaceVariant.copy(alpha = 0.38f)
      }
      Box(
        modifier = Modifier
          .height(48.dp)
          .clickable(
            interactionSource = restoreInteraction,
            indication = null,
            enabled = canRestore,
            role = Role.Button,
            onClickLabel = restoreAccessibility
          ) {
            onRestoreEliminated()
          }
          .semantics { contentDescription = restoreAccessibility }
          .testTag("wheel-restore-eliminated"),
        contentAlignment = Alignment.Center
      ) {
        Row(
          modifier = Modifier
            .height(40.dp)
            .graphicsLayer {
              scaleX = restorePulseScale.value
              scaleY = restorePulseScale.value
            }
            .clip(RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp))
            .background(restoreContainer)
            .indication(restoreInteraction, ripple())
            .padding(start = 10.dp, end = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = null,
            tint = restoreContent,
            modifier = Modifier.size(15.dp)
          )
          Text(
            text = restoreShort,
            style = MaterialTheme.typography.labelLarge,
            color = restoreContent,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics {}
          )
        }
      }
    }
  }
}

private fun Modifier.wheelGestures(
  state: AnswerWheelState,
  isLocked: () -> Boolean,
  isFinalPick: () -> Boolean,
  onLockedAttempt: () -> Unit,
  onHubTap: () -> Unit,
  onDragStartEliminatedKeys: () -> Set<String>
): Modifier = pointerInput(state) {
  val touchSlop = viewConfiguration.touchSlop
  awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val side = minOf(size.width, size.height).toFloat()
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerR = side * 0.452f
    val hubTapRadius = outerR * 0.25f

    val downDx = down.position.x - cx
    val downDy = down.position.y - cy
    val downDist = hypot(downDx, downDy)
    if (isLocked() || isFinalPick()) {
      val locked = isLocked()
      var notified = false
      var totalTravel = 0f
      var lastPos = down.position
      while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) {
          if (!notified && downDist <= outerR * 1.04f) {
            if (locked) onLockedAttempt() else onHubTap()
          }
          break
        }
        totalTravel += hypot(change.position.x - lastPos.x, change.position.y - lastPos.y)
        lastPos = change.position
        if (!notified && totalTravel > touchSlop && downDist <= outerR * 1.04f) {
          notified = true
          if (locked) onLockedAttempt() else onHubTap()
          change.consume()
        }
      }
      return@awaitEachGesture
    }
    val wasAlreadySpinning = state.isSpinning
    val startedOnHub = downDist <= hubTapRadius

    var dragStarted = false
    if (wasAlreadySpinning && !startedOnHub) {
      state.beginDrag(onDragStartEliminatedKeys())
      dragStarted = true
    }

    var lastAngle = polarAngleDegrees(downDx, downDy)
    var cumulativeAngle = 0f
    var totalTravel = 0f
    var lastPos = down.position

    val timeSamples = LongArray(16)
    val angleSamples = FloatArray(16)
    var sampleCount = 0
    fun pushSample(uptimeMs: Long, angle: Float) {
      val idx = sampleCount % timeSamples.size
      timeSamples[idx] = uptimeMs
      angleSamples[idx] = angle
      sampleCount++
    }
    pushSample(down.uptimeMillis, 0f)

    while (true) {
      val event = awaitPointerEvent()
      val change = event.changes.firstOrNull { it.id == down.id } ?: break
      if (!change.pressed) {
        if (dragStarted) {
          val velocity = estimateAngularVelocity(timeSamples, angleSamples, sampleCount)
          state.release(velocity)
        } else if (totalTravel <= touchSlop && (startedOnHub || downDist <= outerR * 1.02f)) {
          onHubTap()
        }
        break
      }

      val stepDist = hypot(change.position.x - lastPos.x, change.position.y - lastPos.y)
      totalTravel += stepDist
      lastPos = change.position

      if (!dragStarted && totalTravel > touchSlop) {
        state.beginDrag(onDragStartEliminatedKeys())
        dragStarted = true
        lastAngle = polarAngleDegrees(change.position.x - cx, change.position.y - cy)
        pushSample(change.uptimeMillis, cumulativeAngle)
      }

      if (dragStarted) {
        val dx = change.position.x - cx
        val dy = change.position.y - cy
        if (hypot(dx, dy) > outerR * 0.08f) {
          val angle = polarAngleDegrees(dx, dy)
          val delta = shortestAngleDelta(lastAngle, angle)
          if (delta != 0f) {
            cumulativeAngle += delta
            state.dragBy(delta)
            pushSample(change.uptimeMillis, cumulativeAngle)
          }
          lastAngle = angle
        }
        change.consume()
      }
    }
  }
}

private fun polarAngleDegrees(dx: Float, dy: Float): Float =
  Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

private fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
  var delta = toDeg - fromDeg
  while (delta > 180f) delta -= 360f
  while (delta < -180f) delta += 360f
  return delta
}

private fun estimateAngularVelocity(
  times: LongArray,
  angles: FloatArray,
  count: Int
): Float {
  if (count < 2) return 0f
  val size = times.size
  val newestIdx = (count - 1) % size
  val newestTime = times[newestIdx]
  val newestAngle = angles[newestIdx]

  val available = minOf(count, size)
  var anchorTime = newestTime
  var anchorAngle = newestAngle
  for (offset in 1 until available) {
    val idx = (count - 1 - offset) % size
    val dt = newestTime - times[idx]
    anchorTime = times[idx]
    anchorAngle = angles[idx]
    if (dt >= 75L) break
  }
  val dtMs = newestTime - anchorTime
  if (dtMs <= 4L) return 0f
  return (newestAngle - anchorAngle) * (1000f / dtMs.toFloat())
}
