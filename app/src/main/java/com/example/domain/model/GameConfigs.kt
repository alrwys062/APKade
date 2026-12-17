package com.example.domain.model

import android.view.KeyEvent
import kotlinx.serialization.Serializable

@Serializable
enum class ShaderPreset(val id: String) {
    DEFAULT("default"),
    SHARP("sharp"),
    SMOOTH("smooth"),
    LCD("lcd"),
    CRT("crt"),
    PIXEL_SMOOTH("pixel_smooth"),
}

@Serializable
enum class AspectMode(val id: String) {
    ORIGINAL("original"),
    RATIO_4_3("4:3"),
    RATIO_16_9("16:9"),
    STRETCH("stretch"),
}

@Serializable
enum class PerformanceMode(val id: String) {
    AUTO("auto"),
    BALANCED("balanced"),
    SPEED("speed"),
    QUALITY("quality"),
}

enum class PerformanceTier { HIGH, BALANCED, BATTERY }

@Serializable
data class GraphicsConfig(
    val resolutionScale: Int = 1,
    val shader: ShaderPreset = ShaderPreset.SMOOTH,
    val aspectRatio: AspectMode = AspectMode.ORIGINAL,
    val frameSkip: Int = 0,
    val fastForwardSpeed: Int = 2,
    val showFps: Boolean = false,
    val lowLatencyAudio: Boolean = true,
    val autoSaveOnPause: Boolean = true,
    val displayScalePercent: Int = 100,
    val performanceMode: PerformanceMode = PerformanceMode.AUTO,
    val saveSlotsEnabled: Boolean = true,
    val saveSlotCount: Int = 8,
    val backupEachSlot: Boolean = true,
    val resumeOnStart: Boolean = true,
)

@Serializable
enum class LayoutPreset(val id: String) {
    PLATFORMER("platformer"),
    CLASSIC("classic"),
    COMPACT("compact"),
}

@Serializable
enum class ControlOrientation(val id: String) {
    LANDSCAPE("landscape"),
    PORTRAIT("portrait"),
}

@Serializable
enum class ButtonStyle(val id: String) {
    OUTLINE("outline"),
    SOLID("solid"),
    GLASS("glass"),
    NEON("neon"),
}

@Serializable
enum class ButtonShape(val id: String) {
    CIRCLE("circle"),
    ROUNDED_SQUARE("rounded_square"),
    SQUARE("square"),
    DIAMOND("diamond"),
}

@Serializable
enum class MovementMode(val id: String) {
    AUTO("auto"),
    DPAD("dpad"),
    SINGLE_STICK("single_stick"),
    DUAL_STICK("dual_stick"),
}

@Serializable
enum class HapticStrength(val id: String) {
    LIGHT("light"),
    MEDIUM("medium"),
    STRONG("strong"),
}

@Serializable
enum class TouchButtonId(val label: String) {
    STICK_OR_DPAD("PAD"),
    RIGHT_STICK("R-STK"),
    A("A"),
    B("B"),
    X("X"),
    Y("Y"),
    L("L"),
    R("R"),
    L2("L2"),
    R2("R2"),
    L3("L3"),
    R3("R3"),
    START("START"),
    SELECT("SELECT"),
    FAST_FORWARD("FF"),
    SAVE("SAVE"),
    MENU("MENU"),
}

@Serializable
data class TouchControlSpec(
    val id: TouchButtonId,
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1.0f,
    val alpha: Float = 0.9f,
    val visible: Boolean = true,
    val turbo: Boolean = false,
)

