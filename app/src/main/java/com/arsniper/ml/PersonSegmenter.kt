package com.arsniper.ml

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.litert.CompiledModel
import kotlin.math.exp
import kotlin.math.min

/**
 * מזהה אנשים בתמונה (DeepLab-v3), על המעבד הרגיל.
 * המודל עובד ברזולוציה נמוכה (257x257), ולכן מריצים אותו גם על כל התמונה
 * וגם על חלקים חופפים בשני גדלים, כדי לתפוס גם אנשים קטנים ורחוקים.
 *
 * The model is run directly. It used to go through the MediaPipe library, which spent about 0.25 s on every part of the photo around a
 * model that needs 0.014 s (measured with docs/tools/models/people_speed.py, the same probabilities): 13-15 s for a photo on a Galaxy A54.
 * משתמשים בהסתברות "אדם" של כל פיקסל, מגדילים אותה באינטרפולציה חלקה, ולוקחים את המקסימום מכל המעברים.
 * בסוף נמחקים כתמים קטנים ורחוקים מהאנשים (זיהוי שגוי, כמו נעל); אפשר להוסיף אותם בחזרה עם ADD.
 */
class PersonSegmenter(private val context: Context) {

    private var seen: FloatArray? = null
    private var seenW = 0
    private var seenH = 0
    private var seenK = 1

    /**
     * Only what is surely a person, for the removal that nobody checks: an area that is big enough and that the model is very sure
     * about in a good part of it. Small or doubtful marks (a chair, a blanket) stay in the photo; EDIT PHOTO is there for the rest.
     */
    fun clearPeople(mask: PersonMask): PersonMask {
        val p = seen ?: return mask
        val n = seenW * seenH
        val label = IntArray(n)
        val queue = IntArray(n)
        val good = ArrayList<Boolean>().apply { add(false) }
        for (i in 0 until n) {
            if (p[i] < PERSON_THRESHOLD || label[i] != 0) continue
            val id = good.size
            var head = 0
            var tail = 0
            var sure = 0
            queue[tail++] = i
            label[i] = id
            while (head < tail) {
                val c = queue[head++]
                if (p[c] >= SURE) sure++
                val x = c % seenW
                for (d in intArrayOf(if (x > 0) c - 1 else -1, if (x < seenW - 1) c + 1 else -1, c - seenW, c + seenW)) {
                    if (d < 0 || d >= n || label[d] != 0 || p[d] < PERSON_THRESHOLD) continue
                    label[d] = id
                    queue[tail++] = d
                }
            }
            good.add(tail >= n * CLEAR_AREA && sure >= tail * (if (tail < n * SMALL_AREA) CLEAR_SHARE_SMALL else CLEAR_SHARE))
        }
        val out = BooleanArray(mask.data.size)
        for (y in 0 until mask.height) for (x in 0 until mask.width) {
            val i = y * mask.width + x
            if (!mask.data[i]) continue
            val cx = (x / seenK).coerceAtMost(seenW - 1)
            val cy = (y / seenK).coerceAtMost(seenH - 1)
            // the edge of the mask can fall on a neighbour cell
            out[i] = good[label[cy * seenW + cx]] || (cx > 0 && good[label[cy * seenW + cx - 1]]) || (cx < seenW - 1 && good[label[cy * seenW + cx + 1]]) ||
                (cy > 0 && good[label[(cy - 1) * seenW + cx]]) || (cy < seenH - 1 && good[label[(cy + 1) * seenW + cx]])
        }
        return PersonMask(mask.width, mask.height, out)
    }

    private val model = CompiledModel.create(context.assets, MODEL_PATH, MlSpeed.cpu(), MlSpeed.env)
    private val inputs = try { model.createInputBuffers() } catch (e: Throwable) { model.close(); throw e }
    private val outputs = try { model.createOutputBuffers() } catch (e: Throwable) { inputs.forEach { it.close() }; model.close(); throw e }
    private val pixels = IntArray(SIDE * SIDE)
    private val input = FloatArray(SIDE * SIDE * 3)
    private val person = FloatArray(SIDE * SIDE)

