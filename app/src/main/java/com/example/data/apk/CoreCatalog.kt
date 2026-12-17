package com.example.data.apk

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import com.example.domain.detector.RomDetector
import com.example.domain.model.AspectMode
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.CoreAvailability
import com.example.domain.model.CoreSpec
import com.example.domain.model.GraphicsConfig
import com.example.domain.model.PerformanceMode
import com.example.domain.model.PerformanceTier
import com.example.domain.model.ShaderPreset
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.math.roundToLong

data class DeviceHardwareProfile(
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val supportsArm64: Boolean,
    val supportsArm32: Boolean,
    val cpuCores: Int,
    val totalRamBytes: Long,
    val recommendedTier: PerformanceTier,
    val recommendedGraphics: GraphicsConfig,
)

data class StorageCheckResult(
    val availableBytes: Long,
    val requiredBytes: Long,
) {
    val hasEnough: Boolean get() = availableBytes >= requiredBytes
}

data class CoreBundleStatus(
    val templateBundled: Boolean,
    val templateSizeBytes: Long,
    val bundledCoreIds: Set<String>,
    val bundledSystemAssets: Set<String> = emptySet(),
    val bundledCoreIdsByAbi: Map<String, Set<String>> = mapOf(CoreCatalog.ABI_ARM64 to bundledCoreIds),
) {
    fun availabilityFor(system: ConsoleSystem, abi: String = CoreCatalog.ABI_ARM64): CoreAvailability {
        val primary = system.primaryCore ?: return CoreAvailability.COMING_SOON
        return availabilityForCore(system, primary, abi)
    }

    fun availabilityForCore(
        system: ConsoleSystem,
        core: CoreSpec,
        abi: String = CoreCatalog.ABI_ARM64,
    ): CoreAvailability {
        if (!system.isSupportedTarget) return CoreAvailability.COMING_SOON
        val hasCore = isAbiBundled(core, abi)
        val reqAsset = system.systemAssetZip
        val hasAsset = reqAsset == null || reqAsset in bundledSystemAssets
        return if (templateBundled && hasCore && hasAsset) {
            CoreAvailability.READY
        } else {
            CoreAvailability.CORE_NOT_BUNDLED
        }
    }

    fun isAbiBundled(core: CoreSpec, abi: String): Boolean {
        val abiSet = bundledCoreIdsByAbi[abi] ?: if (abi == CoreCatalog.ABI_ARM64) bundledCoreIds else emptySet()
        return core.coreId in abiSet
    }

    val bundledSystemCount: Int
        get() = ConsoleSystem.supportedSystems.count { availabilityFor(it, CoreCatalog.ABI_ARM64) == CoreAvailability.READY }

    val bundledArm32CoreCount: Int
        get() = bundledCoreIdsByAbi[CoreCatalog.ABI_ARM32]?.size ?: 0

    val totalSystemCount: Int
        get() = ConsoleSystem.supportedSystems.size
}

/**
 * Inspects packaged APK assets honestly across arm64-v8a and armeabi-v7a so the UI never
 * advertises a core or architecture as ready unless its binary, system assets, and template APK exist.
 */
class CoreCatalog(private val context: Context) {
    fun inspectBundleStatus(): CoreBundleStatus {
        val templateSize = assetSizeOrZero(TEMPLATE_ASSET_PATH)
        val byAbi = LinkedHashMap<String, Set<String>>()
        for (abi in SUPPORTED_BUILD_ABIS) {
            val bundled = LinkedHashSet<String>()
            for (core in ConsoleSystem.allCoreSpecs) {
                val zipPath = "cores/$abi/${core.libraryName}.zip"
                if (assetSizeOrZero(zipPath) > 1024L) {
                    bundled += core.coreId
                }
            }
            byAbi[abi] = bundled
        }
        val assets = LinkedHashSet<String>()
        for (system in ConsoleSystem.supportedSystems) {
            val assetZip = system.systemAssetZip ?: continue
            if (assetSizeOrZero("$SYSTEM_ASSET_DIR/$assetZip") > 1024L) {
                assets += assetZip
            }
        }
        return CoreBundleStatus(
            templateBundled = templateSize > 4096L,
            templateSizeBytes = templateSize,
            bundledCoreIds = byAbi[ABI_ARM64].orEmpty(),
            bundledSystemAssets = assets,
            bundledCoreIdsByAbi = byAbi,
        )
    }

