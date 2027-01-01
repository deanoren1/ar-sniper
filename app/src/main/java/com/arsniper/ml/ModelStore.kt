package com.arsniper.ml

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * מוריד מודלים פעם אחת לזיכרון הפנימי של האפליקציה (עם המשך הורדה אחרי הפסקה).
 * TIPSv2: ניתוח הסצנה. SAM 2.1: סימון עצם בנגיעה.
 */
object ModelStore {

    const val TIPS_FILE_NAME = "tipsv2_b14_dpt_fp16.tflite"
    private const val TIPS_URL =
        "https://huggingface.co/litert-community/TIPSv2-B14-DPT-LiteRT/resolve/main/$TIPS_FILE_NAME"
    private const val TIPS_MIN_BYTES = 300_000_000L

    const val SAM_ENCODER_NAME = "sam2_encoder.tflite"
    const val SAM_DECODER_NAME = "sam2_decoder.tflite"
    const val SAM_PROMPT_NAME = "sam2_prompt.bin"
    private const val SAM_BASE = "https://huggingface.co/mlboydaisuke/SAM2-hiera-tiny-LiteRT/resolve/main/"
    private const val SAM_ENCODER_MIN = 70_000_000L
    private const val SAM_DECODER_MIN = 15_000_000L
    private const val SAM_PROMPT_MIN = 3_000L

    class SamFiles(val encoder: File, val decoder: File, val prompt: File)

    fun tipsModelFile(context: Context): File = File(context.filesDir, TIPS_FILE_NAME)

    fun tipsReady(context: Context): Boolean = smallReady(context) || tipsModelFile(context).length() >= TIPS_MIN_BYTES

    /** one download of a file at a time: the early fetch and the photo screen may want the same one */
    private val locks = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()
    private val totals = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun samReady(context: Context): Boolean =
        File(context.filesDir, SAM_ENCODER_NAME).length() >= SAM_ENCODER_MIN &&
            File(context.filesDir, SAM_DECODER_NAME).length() >= SAM_DECODER_MIN &&
            File(context.filesDir, SAM_PROMPT_NAME).length() >= SAM_PROMPT_MIN

    // ---- the small downloads (one byte per number, unpacked on the phone): 168 MB for everything instead of 415 ----
    private const val PACK_BASE = "https://github.com/deanoren1/ar-sniper/releases/download/models-v1/"
    private const val SCENE_NAME = "scene_v2.tflite"
    private const val SCENE_MIN = 270_000_000L

    private fun small(context: Context) = File(context.filesDir, SCENE_NAME)

    /** the scene model that is on the phone: the small one (faster, no unused part), or the old one until it comes */
    fun readyTips(context: Context): File = small(context).takeIf { it.length() >= SCENE_MIN } ?: tipsModelFile(context)
    fun smallReady(context: Context): Boolean = small(context).length() >= SCENE_MIN
    fun readySam(context: Context) = SamFiles(File(context.filesDir, SAM_ENCODER_NAME), File(context.filesDir, SAM_DECODER_NAME), File(context.filesDir, SAM_PROMPT_NAME))

