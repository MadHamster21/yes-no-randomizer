package com.sblashkov.yesnorandomizer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.CUBE_FACE_COUNT
import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.MAX_CUSTOM_DICE
import com.sblashkov.yesnorandomizer.mode.MAX_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MIN_DIE_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MIN_OPTION_WEIGHT
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun DieModeButton(
  activePreset: DiePreset,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  OutlinedButton(
    onClick = onClick,
    shape = CircleShape,
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = colors.surfaceContainerLow,
      contentColor = colors.onSurface
    ),
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.28f)),
    contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
    modifier = modifier
      .heightIn(min = 40.dp)
      .testTag("die-mode-button")
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_qs_dice),
      contentDescription = stringResource(R.string.die_mode_label),
      tint = colors.primary,
      modifier = Modifier.size(18.dp)
    )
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

@OptIn(ExperimentalMaterial3Api::class)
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
  var pendingDelete by remember { mutableStateOf<DiePreset?>(null) }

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
        .testTag("die-mode-dialog")
        .verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.die_mode_label),
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.semantics { heading() }
        )
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("die-mode-close")
        ) {
          Text(stringResource(R.string.close_label))
        }
      }
      Text(
        text = stringResource(R.string.die_builtin_section),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
      )
      Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        for (preset in builtIns) {
          DiePresetRow(
            preset = preset,
            selected = preset.id == activePresetId,
            onSelect = { onSelectPreset(preset.id) },
            onEdit = null,
            onDelete = null
          )
        }
      }
      HorizontalDivider(Modifier.padding(vertical = 4.dp))
      val canAddCustom = customs.size < MAX_CUSTOM_DICE
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.die_custom_section),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary
        )
        Text(
          text = stringResource(R.string.die_custom_count_ratio, customs.size, MAX_CUSTOM_DICE),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("custom-dice-count")
        )
      }
      if (customs.isNotEmpty()) {
        Column(
          modifier = Modifier.selectableGroup(),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          for (preset in customs) {
            DiePresetRow(
              preset = preset,
              selected = preset.id == activePresetId,
              onSelect = { onSelectPreset(preset.id) },
              onEdit = { onEditPreset(preset.id) },
              onDelete = { pendingDelete = preset }
            )
          }
        }
      }
      OutlinedButton(
        onClick = onNewCustomPreset,
        enabled = canAddCustom,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .padding(top = 4.dp)
          .testTag("new-custom-die-button")
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = null,
          modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(text = stringResource(R.string.die_new_custom))
      }
      if (!canAddCustom) {
        Text(
          text = stringResource(R.string.die_custom_limit_reached, MAX_CUSTOM_DICE),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .padding(top = 2.dp)
            .testTag("custom-dice-limit-note")
        )
      }
    }

    pendingDelete?.let { target ->
      AlertDialog(
        onDismissRequest = { pendingDelete = null },
        title = { Text(stringResource(R.string.die_delete_label)) },
        text = { Text(stringResource(R.string.die_delete_confirm_message, target.title)) },
        dismissButton = {
          TextButton(
            onClick = { pendingDelete = null },
            modifier = Modifier.testTag("delete-die-cancel")
          ) {
            Text(stringResource(android.R.string.cancel))
          }
        },
        confirmButton = {
          TextButton(
            onClick = {
              pendingDelete = null
              onDeleteCustomPreset(target.id)
            },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("delete-die-confirm")
          ) {
            Text(stringResource(R.string.die_delete_label))
          }
        }
      )
    }
  }
}

