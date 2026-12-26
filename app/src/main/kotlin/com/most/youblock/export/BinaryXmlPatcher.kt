package com.most.youblock.export

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Патчит скомпилированный AndroidManifest.xml (бинарный AXML) шаблона плеера :player:
 * - меняет package на пакет проекта,
 * - задаёт android:label на название проекта,
 * - переназначает permission/authorities с пакета шаблона (если появятся),
 * - отключает debuggable (если включён).
 */
object BinaryXmlPatcher {

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103

    private const val UTF8_FLAG = 1 shl 8
    private const val SORTED_FLAG = 1

    private const val TYPE_STRING = 0x03
    private const val TYPE_INT_BOOLEAN = 0x12

    private const val PLAYER_PACKAGE = "com.most.youblock.player"

    fun patchManifest(axmlBytes: ByteArray, newPackage: String, newAppName: String): ByteArray {
        val src = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        val xmlType = src.short.toInt() and 0xFFFF
        val xmlHeaderSize = src.short.toInt() and 0xFFFF
        val xmlTotalSize = src.int
        require(xmlType == RES_XML_TYPE && xmlHeaderSize >= 8 && xmlTotalSize <= axmlBytes.size) {
            "Некорректный формат бинарного AndroidManifest.xml"
        }

        val spOffset = xmlHeaderSize
        val spType = src.getShort(spOffset).toInt() and 0xFFFF
        val spHeaderSize = src.getShort(spOffset + 2).toInt() and 0xFFFF
        val spSize = src.getInt(spOffset + 4)
        require(spType == RES_STRING_POOL_TYPE) { "Отсутствует строковый пул в AndroidManifest.xml" }

        val stringCount = src.getInt(spOffset + 8)
        val styleCount = src.getInt(spOffset + 12)
        val flags = src.getInt(spOffset + 16)
        val stringsStart = src.getInt(spOffset + 20)
        val stylesStart = src.getInt(spOffset + 24)
        val isUtf8 = (flags and UTF8_FLAG) != 0

        val strings = ArrayList<String>(stringCount + 8)
        val offsetsBase = spOffset + spHeaderSize
        val stringsDataBase = spOffset + stringsStart
        for (i in 0 until stringCount) {
            val strRelOff = src.getInt(offsetsBase + i * 4)
            strings.add(readPoolString(axmlBytes, stringsDataBase + strRelOff, isUtf8))
        }

        val stylesBytes: ByteArray = if (styleCount > 0 && stylesStart > 0) {
            axmlBytes.copyOfRange(spOffset + stylesStart, spOffset + spSize)
        } else {
            ByteArray(0)
        }
        val styleOffsetsBytes: ByteArray = if (styleCount > 0) {
            val start = offsetsBase + stringCount * 4
            axmlBytes.copyOfRange(start, start + styleCount * 4)
        } else {
            ByteArray(0)
        }

        val appendedMap = HashMap<String, Int>()
        fun appendString(value: String): Int {
            appendedMap[value]?.let { return it }
            val existing = strings.indexOf(value)
            if (existing >= 0) {
                appendedMap[value] = existing
                return existing
            }
            val idx = strings.size
            strings.add(value)
            appendedMap[value] = idx
            return idx
        }

        val newPkgIdx = appendString(newPackage)
        val newLabelIdx = appendString(newAppName)

        val tailStart = spOffset + spSize
        val tailBytes = axmlBytes.copyOfRange(tailStart, xmlTotalSize)
        val tail = ByteBuffer.wrap(tailBytes).order(ByteOrder.LITTLE_ENDIAN)

        val elementStack = ArrayList<String>()
        var pos = 0
        while (pos + 8 <= tailBytes.size) {
            val chunkType = tail.getShort(pos).toInt() and 0xFFFF
            val chunkSize = tail.getInt(pos + 4)
            if (chunkSize < 8 || pos + chunkSize > tailBytes.size) break

            when (chunkType) {
                RES_XML_RESOURCE_MAP_TYPE -> Unit
                RES_XML_START_ELEMENT_TYPE -> {
                    val elemNameIdx = tail.getInt(pos + 20)
                    val elemName = if (elemNameIdx in strings.indices) strings[elemNameIdx] else ""
                    val attrStart = tail.getShort(pos + 24).toInt() and 0xFFFF
                    val attrSize = tail.getShort(pos + 26).toInt() and 0xFFFF
                    val attrCount = tail.getShort(pos + 28).toInt() and 0xFFFF
                    elementStack.add(elemName)

                    if (attrSize >= 20) {
                        for (i in 0 until attrCount) {
                            val aOff = pos + 16 + attrStart + i * attrSize
                            val aNameIdx = tail.getInt(aOff + 4)
                            val aName = if (aNameIdx in strings.indices) strings[aNameIdx] else ""
                            val aRaw = tail.getInt(aOff + 8)
                            val aDataType = tail.get(aOff + 15).toInt() and 0xFF
                            val aData = tail.getInt(aOff + 16)
                            val strIdx = if (aDataType == TYPE_STRING) aData else aRaw
                            val curStr = if (strIdx in strings.indices) strings[strIdx] else null

                            when {
                                elemName == "manifest" && aName == "package" -> {
                                    writeStringAttr(tail, aOff, newPkgIdx)
                                }
                                (elemName == "application" || elemName == "activity") && aName == "label" -> {
                                    writeStringAttr(tail, aOff, newLabelIdx)
                                }
                                elemName == "application" && aName == "debuggable" -> {
                                    writeBoolAttr(tail, aOff, false)
                                }
                                (elemName == "permission" || elemName == "uses-permission") &&
                                    aName == "name" && curStr != null && curStr.startsWith("$PLAYER_PACKAGE.") -> {
                                    val rewritten = "$newPackage." + curStr.removePrefix("$PLAYER_PACKAGE.")
                                    writeStringAttr(tail, aOff, appendString(rewritten))
                                }
                                elemName == "provider" && aName == "authorities" && curStr != null -> {
                                    val parts = curStr.split(";").map { part ->
                                        if (part.startsWith("$PLAYER_PACKAGE.")) {
                                            "$newPackage." + part.removePrefix("$PLAYER_PACKAGE.")
                                        } else {
                                            part
                                        }
                                    }
                                    val rewritten = parts.joinToString(";")
                                    if (rewritten != curStr) {
                                        writeStringAttr(tail, aOff, appendString(rewritten))
                                    }
                                }
                            }
                        }
                    }
                }
                RES_XML_END_ELEMENT_TYPE -> {
                    if (elementStack.isNotEmpty()) elementStack.removeAt(elementStack.lastIndex)
                }
            }
            pos += chunkSize
        }

        val newFlags = flags and SORTED_FLAG.inv()
        val newStringPool = buildStringPool(strings, isUtf8, newFlags, styleCount, styleOffsetsBytes, stylesBytes)

        val totalSize = xmlHeaderSize + newStringPool.size + tailBytes.size
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put(axmlBytes, 0, xmlHeaderSize)
        out.putInt(4, totalSize)
        out.put(newStringPool)
        out.put(tailBytes)
        return out.array()
    }

