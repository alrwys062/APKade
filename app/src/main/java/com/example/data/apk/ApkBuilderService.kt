package com.example.data.apk

import android.content.Context
import android.os.Build
import com.android.apksig.ApkSigner
import com.example.domain.detector.RomDetector
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.ControlLayoutConfig
import com.example.domain.model.CoreAvailability
import com.example.domain.model.CoreSpec
import com.example.domain.model.GraphicsConfig
import com.example.domain.model.StandaloneGamePayload
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class BuildStage {
    PREPARING,
    COPYING_TEMPLATE,
    ADDING_ROM,
    EMBEDDING_CORE,
    PATCHING_MANIFEST,
    GENERATING_ICONS,
    ALIGNING,
    SIGNING,
    FINALIZING,
}

data class BuildProgress(
    val percent: Int,
    val stage: BuildStage,
    val coreName: String = "",
)

data class CompanionGameFile(
    val file: File,
    val displayName: String,
)

data class ApkBuildRequest(
    val gameId: String,
    val appTitle: String,
    val packageId: String,
    val versionName: String = "1.0",
    val versionCode: Int = 1,
    val inGameLanguage: String = "system",
    val system: ConsoleSystem,
    val sourceFile: File,
    val effectiveRomName: String,
    val zipEntryName: String?,
    val detailNote: String = "",
    val isDiscZipBundle: Boolean = false,
    val companionFiles: List<CompanionGameFile> = emptyList(),
    val biosFiles: List<File> = emptyList(),
    val customIconFile: File?,
    val graphics: GraphicsConfig,
    val controls: ControlLayoutConfig,
    val keyAlias: String,
    val targetAbis: Set<String> = setOf(CoreCatalog.ABI_ARM64),
    val universalApk: Boolean = false,
)

data class BuiltApkArtifact(
    val abiLabel: String,
    val abis: List<String>,
    val apkFile: File,
    val apkSizeBytes: Long,
)

sealed interface ApkBuildOutcome {
    data class Success(
        val apkFile: File,
        val apkSizeBytes: Long,
        val keyAlias: String,
        val keyFingerprint: String,
        val coreName: String,
        val artifacts: List<BuiltApkArtifact> = listOf(
            BuiltApkArtifact(CoreCatalog.ABI_ARM64, listOf(CoreCatalog.ABI_ARM64), apkFile, apkSizeBytes)
        ),
    ) : ApkBuildOutcome

    data class Failure(
        val message: String,
        val errorLog: String = message,
    ) : ApkBuildOutcome
}

/**
 * Packages user-owned ROM(s) + settings + embedded libretro core(s) into standalone signed APK(s)
 * by cloning the compiled player template, patching binary AXML (package, label, versionName, versionCode)
 * and resources.arsc, replacing adaptive & legacy icons, enforcing 4B/16KB zipalign, and signing with
 * Android apksig (v1/v2/v3) using a persistent per-game Android Keystore RSA-2048 key.
 */
