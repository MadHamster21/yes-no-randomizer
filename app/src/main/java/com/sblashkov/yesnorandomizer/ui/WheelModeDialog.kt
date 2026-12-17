package com.sblashkov.yesnorandomizer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.MAX_CUSTOM_WHEELS
import com.sblashkov.yesnorandomizer.mode.MAX_WHEEL_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MAX_WHEEL_WEIGHT
import com.sblashkov.yesnorandomizer.mode.MIN_WHEEL_OPTIONS
import com.sblashkov.yesnorandomizer.mode.MIN_WHEEL_WEIGHT
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.WheelSliceDraft
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WheelModePickerDialog(
  activePresetId: String,
  wheelPresets: List<DiePreset>,
  eliminationEnabled: Boolean,
  onToggleElimination: (Boolean) -> Unit,
  onSelectPreset: (String) -> Unit,
  onDuplicatePreset: (String) -> Unit,
  onEditPreset: (String) -> Unit,
  onNewCustomWheel: () -> Unit,
  onDeleteCustomWheel: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val starters = remember(wheelPresets) { wheelPresets.filter { it.isBuiltIn } }
  val customs = remember(wheelPresets) { wheelPresets.filterNot { it.isBuiltIn } }
  val canAddCustom = customs.size < MAX_CUSTOM_WHEELS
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
        .testTag("wheel-mode-dialog")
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
          text = stringResource(R.string.wheel_mode_label),
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.semantics { heading() }
        )
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("wheel-mode-close")
        ) {
          Text(stringResource(R.string.close_label))
        }
      }
      EliminationModeRow(
        checked = eliminationEnabled,
        onCheckedChange = onToggleElimination,
        testTag = "wheel-elimination-toggle"
      )
      Text(
        text = stringResource(R.string.wheel_starter_section),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
      )
      Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        for (preset in starters) {
          WheelPresetRow(
            preset = preset,
            selected = preset.id == activePresetId,
            onSelect = { onSelectPreset(preset.id) },
            onDuplicate = if (canAddCustom) ({ onDuplicatePreset(preset.id) }) else null,
            onEdit = null,
            onDelete = null
          )
        }
      }
      HorizontalDivider(Modifier.padding(vertical = 4.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.wheel_custom_section),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary
        )
        Text(
          text = stringResource(R.string.die_custom_count_ratio, customs.size, MAX_CUSTOM_WHEELS),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("custom-wheels-count")
        )
      }
      if (customs.isNotEmpty()) {
        Column(
          modifier = Modifier.selectableGroup(),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          for (preset in customs) {
            WheelPresetRow(
              preset = preset,
              selected = preset.id == activePresetId,
              onSelect = { onSelectPreset(preset.id) },
              onDuplicate = null,
              onEdit = { onEditPreset(preset.id) },
              onDelete = { pendingDelete = preset }
            )
          }
        }
      }
      OutlinedButton(
        onClick = onNewCustomWheel,
        enabled = canAddCustom,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .padding(top = 4.dp)
          .testTag("new-custom-wheel-button")
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = null,
          modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(text = stringResource(R.string.wheel_new_custom))
      }
      if (!canAddCustom) {
        Text(
          text = stringResource(R.string.wheel_custom_limit_reached, MAX_CUSTOM_WHEELS),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .padding(top = 2.dp)
            .testTag("custom-wheels-limit-note")
        )
      }
    }

    pendingDelete?.let { (val id, val title) ->
      AlertDialog(
        onDismissRequest = { pendingDelete = null },
        title = { Text(stringResource(R.string.wheel_delete_label)) },
        text = { Text(stringResource(R.string.wheel_delete_confirm_message, title)) },
        dismissButton = {
          TextButton(
            onClick = { pendingDelete = null },
            modifier = Modifier.testTag("delete-wheel-cancel")
          ) {
            Text(stringResource(android.R.string.cancel))
          }
        },
        confirmButton = {
          TextButton(
            onClick = {
              pendingDelete = null
              onDeleteCustomWheel(id)
            },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("delete-wheel-confirm")
          ) {
            Text(stringResource(R.string.wheel_delete_label))
          }
        }
      )
    }
  }
}

