package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.domain.model.ConsoleSystem
import com.example.ui.components.ApkadeTopBar
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.openTelegramChannel
import com.example.ui.screens.BuildHistoryScreen
import com.example.ui.screens.BuildTabScreen
import com.example.ui.screens.ControlsEditorScreen
import com.example.ui.screens.GameTabScreen
import com.example.ui.screens.GraphicsTabScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LicensesScreen
import com.example.ui.screens.SavesBackupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SigningKeysScreen
import com.example.ui.state.ApkadeViewModel
import com.example.ui.state.UiEvent
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeViolet
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

sealed interface ApkadeRoute {
    @Serializable data object Game : ApkadeRoute
    @Serializable data object Controls : ApkadeRoute
    @Serializable data object Graphics : ApkadeRoute
    @Serializable data object Build : ApkadeRoute
    @Serializable data object Settings : ApkadeRoute
    @Serializable data object Library : ApkadeRoute
    @Serializable data object History : ApkadeRoute
    @Serializable data object Keys : ApkadeRoute
    @Serializable data object Saves : ApkadeRoute
    @Serializable data object Licenses : ApkadeRoute
}

private data class TopNavItem(
    val route: ApkadeRoute,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val topNavItems = listOf(
    TopNavItem(ApkadeRoute.Game, R.string.nav_game, Icons.Rounded.SportsEsports, Icons.Outlined.SportsEsports, "nav_game"),
    TopNavItem(ApkadeRoute.Controls, R.string.nav_controls, Icons.Rounded.Gamepad, Icons.Outlined.Gamepad, "nav_controls"),
    TopNavItem(ApkadeRoute.Graphics, R.string.nav_graphics, Icons.Rounded.DisplaySettings, Icons.Outlined.DisplaySettings, "nav_graphics"),
    TopNavItem(ApkadeRoute.Build, R.string.nav_build, Icons.Rounded.Download, Icons.Outlined.Download, "nav_build"),
    TopNavItem(ApkadeRoute.Settings, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
)

@Composable
fun ApkadeApp(viewModel: ApkadeViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val allGames by viewModel.allGames.collectAsStateWithLifecycle()
    val filteredGames by viewModel.filteredGames.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.favoritesOnly.collectAsStateWithLifecycle()
    val bundleStatus by viewModel.bundleStatus.collectAsStateWithLifecycle()
    val hardwareProfile by viewModel.hardwareProfile.collectAsStateWithLifecycle()
    val installedPackages by viewModel.installedPackages.collectAsStateWithLifecycle()
    val buildRecords by viewModel.buildRecords.collectAsStateWithLifecycle()
    val managedKeys by viewModel.managedKeys.collectAsStateWithLifecycle()
    val biosFilesBySystem by viewModel.biosFilesBySystem.collectAsStateWithLifecycle()
    val converter by viewModel.converter.collectAsStateWithLifecycle()
    val controlsEditor by viewModel.controlsEditor.collectAsStateWithLifecycle()

    // Zero-permission SAF & Photo Picker launchers
    val romPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.importGameUris(uris)
    }
    val biosPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val sys = viewModel.converter.value.selectedSystem
        if (uri != null && sys != null) viewModel.importBiosForSystem(sys, uri)
    }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.pickCustomIcon(uri)
    }
    val exportApkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) viewModel.completeExportApk(uri)
    }
    val exportProfilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportProfiles(uri)
    }
    val importProfilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importProfiles(uri)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.SnackbarRes -> {
                    val msg = if (event.arg != null) {
                        val intArg = event.arg.toIntOrNull()
                        if (intArg != null) context.getString(event.resId, intArg)
                        else context.getString(event.resId, event.arg)
                    } else {
                        context.getString(event.resId)
                    }
                    snackbarHostState.showSnackbar(msg)
                }
                is UiEvent.SnackbarText -> snackbarHostState.showSnackbar(event.text)
                UiEvent.RequestInstallPermission -> {
                    snackbarHostState.showSnackbar(context.getString(R.string.install_permission_needed))
                    runCatching {
                        context.startActivity(viewModel.apkInstaller.buildManageUnknownSourcesIntent())
                    }
                }
            }
        }
    }

    fun navigateTop(route: ApkadeRoute) {
        if (route == ApkadeRoute.Build) viewModel.refreshStorageCheck()
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun shareApk(apkPath: String, title: String) {
        runCatching {
            val intent = viewModel.apkInstaller.buildShareIntent(File(apkPath), title)
            context.startActivity(intent)
        }
    }

    fun openTelegram() {
        openTelegramChannel(context) {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.telegram_open_error))
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val isTopLevel = topNavItems.any { item -> destination?.hasRoute(item.route::class) == true } || destination == null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (isTopLevel) {
                    ApkadeTopBar(onTelegramClick = ::openTelegram)
                }
            },
            bottomBar = {
                if (!useRail && isTopLevel) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp,
                    ) {
                        topNavItems.forEach { item ->
                            val selected = destination?.hasRoute(item.route::class) == true ||
                                (destination == null && item.route == ApkadeRoute.Game)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTop(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ApkadeCyan,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = ApkadeViolet.copy(alpha = 0.24f),
                                ),
                                modifier = Modifier.testTag(item.tag),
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
                if (useRail && isTopLevel) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        topNavItems.forEach { item ->
                            val selected = destination?.hasRoute(item.route::class) == true ||
                                (destination == null && item.route == ApkadeRoute.Game)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTop(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ApkadeCyan,
                                    indicatorColor = ApkadeViolet.copy(alpha = 0.24f),
                                ),
                                modifier = Modifier.testTag(item.tag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ApkadeRoute.Game,
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 820.dp),
                    ) {
                        composable<ApkadeRoute.Game> {
                            GameTabScreen(
                                state = converter,
                                bundleStatus = bundleStatus,
                                biosFiles = converter.selectedSystem?.let { biosFilesBySystem[it.id] }.orEmpty(),
                                savedGamesCount = allGames.size,
                                onPickFilesReplace = {
                                    viewModel.prepareRomPicker(replace = true)
                                    romPicker.launch(arrayOf("*/*"))
                                },
                                onPickFilesAdd = {
                                    viewModel.prepareRomPicker(replace = false)
                                    romPicker.launch(arrayOf("*/*"))
                                },
                                onRemoveFile = viewModel::removeSelectedFile,
                                onClearAllFiles = viewModel::clearSelectedGame,
                                onSelectZipEntry = viewModel::selectZipEntry,
                                onSelectSystem = viewModel::selectSystemManually,
                                onTitleChange = viewModel::updateAppTitle,
                                onPackageChange = viewModel::updatePackageId,
                                onVersionNameChange = viewModel::updateVersionName,
                                onVersionCodeChange = viewModel::updateVersionCode,
                                onPickIcon = {
                                    iconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onClearIcon = viewModel::clearCustomIcon,
                                onPickBiosSlot = { slotFileName ->
                                    viewModel.prepareBiosSlotPicker(slotFileName)
                                    biosPicker.launch(arrayOf("*/*"))
                                },
                                onRemoveBios = { fileName ->
                                    converter.selectedSystem?.let { viewModel.deleteBiosForSystem(it, fileName) }
                                },
                                onOpenLibrary = { navController.navigate(ApkadeRoute.Library) },
                            )
                        }

                        composable<ApkadeRoute.Controls> {
                            ControlsEditorScreen(
                                state = controlsEditor,
                                games = allGames,
                                onSelectTarget = viewModel::loadControlsTarget,
                                onSelectTab = viewModel::setControlsTab,
                                onSelectButton = viewModel::selectTouchButton,
                                onMoveButton = viewModel::moveTouchButton,
                                onScaleButtonByFactor = viewModel::scaleTouchButtonByFactor,
                                onScaleChange = viewModel::updateSelectedButtonScale,
                                onAlphaChange = viewModel::updateSelectedButtonAlpha,
                                onToggleVisible = viewModel::toggleSelectedButtonVisible,
                                onToggleTurbo = viewModel::toggleSelectedButtonTurbo,
                                onSetButtonVisible = viewModel::setButtonVisible,
                                onApplyPreset = viewModel::applyLayoutPreset,
                                onSetOrientation = viewModel::setControlOrientation,
                                onSetLeftHanded = viewModel::setLeftHanded,
                                onSetButtonStyle = viewModel::setButtonStyle,
                                onSetButtonShape = viewModel::setButtonShape,
                                onSetButtonColor = viewModel::setButtonColor,
                                onSetMovementMode = viewModel::setMovementMode,
                                onSetGlobalOpacity = viewModel::setGlobalOpacity,
                                onSetGlobalScale = viewModel::setGlobalScale,
                                onSetHapticsEnabled = viewModel::setHapticsEnabled,
                                onSetHapticStrength = viewModel::setHapticStrength,
                                onSetShowTouchControls = viewModel::setShowTouchControls,
                                onSetHideWhenGamepad = viewModel::setHideWhenGamepad,
                                onSetFloatingStick = viewModel::setFloatingStick,
                                onSetDeadzone = viewModel::setDeadzone,
                                onSetSensitivity = viewModel::setSensitivity,
                                onSetTurboSpeedHz = viewModel::setTurboSpeedHz,
                                onSetAllowDiagonals = viewModel::setAllowDiagonals,
                                onSetSlideBetweenButtons = viewModel::setSlideBetweenButtons,
                                onResetLayout = viewModel::resetControlsLayout,
                                onStartListeningKey = viewModel::startListeningForGamepadKey,
                                onResetGamepadBindings = viewModel::resetGamepadBindings,
                                onRefreshGamepads = viewModel::refreshConnectedGamepads,
                                onSaveLayout = viewModel::saveControlsLayout,
                            )
                        }

                        composable<ApkadeRoute.Graphics> {
                            GraphicsTabScreen(
                                graphics = converter.graphics,
                                resolvedCoreId = converter.resolvedCoreId,
                                hardwareProfile = hardwareProfile,
                                onChange = viewModel::updateGraphics,
                            )
                        }

                        composable<ApkadeRoute.Build> {
                            BuildTabScreen(
                                state = converter,
                                bundleStatus = bundleStatus,
                                hardwareProfile = hardwareProfile,
                                installedPackages = installedPackages,
                                onGoToGameTab = { navigateTop(ApkadeRoute.Game) },
                                onInGameLanguageChange = viewModel::updateInGameLanguage,
                                onToggleAbi = viewModel::toggleTargetAbi,
                                onUniversalApkChange = viewModel::setUniversalApk,
                                onRefreshStorage = viewModel::refreshStorageCheck,
                                onBuildClick = viewModel::buildCurrentGame,
                                onInstallApk = viewModel::requestInstallApk,
                                onShareApk = ::shareApk,
                                onExportApk = { path, name ->
                                    viewModel.prepareExportApk(path)
                                    exportApkLauncher.launch("$name.apk")
                                },
                                onLaunchGame = viewModel::launchGame,
                            )
                        }

                        composable<ApkadeRoute.Settings> {
                            SettingsScreen(
                                preferences = preferences,
                                bundleStatus = bundleStatus,
                                hardwareProfile = hardwareProfile,
                                historyCount = buildRecords.size,
                                gamesCount = allGames.size,
                                onLanguageSelected = viewModel::setLanguage,
                                onThemeSelected = viewModel::setThemeMode,
                                onOpenTelegram = ::openTelegram,
                                onOpenLibrary = { navController.navigate(ApkadeRoute.Library) },
                                onOpenHistory = { navController.navigate(ApkadeRoute.History) },
                                onOpenKeys = {
                                    viewModel.refreshSystemInfo()
                                    navController.navigate(ApkadeRoute.Keys)
                                },
                                onOpenSaves = { navController.navigate(ApkadeRoute.Saves) },
                                onOpenLicenses = { navController.navigate(ApkadeRoute.Licenses) },
                            )
                        }

                        composable<ApkadeRoute.Library> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                SubScreenHeader(
                                    title = stringResource(R.string.nav_library),
                                    onBack = { navController.popBackStack() },
                                )
                                LibraryScreen(
                                    allGamesCount = allGames.size,
                                    games = filteredGames,
                                    searchQuery = searchQuery,
                                    favoritesOnly = favoritesOnly,
                                    bundleStatus = bundleStatus,
                                    installedPackages = installedPackages,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onFavoritesOnlyChange = viewModel::setFavoritesOnly,
                                    onAddGameClick = { hint ->
                                        viewModel.startNewConversion(hint)
                                        navigateTop(ApkadeRoute.Game)
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onInstallGame = { g ->
                                        g.lastApkPath?.let { viewModel.requestInstallApk(it, g.packageId) }
                                    },
                                    onLaunchGame = { g -> viewModel.launchGame(g.packageId) },
                                    onRebuildGame = { g ->
                                        viewModel.loadGameIntoConverter(g)
                                        navigateTop(ApkadeRoute.Game)
                                    },
                                    onEditControls = { g ->
                                        viewModel.loadControlsTarget(g.id, g.title, ConsoleSystem.fromId(g.systemId))
                                        navigateTop(ApkadeRoute.Controls)
                                    },
                                    onExportApk = { g ->
                                        val path = g.lastApkPath ?: return@LibraryScreen
                                        viewModel.prepareExportApk(path)
                                        exportApkLauncher.launch("${g.title.ifBlank { g.packageId }}.apk")
                                    },
                                    onShareApk = { g ->
                                        g.lastApkPath?.let { shareApk(it, g.title) }
                                    },
                                    onDeleteGame = viewModel::deleteGame,
                                )
                            }
                        }

                        composable<ApkadeRoute.History> {
                            BuildHistoryScreen(
                                records = buildRecords,
                                onBack = { navController.popBackStack() },
                                onInstallApk = viewModel::requestInstallApk,
                                onExportApk = { path, name ->
                                    viewModel.prepareExportApk(path)
                                    exportApkLauncher.launch("$name.apk")
                                },
                                onDeleteRecord = viewModel::deleteBuildRecord,
                                onClearAll = viewModel::clearBuildRecords,
                            )
                        }

                        composable<ApkadeRoute.Keys> {
                            SigningKeysScreen(
                                keys = managedKeys,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable<ApkadeRoute.Saves> {
                            SavesBackupScreen(
                                onBack = { navController.popBackStack() },
                                onExportProfiles = { exportProfilesLauncher.launch("apkade_controls.json") },
                                onImportProfiles = { importProfilesLauncher.launch(arrayOf("application/json", "*/*")) },
                            )
                        }

                        composable<ApkadeRoute.Licenses> {
                            LicensesScreen(
                                bundleStatus = bundleStatus,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
