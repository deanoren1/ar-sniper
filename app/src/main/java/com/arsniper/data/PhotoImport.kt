package com.arsniper.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import kotlin.math.max

/**
 * ייבוא תמונה מהגלריה לזירה: קורא את התמונה, מתקן סיבוב לפי EXIF, מקטין לגודל שמתאים לצילום
 * מהמצלמה (הצלע הארוכה עד 1920), ושומר באותו מקום שבו נשמרת תמונה מהמצלמה.
 */
object PhotoImport {

    private const val TAG = "PhotoImport"
    private const val MAX_SIDE = 1920

    /** סיבת הכישלון האחרון (לאבחון) */
    var lastError: String = ""

    /** מחזיר true אם התמונה נקראה ונשמרה */
    fun importFromUri(context: Context, uri: Uri): Boolean {
        lastError = ""
        // the gallery gives the photo once: a photo that lives in the cloud, or a gallery that lets it be read only one time, failed on the
        // second and third reading. So it is copied first and everything is read from the copy
        val copy = java.io.File(context.cacheDir, "picked_photo")
        try {
            val stream = context.contentResolver.openInputStream(uri) ?: return fail("the gallery gave no photo")
            val size = stream.use { from -> copy.outputStream().use { from.copyTo(it) } }
            if (size <= 0L) return fail("the gallery gave an empty file")

            // קודם רק הגודל, כדי לקרוא את התמונה כבר מוקטנת ולא לבזבז זיכרון
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(copy.absolutePath, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) {
                sample *= 2
            }
            val simple = if (bounds.outWidth <= 0) null else
                try { BitmapFactory.decodeFile(copy.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) } catch (_: Exception) { null }
            // formats that the simple way does not know: the newer decoder of Android, which also turns the photo by itself
            val decoded = simple ?: decodeNew(copy) ?: return fail("unknown picture format ${bounds.outMimeType ?: context.contentResolver.getType(uri) ?: ""}")

            // כיוון התמונה לפי EXIF (תמונות מהגלריה לרוב שמורות מסובבות). תמונה בלי המידע הזה נכנסת כמו שהיא
            val orientation = if (simple == null) ExifInterface.ORIENTATION_NORMAL else try {
                ExifInterface(copy.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(-90f)
                    matrix.postScale(-1f, 1f)
                }
                else -> {}
            }

            // אחרי הקטנה בחזקות של 2 הצלע הארוכה עדיין עד פי 2 מהיעד: מקטינים לגודל המדויק
            val longSide = max(decoded.width, decoded.height)
            if (longSide > MAX_SIDE) {
                val factor = MAX_SIDE.toFloat() / longSide
                matrix.postScale(factor, factor)
            }

            val bitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            Breadcrumb.mark(context, "import: decoded ${bitmap.width}x${bitmap.height}")
            PhotoRepository.save(context, bitmap)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import photo", e)
            return fail(e.toString())
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Photo too large", e)
            return fail("the photo is too large")
        } finally {
            copy.delete()
        }
    }

    private fun fail(why: String): Boolean {
        lastError = why.take(160)
        Log.w(TAG, "import failed: $why")
        return false
    }

    private fun decodeNew(file: java.io.File): Bitmap? = if (android.os.Build.VERSION.SDK_INT < 28) null else try {
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(file)) { d, info, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val k = MAX_SIDE.toFloat() / max(info.size.width, info.size.height)
            if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }
    } catch (e: Exception) {
        Log.w(TAG, "new decoder failed too", e)
        null
    }
}
