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

    // a graphics chip that gave broken numbers for a model gives them every time: go straight to the processor next time
    private fun mark(model: File) = File(model.path + ".nogpu")
    fun gpuBad(model: File): Boolean = mark(model).exists()
    fun rememberGpuBad(model: File) { try { mark(model).writeText(android.os.Build.MODEL) } catch (_: Throwable) { } }

    // ---- what the graphics chip prepared for a model is kept on the phone, so the next photo does not prepare it again ----

    private fun savedDir(model: File) = File(model.path + ".gpu")
    private fun strikes(model: File) = File(model.path + ".gputry")
    private fun strikeCount(model: File) = try { strikes(model).readText().trim().toInt() } catch (_: Throwable) { 0 }

    /** before work with the saved preparation; [savedWorked] after it. If the game died in between, the mark stays and the next time starts clean */
    fun savedStarts(model: File) { try { strikes(model).writeText("${strikeCount(model) + 1}") } catch (_: Throwable) { } }
    fun savedWorked(model: File) { strikes(model).delete() }

    /** false = three times in a row it ended in the middle: this phone works without the saved preparation */
    fun maySave(model: File): Boolean {
        val n = strikeCount(model)
        if (n in 1..2) dropSaved(model)
        return n < 3
    }
    fun dropSaved(model: File) { savedDir(model).deleteRecursively() }
    fun hasSaved(model: File): Boolean = savedDir(model).listFiles()?.any { it.length() > 0 } == true

    fun gpu(model: File, save: Boolean): CompiledModel.Options = CompiledModel.Options(Accelerator.GPU).apply {
        if (!save) return@apply
        val dir = savedDir(model)
        if (!dir.isDirectory && !dir.mkdirs()) return@apply
        // another model file or another system version (= another graphics driver) never gets the old preparation
        val key = "m" + Integer.toHexString("${model.name}|${model.length()}|${android.os.Build.FINGERPRINT}".hashCode())
        gpuOptions = CompiledModel.GpuOptions(
            serializationDir = dir.absolutePath, modelCacheKey = key, serializeProgramCache = true, serializeExternalTensors = false
        )
    }

    @Volatile private var fetching = false

    /** gets the photo models (about 168 MB, once) before they are needed. [wifiOnly] = only when the connection is not paid by size */
    fun prepare(context: Context, wifiOnly: Boolean) {
        val app = context.applicationContext
        ModelStore.dropOldTips(app)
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
        noteLoad(c, "load", m.loadMs, m.fromSaved)
    }
    /** the photo was scanned some time before and nothing was scanned now: the line says so instead of leaving the step out */
    fun noteSavedScan(c: Context) { if (prefs(c).getString("scan", null) == null) prefs(c).edit().putString("scan", "already saved").apply() }
    /** how long the model itself took to open, and whether its preparation was already on the phone */
    fun noteLoad(c: Context, step: String, ms: Long, saved: Boolean) =
        prefs(c).edit().putString(step, "%.1fs".format(java.util.Locale.US, ms / 1000f) + if (saved) " saved" else " new").apply()
    /** a new photo: the line must not mix it with the one before */
    fun newPhoto(c: Context) { prefs(c).edit().apply { for (k in listOf("people", "load", "scan", "readload", "read", "objects", "remove", "hold")) remove(k) }.apply() }
    fun report(c: Context): String = listOf("download", "people", "load", "scan", "readload", "read", "objects", "remove")
        .mapNotNull { k -> prefs(c).getString(k, null)?.let { "$k $it" } }.joinToString("  \u00B7  ")
}