    fun openTemplateApk(): InputStream = context.assets.open(TEMPLATE_ASSET_PATH)

    fun coreZipSizeBytes(core: CoreSpec, abi: String = ABI_ARM64): Long =
        assetSizeOrZero("cores/$abi/${core.libraryName}.zip")

    fun checkStorageSpace(requiredBytes: Long): StorageCheckResult {
        val availFiles = freeBytesAt(context.filesDir)
        val availCache = freeBytesAt(context.cacheDir)
        val available = minOf(availFiles, availCache)
        return StorageCheckResult(availableBytes = available, requiredBytes = requiredBytes)
    }

    fun estimateRequiredBytes(
        totalRomBytes: Long,
        core: CoreSpec?,
        abis: Set<String>,
        universalApk: Boolean,
    ): Long {
        val coreBytes = if (core != null) {
            abis.sumOf { (coreZipSizeBytes(core, it) * 3L).coerceAtLeast(8L * 1024L * 1024L) }
        } else {
            16L * 1024L * 1024L
        }
        val copies = if (abis.size > 1 && !universalApk) abis.size else 1
        // Account for aligned temp APK + signed APK + final APK copy during packaging.
        val romOverhead = (totalRomBytes * (2.2 + 0.4 * (copies - 1))).roundToLong()
        return romOverhead + coreBytes + 64L * 1024L * 1024L
    }

    private fun freeBytesAt(dir: File): Long = runCatching {
        if (!dir.exists()) dir.mkdirs()
        StatFs(dir.absolutePath).availableBytes
    }.getOrDefault(0L)

    /**
     * Streams the ELF shared library out of a bundled `<lib>.so.zip` asset into [destFile].
     * Enforces Zip-Slip checks, ELF header verification for [abi], and a 256 MB cap.
     */
    fun extractCoreToFile(core: CoreSpec, destFile: File, abi: String = ABI_ARM64): Long {
        require(abi in SUPPORTED_BUILD_ABIS) { "Unsupported ABI: $abi" }
        val assetPath = "cores/$abi/${core.libraryName}.zip"
        destFile.parentFile?.mkdirs()
        var written = 0L
        var extracted = false
        try {
            context.assets.open(assetPath).buffered(65_536).use { raw ->
                ZipInputStream(raw).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory && RomDetector.isSafeZipEntryName(name) && name.endsWith(".so")) {
                            val buf = ByteArray(65_536)
                            val header = ByteArray(20)
                            var headerFilled = 0
                            var checkedMagic = false
                            FileOutputStream(destFile).use { out ->
                                while (true) {
                                    val r = zis.read(buf)
                                    if (r <= 0) break
                                    if (headerFilled < 20) {
                                        val take = minOf(r, 20 - headerFilled)
                                        System.arraycopy(buf, 0, header, headerFilled, take)
                                        headerFilled += take
                                    }
                                    if (!checkedMagic && headerFilled >= 20) {
                                        require(isValidElfHeader(header, abi)) {
                                            "Invalid $abi ELF binary inside ${core.libraryName}.zip"
                                        }
                                        checkedMagic = true
                                    }
                                    written += r
                                    require(written <= MAX_CORE_BYTES) {
                                        "Core ${core.coreName} exceeds size safety limit"
                                    }
                                    out.write(buf, 0, r)
                                }
                            }
                            extracted = checkedMagic && written > 1024L
                            break
                        }
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (t: Throwable) {
            destFile.delete()
            throw t
        }
        require(extracted) { "Shared library not found inside $abi/${core.libraryName}.zip" }
        return written
    }

    private fun isValidElfHeader(header: ByteArray, abi: String): Boolean {
        val isElf = header[0] == 0x7F.toByte() && header[1] == 'E'.code.toByte() &&
            header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte()
        val isLittleEndian = header[5] == 1.toByte()
        val machine = (header[18].toInt() and 0xFF) or ((header[19].toInt() and 0xFF) shl 8)
        return when (abi) {
            ABI_ARM64 -> isElf && header[4] == 2.toByte() && isLittleEndian && machine == 0x00B7
            ABI_ARM32 -> isElf && header[4] == 1.toByte() && isLittleEndian && machine == 0x0028
            else -> false
        }
    }

    fun copySystemAssetZip(assetZipName: String, destFile: File): Boolean {
        require(!assetZipName.contains('/') && !assetZipName.contains('\\') && assetZipName != "..") {
            "Invalid system asset name"
        }
        val path = "$SYSTEM_ASSET_DIR/$assetZipName"
        return try {
            destFile.parentFile?.mkdirs()
            var total = 0L
            context.assets.open(path).buffered(65_536).use { input ->
                FileOutputStream(destFile).use { out ->
                    val buf = ByteArray(65_536)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        total += r
                        require(total <= MAX_SYSTEM_ASSET_BYTES) { "System asset exceeds size limit" }
                        out.write(buf, 0, r)
                    }
                }
            }
            total > 1024L
        } catch (_: Exception) {
            destFile.delete()
            false
        }
    }

