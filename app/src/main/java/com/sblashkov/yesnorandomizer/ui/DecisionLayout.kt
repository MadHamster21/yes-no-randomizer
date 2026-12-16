package com.sblashkov.yesnorandomizer.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.TallyEntry
import com.sblashkov.yesnorandomizer.ui.theme.DecideLabelStyle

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
  @DrawableRes decideIconRes: Int = R.drawable.ic_qs_dice,
  @StringRes questionLabelRes: Int = R.string.question_text_hint,
  collapsibleQuestion: Boolean = false,
  questionExpanded: Boolean = true,
  onExpandQuestion: () -> Unit = {},
  onCollapseQuestion: () -> Unit = {},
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
  val isNoteCollapsed = collapsibleQuestion && !questionExpanded && question.isBlank()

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
      val hasUnifiedUtilityBar = stageUtilityBar != null
      val extraTallyHeight = when {
        hasUnifiedUtilityBar || tallyTotal == 0 || showTallyLabels || tallyEntries.size > 6 -> 0.dp
        tallyEntries.size > 3 -> 40.dp
        else -> 16.dp
      }
      val stageSize = if (wide) {
        // In wide Wheel mode, the utility bar moves to the left control pane so the Wheel gets full hero scale.
        val rightOverhead = if (hasUnifiedUtilityBar) {
          (if (shortLandscape) 24.dp else 32.dp) + landscapePadding * 2
        } else {
          64.dp + landscapePadding * 2 + extraTallyHeight + extraStageHeight
        }
        val resultHeight = maxHeight - rightOverhead
        val minimumStageSize = if (shortLandscape) 112.dp else 156.dp
        val maxWideSize = if (stageVisual != null) 316.dp else 300.dp
        minOf(resultHeight, maxWidth / 2 - 32.dp, maxWideSize).coerceAtLeast(minimumStageSize)
      } else {
        // Reserve space for question/note row, optional translation bar, stage caption/tally row, and CTA dock.
        val questionReserve = if (isNoteCollapsed) 244.dp else 300.dp
        val reserved = questionReserve + extraTallyHeight + extraStageHeight
        val minimumStageSize = if (stageVisual != null) 216.dp else 136.dp
        val maxPortraitSize = if (stageVisual != null) 336.dp else 300.dp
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
          if (isNoteCollapsed) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
              contentAlignment = Alignment.Center
            ) {
              TextButton(
                onClick = onExpandQuestion,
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
              trailingIcon = if (question.isNotEmpty() || collapsibleQuestion) {
                {
                  IconButton(
                    onClick = {
                      onQuestionChange("")
                      if (collapsibleQuestion) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onCollapseQuestion()
                      }
                    },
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
                  if (collapsibleQuestion && question.isBlank()) {
                    onCollapseQuestion()
                  }
                }
              )
            )
            // Reserve the same compact toolbar for idle, progress, and translated
            // questions. Keep it outside the text field's variable-height supporting text.
            val supportHeight = if (wide && hasUnifiedUtilityBar && question.isBlank()) 8.dp else 48.dp
            Box(
              Modifier
                .fillMaxWidth()
                .height(supportHeight),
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
            .widthIn(max = 1000.dp)
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .heightIn(min = maxHeight)
            .padding(horizontal = 24.dp, vertical = landscapePadding)
            .testTag("wide-decision-layout"),
          horizontalArrangement = Arrangement.spacedBy(28.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Column(
              Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .testTag("decision-form"),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              questionSection()
              if (isNoteCollapsed) {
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
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            dieStage()
          }
        }
      } else {
        Column(
          Modifier
            .widthIn(max = 528.dp)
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
private fun DecideButton(
  enabled: Boolean,
  @DrawableRes iconRes: Int,
  onClick: () -> Unit
) {
  // The die or wheel plays tactile feedback when it settles.
  SoundEffectOnInteraction(enabled = false) {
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
        Icon(painterResource(iconRes), null, Modifier.size(21.dp))
      }
      Spacer(Modifier.size(10.dp))
      Text(
        stringResource(R.string.decide_button_text),
        style = DecideLabelStyle,
        textAlign = TextAlign.Center
      )
    }
  }
}
