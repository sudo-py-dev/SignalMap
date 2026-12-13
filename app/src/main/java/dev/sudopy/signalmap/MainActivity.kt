package dev.sudopy.signalmap

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.os.Build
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
import androidx.compose.material.icons.automirrored.filled.List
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
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.ViewModelProvider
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
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

class MainActivity : AppCompatActivity() {
    private val survey by lazy { ViewModelProvider(this)[SurveyModel::class.java] }
    private var options by mutableStateOf(false)
    private var showSavedChecks by mutableStateOf(false)
    private var status by mutableIntStateOf(0)
    private var settings by mutableStateOf(false)
    private var mapForeground by mutableStateOf(false)
    private var mapPermission by mutableStateOf(false)
    private var systemLocation by mutableStateOf(false)
    private var showLocationIntro by mutableStateOf(false)
    private val locationPrefs by lazy { getSharedPreferences("location_prompt", MODE_PRIVATE) }
    private var locating by mutableStateOf(false)
    private var recenterJob: Job? = null
    private var mapCenter by mutableStateOf<GpsFix?>(null)
    private var imageLoading by mutableStateOf(false)
    private var imageRows: List<Check>? = null
    private val preferences by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private var theme by mutableStateOf(ThemeChoice.SYSTEM)

    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mapPermission = hasPrecise()
        showStatus(if (mapPermission) R.string.gps_ready else R.string.precise_off)
    }
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val exported = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri)).bufferedWriter().use(survey.store::writeCsv)
                }.isSuccess
            }
            showStatus(if (exported) R.string.csv_saved else R.string.csv_error)
        }
    }

    private val exportImage = registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val bitmap = survey.pendingImage
        survey.pendingImage = null
        if (uri == null) return@registerForActivityResult
        if (bitmap == null) {
            showStatus(R.string.image_error)
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri)).use {
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                }.isSuccess
            }
            showStatus(if (saved) R.string.image_saved else R.string.image_error)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        theme = ThemeChoice.entries.firstOrNull { it.name == preferences.getString("theme", null) } ?: ThemeChoice.SYSTEM
        settings = savedInstanceState?.getBoolean("settings") ?: false
        showSavedChecks = savedInstanceState?.getBoolean("saved_checks_open") ?: false
        survey.start(savedInstanceState?.getLong("session", 0L)?.takeUnless { it == 0L })
        setContent {
            LaunchedEffect(survey.savedCheckId) {
                if (survey.savedCheckId != null) {
                    acknowledgeSavedCheck()
                    survey.consumeSavedCheck()
                }
            }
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
        if (locating || survey.busy) return
        if (!locationIsOn() || !hasPrecise()) {
            showLocationIntro = true
            return
        }
        locating = true
        recenterJob = lifecycleScope.launch {
            try {
                val fix = findUsableLocation(applicationContext, SystemClock.elapsedRealtime())
                if (fix != null) {
                    mapCenter = fix
                    showStatus(R.string.map_centered)
                } else showStatus(R.string.map_fix_unavailable)
            } finally { locating = false }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("settings", settings)
        outState.putBoolean("saved_checks_open", showSavedChecks)
        survey.session?.let { outState.putLong("session", it) }
    }

    private fun hasPrecise() = hasPreciseLocation(this)

    private fun showStatus(message: Int) {
        if (survey.busy) return
        survey.clearStatus()
        status = message
    }

    private fun askForLocation() {
        locationPrefs.edit().putBoolean("requested", true).apply()
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun log(result: Result, rssiDbm: Int?, longRange: Boolean) {
        if (survey.busy || !survey.ready) return
        options = false
        recenterJob?.cancel()
        mapCenter = null
        status = 0
        survey.log(result, rssiDbm, longRange)
    }

    private fun acknowledgeSavedCheck() {
        if (!mapForeground) return
        val feedback = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.VIRTUAL_KEY
        window.decorView.performHapticFeedback(feedback)
    }

    private fun openImagePreview() {
        if (imageLoading || survey.pendingImage != null) return
        imageLoading = true
        lifecycleScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { runCatching { survey.store.load() } }
                loaded.onSuccess { imageRows = it }.onFailure { showStatus(R.string.image_error) }
            } finally {
                imageLoading = false
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun SurveyScreen() {
        var menu by remember { mutableStateOf(false) }
        val busy = survey.busy
        val ready = survey.ready
        val rows = survey.history
        BackHandler(enabled = BuildConfig.HAS_MAPS_KEY && showSavedChecks) { showSavedChecks = false }
        val liveRows = survey.session?.let { survey.sessionCount }
        Scaffold(
            topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }, actions = {
                if (BuildConfig.HAS_MAPS_KEY) {
                    IconButton(onClick = { showSavedChecks = !showSavedChecks }, enabled = !busy) {
                        Icon(
                            if (showSavedChecks) Icons.Default.MyLocation else Icons.AutoMirrored.Filled.List,
                            stringResource(if (showSavedChecks) R.string.return_to_map else R.string.saved_checks),
                        )
                    }
                }
                IconButton(onClick = { menu = true }, enabled = !busy) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.enable_location)) }, enabled = !mapPermission || !systemLocation, onClick = { menu = false; showLocationIntro = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { menu = false; settings = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.end_survey)) }, enabled = ready && survey.session != null, onClick = {
                        menu = false; status = 0; survey.endSurvey()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.image_export)) }, enabled = survey.pins.isNotEmpty() && !imageLoading,
                        onClick = { menu = false; openImagePreview() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.export_csv)) }, enabled = rows.isNotEmpty(), onClick = {
                        menu = false; export.launch("SignalMap-checks.csv")
                    })
                }
            }) },
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (BuildConfig.HAS_MAPS_KEY && !showSavedChecks) PinsMap(survey.pins, survey.unpinned)
                    else PointList(rows, missingMap = !BuildConfig.HAS_MAPS_KEY)
                }
                Surface(tonalElevation = 4.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        run {
                            val notice = survey.status
                            val line = when {
                                busy && notice != null -> stringResource(notice.message)
                                locating -> stringResource(R.string.gps_wait)
                                !ready && notice != null -> stringResource(notice.message)
                                imageLoading -> stringResource(R.string.loading)
                                status != 0 -> stringResource(status)
                                notice?.result != null -> stringResource(notice.message, stringResource(notice.result.label))
                                notice != null -> stringResource(notice.message)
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
        imageRows?.let { rowsForImage ->
            ImageExportSheet(rowsForImage, { imageRows = null }) { bitmap ->
                if (survey.pendingImage == null) {
                    survey.pendingImage = bitmap
                    imageRows = null
                    exportImage.launch("SignalMap-survey.png")
                }
            }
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
            items(rows, key = { it.id }) { check ->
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
            if (survey.hasOlder) item {
                if (survey.historyError) {
                    TextButton(onClick = survey::loadOlder) { Text(stringResource(R.string.retry_history)) }
                } else {
                    LaunchedEffect(rows.lastOrNull()?.id) { survey.loadOlder() }
                    Text(stringResource(R.string.loading))
                }
            }
        }
    }

    @Composable private fun PinsMap(pinned: List<Check>, unpinned: Int) {
        val lastPin = pinned.firstOrNull()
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
        if ((unpinned > 0 || survey.hasOlderPins) && !(loadingTimedOut && !mapLoaded)) {
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopStart) {
                Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 2.dp) {
                    Column(Modifier.padding(10.dp)) {
                        if (survey.hasOlderPins) Text(
                            stringResource(R.string.map_recent_pins, pinned.size),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (unpinned > 0) Text(
                            pluralStringResource(R.plurals.unpinned_checks, unpinned, unpinned),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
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
