package com.sblashkov.yesnorandomizer.ui

import android.view.inputmethod.InputMethodManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.TallyEntry
import com.sblashkov.yesnorandomizer.translation.GoogleTranslationAttribution
import com.sblashkov.yesnorandomizer.ui.theme.DecideLabelStyle

internal enum class DecideButtonMode {
  DECIDE,
  PICK_LAST,
  RESTORE
}

/** Size from the usable window, including keyboard insets, instead of device type. */
@Composable
internal fun DecisionLayout(
  question: String,
  onQuestionChange: (String) -> Unit,
  diceState: AnswerDiceState,
  onDecide: () -> Unit,
  scrollState: ScrollState,
  modifier: Modifier = Modifier,
  diceModifier: Modifier = Modifier,
  questionModifier: Modifier = Modifier,
  soundEnabled: Boolean = true,
  hapticsEnabled: Boolean = true,
  tallyTotal: Int = 0,
  tallyEntries: List<TallyEntry> = emptyList(),
  showTallyLabels: Boolean = true,
  onShowTally: () -> Unit = {},
  questionSupport: (@Composable () -> Unit)? = null,
  isBusy: Boolean = diceState.isRolling,
  decideButtonMode: DecideButtonMode = DecideButtonMode.DECIDE,
  @DrawableRes decideIconRes: Int = R.drawable.ic_qs_dice,
  @StringRes questionLabelRes: Int = R.string.question_text_hint,
  compactNoteMode: Boolean = false,
  translatedNote: Boolean = false,
  onOpenNoteEditor: () -> Unit = {},
  onClearNote: () -> Unit = {},
  stageVisual: (@Composable (Dp) -> Unit)? = null,
  stageFooter: (@Composable () -> Unit)? = null,
  stageUtilityBar: (@Composable () -> Unit)? = null,
  extraStageHeight: Dp = 0.dp,
  floatingAction: @Composable () -> Unit
) {
  val density = LocalDensity.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val pinActions = density.fontScale >= 1.3f && WindowInsets.ime.getBottom(density) == 0

  Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    BoxWithConstraints(
      Modifier
        .weight(1f)
        .fillMaxWidth(),
      contentAlignment = Alignment.Center
    ) {
      val wide = maxWidth >= 600.dp && maxWidth > maxHeight
      val shortLandscape = wide && maxHeight < 300.dp
      val landscapePadding = if (shortLandscape) 4.dp else 16.dp
      val isLargeWide = wide && maxWidth >= 840.dp
      val wideContainerMaxWidth = 1160.dp
      val wideHorizontalPadding = if (isLargeWide) 32.dp else 24.dp
      val widePaneSpacing = if (isLargeWide) 36.dp else 28.dp
      val controlWeight = if (isLargeWide) 0.84f else 1f
      val stageWeight = if (isLargeWide) 1.16f else 1f
      val hasUnifiedUtilityBar = stageUtilityBar != null
      val extraTallyHeight = when {
        hasUnifiedUtilityBar || tallyTotal == 0 || showTallyLabels || tallyEntries.size > 6 -> 0.dp
        tallyEntries.size > 3 -> 40.dp
        else -> 16.dp
      }
      val stageSize = if (wide) {
        // In wide Wheel mode, the utility bar moves to the left control pane so the Wheel gets full hero scale.
        val rightOverhead = if (hasUnifiedUtilityBar) {
          (if (shortLandscape) 24.dp else 36.dp) + landscapePadding * 2
        } else {
          60.dp + landscapePadding * 2 + extraTallyHeight + extraStageHeight
        }
        val resultHeight = maxHeight - rightOverhead
        val effectiveWideWidth = minOf(maxWidth, wideContainerMaxWidth)
        val innerWideWidth =
          (effectiveWideWidth - wideHorizontalPadding * 2 - widePaneSpacing).coerceAtLeast(240.dp)
        val rightPaneWidth = innerWideWidth * (stageWeight / (stageWeight + controlWeight))
        val minimumStageSize = if (shortLandscape) 112.dp else 156.dp
        val maxWideSize = if (stageVisual != null) 540.dp else 490.dp
        minOf(resultHeight, rightPaneWidth - 16.dp, maxWideSize).coerceAtLeast(minimumStageSize)
      } else {
        // In compactNoteMode (Wheel), the top slot is permanently locked to 48dp -> 0px shift & full Wheel scale.
        val isLargePortrait = maxWidth >= 600.dp
        val questionReserve = if (compactNoteMode) 244.dp else 300.dp
        val reserved = questionReserve + extraTallyHeight + extraStageHeight
        val minimumStageSize = if (stageVisual != null) 216.dp else 136.dp
        val maxPortraitSize = if (isLargePortrait) {
          if (stageVisual != null) 520.dp else 460.dp
        } else {
          if (stageVisual != null) 348.dp else 312.dp
        }
        val horizontalMargin = if (stageVisual != null) 28.dp else 40.dp
        minOf(maxHeight - reserved, maxWidth - horizontalMargin, maxPortraitSize)
          .coerceAtLeast(minimumStageSize)
      }

      val questionSection: @Composable () -> Unit = {
        val colors = MaterialTheme.colorScheme
        Column(
          Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          if (compactNoteMode) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
              contentAlignment = Alignment.Center
            ) {
              if (question.isBlank()) {
                TextButton(
                  onClick = onOpenNoteEditor,
                  colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.testTag("wheel-add-note-button")
                ) {
                  Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                  )
                  Spacer(Modifier.width(4.dp))
                  Text(
                    text = stringResource(R.string.wheel_add_note_action),
                    style = MaterialTheme.typography.labelLarge
                  )
                }
              } else {
                CompactNotePill(
                  note = question,
                  translated = translatedNote,
                  onEdit = onOpenNoteEditor,
                  onClear = onClearNote
                )
              }
            }
          } else {
            OutlinedTextField(
              value = question,
              onValueChange = { onQuestionChange(it.replace('\r', ' ').replace('\n', ' ')) },
              label = { Text(stringResource(questionLabelRes)) },
              modifier = questionModifier
                .fillMaxWidth()
                .testTag("question-field"),
              textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
              minLines = 1,
              maxLines = when {
                shortLandscape -> 1
                wide -> 2
                else -> 3
              },
              shape = RoundedCornerShape(16.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceContainerLowest,
                unfocusedContainerColor = colors.surfaceContainerLowest,
                unfocusedBorderColor = colors.outline.copy(alpha = 0.45f)
              ),
              trailingIcon = if (question.isNotEmpty()) {
                {
                  IconButton(
                    onClick = { onQuestionChange("") },
                    modifier = Modifier.testTag("question-clear")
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
              )
            )
            // Reserve the same compact toolbar for idle, progress, and translated
            // questions. Keep it outside the text field's variable-height supporting text.
            Box(
              Modifier
                .fillMaxWidth()
                .height(48.dp),
              contentAlignment = Alignment.CenterStart
            ) {
              questionSupport?.invoke()
            }
          }
        }
      }

      val dieStage: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          if (stageVisual != null) {
            stageVisual(stageSize)
          } else {
            AnswerDice(
              diceState,
              diceModifier.size(stageSize),
              soundEnabled = soundEnabled,
              hapticsEnabled = hapticsEnabled
            )
          }
          if (stageFooter != null) {
            Spacer(Modifier.height(if (shortLandscape) 2.dp else 4.dp))
            stageFooter()
          }
          if (!(wide && hasUnifiedUtilityBar)) {
            Spacer(Modifier.height(4.dp))
            Box(
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("decision-tally-row"),
              contentAlignment = Alignment.Center
            ) {
              if (stageUtilityBar != null) {
                stageUtilityBar()
              } else if (tallyTotal > 0) {
                RollTallySummary(tallyTotal, tallyEntries, showTallyLabels, onShowTally)
              }
            }
          }
        }
      }

      val actionDock: @Composable () -> Unit = {
        Column(
          Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          DecideButton(
            enabled = !isBusy,
            iconRes = decideIconRes,
            mode = decideButtonMode,
            onClick = onDecide
          )
          if (!pinActions) {
            Spacer(Modifier.height(if (shortLandscape) 2.dp else 6.dp))
            floatingAction()
          }
        }
      }

      // Both arrangements can still scroll with large accessibility fonts or the
      // keyboard. With ordinary text sizing the entire flow fits without scrolling.
      if (wide) {
        Row(
          Modifier
            .widthIn(max = wideContainerMaxWidth)
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .heightIn(min = maxHeight)
            .padding(horizontal = wideHorizontalPadding, vertical = landscapePadding)
            .testTag("wide-decision-layout"),
          horizontalArrangement = Arrangement.spacedBy(widePaneSpacing),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(
            Modifier.weight(controlWeight),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Column(
              Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("decision-form"),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              questionSection()
              if (compactNoteMode) {
                Spacer(Modifier.height(if (shortLandscape) 4.dp else 8.dp))
              }
              actionDock()
              if (stageUtilityBar != null) {
                Spacer(Modifier.height(if (shortLandscape) 2.dp else 4.dp))
                Box(
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("decision-tally-row"),
                  contentAlignment = Alignment.Center
                ) {
                  stageUtilityBar()
                }
              }
            }
          }
          Column(
            Modifier.weight(stageWeight),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            dieStage()
          }
        }
      } else {
        Column(
          Modifier
            .widthIn(max = if (maxWidth >= 600.dp) 640.dp else 528.dp)
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .heightIn(min = maxHeight)
            .padding(horizontal = 24.dp, vertical = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Box(Modifier.testTag("decision-form")) {
            questionSection()
          }
          Spacer(Modifier.weight(0.38f, fill = true))
          dieStage()
          Spacer(Modifier.weight(0.62f, fill = true))
          actionDock()
        }
      }
    }
    if (pinActions) {
      Box(
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
      ) {
        floatingAction()
      }
    }
  }
}

