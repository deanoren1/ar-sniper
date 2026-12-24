package com.arsniper.ml

import com.arsniper.game.spots.HidingSpot
import java.io.File

/**
 * מחבואים (חלונות, עצמים) שהיוצר כיבה ביד במסך הסצנה (מצב SPOTS, לחיצה על מחבוא).
 * למשל חלון עם מעקה שהמודל לא זיהה: המפלצת צצה מעל המעקה ונראית תלויה.
 * נשמר כנקודות בתמונה (0..1), כי מספרי המחבואים עלולים להשתנות כשהזיהוי משתנה.
 */
object SpotsOff {
    fun file(dir: File, key: String): File = File(dir, "spotsoff_$key.txt")

    fun load(dir: File, key: String): List<Pair<Float, Float>> = try {
        val f = file(dir, key)
        if (!f.exists()) emptyList() else f.readLines().mapNotNull { line ->
            val p = line.split(",")
            if (p.size == 2) (p[0].toFloatOrNull() ?: return@mapNotNull null) to (p[1].toFloatOrNull() ?: return@mapNotNull null) else null
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun save(dir: File, key: String, points: List<Pair<Float, Float>>) {
        val f = file(dir, key)
        // ריק נשמר כקובץ ריק (לא נמחק), כדי שתיקון אפוי של השלב לא יחזור אחרי ש-ALL ON איפס אותו
        f.writeText(points.joinToString("\n") { "${it.first},${it.second}" })
    }

    /** הנקודה (0..1 בתמונה) בתוך המסכה של המחבוא */
    fun contains(spot: HidingSpot, nx: Float, ny: Float): Boolean {
        val cx = (nx * spot.gridWidth).toInt() - spot.cellX
        val cy = (ny * spot.gridHeight).toInt() - spot.cellY
        if (cx < 0 || cy < 0 || cx >= spot.maskWidth || cy >= spot.maskHeight) return false
        return spot.mask[cy * spot.maskWidth + cx]
    }

    fun isOff(spot: HidingSpot, points: List<Pair<Float, Float>>): Boolean = points.any { contains(spot, it.first, it.second) }

    /** טקסט להעתקה (להכניס את הכיבוי לשלב רשמי) */
    fun exportText(name: String, points: List<Pair<Float, Float>>): String =
        "SNAPBOO SPOTS OFF $name\n" + points.joinToString(";") { "%.4f,%.4f".format(it.first, it.second) }
}
