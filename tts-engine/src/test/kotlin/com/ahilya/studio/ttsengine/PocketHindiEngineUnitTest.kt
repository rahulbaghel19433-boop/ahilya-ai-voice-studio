package com.ahilya.studio.ttsengine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PocketHindiEngineUnitTest {

    @Test
    fun `text preparer removes punctuation and converts numbers and english to devanagari`() {
        val clauses = PocketHindiTextPreparer.splitToClauses(
            text = "नमस्ते दोस्तों, AHILYA AI Studio 2 में आपका स्वागत है।",
            sentenceGapMs = 350,
        )
        assertEquals(2, clauses.size)
        assertEquals("नमस्ते दोस्तों", clauses[0].devanagariText)
        assertTrue(clauses[1].devanagariText.contains("अहिल्या"))
        assertTrue(clauses[1].devanagariText.contains("ए आई"))
        assertTrue(clauses[1].devanagariText.contains("स्टूडियो"))
        assertTrue(clauses[1].devanagariText.contains("दो"))
    }

    @Test
    fun `npy float32 reader decodes shape and little endian floats`() {
        val header = "{'descr': '<f4', 'fortran_order': False, 'shape': (1, 1, 3), }          \n"
        val headerBytes = header.toByteArray(Charsets.US_ASCII)
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x93.toByte(), 'N'.code.toByte(), 'U'.code.toByte(), 'M'.code.toByte(), 'P'.code.toByte(), 'Y'.code.toByte()))
        out.write(byteArrayOf(1, 0))
        out.write(byteArrayOf((headerBytes.size and 0xFF).toByte(), ((headerBytes.size ushr 8) and 0xFF).toByte()))
        out.write(headerBytes)
        val bb = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        bb.putFloat(1.25f)
        bb.putFloat(-0.5f)
        bb.putFloat(3.75f)
        out.write(bb.array())

        val tensor = NpyFloatReader.readFloat32Npy(out.toByteArray())
        assertArrayEquals(longArrayOf(1L, 1L, 3L), tensor.shape)
        assertArrayEquals(floatArrayOf(1.25f, -0.5f, 3.75f), tensor.data, 1e-5f)
    }

    @Test
    fun `sentencepiece bpe tokenizer parses minimal proto and merges highest score pair`() {
        fun varint(v: Int): ByteArray {
            val b = ByteArrayOutputStream()
            var n = v
            while (true) {
                if ((n and 0x7F.inv()) == 0) {
                    b.write(n)
                    break
                }
                b.write((n and 0x7F) or 0x80)
                n = n ushr 7
            }
            return b.toByteArray()
        }

        fun pieceProto(text: String, score: Float, type: Int = 1): ByteArray {
            val sub = ByteArrayOutputStream()
            val tb = text.toByteArray(Charsets.UTF_8)
            sub.write((1 shl 3) or 2)
            sub.write(varint(tb.size))
            sub.write(tb)
            sub.write((2 shl 3) or 5)
            val fb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(score).array()
            sub.write(fb)
            sub.write((3 shl 3) or 0)
            sub.write(varint(type))
            val bytes = sub.toByteArray()
            val wrap = ByteArrayOutputStream()
            wrap.write((1 shl 3) or 2)
            wrap.write(varint(bytes.size))
            wrap.write(bytes)
            return wrap.toByteArray()
        }

        val proto = ByteArrayOutputStream().apply {
            write(pieceProto("<unk>", 0f, 2))
            write(pieceProto("\u2581ह", -1f))
            write(pieceProto("म", -2f))
            write(pieceProto("\u2581हम", -0.1f))
        }.toByteArray()

        val tokenizer = SentencePieceBpeTokenizer.fromBytes(proto)
        val ids = tokenizer.encode("हम")
        assertArrayEquals(longArrayOf(3L), ids)
    }
}
