package com.example.domain.detector

import com.example.domain.model.ConsoleSystem
import com.example.domain.model.DetectionMethod
import com.example.domain.model.DiscValidationResult
import com.example.domain.model.RomDetectionResult
import com.example.domain.model.SelectedGameFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Detects console system from ROM file header bytes first, then file extension,
 * with Zip-Slip-safe inspection of ZIP archives.
 */
object RomDetector {
    private const val HEADER_SAMPLE_SIZE = 65_536
    private const val MAX_ZIP_ENTRIES = 512

    // Official Game Boy logo bytes (0x0104..0x0113)
    private val GB_LOGO = byteArrayOf(
        0xCE.toByte(), 0xED.toByte(), 0x66, 0x66,
        0xCC.toByte(), 0x0D, 0x00, 0x0B,
        0x03, 0x73, 0x00, 0x83.toByte(),
        0x00, 0x0C, 0x00, 0x0D,
    )

    // Official GBA / DS logo bytes (GBA at 0x0004, DS at 0x00C0)
    private val GBA_DS_LOGO = byteArrayOf(
        0x24, 0xFF.toByte(), 0xAE.toByte(), 0x51,
        0x69, 0x9A.toByte(), 0xA2.toByte(), 0x21,
        0x3D, 0x84.toByte(), 0x82.toByte(), 0x0A,
        0x84.toByte(), 0xE4.toByte(), 0x09, 0xAD.toByte(),
    )

    private val KNOWN_ROM_EXTENSIONS: Set<String> =
        ConsoleSystem.entries.flatMap { it.extensions }.toSet() + setOf("bin")

