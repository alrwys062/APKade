package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.apk.BuildStage
import com.example.data.apk.BuiltApkArtifact
import com.example.data.apk.CoreBundleStatus
import com.example.data.apk.CoreCatalog
import com.example.data.apk.DeviceHardwareProfile
import com.example.data.local.PreferencesRepository
import com.example.domain.detector.RomDetector
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.CoreAvailability
import com.example.ui.components.ApkadeCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.GradientProgressBar
import com.example.ui.components.LabeledSwitchRow
import com.example.ui.components.OwnershipNoticeCard
import com.example.ui.components.PillShape
import com.example.ui.components.SelectablePillChip
import com.example.ui.components.StatusPill
import com.example.ui.components.formatAbiLabel
import com.example.ui.components.formatFileSize
import com.example.ui.state.ConverterUiState
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeError
import com.example.ui.theme.ApkadeSuccess
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildTabScreen(
    state: ConverterUiState,
    bundleStatus: CoreBundleStatus,
    hardwareProfile: DeviceHardwareProfile,
    installedPackages: Set<String>,
    onGoToGameTab: () -> Unit,
    onInGameLanguageChange: (String) -> Unit,
    onToggleAbi: (String) -> Unit,
    onUniversalApkChange: (Boolean) -> Unit,
    onRefreshStorage: () -> Unit,
    onBuildClick: () -> Unit,
    onInstallApk: (String, String) -> Unit,
    onShareApk: (String, String) -> Unit,
    onExportApk: (String, String) -> Unit,
    onLaunchGame: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var langMenuOpen by remember { mutableStateOf(false) }
    var errorExpanded by remember { mutableStateOf(false) }
    var logCopied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.localRomPath == null) {
            ApkadeCard(contentPadding = PaddingValues(22.dp)) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ApkadeViolet.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SportsEsports, null, tint = ApkadeCyan, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.build_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.build_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                GradientPrimaryButton(
                    text = stringResource(R.string.build_go_to_game),
                    onClick = onGoToGameTab,
                    modifier = Modifier.testTag("build_go_to_game_button"),
                )
            }
            OwnershipNoticeCard()
            return
        }

        val sys = state.selectedSystem
        val coreSpec = sys?.let {
            val det = state.detection
            if (det != null) it.resolveCoreForRom(det.effectiveRomName, det.detailNote) else it.primaryCore
        }
        val arm32SupportedByCore = coreSpec != null && ConsoleSystem.supportsArm32(coreSpec.coreId)
        val arm32Bundled = coreSpec != null && bundleStatus.isAbiBundled(coreSpec, CoreCatalog.ABI_ARM32)
        val arm64Avail = if (sys != null && coreSpec != null) {
            bundleStatus.availabilityForCore(sys, coreSpec, CoreCatalog.ABI_ARM64)
        } else {
            CoreAvailability.COMING_SOON
        }
        val primaryAvail = if (CoreCatalog.ABI_ARM64 in state.targetAbis) {
            arm64Avail
        } else if (sys != null && coreSpec != null) {
            bundleStatus.availabilityForCore(sys, coreSpec, CoreCatalog.ABI_ARM32)
        } else {
            CoreAvailability.COMING_SOON
        }

        // Game summary card
        ApkadeCard(contentPadding = PaddingValues(18.dp)) {
            Text(
                text = stringResource(R.string.build_summary_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            SummaryRow(stringResource(R.string.convert_app_name), state.appTitle.ifBlank { "—" })
            SummaryRow(stringResource(R.string.detail_package_label), state.packageId.ifBlank { "—" }, forceLtr = true)
            SummaryRow(stringResource(R.string.game_system_title), sys?.displayName ?: "—")
            SummaryRow(stringResource(R.string.detail_core_label), state.resolvedCoreName)
            SummaryRow(
                stringResource(R.string.build_version_label),
                "${state.versionName.ifBlank { "1.0" }} (${state.versionCodeText.ifBlank { "1" }})",
                forceLtr = true,
                showDivider = false,
            )
        }

        // In-game menu language card
        val currentLangLabel = PreferencesRepository.supportedLanguages
            .firstOrNull { it.first == state.inGameLanguage }?.second
            ?: stringResource(R.string.settings_lang_system)
        ApkadeCard(contentPadding = PaddingValues(18.dp)) {
            Text(
                text = stringResource(R.string.build_ingame_lang_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .clickable { langMenuOpen = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("build_ingame_lang_dropdown"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(currentLangLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.ExpandMore, null, tint = ApkadeCyan)
                }
                DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                    PreferencesRepository.supportedLanguages.forEach { (tag, native) ->
                        DropdownMenuItem(
                            text = { Text(native ?: stringResource(R.string.settings_lang_system)) },
                            onClick = {
                                langMenuOpen = false
                                onInGameLanguageChange(tag)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.build_ingame_lang_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Architecture selector card
        ApkadeCard(contentPadding = PaddingValues(18.dp)) {
            Text(
                text = stringResource(R.string.build_arch_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SelectablePillChip(
                    text = "${stringResource(R.string.build_arch_64)} (arm64-v8a)",
                    selected = CoreCatalog.ABI_ARM64 in state.targetAbis,
                    onClick = { onToggleAbi(CoreCatalog.ABI_ARM64) },
                    modifier = Modifier.testTag("build_abi_arm64_chip"),
                )
                SelectablePillChip(
                    text = "${stringResource(R.string.build_arch_32)} (armeabi-v7a)",
                    selected = CoreCatalog.ABI_ARM32 in state.targetAbis,
                    enabled = arm32SupportedByCore && arm32Bundled,
                    onClick = { onToggleAbi(CoreCatalog.ABI_ARM32) },
                    modifier = Modifier.testTag("build_abi_arm32_chip"),
                )
            }
            if (coreSpec != null && !arm32SupportedByCore) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.build_arch_64_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApkadeWarning,
                )
            } else if (coreSpec != null && !arm32Bundled) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.build_arch_32_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApkadeWarning,
                )
            }
            if (state.targetAbis.size > 1) {
                Spacer(Modifier.height(10.dp))
                LabeledSwitchRow(
                    title = stringResource(R.string.build_universal_apk),
                    subtitle = stringResource(R.string.build_universal_apk_sub),
                    checked = state.universalApk,
                    onCheckedChange = onUniversalApkChange,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.build_device_abis, hardwareProfile.supportedAbis.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Storage space check card
        val storage = state.storageCheck
        ApkadeCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val ok = storage?.hasEnough != false
                Icon(
                    imageVector = Icons.Rounded.Storage,
                    contentDescription = null,
                    tint = if (ok) ApkadeSuccess else ApkadeError,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.build_storage_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (storage != null) {
                        Text(
                            text = stringResource(
                                if (storage.hasEnough) R.string.build_storage_ok else R.string.build_storage_low,
                                formatFileSize(storage.availableBytes),
                                formatFileSize(storage.requiredBytes),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (storage.hasEnough) ApkadeSuccess else ApkadeError,
                        )
                    }
                }
                IconButton(onClick = onRefreshStorage) {
                    Icon(Icons.Rounded.Refresh, stringResource(R.string.action_retry), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Core missing / coming soon banner
        if (primaryAvail != CoreAvailability.READY && sys != null) {
            ApkadeCard(
                contentPadding = PaddingValues(14.dp),
                borderColor = ApkadeWarning.copy(alpha = 0.5f),
            ) {
                Text(
                    text = if (primaryAvail == CoreAvailability.CORE_NOT_BUNDLED) {
                        stringResource(R.string.convert_core_missing_banner, state.resolvedCoreName)
                    } else {
                        stringResource(R.string.convert_coming_soon_banner, sys.displayName, state.resolvedCoreName)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ApkadeWarning,
                )
            }
        }

        // Primary Build button + progress
        val validInputs = state.appTitle.isNotBlank() &&
            RomDetector.isValidPackageId(state.packageId) &&
            RomDetector.isValidVersionName(state.versionName.trim()) &&
            state.versionCodeInt != null &&
            state.discValidation?.hasBlockingIssues != true
        val canBuild = !state.isBuilding &&
            primaryAvail == CoreAvailability.READY &&
            validInputs &&
            (storage == null || storage.hasEnough)

        GradientPrimaryButton(
            text = if (state.isBuilding) {
                stringResource(R.string.convert_building_percent, state.buildProgress?.percent ?: 0)
            } else {
                stringResource(R.string.build_cta)
            },
            onClick = onBuildClick,
            enabled = canBuild,
            icon = Icons.Rounded.Build,
            modifier = Modifier.testTag("build_apk_button"),
        )

        val progress = state.buildProgress
        if (progress != null && (state.isBuilding || progress.percent >= 100)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GradientProgressBar(progress = progress.percent / 100f)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = buildStageLabel(progress.stage, progress.coreName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${progress.percent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApkadeCyan,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Expandable / copyable error log
        if (!state.buildError.isNullOrBlank()) {
            ApkadeCard(
                contentPadding = PaddingValues(16.dp),
                borderColor = ApkadeError.copy(alpha = 0.55f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = ApkadeError, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.convert_build_failed),
                        style = MaterialTheme.typography.titleSmall,
                        color = ApkadeError,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(state.buildError, style = MaterialTheme.typography.bodySmall)
                if (!state.buildErrorLog.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { errorExpanded = !errorExpanded },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(
                                stringResource(if (errorExpanded) R.string.build_error_hide_log else R.string.build_error_show_log),
                                color = ApkadeCyan,
                            )
                        }
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.buildErrorLog))
                                logCopied = true
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = ApkadeCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(if (logCopied) R.string.build_error_copied else R.string.build_error_copy),
                                color = ApkadeCyan,
                            )
                        }
                    }
                    if (errorExpanded) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = state.buildErrorLog,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .padding(10.dp),
                            )
                        }
                    }
                }
            }
        }

        // Built APK artifacts
        if (state.builtArtifacts.isNotEmpty() && !state.isBuilding) {
            BuiltArtifactsSection(
                artifacts = state.builtArtifacts,
                packageId = state.packageId,
                appTitle = state.appTitle,
                isInstalled = state.packageId in installedPackages,
                keyFingerprint = state.builtKeyFingerprint,
                onInstall = onInstallApk,
                onShare = onShareApk,
                onExport = onExportApk,
                onLaunch = onLaunchGame,
            )
        }

        OwnershipNoticeCard()
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    forceLtr: Boolean = false,
    showDivider: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        val valueContent: @Composable () -> Unit = {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (forceLtr) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    valueContent()
                }
            } else {
                valueContent()
            }
        }
    }
    if (showDivider) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuiltArtifactsSection(
    artifacts: List<BuiltApkArtifact>,
    packageId: String,
    appTitle: String,
    isInstalled: Boolean,
    keyFingerprint: String?,
    onInstall: (String, String) -> Unit,
    onShare: (String, String) -> Unit,
    onExport: (String, String) -> Unit,
    onLaunch: (String) -> Unit,
) {
    val cleanBase = appTitle.ifBlank { packageId }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, tint = ApkadeSuccess, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.build_artifacts_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ApkadeSuccess,
            )
        }
        artifacts.forEach { artifact ->
            ApkadeCard(
                contentPadding = PaddingValues(16.dp),
                borderColor = ApkadeSuccess.copy(alpha = 0.4f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatusPill(formatAbiLabel(artifact.abiLabel), ApkadeCyan)
                    Text(
                        text = formatFileSize(artifact.apkSizeBytes),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onInstall(artifact.apkFile.absolutePath, packageId) },
                        shape = PillShape,
                        border = BorderStroke(1.dp, ApkadeSuccess.copy(alpha = 0.7f)),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("build_install_${artifact.abiLabel}"),
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = ApkadeSuccess, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(if (isInstalled) R.string.detail_update else R.string.detail_install),
                            color = ApkadeSuccess,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = { onShare(artifact.apkFile.absolutePath, cleanBase) },
                        shape = PillShape,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.detail_share_apk))
                    }
                    OutlinedButton(
                        onClick = {
                            val exportName = if (artifacts.size > 1) "${cleanBase}_${artifact.abiLabel}" else cleanBase
                            onExport(artifact.apkFile.absolutePath, exportName)
                        },
                        shape = PillShape,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(Icons.Rounded.SaveAlt, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.detail_export_apk))
                    }
                    if (isInstalled) {
                        OutlinedButton(
                            onClick = { onLaunch(packageId) },
                            shape = PillShape,
                            border = BorderStroke(1.dp, ApkadeCyan.copy(alpha = 0.7f)),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = ApkadeCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.detail_launch), color = ApkadeCyan)
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = buildString {
                    append(stringResource(R.string.detail_key_reused))
                    if (!keyFingerprint.isNullOrBlank()) append(" · ${keyFingerprint.take(16)}…")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun buildStageLabel(stage: BuildStage, coreName: String): String = when (stage) {
    BuildStage.PREPARING -> stringResource(R.string.convert_stage_preparing)
    BuildStage.COPYING_TEMPLATE -> stringResource(R.string.convert_stage_template)
    BuildStage.ADDING_ROM -> stringResource(R.string.convert_stage_rom)
    BuildStage.EMBEDDING_CORE -> stringResource(R.string.build_stage_core_generic, coreName)
    BuildStage.PATCHING_MANIFEST -> stringResource(R.string.convert_stage_manifest)
    BuildStage.GENERATING_ICONS -> stringResource(R.string.convert_stage_icon)
    BuildStage.ALIGNING -> stringResource(R.string.convert_stage_align)
    BuildStage.SIGNING -> stringResource(R.string.convert_stage_sign)
    BuildStage.FINALIZING -> stringResource(R.string.convert_stage_verify)
}
