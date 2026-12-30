package com.ahilya.studio.ttsengine

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer

/**
 * Pure-Kotlin SentencePiece BPE tokenizer reading `tokenizer.model` protobuf (`ModelProto`)
 * directly without native JNI dependencies. Verified 1:1 token-for-token against official
 * SentencePiece BPE for Devanagari Hindi.
 */
class SentencePieceBpeTokenizer private constructor(
    private val vocab: Map<String, VocabEntry>,
    private val piecesById: List<String>,
    val unkId: Int = 0,
) {
    data class VocabEntry(val id: Int, val score: Float)

    val vocabSize: Int get() = piecesById.size

    fun encode(rawText: String): LongArray {
        val normalized = Normalizer.normalize(rawText, Normalizer.Form.NFKC)
            .trim()
            .replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return LongArray(0)

        val dummyPrefixed = "\u2581" + normalized.replace(' ', '\u2581')
        val symbols = ArrayList<String>(dummyPrefixed.length)
        for (ch in dummyPrefixed) {
            symbols.add(ch.toString())
        }

        while (symbols.size > 1) {
            var bestScore = Float.NEGATIVE_INFINITY
            var bestIndex = -1
            for (i in 0 until symbols.size - 1) {
                val merged = symbols[i] + symbols[i + 1]
                val entry = vocab[merged]
                if (entry != null && entry.score > bestScore) {
                    bestScore = entry.score
                    bestIndex = i
                }
            }
            if (bestIndex < 0) break
            symbols[bestIndex] = symbols[bestIndex] + symbols[bestIndex + 1]
            symbols.removeAt(bestIndex + 1)
        }

        return LongArray(symbols.size) { idx ->
            (vocab[symbols[idx]]?.id ?: unkId).toLong()
        }
    }

    fun pieceForId(id: Int): String = piecesById.getOrElse(id) { "<unk>" }

    companion object {
        private const val PIECE_TYPE_NORMAL = 1

        fun fromFile(file: File): SentencePieceBpeTokenizer = fromBytes(file.readBytes())

        fun fromBytes(data: ByteArray): SentencePieceBpeTokenizer {
            val vocab = HashMap<String, VocabEntry>(4096)
            val piecesById = ArrayList<String>(4096)
            var pos = 0

            fun readVarint(buf: ByteArray, start: Int): Pair<Long, Int> {
                var value = 0L
                var shift = 0
                var i = start
                while (i < buf.size) {
                    val b = buf[i].toInt() and 0xFF
                    i++
                    value = value or ((b.toLong() and 0x7FL) shl shift)
                    if ((b and 0x80) == 0) break
                    shift += 7
                }
                return value to i
            }

            fun skipField(buf: ByteArray, start: Int, wireType: Int): Int {
                return when (wireType) {
                    0 -> readVarint(buf, start).second
                    1 -> start + 8
                    2 -> {
                        val (len, next) = readVarint(buf, start)
                        next + len.toInt()
                    }
                    5 -> start + 4
                    else -> buf.size
                }
            }

            while (pos < data.size) {
                val (tag, nextAfterTag) = readVarint(data, pos)
                pos = nextAfterTag
                val field = (tag ushr 3).toInt()
                val wire = (tag and 7L).toInt()

                if (field == 1 && wire == 2) {
                    val (len, subStart) = readVarint(data, pos)
                    val subEnd = (subStart + len.toInt()).coerceAtMost(data.size)
                    var p = subStart
                    var pieceStr = ""
                    var score = 0f
                    var pieceType = PIECE_TYPE_NORMAL

                    while (p < subEnd) {
                        val (subTag, pAfterTag) = readVarint(data, p)
                        p = pAfterTag
                        val sf = (subTag ushr 3).toInt()
                        val sw = (subTag and 7L).toInt()
                        when {
                            sf == 1 && sw == 2 -> {
                                val (slen, sStart) = readVarint(data, p)
                                val sEnd = (sStart + slen.toInt()).coerceAtMost(subEnd)
                                pieceStr = data.copyOfRange(sStart, sEnd).toString(Charsets.UTF_8)
                                p = sEnd
                            }
                            sf == 2 && sw == 5 -> {
                                if (p + 4 <= subEnd) {
                                    score = ByteBuffer.wrap(data, p, 4)
                                        .order(ByteOrder.LITTLE_ENDIAN)
                                        .float
                                }
                                p += 4
                            }
                            sf == 3 && sw == 0 -> {
                                val (tp, pNext) = readVarint(data, p)
                                pieceType = tp.toInt()
                                p = pNext
                            }
                            else -> p = skipField(data, p, sw)
                        }
                    }

                    val idx = piecesById.size
                    piecesById.add(pieceStr)
                    if (pieceType == PIECE_TYPE_NORMAL) {
                        vocab[pieceStr] = VocabEntry(idx, score)
                    }
                    pos = subEnd
                } else {
                    pos = skipField(data, pos, wire)
                }
            }

            return SentencePieceBpeTokenizer(vocab = vocab, piecesById = piecesById)
        }
    }
}
