package com.arsniper.ml

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * שמירת תוצאת ניתוח הסצנה בקובץ, לפי תוכן התמונה: אותה תמונה (גם אם בחרת אותה שוב מהגלריה)
 * לא מנותחת מחדש, והניתוח נטען תוך שניות. בלי תלות ב-Android: מקבל תיקייה וקובץ.
 */
object AnalysisCache {

    /** מעלים כשמשנים את אופן הניתוח (מודל, חלוקה לחלקים...), כדי שלא נטען תוצאה ישנה */
    private const val VERSION = 1
    private const val MAGIC = 0x41524E41 // "ARNA"
    // כמו ספריית התמונות (PhotoLibrary.MAX): כל תמונה שמורה נפתחת בלי ניתוח מחדש
    private const val MAX_FILES = 40

    /** מפתח לפי תוכן הקובץ */
    /** the analysis of this photo is on the disk */
    fun has(filesDir: File, key: String): Boolean = fileFor(filesDir, key).length() > 0L

    fun keyFor(photoFile: File): String {
        // עולם שמור שנפתח מחדש מקובץ המקור שלו (src_): המפתח המקורי של התמונה נשמר לידה.
        // בלי זה כל פתיחה חישבה מפתח חדש, ולכן ניתוח מלא, חיפוש עצמים ועולם AI מחדש
        pinnedKey(photoFile)?.let { return it }
        val digest = MessageDigest.getInstance("SHA-1")
        photoFile.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return "v$VERSION-$hex"
    }

    private fun cacheDir(baseDir: File): File = File(baseDir, "analysis_cache")

    private fun pinFile(photoFile: File) = File(photoFile.parentFile, photoFile.name + ".key")

    /** מצמיד לקובץ התמונה מפתח קיים (כל עוד הקובץ לא השתנה: אותו גודל) */
    fun pinKey(photoFile: File, key: String) {
        try {
            pinFile(photoFile).writeText(key + "|" + photoFile.length())
        } catch (_: Exception) {
        }
    }

    private fun pinnedKey(photoFile: File): String? = try {
        val pin = pinFile(photoFile)
        if (!pin.exists()) {
            null
        } else {
            val parts = pin.readText().trim().split('|')
            if (parts.size == 2 && parts[1].toLongOrNull() == photoFile.length()) {
                parts[0]
            } else {
                // התמונה הוחלפה או נשמרה מחדש: המפתח הישן לא שייך לה יותר
                pin.delete()
                null
            }
        }
    } catch (_: Exception) {
        null
    }

    /** מיקום קובץ הניתוח של מפתח נתון (משמש להעברת ניתוח בין מכשירים במשחק משותף) */
    fun fileFor(baseDir: File, key: String): File = File(cacheDir(baseDir), "$key.bin")

    fun load(baseDir: File, key: String): SceneAnalysis? {
        val file = File(cacheDir(baseDir), "$key.bin")
        if (!file.exists()) return null
        // LRU: עולם ששיחקו בו לאחרונה לא נמחק כשהמטמון מתמלא (קודם נמחקו לפי זמן היצירה)
        file.setLastModified(System.currentTimeMillis())
        return try {
            DataInputStream(BufferedInputStream(file.inputStream())).use { input ->
                if (input.readInt() != MAGIC) return null
                val width = input.readInt()
                val height = input.readInt()
                val tileCount = input.readInt()
                if (width <= 0 || height <= 0 || width.toLong() * height > 4_000_000L) return null
                val size = width * height
                val labels = ByteArray(size)
                input.readFully(labels)
                val depth = FloatArray(size)
                for (i in 0 until size) depth[i] = input.readFloat()
                file.setLastModified(System.currentTimeMillis())
                SceneAnalysis(width, height, labels, depth, tileCount)
            }
        } catch (e: Exception) {
            // קובץ פגום: מתעלמים ומנתחים מחדש
            file.delete()
            null
        }
    }

    fun save(baseDir: File, key: String, analysis: SceneAnalysis) {
        try {
            val dir = cacheDir(baseDir)
            dir.mkdirs()
            val temp = File(dir, "$key.tmp")
            DataOutputStream(BufferedOutputStream(temp.outputStream())).use { output ->
                output.writeInt(MAGIC)
                output.writeInt(analysis.width)
                output.writeInt(analysis.height)
                output.writeInt(analysis.tileCount)
                output.write(analysis.labelBytes())
                for (value in analysis.depth) output.writeFloat(value)
            }
            val target = File(dir, "$key.bin")
            if (target.exists()) target.delete()
            temp.renameTo(target)
            trim(dir)
        } catch (e: Exception) {
            // שמירה היא בונוס: אם נכשלה, פשוט ינותח שוב בפעם הבאה
        }
    }

    private fun protectedFile(baseDir: File) = File(cacheDir(baseDir), "protected.txt")

    /** ניתוח של שלב רשמי במסע: לא נמחק בניקוי המטמון */
    @Synchronized
    fun protect(baseDir: File, key: String) {
        try {
            val f = protectedFile(baseDir)
            f.parentFile?.mkdirs()
            val keys = if (f.exists()) f.readLines().toMutableSet() else mutableSetOf()
            if (keys.add(key)) f.writeText(keys.joinToString("\n"))
        } catch (_: Exception) {
        }
    }

    /** משאירים רק את הניתוחים האחרונים, כדי לא למלא את הטלפון (ניתוחי השלבים הרשמיים לא נספרים ולא נמחקים) */
    private fun trim(dir: File) {
        val keep = try { File(dir, "protected.txt").takeIf { it.exists() }?.readLines()?.toSet() ?: emptySet() } catch (_: Exception) { emptySet() }
        val files = dir.listFiles { f -> f.name.endsWith(".bin") && f.name.removeSuffix(".bin") !in keep } ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
    }
}