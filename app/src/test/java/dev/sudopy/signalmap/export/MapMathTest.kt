package dev.sudopy.signalmap.export

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.map.mercatorDegrees
import dev.sudopy.signalmap.map.uniqueRoadProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.geojson.Point
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MapMathTest {
    @Test fun mercatorDegreesStretchAwayFromTheEquator() {
        assertEquals(0.0, mercatorDegrees(0.0), 1e-9)
        assertEquals(33.92437680036929, mercatorDegrees(32.1), 1e-9)
        assertEquals(-50.49898671052622, mercatorDegrees(-45.0), 1e-9)
        assertEquals(75.45612929021685, mercatorDegrees(60.0), 1e-9)
    }

    @Test fun aSpotOnTheMapPictureGivesItsPlaceOnTheGround() {
        val bounds = LatLngBounds.from(33.0, 35.0, 32.0, 34.0)
        val basemap = SurveyBasemap(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), emptyMap(), bounds, bounds)
        val middle = requireNotNull(basemap.streetPointAt(500f, 500f, 1000f, 1000f))
        assertEquals(32.50138992654605, middle.latitude, 1e-9)
        assertEquals(34.5, middle.longitude, 1e-9)
        assertEquals(32.75104385121601, requireNotNull(basemap.streetPointAt(250f, 250f, 1000f, 1000f)).latitude, 1e-9)
        assertNull(basemap.streetPointAt(500f, 1100f, 1000f, 1000f))
    }

    @Test fun streetsAndRoadSnappingMeasureTheSameMeters() {
        assertEquals(145.79601292834158, StreetPoint(32.0, 34.0).distanceTo(StreetPoint(32.001, 34.001)), 1e-6)
        val street = StreetSegment(1, StreetPoint(31.999, 34.00005), StreetPoint(32.001, 34.00005))
        assertEquals(4.71493540260569, street.distanceTo(StreetPoint(32.0, 34.0)), 1e-6)
        val road = listOf(Point.fromLngLat(34.00005, 31.999), Point.fromLngLat(34.00005, 32.001))
        val snapped = requireNotNull(uniqueRoadProjection(GpsFix(32.0, 34.0, 6f, 10_000L), 0.0, sequenceOf(road)))
        assertEquals(4.71493540260569, snapped.distance, 1e-6)
    }
}
