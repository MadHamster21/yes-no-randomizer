package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.TallyEntry
import com.sblashkov.yesnorandomizer.mode.tallyEntries
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import java.text.NumberFormat

@Composable
internal fun RollTallySummary(
  total: Int,
  entries: List<TallyEntry>,
  showLabels: Boolean,
  onClick: () -> Unit,
  isWheel: Boolean = false
) {
  val colors = MaterialTheme.colorScheme
  val title = stringResource(if (isWheel) R.string.wheel_tally_title else R.string.roll_tally_title)
  val totalText = pluralStringResource(
    if (isWheel) R.plurals.wheel_tally_total else R.plurals.roll_tally_total,
    total,
    total
  )
  val numbers = rememberTallyNumberFormat()
  val compactCapsule = isWheel || entries.size > 6
  val shape = if (compactCapsule) CircleShape else RoundedCornerShape(18.dp)

  val header: @Composable () -> Unit = {
    Row(
      modifier = Modifier.clearAndSetSemantics {},
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(totalText, style = MaterialTheme.typography.labelLarge)
      Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp))
    }
  }

  val chips: @Composable () -> Unit = {
    FlowRow(
      modifier = Modifier.clearAndSetSemantics {},
      maxItemsInEachRow = if (showLabels) entries.size else 3,
      horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      itemVerticalAlignment = Alignment.CenterVertically
    ) {
      entries.forEachIndexed { index, (val option, val count) ->
        val [bg, fg] = option.paletteSlot.faceColors(colors)
        Row(
          modifier = Modifier
            .background(bg, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (showLabels) {
            Text(option.label, color = fg, style = MaterialTheme.typography.labelMedium)
          } else {
            TallyIndex(numbers.format(index + 1), fg)
          }
          Text(numbers.format(count), color = fg, style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }

  if (compactCapsule) {
    val capsuleInteraction = remember { MutableInteractionSource() }
    Box(
      modifier = Modifier
        .heightIn(min = 48.dp)
        .clickable(
          interactionSource = capsuleInteraction,
          indication = null,
          role = Role.Button,
          onClickLabel = title,
          onClick = onClick
        )
        .semantics { contentDescription = "$title, $totalText" }
        .testTag("decision-tally-text"),
      contentAlignment = Alignment.Center
    ) {
      Surface(
        shape = shape,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.22f)),
        modifier = Modifier
          .height(40.dp)
          .clip(shape)
          .indication(capsuleInteraction, ripple())
      ) {
        Box(
          modifier = Modifier.padding(horizontal = 14.dp),
          contentAlignment = Alignment.Center
        ) {
          header()
        }
      }
    }
    return
  }

  Surface(
    shape = shape,
    color = colors.surfaceContainerLow,
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.2f)),
    modifier = Modifier
      .clip(shape)
      .clickable(role = Role.Button, onClickLabel = title, onClick = onClick)
      .heightIn(min = 48.dp)
      .semantics { contentDescription = "$title, $totalText" }
      .testTag("decision-tally-text")
  ) {
    if (showLabels) {
      FlowRow(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically
      ) {
        header()
        chips()
      }
    } else {
      Column(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
      ) {
        header()
        chips()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RollTallySheet(
  preset: DiePreset,
  state: QuickDecisionState,
  onDismiss: () -> Unit,
  onReset: () -> Unit,
  canReset: Boolean = true,
  onOpenApp: (() -> Unit)? = null,
  eliminatedKeys: Set<String> = emptySet(),
  eliminationEnabled: Boolean = false,
  onToggleElimination: ((Boolean) -> Unit)? = null,
  onRestoreEliminated: (() -> Unit)? = null
) {
  val numbers = rememberTallyNumberFormat()
  val entries = preset.tallyEntries(state)
  val previousOptionsCount = state.rollCount - entries.sumOf { it.count }
  val colors = MaterialTheme.colorScheme
  val resetEnabled = canReset && state.rollCount > 0
  var confirmReset by remember(preset.id) { mutableStateOf(false) }
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    ),
    sheetMaxWidth = 520.dp
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("roll-tally-sheet")
        .verticalScroll(rememberScrollState())
        .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
    ) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          stringResource(if (preset.isWheel) R.string.wheel_tally_title else R.string.roll_tally_title),
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.semantics { heading() }
        )
        if (onOpenApp != null) {
          TextButton(onClick = onOpenApp, modifier = Modifier.testTag("roll-tally-open-app")) {
            Text(stringResource(R.string.widget_open_app_label))
          }
        }
      }
      Text(
        pluralStringResource(
          if (preset.isWheel) R.plurals.wheel_tally_total else R.plurals.roll_tally_total,
          state.rollCount,
          state.rollCount
        ),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
          .padding(top = 2.dp, bottom = 12.dp)
          .testTag("roll-tally-total")
      )
      if (preset.isWheel && onToggleElimination != null) {
        val toggleShape = RoundedCornerShape(14.dp)
        Surface(
          shape = toggleShape,
          color = colors.surfaceContainerLow,
          border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.2f)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(toggleShape)
              .toggleable(
                value = eliminationEnabled,
                enabled = canReset,
                role = Role.Switch,
                onValueChange = onToggleElimination
              )
              .padding(horizontal = 14.dp, vertical = 10.dp)
              .testTag("roll-tally-elimination-toggle"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.wheel_elimination_toggle),
                style = MaterialTheme.typography.bodyMedium
              )
              Text(
                text = stringResource(R.string.wheel_elimination_description),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
              )
            }
            Switch(
              checked = eliminationEnabled,
              onCheckedChange = null,
              enabled = canReset
            )
          }
        }
      }
      entries.forEachIndexed { index, (val option, val count) ->
        val [bg, fg] = option.paletteSlot.faceColors(colors)
        val isRemoved = preset.isWheel && eliminationEnabled && option.key in eliminatedKeys
        HorizontalDivider()
        TallyDetailRow(
          label = option.label,
          count = numbers.format(count),
          badgeText = if (isRemoved) stringResource(R.string.wheel_eliminated_badge) else null,
          dimmed = isRemoved
        ) {
          if (preset.isWheel) {
            Box(
              modifier = Modifier
                .size(16.dp)
                .alpha(if (isRemoved) 0.45f else 1f)
                .background(bg, CircleShape)
            )
          } else {
            Box(
              modifier = Modifier
                .size(28.dp)
                .background(bg, CircleShape),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = numbers.format(index + 1),
                color = fg,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clearAndSetSemantics {}
              )
            }
          }
        }
      }
      if (previousOptionsCount > 0) {
        HorizontalDivider()
        TallyDetailRow(
          stringResource(R.string.roll_tally_earlier_options),
          numbers.format(previousOptionsCount)
        )
      }
      Row(
        Modifier
          .fillMaxWidth()
          .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        TextButton(
          onClick = { confirmReset = true },
          enabled = resetEnabled,
          colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
          modifier = Modifier.testTag("decision-tally-reset")
        ) {
          Text(stringResource(R.string.roll_tally_reset))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (preset.isWheel && eliminationEnabled && eliminatedKeys.isNotEmpty() && onRestoreEliminated != null) {
            val roundFinished = preset.activeOptions.isNotEmpty() &&
                preset.activeOptions.all { it.key in eliminatedKeys }
            if (roundFinished) {
              FilledTonalButton(
                onClick = onRestoreEliminated,
                enabled = canReset,
                modifier = Modifier
                  .padding(end = 4.dp)
                  .testTag("roll-tally-restore")
              ) {
                Text(stringResource(R.string.wheel_restore_short))
              }
            } else {
              TextButton(
                onClick = onRestoreEliminated,
                enabled = canReset,
                modifier = Modifier.testTag("roll-tally-restore")
              ) {
                Text(stringResource(R.string.wheel_restore_short))
              }
            }
          }
          TextButton(onClick = onDismiss, modifier = Modifier.testTag("roll-tally-close")) {
            Text(stringResource(android.R.string.ok))
          }
        }
      }
    }
    if (confirmReset) {
      AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text(stringResource(R.string.roll_tally_reset)) },
        text = {
          Text(
            stringResource(
              if (preset.isWheel) R.string.wheel_tally_reset_message else R.string.roll_tally_reset_message
            )
          )
        },
        confirmButton = {
          TextButton(
            onClick = {
              confirmReset = false
              onReset()
            },
            enabled = resetEnabled,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
            modifier = Modifier.testTag("decision-tally-reset-confirm")
          ) {
            Text(stringResource(R.string.widget_reset_label))
          }
        },
        dismissButton = {
          TextButton(
            onClick = { confirmReset = false },
            modifier = Modifier.testTag("decision-tally-reset-cancel")
          ) {
            Text(stringResource(android.R.string.cancel))
          }
        }
      )
    }
  }
}

@Composable
private fun TallyDetailRow(
  label: String,
  count: String,
  badgeText: String? = null,
  dimmed: Boolean = false,
  marker: (@Composable () -> Unit)? = null
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    marker?.invoke()
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        label,
        color = if (dimmed) colors.onSurfaceVariant else colors.onSurface,
        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
        modifier = Modifier.weight(1f, fill = false)
      )
      if (badgeText != null) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = colors.onSurfaceVariant,
          modifier = Modifier
            .background(colors.surfaceContainerHighest, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp)
        )
      }
    }
    Text(
      count,
      color = if (dimmed) colors.onSurfaceVariant else colors.onSurface,
      style = MaterialTheme.typography.titleMedium
    )
  }
}

@Composable
private fun TallyIndex(index: String, color: Color) {
  Text(
    index,
    modifier = Modifier
      .border(1.dp, color.copy(alpha = 0.65f), CircleShape)
      .padding(horizontal = 4.dp)
      .clearAndSetSemantics {},
    color = color,
    style = MaterialTheme.typography.labelSmall
  )
}

@Composable
private fun rememberTallyNumberFormat(): NumberFormat {
  val locale = LocalConfiguration.current.locales[0]
  return remember(locale) { NumberFormat.getIntegerInstance(locale) }
}
