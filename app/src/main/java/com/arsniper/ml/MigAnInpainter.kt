package com.arsniper.ml

import android.content.Context
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel

/**
 * מעטפת למודל MI-GAN (LiteRT): מקבל קלט בגודל 512x512 (תמונה ומסכה)
 * ומחזיר תמונה שבה האזור המסומן מולא.
 *
 * קלט: [1, 4, 512, 512] = (mask - 0.5) ואחריו rgb * mask, כש-mask: 1 = לשמור, 0 = למחוק,
 *      ו-rgb בטווח [-1, 1].
 * פלט: [1, 3, 512, 512] בטווח [-1, 1].
 */
class MigAnInpainter(context: Context) {

    /** האם המודל רץ על ה-GPU (אחרת על ה-CPU) */
    var usesGpu: Boolean = false
        private set

    private val assets = context.assets
    private var model: CompiledModel = createModel(context)
    private var inputBuffers = emptyList<com.google.ai.edge.litert.TensorBuffer>()
    private var outputBuffers = emptyList<com.google.ai.edge.litert.TensorBuffer>()
    private var ready = false

    private fun createModel(context: Context): CompiledModel {
        return try {
            val gpuModel = CompiledModel.create(
                context.assets,
                MODEL_PATH,
                CompiledModel.Options(Accelerator.GPU),
                MlSpeed.env
            )
            usesGpu = true
            gpuModel
        } catch (e: Throwable) {
            Log.w(TAG, "GPU unavailable, falling back to CPU", e)
            MlSpeed.gpuFailed("remove open", e)
            CompiledModel.create(
                context.assets,
                MODEL_PATH,
                MlSpeed.cpu(),
                MlSpeed.env
            )
        }
    }

    /**
     * The graphics chip can refuse in the middle (seen on a phone: "litert_compiled_model.cc:139"), or give broken numbers.
     * Then the model moves to the normal processor, slower but safe, and the same area is filled again.
     */
    fun run(input: FloatArray): FloatArray {
        if (usesGpu) {
            try {
                val out = runOnce(input)
                if (valid(out)) return out
                Log.w(TAG, "GPU output is not valid, moving to CPU")
            } catch (e: Throwable) {
                Log.w(TAG, "GPU run failed, moving to CPU", e)
                MlSpeed.gpuFailed("remove run", e)
            }
            close()
            usesGpu = false
            model = CompiledModel.create(assets, MODEL_PATH, MlSpeed.cpu(), MlSpeed.env)
        }
        return runOnce(input)
    }

    private fun runOnce(input: FloatArray): FloatArray {
        if (!ready) {
            (inputBuffers + outputBuffers).forEach { try { it.close() } catch (_: Throwable) { } }
            inputBuffers = model.createInputBuffers()
            outputBuffers = model.createOutputBuffers()
            ready = true
        }
        inputBuffers[0].writeFloat(input)
        model.run(inputBuffers, outputBuffers)
        return outputBuffers[0].readFloat()
    }

    private fun valid(out: FloatArray): Boolean {
        var i = 0
        while (i < out.size) {
            if (!out[i].isFinite()) return false
            i += 61
        }
        return true
    }

    fun close() {
        (inputBuffers + outputBuffers).forEach { try { it.close() } catch (e: Throwable) { Log.w(TAG, "Failed to close a buffer", e) } }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        ready = false
        try {
            model.close()
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to close model", e)
        }
    }

    companion object {
        private const val TAG = "MigAnInpainter"
        private const val MODEL_PATH = "migan_fp16.tflite"
    }
}
