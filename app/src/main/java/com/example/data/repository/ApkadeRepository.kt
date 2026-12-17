package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.apk.AndroidKeyStoreSigningKeyProvider
import com.example.data.apk.IconBitmapGenerator
import com.example.data.local.BuildRecordDao
import com.example.data.local.BuildRecordEntity
import com.example.data.local.ControlProfileDao
import com.example.data.local.ControlProfileEntity
import com.example.data.local.GameDao
import com.example.data.local.GameEntity
import com.example.domain.detector.RomDetector
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.ControlLayoutConfig
import com.example.domain.model.ControlProfilesBundle
import com.example.domain.model.GraphicsConfig
import com.example.domain.model.RomDetectionResult
import com.example.domain.model.SelectedGameFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class ImportedRomFile(
    val localFile: File,
    val displayName: String,
    val detection: RomDetectionResult,
)

class ApkadeRepository(
    private val context: Context,
    private val gameDao: GameDao,
    private val buildRecordDao: BuildRecordDao,
    private val controlProfileDao: ControlProfileDao,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    val games: Flow<List<GameEntity>> = gameDao.observeAll()
    val buildRecords: Flow<List<BuildRecordEntity>> = buildRecordDao.observeRecent()
    val controlProfiles: Flow<List<ControlProfileEntity>> = controlProfileDao.observeAll()

    suspend fun getGame(id: String): GameEntity? = gameDao.getById(id)

    suspend fun findExistingGame(shaPrefix: String, zipEntry: String?): GameEntity? =
        gameDao.findByChecksum(shaPrefix, zipEntry)

    suspend fun upsertGame(game: GameEntity) = gameDao.upsert(game)

    suspend fun setFavorite(id: String, favorite: Boolean) = gameDao.setFavorite(id, favorite)

    suspend fun deleteGame(game: GameEntity) = withContext(Dispatchers.IO) {
        gameDao.deleteById(game.id)
        controlProfileDao.deleteByKey(gameProfileKey(game.id))
        safeDeleteInsideApp(game.localRomPath)
        decodeSelectedFiles(game.extraFilesJson).forEach { safeDeleteInsideApp(it.localPath) }
        game.customIconPath?.let { safeDeleteInsideApp(it) }
        game.lastApkPath?.let { safeDeleteInsideApp(it) }
    }

    suspend fun recordBuild(record: BuildRecordEntity): Long = buildRecordDao.insert(record)

    suspend fun deleteBuildRecord(id: Long) = buildRecordDao.deleteById(id)

    suspend fun clearBuildRecords() = buildRecordDao.clearAll()

    suspend fun getControlLayout(gameId: String?, system: ConsoleSystem): ControlLayoutConfig {
        val gameProfile = gameId?.let { controlProfileDao.getByKey(gameProfileKey(it)) }
        if (gameProfile != null) {
            return decodeLayout(gameProfile.layoutJson) ?: ControlLayoutConfig.defaultFor(system)
        }
        val sysProfile = controlProfileDao.getByKey(systemProfileKey(system))
        if (sysProfile != null) {
            return decodeLayout(sysProfile.layoutJson) ?: ControlLayoutConfig.defaultFor(system)
        }
        return ControlLayoutConfig.defaultFor(system)
    }

    suspend fun hasCustomLayout(gameId: String?): Boolean {
        if (gameId.isNullOrBlank()) return false
        return controlProfileDao.getByKey(gameProfileKey(gameId)) != null
    }

    suspend fun saveControlLayout(profileKey: String, system: ConsoleSystem, layout: ControlLayoutConfig) {
        controlProfileDao.upsert(
            ControlProfileEntity(
                profileKey = profileKey,
                systemId = system.id,
                layoutJson = json.encodeToString(layout),
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun importRomFromUri(uri: Uri): Result<ImportedRomFile> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri)?.takeIf { it.isNotBlank() } ?: "game.rom"
            val safeName = displayName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^\\p{L}\\p{N}._() -]"), "_")
                .take(80)
                .ifBlank { "game.rom" }
            val romsDir = File(context.filesDir, "roms").apply { mkdirs() }
            val target = File(romsDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
            require(target.canonicalPath.startsWith(romsDir.canonicalPath + File.separator)) {
                "Invalid destination path"
            }
            val maxRomBytes = 2048L * 1024L * 1024L
            try {
                context.contentResolver.openInputStream(uri)?.buffered(65_536)?.use { input ->
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(65_536)
                        var total = 0L
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            total += r
                            require(total <= maxRomBytes) { "ROM file exceeds 2 GB limit" }
                            out.write(buf, 0, r)
                        }
                    }
                } ?: error("Unable to open selected file")
            } catch (t: Throwable) {
                target.delete()
                throw t
            }
            val detection = RomDetector.detectFile(target).copy(sourceFileName = displayName)
            ImportedRomFile(localFile = target, displayName = displayName, detection = detection)
        }
    }

    suspend fun importGameFileRaw(uri: Uri): Result<SelectedGameFile> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri)?.takeIf { it.isNotBlank() } ?: "game.rom"
            val safeName = displayName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^\\p{L}\\p{N}._() -]"), "_")
                .take(96)
                .ifBlank { "game.rom" }
            val romsDir = File(context.filesDir, "roms").apply { mkdirs() }
            val target = File(romsDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
            require(target.canonicalPath.startsWith(romsDir.canonicalPath + File.separator)) {
                "Invalid destination path"
            }
            val maxRomBytes = 2048L * 1024L * 1024L
            var total = 0L
            try {
                context.contentResolver.openInputStream(uri)?.buffered(65_536)?.use { input ->
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(65_536)
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            total += r
                            require(total <= maxRomBytes) { "ROM file exceeds 2 GB limit" }
                            out.write(buf, 0, r)
                        }
                    }
                } ?: error("Unable to open selected file")
            } catch (t: Throwable) {
                target.delete()
                throw t
            }
            SelectedGameFile(
                localPath = target.absolutePath,
                displayName = displayName.substringAfterLast('/').substringAfterLast('\\'),
                sizeBytes = total,
            )
        }
    }

    fun deleteLocalFileSafely(path: String) = safeDeleteInsideApp(path)

    fun listBiosFiles(systemId: String): List<File> {
        val dir = biosDirFor(systemId)
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }.orEmpty()
    }

    suspend fun importBiosFile(systemId: String, uri: Uri): Result<File> =
        importBiosFileAs(systemId, uri, targetFileName = null)

    suspend fun importBiosFileAs(
        systemId: String,
        uri: Uri,
        targetFileName: String?,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = biosDirFor(systemId).apply { mkdirs() }
            val rawName = targetFileName?.takeIf { it.isNotBlank() }
                ?: queryDisplayName(uri)?.takeIf { it.isNotBlank() }
                ?: "bios.bin"
            val safeName = rawName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^\\p{L}\\p{N}._-]"), "_")
                .trim('.')
                .take(80)
                .ifBlank { "bios.bin" }
            val target = File(dir, safeName)
            require(target.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
                "Invalid BIOS destination path"
            }
            val maxBiosBytes = 16L * 1024L * 1024L
            try {
                var total = 0L
                context.contentResolver.openInputStream(uri)?.buffered()?.use { input ->
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(32_768)
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            total += r
                            require(total <= maxBiosBytes) { "BIOS file exceeds 16 MB limit" }
                            out.write(buf, 0, r)
                        }
                    }
                } ?: error("Unable to open selected BIOS file")
                require(total > 0L) { "BIOS file is empty" }
            } catch (t: Throwable) {
                target.delete()
                throw t
            }
            target
        }
    }

    suspend fun deleteBiosFile(systemId: String, fileName: String) = withContext(Dispatchers.IO) {
        val dir = biosDirFor(systemId)
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
        if (safeName.isBlank() || safeName == "." || safeName == "..") return@withContext
        val target = File(dir, safeName)
        runCatching {
            if (target.canonicalPath.startsWith(dir.canonicalPath + File.separator) && target.isFile) {
                target.delete()
            }
        }
    }

    private fun biosDirFor(systemId: String): File {
        val canonicalId = ConsoleSystem.fromId(systemId).id
        return File(File(context.filesDir, "bios"), canonicalId)
    }

    suspend fun redetectZipEntry(localFile: File, displayName: String, zipEntry: String): RomDetectionResult =
        withContext(Dispatchers.IO) {
            RomDetector.detectFile(localFile, preferredZipEntry = zipEntry)
                .copy(sourceFileName = displayName)
        }

    suspend fun importCustomIcon(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val iconsDir = File(context.filesDir, "icons").apply { mkdirs() }
            val temp = File(context.cacheDir, "icon_tmp_${System.currentTimeMillis()}")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { out -> input.copyTo(out) }
            } ?: error("Unable to read image")
            val preserved = IconBitmapGenerator.decodePreservingAspect(temp, 512)
                ?: BitmapFactory.decodeFile(temp.absolutePath)
                ?: error("Invalid image file")
            temp.delete()
            val outFile = File(iconsDir, "icon_${UUID.randomUUID().toString().take(10)}.png")
            FileOutputStream(outFile).use { fos ->
                preserved.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            preserved.recycle()
            outFile
        }
    }

    suspend fun exportApkToUri(apkFile: File, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(apkFile.isFile) { "APK not found" }
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(apkFile).buffered().use { input ->
                    input.copyTo(out, 65_536)
                }
            } ?: error("Could not write to selected location")
            Unit
        }
    }

    suspend fun exportControlProfilesToUri(destUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val all = controlProfileDao.getAll()
            val items = all.mapNotNull { entity ->
                val layout = decodeLayout(entity.layoutJson) ?: return@mapNotNull null
                ControlProfilesBundle.SerializedProfile(entity.profileKey, entity.systemId, layout)
            }
            val bundle = ControlProfilesBundle(version = 1, profiles = items)
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(json.encodeToString(bundle).toByteArray(Charsets.UTF_8))
            } ?: error("Could not write export file")
            items.size
        }
    }

    suspend fun importControlProfilesFromUri(srcUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(srcUri)?.use { input ->
                val bytes = input.readBytes()
                require(bytes.size <= 2 * 1024 * 1024) { "Profile file too large" }
                bytes.toString(Charsets.UTF_8)
            } ?: error("Could not read file")
            val bundle = json.decodeFromString<ControlProfilesBundle>(raw)
            var imported = 0
            for (item in bundle.profiles) {
                if (item.key.startsWith("game:") || item.key.startsWith("system:")) {
                    controlProfileDao.upsert(
                        ControlProfileEntity(
                            profileKey = item.key,
                            systemId = ConsoleSystem.fromId(item.systemId).id,
                            layoutJson = json.encodeToString(item.layout),
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    imported++
                }
            }
            imported
        }
    }

    fun encodeGraphics(graphics: GraphicsConfig): String = json.encodeToString(graphics)

    fun decodeGraphics(raw: String): GraphicsConfig =
        runCatching { json.decodeFromString<GraphicsConfig>(raw) }.getOrDefault(GraphicsConfig())

    fun decodeLayout(raw: String): ControlLayoutConfig? =
        runCatching { json.decodeFromString<ControlLayoutConfig>(raw) }.getOrNull()

    fun encodeSelectedFiles(files: List<SelectedGameFile>): String = json.encodeToString(files)

    fun decodeSelectedFiles(raw: String): List<SelectedGameFile> =
        runCatching { json.decodeFromString<List<SelectedGameFile>>(raw) }.getOrDefault(emptyList())

    fun newGameId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    fun keyAliasForGame(gameId: String): String = AndroidKeyStoreSigningKeyProvider.aliasForGame(gameId)

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun safeDeleteInsideApp(path: String) {
        runCatching {
            val file = File(path)
            val root = context.filesDir.canonicalPath + File.separator
            if (file.canonicalPath.startsWith(root) && file.exists()) {
                file.delete()
            }
        }
    }

    companion object {
        fun gameProfileKey(gameId: String): String = "game:$gameId"
        fun systemProfileKey(system: ConsoleSystem): String = "system:${system.id}"
    }
}