    private fun writeStringAttr(buf: ByteBuffer, attrOff: Int, strIdx: Int) {
        buf.putInt(attrOff + 8, strIdx)
        buf.putShort(attrOff + 12, 8.toShort())
        buf.put(attrOff + 14, 0.toByte())
        buf.put(attrOff + 15, TYPE_STRING.toByte())
        buf.putInt(attrOff + 16, strIdx)
    }

    private fun writeBoolAttr(buf: ByteBuffer, attrOff: Int, value: Boolean) {
        buf.putInt(attrOff + 8, -1)
        buf.putShort(attrOff + 12, 8.toShort())
        buf.put(attrOff + 14, 0.toByte())
        buf.put(attrOff + 15, TYPE_INT_BOOLEAN.toByte())
        buf.putInt(attrOff + 16, if (value) -1 else 0)
    }

    private fun readPoolString(data: ByteArray, offset: Int, isUtf8: Boolean): String {
        return if (isUtf8) {
            var p = offset
            if ((data[p].toInt() and 0x80) != 0) p += 2 else p += 1
            val byteLen = if ((data[p].toInt() and 0x80) != 0) {
                val len = ((data[p].toInt() and 0x7F) shl 8) or (data[p + 1].toInt() and 0xFF)
                p += 2
                len
            } else {
                val len = data[p].toInt() and 0x7F
                p += 1
                len
            }
            String(data, p, byteLen, StandardCharsets.UTF_8)
        } else {
            val first = (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
            var p = offset + 2
            val charLen = if ((first and 0x8000) != 0) {
                val second = (data[p].toInt() and 0xFF) or ((data[p + 1].toInt() and 0xFF) shl 8)
                p += 2
                ((first and 0x7FFF) shl 16) or second
            } else {
                first
            }
            String(data, p, charLen * 2, StandardCharsets.UTF_16LE)
        }
    }

    private fun buildStringPool(
        strings: List<String>,
        isUtf8: Boolean,
        flags: Int,
        styleCount: Int,
        styleOffsets: ByteArray,
        stylesData: ByteArray
    ): ByteArray {
        val headerSize = 28
        val newOffsets = IntArray(strings.size)
        val stringsBuf = ByteArrayOutputStream()

        for ((i, s) in strings.withIndex()) {
            newOffsets[i] = stringsBuf.size()
            if (isUtf8) {
                val utf8 = s.toByteArray(StandardCharsets.UTF_8)
                writeUtf8Length(stringsBuf, s.length)
                writeUtf8Length(stringsBuf, utf8.size)
                stringsBuf.write(utf8)
                stringsBuf.write(0)
            } else {
                val utf16 = s.toByteArray(StandardCharsets.UTF_16LE)
                writeUtf16Length(stringsBuf, s.length)
                stringsBuf.write(utf16)
                stringsBuf.write(0)
                stringsBuf.write(0)
            }
        }

        while (stringsBuf.size() % 4 != 0) {
            stringsBuf.write(0)
        }
        val stringsBytes = stringsBuf.toByteArray()

        val offsetsSize = newOffsets.size * 4 + styleOffsets.size
        val stringsStart = headerSize + offsetsSize
        val stylesStart = if (styleCount > 0 && stylesData.isNotEmpty()) stringsStart + stringsBytes.size else 0
        var chunkSize = stringsStart + stringsBytes.size + stylesData.size
        val chunkPad = (4 - (chunkSize % 4)) % 4
        chunkSize += chunkPad

        val out = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_STRING_POOL_TYPE.toShort())
        out.putShort(headerSize.toShort())
        out.putInt(chunkSize)
        out.putInt(strings.size)
        out.putInt(styleCount)
        out.putInt(flags)
        out.putInt(stringsStart)
        out.putInt(stylesStart)
        for (off in newOffsets) out.putInt(off)
        if (styleOffsets.isNotEmpty()) out.put(styleOffsets)
        out.put(stringsBytes)
        if (stylesData.isNotEmpty()) out.put(stylesData)
        repeat(chunkPad) { out.put(0) }
        return out.array()
    }

    private fun writeUtf8Length(out: ByteArrayOutputStream, len: Int) {
        if (len >= 0x80) {
            out.write(((len shr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len)
        }
    }

    private fun writeUtf16Length(out: ByteArrayOutputStream, len: Int) {
        if (len >= 0x8000) {
            val hi = ((len shr 16) and 0x7FFF) or 0x8000
            val lo = len and 0xFFFF
            out.write(hi and 0xFF)
            out.write((hi shr 8) and 0xFF)
            out.write(lo and 0xFF)
            out.write((lo shr 8) and 0xFF)
        } else {
            out.write(len and 0xFF)
            out.write((len shr 8) and 0xFF)
        }
    }
}
