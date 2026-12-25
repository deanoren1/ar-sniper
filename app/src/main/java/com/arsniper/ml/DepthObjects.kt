package com.arsniper.ml

import com.arsniper.game.spots.HidingSpot
import com.arsniper.game.spots.HidingSpotFinder
import com.arsniper.game.spots.MaskTools
import com.arsniper.game.spots.SpotKind
import kotlin.math.abs
import kotlin.math.ln

/**
 * מוצא עצמים עומדים לפי העומק, בשביל עצמים ש-SAM פספס לגמרי או חתך לחלקים.
 * הרעיון: עצם = אזור רציף שהעומק בתוכו כמעט קבוע, הוא עומד על הרצפה באותו עומק, ומעבר לצדדים ולראש שלו
 * העומק קופץ אחורה. חותכים את התמונה בכמה ספי מדרגת עומק, נותנים ציון לכל אזור, ושומרים את הטובים.
 * Kotlin טהור, בלי תלות ב-Android.
 */
object DepthObjects {

    /** ספי מדרגת העומק (בלוגריתם, על פני 2 תאים) שבהם חותכים אזורים */
    private val CUTS = floatArrayOf(0.03f, 0.045f, 0.07f, 0.12f)

    private const val MIN_AREA = 0.0025f
    private const val MAX_AREA = 0.12f

    /** כמה תאים מחזירים לאזור מסביב אחרי החיתוך (הקצה של העומק מרוח על כמה תאים) */
    private const val GROW = 5

    /** תא שסומן רצפה אבל בולט מעל מישור הרצפה לפחות כך (חלק מגובה התמונה) יכול להיות עצם */
    private const val ABOVE_FLOOR = 0.05f

    /** רוחב התפר לכל צד, בתאים */
    private const val SEAM = 2f

    /** מדרגה בתפר עד גודל כזה היא הבדל בקנה המידה, ולא חותכת עצם */
    private const val SEAM_STEP = 0.3f

    /** מדרגת עומק שנחשבת קפיצה אחורה */
    private const val STEP = 0.113f

    private val WALK = listOf("road", "sidewalk", "floor", "earth", "path", "grass", "field", "sand", "dirt track", "land", "runway", "rug", "water", "stairs", "stairway", "step")
    private val BACK = listOf("wall", "ceiling", "building", "sky", "house", "skyscraper", "windowpane", "curtain", "mirror", "mountain", "hill", "sea", "river", "lake")

    private fun table(names: List<String>): BooleanArray {
        val out = BooleanArray(256)
        for (n in names) { val i = Ade20kClasses.NAMES.indexOf(n); if (i in 0..255) out[i] = true }
        return out
    }

    private val walk: BooleanArray by lazy { table(WALK) }
    private val back: BooleanArray by lazy { table(BACK) }

    /** אזור מועמד, עם כל המדידות שלו */
    class Candidate(
        val x: Int, val y: Int, val w: Int, val h: Int, val mask: BooleanArray, val count: Int,
        val cut: Int, val area: Float,
        /** חלק קצות הצד שמעבר להם העומק קופץ אחורה, לכל צד בנפרד (-1 = אין מה למדוד) */
        val left: Float, val right: Float, val top: Float,
        /** חלק העמודות שמתחתיהן רצפה, וחלק שמתחתיהן רצפה באותו עומק */
        val floor: Float, val foot: Float,
        /** פיזור העומק בתוך האזור (עשירון עליון פחות תחתון, בלוגריתם) */
        val spread: Float,
        /** כמה מהקצה שלו צמוד לתפר בין חלקי הניתוח */
        val seam: Float,
        /** שטח חלקי המלבן שמולא בשורות ובעמודות: צורה נקייה קרובה ל-1 */
        val solid: Float,
        /** חלק הקצות שבהם משהו קרוב יותר מסתיר את האזור */
        val hidden: Float,
        /** כמה הוא מתרומם מעל מישור הרצפה: עצם עומד קרוב ל-1, כתם על הרצפה קרוב ל-0 */
        val rise: Float,
        /** השטח מתוך הקמור שלו: אזור שהוא חיבור של כמה דברים או כתם מפותל רחוק מ-1 */
        val hull: Float,
        /** כמו הצדדים והראש, אבל גם מעבר לסוג אחר (ארגז ליד צמח באותו עומק) נחשב קצה */
        val named: Float,
        /** חלק התאים מהסוג הנפוץ ביותר: חיבור של כמה עצמים שונים נמוך */
        val pure: Float,
        val backShare: Float, val walkShare: Float, val label: Int, val depth: Float
    ) {
        val sides: Float get() = when { left < 0f -> right; right < 0f -> left; else -> (left + right) / 2 }
        val worst: Float get() = when { left < 0f -> right; right < 0f -> left; else -> minOf(left, right) }
    }

