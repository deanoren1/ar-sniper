package com.arsniper.ml

/**
 * עצמים "שקופים" (מעקה, גדר, מאחז יד): בין הקורות רואים את מה שמאחוריהם.
 * SAM והניקוי של המסכה סוגרים את הרווחים, ואז המסכה כוללת גם את הדשא, המים והמדרכה שמאחורי המעקה,
 * ודמות שעומדת שם נחתכת בכתם גדול. כאן מוציאים מהמסכה את התאים שהמודל סיווג כקרקע או מים.
 * Kotlin טהור.
 */
object SeeThrough {

    private val SEE_THROUGH_NAMES = listOf("railing", "bannister", "fence")

    /** קרקע, מים וצמחייה: מה שרואים בין הקורות ולא שייך למעקה */
    private val GROUND_NAMES = listOf(
        "floor", "earth", "road", "sidewalk", "path", "grass", "sand", "dirt track", "land",
        "field", "water", "river", "sea", "lake", "runway", "rug",
        // צמחייה שנראית בין הקורות (גדה עם עשב, שיחים): לא חלק מהמעקה
        "plant", "tree", "flower", "palm"
    )

    /** אם לפחות חלק כזה מהמסכה מסווג כמעקה/גדר, זה עצם שקוף */
    private const val MIN_SHARE = 0.2f

    private val seeThrough: BooleanArray by lazy { table(SEE_THROUGH_NAMES) }
    private val ground: BooleanArray by lazy { table(GROUND_NAMES) }

    private fun table(names: List<String>): BooleanArray {
        val out = BooleanArray(256)
        for (name in names) {
            val i = Ade20kClasses.NAMES.indexOf(name)
            if (i in 0..255) out[i] = true
        }
        return out
    }

    class Trimmed(val mask: BooleanArray, val width: Int, val height: Int, val x: Int, val y: Int, val count: Int)

    /**
     * מסכה (ברשת הניתוח, במלבן שמתחיל ב-(x0,y0)): אם זה מעקה/גדר, מחזיר אותה בלי תאי הקרקע והמים,
     * חתוכה למלבן החדש. null = לא עצם שקוף, או שלא היה מה להוריד (משתמשים במסכה כמו שהיא).
     */
    fun trim(analysis: SceneAnalysis, mask: BooleanArray, width: Int, height: Int, x0: Int, y0: Int): Trimmed? {
        var total = 0
        var rail = 0
        var removed = 0
        for (ly in 0 until height) {
            for (lx in 0 until width) {
                if (!mask[ly * width + lx]) continue
                val gx = x0 + lx
                val gy = y0 + ly
                if (gx < 0 || gy < 0 || gx >= analysis.width || gy >= analysis.height) continue
                total++
                val label = analysis.labelIndex(gy * analysis.width + gx)
                if (seeThrough[label]) rail++
                if (ground[label]) removed++
            }
        }
        if (total == 0 || rail < total * MIN_SHARE || removed == 0) return null

        var minX = width
        var maxX = -1
        var minY = height
        var maxY = -1
        val kept = BooleanArray(mask.size)
        var count = 0
        for (ly in 0 until height) {
            for (lx in 0 until width) {
                if (!mask[ly * width + lx]) continue
                val gx = (x0 + lx).coerceIn(0, analysis.width - 1)
                val gy = (y0 + ly).coerceIn(0, analysis.height - 1)
                if (ground[analysis.labelIndex(gy * analysis.width + gx)]) continue
                kept[ly * width + lx] = true
                count++
                if (lx < minX) minX = lx
                if (lx > maxX) maxX = lx
                if (ly < minY) minY = ly
                if (ly > maxY) maxY = ly
            }
        }
        if (count == 0) return Trimmed(BooleanArray(0), 0, 0, x0, y0, 0)
        val w = maxX - minX + 1
        val h = maxY - minY + 1
        val out = BooleanArray(w * h)
        for (ly in 0 until h) {
            System.arraycopy(kept, (minY + ly) * width + minX, out, ly * w, w)
        }
        return Trimmed(out, w, h, x0 + minX, y0 + minY, count)
    }
}
