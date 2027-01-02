package com.arsniper.game.spots

import kotlin.math.max
import kotlin.math.min

/**
 * תמונת עזר לליטוש הקצוות: גווני אפור של התמונה ברזולוציה גבוהה מרשת הניתוח.
 * width/height = (רוחב/גובה הרשת) * scale.
 */
class GuideImage(
    val width: Int,
    val height: Int,
    val gray: ByteArray,
    val scale: Int,
    /** הצבעים (ARGB) באותה רזולוציה, ל-EdgeTightener. בלי צבעים: רק הליטוש הישן */
    val rgb: IntArray? = null
)

/**
 * מלטש את קצוות המסכה של מחבוא: לוקח את המסכה הגסה מהמודל ומצמיד את הקצוות שלה
 * לקצוות האמיתיים בתמונה, ומחזיר מסכה רכה (אלפא) ברזולוציה גבוהה, עם קצה מוחלק.
 * Kotlin טהור.
 */
object SpotRefiner {

    /** כמה תאי רשת מסביב לעצם נכללים בחישוב */
    private const val MARGIN_CELLS = 3

    /** מרחק (בתאי רשת) שבו אנחנו בטוחים בפנים/בחוץ: הליטוש לא משנה מעבר לזה */
    private const val TRUST_CELLS = 2

    /** רדיוס ה-guided filter בפיקסלים של התמונה הגבוהה (כ-1.5 תאי רשת ב-scale=3) */
    private const val GUIDE_RADIUS = 5

    /** קטן = הקצה נצמד חזק יותר לקצוות התמונה */
    private const val GUIDE_EPS = 0.001f

    /** חדות המעבר בקצה (גדול = חד יותר) */
    private const val SHARPEN = 5f

    private const val WINDOW_STIFF = 4f
    private const val EXACT_REACH = 0.5f
    private const val MAX_DENT = 0.12f
    private const val MAX_DENT_WIDTH = 0.2f

    fun refine(spot: HidingSpot, guide: GuideImage): HidingSpot {
        val s = guide.scale
        val gridWidth = spot.gridWidth
        val gridHeight = spot.gridHeight

        // חלון העבודה ברשת הגסה, עם שוליים
        val gx0 = max(0, spot.cellX - MARGIN_CELLS)
        val gy0 = max(0, spot.cellY - MARGIN_CELLS)
        val gx1 = min(gridWidth, spot.cellX + spot.maskWidth + MARGIN_CELLS)
        val gy1 = min(gridHeight, spot.cellY + spot.maskHeight + MARGIN_CELLS)
        val cw = gx1 - gx0
        val ch = gy1 - gy0

        val coarse = BooleanArray(cw * ch)
        for (ly in 0 until spot.maskHeight) {
            for (lx in 0 until spot.maskWidth) {
                if (spot.mask[ly * spot.maskWidth + lx]) {
                    coarse[(spot.cellY + ly - gy0) * cw + (spot.cellX + lx - gx0)] = true
                }
            }
        }
        val sureInside = MaskTools.erode(coarse, cw, ch, TRUST_CELLS)
        val maybeInside = MaskTools.dilate(coarse, cw, ch, TRUST_CELLS)

        // החלון ברזולוציה הגבוהה
        val fw = cw * s
        val fh = ch * s
        val fx0 = gx0 * s
        val fy0 = gy0 * s

        val prior = FloatArray(fw * fh)
        val guideValues = FloatArray(fw * fh)
        for (y in 0 until fh) {
            val coarseRow = (y / s) * cw
            val guideRow = (fy0 + y) * guide.width + fx0
            for (x in 0 until fw) {
                prior[y * fw + x] = if (coarse[coarseRow + x / s]) 1f else 0f
                guideValues[y * fw + x] = (guide.gray[guideRow + x].toInt() and 0xFF) / 255f
            }
        }

        val softPrior = MaskTools.boxFilter(prior, fw, fh, s)
        val filtered = MaskTools.guidedFilter(guideValues, softPrior, fw, fh, GUIDE_RADIUS, GUIDE_EPS)

        // חלון: בפנים אפשר לראות הכול (נוף, וילון, סורג), אז אין צבע ללמוד. רק המסגרת עצמה קובעת
        if (spot.kind == SpotKind.WINDOW && guide.rgb != null) {
            val closed = straight(MaskTools.close(BooleanArray(fw * fh) { prior[it] > 0.5f }, fw, fh, 2 * s), fw, fh)
            val frame = EdgeSnap.snap(MaskTools.boxFilter(FloatArray(fw * fh) { if (closed[it]) 1f else 0f }, fw, fh, 2 * s), fw, fh, guide, fx0, fy0, false, WINDOW_STIFF)
            if (frame != null) return spot.copy(
                alpha = ByteArray(fw * fh) { (frame[it] * 255f + 0.5f).toInt().toByte() },
                alphaX = fx0, alphaY = fy0, alphaWidth = fw, alphaHeight = fh, alphaScale = s
            )
        }
        if (spot.exact && guide.rgb != null) {
            val near = EdgeSnap.snap(MaskTools.boxFilter(prior, fw, fh, s), fw, fh, guide, fx0, fy0, spot.skirtCells > 0, 1f, EXACT_REACH)
            if (near != null) return spot.copy(
                alpha = ByteArray(fw * fh) { (near[it] * 255f + 0.5f).toInt().toByte() },
                alphaX = fx0, alphaY = fy0, alphaWidth = fw, alphaHeight = fh, alphaScale = s
            )
        }
        val tight = EdgeTightener.tighten(spot, guide, gx0, gy0, cw, ch)
        val exactAlpha = FloatArray(fw * fh)
        for (y in 0 until fh) {
            val coarseRow = (y / s) * cw
            for (x in 0 until fw) {
                val cell = coarseRow + x / s
                val exact = if (tight != null) tight[y * fw + x] else Float.NaN
                val value = when {
                    !exact.isNaN() -> exact
                    sureInside[cell] -> 1f
                    !maybeInside[cell] -> 0f
                    else -> {
                        val soft = ((filtered[y * fw + x] - 0.5f) * SHARPEN + 0.5f).coerceIn(0f, 1f)
                        // חלקים דקים של העצם (דופן של דלי, רגל כיסא) לא מגיעים ל"בטוח בפנים": שלא יהיו שקופים למחצה
                        // (אחרת הדמות נראית מבעד לעצם); תאים שהמודל סימן כעצם נשארים כמעט אטומים
                        if (coarse[cell]) maxOf(soft, 0.93f) else soft
                    }
                }
                exactAlpha[y * fw + x] = value
            }
        }

        // הקו עצמו נצמד לקו האמיתי בתמונה. עצם דק כולו (עמוד, גדר) נשאר כמו שהוא
        val snapped = if (tight != null) EdgeSnap.snap(exactAlpha, fw, fh, guide, fx0, fy0, spot.skirtCells > 0) else null
        val final = snapped ?: exactAlpha
        val alpha = ByteArray(fw * fh) { (final[it] * 255f + 0.5f).toInt().toByte() }

        return spot.copy(
            alpha = alpha,
            alphaX = fx0,
            alphaY = fy0,
            alphaWidth = fw,
            alphaHeight = fh,
            alphaScale = s
        )
    }

