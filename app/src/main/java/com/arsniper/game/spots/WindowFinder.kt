package com.arsniper.game.spots

import com.arsniper.ml.Ade20kClasses
import com.arsniper.ml.SceneAnalysis
import kotlin.math.max

/**
 * חלונות ופתחים שהמודל לא סיווג כ"חלון": בלילה (ולפעמים ביום) המודל מסמן זכוכית של דלת בקשת
 * או חלון קטן כחלק מ"בניין". כאן מחפשים בתוך הקירות כתם כהה בהרבה מהקיר שסביבו, בצורה של
 * מלבן או קשת, שמוקף בקיר משמאל, מימין ומלמעלה. Kotlin טהור.
 */
object WindowFinder {

    private val WALL_NAMES = listOf("wall", "building", "house", "skyscraper")

    /** פתח כהה יכול להיות מסווג גם כחלון או דלת (כשהמודל לא הצליח לסגור אותו לחלון שלם) */
    private val OPENING_NAMES = listOf("windowpane", "door", "screen door")

    /**
     * מה שמותר מסביב לפתח בחזית: קיר, וגם תריסים, מעקה מרפסת, אדניות ופרחים.
     * קודם רק קיר נחשב, ופתח בין שני תריסים פתוחים (רוב החלונות בחזית איטלקית) נפסל
     */
    private val FACADE_NAMES = WALL_NAMES + OPENING_NAMES + listOf(
        "blind", "shutter", "railing", "bannister", "awning", "plant", "flower", "pot", "column", "signboard"
    )

    /** תא כהה מ-DARK_RATIO כפול הבהירות הממוצעת של הקיר סביבו הוא מועמד לפתח */
    private const val DARK_RATIO = 0.5f

    /** הרבע הכהה של פתח אמיתי: לא בהיר מ-(יחס * בהירות הקיר + בסיס) */
    private const val OPENING_P25_RATIO = 0.12f
    private const val OPENING_P25_BASE = 8f

    /** פתח לא בהיר מזה (0..255) גם כשהקיר בהיר מאוד */
    private const val MAX_OPENING_LUMA = 75

    /** קיר כהה מזה (0..255) בממוצע: אין ניגודיות לסמוך עליה (תמונה חשוכה לגמרי) */
    private const val MIN_WALL_LUMA = 28f

    /** רדיוס הסביבה לחישוב בהירות הקיר, כחלק מרוחב הרשת */
    private const val NEIGHBORHOOD = 0.06f

    private const val MIN_AREA_FRACTION = 0.0015f
    private const val MAX_AREA_FRACTION = 0.05f
    private const val MIN_SIDE_CELLS = 8

    /** כמה מהמלבן התוחם הכתם ממלא (מלבן/קשת ממלאים הרבה; צל או סדק לא) */
    private const val MIN_FILL = 0.55f

    /** גובה/רוחב מותר */
    private const val MIN_ASPECT = 0.5f
    private const val MAX_ASPECT = 3.5f

    /** חלק מהמסגרת (שמאל, ימין, למעלה) שחייב להיות קיר */
    private const val MIN_WALL_RING = 0.6f

    private const val MAX_WINDOWS = 12

