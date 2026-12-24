package dev.sudopy.signalmap

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.ui.GlassChoiceItem
import dev.sudopy.signalmap.ui.GlassMenu
import dev.sudopy.signalmap.ui.GlassToggleItem
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassMenuTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun selectsItemsInARightToLeftPopup() {
        val street = "רחובות"
        val survey = "סקר"
        val layers = "שכבות מפה"
        rule.setContent {
            SignalMapTheme(dark = false) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    var opened by remember { mutableStateOf(false) }
                    var selected by remember { mutableStateOf(street) }
                    Box {
                        TextButton(onClick = { opened = true }) { Text(layers) }
                        GlassMenu(expanded = opened, onDismiss = { opened = false }) {
                            listOf(street, survey).forEach { label ->
                                GlassChoiceItem(label, selected == label) {
                                    selected = label
                                    opened = false
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.onNodeWithText(layers).performClick()
        rule.onNodeWithText(street).assert(isSelected())
        rule.onNodeWithText(survey).performClick()
        rule.onNodeWithText(survey).assertDoesNotExist()
        rule.onNodeWithText(layers).performClick()
        rule.onNodeWithText(survey).assert(isSelected())
    }

    @Test
    fun toggleItemReportsItsSwitchState() {
        val label = "Driving view"
        rule.setContent {
            SignalMapTheme(dark = true) {
                var on by remember { mutableStateOf(false) }
                GlassMenu(expanded = true, onDismiss = {}) {
                    GlassToggleItem(label, Icons.Outlined.DirectionsCar, on) { on = it }
                }
            }
        }
        rule.onNodeWithText(label).assertIsOff().performClick()
        rule.onNodeWithText(label).assertIsOn()
    }
}
