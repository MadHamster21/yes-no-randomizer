package com.sblashkov.yesnorandomizer

import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

internal fun SemanticsNodeInteractionsProvider.openAppLanguagePicker() {
  onNodeWithTag("settings-button").performClick()
  onNodeWithTag("language-picker").performScrollTo().performClick()
}
