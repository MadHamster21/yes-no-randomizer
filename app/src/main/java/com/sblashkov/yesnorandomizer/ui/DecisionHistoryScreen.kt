package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.history.DecisionHistory
import com.sblashkov.yesnorandomizer.history.DecisionHistoryEntry
import com.sblashkov.yesnorandomizer.history.HistoryOutcome
import com.sblashkov.yesnorandomizer.history.RECENT_ROLL_LIMIT
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.history.RollStats
import com.sblashkov.yesnorandomizer.history.displayLabel
import com.sblashkov.yesnorandomizer.mode.DiePaletteSlot
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.MODE_CLASSIC_D6
import com.sblashkov.yesnorandomizer.mode.MODE_WHEEL_BREAK
import com.sblashkov.yesnorandomizer.mode.MODE_WHEEL_FOOD
import com.sblashkov.yesnorandomizer.mode.MODE_WHEEL_MOVIE
import com.sblashkov.yesnorandomizer.mode.MODE_YES_NO_MAYBE
import com.sblashkov.yesnorandomizer.mode.OUTCOME_D6_PREFIX
import com.sblashkov.yesnorandomizer.mode.OUTCOME_MAYBE
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.widget.OUTCOME_NO
import com.sblashkov.yesnorandomizer.widget.OUTCOME_YES
import java.text.DateFormat
import java.text.NumberFormat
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
    PrimaryTabRow(
      selectedTabIndex = if (showFavorites) 1 else 0,
      containerColor = MaterialTheme.colorScheme.background
    ) {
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
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .padding(top = 8.dp)
        .testTag("history-entries"),
      verticalArrangement = Arrangement.spacedBy(8.dp)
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp)
          )
        }
      }
      items(entries, key = { it.id }) { entry ->
        val matchedPreset = presets.firstOrNull { it.id == entry.modeId }
        val isWheelEntry = matchedPreset?.isWheel == true ||
            WheelMechanics.isBuiltInWheelId(entry.modeId) ||
            entry.modeId.startsWith("wheel_")
        HistoryEntryCard(
          entry = entry,
          isWheel = isWheelEntry,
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
          Text(stringResource(android.R.string.cancel))
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            onClear()
            confirmClear = false
          },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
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
  val colors = MaterialTheme.colorScheme
  val locale = LocalConfiguration.current.locales[0] ?: Locale.ROOT
  val percentFormat = remember(locale) { NumberFormat.getPercentInstance(locale) }

  Column(Modifier.fillMaxWidth()) {
    TextButton(
      onClick = onToggle,
      modifier = Modifier.testTag("history-stats-toggle")
    ) {
      Text(stringResource(if (preset.isWheel) R.string.history_stats_wheel else R.string.history_stats))
      Icon(
        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
        contentDescription = null
      )
    }
    if (expanded) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.2f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 4.dp)
          .testTag("history-stats")
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            stringResource(
              if (preset.isWheel) R.string.history_stats_wheel_summary else R.string.history_stats_summary,
              preset.title,
              stats.total
            ),
            style = MaterialTheme.typography.titleSmall
          )
          if (stats.total > 0) {
            val displayCounts = if (preset.options.size > 8) {
              stats.counts.entries
                .filter { it.value > 0 }
                .sortedByDescending { it.value }
            } else {
              stats.counts.entries.toList()
            }
            displayCounts.forEach { [outcome, count] ->
              val label = outcome.displayLabel(context)
              val fraction = count.toFloat() / stats.total
              val barColor = paletteSlotForOutcome(preset, outcome).swatchColor(colors)
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    stringResource(R.string.history_stats_count, label, count),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    percentFormat.format(fraction.toDouble()),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                  )
                }
                LinearProgressIndicator(
                  progress = { fraction },
                  color = barColor,
                  trackColor = colors.surfaceContainerHighest,
                  strokeCap = StrokeCap.Round,
                  drawStopIndicator = {},
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                )
              }
            }
            if (stats.streakOutcome != null) {
              Text(
                stringResource(
                  R.string.history_stats_streak,
                  stats.streakOutcome.displayLabel(context),
                  stats.streakCount
                ),
                style = MaterialTheme.typography.bodyMedium
              )
            }
          }
          Text(
            stringResource(
              if (preset.isWheel) R.string.history_stats_wheel_window else R.string.history_stats_window,
              RECENT_ROLL_LIMIT
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
          )
        }
      }
    }
  }
}

