package com.arsniper.ml

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.arsniper.data.PhotoRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The work on a new photo that starts before the player waits for it:
 * - while the camera is open the scene model is already loaded ([warm]);
 * - right after the capture, while people are looked for, the photo is read by the object model and then the scene is scanned;
 *   during that scan (graphics chip) the object model already tries its points (processor), so its turn is almost free;
 * - the scan itself waits for the answer "is there a person" (2-3 seconds, the photo is being read at that time anyway): scanning a photo
 *   that is about to change was work done twice;
 * - if people were removed by hand later, only the squares of the scan that they touched are scanned again.
 * Everything here is a shortcut: when something is missing or fails, the scan screen does the whole work by itself as before.
 */
object PhotoPrep {
    private const val TAG = "PhotoPrep"
    private const val PEOPLE_WAIT_MS = 12_000L
    private const val READ_WAIT_MS = 20_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // ---- the scanned squares of one photo ----

    class Square(val left: Int, val top: Int, val side: Int, val labels: ByteArray, val depth: FloatArray)

    /**
     * [before] = the squares of the same photo before the area [removed] was taken out of it. Those that the area does not touch
     * are still right. They are asked for when needed, so a square that was in the middle when the work stopped also counts.
     */
    class Squares(val width: Int, val height: Int, val key: String, private val before: Squares? = null, private val removed: PersonMask? = null) {
        private val all = HashMap<Long, Square>()
        fun get(left: Int, top: Int, side: Int): Square? {
            synchronized(all) { all[left * 100_000L + top] }?.takeIf { it.side == side }?.let { return it }
            val old = before?.get(left, top, side) ?: return null
            return if (removed == null || touches(removed, old, height / 24)) null else old
        }
        fun put(s: Square) = synchronized(all) { all[s.left * 100_000L + s.top] = s }
    }