@Composable
private fun WheelPresetRow(
  preset: DiePreset,
  selected: Boolean,
  onSelect: () -> Unit,
  onDuplicate: (() -> Unit)?,
  onEdit: (() -> Unit)?,
  onDelete: (() -> Unit)?
) {
  val colorScheme = MaterialTheme.colorScheme
  val activeCount = preset.activeOptions.size
  val optionCountText = pluralStringResource(R.plurals.wheel_option_count, activeCount, activeCount)
  val sampleLabels = remember(preset) {
    val shown = preset.activeOptions.take(4).joinToString(" · ") { it.label }
    if (activeCount > 4) "$shown…" else shown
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
      .testTag("select-wheel-${preset.id}"),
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
        for (option in preset.activeOptions.take(6)) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(option.paletteSlot.swatchColor(colorScheme))
          )
        }
        Spacer(Modifier.width(2.dp))
        Text(
          text = "$optionCountText · $sampleLabels",
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    if (onDuplicate != null) {
      IconButton(
        onClick = onDuplicate,
        modifier = Modifier.testTag("duplicate-wheel-${preset.id}")
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_copy),
          contentDescription = stringResource(R.string.wheel_duplicate_label),
          modifier = Modifier.size(20.dp)
        )
      }
    }
    if (onEdit != null) {
      IconButton(
        onClick = onEdit,
        modifier = Modifier.testTag("edit-wheel-${preset.id}")
      ) {
        Icon(
          imageVector = Icons.Default.Edit,
          contentDescription = stringResource(R.string.wheel_edit_label),
          modifier = Modifier.size(20.dp)
        )
      }
    }
    if (onDelete != null) {
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete-wheel-${preset.id}")
      ) {
        Icon(
          imageVector = Icons.Default.Delete,
          contentDescription = stringResource(R.string.wheel_delete_label),
          modifier = Modifier.size(20.dp)
        )
      }
    }
  }
}

private data class EditorSliceItem(
  val stableId: Long,
  val label: String,
  val weight: Int = 1,
  val enabled: Boolean = true
) {
  fun toDraft(): WheelSliceDraft =
    WheelSliceDraft(label = label, weight = weight, enabled = enabled)
}

