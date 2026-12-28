package com.tarif.pathmeter.core.navigation

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tarif.pathmeter.core.di.AppContainer
import com.tarif.pathmeter.core.theme.PathMeterTheme
import com.tarif.pathmeter.core.ui.components.PathMeterBottomBar
import com.tarif.pathmeter.core.ui.components.PathMeterNavRail
import com.tarif.pathmeter.feature.secondary.GpsInfoScreen
import com.tarif.pathmeter.feature.secondary.GpsInfoViewModel
import com.tarif.pathmeter.feature.secondary.HistoryScreen
import com.tarif.pathmeter.feature.secondary.HistoryViewModel
import com.tarif.pathmeter.feature.secondary.OfflineMapsScreen
import com.tarif.pathmeter.feature.secondary.OfflineMapsViewModel
import com.tarif.pathmeter.feature.secondary.SettingsScreen
import com.tarif.pathmeter.feature.secondary.SettingsViewModel
import com.tarif.pathmeter.feature.secondary.StatisticsScreen
import com.tarif.pathmeter.feature.secondary.StatisticsViewModel
import com.tarif.pathmeter.feature.speed.SpeedScreen
import com.tarif.pathmeter.feature.speed.SpeedViewModel
import com.tarif.pathmeter.feature.track.TrackScreen
import com.tarif.pathmeter.feature.track.TrackViewModel
import kotlinx.coroutines.launch

