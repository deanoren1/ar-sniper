package com.arsniper.game.spots

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * מצמיד את קצה המסכה לקצה האמיתי של העצם בתמונה, גם פנימה.
 *
 * רוב המסכות (SAM לפי אריחים, סימון ביד) רחבות מהעצם בכמה תאים, והליטוש הישן ידע רק להרחיב. המפלצת נחתכה אז
 * בקו ישר באוויר, כמה פיקסלים לפני המכונית או הארגז: זה רוב מה ש-Dean סימן "חתוכה לא טוב" (30.12).
 *
 * ליד כל קצה לומדים את הצבעים שבטוח בפנים ושבטוח בחוץ (חלון קטן, כי עצם וגם רקע משתנים לאורכם), ומחליטים לכל
 * פיקסל ברצועה שביניהם. חלק דק (רגל, ידית), שאין בו "בטוח בפנים", נשאר כמו במסכה. Kotlin טהור.
 */
object EdgeTightener {

    /** עד כמה תאים פנימה והחוצה הקצה יכול לזוז */
    private const val IN = 5
    private const val OUT = 2

    /** רדיוס החלון (תאים) שבו לומדים צבעים */
    private const val WINDOW = 9
    private const val PAD = WINDOW + 3

    /** רעש צבע (שונות) שתמיד מותר, שמונע ביטחון יתר בשטח חלק */
    private const val NOISE = 30f

    /** פחות מהחלק הזה מהעצם נשאר: משהו השתבש, חוזרים למסכה */
    private const val MIN_KEEP = 0.6f

    /**
     * מחזיר אלפא 0..1 בגודל (cw*s) x (ch*s) לחלון שמתחיל בתא (gx0, gy0), או NaN בפיקסל שאין עליו החלטה.
     * null אם אין מה להצמיד (עצם דק כולו)
     */
    fun tighten(spot: HidingSpot, guide: GuideImage, gx0: Int, gy0: Int, cw: Int, ch: Int): FloatArray? {
        val rgb = guide.rgb ?: return null
        val s = guide.scale
        // החלון עם שוליים. תאים מחוץ לתמונה חוזרים על שפת התמונה: סוף התמונה הוא לא קצה של העצם
        val w = cw + 2 * PAD
        val h = ch + 2 * PAD
        val n = w * h
        val coarse = BooleanArray(n)
        for (y in 0 until h) {
            val my = (gy0 - PAD + y).coerceIn(0, spot.gridHeight - 1) - spot.cellY
            if (my < 0 || my >= spot.maskHeight) continue
            for (x in 0 until w) {
                val mx = (gx0 - PAD + x).coerceIn(0, spot.gridWidth - 1) - spot.cellX
                if (mx in 0 until spot.maskWidth && spot.mask[my * spot.maskWidth + mx]) coarse[y * w + x] = true
            }
        }
        // ה"חצאית" שמתחת לעצם (מסתירה רגליים וצל) היא רצפה, לא עצם: לא לומדים ממנה צבעים, ומחזירים אותה בסוף
        val skirt = BooleanArray(n)
        if (spot.skirtCells > 0) for (x in 0 until w) {
            var y = h - 1
            while (y >= 0 && !coarse[y * w + x]) y--
            // בעצם שממשיך מתחת לתמונה אין חצאית
            if (y < 0 || gy0 - PAD + y >= spot.gridHeight - 1) continue
            var left = spot.skirtCells
            while (left > 0 && y > 0 && coarse[(y - 1) * w + x]) { coarse[y * w + x] = false; skirt[y * w + x] = true; y--; left-- }
        }
        val inside = MaskTools.erode(coarse, w, h, IN)
        val maybe = MaskTools.dilate(coarse, w, h, OUT)
        if (inside.none { it }) return null

        // ממוצע וריבוע ממוצע של כל ערוץ, לכל תא
        val gw = guide.width
        val gh = guide.height
        fun pixel(x: Int, y: Int): Int = rgb[y.coerceIn(0, gh - 1) * gw + x.coerceIn(0, gw - 1)]
        val mean = Array(3) { FloatArray(n) }
        val square = Array(3) { FloatArray(n) }
        val area = (s * s).toFloat()
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val px = (gx0 - PAD + x) * s
            val py = (gy0 - PAD + y) * s
            for (dy in 0 until s) for (dx in 0 until s) {
                val p = pixel(px + dx, py + dy)
                for (c in 0..2) {
                    val v = ((p shr (16 - 8 * c)) and 0xFF).toFloat()
                    mean[c][i] += v / area
                    square[c][i] += v * v / area
                }
            }
        }
        val a = model(mean, square, w, h) { inside[it] }
        val b = model(mean, square, w, h) { !maybe[it] }

