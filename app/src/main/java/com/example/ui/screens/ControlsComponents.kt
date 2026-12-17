package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ButtonShape
import com.example.domain.model.ButtonStyle
import com.example.domain.model.ControlLayoutConfig
import com.example.domain.model.TouchButtonId
import com.example.domain.model.TouchControlSpec
import com.example.ui.components.ApkadeCard
import com.example.ui.components.PillShape
import com.example.ui.components.SelectablePillChip
import com.example.ui.state.ControlsEditorUiState
import com.example.ui.theme.ApkadeCardDark
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning
import kotlin.math.roundToInt

internal val DiamondShape: Shape = GenericShape { size, _ ->
    moveTo(size.width / 2f, 0f)
    lineTo(size.width, size.height / 2f)
    lineTo(size.width / 2f, size.height)
    lineTo(0f, size.height / 2f)
    close()
}

internal val PillTouchButtons = setOf(
    TouchButtonId.START,
    TouchButtonId.SELECT,
    TouchButtonId.L,
    TouchButtonId.R,
    TouchButtonId.L2,
    TouchButtonId.R2,
    TouchButtonId.L3,
    TouchButtonId.R3,
    TouchButtonId.FAST_FORWARD,
    TouchButtonId.SAVE,
    TouchButtonId.MENU,
)

internal val NonTurboTouchButtons = setOf(
    TouchButtonId.STICK_OR_DPAD,
    TouchButtonId.RIGHT_STICK,
    TouchButtonId.MENU,
    TouchButtonId.SAVE,
    TouchButtonId.FAST_FORWARD,
)

internal fun touchButtonShortLabel(id: TouchButtonId): String = when (id) {
    TouchButtonId.SELECT -> "SEL"
    TouchButtonId.START -> "STA"
    TouchButtonId.MENU -> "•••"
    TouchButtonId.RIGHT_STICK -> "R"
    else -> id.label
}

internal fun touchButtonDisplayName(id: TouchButtonId): String = when (id) {
    TouchButtonId.STICK_OR_DPAD -> "D-Pad / Stick"
    TouchButtonId.RIGHT_STICK -> "Right Stick"
    TouchButtonId.FAST_FORWARD -> "Fast Forward (FF)"
    TouchButtonId.SAVE -> "Quick Save"
    TouchButtonId.MENU -> "Menu"
    else -> id.label
}

