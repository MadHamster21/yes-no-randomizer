package com.sblashkov.yesnorandomizer.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.WheelSlice
import kotlin.math.atan2
import kotlin.math.hypot

@Composable
internal fun AnswerWheel(
  state: AnswerWheelState,
  onHubTap: () -> Unit,
  onDragStartEliminatedKeys: () -> Set<String>,
  modifier: Modifier = Modifier,
  hasCommittedResult: Boolean = false,
  soundEnabled: Boolean = true,
  hapticsEnabled: Boolean = true
) {
  val context = LocalContext.current
  val view = LocalView.current
  val isInPreview = LocalInspectionMode.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val colorScheme = MaterialTheme.colorScheme
  val typeface = remember(context) {
    runCatching { ResourcesCompat.getFont(context, R.font.nunito_extra_bold) }.getOrNull()
  }
  val soundPlayer = remember(context, isInPreview) {
    if (isInPreview) null else WheelSoundPlayer(context)
  }
  DisposableEffect(soundPlayer) {
    onDispose { soundPlayer?.close() }
  }

  val currentSoundEnabled by rememberUpdatedState(soundEnabled)
  val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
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

  val accessibilityLabel = stringResource(R.string.wheel_result_accessibility)
  val spinActionLabel = stringResource(R.string.wheel_spin_action)
  val currentAnswer = if (hasCommittedResult) state.activeOption?.label.orEmpty() else ""
  val highlightIdx = if (hasCommittedResult && !state.isSpinning) {
    WheelMechanics.sliceIndexAtRotation(state.slices, state.rotationDegrees)
  } else {
    -1
  }

  Box(
    modifier = modifier
      .size(300.dp)
      .wheelGestures(
        state = state,
        onHubTap = { currentOnHubTap() },
        onDragStartEliminatedKeys = { currentEliminatedProvider() }
      )
      .semantics {
        contentDescription = accessibilityLabel
        if (currentAnswer.isNotEmpty()) stateDescription = currentAnswer
        liveRegion = LiveRegionMode.Polite
        onClick(label = spinActionLabel) {
          currentOnHubTap()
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
          pegAngles = state.pegAngles,
          rotationDeg = state.rotationDegrees,
          pointerDeflectionDeg = state.pointerDeflectionDeg,
          colorScheme = colorScheme,
          typeface = typeface,
          isCompactPreview = false,
          highlightSliceIndex = highlightIdx
        )
      }
    }
  }
}

/**
 * Compact interactive ceramic preview wheel for the Wheel Editor: draggable 360° with
 * zero sound, haptics, or decision-store side effects.
 */
@Composable
internal fun WheelPreviewCanvas(
  slices: List<WheelSlice>,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val typeface = remember(context) {
    runCatching { ResourcesCompat.getFont(context, R.font.nunito_extra_bold) }.getOrNull()
  }
  val pegAngles = remember(slices) { WheelMechanics.pegAngles(slices) }
  var previewRotation by remember { mutableFloatStateOf(0f) }
  val previewDescription = stringResource(R.string.wheel_preview_accessibility)

  Box(
    modifier = modifier
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val cx = size.width / 2f
          val cy = size.height / 2f + size.height * 0.032f
          var lastAngle = polarAngleDegrees(down.position.x - cx, down.position.y - cy)
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val dx = change.position.x - cx
            val dy = change.position.y - cy
            if (hypot(dx, dy) > 8f) {
              val angle = polarAngleDegrees(dx, dy)
              val delta = shortestAngleDelta(lastAngle, angle)
              previewRotation = (previewRotation + delta) % 360f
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
          pegAngles = pegAngles,
          rotationDeg = previewRotation,
          pointerDeflectionDeg = 0f,
          colorScheme = colorScheme,
          typeface = typeface,
          isCompactPreview = true
        )
      }
    }
  }
}

/**
 * Editorial winner readout below the ceramic wheel:
 * - Before first spin: calm neutral cue teaching direct flick/tap interaction (no false winner).
 * - After settle: borderless soft enamel-tinted capsule with Nunito ExtraBold display type so
 *   non-interactive output stays visually distinct from clickable controls.
 */
