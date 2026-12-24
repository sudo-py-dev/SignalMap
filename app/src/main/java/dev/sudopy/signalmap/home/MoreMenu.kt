package dev.sudopy.signalmap.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.export.ShareFormat
import dev.sudopy.signalmap.ui.GlassDivider
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassMenu
import dev.sudopy.signalmap.ui.GlassMenuItem
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

@Composable
internal fun MoreMenu(
    enabled: Boolean,
    overContent: Boolean,
    locationNeeded: Boolean,
    surveyCanEnd: Boolean,
    imageAvailable: Boolean,
    csvAvailable: Boolean,
    onSettings: () -> Unit,
    onLocation: () -> Unit,
    onEndSurvey: () -> Unit,
    onImage: () -> Unit,
    onStreetPages: () -> Unit,
    onCsv: () -> Unit,
    onShare: (ShareFormat) -> Unit,
    sharing: Boolean = false,
    onImportCsv: (() -> Unit)? = null,
    framed: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val dismiss = { expanded = false }
    Box {
        GlassIconButton(onClick = { expanded = true }, enabled = enabled, overContent = overContent, framed = framed) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more))
        }
        GlassMenu(expanded = expanded, onDismiss = dismiss) {
            MoreMenuItem(Icons.Outlined.Settings, R.string.settings, dismiss, onSettings)
            if (locationNeeded) MoreMenuItem(Icons.Outlined.MyLocation, R.string.enable_location, dismiss, onLocation)
            if (surveyCanEnd) MoreMenuItem(Icons.Outlined.Flag, R.string.end_survey, dismiss, onEndSurvey)
            if (imageAvailable || csvAvailable || onImportCsv != null) GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
            if (imageAvailable) {
                MoreMenuItem(Icons.Outlined.Image, R.string.image_export, dismiss, onImage)
                MoreMenuItem(Icons.Outlined.Map, R.string.street_pages_export, dismiss, onStreetPages)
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
    GlassMenuItem(stringResource(label), icon, enabled) {
        onDismiss()
        onClick()
    }
}