    /** the probability of "person" for every point of the 257x257 picture, in [person] */
    private fun run(feed: Bitmap) {
        val small = if (feed.width == SIDE && feed.height == SIDE) feed else Bitmap.createScaledBitmap(feed, SIDE, SIDE, true)
        small.getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE)
        if (small !== feed) small.recycle()
        for (i in pixels.indices) {
            val c = pixels[i]
            input[3 * i] = ((c shr 16) and 0xFF) / 127.5f - 1f
            input[3 * i + 1] = ((c shr 8) and 0xFF) / 127.5f - 1f
            input[3 * i + 2] = (c and 0xFF) / 127.5f - 1f
        }
        inputs[0].writeFloat(input)
        model.run(inputs, outputs)
        val out = outputs[0].readFloat()
        for (i in person.indices) {
            val at = i * CLASSES
            val mine = out[at + PERSON_CLASS]
            var best = mine
            for (c in 0 until CLASSES) if (out[at + c] > best) best = out[at + c]
            person[i] = if (best - mine > 9f) 0f else {
                var sum = 0f
                for (c in 0 until CLASSES) sum += exp(out[at + c] - mine)
                1f / sum
            }
        }
    }

    /** [only] = the caller uses the answer just where this is true (left, top, side): parts of the photo outside it are not looked at */
    fun detectPeople(source: Bitmap, only: ((Int, Int, Int) -> Boolean)? = null): PersonMask {
        val width = source.width
        val height = source.height

        // רשת הסתברויות ברזולוציה מופחתת (עד כ-1024 בצלע הארוכה), כדי לא לבזבז זיכרון
        val k = ((maxOf(width, height) + WORK_SIDE - 1) / WORK_SIDE).coerceAtLeast(1)
        val ww = (width + k - 1) / k
        val wh = (height + k - 1) / k
        val probability = FloatArray(ww * wh)

        // מעבר על כל התמונה
        mergeTile(source, 0, 0, width, height, probability, ww, wh, k)

        // מעברים על חלקים ריבועיים חופפים, בכמה גדלים
        for (fraction in TILE_FRACTIONS) {
            val side = (minOf(width, height) * fraction).toInt().coerceAtLeast(64)
            val stride = (side * STRIDE_FRACTION).toInt().coerceAtLeast(1)

            var y = 0
            while (true) {
                val tileTop = minOf(y, height - side)
                var x = 0
                while (true) {
                    val tileLeft = minOf(x, width - side)
                    if (only == null || only(tileLeft, tileTop, side)) mergeTile(source, tileLeft, tileTop, side, side, probability, ww, wh, k)
                    if (x + side >= width) break
                    x += stride
                }
                if (y + side >= height) break
                y += stride
            }
        }

        seen = probability; seenW = ww; seenH = wh; seenK = k
        // כתמים קטנים ורחוקים מהאנשים (למשל נעל על הרצפה) הם בדרך כלל זיהוי שגוי: מוחקים אותם
        return PersonRefiner.dropStray(PersonMask(width, height, threshold(probability, ww, wh, k, width, height)))
    }

    fun close() {
        (inputs + outputs).forEach { try { it.close() } catch (_: Throwable) { } }
        model.close()
    }

    /** מריץ זיהוי על חלק מהתמונה ומעדכן את ההסתברות הכללית (מקסימום) */
    private fun mergeTile(
        source: Bitmap,
        left: Int,
        top: Int,
        tileWidth: Int,
        tileHeight: Int,
        probability: FloatArray,
        ww: Int,
        wh: Int,
        k: Int
    ) {
        val tile = Bitmap.createBitmap(source, left, top, tileWidth, tileHeight)
        // in two steps (first to 513): one big step would skip most of the pixels of a large photo
        val longest = maxOf(tileWidth, tileHeight)
        val feed = if (longest > FEED_SIDE) {
            val f = FEED_SIDE.toFloat() / longest
            Bitmap.createScaledBitmap(
                tile,
                (tileWidth * f).toInt().coerceAtLeast(1),
                (tileHeight * f).toInt().coerceAtLeast(1),
                true
            )
        } else {
            tile
        }
        try {
            run(feed)
            val mw = SIDE
            val mh = SIDE

            // תאי הרשת שנופלים בתוך החלק
            val wx0 = (left + k - 1) / k
            val wy0 = (top + k - 1) / k
            val wx1 = min(ww - 1, (left + tileWidth - 1) / k)
            val wy1 = min(wh - 1, (top + tileHeight - 1) / k)
            for (wy in wy0..wy1) {
                val v = ((wy * k + k / 2f - top) / tileHeight * mh - 0.5f).coerceIn(0f, mh - 1f)
                val v0 = v.toInt()
                val v1 = min(mh - 1, v0 + 1)
                val fv = v - v0
                for (wx in wx0..wx1) {
                    val u = ((wx * k + k / 2f - left) / tileWidth * mw - 0.5f).coerceIn(0f, mw - 1f)
                    val u0 = u.toInt()
                    val u1 = min(mw - 1, u0 + 1)
                    val fu = u - u0
                    val above = person[v0 * mw + u0] * (1f - fu) + person[v0 * mw + u1] * fu
                    val below = person[v1 * mw + u0] * (1f - fu) + person[v1 * mw + u1] * fu
                    val value = above * (1f - fv) + below * fv
                    val index = wy * ww + wx
                    if (value > probability[index]) probability[index] = value
                }
            }
        } finally {
            if (feed !== tile) feed.recycle()
            if (tile !== source) tile.recycle()
        }
    }

    /** מגדיל את ההסתברות לרזולוציית התמונה באינטרפולציה לינארית; אדם = מעל הסף */
    private fun threshold(
        probability: FloatArray,
        ww: Int,
        wh: Int,
        k: Int,
        width: Int,
        height: Int
    ): BooleanArray {
        val out = BooleanArray(width * height)
        for (y in 0 until height) {
            val fy = ((y + 0.5f) / k - 0.5f).coerceIn(0f, wh - 1f)
            val y0 = fy.toInt()
            val y1 = min(wh - 1, y0 + 1)
            val wy = fy - y0
            for (x in 0 until width) {
                val fx = ((x + 0.5f) / k - 0.5f).coerceIn(0f, ww - 1f)
                val x0 = fx.toInt()
                val x1 = min(ww - 1, x0 + 1)
                val wx = fx - x0
                val top = probability[y0 * ww + x0] * (1f - wx) + probability[y0 * ww + x1] * wx
                val bottom = probability[y1 * ww + x0] * (1f - wx) + probability[y1 * ww + x1] * wx
                out[y * width + x] = top * (1f - wy) + bottom * wy >= PERSON_THRESHOLD
            }
        }
        return out
    }

    companion object {
        private const val MODEL_PATH = "deeplab_v3.tflite"
        private const val SIDE = 257
        private const val CLASSES = 21

        /** the first step of making a part smaller, before the 257 of the model */
        private const val FEED_SIDE = 513

        /** מספר הקטגוריה "אדם" במודל DeepLab-v3 (תיוג PASCAL VOC) */
        private const val PERSON_CLASS = 15

        /** גודל החלקים, כחלק מהצלע הקצרה של התמונה */
        private val TILE_FRACTIONS = floatArrayOf(0.6f, 0.3f)

        /** מרחק בין חלקים סמוכים, כחלק מגודל החלק (נמוך = יותר חפיפה) */
        private const val STRIDE_FRACTION = 0.7f

        /** הצלע הארוכה של רשת ההסתברויות */
        private const val WORK_SIDE = 1024

        /** מעל הסתברות זו הפיקסל נחשב אדם */
        private const val PERSON_THRESHOLD = 0.5f

        /** [clearPeople]: at least this part of the photo, and this part of the area above [SURE] */
        private const val CLEAR_AREA = 0.0025f
        private const val CLEAR_SHARE = 0.35f

        /** a small area has to be surer: a red chair and a pot reached 0.5 and 0.53, a real person from 0.55 up (docs/tools/models/people.py) */
        private const val SMALL_AREA = 0.02f
        private const val CLEAR_SHARE_SMALL = 0.54f
        private const val SURE = 0.9f
    }
}
