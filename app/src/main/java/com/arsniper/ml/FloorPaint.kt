package com.arsniper.ml

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * רצפה שסומנה ביד (כלי יוצר): המודל לא תמיד מזהה רצפה נוספת (במה, מנחת, מרפסת מוגבהת) או מזהה רצפה
 * במקום שאין. היוצר צובע במסך הסצנה איפה כן רצפה ואיפה לא, והסימון גובר על הזיהוי.
 * רשת ברזולוציית הניתוח: 0 = לפי הזיהוי, 1 = רצפה, 2 = לא רצפה.
 */
class FloorPaint(val width: Int, val height: Int, val cells: ByteArray = ByteArray(width * height)) {

    /** 0 = אין סימון, 1 = רצפה, 2 = לא רצפה, בנקודה (0..1 בתמונה) */
    fun at(nx: Float, ny: Float): Int {
        if (nx < 0f || nx >= 1f || ny < 0f || ny >= 1f) return NONE
        val x = (nx * width).toInt().coerceIn(0, width - 1)
        val y = (ny * height).toInt().coerceIn(0, height - 1)
        return cells[y * width + x].toInt()
    }

    /** צובע עיגול ברדיוס (חלק מגובה התמונה) סביב נקודה */
    fun paint(nx: Float, ny: Float, radius: Float, value: Int) {
        val cx = nx * width
        val cy = ny * height
        val r = radius * height
        val x0 = (cx - r).toInt().coerceAtLeast(0)
        val x1 = (cx + r).toInt().coerceAtMost(width - 1)
        val y0 = (cy - r).toInt().coerceAtLeast(0)
        val y1 = (cy + r).toInt().coerceAtMost(height - 1)
        val r2 = r * r
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x + 0.5f - cx
            val dy = y + 0.5f - cy
            if (dx * dx + dy * dy <= r2) cells[y * width + x] = value.toByte()
        }
    }

    fun isEmpty(): Boolean = cells.all { it.toInt() == NONE }

    fun clear() = cells.fill(0)

    /** הקובץ: "FLR1" + רוחב + גובה + תאים מכווצים */
    fun toBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(MAGIC)
        out.write(int(width)); out.write(int(height))
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(cells); deflater.finish()
        val buf = ByteArray(8192)
        while (!deflater.finished()) { val n = deflater.deflate(buf); out.write(buf, 0, n) }
        deflater.end()
        return out.toByteArray()
    }

    companion object {
        const val NONE = 0
        const val FLOOR = 1
        const val NOT_FLOOR = 2
        private val MAGIC = "FLR1".toByteArray()
        private const val PREFIX = "floorpaint"

        private fun int(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
        private fun readInt(b: ByteArray, o: Int) =
            ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

        fun fromBytes(bytes: ByteArray): FloorPaint? = try {
            if (bytes.size < 12 || !bytes.copyOfRange(0, 4).contentEquals(MAGIC)) null else {
                val w = readInt(bytes, 4)
                val h = readInt(bytes, 8)
                val cells = ByteArray(w * h)
                val inflater = Inflater()
                inflater.setInput(bytes, 12, bytes.size - 12)
                var done = 0
                while (done < cells.size && !inflater.finished()) {
                    val n = inflater.inflate(cells, done, cells.size - done)
                    if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                    done += n
                }
                inflater.end()
                FloorPaint(w, h, cells)
            }
        } catch (_: Exception) {
            null
        }

        fun file(dir: File, key: String): File = File(dir, "${PREFIX}_$key.bin")

        fun load(dir: File, key: String): FloorPaint? {
            val f = file(dir, key)
            return if (f.exists()) fromBytes(f.readBytes()) else null
        }

        fun save(dir: File, key: String, paint: FloorPaint) {
            val f = file(dir, key)
            if (paint.isEmpty()) f.delete() else f.writeBytes(paint.toBytes())
        }

        /** טקסט להעתקה (כדי להכניס את הסימון לשלב באפליקציה): שם התמונה ושורת base64 */
        fun exportText(name: String, paint: FloorPaint): String =
            "SNAPBOO FLOOR $name\n" + android.util.Base64.encodeToString(paint.toBytes(), android.util.Base64.NO_WRAP)
    }
}
