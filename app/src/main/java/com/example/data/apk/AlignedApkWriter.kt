package com.example.data.apk

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes ZIP/APK entries with deterministic zipalign padding for STORED entries:
 * - 16,384-byte alignment for native .so libraries (Android 4KB & 16KB page-size safe)
 * - 4-byte alignment for all other STORED entries (including resources.arsc on API 30+)
 */
class AlignedApkWriter(output: OutputStream) : Closeable {
    private val counting = CountingOutputStream(BufferedOutputStream(output, 65_536))
    private val zos = ZipOutputStream(counting)
    private val seenNames = HashSet<String>()

    fun writeDeflated(name: String, data: ByteArray, level: Int = ZipOutputStream.DEFLATED) {
        if (!seenNames.add(name)) return
        zos.setLevel(6)
        val entry = ZipEntry(name).apply {
            method = ZipEntry.DEFLATED
            time = FIXED_DOS_TIME
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    fun writeDeflatedStream(name: String, input: InputStream) {
        if (!seenNames.add(name)) return
        zos.setLevel(6)
        val entry = ZipEntry(name).apply {
            method = ZipEntry.DEFLATED
            time = FIXED_DOS_TIME
        }
        zos.putNextEntry(entry)
        val buf = ByteArray(STREAM_BUFFER_BYTES)
        while (true) {
            val r = input.read(buf)
            if (r <= 0) break
            zos.write(buf, 0, r)
        }
        zos.closeEntry()
    }

    fun writeStored(name: String, data: ByteArray, alignment: Int = defaultAlignmentFor(name)) {
        if (!seenNames.add(name)) return
        val crc = CRC32().apply { update(data) }.value
        val entry = createAlignedStoredEntry(name, data.size.toLong(), crc, alignment)
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    /**
     * Streams a file as an aligned STORED entry using two buffered passes (CRC32 + copy)
     * so large disc images (PS1/PSP/3DS) never load fully into RAM.
     */
    fun writeStoredFromFile(name: String, file: File, alignment: Int = defaultAlignmentFor(name)) {
        if (!seenNames.add(name)) return
        val fileSize = file.length()
        val buf = ByteArray(STREAM_BUFFER_BYTES)
        val crc = CRC32()
        var counted = 0L
        FileInputStream(file).buffered(STREAM_BUFFER_BYTES).use { fis ->
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                crc.update(buf, 0, r)
                counted += r
            }
        }
        val entry = createAlignedStoredEntry(name, if (counted == fileSize) fileSize else counted, crc.value, alignment)
        zos.putNextEntry(entry)
        FileInputStream(file).buffered(STREAM_BUFFER_BYTES).use { fis ->
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                zos.write(buf, 0, r)
            }
        }
        zos.closeEntry()
    }

    private fun createAlignedStoredEntry(name: String, byteSize: Long, crcValue: Long, alignment: Int): ZipEntry {
        zos.flush()
        val nameBytesLen = name.toByteArray(StandardCharsets.UTF_8).size
        val localHeaderWithoutExtra = 30L + nameBytesLen
        val dataStart = counting.bytesWritten + localHeaderWithoutExtra
        val pad = if (alignment > 1) {
            ((alignment - (dataStart % alignment)) % alignment).toInt()
        } else {
            0
        }
        return ZipEntry(name).apply {
            method = ZipEntry.STORED
            time = FIXED_DOS_TIME
            size = byteSize
            compressedSize = byteSize
            crc = crcValue
            if (pad > 0) {
                extra = ByteArray(pad)
            }
        }
    }

    fun hasEntry(name: String): Boolean = name in seenNames

    override fun close() {
        zos.finish()
        zos.close()
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            bytesWritten += len
        }
    }

    companion object {
        private const val FIXED_DOS_TIME = 1_704_067_200_000L // 2024-01-01T00:00:00Z
        private const val STREAM_BUFFER_BYTES = 65_536
        const val ALIGN_SO = 16_384
        const val ALIGN_DEFAULT = 4

        fun defaultAlignmentFor(name: String): Int =
            if (name.endsWith(".so")) ALIGN_SO else ALIGN_DEFAULT

        fun isOldSignatureEntry(name: String): Boolean {
            val upper = name.uppercase()
            if (!upper.startsWith("META-INF/")) return false
            val file = upper.removePrefix("META-INF/")
            if (file.contains('/')) return false
            return file == "MANIFEST.MF" ||
                file.endsWith(".SF") ||
                file.endsWith(".RSA") ||
                file.endsWith(".DSA") ||
                file.endsWith(".EC")
        }
    }
}