@Serializable
data class ControlLayoutConfig(
    val useAnalogStick: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val controls: List<TouchControlSpec>,
    val portraitControls: List<TouchControlSpec> = emptyList(),
    val gamepadBindings: Map<String, Int> = defaultGamepadBindings(),
    val preset: LayoutPreset = LayoutPreset.CLASSIC,
    val orientation: ControlOrientation = ControlOrientation.LANDSCAPE,
    val leftHanded: Boolean = false,
    val buttonStyle: ButtonStyle = ButtonStyle.OUTLINE,
    val buttonShape: ButtonShape = ButtonShape.CIRCLE,
    val buttonColorArgb: Long? = null,
    val movementMode: MovementMode = MovementMode.AUTO,
    val globalOpacity: Float = 0.70f,
    val globalScale: Float = 1.0f,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val showTouchControls: Boolean = true,
    val hideWhenGamepadConnected: Boolean = true,
    val floatingStick: Boolean = false,
    val deadzone: Float = 0.25f,
    val sensitivity: Float = 1.0f,
    val turboSpeedHz: Int = 12,
    val allowDiagonals: Boolean = true,
    val slideBetweenButtons: Boolean = true,
) {
    fun controlsFor(targetOrientation: ControlOrientation, system: ConsoleSystem): List<TouchControlSpec> {
        val base = when (targetOrientation) {
            ControlOrientation.LANDSCAPE -> controls
            ControlOrientation.PORTRAIT -> portraitControls.ifEmpty {
                buildControlsList(system, preset, ControlOrientation.PORTRAIT, movementMode)
            }
        }
        val existingIds = base.mapTo(HashSet()) { it.id }
        if (existingIds.size == TouchButtonId.entries.size) return base
        val fallback = buildControlsList(system, preset, targetOrientation, movementMode)
        return base + fallback.filter { it.id !in existingIds }
    }

    fun withControlsFor(
        targetOrientation: ControlOrientation,
        updated: List<TouchControlSpec>,
    ): ControlLayoutConfig = when (targetOrientation) {
        ControlOrientation.LANDSCAPE -> copy(controls = updated)
        ControlOrientation.PORTRAIT -> copy(portraitControls = updated)
    }

    fun effectiveUsesAnalog(system: ConsoleSystem): Boolean = when (movementMode) {
        MovementMode.AUTO -> system.usesAnalogPrimary
        MovementMode.DPAD -> false
        MovementMode.SINGLE_STICK, MovementMode.DUAL_STICK -> true
    }

    companion object {
        val allVirtualActions = listOf(
            "UP", "DOWN", "LEFT", "RIGHT",
            "A", "B", "X", "Y", "L", "R", "L2", "R2", "L3", "R3",
            "START", "SELECT", "FAST_FORWARD", "QUICK_SAVE", "QUICK_LOAD", "MENU",
        )

        val buttonColorPalette = listOf(
            0xFF00E5FFL, // APKade Cyan
            0xFF7C4DFFL, // APKade Violet
            0xFF3399FFL, // Sky Blue
            0xFF2CE5A7L, // Mint
            0xFFFF5C7AL, // Coral Red
            0xFFFFB74DL, // Amber
            0xFFFFE066L, // Yellow
            0xFFF06292L, // Pink
            0xFFF6F8FFL, // Crisp White
        )

        fun defaultGamepadBindings(): Map<String, Int> = mapOf(
            "UP" to KeyEvent.KEYCODE_DPAD_UP,
            "DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
            "LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
            "RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT,
            "A" to KeyEvent.KEYCODE_BUTTON_A,
            "B" to KeyEvent.KEYCODE_BUTTON_B,
            "X" to KeyEvent.KEYCODE_BUTTON_X,
            "Y" to KeyEvent.KEYCODE_BUTTON_Y,
            "L" to KeyEvent.KEYCODE_BUTTON_L1,
            "R" to KeyEvent.KEYCODE_BUTTON_R1,
            "L2" to KeyEvent.KEYCODE_BUTTON_L2,
            "R2" to KeyEvent.KEYCODE_BUTTON_R2,
            "L3" to KeyEvent.KEYCODE_BUTTON_THUMBL,
            "R3" to KeyEvent.KEYCODE_BUTTON_THUMBR,
            "START" to KeyEvent.KEYCODE_BUTTON_START,
            "SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
            "FAST_FORWARD" to KeyEvent.KEYCODE_BUTTON_C,
            "QUICK_SAVE" to KeyEvent.KEYCODE_BUTTON_THUMBL,
            "QUICK_LOAD" to KeyEvent.KEYCODE_BUTTON_THUMBR,
            "MENU" to KeyEvent.KEYCODE_BUTTON_MODE,
        )

        fun defaultFor(system: ConsoleSystem): ControlLayoutConfig = presetFor(
            system = system,
            preset = LayoutPreset.CLASSIC,
            orientation = ControlOrientation.LANDSCAPE,
            leftHanded = false,
            movementMode = MovementMode.AUTO,
        )

        fun presetFor(
            system: ConsoleSystem,
            preset: LayoutPreset,
            orientation: ControlOrientation = ControlOrientation.LANDSCAPE,
            leftHanded: Boolean = false,
            movementMode: MovementMode = MovementMode.AUTO,
        ): ControlLayoutConfig {
            val analog = when (movementMode) {
                MovementMode.AUTO -> system.usesAnalogPrimary
                MovementMode.DPAD -> false
                MovementMode.SINGLE_STICK, MovementMode.DUAL_STICK -> true
            }
            return ControlLayoutConfig(
                useAnalogStick = analog,
                hapticsEnabled = true,
                controls = buildControlsList(system, preset, ControlOrientation.LANDSCAPE, movementMode),
                portraitControls = buildControlsList(system, preset, ControlOrientation.PORTRAIT, movementMode),
                preset = preset,
                orientation = orientation,
                leftHanded = leftHanded,
                movementMode = movementMode,
            )
        }

        fun buildControlsList(
            system: ConsoleSystem,
            preset: LayoutPreset,
            orientation: ControlOrientation,
            movementMode: MovementMode,
        ): List<TouchControlSpec> {
            val showXy = system.hasFourFaceButtons
            val showLr = system.hasShoulderButtons
            val showL2R2 = system.hasTriggersL2R2
            val showRightStick = movementMode == MovementMode.DUAL_STICK && system.supportsDualAnalog
            val compactScale = when (preset) {
                LayoutPreset.COMPACT -> 0.84f
                LayoutPreset.PLATFORMER -> 1.06f
                LayoutPreset.CLASSIC -> 1.0f
            }
            return if (orientation == ControlOrientation.LANDSCAPE) {
                val (padX, padY) = when (preset) {
                    LayoutPreset.COMPACT -> 0.14f to 0.70f
                    LayoutPreset.PLATFORMER -> 0.16f to 0.66f
                    LayoutPreset.CLASSIC -> 0.16f to 0.64f
                }
                val (faceX, faceY, spread) = when (preset) {
                    LayoutPreset.COMPACT -> Triple(0.84f, 0.70f, 0.075f)
                    LayoutPreset.PLATFORMER -> Triple(0.83f, 0.66f, 0.092f)
                    LayoutPreset.CLASSIC -> Triple(0.83f, 0.64f, 0.088f)
                }
                val platformerTilt = if (preset == LayoutPreset.PLATFORMER && !showXy) 0.05f else 0f
                listOf(
                    TouchControlSpec(TouchButtonId.STICK_OR_DPAD, padX, padY, scale = 1.08f * compactScale, alpha = 1.0f, visible = true),
                    TouchControlSpec(TouchButtonId.RIGHT_STICK, 0.66f, 0.78f, scale = 0.86f * compactScale, alpha = 0.92f, visible = showRightStick),
                    TouchControlSpec(TouchButtonId.X, faceX, (faceY - spread * 1.45f).coerceAtLeast(0.24f), scale = 0.92f * compactScale, alpha = 1.0f, visible = showXy),
                    TouchControlSpec(TouchButtonId.A, (faceX + spread).coerceAtMost(0.94f), faceY - platformerTilt, scale = 0.98f * compactScale, alpha = 1.0f, visible = true),
                    TouchControlSpec(TouchButtonId.B, if (showXy) faceX else (faceX - spread * 0.7f), if (showXy) (faceY + spread * 1.45f).coerceAtMost(0.90f) else faceY + platformerTilt + 0.06f, scale = 0.98f * compactScale, alpha = 1.0f, visible = true),
                    TouchControlSpec(TouchButtonId.Y, (faceX - spread).coerceAtLeast(0.58f), faceY, scale = 0.92f * compactScale, alpha = 1.0f, visible = showXy),
                    TouchControlSpec(TouchButtonId.L, 0.11f, 0.17f, scale = 0.88f * compactScale, alpha = 0.92f, visible = showLr),
                    TouchControlSpec(TouchButtonId.R, 0.89f, 0.17f, scale = 0.88f * compactScale, alpha = 0.92f, visible = showLr),
                    TouchControlSpec(TouchButtonId.L2, 0.11f, 0.31f, scale = 0.82f * compactScale, alpha = 0.88f, visible = showL2R2),
                    TouchControlSpec(TouchButtonId.R2, 0.89f, 0.31f, scale = 0.82f * compactScale, alpha = 0.88f, visible = showL2R2),
                    TouchControlSpec(TouchButtonId.L3, 0.28f, 0.88f, scale = 0.72f * compactScale, alpha = 0.82f, visible = false),
                    TouchControlSpec(TouchButtonId.R3, 0.72f, 0.88f, scale = 0.72f * compactScale, alpha = 0.82f, visible = false),
                    TouchControlSpec(TouchButtonId.SELECT, 0.42f, 0.14f, scale = 0.76f * compactScale, alpha = 0.85f, visible = true),
                    TouchControlSpec(TouchButtonId.START, 0.58f, 0.14f, scale = 0.76f * compactScale, alpha = 0.85f, visible = true),
                    TouchControlSpec(TouchButtonId.FAST_FORWARD, 0.50f, 0.26f, scale = 0.72f * compactScale, alpha = 0.82f, visible = true),
                    TouchControlSpec(TouchButtonId.SAVE, 0.68f, 0.14f, scale = 0.70f * compactScale, alpha = 0.82f, visible = false),
                    TouchControlSpec(TouchButtonId.MENU, 0.50f, 0.89f, scale = 0.74f * compactScale, alpha = 0.85f, visible = true),
                )
            } else {
                val (padX, padY) = when (preset) {
                    LayoutPreset.COMPACT -> 0.22f to 0.56f
                    LayoutPreset.PLATFORMER -> 0.23f to 0.54f
                    LayoutPreset.CLASSIC -> 0.23f to 0.54f
                }
                val (faceX, faceY, spread) = when (preset) {
                    LayoutPreset.COMPACT -> Triple(0.76f, 0.56f, 0.11f)
                    LayoutPreset.PLATFORMER -> Triple(0.75f, 0.54f, 0.135f)
                    LayoutPreset.CLASSIC -> Triple(0.75f, 0.54f, 0.13f)
                }
                listOf(
                    TouchControlSpec(TouchButtonId.STICK_OR_DPAD, padX, padY, scale = 1.06f * compactScale, alpha = 1.0f, visible = true),
                    TouchControlSpec(TouchButtonId.RIGHT_STICK, 0.64f, 0.77f, scale = 0.82f * compactScale, alpha = 0.92f, visible = showRightStick),
                    TouchControlSpec(TouchButtonId.X, faceX, (faceY - spread * 1.15f).coerceAtLeast(0.24f), scale = 0.92f * compactScale, alpha = 1.0f, visible = showXy),
                    TouchControlSpec(TouchButtonId.A, (faceX + spread).coerceAtMost(0.92f), faceY, scale = 0.96f * compactScale, alpha = 1.0f, visible = true),
                    TouchControlSpec(TouchButtonId.B, if (showXy) faceX else (faceX - spread * 0.75f), if (showXy) (faceY + spread * 1.15f).coerceAtMost(0.84f) else faceY + 0.10f, scale = 0.96f * compactScale, alpha = 1.0f, visible = true),
                    TouchControlSpec(TouchButtonId.Y, (faceX - spread).coerceAtLeast(0.54f), faceY, scale = 0.92f * compactScale, alpha = 1.0f, visible = showXy),
                    TouchControlSpec(TouchButtonId.L, 0.14f, 0.16f, scale = 0.84f * compactScale, alpha = 0.90f, visible = showLr),
                    TouchControlSpec(TouchButtonId.R, 0.86f, 0.16f, scale = 0.84f * compactScale, alpha = 0.90f, visible = showLr),
                    TouchControlSpec(TouchButtonId.L2, 0.31f, 0.16f, scale = 0.76f * compactScale, alpha = 0.86f, visible = showL2R2),
                    TouchControlSpec(TouchButtonId.R2, 0.69f, 0.16f, scale = 0.76f * compactScale, alpha = 0.86f, visible = showL2R2),
                    TouchControlSpec(TouchButtonId.L3, 0.22f, 0.82f, scale = 0.72f * compactScale, alpha = 0.82f, visible = false),
                    TouchControlSpec(TouchButtonId.R3, 0.78f, 0.82f, scale = 0.72f * compactScale, alpha = 0.82f, visible = false),
                    TouchControlSpec(TouchButtonId.SELECT, 0.36f, 0.88f, scale = 0.78f * compactScale, alpha = 0.85f, visible = true),
                    TouchControlSpec(TouchButtonId.START, 0.64f, 0.88f, scale = 0.78f * compactScale, alpha = 0.85f, visible = true),
                    TouchControlSpec(TouchButtonId.FAST_FORWARD, 0.50f, 0.16f, scale = 0.72f * compactScale, alpha = 0.82f, visible = true),
                    TouchControlSpec(TouchButtonId.SAVE, 0.50f, 0.30f, scale = 0.70f * compactScale, alpha = 0.82f, visible = false),
                    TouchControlSpec(TouchButtonId.MENU, 0.50f, 0.88f, scale = 0.74f * compactScale, alpha = 0.85f, visible = true),
                )
            }
        }
    }
}

