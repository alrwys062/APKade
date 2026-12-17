package com.example.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.apk.DeviceHardwareProfile
import com.example.domain.model.AspectMode
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.GraphicsConfig
import com.example.domain.model.PerformanceMode
import com.example.domain.model.ShaderPreset
import com.example.ui.components.ApkadeCard
import com.example.ui.components.LabeledSliderRow
import com.example.ui.components.LabeledSwitchRow
import com.example.ui.components.PillShape
import com.example.ui.components.SelectablePillChip
import com.example.ui.components.aspectLabel
import com.example.ui.components.shaderLabel
import com.example.ui.components.tierLabel
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeViolet
import kotlin.math.roundToInt

private data class ShaderOption(
    val preset: ShaderPreset,
    @StringRes val subtitleRes: Int,
)

private val shaderOptions = listOf(
    ShaderOption(ShaderPreset.SMOOTH, R.string.gfx_shader_smooth_sub),
    ShaderOption(ShaderPreset.SHARP, R.string.gfx_shader_sharp_sub),
    ShaderOption(ShaderPreset.CRT, R.string.gfx_shader_crt_sub),
    ShaderOption(ShaderPreset.LCD, R.string.gfx_shader_lcd_sub),
    ShaderOption(ShaderPreset.PIXEL_SMOOTH, R.string.gfx_shader_pixel_smooth_sub),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GraphicsTabScreen(
    graphics: GraphicsConfig,
    resolvedCoreId: String,
    hardwareProfile: DeviceHardwareProfile,
    onChange: (GraphicsConfig) -> Unit,
) {
    val activeShader = if (graphics.shader == ShaderPreset.DEFAULT) ShaderPreset.SMOOTH else graphics.shader
    val showHdCard = resolvedCoreId.isNotEmpty() && ConsoleSystem.supportsInternalResolution(resolvedCoreId)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.gfx_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("graphics_title"),
        )

        // 1) Filter / Shader radio list
        ApkadeCard {
            GraphicsHeading(title = stringResource(R.string.gfx_filter_title), subtitle = null)
            Spacer(Modifier.height(8.dp))
            shaderOptions.forEach { option ->
                val isSelected = activeShader == option.preset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) ApkadeViolet.copy(alpha = 0.14f) else Color.Transparent)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onChange(graphics.copy(shader = option.preset)) },
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("gfx_shader_${option.preset.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(
                            selectedColor = ApkadeCyan,
                            unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shaderLabel(option.preset),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(option.subtitleRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 2) HD Internal Resolution (only for cores that actually support it)
        if (showHdCard) {
            ApkadeCard(modifier = Modifier.testTag("gfx_hd_card")) {
                GraphicsHeading(
                    title = stringResource(R.string.gfx_hd_title),
                    subtitle = stringResource(R.string.gfx_hd_sub),
                )
                Spacer(Modifier.height(12.dp))
                ResolutionSegmentedRow(
                    selectedScale = graphics.resolutionScale.coerceIn(1, 4),
                    onSelect = { scale -> onChange(graphics.copy(resolutionScale = scale)) },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        R.string.gfx_hd_caption,
                        ConsoleSystem.coreResolutionCaption(resolvedCoreId, graphics.resolutionScale),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApkadeCyan,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // 3) Display resolution scale (50%..100%, step 5%)
        ApkadeCard {
            GraphicsHeading(
                title = stringResource(R.string.gfx_display_scale_title),
                subtitle = stringResource(R.string.gfx_display_scale_sub),
            )
            Spacer(Modifier.height(10.dp))
            LabeledSliderRow(
                label = stringResource(R.string.gfx_display_scale_label),
                valueText = "${graphics.displayScalePercent}%",
                value = graphics.displayScalePercent.toFloat(),
                onValueChange = { raw ->
                    val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(50, 100)
                    onChange(graphics.copy(displayScalePercent = snapped))
                },
                valueRange = 50f..100f,
                steps = 9,
                modifier = Modifier.testTag("gfx_display_scale_slider"),
            )
        }

        // 4) Performance mode + device rating
        ApkadeCard {
            GraphicsHeading(
                title = stringResource(R.string.gfx_perf_title),
                subtitle = stringResource(R.string.gfx_perf_sub),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.gfx_perf_device_rating, tierLabel(hardwareProfile.recommendedTier)),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = ApkadeCyan,
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PerformanceMode.entries.forEach { mode ->
                    SelectablePillChip(
                        text = stringResource(
                            when (mode) {
                                PerformanceMode.AUTO -> R.string.gfx_perf_auto
                                PerformanceMode.BALANCED -> R.string.gfx_perf_balanced
                                PerformanceMode.SPEED -> R.string.gfx_perf_speed
                                PerformanceMode.QUALITY -> R.string.gfx_perf_quality
                            }
                        ),
                        selected = graphics.performanceMode == mode,
                        onClick = { onChange(graphics.copy(performanceMode = mode)) },
                        modifier = Modifier.testTag("gfx_perf_${mode.id}"),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(
                    when (graphics.performanceMode) {
                        PerformanceMode.AUTO -> R.string.gfx_perf_desc_auto
                        PerformanceMode.BALANCED -> R.string.gfx_perf_desc_balanced
                        PerformanceMode.SPEED -> R.string.gfx_perf_desc_speed
                        PerformanceMode.QUALITY -> R.string.gfx_perf_desc_quality
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 5) Speed, audio, aspect ratio & FPS
        ApkadeCard {
            GraphicsHeading(title = stringResource(R.string.gfx_speed_audio_title), subtitle = null)
            Spacer(Modifier.height(10.dp))
            LabeledSliderRow(
                label = stringResource(R.string.gfx_fast_forward),
                valueText = "${graphics.fastForwardSpeed}x",
                value = graphics.fastForwardSpeed.toFloat(),
                onValueChange = { onChange(graphics.copy(fastForwardSpeed = it.roundToInt().coerceIn(2, 6))) },
                valueRange = 2f..6f,
                steps = 3,
            )
            LabeledSwitchRow(
                title = stringResource(R.string.gfx_audio_latency),
                checked = graphics.lowLatencyAudio,
                onCheckedChange = { onChange(graphics.copy(lowLatencyAudio = it)) },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.gfx_aspect),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AspectMode.entries.forEach { aspect ->
                    SelectablePillChip(
                        text = aspectLabel(aspect),
                        selected = graphics.aspectRatio == aspect,
                        onClick = { onChange(graphics.copy(aspectRatio = aspect)) },
                        modifier = Modifier.testTag("gfx_aspect_${aspect.name.lowercase()}"),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LabeledSwitchRow(
                title = stringResource(R.string.gfx_show_fps),
                checked = graphics.showFps,
                onCheckedChange = { onChange(graphics.copy(showFps = it)) },
            )
        }

        // 6) Save progress
        ApkadeCard {
            GraphicsHeading(title = stringResource(R.string.gfx_save_title), subtitle = null)
            Spacer(Modifier.height(8.dp))
            LabeledSwitchRow(
                title = stringResource(R.string.gfx_save_enable),
                subtitle = stringResource(R.string.gfx_save_enable_sub),
                checked = graphics.saveSlotsEnabled,
                onCheckedChange = { onChange(graphics.copy(saveSlotsEnabled = it)) },
                modifier = Modifier.testTag("gfx_save_enable_switch"),
            )
            Spacer(Modifier.height(4.dp))
            LabeledSliderRow(
                label = stringResource(R.string.gfx_save_count),
                valueText = "${graphics.saveSlotCount}",
                value = graphics.saveSlotCount.toFloat(),
                onValueChange = { onChange(graphics.copy(saveSlotCount = it.roundToInt().coerceIn(1, 10))) },
                valueRange = 1f..10f,
                steps = 8,
                enabled = graphics.saveSlotsEnabled,
                modifier = Modifier.testTag("gfx_save_count_slider"),
            )
            LabeledSwitchRow(
                title = stringResource(R.string.gfx_save_backup),
                subtitle = stringResource(R.string.gfx_save_backup_sub),
                checked = graphics.backupEachSlot,
                onCheckedChange = { onChange(graphics.copy(backupEachSlot = it)) },
                enabled = graphics.saveSlotsEnabled,
            )
            LabeledSwitchRow(
                title = stringResource(R.string.gfx_save_resume),
                subtitle = stringResource(R.string.gfx_save_resume_sub),
                checked = graphics.resumeOnStart,
                onCheckedChange = { resume ->
                    onChange(
                        graphics.copy(
                            resumeOnStart = resume,
                            autoSaveOnPause = if (resume) true else graphics.autoSaveOnPause,
                        )
                    )
                },
                modifier = Modifier.testTag("gfx_save_resume_switch"),
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun GraphicsHeading(title: String, subtitle: String?) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ResolutionSegmentedRow(
    selectedScale: Int,
    onSelect: (Int) -> Unit,
) {
    val options = listOf(
        1 to stringResource(R.string.gfx_hd_native),
        2 to "2x",
        3 to "3x",
        4 to stringResource(R.string.gfx_hd_ultra),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, PillShape),
    ) {
        options.forEachIndexed { idx, (scale, label) ->
            val isSelected = selectedScale == scale
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .background(if (isSelected) ApkadeViolet.copy(alpha = 0.34f) else Color.Transparent)
                    .then(
                        if (isSelected) Modifier.border(1.dp, ApkadeCyan.copy(alpha = 0.8f), PillShape)
                        else Modifier
                    )
                    .clip(PillShape)
                    .semantics {
                        role = Role.RadioButton
                        selected = isSelected
                    }
                    .clickable { onSelect(scale) }
                    .padding(horizontal = 4.dp)
                    .testTag("gfx_hd_${scale}x"),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = ApkadeCyan)
                        Spacer(Modifier.width(3.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (idx < options.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(48.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
    }
}
