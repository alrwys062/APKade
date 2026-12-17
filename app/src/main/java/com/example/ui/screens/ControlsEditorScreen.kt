package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.GameEntity
import com.example.domain.model.ButtonShape
import com.example.domain.model.ButtonStyle
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.ControlOrientation
import com.example.domain.model.HapticStrength
import com.example.domain.model.LayoutPreset
import com.example.domain.model.MovementMode
import com.example.domain.model.TouchButtonId
import com.example.ui.components.ApkadeCard
import com.example.ui.components.CardShape
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.LabeledSliderRow
import com.example.ui.components.LabeledSwitchRow
import com.example.ui.components.PillShape
import com.example.ui.components.SelectablePillChip
import com.example.ui.state.ControlsEditorUiState
import com.example.ui.state.ControlsTab
import com.example.ui.theme.ApkadeBgDark
import com.example.ui.theme.ApkadeCardElevatedDark
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeViolet
import com.example.ui.theme.ApkadeWarning
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlsEditorScreen(
    state: ControlsEditorUiState,
    games: List<GameEntity>,
    onSelectTarget: (gameId: String?, gameTitle: String?, system: ConsoleSystem) -> Unit,
    onSelectTab: (ControlsTab) -> Unit,
    onSelectButton: (TouchButtonId) -> Unit,
    onMoveButton: (TouchButtonId, Float, Float) -> Unit,
    onScaleButtonByFactor: (TouchButtonId, Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    onAlphaChange: (Float) -> Unit,
    onToggleVisible: () -> Unit,
    onToggleTurbo: () -> Unit,
    onSetButtonVisible: (TouchButtonId, Boolean) -> Unit,
    onApplyPreset: (LayoutPreset) -> Unit,
    onSetOrientation: (ControlOrientation) -> Unit,
    onSetLeftHanded: (Boolean) -> Unit,
    onSetButtonStyle: (ButtonStyle) -> Unit,
    onSetButtonShape: (ButtonShape) -> Unit,
    onSetButtonColor: (Long?) -> Unit,
    onSetMovementMode: (MovementMode) -> Unit,
    onSetGlobalOpacity: (Float) -> Unit,
    onSetGlobalScale: (Float) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetHapticStrength: (HapticStrength) -> Unit,
    onSetShowTouchControls: (Boolean) -> Unit,
    onSetHideWhenGamepad: (Boolean) -> Unit,
    onSetFloatingStick: (Boolean) -> Unit,
    onSetDeadzone: (Float) -> Unit,
    onSetSensitivity: (Float) -> Unit,
    onSetTurboSpeedHz: (Int) -> Unit,
    onSetAllowDiagonals: (Boolean) -> Unit,
    onSetSlideBetweenButtons: (Boolean) -> Unit,
    onResetLayout: () -> Unit,
    onStartListeningKey: (String) -> Unit,
    onResetGamepadBindings: () -> Unit,
    onRefreshGamepads: () -> Unit,
    onSaveLayout: () -> Unit,
) {
    var targetMenuOpen by remember { mutableStateOf(false) }
    var addSheetOpen by remember { mutableStateOf(false) }

    val layout = state.layout
    val activeControls = remember(layout, state.targetSystem) {
        layout.controlsFor(layout.orientation, state.targetSystem)
    }
    val visibleControls = remember(activeControls) { activeControls.filter { it.visible } }
    val hiddenButtons = remember(activeControls) { activeControls.filter { !it.visible }.map { it.id } }
    val useAnalog = layout.effectiveUsesAnalog(state.targetSystem)
    val selectedSpec = activeControls.firstOrNull { it.id == state.selectedButton }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.controls_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .testTag("controls_title"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Box {
                Surface(
                    onClick = { targetMenuOpen = true },
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.targetGameTitle
                                ?: stringResource(R.string.controls_target_default, state.targetSystem.shortName),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp), tint = ApkadeCyan)
                    }
                }
                DropdownMenu(
                    expanded = targetMenuOpen,
                    onDismissRequest = { targetMenuOpen = false },
                ) {
                    ConsoleSystem.orderedShowcase.forEach { sys ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.controls_target_default, sys.shortName)) },
                            onClick = {
                                targetMenuOpen = false
                                onSelectTarget(null, null, sys)
                            },
                        )
                    }
                    if (games.isNotEmpty()) {
                        HorizontalDivider()
                        games.forEach { g ->
                            val sys = ConsoleSystem.fromId(g.systemId)
                            DropdownMenuItem(
                                text = { Text("${g.title} (${sys.shortName})") },
                                onClick = {
                                    targetMenuOpen = false
                                    onSelectTarget(g.id, g.title, sys)
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.activeTab == ControlsTab.TOUCH,
                onClick = { onSelectTab(ControlsTab.TOUCH) },
                label = { Text(stringResource(R.string.controls_tab_touch), maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.TouchApp, null, Modifier.size(16.dp)) },
                shape = PillShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ApkadeViolet.copy(alpha = 0.28f),
                    selectedLeadingIconColor = ApkadeCyan,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("controls_tab_touch"),
            )
            FilterChip(
                selected = state.activeTab == ControlsTab.GAMEPAD,
                onClick = { onSelectTab(ControlsTab.GAMEPAD) },
                label = { Text(stringResource(R.string.controls_tab_gamepad), maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.SportsEsports, null, Modifier.size(16.dp)) },
                shape = PillShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ApkadeViolet.copy(alpha = 0.28f),
                    selectedLeadingIconColor = ApkadeCyan,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("controls_tab_gamepad"),
            )
        }

        Spacer(Modifier.height(10.dp))

        if (state.activeTab == ControlsTab.GAMEPAD) {
            GamepadRemapPanel(
                state = state,
                onStartListening = onStartListeningKey,
                onResetBindings = onResetGamepadBindings,
                onRefresh = onRefreshGamepads,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.height(10.dp))
            GradientPrimaryButton(
                text = stringResource(R.string.controls_save_cta),
                onClick = onSaveLayout,
                modifier = Modifier
                    .padding(bottom = 14.dp)
                    .testTag("save_layout_button"),
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1) Layout presets + orientation + left-handed
                ApkadeCard {
                    SectionHeading(
                        title = stringResource(R.string.ctrl_layout_title),
                        subtitle = stringResource(R.string.ctrl_layout_sub),
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        LayoutPreset.entries.forEach { preset ->
                            SelectablePillChip(
                                text = stringResource(
                                    when (preset) {
                                        LayoutPreset.PLATFORMER -> R.string.ctrl_preset_platformer
                                        LayoutPreset.CLASSIC -> R.string.ctrl_preset_classic
                                        LayoutPreset.COMPACT -> R.string.ctrl_preset_compact
                                    }
                                ),
                                selected = layout.preset == preset,
                                onClick = { onApplyPreset(preset) },
                                modifier = Modifier.testTag("ctrl_preset_${preset.id}"),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OrientationSegmentedRow(
                        selected = layout.orientation,
                        onSelect = onSetOrientation,
                    )
                    Spacer(Modifier.height(10.dp))
                    LabeledSwitchRow(
                        title = stringResource(R.string.ctrl_left_handed),
                        subtitle = stringResource(R.string.ctrl_left_handed_sub),
                        checked = layout.leftHanded,
                        onCheckedChange = onSetLeftHanded,
                        modifier = Modifier.testTag("ctrl_left_handed_switch"),
                    )
                }

                // 2) Button style
                ApkadeCard {
                    SectionHeading(
                        title = stringResource(R.string.ctrl_style_title),
                        subtitle = stringResource(R.string.ctrl_style_sub),
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ButtonStyle.entries.forEach { style ->
                            SelectablePillChip(
                                text = stringResource(
                                    when (style) {
                                        ButtonStyle.OUTLINE -> R.string.ctrl_style_outline
                                        ButtonStyle.SOLID -> R.string.ctrl_style_solid
                                        ButtonStyle.GLASS -> R.string.ctrl_style_glass
                                        ButtonStyle.NEON -> R.string.ctrl_style_neon
                                    }
                                ),
                                selected = layout.buttonStyle == style,
                                onClick = { onSetButtonStyle(style) },
                                modifier = Modifier.testTag("ctrl_style_${style.id}"),
                            )
                        }
                    }
                }

                // 3) Shape & color
                ApkadeCard {
                    SectionHeading(
                        title = stringResource(R.string.ctrl_shape_title),
                        subtitle = stringResource(R.string.ctrl_shape_sub),
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ButtonShape.entries.forEach { shape ->
                            SelectablePillChip(
                                text = stringResource(
                                    when (shape) {
                                        ButtonShape.CIRCLE -> R.string.ctrl_shape_circle
                                        ButtonShape.ROUNDED_SQUARE -> R.string.ctrl_shape_rounded
                                        ButtonShape.SQUARE -> R.string.ctrl_shape_square
                                        ButtonShape.DIAMOND -> R.string.ctrl_shape_diamond
                                    }
                                ),
                                selected = layout.buttonShape == shape,
                                onClick = { onSetButtonShape(shape) },
                                modifier = Modifier.testTag("ctrl_shape_${shape.id}"),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.ctrl_color_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    ButtonColorPaletteRow(
                        selectedArgb = layout.buttonColorArgb,
                        onSelect = onSetButtonColor,
                    )
                }

                // 4) Movement mode
                ApkadeCard {
                    SectionHeading(
                        title = stringResource(R.string.ctrl_movement_title),
                        subtitle = null,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val modes = buildList {
                            add(MovementMode.AUTO)
                            add(MovementMode.DPAD)
                            add(MovementMode.SINGLE_STICK)
                            if (state.targetSystem.supportsDualAnalog) add(MovementMode.DUAL_STICK)
                        }
                        modes.forEach { mode ->
                            SelectablePillChip(
                                text = stringResource(
                                    when (mode) {
                                        MovementMode.AUTO -> R.string.ctrl_movement_auto
                                        MovementMode.DPAD -> R.string.ctrl_movement_dpad
                                        MovementMode.SINGLE_STICK -> R.string.ctrl_movement_single
                                        MovementMode.DUAL_STICK -> R.string.ctrl_movement_dual
                                    }
                                ),
                                selected = layout.movementMode == mode,
                                onClick = { onSetMovementMode(mode) },
                                modifier = Modifier.testTag("ctrl_movement_${mode.id}"),
                            )
                        }
                    }
                    if (!state.targetSystem.usesAnalogPrimary) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.ctrl_movement_digital_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 5) Visual editor canvas + selected inspector + add/reset actions
                ApkadeCard {
                    SectionHeading(
                        title = stringResource(R.string.ctrl_editor_title),
                        subtitle = stringResource(R.string.ctrl_editor_hint),
                    )
                    Spacer(Modifier.height(12.dp))
                    val currentSelected by rememberUpdatedState(state.selectedButton)
                    val currentScaleByFactor by rememberUpdatedState(onScaleButtonByFactor)
                    val isLandscapeCanvas = layout.orientation == ControlOrientation.LANDSCAPE

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(if (isLandscapeCanvas) 16f / 9f else 0.98f)
                                .clip(CardShape)
                                .background(ApkadeBgDark)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val pressedCount = event.changes.count { it.pressed }
                                            if (pressedCount >= 2) {
                                                val zoom = event.calculateZoom()
                                                if (abs(zoom - 1f) > 0.005f) {
                                                    val target = currentSelected
                                                    if (target != null) {
                                                        currentScaleByFactor(target, zoom)
                                                    }
                                                    event.changes.forEach { it.consume() }
                                                }
                                            } else if (pressedCount == 0) {
                                                break
                                            }
                                        }
                                    }
                                }
                                .testTag("touch_editor_canvas"),
                        ) {
                            val density = LocalDensity.current
                            val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                            val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val padRectW = if (isLandscapeCanvas) size.width * 0.48f else size.width * 0.84f
                                val padRectH = if (isLandscapeCanvas) size.height * 0.78f else size.height * 0.24f
                                val padTop = if (isLandscapeCanvas) (size.height - padRectH) / 2f else size.height * 0.04f
                                val padLeft = (size.width - padRectW) / 2f
                                val corner = 12.dp.toPx()
                                drawRoundRect(
                                    color = ApkadeCardElevatedDark.copy(alpha = 0.55f),
                                    topLeft = Offset(padLeft, padTop),
                                    size = Size(padRectW, padRectH),
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.14f),
                                    topLeft = Offset(padLeft, padTop),
                                    size = Size(padRectW, padRectH),
                                    cornerRadius = CornerRadius(corner, corner),
                                    style = Stroke(width = 1.dp.toPx()),
                                )
                            }

                            for (spec in visibleControls) {
                                DraggableControlNode(
                                    spec = spec,
                                    layout = layout,
                                    useAnalogStick = useAnalog,
                                    isSelected = spec.id == state.selectedButton,
                                    canvasWidthPx = widthPx,
                                    canvasHeightPx = heightPx,
                                    onSelect = { onSelectButton(spec.id) },
                                    onDragDelta = { dx, dy ->
                                        onMoveButton(spec.id, dx / widthPx, dy / heightPx)
                                    },
                                )
                            }
                        }
                    }

                    if (selectedSpec != null) {
                        Spacer(Modifier.height(12.dp))
                        ApkadeCard(
                            contentPadding = PaddingValues(14.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            borderColor = ApkadeCyan.copy(alpha = 0.35f),
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.controls_selected, touchButtonDisplayName(selectedSpec.id)),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                )
                                SelectablePillChip(
                                    text = stringResource(
                                        if (selectedSpec.visible) R.string.controls_visible else R.string.controls_hidden
                                    ),
                                    selected = selectedSpec.visible,
                                    onClick = onToggleVisible,
                                    leadingIcon = {
                                        Icon(
                                            if (selectedSpec.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            null,
                                            Modifier.size(16.dp),
                                        )
                                    },
                                )
                                if (selectedSpec.id !in NonTurboTouchButtons) {
                                    SelectablePillChip(
                                        text = stringResource(R.string.ctrl_turbo),
                                        selected = selectedSpec.turbo,
                                        onClick = onToggleTurbo,
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Bolt,
                                                null,
                                                Modifier.size(16.dp),
                                                tint = if (selectedSpec.turbo) ApkadeWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        modifier = Modifier.testTag("ctrl_selected_turbo_chip"),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            LabeledSliderRow(
                                label = stringResource(R.string.controls_size),
                                valueText = "${(selectedSpec.scale * 100).roundToInt()}%",
                                value = selectedSpec.scale,
                                onValueChange = onScaleChange,
                                valueRange = 0.55f..1.8f,
                            )
                            LabeledSliderRow(
                                label = stringResource(R.string.controls_opacity),
                                valueText = "${(selectedSpec.alpha * 100).roundToInt()}%",
                                value = selectedSpec.alpha,
                                onValueChange = onAlphaChange,
                                valueRange = 0.2f..1.0f,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { addSheetOpen = true },
                            shape = PillShape,
                            border = BorderStroke(1.dp, ApkadeCyan.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ctrl_add_button_cta"),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp), tint = ApkadeCyan)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ctrl_add_button), color = MaterialTheme.colorScheme.onSurface)
                        }
                        TextButton(
                            onClick = onResetLayout,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ctrl_reset_layout_btn"),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp), tint = ApkadeCyan)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.controls_reset_layout), color = ApkadeCyan)
                        }
                    }
                }

                // 6) All buttons: global opacity, global scale, haptics + strength
                ApkadeCard {
                    SectionHeading(title = stringResource(R.string.ctrl_all_buttons_title), subtitle = null)
                    Spacer(Modifier.height(10.dp))
                    LabeledSliderRow(
                        label = stringResource(R.string.ctrl_global_opacity),
                        valueText = "${(layout.globalOpacity * 100).roundToInt()}%",
                        value = layout.globalOpacity,
                        onValueChange = onSetGlobalOpacity,
                        valueRange = 0.15f..1.0f,
                    )
                    LabeledSliderRow(
                        label = stringResource(R.string.ctrl_global_scale),
                        valueText = "${(layout.globalScale * 100).roundToInt()}%",
                        value = layout.globalScale,
                        onValueChange = onSetGlobalScale,
                        valueRange = 0.6f..1.6f,
                    )
                    Spacer(Modifier.height(4.dp))
                    LabeledSwitchRow(
                        title = stringResource(R.string.controls_haptics),
                        subtitle = stringResource(R.string.ctrl_haptics_sub),
                        checked = layout.hapticsEnabled,
                        onCheckedChange = onSetHapticsEnabled,
                    )
                    if (layout.hapticsEnabled) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HapticStrength.entries.forEach { strength ->
                                SelectablePillChip(
                                    text = stringResource(
                                        when (strength) {
                                            HapticStrength.LIGHT -> R.string.ctrl_haptic_light
                                            HapticStrength.MEDIUM -> R.string.ctrl_haptic_medium
                                            HapticStrength.STRONG -> R.string.ctrl_haptic_strong
                                        }
                                    ),
                                    selected = layout.hapticStrength == strength,
                                    onClick = { onSetHapticStrength(strength) },
                                )
                            }
                        }
                    }
                }

                // 7) Advanced settings
                ApkadeCard {
                    SectionHeading(title = stringResource(R.string.ctrl_advanced_title), subtitle = null)
                    Spacer(Modifier.height(8.dp))
                    LabeledSwitchRow(
                        title = stringResource(R.string.ctrl_show_touch),
                        subtitle = stringResource(R.string.ctrl_show_touch_sub),
                        checked = layout.showTouchControls,
                        onCheckedChange = onSetShowTouchControls,
                    )
                    LabeledSwitchRow(
                        title = stringResource(R.string.ctrl_hide_gamepad),
                        checked = layout.hideWhenGamepadConnected,
                        onCheckedChange = onSetHideWhenGamepad,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.ctrl_stick_behavior),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectablePillChip(
                            text = stringResource(R.string.ctrl_stick_fixed),
                            selected = !layout.floatingStick,
                            onClick = { onSetFloatingStick(false) },
                        )
                        SelectablePillChip(
                            text = stringResource(R.string.ctrl_stick_floating),
                            selected = layout.floatingStick,
                            onClick = { onSetFloatingStick(true) },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LabeledSliderRow(
                        label = stringResource(R.string.ctrl_deadzone),
                        valueText = "${(layout.deadzone * 100).roundToInt()}%",
                        value = layout.deadzone,
                        onValueChange = onSetDeadzone,
                        valueRange = 0.05f..0.6f,
                    )
                    LabeledSliderRow(
                        label = stringResource(R.string.ctrl_sensitivity),
                        valueText = "${(layout.sensitivity * 100).roundToInt()}%",
                        value = layout.sensitivity,
                        onValueChange = onSetSensitivity,
                        valueRange = 0.5f..2.0f,
                    )
                    LabeledSliderRow(
                        label = stringResource(R.string.ctrl_turbo_speed),
                        valueText = stringResource(R.string.ctrl_turbo_rate_fmt, layout.turboSpeedHz),
                        value = layout.turboSpeedHz.toFloat(),
                        onValueChange = { onSetTurboSpeedHz(it.roundToInt()) },
                        valueRange = 4f..24f,
                        steps = 19,
                    )
                    LabeledSwitchRow(
                        title = stringResource(R.string.ctrl_diagonals),
                        checked = layout.allowDiagonals,
                        onCheckedChange = onSetAllowDiagonals,
                    )
                    LabeledSwitchRow(
                        title = stringResource(R.string.ctrl_slide_buttons),
                        checked = layout.slideBetweenButtons,
                        onCheckedChange = onSetSlideBetweenButtons,
                    )
                }

                GradientPrimaryButton(
                    text = stringResource(R.string.controls_save_cta),
                    onClick = onSaveLayout,
                    modifier = Modifier
                        .padding(bottom = 20.dp)
                        .testTag("save_layout_button"),
                )
            }
        }
    }

    if (addSheetOpen) {
        AddButtonSheet(
            hiddenButtons = hiddenButtons,
            onAdd = { id ->
                onSetButtonVisible(id, true)
                addSheetOpen = false
            },
            onDismiss = { addSheetOpen = false },
        )
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String?) {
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
private fun OrientationSegmentedRow(
    selected: ControlOrientation,
    onSelect: (ControlOrientation) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, PillShape),
    ) {
        ControlOrientation.entries.forEachIndexed { idx, orientation ->
            val isSelected = selected == orientation
            val label = stringResource(
                if (orientation == ControlOrientation.LANDSCAPE) R.string.ctrl_orient_landscape
                else R.string.ctrl_orient_portrait
            )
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
                        this.selected = isSelected
                    }
                    .clickable { onSelect(orientation) }
                    .testTag("ctrl_orient_${orientation.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = ApkadeCyan)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            if (idx == 0) {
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
