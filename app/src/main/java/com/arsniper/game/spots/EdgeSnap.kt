package com.arsniper.game.spots

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * הצעד האחרון של הקצה: כל קו המתאר של העצם זז אל הקו החזק הקרוב בתמונה, כקו אחד רציף וחלק.
 *
 * גם אחרי EdgeTightener הקו היה גלי, ועבר 3-10 פיקסלים מעל המשענת, הארגז או הבריכה. המפלצת נחתכה שם בקו ישר באוויר:
 * הסיבה העיקרית ל-230 המקומות ש-Dean סימן בסבב השני (2.1.2027). הגודל והמיקום שלה היו זהים במקומות הטובים והרעים.
 *
 * לאורך המתאר מודדים, בכל מרחק אפשרי פנימה והחוצה, כמה הצבע משני הצדדים שונה, ובוחרים את המסלול הטוב ביותר
 * בתכנון דינמי: קו חזק, קרוב למסכה, ובלי קפיצות. Kotlin טהור.
 */
object EdgeSnap {

    /** עד כמה תאי רשת הקו יכול לזוז פנימה והחוצה */
    private const val IN_CELLS = 4
    private const val OUT_CELLS = 3

    /** נקודה כל כמה פיקסלים, ועל כמה נקודות לאורך הקו ממצעים את הצבע (נגד מרקם) */
    private const val STEP = 2
    private const val ALONG = 3

    /** רוחב הפס (פיקסלים) שמשווים מכל צד */
    private const val STRIP = 4
    private const val FAR_COST = 0.25f
    private const val JUMP_COST = 0.22f
    private const val NOISE = 12f

    /** מתאר קצר מזה: כתם קטן נשאר כמו שהוא, וחור קטן נסגר */
    private const val MIN_LOOP = 40
    private const val ROWS = 4

    /**
     * alpha: המסכה (0..1) בחלון w x h שמתחיל בפיקסל (x0, y0) של תמונת העזר. מחזיר מסכה חדשה באותו גודל.
     * keepBottom: לעצם יש "חצאית" על הרצפה, והקצה התחתון לא זז. stiff: כמה הקו קשיח (חלון: מסגרת ישרה). reach: כמה מהמרחק המותר מנצלים
     */
    fun snap(alpha: FloatArray, w: Int, h: Int, guide: GuideImage, x0: Int, y0: Int, keepBottom: Boolean, stiff: Float = 1f, reach: Float = 1f): FloatArray? {
        val rgb = guide.rgb ?: return null
        val solid = BooleanArray(w * h) { alpha[it] >= 0.5f }
        val loops = trace(solid, w, h)
        if (loops.isEmpty()) return null
        val out = FloatArray(w * h)
        for (hole in listOf(false, true)) for (loop in loops) {
            if (loop.hole != hole) continue
            val small = loop.size < MIN_LOOP
            if (small && hole) continue
            val moved = if (small) loop.xs to loop.ys else move(loop, solid, w, h, guide, rgb, x0, y0, keepBottom, stiff, reach)
            fill(out, w, h, moved.first, moved.second, hole)
        }
        return out
    }

    private class Loop(val xs: FloatArray, val ys: FloatArray, val hole: Boolean) { val size get() = xs.size }

