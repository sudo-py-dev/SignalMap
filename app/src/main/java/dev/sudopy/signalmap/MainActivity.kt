package dev.sudopy.signalmap

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.os.Build
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import android.os.CancellationSignal
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.DateFormat
import java.util.Date
import kotlin.coroutines.resume

class MainActivity : AppCompatActivity() {
    private val store by lazy { CheckStore(applicationContext) }
    private var checks by mutableStateOf(emptyList<Check>())
    private var session by mutableStateOf<Long?>(null)
    private var options by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var ready by mutableStateOf(false)
    private var showSavedChecks by mutableStateOf(false)
    private var status by mutableIntStateOf(0)
    private var statusResult by mutableStateOf<Result?>(null)
    private var settings by mutableStateOf(false)
    private var mapForeground by mutableStateOf(false)
    private var mapPermission by mutableStateOf(false)
    private var systemLocation by mutableStateOf(false)
    private var showLocationIntro by mutableStateOf(false)
    private val locationPrefs by lazy { getSharedPreferences("location_prompt", MODE_PRIVATE) }
    private var locating by mutableStateOf(false)
    private var recenterJob: Job? = null
    private var mapCenter by mutableStateOf<GpsFix?>(null)
    private var imageSheet by mutableStateOf(false)
    private var pendingLayers = ImageLayers()
    private var imageRows: List<Check>? = null
    private val preferences by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private var theme by mutableStateOf(ThemeChoice.SYSTEM)

    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mapPermission = hasPrecise()
        status = if (mapPermission) R.string.gps_ready else R.string.precise_off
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
            status = if (exported) R.string.csv_saved else R.string.csv_error
        }
    }

    private val exportImage = registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val snapshot = imageRows
        imageRows = null
        if (uri == null) return@registerForActivityResult
        val layers = pendingLayers
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = renderSurveyImage(this@MainActivity, snapshot ?: store.load(), layers)
                    try {
                        requireNotNull(contentResolver.openOutputStream(uri)).use {
                            check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                        }
                    } finally { bitmap.recycle() }
                }.isSuccess
            }
            status = if (saved) R.string.image_saved else R.string.image_error
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        theme = ThemeChoice.entries.firstOrNull { it.name == preferences.getString("theme", null) } ?: ThemeChoice.SYSTEM
        settings = savedInstanceState?.getBoolean("settings") ?: false
        showSavedChecks = savedInstanceState?.getBoolean("saved_checks_open") ?: false
        pendingLayers = ImageLayers(
            grid = savedInstanceState?.getBoolean("image_grid", true) ?: true,
            rssi = savedInstanceState?.getBoolean("image_rssi") ?: false,
            coordinates = savedInstanceState?.getBoolean("image_coords") ?: false,
            statuses = savedInstanceState?.getStringArrayList("image_statuses")?.map { Result.valueOf(it) }?.toSet()
                ?: Result.entries.toSet(),
        )
        session = savedInstanceState?.getLong("session", 0L)?.takeUnless { it == 0L }
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { store.load() } }
            loaded.onSuccess { checks = it; ready = true }.onFailure { status = R.string.open_error }
        }
        setContent {
            val dark = when (theme) {
                ThemeChoice.SYSTEM -> isSystemInDarkTheme()
                ThemeChoice.LIGHT -> false
                ThemeChoice.DARK -> true
            }
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            val colors = if (dark) darkColorScheme(primary = Color(0xFFADC6FF), surface = Color(0xFF141A23))
                else lightColorScheme(primary = Color(0xFF1559B7), surface = Color(0xFFFAFCFF))
            MaterialTheme(colorScheme = colors) {
                if (settings) SettingsScreen(
                    theme = theme,
                    language = LanguageChoice.current(),
                    onBack = { settings = false },
                    onTheme = { theme = it; preferences.edit().putString("theme", it.name).apply() },
                    onLanguage = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.tag)) },
                ) else SurveyScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        mapPermission = hasPrecise()
        systemLocation = locationIsOn()
        mapForeground = true
        if ((!mapPermission || !systemLocation) && !locationPrefs.getBoolean("seen", false)) {
            locationPrefs.edit().putBoolean("seen", true).apply()
            showLocationIntro = true
        }
    }

    override fun onPause() {
        mapForeground = false
        recenterJob?.cancel()
        super.onPause()
    }

    private fun locationIsOn(): Boolean = LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))

    private fun enableLocation() {
        if (!locationIsOn()) {
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } else if (!hasPrecise()) {
            if (locationPrefs.getBoolean("requested", false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } else askForLocation()
        }
    }

    private fun recenterMap() {
        if (locating || busy) return
        if (!locationIsOn() || !hasPrecise()) {
            showLocationIntro = true
            return
        }
        locating = true
        status = R.string.gps_wait
        recenterJob = lifecycleScope.launch {
            try {
                val fix = try { findFix(SystemClock.elapsedRealtime()) } catch (_: IllegalArgumentException) { null }
                if (fix != null) {
                    mapCenter = fix
                    status = R.string.map_centered
                } else status = R.string.map_fix_unavailable
            } finally { locating = false }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("settings", settings)
        outState.putBoolean("saved_checks_open", showSavedChecks)
        outState.putBoolean("image_grid", pendingLayers.grid)
        outState.putBoolean("image_rssi", pendingLayers.rssi)
        outState.putBoolean("image_coords", pendingLayers.coordinates)
        outState.putStringArrayList("image_statuses", ArrayList(pendingLayers.statuses.map { it.name }))
        session?.let { outState.putLong("session", it) }
    }

    private fun hasPrecise() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    private fun askForLocation() {
        locationPrefs.edit().putBoolean("requested", true).apply()
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun log(result: Result, rssiDbm: Int?, longRange: Boolean) {
        if (busy || !ready) return
        options = false
        busy = true
        val at = System.currentTimeMillis()
        val current = session ?: at.also { session = it }
        val tap = SystemClock.elapsedRealtime()
        status = if (hasPrecise()) R.string.gps_wait else R.string.saving_without_pin
        lifecycleScope.launch {
            try {
                val captured = try {
                    if (hasPrecise()) findFix(tap) else null
                } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        store.save(Check(0, current, result, at, captured, rssiDbm, longRange))
                        store.load()
                    }
                }
                saved.onSuccess {
                    checks = it
                    acknowledgeSavedCheck()
                    statusResult = result
                    status = if (captured != null) R.string.pinned else R.string.no_fix_saved
                }.onFailure { status = R.string.save_error }
            } finally { busy = false }
        }
    }

    private fun acknowledgeSavedCheck() {
        if (!mapForeground) return
        val feedback = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.VIRTUAL_KEY
        window.decorView.performHapticFeedback(feedback)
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
        val rows = checks
        BackHandler(enabled = BuildConfig.HAS_MAPS_KEY && showSavedChecks) { showSavedChecks = false }
        val liveRows = session?.let { id -> checks.count { it.surveyId == id } }
        Scaffold(
            topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }, actions = {
                if (BuildConfig.HAS_MAPS_KEY) {
                    IconButton(onClick = { showSavedChecks = !showSavedChecks }, enabled = !busy) {
                        Icon(
                            if (showSavedChecks) Icons.Default.MyLocation else Icons.Default.List,
                            stringResource(if (showSavedChecks) R.string.return_to_map else R.string.saved_checks),
                        )
                    }
                }
                IconButton(onClick = { menu = true }, enabled = !busy) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.enable_location)) }, enabled = !mapPermission || !systemLocation, onClick = { menu = false; showLocationIntro = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { menu = false; settings = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.end_survey)) }, enabled = session != null, onClick = {
                        menu = false; session = null; status = R.string.survey_ended
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.image_export)) }, enabled = checks.any { it.fix != null },
                        onClick = { menu = false; imageSheet = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.export_csv)) }, enabled = checks.isNotEmpty(), onClick = {
                        menu = false; export.launch("SignalMap-checks.csv")
                    })
                }
            }) },
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (BuildConfig.HAS_MAPS_KEY && !showSavedChecks) PinsMap(rows)
                    else PointList(rows, missingMap = !BuildConfig.HAS_MAPS_KEY)
                }
                Surface(tonalElevation = 4.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        run {
                            val line = when {
                                status == R.string.pinned || status == R.string.no_fix_saved ->
                                    stringResource(status, stringResource(requireNotNull(statusResult).label))
                                status != 0 -> stringResource(status)
                                !ready -> stringResource(R.string.loading)
                                liveRows != null -> pluralStringResource(R.plurals.survey_checks, liveRows, liveRows)
                                else -> stringResource(R.string.instruction)
                            }
                            Text(line, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
                        }
                        Button(onClick = {
                            options = true
                        }, enabled = ready && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("log-check")) {
                            Icon(Icons.Default.AddLocationAlt, null); Spacer(Modifier.width(8.dp))
                            Text(if (busy) stringResource(R.string.saving) else stringResource(R.string.log_check))
                        }
                    }
                }
            }
        }
        if (showLocationIntro) LocationIntro()
        if (options) CheckSheet()
        if (imageSheet) ImageExportSheet(checks, { imageSheet = false }) { layers ->
            pendingLayers = layers
            imageRows = checks.toList()
            imageSheet = false
            exportImage.launch("SignalMap-survey.png")
        }
    }

    @Composable private fun LocationIntro() {
        AlertDialog(
            onDismissRequest = { showLocationIntro = false },
            title = { Text(stringResource(if (systemLocation) R.string.enable_location else R.string.turn_on_location)) },
            text = {
                Text(
                    stringResource(if (systemLocation) R.string.location_intro else R.string.location_system_off),
                    Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        onClick = { showLocationIntro = false; enableLocation() },
                    ) {
                        Text(
                            stringResource(if (systemLocation) R.string.enable_location else R.string.open_location_settings),
                            textAlign = TextAlign.Center,
                        )
                    }
                    TextButton(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        onClick = { showLocationIntro = false },
                    ) { Text(stringResource(R.string.location_later), textAlign = TextAlign.Center) }
                }
            },
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun CheckSheet() {
        var longRange by remember { mutableStateOf(false) }
        var rssi by remember { mutableStateOf("") }
        val parsed = parseRssi(rssi)
        val invalid = longRange && rssi.isNotBlank() && parsed == null
        ModalBottomSheet(onDismissRequest = { options = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.check_question), style = MaterialTheme.typography.titleLarge)
                if (!hasPrecise()) {
                    Text(stringResource(R.string.precise_note))
                    TextButton(onClick = { options = false; showLocationIntro = true }) { Text(stringResource(R.string.enable_location)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp).testTag("long-range").toggleable(value = longRange, role = Role.Switch,
                        onValueChange = { longRange = it })) {
                    Text(stringResource(R.string.long_range), Modifier.weight(1f))
                    Switch(checked = longRange, onCheckedChange = null)
                }
                if (longRange) {
                    OutlinedTextField(
                        value = rssi,
                        onValueChange = { rssi = it.take(8) },
                        label = { Text(stringResource(R.string.rssi_optional)) },
                        supportingText = { Text(stringResource(if (invalid) R.string.rssi_error else R.string.rssi_help)) },
                        isError = invalid,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("optional-rssi"),
                    )
                }
                Result.entries.forEach { result ->
                    FilledTonalButton(
                        onClick = { log(result, parsed.takeIf { longRange }, longRange) },
                        enabled = !invalid,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag(result.name),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = result.fill(), contentColor = result.tint(),
                        ),
                    ) {
                        Icon(result.icon(), null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(result.label), Modifier.weight(1f))
                    }
                }
            }
        }
    }

    @Composable private fun PointList(rows: List<Check>, missingMap: Boolean) {
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(stringResource(R.string.saved_checks), style = MaterialTheme.typography.headlineSmall)
                if (missingMap) Text(stringResource(R.string.map_free), style = MaterialTheme.typography.bodyMedium)
                if (rows.isEmpty()) Text(stringResource(R.string.no_checks), Modifier.padding(top = 12.dp))
            }
            items(rows.asReversed(), key = { it.id }) { check ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val color = if (isSystemOrSelectedDark()) check.result.fill() else check.result.tint()
                            Icon(check.result.icon(), null, tint = color)
                            Text(stringResource(check.result.label), color = color, style = MaterialTheme.typography.titleMedium)
                        }
                        check.rssiDbm?.let { Text(stringResource(R.string.rssi_value, it)) }
                        Text(DateFormat.getDateTimeInstance().format(Date(check.checkedAtMs)), style = MaterialTheme.typography.bodySmall)
                        Text(check.fix?.let { stringResource(R.string.point_location, it.latitude, it.longitude, it.accuracyM) } ?: stringResource(R.string.no_gps_pin),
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
        LaunchedEffect(mapCenter) {
            mapCenter?.let { fix ->
                camera.position = CameraPosition.fromLatLngZoom(LatLng(fix.latitude, fix.longitude), 16f)
                mapCenter = null
            }
        }
        val context = LocalContext.current
        val dark = isSystemOrSelectedDark()
        val properties = remember(context, dark, mapPermission, mapForeground, systemLocation) {
            MapProperties(
                isMyLocationEnabled = mapPermission && mapForeground && systemLocation,
                mapStyleOptions = MapStyleOptions.loadRawResourceStyle(context, if (dark) R.raw.map_dark else R.raw.map_field),
            )
        }
        var mapLoaded by remember { mutableStateOf(false) }
        var loadingTimedOut by remember { mutableStateOf(false) }
        LaunchedEffect(mapLoaded) {
            if (!mapLoaded) { delay(8_000); loadingTimedOut = true }
        }
        GoogleMap(
            modifier = Modifier.fillMaxSize(), cameraPositionState = camera, properties = properties,
            uiSettings = MapUiSettings(myLocationButtonEnabled = false, zoomControlsEnabled = false),
            onMapLoaded = { mapLoaded = true },
        ) {
            pinned.forEach { check -> key(check.id) {
                val fix = requireNotNull(check.fix)
                val hue = when (check.result) {
                    Result.GOOD -> BitmapDescriptorFactory.HUE_GREEN
                    Result.WEAK -> BitmapDescriptorFactory.HUE_ORANGE
                    Result.NO_CONTACT -> BitmapDescriptorFactory.HUE_RED
                }
                Marker(state = remember { MarkerState(position = LatLng(fix.latitude, fix.longitude)) }, title = stringResource(check.result.label),
                    snippet = check.rssiDbm?.let { stringResource(R.string.rssi_value, it) }
                        ?: stringResource(R.string.gps_accuracy, fix.accuracyM.toInt()), icon = BitmapDescriptorFactory.defaultMarker(hue))
            } }
        }
        if (loadingTimedOut && !mapLoaded) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
                Card {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.map_not_loaded))
                        TextButton(onClick = { showSavedChecks = true }) { Text(stringResource(R.string.saved_checks)) }
                    }
                }
            }
        }
        val unpinned = rows.count { it.fix == null }
        if (unpinned > 0 && !(loadingTimedOut && !mapLoaded)) {
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopStart) {
                Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 2.dp) {
                    Text(pluralStringResource(R.plurals.unpinned_checks, unpinned, unpinned),
                        Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 28.dp), contentAlignment = Alignment.BottomEnd) {
            SmallFloatingActionButton(onClick = ::recenterMap) {
                Icon(Icons.Default.MyLocation, stringResource(R.string.map_recenter))
            }
        }

    }

    @Composable private fun isSystemOrSelectedDark() = when (theme) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }

    private fun Result.icon() = when (this) {
        Result.GOOD -> Icons.Default.Check
        Result.WEAK -> Icons.Default.Warning
        Result.NO_CONTACT -> Icons.Default.Close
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
