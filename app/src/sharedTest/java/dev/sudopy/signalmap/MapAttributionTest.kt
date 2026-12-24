package dev.sudopy.signalmap

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.map.LiveMapAttribution
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapAttributionTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun compactCreditOpensTheOpenStreetMapCopyrightPage() {
        val opened = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                SignalMapTheme(dark = true) { LiveMapAttribution(MapLayer.DARK) }
            }
        }
        rule.onNodeWithText("© OpenStreetMap").performClick()
        rule.runOnIdle { assertEquals(listOf("https://www.openstreetmap.org/copyright"), opened) }
    }
}
