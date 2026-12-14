package dev.sudopy.signalmap

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun MapSearchDialog(
    installed: List<MapRegion>,
    onDismiss: () -> Unit,
    onSelect: (MapSearchResult) -> Unit,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val term = query.trim()
    val names by produceState<List<MapName>?>(null, context) {
        value = MapNames.load(context)
    }
    val matches by produceState<Pair<String, List<MapSearchResult>>?>(null, names, installed, term) {
        val available = names ?: return@produceState
        if (term.length >= 2) {
            value = term to withContext(Dispatchers.Default) { searchMapNames(available, term, installed) }
        }
    }
    val results = matches?.takeIf { term.length >= 2 && it.first == term }?.second

    GlassSheet(onDismiss = onDismiss, expandOnOpen = true) {
        Column(
            Modifier.fillMaxWidth().padding(start = Dimens.spaceL, end = Dimens.spaceL, bottom = Dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
        ) {
            if (results?.isEmpty() == true) Text(stringResource(R.string.no_matching_places), Modifier.padding(Dimens.spaceS))
            if (!results.isNullOrEmpty()) {
                Column(Modifier.weight(1f, fill = false).heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                    results.forEach { result ->
                        DropdownMenuItem(
                            text = { Text(result.name.text) },
                            leadingIcon = { Icon(Icons.Outlined.PinDrop, contentDescription = null) },
                            modifier = Modifier.testTag("map-search-result"),
                            onClick = { onSelect(result) },
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassField(
                    query,
                    { query = it.take(120) },
                    { Text(stringResource(R.string.search_map)) },
                    Modifier.weight(1f).testTag("map-search-input"),
                )
                GlassIconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.cancel))
                }
            }
        }
    }
}
