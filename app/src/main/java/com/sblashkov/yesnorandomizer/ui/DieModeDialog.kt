package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.MAX_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MAX_OPTION_WEIGHT
import com.sblashkov.yesnorandomizer.mode.MIN_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MIN_OPTION_WEIGHT

@Composable
internal fun DieModeButton(
  activePreset: DiePreset,
  allPresets: List<DiePreset>,
  onSelectPreset: (String) -> Unit,
  onSaveBuiltInWeights: (modeId: String, weights: List<Int>) -> Unit,
  onSaveCustomPreset: (existingId: String?, title: String, options: List<Pair<String, Int>>) -> Unit,
  onDeleteCustomPreset: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  var dialogOpen by rememberSaveable { mutableStateOf(false) }
  var editingTargetId by rememberSaveable { mutableStateOf<String?>(null) }

  TextButton(
    onClick = {
      editingTargetId = null
      dialogOpen = true
    },
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    modifier = modifier.testTag("die-mode-button")
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_qs_dice),
      contentDescription = stringResource(R.string.die_mode_label),
      modifier = Modifier.size(18.dp)
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text = activePreset.title,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false)
    )
    Icon(
      imageVector = Icons.Default.ArrowDropDown,
      contentDescription = null,
      modifier = Modifier.size(18.dp)
    )
  }

  if (dialogOpen) {
    val targetId = editingTargetId
    if (targetId == null) {
      DieModePickerDialog(
        activePresetId = activePreset.id,
        allPresets = allPresets,
        onSelectPreset = { presetId ->
          dialogOpen = false
          onSelectPreset(presetId)
        },
        onEditPreset = { presetId -> editingTargetId = presetId },
        onNewCustomPreset = { editingTargetId = NEW_CUSTOM_SENTINEL },
        onDeleteCustomPreset = onDeleteCustomPreset,
        onDismiss = { dialogOpen = false }
      )
    } else {
      val editingPreset = if (targetId == NEW_CUSTOM_SENTINEL) {
        null
      } else {
        allPresets.firstOrNull { it.id == targetId }
      }
      DieEditorDialog(
        existingPreset = editingPreset,
        onCancel = { editingTargetId = null },
        onSaveBuiltIn = { modeId, weights ->
          onSaveBuiltInWeights(modeId, weights)
          editingTargetId = null
        },
        onSaveCustom = { existingId, title, options ->
          onSaveCustomPreset(existingId, title, options)
          editingTargetId = null
          if (existingId == null) {
            dialogOpen = false
          }
        }
      )
    }
  }
}

private const val NEW_CUSTOM_SENTINEL = "__new_custom__"

@Composable
private fun DieModePickerDialog(
  activePresetId: String,
  allPresets: List<DiePreset>,
  onSelectPreset: (String) -> Unit,
  onEditPreset: (String) -> Unit,
  onNewCustomPreset: () -> Unit,
  onDeleteCustomPreset: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val builtIns = remember(allPresets) { allPresets.filter { it.isBuiltIn } }
  val customs = remember(allPresets) { allPresets.filterNot { it.isBuiltIn } }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("die-mode-dialog"),
    title = { Text(stringResource(R.string.die_mode_label)) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = stringResource(R.string.die_builtin_section),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.selectableGroup()) {
          for (preset in builtIns) {
            DiePresetRow(
              preset = preset,
              selected = preset.id == activePresetId,
              onSelect = { onSelectPreset(preset.id) },
              onEdit = { onEditPreset(preset.id) },
              onDelete = null
            )
          }
        }
        HorizontalDivider()
        Text(
          text = stringResource(R.string.die_custom_section),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary
        )
        if (customs.isNotEmpty()) {
          Column(modifier = Modifier.selectableGroup()) {
            for (preset in customs) {
              DiePresetRow(
                preset = preset,
                selected = preset.id == activePresetId,
                onSelect = { onSelectPreset(preset.id) },
                onEdit = { onEditPreset(preset.id) },
                onDelete = { onDeleteCustomPreset(preset.id) }
              )
            }
          }
        }
        TextButton(
          onClick = onNewCustomPreset,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("new-custom-die-button")
        ) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.die_new_custom),
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("die-mode-close")
      ) {
        Text(stringResource(R.string.close_label))
      }
    }
  )
}

@Composable
private fun DiePresetRow(
  preset: DiePreset,
  selected: Boolean,
  onSelect: () -> Unit,
  onEdit: () -> Unit,
  onDelete: (() -> Unit)?
) {
  val colorScheme = MaterialTheme.colorScheme
  val isDark = colorScheme.background.luminance() < 0.5f
  val summary = remember(preset) {
    preset.options.joinToString(" · ") { opt ->
      if (opt.clampedWeight > 1) "${opt.label} (${opt.clampedWeight}×)" else opt.label
    }
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .selectable(
        selected = selected,
        role = Role.RadioButton,
        onClick = onSelect
      )
      .padding(vertical = 4.dp)
      .testTag("select-die-${preset.id}"),
    verticalAlignment = Alignment.CenterVertically
  ) {
    RadioButton(selected = selected, onClick = null)
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = preset.title,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        for (option in preset.options) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(
                option.paletteSlot.swatchColor(
                  isDark = isDark,
                  primary = colorScheme.primary,
                  tertiary = colorScheme.tertiary
                )
              )
          )
        }
        Spacer(Modifier.width(2.dp))
        Text(
          text = summary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    IconButton(
      onClick = onEdit,
      modifier = Modifier.testTag("edit-die-${preset.id}")
    ) {
      Icon(
        imageVector = Icons.Default.Edit,
        contentDescription = stringResource(R.string.die_edit_label),
        modifier = Modifier.size(20.dp)
      )
    }
    if (onDelete != null) {
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete-die-${preset.id}")
      ) {
        Icon(
          imageVector = Icons.Default.Delete,
          contentDescription = stringResource(R.string.die_delete_label),
          modifier = Modifier.size(20.dp)
        )
      }
    }
  }
}

