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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.apk.CoreBundleStatus
import com.example.domain.detector.RomDetector
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.CoreAvailability
import com.example.domain.model.DetectionMethod
import com.example.domain.model.DiscValidationResult
import com.example.ui.components.AdaptiveIconPreviewRow
import com.example.ui.components.ApkadeCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.OriginalControllerIllustration
import com.example.ui.components.OwnershipNoticeCard
import com.example.ui.components.PillShape
import com.example.ui.components.SelectablePillChip
import com.example.ui.components.StatusPill
import com.example.ui.components.formatFileSize
import com.example.ui.state.ConverterUiState
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeError
import com.example.ui.theme.ApkadeSuccess
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameTabScreen(
    state: ConverterUiState,
    bundleStatus: CoreBundleStatus,
    biosFiles: List<File>,
    savedGamesCount: Int,
    onPickFilesReplace: () -> Unit,
    onPickFilesAdd: () -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearAllFiles: () -> Unit,
    onSelectZipEntry: (String) -> Unit,
    onSelectSystem: (ConsoleSystem) -> Unit,
    onTitleChange: (String) -> Unit,
    onPackageChange: (String) -> Unit,
    onVersionNameChange: (String) -> Unit,
    onVersionCodeChange: (String) -> Unit,
    onPickIcon: () -> Unit,
    onClearIcon: () -> Unit,
    onPickBiosSlot: (String?) -> Unit,
    onRemoveBios: (String) -> Unit,
    onOpenLibrary: () -> Unit,
) {
    var showSystemPicker by remember { mutableStateOf(false) }
    var showFormatsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.selectedFiles.isEmpty()) {
            EmptyImportCard(
                isImporting = state.isImporting,
                onPickFiles = onPickFilesReplace,
                onShowFormats = { showFormatsSheet = true },
            )
            LibraryShortcutCard(
                savedGamesCount = savedGamesCount,
                onOpenLibrary = onOpenLibrary,
            )
            OwnershipNoticeCard(compact = true)
        } else {
            GameFilesCard(
                state = state,
                onReplace = onPickFilesReplace,
                onAdd = onPickFilesAdd,
                onRemoveFile = onRemoveFile,
                onClearAll = onClearAllFiles,
                onSelectZipEntry = onSelectZipEntry,
            )
            SystemSelectionCard(
                state = state,
                bundleStatus = bundleStatus,
                onOpenPicker = { showSystemPicker = true },
            )
            AppMetadataCard(
                state = state,
                onTitleChange = onTitleChange,
                onPackageChange = onPackageChange,
                onVersionNameChange = onVersionNameChange,
                onVersionCodeChange = onVersionCodeChange,
            )
            AdaptiveIconCard(
                state = state,
                onPickIcon = onPickIcon,
                onClearIcon = onClearIcon,
            )
            val sys = state.selectedSystem
            if (sys != null && sys.supportsOptionalBios) {
                OptionalBiosCard(
                    system = sys,
                    biosFiles = biosFiles,
                    onPickBiosSlot = onPickBiosSlot,
                    onRemoveBios = onRemoveBios,
                )
            }
            LibraryShortcutCard(
                savedGamesCount = savedGamesCount,
                onOpenLibrary = onOpenLibrary,
            )
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showSystemPicker) {
        SystemPickerSheet(
            selectedSystem = state.selectedSystem,
            bundleStatus = bundleStatus,
            onSelect = {
                showSystemPicker = false
                onSelectSystem(it)
            },
            onDismiss = { showSystemPicker = false },
        )
    }
    if (showFormatsSheet) {
        SupportedFormatsSheet(onDismiss = { showFormatsSheet = false })
    }
}

