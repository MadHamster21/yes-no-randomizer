package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sblashkov.yesnorandomizer.R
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
  tallySummary: String? = null,
  onResetTally: (() -> Unit)? = null,
  questionSupport: (@Composable () -> Unit)? = null,
  floatingAction: @Composable () -> Unit
) {
  val density = LocalDensity.current
  val pinActions = density.fontScale >= 1.3f && WindowInsets.ime.getBottom(density) == 0
  Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    BoxWithConstraints(
      Modifier.weight(1f).fillMaxWidth(),
      contentAlignment = Alignment.Center
    ) {
      val wide = maxWidth >= 600.dp && maxWidth > maxHeight
      val compact = maxWidth < 400.dp || maxHeight < 560.dp
      val shortLandscape = wide && maxHeight < 300.dp
      val landscapePadding = if (shortLandscape) 4.dp else 16.dp
      val titleStyle = if (compact) MaterialTheme.typography.headlineMedium
      else MaterialTheme.typography.displaySmall
      val diceSize = if (wide) {
        // Reserve two rows for the tally and result actions plus the outer padding.
        val resultHeight = maxHeight - 100.dp - landscapePadding * 2
        val minimumDiceSize = if (shortLandscape) 112.dp else 128.dp
        minOf(resultHeight, maxWidth / 2 - 48.dp, 300.dp).coerceAtLeast(minimumDiceSize)
      } else {
        // Include the reserved translation toolbar and tally row when fitting a compact screen.
        minOf(maxHeight - 380.dp, maxWidth - 48.dp, 300.dp).coerceAtLeast(128.dp)
      }
      val form: @Composable () -> Unit = {
        Column(
          Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .testTag("decision-form"),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
            stringResource(R.string.app_name),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("app-title"),
            style = titleStyle,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(
              minFontSize = 16.sp,
              maxFontSize = titleStyle.fontSize,
              stepSize = 0.5.sp
            )
          )
          Spacer(Modifier.height(if (shortLandscape) 12.dp else 20.dp))
          TextField(
            value = question,
            onValueChange = onQuestionChange,
            label = { Text(stringResource(R.string.question_text_hint)) },
            modifier = questionModifier
              .fillMaxWidth()
              .testTag("question-field"),
            textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
            singleLine = true
          )
          // Reserve the same compact toolbar for idle, progress, and translated
          // questions. Keep it outside TextField's variable-height supporting text.
          Box(
            Modifier
              .fillMaxWidth()
              .height(48.dp), contentAlignment = Alignment.CenterStart
          ) {
            questionSupport?.invoke()
          }
          DecideButton(enabled = !diceState.isRolling, onClick = onDecide)
        }
      }
      val result: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          AnswerDice(
            diceState,
            diceModifier.size(diceSize),
            soundEnabled = soundEnabled,
            hapticsEnabled = hapticsEnabled
          )
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("decision-tally-row"),
            contentAlignment = Alignment.Center
          ) {
            if (!tallySummary.isNullOrBlank()) {
              FlowRow(
                modifier = Modifier.fillMaxWidth(),
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
              ) {
                Text(
                  text = tallySummary,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag("decision-tally-text")
                )
                if (onResetTally != null) {
                  TextButton(
                    enabled = !diceState.isRolling,
                    onClick = onResetTally,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("decision-tally-reset")
                  ) {
                    Text(
                      text = stringResource(R.string.widget_reset_label),
                      style = MaterialTheme.typography.labelLarge,
                      maxLines = 1
                    )
                  }
                }
              }
            }
          }
          if (!pinActions) floatingAction()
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
          Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { form() }
          Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
          ) { result() }
        }
      } else {
        Column(
          Modifier
            .widthIn(max = 528.dp)
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .heightIn(min = maxHeight)
            .padding(24.dp, 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          form()
          Spacer(Modifier.height(24.dp))
          result()
        }
      }
    }
    if (pinActions) {
      Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
      ) {
        floatingAction()
      }
    }
  }
}

@Composable
private fun DecideButton(enabled: Boolean, onClick: () -> Unit) {
  val colors = MaterialTheme.colorScheme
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
        containerColor = colors.secondary,
        contentColor = colors.onSecondary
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
