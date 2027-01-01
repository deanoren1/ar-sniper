package com.arsniper.ml

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** what makes the first photo on a phone fast: several processor cores, a memory of a bad graphics chip, and models that are fetched ahead */
object MlSpeed {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** how many cores a model gets while the player waits for it (without this the library uses one) */
    val cores: Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

    fun cpu(threads: Int = cores): CompiledModel.Options =
        CompiledModel.Options(Accelerator.CPU).apply { cpuOptions = CompiledModel.CpuOptions(threads, null, null) }

    /**
     * One environment of the model library for the whole game, never closed. Without it every model gets its own, and a second model on the
     * graphics chip fails while the first is still open (github.com/google-ai-edge/LiteRT/issues/5264: litert_compiled_model.cc:139, :82).
     * Here that was the scene model, loaded while the camera is open: reading the photo and removing people then fell to the processor, and
     * after several photos the scan itself failed.
     */
    val env: com.google.ai.edge.litert.Environment by lazy { com.google.ai.edge.litert.Environment.create() }

    /**
     * How a model runs on this phone. The graphics chip normally counts in short numbers (16 bit); on some phones (Nothing) the scene model
     * then gives broken results. So: short numbers, then full numbers (32 bit, slower but still far from the processor), then the processor.
     * What worked is remembered, so the next photo starts with it.
     */
    enum class Chip(val label: String) { GPU("GPU"), GPU32("GPU32"), CPU("CPU") }

    private fun mark(model: File) = File(model.path + ".chip")
    fun chipFor(model: File): Chip = try { Chip.valueOf(mark(model).readText().trim()) } catch (_: Throwable) { Chip.GPU }

    /** [chip] gave broken numbers for this model: what to use from now on */
    fun after(model: File, chip: Chip): Chip {
        val next = if (chip == Chip.GPU) Chip.GPU32 else Chip.CPU
        try { mark(model).writeText(next.name) } catch (_: Throwable) { }
        return next
    }

    fun gpu(chip: Chip): CompiledModel.Options = CompiledModel.Options(Accelerator.GPU).apply {
        if (chip == Chip.GPU32) gpuOptions = CompiledModel.GpuOptions(precision = CompiledModel.GpuOptions.Precision.FP32)
    }

    /**
     * The preparation of the graphics chip is not kept between photos. A version that kept it (GpuOptions.serializationDir) ran everything on
     * the processor on a Galaxy A54 (1.1.2027); that may have been the missing shared [env] and not the saving, it was not tried again.
     * This clears what that version left on the phone, also its marks of a "bad" chip.
     */
    private fun clearSaved(c: Context) {
        val p = prefs(c)
        if (p.getBoolean("saved_cleared4", false)) return
        try {
            c.filesDir.listFiles().orEmpty().filter { it.name.endsWith(".gpu") || it.name.endsWith(".gputry") || it.name.endsWith(".nogpu") || it.name.endsWith(".nogpu2") || it.name.endsWith(".nogpu3") }
                .forEach { it.deleteRecursively() }
            p.edit().putBoolean("saved_cleared4", true).apply()
        } catch (_: Throwable) { }
    }

    /** why the graphics chip was not used, for the times line */
    @Volatile var whyCpu = ""
    fun gpuFailed(where: String, e: Throwable?) {
        val one = where + ": " + (e?.let { "${it.javaClass.simpleName} ${it.message.orEmpty()}" } ?: "bad numbers").replace('\n', ' ').take(110)
        // the last three, so that one trouble does not hide another
        if (one !in whyCpu) whyCpu = (whyCpu.split("  |  ").filter { it.isNotEmpty() } + one).takeLast(3).joinToString("  |  ")
    }

    @Volatile private var fetching = false

    /** gets the photo models (about 168 MB, once) before they are needed. [wifiOnly] = only when the connection is not paid by size */
    fun prepare(context: Context, wifiOnly: Boolean) {
        val app = context.applicationContext
        ModelStore.dropOldTips(app)
        clearSaved(app)
        if (fetching || (ModelStore.samReady(app) && (ModelStore.smallReady(app) || !wifiOnly && ModelStore.tipsReady(app)))) return
        if (wifiOnly && !unmetered(app)) return
        fetching = true
        scope.launch {
            val t = System.currentTimeMillis()
            try {
                ModelStore.ensureTipsModel(app) { _, _ -> }
                ModelStore.ensureSamModels(app) { _, _, _ -> }
                if (wifiOnly) ModelStore.upgradeTips(app)
                note(app, "download", t)
            } catch (_: Throwable) {
                // no network: the photo screen tries again and shows it
            } finally {
                fetching = false
            }
        }
    }

    private fun unmetered(c: Context): Boolean = try {
        val m = c.getSystemService(ConnectivityManager::class.java)
        m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    } catch (_: Throwable) { false }

    // the last times of every step, shown in SETTINGS > CREATOR TOOLS
    private fun prefs(c: Context) = c.getSharedPreferences("scan_times", Context.MODE_PRIVATE)
    fun note(c: Context, step: String, startMs: Long, how: String = "") =
        prefs(c).edit().putString(step, "${(System.currentTimeMillis() - startMs) / 1000}s${if (how.isEmpty()) "" else " $how"}").apply()
    fun noteScan(c: Context, startMs: Long, m: SceneSegmenter) {
        note(c, "scan", startMs, "${m.accelerator} (chip ${m.runMs / 1000}s)")
        noteLoad(c, "load", m.loadMs)
    }
    /** the photo was scanned some time before and nothing was scanned now: the line says so instead of leaving the step out */
    fun noteSavedScan(c: Context) { if (prefs(c).getString("scan", null) == null) prefs(c).edit().putString("scan", "already saved").apply() }
    /** how long the model itself took to open */
    fun noteLoad(c: Context, step: String, ms: Long) =
        prefs(c).edit().putString(step, "%.1fs".format(java.util.Locale.US, ms / 1000f)).apply()
    /**
     * From this shape a picture is a panorama (as everywhere else in the game), and the object model, which works on a square, is skipped.
     * It was 2.2, and a phone with a 20:9 screen takes photos of 2.22: none of them got the exact hiding places (2.1.2027)
     */
    const val WIDE = 2.6f
    fun isWide(w: Int, h: Int) = w.toFloat() / h >= WIDE

    /** the size of the photo, for the times line */
    fun noteSize(c: Context, w: Int, h: Int) = prefs(c).edit().putString("size", "${w}x$h" + if (isWide(w, h)) " wide" else "").apply()
    /** a new photo: the line must not mix it with the one before */
    fun newPhoto(c: Context) { whyCpu = ""; prefs(c).edit().apply { for (k in listOf("size", "people", "load", "scan", "readload", "read", "objects", "remove", "hold")) remove(k) }.apply() }
    fun report(c: Context): String = listOf("size", "download", "people", "load", "scan", "readload", "read", "objects", "remove")
        .mapNotNull { k -> prefs(c).getString(k, null)?.let { "$k $it" } }.joinToString("  \u00B7  ") + if (whyCpu.isEmpty()) "" else "  \u00B7  NOTE: $whyCpu"
}