@Composable
private fun EmptyImportCard(
    isImporting: Boolean,
    onPickFiles: () -> Unit,
    onShowFormats: () -> Unit,
) {
    ApkadeCard(contentPadding = PaddingValues(20.dp)) {
        Text(
            text = stringResource(R.string.game_import_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.game_import_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            OriginalControllerIllustration()
        }
        Spacer(Modifier.height(18.dp))
        if (isImporting) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = ApkadeCyan, strokeWidth = 3.dp)
            }
        } else {
            GradientPrimaryButton(
                text = stringResource(R.string.game_pick_cta),
                onClick = onPickFiles,
                icon = Icons.Rounded.FolderOpen,
                modifier = Modifier.testTag("game_pick_file_button"),
            )
        }
        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = onShowFormats,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("game_show_formats_button"),
        ) {
            Text(
                text = stringResource(R.string.game_show_formats),
                color = ApkadeCyan,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun LibraryShortcutCard(
    savedGamesCount: Int,
    onOpenLibrary: () -> Unit,
) {
    ApkadeCard(
        onClick = onOpenLibrary,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier.testTag("game_open_library_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApkadeViolet.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.GridView, contentDescription = null, tint = ApkadeCyan, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.game_open_library),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.library_game_count, savedGamesCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameFilesCard(
    state: ConverterUiState,
    onReplace: () -> Unit,
    onAdd: () -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearAll: () -> Unit,
    onSelectZipEntry: (String) -> Unit,
) {
    val primaryPath = state.discValidation?.primaryFile?.localPath ?: state.localRomPath
    ApkadeCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = stringResource(R.string.game_files_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.game_disc_tip),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))

        if (state.isImporting) {
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ApkadeCyan, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
            }
        }

        state.selectedFiles.forEachIndexed { idx, file ->
            if (idx > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
            val isPrimary = file.localPath == primaryPath && state.selectedFiles.size > 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = ApkadeCyan,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = file.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isPrimary) {
                            StatusPill(stringResource(R.string.game_file_primary), ApkadeCyan)
                        }
                    }
                    Text(
                        text = formatFileSize(file.sizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onRemoveFile(file.localPath) }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_remove_file),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        state.discValidation?.let { validation ->
            DiscValidationBanner(validation, state.selectedFiles.size)
        }

        val det = state.detection
        if (det != null && det.zipRomCandidates.size > 1 && !det.isDiscZipBundle) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.convert_zip_entries, det.effectiveRomName),
                style = MaterialTheme.typography.labelMedium,
                color = ApkadeCyan,
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                det.zipRomCandidates.take(8).forEach { entry ->
                    SelectablePillChip(
                        text = entry.substringAfterLast('/'),
                        selected = entry == det.zipEntryName,
                        onClick = { onSelectZipEntry(entry) },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedButton(
                onClick = onReplace,
                shape = PillShape,
                border = BorderStroke(1.dp, ApkadeCyan.copy(alpha = 0.6f)),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("game_change_files_button"),
            ) {
                Text(stringResource(R.string.game_change_files), color = ApkadeCyan, fontWeight = FontWeight.SemiBold)
            }
            TextButton(
                onClick = onAdd,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("game_add_files_button"),
            ) {
                Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.game_add_files), color = MaterialTheme.colorScheme.onSurface)
            }
            TextButton(
                onClick = onClearAll,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("game_remove_all_button"),
            ) {
                Text(stringResource(R.string.game_remove_all), color = ApkadeError)
            }
        }
    }
}

