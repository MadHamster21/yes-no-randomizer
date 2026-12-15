package com.sblashkov.yesnorandomizer.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DecisionTool
import com.sblashkov.yesnorandomizer.mode.DiePreset

/**
 * Compact ceramic segmented switcher in the top bar for switching decision tools
 * (Dice ↔ Wheel, extensible to Coin & Finger Picker in future versions).
 */
@Composable
internal fun ToolModeSwitcher(
  activeTool: DecisionTool,
  enabled: Boolean,
  onSelectTool: (DecisionTool) -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = CircleShape,
    color = colors.surfaceContainerLow,
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.24f)),
    modifier = modifier.testTag("tool-mode-switcher")
  ) {
    Row(
      modifier = Modifier
        .selectableGroup()
        .padding(3.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ToolSegment(
        label = stringResource(R.string.tool_dice_label),
        iconRes = R.drawable.ic_qs_dice,
        selected = activeTool == DecisionTool.DICE,
        enabled = enabled,
        onClick = { onSelectTool(DecisionTool.DICE) },
        modifier = Modifier.testTag("tool-switch-dice")
      )
      ToolSegment(
        label = stringResource(R.string.tool_wheel_label),
        iconRes = R.drawable.ic_wheel,
        selected = activeTool == DecisionTool.WHEEL,
        enabled = enabled,
        onClick = { onSelectTool(DecisionTool.WHEEL) },
        modifier = Modifier.testTag("tool-switch-wheel")
      )
    }
  }
}

@Composable
private fun ToolSegment(
  label: String,
  @DrawableRes iconRes: Int,
  selected: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  val containerColor by animateColorAsState(
    targetValue = if (selected) colors.primaryContainer else Color.Transparent,
    animationSpec = tween(180),
    label = "tool-segment-bg"
  )
  val contentColor by animateColorAsState(
    targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
    animationSpec = tween(180),
    label = "tool-segment-fg"
  )

  Row(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clip(CircleShape)
      .background(containerColor)
      .heightIn(min = 40.dp)
      .selectable(
        selected = selected,
        enabled = enabled,
        role = Role.Tab,
        onClick = onClick
      )
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center
  ) {
    Icon(
      painter = painterResource(iconRes),
      contentDescription = null,
      tint = contentColor,
      modifier = Modifier.size(17.dp)
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
      ),
      color = contentColor,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis
    )
  }
}

/**
 * Unified centered ceramic preset selector pill above the active Die or Wheel stage.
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
  val previewOptions = activePreset.activeOptions.take(4)

  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = colors.surfaceContainerLow,
      contentColor = colors.onSurface
    ),
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.24f)),
    contentPadding = PaddingValues(start = 13.dp, top = 7.dp, end = 9.dp, bottom = 7.dp),
    modifier = modifier
      .heightIn(min = 40.dp)
      .testTag(tag)
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      for (option in previewOptions) {
        Box(
          modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(option.paletteSlot.swatchColor(colors))
        )
      }
    }
    Spacer(Modifier.width(8.dp))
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