@Composable
fun PathMeterApp(appContainer: AppContainer) {
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            appContainer.settingsRepository,
            appContainer.telemetryRepository,
        ),
    )
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()

    // Coordinate foreground/background state with TelemetryRepository (keeps GPS alive during active Phase 4 recording).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, appContainer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> appContainer.telemetryRepository.onForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> appContainer.telemetryRepository.onForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Apply real keep-screen-on window flag when toggled in Settings
    val view = LocalView.current
    DisposableEffect(settings.keepScreenAlwaysOn, view) {
        val window = (view.context as? Activity)?.window
        if (settings.keepScreenAlwaysOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    PathMeterTheme(pureAmoled = settings.pureAmoledDarkTheme) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val isTopLevelTab = MainTabDestination.entries.any { it.route == currentRoute }
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        val navigateToTab: (MainTabDestination) -> Unit = { dest ->
            navController.navigate(dest.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail && isTopLevelTab) {
                        PathMeterBottomBar(
                            currentRoute = currentRoute,
                            onSelectDestination = navigateToTab,
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavRail && isTopLevelTab) {
                        PathMeterNavRail(
                            currentRoute = currentRoute,
                            onSelectDestination = navigateToTab,
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = PathMeterRoutes.SPEED,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        composable(PathMeterRoutes.SPEED) {
                            val vm: SpeedViewModel = viewModel(
                                factory = SpeedViewModel.Factory(
                                    appContainer.settingsRepository,
                                    appContainer.telemetryRepository,
                                ),
                            )
                            val uiState by vm.uiState.collectAsStateWithLifecycle()
                            SpeedScreen(
                                uiState = uiState,
                                onSelectMode = vm::selectMode,
                                onSelectUnit = vm::selectUnit,
                                onOpenGpsInfo = { navController.navigate(PathMeterRoutes.GPS_INFO) },
                                onRefreshCapabilities = vm::refreshCapabilities,
                                onResetStats = vm::resetSessionStats,
                            )
                        }

                        composable(PathMeterRoutes.TRACK) {
                            val vm: TrackViewModel = viewModel(
                                factory = TrackViewModel.Factory(
                                    appContainer.settingsRepository,
                                    appContainer.telemetryRepository,
                                    appContainer.offlineMapRepository,
                                ),
                            )
                            val uiState by vm.uiState.collectAsStateWithLifecycle()
                            TrackScreen(
                                uiState = uiState,
                                onSelectMapLayer = vm::setMapLayerMode,
                                onOpenGpsInfo = { navController.navigate(PathMeterRoutes.GPS_INFO) },
                                onOpenOfflineMaps = { navigateToTab(MainTabDestination.OFFLINE_MAPS) },
                                onStartTracking = vm::startTracking,
                                onPauseTracking = vm::pauseTracking,
                                onResumeTracking = vm::resumeTracking,
                                onStopTracking = vm::stopTracking,
                                onClearTrack = vm::clearTrack,
                                onControlNotice = { msg ->
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                            )
                        }

                        composable(PathMeterRoutes.STATISTICS) {
                            val vm: StatisticsViewModel = viewModel(
                                factory = StatisticsViewModel.Factory(
                                    appContainer.settingsRepository,
                                    appContainer.tripRepository,
                                ),
                            )
                            val uiState by vm.uiState.collectAsStateWithLifecycle()
                            StatisticsScreen(uiState = uiState)
                        }

                        composable(PathMeterRoutes.HISTORY) {
                            val vm: HistoryViewModel = viewModel(
                                factory = HistoryViewModel.Factory(
                                    appContainer.settingsRepository,
                                    appContainer.tripRepository,
                                ),
                            )
                            val uiState by vm.uiState.collectAsStateWithLifecycle()
                            HistoryScreen(
                                uiState = uiState,
                                onSelectDateFilter = vm::setDateFilter,
                                onSelectModeFilter = vm::setModeFilter,
                                onSelectTrip = vm::selectTrip,
                                onDismissTripDetail = vm::dismissTripDetail,
                                onRenameTrip = vm::renameTrip,
                                onDeleteTrip = vm::deleteTrip,
                                onBuildGpxForSelected = vm::buildGpxForSelected,
                                onExportNotice = { msg ->
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                            )
                        }

                        composable(PathMeterRoutes.OFFLINE_MAPS) {
                            val vm: OfflineMapsViewModel = viewModel(
                                factory = OfflineMapsViewModel.Factory(appContainer.offlineMapRepository),
                            )
                            val uiState by vm.uiState.collectAsStateWithLifecycle()
                            OfflineMapsScreen(
                                uiState = uiState,
                                onImportPack = vm::importPack,
                                onSelectPack = vm::selectPack,
                                onDeletePack = vm::deletePack,
                                onOpenTrackMap = { navigateToTab(MainTabDestination.TRACK) },
                                onNotice = { msg ->
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                            )
                        }

                        composable(PathMeterRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                onSetSpeedUnit = settingsViewModel::setSpeedUnit,
                                onSetDefaultMode = settingsViewModel::setDefaultMode,
                                onSetSpeedLimitKmh = settingsViewModel::setSpeedLimitKmh,
                                onSetSoundAlert = settingsViewModel::setSoundAlertEnabled,
                                onSetVibrationAlert = settingsViewModel::setVibrationAlertEnabled,
                                onSetVoiceAlert = settingsViewModel::setVoiceAnnouncementEnabled,
                                onSetSignalLostAlert = settingsViewModel::setSignalLostAlertEnabled,
                                onSetPureAmoled = settingsViewModel::setPureAmoledDarkTheme,
                                onSetKeepScreenOn = settingsViewModel::setKeepScreenAlwaysOn,
                                onSetGpsProfile = settingsViewModel::setGpsUpdateProfile,
                                onSetGpxAccuracy = settingsViewModel::setIncludeAccuracyInGpx,
                                onOpenOfflineMaps = { navigateToTab(MainTabDestination.OFFLINE_MAPS) },
                            )
                        }

                        composable(PathMeterRoutes.GPS_INFO) {
                            val vm: GpsInfoViewModel = viewModel(
                                factory = GpsInfoViewModel.Factory(appContainer.telemetryRepository),
                            )
                            val telemetry by vm.telemetry.collectAsStateWithLifecycle()
                            GpsInfoScreen(
                                telemetry = telemetry,
                                onBack = { navController.popBackStack() },
                                onRefresh = vm::refresh,
                            )
                        }
                    }
                }
            }
        }
    }
}
