package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.apk.CoreBundleStatus
import com.example.data.local.GameEntity
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.CoreAvailability
import com.example.ui.components.ApkadeCard
import com.example.ui.components.CardShape
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.OwnershipNoticeCard
import com.example.ui.components.PillShape
import com.example.ui.components.StatusPill
import com.example.ui.components.formatFileSize
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeError
import com.example.ui.theme.ApkadeSuccess
import com.example.ui.theme.ApkadeTextSecondaryDark
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    allGamesCount: Int,
    games: List<GameEntity>,
    searchQuery: String,
    favoritesOnly: Boolean,
    bundleStatus: CoreBundleStatus,
    installedPackages: Set<String>,
    onSearchChange: (String) -> Unit,
    onFavoritesOnlyChange: (Boolean) -> Unit,
    onAddGameClick: (ConsoleSystem?) -> Unit,
    onToggleFavorite: (GameEntity) -> Unit,
    onInstallGame: (GameEntity) -> Unit,
    onLaunchGame: (GameEntity) -> Unit,
    onRebuildGame: (GameEntity) -> Unit,
    onEditControls: (GameEntity) -> Unit,
    onExportApk: (GameEntity) -> Unit,
    onShareApk: (GameEntity) -> Unit,
    onDeleteGame: (GameEntity) -> Unit,
) {
    var selectedGame by remember { mutableStateOf<GameEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Bold title header matching style mockup
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("library_title"),
                    )
                    Image(
                        painter = painterResource(R.drawable.apkade_logo),
                        contentDescription = stringResource(R.string.cd_logo),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }

            if (allGamesCount > 0) {
                // Search & filter controls
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_search_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.library_search_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.cd_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_clear),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CardShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                focusedBorderColor = ApkadeCyan,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = !favoritesOnly,
                                onClick = { onFavoritesOnlyChange(false) },
                                label = { Text(stringResource(R.string.library_filter_all)) },
                                shape = PillShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ApkadeViolet.copy(alpha = 0.25f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                modifier = Modifier.testTag("filter_all_chip"),
                            )
                            FilterChip(
                                selected = favoritesOnly,
                                onClick = { onFavoritesOnlyChange(true) },
                                label = { Text(stringResource(R.string.library_filter_favorites)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                shape = PillShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ApkadeViolet.copy(alpha = 0.25f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedLeadingIconColor = ApkadeCyan,
                                ),
                                modifier = Modifier.testTag("filter_favorites_chip"),
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = stringResource(R.string.library_game_count, allGamesCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (games.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ApkadeCard(modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = stringResource(R.string.library_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(games, key = { it.id }) { game ->
                        GameGridCard(
                            game = game,
                            isInstalled = game.packageId in installedPackages,
                            onClick = { selectedGame = game },
                            onToggleFavorite = { onToggleFavorite(game) },
                        )
                    }
                }
            } else {
                // First-run legal ownership notice + empty guidance (zero bundled ROMs)
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OwnershipNoticeCard()
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.library_systems_heading),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.library_systems_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Show vibrant 2-column console showcase cards (matching mockup)
            if (allGamesCount == 0) {
                items(ConsoleSystem.orderedShowcase, key = { it.id }) { system ->
                    ConsoleShowcaseCard(
                        system = system,
                        availability = bundleStatus.availabilityFor(system),
                        onClick = { onAddGameClick(system) },
                    )
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OwnershipNoticeCard(
                        compact = true,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        // Bottom gradient CTA matching mockup ("+ أضف لعبة")
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.background,
                        )
                    )
                )
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            GradientPrimaryButton(
                text = stringResource(R.string.library_add_cta),
                onClick = { onAddGameClick(null) },
                modifier = Modifier.testTag("add_game_button"),
            )
        }
    }

    val activeGame = selectedGame
    if (activeGame != null) {
        GameDetailSheet(
            game = activeGame,
            isInstalled = activeGame.packageId in installedPackages,
            onDismiss = { selectedGame = null },
            onInstall = {
                selectedGame = null
                onInstallGame(activeGame)
            },
            onLaunch = {
                selectedGame = null
                onLaunchGame(activeGame)
            },
            onRebuild = {
                selectedGame = null
                onRebuildGame(activeGame)
            },
            onEditControls = {
                selectedGame = null
                onEditControls(activeGame)
            },
            onExport = {
                selectedGame = null
                onExportApk(activeGame)
            },
            onShare = {
                selectedGame = null
                onShareApk(activeGame)
            },
            onDelete = {
                selectedGame = null
                onDeleteGame(activeGame)
            },
        )
    }
}

@Composable
private fun ConsoleShowcaseCard(
    system: ConsoleSystem,
    availability: CoreAvailability,
    onClick: () -> Unit,
) {
    val isComingSoon = availability == CoreAvailability.COMING_SOON
    val gradient = Brush.verticalGradient(
        colors = if (isComingSoon) {
            system.gradientColors.map { it.copy(alpha = 0.72f) }
        } else {
            system.gradientColors
        }
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.88f)
            .clip(CardShape)
            .background(gradient)
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("system_card_${system.id}"),
    ) {
        val (badgeText, badgeColor) = when (availability) {
            CoreAvailability.READY -> stringResource(R.string.status_ready) to ApkadeSuccess
            CoreAvailability.CORE_NOT_BUNDLED -> stringResource(R.string.status_core_missing) to ApkadeWarning
            CoreAvailability.COMING_SOON -> stringResource(R.string.status_coming_soon) to Color.White.copy(alpha = 0.85f)
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .clip(PillShape)
                .background(Color(0x660B0D17))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.Bold,
            )
        }

        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = system.shortName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = system.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = system.coreName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GameGridCard(
    game: GameEntity,
    isInstalled: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val system = ConsoleSystem.fromId(game.systemId)
    val hasApk = game.lastApkPath?.let { File(it).isFile } == true
    val iconFile = game.customIconPath?.let { File(it) }?.takeIf { it.isFile }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .clip(CardShape)
            .background(Brush.verticalGradient(system.gradientColors))
            .clickable(onClick = onClick)
            .testTag("game_card_${game.id}"),
    ) {
        if (iconFile != null) {
            AsyncImage(
                model = iconFile,
                contentDescription = stringResource(R.string.cd_game_icon),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x550B0D17),
                                Color.Transparent,
                                Color(0xD80B0D17),
                            )
                        )
                    )
            )
        }

        // Top row: status pill + 48dp favorite icon button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val (label, color) = when {
                isInstalled -> stringResource(R.string.status_installed) to ApkadeSuccess
                hasApk -> stringResource(R.string.status_built) to ApkadeCyan
                else -> stringResource(R.string.status_not_built) to Color.White.copy(alpha = 0.85f)
            }
            Box(
                modifier = Modifier
                    .clip(PillShape)
                    .background(Color(0x770B0D17))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("favorite_btn_${game.id}"),
            ) {
                Icon(
                    imageVector = if (game.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_favorite),
                    tint = if (game.isFavorite) ApkadeCyan else Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Bottom info
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Text(
                text = game.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = system.shortName,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.82f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameDetailSheet(
    game: GameEntity,
    isInstalled: Boolean,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onLaunch: () -> Unit,
    onRebuild: () -> Unit,
    onEditControls: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val system = ConsoleSystem.fromId(game.systemId)
    val hasApk = game.lastApkPath?.let { File(it).isFile } == true
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(system.gradientColors)),
                    contentAlignment = Alignment.Center,
                ) {
                    val iconFile = game.customIconPath?.let { File(it) }?.takeIf { it.isFile }
                    if (iconFile != null) {
                        AsyncImage(
                            model = iconFile,
                            contentDescription = stringResource(R.string.cd_game_icon),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = system.shortName,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${system.displayName} · ${system.coreName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isInstalled) {
                    StatusPill(stringResource(R.string.status_installed), ApkadeSuccess)
                }
            }

            if (isInstalled) {
                GradientPrimaryButton(
                    text = stringResource(R.string.detail_launch),
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onLaunch,
                )
            } else if (hasApk) {
                GradientPrimaryButton(
                    text = stringResource(R.string.detail_install),
                    icon = Icons.Rounded.Download,
                    onClick = onInstall,
                )
            } else {
                GradientPrimaryButton(
                    text = stringResource(R.string.detail_build_now),
                    icon = Icons.Rounded.Build,
                    onClick = onRebuild,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasApk && isInstalled) {
                    OutlinedButton(
                        onClick = onInstall,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.detail_update), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedButton(
                    onClick = onRebuild,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Icon(Icons.Rounded.Build, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_rebuild), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onEditControls,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Icon(Icons.Rounded.Gamepad, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.nav_controls), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (hasApk) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onExport,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Rounded.SaveAlt, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.detail_export_apk), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.detail_share_apk), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DetailMetaRow(stringResource(R.string.detail_package_label), game.packageId)
            DetailMetaRow(stringResource(R.string.detail_core_label), "${system.coreName} (${system.coreLicense})")
            DetailMetaRow(stringResource(R.string.detail_file_size), formatFileSize(game.romSizeBytes))
            game.lastApkSizeBytes?.let {
                DetailMetaRow(stringResource(R.string.detail_apk_size), formatFileSize(it))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Key, null, tint = ApkadeCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.detail_key_reused),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            TextButton(
                onClick = onDelete,
                modifier = Modifier.align(Alignment.End),
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = ApkadeError, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.detail_remove_game), color = ApkadeError)
            }
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