    internal fun touches(mask: PersonMask, s: Square, margin: Int): Boolean {
        val x0 = (s.left - margin).coerceAtLeast(0); val x1 = (s.left + s.side + margin).coerceAtMost(mask.width)
        val y0 = (s.top - margin).coerceAtLeast(0); val y1 = (s.top + s.side + margin).coerceAtMost(mask.height)
        for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) if (mask.data[y * mask.width + x]) return true
        return false
    }

    // ---- the object model, working ahead ----

    class Ahead(val sam: Sam2Segmenter, val key: String) {
        private val done = HashMap<Long, Array<ShortArray>>()
        @Volatile var stop = false
        private fun id(x: Float, y: Float) = (x.toRawBits().toLong() shl 32) xor (y.toRawBits().toLong() and 0xffffffffL)

        internal fun work(points: List<Pair<Float, Float>>, check: () -> Unit) {
            for ((x, y) in points) {
                check()
                if (stop) return
                val m = sam.segment(x, y)
                // the numbers are kept in half the memory: steps of 1/256, far below what the choice of masks notices
                val small = Array(m.size) { k -> ShortArray(m[k].size) { i -> (m[k][i] * 256f).coerceIn(-32000f, 32000f).toInt().toShort() } }
                synchronized(done) { done[id(x, y)] = small }
            }
        }

        fun ready(): Int = synchronized(done) { done.size }

        fun segment(x: Float, y: Float): Array<FloatArray> {
            val s = synchronized(done) { done.remove(id(x, y)) }
            Log.e("REMOVETEST", if (s != null) "point ahead" else "point live")
            if (s != null) return Array(s.size) { k -> FloatArray(s[k].size) { i -> s[k][i] / 256f } }
            stop = true
            return sam.segment(x, y)
        }
    }

    // ---- state ----

    private var warmed: SceneSegmenter? = null
    private var warmJob: Job? = null
    private var job: Job? = null
    @Volatile private var jobKey: String? = null
    @Volatile private var progress = 0 to 1
    @Volatile private var squares: Squares? = null
    private var ahead: Ahead? = null
    @Volatile private var scanned = false
    /** opens when the photo was read by the object model, or will not be */
    @Volatile private var read = CountDownLatch(0)
    /** the answer of the search for people: the scan may start */
    @Volatile private var people = CompletableDeferred<Unit>()

    private fun totalGb(c: Context): Float = try {
        val i = ActivityManager.MemoryInfo()
        c.getSystemService(ActivityManager::class.java).getMemoryInfo(i)
        if (i.lowMemory) 0f else i.totalMem / 1_073_741_824f
    } catch (_: Throwable) { 0f }

    /** phones of 6 GB and up keep the object model open during the scan; of 8 GB and up also load the scene model ahead */
    private fun roomForTwo(c: Context) = totalGb(c) >= 5.2f
    private fun roomToWarm(c: Context) = totalGb(c) >= 6.8f

    /** the camera is open: load the scene model now (several seconds on a graphics chip) */
    @Synchronized
    fun warm(context: Context) {
        val app = context.applicationContext
        if (warmed != null || warmJob?.isActive == true || !ModelStore.tipsReady(app) || !roomToWarm(app)) return
        warmJob = scope.launch {
            try {
                ModelGate.background {
                    ensureActive()
                    val m = SceneSegmenter(ModelStore.readyTips(app))
                    synchronized(PhotoPrep) { if (isActiveNow(this)) warmed = m else m.close() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "warm up failed", e)
            }
        }
    }

    private fun isActiveNow(s: CoroutineScope): Boolean = s.coroutineContext[Job]?.isActive == true

    /** left the camera without a photo */
    @Synchronized
    fun cool() {
        warmJob?.cancel()
        warmJob = null
        val m = warmed ?: return
        warmed = null
        Thread { ModelGate.background { m.close() } }.start()
    }

    /** the loaded scene model, or a new one. Call inside the gate; the caller closes it */
    fun takeSegmenter(modelFile: File): SceneSegmenter {
        synchronized(this) { warmed.also { warmed = null } }?.let { return it }
        return SceneSegmenter(modelFile)
    }

    /** a new photo was just taken: start on it in the background */
    @Synchronized
    fun start(context: Context, keepSquares: Boolean = false, waitForPeople: Boolean = false) {
        val app = context.applicationContext
        stopWork()
        if (!keepSquares) { squares = null; MlSpeed.newPhoto(app) }
        if (!ModelStore.tipsReady(app)) return
        val file = PhotoRepository.currentFile(app) ?: return
        val latch = CountDownLatch(1)
        read = latch
        val answer = CompletableDeferred<Unit>()
        people = answer
        if (!waitForPeople) answer.complete(Unit)
        job = scope.launch {
            try {
                val key = AnalysisCache.keyFor(file)
                jobKey = key
                if (AnalysisCache.load(app.filesDir, key) != null) return@launch
                val photo = PhotoRepository.load(app) ?: return@launch
                MlSpeed.noteSize(app, photo.width, photo.height)
                val sq = squaresFor(key, photo) ?: Squares(photo.width, photo.height, key).also { squares = it }
                if (!MlSpeed.isWide(photo.width, photo.height) && ModelStore.samReady(app) && roomForTwo(app)) try {
                    val t = System.currentTimeMillis()
                    val sam = ModelGate.foreground { ensureActive(); openAhead(app, photo) }
                    MlSpeed.note(app, "read", t, sam.encoderAccelerator)
                    MlSpeed.noteLoad(app, "readload", sam.loadMs)
                    val a = Ahead(sam, key)
                    val kept = synchronized(PhotoPrep) { if (isActiveNow(this)) { ahead = a; true } else false }
                    if (!kept) sam.close() else launch {
                        try { a.work(SamAuto.gridPoints()) { ensureActive() } } catch (e: CancellationException) { throw e } catch (e: Throwable) { Log.w(TAG, "objects ahead", e) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w(TAG, "object model ahead failed", e)
                    MlSpeed.gpuFailed("objects ahead", e)
                }
                latch.countDown()
                withTimeoutOrNull(PEOPLE_WAIT_MS) { answer.await() }
                scan(app, photo, key, sq) { ensureActive() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "scan ahead failed", e)
            }
        }.also { it.invokeOnCompletion { latch.countDown() } }
    }

    private fun openAhead(app: Context, photo: Bitmap): Sam2Segmenter {
        val sam = Sam2Segmenter(ModelStore.readySam(app))
        try {
            sam.encode(photo)
            sam.dropEncoder()
            return sam
        } catch (e: Throwable) {
            sam.close()
            throw e
        }
    }

    private fun scan(app: Context, photo: Bitmap, key: String, sq: Squares, check: () -> Unit) {
        val a = ModelGate.foreground {
            check()
            val m = takeSegmenter(ModelStore.readyTips(app))
            try {
                val t = System.currentTimeMillis()
                m.analyze(photo, { d, n -> Log.e("REMOVETEST", "square $d of $n"); check(); progress = d to n }, sq).also { MlSpeed.noteScan(app, t, m) }
            } finally {
                m.close()
            }
        }
        AnalysisCache.save(app.filesDir, key, a)
        scanned = true
    }

    /** there is still work on this photo that the player would have to wait for on the next screen */
    fun working(): Boolean = !scanned && synchronized(this) { job }?.isActive == true

    /** the scan screen: waits for the work on this photo, if there is any */
    suspend fun join(context: Context, onProgress: (Int, Int) -> Unit) {
        val j = synchronized(this) { job } ?: return
        val file = PhotoRepository.currentFile(context) ?: return
        val key = AnalysisCache.keyFor(file)
        while (j.isActive) {
            val mine = jobKey
            if (mine != null && mine != key) { cancel(); return }
            progress.let { (d, n) -> onProgress(d, n) }
            // the objects of this job go on by themselves; the scan is finished when its result is on the disk
            if (AnalysisCache.has(context.filesDir, key)) return
            kotlinx.coroutines.delay(60)
        }
    }

    /** the squares that are still right for the current photo */
    fun squaresFor(key: String?, photo: Bitmap): Squares? =
        squares?.takeIf { key != null && it.key == key && it.width == photo.width && it.height == photo.height }

    /** nobody in the photo (or it could not be checked): the scan may start */
    fun nobody() { people.complete(Unit) }

    /** people were found: first the reading of the photo ends (whoever cuts them out needs exactly that), then as [yieldTo] */
    fun yieldWhenRead(): Sam2Segmenter? {
        try { read.await(READ_WAIT_MS, TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { }
        return yieldTo()
    }

    /** people were found in the photo: stop, and give the open object model to whoever cuts them out (it has read this same photo) */
    @Synchronized
    fun yieldTo(): Sam2Segmenter? {
        job?.cancel()
        job = null
        val a = ahead
        ahead = null
        a?.stop = true
        return a?.sam
    }

    /** the photo was cleaned and saved: what the removed area did not touch stays, and the rest goes on at once */
    fun cleaned(context: Context, mask: PersonMask, keyBefore: String?) {
        val old = squares?.takeIf { it.key == keyBefore && it.width == mask.width && it.height == mask.height }
        val file = PhotoRepository.currentFile(context) ?: return
        squares = old?.let { Squares(it.width, it.height, AnalysisCache.keyFor(file), it, mask) }
        start(context, keepSquares = true)
    }

    /** the object model of this photo, already read, with the points it managed to try */
    @Synchronized
    fun takeAhead(key: String?): Ahead? {
        val a = ahead ?: return null
        ahead = null
        if (key == null || a.key != key) { a.stop = true; a.sam.close(); return null }
        return a
    }

    @Synchronized
    private fun stopWork() {
        job?.cancel()
        job = null
        jobKey = null
        scanned = false
        progress = 0 to 1
        ahead?.let { it.stop = true; it.sam.close() }
        ahead = null
    }

    fun cancel() { stopWork(); cool() }
}
