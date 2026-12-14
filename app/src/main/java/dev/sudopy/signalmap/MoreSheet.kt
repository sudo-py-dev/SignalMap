package dev.sudopy.signalmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun MoreSheet(
    locationNeeded: Boolean,
    surveyCanEnd: Boolean,
    imageAvailable: Boolean,
    csvAvailable: Boolean,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onLocation: () -> Unit,
    onEndSurvey: () -> Unit,
    onImage: () -> Unit,
    onCsv: () -> Unit,
    onShare: (ShareFormat) -> Unit,
    sharing: Boolean = false,
) {
    GlassSheet(onDismiss = onDismiss, expandOnOpen = true, respectHorizontalInsets = true) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = Dimens.spaceL, end = Dimens.spaceL, bottom = Dimens.spaceXl),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.more), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                GlassIconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, stringResource(R.string.cancel)) }
            }
            GlassRowCard {
                Column {
                    MoreRow(Icons.Outlined.Settings, R.string.settings, onDismiss, onSettings)
                    if (locationNeeded) {
                        GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        MoreRow(Icons.Outlined.MyLocation, R.string.enable_location, onDismiss, onLocation)
                    }
                    if (surveyCanEnd) {
                        GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        MoreRow(Icons.Outlined.Flag, R.string.end_survey, onDismiss, onEndSurvey)
                    }
                }
            }
            if (imageAvailable || csvAvailable) {
                GlassRowCard {
                    Column {
                        if (imageAvailable) {
                            MoreRow(Icons.Outlined.Image, R.string.image_export, onDismiss, onImage)
                            GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                            MoreRow(Icons.Outlined.Share, R.string.share_png, onDismiss, { onShare(ShareFormat.PNG) }, !sharing)
                        }
                        if (imageAvailable && csvAvailable) GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        if (csvAvailable) {
                            MoreRow(Icons.Outlined.Download, R.string.export_csv, onDismiss, onCsv)
                            GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                            MoreRow(Icons.Outlined.Share, R.string.share_csv, onDismiss, { onShare(ShareFormat.CSV) }, !sharing)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreRow(icon: ImageVector, label: Int, onDismiss: () -> Unit, onClick: () -> Unit, enabled: Boolean = true) {
    val view = LocalView.current
    GlassSheetRow(
        icon,
        Modifier.clickable(enabled = enabled, role = Role.Button) {
            view.signalHaptic()
            onDismiss()
            onClick()
        },
    ) {
        val colors = MaterialTheme.colorScheme
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = if (enabled) colors.onSurface else colors.onSurfaceVariant)
    }
}
