package dev.sudopy.signalmap.check

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassBackToolbar
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassMenu
import dev.sudopy.signalmap.ui.GlassMenuItem
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassTextAction
import dev.sudopy.signalmap.ui.ResultBadge
import dev.sudopy.signalmap.ui.style
import dev.sudopy.signalmap.ui.topScrollFade

@Composable
internal fun SavedChecksScreen(survey: SurveyModel, onOpen: (Check) -> Unit, onBack: () -> Unit, notice: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    val rows = survey.history
    val list = rememberLazyListState()
    Scaffold(
        containerColor = Color.Transparent,
        topBar = { GlassBackToolbar(stringResource(R.string.saved_checks), onBack) },
        bottomBar = notice,
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = Dimens.contentMaxWidth).fillMaxSize().testTag("saved-checks")
                    .topScrollFade { if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset },
                state = list,
                contentPadding = PaddingValues(horizontal = Dimens.spaceL, vertical = Dimens.spaceS),
                verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            ) {
                val unpinned = survey.marks.unpinned
                if (unpinned > 0) {
                    item {
                        Text(
                            pluralStringResource(R.plurals.unpinned_checks, unpinned, unpinned),
                            Modifier.padding(horizontal = Dimens.spaceL),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (rows.isEmpty()) {
                    item {
                        GlassPanel(Modifier.fillMaxWidth()) {
                            Text(stringResource(if (survey.ready) R.string.no_checks else R.string.loading), Modifier.padding(Dimens.spaceL))
                        }
                    }
                }
                items(rows, key = { it.id }) { check -> CheckRow(check, survey.open, onOpen = { onOpen(check) }, onDelete = { survey.delete(check) }) }
                olderChecks(survey)
            }
        }
    }
}

private fun LazyListScope.olderChecks(survey: SurveyModel) {
    if (!survey.hasOlder) return
    item {
        if (survey.historyError) {
            GlassTextAction(onClick = survey::loadOlder) { Text(stringResource(R.string.retry_history)) }
        } else {
            LaunchedEffect(survey.history.lastOrNull()?.id, survey.open) { survey.loadOlder() }
            Text(stringResource(R.string.loading))
        }
    }
}

@Composable
private fun CheckRow(check: Check, canDelete: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    GlassPanel(Modifier.fillMaxWidth()) {
        Row(
            Modifier.clickable(role = Role.Button, onClick = onOpen).testTag("check-${check.id}")
                .padding(start = Dimens.spaceL, end = Dimens.spaceXs, top = Dimens.spaceM, bottom = Dimens.spaceM),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ResultBadge(check.result.style)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                Text(stringResource(check.result.label), style = MaterialTheme.typography.titleMedium)
                Text(
                    check.summary(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Box {
                GlassIconButton(onClick = { menu = true }, framed = false, modifier = Modifier.testTag("check-menu-${check.id}")) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.more))
                }
                GlassMenu(menu, onDismiss = { menu = false }) {
                    GlassMenuItem(stringResource(R.string.remove_check), Icons.Outlined.DeleteOutline, enabled = canDelete) {
                        menu = false
                        onDelete()
                    }
                }
            }
        }
    }
}
