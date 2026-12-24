package dev.sudopy.signalmap.export

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassOutlinedAction

/** Previous and Next. [page] starts at 0; one page alone needs no buttons. */
@Composable
internal fun PageButtons(page: Int, pageCount: Int, enabled: Boolean = true, onPage: (Int) -> Unit) {
    if (pageCount <= 1) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
        GlassOutlinedAction(onClick = { onPage(page - 1) }, modifier = Modifier.weight(1f), enabled = enabled && page > 0) {
            Text(stringResource(R.string.image_street_previous))
        }
        GlassOutlinedAction(onClick = { onPage(page + 1) }, modifier = Modifier.weight(1f), enabled = enabled && page < pageCount - 1) {
            Text(stringResource(R.string.image_street_next))
        }
    }
}
