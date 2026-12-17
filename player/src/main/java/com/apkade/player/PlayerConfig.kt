package com.apkade.player

import android.content.Context
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

data class PlayerGraphics(
    val resolutionScale: Int = 1,
    val shader: String = "smooth",
    val aspectRatio: String = "original",
    val frameSkip: Int = 0,
    val fastForwardSpeed: Int = 2,
    val showFps: Boolean = false,
    val lowLatencyAudio: Boolean = true,
    val autoSaveOnPause: Boolean = true,
    val displayScalePercent: Int = 100,
    val performanceMode: String = "auto",
    val saveSlotsEnabled: Boolean = true,
    val saveSlotCount: Int = 8,
    val backupEachSlot: Boolean = true,
    val resumeOnStart: Boolean = true,
)

data class PlayerTouchSpec(
    val id: String,
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float,
    val alpha: Float,
    val visible: Boolean,
    val turbo: Boolean = false,
)

data class PlayerControls(
    val useAnalogStick: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val controls: List<PlayerTouchSpec> = emptyList(),
    val portraitControls: List<PlayerTouchSpec> = emptyList(),
    val gamepadBindings: Map<String, Int> = emptyMap(),
    val leftHanded: Boolean = false,
    val buttonStyle: String = "outline",
    val buttonShape: String = "circle",
    val buttonColorArgb: Long? = null,
    val movementMode: String = "auto",
    val globalOpacity: Float = 0.70f,
    val globalScale: Float = 1.0f,
    val hapticStrength: String = "medium",
    val showTouchControls: Boolean = true,
    val hideWhenGamepadConnected: Boolean = true,
    val floatingStick: Boolean = false,
    val deadzone: Float = 0.25f,
    val sensitivity: Float = 1.0f,
    val turboSpeedHz: Int = 12,
    val allowDiagonals: Boolean = true,
    val slideBetweenButtons: Boolean = true,
)

