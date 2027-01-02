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

    /** משתנה בכל התקנה או עדכון של האפליקציה */
    private fun appStamp(context: Context): String =
        try { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString() } catch (_: Exception) { "0" }

    private fun copyAnalysis(context: Context, asset: String, key: String) {
        val target = AnalysisCache.fileFor(context.filesDir, key)
        // מפתח של שלב רשמי: המטמון לא מוחק אותו כשהוא מתמלא (קודם ניתוחי שלבים נמחקו כשנפתחו עולמות נוספים)
        AnalysisCache.protect(context.filesDir, key)
        // אחרי עדכון של האפליקציה מעתיקים שוב: קודם קובץ קיים לא הוחלף אף פעם, ומפות עומק משופרות לא הגיעו לטלפון
        val mark = File(target.path + ".app")
        val build = appStamp(context)
        if (target.exists() && target.length() > 16 && (try { mark.readText() } catch (_: Exception) { "" }) == build) return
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
            if (temp.renameTo(target)) mark.writeText(build)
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
            if (target.exists() && target.length() == bytes.size.toLong() && target.readBytes().contentEquals(bytes)) return
            target.writeBytes(bytes)
        } catch (_: Exception) {
            // אין עצמים מוכנים לשלב הזה: המחבואים לפי סוגי העצמים, כמו קודם
        }
    }

    /** רצפה שסומנה ביד לשלב רשמי (אם יש): נכנסת למשחק כמו סימון שנעשה במכשיר */
    /**
     * מעתיק תיקון שנאפה לשלב אל הקובץ המקומי, בלי לדרוס תיקון שהיוצר עשה במכשיר אחרי הגרסה האפויה האחרונה
     * (בקובץ .asset נשמרת הגרסה האפויה שנכתבה, כדי לדעת אם הקובץ המקומי שונה ממנה)
     */
    private fun copyEdit(context: Context, asset: String, target: File) {
        val bytes = try { context.assets.open(asset).use { it.readBytes() } } catch (_: Exception) { return }
        try {
            val mark = File(target.path + ".asset")
            if (target.exists()) {
                val cur = target.readBytes()
                if (cur.contentEquals(bytes)) { mark.writeBytes(bytes); return }
                val last = if (mark.exists()) mark.readBytes() else null
                if (last == null || !cur.contentEquals(last)) return
            }
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            mark.writeBytes(bytes)
        } catch (_: Exception) {
        }
    }

    /**
     * s<N>_marks_version.txt: the marks of this stage were made again from the creator's own marks, so they replace his edits on the phone,
     * once per version. Without it his edits always win, and a repaired stage would stay broken just on his phone
     */
    private fun newMarks(context: Context, asset: String, key: String) {
        val version = try { context.assets.open(asset).use { it.readBytes() } } catch (_: Exception) { return }
        try {
            val done = File(context.filesDir, "marks_version_$key.txt")
            if (done.exists() && done.readBytes().contentEquals(version)) return
            for (f in listOf(
                com.arsniper.ml.SpotsOff.file(context.filesDir, key), com.arsniper.ml.UserObjects.file(context.filesDir, key),
                com.arsniper.ml.UserObjects.file(context.filesDir, key, "windows")
            )) { f.delete(); File(f.path + ".asset").delete() }
            done.writeBytes(version)
        } catch (_: Exception) {
        }
    }

    private fun copyFloor(context: Context, asset: String, key: String) {
        try {
            val bytes = context.assets.open(asset).use { it.readBytes() }
            val target = com.arsniper.ml.FloorPaint.file(context.filesDir, key)
            if (target.exists() && target.readBytes().contentEquals(bytes)) return
            target.writeBytes(bytes)
        } catch (_: Exception) {
            // אין סימון רצפה לשלב הזה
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

    // הניתוח וה-SAM של שלבי המעבדה לא בתוך האפליקציה (הם הגדילו אותה ל-1.2GB ולא היה מקום להתקין):
    // הם יורדים מענף lab-data במאגר כשלוחצים על שלב, פעם אחת לכל שלב (בערך 3MB)
    private const val LAB_DATA = "https://raw.githubusercontent.com/deanoren1/ar-sniper/lab-data/"

    private fun labDataDir(context: Context) = File(context.filesDir, "labdata").apply { mkdirs() }

    /** מוריד את הניתוח וה-SAM של שלב מעבדה (חוסם: לקרוא מחוץ ל-main thread). true אם שניהם נמצאים */
    fun prefetchLab(context: Context, n: Int): Boolean {
        val dir = labDataDir(context)
        var ok = true
        for (name in listOf("s${n}_photo.bin.gz", "s${n}_photo.sam2.bin")) {
            val f = File(dir, name)
            if (f.length() > 16) continue
            try {
                val c = java.net.URL(LAB_DATA + name).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 30000
                if (c.responseCode != 200) { ok = false; c.disconnect(); continue }
                val tmp = File(dir, "$name.tmp")
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                c.disconnect()
                if (tmp.length() > 16) tmp.renameTo(f) else { tmp.delete(); ok = false }
            } catch (e: Exception) {
                android.util.Log.w("SnapBoo", "lab data download failed: $name", e)
                ok = false
            }
        }
        return ok
    }

    private fun copyLabData(context: Context, n: Int, key: String) {
        val dir = labDataDir(context)
        try {
            val src = File(dir, "s${n}_photo.bin.gz")
            val target = AnalysisCache.fileFor(context.filesDir, key)
            AnalysisCache.protect(context.filesDir, key)
            if (src.length() > 16 && !(target.exists() && target.length() > 16)) {
                target.parentFile?.mkdirs()
                val temp = File(target.parentFile, target.name + ".tmp")
                java.util.zip.GZIPInputStream(src.inputStream()).use { input -> temp.outputStream().use { input.copyTo(it) } }
                temp.renameTo(target)
            }
        } catch (e: Exception) { android.util.Log.w("SnapBoo", "lab analysis copy failed", e) }
        try {
            val src = File(dir, "s${n}_photo.sam2.bin")
            val target = com.arsniper.ml.UserObjects.file(context.filesDir, key, com.arsniper.ml.SamAuto.CACHE_PREFIX)
            if (src.length() > 16 && !(target.exists() && target.length() == src.length())) {
                target.parentFile?.mkdirs()
                src.copyTo(target, overwrite = true)
            }
        } catch (e: Exception) { android.util.Log.w("SnapBoo", "lab sam copy failed", e) }
    }

    /** שלבי פנורמה במעבדה: 601-649 = 180 מעלות, 651-699 = 360 (התמונה כבר כוללת בכל קצה עותק של 0.2 מהקצה השני) */
    private const val PANO_EXTEND = 0.2f

    private fun markPano(context: Context, n: Int, photo: File, key: String) {
        if (n !in 601..699) return
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.absolutePath, b)
        if (b.outWidth <= 0 || b.outHeight <= 0) return
        val pi = Math.PI.toFloat()
        if (n < 650) {
            PhotoLibrary.markPanoKey(context, key, false, 1f, 0f, pi, pi * b.outHeight / b.outWidth)
        } else {
            val full = 1f + 2f * PANO_EXTEND
            PhotoLibrary.markPanoKey(context, key, true, 1f / full, PANO_EXTEND / full, 2f * pi * full, 2f * pi * full * b.outHeight / b.outWidth)
        }
    }

    /** מכין שלב מעבדה למשחק (כמו install, בלי עולם AI) */
    fun installLab(context: Context, n: Int): File? = try {
        com.arsniper.ml.CreatorSync.setLabel(context, "lab$n")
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
        copyLabData(context, n, key)
        markPano(context, n, photo, key)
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
        com.arsniper.ml.CreatorSync.setLabel(context, "${style.stageKey}_s$stage")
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
        // תיקונים של היוצר שנאפו לשלב (רצפה, מחבואים כבויים, עצמים וחלונות מסומנים): לכל השחקנים
        newMarks(context, "${dir(style)}/s${stage}_marks_version.txt", key)
        copyEdit(context, "${dir(style)}/s${stage}_floor.bin", com.arsniper.ml.FloorPaint.file(context.filesDir, key))
        copyEdit(context, "${dir(style)}/s${stage}_spotsoff.txt", com.arsniper.ml.SpotsOff.file(context.filesDir, key))
        copyEdit(context, "${dir(style)}/s${stage}_objects.bin", com.arsniper.ml.UserObjects.file(context.filesDir, key))
        copyEdit(context, "${dir(style)}/s${stage}_windows.bin", com.arsniper.ml.UserObjects.file(context.filesDir, key, "windows"))
        val server = AiWorld.serverStyle(style)
        if (server != null) {
            val world = AiWorld.worldFile(context, key, server)
            // תמיד בדיוק הציור שבאפליקציה: קודם עותק קיים לא הוחלף אף פעם, ושלב שצויר מחדש נשאר בטלפון עם הציור הישן
            val art = context.assets.open("${dir(style)}/s${stage}_world.jpg").use { it.readBytes() }
            if (!world.exists() || world.length() != art.size.toLong() || !world.readBytes().contentEquals(art)) {
                world.parentFile?.mkdirs()
                val temp = File(world.parentFile, world.name + ".tmp")
                temp.writeBytes(art)
                if (!temp.renameTo(world)) world.writeBytes(art)
                // גרסה מורחבת שנוצרה מהציור הישן
                AiWorld.wideFile(context, key, server).delete()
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
