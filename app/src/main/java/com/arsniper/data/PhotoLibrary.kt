package com.arsniper.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.arsniper.ml.AnalysisCache
import java.io.File
import kotlin.math.max

/**
 * הספרייה של MY WORLDS: כל תמונה שאושרה נשמרת, כדי לשחק שוב בלי לצלם מחדש. רק תמונות שלא שוחקו נמחקות לבד (מעל MAX).
 * הניתוח של כל תמונה כבר נשמר בנפרד לפי תוכן הקובץ, אז טעינה חוזרת מהירה.
 */
object PhotoLibrary {

    const val MAX = 40

    private fun dir(context: Context) = File(context.filesDir, "library").apply { mkdirs() }

    /** מפתח התמונה שנשמרה מיד אחרי בחירה מהגלריה, לפני שעברה סקירת אנשים (תוחלף בגרסה המאושרת) */
    // נשמר בקובץ ולא רק בזיכרון: אם התהליך נהרג בזמן הסקירה, העותק שלפני הסקירה עדיין יוחלף (אחרת נוצרה תמונה כפולה)
    private fun pendingFile(context: Context) = File(dir(context), ".pending")

    private fun readPending(context: Context): String? =
        try { pendingFile(context).takeIf { it.exists() }?.readText()?.trim()?.ifEmpty { null } } catch (_: Exception) { null }

    private fun writePending(context: Context, key: String?) {
        try {
            if (key == null) pendingFile(context).delete() else pendingFile(context).writeText(key)
        } catch (_: Exception) {
        }
    }

    fun clearPending(context: Context) { writePending(context, null) }

    /**
     * שומר עותק של התמונה הנוכחית (אם עוד אין כזאת) ומנקה ישנות.
     * finalizing = התמונה עברה סקירת אנשים ואושרה: מסומנת כסקורה, ומחליפה את העותק שנשמר לפני הסקירה.
     */
    fun addCurrent(context: Context, finalizing: Boolean = false) {
        try {
            val current = PhotoRepository.currentFile(context) ?: return
            val key = AnalysisCache.keyFor(current)
            val target = File(dir(context), "$key.jpg")
            if (!target.exists()) current.copyTo(target, overwrite = true)
            target.setLastModified(System.currentTimeMillis())
            if (finalizing) {
                val old = readPending(context)
                if (old != null && old != key) {
                    File(dir(context), "$old.jpg").delete()
                    File(dir(context), "$old.ok").delete()
                    File(dir(context), "$old.pano").delete()
                }
                writePending(context, null)
                File(dir(context), "$key.ok").writeText("2")
            } else {
                writePending(context, key)
            }
            val files = list(context)
            // נמחקות לבד רק תמונות שלא קרה איתן כלום: מועדפת, תמונה ששיחקו בה או שיש לה עולם AI נשארת עד שהשחקן מוחק
            for (old in files.filter { !isFavorite(it) && !isUsed(context, it) }.drop(MAX)) delete(old)
        } catch (_: Exception) {
        }
    }

    /** שיחקו בתמונה (גל אחד לפחות או משחק שנגמר), או שנוצר ממנה עולם AI */
    private fun isUsed(context: Context, file: File): Boolean {
        val key = file.nameWithoutExtension
        PlayerProfile.init(context)
        return PlayerProfile.photoPlayed(key) || PlayerProfile.ownBest(key + "_" + com.arsniper.game.progress.ArenaStyle.Classic.name) > 0 ||
            com.arsniper.ml.AiWorldWorker.sourceFile(context, key).exists()
    }

    /** האם התמונה עברה סקירת אנשים (חובה לפני משחק) */
    fun isReviewed(file: File): Boolean {
        val marker = File(file.parentFile, file.nameWithoutExtension + ".ok")
        if (!marker.exists()) return false
        // פנורמות שסומנו כנסקרו בגרסה הישנה (בלי סקירה אמיתית) חייבות לעבור סקירה מחדש
        if (panoLabel(file) != null) return try { marker.readText().trim() == "2" } catch (_: Exception) { false }
        return true
    }

    /** הקבצים השמורים, החדש ראשון */
    fun list(context: Context): List<File> =
        dir(context).listFiles { f -> f.extension == "jpg" }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun delete(file: File) {
        try {
            file.delete()
            File(file.parentFile, file.nameWithoutExtension + ".ok").delete()
            File(file.parentFile, file.nameWithoutExtension + ".pano").delete()
            File(file.parentFile, file.nameWithoutExtension + ".fav").delete()
        } catch (_: Exception) { }
    }

    /** הופך תמונה שמורה לתמונה הנוכחית של המשחק */
    fun select(context: Context, file: File, worldKey: String? = null) {
        val target = File(context.filesDir, "arena_photo.jpg")
        file.copyTo(target, overwrite = true)
        file.setLastModified(System.currentTimeMillis())
        // עולם שמור: התמונה שומרת את המפתח של העולם (הניתוח, העצמים ועולם ה-AI שכבר נשמרו עליו)
        if (worldKey != null) com.arsniper.ml.AnalysisCache.pinKey(target, worldKey)
        else File(target.parentFile, target.name + ".key").delete()
    }

