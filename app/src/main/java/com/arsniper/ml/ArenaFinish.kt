package com.arsniper.ml

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * The end of the scan of a new photo (the search for objects) as work of its own, not of a screen: at [HAND_OVER] the player already
 * goes on to "how do you want to play", and the last part is done behind that screen. The game starts only when it is finished.
 */
object ArenaFinish {
    private const val TAG = "ArenaFinish"

    /** from here the player does not wait on the loading screen any more (the bar goes on, on the next screen) */
    const val HAND_OVER = 0.7f
    private const val FROM = HAND_OVER

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    var running by mutableStateOf(false)
        private set

    /** the same bar as on the loading screen, 0..1 */
    var progress by mutableFloatStateOf(1f)
        private set

    /** stars and a tip for the photo, when everything was found */
    var advice by mutableStateOf<PhotoAdvice.Result?>(null)
        private set

    /** takes over [sam] and closes it at the end */
    @Synchronized
    fun begin(context: Context, analysis: SceneAnalysis, cacheKey: String?, sam: Sam2Segmenter, segment: (Float, Float) -> Array<FloatArray>) {
        cancel()
        val app = context.applicationContext
        progress = FROM
        running = true
        lateinit var me: Job
        me = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val startMs = System.currentTimeMillis()
            try {
                val found = SamAuto.run(
                    analysis, SceneSession.finderSpots, segment,
                    { done, total -> if (job === me) progress = FROM + (1f - FROM) * done / maxOf(total, 1) },
                    cancelled = { !me.isActive }
                )
                Log.e("REMOVETEST", "finish: found ${found.size}")
                ensureActive()
                UserObjects.save(app.filesDir, cacheKey ?: "none", found, SamAuto.CACHE_PREFIX, SamAuto.MAX_MASKS)
                MlSpeed.note(app, "objects", startMs)
                // another photo may be open by now: then only the saved file matters
                if (SceneSession.analysis === analysis) {
                    SceneSession.setSamMasks(found)
                    val a = runCatching { PhotoAdvice.now(analysis) }.getOrNull()
                    if (job === me) advice = a
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // the hiding places that were found by type are there, so the game can go on
                Log.w(TAG, "objects failed", e)
                MlSpeed.gpuFailed("objects search", e)
            } finally {
                sam.close()
                synchronized(ArenaFinish) { if (job === me) { running = false; progress = 1f } }
            }
        }
        job = me
        me.start()
    }

    /** only for pictures of the screens in tests */
    @androidx.annotation.VisibleForTesting
    fun show(at: Float, tip: PhotoAdvice.Result? = null) {
        running = at < 1f
        progress = at
        advice = tip
    }

    /** another photo, or this one is being changed */
    @Synchronized
    fun cancel() {
        job?.cancel()
        job = null
        running = false
        progress = 1f
        advice = null
    }
}