@Composable
internal fun WheelEditorScreen(
  existingPreset: DiePreset?,
  duplicateFrom: DiePreset?,
  initialEliminationEnabled: Boolean = false,
  soundEnabled: Boolean = true,
  hapticsEnabled: Boolean = true,
  onCancel: () -> Unit,
  onSaveWheel: (existingId: String?, title: String, slices: List<WheelSliceDraft>, eliminationEnabled: Boolean) -> Unit
) {
  val seedPreset = existingPreset ?: duplicateFrom
  val stateKey = existingPreset?.id ?: duplicateFrom?.id?.let { "dup_$it" } ?: "new"
  val initialTitle = when {
    existingPreset != null -> existingPreset.title
    duplicateFrom != null -> stringResource(
      R.string.wheel_duplicate_name_format,
      duplicateFrom.title
    )

    else -> ""
  }
  val initialSlices = remember(stateKey) {
    seedPreset?.options?.mapIndexed { idx, opt ->
      EditorSliceItem(
        stableId = idx + 1L,
        label = opt.label,
        weight = opt.clampedWeight(MAX_WHEEL_WEIGHT),
        enabled = opt.enabled
      )
    } ?: List(MIN_WHEEL_OPTIONS) { idx ->
      EditorSliceItem(stableId = idx + 1L, label = "", weight = 1, enabled = true)
    }
  }

  var nextSliceId by rememberSaveable(stateKey) { mutableLongStateOf(initialSlices.size + 1L) }
  var draftTitle by rememberSaveable(stateKey) { mutableStateOf(initialTitle) }
  var draftElimination by rememberSaveable(stateKey) { mutableStateOf(initialEliminationEnabled) }
  val draftSlices = rememberSaveable(stateKey, saver = wheelSlicesSaver) {
    initialSlices.toMutableStateList()
  }
  var quickAddText by rememberSaveable(stateKey) { mutableStateOf("") }
  var showBulkPaste by rememberSaveable { mutableStateOf(false) }
  var confirmDiscard by rememberSaveable { mutableStateOf(false) }

  val listState = rememberLazyListState()
  val listScope = rememberCoroutineScope()

  val dirty = draftTitle != initialTitle ||
      draftElimination != initialEliminationEnabled ||
      draftSlices.map { it.toDraft() } != initialSlices.map { it.toDraft() }

  fun requestBack() {
    if (dirty) confirmDiscard = true else onCancel()
  }
  BackHandler(enabled = dirty, onBack = ::requestBack)

  val colorScheme = MaterialTheme.colorScheme
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  val activeNonBlank =
    draftSlices.filter { (val label, val enabled) -> enabled && label.isNotBlank() }
  val totalActiveWeight =
    activeNonBlank.sumOf { it.weight.coerceIn(MIN_WHEEL_WEIGHT, MAX_WHEEL_WEIGHT) }
  val canSave = activeNonBlank.size >= MIN_WHEEL_OPTIONS

  val previewOptions =
    draftSlices.mapIndexedNotNull { idx, (val stableId, val label, val weight, val enabled) ->
      if (!enabled) return@mapIndexedNotNull null
      DieOption(
        key = "wprev_$stableId",
        label = label.trim().ifEmpty { "${idx + 1}" },
        weight = weight.coerceIn(MIN_WHEEL_WEIGHT, MAX_WHEEL_WEIGHT),
        paletteSlot = DiePaletteSlot.fromIndex(idx),
        isBuiltInLabel = false,
        enabled = true
      )
    }
  val previewSlices = remember(previewOptions) {
    WheelMechanics.computeSlices(previewOptions)
  }

  fun addSingleOption(rawLabel: String) {
    val trimmed = rawLabel.trim()
    if (trimmed.isEmpty()) return
    val blankIndex = draftSlices.indexOfFirst { it.label.isBlank() }
    val targetSliceIndex = if (blankIndex >= 0) {
      draftSlices[blankIndex] = draftSlices[blankIndex].copy(label = trimmed, enabled = true)
      blankIndex
    } else if (draftSlices.size < MAX_WHEEL_OPTIONS) {
      val id = nextSliceId++
      draftSlices.add(EditorSliceItem(stableId = id, label = trimmed, weight = 1, enabled = true))
      draftSlices.lastIndex
    } else {
      -1
    }
    quickAddText = ""
    if (targetSliceIndex >= 0) {
      listScope.launch { listState.animateScrollToItem(4 + targetSliceIndex) }
    }
  }

  fun addBulkOptions(labels: List<String>) {
    for (label in labels) {
      val blankIndex = draftSlices.indexOfFirst { it.label.isBlank() }
      if (blankIndex >= 0) {
        draftSlices[blankIndex] = draftSlices[blankIndex].copy(label = label, enabled = true)
      } else if (draftSlices.size < MAX_WHEEL_OPTIONS) {
        val id = nextSliceId++
        draftSlices.add(EditorSliceItem(stableId = id, label = label, weight = 1, enabled = true))
      } else {
        break
      }
    }
  }

  val screenTitle = when {
    existingPreset != null -> stringResource(R.string.wheel_edit_title)
    duplicateFrom != null -> stringResource(R.string.wheel_duplicate_title)
    else -> stringResource(R.string.wheel_new_title)
  }

  Subpage(
    title = screenTitle,
    onBack = ::requestBack,
    backTag = "wheel-editor-cancel",
    scrollContent = false,
    modifier = Modifier.testTag("wheel-editor-screen"),
    actions = {
      TextButton(
        enabled = canSave,
        onClick = {
          onSaveWheel(
            existingPreset?.id,
            draftTitle,
            draftSlices.map { it.toDraft() },
            draftElimination
          )
        },
        modifier = Modifier.testTag("wheel-editor-save")
      ) {
        Text(stringResource(R.string.die_save_label))
      }
    }
  ) {
    LazyColumn(
      state = listState,
      modifier = Modifier
        .weight(1f)
        .fillMaxSize()
        .testTag("wheel-editor-list"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(bottom = 24.dp)
    ) {
      item(key = "preview-card") {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = colorScheme.surfaceContainerLow,
          border = BorderStroke(
            width = 1.dp,
            color = if (canSave) colorScheme.outlineVariant else colorScheme.error.copy(alpha = 0.5f)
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
            WheelPreviewCanvas(
              slices = previewSlices,
              soundEnabled = soundEnabled,
              hapticsEnabled = hapticsEnabled,
              modifier = Modifier
                .size(116.dp)
                .testTag("wheel-preview")
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Text(
                text = if (canSave) {
                  pluralStringResource(
                    R.plurals.wheel_active_slices_status,
                    activeNonBlank.size,
                    activeNonBlank.size
                  )
                } else {
                  stringResource(R.string.wheel_min_options_hint, MIN_WHEEL_OPTIONS)
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (canSave) colorScheme.onSurface else colorScheme.error,
                modifier = Modifier.testTag("wheel-slices-status")
              )
              Text(
                text = stringResource(R.string.wheel_preview_drag_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }

      item(key = "name-input") {
        OutlinedTextField(
          value = draftTitle,
          onValueChange = { draftTitle = it },
          label = { Text(stringResource(R.string.wheel_name_hint)) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = colorScheme.surfaceContainerLowest
          ),
          trailingIcon = if (draftTitle.isNotEmpty()) {
            {
              IconButton(
                onClick = { draftTitle = "" },
                modifier = Modifier.testTag("wheel-name-clear")
              ) {
                Icon(
                  imageVector = Icons.Default.Clear,
                  contentDescription = stringResource(R.string.question_clear_label)
                )
              }
            }
          } else null,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done
          ),
          keyboardActions = KeyboardActions(
            onDone = {
              focusManager.clearFocus()
              keyboardController?.hide()
            }
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("wheel-name-input")
        )
      }

      item(key = "elimination-toggle") {
        EliminationModeRow(
          checked = draftElimination,
          onCheckedChange = { draftElimination = it },
          testTag = "wheel-editor-elimination-toggle"
        )
      }

      item(key = "quick-add") {
        val canAddMore =
          draftSlices.size < MAX_WHEEL_OPTIONS || draftSlices.any { it.label.isBlank() }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = stringResource(R.string.wheel_options_section),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.primary
              )
              Text(
                text = stringResource(
                  R.string.die_custom_count_ratio,
                  draftSlices.size,
                  MAX_WHEEL_OPTIONS
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("wheel-options-count")
              )
            }
            OutlinedButton(
              onClick = { showBulkPaste = true },
              enabled = canAddMore,
              shape = CircleShape,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier
                .heightIn(min = 40.dp)
                .testTag("wheel-bulk-paste-button")
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_bulk_paste),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.wheel_bulk_paste_label),
                style = MaterialTheme.typography.labelLarge
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedTextField(
              value = quickAddText,
              onValueChange = { quickAddText = it },
              label = { Text(stringResource(R.string.wheel_quick_add_hint)) },
              enabled = canAddMore,
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colorScheme.surfaceContainerLowest,
                unfocusedContainerColor = colorScheme.surfaceContainerLowest
              ),
              keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
              ),
              keyboardActions = KeyboardActions(
                onDone = { addSingleOption(quickAddText) }
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("wheel-quick-add-input")
            )
            FilledTonalButton(
              onClick = { addSingleOption(quickAddText) },
              enabled = canAddMore && quickAddText.isNotBlank(),
              shape = RoundedCornerShape(14.dp),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
              modifier = Modifier
                .heightIn(min = 52.dp)
                .testTag("wheel-quick-add-button")
            ) {
              Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.wheel_quick_add_action),
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      }

      itemsIndexed(draftSlices, key = { _, item -> item.stableId }) { index, slice ->
        val slot = DiePaletteSlot.fromIndex(index)
        val [swatchBg, _] = slot.faceColors(colorScheme)
        val isCounted = slice.enabled && slice.label.isNotBlank()
        val sharePercent = if (isCounted && totalActiveWeight > 0) {
          (slice.weight * 100f / totalActiveWeight).roundToInt()
        } else {
          null
        }
        val optionName = slice.label.trim().ifEmpty {
          stringResource(R.string.die_option_hint, index + 1)
        }
        val toggleDescription =
          stringResource(R.string.wheel_slice_toggle_accessibility, optionName)

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.surfaceContainerLow,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("wheel-slice-row-$index")
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 10.dp, top = 8.dp, end = 6.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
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
                  .alpha(if (slice.enabled) 1f else 0.32f)
                  .background(swatchBg)
              )
              OutlinedTextField(
                value = slice.label,
                onValueChange = { updated ->
                  draftSlices[index] = slice.copy(label = updated)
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
                  imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                  onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                  }
                ),
                modifier = Modifier
                  .weight(1f)
                  .alpha(if (slice.enabled) 1f else 0.58f)
                  .testTag("wheel-slice-input-$index")
              )
              if (draftSlices.size > MIN_WHEEL_OPTIONS) {
                IconButton(
                  onClick = { draftSlices.removeAt(index) },
                  modifier = Modifier.testTag("wheel-remove-slice-$index")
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

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Switch(
                  checked = slice.enabled,
                  onCheckedChange = { checked ->
                    draftSlices[index] = slice.copy(enabled = checked)
                  },
                  modifier = Modifier
                    .semantics { contentDescription = toggleDescription }
                    .testTag("wheel-slice-toggle-$index")
                )
                Text(
                  text = stringResource(
                    if (slice.enabled) R.string.wheel_slice_on_badge else R.string.wheel_slice_off_badge
                  ),
                  style = MaterialTheme.typography.labelMedium,
                  color = if (slice.enabled) colorScheme.onSurface else colorScheme.onSurfaceVariant
                )
              }

              // Accessible 48dp touch-target weight stepper (1x..10x) with crisp disabled contrast.
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
              ) {
                val decEnabled = slice.enabled && slice.weight > MIN_WHEEL_WEIGHT
                val incEnabled = slice.enabled && slice.weight < MAX_WHEEL_WEIGHT
                val decDesc =
                  stringResource(R.string.wheel_weight_decrease_accessibility, optionName)
                val incDesc =
                  stringResource(R.string.wheel_weight_increase_accessibility, optionName)
                IconButton(
                  onClick = {
                    if (decEnabled) draftSlices[index] = slice.copy(weight = slice.weight - 1)
                  },
                  enabled = decEnabled,
                  modifier = Modifier
                    .semantics { contentDescription = decDesc }
                    .testTag("wheel-weight-dec-$index")
                ) {
                  Box(
                    modifier = Modifier
                      .size(32.dp)
                      .clip(CircleShape)
                      .border(
                        width = 1.dp,
                        color = if (decEnabled) {
                          colorScheme.outline.copy(alpha = 0.65f)
                        } else {
                          colorScheme.outline.copy(alpha = 0.28f)
                        },
                        shape = CircleShape
                      ),
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      text = "−",
                      style = MaterialTheme.typography.titleMedium,
                      color = if (decEnabled) {
                        colorScheme.onSurface
                      } else {
                        colorScheme.onSurface.copy(alpha = 0.36f)
                      }
                    )
                  }
                }
                Text(
                  text = stringResource(R.string.die_weight_format, slice.weight),
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = if (slice.enabled) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  modifier = Modifier
                    .width(34.dp)
                    .testTag("wheel-weight-val-$index")
                )
                IconButton(
                  onClick = {
                    if (incEnabled) draftSlices[index] = slice.copy(weight = slice.weight + 1)
                  },
                  enabled = incEnabled,
                  modifier = Modifier
                    .semantics { contentDescription = incDesc }
                    .testTag("wheel-weight-inc-$index")
                ) {
                  Box(
                    modifier = Modifier
                      .size(32.dp)
                      .clip(CircleShape)
                      .border(
                        width = 1.dp,
                        color = if (incEnabled) {
                          colorScheme.outline.copy(alpha = 0.65f)
                        } else {
                          colorScheme.outline.copy(alpha = 0.28f)
                        },
                        shape = CircleShape
                      ),
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      text = "+",
                      style = MaterialTheme.typography.titleMedium,
                      color = if (incEnabled) {
                        colorScheme.onSurface
                      } else {
                        colorScheme.onSurface.copy(alpha = 0.36f)
                      }
                    )
                  }
                }
              }

              Text(
                text = when {
                  !slice.enabled -> stringResource(R.string.wheel_slice_off_badge)
                  sharePercent != null -> "$sharePercent%"
                  else -> "—"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (sharePercent != null) {
                  colorScheme.onSurfaceVariant
                } else {
                  colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier
                  .width(42.dp)
                  .testTag("wheel-slice-share-$index")
              )
            }
          }
        }
      }

      if (draftSlices.size < MAX_WHEEL_OPTIONS) {
        item(key = "add-blank-row") {
          OutlinedButton(
            onClick = {
              val id = nextSliceId++
              draftSlices.add(
                EditorSliceItem(
                  stableId = id,
                  label = "",
                  weight = 1,
                  enabled = true
                )
              )
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("wheel-add-slice-button")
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
  }

  if (showBulkPaste) {
    val blankSlots = draftSlices.count { it.label.isBlank() }
    val capacity = (MAX_WHEEL_OPTIONS - draftSlices.size + blankSlots).coerceAtLeast(0)
    BulkPasteDialog(
      remainingCapacity = capacity,
      onDismiss = { showBulkPaste = false },
      onConfirm = { labels ->
        addBulkOptions(labels)
        showBulkPaste = false
      }
    )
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
          modifier = Modifier.testTag("wheel-discard-confirm")
        ) {
          Text(stringResource(R.string.die_discard_action))
        }
      }
    )
  }
}

