package com.sblashkov.yesnorandomizer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sblashkov.yesnorandomizer.R

@Composable
internal fun Subpage(
  title: String,
  onBack: () -> Unit,
  backTag: String,
  modifier: Modifier = Modifier,
  scrollContent: Boolean = true,
  actions: @Composable RowScope.() -> Unit = {},
  content: @Composable ColumnScope.() -> Unit
) {
  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      val largeText = LocalDensity.current.fontScale >= 1.3f
      Box(
        Modifier
          .fillMaxWidth()
          .windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
          ),
        contentAlignment = Alignment.TopCenter
      ) {
        TopAppBar(
          modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
          expandedHeight = if (largeText) 88.dp else 64.dp,
          windowInsets = WindowInsets(0, 0, 0, 0),
          title = {
            Text(
              title,
              maxLines = if (largeText) 2 else 1,
              overflow = TextOverflow.Ellipsis
            )
          },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag(backTag)) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
            }
          },
          actions = actions
        )
      }
    }
  ) { padding ->
    Box(
      Modifier
        .fillMaxSize()
        .padding(padding)
        .consumeWindowInsets(padding)
        .imePadding(),
      contentAlignment = Alignment.TopCenter
    ) {
      val scrolling =
        if (scrollContent) Modifier.verticalScroll(rememberScrollState()) else Modifier
      Column(
        Modifier
          .widthIn(max = 560.dp)
          .fillMaxWidth()
          .then(scrolling)
          .padding(horizontal = 20.dp, vertical = 12.dp),
        content = content
      )
    }
  }
}