data class PlayerConfig(
    val gameId: String,
    val title: String,
    val packageId: String,
    val versionName: String,
    val versionCode: Int,
    val inGameLanguage: String,
    val systemId: String,
    val systemShortName: String,
    val coreId: String,
    val coreLibrary: String,
    val coreName: String,
    val coreLicense: String,
    val romAssetName: String,
    val discBundleZip: Boolean,
    val companionFiles: List<String>,
    val hasSystemAssets: Boolean,
    val biosFiles: List<String>,
    val usesAnalogPrimary: Boolean,
    val supportsDualAnalog: Boolean,
    val usesTouchScreen: Boolean,
    val nativeAspectRatio: Float,
    val graphics: PlayerGraphics,
    val controls: PlayerControls,
) {
    companion object {
        const val CONFIG_ASSET_PATH = "apkade/config.json"

        private fun parseTouchArray(arr: JSONArray?): List<PlayerTouchSpec> {
            if (arr == null) return emptyList()
            val list = mutableListOf<PlayerTouchSpec>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                list += PlayerTouchSpec(
                    id = item.optString("id"),
                    xFraction = item.optDouble("xFraction", 0.5).toFloat(),
                    yFraction = item.optDouble("yFraction", 0.5).toFloat(),
                    scale = item.optDouble("scale", 1.0).toFloat(),
                    alpha = item.optDouble("alpha", 0.9).toFloat(),
                    visible = item.optBoolean("visible", true),
                    turbo = item.optBoolean("turbo", false),
                )
            }
            return list
        }

        private fun parseStringArray(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotEmpty()) list += v
            }
            return list
        }

        fun load(context: Context): PlayerConfig? {
            return runCatching {
                val raw = context.assets.open(CONFIG_ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(raw)
                val gfxObj = root.optJSONObject("graphics") ?: JSONObject()
                val ctrlObj = root.optJSONObject("controls") ?: JSONObject()

                val controlsList = parseTouchArray(ctrlObj.optJSONArray("controls"))
                val portraitList = parseTouchArray(ctrlObj.optJSONArray("portraitControls"))

                val bindings = mutableMapOf<String, Int>()
                val bindObj = ctrlObj.optJSONObject("gamepadBindings")
                if (bindObj != null) {
                    val keys = bindObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        bindings[k] = bindObj.optInt(k, KeyEvent.KEYCODE_UNKNOWN)
                    }
                }

                val colorArgb = if (ctrlObj.has("buttonColorArgb") && !ctrlObj.isNull("buttonColorArgb")) {
                    ctrlObj.optLong("buttonColorArgb")
                } else {
                    null
                }

                val usesAnalog = root.optBoolean("usesAnalogPrimary", false)
                val movementMode = ctrlObj.optString("movementMode", "auto").lowercase()
                val effectiveAnalog = when (movementMode) {
                    "dpad" -> false
                    "single_stick", "dual_stick" -> true
                    "auto" -> if (ctrlObj.has("movementMode")) usesAnalog else ctrlObj.optBoolean("useAnalogStick", usesAnalog)
                    else -> ctrlObj.optBoolean("useAnalogStick", usesAnalog)
                }

                PlayerConfig(
                    gameId = root.optString("gameId", "game"),
                    title = root.optString("title", "APKade Game"),
                    packageId = root.optString("packageId", context.packageName),
                    versionName = root.optString("versionName", "1.0"),
                    versionCode = root.optInt("versionCode", 1).coerceAtLeast(1),
                    inGameLanguage = root.optString("inGameLanguage", "system").lowercase(),
                    systemId = root.optString("systemId", "gba"),
                    systemShortName = root.optString("systemShortName", "GBA"),
                    coreId = root.optString("coreId", ""),
                    coreLibrary = root.optString("coreLibrary", ""),
                    coreName = root.optString("coreName", "libretro"),
                    coreLicense = root.optString("coreLicense", ""),
                    romAssetName = root.optString("romAssetName", "game.bin"),
                    discBundleZip = root.optBoolean("discBundleZip", false),
                    companionFiles = parseStringArray(root.optJSONArray("companionFiles")),
                    hasSystemAssets = root.optBoolean("hasSystemAssets", false),
                    biosFiles = parseStringArray(root.optJSONArray("biosFiles")),
                    usesAnalogPrimary = usesAnalog,
                    supportsDualAnalog = root.optBoolean("supportsDualAnalog", false),
                    usesTouchScreen = root.optBoolean("usesTouchScreen", false),
                    nativeAspectRatio = root.optDouble("nativeAspectRatio", 1.5).toFloat(),
                    graphics = PlayerGraphics(
                        resolutionScale = gfxObj.optInt("resolutionScale", 1).coerceIn(1, 4),
                        shader = gfxObj.optString("shader", "smooth").lowercase(),
                        aspectRatio = gfxObj.optString("aspectRatio", "original").lowercase(),
                        frameSkip = gfxObj.optInt("frameSkip", 0).coerceIn(0, 3),
                        fastForwardSpeed = gfxObj.optInt("fastForwardSpeed", 2).coerceIn(2, 6),
                        showFps = gfxObj.optBoolean("showFps", false),
                        lowLatencyAudio = gfxObj.optBoolean("lowLatencyAudio", true),
                        autoSaveOnPause = gfxObj.optBoolean("autoSaveOnPause", true),
                        displayScalePercent = gfxObj.optInt("displayScalePercent", 100).coerceIn(50, 100),
                        performanceMode = gfxObj.optString("performanceMode", "auto").lowercase(),
                        saveSlotsEnabled = gfxObj.optBoolean("saveSlotsEnabled", true),
                        saveSlotCount = gfxObj.optInt("saveSlotCount", 8).coerceIn(1, 10),
                        backupEachSlot = gfxObj.optBoolean("backupEachSlot", true),
                        resumeOnStart = gfxObj.optBoolean("resumeOnStart", gfxObj.optBoolean("autoSaveOnPause", true)),
                    ),
                    controls = PlayerControls(
                        useAnalogStick = effectiveAnalog,
                        hapticsEnabled = ctrlObj.optBoolean("hapticsEnabled", true),
                        controls = controlsList,
                        portraitControls = portraitList,
                        gamepadBindings = bindings,
                        leftHanded = ctrlObj.optBoolean("leftHanded", false),
                        buttonStyle = ctrlObj.optString("buttonStyle", "outline").lowercase(),
                        buttonShape = ctrlObj.optString("buttonShape", "circle").lowercase(),
                        buttonColorArgb = colorArgb,
                        movementMode = movementMode,
                        globalOpacity = ctrlObj.optDouble("globalOpacity", 0.70).toFloat().coerceIn(0.15f, 1.0f),
                        globalScale = ctrlObj.optDouble("globalScale", 1.0).toFloat().coerceIn(0.6f, 1.6f),
                        hapticStrength = ctrlObj.optString("hapticStrength", "medium").lowercase(),
                        showTouchControls = ctrlObj.optBoolean("showTouchControls", true),
                        hideWhenGamepadConnected = ctrlObj.optBoolean("hideWhenGamepadConnected", true),
                        floatingStick = ctrlObj.optBoolean("floatingStick", false),
                        deadzone = ctrlObj.optDouble("deadzone", 0.25).toFloat().coerceIn(0.05f, 0.6f),
                        sensitivity = ctrlObj.optDouble("sensitivity", 1.0).toFloat().coerceIn(0.5f, 2.0f),
                        turboSpeedHz = ctrlObj.optInt("turboSpeedHz", 12).coerceIn(4, 24),
                        allowDiagonals = ctrlObj.optBoolean("allowDiagonals", true),
                        slideBetweenButtons = ctrlObj.optBoolean("slideBetweenButtons", true),
                    ),
                )
            }.getOrNull()
        }
    }
}
