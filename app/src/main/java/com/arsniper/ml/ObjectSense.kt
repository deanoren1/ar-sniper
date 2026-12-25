package com.arsniper.ml

import com.arsniper.game.spots.HidingSpot

/**
 * האם מסכה היא באמת עצם שעומד לפני מה שסביבו, לפי העומק ולא לפי השם שהמודל נתן לה.
 * נלמד מהשוואה של סימונים ידניים לזיהוי האוטומטי: הרבה עצמים טובים (ארונית, גדר לוחות, סלע, גזע)
 * נמצאו ונפסלו רק כי הסגמנטציה קראה להם "קיר", "בניין" או "אדמה".
 * Kotlin טהור, בלי תלות ב-Android.
 */
object ObjectSense {

    /** כמה תאים פנימה ואיזה מרחק החוצה מודדים בכל צד של הקצה */
    private const val INSIDE = 2
    private const val OUTSIDE = 4

    /** מה שמחוץ לקצה רחוק לפחות פי זה: הקצה הוא מדרגת עומק */
    private const val STEP = 1.12f

    /** מה שמחוץ לקצה קרוב יותר (עצם אחר מסתיר את הקצה): הקצה לא אומר כלום */
    private const val NEARER = 0.92f

    class Sense(val sides: Float, val bothSides: Boolean, val rows: Int)

    /** sides = חלק מקצות הצד של המסכה שמעבר להם העומק קופץ אחורה */
    fun measure(a: SceneAnalysis, spot: HidingSpot): Sense = measure(
        a, spot.maskWidth, spot.maskHeight - spot.skirtCells.coerceIn(0, spot.maskHeight - 1), spot.cellX, spot.cellY
    ) { lx, ly -> spot.mask[ly * spot.maskWidth + lx] }

    /** אותה מדידה למסכה בגודל כל רשת הניתוח */
    fun measure(a: SceneAnalysis, grid: BooleanArray): Sense = measure(a, a.width, a.height, 0, 0) { x, y -> grid[y * a.width + x] }

    private inline fun measure(a: SceneAnalysis, w: Int, h: Int, x0: Int, y0: Int, mask: (Int, Int) -> Boolean): Sense {
        val out = IntArray(2)
        val all = IntArray(2)
        var rows = 0
        for (ly in 0 until h) {
            var first = -1
            var last = -1
            for (lx in 0 until w) if (mask(lx, ly)) { if (first < 0) first = lx; last = lx }
            if (first < 0) continue
            rows++
            val y = y0 + ly
            if (y !in 0 until a.height) continue
            for (side in 0..1) {
                val edge = x0 + (if (side == 0) first else last)
                val dir = if (side == 0) -1 else 1
                val inX = (edge - dir * minOf(INSIDE, (last - first) / 2)).coerceIn(0, a.width - 1)
                val outX = edge + dir * OUTSIDE
                if (outX !in 0 until a.width) continue
                val dIn = a.depth[y * a.width + inX]
                val dOut = a.depth[y * a.width + outX]
                if (!dIn.isFinite() || !dOut.isFinite() || dIn <= 0f || dOut < dIn * NEARER) continue
                all[side]++
                if (dOut > dIn * STEP) out[side]++
            }
        }
        val n = all[0] + all[1]
        if (n < 6) return Sense(0f, false, rows)
        val both = (0..1).all { all[it] * 4 < rows || out[it] >= all[it] * 0.5f }
        return Sense((out[0] + out[1]).toFloat() / n, both, rows)
    }
}
