package com.sblashkov.yesnorandomizer.ui

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DecisionTool
import com.sblashkov.yesnorandomizer.mode.DiePreset
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@DrawableRes
internal fun DecisionTool.iconRes(): Int = when (this) {
  DecisionTool.DICE -> R.drawable.ic_qs_dice
  DecisionTool.WHEEL -> R.drawable.ic_wheel
}

@StringRes
internal fun DecisionTool.labelRes(): Int = when (this) {
  DecisionTool.DICE -> R.string.tool_dice_label
  DecisionTool.WHEEL -> R.string.tool_wheel_label
}

internal fun resolveQuickSwitchTarget(
  activeTool: DecisionTool,
  previousTool: DecisionTool?,
  inRapidCycle: Boolean
): DecisionTool {
  val tools = DecisionTool.entries
  if (tools.size <= 1) return activeTool
  if (!inRapidCycle && previousTool != null && previousTool != activeTool) {
    return previousTool
  }
  val idx = tools.indexOf(activeTool).coerceAtLeast(0)
  return tools[(idx + 1) % tools.size]
}

/**
 * Compact tonal ceramic Tool Icon switcher in the top bar:
 * - Tap opens a rich dropdown listing every tool (icon + localized name).
 * - Vertical pull-down inside the button smart-switches to the previously used tool (MRU),
 *   and an immediate follow-up pull cycles sequentially across all tools.
 * - Optional one-time dismissible hint announces Spin the Wheel on first launch.
 */
