package dev.sudopy.signalmap.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.DialogWindowProvider
import dev.sudopy.signalmap.R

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
        containerColor = sheetColor(),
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
        containerColor = sheetColor(),
    )
}

/** Without blur behind it, a see-through sheet would mix its text with the screen below. */
@Composable
private fun sheetColor(): Color {
    val overlay = LocalGlassFinish.current.overlay
    val windows = LocalContext.current.getSystemService(WindowManager::class.java)
    val blurs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windows.isCrossWindowBlurEnabled
    return overlay.copy(alpha = if (blurs) SignalMapAlpha.sheetOverBlur else 1f)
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

/** The title line of a sheet, with a close button, and a back button on a second page. */
@Composable
internal fun GlassSheetTitle(title: String, onClose: () -> Unit, onBack: (() -> Unit)? = null, leading: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack == null) Dimens.spaceXl else Dimens.spaceM, end = Dimens.spaceM, top = Dimens.spaceL, bottom = Dimens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) GlassIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
        leading()
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        GlassIconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
    }
}