@Composable
internal fun WheelWinnerBanner(
  option: DieOption?,
  hasCommittedResult: Boolean,
  isSpinning: Boolean,
  answerGeneration: Int,
  willEliminateNext: Boolean = false,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  val isDark = colors.background.luminance() < 0.5f
  val displayFamily = remember { FontFamily(Font(R.font.nunito_extra_bold, FontWeight.ExtraBold)) }

  if (!hasCommittedResult && !isSpinning) {
    Box(
      modifier = modifier
        .heightIn(min = 42.dp)
        .padding(horizontal = 12.dp)
        .testTag("wheel-winner-banner"),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = stringResource(R.string.wheel_idle_prompt),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("wheel-winner-text")
      )
    }
    return
  }

  val label = option?.label?.takeIf { it.isNotBlank() } ?: return
  val (accentBg, _) = option.paletteSlot.faceColors(colors)
  val tintFill = accentBg.copy(alpha = if (isDark) 0.22f else 0.12f)

  Surface(
    shape = CircleShape,
    color = if (isSpinning) colors.surfaceContainerLow else tintFill,
    border = null,
    modifier = modifier
      .widthIn(min = 124.dp, max = 360.dp)
      .heightIn(min = 44.dp)
      .testTag("wheel-winner-banner")
  ) {
    AnimatedContent(
      targetState = Triple(label, accentBg, answerGeneration),
      transitionSpec = {
        (fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180))) togetherWith
            (fadeOut(tween(120)) + scaleOut(targetScale = 1.04f, animationSpec = tween(120)))
      },
      label = "wheel-winner-transition"
    ) { (displayLabel, swatch, _) ->
      Row(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
      ) {
        Box(
          modifier = Modifier
            .size(11.dp)
            .clip(CircleShape)
            .background(swatch)
        )
        Spacer(Modifier.width(10.dp))
        Text(
          text = displayLabel,
          style = MaterialTheme.typography.titleMedium.copy(
            fontFamily = displayFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 19.sp,
            textDirection = TextDirection.Content
          ),
          color = colors.onSurface,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("wheel-winner-text")
        )
        if (willEliminateNext && !isSpinning) {
          Spacer(Modifier.width(8.dp))
          Text(
            text = "· ${stringResource(R.string.wheel_out_next_badge)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

/**
 * Unified ceramic capsule utility bar below the wheel:
 * Remove-after-spin toggle chip + conditional Restore (N) button + optional compact Spin Tally pill.
 */
@Composable
internal fun WheelEliminationBar(
  eliminationEnabled: Boolean,
  eliminatedCount: Int,
  enabled: Boolean,
  onToggleElimination: (Boolean) -> Unit,
  onRestoreEliminated: () -> Unit,
  tallySlot: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    itemVerticalAlignment = Alignment.CenterVertically
  ) {
    FilterChip(
      selected = eliminationEnabled,
      enabled = enabled,
      onClick = { onToggleElimination(!eliminationEnabled) },
      shape = CircleShape,
      leadingIcon = {
        if (eliminationEnabled) {
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
        } else {
          Box(
            modifier = Modifier
              .size(14.dp)
              .clip(CircleShape)
              .background(Color.Transparent)
              .padding(1.dp)
          ) {
            Surface(
              shape = CircleShape,
              color = Color.Transparent,
              border = BorderStroke(1.5.dp, colors.onSurfaceVariant.copy(alpha = 0.65f)),
              modifier = Modifier.fillMaxSize()
            ) {}
          }
        }
      },
      label = {
        Text(
          text = stringResource(R.string.wheel_elimination_toggle),
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1
        )
      },
      colors = FilterChipDefaults.filterChipColors(
        containerColor = colors.surfaceContainerLow,
        labelColor = colors.onSurfaceVariant,
        selectedContainerColor = colors.secondaryContainer,
        selectedLabelColor = colors.onSecondaryContainer,
        selectedLeadingIconColor = colors.onSecondaryContainer
      ),
      border = FilterChipDefaults.filterChipBorder(
        enabled = enabled,
        selected = eliminationEnabled,
        borderColor = colors.outline.copy(alpha = 0.24f)
      ),
      modifier = Modifier.testTag("wheel-elimination-toggle")
    )
    if (eliminationEnabled && eliminatedCount > 0) {
      TextButton(
        enabled = enabled,
        onClick = onRestoreEliminated,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("wheel-restore-eliminated")
      ) {
        Icon(
          imageVector = Icons.Default.Refresh,
          contentDescription = null,
          modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
          text = stringResource(R.string.wheel_restore_eliminated, eliminatedCount),
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1
        )
      }
    }
    tallySlot?.invoke()
  }
}

private fun Modifier.wheelGestures(
  state: AnswerWheelState,
  onHubTap: () -> Unit,
  onDragStartEliminatedKeys: () -> Set<String>
): Modifier = pointerInput(state) {
  val touchSlop = viewConfiguration.touchSlop
  awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val side = minOf(size.width, size.height).toFloat()
    val cx = size.width / 2f
    val cy = size.height / 2f + side * 0.032f
    val outerR = side * 0.448f
    val hubTapRadius = outerR * 0.25f

    val downDx = down.position.x - cx
    val downDy = down.position.y - cy
    val downDist = hypot(downDx, downDy)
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
