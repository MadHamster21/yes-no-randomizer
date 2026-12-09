package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.history.DecisionHistory
import com.sblashkov.yesnorandomizer.history.DecisionHistoryEntry
import com.sblashkov.yesnorandomizer.history.RECENT_ROLL_LIMIT
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.history.RollStats
import com.sblashkov.yesnorandomizer.history.displayLabel
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.MODE_CLASSIC_D6
import com.sblashkov.yesnorandomizer.mode.MODE_YES_NO_MAYBE
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DecisionHistoryScreen(
  history: DecisionHistory,
  activePreset: DiePreset,
  presets: List<DiePreset>,
  canRoll: Boolean,
  onBack: () -> Unit,
  onFavorite: (String) -> Unit,
  onReroll: (DecisionHistoryEntry) -> Unit,
  onShare: (DecisionHistoryEntry) -> Unit,
  onClear: () -> Unit
) {
  var showFavorites by rememberSaveable { mutableStateOf(false) }
  var statsExpanded by rememberSaveable { mutableStateOf(false) }
  var confirmClear by rememberSaveable { mutableStateOf(false) }
  val entries = if (showFavorites) history.favorites else history.recent
  val favorites = remember(history.favorites) { history.favorites.map { it.id }.toSet() }
  val availableModes = remember(presets) { presets.map { it.id }.toSet() }
  val recentScroll = rememberLazyListState()
  val favoritesScroll = rememberLazyListState()

  Subpage(
    title = stringResource(R.string.history_title),
    onBack = onBack,
    backTag = "history-close",
    modifier = Modifier.testTag("decision-history-screen"),
    scrollContent = false,
    actions = {
      if (history.recent.isNotEmpty() || favorites.isNotEmpty()) {
        IconButton(
          onClick = { confirmClear = true },
          modifier = Modifier.testTag("history-clear")
        ) {
          Icon(Icons.Default.Delete, stringResource(R.string.history_clear))
        }
      }
    }
  ) {
    PrimaryTabRow(selectedTabIndex = if (showFavorites) 1 else 0) {
      Tab(
        selected = !showFavorites,
        onClick = { showFavorites = false },
        text = { Text(stringResource(R.string.history_recent)) },
        modifier = Modifier.testTag("history-recent-tab")
      )
      Tab(
        selected = showFavorites,
        onClick = { showFavorites = true },
        text = { Text(stringResource(R.string.history_favorites)) },
        modifier = Modifier.testTag("history-favorites-tab")
      )
    }
    LazyColumn(
      state = if (showFavorites) favoritesScroll else recentScroll,
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("history-entries"),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      if (!showFavorites && entries.isNotEmpty()) {
        item(key = "stats") {
          val stats = remember(history.recent, activePreset) { history.statsFor(activePreset) }
          RollStatsPanel(activePreset, stats, statsExpanded) { statsExpanded = !statsExpanded }
        }
      }
      if (entries.isEmpty()) {
        item(key = "empty") {
          Text(
            stringResource(
              if (showFavorites) R.string.history_empty_favorites else R.string.history_empty
            ),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(vertical = 12.dp)
          )
        }
      }
      items(entries, key = { it.id }) { entry ->
        HistoryEntryCard(
          entry = entry,
          isFavorite = entry.id in favorites,
          canRoll = canRoll && entry.modeId in availableModes,
          onFavorite = { onFavorite(entry.id) },
          onReroll = { onReroll(entry) },
          onShare = { onShare(entry) }
        )
      }
    }
  }

  if (confirmClear) {
    AlertDialog(
      onDismissRequest = { confirmClear = false },
      title = { Text(stringResource(R.string.history_clear)) },
      text = { Text(stringResource(R.string.history_clear_description)) },
      dismissButton = {
        TextButton(onClick = { confirmClear = false }) {
          Text(stringResource(R.string.close_label))
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            onClear()
            confirmClear = false
          },
          modifier = Modifier.testTag("history-confirm-clear")
        ) {
          Text(stringResource(R.string.history_clear))
        }
      }
    )
  }
}

