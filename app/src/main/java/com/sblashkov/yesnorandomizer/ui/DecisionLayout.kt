package com.sblashkov.yesnorandomizer.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
      val extraTallyHeight = when {
        tallyTotal == 0 || showTallyLabels -> 0.dp
        tallyEntries.size > 3 -> 40.dp
        else -> 16.dp
      }
      val diceSize = if (wide) {
        val resultHeight = maxHeight - 64.dp - landscapePadding * 2 - extraTallyHeight
        val minimumDiceSize = if (shortLandscape) 112.dp else 136.dp
        minOf(resultHeight, maxWidth / 2 - 48.dp, 300.dp).coerceAtLeast(minimumDiceSize)
      } else {
        // Reserve space for the question input, translation row, tally, and thumb-zone CTA dock.
        minOf(maxHeight - 312.dp - extraTallyHeight, maxWidth - 48.dp, 300.dp).coerceAtLeast(136.dp)
      }

      val questionSection: @Composable () -> Unit = {
        val colors = MaterialTheme.colorScheme
        Column(
          Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          OutlinedTextField(
            value = question,
            onValueChange = { onQuestionChange(it.replace('\r', ' ').replace('\n', ' ')) },
            label = { Text(stringResource(R.string.question_text_hint)) },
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

      val dieStage: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          AnswerDice(
            diceState,
            diceModifier.size(diceSize),
            soundEnabled = soundEnabled,
            hapticsEnabled = hapticsEnabled
          )
          Spacer(Modifier.height(if (shortLandscape) 4.dp else 8.dp))
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("decision-tally-row"),
            contentAlignment = Alignment.Center
          ) {
            if (tallyTotal > 0) {
              RollTallySummary(tallyTotal, tallyEntries, showTallyLabels, onShowTally)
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
          DecideButton(enabled = !diceState.isRolling, onClick = onDecide)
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
          horizontalArrangement = Arrangement.spacedBy(32.dp),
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
              actionDock()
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
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          Box(Modifier.testTag("decision-form")) {
            questionSection()
          }
          dieStage()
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
private fun DecideButton(enabled: Boolean, onClick: () -> Unit) {
  // The die plays the roll feedback when it settles.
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
        Icon(painterResource(R.drawable.ic_qs_dice), null, Modifier.size(21.dp))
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
