package com.sblashkov.yesnorandomizer.widget

import android.app.LocaleManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.sblashkov.yesnorandomizer.APP_PREFS_NAME
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.resolveSavedAppLanguage
import com.sblashkov.yesnorandomizer.ui.readAppSettings
import com.sblashkov.yesnorandomizer.ui.theme.YesnorandomizerTheme
import java.util.Locale

/**
 * Lightweight translucent floating prompt launched from the home-screen widget so users can
 * enter, edit, or clear their question directly on the home screen without opening the full app.
 */
class WidgetQuestionActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    applySavedLocale()
    super.onCreate(savedInstanceState)
    WindowCompat.setDecorFitsSystemWindows(window, false)

    val initialQuestion = QuickDecisionStore(this).readSharedQuestion()
    val appSettings = getSharedPreferences(APP_PREFS_NAME, MODE_PRIVATE).readAppSettings()

    setContent {
      YesnorandomizerTheme {
        SoundEffectOnInteraction(enabled = appSettings.soundEnabled) {
          WidgetQuestionOverlay(
            initialQuestion = initialQuestion,
            onDismiss = ::finish,
            onSave = ::saveQuestionAndFinish
          )
        }
      }
    }
  }

  private fun saveQuestionAndFinish(rawText: String) {
    val normalized = rawText.trim()
    QuickDecisionStore(this).writeQuestionFromWidget(normalized)
    DecisionAppWidgetProvider.updateAllWidgets(this)
    DecisionTileService.requestTileRefresh(this)
    finish()
  }

  @Suppress("DEPRECATION")
  private fun applySavedLocale() {
    val languageCode = resolveSavedAppLanguage()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val localeManager = getSystemService(LOCALE_SERVICE) as LocaleManager
      localeManager.applicationLocales = LocaleList.forLanguageTags(languageCode)
    } else {
      val locale = Locale.forLanguageTag(languageCode)
      Locale.setDefault(locale)
      val config = Configuration(resources.configuration)
      config.setLocale(locale)
      createConfigurationContext(config)
      resources.updateConfiguration(config, resources.displayMetrics)
    }
  }
}

@Composable
internal fun WidgetQuestionOverlay(
  initialQuestion: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit
) {
  var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
    mutableStateOf(
      TextFieldValue(
        text = initialQuestion,
        selection = TextRange(initialQuestion.length)
      )
    )
  }
  val focusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current
  val backdropInteraction = remember { MutableInteractionSource() }
  val cardInteraction = remember { MutableInteractionSource() }

  LaunchedEffect(Unit) {
    val _ = runCatching {
      focusRequester.requestFocus()
      keyboardController?.show()
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.45f))
      .clickable(
        interactionSource = backdropInteraction,
        indication = null,
        onClick = onDismiss
      )
      .safeDrawingPadding()
      .imePadding(),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      shadowElevation = 8.dp,
      modifier = Modifier
        .widthIn(max = 420.dp)
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .clickable(
          interactionSource = cardInteraction,
          indication = null,
          onClick = {}
        )
        .testTag("widget-question-dialog")
    ) {
      Column(modifier = Modifier.padding(20.dp)) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          value = value,
          onValueChange = { value = it },
          label = { Text(stringResource(R.string.question_text_hint)) },
          singleLine = true,
          trailingIcon = if (value.text.isNotEmpty()) {
            {
              IconButton(
                onClick = { value = TextFieldValue("") },
                modifier = Modifier.testTag("widget-question-clear")
              ) {
                Icon(
                  imageVector = Icons.Default.Clear,
                  contentDescription = stringResource(R.string.widget_reset_label)
                )
              }
            }
          } else null,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done
          ),
          keyboardActions = KeyboardActions(
            onDone = { onSave(value.text) }
          ),
          modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag("widget-question-input")
        )
        Spacer(Modifier.height(16.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("widget-question-cancel")
          ) {
            Text(stringResource(android.R.string.cancel))
          }
          Button(
            onClick = { onSave(value.text) },
            modifier = Modifier
              .padding(start = 8.dp)
              .testTag("widget-question-save")
          ) {
            Text(stringResource(android.R.string.ok))
          }
        }
      }
    }
  }
}
