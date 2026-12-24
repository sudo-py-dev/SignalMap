package dev.sudopy.signalmap.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.map.MapNames
import dev.sudopy.signalmap.map.MapSearchResult
import dev.sudopy.signalmap.map.searchMapNames
import dev.sudopy.signalmap.offline.MapRegion
import dev.sudopy.signalmap.ui.GlassActionShape
import dev.sudopy.signalmap.ui.GlassControlShape
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

@Composable
internal fun MapSearchBar(
    installed: List<MapRegion>,
    onClose: () -> Unit,
    onSelect: (MapSearchResult) -> Unit,
) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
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

    LaunchedEffect(focus) {
        focus.requestFocus()
        keyboard?.show()
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
        if (results != null) {
            GlassPanel(
                Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = Dimens.suggestionsMaxHeight).testTag("map-search-suggestions"),
                shape = GlassControlShape,
                overContent = true,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (results.isEmpty()) {
                        Text(stringResource(R.string.no_matching_places), Modifier.padding(Dimens.spaceM))
                    } else {
                        results.forEach { result ->
                            DropdownMenuItem(
                                text = { Text(result.name.text) },
                                leadingIcon = { Icon(Icons.Outlined.PinDrop, contentDescription = null) },
                                modifier = Modifier.testTag("map-search-result"),
                                onClick = {
                                    keyboard?.hide()
                                    onSelect(result)
                                },
                            )
                        }
                    }
                }
            }
        }
        GlassMapSearchInput(
            value = query,
            onValueChange = { query = it.take(120).replace('\n', ' ').replace('\r', ' ') },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("map-search-input"),
            onClose = {
                keyboard?.hide()
                onClose()
            },
        )
    }
}

@Composable
private fun GlassMapSearchInput(value: String, onValueChange: (String) -> Unit, modifier: Modifier, onClose: () -> Unit) {
    val label = stringResource(R.string.search_map)
    val colors = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.semantics { contentDescription = label },
        singleLine = true,
        textStyle = textStyle.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { input ->
            GlassPanel(Modifier.fillMaxWidth(), shape = GlassActionShape, overContent = true) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget)
                        .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceS),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.selectionIcon),
                        tint = colors.onSurfaceVariant,
                    )
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(
                                label,
                                Modifier.clearAndSetSemantics {},
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = textStyle,
                            )
                        }
                        input()
                    }
                    // A visible close, since Back was the only way out of search.
                    GlassIconButton(onClick = onClose, framed = false) {
                        Icon(Icons.Outlined.Close, stringResource(R.string.close_search))
                    }
                }
            }
        },
    )
}