    /**
     * מחפש פתחים. luma = בהירות לכל תא ברשת הניתוח. existing = מחבואים שכבר נמצאו (לא מוסיפים חלון עליהם).
     * firstId = המספר של החלון הראשון שנוסף.
     */
    fun find(analysis: SceneAnalysis, luma: ByteArray, existing: List<HidingSpot>, firstId: Int): List<HidingSpot> {
        val w = analysis.width
        val h = analysis.height
        val total = w * h
        if (luma.size != total) return emptyList()

        val wallLabel = BooleanArray(256)
        for (n in WALL_NAMES) { val i = Ade20kClasses.NAMES.indexOf(n); if (i in 0..255) wallLabel[i] = true }
        val openingLabel = BooleanArray(256)
        for (n in OPENING_NAMES) { val i = Ade20kClasses.NAMES.indexOf(n); if (i in 0..255) openingLabel[i] = true }
        val facadeLabel = BooleanArray(256)
        for (n in FACADE_NAMES) { val i = Ade20kClasses.NAMES.indexOf(n); if (i in 0..255) facadeLabel[i] = true }
        // בהירות הקיר מחושבת רק מהקיר עצמו
        val wall = BooleanArray(total) { wallLabel[analysis.labelIndex(it)] }
        // מועמד לפתח: תא של קיר, חלון או דלת
        val host = BooleanArray(total) { val l = analysis.labelIndex(it); wallLabel[l] || openingLabel[l] }
        val facade = BooleanArray(total) { facadeLabel[analysis.labelIndex(it)] }

        // בהירות ממוצעת של הקיר סביב כל תא (תמונה אינטגרלית של בהירות ושל מספר תאי קיר)
        val sum = DoubleArray((w + 1) * (h + 1))
        val cnt = IntArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0.0
            var rowCnt = 0
            for (x in 0 until w) {
                val i = y * w + x
                if (wall[i]) { rowSum += (luma[i].toInt() and 0xFF); rowCnt++ }
                val o = (y + 1) * (w + 1) + (x + 1)
                sum[o] = sum[o - (w + 1)] + rowSum
                cnt[o] = cnt[o - (w + 1)] + rowCnt
            }
        }
        val r = max(6, (w * NEIGHBORHOOD).toInt())
        val candidate = BooleanArray(total)
        for (y in 0 until h) {
            val y0 = max(0, y - r)
            val y1 = minOf(h, y + r + 1)
            for (x in 0 until w) {
                val i = y * w + x
                if (!host[i]) continue
                val x0 = max(0, x - r)
                val x1 = minOf(w, x + r + 1)
                val a = y1 * (w + 1) + x1
                val b = y0 * (w + 1) + x1
                val c = y1 * (w + 1) + x0
                val d = y0 * (w + 1) + x0
                val n = cnt[a] - cnt[b] - cnt[c] + cnt[d]
                if (n < 20) continue
                val mean = ((sum[a] - sum[b] - sum[c] + sum[d]) / n).toFloat()
                if (mean < MIN_WALL_LUMA) continue
                val v = luma[i].toInt() and 0xFF
                // פתח אמיתי כהה מאוד (חדר חשוך מאחוריו). תריס עץ סגור כהה רק במעט מהקיר ולא נכנס
                if (v < mean * DARK_RATIO && v < MAX_OPENING_LUMA) candidate[i] = true
            }
        }
        // מחברים חלקים קרובים (מסגרת או סורג בתוך החלון) ומנקים נקודות בודדות
        val joined = MaskTools.open(MaskTools.close(candidate, w, h, 1), w, h, 1)

        val minCells = max(40, (total * MIN_AREA_FRACTION).toInt())
        val maxCells = (total * MAX_AREA_FRACTION).toInt()
        val visited = BooleanArray(total)
        val queue = IntArray(total)
        val found = ArrayList<HidingSpot>()

        for (start in 0 until total) {
            if (visited[start] || !joined[start]) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true
            var minX = w; var maxX = -1; var minY = h; var maxY = -1
            while (head < tail) {
                val p = queue[head++]
                val x = p % w
                val y = p / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x > 0 && !visited[p - 1] && joined[p - 1]) { visited[p - 1] = true; queue[tail++] = p - 1 }
                if (x < w - 1 && !visited[p + 1] && joined[p + 1]) { visited[p + 1] = true; queue[tail++] = p + 1 }
                if (y > 0 && !visited[p - w] && joined[p - w]) { visited[p - w] = true; queue[tail++] = p - w }
                if (y < h - 1 && !visited[p + w] && joined[p + w]) { visited[p + w] = true; queue[tail++] = p + w }
            }
            val count = tail
            if (count < minCells || count > maxCells) continue
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            if (bw < MIN_SIDE_CELLS || bh < MIN_SIDE_CELLS) continue
            if (count < bw * bh * MIN_FILL) continue
            val aspect = bh.toFloat() / bw
            if (aspect < MIN_ASPECT || aspect > MAX_ASPECT) continue
            // לא נוגע בשוליים של התמונה (פתח חתוך, או סתם אזור חשוך בקצה)
            if (minX < 3 || minY < 3 || maxX > w - 4) continue
            if (wallRing(facade, w, h, minX, maxX, minY, maxY) < MIN_WALL_RING) continue

