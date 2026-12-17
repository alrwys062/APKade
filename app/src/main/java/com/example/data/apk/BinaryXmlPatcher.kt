package com.example.data.apk

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Spec-compliant Android Binary XML (AXML) string pool rewriter and
 * resources.arsc package-name patcher.
 */
object BinaryXmlPatcher {
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_XML_TYPE = 0x0003
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val ATTR_RES_VERSION_CODE = 0x0101021B
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11
    private const val SORTED_FLAG = 1 shl 0
    private const val UTF8_FLAG = 1 shl 8

    const val TEMPLATE_PACKAGE = "com.apkade.template.player"
    const val TEMPLATE_LABEL_PLACEHOLDER = "__APKADE_GAME_TITLE__"
    const val TEMPLATE_VERSION_NAME_PLACEHOLDER = "__APKADE_VER_NAME__"

    fun patchManifest(
        axmlBytes: ByteArray,
        newPackageName: String,
        newAppLabel: String,
        oldPackageName: String = TEMPLATE_PACKAGE,
        labelPlaceholder: String = TEMPLATE_LABEL_PLACEHOLDER,
        newVersionName: String? = null,
        newVersionCode: Int? = null,
        versionNamePlaceholder: String = TEMPLATE_VERSION_NAME_PLACEHOLDER,
    ): ByteArray {
        require(axmlBytes.size >= 16) { "Invalid binary AndroidManifest.xml (too small)" }
        val buf = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        val rootType = buf.getShort(0).toInt() and 0xFFFF
        val rootHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        require(rootType == RES_XML_TYPE && rootHeaderSize == 8) {
            "Expected RES_XML_TYPE (0x0003), got 0x${rootType.toString(16)}"
        }

        val spOffset = rootHeaderSize
        val spType = buf.getShort(spOffset).toInt() and 0xFFFF
        val spHeaderSize = buf.getShort(spOffset + 2).toInt() and 0xFFFF
        val spChunkSize = buf.getInt(spOffset + 4)
        require(spType == RES_STRING_POOL_TYPE && spHeaderSize == 28) {
            "Expected RES_STRING_POOL_TYPE (0x0001) at offset $spOffset"
        }
        require(spOffset + spChunkSize <= axmlBytes.size) {
            "String pool chunk exceeds manifest size"
        }

        val stringCount = buf.getInt(spOffset + 8)
        val styleCount = buf.getInt(spOffset + 12)
        val flags = buf.getInt(spOffset + 16)
        val stringsStart = buf.getInt(spOffset + 20)
        val stylesStart = buf.getInt(spOffset + 24)
        val isUtf8 = (flags and UTF8_FLAG) != 0

        val offsetsBase = spOffset + spHeaderSize
        val stringDataBase = spOffset + stringsStart

        val strings = ArrayList<String>(stringCount)
        for (i in 0 until stringCount) {
            val relOffset = buf.getInt(offsetsBase + i * 4)
            val absOffset = stringDataBase + relOffset
            val raw = if (isUtf8) readUtf8String(axmlBytes, absOffset) else readUtf16String(axmlBytes, absOffset)
            strings += transformString(
                value = raw,
                oldPackage = oldPackageName,
                newPackage = newPackageName,
                labelPlaceholder = labelPlaceholder,
                newLabel = newAppLabel,
                versionNamePlaceholder = versionNamePlaceholder,
                newVersionName = newVersionName,
            )
        }

        // Preserve raw styles bytes unchanged if present
        val stylesBytes = if (styleCount > 0 && stylesStart > 0 && stylesStart < spChunkSize) {
            axmlBytes.copyOfRange(spOffset + stylesStart, spOffset + spChunkSize)
        } else {
            ByteArray(0)
        }
        val styleOffsetsBytes = if (styleCount > 0) {
            axmlBytes.copyOfRange(offsetsBase + stringCount * 4, offsetsBase + (stringCount + styleCount) * 4)
        } else {
            ByteArray(0)
        }

        // Encode updated string pool data in UTF-8 or UTF-16LE matching original encoding
        val newStringData = ByteArrayOutputStream()
        val newStringOffsets = IntArray(stringCount)
        for (i in 0 until stringCount) {
            newStringOffsets[i] = newStringData.size()
            if (isUtf8) {
                writeUtf8String(newStringData, strings[i])
            } else {
                writeUtf16String(newStringData, strings[i])
            }
        }
        while (newStringData.size() % 4 != 0) {
            newStringData.write(0)
        }
        val encodedStrings = newStringData.toByteArray()

        val newStringsStart = 28 + stringCount * 4 + styleCount * 4
        val newStylesStart = if (styleCount > 0 && stylesBytes.isNotEmpty()) {
            newStringsStart + encodedStrings.size
        } else {
            0
        }
        val newSpChunkSize = newStringsStart + encodedStrings.size + stylesBytes.size
        val newFlags = flags and SORTED_FLAG.inv()

        val remainder = axmlBytes.copyOfRange(spOffset + spChunkSize, axmlBytes.size)
        if (newVersionCode != null && newVersionCode >= 1) {
            patchVersionCodeInRemainder(remainder, strings, newVersionCode)
        }
        val newTotalSize = 8 + newSpChunkSize + remainder.size

        val out = ByteBuffer.allocate(newTotalSize).order(ByteOrder.LITTLE_ENDIAN)
        // Outer RES_XML_TYPE header
        out.putShort(RES_XML_TYPE.toShort())
        out.putShort(8)
        out.putInt(newTotalSize)

        // String pool header
        out.putShort(RES_STRING_POOL_TYPE.toShort())
        out.putShort(28)
        out.putInt(newSpChunkSize)
        out.putInt(stringCount)
        out.putInt(styleCount)
        out.putInt(newFlags)
        out.putInt(newStringsStart)
        out.putInt(newStylesStart)

        for (off in newStringOffsets) {
            out.putInt(off)
        }
        out.put(styleOffsetsBytes)
        out.put(encodedStrings)
        out.put(stylesBytes)
        out.put(remainder)
        return out.array()
    }

