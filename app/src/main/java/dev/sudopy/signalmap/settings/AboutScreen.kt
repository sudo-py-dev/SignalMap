package dev.sudopy.signalmap.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import dev.sudopy.signalmap.BuildConfig
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassGroup
import dev.sudopy.signalmap.ui.GlassLinkRow

private const val SOURCE_URL = "https://github.com/sudo-py-dev/SignalMap"
private const val PRIVACY_POLICY_URL = "https://sudo-py-dev.github.io/SignalMap/privacy.html"

@Composable
internal fun AboutScreen(onLicense: () -> Unit, onBack: () -> Unit) = SettingsPage(R.string.settings_about, onBack) {
    val open = rememberLinkOpener()
    Column(
        Modifier.fillMaxWidth().padding(vertical = Dimens.spaceL),
        verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon()
        Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(BuildConfig.VERSION_NAME, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.about_app), textAlign = TextAlign.Center)
    }
    GlassGroup(null) {
        GlassLinkRow(Icons.Outlined.Code, stringResource(R.string.about_source), trailingIcon = Icons.AutoMirrored.Outlined.OpenInNew) { open(SOURCE_URL) }
        SettingsLine()
        GlassLinkRow(Icons.Outlined.PrivacyTip, stringResource(R.string.settings_privacy_policy), trailingIcon = Icons.AutoMirrored.Outlined.OpenInNew) { open(PRIVACY_POLICY_URL) }
        SettingsLine()
        GlassLinkRow(Icons.Outlined.Balance, stringResource(R.string.about_license), stringResource(R.string.license_name), onClick = onLicense)
    }
}

/** The launcher icon is adaptive, so it has to be drawn once before it can be shown. */
@Composable
private fun AppIcon() {
    val context = LocalContext.current
    val size = with(LocalDensity.current) { Dimens.appIcon.roundToPx() }
    val icon = remember(context, size) { ContextCompat.getDrawable(context, R.mipmap.ic_launcher)?.toBitmap(size, size)?.asImageBitmap() } ?: return
    Image(icon, contentDescription = null, Modifier.size(Dimens.appIcon))
}

@Composable
internal fun LicenseScreen(onBack: () -> Unit) = SettingsPage(R.string.about_license, onBack) {
    val resources = LocalResources.current
    val text = remember(resources) { resources.openRawResource(R.raw.license).bufferedReader().use { it.readText() }.unwrapped() }
    Text(text, Modifier.padding(bottom = Dimens.spaceXl), style = MaterialTheme.typography.bodyMedium)
}

/** The file has short lines. On a phone each paragraph fills the width instead. */
private fun String.unwrapped() = trim().split("\n\n").joinToString("\n\n") { it.replace('\n', ' ') }
