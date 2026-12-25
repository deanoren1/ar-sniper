package com.arsniper.game.engine

import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.spots.HidingSpot
import com.arsniper.game.spots.SpotKind

/**
 * הסתרה לפי עומק: דמות שהולכת על הקרקע נמצאת "מאחורי" עצם אם העצם נוגע ברצפה נמוך יותר במסך
 * מהרגליים שלה (כלומר קרוב יותר למצלמה) והם חופפים. אז העצם מכסה אותה, גם אם הוא לא מקום הסתתרות שלה.
 * אותה הלוגיקה משמשת לציור (מה מכוסה) ולפגיעה (אי אפשר לפגוע במה שמכוסה).
 */
object Occlusion {

    /** חצי רוחב דמות ביחידות רדיוס (הרוחב המקסימלי של מפלצת הוא 3 רדיוסים) */
    private const val HALF_WIDTH_RADII = 1.5f

    /** גובה הדמות ביחידות רדיוס (קצת יותר מגובה מפלצת רגילה) */
    private const val HEIGHT_RADII = 2.5f

    /** כמה (ביחידות גובה מסך) תחתית העצם צריכה להיות מתחת לרגליים כדי שייחשב קרוב יותר */
    private const val MARGIN = 0.03f

    /** תחתית עצם נמוכה מזה בתמונה (0..1): העצם חתוך בקצה התמונה */
    private const val CUT_BY_PHOTO = 0.985f

    /** נקודות דגימה לרוחב הדמות (כחלק מחצי הרוחב) */
    private val SAMPLES = floatArrayOf(-0.6f, -0.3f, 0f, 0.3f, 0.6f)

    /** העצמים שמכסים את הדמות (קרובים אליה יותר וחופפים לה). ריק לדמויות שיוצאות מחלון. */
    fun nearerSpots(scene: SceneContext, enemy: Enemy): List<HidingSpot> {
        // הבוס (Static) גדול ומרחף: אין לו "רגליים על הרצפה", ולכן עצמים בחדר לא חותכים אותו
        if (enemy.kind == EnemyKind.Static) return emptyList()
        if (enemy.kind == EnemyKind.Window) return inFrontOfWindow(scene, enemy)
        // מציץ שעולה מאחורי עצם (פח, ספה): העצם שלו חותך אותו מלמטה, ועצם אחר שעומד לפניו (קרטונים ליד הפח)
        // מכסה אותו גם כן. הרגליים נמדדות בנקודת ההצצה (מאחורי העצם), לא במיקום הנוכחי שעולה ויורד
        val rising = enemy.kind == EnemyKind.Peek && enemy.hidePos.y != enemy.peekPos.y
        val mapper = scene.mapper
        val aspect = mapper.screenAspect
        val x = enemy.position.x
        val feetY = (if (rising) enemy.peekPos.y else enemy.position.y) + enemy.radius
        val halfWidth = HALF_WIDTH_RADII * enemy.radius / aspect
        val headY = feetY - HEIGHT_RADII * enemy.radius

        val result = ArrayList<HidingSpot>()
        var feet = Float.NaN
        for (spot in scene.spots) {
            if (spot === enemy.spot || spot.kind == SpotKind.WINDOW) continue

            // חפיפה אופקית ואנכית עם הדמות
            if (mapper.worldX(spot.maxX) < x - halfWidth || mapper.worldX(spot.minX) > x + halfWidth) continue
            if (mapper.worldY(spot.maxY) < headY || mapper.worldY(spot.minY) > feetY) continue

            // עצם שלא עומד על הרצפה (עמוד שהבסיס שלו בצמחים): התחתית שלו לא אומרת כלום, רק העומק (נבדק לכל נקודה בנפרד)
            if (spot.coverOnly) {
                if (feet.isNaN()) feet = feetDepth(scene, enemy)
                if (feet.isFinite()) result.add(spot)
                continue
            }

            // העצם נוגע ברצפה מתחת לרגליים, באחת מהעמודות שמתחת לדמות
            var nearer = false
            for (f in SAMPLES) {
                val photoX = mapper.photoX(x + f * halfWidth)
                if (photoX < spot.minX || photoX > spot.maxX) continue
                val bottom = spot.columnBottom(photoX) ?: continue
                // עצם שנחתך בתחתית התמונה ממשיך מתחתיה: הוא תמיד קרוב יותר ממי שעומד בתוך התמונה
                if (mapper.worldY(bottom) > feetY + MARGIN || (bottom >= CUT_BY_PHOTO && feetY < 0.99f)) {
                    nearer = true
                    break
                }
            }
            if (nearer) result.add(spot)
        }
        // מה שמונח על עצם שמסתיר את הדמות (צמח על שולחן, כרית על ספה) מסתיר אותה גם כן, למרות שהוא לא מגיע לרצפה.
        // קודם המפלצת צוירה מעל הצמח שעל השולחן שמאחוריו היא עומדת
        val bases = ArrayList<HidingSpot>()
        // עצם שרק מסתיר לפי עומק לא אומר כלום על מה שמונח עליו
        for (spot in result) if (!spot.coverOnly) bases.add(spot)
        if (rising) enemy.spot?.let { bases.add(it) }
        var i = 0
        while (i < bases.size) {
            val base = bases[i++]
            for (spot in scene.spots) {
                if (spot === enemy.spot || spot.kind == SpotKind.WINDOW || spot in bases) continue
                if (mapper.worldX(spot.maxX) < x - halfWidth || mapper.worldX(spot.minX) > x + halfWidth) continue
                if (!scene.restsOn(spot, base)) continue
                bases.add(spot)
                if (spot !in result) result.add(spot)
            }
        }
        return result
    }

