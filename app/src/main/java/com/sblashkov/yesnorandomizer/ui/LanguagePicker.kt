package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R

@Composable
internal fun LanguagePicker(
  languages: Map<String, String>,
  selected: String?,
  onSelect: (String?) -> Unit,
  modifier: Modifier = Modifier
) {
  var open by rememberSaveable { mutableStateOf(false) }
  val systemDefault = stringResource(R.string.app_language_system_default)
  Row(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable(role = Role.Button) { open = true }
      .padding(vertical = 8.dp)
      .testTag("language-picker"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Column(Modifier.weight(1f)) {
      Text(stringResource(R.string.app_language_label), style = MaterialTheme.typography.bodyLarge)
      Text(
        languages[selected] ?: systemDefault, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
  }
  if (open) {
    val entries = languages.toList()
    val listState =
      rememberLazyListState(entries.indexOfFirst { it.first == selected }.coerceAtLeast(0))
    AlertDialog(
      onDismissRequest = { open = false },
      title = { Text(stringResource(R.string.app_language_label)) },
      text = {
        Column(Modifier.selectableGroup()) {
          LanguageOption(systemDefault, selected == null, "app-language-system") {
            open = false
            onSelect(null)
          }
          HorizontalDivider()
          LazyColumn(
            state = listState,
            modifier = Modifier
              .heightIn(max = 360.dp)
              .testTag("language-list")
          ) {
            items(entries, key = { it.first }) { [code, name] ->
              LanguageOption(name, code == selected, "app-language-$code") {
                open = false
                onSelect(code)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.cancel)) }
      }
    )
  }
}

@Composable
private fun LanguageOption(name: String, selected: Boolean, tag: String, onClick: () -> Unit) {
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
      .padding(vertical = 8.dp)
      .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    RadioButton(selected = selected, onClick = null)
    Text(name)
  }
}