    fun thumbnail(file: File, maxSide: Int = 320): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun isFavorite(file: File): Boolean = File(file.parentFile, file.nameWithoutExtension + ".fav").exists()

    fun setFavorite(file: File, favorite: Boolean) {
        try {
            val marker = File(file.parentFile, file.nameWithoutExtension + ".fav")
            if (favorite) marker.writeText("1") else marker.delete()
        } catch (_: Exception) {
        }
    }

    /** מסמן את התמונה הנוכחית בספרייה כפנורמה (180 או 360 מעלות) */
    fun markPano(context: Context, is360: Boolean, ring: Float = 1f, ext: Float = 0f, spanH: Float = 0f, spanV: Float = 0f) {
        try {
            val current = PhotoRepository.currentFile(context) ?: return
            val key = AnalysisCache.keyFor(current)
            File(dir(context), "$key.pano").writeText("${if (is360) "360" else "180"}|$ring|$ext|$spanH|$spanV")
        } catch (_: Exception) {
        }
    }

    /** מסמן תמונה שמגיעה מהאפליקציה (שלב מעבדה) כפנורמה, לפני שהיא נבחרת */
    fun markPanoKey(context: Context, key: String, is360: Boolean, ring: Float, ext: Float, spanH: Float, spanV: Float) {
        try {
            File(dir(context), "$key.pano").writeText("${if (is360) "360" else "180"}|$ring|$ext|$spanH|$spanV")
        } catch (_: Exception) {
        }
    }

    /**
     * "180" / "360" לפנורמה, אחרת null. הסימון נשמר ליד התמונה בספרייה, ועולם AI שנוצר ממנה (key_jungle.jpg, src_key.jpg)
     * נמצא בתיקייה אחרת: מחפשים לפי המפתח. תמונה רחבה בלי סימון (מהגלריה) היא "180"
     */
    fun panoLabel(file: File): String? {
        try {
            val key = file.nameWithoutExtension.removePrefix("src_").substringBefore('_')
            val marker = File(file.parentFile, file.nameWithoutExtension + ".pano").takeIf { it.exists() }
                ?: File(File(file.parentFile?.parentFile, "library"), "$key.pano")
            if (marker.exists()) return marker.readText().trim().substringBefore('|')
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outHeight > 0 && bounds.outWidth.toFloat() / bounds.outHeight >= 2.6f) return "180"
        } catch (_: Exception) {
        }
        return null
    }

    /** פרטי הפנורמה של התמונה הנוכחית: ring = כמה מרוחב העולם הוא המעגל המלא (1 = בלי עטיפה), ext = ההרחבה בכל קצה, ורוחב/גובה ברדיאנים */
    class PanoInfo(val is360: Boolean, val ring: Float, val ext: Float, val spanH: Float, val spanV: Float)

    fun panoInfo(context: Context): PanoInfo? {
        try {
            val current = PhotoRepository.currentFile(context) ?: return null
            val marker = File(dir(context), AnalysisCache.keyFor(current) + ".pano")
            if (!marker.exists()) return null
            val t = marker.readText().trim().split('|')
            val spanH = t.getOrNull(3)?.toFloatOrNull() ?: 0f
            if (t.size < 5 || spanH <= 0f) return null
            return PanoInfo(t[0] == "360", t[1].toFloat(), t[2].toFloat(), spanH, t[4].toFloat())
        } catch (_: Exception) {
            return null
        }
    }

    /** הטקסט של סימון הפנורמה של התמונה הנוכחית (null = תמונה רגילה): נשלח לשותף במשחק משותף */
    fun panoMarkerText(context: Context): String? {
        try {
            val current = PhotoRepository.currentFile(context) ?: return null
            val marker = File(dir(context), AnalysisCache.keyFor(current) + ".pano")
            return if (marker.exists()) marker.readText().trim() else null
        } catch (_: Exception) {
            return null
        }
    }

    /**
     * מייבא תמונה שהתקבלה מהמארח במשחק משותף: שומר בספרייה כסקורה, מסמן פנורמה אם צריך,
     * והופך אותה לתמונה הנוכחית. מחזיר את המפתח של התמונה, או null בכשל.
     */
    fun importShared(context: Context, photo: File, panoMarker: String?): String? {
        return try {
            val key = AnalysisCache.keyFor(photo)
            val target = File(dir(context), "$key.jpg")
            photo.copyTo(target, overwrite = true)
            target.setLastModified(System.currentTimeMillis())
            File(dir(context), "$key.ok").writeText("2")
            val panoFile = File(dir(context), "$key.pano")
            if (!panoMarker.isNullOrEmpty()) panoFile.writeText(panoMarker) else panoFile.delete()
            select(context, target)
            key
        } catch (_: Exception) {
            null
        }
    }
}