@Composable
private fun CompactNotePill(
  note: String,
  translated: Boolean,
  onEdit: () -> Unit,
  onClear: () -> Unit
) {
  val colors = MaterialTheme.colorScheme
  val editInteraction = remember { MutableInteractionSource() }
  val clearInteraction = remember { MutableInteractionSource() }

  Box(
    modifier = Modifier
      .height(48.dp)
      .widthIn(max = 360.dp),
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
          .weight(1f, fill = false)
          .height(48.dp)
          .clickable(
            interactionSource = editInteraction,
            indication = null,
            role = Role.Button,
            onClick = onEdit
          )
          .testTag("wheel-note-pill"),
        contentAlignment = Alignment.CenterStart
      ) {
        Column(
          modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
            .indication(editInteraction, ripple())
            .padding(start = 14.dp, end = 6.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.Start
        ) {
          Text(
            text = note,
            style = MaterialTheme.typography.bodyMedium.copy(
              fontSize = if (translated) 13.sp else 14.sp,
              textDirection = TextDirection.Content
            ),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (translated) {
            GoogleTranslationAttribution(Modifier.height(11.dp))
          }
        }
      }
      Box(
        modifier = Modifier
          .size(48.dp)
          .clickable(
            interactionSource = clearInteraction,
            indication = null,
            role = Role.Button,
            onClickLabel = stringResource(R.string.question_clear_label),
            onClick = onClear
          )
          .testTag("wheel-note-clear"),
        contentAlignment = Alignment.Center
      ) {
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .indication(clearInteraction, ripple()),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Clear,
            contentDescription = stringResource(R.string.question_clear_label),
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}

/**
 * Compact ceramic modal note editor for Wheel mode so opening, editing, or translating a note
 * never shifts or shrinks the hero wheel behind it.
 */
@Composable
internal fun WheelNoteDialog(
  note: String,
  presetTitle: String,
  onNoteChange: (String) -> Unit,
  questionSupport: (@Composable () -> Unit)?,
  onDismiss: () -> Unit
) {
  val colors = MaterialTheme.colorScheme
  val initialNote = rememberSaveable { note }
  val focusRequester = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val dialogView = LocalView.current

  fun hideDialogKeyboard() {
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
    (dialogView.parent as? DialogWindowProvider)?.window?.let { dialogWindow ->
      WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
        .hide(WindowInsetsCompat.Type.ime())
    }
    val imm = dialogView.context.getSystemService(InputMethodManager::class.java)
    imm?.hideSoftInputFromWindow(dialogView.windowToken, 0)
  }

  fun cancelAndDismiss() {
    if (note != initialNote) {
      onNoteChange(initialNote)
    }
    hideDialogKeyboard()
    onDismiss()
  }

  fun saveAndDismiss() {
    val trimmed = note.trim()
    if (trimmed != note) {
      onNoteChange(trimmed)
    }
    hideDialogKeyboard()
    onDismiss()
  }

  LaunchedEffect(Unit) {
    val _ = runCatching {
      focusRequester.requestFocus()
      keyboardController?.show()
    }
  }

  Dialog(
    onDismissRequest = ::cancelAndDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = colors.surface,
      tonalElevation = 6.dp,
      shadowElevation = 8.dp,
      modifier = Modifier
        .widthIn(max = 420.dp)
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .imePadding()
        .testTag("wheel-note-dialog")
    ) {
      Column(modifier = Modifier.padding(20.dp)) {
        Text(
          text = stringResource(R.string.wheel_note_dialog_title),
          style = MaterialTheme.typography.titleMedium,
          color = colors.onSurface
        )
        if (presetTitle.isNotBlank()) {
          Text(
            text = presetTitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          value = note,
          onValueChange = { onNoteChange(it.replace('\r', ' ').replace('\n', ' ')) },
          label = { Text(stringResource(R.string.wheel_note_hint)) },
          minLines = 1,
          maxLines = 3,
          shape = RoundedCornerShape(16.dp),
          textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerLowest,
            unfocusedContainerColor = colors.surfaceContainerLowest,
            unfocusedBorderColor = colors.outline.copy(alpha = 0.45f)
          ),
          trailingIcon = if (note.isNotEmpty()) {
            {
              IconButton(
                onClick = { onNoteChange("") },
                modifier = Modifier.testTag("question-clear")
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
            onDone = { saveAndDismiss() }
          ),
          modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag("question-field")
        )
        if (questionSupport != null) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp),
            contentAlignment = Alignment.CenterStart
          ) {
            questionSupport()
          }
        } else {
          Spacer(Modifier.height(12.dp))
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(
            onClick = ::cancelAndDismiss,
            modifier = Modifier.testTag("wheel-note-cancel")
          ) {
            Text(stringResource(android.R.string.cancel))
          }
          Button(
            onClick = ::saveAndDismiss,
            modifier = Modifier
              .padding(start = 8.dp)
              .testTag("wheel-note-done")
          ) {
            Text(stringResource(android.R.string.ok))
          }
        }
      }
    }
  }
}

@Composable
private fun DecideButton(
  enabled: Boolean,
  @DrawableRes iconRes: Int,
  mode: DecideButtonMode = DecideButtonMode.DECIDE,
  onClick: () -> Unit
) {
  // The die or wheel plays tactile feedback when it settles; Restore plays subtle confirmation haptic.
  SoundEffectOnInteraction(enabled = mode == DecideButtonMode.RESTORE) {
    Button(
      enabled = enabled,
      onClick = onClick,
      shapes = ButtonDefaults.shapes(
        shape = RoundedCornerShape(18.dp),
        pressedShape = RoundedCornerShape(12.dp)
      ),
      colors = ButtonDefaults.buttonColors(
        containerColor = colorResource(R.color.decide_button_container),
        contentColor = colorResource(R.color.decide_button_content)
      ),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .testTag("decide-button")
    ) {
      Box(
        modifier = Modifier
          .size(32.dp)
          .background(LocalContentColor.current.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
      ) {
        when (mode) {
          DecideButtonMode.RESTORE -> Icon(Icons.Default.Refresh, null, Modifier.size(21.dp))
          DecideButtonMode.PICK_LAST -> Icon(Icons.Default.Star, null, Modifier.size(21.dp))
          DecideButtonMode.DECIDE -> Icon(painterResource(iconRes), null, Modifier.size(21.dp))
        }
      }
      Spacer(Modifier.size(10.dp))
      Text(
        text = stringResource(
          when (mode) {
            DecideButtonMode.RESTORE -> R.string.wheel_restore_short
            DecideButtonMode.PICK_LAST -> R.string.wheel_pick_last
            DecideButtonMode.DECIDE -> R.string.decide_button_text
          }
        ),
        style = DecideLabelStyle,
        textAlign = TextAlign.Center
      )
    }
  }
}
