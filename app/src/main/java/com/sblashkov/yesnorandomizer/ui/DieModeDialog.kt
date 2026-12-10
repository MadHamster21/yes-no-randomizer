package com.sblashkov.yesnorandomizer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.MAX_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MAX_OPTION_WEIGHT
import com.sblashkov.yesnorandomizer.mode.MIN_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MIN_OPTION_WEIGHT

@Composable
internal fun DieModeButton(
  activePreset: DiePreset,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  TextButton(
    onClick = onClick,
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

}

@Composable
internal fun DieModePickerDialog(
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
                option.paletteSlot.swatchColor(colorScheme)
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
internal fun DieEditorScreen(
  existingPreset: DiePreset?,
  onCancel: () -> Unit,
  onSaveBuiltIn: (modeId: String, weights: List<Int>) -> Unit,
  onSaveCustom: (existingId: String?, title: String, options: List<Pair<String, Int>>) -> Unit
) {
  val isBuiltIn = existingPreset?.isBuiltIn == true
  val initialTitle = if (isBuiltIn) "" else existingPreset?.title.orEmpty()
  val initialOptions = existingPreset?.options?.map { DraftDieOption(it.label, it.clampedWeight) }
    ?: List(MIN_DIE_OPTIONS) { DraftDieOption("", 1) }
  var draftTitle by rememberSaveable(existingPreset?.id) { mutableStateOf(initialTitle) }
  val draftOptions = rememberSaveable(existingPreset?.id, saver = dieOptionsSaver) {
    initialOptions.toMutableStateList()
  }
  var confirmDiscard by rememberSaveable { mutableStateOf(false) }
  val dirty = if (isBuiltIn) {
    draftOptions.map { it.weight } != initialOptions.map { it.weight }
  } else {
    draftTitle != initialTitle || draftOptions.toList() != initialOptions
  }

  fun requestBack() {
    if (dirty) confirmDiscard = true else onCancel()
  }
  BackHandler(enabled = dirty, onBack = ::requestBack)

  val colorScheme = MaterialTheme.colorScheme
  val canSave = isBuiltIn || draftOptions.count { it.label.isNotBlank() } >= MIN_DIE_OPTIONS

  Subpage(
    title = when {
      existingPreset == null -> stringResource(R.string.die_new_title)
      isBuiltIn -> existingPreset.title
      else -> stringResource(R.string.die_edit_title)
    },
    onBack = ::requestBack,
    backTag = "die-editor-cancel",
    modifier = Modifier.testTag("die-editor-screen"),
    actions = {
      TextButton(
        enabled = canSave,
        onClick = {
          if (isBuiltIn) {
            onSaveBuiltIn(checkNotNull(existingPreset).id, draftOptions.map { it.weight })
          } else {
            onSaveCustom(existingPreset?.id, draftTitle, draftOptions.map { it.label to it.weight })
          }
        },
        modifier = Modifier.testTag("die-editor-save")
      ) {
        Text(stringResource(R.string.die_save_label))
      }
    }
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp)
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

      Text(
        stringResource(R.string.die_weights_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant
      )
      draftOptions.forEachIndexed { index, draft ->
        val swatchColor = DiePaletteSlot.fromIndex(index).swatchColor(colorScheme)
        val optionName = draft.label.trim().ifEmpty {
          stringResource(R.string.die_option_hint, index + 1)
        }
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
                text = initialOptions[index].label,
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
                    contentDescription = stringResource(
                      R.string.die_remove_option_accessibility,
                      optionName
                    )
                  )
                }
              }
            }
          }

          FlowRow(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            for (weight in MIN_OPTION_WEIGHT..MAX_OPTION_WEIGHT) {
              FilterChip(
                selected = draft.weight == weight,
                onClick = { draftOptions[index] = draft.copy(weight = weight) },
                label = {
                  val weightDescription = stringResource(
                    R.string.die_option_weight_accessibility, optionName, weight
                  )
                  Text(
                    text = stringResource(R.string.die_weight_format, weight),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {
                      contentDescription = weightDescription
                    }
                  )
                },
                modifier = Modifier.testTag("die-weight-$index-$weight")
              )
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
  }
  if (confirmDiscard) {
    AlertDialog(
      onDismissRequest = { confirmDiscard = false },
      title = { Text(stringResource(R.string.die_discard_title)) },
      dismissButton = {
        TextButton(onClick = { confirmDiscard = false }) {
          Text(stringResource(android.R.string.cancel))
        }
      },
      confirmButton = {
        TextButton(onClick = onCancel, modifier = Modifier.testTag("die-discard-confirm")) {
          Text(stringResource(R.string.die_discard_action))
        }
      }
    )
  }
}

private val dieOptionsSaver = listSaver<SnapshotStateList<DraftDieOption>, Any>(
  save = { options -> options.flatMap { listOf(it.label, it.weight) } },
  restore = { fields ->
    fields.chunked(2).map { (label, weight) -> DraftDieOption(label as String, weight as Int) }
      .toMutableStateList()
  }
)