    suspend fun ensureTipsModel(
        context: Context,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File {
        if (tipsReady(context)) return readyTips(context)
        return try {
            packed(context, "scene8.sbp", SCENE_NAME, SCENE_MIN, 120_000_000L, onProgress).also { dropOldTips(context) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ModelStore", "small model failed, taking the full one", e)
            download(context, TIPS_URL, TIPS_FILE_NAME, TIPS_MIN_BYTES, onProgress)
        }
    }

    /** a phone that still has the old big model gets the small one in the background */
    suspend fun upgradeTips(context: Context) {
        if (!smallReady(context)) packed(context, "scene8.sbp", SCENE_NAME, SCENE_MIN, 120_000_000L) { _, _ -> }
    }

    /** the old file (318 MB) is not needed any more. Not while a scan may be reading it: called at the start of the game and before the first scan */
    fun dropOldTips(context: Context) {
        if (!smallReady(context)) return
        tipsModelFile(context).delete()
        File(context.filesDir, "$TIPS_FILE_NAME.part").delete()
    }

    private suspend fun packed(
        context: Context, packName: String, fileName: String, minBytes: Long, minPack: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File {
        val target = File(context.filesDir, fileName)
        if (target.length() >= minBytes) return target
        val pack = download(context, PACK_BASE + packName, packName, minPack, onProgress)
        val lock = locks.getOrPut("unpack $fileName") { kotlinx.coroutines.sync.Mutex() }
        lock.lock()
        try {
            if (target.length() < minBytes) withContext(Dispatchers.IO) {
                try {
                    PackedModel.unpack(pack, target)
                } finally {
                    pack.delete() // unpacked, or damaged: then the next try downloads it again
                }
            }
        } finally {
            lock.unlock()
        }
        return target
    }

    /** מוריד את שלושת קבצי SAM (כ-36MB בסך הכל). הדיווח: שם הקובץ + התקדמות */
    suspend fun ensureSamModels(
        context: Context,
        onProgress: (name: String, downloaded: Long, total: Long) -> Unit
    ): SamFiles {
        suspend fun part(name: String, pack: String, min: Long, minPack: Long, label: String): File = try {
            packed(context, pack, name, min, minPack) { d, t -> onProgress(label, d, t) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ModelStore", "small $label failed, taking the full one", e)
            download(context, SAM_BASE + name, name, min) { d, t -> onProgress(label, d, t) }
        }
        val prompt = download(context, SAM_BASE + SAM_PROMPT_NAME, SAM_PROMPT_NAME, SAM_PROMPT_MIN) { d, t ->
            onProgress("prompt", d, t)
        }
        val decoder = part(SAM_DECODER_NAME, "sam_decoder8.sbp", SAM_DECODER_MIN, 4_500_000L, "decoder")
        val encoder = part(SAM_ENCODER_NAME, "sam_encoder8.sbp", SAM_ENCODER_MIN, 28_000_000L, "encoder")
        return SamFiles(encoder, decoder, prompt)
    }

    private suspend fun download(
        context: Context,
        url: String,
        fileName: String,
        minBytes: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File {
        val lock = locks.getOrPut(fileName) { kotlinx.coroutines.sync.Mutex() }
        while (!lock.tryLock()) {
            // already on its way: show how far it is
            onProgress(File(context.filesDir, "$fileName.part").length(), totals[fileName] ?: -1L)
            kotlinx.coroutines.delay(300)
        }
        try {
            return fetch(context, url, fileName, minBytes) { d, t -> totals[fileName] = t; onProgress(d, t) }
        } finally {
            lock.unlock()
        }
    }

    private suspend fun fetch(
        context: Context,
        url: String,
        fileName: String,
        minBytes: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val target = File(context.filesDir, fileName)
        if (target.exists() && target.length() >= minBytes) return@withContext target

        val part = File(context.filesDir, "$fileName.part")
        var attempt = 0
        while (true) {
            attempt++
            val resumeFrom = if (part.exists()) part.length() else 0L
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 20_000
                connection.readTimeout = 30_000
                connection.instanceFollowRedirects = true
                if (resumeFrom > 0L) connection.setRequestProperty("Range", "bytes=$resumeFrom-")
                connection.connect()
                val code = connection.responseCode
                if (code == 416) {
                    // כבר הורד הכל
                    break
                }
                if (code != 200 && code != 206) error("Download failed: HTTP $code")
                val append = code == 206 && resumeFrom > 0L
                val startAt = if (append) resumeFrom else 0L
                val total = if (connection.contentLengthLong > 0L) startAt + connection.contentLengthLong else -1L
                var downloaded = startAt
                connection.inputStream.use { input ->
                    FileOutputStream(part, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var lastReport = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReport > 250) {
                                lastReport = now
                                onProgress(downloaded, total)
                            }
                        }
                    }
                }
                onProgress(downloaded, total)
                break
            } catch (e: java.io.IOException) {
                if (attempt >= 5) throw e
            } finally {
                connection.disconnect()
            }
        }
        if (part.length() < minBytes) {
            part.delete()
            error("Downloaded file is too small: $fileName")
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) error("Could not save $fileName")
        target
    }
}