    /** קווי המתאר לאורך צלעות הפיקסלים. העצם תמיד מימין לכיוון ההליכה, ולכן חורים יוצאים בכיוון ההפוך */
    private fun trace(solid: BooleanArray, w: Int, h: Int): List<Loop> {
        fun at(x: Int, y: Int) = x in 0 until w && y in 0 until h && solid[y * w + x]
        val seen = BooleanArray(w * h)
        val out = ArrayList<Loop>()
        // 0 ימינה, 1 למטה, 2 שמאלה, 3 למעלה
        val dx = intArrayOf(1, 0, -1, 0)
        val dy = intArrayOf(0, 1, 0, -1)
        for (sy in 0 until h) for (sx in 0 until w) {
            // מתחילים מכל צלע עליונה שעוד לא עברו בה
            if (!at(sx, sy) || at(sx, sy - 1) || seen[sy * w + sx]) continue
            val xs = ArrayList<Float>()
            val ys = ArrayList<Float>()
            var x = sx
            var y = sy
            var d = 0
            var area = 0L
            do {
                if (d == 0) seen[y * w + x] = true
                xs.add(x.toFloat()); ys.add(y.toFloat())
                val nx = x + dx[d]
                val ny = y + dy[d]
                area += x.toLong() * ny - nx.toLong() * y
                x = nx; y = ny
                // הפיקסלים שמלפנים, מימין ומשמאל לכיוון ההליכה
                val right: Boolean
                val left: Boolean
                when (d) {
                    0 -> { right = at(x, y); left = at(x, y - 1) }
                    1 -> { right = at(x - 1, y); left = at(x, y) }
                    2 -> { right = at(x - 1, y - 1); left = at(x - 1, y) }
                    else -> { right = at(x, y - 1); left = at(x - 1, y - 1) }
                }
                if (!right) d = (d + 1) % 4 else if (left) d = (d + 3) % 4
            } while (x != sx || y != sy || d != 0)
            out.add(Loop(xs.toFloatArray(), ys.toFloatArray(), area < 0))
        }
        return out
    }

    private fun smooth(v: FloatArray, radius: Int): FloatArray {
        val n = v.size
        var a = v
        // שלוש פעמים ממוצע נע = כמעט גאוס
        repeat(3) {
            val b = FloatArray(n)
            var sum = 0f
            for (k in -radius..radius) sum += a[(k + n) % n]
            for (i in 0 until n) {
                b[i] = sum / (2 * radius + 1)
                sum += a[(i + radius + 1) % n] - a[(i - radius + n) % n]
            }
            a = b
        }
        return a
    }

