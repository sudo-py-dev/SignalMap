package dev.sudopy.signalmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun LogCheckScreen(
    preciseLocation: Boolean,
    onBack: () -> Unit,
    onEnableLocation: () -> Unit,
    onLog: (Result, Int?, Boolean) -> Unit,
) {
    var longRange by rememberSaveable { mutableStateOf(false) }
    var rssi by rememberSaveable { mutableStateOf("") }
    val parsed = parseRssi(rssi)
    val invalid = longRange && rssi.isNotBlank() && parsed == null
    val colors = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = LocalView.current
        val light = colors.background.luminance() >= 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Column(Modifier.fillMaxSize().testTag("log-check-screen").safeDrawingPadding().imePadding()) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.toolbarHeight)
                        .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassIconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).testTag("log-check-back")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                    }
                    Text(
                        stringResource(R.string.log_check),
                        Modifier.padding(horizontal = Dimens.primaryControl),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                    val viewportHeight = maxHeight
                    Column(
                        Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                            .heightIn(min = viewportHeight)
                            .padding(start = 20.dp, top = Dimens.spaceL, end = 20.dp, bottom = Dimens.spaceXl),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spaceM, Alignment.Bottom),
                    ) {
                        Text(
                            stringResource(R.string.check_question),
                            Modifier.fillMaxWidth().padding(bottom = Dimens.spaceS).semantics { heading() },
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        if (!preciseLocation) {
                            GlassPanel(Modifier.fillMaxWidth(), GlassControlShape) {
                                Column(Modifier.padding(Dimens.spaceL), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                                    Text(stringResource(R.string.precise_note), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                    GlassTextAction(onClick = {
                                        view.signalHaptic()
                                        onEnableLocation()
                                    }) { Text(stringResource(R.string.enable_location)) }
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                            GlassPanel(Modifier.fillMaxWidth(), GlassPanelShape) {
                                LogCheckRow(
                                    modifier = Modifier.testTag("long-range").toggleable(
                                        value = longRange,
                                        role = Role.Switch,
                                        onValueChange = {
                                            view.signalToggle(it)
                                            longRange = it
                                        },
                                    ),
                                    icon = { LogCheckBadge(Icons.Outlined.SettingsInputAntenna) },
                                ) {
                                    Text(stringResource(R.string.long_range), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                    GlassSwitchMark(longRange)
                                }
                            }
                            if (longRange) {
                                GlassField(
                                    value = rssi,
                                    onValueChange = {
                                        // Bound saved state without turning oversized input into a valid reading.
                                        rssi = if (it.length <= 64) it else it.take(64) + "…"
                                    },
                                    label = { Text(stringResource(R.string.rssi_optional)) },
                                    supportingText = { Text(stringResource(if (invalid) R.string.rssi_error else R.string.rssi_help)) },
                                    isError = invalid,
                                    modifier = Modifier.fillMaxWidth().testTag("optional-rssi"),
                                )
                            }
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val menuWidth = (maxWidth * 0.75f).coerceIn(minOf(200.dp, maxWidth), maxWidth)
                            GlassPanel(Modifier.width(menuWidth).testTag("log-check-outcomes"), GlassPanelShape) {
                                Column(Modifier.padding(vertical = Dimens.spaceXs)) {
                                    Result.entries.forEach { result ->
                                        LogCheckRow(
                                            modifier = Modifier.testTag(result.name).clickable(enabled = !invalid, role = Role.Button) {
                                                view.signalHaptic()
                                                onLog(result, parsed.takeIf { longRange }, longRange)
                                            },
                                            icon = { LogCheckBadge(result.logIcon) },
                                        ) {
                                            Text(
                                                stringResource(result.label),
                                                Modifier.weight(1f),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = if (invalid) colors.onSurfaceVariant else colors.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogCheckRow(modifier: Modifier, icon: @Composable () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl).then(modifier)
            .padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceS),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        content()
    }
}

@Composable
private fun LogCheckBadge(icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = GlassActionShape,
        color = colors.onSurface.copy(alpha = 0.10f),
        contentColor = colors.onSurface,
    ) {
        Box(Modifier.size(Dimens.statusIcon), contentAlignment = Alignment.Center) { Icon(icon, null) }
    }
}

private val Result.logIcon: ImageVector
    get() = when (this) {
        Result.GOOD -> Icons.Rounded.Check
        Result.MEDIUM -> Icons.Rounded.Remove
        Result.WEAK -> Icons.Outlined.WarningAmber
        Result.NO_CONTACT -> Icons.Rounded.Close
    }