    /** לוגריתם העומק, בלי "מסרק" (בין שני חלקי ניתוח עמודות ושורות מתחלפות לסירוגין) */
    private fun logDepth(a: SceneAnalysis): FloatArray {
        val w = a.width
        val h = a.height
        val q = FloatArray(w * h) { val d = a.depth[it]; if (d.isFinite() && d > 0.05f) ln(d.coerceAtMost(80f)) else ln(80f) }
        for (pass in 0..1) {
            val step = if (pass == 0) 1 else w
            val src = q.copyOf()
            for (y in 0 until h) for (x in 0 until w) {
                if (if (pass == 0) x < 1 || x >= w - 1 else y < 1 || y >= h - 1) continue
                val i = y * w + x
                val p = src[i - step]
                val n = src[i + step]
                val mid = (p + n) / 2
                if (abs(src[i] - mid) > 1.2f * abs(p - n) && abs(src[i] - mid) > 0.01f) q[i] = (src[i] + mid) / 2
            }
        }
        return q
    }

    /**
     * קווי התפר בין חלקי הניתוח. SceneSegmenter חותך ריבועים בגודל 0.75 מהצד הקצר, בצעד של 0.8 ריבוע, והאחרון
     * צמוד לקצה. בכל חלק קנה המידה של העומק קצת אחר, ולכן לאורך התפר יש מדרגה ישרה שאינה קצה של עצם
     */
    private fun seams(length: Int, shortSide: Int): BooleanArray {
        val side = minOf(length.toFloat(), shortSide * 0.75f)
        val near = BooleanArray(length)
        var start = 0f
        while (start + side < length - 0.5f) {
            val next = minOf(start + side * 0.8f, length - side)
            val at = (start + next + side) / 2
            for (x in 0 until length) if (abs(x + 0.5f - at) <= SEAM) near[x] = true
            start = next
        }
        return near
    }

    /**
     * כמה כל תא גבוה מעל הרצפה, כחלק מגובה התמונה: מתאימים מישור (1/עומק לינארי בתמונה) לתאי הרצפה,
     * ורואים באיזו שורה הרצפה הייתה באותו עומק
     */
    private fun aboveFloor(a: SceneAnalysis, q: FloatArray): FloatArray? {
        val w = a.width
        val h = a.height
        var p = doubleArrayOf(0.0, 0.0, 0.0)
        for (round in 0 until 6) {
            val m = Array(3) { DoubleArray(4) }
            var n = 0
            for (y in h / 4 until h step 3) for (x in 1 until w step 4) {
                val i = y * w + x
                if (!walk[a.labelIndex(i)]) continue
                val v = kotlin.math.exp(-q[i]).toDouble()
                val fx = x.toDouble() / w
                val fy = y.toDouble() / h
                var k = 1.0
                if (round > 0) {
                    val e = (v - p[0] * fx - p[1] * fy - p[2]) / (p[1] * 0.04)
                    k = 1.0 / (1.0 + e * e)
                }
                val r = doubleArrayOf(fx, fy, 1.0, v)
                for (s in 0..2) for (t in 0..3) m[s][t] += k * r[s] * r[t]
                n++
            }
            if (n < 200) return null
            for (c in 0..2) {
                if (abs(m[c][c]) < 1e-9) return null
                for (r in 0..2) if (r != c) { val f = m[r][c] / m[c][c]; for (t in c..3) m[r][t] -= f * m[c][t] }
            }
            p = DoubleArray(3) { m[it][3] / m[it][it] }
            if (p[1] < 1e-3) return null
        }
        return FloatArray(w * h) {
            val v = kotlin.math.exp(-q[it])
            (((v - p[0] * (it % w) / w - p[2]) / p[1]) - (it / w).toDouble() / h).toFloat()
        }
    }

