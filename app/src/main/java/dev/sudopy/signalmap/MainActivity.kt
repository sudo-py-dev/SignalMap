package dev.sudopy.signalmap

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationSearching
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationManagerCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.sudopy.signalmap.check.HomeLogCheckDialog
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.RadioMeasurements
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.data.measurementLabels
import dev.sudopy.signalmap.export.ImageExportScreen
import dev.sudopy.signalmap.export.ShareFormat
import dev.sudopy.signalmap.export.StreetMapPagesScreen
import dev.sudopy.signalmap.export.renderSurveyImage
import dev.sudopy.signalmap.export.shareCsv
import dev.sudopy.signalmap.export.sharePng
import dev.sudopy.signalmap.export.snapshotSurveyBasemap
import dev.sudopy.signalmap.home.MapLoadingNotice
import dev.sudopy.signalmap.home.MapRecovery
import dev.sudopy.signalmap.home.MapSearchBar
import dev.sudopy.signalmap.home.MoreMenu
import dev.sudopy.signalmap.location.RecenterState
import dev.sudopy.signalmap.location.hasPreciseLocation
import dev.sudopy.signalmap.location.liveFixes
import dev.sudopy.signalmap.location.pendingCameraFix
import dev.sudopy.signalmap.location.recenterState
import dev.sudopy.signalmap.location.recoveringMapLocation
import dev.sudopy.signalmap.location.usableCameraFix
import dev.sudopy.signalmap.map.LiveMapAttribution
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.map.OfflineFieldMap
import dev.sudopy.signalmap.offline.DownloadRing
import dev.sudopy.signalmap.offline.MapDownloadService
import dev.sudopy.signalmap.offline.MapDownloadStatus
import dev.sudopy.signalmap.offline.MapPacksSheet
import dev.sudopy.signalmap.offline.MapRegion
import dev.sudopy.signalmap.offline.PublishedMapRegions
import dev.sudopy.signalmap.offline.mapRegionFor
import dev.sudopy.signalmap.offline.restoreOfflineRegion
import dev.sudopy.signalmap.offline.suggestedOfflineRegion
import dev.sudopy.signalmap.project.ProjectSheet
import dev.sudopy.signalmap.project.label
import dev.sudopy.signalmap.settings.LanguageChoice
import dev.sudopy.signalmap.settings.SettingsScreen
import dev.sudopy.signalmap.settings.SurveyPreferences
import dev.sudopy.signalmap.settings.ThemeChoice
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassActionShape
import dev.sudopy.signalmap.ui.GlassChoiceItem
import dev.sudopy.signalmap.ui.GlassControlShape
import dev.sudopy.signalmap.ui.GlassDialog
import dev.sudopy.signalmap.ui.GlassDivider
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassMenu
import dev.sudopy.signalmap.ui.GlassMenuItem
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassRowArrow
import dev.sudopy.signalmap.ui.GlassTextAction
import dev.sudopy.signalmap.ui.GlassToggleItem
import dev.sudopy.signalmap.ui.GlassToolbar
import dev.sudopy.signalmap.ui.GlassVerticalDivider
import dev.sudopy.signalmap.ui.ProjectPickerButton
import dev.sudopy.signalmap.ui.ResultBadge
import dev.sudopy.signalmap.ui.SignalHaptic
import dev.sudopy.signalmap.ui.SignalMapAlpha
import dev.sudopy.signalmap.ui.SignalMapMarker
import dev.sudopy.signalmap.ui.SignalMapTheme
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.ui.style
import dev.sudopy.signalmap.ui.topScrollFade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

private const val LIVE_FIX_INTERVAL_MS = 500L
private const val DRIVING_BROWSE_TIMEOUT_MS = 8_000L

