package dev.sudopy.signalmap.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSheet(
    onDismiss: () -> Unit,
    expandOnOpen: Boolean = false,
    respectHorizontalInsets: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        // No grab bar: it is visual noise. Swipe down, tapping outside and back still close the sheet.
        dragHandle = null,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expandOnOpen),
        shape = GlassSheetShape,
        containerColor = LocalGlassFinish.current.overlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.22f),
        windowInsets = if (respectHorizontalInsets) {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        } else {
            BottomSheetDefaults.windowInsets
        },
    ) {
        BlurBehindGlass()
        content()
    }
}

@Composable
internal fun GlassDialog(
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
) {
    AlertDialog(
        modifier = Modifier.border(glassRim(), GlassPanelShape),
        onDismissRequest = onDismiss,
        title = {
            BlurBehindGlass()
            title()
        },
        text = text,
        confirmButton = confirmButton,
        shape = GlassPanelShape,
        containerColor = LocalGlassFinish.current.overlay,
    )
}

@Composable
private fun BlurBehindGlass() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window
    val root = view.rootView
    val manager = view.context.getSystemService(WindowManager::class.java)
    val radius = with(LocalDensity.current) { Dimens.backdropBlur.roundToPx() }
    DisposableEffect(window, root, radius) {
        // Older Material sheets attach a popup view directly to WindowManager.
        val attributes = window?.attributes ?: root.layoutParams as? WindowManager.LayoutParams
        val flag = WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        val previousRadius = attributes?.blurBehindRadius ?: 0
        val previousFlag = (attributes?.flags ?: 0) and flag
        if (attributes != null) {
            attributes.flags = attributes.flags or flag
            attributes.blurBehindRadius = radius
            if (window != null) {
                window.attributes = attributes
            } else if (root.isAttachedToWindow) {
                manager.updateViewLayout(root, attributes)
            }
        }
        onDispose {
            if (attributes != null) {
                attributes.flags = (attributes.flags and flag.inv()) or previousFlag
                attributes.blurBehindRadius = previousRadius
                if (window != null) {
                    window.attributes = attributes
                } else if (root.isAttachedToWindow) {
                    manager.updateViewLayout(root, attributes)
                }
            }
        }
    }
}
