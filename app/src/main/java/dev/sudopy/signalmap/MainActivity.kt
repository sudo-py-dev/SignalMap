package dev.sudopy.signalmap

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.DateFormat
import java.util.Date
import kotlin.coroutines.resume

class MainActivity : ComponentActivity() {
    private val store by lazy { CheckStore(applicationContext) }
    private var checks by mutableStateOf(emptyList<Check>())
    private var session by mutableStateOf<Long?>(null)
    private var options by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var ready by mutableStateOf(false)
    private var demo by mutableStateOf(false)
    private var status by mutableStateOf("")

    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        status = if (hasPrecise()) "GPS is ready to use." else "Precise location is off. Checks can still be saved without pins."
    }
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val exported = withContext(Dispatchers.IO) {
                runCatching {
                    val rows = store.load()
                    requireNotNull(contentResolver.openOutputStream(uri)).bufferedWriter().use { writeCsv(rows, it) }
                }.isSuccess
            }
            status = if (exported) "CSV saved." else "Couldn't save the CSV."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = savedInstanceState?.getLong("session", 0L)?.takeUnless { it == 0L }
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { store.load() } }
            loaded.onSuccess { checks = it; ready = true }.onFailure { status = "Couldn't open saved checks. Reopen the app to try again." }
        }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1559B7), surface = Color(0xFFFAFCFF))) {
                SurveyScreen()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        session?.let { outState.putLong("session", it) }
    }

    private fun hasPrecise() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    private fun askForLocation() = permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))

    private fun log(result: Result) {
        if (busy || !ready || demo) return
        options = false
        busy = true
        val at = System.currentTimeMillis()
        val current = session ?: at.also { session = it }
        val tap = SystemClock.elapsedRealtime()
        status = if (hasPrecise()) "Getting your GPS location…" else "Saving check without a GPS pin…"
        lifecycleScope.launch {
            try {
                val captured = try {
                    if (hasPrecise()) findFix(tap) else null
                } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        store.save(Check(0, current, result, at, captured))
                        store.load()
                    }
                }
                saved.onSuccess {
                    checks = it
                    status = if (captured != null) "${result.label} check pinned." else "${result.label} saved without a pin. No accurate GPS fix."
                }.onFailure { status = "Couldn't save the check. Try again." }
            } finally { busy = false }
        }
    }

    private suspend fun findFix(tap: Long): GpsFix? = withTimeoutOrNull(10_000L) {
        val manager = getSystemService(LocationManager::class.java)
        if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return@withTimeoutOrNull null
        suspendCancellableCoroutine { c ->
            val cancel = CancellationSignal()
            c.invokeOnCancellation { cancel.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(manager, LocationManager.GPS_PROVIDER, cancel, mainExecutorCompat) { location ->
                    if (c.isActive) c.resume(location?.toFix()?.takeIf { usableFix(it, tap, SystemClock.elapsedRealtime()) })
                }
            } catch (_: SecurityException) {
                if (c.isActive) c.resume(null)
            }
        }
    }

    private val mainExecutorCompat get() = ContextCompat.getMainExecutor(this)
    private fun Location.toFix() = GpsFix(latitude, longitude, if (hasAccuracy()) accuracy else -1f, elapsedRealtimeNanos / 1_000_000)

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun SurveyScreen() {
        var menu by remember { mutableStateOf(false) }
        val rows = if (demo) sampleChecks else checks
        val liveRows = session?.let { id -> checks.count { it.surveyId == id } }
        Scaffold(
            topBar = { TopAppBar(title = { Text("SignalMap") }, actions = {
                TextButton(onClick = { menu = true }, enabled = !busy) { Text("More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(if (demo) "Exit demo" else "View demo") }, onClick = { menu = false; demo = !demo })
                    DropdownMenuItem(text = { Text("Enable precise location") }, onClick = { menu = false; askForLocation() })
                    DropdownMenuItem(text = { Text("End survey") }, enabled = session != null && !demo, onClick = {
                        menu = false; session = null; status = "Survey ended. Your checks are saved."
                    })
                    DropdownMenuItem(text = { Text("Export CSV") }, enabled = checks.isNotEmpty() && !demo, onClick = {
                        menu = false; export.launch("SignalMap-checks.csv")
                    })
                }
            }) },
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                if (demo) Text("Demo • Sample data only", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.primary)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (BuildConfig.HAS_MAPS_KEY && !demo) PinsMap(rows)
                    else PointList(rows, demo)
                }
                Surface(tonalElevation = 4.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (demo) Text("See how saved radio checks look. Demo points are never saved or exported.")
                        else {
                            val line = status.ifEmpty {
                                when { !ready -> "Loading saved checks…"; liveRows != null -> "$liveRows checks this survey"; else -> "Do a radio check, then log how it went." }
                            }
                            Text(line, style = MaterialTheme.typography.bodyMedium)
                        }
                        Button(onClick = {
                            if (demo) demo = false else options = true
                        }, enabled = demo || (ready && !busy), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                            Text(if (demo) "Back to survey" else if (busy) "Saving…" else "Log check")
                        }
                    }
                }
            }
        }
        if (options) ModalBottomSheet(onDismissRequest = { options = false }) {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("How was the radio check?", style = MaterialTheme.typography.titleLarge)
                if (!hasPrecise()) {
                    Text("Enable precise location to drop a pin. Otherwise, this check is saved without one.")
                    TextButton(onClick = { options = false; askForLocation() }) { Text("Enable precise location") }
                }
                Result.entries.forEach { result ->
                    FilledTonalButton(
                        onClick = { log(result) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = result.fill(), contentColor = result.tint(),
                        ),
                    ) { Text(result.label, Modifier.fillMaxWidth()) }
                }
            }
        }
    }

    @Composable private fun PointList(rows: List<Check>, demo: Boolean) {
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(if (demo) "Sample checks" else "Saved checks", style = MaterialTheme.typography.headlineSmall)
                if (!demo) Text("Map-free mode. GPS checks still work.", style = MaterialTheme.typography.bodyMedium)
                if (rows.isEmpty()) Text("No checks yet.", Modifier.padding(top = 12.dp))
            }
            items(rows.asReversed(), key = { it.id }) { check ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(check.result.label, color = check.result.tint(), style = MaterialTheme.typography.titleMedium)
                        Text(DateFormat.getDateTimeInstance().format(Date(check.checkedAtMs)), style = MaterialTheme.typography.bodySmall)
                        Text(check.fix?.let { "%.5f, %.5f (±%.0f m)".format(it.latitude, it.longitude, it.accuracyM) } ?: "No GPS pin",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    @Composable private fun PinsMap(rows: List<Check>) {
        val pinned = rows.filter { it.fix != null }
        val lastPin = pinned.lastOrNull()
        val camera = rememberCameraPositionState {
            position = lastPin?.fix?.let { CameraPosition.fromLatLngZoom(LatLng(it.latitude, it.longitude), 15f) }
                ?: CameraPosition.fromLatLngZoom(LatLng(0.0, 0.0), 1f)
        }
        LaunchedEffect(lastPin?.id) {
            lastPin?.fix?.let { camera.position = CameraPosition.fromLatLngZoom(LatLng(it.latitude, it.longitude), 15f) }
        }
        GoogleMap(modifier = Modifier.fillMaxSize(), cameraPositionState = camera) {
            pinned.forEach { check -> key(check.id) {
                val fix = requireNotNull(check.fix)
                val hue = when (check.result) {
                    Result.GOOD -> BitmapDescriptorFactory.HUE_GREEN
                    Result.WEAK -> BitmapDescriptorFactory.HUE_ORANGE
                    Result.NO_CONTACT -> BitmapDescriptorFactory.HUE_RED
                }
                Marker(state = remember { MarkerState(position = LatLng(fix.latitude, fix.longitude)) }, title = check.result.label,
                    snippet = "GPS accuracy ±${fix.accuracyM.toInt()} m", icon = BitmapDescriptorFactory.defaultMarker(hue))
            } }
        }
        if (rows.any { it.fix == null }) {
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopStart) {
                Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 2.dp) {
                    Text("${rows.count { it.fix == null }} checks without GPS pins", Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    private fun Result.fill() = when (this) {
        Result.GOOD -> Color(0xFFE0F3E8)
        Result.WEAK -> Color(0xFFFFF0D6)
        Result.NO_CONTACT -> Color(0xFFFFE8EA)
    }

    private fun Result.tint() = when (this) {
        Result.GOOD -> Color(0xFF087853)
        Result.WEAK -> Color(0xFF945700)
        Result.NO_CONTACT -> Color(0xFFB52F38)
    }
}

private val sampleChecks = listOf(
    Check(1, 1, Result.GOOD, 1_700_000_000_000, GpsFix(31.7512, 35.1918, 8f, 0)),
    Check(2, 1, Result.WEAK, 1_700_000_060_000, GpsFix(31.7491, 35.1858, 15f, 0)),
    Check(3, 1, Result.NO_CONTACT, 1_700_000_120_000, null),
)
