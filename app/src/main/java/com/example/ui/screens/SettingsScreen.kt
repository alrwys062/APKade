package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.apk.CoreBundleStatus
import com.example.data.apk.DeviceHardwareProfile
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.ui.components.ApkadeCard
import com.example.ui.components.OwnershipNoticeCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TELEGRAM_CHANNEL_NAME
import com.example.ui.components.TelegramBadgeIcon
import com.example.ui.components.formatFileSize
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeSuccess
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning
import com.example.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    bundleStatus: CoreBundleStatus,
    hardwareProfile: DeviceHardwareProfile,
    historyCount: Int,
    gamesCount: Int = 0,
    onLanguageSelected: (String) -> Unit,
    onThemeSelected: (ThemeMode) -> Unit,
    onOpenTelegram: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenHistory: () -> Unit,
    onOpenKeys: () -> Unit,
    onOpenSaves: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    val currentLangLabel = PreferencesRepository.supportedLanguages
        .firstOrNull { it.first == preferences.languageTag }?.second
        ?: stringResource(R.string.settings_lang_system)
    val currentThemeLabel = when (preferences.themeMode) {
        ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
        ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
        ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("settings_title"),
        )

        SettingsSectionLabel(stringResource(R.string.settings_section_general))
        ApkadeCard(contentPadding = PaddingValues(vertical = 4.dp)) {
            SettingsRow(
                icon = Icons.Rounded.Language,
                title = stringResource(R.string.settings_language),
                subtitle = currentLangLabel,
                onClick = { showLanguageDialog = true },
                modifier = Modifier.testTag("settings_language_row"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRow(
                icon = Icons.Rounded.DarkMode,
                title = stringResource(R.string.settings_theme),
                subtitle = currentThemeLabel,
                onClick = { showThemeDialog = true },
                modifier = Modifier.testTag("settings_theme_row"),
            )
        }

        SettingsSectionLabel(stringResource(R.string.settings_section_community))
        ApkadeCard(
            onClick = onOpenTelegram,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            borderColor = ApkadeCyan.copy(alpha = 0.45f),
            modifier = Modifier.testTag("settings_telegram_card"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TelegramBadgeIcon(modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = TELEGRAM_CHANNEL_NAME,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.telegram_card_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_telegram_channel),
                    tint = ApkadeCyan,
                )
            }
        }

        SettingsSectionLabel(stringResource(R.string.settings_section_device))
        ApkadeCard(contentPadding = PaddingValues(vertical = 4.dp)) {
            SettingsRow(
                icon = Icons.Rounded.Memory,
                title = stringResource(R.string.settings_device_info),
                subtitle = stringResource(
                    R.string.settings_device_summary,
                    hardwareProfile.primaryAbi,
                    hardwareProfile.cpuCores,
                    formatFileSize(hardwareProfile.totalRamBytes),
                ),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRow(
                icon = Icons.Rounded.Android,
                title = stringResource(R.string.settings_template_status),
                subtitle = stringResource(
                    R.string.settings_cores_bundled_dual,
                    bundleStatus.bundledSystemCount,
                    bundleStatus.totalSystemCount,
                    bundleStatus.bundledArm32CoreCount,
                ),
                trailing = {
                    val (label, color) = if (bundleStatus.templateBundled &&
                        bundleStatus.bundledSystemCount == bundleStatus.totalSystemCount
                    ) {
                        stringResource(R.string.status_ready) to ApkadeSuccess
                    } else if (bundleStatus.templateBundled) {
                        stringResource(R.string.settings_template_ready, formatFileSize(bundleStatus.templateSizeBytes)) to ApkadeWarning
                    } else {
                        stringResource(R.string.settings_template_missing) to ApkadeWarning
                    }
                    StatusPill(label, color)
                },
            )
        }

        SettingsSectionLabel(stringResource(R.string.settings_section_data))
        ApkadeCard(contentPadding = PaddingValues(vertical = 4.dp)) {
            SettingsRow(
                icon = Icons.Rounded.SportsEsports,
                title = stringResource(R.string.nav_library),
                subtitle = stringResource(R.string.settings_library_sub, gamesCount),
                onClick = onOpenLibrary,
                modifier = Modifier.testTag("settings_library_row"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRow(
                icon = Icons.Rounded.History,
                title = stringResource(R.string.settings_history),
                subtitle = stringResource(R.string.settings_history_sub, historyCount),
                onClick = onOpenHistory,
                modifier = Modifier.testTag("settings_history_row"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRow(
                icon = Icons.Rounded.Key,
                title = stringResource(R.string.settings_keys),
                subtitle = stringResource(R.string.settings_keys_sub),
                onClick = onOpenKeys,
                modifier = Modifier.testTag("settings_keys_row"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
            SettingsRow(
                icon = Icons.Rounded.Save,
                title = stringResource(R.string.settings_saves),
                subtitle = stringResource(R.string.settings_saves_sub),
                onClick = onOpenSaves,
                modifier = Modifier.testTag("settings_saves_row"),
            )
        }

        SettingsSectionLabel(stringResource(R.string.settings_section_legal))
        ApkadeCard(contentPadding = PaddingValues(vertical = 4.dp)) {
            SettingsRow(
                icon = Icons.Rounded.Description,
                title = stringResource(R.string.settings_licenses),
                subtitle = stringResource(R.string.settings_licenses_sub),
                onClick = onOpenLicenses,
                modifier = Modifier.testTag("settings_licenses_row"),
            )
        }

        OwnershipNoticeCard()

        ApkadeCard(
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.testTag("settings_about_card"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.apkade_logo),
                    contentDescription = stringResource(R.string.cd_logo),
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_about_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelSmall,
                        color = ApkadeCyan,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_about_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text(stringResource(R.string.settings_language), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    PreferencesRepository.supportedLanguages.forEach { (tag, nativeName) ->
                        val label = nativeName ?: stringResource(R.string.settings_lang_system)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    onLanguageSelected(tag)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = preferences.languageTag == tag,
                                onClick = {
                                    onLanguageSelected(tag)
                                    showLanguageDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = ApkadeCyan),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.action_close), color = ApkadeCyan)
                }
            },
        )
    }

    if (showThemeDialog) {
        val options = listOf(
            ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
            ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
            ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
        )
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text(stringResource(R.string.settings_theme), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    options.forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable {
                                    onThemeSelected(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = preferences.themeMode == mode,
                                onClick = {
                                    onThemeSelected(mode)
                                    showThemeDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = ApkadeViolet),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text(stringResource(R.string.action_close), color = ApkadeCyan)
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = ApkadeCyan,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp),
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val rowMod = modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 48.dp)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 14.dp)
    Row(modifier = rowMod, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = ApkadeCyan, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        } else if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