            // פתח אמיתי (חלון פתוח לחדר חשוך) שחור כמעט לגמרי ברובו. תריס סגור, אדנית או זכוכית שמשקפת
            // כהים רק בינונית: הרבע הכהה שלהם עדיין בהיר יחסית לקיר
            val values = IntArray(count) { luma[queue[it]].toInt() and 0xFF }
            values.sort()
            val p25 = values[count / 4]
            val ax0 = max(0, minX - r); val ax1 = minOf(w, maxX + r + 1)
            val ay0 = max(0, minY - r); val ay1 = minOf(h, maxY + r + 1)
            val na = cnt[ay1 * (w + 1) + ax1] - cnt[ay0 * (w + 1) + ax1] - cnt[ay1 * (w + 1) + ax0] + cnt[ay0 * (w + 1) + ax0]
            if (na > 0) {
                val wallMean = ((sum[ay1 * (w + 1) + ax1] - sum[ay0 * (w + 1) + ax1] - sum[ay1 * (w + 1) + ax0] + sum[ay0 * (w + 1) + ax0]) / na).toFloat()
                if (p25 > OPENING_P25_RATIO * wallMean + OPENING_P25_BASE) continue
            }

            val mask = BooleanArray(bw * bh)
            for (i in 0 until count) {
                val p = queue[i]
                mask[(p / w - minY) * bw + (p % w - minX)] = true
            }
            val filled = MaskTools.fillHoles(mask, bw, bh, bw * bh / 3)
            var cells = 0
            val depths = ArrayList<Float>()
            for (ly in 0 until bh) for (lx in 0 until bw) {
                if (!filled[ly * bw + lx]) continue
                cells++
                if (cells % 4 == 0) {
                    val d = analysis.depth[(minY + ly) * w + (minX + lx)]
                    if (d.isFinite()) depths.add(d)
                }
            }
            depths.sort()
            val spot = HidingSpot(
                id = -1,
                kind = SpotKind.WINDOW,
                classIndex = Ade20kClasses.NAMES.indexOf("windowpane").coerceAtLeast(0),
                gridWidth = w,
                gridHeight = h,
                cellX = minX,
                cellY = minY,
                maskWidth = bw,
                maskHeight = bh,
                mask = filled,
                cellCount = cells,
                depth = if (depths.isEmpty()) Float.NaN else depths[depths.size / 2]
            )
            if (existing.any { overlapShare(spot, it) > 0.3f }) continue
            found.add(spot)
        }

        return found
            .sortedByDescending { it.cellCount }
            .take(MAX_WINDOWS)
            .mapIndexed { index, spot -> spot.copy(id = firstId + index) }
    }

    /** חלק תאי הקיר בפס שמשמאל, מימין ומעל המלבן (2 תאים מחוץ לו) */
    private fun wallRing(wall: BooleanArray, w: Int, h: Int, minX: Int, maxX: Int, minY: Int, maxY: Int): Float {
        var total = 0
        var walls = 0
        fun check(x: Int, y: Int) {
            if (x < 0 || y < 0 || x >= w || y >= h) return
            total++
            if (wall[y * w + x]) walls++
        }
        for (y in minY..maxY) { check(minX - 2, y); check(maxX + 2, y) }
        for (x in minX..maxX) check(x, minY - 2)
        return if (total == 0) 0f else walls.toFloat() / total
    }

    /** איזה חלק מ-inner נמצא בתוך outer */
    private fun overlapShare(inner: HidingSpot, outer: HidingSpot): Float {
        var total = 0
        var inside = 0
        for (ly in 0 until inner.maskHeight) for (lx in 0 until inner.maskWidth) {
            if (!inner.mask[ly * inner.maskWidth + lx]) continue
            total++
            val nx = (inner.cellX + lx + 0.5f) / inner.gridWidth
            val ny = (inner.cellY + ly + 0.5f) / inner.gridHeight
            if (outer.contains(nx, ny)) inside++
        }
        return if (total == 0) 1f else inside.toFloat() / total
    }
}
