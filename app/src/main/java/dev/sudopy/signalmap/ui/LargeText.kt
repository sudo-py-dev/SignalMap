package dev.sudopy.signalmap.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

private const val LARGE_TEXT = 1.3f

/** Text is so big that things side by side must go below each other. */
@Composable
internal fun isLargeText(): Boolean = LocalDensity.current.fontScale > LARGE_TEXT