private data class DraftDieOption(
  val label: String,
  val weight: Int
)

@Composable
private fun DieEditorDialog(
  existingPreset: DiePreset?,
  onCancel: () -> Unit,
  onSaveBuiltIn: (modeId: String, weights: List<Int>) -> Unit,
  onSaveCustom: (existingId: String?, title: String, options: List<Pair<String, Int>>) -> Unit
) {
  val isBuiltIn = existingPreset?.isBuiltIn == true
  var draftTitle by remember(existingPreset?.id) {
    mutableStateOf(if (isBuiltIn) "" else existingPreset?.title.orEmpty())
  }
  val draftOptions = remember(existingPreset?.id) {
    val initial: List<DraftDieOption> = existingPreset?.options?.map { opt: DieOption ->
      DraftDieOption(opt.label, opt.clampedWeight)
    } ?: listOf(
      DraftDieOption("", 1),
      DraftDieOption("", 1)
    )
    mutableStateListOf<DraftDieOption>().apply { addAll(initial) }
  }

  val colorScheme = MaterialTheme.colorScheme
  val isDark = colorScheme.background.luminance() < 0.5f
  val canSave = isBuiltIn || draftOptions.count { it.label.isNotBlank() } >= MIN_DIE_OPTIONS

  AlertDialog(
    onDismissRequest = onCancel,
    modifier = Modifier.testTag("die-editor-dialog"),
    title = {
      Text(
        text = if (existingPreset == null) {
          stringResource(R.string.die_new_custom)
        } else if (isBuiltIn) {
          existingPreset.title
        } else {
          stringResource(R.string.die_edit_label)
        }
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (!isBuiltIn) {
          OutlinedTextField(
            value = draftTitle,
            onValueChange = { draftTitle = it },
            label = { Text(stringResource(R.string.die_name_hint)) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("die-name-input")
          )
        }

        draftOptions.forEachIndexed { index, draft ->
          val swatchColor = DiePaletteSlot.fromIndex(index).swatchColor(
            isDark = isDark,
            primary = colorScheme.primary,
            tertiary = colorScheme.tertiary
          )
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(12.dp)
                  .clip(CircleShape)
                  .background(swatchColor)
              )
              if (isBuiltIn) {
                Text(
                  text = draft.label,
                  style = MaterialTheme.typography.bodyLarge,
                  modifier = Modifier.weight(1f)
                )
              } else {
                OutlinedTextField(
                  value = draft.label,
                  onValueChange = { updated ->
                    draftOptions[index] = draft.copy(label = updated)
                  },
                  label = { Text(stringResource(R.string.die_option_hint, index + 1)) },
                  singleLine = true,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("die-option-input-$index")
                )
                if (draftOptions.size > MIN_DIE_OPTIONS) {
                  IconButton(
                    onClick = { draftOptions.removeAt(index) },
                    modifier = Modifier.testTag("die-remove-option-$index")
                  ) {
                    Icon(
                      imageVector = Icons.Default.Close,
                      contentDescription = stringResource(R.string.die_remove_option)
                    )
                  }
                }
              }
            }

            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                for (weight in MIN_OPTION_WEIGHT..MAX_OPTION_WEIGHT) {
                  FilterChip(
                    selected = draft.weight == weight,
                    onClick = { draftOptions[index] = draft.copy(weight = weight) },
                    label = {
                      Text(
                        text = stringResource(R.string.die_weight_format, weight),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                      )
                    },
                    modifier = Modifier.testTag("die-weight-$index-$weight")
                  )
                }
              }
            }
          }
        }

        if (!isBuiltIn && draftOptions.size < MAX_DIE_OPTIONS) {
          TextButton(
            onClick = { draftOptions.add(DraftDieOption("", 1)) },
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("die-add-option-button")
          ) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.die_add_option))
          }
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onCancel,
        modifier = Modifier.testTag("die-editor-cancel")
      ) {
        Text(stringResource(android.R.string.cancel))
      }
    },
    confirmButton = {
      TextButton(
        enabled = canSave,
        onClick = {
          if (isBuiltIn) {
            onSaveBuiltIn(existingPreset.id, draftOptions.map { it.weight })
          } else {
            onSaveCustom(
              existingPreset?.id,
              draftTitle,
              draftOptions.map { (val label, val weight) -> label to weight }
            )
          }
        },
        modifier = Modifier.testTag("die-editor-save")
      ) {
        Text(stringResource(R.string.die_save_label))
      }
    }
  )
}
