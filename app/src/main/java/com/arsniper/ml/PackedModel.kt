package com.arsniper.ml

import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.InflaterInputStream

/**
 * A model file made small for the download ("SBP1", written by docs/tools/models/squeeze.py): the original .tflite, where every big
 * table of weights is kept as one byte per number, in blocks of 64 with one scale each. Here it becomes a normal .tflite again,
 * so the phone runs the same operations as before, on the same chip. 318 MB comes as 132 MB.
 */
object PackedModel {
    private const val BLOCK = 64

    /** unpacks [from] to [to]; throws if the file is damaged (the stream has its own checksum) */
    fun unpack(from: File, to: File, onProgress: (done: Long, total: Long) -> Unit = { _, _ -> }) {
        val tmp = File(to.path + ".tmp")
        from.inputStream().buffered(1 shl 16).use { raw ->
            val head = DataInputStream(raw)
            val magic = ByteArray(4).also { head.readFully(it) }
            check(String(magic, Charsets.US_ASCII) == "SBP1") { "not a packed model" }
            val total = head.readLong()
            head.readInt()
            head.readInt()
            val s = DataInputStream(InflaterInputStream(raw, java.util.zip.Inflater(), 1 shl 16).buffered(1 shl 16))
            var written = 0L
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    var plain = s.readLong()
                    val n = s.readInt()
                    val width = s.readInt()
                    while (plain > 0) {
                        val k = minOf(plain, buf.size.toLong()).toInt()
                        s.readFully(buf, 0, k)
                        out.write(buf, 0, k)
                        plain -= k
                        written += k
                    }
                    if (n == 0) break
                    check(width == 2 || width == 4) { "bad width" }
                    val blocks = (n + BLOCK - 1) / BLOCK
                    val scales = ByteArray(blocks * 2).also { s.readFully(it) }
                    val q = ByteArray(BLOCK)
                    val piece = ByteArray(BLOCK * width * 256)
                    var at = 0
                    for (b in 0 until blocks) {
                        val scale = halfToFloat((scales[b * 2].toInt() and 255) or ((scales[b * 2 + 1].toInt() and 255) shl 8))
                        val len = minOf(BLOCK, n - b * BLOCK)
                        s.readFully(q, 0, len)
                        for (i in 0 until len) {
                            val v = q[i] * scale
                            if (width == 2) {
                                val h = floatToHalf(v)
                                piece[at++] = h.toByte()
                                piece[at++] = (h shr 8).toByte()
                            } else {
                                val f = v.toRawBits()
                                piece[at++] = f.toByte()
                                piece[at++] = (f shr 8).toByte()
                                piece[at++] = (f shr 16).toByte()
                                piece[at++] = (f shr 24).toByte()
                            }
                        }
                        if (at == piece.size) { out.write(piece, 0, at); written += at; at = 0 }
                    }
                    if (at > 0) { out.write(piece, 0, at); written += at }
                    onProgress(written, total)
                }
            }
            check(written == total) { "packed model: $written of $total bytes" }
        }
        if (to.exists()) to.delete()
        check(tmp.renameTo(to)) { "could not save ${to.name}" }
    }

    fun halfToFloat(h: Int): Float {
        val sign = if (h and 0x8000 != 0) -1f else 1f
        val e = (h shr 10) and 31
        val m = h and 1023
        return when (e) {
            0 -> sign * m * 5.9604645E-8f
            31 -> if (m == 0) sign * Float.POSITIVE_INFINITY else Float.NaN
            else -> Float.fromBits(((h and 0x8000) shl 16) or ((e + 112) shl 23) or (m shl 13))
        }
    }

    /** nearest half number, ties to even (the same as numpy, which the quality check used) */
    fun floatToHalf(f: Float): Int {
        val bits = f.toRawBits()
        val sign = (bits ushr 16) and 0x8000
        val a = bits and 0x7fffffff
        if (a >= 0x47800000) return sign or if (a > 0x7f800000) 0x7e00 else 0x7c00
        if (a < 0x38800000) return sign or Math.rint(Float.fromBits(a) * 16777216.0).toInt()
        var h = ((a ushr 23) - 112 shl 10) or ((a ushr 13) and 1023)
        val rest = a and 0x1fff
        if (rest > 0x1000 || (rest == 0x1000 && (h and 1) == 1)) h++
        return sign or h
    }
}
