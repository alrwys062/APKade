package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.apk.CoreCatalog
import com.example.domain.model.AspectMode
import com.example.domain.model.GraphicsConfig
import com.example.domain.model.PerformanceTier
import com.example.domain.model.ShaderPreset
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeGradients
import com.example.ui.theme.ApkadeSuccess
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val TELEGRAM_CHANNEL_NAME = "تطبيقاتي | Apk Plus"
const val TELEGRAM_CHANNEL_URL = "https://t.me/qweqwe2019bot2bot"

private val TelegramBlue = Color(0xFF229ED9)
private val TelegramWingShadow = Color(0xFFD2E5F1)

val CardShape = RoundedCornerShape(20.dp)
val PillShape = RoundedCornerShape(999.dp)

fun openTelegramChannel(context: Context, onError: () -> Unit) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_CHANNEL_URL)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure { onError() }
}

@Composable
fun TelegramBadgeIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        drawCircle(color = TelegramBlue, radius = size.minDimension / 2f)
        val plane = Path().apply {
            moveTo(w * 0.21f, h * 0.49f)
            lineTo(w * 0.77f, h * 0.27f)
            lineTo(w * 0.67f, h * 0.75f)
            lineTo(w * 0.49f, h * 0.61f)
            lineTo(w * 0.39f, h * 0.69f)
            lineTo(w * 0.41f, h * 0.54f)
            close()
        }
        drawPath(plane, color = Color.White)
        val fold = Path().apply {
            moveTo(w * 0.41f, h * 0.54f)
            lineTo(w * 0.69f, h * 0.35f)
            lineTo(w * 0.49f, h * 0.61f)
            close()
        }
        drawPath(fold, color = TelegramWingShadow)
    }
}

@Composable
fun ApkadeTopBar(
    onTelegramClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val telegramCd = "${stringResource(R.string.cd_telegram_channel)}: $TELEGRAM_CHANNEL_NAME"
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        val compact = maxWidth < 430.dp
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BrandWordmark()
                Spacer(Modifier.width(10.dp))
                TelegramChannelPill(
                    contentDesc = telegramCd,
                    onClick = onTelegramClick,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                BrandWordmark(modifier = Modifier.align(Alignment.Center))
                TelegramChannelPill(
                    contentDesc = telegramCd,
                    onClick = onTelegramClick,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}

@Composable
private fun BrandWordmark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.apkade_logo),
            contentDescription = stringResource(R.string.cd_logo),
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag("top_bar_brand"),
        )
    }
}

@Composable
private fun TelegramChannelPill(
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, ApkadeCyan.copy(alpha = 0.42f)),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics { contentDescription = contentDesc }
            .testTag("telegram_channel_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TelegramBadgeIcon(modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = TELEGRAM_CHANNEL_NAME,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SelectablePillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        },
        leadingIcon = leadingIcon,
        shape = PillShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = ApkadeViolet.copy(alpha = 0.30f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
            selectedLeadingIconColor = ApkadeCyan,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            selectedBorderColor = ApkadeCyan.copy(alpha = 0.85f),
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        ),
        modifier = modifier,
    )
}

@Composable
fun LabeledSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier.alpha(0.55f))
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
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
        Switch(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ApkadeViolet,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )
    }
}

@Composable
fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = ApkadeCyan,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = ApkadeCyan,
                activeTrackColor = ApkadeViolet,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                activeTickColor = ApkadeCyan.copy(alpha = 0.7f),
                inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            ),
        )
    }
}

@Composable
fun formatAbiLabel(abi: String): String = when (abi) {
    "universal" -> stringResource(R.string.build_abi_universal)
    CoreCatalog.ABI_ARM64 -> "${stringResource(R.string.build_arch_64)} ($abi)"
    CoreCatalog.ABI_ARM32 -> "${stringResource(R.string.build_arch_32)} ($abi)"
    else -> abi
}

@Composable
fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val shape = RoundedCornerShape(20.dp)
    val brush = if (enabled) {
        ApkadeGradients.primaryHorizontal
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(shape)
            .background(brush)
            .then(
                if (enabled) Modifier.clickable(onClick = onClick) else Modifier.alpha(0.62f)
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ApkadeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier.fillMaxWidth()
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = base.defaultMinSize(minHeight = 48.dp),
            shape = CardShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = base,
            shape = CardShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun GradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "build_progress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (animated > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(PillShape)
                    .background(ApkadeGradients.primaryHorizontal),
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(PillShape)
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.4f), PillShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun OwnershipNoticeCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    ApkadeCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
        borderColor = ApkadeCyan.copy(alpha = 0.25f),
    ) {
        Row(verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(ApkadeGradients.primarySubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = ApkadeCyan,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ownership_notice_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                if (!compact) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.ownership_notice_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun SubScreenHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

@Composable
fun shaderLabel(shader: ShaderPreset): String = when (shader) {
    ShaderPreset.DEFAULT -> stringResource(R.string.gfx_shader_default)
    ShaderPreset.SHARP -> stringResource(R.string.gfx_shader_sharp)
    ShaderPreset.SMOOTH -> stringResource(R.string.gfx_shader_smooth)
    ShaderPreset.LCD -> stringResource(R.string.gfx_shader_lcd)
    ShaderPreset.CRT -> stringResource(R.string.gfx_shader_crt)
    ShaderPreset.PIXEL_SMOOTH -> stringResource(R.string.gfx_shader_pixel_smooth)
}

@Composable
fun aspectLabel(aspect: AspectMode): String = when (aspect) {
    AspectMode.ORIGINAL -> stringResource(R.string.gfx_aspect_original)
    AspectMode.RATIO_4_3 -> stringResource(R.string.gfx_aspect_4_3)
    AspectMode.RATIO_16_9 -> stringResource(R.string.gfx_aspect_16_9)
    AspectMode.STRETCH -> stringResource(R.string.gfx_aspect_stretch)
}

@Composable
fun tierLabel(tier: PerformanceTier): String = when (tier) {
    PerformanceTier.HIGH -> stringResource(R.string.gfx_preset_high)
    PerformanceTier.BALANCED -> stringResource(R.string.gfx_preset_balanced)
    PerformanceTier.BATTERY -> stringResource(R.string.gfx_preset_battery)
}

@Composable
fun graphicsSummary(gfx: GraphicsConfig): String = stringResource(
    R.string.convert_graphics_summary,
    "${gfx.resolutionScale}x",
    shaderLabel(gfx.shader),
    aspectLabel(gfx.aspectRatio),
)

fun statusAccentColor(isReady: Boolean, isWarning: Boolean): Color = when {
    isReady -> ApkadeSuccess
    isWarning -> ApkadeWarning
    else -> ApkadeViolet
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("yyyy-MM-dd · HH:mm", Locale.getDefault()).format(Date(millis))
}
