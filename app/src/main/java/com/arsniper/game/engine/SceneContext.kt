package com.arsniper.game.engine

import com.arsniper.game.model.WorldMapper
import com.arsniper.game.spots.HidingSpot
import com.arsniper.ml.Ade20kClasses
import com.arsniper.ml.SceneAnalysis

/**
 * מה שהמנוע יודע על הסצנה: ניתוח התמונה, מקומות ההסתתרות והמרת קואורדינטות.
 * כל הפונקציות כאן מקבלות קואורדינטות עולם (0..1 ביחס למסך).
 */
class SceneContext(
    val analysis: SceneAnalysis,
    val spots: List<HidingSpot>,
    val mapper: WorldMapper,
    /** בהירות התמונה (0..255) ברזולוציית רשת הניתוח, להתאמת הצבע של האויבים לתאורה (אופציונלי) */
    private val luma: ByteArray? = null,
    /** טווח ה-x (בעולם) שמותר ללכת בו: בפנורמה 360 המפלצות נשארות באמצע, וההרחבות בקצוות הן רק להמשכיות הציור */
    private val walkMinX: Float = 0.04f,
    private val walkMaxX: Float = 0.96f,
    /** רצפה שסומנה ביד (גוברת על הזיהוי): 1 = רצפה, 2 = לא רצפה */
    private val paint: com.arsniper.ml.FloorPaint? = null
) {

    private val walkable = BooleanArray(256).also { table ->
        for (name in WALKABLE_NAMES) {
            val index = Ade20kClasses.NAMES.indexOf(name)
            if (index >= 0) table[index] = true
        }
    }

    /** האם אפשר לעמוד על הנקודה הזו (כביש, מדרכה, רצפה, אדמה...) */
    fun isWalkable(worldX: Float, worldY: Float): Boolean {
        if (worldX < walkMinX || worldX > walkMaxX || worldY < 0.04f || worldY > 0.98f) return false
        val px = mapper.photoX(worldX)
        val py = mapper.photoY(worldY)
        when (paint?.at(px, py) ?: 0) {
            com.arsniper.ml.FloorPaint.FLOOR -> return true
            com.arsniper.ml.FloorPaint.NOT_FLOOR -> return false
        }
        return walkable[analysis.labelAt(px, py) and 0xFF]
    }

    /**
     * רצפה לפי הזיהוי בלבד (בלי רצפה שנוספה ביד, אבל כן בלי מה שסומן "לא רצפה"): לחישוב קו האופק.
     * רצפה מוגבהת שנוספה ביד לא באותו מישור כמו הרצפה הראשית, ולא צריכה להזיז את האופק של כל הסצנה.
     */
    /**
     * נקודות (בעולם) על הרצפה שסומנה ביד כ"רצפה" (דגימה בכל רשת הסימון). ריק אם לא סומן.
     * בלי זה דמויות לא היו מגיעות לרצפה מוגבהת: הן נכנסות מקצה הרצפה הרחוק או מהצדדים, והולכות רק על הרצפה הרציפה.
     */
    val paintedFloor: List<Pair<Float, Float>> by lazy {
        val p = paint ?: return@lazy emptyList<Pair<Float, Float>>()
        val out = ArrayList<Pair<Float, Float>>()
        val step = maxOf(1, p.height / 60)
        var y = 0
        while (y < p.height) {
            var x = 0
            while (x < p.width) {
                if (p.cells[y * p.width + x].toInt() == com.arsniper.ml.FloorPaint.FLOOR) {
                    val wx = mapper.worldX((x + 0.5f) / p.width)
                    val wy = mapper.worldY((y + 0.5f) / p.height)
                    if (wx in walkMinX..walkMaxX && wy in 0.06f..0.95f) out.add(wx to wy)
                }
                x += step
            }
            y += step
        }
        out
    }

    fun isLabelWalkable(worldX: Float, worldY: Float): Boolean {
        if (worldX < walkMinX || worldX > walkMaxX || worldY < 0.04f || worldY > 0.98f) return false
        val px = mapper.photoX(worldX)
        val py = mapper.photoY(worldY)
        if ((paint?.at(px, py) ?: 0) == com.arsniper.ml.FloorPaint.NOT_FLOOR) return false
        return walkable[analysis.labelAt(px, py) and 0xFF]
    }

    /** האם הנקודה בתוך התחום שמותר ללכת בו (בלי לבדוק את סוג הקרקע) */
    fun inWalkBounds(worldX: Float, worldY: Float): Boolean =
        worldX >= walkMinX && worldX <= walkMaxX && worldY >= 0.04f && worldY <= 0.98f

    /** עומק במטרים בנקודה */
    fun depthAt(worldX: Float, worldY: Float): Float =
        analysis.depthAt(mapper.photoX(worldX), mapper.photoY(worldY))

    val hasLuma: Boolean get() = luma != null

    /** בהירות התמונה סביב נקודה (0..1): ממוצע על חלון קטן, או 0.7 אם אין נתונים */
    fun lumaAt(worldX: Float, worldY: Float): Float {
        val data = luma ?: return 0.7f
        val cx = (mapper.photoX(worldX) * analysis.width).toInt()
        val cy = (mapper.photoY(worldY) * analysis.height).toInt()
        var sum = 0
        var count = 0
        for (dy in -4..4 step 2) {
            for (dx in -4..4 step 2) {
                val x = (cx + dx).coerceIn(0, analysis.width - 1)
                val y = (cy + dy).coerceIn(0, analysis.height - 1)
                sum += data[y * analysis.width + x].toInt() and 0xFF
                count++
            }
        }
        return sum / (count * 255f)
    }

    /** האם הנקודה נמצאת בתוך העצם של מקום ההסתתרות */
    fun spotContains(spot: HidingSpot, worldX: Float, worldY: Float): Boolean =
        spot.contains(mapper.photoX(worldX), mapper.photoY(worldY))

    private val floorTouch = HashMap<Int, Boolean>()

    /** האם העצם עומד בעצמו על הרצפה (ולא מונח על רהיט, אדן או קיר) */
    fun touchesFloor(spot: HidingSpot): Boolean = floorTouch.getOrPut(spot.id) {
        com.arsniper.game.spots.HidingSpotFinder.standsOnFloor(analysis, spot)
    }

    private val compact = HashMap<Int, Float>()

    /** העומק האמצעי של עצם שלא נמשך לעומק, או NaN לעצם ארוך (מעקה, גדר, שורת שיחים) שחלקו קרוב וחלקו רחוק */
    fun compactDepth(spot: HidingSpot): Float = compact.getOrPut(spot.id) {
        val values = ArrayList<Float>()
        val rows = spot.maskHeight - spot.skirtCells.coerceIn(0, spot.maskHeight - 1)
        for (ly in 0 until rows) for (lx in 0 until spot.maskWidth) {
            if (!spot.mask[ly * spot.maskWidth + lx]) continue
            val x = ((spot.cellX + lx + 0.5f) / spot.gridWidth * analysis.width).toInt().coerceIn(0, analysis.width - 1)
            val y = ((spot.cellY + ly + 0.5f) / spot.gridHeight * analysis.height).toInt().coerceIn(0, analysis.height - 1)
            val d = analysis.depth[y * analysis.width + x]
            if (d.isFinite() && d > 0f) values.add(d)
        }
        if (values.size < 12) return@getOrPut Float.NaN
        values.sort()
        val near = values[values.size * 15 / 100]
        val far = values[values.size * 85 / 100]
        if (far > near * COMPACT_DEPTH_RATIO) Float.NaN else values[values.size / 2]
    }

    private val resting = HashMap<Long, Boolean>()

    /**
     * האם העצם מונח על base (צמח על שולחן, כרית על ספה): לא עומד על הרצפה, ומתחת לתחתית שלו (או בתוכה)
     * נמצא base ברוב העמודות
     */
    fun restsOn(spot: HidingSpot, base: HidingSpot): Boolean {
        if (spot === base || touchesFloor(spot)) return false
        return resting.getOrPut((spot.id.toLong() shl 32) or (base.id.toLong() and 0xFFFFFFFFL)) {
            var samples = 0
            var on = 0
            for (i in 0 until 7) {
                val nx = spot.minX + (spot.maxX - spot.minX) * (0.2f + 0.1f * i)
                val bottom = spot.columnBottom(nx) ?: continue
                samples++
                if (base.contains(nx, bottom + 0.01f) || base.contains(nx, bottom + 0.03f) || base.contains(nx, bottom - 0.02f)) on++
            }
            samples > 0 && on * 2 >= samples
        }
    }

    companion object {
        /** עד איזה יחס בין הקצה הרחוק לקרוב עצם נחשב עומד במקום אחד (מריצה 1.3, מעקה לאורך תעלה מעל 2) */
        private const val COMPACT_DEPTH_RATIO = 1.55f

        val WALKABLE_NAMES = listOf(
            "road", "sidewalk", "floor", "earth", "path", "grass", "field",
            "sand", "dirt track", "land", "runway", "rug"
        )
    }
}