class MainActivity : AppCompatActivity() {
    private val survey by lazy { ViewModelProvider(this)[SurveyModel::class.java] }
    private var options by mutableStateOf(false)
    private var mapSearchTarget by mutableStateOf<MapName?>(null)
    private var showSavedChecks by mutableStateOf(false)
    private var status by mutableIntStateOf(0)
    private var settings by mutableStateOf(false)
    private var surveyPreferences by mutableStateOf(SurveyPreferences())
    private var mapForeground by mutableStateOf(false)
    private var mapPermission by mutableStateOf(false)
    private var systemLocation by mutableStateOf(false)
    private var showLocationIntro by mutableStateOf(false)
    private val locationPrefs by lazy { getSharedPreferences("location_prompt", MODE_PRIVATE) }
    private var liveFix by mutableStateOf<GpsFix?>(null)
    private var cameraFix by mutableStateOf<GpsFix?>(null)
    private var following by mutableStateOf(true)
    private var resumeAfterPan by mutableStateOf(false)
    private var panRevision by mutableIntStateOf(0)
    private var northUp by mutableStateOf(false)
    private var northResetRequest by mutableIntStateOf(0)
    private var removalCandidate by mutableStateOf<Check?>(null)
    private var preferredLayer by mutableStateOf<MapLayer?>(null)
    private var showRecenterOverview by mutableStateOf(false)
    private var recenterRequest by mutableIntStateOf(0)
    private var drivingView by mutableStateOf(false)
    private var locationRetry by mutableIntStateOf(0)
    private var locationNotice by mutableIntStateOf(0)
    private var pendingRecenterFix by mutableStateOf(false)
    private var acknowledgedRecenterRequest by mutableIntStateOf(0)
    private var packSheet by mutableStateOf(false)
    private var packStatus by mutableStateOf(MapDownloadStatus())
    private val packDownloadingId get() = packStatus.downloadingId
    private val packProgress get() = packStatus.progress
    private val packFailedId get() = packStatus.failedId
    private var mapArchive by mutableStateOf<java.io.File?>(null)
    private val mapPackDirectory get() = java.io.File(filesDir, "offline-maps")
    private var pickedPoint by mutableStateOf<GpsFix?>(null)
    private var imageLoading by mutableStateOf(false)
    private var sharing by mutableStateOf(false)
    private var projectPickerOpen by mutableStateOf(false)
    private var pendingCsvProject: Long? = null
    private var pendingCsvImportProject: Long? = null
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
        if (uri == null) {
            survey.pendingImage = null
            return@registerForActivityResult
        }
        if (bitmap == null) {
            if (survey.imageRows != null) survey.imageSaveFailed = true else showStatus(R.string.image_error)
            return@registerForActivityResult
        }
        survey.saveImage(uri, bitmap)
    }

    private val importCsv = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val projectId = pendingCsvImportProject
        pendingCsvImportProject = null
        if (uri == null) return@registerForActivityResult
        if (projectId == null) {
            showStatus(R.string.csv_import_failed)
        } else {
            status = 0
            survey.importCsv(uri, projectId)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selectedRegion = preferences.getString("offline-map-region", null)
        preferredLayer = preferences.getString("map-layer", null)?.let(MapLayer::fromId)
        surveyPreferences = SurveyPreferences(
            keepScreenOn = preferences.getBoolean("keep_screen_on", false),
            exportGrid = preferences.getBoolean("export_grid", false).takeIf { preferences.contains("export_grid") },
            exportRssi = preferences.getBoolean("export_rssi", false),
        )
        mapArchive = restoreOfflineRegion(mapPackDirectory, selectedRegion)
        theme = ThemeChoice.entries.firstOrNull { it.name == preferences.getString("theme", null) } ?: ThemeChoice.SYSTEM
        settings = savedInstanceState?.getBoolean("settings") ?: false
        options = savedInstanceState?.getBoolean("check_sheet_open") ?: false
        showSavedChecks = savedInstanceState?.getBoolean("saved_checks_open") ?: false
        projectPickerOpen = savedInstanceState?.getBoolean("project_picker_open") ?: false
        pendingCsvProject = savedInstanceState?.getLong("csv_project", 0L)?.takeUnless { it == 0L }
        pendingCsvImportProject = savedInstanceState?.getLong("csv_import_project", 0L)?.takeUnless { it == 0L }
        savedInstanceState?.getDoubleArray("picked_point")?.takeIf { it.size == 2 }?.let { pickedPoint = mapPoint(it[0], it[1]) }
        following = savedInstanceState?.getBoolean("following") ?: true
        resumeAfterPan = savedInstanceState?.getBoolean("resume_after_pan") ?: false
        northUp = savedInstanceState?.getBoolean("north_up") ?: false
        drivingView = preferences.getBoolean("driving-view", false)
        survey.start(
            savedInstanceState?.getLong("session", 0L)?.takeUnless { it == 0L },
            savedInstanceState?.getLong("survey_project", DEFAULT_PROJECT_ID) ?: DEFAULT_PROJECT_ID,
        )
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                MapDownloadService.status.collect { current ->
                    packStatus = current
                    val installed = current.installed
                    if (installed != null && installed != mapArchive &&
                        preferences.getString("offline-map-region", null) == mapRegionFor(installed)?.id
                    ) {
                        activateMapPack(installed)
                    }
                }
            }
        }
        setContent {
            LaunchedEffect(survey.imageSaved) {
                if (survey.imageSaved) {
                    survey.imageSaved = false
                    showStatus(R.string.image_saved)
                }
            }
            LaunchedEffect(survey.csvImportOutcome) {
                val message = survey.csvImportOutcome ?: return@LaunchedEffect
                showStatus(message)
                survey.consumeCsvImportOutcome()
            }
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
            if (surveyPreferences.keepScreenOn && mapForeground && survey.session != null && !survey.surveyStopped && !showSavedChecks && !settings && survey.imageRows == null && survey.streetPageRows == null) {
                DisposableEffect(Unit) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                }
            }
            val defaultLayer = preferredLayer ?: if (dark) MapLayer.DARK else MapLayer.STREET
            SignalMapTheme(dark) {
                val rowsForImage = survey.imageRows
                val streetPageRows = survey.streetPageRows
                if (streetPageRows != null) {
                    StreetMapPagesScreen(streetPageRows, mapArchive, mapPackDirectory, defaultLayer, onBack = { survey.streetPageRows = null }, onMaps = {
                        survey.streetPageRows = null
                        packSheet = true
                    })
                } else if (rowsForImage != null) {
                    SurveyImagePreview(rowsForImage, defaultLayer)
                } else if (settings) {
                    SettingsScreen(
                        defaultMapLayer = preferredLayer,
                        onMapLayer = {
                            setPreferredMapLayer(it)
                        },
                        onMapPacks = {
                            settings = false
                            packSheet = true
                        },
                        theme = theme,
                        language = LanguageChoice.current(),
                        onBack = { settings = false },
                        onTheme = {
                            theme = it
                            preferences.edit().putString("theme", it.name).apply()
                        },
                        onLanguage = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.tag)) },
                        surveyPreferences = surveyPreferences,
                        hasOfflineMap = mapArchive != null,
                        onSurveyPreferences = ::saveSurveyPreferences,
                        onOpenLocationPermissions = ::openAppPermissions,
                    )
                } else {
                    SurveyScreen(defaultLayer)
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
        cameraFix = null
        liveFix = null
        super.onPause()
    }

    private fun locationIsOn(): Boolean = LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))

    private fun saveSurveyPreferences(value: SurveyPreferences) {
        surveyPreferences = value
        preferences.edit().apply {
            putBoolean("keep_screen_on", value.keepScreenOn)
            if (value.exportGrid == null) remove("export_grid") else putBoolean("export_grid", value.exportGrid)
            putBoolean("export_rssi", value.exportRssi)
        }.apply()
    }

    private fun openAppPermissions() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun enableLocation() {
        if (!locationIsOn()) {
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } else if (!hasPrecise()) {
            if (locationPrefs.getBoolean("requested", false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
            ) {
                openAppPermissions()
            } else {
                askForLocation()
            }
        }
    }

    /** Returns the map to following the user's live location, like a driving app's recenter button. */
    private fun followMe() {
        systemLocation = locationIsOn()
        mapPermission = hasPrecise()
        if (!systemLocation || !mapPermission) {
            locationNotice = 0
            showLocationIntro = true
            return
        }
        northUp = false
        resumeFollowing()
    }

    private fun resumeFollowing() {
        pickedPoint = null
        following = true
        resumeAfterPan = false
        recenterRequest++
        val fix = cameraFix?.takeIf { usableCameraFix(it, SystemClock.elapsedRealtime()) }
        pendingRecenterFix = fix == null
        if (fix == null) locationRetry++
        finishRecenter(fix)
    }

    private fun stopFollowing() {
        following = false
        resumeAfterPan = false
        pendingRecenterFix = false
        locationNotice = 0
    }

    private fun pauseFollowingForPan() {
        val shouldResume = drivingView && pickedPoint == null && (following || resumeAfterPan)
        stopFollowing()
        if (shouldResume) {
            resumeAfterPan = true
            panRevision++
        }
    }

    private fun finishRecenter(fix: GpsFix?) {
        val targetState = recenterState(fix, mapRegionFor(mapArchive)?.bounds)
        if (targetState != RecenterState.Waiting) showRecenterOverview = targetState == RecenterState.OutsideRegion
        locationNotice = when (targetState) {
            RecenterState.Waiting -> R.string.gps_wait
            RecenterState.OutsideRegion -> R.string.osm_location_outside_region
            RecenterState.Ready -> R.string.osm_location_centering
        }
    }

    private fun activateMapPack(archive: java.io.File) {
        showRecenterOverview = false
        mapArchive = archive
        MapDownloadService.clearFailure()
        preferences.edit().putString("offline-map-region", mapRegionFor(archive)?.id).apply()
    }

    private fun downloadMapPack(region: MapRegion) {
        MapDownloadService.enqueue(this, region)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("settings", settings)
        outState.putBoolean("check_sheet_open", options)
        outState.putBoolean("saved_checks_open", showSavedChecks)
        outState.putBoolean("project_picker_open", projectPickerOpen)
        outState.putLong("survey_project", survey.project.id)
        pendingCsvProject?.let { outState.putLong("csv_project", it) }
        pendingCsvImportProject?.let { outState.putLong("csv_import_project", it) }
        pickedPoint?.let { outState.putDoubleArray("picked_point", doubleArrayOf(it.latitude, it.longitude)) }
        outState.putBoolean("following", following)
        outState.putBoolean("resume_after_pan", resumeAfterPan)
        outState.putBoolean("north_up", northUp)
        survey.session?.let { outState.putLong("session", it) }
    }

    private fun setPreferredMapLayer(layer: MapLayer?) {
        preferredLayer = layer
        preferences.edit().putString("map-layer", layer?.id).apply()
    }

    private fun hasPrecise() = hasPreciseLocation(this)

    private fun chooseCsvToImport() {
        pendingCsvImportProject = survey.project.id
        try {
            importCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
        } catch (_: ActivityNotFoundException) {
            pendingCsvImportProject = null
            showStatus(R.string.csv_import_failed)
        }
    }

    private fun showStatus(message: Int) {
        if (survey.busy) return
        survey.clearStatus()
        status = message
    }

    private fun askForLocation() {
        locationPrefs.edit().putBoolean("requested", true).apply()
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun log(result: Result, radio: RadioMeasurements, longRange: Boolean?) {
        if (survey.busy || !survey.ready || survey.changingProject || survey.surveyStopped) return
        options = false
        status = 0
        survey.log(result, radio, longRange, picked = pickedPoint)
        pickedPoint = null
    }

    private fun acknowledgeSavedCheck() {
        if (!mapForeground) return
        window.decorView.signalHaptic(SignalHaptic.Confirm)
    }

    private fun shareSurvey(format: ShareFormat, layer: MapLayer, preview: Bitmap? = null, filename: String = format.filename) {
        if (sharing) return
        val project = survey.project.id
        val archive = mapArchive
        sharing = true
        lifecycleScope.launch {
            try {
                val send = when (format) {
                    ShareFormat.CSV -> withContext(Dispatchers.IO) { shareCsv(survey.store, project) }

                    ShareFormat.PNG -> {
                        val image = preview ?: run {
                            val rows = withContext(Dispatchers.IO) { survey.store.load(project) }
                            val map = archive?.let { snapshotSurveyBasemap(this@MainActivity, it, layer, rows) }
                            val layers = surveyPreferences.imageLayers(archive != null)
                            withContext(if (layers.weakAreas || layers.nearbyStreets) Dispatchers.IO else Dispatchers.Default) {
                                renderSurveyImage(this@MainActivity, rows, layers, map)
                            }
                        }
                        withContext(Dispatchers.IO) { sharePng(image, filename) }
                    }
                }
                if (mapForeground) startActivity(Intent.createChooser(send, null))
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                android.widget.Toast.makeText(this@MainActivity, R.string.share_error, android.widget.Toast.LENGTH_SHORT).show()
            } finally {
                sharing = false
            }
        }
    }

    private fun openImagePreview() {
        if (imageLoading || survey.pendingImage != null) return
        survey.imageSaveFailed = false
        imageLoading = true
        val projectId = survey.project.id
        lifecycleScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { runCatching { survey.store.load(projectId) } }
                loaded.onSuccess { survey.imageRows = it }.onFailure { showStatus(R.string.image_error) }
            } finally {
                imageLoading = false
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun SurveyScreen(mapLayer: MapLayer) {
        val busy = survey.busy
        val ready = survey.ready
        val changingProject = survey.changingProject
        val stopped = survey.surveyStopped
        val rows = survey.history
        BackHandler(enabled = showSavedChecks) { showSavedChecks = false }
        val liveRows = survey.session?.let { survey.sessionCount }
        val mapVisible = !showSavedChecks
        var mapSearchOpen by rememberSaveable { mutableStateOf(false) }
        val searchingMap = mapVisible && mapSearchOpen
        BackHandler(enabled = searchingMap) { mapSearchOpen = false }
        LaunchedEffect(survey.project.id) {
            status = 0
            pickedPoint = null
        }
        LaunchedEffect(status) {
            if (status == R.string.gps_ready) {
                delay(2_500)
                status = 0
            }
        }
        LaunchedEffect(liveFix, pendingRecenterFix, following, mapArchive) {
            val fix = pendingCameraFix(following, liveFix, SystemClock.elapsedRealtime())
            if (fix != null) {
                val outsideRegion = recenterState(fix, mapRegionFor(mapArchive)?.bounds) == RecenterState.OutsideRegion
                if (pendingRecenterFix || outsideRegion != showRecenterOverview) {
                    pendingRecenterFix = false
                    recenterRequest++
                    finishRecenter(fix)
                }
            }
        }
        LaunchedEffect(resumeAfterPan, panRevision, mapVisible, mapForeground) {
            if (resumeAfterPan && mapVisible && mapForeground) {
                delay(DRIVING_BROWSE_TIMEOUT_MS)
                resumeFollowing()
            }
        }
        LaunchedEffect(mapVisible, mapForeground, mapPermission) {
            if (mapVisible && mapForeground && mapPermission) {
                while (true) {
                    systemLocation = locationIsOn()
                    delay(2_000L)
                }
            }
        }
        LaunchedEffect(mapVisible, mapForeground, mapPermission, systemLocation, locationRetry) {
            cameraFix = null
            liveFix = null
            if (mapVisible && mapForeground && mapPermission && systemLocation) {
                try {
                    recoveringMapLocation({ liveFixes(applicationContext, LIVE_FIX_INTERVAL_MS) }, SystemClock::elapsedRealtime).collect { sample ->
                        if (sample == null) {
                            if (following && liveFix != null) {
                                pendingRecenterFix = true
                                locationNotice = R.string.gps_wait
                            }
                            cameraFix = null
                            liveFix = null
                        } else {
                            if (sample.fix.elapsedMs >= (cameraFix?.elapsedMs ?: 0L)) cameraFix = sample.fix
                            if (!sample.cached) liveFix = sample.fix
                        }
                    }
                } finally {
                    cameraFix = null
                    liveFix = null
                }
            }
        }
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                GlassToolbar(capsule = true, overContent = mapVisible, title = {
                    ProjectPickerButton(
                        label = if (ready) survey.project.label() else stringResource(R.string.app_name),
                        ready = ready,
                        enabled = ready && !busy && !changingProject && !imageLoading,
                        overContent = mapVisible,
                        embedded = true,
                    ) {
                        survey.clearProjectError()
                        projectPickerOpen = true
                    }
                }, actions = {
                    GlassIconButton(
                        onClick = {
                            mapSearchOpen = false
                            showSavedChecks = !showSavedChecks
                        },
                        enabled = !busy && !changingProject,
                        overContent = mapVisible,
                        framed = false,
                    ) {
                        Icon(
                            if (showSavedChecks) Icons.Outlined.Map else Icons.AutoMirrored.Outlined.List,
                            stringResource(if (showSavedChecks) R.string.return_to_map else R.string.saved_checks),
                        )
                    }
                    GlassVerticalDivider()
                    MoreMenu(
                        enabled = !busy && !changingProject,
                        overContent = mapVisible,
                        framed = false,
                        locationNeeded = !mapPermission || !systemLocation,
                        surveyCanEnd = ready && survey.session != null,
                        imageAvailable = survey.pins.isNotEmpty() && !imageLoading,
                        csvAvailable = rows.isNotEmpty() && pendingCsvProject == null,
                        onSettings = { settings = true },
                        onLocation = { showLocationIntro = true },
                        onEndSurvey = {
                            status = 0
                            survey.endSurvey()
                        },
                        onImage = ::openImagePreview,
                        onStreetPages = ::openStreetMapPages,
                        onShare = { shareSurvey(it, mapLayer) },
                        sharing = sharing,
                        onImportCsv = if (ready && !survey.deleting && pendingCsvImportProject == null) ::chooseCsvToImport else null,
                        onCsv = {
                            if (pendingCsvProject == null) {
                                pendingCsvProject = survey.project.id
                                export.launch("SignalMap-checks.csv")
                            }
                        },
                    )
                })
            },
            bottomBar = {
                val visibleRegion = mapRegionFor(mapArchive).takeUnless { showRecenterOverview }
                val suggestion = if (mapPermission && systemLocation) {
                    suggestedOfflineRegion(cameraFix, visibleRegion, SystemClock.elapsedRealtime())
                } else {
                    null
                }
                val showOfflineAction = mapVisible && (visibleRegion == null || suggestion != null || packDownloadingId != null || packFailedId != null)
                val offlineMaps: @Composable () -> Unit = {
                    val installed = suggestion?.installedFile(mapPackDirectory)
                    OfflineMapsBar(
                        progress = packDownloadingId?.let { packProgress },
                        downloadingRegion = PublishedMapRegions.firstOrNull { it.id == packDownloadingId }?.let { stringResource(it.label) },
                        onOpen = { packSheet = true },
                        shortcutLabel = suggestion?.takeIf { packDownloadingId == null }?.let {
                            stringResource(
                                when {
                                    installed != null -> R.string.osm_use_nearby_region
                                    packFailedId == it.id -> R.string.osm_retry_nearby_region
                                    else -> R.string.osm_download_nearby_region
                                },
                                stringResource(it.label),
                            )
                        },
                        onShortcut = {
                            if (installed != null) activateMapPack(installed) else suggestion?.let(::downloadMapPack)
                        },
                        status = when {
                            packDownloadingId != null -> stringResource(R.string.osm_region_downloading)
                            packFailedId != null -> stringResource(R.string.osm_region_download_failed)
                            visibleRegion != null -> stringResource(visibleRegion.label)
                            else -> stringResource(R.string.osm_map_overview_short)
                        },
                    )
                }
                val checkDock: @Composable () -> Unit = {
                    // One glass level only: the search pill while searching, otherwise the Log check pill,
                    // with any state line as plain text above it. No glass container wraps another.
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceS)
                            .testTag("home-dock"),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val picked = pickedPoint
                        val showPicked = mapVisible && picked != null && !busy && !stopped
                        when {
                            mapVisible && searchingMap -> {
                                val active = mapRegionFor(mapArchive)
                                val installed = PublishedMapRegions.mapNotNull { region ->
                                    region.installedFile(mapPackDirectory)?.let { region to it.lastModified() }
                                }.sortedWith(
                                    compareByDescending<Pair<MapRegion, Long>> { it.first == active }
                                        .thenByDescending { it.second }
                                        .thenBy { it.first.id },
                                ).map { it.first }
                                MapSearchBar(
                                    installed = installed,
                                    onClose = { mapSearchOpen = false },
                                    onSelect = { result ->
                                        val archive = result.region?.installedFile(mapPackDirectory)
                                        if (result.region == null || archive != null) {
                                            stopFollowing()
                                            if (archive == null) {
                                                showRecenterOverview = true
                                            } else if (archive != mapArchive) {
                                                activateMapPack(archive)
                                            } else {
                                                showRecenterOverview = false
                                            }
                                            mapSearchTarget = result.name
                                        }
                                        mapSearchOpen = false
                                    },
                                )
                            }

                            showPicked -> PickedPointRow(onClear = {
                                pickedPoint = null
                                following = true
                                recenterRequest++
                            })

                            else -> {
                                val notice = survey.status
                                val line: String = when {
                                    busy && notice != null -> stringResource(notice.message)
                                    !ready && notice != null -> stringResource(notice.message)
                                    changingProject -> stringResource(R.string.project_opening)
                                    imageLoading || sharing -> stringResource(R.string.preparing_image)
                                    status == R.string.csv_imported || status == R.string.csv_import_empty || status == R.string.csv_import_failed -> stringResource(status)
                                    stopped -> stringResource(R.string.survey_ended)
                                    status != 0 -> stringResource(status)
                                    notice?.result != null -> stringResource(notice.message, stringResource(notice.result.label))
                                    notice != null -> stringResource(notice.message)
                                    !ready -> stringResource(R.string.loading)
                                    liveRows != null -> pluralStringResource(R.plurals.survey_checks, liveRows, liveRows)
                                    else -> stringResource(R.string.map_home_hint)
                                }
                                // The idle hint is dropped so the closed dock is just the Log check pill;
                                // real status messages stay as a small glass chip of plain text.
                                if (line != stringResource(R.string.map_home_hint)) {
                                    // Start edge, the same edge as the map credit, so the two pills line up.
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                        GlassPanel(shape = GlassActionShape, overContent = mapVisible) {
                                            Text(
                                                line,
                                                Modifier.padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs)
                                                    .semantics { liveRegion = LiveRegionMode.Polite },
                                                textAlign = TextAlign.Center,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        // While search is active the bottom shows only the search pill.
                        if (mapVisible && !searchingMap) {
                            val actionLabel = stringResource(
                                when {
                                    survey.deleting -> R.string.removing_check
                                    busy -> R.string.saving
                                    stopped -> R.string.survey_start
                                    else -> R.string.log_check
                                },
                            )
                            val onCheckAction = {
                                mapSearchOpen = false
                                if (stopped) {
                                    status = 0
                                    survey.startSurvey()
                                } else {
                                    options = true
                                }
                            }
                            val checkEnabled = ready && !busy && !changingProject
                            GlassAction(
                                onClick = onCheckAction,
                                enabled = checkEnabled,
                                overContent = true,
                                height = Dimens.primaryControl,
                                modifier = Modifier.fillMaxWidth().testTag("log-check").semantics { contentDescription = actionLabel },
                            ) {
                                if (busy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(Dimens.inlineProgress),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        strokeWidth = Dimens.progressStroke,
                                    )
                                } else {
                                    Icon(if (stopped) Icons.Outlined.PlayArrow else Icons.Outlined.Add, null)
                                }
                                Spacer(Modifier.size(Dimens.spaceS))
                                Text(actionLabel)
                            }
                        }
                    }
                }
                SurveyBottomBar(
                    offlineMaps = offlineMaps.takeIf { showOfflineAction && !searchingMap },
                    checkDock = checkDock,
                    // Always lift the dock above the keyboard, whichever way search was opened or closed.
                    modifier = Modifier.imePadding(),
                )
            },
        ) { insets ->
            if (mapVisible) {
                key(survey.project.id) {
                    PinsMap(survey.pins, survey.unpinned, insets, mapLayer, searchingMap) { mapSearchOpen = true }
                }
            } else {
                Box(Modifier.fillMaxSize().padding(insets)) {
                    PointList(rows, missingMap = mapArchive == null)
                }
            }
        }
        if (packSheet) {
            MapPacksSheet(
                directory = mapPackDirectory,
                active = mapArchive.takeUnless { showRecenterOverview },
                downloadingId = packDownloadingId,
                progress = packProgress,
                failedId = packFailedId,
                onDismiss = { packSheet = false },
                onSelect = ::activateMapPack,
                onDownload = ::downloadMapPack,
            )
        }
        if (showLocationIntro) LocationIntro()
        if (projectPickerOpen) ProjectSheet(survey, onDismiss = { projectPickerOpen = false })
        if (options) {
            HomeLogCheckDialog(
                preciseLocation = hasPrecise(),
                onDismiss = { options = false },
                onEnableLocation = {
                    options = false
                    showLocationIntro = true
                },
                onLog = ::log,
            )
        }
        removalCandidate?.let { check ->
            RemoveCheckDialog(check, onDismiss = { removalCandidate = null }) {
                removalCandidate = null
                status = 0
                survey.removeCheck(check)
            }
        }
    }

    private fun openStreetMapPages() {
        if (imageLoading) return
        imageLoading = true
        val project = survey.project.id
        lifecycleScope.launch {
            try {
                survey.store.let { store ->
                    val rows = withContext(Dispatchers.IO) { store.load(project) }
                    if (survey.project.id == project) survey.streetPageRows = rows
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                showStatus(R.string.image_error)
            } finally {
                imageLoading = false
            }
        }
    }

    @Composable
    private fun SurveyImagePreview(rows: List<Check>, mapLayer: MapLayer) {
        ImageExportScreen(
            rows,
            { survey.imageRows = null },
            archive = mapArchive,
            mapLayer = mapLayer,
            sharing = sharing,
            saving = survey.pendingImage != null,
            saveFailed = survey.imageSaveFailed,
            initialLayers = surveyPreferences.imageLayers(mapArchive != null),
            onShare = { shareSurvey(ShareFormat.PNG, mapLayer, it) },
            onShareStreet = { bitmap, page -> shareSurvey(ShareFormat.PNG, mapLayer, bitmap, streetImageName(page)) },
            onExportStreet = { bitmap, page -> saveSurveyImage(bitmap, streetImageName(page)) },
        ) { bitmap -> saveSurveyImage(bitmap, ShareFormat.PNG.filename) }
    }

    private fun streetImageName(page: Int) = "SignalMap-streets-$page.png"

    private fun saveSurveyImage(bitmap: Bitmap, filename: String) {
        if (survey.pendingImage != null) return
        survey.imageSaveFailed = false
        survey.pendingImage = bitmap
        try {
            exportImage.launch(filename)
        } catch (_: ActivityNotFoundException) {
            survey.pendingImage = null
            survey.imageSaveFailed = true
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
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    GlassAction(
                        modifier = Modifier.fillMaxWidth(),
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
                    GlassOutlinedAction(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            view.signalHaptic()
                            showLocationIntro = false
                        },
                    ) { Text(stringResource(R.string.location_later), textAlign = TextAlign.Center) }
                }
            },
        )
    }

    @Composable private fun PointList(rows: List<Check>, missingMap: Boolean) {
        val list = rememberLazyListState()
        LazyColumn(
            Modifier.topScrollFade { if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset },
            state = list,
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
                            stringResource(R.string.osm_pack_missing),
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
                            check.measurementLabels(LocalContext.current).forEach { Text(it) }
                            val metadata = MaterialTheme.colorScheme.onSurfaceVariant
                            Text(
                                DateFormat.getDateTimeInstance().format(Date(check.checkedAtMs)),
                                style = MaterialTheme.typography.bodySmall,
                                color = metadata,
                            )
                            Text(
                                check.fix?.let {
                                    if (it.pickedOnMap) {
                                        stringResource(R.string.point_location_picked, it.latitude, it.longitude)
                                    } else {
                                        stringResource(R.string.point_location, it.latitude, it.longitude, it.accuracyM)
                                    }
                                }
                                    ?: stringResource(R.string.no_gps_pin),
                                style = MaterialTheme.typography.bodySmall,
                                color = metadata,
                            )
                        }
                        GlassIconButton(
                            onClick = { removalCandidate = check },
                            enabled = !survey.busy && !survey.changingProject && !imageLoading,
                            modifier = Modifier.testTag("remove-${check.id}"),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.remove_check), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            if (survey.hasOlder) {
                item {
                    if (survey.historyError) {
                        GlassTextAction(onClick = survey::loadOlder) { Text(stringResource(R.string.retry_history)) }
                    } else {
                        LaunchedEffect(rows.lastOrNull()?.id, survey.deleting) { survey.loadOlder() }
                        Text(stringResource(R.string.loading))
                    }
                }
            }
        }
    }

    @Composable private fun PickedPointRow(onClear: () -> Unit) {
        // Lives inside the dock capsule, so it draws no glass of its own.
        Row(
            Modifier.fillMaxWidth().testTag("picked-point").heightIn(min = Dimens.touchTarget),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.PinDrop, null, tint = SignalMapMarker.picked)
            Text(
                stringResource(R.string.map_point_picked),
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall,
            )
            GlassTextAction(onClick = onClear, modifier = Modifier.weight(1f, fill = false)) {
                Text(stringResource(R.string.map_use_my_location), textAlign = TextAlign.Center)
            }
        }
    }

    @Composable private fun PinsMap(
        pinned: List<Check>,
        unpinned: Int,
        insets: PaddingValues,
        mapLayer: MapLayer,
        searching: Boolean,
        onSearch: () -> Unit,
    ) {
        val view = LocalView.current
        val archive = mapArchive.takeUnless { showRecenterOverview }
        val viewportKey = survey.project.id to archive?.name
        var layerPicker by remember { mutableStateOf(false) }
        var loaded by remember(archive, mapLayer) { mutableStateOf(false) }
        var timedOut by remember(archive, mapLayer) { mutableStateOf(false) }
        var retry by remember { mutableIntStateOf(0) }
        LaunchedEffect(archive, mapLayer, loaded, retry) {
            if (!loaded) {
                delay(8_000)
                timedOut = true
            }
        }
        key(archive, retry) {
            OfflineFieldMap(
                archive, mapLayer, pinned, pickedPoint, liveFix, cameraFix, following, recenterRequest,
                initialCamera = survey.viewports[viewportKey],
                onSaveCamera = { survey.viewports[viewportKey] = it },
                onClearPick = { pickedPoint = null },
                onSavedPoint = { check ->
                    if (!survey.busy && !survey.changingProject && !imageLoading) removalCandidate = check
                },
                onPan = ::pauseFollowingForPan,
                onPick = { latitude, longitude ->
                    if (!survey.busy && !survey.surveyStopped && survey.ready) {
                        mapPoint(latitude, longitude)?.let {
                            view.signalHaptic()
                            if (status == R.string.gps_ready || status == R.string.precise_off) status = 0
                            if (survey.status?.message == R.string.removed_check) survey.clearStatus()
                            pickedPoint = it
                            stopFollowing()
                        }
                    }
                },
                onLoaded = {
                    loaded = it
                    if (it) timedOut = false
                },
                modifier = Modifier.fillMaxSize(),
                drivingView = drivingView,
                northUp = northUp,
                northResetRequest = northResetRequest,
                searchTarget = mapSearchTarget,
                onSearchCentered = { mapSearchTarget = null },
                onRecentered = { request ->
                    if (request == recenterRequest) acknowledgedRecenterRequest = request
                },
            )
        }
        val shade = MaterialTheme.colorScheme.background
        Box(
            Modifier.fillMaxWidth().height(insets.calculateTopPadding())
                .background(Brush.verticalGradient(listOf(shade.copy(alpha = SignalMapAlpha.topShade), Color.Transparent))),
        )
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
            val compactMap = maxHeight < Dimens.touchTarget * 3 + Dimens.spaceS * 2 + Dimens.spaceL * 2
            // Same side inset as the dock and map buttons, so every bottom control shares one edge.
            LiveMapAttribution(Modifier.align(Alignment.BottomStart).padding(start = Dimens.spaceL))
            MapOverlays(pinned.size, unpinned, loaded, timedOut, compactMap && !searching, onRetry = {
                timedOut = false
                retry++
            })
            if (locationNotice != 0) {
                LaunchedEffect(recenterRequest, locationNotice, acknowledgedRecenterRequest) {
                    when {
                        locationNotice == R.string.gps_wait -> {
                            delay(15_000L)
                            locationNotice = R.string.osm_location_still_waiting
                        }

                        locationNotice == R.string.osm_location_still_waiting ||
                            locationNotice == R.string.osm_location_camera_unavailable -> Unit

                        acknowledgedRecenterRequest == recenterRequest -> {
                            delay(1_500L)
                            locationNotice = 0
                        }

                        else -> {
                            delay(8_000L)
                            locationNotice = R.string.osm_location_camera_unavailable
                        }
                    }
                }
                GlassPanel(Modifier.align(Alignment.TopCenter).padding(top = Dimens.primaryControl + Dimens.spaceL), overContent = true) {
                    Text(stringResource(locationNotice), Modifier.padding(Dimens.spaceM).semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            // The map tools form one slim rail capsule on the end edge, centered in the free map area
            // so it stays put whatever the dock shows.
            val searchButton: @Composable () -> Unit = {
                GlassIconButton(onClick = onSearch, enabled = !survey.busy && !survey.changingProject, framed = false) {
                    Icon(Icons.Outlined.Search, stringResource(R.string.search_map))
                }
            }
            val layersButton: @Composable () -> Unit = {
                Box {
                    GlassIconButton(onClick = { layerPicker = true }, framed = false) {
                        Icon(Icons.Outlined.Layers, stringResource(mapLayer.label))
                    }
                    GlassMenu(layerPicker, onDismiss = { layerPicker = false }) {
                        // Same look as the More menu: an icon on every item, a thin inset divider, a switch for on/off.
                        GlassToggleItem(stringResource(R.string.map_driving_view), Icons.Outlined.DirectionsCar, drivingView) {
                            drivingView = it
                            preferences.edit().putBoolean("driving-view", drivingView).apply()
                            layerPicker = false
                            followMe()
                        }
                        GlassMenuItem(stringResource(R.string.map_reset_north), Icons.Outlined.Explore) {
                            northUp = true
                            northResetRequest++
                            layerPicker = false
                        }
                        GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        MapLayer.entries.forEach { layer ->
                            GlassChoiceItem(stringResource(layer.label), mapLayer == layer, leading = { Icon(layer.icon, null) }) {
                                setPreferredMapLayer(layer)
                                layerPicker = false
                            }
                        }
                    }
                }
            }
            val recenterButton: @Composable () -> Unit = {
                RecenterMapButton(
                    following = following && mapPermission && systemLocation,
                    onFollow = ::followMe,
                    onUnfollow = ::stopFollowing,
                    framed = false,
                )
            }
            if (!searching) {
                if (compactMap) {
                    GlassPanel(
                        Modifier.align(Alignment.TopEnd).padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs)
                            .testTag("map-tools-rail"),
                        shape = GlassActionShape,
                        overContent = true,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            searchButton()
                            GlassVerticalDivider()
                            layersButton()
                            GlassVerticalDivider()
                            recenterButton()
                        }
                    }
                } else {
                    // One 48dp-wide button column: the dividers fill this width instead of the whole map.
                    GlassPanel(
                        Modifier.align(Alignment.CenterEnd).padding(end = Dimens.spaceL)
                            .width(Dimens.touchTarget)
                            .testTag("map-tools-rail"),
                        shape = GlassActionShape,
                        overContent = true,
                    ) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            searchButton()
                            GlassDivider(Modifier.padding(horizontal = Dimens.spaceS))
                            layersButton()
                            GlassDivider(Modifier.padding(horizontal = Dimens.spaceS))
                            recenterButton()
                        }
                    }
                }
            }
        }
    }

    @Composable private fun MapOverlays(pinnedCount: Int, unpinned: Int, mapLoaded: Boolean, loadingTimedOut: Boolean, compactMap: Boolean, onRetry: () -> Unit) {
        if (!mapLoaded) {
            Box(Modifier.fillMaxSize().padding(Dimens.spaceL), contentAlignment = Alignment.TopCenter) {
                if (loadingTimedOut) {
                    MapRecovery(onRetry = onRetry, onHistory = { showSavedChecks = true })
                } else {
                    MapLoadingNotice()
                }
            }
        }
        if (mapLoaded && (unpinned > 0 || survey.hasOlderPins)) {
            val endPadding = if (compactMap) Dimens.touchTarget * 3 + Dimens.spaceL + Dimens.spaceS * 2 else Dimens.spaceM
            Box(Modifier.fillMaxSize().padding(start = Dimens.spaceM, end = endPadding), contentAlignment = Alignment.TopStart) {
                GlassPanel(shape = GlassControlShape, overContent = true) {
                    Column(Modifier.padding(Dimens.spaceM)) {
                        if (survey.hasOlderPins) {
                            Text(
                                stringResource(R.string.map_recent_pins, pinnedCount),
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
    }
}

@Composable
internal fun SurveyBottomBar(offlineMaps: (@Composable () -> Unit)?, modifier: Modifier = Modifier, checkDock: @Composable () -> Unit) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    BoxWithConstraints(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
    ) {
        if (offlineMaps != null && maxWidth >= Dimens.expandedBreakpoint && maxWidth > screenHeight) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f).padding(bottom = Dimens.spaceS)) { offlineMaps() }
                Box(Modifier.weight(1f)) { checkDock() }
            }
        } else {
            Column {
                offlineMaps?.invoke()
                checkDock()
            }
        }
    }
}

