package dev.sudopy.signalmap.export

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassLinkRow
import dev.sudopy.signalmap.ui.GlassSheet
import dev.sudopy.signalmap.ui.GlassSheetTitle

/** The one place to take checks out of the app. Pictures need at least one check with a place on the map. */
@Composable
internal fun ExportSheet(
    hasPins: Boolean,
    onImage: () -> Unit,
    onStreetPages: () -> Unit,
    onSaveCsv: () -> Unit,
    onShareCsv: () -> Unit,
    onDismiss: () -> Unit,
) {
    var spreadsheet by rememberSaveable { mutableStateOf(false) }
    GlassSheet(onDismiss = onDismiss, expandOnOpen = true, respectHorizontalInsets = true) {
        BackHandler(enabled = spreadsheet) { spreadsheet = false }
        GlassSheetTitle(
            stringResource(if (spreadsheet) R.string.export_spreadsheet else R.string.export),
            onClose = onDismiss,
            onBack = { spreadsheet = false }.takeIf { spreadsheet },
        )
        Column(Modifier.testTag("export-sheet").verticalScroll(rememberScrollState()).padding(bottom = Dimens.spaceL)) {
            if (spreadsheet) {
                GlassLinkRow(Icons.Outlined.SaveAlt, stringResource(R.string.export_csv), stringResource(R.string.export_csv_hint), trailingIcon = null, onClick = onSaveCsv)
                GlassLinkRow(Icons.Outlined.Share, stringResource(R.string.share_csv), stringResource(R.string.share_csv_hint), trailingIcon = null, onClick = onShareCsv)
            } else {
                val noPins = stringResource(R.string.street_pages_empty).takeUnless { hasPins }
                GlassLinkRow(Icons.Outlined.Image, stringResource(R.string.image_export), noPins ?: stringResource(R.string.image_export_hint), enabled = hasPins, onClick = onImage)
                GlassLinkRow(Icons.Outlined.Map, stringResource(R.string.street_pages_export), noPins ?: stringResource(R.string.street_pages_hint), enabled = hasPins, onClick = onStreetPages)
                GlassLinkRow(Icons.Outlined.TableChart, stringResource(R.string.export_spreadsheet), stringResource(R.string.export_spreadsheet_hint)) { spreadsheet = true }
            }
        }
    }
}