    /**
     * מפלצת בחלון: רק עצמים שהיוצר סימן ביד וחופפים לה (צמחים על האדן, שידה מול החלון) מכסים אותה.
     * החלון נמצא בקיר, ולכן כל מה שסומן לפניו קרוב יותר מהמפלצת שמאחוריו
     */
    private fun inFrontOfWindow(scene: SceneContext, enemy: Enemy): List<HidingSpot> {
        val mapper = scene.mapper
        val half = HALF_WIDTH_RADII * enemy.radius / mapper.screenAspect
        val feetY = enemy.position.y + enemy.radius
        val headY = feetY - HEIGHT_RADII * enemy.radius
        return scene.spots.filter {
            it.userMarked && it.kind != SpotKind.WINDOW && it !== enemy.spot &&
                mapper.worldX(it.maxX) >= enemy.position.x - half && mapper.worldX(it.minX) <= enemy.position.x + half &&
                mapper.worldY(it.maxY) >= headY && mapper.worldY(it.minY) <= feetY
        }
    }

    /**
     * הסף לכיסוי של הדמות על ידי העצם הזה. NaN = כל המסכה מכסה: בחלון, ובעצם שלא עומד על הרצפה בעצמו
     * (צמח על שולחן: העומק שלו לא אומר איפה הרגליים)
     */
    fun limitFor(scene: SceneContext, enemy: Enemy, spot: HidingSpot, feetLimit: Float): Float {
        if (enemy.kind == EnemyKind.Window || (!scene.touchesFloor(spot) && !spot.coverOnly)) return Float.NaN
        if (spot.coverOnly || !feetLimit.isFinite()) return feetLimit
        // עצם שלא נמשך לעומק (מריצה, ארגז) נמצא כולו לפני הדמות או כולו מאחוריה. לפי פיקסלים, הדופן הרחוקה של
        // המריצה לא כיסתה את מי שעבר מאחוריה, וחצי מהמריצה נעלמה
        val middle = scene.compactDepth(spot)
        if (!middle.isFinite()) return feetLimit
        return if (middle < feetLimit / NEARER_RATIO) Float.NaN else 0f
    }

    /** האם הנקודה מכוסה על ידי אחד מהעצמים, כל אחד לפי הסף שלו */
    fun coveredBy(scene: SceneContext, enemy: Enemy, spots: List<HidingSpot>, worldX: Float, worldY: Float, feetLimit: Float): Boolean =
        spots.any { covered(scene, listOf(it), worldX, worldY, limitFor(scene, enemy, it, feetLimit)) }

    /**
     * פיקסל של עצם מכסה את הדמות רק אם הוא עצמו קרוב יותר למצלמה מהרגליים שלה.
     * עצם ארוך (מעקה לאורך תעלה) מתחיל ליד המצלמה ונגמר הרחק: החלק הרחוק שלו, שנמצא ליד הדמות או מאחוריה,
     * לא חותך אותה, גם אם החלק הקרוב שלו באותה עמודה נמוך מהרגליים.
     * יחס: עומק העצם קטן מ-NEARER_RATIO כפול עומק הרגליים (מרווח נגד רעש במפת העומק).
     */
    const val NEARER_RATIO = 0.88f

    /**
     * עומק הרגליים של הדמות במטרים, לפי הרצפה באותה שורה במסך (רצפה שטוחה: אותה שורה = אותו עומק), או NaN.
     * לא לוקחים את העומק בנקודת הרגליים עצמה: כשהדמות מאחורי עצם, שם רואים את העצם, והעומק שלו
     * היה גורם לעצם "לא להיות קרוב יותר" ממנה (מפלצת צוירה מעל מלגזה שעמדה לפניה).
     */
    fun feetDepth(scene: SceneContext, enemy: Enemy): Float {
        val rising = enemy.kind == EnemyKind.Peek && enemy.hidePos.y != enemy.peekPos.y
        val feetY = (if (rising) enemy.peekPos.y else enemy.position.y) + enemy.radius
        val values = ArrayList<Float>()
        var i = -FLOOR_SCAN_STEPS
        while (i <= FLOOR_SCAN_STEPS) {
            val x = enemy.position.x + i * FLOOR_SCAN_WIDTH / FLOOR_SCAN_STEPS
            i++
            if (x < 0f || x > 1f || !scene.isWalkable(x, feetY)) continue
            val d = scene.depthAt(x, feetY)
            if (d.isFinite() && d > 0f) values.add(d)
        }
        if (values.size < 3) return Float.NaN
        values.sort()
        return values[values.size / 2]
    }

    /** חיפוש רצפה לרוחב שורת הרגליים: עד כך (ביחידות רוחב מסך) לכל צד, בכמה צעדים */
    private const val FLOOR_SCAN_WIDTH = 0.3f
    private const val FLOOR_SCAN_STEPS = 15

    /** הסף: פיקסל עצם שעומקו קטן מזה נמצא לפני הדמות. NaN = אין עומק, מסתירים לפי המסכה כולה */
    fun depthLimit(feetDepth: Float): Float =
        if (feetDepth.isFinite() && feetDepth > 0f) feetDepth * NEARER_RATIO else Float.NaN

    /**
     * האם הנקודה (קואורדינטות עולם) נמצאת בתוך אחד מהעצמים, בחלק שלו שקרוב יותר מהדמות.
     * limit = depthLimit(feetDepth). בלי limit: כל המסכה מכסה (כמו קודם).
     */
    fun covered(scene: SceneContext, spots: List<HidingSpot>, worldX: Float, worldY: Float, limit: Float = Float.NaN): Boolean {
        for (spot in spots) {
            if (!scene.spotContains(spot, worldX, worldY)) continue
            if (!limit.isFinite()) return true
            val d = scene.depthAt(worldX, worldY)
            if (!d.isFinite() || d < limit) return true
        }
        return false
    }
}