@Composable
internal fun RemoveCheckDialog(check: Check, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    GlassDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.remove_check)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                Text(stringResource(check.result.label), style = MaterialTheme.typography.titleMedium)
                Text(DateFormat.getDateTimeInstance().format(Date(check.checkedAtMs)))
                check.fix?.let { Text(stringResource(R.string.image_coordinates, it.latitude, it.longitude)) }
                check.measurementLabels(LocalContext.current).forEach { Text(it) }
                Text(stringResource(R.string.remove_check_warning))
            }
        },
        confirmButton = {
            // The app's own buttons, the same pair as the Log check dialog; Delete keeps the warning color.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                GlassOutlinedAction(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                GlassAction(onClick = onConfirm, modifier = Modifier.weight(1f).testTag("confirm-remove")) {
                    Text(stringResource(R.string.remove_check), color = MaterialTheme.colorScheme.error, maxLines = 1)
                }
            }
        },
    )
}

@Composable
internal fun OfflineMapsBar(
    onOpen: () -> Unit,
    status: String? = null,
    shortcutLabel: String? = null,
    progress: Int? = null,
    downloadingRegion: String? = null,
    onShortcut: () -> Unit = {},
) {
    GlassPanel(Modifier.padding(horizontal = Dimens.spaceL), overContent = true) {
        if (shortcutLabel != null) {
            GlassAction(
                onClick = onShortcut,
                modifier = Modifier.testTag("offline-map-shortcut"),
                height = Dimens.touchTarget,
            ) { Text(shortcutLabel) }
        } else {
            Row(
                modifier = Modifier.heightIn(min = Dimens.touchTarget).testTag("offline-maps")
                    .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            ) {
                if (progress == null) {
                    Icon(Icons.Outlined.Map, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                } else {
                    DownloadRing(progress)
                }
                Column(Modifier.weight(1f, fill = progress != null), horizontalAlignment = Alignment.Start) {
                    Text(downloadingRegion ?: stringResource(R.string.osm_offline_maps), style = MaterialTheme.typography.labelLarge)
                    if (status != null) {
                        Text(
                            status,
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (progress == null) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (progress != null && progress > 0) {
                    val locale = LocalConfiguration.current.locales[0]
                    val format = remember(locale) { java.text.NumberFormat.getPercentInstance(locale) }
                    Text(format.format(progress / 100.0), style = MaterialTheme.typography.titleMedium)
                }
                GlassRowArrow(Icons.Outlined.KeyboardArrowDown)
            }
        }
    }
}

@Composable
internal fun RecenterMapButton(following: Boolean, onFollow: () -> Unit, onUnfollow: () -> Unit, framed: Boolean = true) {
    GlassIconButton(onClick = if (following) onUnfollow else onFollow, modifier = Modifier.testTag("follow-me"), overContent = true, framed = framed) {
        Icon(
            if (following) Icons.Outlined.MyLocation else Icons.Outlined.LocationSearching,
            stringResource(if (following) R.string.map_stop_following else R.string.map_recenter),
            tint = if (following) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}