        // ההחלטה לכל פיקסל ברצועה
        val fw = w * s
        val fh = h * s
        val score = FloatArray(fw * fh)
        val need = 2f * WINDOW / s
        val known = BooleanArray(n) { a.count[it] > need && b.count[it] > need }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (inside[i] || !maybe[i] || !known[i]) continue
            for (dy in 0 until s) for (dx in 0 until s) {
                val p = pixel((gx0 - PAD + x) * s + dx, (gy0 - PAD + y) * s + dy)
                var l = 0f
                for (c in 0..2) {
                    val v = ((p shr (16 - 8 * c)) and 0xFF).toFloat()
                    val di = v - a.mean[c][i]
                    val dn = v - b.mean[c][i]
                    l += dn * dn / b.variance[c][i] + b.log[c][i] - di * di / a.variance[c][i] - a.log[c][i]
                }
                score[(y * s + dy) * fw + x * s + dx] = (l / 2f).coerceIn(-25f, 25f)
            }
        }
        val smooth = MaskTools.boxFilter(score, fw, fh, SCORE_BLUR)

        val depthIn = distance(coarse, w, h, true)
        val depthOut = distance(coarse, w, h, false)
        val soft = FloatArray(fw * fh)
        for (y in 0 until fh) for (x in 0 until fw) {
            val i = (y / s) * w + x / s
            soft[y * fw + x] = when {
                inside[i] -> 1f
                !maybe[i] -> 0f
                !known[i] -> if (coarse[i]) 1f else 0f
                else -> {
                    // קרוב לקו המסומן שתי האפשרויות פתוחות. עמוק בפנים צריך ראיה חזקה כדי למחוק
                    val prior = if (coarse[i]) 1f + 0.35f * depthIn[i] else -0.4f - 0.8f * depthOut[i]
                    1f / (1f + exp(-(smooth[y * fw + x] * 0.8f + prior)))
                }
            }
        }
        val round = MaskTools.boxFilter(MaskTools.boxFilter(soft, fw, fh, 2), fw, fh, 2)
        var solid = BooleanArray(fw * fh) { round[it] > 0.5f }
        solid = MaskTools.close(solid, fw, fh, 2)
        keepAttached(solid, fw, fh) { inside[(it / fw / s) * w + (it % fw) / s] || !known[(it / fw / s) * w + (it % fw) / s] }

        var before = 0
        var after = 0
        for (y in 0 until fh) for (x in 0 until fw) {
            if (coarse[(y / s) * w + x / s]) before++
            if (solid[y * fw + x]) after++
        }
        if (after < before * MIN_KEEP) return null

        if (spot.skirtCells > 0) for (x in 0 until fw) {
            var under = false
            for (y in 0 until fh) {
                val i = (y / s) * w + x / s
                if (coarse[i]) under = solid[y * fw + x] || (under && depthIn[i] <= IN)
                else if (skirt[i] && under) solid[y * fw + x] = true
            }
        }
        val edge = MaskTools.boxFilter(FloatArray(fw * fh) { if (solid[it]) 1f else 0f }, fw, fh, 1)
        val out = FloatArray(cw * s * ch * s)
        for (y in 0 until ch * s) for (x in 0 until cw * s) {
            val fx = x + PAD * s
            val fy = y + PAD * s
            val i = (fy / s) * w + fx / s
            out[y * cw * s + x] = if (maybe[i] && !known[i] && !inside[i] && !skirt[i]) Float.NaN else ((edge[fy * fw + fx] - 0.5f) * 1.5f + 0.5f).coerceIn(0f, 1f)
        }
        return out
    }

    private const val SCORE_BLUR = 3

    private class Model(val count: FloatArray, val mean: Array<FloatArray>, val variance: Array<FloatArray>, val log: Array<FloatArray>)

    private fun model(mean: Array<FloatArray>, square: Array<FloatArray>, w: Int, h: Int, take: (Int) -> Boolean): Model {
        val n = w * h
        // boxFilter מחזיר ממוצע: היחס בין ממוצעים שווה ליחס בין סכומים
        val share = MaskTools.boxFilter(FloatArray(n) { if (take(it)) 1f else 0f }, w, h, WINDOW)
        val side = (2 * WINDOW + 1).toFloat()
        val m = Array(3) { c -> MaskTools.boxFilter(FloatArray(n) { if (take(it)) mean[c][it] else 0f }, w, h, WINDOW) }
        val q = Array(3) { c -> MaskTools.boxFilter(FloatArray(n) { if (take(it)) square[c][it] else 0f }, w, h, WINDOW) }
        val l = Array(3) { FloatArray(n) }
        for (i in 0 until n) for (c in 0..2) {
            val k = share[i]
            if (k <= 1e-6f) { q[c][i] = 1f; continue }
            m[c][i] /= k
            q[c][i] = max(q[c][i] / k - m[c][i] * m[c][i], 0f) + NOISE
            l[c][i] = ln(q[c][i])
        }
        return Model(FloatArray(n) { share[it] * side * side }, m, q, l)
    }

    /** מרחק (תאים) של כל תא מהקו: בתוך המסכה, או מחוץ לה */
    private fun distance(mask: BooleanArray, w: Int, h: Int, within: Boolean): FloatArray {
        val d = FloatArray(w * h) { if (mask[it] == within) 99f else 0f }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (x > 0) d[i] = min(d[i], d[i - 1] + 1f)
            if (y > 0) d[i] = min(d[i], d[i - w] + 1f)
            if (x > 0 && y > 0) d[i] = min(d[i], d[i - w - 1] + 1.4f)
            if (x < w - 1 && y > 0) d[i] = min(d[i], d[i - w + 1] + 1.4f)
        }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) {
            val i = y * w + x
            if (x < w - 1) d[i] = min(d[i], d[i + 1] + 1f)
            if (y < h - 1) d[i] = min(d[i], d[i + w] + 1f)
            if (x < w - 1 && y < h - 1) d[i] = min(d[i], d[i + w + 1] + 1.4f)
            if (x > 0 && y < h - 1) d[i] = min(d[i], d[i + w - 1] + 1.4f)
        }
        return d
    }

    /** מוחק כתמים שלא מחוברים לחלק הבטוח של העצם */
    private fun keepAttached(solid: BooleanArray, w: Int, h: Int, seed: (Int) -> Boolean) {
        val seen = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        for (i in solid.indices) if (solid[i] && seed(i)) { seen[i] = true; queue[tail++] = i }
        while (head < tail) {
            val i = queue[head++]
            val x = i % w
            if (x > 0 && solid[i - 1] && !seen[i - 1]) { seen[i - 1] = true; queue[tail++] = i - 1 }
            if (x < w - 1 && solid[i + 1] && !seen[i + 1]) { seen[i + 1] = true; queue[tail++] = i + 1 }
            if (i >= w && solid[i - w] && !seen[i - w]) { seen[i - w] = true; queue[tail++] = i - w }
            if (i < w * (h - 1) && solid[i + w] && !seen[i + w]) { seen[i + w] = true; queue[tail++] = i + w }
        }
        for (i in solid.indices) if (!seen[i]) solid[i] = false
    }
}