    private fun move(
        loop: Loop, solid: BooleanArray, w: Int, h: Int, guide: GuideImage, rgb: IntArray, x0: Int, y0: Int, keepBottom: Boolean, stiff: Float, far: Float
    ): Pair<FloatArray, FloatArray> {
        val s = guide.scale
        val inside = (IN_CELLS * s * far).toInt()
        val outside = (OUT_CELLS * s * far).toInt()
        val nd = inside + outside + 1
        val n = loop.size
        val px = smooth(loop.xs, 3)
        val py = smooth(loop.ys, 3)
        val m = (n + STEP - 1) / STEP
        val cx = FloatArray(m)
        val cy = FloatArray(m)
        val ux = FloatArray(m)
        val uy = FloatArray(m)
        for (i in 0 until m) {
            val k = i * STEP
            cx[i] = px[k]; cy[i] = py[k]
            val tx = px[(k + 3) % n] - px[(k - 3 + n) % n]
            val ty = py[(k + 3) % n] - py[(k - 3 + n) % n]
            val len = sqrt(tx * tx + ty * ty) + 1e-6f
            // העצם מימין, אז החוצה = שמאלה מכיוון ההליכה (y למטה)
            ux[i] = ty / len; uy[i] = -tx / len
        }
        // הצבעים לאורך הניצב: בהירות, ושני הפרשי צבע
        val reach = STRIP + 1
        val nf = nd + 2 * reach
        val gw = guide.width
        val gh = guide.height
        val color = Array(3) { FloatArray(m * nf) }
        for (i in 0 until m) for (j in 0 until nf) {
            val d = j - inside - reach
            val gx = (x0 + cx[i] + ux[i] * d - 0.5f).coerceIn(0f, gw - 1.001f)
            val gy = (y0 + cy[i] + uy[i] * d - 0.5f).coerceIn(0f, gh - 1.001f)
            val ix = gx.toInt()
            val iy = gy.toInt()
            val fx = gx - ix
            val fy = gy - iy
            var r = 0f
            var g = 0f
            var b = 0f
            for (c in 0..3) {
                val p = rgb[(iy + (c shr 1)) * gw + ix + (c and 1)]
                val k = (if (c and 1 == 1) fx else 1f - fx) * (if (c shr 1 == 1) fy else 1f - fy)
                r += k * ((p shr 16) and 0xFF); g += k * ((p shr 8) and 0xFF); b += k * (p and 0xFF)
            }
            color[0][i * nf + j] = 0.3f * r + 0.59f * g + 0.11f * b
            color[1][i * nf + j] = 0.6f * (r - g)
            color[2][i * nf + j] = 0.4f * ((r + g) / 2f - b)
        }
        // ממוצע לאורך הקו, ואז סכום מצטבר לאורך הניצב
        val sums = Array(3) { c ->
            val src = color[c]
            val t = FloatArray(m * (nf + 1))
            for (i in 0 until m) {
                var acc = 0f
                for (j in 0 until nf) {
                    var v = 0f
                    for (k in -ALONG..ALONG) v += src[((i + k) % m + m) % m * nf + j]
                    acc += v / (2 * ALONG + 1)
                    t[i * (nf + 1) + j + 1] = acc
                }
            }
            t
        }
        val cost = FloatArray(m * nd)
        val best = FloatArray(m)
        for (i in 0 until m) for (j in 0 until nd) {
            // הגבול של d הוא בין דגימה j+reach-1 ל-j+reach
            val at = i * (nf + 1) + j + reach
            var q = 0f
            for (c in 0..2) {
                val t = sums[c]
                val v = (t[at] - t[at - STRIP]) - (t[at + STRIP] - t[at])
                q += v * v
            }
            val v = sqrt(q) / STRIP
            cost[i * nd + j] = v
            if (v > best[i]) best[i] = v
        }
        val typical = best.copyOf().also { it.sort() }[m / 2]
        for (i in 0 until m) {
            val rx = x0 + cx[i]
            val ry = y0 + cy[i]
            val fixed = rx < 3 || ry < 3 || rx > gw - 4 || ry > gh - 4 || (keepBottom && uy[i] > 0.5f)
            // חלק דק (רגל, ידית): שני הצדדים לא עוברים זה את זה, וגם לא נכנסים לחלק אחר של העצם
            var room = 0
            while (room < 2 * inside && solidAt(solid, w, h, cx[i] - ux[i] * (room + 1.5f), cy[i] - uy[i] * (room + 1.5f))) room++
            var free = 0
            while (free < 2 * outside && !solidAt(solid, w, h, cx[i] + ux[i] * (free + 1.5f), cy[i] + uy[i] * (free + 1.5f))) free++
            val scale = 0.5f * best[i] + 0.5f * typical + NOISE
            for (j in 0 until nd) {
                val d = j - inside
                val a = abs(d).toFloat()
                cost[i * nd + j] = when {
                    fixed || d < -room * 0.45f - 0.5f || d > free * 0.5f + 0.5f -> a
                    else -> { val t = a / (3.3f * s); -cost[i * nd + j] / scale + FAR_COST * t * sqrt(t) }
                }
            }
        }
        // תכנון דינמי לאורך הקו, עם סיבוב וחצי כדי שההתחלה והסוף ייפגשו
        val extra = min(m, 40)
        val mm = m + extra
        val back = ByteArray(mm * nd)
        var acc = FloatArray(nd) { cost[it] }
        for (i in 1 until mm) {
            val next = FloatArray(nd)
            val row = i % m * nd
            for (j in 0 until nd) {
                var bv = Float.MAX_VALUE
                var bk = j
                for (k in max(0, j - 5)..min(nd - 1, j + 5)) {
                    val jump = (k - j) * (k - j)
                    val v = acc[k] + JUMP_COST * stiff * min(jump, 16)
                    if (v < bv) { bv = v; bk = k }
                }
                next[j] = bv + cost[row + j]
                back[i * nd + j] = bk.toByte()
            }
            acc = next
        }
        var j = 0
        for (k in 1 until nd) if (acc[k] < acc[j]) j = k
        val shift = FloatArray(m)
        for (i in mm - 1 downTo 0) {
            // הקצוות של המסלול פחות בטוחים: לכל נקודה שעברנו בה פעמיים לוקחים את המעבר הרחוק מהקצה
            if (i < m && i >= extra / 2 || i >= m && i - m < extra / 2) shift[i % m] = (j - inside).toFloat()
            if (i > 0) j = back[i * nd + j].toInt()
        }
        val xs = FloatArray(m)
        val ys = FloatArray(m)
        for (i in 0 until m) {
            val d = 0.25f * shift[(i - 1 + m) % m] + 0.5f * shift[i] + 0.25f * shift[(i + 1) % m]
            xs[i] = cx[i] + ux[i] * d
            ys[i] = cy[i] + uy[i] * d
        }
        return xs to ys
    }

