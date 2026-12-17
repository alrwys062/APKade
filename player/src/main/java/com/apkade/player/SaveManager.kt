package com.apkade.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class SaveSlotMeta(
    val slot: Int,
    val exists: Boolean,
    val updatedAtMillis: Long,
    val thumbnail: Bitmap?,
    val hasBackup: Boolean = false,
)

class SaveManager(private val context: Context) {
    private val savesDir: File get() = File(context.filesDir, "saves").apply { mkdirs() }
    val sramFile: File get() = File(savesDir, "battery.srm")
    val autoSaveFile: File get() = File(savesDir, "autosave.state")

    private val allowedSaveFilePattern = Regex("[a-z0-9_]+\\.(srm|state|png)(\\.bak)?")

    fun slotStateFile(slot: Int): File = File(savesDir, "slot_${slot.coerceIn(0, SLOT_COUNT - 1)}.state")
    fun slotThumbFile(slot: Int): File = File(savesDir, "slot_${slot.coerceIn(0, SLOT_COUNT - 1)}.png")
    fun slotBackupFile(slot: Int): File = File(savesDir, "slot_${slot.coerceIn(0, SLOT_COUNT - 1)}.state.bak")
    fun slotBackupThumbFile(slot: Int): File = File(savesDir, "slot_${slot.coerceIn(0, SLOT_COUNT - 1)}.png.bak")

    fun hasBackup(slot: Int): Boolean {
        val f = slotBackupFile(slot)
        return f.isFile && f.length() > 0L
    }

    fun readSram(): ByteArray? = sramFile.takeIf { it.isFile && it.length() > 0L }?.readBytes()

    fun writeSram(data: ByteArray) {
        if (data.isEmpty()) return
        writeAtomic(sramFile, data)
    }

    fun readAutoSave(): ByteArray? = autoSaveFile.takeIf { it.isFile && it.length() > 0L }?.readBytes()

    fun writeAutoSave(data: ByteArray) {
        if (data.isEmpty()) return
        writeAtomic(autoSaveFile, data)
    }

    fun writeSlot(slot: Int, state: ByteArray, thumbnail: Bitmap?, backupExisting: Boolean = true) {
        if (state.isEmpty()) return
        val stateFile = slotStateFile(slot)
        val thumbFile = slotThumbFile(slot)
        if (backupExisting) {
            if (stateFile.isFile && stateFile.length() > 0L) {
                runCatching { writeAtomic(slotBackupFile(slot), stateFile.readBytes()) }
            }
            if (thumbFile.isFile && thumbFile.length() > 0L) {
                runCatching { writeAtomic(slotBackupThumbFile(slot), thumbFile.readBytes()) }
            }
        }
        writeAtomic(stateFile, state)
        if (thumbnail != null) {
            val baos = ByteArrayOutputStream()
            thumbnail.compress(Bitmap.CompressFormat.PNG, 85, baos)
            val pngBytes = baos.toByteArray()
            if (pngBytes.isNotEmpty()) {
                writeAtomic(thumbFile, pngBytes)
            }
        }
    }

    fun readSlot(slot: Int): ByteArray? = slotStateFile(slot).takeIf { it.isFile && it.length() > 0L }?.readBytes()

    fun deleteSlot(slot: Int): Boolean {
        val a = slotStateFile(slot).delete()
        slotThumbFile(slot).delete()
        slotBackupFile(slot).delete()
        slotBackupThumbFile(slot).delete()
        return a
    }

    fun restoreSlotBackup(slot: Int): Boolean {
        val bak = slotBackupFile(slot)
        if (!bak.isFile || bak.length() <= 0L) return false
        writeAtomic(slotStateFile(slot), bak.readBytes())
        val bakThumb = slotBackupThumbFile(slot)
        if (bakThumb.isFile && bakThumb.length() > 0L) {
            runCatching { writeAtomic(slotThumbFile(slot), bakThumb.readBytes()) }
        }
        return true
    }

    fun listSlots(slotCount: Int = SLOT_COUNT): List<SaveSlotMeta> = List(slotCount.coerceIn(1, SLOT_COUNT)) { idx ->
        val f = slotStateFile(idx)
        val thumbFile = slotThumbFile(idx)
        val exists = f.isFile && f.length() > 0L
        val thumb = if (exists && thumbFile.isFile) BitmapFactory.decodeFile(thumbFile.absolutePath) else null
        SaveSlotMeta(
            slot = idx,
            exists = exists,
            updatedAtMillis = if (exists) f.lastModified() else 0L,
            thumbnail = thumb,
            hasBackup = hasBackup(idx),
        )
    }

    fun exportAllToZip(destUri: Uri): Result<Int> = runCatching {
        var count = 0
        context.contentResolver.openOutputStream(destUri)?.use { raw ->
            ZipOutputStream(raw.buffered()).use { zos ->
                savesDir.listFiles().orEmpty().forEach { file ->
                    if (file.isFile && file.name.matches(allowedSaveFilePattern)) {
                        zos.putNextEntry(ZipEntry(file.name))
                        FileInputStream(file).use { it.copyTo(zos) }
                        zos.closeEntry()
                        count++
                    }
                }
            }
        } ?: error("Cannot open destination")
        count
    }

    fun importAllFromZip(srcUri: Uri): Result<Int> = runCatching {
        var count = 0
        val rootCanonical = savesDir.canonicalPath + File.separator
        val maxTotal = 96L * 1024L * 1024L
        var total = 0L
        context.contentResolver.openInputStream(srcUri)?.use { raw ->
            ZipInputStream(raw.buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && name.matches(allowedSaveFilePattern)) {
                        val dest = File(savesDir, name)
                        require(dest.canonicalPath.startsWith(rootCanonical)) { "Unsafe entry" }
                        val tmp = File(savesDir, "$name.tmp")
                        try {
                            FileOutputStream(tmp).use { out ->
                                val buf = ByteArray(16_384)
                                while (true) {
                                    val r = zis.read(buf)
                                    if (r <= 0) break
                                    total += r
                                    require(total <= maxTotal) { "Save backup too large" }
                                    out.write(buf, 0, r)
                                }
                            }
                            replaceAtomically(tmp, dest)
                        } catch (t: Throwable) {
                            tmp.delete()
                            throw t
                        }
                        count++
                    }
                    entry = zis.nextEntry
                }
            }
        } ?: error("Cannot open source")
        count
    }

    private fun writeAtomic(dest: File, bytes: ByteArray) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                runCatching { out.fd.sync() }
            }
            replaceAtomically(tmp, dest)
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun replaceAtomically(tmp: File, dest: File) {
        if (!tmp.renameTo(dest)) {
            dest.delete()
            check(tmp.renameTo(dest)) { "Could not replace ${dest.name}" }
        }
    }

    companion object {
        const val SLOT_COUNT = 10
    }
}
