package com.ahilya.studio.ttsengine

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class NpyFloatTensor(
    val shape: LongArray,
    val data: FloatArray,
)

/**
 * Lightweight NumPy `.npy` reader (v1.0/v2.0 little-endian float32) and binary cache
 * helper for pre-encoded Mimi speaker conditioning tensors `[1, T, 1024]`.
 */
object NpyFloatReader {
    private const val VOICE_CACHE_MAGIC = 0x41485643 // "AHVC"

    fun readFloat32Npy(file: File): NpyFloatTensor = readFloat32Npy(file.readBytes())

    fun readFloat32Npy(bytes: ByteArray): NpyFloatTensor {
        require(bytes.size >= 10) { "NPY buffer too small" }
        require(
            bytes[0] == 0x93.toByte() &&
                bytes[1] == 'N'.code.toByte() &&
                bytes[2] == 'U'.code.toByte() &&
                bytes[3] == 'M'.code.toByte() &&
                bytes[4] == 'P'.code.toByte() &&
                bytes[5] == 'Y'.code.toByte()
        ) { "Invalid NPY magic header" }

        val major = bytes[6].toInt() and 0xFF
        val headerLen: Int
        val headerStart: Int
        if (major == 1) {
            headerLen = ((bytes[8].toInt() and 0xFF) or ((bytes[9].toInt() and 0xFF) shl 8))
            headerStart = 10
        } else {
            headerLen = ByteBuffer.wrap(bytes, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
            headerStart = 12
        }
        val dataStart = headerStart + headerLen
        require(dataStart <= bytes.size) { "Corrupt NPY header length" }

        val headerStr = bytes.copyOfRange(headerStart, dataStart).toString(Charsets.US_ASCII)
        val shapeMatch = Regex("'shape':\\s*\\(([^)]*)\\)").find(headerStr)
            ?: throw IllegalArgumentException("Missing NPY shape in header: $headerStr")
        val dims = shapeMatch.groupValues[1]
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toLongArray()

        val numFloats = (bytes.size - dataStart) / 4
        val floats = FloatArray(numFloats)
        ByteBuffer.wrap(bytes, dataStart, numFloats * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asFloatBuffer()
            .get(floats)
        return NpyFloatTensor(shape = dims, data = floats)
    }

    fun writeVoiceCache(file: File, shape: LongArray, data: FloatArray) {
        file.parentFile?.mkdirs()
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeInt(VOICE_CACHE_MAGIC)
            out.writeInt(shape.size)
            for (d in shape) out.writeLong(d)
            out.writeInt(data.size)
            val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            bb.asFloatBuffer().put(data)
            out.write(bb.array())
        }
    }

    fun readVoiceCache(file: File): NpyFloatTensor? {
        if (!file.exists() || file.length() < 16L) return null
        return runCatching {
            DataInputStream(file.inputStream().buffered()).use { inp ->
                val magic = inp.readInt()
                if (magic != VOICE_CACHE_MAGIC) return@runCatching null
                val rank = inp.readInt()
                if (rank !in 1..8) return@runCatching null
                val shape = LongArray(rank) { inp.readLong() }
                val count = inp.readInt()
                val bytes = ByteArray(count * 4)
                inp.readFully(bytes)
                val floats = FloatArray(count)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
                NpyFloatTensor(shape = shape, data = floats)
            }
        }.getOrNull()
    }
}
