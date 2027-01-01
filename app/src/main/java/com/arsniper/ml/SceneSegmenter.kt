package com.arsniper.ml

import android.graphics.Bitmap
import com.google.ai.edge.litert.CompiledModel
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * מריץ את מודל TIPSv2 (LiteRT, GPU): מסווג כל נקודה בתמונה ל-150 קטגוריות (ADE20K)
 * ומעריך עומק. כדי לקבל פרטים קטנים, התמונה נחתכת לחלקים ריבועיים חופפים,
 * כל חלק מנותח בנפרד, והתוצאות מאוחדות על רשת אחת.
 *
 * קלט למודל: [1, 3, 448, 448] RGB בטווח 0..1.
 * פלטים לפי הסדר: עומק [448x448] במטרים, נורמלים [3x448x448], סיווג [150x256x256].
 */
class SceneSegmenter(private val modelFile: File, useGpu: Boolean = true, private val threads: Int = MlSpeed.cores) {

    /** "GPU", "GPU32" או "CPU": בחלק מהמכשירים ה-GPU מחזיר ערכים לא תקינים (NaN), ואז עוברים ל-CPU (וזוכרים, כדי לא לנסות שוב בכל תמונה) */
    var accelerator = "CPU"
        private set

    /** for the times line: opening the model, the work of the chip itself */
    var loadMs = 0L
        private set
    var runMs = 0L
        private set

    /** the preparation for the graphics chip was already on the phone */
    var fromSaved = false
        private set
    private var saving = false
    private var firstRun = true

    private lateinit var model: CompiledModel
    private var inputBuffers = emptyList<com.google.ai.edge.litert.TensorBuffer>()
    private var outputBuffers = emptyList<com.google.ai.edge.litert.TensorBuffer>()

    init {
        open(if (useGpu) MlSpeed.chipFor(modelFile) else MlSpeed.Chip.CPU)
    }

    /** the model together with its memory: on a graphics chip it is the memory that can be refused, after the model itself was opened */
    private fun open(chip: MlSpeed.Chip, save: Boolean = true) {
        val t = System.currentTimeMillis()
        if (chip != MlSpeed.Chip.CPU) for (attempt in 0..2) {
            saving = save && attempt == 0 && MlSpeed.maySave(modelFile)
            // the first turn belongs to the saved preparation; without it there are two
            if (attempt == 0 && !saving) continue
            fromSaved = saving && MlSpeed.hasSaved(modelFile)
            firstRun = true
            try {
                if (saving) MlSpeed.savedStarts(modelFile)
                load(MlSpeed.gpu(chip, if (saving) modelFile else null))
                if (saving) MlSpeed.savedWorked(modelFile)
                accelerator = chip.label
                loadMs = System.currentTimeMillis() - t
                return
            } catch (e: Throwable) {
                if (saving) MlSpeed.savedFailed(modelFile)
                android.util.Log.w("SceneSegmenter", "no GPU for this model (try $attempt)", e)
                MlSpeed.gpuFailed(if (saving) "scan saved open" else "scan open", e)
                System.gc()
                Thread.sleep(300)
            }
        }
        saving = false
        fromSaved = false
        load(MlSpeed.cpu(threads))
        accelerator = "CPU"
        loadMs = System.currentTimeMillis() - t
    }

