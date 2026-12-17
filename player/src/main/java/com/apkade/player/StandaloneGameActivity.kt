package com.apkade.player

import android.app.ActivityManager
import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.Variable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Standalone game activity bundled into every APKade-generated APK.
 * Loads the embedded ROM, config.json, and matching libretro core via LibretroDroid.
 */
class StandaloneGameActivity : ComponentActivity(), TouchInputListener {
    private data class ResolvedPerformance(
        val resolutionScale: Int,
        val frameSkip: Int,
        val skipDuplicateFrames: Boolean,
    )

    private var config: PlayerConfig? = null
    private var retroView: GLRetroView? = null
    private var screenContainer: FrameLayout? = null
    private var touchOverlay: TouchOverlayView? = null
    private var fpsView: TextView? = null
    private var saveBadgeView: SaveBadgeView? = null
    private lateinit var saveManager: SaveManager

    private var isFastForward = false
    private var showFps = false
    private var showTouchControls = true
    private var autoHiddenByGamepad = false
    private var useAnalogStick = true
    private var lastAnalogActive = false
    private var lastRightAnalogActive = false
    private var resumedAutoSaveOnce = false
    private var isGamePaused = false
    private var lastFixedW = -1
    private var lastFixedH = -1
    private var shaderIndex = 0
    private val shaderOrder = listOf("smooth", "sharp", "crt", "lcd", "pixel_smooth")

    private var lastTouchUp = false
    private var lastTouchDown = false
    private var lastTouchLeft = false
    private var lastTouchRight = false
    private var pauseDialog: AlertDialog? = null
    private var saveDialog: AlertDialog? = null

