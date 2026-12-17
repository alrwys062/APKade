package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.apk.CoreBundleStatus
import com.example.data.apk.ManagedSigningKey
import com.example.data.local.BuildRecordEntity
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.CoreAvailability
import com.example.domain.model.OpenSourceNotices
import com.example.ui.components.ApkadeCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.OwnershipNoticeCard
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeError
import com.example.ui.theme.ApkadeSuccess
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning
import java.io.File

@Composable
fun BuildHistoryScreen(
    records: List<BuildRecordEntity>,
    onBack: () -> Unit,
    onInstallApk: (String, String) -> Unit,
    onExportApk: (String, String) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearAll: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(
            title = stringResource(R.string.settings_history),
            onBack = onBack,
            trailing = {
                if (records.isNotEmpty()) {
                    IconButton(onClick = onClearAll) {
                        Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.cd_delete), tint = ApkadeError)
                    }
                }
            },
        )
        if (records.isEmpty()) {
            ApkadeCard(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(records, key = { it.id }) { rec ->
                    val sys = ConsoleSystem.fromId(rec.systemId)
                    val apkExists = rec.apkPath?.let { File(it).isFile } == true
                    ApkadeCard(contentPadding = PaddingValues(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.gameTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${sys.shortName} · ${rec.coreName} · ${formatTimestamp(rec.createdAtMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = stringResource(if (rec.success) R.string.status_success else R.string.status_failed),
                                accent = if (rec.success) ApkadeSuccess else ApkadeError,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = rec.packageId + (rec.apkSizeBytes?.let { " · ${formatFileSize(it)}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!rec.message.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(rec.message, style = MaterialTheme.typography.bodySmall, color = ApkadeError)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (rec.success && apkExists && rec.apkPath != null) {
                                IconButton(onClick = { onInstallApk(rec.apkPath, rec.packageId) }) {
                                    Icon(Icons.Rounded.Download, stringResource(R.string.cd_install), tint = ApkadeCyan)
                                }
                                IconButton(onClick = { onExportApk(rec.apkPath, rec.gameTitle) }) {
                                    Icon(Icons.Rounded.SaveAlt, stringResource(R.string.cd_export))
                                }
                            }
                            IconButton(onClick = { onDeleteRecord(rec.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.cd_delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SigningKeysScreen(
    keys: List<ManagedSigningKey>,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(
            title = stringResource(R.string.settings_keys),
            onBack = onBack,
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                ApkadeCard(borderColor = ApkadeCyan.copy(alpha = 0.35f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Key, null, tint = ApkadeCyan)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.keys_explanation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (keys.isEmpty()) {
                item {
                    ApkadeCard {
                        Text(
                            text = stringResource(R.string.keys_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(keys, key = { it.alias }) { key ->
                    ApkadeCard {
                        Text(
                            text = key.subject,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = key.alias,
                            style = MaterialTheme.typography.bodySmall,
                            color = ApkadeCyan,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${stringResource(R.string.keys_fingerprint)}: ${key.sha256Fingerprint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SavesBackupScreen(
    onBack: () -> Unit,
    onExportProfiles: () -> Unit,
    onImportProfiles: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(
            title = stringResource(R.string.saves_title),
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ApkadeCard {
                Text(
                    text = stringResource(R.string.saves_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GradientPrimaryButton(
                text = stringResource(R.string.saves_export_profiles),
                icon = Icons.Rounded.FileUpload,
                onClick = onExportProfiles,
                modifier = Modifier.testTag("export_profiles_btn"),
            )
            OutlinedButton(
                onClick = onImportProfiles,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("import_profiles_btn"),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, ApkadeCyan.copy(alpha = 0.6f)),
            ) {
                Icon(Icons.Rounded.FileDownload, null, tint = ApkadeCyan, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.saves_import_profiles), color = ApkadeCyan)
            }
        }
    }
}

@Composable
fun LicensesScreen(
    bundleStatus: CoreBundleStatus,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(
            title = stringResource(R.string.licenses_title),
            onBack = onBack,
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { OwnershipNoticeCard() }
            item {
                ApkadeCard(borderColor = ApkadeSuccess.copy(alpha = 0.35f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = ApkadeSuccess)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.licenses_commercial_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(ConsoleSystem.orderedShowcase, key = { it.id }) { sys ->
                val availability = bundleStatus.availabilityFor(sys)
                ApkadeCard(contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${sys.coreName} · ${sys.shortName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${sys.coreLicense} · ${stringResource(R.string.licenses_commercial_ok)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ApkadeCyan,
                            )
                        }
                        val (label, color) = when (availability) {
                            CoreAvailability.READY -> stringResource(R.string.status_ready) to ApkadeSuccess
                            CoreAvailability.CORE_NOT_BUNDLED -> stringResource(R.string.status_core_missing) to ApkadeWarning
                            CoreAvailability.COMING_SOON -> stringResource(R.string.status_coming_soon) to ApkadeViolet
                        }
                        StatusPill(label, color)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = sys.coreSourceUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.licenses_excluded_heading),
                    style = MaterialTheme.typography.titleSmall,
                    color = ApkadeWarning,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
            items(OpenSourceNotices.excludedCores, key = { it.name }) { ex ->
                ApkadeCard(contentPadding = PaddingValues(14.dp)) {
                    Text("${ex.name} (${ex.system})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${ex.reason} → ${ex.replacement}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(OpenSourceNotices.libraries, key = { it.name }) { lib ->
                ApkadeCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(lib.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusPill(lib.license, ApkadeCyan)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(lib.role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(lib.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