    /** שקע קטן במסכה של חלון (השתקפות, קורה, אגרטל על האדן) הוא טעות: פתח הוא צורה קמורה. שקע גדול (קיר שמסתיר) נשאר */
    private fun straight(mask: BooleanArray, w: Int, h: Int): BooleanArray {
        val pts = ArrayList<IntArray>()
        for (y in 0 until h) {
            val first = (0 until w).firstOrNull { mask[y * w + it] } ?: continue
            val last = (w - 1 downTo 0).first { mask[y * w + it] }
            pts.add(intArrayOf(first, y)); pts.add(intArrayOf(last, y))
        }
        if (pts.size < 6) return mask
        pts.sortWith(compareBy({ it[0] }, { it[1] }))
        fun half(list: List<IntArray>): List<IntArray> {
            val out = ArrayList<IntArray>()
            for (p in list) {
                while (out.size >= 2) {
                    val a = out[out.size - 2]
                    val b = out[out.size - 1]
                    if ((b[0] - a[0]).toLong() * (p[1] - a[1]) - (b[1] - a[1]).toLong() * (p[0] - a[0]) > 0) break
                    out.removeAt(out.size - 1)
                }
                out.add(p)
            }
            return out
        }
        // בכל עמודה: הקצה העליון והתחתון של הצורה הקמורה
        val top = half(pts)
        val bottom = half(pts.asReversed()).asReversed()
        fun at(line: List<IntArray>, x: Int): Float {
            for (i in 1 until line.size) if (line[i][0] >= x) {
                val a = line[i - 1]
                val b = line[i]
                return if (b[0] == a[0]) b[1].toFloat() else a[1] + (b[1] - a[1]) * (x - a[0]).toFloat() / (b[0] - a[0])
            }
            return line.last()[1].toFloat()
        }
        // שקע צר מהחלון (או כזה שכמעט לא משנה) נסגר. שקע רחב הוא קיר או רהיט שבאמת מסתיר
        val first = pts.first()[0]
        val last = pts.last()[0]
        val out = mask.copyOf()
        val count = mask.count { it }
        val missing = IntArray(w)
        for (x in first..last) for (y in at(top, x).toInt()..at(bottom, x).toInt()) if (y in 0 until h && !mask[y * w + x]) missing[x]++
        val all = missing.sum() <= count * MAX_DENT
        var x = first
        while (x <= last) {
            if (missing[x] <= h / 20) { x++; continue }
            var e = x
            while (e <= last && missing[e] > h / 20) e++
            if (all || e - x < (last - first) * MAX_DENT_WIDTH) for (c in x until e) for (y in at(top, c).toInt()..at(bottom, c).toInt()) if (y in 0 until h) out[y * w + c] = true
            x = e
        }
        return out
    }
}
