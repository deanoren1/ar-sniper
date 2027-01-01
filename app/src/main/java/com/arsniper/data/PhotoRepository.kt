package com.arsniper.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

object PhotoRepository {

    private const val FILE_NAME = "arena_photo.jpg"

    private fun photoFile(context: Context) = File(context.filesDir, FILE_NAME)

    /** קובץ התמונה הנוכחית (אם קיים): משמש לזיהוי תמונה שכבר נותחה */
    fun currentFile(context: Context): File? = photoFile(context).takeIf { it.exists() }

    fun save(context: Context, bitmap: Bitmap) {
        photoFile(context).outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
    }

    fun load(context: Context): Bitmap? {
        val file = photoFile(context)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    /** a small copy (up to about 1400 pixels wide) to show at once while the full photo is being scanned */
    fun loadSmall(context: Context): Bitmap? {
        val file = photoFile(context)
        if (!file.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        var k = 1
        while (o.outWidth / (k * 2) >= 700) k *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = k })
    }

    // the photo as it was taken, before people were removed from it by themselves: EDIT PHOTO starts from it
    private fun originalFile(context: Context) = File(context.filesDir, "original_photo.jpg")
    private fun originalMark(context: Context) = File(context.filesDir, "original_photo.key")

    fun keepOriginal(context: Context) {
        try { currentFile(context)?.copyTo(originalFile(context), overwrite = true); originalMark(context).delete() } catch (_: Throwable) { }
    }

    /** the cleaned photo was saved: the original belongs to it */
    fun bindOriginal(context: Context) {
        try { currentFile(context)?.let { originalMark(context).writeText(com.arsniper.ml.AnalysisCache.keyFor(it)) } } catch (_: Throwable) { }
    }

    /** puts the photo back as it was taken, if the current one came from it */
    fun restoreOriginal(context: Context) {
        try {
            val now = currentFile(context) ?: return
            if (originalFile(context).exists() && originalMark(context).exists() && originalMark(context).readText() == com.arsniper.ml.AnalysisCache.keyFor(now)) {
                originalFile(context).copyTo(now, overwrite = true)
                originalMark(context).delete()
            }
        } catch (_: Throwable) { }
    }
}
