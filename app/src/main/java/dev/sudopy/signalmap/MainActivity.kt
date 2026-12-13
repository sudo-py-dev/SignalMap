package dev.sudopy.signalmap

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.location.LocationManagerCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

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
    private var imageRows by mutableStateOf<List<Check>?>(null)
    private var projectPickerOpen by mutableStateOf(false)
    private var pendingCsvProject: Long? = null
    private val preferences by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private var theme by mutableStateOf(ThemeChoice.SYSTEM)

    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mapPermission = hasPrecise()
        showStatus(if (mapPermission) R.string.gps_ready else R.string.precise_off)
    }
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val projectId = pendingCsvProject
        pendingCsvProject = null
        if (uri == null) return@registerForActivityResult
        if (projectId == null) {
            showStatus(R.string.csv_error)
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val exported = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri)).bufferedWriter().use {
                        survey.store.writeCsv(it, projectId)
                    }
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
        projectPickerOpen = savedInstanceState?.getBoolean("project_picker_open") ?: false
        pendingCsvProject = savedInstanceState?.getLong("csv_project", 0L)?.takeUnless { it == 0L }
        survey.start(
            savedInstanceState?.getLong("session", 0L)?.takeUnless { it == 0L },
            savedInstanceState?.getLong("survey_project", DEFAULT_PROJECT_ID) ?: DEFAULT_PROJECT_ID,
        )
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
            SignalMapTheme(dark) {
                if (settings) {
                    SettingsScreen(
                        theme = theme,
                        language = LanguageChoice.current(),
                        onBack = { settings = false },
                        onTheme = {
                            theme = it
                            preferences.edit().putString("theme", it.name).apply()
                        },
                        onLanguage = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.tag)) },
                    )
                } else {
                    SurveyScreen()
                }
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
                !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
            ) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } else {
                askForLocation()
            }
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
                } else {
                    showStatus(R.string.map_fix_unavailable)
                }
            } finally {
                locating = false
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("settings", settings)
        outState.putBoolean("saved_checks_open", showSavedChecks)
        outState.putBoolean("project_picker_open", projectPickerOpen)
        outState.putLong("survey_project", survey.project.id)
        pendingCsvProject?.let { outState.putLong("csv_project", it) }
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
        if (survey.busy || !survey.ready || survey.changingProject || survey.surveyStopped) return
        options = false
        recenterJob?.cancel()
        mapCenter = null
        status = 0
        survey.log(result, rssiDbm, longRange)
    }

    private fun acknowledgeSavedCheck() {
        if (!mapForeground) return
        window.decorView.signalHaptic(SignalHaptic.Confirm)
    }

    private fun openImagePreview() {
        if (imageLoading || survey.pendingImage != null) return
        imageLoading = true
        val projectId = survey.project.id
        lifecycleScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { runCatching { survey.store.load(projectId) } }
                loaded.onSuccess { imageRows = it }.onFailure { showStatus(R.string.image_error) }
            } finally {
                imageLoading = false
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun SurveyScreen() {
        val view = LocalView.current
        var menu by remember { mutableStateOf(false) }
        val busy = survey.busy
        val ready = survey.ready
        val changingProject = survey.changingProject
        val stopped = survey.surveyStopped
        val rows = survey.history
        BackHandler(enabled = BuildConfig.HAS_MAPS_KEY && showSavedChecks) { showSavedChecks = false }
        val liveRows = survey.session?.let { survey.sessionCount }
        LaunchedEffect(survey.project.id) {
            status = 0
            recenterJob?.cancel()
            mapCenter = null
        }
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                GlassToolbar(title = {
                    val projectsLabel = stringResource(R.string.projects)
                    Column(
                        Modifier.testTag("project-picker").clickable(
                            enabled = ready && !busy && !changingProject && !imageLoading,
                            role = Role.Button,
                            onClickLabel = projectsLabel,
                            onClick = {
                                view.signalHaptic()
                                survey.clearProjectError()
                                projectPickerOpen = true
                            },
                        ),
                    ) {
                        Text(stringResource(R.string.app_name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ready) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.Place,
                                    contentDescription = null,
                                    modifier = Modifier.size(Dimens.inlineProgress),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    survey.project.label(),
                                    Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(Dimens.inlineProgress))
                            }
                        }
                    }
                }, actions = {
                    if (BuildConfig.HAS_MAPS_KEY) {
                        GlassIconButton(
                            onClick = { showSavedChecks = !showSavedChecks },
                            enabled = !busy && !changingProject,
                        ) {
                            Icon(
                                if (showSavedChecks) Icons.Outlined.Map else Icons.AutoMirrored.Outlined.List,
                                stringResource(if (showSavedChecks) R.string.return_to_map else R.string.saved_checks),
                            )
                        }
                    }
                    Box {
                        GlassIconButton(onClick = { menu = true }, enabled = !busy && !changingProject) {
                            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more))
                        }
                        GlassMenu(expanded = menu, onDismiss = { menu = false }) {
                            GlassMenuItem(
                                text = { Text(stringResource(R.string.enable_location)) },
                                icon = Icons.Outlined.MyLocation,
                                enabled = !mapPermission || !systemLocation,
                                onClick = {
                                    menu = false
                                    showLocationIntro = true
                                },
                            )
                            GlassMenuItem(text = { Text(stringResource(R.string.settings)) }, icon = Icons.Outlined.Settings, onClick = {
                                menu = false
                                settings = true
                            })
                            GlassMenuItem(
                                text = { Text(stringResource(R.string.end_survey)) },
                                icon = Icons.Outlined.Flag,
                                enabled = ready && survey.session != null,
                                onClick = {
                                    menu = false
                                    status = 0
                                    survey.endSurvey()
                                },
                            )
                            GlassMenuItem(
                                text = { Text(stringResource(R.string.image_export)) },
                                icon = Icons.Outlined.Image,
                                enabled = survey.pins.isNotEmpty() && !imageLoading,
                                onClick = {
                                    menu = false
                                    openImagePreview()
                                },
                            )
                            GlassMenuItem(
                                text = { Text(stringResource(R.string.export_csv)) },
                                icon = Icons.Outlined.Download,
                                enabled = rows.isNotEmpty(),
                                onClick = {
                                    menu = false
                                    if (pendingCsvProject == null) {
                                        pendingCsvProject = survey.project.id
                                        export.launch("SignalMap-checks.csv")
                                    }
                                },
                            )
                        }
                    }
                })
            },
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (BuildConfig.HAS_MAPS_KEY && !showSavedChecks) {
                        Box(Modifier.fillMaxSize().padding(horizontal = Dimens.spaceL).clip(GlassPanelShape)) {
                            key(survey.project.id) { PinsMap(survey.pins, survey.unpinned) }
                        }
                    } else {
                        PointList(rows, missingMap = !BuildConfig.HAS_MAPS_KEY)
                    }
                }
                GlassPanel(Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM)) {
                    Column(Modifier.fillMaxWidth().padding(Dimens.spaceL), verticalArrangement = Arrangement.spacedBy(Dimens.spaceM)) {
                        run {
                            val notice = survey.status
                            val line = when {
                                busy && notice != null -> stringResource(notice.message)
                                locating -> stringResource(R.string.gps_wait)
                                !ready && notice != null -> stringResource(notice.message)
                                changingProject -> stringResource(R.string.project_opening)
                                imageLoading -> stringResource(R.string.loading)
                                stopped -> stringResource(R.string.survey_ended)
                                status != 0 -> stringResource(status)
                                notice?.result != null -> stringResource(notice.message, stringResource(notice.result.label))
                                notice != null -> stringResource(notice.message)
                                !ready -> stringResource(R.string.loading)
                                liveRows != null -> pluralStringResource(R.plurals.survey_checks, liveRows, liveRows)
                                else -> stringResource(R.string.instruction)
                            }
                            Text(
                                line,
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        GlassAction(
                            onClick = {
                                view.signalHaptic()
                                if (stopped) {
                                    status = 0
                                    survey.startSurvey()
                                } else {
                                    options = true
                                }
                            },
                            enabled = ready && !busy && !changingProject,
                            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl).testTag("log-check"),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(Dimens.inlineProgress),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    strokeWidth = Dimens.progressStroke,
                                )
                            } else {
                                Icon(if (stopped) Icons.Outlined.PlayArrow else Icons.Outlined.AddLocationAlt, null)
                            }
                            Spacer(Modifier.width(Dimens.spaceS))
                            Text(
                                stringResource(
                                    when {
                                        busy -> R.string.saving
                                        stopped -> R.string.survey_start
                                        else -> R.string.log_check
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
        if (showLocationIntro) LocationIntro()
        if (projectPickerOpen) ProjectSheet(survey, onDismiss = { projectPickerOpen = false })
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
        val view = LocalView.current
        GlassDialog(
            onDismiss = { showLocationIntro = false },
            title = { Text(stringResource(if (systemLocation) R.string.enable_location else R.string.turn_on_location)) },
            text = {
                Text(
                    stringResource(if (systemLocation) R.string.location_intro else R.string.location_system_off),
                    Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                    GlassAction(
                        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget),
                        onClick = {
                            view.signalHaptic()
                            showLocationIntro = false
                            enableLocation()
                        },
                    ) {
                        Text(
                            stringResource(if (systemLocation) R.string.enable_location else R.string.open_location_settings),
                            textAlign = TextAlign.Center,
                        )
                    }
                    GlassTextAction(
                        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget),
                        onClick = {
                            view.signalHaptic()
                            showLocationIntro = false
                        },
                    ) { Text(stringResource(R.string.location_later), textAlign = TextAlign.Center) }
                }
            },
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun CheckSheet() {
        val view = LocalView.current
        var longRange by remember { mutableStateOf(false) }
        var rssi by remember { mutableStateOf("") }
        val parsed = parseRssi(rssi)
        val invalid = longRange && rssi.isNotBlank() && parsed == null
        GlassSheet(onDismiss = { options = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = Dimens.spaceL, end = Dimens.spaceL, bottom = Dimens.spaceXl), verticalArrangement = Arrangement.spacedBy(Dimens.spaceM)) {
                Text(stringResource(R.string.check_question), style = MaterialTheme.typography.titleLarge)
                if (!hasPrecise()) {
                    Text(stringResource(R.string.precise_note))
                    GlassTextAction(onClick = {
                        view.signalHaptic()
                        options = false
                        showLocationIntro = true
                    }) { Text(stringResource(R.string.enable_location)) }
                }
                GlassPanel(Modifier.fillMaxWidth(), GlassControlShape) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(min = Dimens.primaryControl).testTag("long-range").toggleable(
                                value = longRange,
                                role = Role.Switch,
                                onValueChange = {
                                    view.signalToggle(it)
                                    longRange = it
                                },
                            ).padding(horizontal = Dimens.spaceL),
                    ) {
                        Text(stringResource(R.string.long_range), Modifier.weight(1f))
                        GlassSwitchMark(longRange)
                    }
                }
                if (longRange) {
                    GlassField(
                        value = rssi,
                        onValueChange = { rssi = it.take(8) },
                        label = { Text(stringResource(R.string.rssi_optional)) },
                        supportingText = { Text(stringResource(if (invalid) R.string.rssi_error else R.string.rssi_help)) },
                        isError = invalid,
                        modifier = Modifier.fillMaxWidth().testTag("optional-rssi"),
                    )
                }
                Result.entries.forEach { result ->
                    GlassPanel(Modifier.fillMaxWidth(), GlassControlShape) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl)
                                .testTag(result.name)
                                .clickable(enabled = !invalid, role = Role.Button) {
                                    view.signalHaptic()
                                    log(result, parsed.takeIf { longRange }, longRange)
                                }.padding(horizontal = Dimens.spaceM),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ResultBadge(result.style)
                            Text(
                                stringResource(result.label),
                                Modifier.weight(1f),
                                color = if (invalid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable private fun PointList(rows: List<Check>, missingMap: Boolean) {
        LazyColumn(
            contentPadding = PaddingValues(start = Dimens.spaceL, top = Dimens.spaceM, end = Dimens.spaceL, bottom = Dimens.spaceS),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    Text(
                        stringResource(R.string.saved_checks),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (missingMap) {
                        Text(
                            stringResource(R.string.map_free),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (rows.isEmpty() && survey.ready) {
                item {
                    GlassPanel(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.no_checks), Modifier.padding(Dimens.spaceL))
                    }
                }
            }
            items(rows, key = { it.id }) { check ->
                GlassPanel(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(Dimens.spaceL),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ResultBadge(check.result.style)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                            Text(stringResource(check.result.label), style = MaterialTheme.typography.titleMedium)
                            check.rssiDbm?.let { Text(stringResource(R.string.rssi_value, it)) }
                            val metadata = MaterialTheme.colorScheme.onSurfaceVariant
                            Text(
                                DateFormat.getDateTimeInstance().format(Date(check.checkedAtMs)),
                                style = MaterialTheme.typography.bodySmall,
                                color = metadata,
                            )
                            Text(
                                check.fix?.let { stringResource(R.string.point_location, it.latitude, it.longitude, it.accuracyM) }
                                    ?: stringResource(R.string.no_gps_pin),
                                style = MaterialTheme.typography.bodySmall,
                                color = metadata,
                            )
                        }
                    }
                }
            }
            if (survey.hasOlder) {
                item {
                    if (survey.historyError) {
                        GlassTextAction(onClick = survey::loadOlder) { Text(stringResource(R.string.retry_history)) }
                    } else {
                        LaunchedEffect(rows.lastOrNull()?.id) { survey.loadOlder() }
                        Text(stringResource(R.string.loading))
                    }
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
        var mapAttempt by remember { mutableIntStateOf(0) }
        val attempt = mapAttempt
        var mapLoaded by remember(attempt) { mutableStateOf(false) }
        var loadingTimedOut by remember(attempt) { mutableStateOf(false) }
        LaunchedEffect(attempt, mapLoaded) {
            if (!mapLoaded) {
                delay(8_000)
                loadingTimedOut = true
            }
        }
        key(attempt) {
            GoogleMap(
                modifier = Modifier.fillMaxSize().testTag(if (mapLoaded) "map-tiles-ready" else "map-tiles-loading"),
                cameraPositionState = camera,
                properties = properties,
                contentPadding = PaddingValues(start = Dimens.spaceS, end = Dimens.spaceS, bottom = Dimens.spaceS),
                uiSettings = MapUiSettings(myLocationButtonEnabled = false, zoomControlsEnabled = false),
                onMapLoaded = { if (attempt == mapAttempt) mapLoaded = true },
            ) {
                pinned.forEach { check ->
                    key(check.id) {
                        val fix = requireNotNull(check.fix)
                        val hue = check.result.style.mapHue
                        Marker(
                            state = remember { MarkerState(position = LatLng(fix.latitude, fix.longitude)) },
                            title = stringResource(check.result.label),
                            snippet = check.rssiDbm?.let { stringResource(R.string.rssi_value, it) }
                                ?: stringResource(R.string.gps_accuracy, fix.accuracyM.toInt()),
                            icon = remember(hue) { BitmapDescriptorFactory.defaultMarker(hue) },
                        )
                    }
                }
            }
        }
        if (!mapLoaded) {
            Box(Modifier.fillMaxSize().padding(Dimens.spaceL), contentAlignment = Alignment.TopCenter) {
                if (loadingTimedOut) {
                    MapRecovery(onRetry = { mapAttempt++ }, onHistory = { showSavedChecks = true })
                } else {
                    MapLoadingNotice()
                }
            }
        }
        if (mapLoaded && (unpinned > 0 || survey.hasOlderPins)) {
            Box(Modifier.fillMaxSize().padding(Dimens.spaceM), contentAlignment = Alignment.TopStart) {
                GlassPanel(shape = GlassControlShape, overContent = true) {
                    Column(Modifier.padding(Dimens.spaceM)) {
                        if (survey.hasOlderPins) {
                            Text(
                                stringResource(R.string.map_recent_pins, pinned.size),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (unpinned > 0) {
                            Text(
                                pluralStringResource(R.plurals.unpinned_checks, unpinned, unpinned),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxSize().padding(start = Dimens.spaceL, end = Dimens.spaceL, top = Dimens.spaceL, bottom = Dimens.spaceXxl),
            contentAlignment = Alignment.BottomEnd,
        ) {
            GlassIconButton(onClick = ::recenterMap, enabled = !survey.busy && !locating, overContent = true) {
                Icon(Icons.Outlined.MyLocation, stringResource(R.string.map_recenter))
            }
        }
    }

    @Composable private fun isSystemOrSelectedDark() = when (theme) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
}