    private fun load(options: CompiledModel.Options) {
        model = CompiledModel.create(modelFile.absolutePath, options, MlSpeed.env)
        try {
            inputBuffers = model.createInputBuffers()
            outputBuffers = model.createOutputBuffers()
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    private fun switchToCpu() {
        close()
        open(MlSpeed.Chip.CPU)
    }

    private fun hasBadValues(values: FloatArray): Boolean {
        for (v in values) if (!v.isFinite()) return true
        return false
    }

    private class TileResult(val labels: ByteArray, val depth: FloatArray)

    fun analyze(photo: Bitmap, onProgress: (done: Int, total: Int) -> Unit, squares: PhotoPrep.Squares? = null): SceneAnalysis {
        val width = photo.width
        val height = photo.height
        // תמונה רחבה (פנורמה): רשת רחבה יותר, כדי שהפרטים לא יתפרסו על כל כך מעט תאים
        val photoAspect = width.toFloat() / height
        val gridWidth = if (photoAspect > 2.2f) (GRID_WIDTH * photoAspect / 1.8f).roundToInt().coerceIn(GRID_WIDTH, 1600) else GRID_WIDTH
        val gridHeight = (gridWidth.toFloat() * height / width).roundToInt().coerceAtLeast(1)

        val labels = ByteArray(gridWidth * gridHeight)
        val depth = FloatArray(gridWidth * gridHeight)
        val bestWeight = FloatArray(gridWidth * gridHeight)
        val blendWeight = FloatArray(gridWidth * gridHeight)
        val scales = ArrayList<Float>()

        val shortSide = min(width, height)
        val side = (shortSide * TILE_FRACTION).roundToInt().coerceIn(64, shortSide)
        val stride = (side * STRIDE_FRACTION).roundToInt().coerceAtLeast(1)

        val lefts = tileStarts(width, side, stride)
        val tops = tileStarts(height, side, stride)
        val total = lefts.size * tops.size

        var done = 0
        onProgress(0, total)
        for (top in tops) {
            for (left in lefts) {
                val known = squares?.get(left, top, side)
                val tile = if (known != null) TileResult(known.labels, known.depth) else {
                    val crop = Bitmap.createBitmap(photo, left, top, side, side)
                    runTile(crop).also {
                        if (crop !== photo) crop.recycle()
                        squares?.put(PhotoPrep.Square(left, top, side, it.labels, it.depth))
                    }
                }

                scales += TileMerge.add(
                    tile.labels, SEG_SIZE, tile.depth, INPUT_SIZE, left, top, side, width, height,
                    gridWidth, gridHeight, labels, depth, bestWeight, blendWeight
                )
                done += 1
                onProgress(done, total)
            }
        }
        TileMerge.finish(depth, blendWeight, scales)
        return SceneAnalysis(gridWidth, gridHeight, labels, depth, total)
    }

    /**
     * Also gives back the memory of the inputs and the results. Without it every scan left tens of megabytes on the graphics chip,
     * and after several photos in a row the next scan failed ("litert_tensor_buffer.cc:53").
     */
    fun close() {
        if (!LEAK) for (b in inputBuffers + outputBuffers) try { b.close() } catch (_: Throwable) { }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        try {
            model.close()
        } catch (e: Throwable) {
            // אין מה לעשות בכשל סגירה
        }
    }

    /** נקודות התחלה של חלקים לאורך ציר אחד, כך שהחלק האחרון נצמד לקצה */
    private fun tileStarts(length: Int, side: Int, stride: Int): List<Int> {
        val starts = ArrayList<Int>()
        var start = 0
        while (true) {
            starts.add(min(start, length - side))
            if (start + side >= length) break
            start += stride
        }
        return starts.distinct()
    }

    /** מריץ את המודל על חלק ריבועי אחד */
    private fun runTile(tileBitmap: Bitmap): TileResult {
        val scaled = Bitmap.createScaledBitmap(tileBitmap, INPUT_SIZE, INPUT_SIZE, true)
        val pixels = IntArray(INPUT_PLANE)
        scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        if (scaled !== tileBitmap) scaled.recycle()

        val input = FloatArray(3 * INPUT_PLANE)
        for (i in 0 until INPUT_PLANE) {
            val color = pixels[i]
            input[i] = ((color shr 16) and 0xFF) / 255f
            input[INPUT_PLANE + i] = ((color shr 8) and 0xFF) / 255f
            input[2 * INPUT_PLANE + i] = (color and 0xFF) / 255f
        }

        var depth: FloatArray
        var segmentation: FloatArray
        while (true) {
            try {
                val t = System.currentTimeMillis()
                // the first work with a saved preparation is watched: if the game dies here, the next time starts clean
                val watch = saving && firstRun
                if (watch) MlSpeed.savedStarts(modelFile)
                inputBuffers[0].writeFloat(input)
                model.run(inputBuffers, outputBuffers)
                depth = outputBuffers[0].readFloat()
                // the small model has no "surface direction" output (the game never used it)
                segmentation = outputBuffers[outputBuffers.size - 1].readFloat()
                if (watch) MlSpeed.savedWorked(modelFile)
                firstRun = false
                runMs += System.currentTimeMillis() - t
            } catch (e: Throwable) {
                // the graphics chip refused in the middle: the same part again on the processor
                if (accelerator == "CPU") throw e
                MlSpeed.gpuFailed(if (saving) "scan saved run" else "scan run", e)
                if (saving) {
                    MlSpeed.savedFailed(modelFile)
                    val same = MlSpeed.chipFor(modelFile)
                    close()
                    open(same, save = false)
                } else switchToCpu()
                continue
            }
            val bad = hasBadValues(depth) || hasBadValues(segmentation)
            if (!bad || accelerator == "CPU") break
            MlSpeed.gpuFailed("scan $accelerator", null)
            if (saving) {
                // maybe only the saved preparation is broken: first the same chip without it
                MlSpeed.savedFailed(modelFile)
                val same = MlSpeed.chipFor(modelFile)
                close()
                open(same, save = false)
                continue
            }
            // broken numbers: the same part again with full numbers, and if they are broken too, on the processor
            val next = MlSpeed.after(modelFile, if (accelerator == "GPU32") MlSpeed.Chip.GPU32 else MlSpeed.Chip.GPU)
            close()
            open(next)
        }
        // הגנה אחרונה: ערך לא תקין בעומק (גם ב-CPU) לא יפיל את הסריקה
        if (hasBadValues(depth)) {
            var sum = 0.0
            var count = 0
            for (v in depth) if (v.isFinite()) { sum += v; count += 1 }
            val fill = if (count > 0) (sum / count).toFloat() else 3f
            for (i in depth.indices) if (!depth[i].isFinite()) depth[i] = fill
        }
        for (i in segmentation.indices) if (!segmentation[i].isFinite()) segmentation[i] = -1e9f

        // לכל פיקסל: הקטגוריה עם הערך הגבוה ביותר
        val plane = SEG_SIZE * SEG_SIZE
        val labels = ByteArray(plane)
        // category after category, in the order the numbers lie in memory (point after point jumped all over 40 MB)
        val bestValue = segmentation.copyOf(plane)
        for (c in 1 until CLASS_COUNT) {
            val from = c * plane
            for (p in 0 until plane) {
                val value = segmentation[from + p]
                if (value > bestValue[p]) {
                    bestValue[p] = value
                    labels[p] = c.toByte()
                }
            }
        }
        return TileResult(labels, depth)
    }

    companion object {
        @JvmStatic var LEAK = false

        private const val INPUT_SIZE = 448
        private const val INPUT_PLANE = INPUT_SIZE * INPUT_SIZE
        private const val SEG_SIZE = 256
        private const val CLASS_COUNT = 150

        /** רוחב הרשת המאוחדת (הגובה לפי פרופורציות התמונה) */
        private const val GRID_WIDTH = 640

        /** גודל כל חלק, כחלק מהצלע הקצרה של התמונה */
        private const val TILE_FRACTION = 0.75f

        /** המרחק בין חלקים סמוכים, כחלק מגודל החלק (נמוך = יותר חפיפה) */
        private const val STRIDE_FRACTION = 0.8f
    }
}