@Composable
private fun BulkPasteDialog(
  remainingCapacity: Int,
  onDismiss: () -> Unit,
  onConfirm: (List<String>) -> Unit
) {
  var rawText by rememberSaveable { mutableStateOf("") }
  val parsed = remember(rawText, remainingCapacity) {
    WheelMechanics.parseBulkOptions(rawText, maxCount = remainingCapacity)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("wheel-bulk-paste-dialog"),
    title = { Text(stringResource(R.string.wheel_bulk_paste_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.wheel_bulk_paste_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
          value = rawText,
          onValueChange = { rawText = it },
          minLines = 4,
          maxLines = 8,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("wheel-bulk-paste-input")
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(android.R.string.cancel))
      }
    },
    confirmButton = {
      TextButton(
        enabled = parsed.isNotEmpty(),
        onClick = { onConfirm(parsed) },
        modifier = Modifier.testTag("wheel-bulk-paste-confirm")
      ) {
        Text(
          if (parsed.isEmpty()) {
            stringResource(R.string.wheel_quick_add_action)
          } else {
            pluralStringResource(R.plurals.wheel_bulk_paste_confirm, parsed.size, parsed.size)
          }
        )
      }
    }
  )
}

@Composable
private fun EliminationModeRow(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String
) {
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(14.dp)
  Surface(
    shape = shape,
    color = colors.surfaceContainerLow,
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.2f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(shape)
        .toggleable(
          value = checked,
          role = Role.Switch,
          onValueChange = onCheckedChange
        )
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .testTag(testTag),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.wheel_elimination_toggle),
          style = MaterialTheme.typography.bodyLarge
        )
        Text(
          text = stringResource(R.string.wheel_elimination_description),
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant
        )
      }
      Switch(
        checked = checked,
        onCheckedChange = null
      )
    }
  }
}

private val wheelSlicesSaver = listSaver<SnapshotStateList<EditorSliceItem>, Any>(
  save = { slices ->
    slices.flatMap { (val stableId, val label, val weight, val enabled) ->
      listOf(
        stableId,
        label,
        weight,
        enabled
      )
    }
  },
  restore = { fields ->
    fields.chunked(4).map { [id, label, weight, enabled] ->
      EditorSliceItem(
        stableId = id as Long,
        label = label as String,
        weight = weight as Int,
        enabled = enabled as Boolean
      )
    }.toMutableStateList()
  }
)