@Composable
private fun DiePresetRow(
  preset: DiePreset,
  selected: Boolean,
  onSelect: () -> Unit,
  onEdit: (() -> Unit)?,
  onDelete: (() -> Unit)?
) {
  val colorScheme = MaterialTheme.colorScheme
  val summary = remember(preset) {
    preset.options.joinToString(" · ") { opt ->
      if (opt.clampedWeight > 1) "${opt.label} (${opt.clampedWeight}×)" else opt.label
    }
  }
  val rowShape = RoundedCornerShape(14.dp)
  val containerColor = if (selected) {
    colorScheme.primaryContainer.copy(alpha = 0.45f)
  } else {
    Color.Transparent
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(rowShape)
      .background(containerColor)
      .heightIn(min = 52.dp)
      .selectable(
        selected = selected,
        role = Role.RadioButton,
        onClick = onSelect
      )
      .padding(start = 10.dp, top = 6.dp, end = 4.dp, bottom = 6.dp)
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
              .background(option.paletteSlot.swatchColor(colorScheme))
          )
        }
        Spacer(Modifier.width(2.dp))
        Text(
          text = summary,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    if (onEdit != null) {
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
  onSaveCustom: (existingId: String?, title: String, options: List<Pair<String, Int>>) -> Unit
) {
  val initialTitle = existingPreset?.title.orEmpty()
  val initialOptions = existingPreset?.options?.map { DraftDieOption(it.label, it.clampedWeight) }
    ?: List(MIN_DIE_OPTIONS) { DraftDieOption("", 1) }
  var draftTitle by rememberSaveable(existingPreset?.id) { mutableStateOf(initialTitle) }
  val draftOptions = rememberSaveable(existingPreset?.id, saver = dieOptionsSaver) {
    initialOptions.toMutableStateList()
  }
  var confirmDiscard by rememberSaveable { mutableStateOf(false) }
  val dirty = draftTitle != initialTitle || draftOptions.toList() != initialOptions

  fun requestBack() {
    if (dirty) confirmDiscard = true else onCancel()
  }
  BackHandler(enabled = dirty, onBack = ::requestBack)

  val colorScheme = MaterialTheme.colorScheme
  val configuration = LocalConfiguration.current
  val isInPreview = LocalInspectionMode.current
  val locale = configuration.locales[0] ?: Locale.ROOT
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  val optionCount = draftOptions.size
  val maxWeight = DieMechanics.maxWeightForOptionCount(optionCount)
  val allWeights = draftOptions.map { it.weight.coerceIn(MIN_OPTION_WEIGHT, maxWeight) }
  val weightTotal = allWeights.sum()
  val isWeightValid = DieMechanics.isValidWeightTotal(weightTotal)
  val exactFaceCounts = DieMechanics.exactFaceCounts(allWeights)
  val nonBlankOptions = draftOptions.filter { it.label.isNotBlank() }
  val canSave = nonBlankOptions.size >= MIN_DIE_OPTIONS &&
      DieMechanics.isValidWeightTotal(nonBlankOptions.sumOf { it.weight })

  val previewDieOptions = draftOptions.mapIndexed { idx, draft ->
    DieOption(
      key = "preview_$idx",
      label = draft.label.trim().ifEmpty { "?" },
      weight = draft.weight.coerceIn(MIN_OPTION_WEIGHT, maxWeight),
      paletteSlot = DiePaletteSlot.fromIndex(idx)
    )
  }
  val previewSixFaces = remember(previewDieOptions) {
    DieMechanics.previewSixFaces(previewDieOptions)
  }
  val previewLabels = remember(previewDieOptions, colorScheme, locale) {
    DiceLabels.forEditorPreview(previewDieOptions, colorScheme, locale)
  }

  Subpage(
    title = if (existingPreset == null) {
      stringResource(R.string.die_new_title)
    } else {
      stringResource(R.string.die_edit_title)
    },
    onBack = ::requestBack,
    backTag = "die-editor-cancel",
    modifier = Modifier.testTag("die-editor-screen"),
    actions = {
      TextButton(
        enabled = canSave,
        onClick = {
          onSaveCustom(existingPreset?.id, draftTitle, draftOptions.map { it.label to it.weight })
        },
        modifier = Modifier.testTag("die-editor-save")
      ) {
        Text(stringResource(R.string.die_save_label))
      }
    }
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      // Compact Live 3D Preview Cube + 6-face fairness & guidance bar
      val previewCardBg = colorScheme.surfaceContainerLow
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = previewCardBg,
        border = BorderStroke(
          width = 1.dp,
          color = if (isWeightValid) colorScheme.outlineVariant else colorScheme.error.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          if (!isInPreview) {
            DiePreviewCube(
              labels = previewLabels,
              backgroundColor = previewCardBg,
              modifier = Modifier
                .size(116.dp)
                .testTag("die-preview-cube")
            )
          }
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("die-preview-faces-bar")
            ) {
              for (faceOption in previewSixFaces) {
                val isOpen = faceOption == null
                val faceColor = if (isOpen) {
                  colorScheme.surfaceContainerHighest
                } else {
                  faceOption.paletteSlot.swatchColor(colorScheme)
                }
                Box(
                  modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(faceColor)
                    .then(
                      if (isOpen) {
                        Modifier.border(
                          1.dp,
                          colorScheme.outline.copy(alpha = 0.55f),
                          RoundedCornerShape(6.dp)
                        )
                      } else {
                        Modifier
                      }
                    ),
                  contentAlignment = Alignment.Center
                ) {
                  if (isOpen) {
                    Text(
                      text = "?",
                      style = MaterialTheme.typography.labelSmall,
                      color = colorScheme.onSurfaceVariant
                    )
                  }
                }
              }
            }
            val statusTitle = when {
              isWeightValid -> stringResource(R.string.die_preview_faces_ready, CUBE_FACE_COUNT)
              weightTotal < CUBE_FACE_COUNT -> stringResource(
                R.string.die_preview_faces_under,
                weightTotal,
                CUBE_FACE_COUNT
              )

              else -> stringResource(
                R.string.die_preview_faces_over,
                weightTotal,
                CUBE_FACE_COUNT
              )
            }
            val statusHint = when {
              isWeightValid -> stringResource(R.string.die_preview_drag_hint)
              weightTotal < CUBE_FACE_COUNT -> stringResource(
                R.string.die_preview_fill_hint,
                CUBE_FACE_COUNT - weightTotal
              )

              else -> stringResource(
                R.string.die_preview_reduce_hint,
                weightTotal - CUBE_FACE_COUNT
              )
            }
            Text(
              text = statusTitle,
              style = MaterialTheme.typography.titleSmall,
              color = if (isWeightValid) colorScheme.onSurface else colorScheme.error,
              modifier = Modifier.testTag("die-weights-status")
            )
            Text(
              text = statusHint,
              style = MaterialTheme.typography.bodySmall,
              color = if (isWeightValid) colorScheme.onSurfaceVariant else colorScheme.error,
              modifier = Modifier.testTag("die-weights-guidance")
            )
          }
        }
      }

      OutlinedTextField(
        value = draftTitle,
        onValueChange = { draftTitle = it },
        label = { Text(stringResource(R.string.die_name_hint)) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = colorScheme.surfaceContainerLowest,
          unfocusedContainerColor = colorScheme.surfaceContainerLowest
        ),
        keyboardOptions = KeyboardOptions(
          capitalization = KeyboardCapitalization.Sentences,
          imeAction = ImeAction.Next
        ),
        keyboardActions = KeyboardActions(
          onNext = { focusManager.moveFocus(FocusDirection.Down) }
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("die-name-input")
      )

      draftOptions.forEachIndexed { index, draft ->
        val slot = DiePaletteSlot.fromIndex(index)
        val [faceBg, faceFg] = slot.faceColors(colorScheme)
        val optionName = draft.label.trim().ifEmpty {
          stringResource(R.string.die_option_hint, index + 1)
        }
        val isLastOption = index == draftOptions.lastIndex
        val sharePercent = exactFaceCounts?.getOrNull(index)
          ?.let { faces -> (faces * 100f / CUBE_FACE_COUNT).roundToInt() }
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.surfaceContainerLow,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 8.dp),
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
                  .background(faceBg)
              )
              OutlinedTextField(
                value = draft.label,
                onValueChange = { updated ->
                  draftOptions[index] = draft.copy(label = updated)
                },
                label = { Text(stringResource(R.string.die_option_hint, index + 1)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = colorScheme.surfaceContainerLowest,
                  unfocusedContainerColor = colorScheme.surfaceContainerLowest
                ),
                keyboardOptions = KeyboardOptions(
                  capitalization = KeyboardCapitalization.Sentences,
                  imeAction = if (isLastOption) ImeAction.Done else ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                  onNext = { focusManager.moveFocus(FocusDirection.Down) },
                  onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                  }
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("die-option-input-$index")
              )
              Text(
                text = sharePercent?.let { "$it%" } ?: "—",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (sharePercent != null) {
                  colorScheme.onSurfaceVariant
                } else {
                  colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier
                  .width(36.dp)
                  .testTag("die-option-share-$index")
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

            if (maxWeight > MIN_OPTION_WEIGHT) {
              FlowRow(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                for (weight in MIN_OPTION_WEIGHT..maxWeight) {
                  FilterChip(
                    selected = draft.weight == weight,
                    onClick = { draftOptions[index] = draft.copy(weight = weight) },
                    colors = FilterChipDefaults.filterChipColors(
                      selectedContainerColor = faceBg,
                      selectedLabelColor = faceFg
                    ),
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
                    modifier = Modifier
                      .height(34.dp)
                      .testTag("die-weight-$index-$weight")
                  )
                }
              }
            }
          }
        }
      }

      if (draftOptions.size < MAX_DIE_OPTIONS) {
        OutlinedButton(
          onClick = {
            val nextSize = draftOptions.size + 1
            val nextMax = DieMechanics.maxWeightForOptionCount(nextSize)
            for (i in draftOptions.indices) {
              if (draftOptions[i].weight > nextMax) {
                draftOptions[i] = draftOptions[i].copy(weight = nextMax)
              }
            }
            draftOptions.add(DraftDieOption("", 1))
          },
          shape = RoundedCornerShape(14.dp),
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
        TextButton(
          onClick = onCancel,
          colors = ButtonDefaults.textButtonColors(contentColor = colorScheme.error),
          modifier = Modifier.testTag("die-discard-confirm")
        ) {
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
