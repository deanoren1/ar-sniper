package com.arsniper.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.ml.AiWorld
import com.arsniper.ml.AnalysisCache
import java.io.File

/**
 * התמונות הרשמיות של שלבי המסע, מתוך assets/journey/<world>/:
 * s<N>_photo.jpg (התמונה הרגילה, עליה רץ הניתוח), s<N>_world.jpg (עולם ה-AI שלה, באותה גאומטריה בדיוק),
 * s<N>_thumb_plain.jpg / s<N>_thumb_ai.jpg (לעיגולים במפה).
 * install מעתיק את התמונה לתיקייה פרטית (לא לספריית התמונות של השחקן) ומניח את עולם ה-AI במטמון,
 * כך שהמשחק טוען אותו מיד, בלי שרת ובלי כרטיס AI.
 */
object StageAssets {
    private fun dir(style: ArenaStyle) = "journey/${style.stageKey}"

    private const val WORLD_STAMP = 1_765_000_000_000L

    private fun copyAnalysis(context: Context, asset: String, key: String) {
        val target = AnalysisCache.fileFor(context.filesDir, key)
        // מפתח של שלב רשמי: המטמון לא מוחק אותו כשהוא מתמלא (קודם ניתוחי שלבים נמחקו כשנפתחו עולמות נוספים)
        AnalysisCache.protect(context.filesDir, key)
        if (target.exists() && target.length() > 16) return
        try {
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, target.name + ".tmp")
            // כלי הבנייה של אנדרואיד פותח קבצי .gz בתוך האפליקציה ומוריד את הסיומת: הקובץ נמצא כ-.bin רגיל.
            // (עד עכשיו חיפשנו .bin.gz, הוא לא נמצא, ולכן כל שלב נותח מחדש במכשיר)
            val plain = asset.removeSuffix(".gz")
            try {
                context.assets.open(plain).use { input -> temp.outputStream().use { input.copyTo(it) } }
            } catch (_: java.io.FileNotFoundException) {
                context.assets.open(asset).use { raw ->
                    java.util.zip.GZIPInputStream(raw).use { input -> temp.outputStream().use { input.copyTo(it) } }
                }
            }
            temp.renameTo(target)
        } catch (_: Exception) {
            // אין ניתוח מוכן לשלב הזה: ינותח במכשיר כרגיל
        }
    }

    /**
     * העצמים ש-SAM מצא בתמונת השלב, מחושבים מראש באמולטור (StageSamActivity): הקצוות של המחבואים מדויקים
     * (בלי מפלצת "בתוך עציץ" או חתוכה בגזע), והשלב נפתח מיד. מתעדכן כשהקובץ באפליקציה משתנה.
     */
    private fun copySam(context: Context, asset: String, key: String) {
        try {
            val bytes = context.assets.open(asset).use { it.readBytes() }
            val target = com.arsniper.ml.UserObjects.file(context.filesDir, key, com.arsniper.ml.SamAuto.CACHE_PREFIX)
            if (target.exists() && target.length() == bytes.size.toLong()) return
            target.writeBytes(bytes)
        } catch (_: Exception) {
            // אין עצמים מוכנים לשלב הזה: המחבואים לפי סוגי העצמים, כמו קודם
        }
    }

    // ---- מעבדת שלבים (כלי יוצר): assets/journey/lab/s<N>_photo.jpg, תמונה רגילה בלבד, לבדיקה ולסימון שלבים טובים ----
    private const val LAB = "journey/lab"

    /** מספרי שלבי המעבדה שיש באפליקציה (לא בהכרח רצופים: תמונות שהוצאו או ממתינות ליצירה מחדש חסרות) */
    fun labIds(context: Context): List<Int> =
        (context.assets.list(LAB) ?: emptyArray()).mapNotNull { Regex("s(\\d+)_photo\\.jpg").matchEntire(it)?.groupValues?.get(1)?.toInt() }.sorted()

    fun labThumb(context: Context, n: Int): Bitmap? = try {
        context.assets.open("$LAB/s${n}_thumb_plain.jpg").use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null }

    /** מכין שלב מעבדה למשחק (כמו install, בלי עולם AI) */
    fun installLab(context: Context, n: Int): File? = try {
        val folder = File(context.filesDir, "journey").apply { mkdirs() }
        val photo = File(folder, "lab_s$n.jpg")
        val bytes = context.assets.open("$LAB/s${n}_photo.jpg").use { it.readBytes() }
        if (!photo.exists() || photo.length() != bytes.size.toLong() || !photo.readBytes().contentEquals(bytes)) {
            photo.writeBytes(bytes)
            File(folder, photo.name + ".key").delete()
        }
        File(folder, "lab_s$n.ok").writeText("2")
        val key = AnalysisCache.keyFor(photo)
        copyAnalysis(context, "$LAB/s${n}_photo.bin.gz", key)
        copySam(context, "$LAB/s${n}_photo.sam2.bin", key)
        photo
    } catch (e: Exception) {
        android.util.Log.w("SnapBoo", "lab install failed", e)
        null
    }

    /** מכין את כל השלבים של העולם מראש (העתקת קבצים בלבד), כדי שכל שלב ייפתח מיד */
    fun installAll(context: Context, style: ArenaStyle) {
        for (stage in 1..com.arsniper.game.progress.JourneyStages.COUNT) install(context, style, stage)
    }

    fun thumb(context: Context, style: ArenaStyle, stage: Int, ai: Boolean): Bitmap? = try {
        context.assets.open("${dir(style)}/s${stage}_thumb_${if (ai) "ai" else "plain"}.jpg").use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null }

    /** מכין את השלב למשחק ומחזיר את קובץ התמונה, או null אם חסרים קבצים */
    fun install(context: Context, style: ArenaStyle, stage: Int): File? = try {
        val folder = File(context.filesDir, "journey").apply { mkdirs() }
        val photo = File(folder, "${style.stageKey}_s$stage.jpg")
        // תמיד בדיוק התמונה שבאפליקציה: תמונה ישנה מגרסה קודמת נתנה מפתח אחר, ולכן ניתוח מלא במכשיר
        val bytes = context.assets.open("${dir(style)}/s${stage}_photo.jpg").use { it.readBytes() }
        if (!photo.exists() || photo.length() != bytes.size.toLong() || !photo.readBytes().contentEquals(bytes)) {
            photo.writeBytes(bytes)
            File(folder, photo.name + ".key").delete()
        }
        // סקירת אנשים: בתמונות הרשמיות אין אנשים, אז מסומנות כנסקרו (בלי מסך הסקירה)
        File(folder, "${style.stageKey}_s$stage.ok").writeText("2")
        val key = AnalysisCache.keyFor(photo)
        // הניתוח של התמונה מוכן מראש (נבנה מחוץ למכשיר באותו מודל ובאותה חלוקה): השלב נפתח בלי לחכות לניתוח
        copyAnalysis(context, "${dir(style)}/s${stage}_photo.bin.gz", key)
        copySam(context, "${dir(style)}/s${stage}_photo.sam2.bin", key)
        val server = AiWorld.serverStyle(style)
        if (server != null) {
            val world = AiWorld.worldFile(context, key, server)
            if (!world.exists()) {
                world.parentFile?.mkdirs()
                context.assets.open("${dir(style)}/s${stage}_world.jpg").use { input -> world.outputStream().use { input.copyTo(it) } }
            }
            // זמן קבוע לקובץ העולם: מפתח הניתוח שלו (w-key-style-זמן) קבוע, ולכן הניתוח המוכן שלו נמצא
            world.setLastModified(WORLD_STAMP)
            copyAnalysis(context, "${dir(style)}/s${stage}_world.bin.gz", "w-$key-$server-${WORLD_STAMP / 1000}")
        }
        photo
    } catch (e: Exception) {
        android.util.Log.w("SnapBoo", "stage install failed", e)
        null
    }
}