@Composable
private fun RollStatsPanel(
  preset: DiePreset,
  stats: RollStats,
  expanded: Boolean,
  onToggle: () -> Unit
) {
  val context = LocalContext.current
  Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
    TextButton(
      onClick = onToggle,
      modifier = Modifier.testTag("history-stats-toggle")
    ) {
      Text(stringResource(R.string.history_stats))
      Icon(
        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
        contentDescription = null
      )
    }
    if (expanded) {
      Column(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
          .testTag("history-stats"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          stringResource(R.string.history_stats_summary, preset.title, stats.total),
          style = MaterialTheme.typography.titleSmall
        )
        if (stats.total > 0) {
          stats.counts.forEach { (outcome, count) ->
            val label = outcome.displayLabel(context)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(stringResource(R.string.history_stats_count, label, count))
              LinearProgressIndicator(
                progress = { count.toFloat() / stats.total },
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
          if (stats.streakOutcome != null) {
            Text(
              stringResource(
                R.string.history_stats_streak,
                stats.streakOutcome.displayLabel(context),
                stats.streakCount
              )
            )
          }
        }
        Text(
          stringResource(R.string.history_stats_window, RECENT_ROLL_LIMIT),
          style = MaterialTheme.typography.bodySmall
        )
      }
    }
  }
}

@Composable
private fun HistoryEntryCard(
  entry: DecisionHistoryEntry,
  isFavorite: Boolean,
  canRoll: Boolean,
  onFavorite: () -> Unit,
  onReroll: () -> Unit,
  onShare: () -> Unit
) {
  val context = LocalContext.current
  val locale = LocalConfiguration.current.locales[0] ?: Locale.ROOT
  val timestamp = remember(entry.timeMillis, locale) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
      .format(Date(entry.timeMillis))
  }
  val title = entry.customModeTitle ?: stringResource(
    when (entry.modeId) {
      MODE_YES_NO_MAYBE -> R.string.die_preset_yes_no_maybe
      MODE_CLASSIC_D6 -> R.string.die_preset_classic_d6
      else -> R.string.die_preset_yes_no
    }
  )
  val method = stringResource(
    when (entry.method) {
      RollMethod.RANDOM -> R.string.history_random
      RollMethod.SWIPE -> R.string.history_swipe
      RollMethod.SHAKE -> R.string.history_shake
    }
  )
  Card(Modifier.fillMaxWidth().testTag("history-entry")) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp)) {
      Column(
        modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            entry.outcome.displayLabel(context),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (isFavorite) {
            Icon(
              Icons.Default.Favorite,
              contentDescription = stringResource(R.string.history_favorites),
              modifier = Modifier.size(14.dp),
              tint = MaterialTheme.colorScheme.primary
            )
          }
        }
        if (entry.question.isNotBlank()) {
          Text(
            entry.question,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Text(
          stringResource(R.string.history_entry_metadata, title, timestamp, method),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      var menuOpen by remember { mutableStateOf(false) }
      Box {
        IconButton(
          onClick = { menuOpen = true },
          modifier = Modifier.testTag("history-entry-menu")
        ) {
          Icon(Icons.Default.MoreVert, stringResource(R.string.history_entry_actions))
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.history_reroll)) },
            onClick = {
              menuOpen = false
              onReroll()
            },
            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
            enabled = canRoll,
            modifier = Modifier.testTag("history-reroll-action")
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.history_share)) },
            onClick = {
              menuOpen = false
              onShare()
            },
            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
            modifier = Modifier.testTag("history-share-action")
          )
          DropdownMenuItem(
            text = {
              Text(
                stringResource(
                  if (isFavorite) R.string.history_remove_favorite else R.string.history_add_favorite
                )
              )
            },
            onClick = {
              menuOpen = false
              onFavorite()
            },
            leadingIcon = {
              Icon(
                if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = null
              )
            },
            modifier = Modifier.testTag("history-favorite-action")
          )
        }
      }
    }
  }
}