    private var frameCount = 0
    private var lastFpsTimestamp = 0L
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (lastFpsTimestamp == 0L) lastFpsTimestamp = frameTimeNanos
            frameCount++
            val elapsedMs = (frameTimeNanos - lastFpsTimestamp) / 1_000_000L
            if (elapsedMs >= 500L) {
                val fps = (frameCount * 1000L) / elapsedMs
                fpsView?.text = "$fps FPS"
                frameCount = 0
                lastFpsTimestamp = frameTimeNanos
            }
            if (showFps) {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    private val exportSavesLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        persistSramSafely()
        val s = currentStrings()
        val res = saveManager.exportAllToZip(uri)
        val msg = res.fold(
            onSuccess = { String.format(s.exportedFmt, it) },
            onFailure = { String.format(s.exportFailedFmt, it.message ?: "") },
        )
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private val importSavesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val s = currentStrings()
        val res = saveManager.importAllFromZip(uri)
        res.onSuccess { count ->
            saveManager.readSram()?.let { runCatching { retroView?.unserializeSRAM(it) } }
            Toast.makeText(this, String.format(s.importedFmt, count), Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(this, String.format(s.importFailedFmt, err.message ?: ""), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveMode()
        saveManager = SaveManager(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                openPauseMenu()
            }
        })

        val loaded = PlayerConfig.load(this)
        if (loaded == null) {
            showErrorScreen("APKade Template", "No game payload found in assets/apkade/config.json.")
            return
        }
        config = loaded
        title = loaded.title
        showFps = loaded.graphics.showFps
        showTouchControls = loaded.controls.showTouchControls
        useAnalogStick = loaded.controls.useAnalogStick
        val initialShader = if (loaded.graphics.shader == "default") "smooth" else loaded.graphics.shader
        shaderIndex = shaderOrder.indexOf(initialShader).coerceAtLeast(0)

        lifecycleScope.launch {
            val setup = withContext(Dispatchers.IO) { prepareRuntimeFiles(loaded) }
            setup.fold(
                onSuccess = { (corePath, romFile) -> mountPlayerUi(loaded, corePath, romFile) },
                onFailure = { err -> showErrorScreen(loaded.title, err.message ?: "Unable to start core") },
            )
        }
    }

    private fun prepareRuntimeFiles(cfg: PlayerConfig): Result<Pair<String, File>> = runCatching {
        require(cfg.coreLibrary.isNotBlank()) { "No libretro core assigned for ${cfg.systemShortName}." }
        val nativeDir = applicationInfo.nativeLibraryDir
        val coreFile = File(nativeDir, cfg.coreLibrary)
        require(coreFile.isFile) {
            "Core ${cfg.coreLibrary} is not installed for this device ABI (${Build.SUPPORTED_ABIS.joinToString()})."
        }

        val lastUpdateTime = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0)).lastUpdateTime
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0).lastUpdateTime
            }
        }.getOrDefault(0L)
        val stampValue = lastUpdateTime.toString()

        // Extract bundled open-source core assets (e.g., PPSSPP UI fonts/shaders; never a BIOS).
        val systemDir = File(filesDir, "system").apply { mkdirs() }
        if (cfg.hasSystemAssets) {
            val stampFile = File(systemDir, ".assets_stamp")
            val needsAssets = !stampFile.isFile || runCatching { stampFile.readText() }.getOrNull() != stampValue
            if (needsAssets) {
                assets.open("apkade/system_assets.zip").buffered(65_536).use { input ->
                    extractZipSafely(input, systemDir, maxEntries = 2_000, maxTotalBytes = 64L * 1024L * 1024L)
                }
                stampFile.writeText(stampValue)
            }
        }

        // Copy optional user-supplied BIOS files packaged at build time.
        for (rawBios in cfg.biosFiles) {
            val safeBios = rawBios.substringAfterLast('/').substringAfterLast('\\')
            if (safeBios.isBlank() || safeBios == "." || safeBios == "..") continue
            val dest = File(systemDir, safeBios)
            require(dest.canonicalPath.startsWith(systemDir.canonicalPath + File.separator)) { "Unsafe BIOS path" }
            if (!dest.isFile || dest.length() == 0L || dest.lastModified() < lastUpdateTime) {
                assets.open("apkade/bios/$safeBios").buffered(65_536).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out, 65_536) }
                }
                if (lastUpdateTime > 0L) dest.setLastModified(maxOf(lastUpdateTime, System.currentTimeMillis()))
            }
        }

        val safeRomName = cfg.romAssetName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "game.bin" }
        val romDir = File(filesDir, "rom").apply { mkdirs() }
        val romFile = if (cfg.discBundleZip) {
            val discStamp = File(romDir, ".disc_stamp")
            val expectedStamp = "$stampValue|$safeRomName"
            val needsExtract = !discStamp.isFile || runCatching { discStamp.readText() }.getOrNull() != expectedStamp
            if (needsExtract) {
                romDir.listFiles()?.forEach { it.deleteRecursively() }
                assets.open("apkade/disc_bundle.zip").buffered(65_536).use { input ->
                    extractZipSafely(input, romDir, maxEntries = 256, maxTotalBytes = 2048L * 1024L * 1024L)
                }
                discStamp.writeText(expectedStamp)
            }
            val canonicalRoot = romDir.canonicalPath + File.separator
            val direct = File(romDir, safeRomName).takeIf { it.isFile && it.canonicalPath.startsWith(canonicalRoot) }
            val byName = direct ?: romDir.walkTopDown()
                .firstOrNull { it.isFile && it.name.equals(safeRomName, ignoreCase = true) && it.canonicalPath.startsWith(canonicalRoot) }
            val byCue = byName ?: romDir.walkTopDown()
                .firstOrNull { it.isFile && it.extension.equals("cue", ignoreCase = true) && it.canonicalPath.startsWith(canonicalRoot) }
            byCue ?: error("Disc image entry '$safeRomName' not found after unpacking.")
        } else if (cfg.companionFiles.isNotEmpty()) {
            val discStamp = File(romDir, ".disc_stamp")
            val expectedStamp = "$stampValue|disc|$safeRomName|${cfg.companionFiles.joinToString(",")}"
            val canonicalRoot = romDir.canonicalPath + File.separator
            val needsExtract = !discStamp.isFile || runCatching { discStamp.readText() }.getOrNull() != expectedStamp
            if (needsExtract) {
                romDir.listFiles()?.forEach { it.deleteRecursively() }
                val allNames = (listOf(safeRomName) + cfg.companionFiles)
                    .map { it.substringAfterLast('/').substringAfterLast('\\') }
                    .filter { it.isNotBlank() && it != "." && it != ".." }
                    .distinct()
                for (name in allNames) {
                    val dest = File(romDir, name)
                    require(dest.canonicalPath.startsWith(canonicalRoot)) { "Unsafe disc file path: $name" }
                    assets.open("apkade/disc/$name").buffered(65_536).use { input ->
                        FileOutputStream(dest).use { out -> input.copyTo(out, 65_536) }
                    }
                }
                discStamp.writeText(expectedStamp)
            }
            val target = File(romDir, safeRomName)
            require(target.isFile && target.canonicalPath.startsWith(canonicalRoot)) {
                "Primary disc file '$safeRomName' missing after unpacking."
            }
            target
        } else {
            val target = File(romDir, safeRomName)
            require(target.canonicalPath.startsWith(romDir.canonicalPath + File.separator)) { "Unsafe ROM path" }
            if (!target.isFile || target.length() == 0L || target.lastModified() < lastUpdateTime) {
                assets.open("apkade/$safeRomName").buffered(65_536).use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out, 65_536) }
                }
                if (lastUpdateTime > 0L) target.setLastModified(maxOf(lastUpdateTime, System.currentTimeMillis()))
            }
            target
        }
        coreFile.absolutePath to romFile
    }

    private fun extractZipSafely(input: InputStream, destDir: File, maxEntries: Int, maxTotalBytes: Long) {
        val canonicalRoot = destDir.canonicalPath + File.separator
        val buf = ByteArray(65_536)
        var entries = 0
        var total = 0L
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries++
                require(entries <= maxEntries) { "Archive exceeds entry count limit" }
                val name = entry.name
                val normalized = name.replace('\\', '/')
                val isSafe = name.isNotBlank() &&
                    !normalized.startsWith("/") &&
                    !normalized.startsWith("__MACOSX/") &&
                    normalized.split('/').none { it == ".." || it.contains('\u0000') }
                if (!entry.isDirectory && isSafe) {
                    val outFile = File(destDir, normalized)
                    require(outFile.canonicalPath.startsWith(canonicalRoot)) { "Unsafe archive path: $name" }
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val r = zis.read(buf)
                            if (r <= 0) break
                            total += r
                            require(total <= maxTotalBytes) { "Archive exceeds extracted size limit" }
                            fos.write(buf, 0, r)
                        }
                    }
                }
                entry = zis.nextEntry
            }
        }
    }

    private fun mountPlayerUi(cfg: PlayerConfig, corePath: String, romFile: File) {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0B0D17"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        val systemDir = File(filesDir, "system").apply { mkdirs() }
        val savesDir = File(filesDir, "saves").apply { mkdirs() }

        val perf = resolvePerformance(cfg)
        val data = GLRetroViewData(this).apply {
            coreFilePath = corePath
            gameFilePath = romFile.absolutePath
            systemDirectory = systemDir.absolutePath
            savesDirectory = savesDir.absolutePath
            variables = buildCoreVariables(cfg, perf)
            saveRAMState = saveManager.readSram()
            shader = shaderForName(shaderOrder[shaderIndex])
            rumbleEventsEnabled = cfg.controls.hapticsEnabled
            preferLowLatencyAudio = cfg.graphics.lowLatencyAudio
            skipDuplicateFrames = perf.skipDuplicateFrames
        }

        val retro = GLRetroView(this, data)
        retroView = retro
        lifecycle.addObserver(retro)

        lifecycleScope.launch {
            retro.getGLRetroErrors().collect { code ->
                val detail = when (code) {
                    GLRetroView.ERROR_LOAD_LIBRARY ->
                        "Failed to load emulator core (${cfg.coreName}) for supported ABI (${Build.SUPPORTED_ABIS.joinToString()})."
                    GLRetroView.ERROR_LOAD_GAME ->
                        "Unable to load this game file. Check the format or attach a compatible optional BIOS in APKade."
                    GLRetroView.ERROR_GL_NOT_COMPATIBLE ->
                        "This emulator core requires OpenGL ES 3.0 graphics support."
                    else -> "Emulator runtime error (code $code)."
                }
                showErrorScreen(cfg.title, detail)
            }
        }

        if (cfg.graphics.resumeOnStart && saveManager.autoSaveFile.isFile) {
            lifecycleScope.launch {
                retro.getGLRetroEvents().collect { event ->
                    if (!resumedAutoSaveOnce && event is GLRetroView.GLRetroEvents.FrameRendered) {
                        resumedAutoSaveOnce = true
                        val state = withContext(Dispatchers.IO) { saveManager.readAutoSave() }
                        if (state != null) {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { retro.unserializeState(state) }.getOrDefault(false)
                            }
                            if (ok) {
                                Toast.makeText(
                                    this@StandaloneGameActivity,
                                    currentStrings().autoSaveRestored,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                }
            }
        }

        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val screenBox = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        screenContainer = screenBox
        screenBox.addView(
            retro,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER,
            ),
        )
        root.addView(screenBox)
        applyAspectRatio(retro, cfg)

        val overlay = TouchOverlayView(this, cfg.controls, this, isLandscape).apply {
            setAnalogStickMode(useAnalogStick)
        }
        touchOverlay = overlay
        root.addView(overlay)
        applyContainerLayout(isLandscape)
        syncTouchOverlayVisibility()

        val fps = TextView(this).apply {
            setTextColor(Color.parseColor("#00E5FF"))
            setBackgroundColor(Color.parseColor("#AA0B0D17"))
            setPadding(dp(10), dp(4), dp(10), dp(4))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            visibility = if (showFps) View.VISIBLE else View.GONE
            text = "-- FPS"
        }
        fpsView = fps
        root.addView(
            fps,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START,
            ).apply {
                topMargin = dp(20)
                marginStart = dp(12)
            },
        )

        if (cfg.graphics.saveSlotsEnabled) {
            val badge = SaveBadgeView(this).apply {
                contentDescription = currentStrings().saveSlots
                isClickable = true
                isFocusable = true
                setOnClickListener { openSaveSlotsDialog() }
            }
            saveBadgeView = badge
            root.addView(
                badge,
                FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(16)
                    marginEnd = dp(12)
                },
            )
        }

        setContentView(root)
        if (showFps) {
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    private fun applyContainerLayout(isLandscape: Boolean) {
        screenContainer?.layoutParams = if (isLandscape) {
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER,
            )
        } else {
            val topHeight = (resources.displayMetrics.heightPixels * 0.44f).toInt()
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                topHeight,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            ).apply {
                topMargin = dp(24)
            }
        }
        touchOverlay?.layoutParams = if (isLandscape) {
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        } else {
            val padHeight = (resources.displayMetrics.heightPixels * 0.54f).toInt()
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                padHeight,
                Gravity.BOTTOM,
            ).apply {
                bottomMargin = dp(8)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableImmersiveMode()
        val isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        applyContainerLayout(isLandscape)
        config?.let { touchOverlay?.updateLayout(it.controls, isLandscape) }
        retroView?.requestLayout()
    }

    private fun syncTouchOverlayVisibility() {
        touchOverlay?.visibility = if (showTouchControls && !autoHiddenByGamepad) View.VISIBLE else View.GONE
    }

    private fun applyAspectRatio(retro: GLRetroView, cfg: PlayerConfig) {
        val targetRatio: Float? = when (cfg.graphics.aspectRatio) {
            "ratio_4_3", "4:3" -> 4f / 3f
            "ratio_16_9", "16:9" -> 16f / 9f
            "stretch" -> null
            else -> cfg.nativeAspectRatio.takeIf { it > 0.2f }
        }
        val parent = retro.parent as? View ?: return
        parent.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val pw = v.width
            val ph = v.height
            if (pw <= 0 || ph <= 0) return@addOnLayoutChangeListener
            val (tw, th) = if (targetRatio == null) {
                pw to ph
            } else {
                val parentRatio = pw.toFloat() / ph.toFloat()
                if (parentRatio > targetRatio) {
                    (ph * targetRatio).toInt() to ph
                } else {
                    pw to (pw / targetRatio).toInt()
                }
            }
            val lp = retro.layoutParams
            val clampedW = tw.coerceAtLeast(1)
            val clampedH = th.coerceAtLeast(1)
            if (lp != null && (lp.width != clampedW || lp.height != clampedH)) {
                lp.width = clampedW
                lp.height = clampedH
                retro.post { retro.layoutParams = lp }
            }
            val scalePct = cfg.graphics.displayScalePercent.coerceIn(50, 100)
            if (scalePct < 100) {
                val sw = (clampedW * scalePct / 100f).toInt().coerceAtLeast(64)
                val sh = (clampedH * scalePct / 100f).toInt().coerceAtLeast(64)
                if (sw != lastFixedW || sh != lastFixedH) {
                    lastFixedW = sw
                    lastFixedH = sh
                    runCatching { retro.holder.setFixedSize(sw, sh) }
                }
            } else if (lastFixedW != -1) {
                lastFixedW = -1
                lastFixedH = -1
                runCatching { retro.holder.setSizeFromLayout() }
            }
        }
    }

    private fun resolvePerformance(cfg: PlayerConfig): ResolvedPerformance {
        val reqScale = cfg.graphics.resolutionScale.coerceIn(1, 4)
        val reqSkip = cfg.graphics.frameSkip.coerceIn(0, 3)
        return when (cfg.graphics.performanceMode) {
            "speed" -> ResolvedPerformance(1, maxOf(reqSkip, 1), true)
            "quality" -> ResolvedPerformance(reqScale, 0, false)
            "balanced" -> ResolvedPerformance(reqScale, reqSkip, reqSkip > 0)
            else -> {
                val mi = ActivityManager.MemoryInfo()
                runCatching {
                    (getSystemService(ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(mi)
                }
                val ramGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
                val cores = Runtime.getRuntime().availableProcessors()
                when {
                    ramGb in 0.1..3.5 || cores <= 4 -> ResolvedPerformance(1, maxOf(reqSkip, 1), true)
                    ramGb in 0.1..6.0 || cores < 8 -> ResolvedPerformance(reqScale.coerceAtMost(2), reqSkip, reqSkip > 0)
                    else -> ResolvedPerformance(reqScale, 0, false)
                }
            }
        }
    }

    private fun buildCoreVariables(cfg: PlayerConfig, perf: ResolvedPerformance): Array<Variable> {
        val scale = perf.resolutionScale.coerceIn(1, 4)
        val skip = perf.frameSkip.coerceIn(0, 3)
        val core = cfg.coreId.ifBlank {
            cfg.coreLibrary.removePrefix("lib").removeSuffix("_libretro_android.so")
        }
        return when (core) {
            "ppsspp" -> arrayOf(
                Variable("ppsspp_internal_resolution", "${480 * scale}x${272 * scale}"),
                Variable("ppsspp_frameskip", if (skip == 0) "Off" else skip.toString()),
                Variable("ppsspp_auto_frameskip", if (skip > 0) "enabled" else "disabled"),
                Variable("ppsspp_fast_memory", "enabled"),
            )
            "pcsx_rearmed" -> arrayOf(
                Variable("pcsx_rearmed_drc", "enabled"),
                Variable("pcsx_rearmed_neon_enhancement_enable", if (scale >= 2) "enabled" else "disabled"),
                Variable("pcsx_rearmed_neon_enhancement_no_main", "disabled"),
                Variable("pcsx_rearmed_frameskip_type", if (skip > 0) "fixed" else "disabled"),
                Variable("pcsx_rearmed_frameskip_interval", skip.coerceAtLeast(1).toString()),
            )
            "mupen64plus_next_gles3" -> {
                val res43 = when (scale) {
                    1 -> "320x240"
                    2 -> "640x480"
                    3 -> "960x720"
                    else -> "1280x960"
                }
                val res169 = if (scale >= 2) "960x540" else "640x360"
                arrayOf(
                    Variable("mupen64plus-cpucore", "dynamic_recompiler"),
                    Variable("mupen64plus-43screensize", res43),
                    Variable("mupen64plus-169screensize", res169),
                )
            }
            "melondsds" -> arrayOf(
                Variable("melonds_jit_enable", "enabled"),
                Variable("melonds_render_mode", if (scale >= 2) "opengl" else "software"),
                Variable("melonds_opengl_resolution", "${scale}x native (${256 * scale}x${384 * scale})"),
                Variable("melonds_touch_mode", "touch"),
            )
            "citra" -> arrayOf(
                Variable("citra_use_cpu_jit", "enabled"),
                Variable("citra_use_hw_renderer", "enabled"),
                Variable("citra_resolution_factor", if (scale == 1) "1x (Native)" else "${scale}x"),
            )
            else -> emptyArray()
        }
    }

    private fun shaderForName(name: String): ShaderConfig = when (name.lowercase()) {
        "crt" -> ShaderConfig.CRT
        "lcd" -> ShaderConfig.LCD
        "sharp" -> ShaderConfig.Sharp
        "pixel_smooth" -> ShaderConfig.CUT2()
        else -> ShaderConfig.Default
    }

    override fun onDirectionChanged(
        up: Boolean,
        down: Boolean,
        left: Boolean,
        right: Boolean,
        xAxis: Float,
        yAxis: Float,
    ) {
        val rv = retroView ?: return
        val cfg = config
        if (useAnalogStick && cfg?.usesAnalogPrimary == true) {
            if (lastTouchUp) { rv.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP); lastTouchUp = false }
            if (lastTouchDown) { rv.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN); lastTouchDown = false }
            if (lastTouchLeft) { rv.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT); lastTouchLeft = false }
            if (lastTouchRight) { rv.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT); lastTouchRight = false }
            val active = xAxis != 0f || yAxis != 0f
            if (active || lastAnalogActive) {
                rv.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, xAxis, yAxis)
                lastAnalogActive = active
            }
            return
        }
        if (lastAnalogActive) {
            rv.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f)
            lastAnalogActive = false
        }
        if (up != lastTouchUp) {
            rv.sendKeyEvent(if (up) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP)
            lastTouchUp = up
        }
        if (down != lastTouchDown) {
            rv.sendKeyEvent(if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN)
            lastTouchDown = down
        }
        if (left != lastTouchLeft) {
            rv.sendKeyEvent(if (left) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT)
            lastTouchLeft = left
        }
        if (right != lastTouchRight) {
            rv.sendKeyEvent(if (right) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT)
            lastTouchRight = right
        }
    }

    override fun onRightStickChanged(xAxis: Float, yAxis: Float) {
        val rv = retroView ?: return
        val active = xAxis != 0f || yAxis != 0f
        if (active || lastRightAnalogActive) {
            rv.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, xAxis, yAxis)
            lastRightAnalogActive = active
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && autoHiddenByGamepad && showTouchControls) {
            autoHiddenByGamepad = false
            syncTouchOverlayVisibility()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onButtonChanged(buttonId: String, pressed: Boolean) {
        if (buttonId == "MENU") {
            if (!pressed) openPauseMenu()
            return
        }
        if (buttonId == "SAVE") {
            if (!pressed) openSaveSlotsDialog()
            return
        }
        if (buttonId == "FAST_FORWARD") {
            if (pressed) toggleFastForward()
            return
        }
        val keyCode = virtualActionToRetroKey(buttonId) ?: return
        retroView?.sendKeyEvent(if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, keyCode)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handleGamepadKey(keyCode, KeyEvent.ACTION_DOWN, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (handleGamepadKey(keyCode, KeyEvent.ACTION_UP, event)) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun noteGamepadActivity() {
        if (config?.controls?.hideWhenGamepadConnected == true && !autoHiddenByGamepad) {
            autoHiddenByGamepad = true
            syncTouchOverlayVisibility()
        }
    }

    private fun handleGamepadKey(keyCode: Int, action: Int, event: KeyEvent): Boolean {
        val src = event.source
        val isGamepad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (src and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
        if (!isGamepad && keyCode !in setOf(
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
                KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
                KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
                KeyEvent.KEYCODE_BUTTON_C, KeyEvent.KEYCODE_BUTTON_MODE,
                KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
            )
        ) {
            return false
        }
        noteGamepadActivity()
        val bindings = config?.controls?.gamepadBindings.orEmpty()
        val matchedAction = bindings.entries.firstOrNull { it.value == keyCode }?.key
        if (matchedAction != null) {
            when (matchedAction) {
                "MENU" -> if (action == KeyEvent.ACTION_DOWN) openPauseMenu()
                "FAST_FORWARD" -> if (action == KeyEvent.ACTION_DOWN) toggleFastForward()
                "QUICK_SAVE" -> if (action == KeyEvent.ACTION_DOWN) saveToSlot(0)
                "QUICK_LOAD" -> if (action == KeyEvent.ACTION_DOWN) loadFromSlot(0)
                else -> {
                    val mapped = virtualActionToRetroKey(matchedAction) ?: keyCode
                    retroView?.sendKeyEvent(action, mapped)
                }
            }
            return true
        }
        retroView?.sendKeyEvent(action, keyCode)
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val rv = retroView ?: return super.onGenericMotionEvent(event)
            val x = event.getAxisValue(MotionEvent.AXIS_X)
            val y = event.getAxisValue(MotionEvent.AXIS_Y)
            val rx = event.getAxisValue(MotionEvent.AXIS_Z)
            val ry = event.getAxisValue(MotionEvent.AXIS_RZ)
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            if (maxOf(abs(x), abs(y), abs(rx), abs(ry), abs(hatX), abs(hatY)) > 0.25f) {
                noteGamepadActivity()
            }
            rv.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, hatX, hatY)
            rv.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, x, y)
            rv.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, rx, ry)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun virtualActionToRetroKey(action: String): Int? = when (action) {
        "UP" -> KeyEvent.KEYCODE_DPAD_UP
        "DOWN" -> KeyEvent.KEYCODE_DPAD_DOWN
        "LEFT" -> KeyEvent.KEYCODE_DPAD_LEFT
        "RIGHT" -> KeyEvent.KEYCODE_DPAD_RIGHT
        "A" -> KeyEvent.KEYCODE_BUTTON_A
        "B" -> KeyEvent.KEYCODE_BUTTON_B
        "X" -> KeyEvent.KEYCODE_BUTTON_X
        "Y" -> KeyEvent.KEYCODE_BUTTON_Y
        "L" -> KeyEvent.KEYCODE_BUTTON_L1
        "R" -> KeyEvent.KEYCODE_BUTTON_R1
        "L2" -> KeyEvent.KEYCODE_BUTTON_L2
        "R2" -> KeyEvent.KEYCODE_BUTTON_R2
        "L3" -> KeyEvent.KEYCODE_BUTTON_THUMBL
        "R3" -> KeyEvent.KEYCODE_BUTTON_THUMBR
        "START" -> KeyEvent.KEYCODE_BUTTON_START
        "SELECT" -> KeyEvent.KEYCODE_BUTTON_SELECT
        else -> null
    }

    private fun toggleFastForward() {
        val cfg = config ?: return
        isFastForward = !isFastForward
        retroView?.frameSpeed = if (isFastForward) cfg.graphics.fastForwardSpeed else 1
        Toast.makeText(this, if (isFastForward) "FF ${cfg.graphics.fastForwardSpeed}x" else "1x", Toast.LENGTH_SHORT).show()
    }

    private fun saveToSlot(slot: Int) {
        val rv = retroView ?: return
        val backupExisting = config?.graphics?.backupEachSlot ?: true
        val s = currentStrings()
        lifecycleScope.launch {
            val state = withContext(Dispatchers.IO) { runCatching { rv.serializeState() }.getOrNull() }
            if (state == null || state.isEmpty()) {
                Toast.makeText(this@StandaloneGameActivity, s.saveFailed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            captureThumbnail(rv) { thumb ->
                lifecycleScope.launch(Dispatchers.IO) {
                    runCatching {
                        saveManager.writeSlot(slot, state, thumb, backupExisting = backupExisting)
                        persistSramSafely()
                    }
                }
                Toast.makeText(this@StandaloneGameActivity, String.format(s.savedSlotFmt, slot + 1), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadFromSlot(slot: Int) {
        val rv = retroView ?: return
        val s = currentStrings()
        lifecycleScope.launch {
            val state = withContext(Dispatchers.IO) { saveManager.readSlot(slot) }
            if (state == null) {
                Toast.makeText(this@StandaloneGameActivity, String.format(s.slotEmptyFmt, slot + 1), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val ok = withContext(Dispatchers.IO) { runCatching { rv.unserializeState(state) }.getOrDefault(false) }
            val msg = if (ok) String.format(s.loadedSlotFmt, slot + 1) else s.loadFailed
            Toast.makeText(this@StandaloneGameActivity, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun captureThumbnail(view: View, callback: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && view.width > 0 && view.height > 0) {
            val surfaceView = view as? android.view.SurfaceView
            if (surfaceView != null) {
                val bmp = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
                try {
                    PixelCopy.request(
                        surfaceView,
                        bmp,
                        { result -> callback(if (result == PixelCopy.SUCCESS) bmp else null) },
                        Handler(Looper.getMainLooper()),
                    )
                    return
                } catch (_: Exception) {
                    bmp.recycle()
                }
            }
        }
        callback(null)
    }

    private fun savedLanguageTag(): String {
        val prefs = getSharedPreferences("apkade_player_prefs", MODE_PRIVATE)
        return prefs.getString("lang", null) ?: config?.inGameLanguage ?: "system"
    }

    private fun currentStrings(): PlayerStrings = PlayerStrings.forTag(savedLanguageTag())

    private fun pauseEmulation() {
        touchOverlay?.releaseAllInputs()
        if (!isGamePaused) {
            isGamePaused = true
            retroView?.onPause()
        }
    }

    private fun resumeEmulation() {
        if (isGamePaused) {
            isGamePaused = false
            retroView?.onResume()
        }
        enableImmersiveMode()
    }

    private fun openSaveSlotsDialog() {
        val cfg = config ?: return
        val s = currentStrings()
        if (!cfg.graphics.saveSlotsEnabled) {
            Toast.makeText(this, s.slotsDisabled, Toast.LENGTH_SHORT).show()
            return
        }
        if (saveDialog?.isShowing == true) return
        pauseDialog?.dismiss()
        pauseEmulation()

        lifecycleScope.launch {
            val slots = withContext(Dispatchers.IO) {
                saveManager.listSlots(cfg.graphics.saveSlotCount)
            }
            if (isFinishing || isDestroyed) return@launch
            val dialog = PlayerDialogs.buildSaveSlotsDialog(
                ctx = this@StandaloneGameActivity,
                strings = s,
                slots = slots,
                onSave = { slot ->
                    saveDialog?.dismiss()
                    resumeEmulation()
                    retroView?.postDelayed({ saveToSlot(slot) }, 120L)
                },
                onLoad = { slot ->
                    saveDialog?.dismiss()
                    resumeEmulation()
                    loadFromSlot(slot)
                },
                onDelete = { slot ->
                    AlertDialog.Builder(this@StandaloneGameActivity)
                        .setTitle(s.confirmDeleteTitle)
                        .setMessage(String.format(s.confirmDeleteBodyFmt, slot + 1))
                        .setPositiveButton(s.delete) { _, _ ->
                            lifecycleScope.launch {
                                withContext(Dispatchers.IO) { saveManager.deleteSlot(slot) }
                                Toast.makeText(this@StandaloneGameActivity, String.format(s.deletedSlotFmt, slot + 1), Toast.LENGTH_SHORT).show()
                                saveDialog?.dismiss()
                                openSaveSlotsDialog()
                            }
                        }
                        .setNegativeButton(s.cancel, null)
                        .show()
                },
                onRestoreBackup = { slot ->
                    lifecycleScope.launch {
                        val restored = withContext(Dispatchers.IO) { runCatching { saveManager.restoreSlotBackup(slot) }.getOrDefault(false) }
                        val msg = if (restored) String.format(s.restoredBackupFmt, slot + 1) else s.noBackup
                        Toast.makeText(this@StandaloneGameActivity, msg, Toast.LENGTH_SHORT).show()
                        if (restored) {
                            saveDialog?.dismiss()
                            openSaveSlotsDialog()
                        }
                    }
                },
                onClose = {
                    saveDialog?.dismiss()
                    resumeEmulation()
                },
            )
            saveDialog = dialog
            dialog.show()
        }
    }

    private fun openPauseMenu() {
        if (pauseDialog?.isShowing == true) return
        val cfg = config ?: return
        val rv = retroView
        val s = currentStrings()
        saveDialog?.dismiss()
        pauseEmulation()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (s.isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(Color.parseColor("#161A2B"))
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        container.addView(TextView(this).apply {
            text = cfg.title
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        })
        container.addView(TextView(this).apply {
            text = "${cfg.systemShortName} · ${cfg.coreName} (${cfg.coreLicense})"
            setTextColor(Color.parseColor("#8E98B5"))
            textSize = 13f
            setPadding(0, dp(2), 0, dp(12))
        })

        fun addBtn(label: String, accent: Boolean = false, danger: Boolean = false, onClick: () -> Unit): Button {
            val b = PlayerDialogs.makeActionButton(this, label, accent = accent, danger = danger, onClick = onClick)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(8) }
            container.addView(b, lp)
            return b
        }

        addBtn(s.resume, accent = true) {
            pauseDialog?.dismiss()
            resumeEmulation()
        }
        if (cfg.graphics.saveSlotsEnabled) {
            addBtn("${s.saveSlots} (1–${cfg.graphics.saveSlotCount})") {
                openSaveSlotsDialog()
            }
        }
        if (saveManager.autoSaveFile.isFile) {
            addBtn(s.loadAutoSave) {
                pauseDialog?.dismiss()
                resumeEmulation()
                lifecycleScope.launch {
                    val state = withContext(Dispatchers.IO) { saveManager.readAutoSave() } ?: return@launch
                    val ok = withContext(Dispatchers.IO) { runCatching { rv?.unserializeState(state) }.getOrDefault(false) == true }
                    Toast.makeText(this@StandaloneGameActivity, if (ok) s.autoSaveRestored else s.loadFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
        addBtn("${s.fastForward}: ${if (isFastForward) "${cfg.graphics.fastForwardSpeed}x" else "1x"}") {
            toggleFastForward()
            pauseDialog?.dismiss()
            resumeEmulation()
        }
        var shaderBtn: Button? = null
        shaderBtn = addBtn("${s.filter}: ${s.shaderDisplay(shaderOrder[shaderIndex])}") {
            shaderIndex = (shaderIndex + 1) % shaderOrder.size
            rv?.shader = shaderForName(shaderOrder[shaderIndex])
            shaderBtn?.text = "${s.filter}: ${s.shaderDisplay(shaderOrder[shaderIndex])}"
        }
        var fpsBtn: Button? = null
        fpsBtn = addBtn("${s.fpsCounter}: ${if (showFps) s.on else s.off}") {
            showFps = !showFps
            fpsView?.visibility = if (showFps) View.VISIBLE else View.GONE
            if (showFps) Choreographer.getInstance().postFrameCallback(frameCallback)
            fpsBtn?.text = "${s.fpsCounter}: ${if (showFps) s.on else s.off}"
        }
        var touchBtn: Button? = null
        touchBtn = addBtn("${s.touchControls}: ${if (showTouchControls) s.shown else s.hidden}") {
            showTouchControls = !showTouchControls
            autoHiddenByGamepad = false
            syncTouchOverlayVisibility()
            touchBtn?.text = "${s.touchControls}: ${if (showTouchControls) s.shown else s.hidden}"
        }
        if (cfg.usesAnalogPrimary) {
            var padBtn: Button? = null
            padBtn = addBtn("${s.stickMode}: ${if (useAnalogStick) s.analog else s.dpad}") {
                useAnalogStick = !useAnalogStick
                onDirectionChanged(false, false, false, false, 0f, 0f)
                touchOverlay?.setAnalogStickMode(useAnalogStick)
                padBtn?.text = "${s.stickMode}: ${if (useAnalogStick) s.analog else s.dpad}"
            }
        }
        if (rv != null) {
            val diskCount = runCatching { rv.getAvailableDisks(false) }.getOrDefault(0)
            if (diskCount > 1) {
                var curDisk = runCatching { rv.getCurrentDisk(false) }.getOrDefault(0)
                var discBtn: Button? = null
                discBtn = addBtn("${s.switchDisc} (${curDisk + 1}/$diskCount)") {
                    val next = (curDisk + 1) % diskCount
                    if (runCatching { rv.changeDisk(next, false) }.isSuccess) {
                        curDisk = next
                        discBtn?.text = "${s.switchDisc} (${curDisk + 1}/$diskCount)"
                        Toast.makeText(this, "${s.discLabel} ${curDisk + 1} / $diskCount", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        val currentTag = savedLanguageTag()
        addBtn("${s.language}: ${PlayerStrings.nativeName(currentTag, s)}") {
            PlayerDialogs.buildLanguageDialog(this, s, currentTag) { picked ->
                getSharedPreferences("apkade_player_prefs", MODE_PRIVATE).edit().putString("lang", picked).apply()
                saveBadgeView?.contentDescription = currentStrings().saveSlots
                pauseDialog?.dismiss()
                openPauseMenu()
            }.show()
        }
        addBtn(s.exportSaves) {
            exportSavesLauncher.launch("${cfg.systemId}_saves.zip")
        }
        addBtn(s.importSaves) {
            importSavesLauncher.launch(arrayOf("application/zip", "*/*"))
        }
        addBtn(s.resetGame) {
            rv?.reset()
            pauseDialog?.dismiss()
            resumeEmulation()
        }
        addBtn(s.exit, danger = true) {
            persistSramSafely()
            persistAutoSaveSafely()
            pauseDialog?.dismiss()
            finish()
        }

        val scroll = ScrollView(this).apply { addView(container) }
        pauseDialog = AlertDialog.Builder(this)
            .setView(scroll)
            .setOnCancelListener { resumeEmulation() }
            .show()
    }

    private fun persistSramSafely() {
        val rv = retroView ?: return
        runCatching {
            val sram = rv.serializeSRAM()
            if (sram.isNotEmpty()) saveManager.writeSram(sram)
        }
    }

    private fun persistAutoSaveSafely() {
        if (config?.graphics?.let { it.autoSaveOnPause || it.resumeOnStart } != true) return
        val rv = retroView ?: return
        runCatching {
            val state = rv.serializeState()
            if (state.isNotEmpty()) saveManager.writeAutoSave(state)
        }
    }

    override fun onPause() {
        touchOverlay?.releaseAllInputs()
        persistSramSafely()
        persistAutoSaveSafely()
        super.onPause()
    }

    override fun onDestroy() {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        pauseDialog?.dismiss()
        saveDialog?.dismiss()
        super.onDestroy()
    }

    private fun showErrorScreen(heading: String, message: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0B0D17"))
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        box.addView(TextView(this).apply {
            text = heading
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        box.addView(TextView(this).apply {
            text = message
            setTextColor(Color.parseColor("#8E98B5"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        })
        setContentView(box)
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