    private fun solidAt(solid: BooleanArray, w: Int, h: Int, x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f) return false
        val ix = x.toInt()
        val iy = y.toInt()
        return ix < w && iy < h && solid[iy * w + ix]
    }

    /** ממלא מצולע (כלל "לא אפס") עם קצה רך. hole = מוחק במקום לצייר */
    private fun fill(out: FloatArray, w: Int, h: Int, xs: FloatArray, ys: FloatArray, hole: Boolean) {
        val n = xs.size
        var top = Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (y in ys) { if (y < top) top = y; if (y > bottom) bottom = y }
        val y0 = max(0, top.toInt())
        val y1 = min(h - 1, bottom.toInt())
        if (y1 < y0) return
        // הצלעות לפי שורות, כדי לא לעבור על כולן בכל שורה
        val rows = Array(y1 - y0 + 1) { IntArray(8) }
        val count = IntArray(rows.size)
        for (i in 0 until n) {
            val a = min(ys[i], ys[(i + 1) % n])
            val b = max(ys[i], ys[(i + 1) % n])
            for (y in max(y0, a.toInt())..min(y1, b.toInt())) {
                val r = y - y0
                if (count[r] == rows[r].size) rows[r] = rows[r].copyOf(count[r] * 2)
                rows[r][count[r]++] = i
            }
        }
        val line = FloatArray(w)
        for (y in y0..y1) {
            line.fill(0f)
            for (sub in 0 until ROWS) {
                val at = y + (sub + 0.5f) / ROWS
                val cross = ArrayList<Pair<Float, Int>>()
                for (k in 0 until count[y - y0]) {
                    val i = rows[y - y0][k]
                    val e = (i + 1) % n
                    val ya = ys[i]
                    val yb = ys[e]
                    if ((ya <= at) == (yb <= at)) continue
                    cross.add(xs[i] + (at - ya) / (yb - ya) * (xs[e] - xs[i]) to if (yb > ya) 1 else -1)
                }
                cross.sortBy { it.first }
                var wind = 0
                for (k in cross.indices) {
                    val before = wind
                    wind += cross[k].second
                    if (before != 0 || wind == 0) continue
                    // מהחצייה הזו ועד שהסיבוב חוזר לאפס
                    var e = k + 1
                    var t = wind
                    while (e < cross.size) { t += cross[e].second; if (t == 0) break; e++ }
                    if (e >= cross.size) break
                    val a = cross[k].first.coerceIn(0f, w.toFloat())
                    val b = cross[e].first.coerceIn(0f, w.toFloat())
                    for (x in a.toInt()..min(w - 1, b.toInt())) {
                        line[x] += (min(b, x + 1f) - max(a, x.toFloat())).coerceIn(0f, 1f) / ROWS
                    }
                }
            }
            for (x in 0 until w) {
                val v = min(1f, line[x])
                if (v <= 0f) continue
                val i = y * w + x
                out[i] = if (hole) min(out[i], 1f - v) else max(out[i], v)
            }
        }
    }
}
