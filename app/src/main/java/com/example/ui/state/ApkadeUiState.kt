package com.example.ui.state

import androidx.annotation.StringRes
import com.example.data.apk.BuildProgress
import com.example.data.apk.BuiltApkArtifact
import com.example.data.apk.CoreCatalog
import com.example.data.apk.StorageCheckResult
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.ControlLayoutConfig
import com.example.domain.model.DiscValidationResult
import com.example.domain.model.GraphicsConfig
import com.example.domain.model.RomDetectionResult
import com.example.domain.model.SelectedGameFile
import com.example.domain.model.TouchButtonId

enum class ControlsTab { TOUCH, GAMEPAD }

data class ConnectedGamepad(
    val id: Int,
    val name: String,
    val isExternal: Boolean,
)

data class ConverterUiState(
    val gameId: String? = null,
    val localRomPath: String? = null,
    val sourceFileName: String = "",
    val selectedFiles: List<SelectedGameFile> = emptyList(),
    val discValidation: DiscValidationResult? = null,
    val detection: RomDetectionResult? = null,
    val selectedSystem: ConsoleSystem? = null,
    val manualOverride: Boolean = false,
    val appTitle: String = "",
    val packageId: String = "",
    val versionName: String = "1.0",
    val versionCodeText: String = "1",
    val inGameLanguage: String = "system",
    val targetAbis: Set<String> = setOf(CoreCatalog.ABI_ARM64),
    val universalApk: Boolean = false,
    val customIconPath: String? = null,
    val graphics: GraphicsConfig = GraphicsConfig(),
    val hasCustomLayout: Boolean = false,
    val isImporting: Boolean = false,
    val isBuilding: Boolean = false,
    val buildProgress: BuildProgress? = null,
    val builtApkPath: String? = null,
    val builtApkSizeBytes: Long? = null,
    val builtArtifacts: List<BuiltApkArtifact> = emptyList(),
    val builtKeyFingerprint: String? = null,
    val buildError: String? = null,
    val buildErrorLog: String? = null,
    val storageCheck: StorageCheckResult? = null,
    val preferredSystemHint: ConsoleSystem? = null,
) {
    val versionCodeInt: Int?
        get() = versionCodeText.trim().toIntOrNull()?.takeIf { it in 1..2_100_000_000 }

    val totalSelectedBytes: Long
        get() = if (selectedFiles.isNotEmpty()) {
            selectedFiles.sumOf { it.sizeBytes }
        } else {
            detection?.romSizeBytes ?: 0L
        }

    val resolvedCoreName: String
        get() {
            val sys = selectedSystem ?: return "—"
            val det = detection
            return if (det != null) {
                sys.resolveCoreForRom(det.effectiveRomName, det.detailNote).coreName
            } else {
                sys.coreName
            }
        }

    val resolvedCoreId: String
        get() {
            val sys = selectedSystem ?: return ""
            val det = detection
            return if (det != null) {
                sys.resolveCoreForRom(det.effectiveRomName, det.detailNote).coreId
            } else {
                sys.coreId
            }
        }
}

data class ControlsEditorUiState(
    val targetGameId: String? = null,
    val targetGameTitle: String? = null,
    val targetSystem: ConsoleSystem = ConsoleSystem.GBA,
    val layout: ControlLayoutConfig = ControlLayoutConfig.defaultFor(ConsoleSystem.GBA),
    val selectedButton: TouchButtonId? = TouchButtonId.A,
    val showHidden: Boolean = false,
    val activeTab: ControlsTab = ControlsTab.TOUCH,
    val listeningAction: String? = null,
    val connectedGamepads: List<ConnectedGamepad> = emptyList(),
)

sealed interface UiEvent {
    data class SnackbarRes(@StringRes val resId: Int, val arg: String? = null) : UiEvent
    data class SnackbarText(val text: String) : UiEvent
    data object RequestInstallPermission : UiEvent
}
