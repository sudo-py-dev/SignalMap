package dev.sudopy.signalmap

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.usableFix
import dev.sudopy.signalmap.location.findUsableLocation
import dev.sudopy.signalmap.location.hasPreciseLocation
import dev.sudopy.signalmap.map.close
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhysicalSensorsTest {
    @Test
    fun liveGpsAndMotionSensors() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("physicalSensors") == "true")
        ActivityScenario.launch(MainActivity::class.java).use { runBlocking { sampleSensors() } }
    }

    private suspend fun sampleSensors() = kotlinx.coroutines.coroutineScope {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(hasPreciseLocation(context)) { "Grant precise location to the QA app first" }
        val sensors = context.getSystemService(SensorManager::class.java)
        val readings = Channel<Pair<Int, FloatArray>>(Channel.BUFFERED)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

            override fun onSensorChanged(event: SensorEvent) {
                readings.trySend(event.sensor.type to event.values.copyOf(3))
            }
        }
        try {
            instrumentation.runOnMainSync {
                for (type in listOf(Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GRAVITY)) {
                    check(sensors.registerListener(listener, checkNotNull(sensors.getDefaultSensor(type)), SensorManager.SENSOR_DELAY_UI))
                }
            }
            val gps = async {
                val tap = SystemClock.elapsedRealtime()
                findUsableLocation(context, tap)?.let { fix ->
                    assertTrue(usableFix(fix, tap, SystemClock.elapsedRealtime()))
                    println("Survey GPS reported horizontal accuracy: ${fix.accuracyM} m")
                    true
                } ?: false
            }
            withTimeout(5_000L) {
                val counts = mutableMapOf<Int, Int>()
                while (counts.values.sum() < 20 || counts.size < 2) {
                    val (type, vector) = readings.receive()
                    assertTrue(vector.all(Float::isFinite))
                    counts[type] = counts.getOrDefault(type, 0) + 1
                }
                println("Hardware samples: ${counts[Sensor.TYPE_GYROSCOPE]} gyro, ${counts[Sensor.TYPE_GRAVITY]} gravity")
            }
            assertTrue("No usable survey GPS fix within the app's 10-second timeout", gps.await())
        } finally {
            instrumentation.runOnMainSync { sensors.unregisterListener(listener) }
            readings.close()
        }
    }
}