class ApkBuilderService(
    private val context: Context,
    private val coreCatalog: CoreCatalog,
    private val keyProvider: SigningKeyProvider = AndroidKeyStoreSigningKeyProvider(),
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    suspend fun build(
        request: ApkBuildRequest,
        onProgress: (BuildProgress) -> Unit,
    ): ApkBuildOutcome = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "build_${request.gameId}_${System.currentTimeMillis()}")
        val log = StringBuilder()
        fun trace(line: String) {
            log.append(line).append('\n')
        }
        try {
            val requestedAbis = request.targetAbis
                .filter { it in CoreCatalog.SUPPORTED_BUILD_ABIS }
                .ifEmpty { listOf(CoreCatalog.ABI_ARM64) }
                .sortedBy { CoreCatalog.SUPPORTED_BUILD_ABIS.indexOf(it) }

            val resolvedCore = request.system.resolveCoreForRom(request.effectiveRomName, request.detailNote)
            val bundleStatus = coreCatalog.inspectBundleStatus()
            val primaryCore = request.system.primaryCore
            val primaryAbiCheck = requestedAbis.first()
            val coreSpec = if (bundleStatus.availabilityForCore(request.system, resolvedCore, primaryAbiCheck) == CoreAvailability.READY) {
                resolvedCore
            } else if (primaryCore != null && bundleStatus.availabilityForCore(request.system, primaryCore, primaryAbiCheck) == CoreAvailability.READY) {
                primaryCore
            } else {
                resolvedCore
            }

            trace("APKade build start: pkg=${request.packageId} ver=${request.versionName} (${request.versionCode})")
            trace("System=${request.system.id} core=${coreSpec.coreId} abis=${requestedAbis.joinToString()} universal=${request.universalApk}")

            onProgress(BuildProgress(4, BuildStage.PREPARING, coreSpec.coreName))
            require(RomDetector.isValidPackageId(request.packageId)) {
                "Invalid package ID: ${request.packageId}"
            }
            require(request.appTitle.isNotBlank()) { "App title cannot be blank" }
            val cleanVersionName = request.versionName.trim().ifEmpty { "1.0" }
            val cleanVersionCode = request.versionCode.coerceAtLeast(1)
            require(request.sourceFile.isFile) { "Source ROM file is missing" }
            for (comp in request.companionFiles) {
                require(comp.file.isFile) { "Companion disc file is missing: ${comp.displayName}" }
            }

            for (abi in requestedAbis) {
                val availability = bundleStatus.availabilityForCore(request.system, coreSpec, abi)
                require(availability == CoreAvailability.READY) {
                    when (availability) {
                        CoreAvailability.COMING_SOON ->
                            "${request.system.displayName} (${coreSpec.coreName}) is not yet available."
                        CoreAvailability.CORE_NOT_BUNDLED -> {
                            val reqAsset = request.system.systemAssetZip
                            when {
                                !bundleStatus.templateBundled -> "Player template APK is not bundled."
                                !bundleStatus.isAbiBundled(coreSpec, abi) ->
                                    "Core ${coreSpec.libraryName} ($abi) is not bundled in this build."
                                reqAsset != null && reqAsset !in bundleStatus.bundledSystemAssets ->
                                    "Required open-source core assets ($reqAsset) are not bundled in this build."
                                else -> "Core ${coreSpec.coreName} ($abi) is not bundled in this build."
                            }
                        }
                        CoreAvailability.READY -> ""
                    }
                }
            }

            val totalRomBytes = request.sourceFile.length() + request.companionFiles.sumOf { it.file.length() }
            val storage = coreCatalog.checkStorageSpace(
                coreCatalog.estimateRequiredBytes(totalRomBytes, coreSpec, requestedAbis.toSet(), request.universalApk)
            )
            trace("Storage: free=${storage.availableBytes / (1024 * 1024)} MB, required=${storage.requiredBytes / (1024 * 1024)} MB")
            require(storage.hasEnough) {
                val needMb = (storage.requiredBytes / (1024 * 1024)).coerceAtLeast(1)
                val freeMb = (storage.availableBytes / (1024 * 1024)).coerceAtLeast(0)
                "Insufficient storage space: need ~${needMb} MB free, only ${freeMb} MB available."
            }

            workDir.mkdirs()

            onProgress(BuildProgress(12, BuildStage.GENERATING_ICONS, coreSpec.coreName))
            val icons = IconBitmapGenerator.generate(
                customIconFile = request.customIconFile,
                system = request.system,
                title = request.appTitle,
            )

            val hasCompanions = request.companionFiles.isNotEmpty() && !request.isDiscZipBundle
            val safeRomExt = request.effectiveRomName.substringAfterLast('.', "bin")
                .lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { "bin" }.take(8)
            val isArcadeZip = request.system == ConsoleSystem.ARCADE &&
                request.zipEntryName.isNullOrBlank() &&
                request.effectiveRomName.lowercase().endsWith(".zip")
            val romAssetName = when {
                request.isDiscZipBundle || hasCompanions ->
                    sanitizeAssetFileName(request.effectiveRomName, fallback = "game.cue", allowSpaces = true)
                isArcadeZip -> {
                    val stem = request.effectiveRomName.substringAfterLast('/').substringBeforeLast('.')
                        .replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "game" }.take(64)
                    "$stem.zip"
                }
                else -> "game.$safeRomExt"
            }

            val packedCompanions = if (hasCompanions) {
                request.companionFiles.map { comp ->
                    comp.file to sanitizeAssetFileName(comp.displayName, fallback = "track.bin", allowSpaces = true)
                }.distinctBy { it.second.lowercase() }
                    .filterNot { it.second.equals(romAssetName, ignoreCase = true) }
            } else {
                emptyList()
            }

            val validBiosFiles = request.biosFiles
                .filter { it.isFile && it.length() in 1L..MAX_BIOS_BYTES }
                .distinctBy { it.name }
            val packedBiosNames = validBiosFiles.map { sanitizeAssetFileName(it.name, fallback = "bios.bin") }

            val sysAssetZipName = request.system.systemAssetZip
            val tempSysAssetZip = if (sysAssetZipName != null) {
                File(workDir, "system_assets.zip").takeIf {
                    coreCatalog.copySystemAssetZip(sysAssetZipName, it)
                }
            } else {
                null
            }

            val payload = StandaloneGamePayload(
                gameId = request.gameId,
                title = request.appTitle.trim(),
                packageId = request.packageId,
                versionName = cleanVersionName,
                versionCode = cleanVersionCode,
                inGameLanguage = request.inGameLanguage.ifBlank { "system" },
                systemId = request.system.id,
                systemShortName = request.system.shortName,
                coreId = coreSpec.coreId,
                coreLibrary = coreSpec.libraryName,
                coreName = coreSpec.coreName,
                coreLicense = coreSpec.license,
                romAssetName = romAssetName,
                discBundleZip = request.isDiscZipBundle,
                companionFiles = packedCompanions.map { it.second },
                hasSystemAssets = tempSysAssetZip != null,
                biosFiles = packedBiosNames,
                usesAnalogPrimary = request.system.usesAnalogPrimary,
                supportsDualAnalog = request.system.supportsDualAnalog,
                usesTouchScreen = request.system.usesTouchScreen,
                nativeAspectRatio = request.system.nativeAspectRatio,
                graphics = request.graphics,
                controls = request.controls.copy(
                    useAnalogStick = request.controls.effectiveUsesAnalog(request.system),
                ),
            )
            val configBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)

            val keyMaterial = keyProvider.getOrCreateKey(request.keyAlias, request.appTitle)
            val signerConfig = ApkSigner.SignerConfig.Builder(
                "APKADE",
                keyMaterial.privateKey,
                listOf(keyMaterial.certificate),
            ).build()

            val buildTargets: List<Pair<String, List<String>>> = if (requestedAbis.size > 1 && request.universalApk) {
                listOf("universal" to requestedAbis)
            } else if (requestedAbis.size == 1) {
                listOf(requestedAbis.first() to requestedAbis)
            } else {
                requestedAbis.map { it to listOf(it) }
            }

            val buildsDir = File(context.filesDir, "builds").apply { mkdirs() }
            val safePkg = request.packageId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val artifacts = mutableListOf<BuiltApkArtifact>()

            for ((idx, target) in buildTargets.withIndex()) {
                val (abiLabel, abisToPack) = target
                val basePct = 18 + (idx * 78) / buildTargets.size
                val spanPct = 78 / buildTargets.size
                fun stepPct(fraction: Float) = (basePct + (spanPct * fraction).toInt()).coerceIn(18, 97)

                trace("Building target '$abiLabel' (${abisToPack.joinToString()})...")
                val alignedApk = File(workDir, "aligned_$abiLabel.apk")
                val signedApk = File(workDir, "signed_$abiLabel.apk")

                buildSingleApk(
                    alignedApk = alignedApk,
                    workDir = workDir,
                    request = request,
                    cleanVersionName = cleanVersionName,
                    cleanVersionCode = cleanVersionCode,
                    coreSpec = coreSpec,
                    abisToPack = abisToPack,
                    icons = icons,
                    configBytes = configBytes,
                    romAssetName = romAssetName,
                    safeRomExt = safeRomExt,
                    hasCompanions = hasCompanions,
                    packedCompanions = packedCompanions,
                    tempSysAssetZip = tempSysAssetZip,
                    validBiosFiles = validBiosFiles,
                    packedBiosNames = packedBiosNames,
                    onStage = { frac, stage -> onProgress(BuildProgress(stepPct(frac), stage, coreSpec.coreName)) },
                )

                onProgress(BuildProgress(stepPct(0.84f), BuildStage.SIGNING, coreSpec.coreName))
                ApkSigner.Builder(listOf(signerConfig))
                    .setMinSdkVersion(24)
                    .setV1SigningEnabled(true)
                    .setV2SigningEnabled(true)
                    .setV3SigningEnabled(true)
                    .setInputApk(alignedApk)
                    .setOutputApk(signedApk)
                    .build()
                    .sign()
                alignedApk.delete()

                val fileName = if (buildTargets.size == 1) "$safePkg.apk" else "${safePkg}_$abiLabel.apk"
                val finalApk = File(buildsDir, fileName)
                require(finalApk.canonicalPath.startsWith(buildsDir.canonicalPath + File.separator)) {
                    "Invalid output path"
                }
                if (finalApk.exists()) finalApk.delete()
                if (!signedApk.renameTo(finalApk)) {
                    signedApk.copyTo(finalApk, overwrite = true)
                    signedApk.delete()
                }
                trace("Produced $fileName (${finalApk.length() / 1024} KB)")
                artifacts += BuiltApkArtifact(
                    abiLabel = abiLabel,
                    abis = abisToPack,
                    apkFile = finalApk,
                    apkSizeBytes = finalApk.length(),
                )
            }
            tempSysAssetZip?.delete()

            val deviceAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
            val primaryArtifact = artifacts.firstOrNull { art ->
                deviceAbis.any { it in art.abis }
            } ?: artifacts.first()

            onProgress(BuildProgress(100, BuildStage.FINALIZING, coreSpec.coreName))
            ApkBuildOutcome.Success(
                apkFile = primaryArtifact.apkFile,
                apkSizeBytes = primaryArtifact.apkSizeBytes,
                keyAlias = keyMaterial.alias,
                keyFingerprint = keyMaterial.sha256Fingerprint,
                coreName = coreSpec.coreName,
                artifacts = artifacts,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            trace("ERROR: ${e.message ?: e.javaClass.simpleName}")
            trace(sw.toString().take(4000))
            ApkBuildOutcome.Failure(
                message = e.message ?: e.javaClass.simpleName,
                errorLog = log.toString(),
            )
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun buildSingleApk(
        alignedApk: File,
        workDir: File,
        request: ApkBuildRequest,
        cleanVersionName: String,
        cleanVersionCode: Int,
        coreSpec: CoreSpec,
        abisToPack: List<String>,
        icons: IconBitmapGenerator.GeneratedIconSet,
        configBytes: ByteArray,
        romAssetName: String,
        safeRomExt: String,
        hasCompanions: Boolean,
        packedCompanions: List<Pair<File, String>>,
        tempSysAssetZip: File?,
        validBiosFiles: List<File>,
        packedBiosNames: List<String>,
        onStage: (Float, BuildStage) -> Unit,
    ) {
        val abiPrefixes = abisToPack.map { "lib/$it/" }
        onStage(0.08f, BuildStage.COPYING_TEMPLATE)
        FileOutputStream(alignedApk).use { fos ->
            AlignedApkWriter(fos).use { writer ->
                coreCatalog.openTemplateApk().buffered(65_536).use { tplStream ->
                    ZipInputStream(tplStream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val name = entry.name
                            if (!entry.isDirectory &&
                                RomDetector.isSafeZipEntryName(name) &&
                                !AlignedApkWriter.isOldSignatureEntry(name) &&
                                !shouldSkipTemplateEntry(name, abiPrefixes)
                            ) {
                                when {
                                    name == "AndroidManifest.xml" -> {
                                        onStage(0.28f, BuildStage.PATCHING_MANIFEST)
                                        val patched = BinaryXmlPatcher.patchManifest(
                                            axmlBytes = zis.readBytes(),
                                            newPackageName = request.packageId,
                                            newAppLabel = request.appTitle.trim(),
                                            newVersionName = cleanVersionName,
                                            newVersionCode = cleanVersionCode,
                                        )
                                        writer.writeDeflated(name, patched)
                                    }
                                    name == "resources.arsc" -> {
                                        val patched = BinaryXmlPatcher.patchResourcesArscPackageName(
                                            arscBytes = zis.readBytes(),
                                            newPackageName = request.packageId,
                                        )
                                        writer.writeStored(name, patched, AlignedApkWriter.ALIGN_DEFAULT)
                                    }
                                    icons.pngForZipEntry(name) != null -> {
                                        writer.writeStored(
                                            name,
                                            icons.pngForZipEntry(name)!!,
                                            AlignedApkWriter.ALIGN_DEFAULT,
                                        )
                                    }
                                    name.endsWith(".so") -> {
                                        writer.writeStored(name, zis.readBytes(), AlignedApkWriter.ALIGN_SO)
                                    }
                                    entry.method == ZipEntry.STORED -> {
                                        writer.writeStored(name, zis.readBytes(), AlignedApkWriter.ALIGN_DEFAULT)
                                    }
                                    else -> {
                                        writer.writeDeflatedStream(name, NonClosingInputStream(zis))
                                    }
                                }
                            }
                            entry = zis.nextEntry
                        }
                    }
                }

                onStage(0.45f, BuildStage.ADDING_ROM)
                writer.writeDeflated("assets/apkade/config.json", configBytes)
                when {
                    request.isDiscZipBundle -> {
                        writer.writeStoredFromFile(
                            "assets/apkade/disc_bundle.zip",
                            request.sourceFile,
                            AlignedApkWriter.ALIGN_DEFAULT,
                        )
                    }
                    hasCompanions -> {
                        writeRomEntry(
                            writer = writer,
                            assetEntryName = "assets/apkade/disc/$romAssetName",
                            sourceFile = request.sourceFile,
                            zipEntryName = null,
                            ext = safeRomExt,
                        )
                        for ((compFile, compSafeName) in packedCompanions) {
                            val compExt = compSafeName.substringAfterLast('.', "bin").lowercase()
                            writeRomEntry(
                                writer = writer,
                                assetEntryName = "assets/apkade/disc/$compSafeName",
                                sourceFile = compFile,
                                zipEntryName = null,
                                ext = compExt,
                            )
                        }
                    }
                    else -> {
                        writeRomEntry(
                            writer = writer,
                            assetEntryName = "assets/apkade/$romAssetName",
                            sourceFile = request.sourceFile,
                            zipEntryName = request.zipEntryName,
                            ext = safeRomExt,
                        )
                    }
                }

                if (tempSysAssetZip != null) {
                    writer.writeStoredFromFile(
                        "assets/apkade/system_assets.zip",
                        tempSysAssetZip,
                        AlignedApkWriter.ALIGN_DEFAULT,
                    )
                }

                for (i in validBiosFiles.indices) {
                    writer.writeStoredFromFile(
                        "assets/apkade/bios/${packedBiosNames[i]}",
                        validBiosFiles[i],
                        AlignedApkWriter.ALIGN_DEFAULT,
                    )
                }

                onStage(0.64f, BuildStage.EMBEDDING_CORE)
                for (abi in abisToPack) {
                    val tempCoreFile = File(workDir, "${abi}_${coreSpec.libraryName}")
                    val coreSize = coreCatalog.extractCoreToFile(coreSpec, tempCoreFile, abi)
                    val coreEntryName = "lib/$abi/${coreSpec.libraryName}"
                    if (coreSize <= STORED_SO_THRESHOLD_BYTES) {
                        writer.writeStoredFromFile(coreEntryName, tempCoreFile, AlignedApkWriter.ALIGN_SO)
                    } else {
                        FileInputStream(tempCoreFile).buffered(65_536).use { fis ->
                            writer.writeDeflatedStream(coreEntryName, fis)
                        }
                    }
                    tempCoreFile.delete()
                }

                onStage(0.76f, BuildStage.ALIGNING)
            }
        }
    }

    private fun shouldSkipTemplateEntry(name: String, allowedAbiPrefixes: List<String>): Boolean {
        if (name.startsWith("lib/")) {
            return allowedAbiPrefixes.none { name.startsWith(it) }
        }
        return false
    }

    private fun writeRomEntry(
        writer: AlignedApkWriter,
        assetEntryName: String,
        sourceFile: File,
        zipEntryName: String?,
        ext: String,
    ) {
        if (zipEntryName.isNullOrBlank()) {
            if (ext in ALREADY_COMPRESSED_EXTS || sourceFile.length() > STORED_ROM_THRESHOLD_BYTES) {
                writer.writeStoredFromFile(assetEntryName, sourceFile, AlignedApkWriter.ALIGN_DEFAULT)
            } else {
                FileInputStream(sourceFile).buffered(65_536).use { fis ->
                    writer.writeDeflatedStream(assetEntryName, fis)
                }
            }
            return
        }
        require(RomDetector.isSafeZipEntryName(zipEntryName)) { "Unsafe ZIP entry path" }
        var found = false
        ZipInputStream(FileInputStream(sourceFile).buffered(65_536)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == zipEntryName) {
                    writer.writeDeflatedStream(assetEntryName, NonClosingInputStream(zis))
                    found = true
                    break
                }
                entry = zis.nextEntry
            }
        }
        require(found) { "ROM entry '$zipEntryName' not found inside ZIP" }
    }

    private fun sanitizeAssetFileName(raw: String, fallback: String, allowSpaces: Boolean = false): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val pattern = if (allowSpaces) Regex("[^\\p{L}\\p{N}._() -]") else Regex("[^\\p{L}\\p{N}._-]")
        val cleaned = base.replace(pattern, "_").trim('.').take(96)
        return cleaned.ifBlank { fallback }
    }

    private class NonClosingInputStream(private val delegate: InputStream) : InputStream() {
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, len)
        override fun close() = Unit
    }

    companion object {
        private const val STORED_SO_THRESHOLD_BYTES = 8L * 1024L * 1024L
        private const val STORED_ROM_THRESHOLD_BYTES = 16L * 1024L * 1024L
        private const val MAX_BIOS_BYTES = 16L * 1024L * 1024L
        private val ALREADY_COMPRESSED_EXTS = setOf("cso", "zso", "chd", "pbp", "zip", "gz", "7z")
    }
}
