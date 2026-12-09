package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R

internal const val PRIVACY_POLICY_URL = "https://yesno.apps.marserlabs.com/privacy"
internal const val MORE_APPS_URL = "https://apps.marserlabs.com/"
internal const val FEEDBACK_EMAIL = "support@marserlabs.com"
internal const val STUDIO_NAME = "Marser Labs"

@Composable
internal fun SettingsButton(
  settings: AppSettings,
  appVersion: String,
  onRollSpeedChange: (RollSpeed) -> Unit,
  onSoundEnabledChange: (Boolean) -> Unit,
  onHapticsEnabledChange: (Boolean) -> Unit,
  onSendFeedback: () -> Unit,
  onOpenPrivacyPolicy: () -> Unit,
  onOpenMoreApps: () -> Unit,
  modifier: Modifier = Modifier,
  onAddWidget: (() -> Unit)? = null,
  shakeAvailable: Boolean,
  onShakeEnabledChange: (Boolean) -> Unit,
  onShakeSensitivityChange: (ShakeSensitivity) -> Unit,
  translationEnabled: Boolean = true,
  onTranslationEnabledChange: ((Boolean) -> Unit)? = null
) {
  var open by rememberSaveable { mutableStateOf(false) }
  IconButton(
    onClick = { open = true },
    modifier = modifier.testTag("settings-button")
  ) {
    Icon(
      Icons.Default.Settings,
      contentDescription = stringResource(R.string.settings_label)
    )
  }
  if (open) {
    SettingsDialog(
      settings = settings,
      appVersion = appVersion,
      onRollSpeedChange = onRollSpeedChange,
      onSoundEnabledChange = onSoundEnabledChange,
      onHapticsEnabledChange = onHapticsEnabledChange,
      onSendFeedback = onSendFeedback,
      onOpenPrivacyPolicy = onOpenPrivacyPolicy,
      onOpenMoreApps = onOpenMoreApps,
      onDismiss = { open = false },
      onAddWidget = onAddWidget,
      shakeAvailable = shakeAvailable,
      onShakeEnabledChange = onShakeEnabledChange,
      onShakeSensitivityChange = onShakeSensitivityChange,
      translationEnabled = translationEnabled,
      onTranslationEnabledChange = onTranslationEnabledChange
    )
  }
}