@Composable
private fun DiscValidationBanner(validation: DiscValidationResult, fileCount: Int) {
    val hasIssues = validation.missingFiles.isNotEmpty() || validation.unsafeReferences.isNotEmpty()
    if (hasIssues) {
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ApkadeError.copy(alpha = 0.14f))
                .border(1.dp, ApkadeError.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (validation.missingFiles.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = ApkadeError, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.game_disc_missing_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = ApkadeError,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = validation.missingFiles.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (validation.unsafeReferences.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.game_disc_unsafe_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = ApkadeError,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    } else if (validation.optionalMissingFiles.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ApkadeWarning.copy(alpha = 0.13f))
                .border(1.dp, ApkadeWarning.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.WarningAmber, null, tint = ApkadeWarning, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.game_disc_optional_missing, validation.optionalMissingFiles.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    } else if (validation.referencedCount > 0 && fileCount > 1) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ApkadeSuccess.copy(alpha = 0.12f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CheckCircle, null, tint = ApkadeSuccess, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.game_disc_verified, fileCount),
                style = MaterialTheme.typography.labelMedium,
                color = ApkadeSuccess,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun SystemSelectionCard(
    state: ConverterUiState,
    bundleStatus: CoreBundleStatus,
    onOpenPicker: () -> Unit,
) {
    val sys = state.selectedSystem
    val det = state.detection
    ApkadeCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = stringResource(R.string.game_system_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenPicker)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("game_system_picker_row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sys != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(sys.gradientColors)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(sys.shortName, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.game_system_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = sys?.displayName ?: stringResource(R.string.convert_unknown_system),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (sys != null) {
                val core = if (det != null) sys.resolveCoreForRom(det.effectiveRomName, det.detailNote) else sys.primaryCore
                val avail = if (core != null) bundleStatus.availabilityForCore(sys, core) else CoreAvailability.COMING_SOON
                val (badge, color) = when (avail) {
                    CoreAvailability.READY -> stringResource(R.string.status_ready) to ApkadeSuccess
                    CoreAvailability.CORE_NOT_BUNDLED -> stringResource(R.string.status_core_missing) to ApkadeWarning
                    CoreAvailability.COMING_SOON -> stringResource(R.string.status_coming_soon) to MaterialTheme.colorScheme.onSurfaceVariant
                }
                StatusPill(badge, color)
                Spacer(Modifier.width(6.dp))
            }
            Icon(Icons.Rounded.ExpandMore, contentDescription = stringResource(R.string.convert_choose_system), tint = ApkadeCyan)
        }
        Spacer(Modifier.height(8.dp))
        val confidenceText = when {
            state.manualOverride -> stringResource(R.string.convert_confidence_manual)
            det?.method == DetectionMethod.HEADER -> stringResource(R.string.convert_confidence_header, det.confidence)
            det?.method == DetectionMethod.EXTENSION -> stringResource(R.string.convert_confidence_extension, det.confidence)
            else -> stringResource(R.string.game_system_verify_hint)
        }
        Text(
            text = confidenceText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sys != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.game_supported_exts),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = sys.extensions.joinToString("  ") { ".$it" },
                    style = MaterialTheme.typography.bodySmall,
                    color = ApkadeCyan.copy(alpha = 0.9f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AppMetadataCard(
    state: ConverterUiState,
    onTitleChange: (String) -> Unit,
    onPackageChange: (String) -> Unit,
    onVersionNameChange: (String) -> Unit,
    onVersionCodeChange: (String) -> Unit,
) {
    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ApkadeCyan,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedLabelColor = ApkadeCyan,
    )
    val pkgValid = state.packageId.isBlank() || RomDetector.isValidPackageId(state.packageId)
    val verNameValid = state.versionName.isBlank() || RomDetector.isValidVersionName(state.versionName.trim())
    val verCodeValid = state.versionCodeText.isBlank() || state.versionCodeInt != null

    ApkadeCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = stringResource(R.string.game_metadata_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = state.appTitle,
            onValueChange = onTitleChange,
            label = { Text(stringResource(R.string.convert_app_name)) },
            placeholder = { Text(stringResource(R.string.convert_app_name_hint)) },
            singleLine = true,
            shape = fieldShape,
            colors = fieldColors,
            supportingText = { Text("${state.appTitle.length}/30") },
            modifier = Modifier.fillMaxWidth().testTag("game_title_input"),
        )
        Spacer(Modifier.height(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = state.packageId,
                onValueChange = onPackageChange,
                label = { Text(stringResource(R.string.convert_package_id)) },
                placeholder = { Text("com.apkade.mygame") },
                singleLine = true,
                isError = !pkgValid,
                supportingText = if (!pkgValid) {
                    { Text(stringResource(R.string.error_invalid_package)) }
                } else null,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("game_package_input"),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = state.versionName,
                    onValueChange = onVersionNameChange,
                    label = { Text(stringResource(R.string.game_version_name)) },
                    placeholder = { Text("1.0") },
                    singleLine = true,
                    isError = !verNameValid,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f).testTag("game_version_name_input"),
                )
                OutlinedTextField(
                    value = state.versionCodeText,
                    onValueChange = onVersionCodeChange,
                    label = { Text(stringResource(R.string.game_version_code)) },
                    placeholder = { Text("1") },
                    singleLine = true,
                    isError = !verCodeValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f).testTag("game_version_code_input"),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptiveIconCard(
    state: ConverterUiState,
    onPickIcon: () -> Unit,
    onClearIcon: () -> Unit,
) {
    val sys = state.selectedSystem ?: ConsoleSystem.GBA
    ApkadeCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = stringResource(R.string.game_icon_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.game_icon_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        AdaptiveIconPreviewRow(
            customIconPath = state.customIconPath,
            system = sys,
            title = state.appTitle,
        )
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(
                onClick = onPickIcon,
                shape = PillShape,
                border = BorderStroke(1.dp, ApkadeCyan.copy(alpha = 0.6f)),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("game_pick_icon_button"),
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, tint = ApkadeCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.game_icon_pick), color = ApkadeCyan)
            }
            if (!state.customIconPath.isNullOrBlank()) {
                TextButton(
                    onClick = onClearIcon,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.game_icon_restore), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun OptionalBiosCard(
    system: ConsoleSystem,
    biosFiles: List<File>,
    onPickBiosSlot: (String?) -> Unit,
    onRemoveBios: (String) -> Unit,
) {
    val noteRes = when (system) {
        ConsoleSystem.PS1 -> R.string.convert_bios_note_ps1
        ConsoleSystem.DS -> R.string.convert_bios_note_ds
        else -> R.string.convert_bios_note_optional
    }
    val byLower = biosFiles.associateBy { it.name.lowercase() }
    val slotLowerNames = system.biosSlots.mapTo(HashSet()) { it.fileName.lowercase() }
    val extraFiles = biosFiles.filter { it.name.lowercase() !in slotLowerNames }

    ApkadeCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Memory, null, tint = ApkadeCyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.convert_bios_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(noteRes, system.expectedBiosHint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        system.biosSlots.forEachIndexed { idx, slot ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            val matched = byLower[slot.fileName.lowercase()]
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(slot.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = matched?.let { formatFileSize(it.length()) } ?: stringResource(R.string.game_bios_not_set),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (matched != null) ApkadeSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (matched != null) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = ApkadeSuccess, modifier = Modifier.size(18.dp))
                    IconButton(onClick = { onRemoveBios(matched.name) }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.cd_remove_bios), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    TextButton(
                        onClick = { onPickBiosSlot(slot.fileName) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.game_bios_pick), color = ApkadeCyan, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        extraFiles.forEach { file ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(file.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(formatFileSize(file.length()), style = MaterialTheme.typography.bodySmall, color = ApkadeSuccess)
                }
                IconButton(onClick = { onRemoveBios(file.name) }) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.cd_remove_bios))
                }
            }
        }
        TextButton(
            onClick = { onPickBiosSlot(null) },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
            Icon(Icons.Rounded.Add, null, tint = ApkadeCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.convert_bios_add), color = ApkadeCyan)
        }
    }
}
