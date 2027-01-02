package com.arsniper.game.spots

/** סוג מקום הסתתרות */
enum class SpotKind {
    /** עצם שמאחוריו מסתתרים ומציצים מהצד (פח, ארגז, רכב, עמוד...) */
    COVER,

    /** פתח שבו האויב מופיע בתוכו (חלון, דלת) */
    WINDOW
}

/**
 * מקום הסתתרות שזוהה אוטומטית בתמונה: רכיב רציף של עצם מסוג מסוים.
 * המסכה הגסה נשמרת ברשת הניתוח (גריד), רק בתוך המלבן התוחם, וכל הקואורדינטות החיצוניות
 * מנורמלות לתמונה (0..1).
 * אחרי ליטוש, יש גם alpha: מסכה רכה (0..255) ברזולוציה גבוהה פי alphaScale מהרשת,
 * שמתחילה בנקודה (alphaX, alphaY) ברזולוציה הגבוהה. היא משמשת לציור ולבדיקת פגיעה.
 */
data class HidingSpot(
    val id: Int,
    val kind: SpotKind,
    val classIndex: Int,
    val gridWidth: Int,
    val gridHeight: Int,
    val cellX: Int,
    val cellY: Int,
    val maskWidth: Int,
    val maskHeight: Int,
    val mask: BooleanArray,
    val cellCount: Int,
    /** עומק חציוני במטרים */
    val depth: Float,
    val alpha: ByteArray? = null,
    val alphaX: Int = 0,
    val alphaY: Int = 0,
    val alphaWidth: Int = 0,
    val alphaHeight: Int = 0,
    val alphaScale: Int = 1,
    /** כמה תאי "חצאית" נוספו למסכה מתחת לעצם (מסתירה רגליים וצל, אבל אינה חלק מהעצם עצמו) */
    val skirtCells: Int = 0,
    /** סומן ביד ביצירה (ADD WINDOW): עוקף את הבדיקות האוטומטיות (חלון בהיר, מעקה) */
    val manual: Boolean = false,
    /** היוצר סימן את העצם ביד (OBJ): מפלצות משתמשות בו גם אם הוא לא עומד על הרצפה (צמח על אדן, כרית, אהיל) */
    val userMarked: Boolean = false,
    /** עצם בולט שלא נוגע ברצפה (עמוד שהבסיס שלו בצמחים): לא מחבוא, רק מסתיר לפי העומק את מי שעובר מאחוריו */
    val coverOnly: Boolean = false,
    /** העומק מאשר שהעצם עומד לפני מה שסביבו (ObjectSense): אפשר לסמוך עליו כמעט כמו על סימון ידני */
    val standsOut: Boolean = false,
    /** קו המתאר כבר מדויק (סימוני השלבים, SAM בתקריב על כל עצם): רק נצמד לקו בתמונה, בלי ללמוד צבעים מחדש */
    val exact: Boolean = false
) {
    val minX: Float get() = cellX.toFloat() / gridWidth
    val maxX: Float get() = (cellX + maskWidth).toFloat() / gridWidth
    val minY: Float get() = cellY.toFloat() / gridHeight
    val maxY: Float get() = (cellY + maskHeight).toFloat() / gridHeight

    // --- נתוני הציור: המסכה המלוטשת אם יש, אחרת המסכה הגסה ---

    /** גודל היחידה של מסכת הציור ביחס לתא רשת (1 = תא רשת) */
    val drawScale: Int get() = if (alpha != null) alphaScale else 1
    val drawX: Int get() = if (alpha != null) alphaX else cellX
    val drawY: Int get() = if (alpha != null) alphaY else cellY
    val drawWidth: Int get() = if (alpha != null) alphaWidth else maskWidth
    val drawHeight: Int get() = if (alpha != null) alphaHeight else maskHeight

    /** גבולות מסכת הציור, מנורמלים לתמונה */
    val drawMinX: Float get() = drawX.toFloat() / (gridWidth * drawScale)
    val drawMaxX: Float get() = (drawX + drawWidth).toFloat() / (gridWidth * drawScale)
    val drawMinY: Float get() = drawY.toFloat() / (gridHeight * drawScale)
    val drawMaxY: Float get() = (drawY + drawHeight).toFloat() / (gridHeight * drawScale)

    /** מסכת הציור: ערך אלפא 0..255 לכל פיקסל, בגודל drawWidth x drawHeight */
    fun drawAlpha(): ByteArray =
        alpha ?: ByteArray(mask.size) { if (mask[it]) -1 else 0 }

    /** האם נקודה בתמונה (מנורמלת) נמצאת בתוך העצם */
    fun contains(nx: Float, ny: Float): Boolean {
        val a = alpha
        if (a != null) {
            val localX = (nx * gridWidth * alphaScale).toInt() - alphaX
            val localY = (ny * gridHeight * alphaScale).toInt() - alphaY
            if (localX < 0 || localX >= alphaWidth || localY < 0 || localY >= alphaHeight) return false
            return (a[localY * alphaWidth + localX].toInt() and 0xFF) >= 128
        }
        val localX = (nx * gridWidth).toInt() - cellX
        val localY = (ny * gridHeight).toInt() - cellY
        if (localX < 0 || localX >= maskWidth || localY < 0 || localY >= maskHeight) return false
        return mask[localY * maskWidth + localX]
    }

    /** הקצה הצדדי בשורה מסוימת (מנורמל), לפי המסכה המלוטשת אם יש. fromLeft = הקצה השמאלי. null אם אין שם עצם */
    fun rowEdge(ny: Float, fromLeft: Boolean): Float? {
        val a = alpha
        if (a != null) {
            val y = (ny * gridHeight * alphaScale).toInt() - alphaY
            if (y !in 0 until alphaHeight) return null
            val line = if (fromLeft) 0 until alphaWidth else alphaWidth - 1 downTo 0
            val x = line.firstOrNull { (a[y * alphaWidth + it].toInt() and 0xFF) >= 128 } ?: return null
            return (alphaX + if (fromLeft) x else x + 1).toFloat() / (gridWidth * alphaScale)
        }
        val y = (ny * gridHeight).toInt() - cellY
        if (y !in 0 until maskHeight) return null
        val line = if (fromLeft) 0 until maskWidth else maskWidth - 1 downTo 0
        val x = line.firstOrNull { mask[y * maskWidth + it] } ?: return null
        return (cellX + if (fromLeft) x else x + 1).toFloat() / gridWidth
    }

    /** הקצה העליון של העצם בעמודה מסוימת (מנורמל), או null אם אין שם עצם */
    fun columnTop(nx: Float): Float? {
        val a = alpha
        if (a != null) {
            // לפי הקצה המלוטש, שבו המפלצת באמת נחתכת
            val x = (nx * gridWidth * alphaScale).toInt() - alphaX
            if (x in 0 until alphaWidth) for (y in 0 until alphaHeight) {
                if ((a[y * alphaWidth + x].toInt() and 0xFF) >= 128) return (alphaY + y).toFloat() / (gridHeight * alphaScale)
            }
        }
        val localX = ((nx * gridWidth).toInt() - cellX).coerceIn(0, maskWidth - 1)
        for (localY in 0 until maskHeight) {
            if (mask[localY * maskWidth + localX]) {
                return (cellY + localY).toFloat() / gridHeight
            }
        }
        return null
    }

    /**
     * הקצה התחתון האמיתי של העצם בעמודה מסוימת (מנורמל), או null אם אין שם עצם.
     * בלי ה"חצאית": זה המקום שבו העצם נוגע ברצפה, ושם עומדות רגלי דמות שמסתתרת מאחוריו.
     */
    fun columnBottom(nx: Float): Float? {
        val localX = ((nx * gridWidth).toInt() - cellX).coerceIn(0, maskWidth - 1)
        for (localY in maskHeight - 1 downTo 0) {
            if (mask[localY * maskWidth + localX]) {
                val rows = (localY + 1 - skirtCells).coerceAtLeast(1)
                return (cellY + rows).toFloat() / gridHeight
            }
        }
        return null
    }
}