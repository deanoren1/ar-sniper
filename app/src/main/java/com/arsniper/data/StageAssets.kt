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
    private fun dir(style: ArenaStyle) = "journey/${style.worldKey}"

    fun thumb(context: Context, style: ArenaStyle, stage: Int, ai: Boolean): Bitmap? = try {
        context.assets.open("${dir(style)}/s${stage}_thumb_${if (ai) "ai" else "plain"}.jpg").use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null }

    /** מכין את השלב למשחק ומחזיר את קובץ התמונה, או null אם חסרים קבצים */
    fun install(context: Context, style: ArenaStyle, stage: Int): File? = try {
        val folder = File(context.filesDir, "journey").apply { mkdirs() }
        val photo = File(folder, "${style.worldKey}_s$stage.jpg")
        if (!photo.exists()) {
            context.assets.open("${dir(style)}/s${stage}_photo.jpg").use { input -> photo.outputStream().use { input.copyTo(it) } }
        }
        // סקירת אנשים: בתמונות הרשמיות אין אנשים, אז מסומנות כנסקרו (בלי מסך הסקירה)
        File(folder, "${style.worldKey}_s$stage.ok").writeText("2")
        val server = AiWorld.serverStyle(style)
        if (server != null) {
            val key = AnalysisCache.keyFor(photo)
            val world = AiWorld.worldFile(context, key, server)
            if (!world.exists()) {
                world.parentFile?.mkdirs()
                context.assets.open("${dir(style)}/s${stage}_world.jpg").use { input -> world.outputStream().use { input.copyTo(it) } }
            }
        }
        photo
    } catch (e: Exception) {
        android.util.Log.w("SnapBoo", "stage install failed", e)
        null
    }
}