@Composable
internal fun ToolModeSwitcher(
  activeTool: DecisionTool,
  previousTool: DecisionTool?,
  enabled: Boolean,
  showWheelHint: Boolean,
  hapticsEnabled: Boolean,
  onSelectTool: (DecisionTool) -> Unit,
  onDismissWheelHint: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  val view = LocalView.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()

  var menuExpanded by remember { mutableStateOf(false) }
  var lastQuickSwitchUptimeMs by remember { mutableLongStateOf(0L) }
  val pullOffsetPx = remember { Animatable(0f) }

  val currentActive by rememberUpdatedState(activeTool)
  val currentPrevious by rememberUpdatedState(previousTool)
  val currentEnabled by rememberUpdatedState(enabled)
  val currentHaptics by rememberUpdatedState(hapticsEnabled)
  val currentOnSelect by rememberUpdatedState(onSelectTool)

  val activeLabel = stringResource(activeTool.labelRes())
  val switchAccessibility = stringResource(R.string.tool_switch_accessibility)
  val quickTarget = resolveQuickSwitchTarget(
    activeTool = activeTool,
    previousTool = previousTool,
    inRapidCycle = false
  )
  val quickActionLabel = stringResource(
    R.string.tool_quick_switch_action,
    stringResource(quickTarget.labelRes())
  )

  fun triggerQuickSwitch() {
    if (!currentEnabled) return
    val now = SystemClock.uptimeMillis()
    val rapid = now - lastQuickSwitchUptimeMs in 1L..2_500L
    lastQuickSwitchUptimeMs = now
    val target = resolveQuickSwitchTarget(currentActive, currentPrevious, rapid)
    if (currentHaptics) {
      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    currentOnSelect(target)
  }

  val pullTriggerPx = with(density) { 22.dp.toPx() }
  val maxPullPx = with(density) { 30.dp.toPx() }
  val switcherInteraction = remember { MutableInteractionSource() }

  Box(modifier = modifier) {
    Box(
      modifier = Modifier
        .height(48.dp)
        .clickable(
          interactionSource = switcherInteraction,
          indication = null,
          enabled = enabled,
          role = Role.Button
        ) {
          menuExpanded = true
        }
        .pointerInput(pullTriggerPx, maxPullPx) {
          val touchSlop = viewConfiguration.touchSlop
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!currentEnabled) return@awaitEachGesture
            var totalDy = 0f
            var totalDx = 0f
            var draggingVertically = false
            var switchedDuringDrag = false
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (!change.pressed) {
                if (draggingVertically) {
                  scope.launch {
                    pullOffsetPx.animateTo(
                      0f,
                      spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                      )
                    )
                  }
                }
                break
              }
              val stepDx = change.position.x - change.previousPosition.x
              val stepDy = change.position.y - change.previousPosition.y
              totalDx += stepDx
              totalDy += stepDy
              if (!draggingVertically && totalDy > touchSlop && abs(totalDy) > abs(totalDx)) {
                draggingVertically = true
              }
              if (draggingVertically) {
                change.consume()
                val clamped = totalDy.coerceIn(0f, maxPullPx)
                scope.launch { pullOffsetPx.snapTo(clamped) }
                if (!switchedDuringDrag && totalDy >= pullTriggerPx) {
                  switchedDuringDrag = true
                  triggerQuickSwitch()
                }
              }
            }
          }
        }
        .semantics {
          contentDescription = switchAccessibility
          stateDescription = activeLabel
          role = Role.Button
          customActions = listOf(
            CustomAccessibilityAction(quickActionLabel) {
              triggerQuickSwitch()
              true
            }
          )
        }
        .testTag("tool-mode-switcher"),
      contentAlignment = Alignment.Center
    ) {
      Surface(
        shape = CircleShape,
        color = colors.primaryContainer,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.16f)),
        modifier = Modifier
          .height(40.dp)
          .clip(CircleShape)
          .indication(switcherInteraction, ripple())
      ) {
        Row(
          modifier = Modifier.padding(start = 11.dp, end = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center
        ) {
          Box(
            modifier = Modifier
              .size(22.dp)
              .clip(CircleShape),
            contentAlignment = Alignment.Center
          ) {
            AnimatedContent(
              targetState = activeTool,
              transitionSpec = {
                (slideInVertically(tween(170)) { -it } + fadeIn(tween(170))) togetherWith
                    (slideOutVertically(tween(140)) { it } + fadeOut(tween(140)))
              },
              label = "tool-icon-roll"
            ) { tool ->
              Icon(
                painter = painterResource(tool.iconRes()),
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier
                  .size(20.dp)
                  .graphicsLayer { translationY = pullOffsetPx.value * 0.35f }
              )
            }
          }
          Spacer(Modifier.width(2.dp))
          Icon(
            painter = painterResource(R.drawable.ic_unfold_more),
            contentDescription = null,
            tint = colors.onPrimaryContainer.copy(alpha = 0.72f),
            modifier = Modifier.size(14.dp)
          )
        }
      }
    }

    DropdownMenu(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
      modifier = Modifier.testTag("tool-mode-menu")
    ) {
      for (tool in DecisionTool.entries) {
        val isSelected = tool == activeTool
        val tag = if (tool == DecisionTool.WHEEL) "tool-switch-wheel" else "tool-switch-dice"
        DropdownMenuItem(
          text = {
            Text(
              text = stringResource(tool.labelRes()),
              style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
              ),
              color = if (isSelected) colors.primary else colors.onSurface
            )
          },
          leadingIcon = {
            Icon(
              painter = painterResource(tool.iconRes()),
              contentDescription = null,
              tint = if (isSelected) colors.primary else colors.onSurfaceVariant,
              modifier = Modifier.size(20.dp)
            )
          },
          trailingIcon = if (isSelected) {
            {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
              )
            }
          } else null,
          onClick = {
            menuExpanded = false
            if (tool != activeTool) {
              lastQuickSwitchUptimeMs = 0L
              onSelectTool(tool)
            }
          },
          modifier = Modifier.testTag(tag)
        )
      }
    }

    if (showWheelHint && !menuExpanded && activeTool == DecisionTool.DICE) {
      val offsetY = with(density) { 48.dp.roundToPx() }
      Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, offsetY),
        properties = PopupProperties(focusable = false)
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colors.inverseSurface,
          contentColor = colors.inverseOnSurface,
          shadowElevation = 4.dp,
          modifier = Modifier.testTag("wheel-discovery-hint")
        ) {
          Row(
            modifier = Modifier
              .clickable {
                onDismissWheelHint()
                onSelectTool(DecisionTool.WHEEL)
              }
              .padding(start = 12.dp, top = 7.dp, end = 6.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_wheel),
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Text(
              text = stringResource(R.string.tool_wheel_new_hint),
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1
            )
            Box(
              modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable { onDismissWheelHint() }
                .testTag("wheel-discovery-hint-dismiss"),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.close_label),
                modifier = Modifier.size(15.dp)
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Compact ceramic preset selector pill in the top bar right next to [ToolModeSwitcher].
 * Keeps `testTag("die-mode-button")` in Dice mode and `testTag("wheel-mode-button")` in Wheel mode.
 */
@Composable
internal fun ActivePresetPill(
  activePreset: DiePreset,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  val tag = if (activePreset.isWheel) "wheel-mode-button" else "die-mode-button"
  val previewOptions = activePreset.activeOptions.take(3)

  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = colors.surfaceContainerLow,
      contentColor = colors.onSurface
    ),
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.24f)),
    contentPadding = PaddingValues(start = 11.dp, top = 0.dp, end = 7.dp, bottom = 0.dp),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(40.dp)
      .heightIn(min = 40.dp)
      .testTag(tag)
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(2.5.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      for (option in previewOptions) {
        Box(
          modifier = Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(option.paletteSlot.swatchColor(colors))
        )
      }
    }
    Spacer(Modifier.width(7.dp))
    Text(
      text = activePreset.title,
      style = MaterialTheme.typography.labelLarge,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false)
    )
    Spacer(Modifier.width(2.dp))
    Icon(
      imageVector = Icons.Default.ArrowDropDown,
      contentDescription = null,
      tint = colors.onSurfaceVariant,
      modifier = Modifier.size(18.dp)
    )
  }
}
