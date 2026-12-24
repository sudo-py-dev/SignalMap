package dev.sudopy.signalmap

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.export.ImageLayerOptions
import dev.sudopy.signalmap.export.ImageLayers
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageLayerOptionsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun talkBackCanJumpBetweenTheLayerGroups() {
        rule.setContent {
            SignalMapTheme(dark = false) { ImageLayerOptions(ImageLayers(), {}, streetMap = null, onStreetMap = {}, onDone = {}) }
        }
        listOf(R.string.image_section_signal, R.string.image_section_checks, R.string.image_section_details).forEach {
            rule.onNodeWithText(rule.activity.getString(it)).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }
    }
}
