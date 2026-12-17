package com.example.ui.state

import android.app.Application
import android.net.Uri
import android.view.InputDevice
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ApkadeApplication
import com.example.R
import com.example.data.apk.ApkBuildOutcome
import com.example.data.apk.ApkBuildRequest
import com.example.data.apk.BuildProgress
import com.example.data.apk.BuildStage
import com.example.data.apk.BuiltApkArtifact
import com.example.data.apk.CompanionGameFile
import com.example.data.apk.CoreBundleStatus
import com.example.data.apk.CoreCatalog
import com.example.data.apk.DeviceHardwareProfile
import com.example.data.apk.InstallEvent
import com.example.data.apk.InstallEventBus
import com.example.data.apk.ManagedSigningKey
import com.example.data.local.BuildRecordEntity
import com.example.data.local.GameEntity
import com.example.data.local.UserPreferences
import com.example.data.repository.ApkadeRepository
import com.example.domain.detector.RomDetector
import com.example.domain.model.ButtonShape
import com.example.domain.model.ButtonStyle
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.ControlLayoutConfig
import com.example.domain.model.ControlOrientation
import com.example.domain.model.DetectionMethod
import com.example.domain.model.GraphicsConfig
import com.example.domain.model.HapticStrength
import com.example.domain.model.LayoutPreset
import com.example.domain.model.MovementMode
import com.example.domain.model.PerformanceTier
import com.example.domain.model.RomDetectionResult
import com.example.domain.model.SelectedGameFile
import com.example.domain.model.TouchButtonId
import com.example.ui.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ApkadeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ApkadeApplication
    private val repo = app.repository
    private val prefsRepo = app.preferences
    private val coreCatalog = app.coreCatalog
    private val apkBuilder = app.apkBuilder
    val apkInstaller = app.apkInstaller
    private val keyProvider = app.keyProvider

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val allGames: StateFlow<List<GameEntity>> = repo.games
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val buildRecords: StateFlow<List<BuildRecordEntity>> = repo.buildRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    val filteredGames: StateFlow<List<GameEntity>> = combine(
        allGames,
        _searchQuery,
        _favoritesOnly,
    ) { games, query, favOnly ->
        val q = query.trim().lowercase()
        games.filter { g ->
            (!favOnly || g.isFavorite) &&
                (q.isEmpty() || g.title.lowercase().contains(q) || g.systemId.lowercase().contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _bundleStatus = MutableStateFlow(coreCatalog.inspectBundleStatus())
    val bundleStatus: StateFlow<CoreBundleStatus> = _bundleStatus.asStateFlow()

    private val _hardwareProfile = MutableStateFlow(coreCatalog.inspectDeviceHardware())
    val hardwareProfile: StateFlow<DeviceHardwareProfile> = _hardwareProfile.asStateFlow()

    private val _installedPackages = MutableStateFlow<Set<String>>(emptySet())
    val installedPackages: StateFlow<Set<String>> = _installedPackages.asStateFlow()

    private val _managedKeys = MutableStateFlow<List<ManagedSigningKey>>(emptyList())
    val managedKeys: StateFlow<List<ManagedSigningKey>> = _managedKeys.asStateFlow()

    private val _biosFilesBySystem = MutableStateFlow<Map<String, List<File>>>(emptyMap())
    val biosFilesBySystem: StateFlow<Map<String, List<File>>> = _biosFilesBySystem.asStateFlow()

    private val _converter = MutableStateFlow(ConverterUiState())
    val converter: StateFlow<ConverterUiState> = _converter.asStateFlow()

    private val _controlsEditor = MutableStateFlow(ControlsEditorUiState())
    val controlsEditor: StateFlow<ControlsEditorUiState> = _controlsEditor.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    var pendingExportApkPath: String? = null
        private set
    var pendingBiosTargetFileName: String? = null
        private set
    var pendingReplaceFiles: Boolean = true
        private set

    private var controlsAutoSaveJob: Job? = null
    private var draftAutoSaveJob: Job? = null

    init {
        refreshSystemInfo()
        refreshBiosFiles()
        refreshConnectedGamepads()
        loadControlsTarget(gameId = null, gameTitle = null, system = ConsoleSystem.GBA)
        viewModelScope.launch {
            allGames.collect { games -> refreshInstalledStates(games) }
        }
        viewModelScope.launch {
            InstallEventBus.events.collect { ev ->
                when (ev) {
                    is InstallEvent.Success -> {
                        refreshInstalledStates(allGames.value)
                        _events.emit(UiEvent.SnackbarRes(R.string.install_success))
                    }
                    is InstallEvent.Cancelled -> {
                        _events.emit(UiEvent.SnackbarRes(R.string.install_cancelled))
                    }
                    is InstallEvent.Failure -> {
                        _events.emit(UiEvent.SnackbarRes(R.string.install_failed, ev.message))
                    }
                }
            }
        }
    }

    fun refreshSystemInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _bundleStatus.value = coreCatalog.inspectBundleStatus()
            val hw = coreCatalog.inspectDeviceHardware()
            _hardwareProfile.value = hw
            _managedKeys.value = keyProvider.listManagedKeys()
            refreshInstalledStates(allGames.value)
            refreshStorageCheck()
        }
    }

    fun refreshStorageCheck() {
        val s = _converter.value
        val sys = s.selectedSystem
        val core = sys?.let {
            val det = s.detection
            if (det != null) it.resolveCoreForRom(det.effectiveRomName, det.detailNote) else it.primaryCore
        }
        val req = coreCatalog.estimateRequiredBytes(
            totalRomBytes = s.totalSelectedBytes,
            core = core,
            abis = s.targetAbis.ifEmpty { setOf(CoreCatalog.ABI_ARM64) },
            universalApk = s.universalApk,
        )
        viewModelScope.launch(Dispatchers.IO) {
            val check = coreCatalog.checkStorageSpace(req)
            _converter.update { it.copy(storageCheck = check) }
        }
    }

    fun refreshInstalledStates(games: List<GameEntity> = allGames.value) {
        val installed = games.map { it.packageId }.filter { apkInstaller.isPackageInstalled(it) }.toMutableSet()
        _converter.value.packageId.takeIf { it.isNotBlank() }?.let { pkg ->
            if (apkInstaller.isPackageInstalled(pkg)) installed += pkg
        }
        _installedPackages.value = installed
    }

    fun refreshBiosFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            val map = ConsoleSystem.entries
                .filter { it.supportsOptionalBios }
                .associate { it.id to repo.listBiosFiles(it.id) }
            _biosFilesBySystem.value = map
        }
    }

    fun prepareBiosSlotPicker(targetFileName: String?) {
        pendingBiosTargetFileName = targetFileName
    }

    fun importBiosForSystem(system: ConsoleSystem, uri: Uri, targetFileName: String? = pendingBiosTargetFileName) {
        pendingBiosTargetFileName = null
        viewModelScope.launch {
            repo.importBiosFileAs(system.id, uri, targetFileName).fold(
                onSuccess = {
                    refreshBiosFiles()
                    _events.emit(UiEvent.SnackbarRes(R.string.convert_bios_added))
                },
                onFailure = { err ->
                    _events.emit(UiEvent.SnackbarText(err.message ?: "BIOS import failed"))
                },
            )
        }
    }

    fun deleteBiosForSystem(system: ConsoleSystem, fileName: String) {
        viewModelScope.launch {
            repo.deleteBiosFile(system.id, fileName)
            refreshBiosFiles()
            _events.emit(UiEvent.SnackbarRes(R.string.convert_bios_removed))
        }
    }

    // Library actions
    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setFavoritesOnly(only: Boolean) {
        _favoritesOnly.value = only
    }

    fun toggleFavorite(game: GameEntity) {
        viewModelScope.launch { repo.setFavorite(game.id, !game.isFavorite) }
    }

    fun deleteGame(game: GameEntity) {
        viewModelScope.launch { repo.deleteGame(game) }
    }

    fun prepareRomPicker(replace: Boolean) {
        pendingReplaceFiles = replace
    }

    fun startNewConversion(preferredSystem: ConsoleSystem? = null) {
        val defaultGfx = preferences.value.defaultGraphics
        val defaultAbi = defaultTargetAbisFor(preferredSystem)
        _converter.value = ConverterUiState(
            graphics = defaultGfx,
            preferredSystemHint = preferredSystem,
            selectedSystem = preferredSystem,
            targetAbis = defaultAbi,
        )
        preferredSystem?.let { loadControlsTarget(null, null, it) }
        refreshStorageCheck()
    }

    fun clearSelectedGame() {
        startNewConversion(null)
    }

    fun loadGameIntoConverter(game: GameEntity) {
        val sys = ConsoleSystem.fromId(game.systemId)
        val gfx = repo.decodeGraphics(game.graphicsJson)
        val isDiscZip = game.localRomPath.lowercase().endsWith(".zip") &&
            game.zipEntryName?.lowercase()?.endsWith(".cue") == true
        val primaryEntry = SelectedGameFile(
            localPath = game.localRomPath,
            displayName = game.sourceFileName,
            sizeBytes = File(game.localRomPath).takeIf { it.isFile }?.length() ?: game.romSizeBytes,
        )
        val extras = repo.decodeSelectedFiles(game.extraFilesJson).filter { File(it.localPath).isFile }
        val allFiles = (listOf(primaryEntry) + extras).distinctBy { it.localPath }
        val validation = RomDetector.validateDiscFiles(allFiles)
        val detection = RomDetectionResult(
            system = sys,
            confidence = game.detectionConfidence,
            method = runCatching { DetectionMethod.valueOf(game.detectionMethod) }.getOrDefault(DetectionMethod.MANUAL),
            sourceFileName = game.sourceFileName,
            effectiveRomName = game.effectiveRomName,
            zipEntryName = game.zipEntryName,
            isDiscZipBundle = isDiscZip,
            romSizeBytes = game.romSizeBytes,
            sha256Prefix = game.sha256Prefix,
        )
        val parsedAbis = game.targetAbis.split(',')
            .map { it.trim() }
            .filter { it in CoreCatalog.SUPPORTED_BUILD_ABIS }
            .toSet()
            .ifEmpty { defaultTargetAbisFor(sys) }
        val validApk = game.lastApkPath?.takeIf { File(it).isFile }
        val artifacts = if (validApk != null) {
            listOf(
                BuiltApkArtifact(
                    abiLabel = if (game.universalApk && parsedAbis.size > 1) "universal" else parsedAbis.first(),
                    abis = parsedAbis.toList(),
                    apkFile = File(validApk),
                    apkSizeBytes = File(validApk).length(),
                )
            )
        } else {
            emptyList()
        }
        viewModelScope.launch {
            val hasCustom = repo.hasCustomLayout(game.id)
            _converter.value = ConverterUiState(
                gameId = game.id,
                localRomPath = game.localRomPath,
                sourceFileName = game.sourceFileName,
                selectedFiles = allFiles,
                discValidation = validation,
                detection = detection,
                selectedSystem = sys,
                manualOverride = detection.method == DetectionMethod.MANUAL,
                appTitle = game.title,
                packageId = game.packageId,
                versionName = game.versionName.ifBlank { "1.0" },
                versionCodeText = game.versionCode.coerceAtLeast(1).toString(),
                inGameLanguage = game.inGameLanguage.ifBlank { "system" },
                targetAbis = sanitizeAbisForSystem(parsedAbis, sys, detection),
                universalApk = game.universalApk,
                customIconPath = game.customIconPath,
                graphics = gfx,
                hasCustomLayout = hasCustom,
                builtApkPath = validApk,
                builtApkSizeBytes = game.lastApkSizeBytes,
                builtArtifacts = artifacts,
                builtKeyFingerprint = game.keyFingerprint,
            )
            loadControlsTarget(game.id, game.title, sys)
            refreshStorageCheck()
        }
    }

    // Multi-file ROM import
    fun importRom(uri: Uri) = importGameUris(listOf(uri), replace = true)

    fun importGameUris(uris: List<Uri>, replace: Boolean = pendingReplaceFiles) {
        if (uris.isEmpty()) return
        pendingReplaceFiles = true
        viewModelScope.launch {
            _converter.update { it.copy(isImporting = true, buildError = null, buildErrorLog = null, buildProgress = null) }
            val imported = mutableListOf<SelectedGameFile>()
            var firstError: String? = null
            for (uri in uris) {
                repo.importGameFileRaw(uri).fold(
                    onSuccess = { imported += it },
                    onFailure = { err -> if (firstError == null) firstError = err.message },
                )
            }
            if (imported.isEmpty()) {
                _converter.update { it.copy(isImporting = false, buildError = firstError) }
                _events.emit(UiEvent.SnackbarText(firstError ?: "Import failed"))
                return@launch
            }
            val current = _converter.value
            val merged = if (replace) {
                imported.distinctBy { it.displayName.lowercase() }
            } else {
                val byName = LinkedHashMap<String, SelectedGameFile>()
                current.selectedFiles.forEach { byName[it.displayName.lowercase()] = it }
                imported.forEach { byName[it.displayName.lowercase()] = it }
                byName.values.toList()
            }
            applySelectedFiles(merged, keepMetadata = !replace && current.appTitle.isNotBlank())
            if (firstError != null) {
                _events.emit(UiEvent.SnackbarText(firstError!!))
            }
        }
    }

    fun removeSelectedFile(localPath: String) {
        val current = _converter.value
        val remaining = current.selectedFiles.filterNot { it.localPath == localPath }
        if (remaining.isEmpty()) {
            clearSelectedGame()
            return
        }
        viewModelScope.launch {
            applySelectedFiles(remaining, keepMetadata = true)
        }
    }

    private suspend fun applySelectedFiles(files: List<SelectedGameFile>, keepMetadata: Boolean) {
        val validation = withContext(Dispatchers.IO) { RomDetector.validateDiscFiles(files) }
        val primary = validation.primaryFile ?: return
        val det = withContext(Dispatchers.IO) {
            val rawDet = RomDetector.detectFile(File(primary.localPath))
            rawDet.copy(
                sourceFileName = primary.displayName,
                effectiveRomName = if (primary.displayName.lowercase().endsWith(".zip")) {
                    rawDet.effectiveRomName
                } else {
                    primary.displayName
                },
            )
        }
        val existing = repo.findExistingGame(det.sha256Prefix, det.zipEntryName)
        val current = _converter.value
        val title = when {
            keepMetadata && current.appTitle.isNotBlank() -> current.appTitle
            existing != null -> existing.title
            else -> det.headerTitle?.takeIf { it.length >= 3 }?.take(30)
                ?: RomDetector.sanitizeTitleFromFileName(det.effectiveRomName)
        }
        val gameId = if (keepMetadata && current.gameId != null) {
            current.gameId
        } else {
            existing?.id ?: repo.newGameId()
        }
        val pkg = when {
            keepMetadata && RomDetector.isValidPackageId(current.packageId) -> current.packageId
            existing != null -> existing.packageId
            else -> RomDetector.generatePackageId(title, det.sha256Prefix)
        }
        val sys = det.system
            ?: existing?.let { ConsoleSystem.fromId(it.systemId) }
            ?: current.selectedSystem
            ?: current.preferredSystemHint
        val hasCustom = repo.hasCustomLayout(gameId)
        val targetAbis = if (existing != null) {
            existing.targetAbis.split(',').map { it.trim() }.filter { it in CoreCatalog.SUPPORTED_BUILD_ABIS }.toSet()
        } else {
            current.targetAbis
        }.ifEmpty { defaultTargetAbisFor(sys) }

        val safeAbis = sanitizeAbisForSystem(targetAbis, sys, det)
        val gfx = when {
            keepMetadata -> current.graphics
            existing != null -> repo.decodeGraphics(existing.graphicsJson)
            else -> preferences.value.defaultGraphics
        }

        _converter.update { state ->
            state.copy(
                gameId = gameId,
                localRomPath = primary.localPath,
                sourceFileName = primary.displayName,
                selectedFiles = files,
                discValidation = validation,
                detection = det,
                selectedSystem = sys,
                manualOverride = det.system == null && sys != null,
                appTitle = title,
                packageId = pkg,
                versionName = existing?.versionName?.ifBlank { "1.0" } ?: state.versionName.ifBlank { "1.0" },
                versionCodeText = existing?.versionCode?.coerceAtLeast(1)?.toString() ?: state.versionCodeText,
                inGameLanguage = existing?.inGameLanguage?.ifBlank { "system" } ?: state.inGameLanguage,
                targetAbis = safeAbis,
                universalApk = existing?.universalApk ?: state.universalApk,
                customIconPath = existing?.customIconPath ?: state.customIconPath,
                graphics = gfx,
                hasCustomLayout = hasCustom,
                isImporting = false,
                builtApkPath = existing?.lastApkPath?.takeIf { File(it).isFile },
                builtApkSizeBytes = existing?.lastApkSizeBytes,
                builtKeyFingerprint = existing?.keyFingerprint,
            )
        }
        if (sys != null) {
            loadControlsTarget(gameId, title, sys)
        }
        scheduleDraftAutoSave()
        refreshStorageCheck()
        if (det.sourceFileName.lowercase().endsWith(".zip") && det.system == null) {
            _events.emit(UiEvent.SnackbarRes(R.string.error_no_rom_in_zip))
        }
    }

    fun selectZipEntry(entryName: String) {
        val state = _converter.value
        val path = state.localRomPath ?: return
        viewModelScope.launch {
            val det = repo.redetectZipEntry(File(path), state.sourceFileName, entryName)
            val title = det.headerTitle?.takeIf { it.length >= 3 }?.take(30)
                ?: RomDetector.sanitizeTitleFromFileName(det.effectiveRomName)
            val sys = det.system ?: state.selectedSystem
            _converter.update {
                it.copy(
                    detection = det,
                    selectedSystem = sys,
                    manualOverride = false,
                    appTitle = title,
                    packageId = RomDetector.generatePackageId(title, det.sha256Prefix),
                    targetAbis = sanitizeAbisForSystem(it.targetAbis, sys, det),
                )
            }
            if (sys != null) loadControlsTarget(_converter.value.gameId, title, sys)
            scheduleDraftAutoSave()
        }
    }

    fun selectSystemManually(system: ConsoleSystem) {
        _converter.update {
            it.copy(
                selectedSystem = system,
                manualOverride = true,
                buildError = null,
                targetAbis = sanitizeAbisForSystem(it.targetAbis, system, it.detection),
            )
        }
        val s = _converter.value
        loadControlsTarget(s.gameId, s.appTitle.takeIf { it.isNotBlank() && s.gameId != null }, system)
        scheduleDraftAutoSave()
        refreshStorageCheck()
    }

    fun updateAppTitle(title: String) {
        _converter.update { it.copy(appTitle = title.take(30)) }
        scheduleDraftAutoSave()
    }

    fun updatePackageId(pkg: String) {
        _converter.update { it.copy(packageId = pkg.trim().lowercase().take(100)) }
        scheduleDraftAutoSave()
    }

    fun updateVersionName(versionName: String) {
        _converter.update { it.copy(versionName = versionName.take(24)) }
        scheduleDraftAutoSave()
    }

    fun updateVersionCode(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(9)
        _converter.update { it.copy(versionCodeText = digits) }
        scheduleDraftAutoSave()
    }

    fun updateInGameLanguage(tag: String) {
        _converter.update { it.copy(inGameLanguage = tag) }
        scheduleDraftAutoSave()
    }

    fun toggleTargetAbi(abi: String) {
        if (abi !in CoreCatalog.SUPPORTED_BUILD_ABIS) return
        _converter.update { state ->
            val sys = state.selectedSystem
            val core = sys?.let {
                val det = state.detection
                if (det != null) it.resolveCoreForRom(det.effectiveRomName, det.detailNote) else it.primaryCore
            }
            if (abi == CoreCatalog.ABI_ARM32 && core != null &&
                (!ConsoleSystem.supportsArm32(core.coreId) || !_bundleStatus.value.isAbiBundled(core, abi))
            ) {
                return@update state
            }
            val next = state.targetAbis.toMutableSet()
            if (abi in next) {
                if (next.size > 1) next.remove(abi)
            } else {
                next.add(abi)
            }
            state.copy(targetAbis = next)
        }
        scheduleDraftAutoSave()
        refreshStorageCheck()
    }

    fun setUniversalApk(enabled: Boolean) {
        _converter.update { it.copy(universalApk = enabled) }
        scheduleDraftAutoSave()
        refreshStorageCheck()
    }

    fun pickCustomIcon(uri: Uri) {
        viewModelScope.launch {
            val res = repo.importCustomIcon(uri)
            res.onSuccess { file ->
                _converter.update { it.copy(customIconPath = file.absolutePath) }
                scheduleDraftAutoSave()
            }.onFailure { err ->
                _events.emit(UiEvent.SnackbarText(err.message ?: "Icon error"))
            }
        }
    }

    fun clearCustomIcon() {
        _converter.update { it.copy(customIconPath = null) }
        scheduleDraftAutoSave()
    }

    fun updateGraphics(graphics: GraphicsConfig) {
        _converter.update { it.copy(graphics = graphics) }
        if (_converter.value.localRomPath == null) {
            viewModelScope.launch { prefsRepo.setDefaultGraphics(graphics) }
        } else {
            scheduleDraftAutoSave()
        }
    }

    fun autoTuneGraphics(): PerformanceTier {
        val profile = coreCatalog.inspectDeviceHardware()
        _hardwareProfile.value = profile
        updateGraphics(profile.recommendedGraphics)
        viewModelScope.launch { prefsRepo.setDefaultGraphics(profile.recommendedGraphics) }
        return profile.recommendedTier
    }

    private fun defaultTargetAbisFor(system: ConsoleSystem?): Set<String> {
        val hw = _hardwareProfile.value
        val core = system?.primaryCore
        return if (!hw.supportsArm64 && hw.supportsArm32 &&
            (core == null || ConsoleSystem.supportsArm32(core.coreId))
        ) {
            setOf(CoreCatalog.ABI_ARM32)
        } else {
            setOf(CoreCatalog.ABI_ARM64)
        }
    }

    private fun sanitizeAbisForSystem(
        abis: Set<String>,
        system: ConsoleSystem?,
        detection: RomDetectionResult?,
    ): Set<String> {
        val core = system?.let {
            if (detection != null) it.resolveCoreForRom(detection.effectiveRomName, detection.detailNote) else it.primaryCore
        } ?: return abis.ifEmpty { setOf(CoreCatalog.ABI_ARM64) }
        val filtered = abis.filter { abi ->
            abi == CoreCatalog.ABI_ARM64 ||
                (abi == CoreCatalog.ABI_ARM32 && ConsoleSystem.supportsArm32(core.coreId))
        }.toSet()
        return filtered.ifEmpty { setOf(CoreCatalog.ABI_ARM64) }
    }

    private fun scheduleDraftAutoSave() {
        draftAutoSaveJob?.cancel()
        draftAutoSaveJob = viewModelScope.launch {
            delay(350L)
            persistDraftNow()
        }
    }

    fun saveConverterGameDraft(): String? {
        val s = _converter.value
        if (s.localRomPath == null || s.detection == null || s.selectedSystem == null) return null
        val id = s.gameId ?: repo.newGameId()
        _converter.update { it.copy(gameId = id) }
        viewModelScope.launch { persistDraftNow(idOverride = id) }
        return id
    }

    private suspend fun persistDraftNow(idOverride: String? = null) {
        val s = _converter.value
        val romPath = s.localRomPath ?: return
        val det = s.detection ?: return
        val sys = s.selectedSystem ?: return
        val id = idOverride ?: s.gameId ?: repo.newGameId()
        val existing = repo.getGame(id)
        val extras = s.selectedFiles.filterNot { it.localPath == romPath }
        repo.upsertGame(
            GameEntity(
                id = id,
                title = s.appTitle.trim().ifEmpty { det.effectiveRomName },
                packageId = s.packageId.ifBlank { RomDetector.generatePackageId(s.appTitle, det.sha256Prefix) },
                systemId = sys.id,
                sourceFileName = s.sourceFileName,
                effectiveRomName = det.effectiveRomName,
                zipEntryName = det.zipEntryName,
                localRomPath = romPath,
                romSizeBytes = s.totalSelectedBytes,
                sha256Prefix = det.sha256Prefix,
                detectionMethod = if (s.manualOverride) DetectionMethod.MANUAL.name else det.method.name,
                detectionConfidence = if (s.manualOverride) 100 else det.confidence,
                customIconPath = s.customIconPath,
                graphicsJson = repo.encodeGraphics(s.graphics),
                keyAlias = existing?.keyAlias ?: repo.keyAliasForGame(id),
                keyFingerprint = existing?.keyFingerprint ?: s.builtKeyFingerprint,
                lastApkPath = existing?.lastApkPath ?: s.builtApkPath,
                lastApkSizeBytes = existing?.lastApkSizeBytes ?: s.builtApkSizeBytes,
                lastBuiltAtMillis = existing?.lastBuiltAtMillis,
                isFavorite = existing?.isFavorite ?: false,
                createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                versionName = s.versionName.trim().ifEmpty { "1.0" },
                versionCode = s.versionCodeInt ?: 1,
                extraFilesJson = repo.encodeSelectedFiles(extras),
                inGameLanguage = s.inGameLanguage.ifBlank { "system" },
                targetAbis = s.targetAbis.ifEmpty { setOf(CoreCatalog.ABI_ARM64) }.joinToString(","),
                universalApk = s.universalApk,
            )
        )
        if (s.gameId == null) _converter.update { it.copy(gameId = id) }
    }

    fun buildCurrentGame() {
        val s = _converter.value
        val romPath = s.localRomPath
        if (romPath == null || s.detection == null) {
            viewModelScope.launch { _events.emit(UiEvent.SnackbarRes(R.string.error_pick_file)) }
            return
        }
        val sys = s.selectedSystem
        if (sys == null) {
            viewModelScope.launch { _events.emit(UiEvent.SnackbarRes(R.string.convert_unknown_system)) }
            return
        }
        if (s.discValidation?.hasBlockingIssues == true) {
            val missing = s.discValidation.missingFiles.joinToString(", ")
            viewModelScope.launch {
                _events.emit(UiEvent.SnackbarRes(R.string.game_disc_missing_error, missing.ifBlank { "path" }))
            }
            return
        }
        val title = s.appTitle.trim()
        if (title.isEmpty()) {
            viewModelScope.launch { _events.emit(UiEvent.SnackbarRes(R.string.error_empty_name)) }
            return
        }
        if (!RomDetector.isValidPackageId(s.packageId)) {
            viewModelScope.launch { _events.emit(UiEvent.SnackbarRes(R.string.error_invalid_package)) }
            return
        }
        val verName = s.versionName.trim()
        if (!RomDetector.isValidVersionName(verName)) {
            viewModelScope.launch { _events.emit(UiEvent.SnackbarRes(R.string.error_invalid_version)) }
            return
        }
        val verCode = s.versionCodeInt
        if (verCode == null) {
            viewModelScope.launch { _events.emit(UiEvent.SnackbarRes(R.string.error_invalid_version)) }
            return
        }
        if (s.isBuilding) return

        viewModelScope.launch {
            val gameId = s.gameId ?: repo.newGameId()
            // Flush any pending unsaved control edits matching this game/system.
            val editorState = _controlsEditor.value
            val layout = if (editorState.targetSystem == sys &&
                (editorState.targetGameId == gameId || editorState.targetGameId == null)
            ) {
                repo.saveControlLayout(ApkadeRepository.gameProfileKey(gameId), sys, editorState.layout)
                editorState.layout
            } else {
                repo.getControlLayout(gameId, sys)
            }
            val existing = repo.getGame(gameId)
            val keyAlias = existing?.keyAlias ?: repo.keyAliasForGame(gameId)
            val resolvedCore = sys.resolveCoreForRom(s.detection.effectiveRomName, s.detection.detailNote)
            val biosFiles = if (sys.supportsOptionalBios) {
                _biosFilesBySystem.value[sys.id].orEmpty()
            } else {
                emptyList()
            }
            val companions = s.selectedFiles
                .filterNot { it.localPath == romPath }
                .map { CompanionGameFile(File(it.localPath), it.displayName) }

            _converter.update {
                it.copy(
                    gameId = gameId,
                    isBuilding = true,
                    buildError = null,
                    buildErrorLog = null,
                    buildProgress = BuildProgress(2, BuildStage.PREPARING, resolvedCore.coreName),
                )
            }

            val request = ApkBuildRequest(
                gameId = gameId,
                appTitle = title,
                packageId = s.packageId,
                versionName = verName,
                versionCode = verCode,
                inGameLanguage = s.inGameLanguage.ifBlank { "system" },
                system = sys,
                sourceFile = File(romPath),
                effectiveRomName = s.detection.effectiveRomName,
                zipEntryName = s.detection.zipEntryName,
                detailNote = s.detection.detailNote,
                isDiscZipBundle = s.detection.isDiscZipBundle,
                companionFiles = companions,
                biosFiles = biosFiles,
                customIconFile = s.customIconPath?.let { File(it) },
                graphics = s.graphics,
                controls = layout,
                keyAlias = keyAlias,
                targetAbis = s.targetAbis.ifEmpty { setOf(CoreCatalog.ABI_ARM64) },
                universalApk = s.universalApk,
            )

            val outcome = apkBuilder.build(request) { progress ->
                _converter.update { it.copy(buildProgress = progress) }
            }

            when (outcome) {
                is ApkBuildOutcome.Success -> {
                    val now = System.currentTimeMillis()
                    val extras = s.selectedFiles.filterNot { it.localPath == romPath }
                    repo.upsertGame(
                        GameEntity(
                            id = gameId,
                            title = title,
                            packageId = s.packageId,
                            systemId = sys.id,
                            sourceFileName = s.sourceFileName,
                            effectiveRomName = s.detection.effectiveRomName,
                            zipEntryName = s.detection.zipEntryName,
                            localRomPath = romPath,
                            romSizeBytes = s.totalSelectedBytes,
                            sha256Prefix = s.detection.sha256Prefix,
                            detectionMethod = if (s.manualOverride) DetectionMethod.MANUAL.name else s.detection.method.name,
                            detectionConfidence = if (s.manualOverride) 100 else s.detection.confidence,
                            customIconPath = s.customIconPath,
                            graphicsJson = repo.encodeGraphics(s.graphics),
                            keyAlias = outcome.keyAlias,
                            keyFingerprint = outcome.keyFingerprint,
                            lastApkPath = outcome.apkFile.absolutePath,
                            lastApkSizeBytes = outcome.apkSizeBytes,
                            lastBuiltAtMillis = now,
                            isFavorite = existing?.isFavorite ?: false,
                            createdAtMillis = existing?.createdAtMillis ?: now,
                            versionName = verName,
                            versionCode = verCode,
                            extraFilesJson = repo.encodeSelectedFiles(extras),
                            inGameLanguage = s.inGameLanguage.ifBlank { "system" },
                            targetAbis = s.targetAbis.ifEmpty { setOf(CoreCatalog.ABI_ARM64) }.joinToString(","),
                            universalApk = s.universalApk,
                        )
                    )
                    repo.recordBuild(
                        BuildRecordEntity(
                            gameId = gameId,
                            gameTitle = title,
                            packageId = s.packageId,
                            systemId = sys.id,
                            coreName = outcome.coreName,
                            success = true,
                            apkPath = outcome.apkFile.absolutePath,
                            apkSizeBytes = outcome.apkSizeBytes,
                            keyAlias = outcome.keyAlias,
                            keyFingerprint = outcome.keyFingerprint,
                            message = "${outcome.artifacts.joinToString { it.abiLabel }} · v$verName ($verCode)",
                            createdAtMillis = now,
                        )
                    )
                    _managedKeys.value = withContext(Dispatchers.IO) { keyProvider.listManagedKeys() }
                    _converter.update {
                        it.copy(
                            isBuilding = false,
                            builtApkPath = outcome.apkFile.absolutePath,
                            builtApkSizeBytes = outcome.apkSizeBytes,
                            builtArtifacts = outcome.artifacts,
                            builtKeyFingerprint = outcome.keyFingerprint,
                            buildError = null,
                            buildErrorLog = null,
                        )
                    }
                    refreshStorageCheck()
                    _events.emit(UiEvent.SnackbarRes(R.string.convert_build_done))
                }
                is ApkBuildOutcome.Failure -> {
                    repo.recordBuild(
                        BuildRecordEntity(
                            gameId = gameId,
                            gameTitle = title,
                            packageId = s.packageId,
                            systemId = sys.id,
                            coreName = resolvedCore.coreName,
                            success = false,
                            apkPath = null,
                            apkSizeBytes = null,
                            keyAlias = keyAlias,
                            keyFingerprint = existing?.keyFingerprint,
                            message = outcome.message,
                        )
                    )
                    _converter.update {
                        it.copy(
                            isBuilding = false,
                            buildError = outcome.message,
                            buildErrorLog = outcome.errorLog,
                        )
                    }
                    refreshStorageCheck()
                    _events.emit(UiEvent.SnackbarText(outcome.message))
                }
            }
        }
    }

    // Install / launch / export
    fun requestInstallApk(apkPath: String, packageId: String) {
        viewModelScope.launch {
            if (!apkInstaller.canRequestPackageInstalls()) {
                _events.emit(UiEvent.RequestInstallPermission)
                return@launch
            }
            val res = apkInstaller.installApk(File(apkPath), packageId)
            res.fold(
                onSuccess = { _events.emit(UiEvent.SnackbarRes(R.string.install_started)) },
                onFailure = { err -> _events.emit(UiEvent.SnackbarRes(R.string.install_failed, err.message ?: "")) },
            )
        }
    }

    fun launchGame(packageId: String) {
        if (!apkInstaller.launchInstalledGame(packageId)) {
            viewModelScope.launch { _events.emit(UiEvent.SnackbarRes(R.string.error_launch_not_installed)) }
        }
    }

    fun prepareExportApk(apkPath: String) {
        pendingExportApkPath = apkPath
    }

    fun completeExportApk(destUri: Uri) {
        val path = pendingExportApkPath ?: return
        pendingExportApkPath = null
        viewModelScope.launch {
            val res = repo.exportApkToUri(File(path), destUri)
            res.fold(
                onSuccess = { _events.emit(UiEvent.SnackbarRes(R.string.export_apk_success)) },
                onFailure = { _events.emit(UiEvent.SnackbarRes(R.string.export_apk_failed)) },
            )
        }
    }

    // Controls editor (auto-persisted on change + explicit save CTA)
    fun loadControlsTarget(gameId: String?, gameTitle: String?, system: ConsoleSystem) {
        viewModelScope.launch {
            val layout = repo.getControlLayout(gameId, system)
            _controlsEditor.update {
                it.copy(
                    targetGameId = gameId,
                    targetGameTitle = gameTitle,
                    targetSystem = system,
                    layout = layout,
                    listeningAction = null,
                )
            }
        }
    }

    fun setControlsTab(tab: ControlsTab) {
        _controlsEditor.update { it.copy(activeTab = tab, listeningAction = null) }
        if (tab == ControlsTab.GAMEPAD) refreshConnectedGamepads()
    }

    fun selectTouchButton(id: TouchButtonId) {
        _controlsEditor.update { it.copy(selectedButton = id) }
    }

    fun moveTouchButton(id: TouchButtonId, dxFraction: Float, dyFraction: Float) {
        updateActiveControls { list, leftHanded ->
            val signedDx = if (leftHanded) -dxFraction else dxFraction
            list.map { spec ->
                if (spec.id == id) {
                    spec.copy(
                        xFraction = (spec.xFraction + signedDx).coerceIn(0.05f, 0.95f),
                        yFraction = (spec.yFraction + dyFraction).coerceIn(0.06f, 0.94f),
                    )
                } else {
                    spec
                }
            }
        }
    }

    fun scaleTouchButtonByFactor(id: TouchButtonId, factor: Float) {
        updateActiveControls { list, _ ->
            list.map { spec ->
                if (spec.id == id) spec.copy(scale = (spec.scale * factor).coerceIn(0.55f, 1.8f)) else spec
            }
        }
    }

    fun updateSelectedButtonScale(scale: Float) {
        val id = _controlsEditor.value.selectedButton ?: return
        updateActiveControls { list, _ ->
            list.map { if (it.id == id) it.copy(scale = scale.coerceIn(0.55f, 1.8f)) else it }
        }
    }

    fun updateSelectedButtonAlpha(alpha: Float) {
        val id = _controlsEditor.value.selectedButton ?: return
        updateActiveControls { list, _ ->
            list.map { if (it.id == id) it.copy(alpha = alpha.coerceIn(0.2f, 1.0f)) else it }
        }
    }

    fun toggleSelectedButtonVisible() {
        val id = _controlsEditor.value.selectedButton ?: return
        updateActiveControls { list, _ ->
            list.map { if (it.id == id) it.copy(visible = !it.visible) else it }
        }
    }

    fun toggleSelectedButtonTurbo() {
        val id = _controlsEditor.value.selectedButton ?: return
        updateActiveControls { list, _ ->
            list.map { if (it.id == id) it.copy(turbo = !it.turbo) else it }
        }
    }

    fun setButtonVisible(id: TouchButtonId, visible: Boolean) {
        updateActiveControls { list, _ ->
            list.map { if (it.id == id) it.copy(visible = visible) else it }
        }
        if (visible) selectTouchButton(id)
    }

    fun applyLayoutPreset(preset: LayoutPreset) {
        updateLayout { state, layout ->
            val fresh = ControlLayoutConfig.presetFor(
                system = state.targetSystem,
                preset = preset,
                orientation = layout.orientation,
                leftHanded = layout.leftHanded,
                movementMode = layout.movementMode,
            )
            layout.copy(
                preset = preset,
                controls = fresh.controls,
                portraitControls = fresh.portraitControls,
            )
        }
    }

    fun setControlOrientation(orientation: ControlOrientation) {
        updateLayout { _, layout -> layout.copy(orientation = orientation) }
    }

    fun setLeftHanded(enabled: Boolean) {
        updateLayout { _, layout -> layout.copy(leftHanded = enabled) }
    }

    fun setButtonStyle(style: ButtonStyle) {
        updateLayout { _, layout -> layout.copy(buttonStyle = style) }
    }

    fun setButtonShape(shape: ButtonShape) {
        updateLayout { _, layout -> layout.copy(buttonShape = shape) }
    }

    fun setButtonColor(argb: Long?) {
        updateLayout { _, layout -> layout.copy(buttonColorArgb = argb) }
    }

    fun setMovementMode(mode: MovementMode) {
        updateLayout { state, layout ->
            val sys = state.targetSystem
            val effective = if (mode == MovementMode.DUAL_STICK && !sys.supportsDualAnalog) {
                MovementMode.SINGLE_STICK
            } else {
                mode
            }
            val showRight = effective == MovementMode.DUAL_STICK && sys.supportsDualAnalog
            val updatedLand = layout.controlsFor(ControlOrientation.LANDSCAPE, sys).map {
                if (it.id == TouchButtonId.RIGHT_STICK) it.copy(visible = showRight) else it
            }
            val updatedPort = layout.controlsFor(ControlOrientation.PORTRAIT, sys).map {
                if (it.id == TouchButtonId.RIGHT_STICK) it.copy(visible = showRight) else it
            }
            layout.copy(
                movementMode = effective,
                useAnalogStick = layout.copy(movementMode = effective).effectiveUsesAnalog(sys),
                controls = updatedLand,
                portraitControls = updatedPort,
            )
        }
    }

    fun setGlobalOpacity(opacity: Float) {
        updateLayout { _, layout -> layout.copy(globalOpacity = opacity.coerceIn(0.15f, 1.0f)) }
    }

    fun setGlobalScale(scale: Float) {
        updateLayout { _, layout -> layout.copy(globalScale = scale.coerceIn(0.6f, 1.6f)) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        updateLayout { _, layout -> layout.copy(hapticsEnabled = enabled) }
    }

    fun setHapticStrength(strength: HapticStrength) {
        updateLayout { _, layout -> layout.copy(hapticStrength = strength) }
    }

    fun setShowTouchControls(show: Boolean) {
        updateLayout { _, layout -> layout.copy(showTouchControls = show) }
    }

    fun setHideWhenGamepad(hide: Boolean) {
        updateLayout { _, layout -> layout.copy(hideWhenGamepadConnected = hide) }
    }

    fun setFloatingStick(floating: Boolean) {
        updateLayout { _, layout -> layout.copy(floatingStick = floating) }
    }

    fun setDeadzone(deadzone: Float) {
        updateLayout { _, layout -> layout.copy(deadzone = deadzone.coerceIn(0.05f, 0.6f)) }
    }

    fun setSensitivity(sensitivity: Float) {
        updateLayout { _, layout -> layout.copy(sensitivity = sensitivity.coerceIn(0.5f, 2.0f)) }
    }

    fun setTurboSpeedHz(hz: Int) {
        updateLayout { _, layout -> layout.copy(turboSpeedHz = hz.coerceIn(4, 24)) }
    }

    fun setAllowDiagonals(allow: Boolean) {
        updateLayout { _, layout -> layout.copy(allowDiagonals = allow) }
    }

    fun setSlideBetweenButtons(slide: Boolean) {
        updateLayout { _, layout -> layout.copy(slideBetweenButtons = slide) }
    }

    fun toggleAnalogStick() {
        val current = _controlsEditor.value.layout.useAnalogStick
        setMovementMode(if (current) MovementMode.DPAD else MovementMode.SINGLE_STICK)
    }

    fun toggleHaptics() {
        setHapticsEnabled(!_controlsEditor.value.layout.hapticsEnabled)
    }

    fun toggleShowHiddenControls() {
        _controlsEditor.update { it.copy(showHidden = !it.showHidden) }
    }

    fun resetControlsLayout() {
        updateLayout { state, layout ->
            ControlLayoutConfig.presetFor(
                system = state.targetSystem,
                preset = layout.preset,
                orientation = layout.orientation,
                leftHanded = false,
                movementMode = MovementMode.AUTO,
            )
        }
    }

    private fun updateActiveControls(
        transform: (List<com.example.domain.model.TouchControlSpec>, Boolean) -> List<com.example.domain.model.TouchControlSpec>,
    ) {
        updateLayout { state, layout ->
            val active = layout.controlsFor(layout.orientation, state.targetSystem)
            val updated = transform(active, layout.leftHanded)
            layout.withControlsFor(layout.orientation, updated)
        }
    }

    private fun updateLayout(transform: (ControlsEditorUiState, ControlLayoutConfig) -> ControlLayoutConfig) {
        _controlsEditor.update { state ->
            state.copy(layout = transform(state, state.layout))
        }
        scheduleControlsAutoSave()
    }

    private fun scheduleControlsAutoSave() {
        controlsAutoSaveJob?.cancel()
        controlsAutoSaveJob = viewModelScope.launch {
            delay(300L)
            persistControlsNow(showToast = false)
        }
    }

    fun startListeningForGamepadKey(action: String) {
        _controlsEditor.update { it.copy(listeningAction = if (it.listeningAction == action) null else action) }
    }

    fun onHardwareKeyCaptured(keyCode: Int): Boolean {
        val action = _controlsEditor.value.listeningAction ?: return false
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_UNKNOWN) {
            _controlsEditor.update { it.copy(listeningAction = null) }
            return false
        }
        _controlsEditor.update { state ->
            val updated = state.layout.gamepadBindings.toMutableMap()
            updated[action] = keyCode
            state.copy(
                layout = state.layout.copy(gamepadBindings = updated),
                listeningAction = null,
            )
        }
        scheduleControlsAutoSave()
        return true
    }

    fun resetGamepadBindings() {
        updateLayout { _, layout ->
            layout.copy(gamepadBindings = ControlLayoutConfig.defaultGamepadBindings())
        }
    }

    fun refreshConnectedGamepads() {
        val list = InputDevice.getDeviceIds().toList().mapNotNull { id ->
            val dev = InputDevice.getDevice(id) ?: return@mapNotNull null
            val src = dev.sources
            val isPad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (isPad) ConnectedGamepad(id = id, name = dev.name ?: "Controller #$id", isExternal = dev.isExternal) else null
        }
        _controlsEditor.update { it.copy(connectedGamepads = list) }
    }

    fun saveControlsLayout() {
        viewModelScope.launch { persistControlsNow(showToast = true) }
    }

    private suspend fun persistControlsNow(showToast: Boolean) {
        val state = _controlsEditor.value
        val key = state.targetGameId?.let { ApkadeRepository.gameProfileKey(it) }
            ?: ApkadeRepository.systemProfileKey(state.targetSystem)
        repo.saveControlLayout(key, state.targetSystem, state.layout)
        if (state.targetGameId != null && state.targetGameId == _converter.value.gameId) {
            _converter.update { it.copy(hasCustomLayout = true) }
        }
        if (showToast) {
            _events.emit(UiEvent.SnackbarRes(R.string.controls_saved_msg))
        }
    }

    // Settings & backup
    fun setLanguage(tag: String) {
        viewModelScope.launch { prefsRepo.setLanguageTag(tag) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun deleteBuildRecord(id: Long) {
        viewModelScope.launch { repo.deleteBuildRecord(id) }
    }

    fun clearBuildRecords() {
        viewModelScope.launch { repo.clearBuildRecords() }
    }

    fun exportProfiles(uri: Uri) {
        viewModelScope.launch {
            repo.exportControlProfilesToUri(uri).fold(
                onSuccess = { _events.emit(UiEvent.SnackbarRes(R.string.saves_exported_msg)) },
                onFailure = { err -> _events.emit(UiEvent.SnackbarText(err.message ?: "Export failed")) },
            )
        }
    }

    fun importProfiles(uri: Uri) {
        viewModelScope.launch {
            repo.importControlProfilesFromUri(uri).fold(
                onSuccess = { count -> _events.emit(UiEvent.SnackbarRes(R.string.saves_imported_msg, count.toString())) },
                onFailure = { err -> _events.emit(UiEvent.SnackbarText(err.message ?: "Import failed")) },
            )
        }
    }

    suspend fun currentLanguage(): String = prefsRepo.preferences.first().languageTag
}