private fun paletteSlotForOutcome(preset: DiePreset, outcome: HistoryOutcome): DiePaletteSlot {
  preset.options.firstOrNull { it.key == outcome.key }?.let { return it.paletteSlot }
  return when {
    outcome.key == OUTCOME_YES -> DiePaletteSlot.SLOT_0
    outcome.key == OUTCOME_NO -> DiePaletteSlot.SLOT_1
    outcome.key == OUTCOME_MAYBE -> DiePaletteSlot.SLOT_2
    outcome.key.startsWith(OUTCOME_D6_PREFIX) -> {
      val pip = outcome.key.removePrefix(OUTCOME_D6_PREFIX).toIntOrNull() ?: 1
      DiePaletteSlot.fromIndex((pip - 1).coerceAtLeast(0))
    }

    else -> DiePaletteSlot.SLOT_0
  }
}

@Composable
private fun HistoryEntryCard(
  entry: DecisionHistoryEntry,
  isWheel: Boolean,
  isFavorite: Boolean,
  canRoll: Boolean,
  onFavorite: () -> Unit,
  onReroll: () -> Unit,
  onShare: () -> Unit
) {
  val context = LocalContext.current
  val colors = MaterialTheme.colorScheme
  val locale = LocalConfiguration.current.locales[0] ?: Locale.ROOT
  val timestamp = remember(entry.timeMillis, locale) {
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
      .format(Date(entry.timeMillis))
  }
  val title = entry.customModeTitle ?: stringResource(
    when (entry.modeId) {
      MODE_YES_NO_MAYBE -> R.string.die_preset_yes_no_maybe
      MODE_CLASSIC_D6 -> R.string.die_preset_classic_d6
      MODE_WHEEL_FOOD -> R.string.wheel_preset_food_title
      MODE_WHEEL_MOVIE -> R.string.wheel_preset_movie_title
      MODE_WHEEL_BREAK -> R.string.wheel_preset_break_title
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
  val [badgeBg, badgeFg] = (DiePaletteSlot.forAccent(entry.accent) ?: DiePaletteSlot.SLOT_0)
    .faceColors(colors)

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.18f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("history-entry")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 12.dp)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 2.dp, top = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconToggleButton(
          checked = isFavorite,
          onCheckedChange = { onFavorite() },
          modifier = Modifier.testTag("history-favorite-action")
        ) {
          val gold =
            if (colors.background.luminance() < 0.5f) Color(0xFFFFCF63) else Color(0xFF8A6100)
          val description = stringResource(
            if (isFavorite) R.string.history_remove_favorite else R.string.history_add_favorite
          )
          if (isFavorite) {
            Icon(Icons.Filled.Star, description, tint = gold)
          } else {
            Icon(
              painterResource(R.drawable.ic_star_outline),
              description,
              tint = colors.onSurfaceVariant
            )
          }
        }
        Box(
          modifier = Modifier
            .weight(1f)
            .padding(end = 4.dp),
          contentAlignment = Alignment.CenterStart
        ) {
          Box(
            modifier = Modifier
              .background(badgeBg, RoundedCornerShape(10.dp))
              .padding(horizontal = 10.dp, vertical = 3.dp)
          ) {
            Text(
              text = entry.outcome.displayLabel(context),
              style = MaterialTheme.typography.labelLarge,
              color = badgeFg,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        IconButton(
          onClick = onReroll,
          enabled = canRoll,
          modifier = Modifier.testTag("history-reroll-action")
        ) {
          Icon(
            Icons.Default.Refresh,
            contentDescription = stringResource(R.string.history_reroll),
            tint = colors.onSurfaceVariant.copy(alpha = if (canRoll) 1f else 0.38f)
          )
        }
        IconButton(
          onClick = onShare,
          modifier = Modifier.testTag("history-share-action")
        ) {
          Icon(
            Icons.Default.Share,
            contentDescription = stringResource(R.string.history_share),
            tint = colors.onSurfaceVariant
          )
        }
      }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        if (entry.question.isNotBlank()) {
          Text(
            entry.question,
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            painter = painterResource(if (isWheel) R.drawable.ic_wheel else R.drawable.ic_qs_dice),
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.85f),
            modifier = Modifier.size(14.dp)
          )
          Spacer(Modifier.width(5.dp))
          Text(
            stringResource(R.string.history_entry_metadata, title, timestamp, method),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}
