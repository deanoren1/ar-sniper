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
    /** a new photo: the line must not mix it with the one before */
    fun newPhoto(c: Context) { prefs(c).edit().apply { for (k in listOf("people", "scan", "read", "objects", "remove", "hold")) remove(k) }.apply() }
    fun report(c: Context): String = listOf("download", "people", "scan", "read", "objects", "remove")
        .mapNotNull { k -> prefs(c).getString(k, null)?.let { "$k $it" } }.joinToString("  \u00B7  ")
}