    fun detectFile(file: File, preferredZipEntry: String? = null): RomDetectionResult {
        val name = file.name
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext == "zip" || isZipMagic(file)) {
            return detectZipFile(file, name, preferredZipEntry)
        }
        val header = readFirstBytes(file, HEADER_SAMPLE_SIZE)
        val sha = fastFileSha256Prefix(file)
        return detectFromBytes(
            header = header,
            sourceFileName = name,
            effectiveRomName = name,
            romSizeBytes = file.length(),
            sha256Prefix = sha,
        )
    }

    fun detectFromBytes(
        header: ByteArray,
        sourceFileName: String,
        effectiveRomName: String = sourceFileName,
        zipEntryName: String? = null,
        zipCandidates: List<String> = emptyList(),
        romSizeBytes: Long = header.size.toLong(),
        sha256Prefix: String = sha256Prefix(header.inputStream()),
    ): RomDetectionResult {
        val ext = effectiveRomName.substringAfterLast('.', "").lowercase(Locale.US)
        val headerMatch = matchHeader(header, ext)
        if (headerMatch != null) {
            return RomDetectionResult(
                system = headerMatch.system,
                confidence = headerMatch.confidence,
                method = DetectionMethod.HEADER,
                sourceFileName = sourceFileName,
                effectiveRomName = effectiveRomName,
                zipEntryName = zipEntryName,
                zipRomCandidates = zipCandidates,
                headerTitle = headerMatch.title,
                romSizeBytes = romSizeBytes,
                sha256Prefix = sha256Prefix,
                detailNote = headerMatch.note,
            )
        }

        val extSystem = matchExtension(ext)
        if (extSystem != null) {
            return RomDetectionResult(
                system = extSystem,
                confidence = if (ext == "bin" || ext == "iso") 55 else 72,
                method = DetectionMethod.EXTENSION,
                sourceFileName = sourceFileName,
                effectiveRomName = effectiveRomName,
                zipEntryName = zipEntryName,
                zipRomCandidates = zipCandidates,
                headerTitle = null,
                romSizeBytes = romSizeBytes,
                sha256Prefix = sha256Prefix,
                detailNote = ".$ext",
            )
        }

        return RomDetectionResult(
            system = null,
            confidence = 0,
            method = DetectionMethod.UNKNOWN,
            sourceFileName = sourceFileName,
            effectiveRomName = effectiveRomName,
            zipEntryName = zipEntryName,
            zipRomCandidates = zipCandidates,
            headerTitle = null,
            romSizeBytes = romSizeBytes,
            sha256Prefix = sha256Prefix,
        )
    }

    private fun detectZipFile(
        file: File,
        sourceFileName: String,
        preferredZipEntry: String?,
    ): RomDetectionResult {
        val candidates = mutableListOf<String>()
        var allFileCount = 0
        var chosenEntry: String? = null
        var chosenHeader: ByteArray? = null
        var chosenSize = 0L
        var chosenScore = -1
        var romishCount = 0

        try {
            ZipInputStream(FileInputStream(file).buffered()).use { zis ->
                var entry = zis.nextEntry
                var seen = 0
                while (entry != null && seen < MAX_ZIP_ENTRIES) {
                    seen++
                    val entryName = entry.name
                    if (!entry.isDirectory && isSafeZipEntryName(entryName) &&
                        !entryName.startsWith("__MACOSX/")
                    ) {
                        allFileCount++
                        val base = entryName.substringAfterLast('/')
                        val entryExt = base.substringAfterLast('.', "").lowercase(Locale.US)
                        if (entryExt in KNOWN_ROM_EXTENSIONS) {
                            candidates += entryName
                            if (entryExt == "rom" || entryExt == "bin") romishCount++
                        }
                        val isPreferred = preferredZipEntry != null && entryName == preferredZipEntry
                        if (isPreferred || entryExt in KNOWN_ROM_EXTENSIONS || candidates.isEmpty()) {
                            val sample = readUpTo(zis, HEADER_SAMPLE_SIZE)
                            val probe = detectFromBytes(sample, sourceFileName, base)
                            val score = when {
                                isPreferred -> 10_000
                                probe.method == DetectionMethod.HEADER -> 100 + probe.confidence
                                probe.method == DetectionMethod.EXTENSION -> 10 + probe.confidence
                                else -> 0
                            }
                            if (score > chosenScore) {
                                chosenScore = score
                                chosenEntry = entryName
                                chosenHeader = sample
                                chosenSize = if (entry.size > 0) entry.size else sample.size.toLong()
                            }
                        }
                    }
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {
            return RomDetectionResult(
                system = null,
                confidence = 0,
                method = DetectionMethod.UNKNOWN,
                sourceFileName = sourceFileName,
                effectiveRomName = sourceFileName,
                romSizeBytes = file.length(),
                sha256Prefix = fastFileSha256Prefix(file),
            )
        }

        val sha = fastFileSha256Prefix(file)
        // Zipped PS1/CD disc image containing .cue + .bin/.img/.iso tracks
        val cueEntry = candidates.firstOrNull { it.lowercase(Locale.US).endsWith(".cue") }
        val hasTrackData = candidates.any {
            val l = it.lowercase(Locale.US)
            l.endsWith(".bin") || l.endsWith(".img") || l.endsWith(".iso")
        }
        if (preferredZipEntry == null && cueEntry != null && hasTrackData) {
            return RomDetectionResult(
                system = ConsoleSystem.PS1,
                confidence = 90,
                method = DetectionMethod.EXTENSION,
                sourceFileName = sourceFileName,
                effectiveRomName = cueEntry.substringAfterLast('/'),
                zipEntryName = cueEntry,
                zipRomCandidates = candidates,
                isDiscZipBundle = true,
                romSizeBytes = file.length(),
                sha256Prefix = sha,
                detailNote = "CUE/BIN ZIP",
            )
        }
        // Multi-ROM MAME-style archive heuristic
        if (preferredZipEntry == null && chosenScore < 100 && allFileCount >= 3 && romishCount >= 2) {
            return RomDetectionResult(
                system = ConsoleSystem.ARCADE,
                confidence = 60,
                method = DetectionMethod.EXTENSION,
                sourceFileName = sourceFileName,
                effectiveRomName = sourceFileName,
                zipEntryName = null,
                zipRomCandidates = candidates,
                romSizeBytes = file.length(),
                sha256Prefix = sha,
                detailNote = "ZIP ($allFileCount files)",
            )
        }

        val entryName = chosenEntry
        val header = chosenHeader
        if (entryName != null && header != null) {
            val base = entryName.substringAfterLast('/')
            return detectFromBytes(
                header = header,
                sourceFileName = sourceFileName,
                effectiveRomName = base,
                zipEntryName = entryName,
                zipCandidates = candidates,
                romSizeBytes = chosenSize,
                sha256Prefix = sha,
            )
        }

        return RomDetectionResult(
            system = null,
            confidence = 0,
            method = DetectionMethod.UNKNOWN,
            sourceFileName = sourceFileName,
            effectiveRomName = sourceFileName,
            zipRomCandidates = candidates,
            romSizeBytes = file.length(),
            sha256Prefix = sha,
        )
    }

    private data class HeaderMatch(
        val system: ConsoleSystem,
        val confidence: Int,
        val title: String? = null,
        val note: String = "",
    )

    private fun matchHeader(data: ByteArray, ext: String): HeaderMatch? {
        if (data.size < 4) return null

        // 1. NES (iNES / NES 2.0 / UNIF / FDS)
        if (data[0] == 'N'.code.toByte() && data[1] == 'E'.code.toByte() &&
            data[2] == 'S'.code.toByte() && data[3] == 0x1A.toByte()
        ) {
            val isNes2 = data.size > 7 && (data[7].toInt() and 0x0C) == 0x08
            return HeaderMatch(ConsoleSystem.NES, 99, note = if (isNes2) "NES 2.0" else "iNES")
        }
        if (matchesAscii(data, 0, "UNIF")) {
            return HeaderMatch(ConsoleSystem.NES, 96, note = "UNIF")
        }
        if (matchesAscii(data, 0, "FDS\u001A") || matchesAscii(data, 1, "*NINTENDO-HVC*")) {
            return HeaderMatch(ConsoleSystem.NES, 96, note = "FDS")
        }

        // 2. GBA (logo at 0x0004 + fixed value 0x96 at 0x00B2)
        if (data.size >= 0xC0 && matchesBytes(data, 0x0004, GBA_DS_LOGO) &&
            (data[0x00B2].toInt() and 0xFF) == 0x96
        ) {
            val title = readCleanAscii(data, 0x00A0, 12)
            return HeaderMatch(ConsoleSystem.GBA, 99, title = title, note = "GBA ROM")
        }

        // 3. Nintendo DS (logo at 0x00C0)
        if (data.size >= 0xD0 && matchesBytes(data, 0x00C0, GBA_DS_LOGO)) {
            val title = readCleanAscii(data, 0x0000, 12)
            return HeaderMatch(ConsoleSystem.DS, 97, title = title, note = "NDS ROM")
        }

        // 4. Game Boy / Game Boy Color (logo at 0x0104)
        if (data.size >= 0x0150 && matchesBytes(data, 0x0104, GB_LOGO)) {
            val cgbFlag = data[0x0143].toInt() and 0xFF
            val isGbc = cgbFlag == 0x80 || cgbFlag == 0xC0
            val title = readCleanAscii(data, 0x0134, if (isGbc) 11 else 16)
            return HeaderMatch(
                ConsoleSystem.GB_GBC,
                99,
                title = title,
                note = if (isGbc) "Game Boy Color" else "Game Boy",
            )
        }

        // 5. Nintendo 3DS (NCSD / NCCH at 0x0100)
        if (data.size >= 0x0104 &&
            (matchesAscii(data, 0x0100, "NCSD") || matchesAscii(data, 0x0100, "NCCH"))
        ) {
            return HeaderMatch(ConsoleSystem.N3DS, 98, note = readCleanAscii(data, 0x0100, 4) ?: "3DS")
        }

        // 6. N64 (z64 / v64 / n64 endian signatures)
        val b0 = data[0].toInt() and 0xFF
        val b1 = data[1].toInt() and 0xFF
        val b2 = data[2].toInt() and 0xFF
        val b3 = data[3].toInt() and 0xFF
        if ((b0 == 0x80 && b1 == 0x37 && b2 == 0x12 && b3 == 0x40) ||
            (b0 == 0x37 && b1 == 0x80 && b2 == 0x40 && b3 == 0x12) ||
            (b0 == 0x40 && b1 == 0x12 && b2 == 0x37 && b3 == 0x80)
        ) {
            val fmt = when (b0) {
                0x80 -> "z64"
                0x37 -> "v64"
                else -> "n64"
            }
            val title = if (b0 == 0x80 && data.size >= 0x34) readCleanAscii(data, 0x20, 20) else null
            return HeaderMatch(ConsoleSystem.N64, 99, title = title, note = "N64 ($fmt)")
        }

        // 7. Sega Mega Drive / Genesis / Master System / Game Gear
        if (data.size >= 0x0110 &&
            (matchesAscii(data, 0x0100, "SEGA MEGA DRIVE") ||
                matchesAscii(data, 0x0100, "SEGA GENESIS") ||
                matchesAscii(data, 0x0100, "SEGA 32X") ||
                matchesAscii(data, 0x0100, "SEGA EVERDRIVE") ||
                matchesAscii(data, 0x0100, "SEGA SSF"))
        ) {
            val title = if (data.size >= 0x0150) readCleanAscii(data, 0x0120, 48) else null
            return HeaderMatch(ConsoleSystem.SEGA, 98, title = title, note = "Mega Drive / Genesis")
        }
        for (smsOffset in intArrayOf(0x1FF0, 0x3FF0, 0x7FF0)) {
            if (data.size >= smsOffset + 8 && matchesAscii(data, smsOffset, "TMR SEGA")) {
                val label = if (ext == "gg") "Game Gear" else "Master System / GG"
                return HeaderMatch(ConsoleSystem.SEGA, 97, note = label)
            }
        }

        // 8. Atari Lynx / 7800
        if (matchesAscii(data, 0, "LYNX")) {
            return HeaderMatch(ConsoleSystem.ATARI, 97, note = "Atari Lynx")
        }
        if (data.size >= 10 && matchesAscii(data, 1, "ATARI7800")) {
            val title = if (data.size >= 0x31) readCleanAscii(data, 0x11, 32) else null
            return HeaderMatch(ConsoleSystem.ATARI, 97, title = title, note = "Atari 7800")
        }

        // 9. PSP (CISO / ZISO / ISO-9660 PSP GAME)
        if (matchesAscii(data, 0, "CISO") || matchesAscii(data, 0, "ZISO")) {
            return HeaderMatch(ConsoleSystem.PSP, 96, note = if (data[0] == 'Z'.code.toByte()) "PSP ZSO" else "PSP CSO")
        }
        if (data.size >= 0x8010 && matchesAscii(data, 0x8008, "PSP GAME")) {
            val title = readCleanAscii(data, 0x8028, 32)
            return HeaderMatch(ConsoleSystem.PSP, 98, title = title, note = "PSP UMD ISO")
        }

        // 10. PlayStation 1 (PS-X EXE, ISO-9660 PLAYSTATION, CHD, Mode2 CD sync header, PBP)
        if (matchesAscii(data, 0, "PS-X EXE")) {
            return HeaderMatch(ConsoleSystem.PS1, 98, note = "PS-X EXE")
        }
        if (matchesAscii(data, 0x8008, "PLAYSTATION") || matchesAscii(data, 0x9318, "PLAYSTATION")) {
            val titleOff = if (matchesAscii(data, 0x8008, "PLAYSTATION")) 0x8028 else 0x9338
            return HeaderMatch(ConsoleSystem.PS1, 97, title = readCleanAscii(data, titleOff, 32), note = "PS1 ISO/BIN")
        }
        if (b0 == 0x00 && b1 == 'P'.code && b2 == 'B'.code && b3 == 'P'.code) {
            val isPs1Eboot = containsAscii(data, "PSISOIMG") || containsAscii(data, "PSTITLEIMG")
            return HeaderMatch(
                if (isPs1Eboot) ConsoleSystem.PS1 else ConsoleSystem.PSP,
                if (isPs1Eboot) 94 else 86,
                note = if (isPs1Eboot) "PS1 EBOOT PBP" else "PSP PBP",
            )
        }
        if (matchesAscii(data, 0, "MComprHD")) {
            return HeaderMatch(ConsoleSystem.PS1, 84, note = "CHD disc")
        }
        if (data.size >= 12 && b0 == 0x00 && (1..10).all { (data[it].toInt() and 0xFF) == 0xFF } &&
            (data[11].toInt() and 0xFF) == 0x00
        ) {
            return HeaderMatch(ConsoleSystem.PS1, 86, note = "CD-ROM image")
        }

        // 11. SNES (LoROM / HiROM internal header checksum complement check, with optional 512B copier header)
        val snesOffsets = intArrayOf(0x7FC0, 0x81C0, 0xFFC0)
        for (base in snesOffsets) {
            if (isValidSnesHeader(data, base)) {
                val title = readCleanAscii(data, base, 21)
                return HeaderMatch(ConsoleSystem.SNES, 94, title = title, note = "SNES ROM")
            }
        }

        return null
    }

    private fun isValidSnesHeader(data: ByteArray, base: Int): Boolean {
        if (data.size < base + 0x20) return false
        val complement = (data[base + 0x1C].toInt() and 0xFF) or
            ((data[base + 0x1D].toInt() and 0xFF) shl 8)
        val checksum = (data[base + 0x1E].toInt() and 0xFF) or
            ((data[base + 0x1F].toInt() and 0xFF) shl 8)
        if ((checksum xor complement) != 0xFFFF) return false
        if (checksum == 0 && complement == 0xFFFF) return false
        val mapMode = data[base + 0x15].toInt() and 0xEF
        return mapMode in setOf(0x20, 0x21, 0x23, 0x25, 0x00, 0x01)
    }

    private fun matchExtension(ext: String): ConsoleSystem? {
        if (ext.isEmpty()) return null
        return ConsoleSystem.entries.firstOrNull { ext in it.extensions }
    }

    private fun isZipMagic(file: File): Boolean {
        if (file.length() < 4) return false
        val b = ByteArray(4)
        FileInputStream(file).use { if (it.read(b) < 4) return false }
        return b[0] == 0x50.toByte() && b[1] == 0x4B.toByte() &&
            b[2] == 0x03.toByte() && b[3] == 0x04.toByte()
    }

    fun isSafeZipEntryName(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.startsWith("\\")) return false
        val parts = name.replace('\\', '/').split('/')
        return parts.none { it == ".." || it.contains('\u0000') }
    }

    private fun matchesBytes(data: ByteArray, offset: Int, target: ByteArray): Boolean {
        if (offset < 0 || data.size < offset + target.size) return false
        for (i in target.indices) {
            if (data[offset + i] != target[i]) return false
        }
        return true
    }

    private fun matchesAscii(data: ByteArray, offset: Int, text: String): Boolean {
        if (offset < 0 || data.size < offset + text.length) return false
        for (i in text.indices) {
            if (data[offset + i].toInt() != text[i].code) return false
        }
        return true
    }

    private fun containsAscii(data: ByteArray, text: String): Boolean {
        if (text.isEmpty() || data.size < text.length) return false
        val first = text[0].code.toByte()
        val limit = data.size - text.length
        for (i in 0..limit) {
            if (data[i] == first && matchesAscii(data, i, text)) return true
        }
        return false
    }

    private fun readCleanAscii(data: ByteArray, offset: Int, maxLen: Int): String? {
        if (offset < 0 || offset >= data.size) return null
        val end = minOf(data.size, offset + maxLen)
        val sb = StringBuilder()
        for (i in offset until end) {
            val c = data[i].toInt() and 0xFF
            if (c == 0) break
            if (c in 0x20..0x7E) sb.append(c.toChar())
        }
        val cleaned = sb.toString().trim().replace(Regex("\\s+"), " ")
        return cleaned.takeIf { it.length >= 2 }
    }

    private fun readFirstBytes(file: File, limit: Int): ByteArray {
        val toRead = minOf(file.length(), limit.toLong()).toInt().coerceAtLeast(0)
        val buf = ByteArray(toRead)
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < toRead) {
                val r = input.read(buf, offset, toRead - offset)
                if (r <= 0) break
                offset += r
            }
        }
        return buf
    }

    private fun readUpTo(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(limit, 8192))
        val buf = ByteArray(8192)
        var remaining = limit
        while (remaining > 0) {
            val r = input.read(buf, 0, minOf(buf.size, remaining))
            if (r <= 0) break
            out.write(buf, 0, r)
            remaining -= r
        }
        return out.toByteArray()
    }

    fun fastFileSha256Prefix(file: File, length: Int = 8): String {
        val size = file.length()
        if (size <= 16L * 1024L * 1024L) {
            return sha256Prefix(FileInputStream(file), length)
        }
        val md = MessageDigest.getInstance("SHA-256")
        md.update(size.toString().toByteArray(Charsets.UTF_8))
        val chunk = 4 * 1024 * 1024
        val buf = ByteArray(65_536)
        java.io.RandomAccessFile(file, "r").use { raf ->
            var rem = chunk
            while (rem > 0) {
                val r = raf.read(buf, 0, minOf(buf.size, rem))
                if (r <= 0) break
                md.update(buf, 0, r)
                rem -= r
            }
            raf.seek((size - chunk).coerceAtLeast(0L))
            rem = chunk
            while (rem > 0) {
                val r = raf.read(buf, 0, minOf(buf.size, rem))
                if (r <= 0) break
                md.update(buf, 0, r)
                rem -= r
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }.take(length)
    }

    fun sha256Prefix(input: InputStream, length: Int = 8): String {
        val md = MessageDigest.getInstance("SHA-256")
        input.use { stream ->
            val buf = ByteArray(16_384)
            while (true) {
                val r = stream.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }.take(length)
    }

    fun sanitizeTitleFromFileName(fileName: String): String {
        val base = fileName.substringAfterLast('/').substringBeforeLast('.')
        return base
            .replace(Regex("[\\[\\(][^\\]\\)]*[\\]\\)]"), " ")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { "My Game" }
            .take(30)
    }

    fun generatePackageId(title: String, shaPrefix: String): String {
        val slug = title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
        val safeSlug = when {
            slug.isEmpty() -> {
                val suffix = shaPrefix.lowercase(Locale.US).filter { it in 'a'..'z' || it in '0'..'9' }
                    .take(6).ifEmpty { "0001" }
                "game_$suffix"
            }
            slug.first().isDigit() -> "g_$slug"
            else -> slug
        }
        return "com.apkade.$safeSlug"
    }

    fun isValidPackageId(packageId: String): Boolean {
        if (packageId.length !in 5..100) return false
        val regex = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+$")
        return regex.matches(packageId)
    }

    fun isValidVersionName(versionName: String): Boolean {
        val trimmed = versionName.trim()
        return trimmed.isNotEmpty() && trimmed.length <= 24 && trimmed.none { it.isISOControl() }
    }

    private val PRIMARY_PRIORITY = mapOf(
        "m3u" to 1, "cue" to 2, "ccd" to 3, "toc" to 4, "chd" to 5,
        "pbp" to 6, "cso" to 7, "zso" to 8, "iso" to 9, "mdf" to 10,
        "cbn" to 11, "img" to 12, "bin" to 13,
    )

    fun pickPrimaryGameFile(files: List<SelectedGameFile>): SelectedGameFile? {
        if (files.isEmpty()) return null
        if (files.size == 1) return files.first()
        return files.minWithOrNull(
            compareBy<SelectedGameFile> {
                val ext = it.displayName.substringAfterLast('.', "").lowercase(Locale.US)
                PRIMARY_PRIORITY[ext] ?: 50
            }.thenByDescending { it.sizeBytes }
        )
    }

    fun validateDiscFiles(files: List<SelectedGameFile>): DiscValidationResult {
        val primary = pickPrimaryGameFile(files) ?: return DiscValidationResult(null)
        val byLowerName = files.associateBy {
            it.displayName.substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.US)
        }
        val missing = LinkedHashSet<String>()
        val optionalMissing = LinkedHashSet<String>()
        val unsafe = LinkedHashSet<String>()
        var referenced = 0
        val visited = HashSet<String>()

        fun inspectDescriptor(entry: SelectedGameFile) {
            val key = entry.localPath
            if (!visited.add(key)) return
            val ext = entry.displayName.substringAfterLast('.', "").lowercase(Locale.US)
            val file = File(entry.localPath)
            if (!file.isFile) return

            when (ext) {
                "cue" -> {
                    val text = readSmallText(file, 256 * 1024)
                    val regex = Regex("""(?im)^\s*FILE\s+(?:"([^"]+)"|(\S+))""")
                    for (m in regex.findAll(text)) {
                        val rawRef = (m.groupValues[1].ifEmpty { m.groupValues[2] }).trim()
                        if (rawRef.isEmpty()) continue
                        if (!isSafeSingleFileRef(rawRef)) {
                            unsafe += rawRef
                            continue
                        }
                        referenced++
                        val base = rawRef.substringAfterLast('/').substringAfterLast('\\')
                        if (base.lowercase(Locale.US) !in byLowerName) {
                            missing += base
                        }
                    }
                }
                "m3u" -> {
                    val text = readSmallText(file, 128 * 1024)
                    for (line in text.lineSequence()) {
                        val rawRef = line.trim()
                        if (rawRef.isEmpty() || rawRef.startsWith("#")) continue
                        if (!isSafeSingleFileRef(rawRef)) {
                            unsafe += rawRef
                            continue
                        }
                        referenced++
                        val base = rawRef.substringAfterLast('/').substringAfterLast('\\')
                        val matched = byLowerName[base.lowercase(Locale.US)]
                        if (matched == null) {
                            missing += base
                        } else if (base.lowercase(Locale.US).endsWith(".cue")) {
                            inspectDescriptor(matched)
                        }
                    }
                }
                "ccd" -> {
                    val stem = entry.displayName.substringBeforeLast('.')
                    val imgName = "$stem.img"
                    val subName = "$stem.sub"
                    referenced++
                    if (imgName.lowercase(Locale.US) !in byLowerName) {
                        missing += imgName
                    }
                    if (subName.lowercase(Locale.US) !in byLowerName) {
                        optionalMissing += subName
                    }
                }
                "mdf" -> {
                    val mdsName = "${entry.displayName.substringBeforeLast('.')}.mds"
                    if (mdsName.lowercase(Locale.US) !in byLowerName) {
                        optionalMissing += mdsName
                    }
                }
            }
        }

        inspectDescriptor(primary)
        // Also validate any additional .cue files supplied directly alongside .bin files
        if (primary.displayName.lowercase(Locale.US).endsWith(".m3u").not()) {
            files.filter { it.displayName.lowercase(Locale.US).endsWith(".cue") }.forEach(::inspectDescriptor)
        }

        return DiscValidationResult(
            primaryFile = primary,
            missingFiles = missing.toList(),
            optionalMissingFiles = optionalMissing.toList(),
            unsafeReferences = unsafe.toList(),
            referencedCount = referenced,
        )
    }

    private fun isSafeSingleFileRef(ref: String): Boolean {
        if (ref.isBlank() || ref.startsWith("/") || ref.startsWith("\\")) return false
        if (ref.length >= 2 && ref[1] == ':') return false
        val normalized = ref.replace('\\', '/')
        return normalized.split('/').none { it == ".." || it.contains('\u0000') }
    }

    private fun readSmallText(file: File, maxBytes: Int): String =
        readFirstBytes(file, maxBytes).toString(Charsets.UTF_8)
}
