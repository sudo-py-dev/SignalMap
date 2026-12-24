package dev.sudopy.signalmap.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import dev.sudopy.signalmap.ui.Dimens

/** The offline map line sits above the dock, or beside it when the screen is wide and low. */
@Composable
internal fun HomeBottomBar(offlineMaps: (@Composable () -> Unit)?, modifier: Modifier = Modifier, dock: @Composable () -> Unit) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    BoxWithConstraints(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
    ) {
        if (offlineMaps != null && maxWidth >= Dimens.expandedBreakpoint && maxWidth > screenHeight) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f).padding(bottom = Dimens.spaceS)) { offlineMaps() }
                Box(Modifier.weight(2f)) { dock() }
            }
        } else {
            Column {
                offlineMaps?.invoke()
                dock()
            }
        }
    }
}
