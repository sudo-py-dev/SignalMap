package dev.sudopy.signalmap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun MoreMenu(
    enabled: Boolean,
    overContent: Boolean,
    locationNeeded: Boolean,
    surveyCanEnd: Boolean,
    imageAvailable: Boolean,
    csvAvailable: Boolean,
    onSavedChecks: () -> Unit,
    onSettings: () -> Unit,
    onLocation: () -> Unit,
    onEndSurvey: () -> Unit,
    onImage: () -> Unit,
    onCsv: () -> Unit,
    onShare: (ShareFormat) -> Unit,
    sharing: Boolean = false,
    onImportCsv: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val dismiss = { expanded = false }
    Box {
        GlassIconButton(onClick = { expanded = true }, enabled = enabled, overContent = overContent) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more))
        }
        GlassMenu(expanded = expanded, onDismiss = dismiss, clearGlass = true) {
            MoreMenuItem(Icons.AutoMirrored.Outlined.List, R.string.saved_checks, dismiss, onSavedChecks)
            MoreMenuItem(Icons.Outlined.Settings, R.string.settings, dismiss, onSettings)
            if (locationNeeded) MoreMenuItem(Icons.Outlined.MyLocation, R.string.enable_location, dismiss, onLocation)
            if (surveyCanEnd) MoreMenuItem(Icons.Outlined.Flag, R.string.end_survey, dismiss, onEndSurvey)
            if (imageAvailable || csvAvailable || onImportCsv != null) GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
            if (imageAvailable) {
                MoreMenuItem(Icons.Outlined.Image, R.string.image_export, dismiss, onImage)
                MoreMenuItem(Icons.Outlined.Share, R.string.share_png, dismiss, { onShare(ShareFormat.PNG) }, !sharing)
            }
            if (csvAvailable) {
                MoreMenuItem(Icons.Outlined.Download, R.string.export_csv, dismiss, onCsv)
                MoreMenuItem(Icons.Outlined.Share, R.string.share_csv, dismiss, { onShare(ShareFormat.CSV) }, !sharing)
            }
            onImportCsv?.let { MoreMenuItem(Icons.Outlined.FileOpen, R.string.import_csv, dismiss, it) }
        }
    }
}

@Composable
private fun MoreMenuItem(icon: ImageVector, label: Int, onDismiss: () -> Unit, onClick: () -> Unit, enabled: Boolean = true) {
    val view = LocalView.current
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
        onClick = {
            view.signalHaptic()
            onDismiss()
            onClick()
        },
    )
}