@Serializable
data class SelectedGameFile(
    val localPath: String,
    val displayName: String,
    val sizeBytes: Long,
)

data class DiscValidationResult(
    val primaryFile: SelectedGameFile?,
    val missingFiles: List<String> = emptyList(),
    val optionalMissingFiles: List<String> = emptyList(),
    val unsafeReferences: List<String> = emptyList(),
    val referencedCount: Int = 0,
) {
    val hasBlockingIssues: Boolean get() = missingFiles.isNotEmpty() || unsafeReferences.isNotEmpty()
}

@Serializable
data class StandaloneGamePayload(
    val schemaVersion: Int = 3,
    val gameId: String,
    val title: String,
    val packageId: String,
    val versionName: String = "1.0",
    val versionCode: Int = 1,
    val inGameLanguage: String = "system",
    val systemId: String,
    val systemShortName: String,
    val coreId: String = "",
    val coreLibrary: String,
    val coreName: String,
    val coreLicense: String,
    val romAssetName: String,
    val discBundleZip: Boolean = false,
    val companionFiles: List<String> = emptyList(),
    val hasSystemAssets: Boolean = false,
    val biosFiles: List<String> = emptyList(),
    val usesAnalogPrimary: Boolean = false,
    val supportsDualAnalog: Boolean = false,
    val usesTouchScreen: Boolean = false,
    val nativeAspectRatio: Float,
    val graphics: GraphicsConfig,
    val controls: ControlLayoutConfig,
)

@Serializable
enum class DetectionMethod { HEADER, EXTENSION, MANUAL, UNKNOWN }

data class RomDetectionResult(
    val system: ConsoleSystem?,
    val confidence: Int,
    val method: DetectionMethod,
    val sourceFileName: String,
    val effectiveRomName: String,
    val zipEntryName: String? = null,
    val zipRomCandidates: List<String> = emptyList(),
    val isDiscZipBundle: Boolean = false,
    val headerTitle: String? = null,
    val romSizeBytes: Long = 0L,
    val sha256Prefix: String = "",
    val detailNote: String = "",
)

data class ControlProfileExport(
    val key: String,
    val systemId: String,
    val layout: ControlLayoutConfig,
)

@Serializable
data class ControlProfilesBundle(
    val version: Int = 1,
    val profiles: List<SerializedProfile>,
) {
    @Serializable
    data class SerializedProfile(
        val key: String,
        val systemId: String,
        val layout: ControlLayoutConfig,
    )
}