    fun candidates(a: SceneAnalysis): List<Candidate> {
        val w = a.width
        val h = a.height
        val n = w * h
        val q = logDepth(a)
        val above = aboveFloor(a, q)
        val floor = BooleanArray(n) { walk[a.labelIndex(it)] && (above == null || above[it] < ABOVE_FLOOR) }
        val seamX = seams(w, minOf(w, h))
        val seamY = seams(h, minOf(w, h))
        val grad = FloatArray(n)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            var gx = abs(q[if (x < w - 1) i + 1 else i] - q[if (x > 0) i - 1 else i])
            var gy = abs(q[if (y < h - 1) i + w else i] - q[if (y > 0) i - w else i])
            if (seamX[x] && gx < SEAM_STEP) gx = 0f
            if (seamY[y] && gy < SEAM_STEP) gy = 0f
            grad[i] = maxOf(gx, gy)
        }
        val out = ArrayList<Candidate>()
        val done = HashSet<Long>()
        val queue = IntArray(n)
        val value = FloatArray(n)
        val stamp = IntArray(n)
        for (family in 0..2) for ((c, cut) in CUTS.withIndex()) {
            java.util.Arrays.fill(stamp, 0)
            // 0 = פנוי, -1 = לא שייך לשום עצם
            for (i in 0 until n) if (floor[i] || (family == 1 && back[a.labelIndex(i)])) stamp[i] = -1
            var id = 0
            var end = 0
            for (s in 0 until n) {
                if (stamp[s] != 0 || grad[s] >= cut) continue
                id++
                var head = end
                queue[end++] = s
                stamp[s] = id
                while (head < end) {
                    val i = queue[head++]
                    value[i] = q[i]
                    val x = i % w
                    for (k in 0..3) {
                        val j = when (k) { 0 -> if (x > 0) i - 1 else -1; 1 -> if (x < w - 1) i + 1 else -1; 2 -> i - w; else -> i + w }
                        if (j < 0 || j >= n || stamp[j] != 0 || grad[j] >= cut || (family == 2 && a.labelIndex(j) != a.labelIndex(i))) continue
                        stamp[j] = id
                        queue[end++] = j
                    }
                }
            }
            // מחזירים לכל אזור את רצועת הקצה שלו, עד אמצע מדרגת העומק
            var head = 0
            for (round in 0 until GROW) {
                val stop = end
                while (head < stop) {
                    val i = queue[head++]
                    val x = i % w
                    for (k in 0..3) {
                        val j = when (k) { 0 -> if (x > 0) i - 1 else -1; 1 -> if (x < w - 1) i + 1 else -1; 2 -> i - w; else -> i + w }
                        if (j < 0 || j >= n || stamp[j] != 0) continue
                        if (abs(q[j] - value[i]) > 0.10f || (family == 2 && a.labelIndex(j) != a.labelIndex(i))) continue
                        stamp[j] = stamp[i]
                        value[j] = value[i]
                        queue[end++] = j
                    }
                }
            }
            val box = Array(id + 1) { intArrayOf(w, h, -1, -1, 0) }
            for (i in 0 until n) {
                val s = stamp[i]
                if (s <= 0) continue
                val b = box[s]
                val x = i % w
                val y = i / w
                if (x < b[0]) b[0] = x
                if (y < b[1]) b[1] = y
                if (x > b[2]) b[2] = x
                if (y > b[3]) b[3] = y
                b[4]++
            }
            for (s in 1..id) {
                val b = box[s]
                if (b[4] < n * MIN_AREA || b[4] > n * MAX_AREA * 1.2f) continue
                val bw = b[2] - b[0] + 1
                val bh = b[3] - b[1] + 1
                val raw = BooleanArray(bw * bh) { stamp[(b[1] + it / bw) * w + b[0] + it % bw] == s }
                // אותו אזור בדיוק כבר נמדד בסף קודם, או שרובו לא מעל רצפה: חוסכים את הניקוי היקר
                if (!done.add(((b[0] * 1000L + b[1]) * 1000L + b[2]) * 1000000L + b[3] * 1000L + b[4] % 1000)) continue
                if (!nearFloor(raw, floor, b[0], b[1], bw, bh, w, h)) continue
                measure(a, q, floor, above, seamX, seamY, raw, b[0], b[1], bw, bh, c + family * 10)?.let { out.add(it) }
            }
        }
        return out
    }

    /** בדיקה זולה לפני הניקוי: לפחות לשליש מהעמודות יש רצפה קרוב מתחת */
    private fun nearFloor(raw: BooleanArray, floor: BooleanArray, x0: Int, y0: Int, bw: Int, bh: Int, w: Int, h: Int): Boolean {
        val reach = maxOf(6, h / 30) + 3
        var cols = 0
        var ok = 0
        for (lx in 0 until bw) {
            var last = bh - 1
            while (last >= 0 && !raw[last * bw + lx]) last--
            if (last < 0) continue
            cols++
            for (d in 1..reach) {
                val y = y0 + last + d
                if (y >= h || floor[y * w + x0 + lx]) { ok++; break }
            }
        }
        return ok * 3 >= cols
    }

    /** מנקה את המסכה, משאיר את החלק הגדול, ומודד אותו */
    private fun measure(
        a: SceneAnalysis, q: FloatArray, floor: BooleanArray, above: FloatArray?, seamX: BooleanArray, seamY: BooleanArray,
        raw: BooleanArray, x0: Int, y0: Int, bw: Int, bh: Int, cut: Int
    ): Candidate? {
        val w = a.width
        val h = a.height
        // ריפוד: כדי שהניקוי לא ידביק את העצם לשולי המלבן
        val pad = 4
        val pw = bw + 2 * pad
        val ph = bh + 2 * pad
        var m = BooleanArray(pw * ph)
        for (y in 0 until bh) System.arraycopy(raw, y * bw, m, (y + pad) * pw + pad, bw)
        m = MaskTools.close(m, pw, ph, 2)
        m = MaskTools.fillHoles(m, pw, ph, bw * bh / 5)
        m = MaskTools.open(m, pw, ph, 3)
        m = largest(m, pw, ph) ?: return null
        for (y in 0 until ph) for (x in 0 until pw) {
            val gx = x0 + x - pad
            val gy = y0 + y - pad
            if (gx !in 0 until w || gy !in 0 until h || (floor[gy * w + gx] && !(y in pad until bh + pad && x in pad until bw + pad && raw[(y - pad) * bw + x - pad]))) m[y * pw + x] = false
        }
        var minX = pw
        var maxX = -1
        var minY = ph
        var maxY = -1
        var count = 0
        for (y in 0 until ph) for (x in 0 until pw) if (m[y * pw + x]) {
            count++
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        if (count < w * h * MIN_AREA || count > w * h * MAX_AREA) return null
        val mw = maxX - minX + 1
        val mh = maxY - minY + 1
        val reach = maxOf(6, h / 30)
        val room = minOf(reach, h - (y0 + minY - pad + mh)).coerceAtLeast(0)
        val mask = BooleanArray(mw * (mh + room)) { it / mw < mh && m[(minY + it / mw) * pw + minX + it % mw] }
        val cx = x0 + minX - pad
        val cy = y0 + minY - pad

        val out = 5
        val own = IntArray(256)
        for (i in mask.indices) if (mask[i]) own[a.labelIndex((cy + i / mw) * w + cx + i % mw)]++
        val main = own.indices.maxByOrNull { own[it] } ?: 0
        val thing = !back[main] && !walk[main]
        var named = 0
        var nameSeen = 0
        val jump = IntArray(3)
        val seen = IntArray(3)
        var hidden = 0
        var edges = 0
        var seam = 0
        var filledRows = 0
        for (ly in 0 until mh) {
            var first = -1
            var last = -1
            for (lx in 0 until mw) if (mask[ly * mw + lx]) { if (first < 0) first = lx; last = lx }
            if (first < 0) continue
            filledRows += last - first + 1
            for (s in 0..1) {
                val dir = if (s == 0) -1 else 1
                val e = cx + (if (s == 0) first else last)
                val inX = (e - dir * minOf(3, (last - first) / 2)).coerceIn(0, w - 1)
                val outX = e + dir * out
                if (outX !in 0 until w) continue
                val d = q[(cy + ly) * w + outX] - q[(cy + ly) * w + inX]
                edges++
                nameSeen++
                if (d > STEP || (thing && a.labelIndex((cy + ly) * w + outX) != main)) named++
                if (seamX[e.coerceIn(0, w - 1)] || seamX[inX] || seamX[outX]) { seam++; continue }
                if (d < -0.09f) { hidden++; continue }
                seen[s]++
                if (d > STEP) jump[s]++
            }
        }
        var onFloor = 0
        var foot = 0
        var cols = 0
        var filledCols = 0
        var added = 0
        var up = 0f
        var full = 0f
        for (lx in 0 until mw) {
            var first = -1
            var last = -1
            for (ly in 0 until mh) if (mask[ly * mw + lx]) { if (first < 0) first = ly; last = ly }
            if (first < 0) continue
            cols++
            filledCols += last - first + 1
            if (above != null) for (ly in first..last) { up += above[(cy + ly) * w + cx + lx].coerceIn(-0.5f, 1f); full += (last - ly).toFloat() / h }
            val gx = cx + lx
            val topIn = q[(cy + minOf(first + 3, last)) * w + gx]
            val ty = cy + first - out
            if (ty >= 0) {
                val d = q[ty * w + gx] - topIn
                nameSeen++
                if (d > STEP || (thing && a.labelIndex(ty * w + gx) != main)) named++
                if (seamY[cy + first] || seamY[ty]) seam++ else if (d < -0.09f) hidden++ else { seen[2]++; if (d > STEP) jump[2]++ }
                edges++
            }
            val by = cy + last
            if (by >= h - 3) { onFloor++; foot++; continue }
            for (d in 1..reach) {
                if (by + d >= h) break
                val i = (by + d) * w + gx
                if (!floor[i]) continue
                onFloor++
                val below = q[i]
                val base = q[(cy + maxOf(first, last - 4)) * w + gx]
                if (abs(below - base) < 0.18f) {
                    foot++
                    // הרצועה שבין המסכה לרצפה היא בסיס העצם (עומק מרוח): משלימים אותה
                    if (last + d <= mh + room) for (k in 1 until d) if (!mask[(last + k) * mw + lx]) { mask[(last + k) * mw + lx] = true; added++ }
                }
                break
            }
        }
        if (added > 0) {
            // השלמה של עמודה בודדת נראית כמו שן של מסרק: משאירים רק השלמות רחבות
            val smooth = MaskTools.open(mask, mw, mh + room, 2)
            for (i in mask.indices) if (mask[i] && !smooth[i] && !(i / mw < mh && m[(minY + i / mw) * pw + minX + i % mw])) mask[i] = false
        }
        val total = mask.count { it }
        var th = mh + room
        while (th > mh && (0 until mw).none { mask[(th - 1) * mw + it] }) th--
        val counts = IntArray(256)
        val depths = FloatArray(total)
        var k = 0
        for (i in mask.indices) if (mask[i]) {
            val g = (cy + i / mw) * w + cx + i % mw
            counts[a.labelIndex(g)]++
            depths[k++] = q[g]
        }
        depths.sort()
        var label = 0
        var nBack = 0
        var nWalk = 0
        for (i in 0..255) { if (counts[i] > counts[label]) label = i; if (back[i]) nBack += counts[i]; if (walk[i]) nWalk += counts[i] }
        fun part(i: Int, min: Int) = if (seen[i] < min) -1f else jump[i].toFloat() / seen[i]
        return Candidate(
            cx, cy, mw, th, mask.copyOf(mw * th), total, cut, total.toFloat() / (w * h),
            part(0, mh / 4), part(1, mh / 4), part(2, mw / 4),
            onFloor.toFloat() / cols, foot.toFloat() / cols,
            depths[total * 9 / 10] - depths[total / 10],
            if (edges == 0) 0f else seam.toFloat() / edges,
            count * 2f / (filledRows + filledCols),
            if (edges == 0) 1f else hidden.toFloat() / edges,
            if (full <= 0f) 1f else up / full,
            minOf(1f, total / hullArea(mask, mw, th)),
            if (nameSeen == 0) 0f else named.toFloat() / nameSeen,
            own[main].toFloat() / count,
            nBack.toFloat() / total, nWalk.toFloat() / total, label, kotlin.math.exp(depths[total / 2])
        )
    }

    /** שטח הקמור של המסכה (לפי קצות השורות) */
    private fun hullArea(mask: BooleanArray, w: Int, h: Int): Float {
        // שרשרת אחת לכל צד: הקצה השמאלי נמתח שמאלה והימני ימינה
        fun chain(sign: Int): FloatArray {
            val px = IntArray(h)
            val py = IntArray(h)
            var n = 0
            for (y in 0 until h) {
                var e = Int.MIN_VALUE
                for (x in 0 until w) if (mask[y * w + x]) e = maxOf(e, x * sign)
                if (e == Int.MIN_VALUE) continue
                while (n >= 2 && (px[n - 1] - px[n - 2]) * (y - py[n - 2]) <= (e - px[n - 2]) * (py[n - 1] - py[n - 2])) n--
                px[n] = e
                py[n++] = y
            }
            val out = FloatArray(h) { Float.NaN }
            for (k in 0 until n - 1) for (y in py[k]..py[k + 1]) out[y] = px[k] + (px[k + 1] - px[k]).toFloat() * (y - py[k]) / (py[k + 1] - py[k])
            if (n == 1) out[py[0]] = px[0].toFloat()
            return out
        }
        val right = chain(1)
        val left = chain(-1)
        var area = 0f
        for (y in 0 until h) if (!right[y].isNaN()) area += right[y] + left[y] + 1
        return maxOf(1f, area)
    }

    /** רק החלק הרציף הגדול ביותר */
    private fun largest(m: BooleanArray, w: Int, h: Int): BooleanArray? {
        val seen = IntArray(m.size)
        val queue = IntArray(m.size)
        var best = 0
        var bestSize = 0
        var id = 0
        for (s in m.indices) {
            if (!m[s] || seen[s] != 0) continue
            id++
            var head = 0
            var end = 0
            queue[end++] = s
            seen[s] = id
            while (head < end) {
                val i = queue[head++]
                val x = i % w
                for (k in 0..3) {
                    val j = when (k) { 0 -> if (x > 0) i - 1 else -1; 1 -> if (x < w - 1) i + 1 else -1; 2 -> i - w; else -> i + w }
                    if (j < 0 || j >= m.size || !m[j] || seen[j] != 0) continue
                    seen[j] = id
                    queue[end++] = j
                }
            }
            if (end > bestSize) { bestSize = end; best = id }
        }
        if (best == 0) return null
        return BooleanArray(m.size) { seen[it] == best }
    }

    /** כמה המועמד נראה כמו עצם: הצדדים והראש שלו קופצים אחורה, והצורה שלו מלאה */
    private fun proof(c: Candidate): Float {
        if (c.left < 0f && c.right < 0f) return -1f
        val worst = if (c.left < 0f || c.right < 0f) c.sides * 0.8f else c.worst
        return 0.5f * c.sides + 0.2f * worst + 0.3f * maxOf(0f, c.top)
    }

    /** ציון לבחירה בין מועמדים חופפים, או null אם זה לא עצם נקי (כויל לפי צפייה במועמדים על 90 שלבים) */
    private fun score(c: Candidate): Float? {
        val e = proof(c)
        if (e < 0f || c.label == person) return null
        val strength = e + 0.4f * (c.hull - 0.85f)
        if (c.hidden > 0.35f || c.spread > 0.65f || c.solid < 0.88f || c.hull < 0.6f || c.rise < 0.35f) return null
        // צמוד לתפר בין חלקי הניתוח: הקצה הישר אולי לא אמיתי, ודרושה הוכחה חזקה
        if (c.seam > 0.35f || (c.seam > 0.12f && strength < SEAM_PROOF)) return null
        // משולי התמונה ומהראש שלה: כמעט תמיד קיר או משקוף
        if (c.y == 0 && (c.left < 0f || c.right < 0f)) return null
        // רוב השטח סומן כאדמה או כקיר: צריך עצם ברור
        if (c.walkShare > 0.6f && (e < 0.74f || c.hull < 0.8f || c.area < 0.006f || c.seam > 0.12f || c.pure < 0.8f)) return null
        if (c.backShare > 0.5f && (e < 0.7f || c.hull < 0.8f)) return null
        val clean = c.solid > 0.92f && c.hidden < 0.3f && c.walkShare < 0.3f
        if (strength < PROOF) {
            // בלי מדרגת עומק ברורה (ספה ליד קיר): מספיק שסוג אחר מקיף אותו, אם הצורה נקייה והוא עומד על הרצפה
            if (!clean || c.backShare > 0.3f) return null
            val known = e > 0.25f && c.named > 0.8f && c.hull > 0.8f && c.foot > 0.6f
            val single = c.named > 0.75f && c.hull > 0.75f && c.foot > 0.5f && c.pure > 0.75f && (e > 0.12f || (e > 0.08f && c.area < 0.06f))
            if (!known && !single) return null
        }
        // חייב לעמוד על הרצפה באותו עומק: כך נופלים סוככים, מנורות ומה שמונח על שולחן
        if (c.foot < 0.5f) return null
        return e + 0.3f * c.foot + 0.5f * (c.solid + c.hull - c.hidden - c.spread - c.seam) + 8f * minOf(c.area, 0.03f)
    }

    private val person: Int by lazy { Ade20kClasses.NAMES.indexOf("person") }

    /** מכמה הוכחה מועמד נחשב עצם, וכמה דרוש כשהקצה שלו על תפר */
    private const val PROOF = 0.6f
    private const val SEAM_PROOF = 0.85f

    /**
     * עצמים חדשים להוסיף למחבואים הקיימים (existing). מדלג על מה שכבר מכוסה במחבוא קיים, ועל אזור שחוצה מחבוא
     * קיים באמצע (חוץ מעצם ברור שעומד בתוך גוש מאוחד). אזור שמכיל כמה חלקים קיימים בשלמותם נשאר: הוא העצם השלם.
     */
    fun find(analysis: SceneAnalysis, existing: List<HidingSpot>, atSides: Boolean = false): List<HidingSpot> {
        val covers = existing.filter { it.kind == SpotKind.COVER && !it.coverOnly && it.gridWidth == analysis.width && it.gridHeight == analysis.height }
        var id = (existing.maxOfOrNull { it.id } ?: -1) + 1
        val taken = ArrayList<Candidate>()
        val out = ArrayList<HidingSpot>()
        for (c in goodOnes(analysis)) {
            if (taken.any { t -> shared(c, t.x, t.y, t.w, t.h, t.mask) > 0.3f * minOf(c.count, t.count) }) continue
            val crossed = covers.any { s ->
                val bare = s.maskHeight - s.skirtCells.coerceIn(0, s.maskHeight - 1)
                val both = shared(c, s.cellX, s.cellY, s.maskWidth, bare, s.mask)
                if (both <= 0.2f * c.count) return@any false
                var size = 0
                for (i in 0 until bare * s.maskWidth) if (s.mask[i]) size++
                // גוש שהמערכת איחדה (כמה חביות ביחד) ומתוכו עצם אחד ברור מלפנים: מוסיפים אותו
                val front = both > 0.5f * c.count && size >= 2 * c.count && proof(c) + 0.4f * (c.hull - 0.85f) > SEAM_PROOF &&
                    c.foot >= 0.5f && c.pure > 0.6f && c.seam < 0.1f && c.area > 0.005f && c.walkShare < 0.3f
                !front && (both > 0.5f * c.count || both < 0.5f * size)
            }
            if (crossed) continue
            // נוגע בצד התמונה: המנוע פותח שם כניסה מהצד "מעל מחסה נמוך", ומפלצות נכנסו לתוך רהיטים (נמדד בסימולציה)
            if (!atSides && (c.x <= SIDE || c.x + c.w >= analysis.width - SIDE)) continue
            taken.add(c)
            val spot = UserObjects.addSkirt(
                HidingSpot(
                    id = id++, kind = SpotKind.COVER, classIndex = c.label, gridWidth = analysis.width, gridHeight = analysis.height,
                    cellX = c.x, cellY = c.y, maskWidth = c.w, maskHeight = c.h, mask = c.mask.copyOf(), cellCount = c.count, depth = c.depth
                )
            )
            out.add(if (HidingSpotFinder.standsOnFloor(analysis, spot)) spot else spot.copy(coverOnly = true))
            if (out.size >= MAX_FOUND) break
        }
        return out
    }

    private const val MAX_FOUND = 6

    /** מרחק מצד התמונה, בתאים, שנחשב נגיעה */
    private const val SIDE = 2

    /** המועמדים הטובים של הניתוח האחרון: הרשימה נבנית מחדש בכל סימון של השחקן, והעומק לא משתנה */
    private var lastAnalysis: java.lang.ref.WeakReference<SceneAnalysis>? = null
    private var lastGood: List<Candidate> = emptyList()

    @Synchronized
    private fun goodOnes(a: SceneAnalysis): List<Candidate> {
        if (lastAnalysis?.get() === a) return lastGood
        lastGood = candidates(a).mapNotNull { c -> score(c)?.let { Pair(it, c) } }.sortedByDescending { it.first }.map { it.second }
        lastAnalysis = java.lang.ref.WeakReference(a)
        return lastGood
    }

    /** כמה תאים משותפים למועמד ולמסכה אחרת */
    private fun shared(c: Candidate, x: Int, y: Int, w: Int, h: Int, mask: BooleanArray): Int {
        var n = 0
        for (gy in maxOf(c.y, y) until minOf(c.y + c.h, y + h)) for (gx in maxOf(c.x, x) until minOf(c.x + c.w, x + w)) {
            if (c.mask[(gy - c.y) * c.w + gx - c.x] && mask[(gy - y) * w + gx - x]) n++
        }
        return n
    }
}
