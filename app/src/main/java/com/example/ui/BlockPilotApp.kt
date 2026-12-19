package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveAssistScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.BlockPilotViewModel

object Routes {
    const val ROUTE_LIVE = "live_assist"
    const val ROUTE_HISTORY = "analysis_history"
    const val ROUTE_SETTINGS = "settings"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val navTabs = listOf(
    NavTab(
        route = Routes.ROUTE_LIVE,
        labelRes = R.string.nav_live,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_tab_live",
    ),
    NavTab(
        route = Routes.ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_tab_history",
    ),
    NavTab(
        route = Routes.ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
)

@Composable
fun BlockPilotApp(viewModel: BlockPilotViewModel) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val captureState by viewModel.captureState.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val promptText by viewModel.promptText.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val historySearch by viewModel.historySearchQuery.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val selectedHistoryId by viewModel.selectedHistoryId.collectAsStateWithLifecycle()
    val keyTestState by viewModel.keyTestState.collectAsStateWithLifecycle()

    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var pendingStartShareAfterPermission by remember { mutableStateOf(false) }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onMediaProjectionResult(context, result.resultCode, result.data)
    }

    fun launchMediaProjectionPicker() {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsGranted = granted
        if (pendingStartShareAfterPermission) {
            pendingStartShareAfterPermission = false
            launchMediaProjectionPicker()
        } else if (!granted) {
            viewModel.showToast("Notification permission denied. Live share controls won't appear in the shade.")
        }
    }

    fun requestStartScreenShare() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
            pendingStartShareAfterPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchMediaProjectionPicker()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.loadPickedScreenshot(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.ROUTE_LIVE

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val copyCodeAction: (String) -> Unit = { code ->
        clipboardManager.setText(AnnotatedString(code))
        viewModel.showToast("Copied to clipboard.")
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets(0)),
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.ROUTE_LIVE,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(Routes.ROUTE_LIVE) {
                        LiveAssistScreen(
                            settings = settings,
                            captureState = captureState,
                            analysisState = analysisState,
                            promptText = promptText,
                            onPromptChange = viewModel::updatePrompt,
                            onStartScreenShare = { requestStartScreenShare() },
                            onTogglePause = { viewModel.togglePauseCapture(context) },
                            onStopScreenShare = { viewModel.stopCapture(context) },
                            onPickScreenshot = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onAnalyzeNow = { viewModel.analyzeCurrentFrame(it) },
                            onClearPreview = viewModel::clearPreviewFrame,
                            onDismissCaptureError = viewModel::dismissCaptureError,
                            onToggleAutoAnalyze = viewModel::setAutoAnalyze,
                            onOpenSettings = { navigateToTab(Routes.ROUTE_SETTINGS) },
                            onCopyCode = copyCodeAction,
                        )
                    }

                    composable(Routes.ROUTE_HISTORY) {
                        HistoryScreen(
                            entries = historyEntries,
                            searchQuery = historySearch,
                            activeFilter = historyFilter,
                            selectedEntryId = selectedHistoryId,
                            onSearchChange = viewModel::updateHistorySearch,
                            onFilterChange = viewModel::updateHistoryFilter,
                            onSelectEntry = viewModel::selectHistoryEntry,
                            parseResult = viewModel::parseHistoryResult,
                            loadThumbnail = viewModel::loadHistoryThumbnail,
                            onInspectInLive = { entry ->
                                viewModel.inspectHistoryInLive(entry) {
                                    navigateToTab(Routes.ROUTE_LIVE)
                                }
                            },
                            onDeleteEntry = viewModel::deleteHistoryEntry,
                            onCopyCode = copyCodeAction,
                        )
                    }

                    composable(Routes.ROUTE_SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            keyTestState = keyTestState,
                            notificationsGranted = notificationsGranted,
                            onSaveApiKey = viewModel::saveApiKey,
                            onTestApiKey = viewModel::testApiKey,
                            onRemoveApiKey = viewModel::removeApiKey,
                            onSelectModel = viewModel::setModel,
                            onSelectPlatform = viewModel::setBlockPlatform,
                            onIntervalChange = viewModel::setCaptureInterval,
                            onQualityChange = viewModel::setCaptureQuality,
                            onSkipUnchangedChange = viewModel::setSkipUnchangedFrames,
                            onSaveHistoryChange = viewModel::setSaveHistory,
                            onClearHistory = viewModel::clearAllHistory,
                            onThemeModeChange = viewModel::setThemeMode,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onShowMessage = viewModel::showToast,
                        )
                    }
                }
            }
        }
    }
}