@Composable
internal fun SettingsDialog(
  settings: AppSettings,
  appVersion: String,
  onRollSpeedChange: (RollSpeed) -> Unit,
  onSoundEnabledChange: (Boolean) -> Unit,
  onHapticsEnabledChange: (Boolean) -> Unit,
  onSendFeedback: () -> Unit,
  onOpenPrivacyPolicy: () -> Unit,
  onOpenMoreApps: () -> Unit,
  onDismiss: () -> Unit,
  onAddWidget: (() -> Unit)? = null,
  shakeAvailable: Boolean,
  onShakeEnabledChange: (Boolean) -> Unit,
  onShakeSensitivityChange: (ShakeSensitivity) -> Unit,
  translationEnabled: Boolean = true,
  onTranslationEnabledChange: ((Boolean) -> Unit)? = null
) {
  val speedOptions = listOf(
    RollSpeed.INSTANT to R.string.roll_speed_instant,
    RollSpeed.QUICK to R.string.roll_speed_quick,
    RollSpeed.CLASSIC to R.string.roll_speed_classic
  )
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("settings-dialog"),
    title = { Text(stringResource(R.string.settings_label)) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = stringResource(R.string.roll_speed_label),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.selectableGroup()) {
          for ([speed, labelRes] in speedOptions) {
            val selected = settings.rollSpeed == speed
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(
                  selected = selected,
                  role = Role.RadioButton,
                  onClick = { onRollSpeedChange(speed) }
                )
                .padding(vertical = 4.dp)
                .testTag("roll-speed-${speed.id}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              RadioButton(selected = selected, onClick = null)
              Text(stringResource(labelRes), style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
        HorizontalDivider()
        ShakeSettings(settings, shakeAvailable, onShakeEnabledChange, onShakeSensitivityChange)
        HorizontalDivider()
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
              value = settings.soundEnabled,
              role = Role.Switch,
              onValueChange = onSoundEnabledChange
            )
            .padding(vertical = 4.dp)
            .testTag("sound-effects-toggle"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.sound_effects_label),
              style = MaterialTheme.typography.bodyLarge
            )
            Text(
              text = stringResource(R.string.sound_effects_summary),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Switch(checked = settings.soundEnabled, onCheckedChange = null)
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
              value = settings.hapticsEnabled,
              role = Role.Switch,
              onValueChange = onHapticsEnabledChange
            )
            .padding(vertical = 4.dp)
            .testTag("haptics-toggle"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.haptics_label),
              style = MaterialTheme.typography.bodyLarge
            )
            Text(
              text = stringResource(R.string.haptics_summary),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Switch(checked = settings.hapticsEnabled, onCheckedChange = null)
        }
        if (onTranslationEnabledChange != null) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .toggleable(
                value = translationEnabled,
                role = Role.Switch,
                onValueChange = onTranslationEnabledChange
              )
              .padding(vertical = 4.dp)
              .testTag("enable-question-translation"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Text(
              text = stringResource(R.string.translation_language_picker_hint),
              style = MaterialTheme.typography.bodyLarge,
              modifier = Modifier.weight(1f)
            )
            Switch(checked = translationEnabled, onCheckedChange = null)
          }
        }
        HorizontalDivider()
        if (onAddWidget != null) {
          TextButton(
            onClick = {
              onDismiss()
              onAddWidget()
            },
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("add-widget")
          ) {
            Text(
              text = stringResource(R.string.add_widget_label),
              modifier = Modifier.fillMaxWidth(),
              textAlign = TextAlign.Start
            )
          }
        }
        TextButton(
          onClick = onSendFeedback,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("send-feedback")
        ) {
          Text(
            text = stringResource(R.string.send_feedback_label),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Start
          )
        }
        TextButton(
          onClick = onOpenPrivacyPolicy,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("privacy-policy")
        ) {
          Text(
            text = stringResource(R.string.privacy_policy_label),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Start
          )
        }
        TextButton(
          onClick = onOpenMoreApps,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("more-apps")
        ) {
          Text(
            text = stringResource(R.string.more_apps_label),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Start
          )
        }
        val footerText = if (appVersion.isNotBlank()) {
          "${stringResource(R.string.app_version_format, appVersion)} · $STUDIO_NAME"
        } else {
          STUDIO_NAME
        }
        Text(
          text = footerText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .padding(top = 4.dp)
            .testTag("settings-version")
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("settings-close")
      ) {
        Text(stringResource(R.string.close_label))
      }
    }
  )
}

@Composable
private fun ShakeSettings(
  settings: AppSettings,
  available: Boolean,
  onEnabledChange: (Boolean) -> Unit,
  onSensitivityChange: (ShakeSensitivity) -> Unit
) {
  val enabled = available && settings.shakeEnabled
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
      .toggleable(
        value = enabled,
        enabled = available,
        role = Role.Switch,
        onValueChange = onEnabledChange
      )
      .padding(vertical = 4.dp).testTag("shake-to-roll-toggle"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Column(Modifier.weight(1f)) {
      Text(stringResource(R.string.shake_to_roll_label), style = MaterialTheme.typography.bodyLarge)
      Text(
        stringResource(if (available) R.string.shake_to_roll_summary else R.string.shake_sensor_unavailable),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    Switch(checked = enabled, onCheckedChange = null, enabled = available)
  }
  if (enabled) {
    Column(Modifier.fillMaxWidth().selectableGroup()) {
      Text(
        stringResource(R.string.shake_sensitivity_label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
      )
      for (level in ShakeSensitivity.entries) {
        val label = when (level) {
          ShakeSensitivity.LOW -> R.string.shake_sensitivity_low
          ShakeSensitivity.MEDIUM -> R.string.shake_sensitivity_medium
          ShakeSensitivity.HIGH -> R.string.shake_sensitivity_high
        }
        Row(
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(
              settings.shakeSensitivity == level,
              role = Role.RadioButton
            ) { onSensitivityChange(level) }
            .testTag("shake-sensitivity-${level.id}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          RadioButton(selected = settings.shakeSensitivity == level, onClick = null)
          Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        }
      }
    }
  }
}
