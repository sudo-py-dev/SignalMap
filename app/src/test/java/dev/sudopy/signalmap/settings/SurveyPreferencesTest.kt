package dev.sudopy.signalmap.settings

import dev.sudopy.signalmap.data.SurveyPreferences
import dev.sudopy.signalmap.export.ImageLayers
import dev.sudopy.signalmap.export.imageLayers
import org.junit.Assert.assertEquals
import org.junit.Test

class SurveyPreferencesTest {
    @Test
    fun unsetGridKeepsExistingMapBasedDefault() {
        assertEquals(ImageLayers(grid = true), SurveyPreferences().imageLayers(hasMap = false))
        assertEquals(ImageLayers(grid = false), SurveyPreferences().imageLayers(hasMap = true))
    }

    @Test
    fun savedExportChoicesOverrideGridFallbackAndNeverEnableCoordinates() {
        val defaults = SurveyPreferences(exportGrid = true, exportRssi = true)
        assertEquals(ImageLayers(grid = true, rssi = true, coordinates = false), defaults.imageLayers(hasMap = true))
        assertEquals(ImageLayers(grid = false, rssi = true, coordinates = false), defaults.copy(exportGrid = false).imageLayers(hasMap = false))
    }
}
