package com.sblashkov.yesnorandomizer.ui

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable

internal const val DECISION_ROUTE = "decision"
internal const val SETTINGS_ROUTE = "settings"
internal const val HISTORY_ROUTE = "history"
private const val CREATE_DIE_ROUTE = "dice/new"
private const val EDIT_DIE_ROUTE = "dice/edit"
private const val PRESET_ID = "presetId"

internal fun NavHostController.openDieEditor(presetId: String? = null) {
  val route = if (presetId == null) CREATE_DIE_ROUTE else "$EDIT_DIE_ROUTE/${Uri.encode(presetId)}"
  navigate(route) { launchSingleTop = true }
}

@Composable
internal fun AppNavigation(
  controller: NavHostController,
  decision: @Composable () -> Unit,
  settings: @Composable () -> Unit,
  history: @Composable () -> Unit,
  dieEditor: @Composable (String?) -> Unit
) {
  val currentDecision by rememberUpdatedState(decision)
  val currentSettings by rememberUpdatedState(settings)
  val currentHistory by rememberUpdatedState(history)
  val currentDieEditor by rememberUpdatedState(dieEditor)
  NavHost(
    navController = controller,
    startDestination = DECISION_ROUTE,
    enterTransition = { EnterTransition.None },
    exitTransition = { ExitTransition.None }
  ) {
    composable(DECISION_ROUTE) { currentDecision() }
    composable(SETTINGS_ROUTE) { currentSettings() }
    composable(HISTORY_ROUTE) { currentHistory() }
    composable(CREATE_DIE_ROUTE) { currentDieEditor(null) }
    composable(
      "$EDIT_DIE_ROUTE/{$PRESET_ID}",
      arguments = listOf(navArgument(PRESET_ID) { type = NavType.StringType })
    ) { entry ->
      currentDieEditor(checkNotNull(entry.arguments?.getString(PRESET_ID)))
    }
  }
}