    /**
     * Extracts all strings from a binary AXML string pool (used for verification and tests).
     */
    fun readStringPool(axmlBytes: ByteArray): List<String> {
        val buf = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        val spOffset = buf.getShort(2).toInt() and 0xFFFF
        val spHeaderSize = buf.getShort(spOffset + 2).toInt() and 0xFFFF
        val stringCount = buf.getInt(spOffset + 8)
        val flags = buf.getInt(spOffset + 16)
        val stringsStart = buf.getInt(spOffset + 20)
        val isUtf8 = (flags and UTF8_FLAG) != 0
        val offsetsBase = spOffset + spHeaderSize
        val dataBase = spOffset + stringsStart
        return List(stringCount) { i ->
            val abs = dataBase + buf.getInt(offsetsBase + i * 4)
            if (isUtf8) readUtf8String(axmlBytes, abs) else readUtf16String(axmlBytes, abs)
        }
    }

    /**
     * Patches the fixed 256-byte UTF-16LE ResTable_package.name field inside resources.arsc in place
     * so Android's AssetManager2 sees the updated application package name without shifting offsets.
     */
    fun patchResourcesArscPackageName(
        arscBytes: ByteArray,
        newPackageName: String,
        oldPackageName: String = TEMPLATE_PACKAGE,
    ): ByteArray {
        if (arscBytes.size < 12 || newPackageName.length > 127) return arscBytes
        val copy = arscBytes.copyOf()
        val buf = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
        val rootType = buf.getShort(0).toInt() and 0xFFFF
        val rootHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        if (rootType != RES_TABLE_TYPE) return copy

        var pos = rootHeaderSize
        while (pos + 8 <= copy.size) {
            val type = buf.getShort(pos).toInt() and 0xFFFF
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > copy.size) break
            if (type == RES_TABLE_PACKAGE_TYPE && pos + 12 + 256 <= copy.size) {
                val nameOffset = pos + 12
                val current = readFixedUtf16(copy, nameOffset, 128)
                if (current == oldPackageName || current == "com.apkade.player") {
                    for (i in 0 until 256) copy[nameOffset + i] = 0
                    val encoded = newPackageName.toByteArray(StandardCharsets.UTF_16LE)
                    System.arraycopy(encoded, 0, copy, nameOffset, minOf(encoded.size, 254))
                }
            }
            pos += chunkSize
        }
        return copy
    }

    private fun patchVersionCodeInRemainder(
        remainder: ByteArray,
        strings: List<String>,
        newVersionCode: Int,
    ) {
        val buf = ByteBuffer.wrap(remainder).order(ByteOrder.LITTLE_ENDIAN)
        var versionCodeIdx = strings.indexOf("versionCode")
        val manifestIdx = strings.indexOf("manifest")
        var pos = 0
        while (pos + 8 <= remainder.size) {
            val type = buf.getShort(pos).toInt() and 0xFFFF
            val headerSize = buf.getShort(pos + 2).toInt() and 0xFFFF
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize < 8 || pos + chunkSize > remainder.size) break
            when (type) {
                RES_XML_RESOURCE_MAP_TYPE -> {
                    val count = (chunkSize - headerSize) / 4
                    for (i in 0 until count) {
                        val resId = buf.getInt(pos + headerSize + i * 4)
                        if (resId == ATTR_RES_VERSION_CODE) {
                            versionCodeIdx = i
                            break
                        }
                    }
                }
                RES_XML_START_ELEMENT_TYPE -> {
                    if (versionCodeIdx >= 0 && pos + headerSize + 20 <= remainder.size) {
                        val elemNameIdx = buf.getInt(pos + headerSize + 4)
                        if (manifestIdx < 0 || elemNameIdx == manifestIdx) {
                            val attrStart = buf.getShort(pos + headerSize + 8).toInt() and 0xFFFF
                            val attrSize = buf.getShort(pos + headerSize + 10).toInt() and 0xFFFF
                            val attrCount = buf.getShort(pos + headerSize + 12).toInt() and 0xFFFF
                            if (attrSize >= 20) {
                                var attrPos = pos + headerSize + attrStart
                                for (i in 0 until attrCount) {
                                    if (attrPos + 20 > pos + chunkSize) break
                                    val attrNameIdx = buf.getInt(attrPos + 4)
                                    val dataType = remainder[attrPos + 15].toInt() and 0xFF
                                    if (attrNameIdx == versionCodeIdx &&
                                        (dataType == TYPE_INT_DEC || dataType == TYPE_INT_HEX)
                                    ) {
                                        buf.putInt(attrPos + 16, newVersionCode)
                                        return
                                    }
                                    attrPos += attrSize
                                }
                            }
                            if (elemNameIdx == manifestIdx) return
                        }
                    }
                }
            }
            pos += chunkSize
        }
    }

    private fun transformString(
        value: String,
        oldPackage: String,
        newPackage: String,
        labelPlaceholder: String,
        newLabel: String,
        versionNamePlaceholder: String,
        newVersionName: String?,
    ): String {
        val cleanVer = newVersionName?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            value == labelPlaceholder -> newLabel
            cleanVer != null && value == versionNamePlaceholder -> cleanVer
            value == oldPackage -> newPackage
            value.startsWith("$oldPackage.") -> newPackage + value.removePrefix(oldPackage)
            value.contains(labelPlaceholder) -> value.replace(labelPlaceholder, newLabel)
            cleanVer != null && value.contains(versionNamePlaceholder) ->
                value.replace(versionNamePlaceholder, cleanVer)
            else -> value
        }
    }

    private fun readUtf8String(data: ByteArray, offset: Int): String {
        var pos = offset
        // Skip UTF-16 char length
        val firstCharLen = data[pos++].toInt() and 0xFF
        if ((firstCharLen and 0x80) != 0) pos++
        // Read UTF-8 byte length
        var byteLen = data[pos++].toInt() and 0xFF
        if ((byteLen and 0x80) != 0) {
            byteLen = ((byteLen and 0x7F) shl 8) or (data[pos++].toInt() and 0xFF)
        }
        return String(data, pos, byteLen, StandardCharsets.UTF_8)
    }

    private fun writeUtf8String(out: ByteArrayOutputStream, value: String) {
        val utf16Len = value.length
        val utf8Bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeUtf8Length(out, utf16Len)
        writeUtf8Length(out, utf8Bytes.size)
        out.write(utf8Bytes)
        out.write(0) // null terminator
    }

    private fun writeUtf8Length(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7F) {
            out.write(((len shr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len and 0x7F)
        }
    }

    private fun readUtf16String(data: ByteArray, offset: Int): String {
        var pos = offset
        val lo = data[pos++].toInt() and 0xFF
        val hi = data[pos++].toInt() and 0xFF
        var charLen = lo or (hi shl 8)
        if ((charLen and 0x8000) != 0) {
            val lo2 = data[pos++].toInt() and 0xFF
            val hi2 = data[pos++].toInt() and 0xFF
            charLen = ((charLen and 0x7FFF) shl 16) or lo2 or (hi2 shl 8)
        }
        return String(data, pos, charLen * 2, StandardCharsets.UTF_16LE)
    }

    private fun writeUtf16String(out: ByteArrayOutputStream, value: String) {
        val len = value.length
        if (len > 0x7FFF) {
            val high = ((len shr 16) and 0x7FFF) or 0x8000
            val low = len and 0xFFFF
            out.write(high and 0xFF)
            out.write((high shr 8) and 0xFF)
            out.write(low and 0xFF)
            out.write((low shr 8) and 0xFF)
        } else {
            out.write(len and 0xFF)
            out.write((len shr 8) and 0xFF)
        }
        out.write(value.toByteArray(StandardCharsets.UTF_16LE))
        out.write(0)
        out.write(0) // UTF-16 null terminator
    }

    private fun readFixedUtf16(data: ByteArray, offset: Int, maxChars: Int): String {
        val sb = StringBuilder()
        for (i in 0 until maxChars) {
            val lo = data[offset + i * 2].toInt() and 0xFF
            val hi = data[offset + i * 2 + 1].toInt() and 0xFF
            val ch = (hi shl 8) or lo
            if (ch == 0) break
            sb.append(ch.toChar())
        }
        return sb.toString()
    }
}