@Composable
internal fun DraggableControlNode(
    spec: TouchControlSpec,
    layout: ControlLayoutConfig,
    useAnalogStick: Boolean,
    isSelected: Boolean,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    onSelect: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)

    val isLeftPad = spec.id == TouchButtonId.STICK_OR_DPAD
    val isRightStick = spec.id == TouchButtonId.RIGHT_STICK
    val isPad = isLeftPad || isRightStick
    val isPill = spec.id in PillTouchButtons

    val combinedScale = (spec.scale * layout.globalScale).coerceIn(0.45f, 2.2f)
    val baseW = when {
        isLeftPad -> 76.dp
        isRightStick -> 62.dp
        isPill -> 48.dp
        else -> 40.dp
    }
    val baseH = when {
        isLeftPad -> 76.dp
        isRightStick -> 62.dp
        isPill -> 26.dp
        else -> 40.dp
    }
    val widthDp = baseW * combinedScale
    val heightDp = baseH * combinedScale
    val boxW = widthDp.coerceAtLeast(48.dp)
    val boxH = heightDp.coerceAtLeast(48.dp)

    val density = LocalDensity.current
    val wPx = with(density) { boxW.toPx() }
    val hPx = with(density) { boxH.toPx() }
    val displayX = if (layout.leftHanded) 1f - spec.xFraction else spec.xFraction
    val leftPx = (displayX * canvasWidthPx - wPx / 2f).roundToInt()
    val topPx = (spec.yFraction * canvasHeightPx - hPx / 2f).roundToInt()

    val effectiveAlpha = (spec.alpha * layout.globalOpacity).coerceIn(0.15f, 1f) *
        if (spec.visible) 1f else 0.28f
    val accent = layout.buttonColorArgb?.let { Color(it) } ?: ApkadeCyan
    val secondaryAccent = if (layout.buttonColorArgb != null) accent.copy(alpha = 0.72f) else ApkadeViolet
    val nodeLabel = touchButtonDisplayName(spec.id)

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, topPx) }
            .size(width = boxW, height = boxH)
            .alpha(effectiveAlpha)
            .semantics {
                contentDescription = nodeLabel
                selected = isSelected
            }
            .pointerInput(spec.id) {
                detectTapGestures(onTap = { currentOnSelect() })
            }
            .pointerInput(spec.id) {
                detectDragGestures(
                    onDragStart = { currentOnSelect() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDragDelta(dragAmount.x, dragAmount.y)
                    },
                )
            }
            .testTag("editor_node_${spec.id.name.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        if (isPad) {
            PadNodeVisual(
                sizeDp = widthDp,
                isAnalog = isRightStick || useAnalogStick,
                isRightStick = isRightStick,
                isSelected = isSelected,
                accent = accent,
                secondaryAccent = secondaryAccent,
                style = layout.buttonStyle,
            )
        } else {
            val shape = resolveEditorButtonShape(isPill = isPill, buttonShape = layout.buttonShape)
            val fillColor = when (layout.buttonStyle) {
                ButtonStyle.OUTLINE -> ApkadeCardDark.copy(alpha = if (isSelected) 0.58f else 0.24f)
                ButtonStyle.SOLID -> if (isSelected) accent.copy(alpha = 0.78f) else accent.copy(alpha = 0.52f)
                ButtonStyle.GLASS -> Color.White.copy(alpha = if (isSelected) 0.28f else 0.14f)
                ButtonStyle.NEON -> accent.copy(alpha = if (isSelected) 0.30f else 0.12f)
            }
            val borderColor = if (isSelected) Color.White else when (layout.buttonStyle) {
                ButtonStyle.GLASS -> accent.copy(alpha = 0.65f)
                else -> accent
            }
            val borderWidth = if (isSelected) 2.5.dp else if (layout.buttonStyle == ButtonStyle.NEON) 2.dp else 1.5.dp
            val textColor = if (layout.buttonStyle == ButtonStyle.SOLID && accent.luminance() > 0.62f) {
                ApkadeCardDark
            } else {
                Color.White
            }

            Box(contentAlignment = Alignment.Center) {
                if (layout.buttonStyle == ButtonStyle.NEON || isSelected) {
                    Box(
                        modifier = Modifier
                            .size(width = widthDp + 6.dp, height = heightDp + 6.dp)
                            .border(
                                width = 3.dp,
                                color = (if (isSelected) Color.White else accent).copy(alpha = 0.30f),
                                shape = shape,
                            ),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = widthDp, height = heightDp)
                        .clip(shape)
                        .background(fillColor)
                        .border(borderWidth, borderColor, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = touchButtonShortLabel(spec.id),
                            style = if (isPill) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall,
                            color = textColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (spec.turbo) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = ApkadeWarning,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun resolveEditorButtonShape(isPill: Boolean, buttonShape: ButtonShape): Shape {
    if (isPill) {
        return when (buttonShape) {
            ButtonShape.SQUARE -> RoundedCornerShape(4.dp)
            ButtonShape.ROUNDED_SQUARE -> RoundedCornerShape(9.dp)
            ButtonShape.CIRCLE, ButtonShape.DIAMOND -> PillShape
        }
    }
    return when (buttonShape) {
        ButtonShape.CIRCLE -> CircleShape
        ButtonShape.ROUNDED_SQUARE -> RoundedCornerShape(12.dp)
        ButtonShape.SQUARE -> RoundedCornerShape(4.dp)
        ButtonShape.DIAMOND -> DiamondShape
    }
}

@Composable
private fun PadNodeVisual(
    sizeDp: androidx.compose.ui.unit.Dp,
    isAnalog: Boolean,
    isRightStick: Boolean,
    isSelected: Boolean,
    accent: Color,
    secondaryAccent: Color,
    style: ButtonStyle,
) {
    Canvas(modifier = Modifier.size(sizeDp + 6.dp)) {
        val r = (size.minDimension / 2f) - 4.dp.toPx()
        val strokeColor = if (isSelected) Color.White else accent
        val fillColor = when (style) {
            ButtonStyle.OUTLINE -> ApkadeCardDark.copy(alpha = 0.22f)
            ButtonStyle.SOLID -> accent.copy(alpha = 0.28f)
            ButtonStyle.GLASS -> Color.White.copy(alpha = 0.12f)
            ButtonStyle.NEON -> accent.copy(alpha = 0.10f)
        }
        if (style == ButtonStyle.NEON || isSelected) {
            drawCircle(
                color = strokeColor.copy(alpha = 0.28f),
                radius = r + 1.5.dp.toPx(),
                style = Stroke(width = 5.dp.toPx()),
            )
        }
        drawCircle(color = fillColor, radius = r)
        drawCircle(
            color = strokeColor,
            radius = r,
            style = Stroke(width = if (isSelected) 2.6.dp.toPx() else 2.dp.toPx()),
        )
        val brush = Brush.linearGradient(listOf(secondaryAccent, accent))
        if (isAnalog) {
            drawCircle(brush = brush, radius = r * if (isRightStick) 0.48f else 0.42f)
            if (isRightStick) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.45f),
                    radius = r * 0.22f,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }
        } else {
            val arm = r * 0.68f
            val thick = r * 0.24f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(center.x - thick, center.y - arm),
                size = Size(thick * 2f, arm * 2f),
                cornerRadius = CornerRadius(thick * 0.45f, thick * 0.45f),
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(center.x - arm, center.y - thick),
                size = Size(arm * 2f, thick * 2f),
                cornerRadius = CornerRadius(thick * 0.45f, thick * 0.45f),
            )
        }
    }
}

@Composable
internal fun ButtonColorPaletteRow(
    selectedArgb: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val autoLabel = stringResource(R.string.ctrl_color_auto)
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "auto") {
            SelectablePillChip(
                text = autoLabel,
                selected = selectedArgb == null,
                onClick = { onSelect(null) },
                modifier = Modifier.testTag("ctrl_color_auto_chip"),
            )
        }
        items(ControlLayoutConfig.buttonColorPalette, key = { it }) { argb ->
            val swatch = Color(argb)
            val isSelected = selectedArgb == argb
            val checkTint = if (swatch.luminance() > 0.58f) ApkadeCardDark else Color.White
            val cd = String.format("#%06X", argb and 0xFFFFFFL)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .semantics {
                        contentDescription = cd
                        role = Role.RadioButton
                        selected = isSelected
                    }
                    .clickable { onSelect(argb) }
                    .testTag("ctrl_color_${argb.toString(16)}"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 34.dp else 30.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = checkTint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddButtonSheet(
    hiddenButtons: List<TouchButtonId>,
    onAdd: (TouchButtonId) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.ctrl_add_button_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            if (hiddenButtons.isEmpty()) {
                Text(
                    text = stringResource(R.string.ctrl_add_button_all_visible),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(hiddenButtons, key = { it.name }) { id ->
                        ApkadeCard(
                            onClick = { onAdd(id) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.testTag("add_btn_${id.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 32.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = touchButtonDisplayName(id),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.ctrl_add_button),
                                    tint = ApkadeCyan,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun GamepadRemapPanel(
    state: ControlsEditorUiState,
    onStartListening: (String) -> Unit,
    onResetBindings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ApkadeCard(contentPadding = PaddingValues(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SportsEsports, null, tint = ApkadeCyan)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (state.connectedGamepads.isEmpty()) {
                        Text(
                            text = stringResource(R.string.controls_gamepad_none),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.controls_gamepad_connected, state.connectedGamepads.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        state.connectedGamepads.forEach { pad ->
                            Text(
                                text = "• ${pad.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, stringResource(R.string.action_retry))
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(ControlLayoutConfig.allVirtualActions, key = { it }) { action ->
                val isListening = state.listeningAction == action
                val keyCode = state.layout.gamepadBindings[action] ?: KeyEvent.KEYCODE_UNKNOWN
                val keyLabel = if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
                    "—"
                } else {
                    KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
                }
                ApkadeCard(
                    onClick = { onStartListening(action) },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    borderColor = if (isListening) ApkadeCyan else MaterialTheme.colorScheme.outlineVariant,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isListening) {
                                stringResource(R.string.controls_gamepad_listening, action)
                            } else {
                                action.replace('_', ' ')
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isListening) ApkadeCyan else MaterialTheme.colorScheme.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(BorderStroke(1.dp, ApkadeCyan.copy(alpha = 0.25f)), PillShape)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = keyLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApkadeCyan,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = onResetBindings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(top = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.controls_gamepad_reset))
                }
            }
        }
    }
}
