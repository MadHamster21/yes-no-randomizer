package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
  onClick: () -> Unit
) {
  IconButton(
    onClick = onClick,
    modifier = Modifier.testTag("settings-button")
  ) {
    Icon(
      Icons.Default.Settings,
      contentDescription = stringResource(R.string.settings_label)
    )
  }
}

@Composable
internal fun SettingsScreen(
  settings: AppSettings,
  appVersion: String,
  onRollSpeedChange: (RollSpeed) -> Unit,
  onSoundEnabledChange: (Boolean) -> Unit,
  onHapticsEnabledChange: (Boolean) -> Unit,
  onSendFeedback: () -> Unit,
  onOpenPrivacyPolicy: () -> Unit,
  onOpenMoreApps: () -> Unit,
  onBack: () -> Unit,
  onAddWidget: (() -> Unit)? = null,
  shakeAvailable: Boolean,
  onShakeEnabledChange: (Boolean) -> Unit,
  onShakeSensitivityChange: (ShakeSensitivity) -> Unit,
  translationEnabled: Boolean = true,
  onTranslationEnabledChange: ((Boolean) -> Unit)? = null,
  appLanguage: @Composable () -> Unit
) {
  val speedOptions = listOf(
    RollSpeed.INSTANT to R.string.roll_speed_instant,
    RollSpeed.QUICK to R.string.roll_speed_quick,
    RollSpeed.CLASSIC to R.string.roll_speed_classic
  )
  Subpage(
    title = stringResource(R.string.settings_label),
    onBack = onBack,
    backTag = "settings-close",
    modifier = Modifier.testTag("settings-screen")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      SettingsSection(R.string.settings_rolling) {
        Text(
          text = stringResource(R.string.roll_speed_label),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 2.dp)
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
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("roll-speed-${speed.id}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              RadioButton(selected = selected, onClick = null)
              Text(stringResource(labelRes), style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
        SettingsDivider()
        ShakeSettings(settings, shakeAvailable, onShakeEnabledChange, onShakeSensitivityChange)
      }

      SettingsSection(R.string.settings_feedback) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
              value = settings.soundEnabled,
              role = Role.Switch,
              onValueChange = onSoundEnabledChange
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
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
        SettingsDivider()
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
              value = settings.hapticsEnabled,
              role = Role.Switch,
              onValueChange = onHapticsEnabledChange
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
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
      }

      SettingsSection(R.string.language_label) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
          appLanguage()
        }
        if (onTranslationEnabledChange != null) {
          SettingsDivider()
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .toggleable(
                value = translationEnabled,
                role = Role.Switch,
                onValueChange = onTranslationEnabledChange
              )
              .padding(horizontal = 16.dp, vertical = 10.dp)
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
      }

      if (onAddWidget != null) {
        SettingsCard {
          SettingsLinkRow(
            label = stringResource(R.string.add_widget_label),
            tag = "add-widget",
            onClick = {
              onBack()
              onAddWidget()
            }
          )
        }
      }

      SettingsSection(R.string.settings_about) {
        SettingsLinkRow(
          label = stringResource(R.string.send_feedback_label),
          tag = "send-feedback",
          onClick = onSendFeedback
        )
        SettingsDivider()
        SettingsLinkRow(
          label = stringResource(R.string.privacy_policy_label),
          tag = "privacy-policy",
          onClick = onOpenPrivacyPolicy
        )
        SettingsDivider()
        SettingsLinkRow(
          label = stringResource(R.string.more_apps_label),
          tag = "more-apps",
          onClick = onOpenMoreApps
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
        textAlign = TextAlign.Center,
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 4.dp)
          .testTag("settings-version")
      )
    }
  }
}

@Composable
private fun SettingsSection(
  titleRes: Int,
  content: @Composable ColumnScope.() -> Unit
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text(
      text = stringResource(titleRes),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(start = 4.dp)
    )
    SettingsCard(content = content)
  }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colors.surfaceContainerLow,
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.18f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.fillMaxWidth(), content = content)
  }
}

@Composable
private fun SettingsDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(horizontal = 16.dp),
    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
  )
}

@Composable
private fun SettingsLinkRow(
  label: String,
  tag: String,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp)
      .testTag(tag),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.fillMaxWidth()
    )
  }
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
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .toggleable(
        value = enabled,
        enabled = available,
        role = Role.Switch,
        onValueChange = onEnabledChange
      )
      .padding(horizontal = 16.dp, vertical = 10.dp)
      .testTag("shake-to-roll-toggle"),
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
    Column(
      Modifier
        .fillMaxWidth()
        .padding(bottom = 6.dp)
        .selectableGroup()
    ) {
      Text(
        stringResource(R.string.shake_sensitivity_label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 2.dp)
      )
      for (level in ShakeSensitivity.entries) {
        val label = when (level) {
          ShakeSensitivity.LOW -> R.string.shake_sensitivity_low
          ShakeSensitivity.MEDIUM -> R.string.shake_sensitivity_medium
          ShakeSensitivity.HIGH -> R.string.shake_sensitivity_high
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(
              settings.shakeSensitivity == level,
              role = Role.RadioButton
            ) { onSensitivityChange(level) }
            .padding(horizontal = 16.dp, vertical = 4.dp)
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