    fun inspectDeviceHardware(): DeviceHardwareProfile {
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val primary = abis.firstOrNull() ?: "unknown"
        val supportsArm64 = abis.any { it.equals(ABI_ARM64, ignoreCase = true) }
        val supportsArm32 = abis.any { it.equals(ABI_ARM32, ignoreCase = true) }
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val memInfo = ActivityManager.MemoryInfo()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.getMemoryInfo(memInfo)
        val ramBytes = memInfo.totalMem.coerceAtLeast(0L)
        val ramGb = ramBytes / (1024.0 * 1024.0 * 1024.0)

        val (tier, gfx) = when {
            cores >= 8 && ramGb >= 6.0 -> PerformanceTier.HIGH to GraphicsConfig(
                resolutionScale = 2,
                shader = ShaderPreset.SMOOTH,
                aspectRatio = AspectMode.ORIGINAL,
                frameSkip = 0,
                fastForwardSpeed = 3,
                showFps = false,
                lowLatencyAudio = true,
                autoSaveOnPause = true,
                displayScalePercent = 100,
                performanceMode = PerformanceMode.AUTO,
            )
            cores >= 4 && ramGb >= 3.0 -> PerformanceTier.BALANCED to GraphicsConfig(
                resolutionScale = 1,
                shader = ShaderPreset.SMOOTH,
                aspectRatio = AspectMode.ORIGINAL,
                frameSkip = 0,
                fastForwardSpeed = 2,
                showFps = false,
                lowLatencyAudio = true,
                autoSaveOnPause = true,
                displayScalePercent = 100,
                performanceMode = PerformanceMode.AUTO,
            )
            else -> PerformanceTier.BATTERY to GraphicsConfig(
                resolutionScale = 1,
                shader = ShaderPreset.SHARP,
                aspectRatio = AspectMode.ORIGINAL,
                frameSkip = 1,
                fastForwardSpeed = 2,
                showFps = false,
                lowLatencyAudio = false,
                autoSaveOnPause = true,
                displayScalePercent = 85,
                performanceMode = PerformanceMode.AUTO,
            )
        }
        return DeviceHardwareProfile(
            primaryAbi = primary,
            supportedAbis = abis,
            supportsArm64 = supportsArm64,
            supportsArm32 = supportsArm32,
            cpuCores = cores,
            totalRamBytes = ramBytes,
            recommendedTier = tier,
            recommendedGraphics = gfx,
        )
    }

    private fun assetSizeOrZero(path: String): Long {
        return try {
            context.assets.openFd(path).use { it.length }
        } catch (_: Exception) {
            try {
                context.assets.open(path).use { stream ->
                    val probe = ByteArray(1025)
                    var total = 0
                    while (total < probe.size) {
                        val r = stream.read(probe, total, probe.size - total)
                        if (r <= 0) break
                        total += r
                    }
                    total.toLong()
                }
            } catch (_: Exception) {
                0L
            }
        }
    }

    companion object {
        const val ABI_ARM64 = "arm64-v8a"
        const val ABI_ARM32 = "armeabi-v7a"
        val SUPPORTED_BUILD_ABIS = listOf(ABI_ARM64, ABI_ARM32)
        const val TEMPLATE_ASSET_PATH = "templates/apkade_player_base.apk"
        const val CORES_ASSET_DIR = "cores/arm64-v8a"
        const val SYSTEM_ASSET_DIR = "system"
        private const val MAX_CORE_BYTES = 256L * 1024L * 1024L
        private const val MAX_SYSTEM_ASSET_BYTES = 64L * 1024L * 1024L
    }
}
