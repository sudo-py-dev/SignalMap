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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationSearching
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.PlayArrow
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationManagerCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

private const val LIVE_FIX_INTERVAL_MS = 500L
private const val DRIVING_BROWSE_TIMEOUT_MS = 8_000L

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
    private var liveFix by mutableStateOf<GpsFix?>(null)
    private var cameraFix by mutableStateOf<GpsFix?>(null)
    private var following by mutableStateOf(true)
    private var resumeAfterPan by mutableStateOf(false)
    private var panRevision by mutableIntStateOf(0)
    private var northUp by mutableStateOf(false)
    private var northResetRequest by mutableIntStateOf(0)
    private var removalCandidate by mutableStateOf<Check?>(null)
    private var layerOverride by mutableStateOf<MapLayer?>(null)
    private var preferredLayer by mutableStateOf<MapLayer?>(null)
    private var showRecenterOverview by mutableStateOf(false)
    private var recenterRequest by mutableIntStateOf(0)
    private var drivingView by mutableStateOf(false)
    private var locationRetry by mutableIntStateOf(0)
    private var locationNotice by mutableIntStateOf(0)
    private var pendingRecenterFix by mutableStateOf(false)
    private var acknowledgedRecenterRequest by mutableIntStateOf(0)
    private var packSheet by mutableStateOf(false)
    private var packDownloadingId by mutableStateOf<String?>(null)
    private var packProgress by mutableIntStateOf(0)
    private var packFailedId by mutableStateOf<String?>(null)
    private var mapArchive by mutableStateOf<java.io.File?>(null)
    private val mapPackDirectory get() = java.io.File(filesDir, "offline-maps")
    private var pickedPoint by mutableStateOf<GpsFix?>(null)
    private var imageLoading by mutableStateOf(false)
    private var sharing by mutableStateOf(false)
    private var imageRows by mutableStateOf<List<Check>?>(null)
    private var imageSaveFailed by mutableStateOf(false)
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
        if (uri == null) {
            survey.pendingImage = null
            return@registerForActivityResult
        }
        if (bitmap == null) {
            if (imageRows != null) imageSaveFailed = true else showStatus(R.string.image_error)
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
            survey.pendingImage = null
            if (saved) {
                imageRows = null
                showStatus(R.string.image_saved)
            } else {
                imageSaveFailed = true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selectedRegion = preferences.getString("offline-map-region", "israel-north")
        preferredLayer = preferences.getString("map-layer", null)?.let(MapLayer::fromId)
        mapArchive = restoreOfflineRegion(mapPackDirectory, selectedRegion)
        theme = ThemeChoice.entries.firstOrNull { it.name == preferences.getString("theme", null) } ?: ThemeChoice.SYSTEM
        settings = savedInstanceState?.getBoolean("settings") ?: false
        options = savedInstanceState?.getBoolean("check_sheet_open") ?: false
        showSavedChecks = savedInstanceState?.getBoolean("saved_checks_open") ?: false
        projectPickerOpen = savedInstanceState?.getBoolean("project_picker_open") ?: false
        pendingCsvProject = savedInstanceState?.getLong("csv_project", 0L)?.takeUnless { it == 0L }
        savedInstanceState?.getDoubleArray("picked_point")?.takeIf { it.size == 2 }?.let { pickedPoint = mapPoint(it[0], it[1]) }
        following = savedInstanceState?.getBoolean("following") ?: true
        resumeAfterPan = savedInstanceState?.getBoolean("resume_after_pan") ?: false
        northUp = savedInstanceState?.getBoolean("north_up") ?: false
        drivingView = preferences.getBoolean("driving-view", false)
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
            val defaultLayer = preferredLayer ?: if (dark) MapLayer.DARK else MapLayer.STREET
            SignalMapTheme(dark) {
                val rowsForImage = imageRows
                if (rowsForImage != null) {
                    SurveyImagePreview(rowsForImage, layerOverride ?: defaultLayer)
                } else if (settings) {
                    SettingsScreen(
                        defaultMapLayer = preferredLayer,
                        onMapLayer = {
                            layerOverride = null
                            preferredLayer = it
                            preferences.edit().putString("map-layer", it?.id).apply()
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
                            layerOverride = null
                            preferences.edit().putString("theme", it.name).apply()
                        },
                        onLanguage = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.tag)) },
                    )
                } else {
                    SurveyScreen(layerOverride ?: defaultLayer)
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
        packFailedId = null
        preferences.edit().putString("offline-map-region", mapRegionFor(archive)?.id).apply()
    }

    private fun downloadMapPack(region: MapRegion) {
        if (packDownloadingId != null) return
        packProgress = 0
        packDownloadingId = region.id
        packFailedId = null
        lifecycleScope.launch {
            try {
                val archive = withContext(Dispatchers.IO) {
                    downloadOfflineMapPack(mapPackDirectory, region.download) { packProgress = it }
                }
                activateMapPack(archive)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                packFailedId = region.id
            } finally {
                packDownloadingId = null
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("settings", settings)
        outState.putBoolean("check_sheet_open", options)
        outState.putBoolean("saved_checks_open", showSavedChecks)
        outState.putBoolean("project_picker_open", projectPickerOpen)
        outState.putLong("survey_project", survey.project.id)
        pendingCsvProject?.let { outState.putLong("csv_project", it) }
        pickedPoint?.let { outState.putDoubleArray("picked_point", doubleArrayOf(it.latitude, it.longitude)) }
        outState.putBoolean("following", following)
        outState.putBoolean("resume_after_pan", resumeAfterPan)
        outState.putBoolean("north_up", northUp)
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

    private fun log(result: Result, rawRssi: Int?, longRange: Boolean) {
        if (survey.busy || !survey.ready || survey.changingProject || survey.surveyStopped) return
        options = false
        status = 0
        survey.log(result, rawRssi, longRange, picked = pickedPoint, recent = liveFix)
        pickedPoint = null
    }

    private fun acknowledgeSavedCheck() {
        if (!mapForeground) return
        window.decorView.signalHaptic(SignalHaptic.Confirm)
    }

    private fun shareSurvey(format: ShareFormat, layer: MapLayer, preview: Bitmap? = null) {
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
                            withContext(Dispatchers.Default) {
                                renderSurveyImage(this@MainActivity, rows, ImageLayers(grid = archive == null), map)
                            }
                        }
                        withContext(Dispatchers.IO) { sharePng(image) }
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
        imageSaveFailed = false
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
    private fun SurveyScreen(mapLayer: MapLayer) {
        val view = LocalView.current
        var menu by remember { mutableStateOf(false) }
        val busy = survey.busy
        val ready = survey.ready
        val changingProject = survey.changingProject
        val stopped = survey.surveyStopped
        val rows = survey.history
        BackHandler(enabled = showSavedChecks) { showSavedChecks = false }
        val liveRows = survey.session?.let { survey.sessionCount }
        val mapVisible = !showSavedChecks
        LaunchedEffect(survey.project.id) {
            status = 0
            pickedPoint = null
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
                GlassToolbar(title = {
                    ProjectPickerButton(
                        label = if (ready) survey.project.label() else stringResource(R.string.app_name),
                        ready = ready,
                        enabled = ready && !busy && !changingProject && !imageLoading,
                        overContent = mapVisible,
                    ) {
                        survey.clearProjectError()
                        projectPickerOpen = true
                    }
                }, actions = {
                    GlassIconButton(
                        onClick = { showSavedChecks = !showSavedChecks },
                        enabled = !busy && !changingProject,
                        overContent = mapVisible,
                    ) {
                        Icon(
                            if (showSavedChecks) Icons.Outlined.Map else Icons.AutoMirrored.Outlined.List,
                            stringResource(if (showSavedChecks) R.string.return_to_map else R.string.saved_checks),
                        )
                    }
                    GlassIconButton(onClick = { menu = true }, enabled = !busy && !changingProject, overContent = mapVisible) {
                        Icon(Icons.Outlined.MoreVert, stringResource(R.string.more))
                    }
                })
            },
            bottomBar = {
                val offlineMaps: @Composable () -> Unit = {
                    val visibleRegion = mapRegionFor(mapArchive).takeUnless { showRecenterOverview }
                    val suggestion = if (mapPermission && systemLocation) {
                        suggestedOfflineRegion(cameraFix, visibleRegion, SystemClock.elapsedRealtime())
                    } else {
                        null
                    }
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
                    GlassPanel(
                        Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceS),
                        overContent = mapVisible,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(Dimens.spaceM), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                            val picked = pickedPoint
                            if (mapVisible && picked != null && !busy && !stopped) {
                                PickedPointRow(onClear = {
                                    pickedPoint = null
                                    following = true
                                    recenterRequest++
                                })
                            }
                            run {
                                val notice = survey.status
                                val line = when {
                                    busy && notice != null -> stringResource(notice.message)
                                    !ready && notice != null -> stringResource(notice.message)
                                    changingProject -> stringResource(R.string.project_opening)
                                    imageLoading || sharing -> stringResource(R.string.loading)
                                    stopped -> stringResource(R.string.survey_ended)
                                    status != 0 -> stringResource(status)
                                    notice?.result != null -> stringResource(notice.message, stringResource(notice.result.label))
                                    notice != null -> stringResource(notice.message)
                                    !ready -> stringResource(R.string.loading)
                                    liveRows != null -> pluralStringResource(R.plurals.survey_checks, liveRows, liveRows)
                                    mapVisible -> stringResource(R.string.map_tap_hint)
                                    else -> stringResource(R.string.instruction)
                                }
                                Text(
                                    line,
                                    Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                                    textAlign = TextAlign.Center,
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
                                            survey.deleting -> R.string.removing_check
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
                SurveyBottomBar(offlineMaps = offlineMaps.takeIf { mapVisible }, checkDock = checkDock)
            },
        ) { insets ->
            if (mapVisible) {
                key(survey.project.id) { PinsMap(survey.pins, survey.unpinned, insets, mapLayer) }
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
        if (menu) {
            MoreSheet(
                locationNeeded = !mapPermission || !systemLocation,
                surveyCanEnd = ready && survey.session != null,
                imageAvailable = survey.pins.isNotEmpty() && !imageLoading,
                csvAvailable = rows.isNotEmpty() && pendingCsvProject == null,
                onDismiss = { menu = false },
                onSettings = { settings = true },
                onLocation = { showLocationIntro = true },
                onEndSurvey = {
                    status = 0
                    survey.endSurvey()
                },
                onImage = ::openImagePreview,
                onShare = { shareSurvey(it, mapLayer) },
                sharing = sharing,
                onCsv = {
                    if (pendingCsvProject == null) {
                        pendingCsvProject = survey.project.id
                        export.launch("SignalMap-checks.csv")
                    }
                },
            )
        }
        if (projectPickerOpen) ProjectSheet(survey, onDismiss = { projectPickerOpen = false })
        if (options) CheckSheet()
        removalCandidate?.let { check ->
            RemoveCheckDialog(check, onDismiss = { removalCandidate = null }) {
                removalCandidate = null
                status = 0
                survey.removeCheck(check)
            }
        }
    }

    @Composable
    private fun SurveyImagePreview(rows: List<Check>, mapLayer: MapLayer) {
        ImageExportScreen(
            rows,
            { imageRows = null },
            archive = mapArchive,
            mapLayer = mapLayer,
            sharing = sharing,
            saving = survey.pendingImage != null,
            saveFailed = imageSaveFailed,
            onShare = { shareSurvey(ShareFormat.PNG, mapLayer, it) },
        ) { bitmap ->
            if (survey.pendingImage == null) {
                imageSaveFailed = false
                survey.pendingImage = bitmap
                try {
                    exportImage.launch("SignalMap-survey.png")
                } catch (_: ActivityNotFoundException) {
                    survey.pendingImage = null
                    imageSaveFailed = true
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
        var longRange by rememberSaveable { mutableStateOf(false) }
        var rssi by rememberSaveable { mutableStateOf("") }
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
                        onValueChange = {
                            // Bound saved state without turning oversized input into a valid reading.
                            rssi = if (it.length <= 64) it else it.take(64) + "…"
                        },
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
                            check.signalLabel(LocalContext.current)?.let { Text(it) }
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
        Row(
            Modifier.fillMaxWidth().testTag("picked-point"),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.PinDrop, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.map_point_picked),
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall,
            )
            GlassTextAction(onClick = onClear) { Text(stringResource(R.string.map_use_my_location)) }
        }
    }

    @Composable private fun PinsMap(pinned: List<Check>, unpinned: Int, insets: PaddingValues, mapLayer: MapLayer) {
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
                onRecentered = { request ->
                    if (request == recenterRequest) acknowledgedRecenterRequest = request
                },
            )
        }
        val shade = MaterialTheme.colorScheme.background
        Box(
            Modifier.fillMaxWidth().height(insets.calculateTopPadding())
                .background(Brush.verticalGradient(listOf(shade.copy(alpha = 0.88f), Color.Transparent))),
        )
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
            val compactMap = maxHeight < Dimens.touchTarget * 3
            LiveMapAttribution(Modifier.align(Alignment.BottomStart).padding(start = Dimens.spaceM))
            MapOverlays(pinned.size, unpinned, loaded, timedOut, compactMap, onRetry = {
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
            val recenter: @Composable () -> Unit = {
                RecenterMapButton(
                    following = following && mapPermission && systemLocation,
                    onFollow = ::followMe,
                    onUnfollow = ::stopFollowing,
                )
            }
            Row(
                Modifier.align(Alignment.TopEnd).padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            ) {
                if (compactMap) recenter()
                GlassIconButton(onClick = {
                    northUp = true
                    northResetRequest++
                }, overContent = true) {
                    Icon(Icons.Outlined.Explore, stringResource(R.string.map_reset_north))
                }
                Box {
                    GlassIconButton(onClick = { layerPicker = true }, overContent = true) {
                        Icon(Icons.Outlined.Layers, stringResource(mapLayer.label))
                    }
                    GlassMenu(layerPicker, onDismiss = { layerPicker = false }) {
                        GlassChoiceItem(stringResource(R.string.map_driving_view), drivingView) {
                            drivingView = !drivingView
                            preferences.edit().putBoolean("driving-view", drivingView).apply()
                            layerPicker = false
                            followMe()
                        }
                        HorizontalDivider()
                        MapLayer.entries.forEach { layer ->
                            GlassChoiceItem(stringResource(layer.label), mapLayer == layer) {
                                layerOverride = layer
                                layerPicker = false
                            }
                        }
                    }
                }
            }
            if (!compactMap) {
                Box(Modifier.align(Alignment.BottomEnd).padding(Dimens.spaceL)) { recenter() }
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
            val buttonCount = if (compactMap) 3 else 2
            val endPadding = Dimens.touchTarget * buttonCount + Dimens.spaceL + Dimens.spaceS * (buttonCount - 1)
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
internal fun SurveyBottomBar(offlineMaps: (@Composable () -> Unit)?, checkDock: @Composable () -> Unit) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    BoxWithConstraints(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
    ) {
        if (offlineMaps != null && maxWidth >= 600.dp && maxWidth > screenHeight) {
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
                check.signalLabel(LocalContext.current)?.let { Text(it) }
                Text(stringResource(R.string.remove_check_warning))
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm-remove")) {
                    Text(stringResource(R.string.remove_check), color = MaterialTheme.colorScheme.error)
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
    GlassPanel(Modifier.padding(horizontal = Dimens.spaceM), overContent = true) {
        Column {
            if (shortcutLabel != null) {
                GlassAction(
                    onClick = onShortcut,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget).testTag("offline-map-shortcut"),
                ) { Text(shortcutLabel) }
            }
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
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
            }
        }
    }
}

@Composable
private fun DownloadRing(percent: Int) {
    val fraction = animateFloatAsState(percent / 100f, tween(220), label = "Area download")
    val color = MaterialTheme.colorScheme.tertiary
    Box(Modifier.size(Dimens.spaceXxl).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (percent == 0) {
            CircularProgressIndicator(Modifier.fillMaxSize(), color = color, strokeWidth = Dimens.progressStroke)
        } else {
            CircularProgressIndicator(
                progress = { fraction.value },
                modifier = Modifier.fillMaxSize(),
                color = color,
                trackColor = color.copy(alpha = 0.18f),
                strokeWidth = Dimens.progressStroke,
            )
        }
        Icon(Icons.Outlined.ArrowDownward, null, Modifier.size(Dimens.inlineProgress), tint = color)
    }
}

@Composable
internal fun RecenterMapButton(following: Boolean, onFollow: () -> Unit, onUnfollow: () -> Unit) {
    GlassIconButton(onClick = if (following) onUnfollow else onFollow, modifier = Modifier.testTag("follow-me"), overContent = true) {
        Icon(
            if (following) Icons.Outlined.MyLocation else Icons.Outlined.LocationSearching,
            stringResource(if (following) R.string.map_stop_following else R.string.map_recenter),
            tint = if (following) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}
