package com.arsniper.ui.review

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.DisposableEffect
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.imageResource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.ui.components.OutlinedText
import com.arsniper.data.PhotoRepository
import com.arsniper.ml.ModelStore
import com.arsniper.ml.PersonMask
import com.arsniper.ml.PersonRefiner
import com.arsniper.ml.PersonRemover
import com.arsniper.ml.PersonSegmenter
import com.arsniper.ml.Sam2Segmenter
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class BrushMode { Add, Erase }

/** רדיוסי המברשת ב-dp: קטן (לאדם זעיר), בינוני, גדול */
private val BRUSH_RADII_DP = floatArrayOf(6f, 14f, 28f)
private val BRUSH_LABELS = arrayOf("S", "M", "L")

private val OVERLAY_RED = AndroidColor.argb(150, 255, 0, 0)

private class ReviewResult(
    val bitmap: Bitmap,
    val photo: ImageBitmap,
    val mask: PersonMask,
    val overlay: Bitmap,
    val seconds: Float,
    /** הערה על דיוק המסכה (ריקה אם לא דויקה) */
    val refineNote: String,
    /** nobody that is surely a person: nothing to remove */
    val nobody: Boolean = false
)

/**
 * מסך בדיקה ועריכה אחרי הצילום: מציג את התמונה, מסמן באדום אנשים שזוהו,
 * מאפשר להוסיף סימון (ADD) או למחוק סימון שגוי (ERASE),
 * ומסיר את האנשים המסומנים (REMOVE).
 * ROTATE מסובב תמונה שנשמרה על הצד.
 */
@Composable
fun ReviewScreen(
    onContinue: () -> Unit,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier,
    /** the player asked to fix the photo by hand. Otherwise everything goes by itself: clear people are removed and the game goes on */
    manual: Boolean = false
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()

    var edit by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(manual) }
    var result by remember { mutableStateOf<ReviewResult?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var overlayVersion by remember { mutableStateOf(0) }
    var mode by remember { mutableStateOf(BrushMode.Add) }
    var brushIndex by remember { mutableStateOf(1) }
    var boxWidth by remember { mutableStateOf(0) }
    // תמונה רחבה (פנורמה): איזה חלק ממנה רואים. -1 = קצה שמאל, 1 = קצה ימין
    var panBias by remember { mutableStateOf(0f) }
    var boxHeight by remember { mutableStateOf(0) }

    // מצב ההסרה
    var cleaned by remember { mutableStateOf<Bitmap?>(null) }
    var removing by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var removeInfo by remember { mutableStateOf<String?>(null) }

    // עולה בכל סיבוב של התמונה, כדי שהניתוח ירוץ מחדש על התמונה המסובבת
    var reloadKey by remember { mutableStateOf(0) }

    // בחירה בנגיעה (SAM), ביטול, תפריט ותיקון עדין
    val samHolder = remember { arrayOfNulls<Sam2Segmenter>(1) }
    val undoStack = remember { mutableListOf<BooleanArray>() }
    var samBusy by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var fineTune by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            try { samHolder[0]?.close() } catch (e: Throwable) { }
            samHolder[0] = null
        }
    }

    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) { preview = withContext(Dispatchers.IO) { if (manual) PhotoRepository.restoreOriginal(context); runCatching { PhotoRepository.loadSmall(context)?.asImageBitmap() }.getOrNull() } }

    LaunchedEffect(reloadKey) {
        // הניתוח של הסצנה הקודמת נשאר בזיכרון אחרי משחק: משחררים אותו לפני הזיהוי (אחרת OOM אחרי כמה תמונות)
        com.arsniper.ml.ArenaFinish.cancel()
        com.arsniper.ml.SceneSession.clear()
        if (edit) {
            com.arsniper.ml.PhotoPrep.cancel()
            withContext(Dispatchers.IO) { PhotoRepository.restoreOriginal(context) }
        } else {
            // the scan of the scene starts now, while people are still looked for
            com.arsniper.ml.PhotoPrep.start(context, waitForPeople = true)
        }
        val startMs = System.currentTimeMillis()
        var outcome = withContext(Dispatchers.Default) {
            runCatching { analyze(context, samHolder) { !edit } }
        }
        if (outcome.isFailure) {
            // ניסיון שני אחרי שחרור זיכרון
            try { samHolder[0]?.close() } catch (e: Throwable) { }
            samHolder[0] = null
            kotlinx.coroutines.delay(400)
            outcome = withContext(Dispatchers.Default) {
                System.gc()
                runCatching { analyze(context, samHolder) { !edit } }
            }
        }
        outcome
            .onSuccess {
                undoStack.clear()
                if (!edit && it.nobody) {
                    com.arsniper.ml.PhotoPrep.nobody()
                    // the photo stays here with the scanning line while the scene is scanned behind it.
                    // It is time that the player would wait anyway on the loading screen: when that work is done, we go on
                    val until = startMs + HOLD_MS
                    while (!edit && System.currentTimeMillis() < until && com.arsniper.ml.PhotoPrep.working()) kotlinx.coroutines.delay(80)
                }
                if (!edit && it.nobody) onContinue() else result = it
            }
            .onFailure {
                android.util.Log.e("ReviewScreen", "People scan failed", it)
                com.arsniper.ml.PhotoPrep.nobody()
                // nothing to show and nothing to remove: the game goes on with the photo as it is
                if (edit) errorText = it.message ?: it.toString() else onContinue()
            }
    }

    // סיבוב התמונה ב-90 מעלות עם כיוון השעון (לתמונה שנשמרה על הצד), ואז ניתוח מחדש
    fun rotatePhoto() {
        if (removing || cleaned != null || result == null) return
        result = null
        errorText = null
        scope.launch {
            withContext(Dispatchers.IO) {
                val bitmap = PhotoRepository.load(context)
                if (bitmap != null) {
                    val matrix = Matrix().apply { postRotate(90f) }
                    val rotated = Bitmap.createBitmap(
                        bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
                    )
                    PhotoRepository.save(context, rotated)
                }
            }
            reloadKey += 1
        }
    }

    // ציור במיקום מגע: ממיר מקואורדינטות מסך לקואורדינטות תמונה (ContentScale.Crop)
    fun paintAt(position: Offset) {
        val current = result ?: return
        if (removing || cleaned != null) return
        if (boxWidth == 0 || boxHeight == 0) return

        val imageWidth = current.mask.width
        val imageHeight = current.mask.height
        val scale = maxOf(
            boxWidth.toFloat() / imageWidth,
            boxHeight.toFloat() / imageHeight
        )
        val offsetX = (boxWidth - imageWidth * scale) * (panBias + 1f) / 2f
        val offsetY = (boxHeight - imageHeight * scale) / 2f

        val centerX = ((position.x - offsetX) / scale).roundToInt()
        val centerY = ((position.y - offsetY) / scale).roundToInt()
        val radius = (BRUSH_RADII_DP[brushIndex] * density / scale)
            .roundToInt()
            .coerceAtLeast(1)

        val changed = current.mask.paintCircle(
            centerX, centerY, radius, mode == BrushMode.Add
        )
        if (!changed.isEmpty()) {
            refreshOverlay(current.overlay, current.mask, changed)
            overlayVersion += 1
        }
    }

    fun pushUndo() {
        val current = result ?: return
        errorText = null // a failed removal can be tried again after a change
        undoStack.add(current.mask.data.copyOf())
        if (undoStack.size > 12) undoStack.removeAt(0)
    }

    fun fullRefresh(current: ReviewResult) {
        refreshOverlay(current.overlay, current.mask, Rect(0, 0, current.mask.width, current.mask.height))
        overlayVersion += 1
    }

    // נגיעה: אם הנקודה כבר אדומה מורידים את העצם מהסימון, אחרת מוסיפים אותו (SAM)
    fun samTap(position: Offset) {
        val current = result ?: return
        if (removing || cleaned != null || samBusy) return
        if (boxWidth == 0 || boxHeight == 0) return
        val imageWidth = current.mask.width
        val imageHeight = current.mask.height
        val scale = maxOf(boxWidth.toFloat() / imageWidth, boxHeight.toFloat() / imageHeight)
        val offsetX = (boxWidth - imageWidth * scale) * (panBias + 1f) / 2f
        val offsetY = (boxHeight - imageHeight * scale) / 2f
        val px = (position.x - offsetX) / scale
        val py = (position.y - offsetY) / scale
        if (px < 0f || py < 0f || px >= imageWidth || py >= imageHeight) return
        val wasMarked = current.mask.data[py.toInt() * imageWidth + px.toInt()]
        samBusy = true
        hint = null
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    var sam = samHolder[0]
                    if (sam == null) {
                        sam = openSam(context, current.bitmap, samHolder)
                    }
                    if (sam == null) {
                        null
                    } else {
                        val masks = sam.segment(px / imageWidth, py / imageHeight)
                        logitsToRegion(masks[0], imageWidth, imageHeight)
                    }
                }
            }
            samBusy = false
            val region = outcome.getOrNull()
            when {
                outcome.isFailure -> { fineTune = true; hint = "Paint over what you want to remove" }
                region == null -> { fineTune = true; hint = "Paint over what you want to remove" }
                region.count { it } > region.size * MAX_TAP_FRACTION ->
                    hint = "Too big. Tap closer to the object"
                else -> {
                    pushUndo()
                    current.mask.applyRegion(region, !wasMarked)
                    fullRefresh(current)
                    hint = null
                }
            }
        }
    }

    fun undoLast() {
        val current = result ?: return
        if (removing) return
        if (cleaned != null) {
            cleaned = null
            removeInfo = null
            return
        }
        val last = undoStack.removeLastOrNull() ?: return
        current.mask.restore(last)
        fullRefresh(current)
    }

    // the cleaned photo becomes the game's photo, and the scan goes on with what changed
    fun finish(bitmap: Bitmap, mask: PersonMask) {
        scope.launch {
            withContext(Dispatchers.IO) {
                val before = PhotoRepository.currentFile(context)?.let { com.arsniper.ml.AnalysisCache.keyFor(it) }
                PhotoRepository.keepOriginal(context)
                PhotoRepository.save(context, bitmap)
                PhotoRepository.bindOriginal(context)
                com.arsniper.ml.PhotoPrep.cleaned(context, mask, before)
            }
            onContinue()
        }
    }

    // הסרת האנשים המסומנים, ברקע. autoContinue: אחרי ההסרה שומרים וממשיכים ישר
    fun startRemoval(autoContinue: Boolean = false) {
        val current = result ?: return
        if (removing) return
        removing = true
        removeInfo = null
        hint = null
        progressText = "Getting ready"
        try { samHolder[0]?.close() } catch (e: Throwable) { }
        samHolder[0] = null

        scope.launch {
            val startNanos = System.nanoTime()
            val outcome = withContext(Dispatchers.Default) {
                // one heavy model at a time: a scan of another world in the background used the same graphics chip, and the removal failed
                runCatching {
                    com.arsniper.ml.ModelGate.foreground {
                        System.gc()
                        val remover = PersonRemover(context)
                        try {
                            val bitmap = remover.remove(current.bitmap, current.mask) { done, total ->
                                progressText = if (total == 0) "Getting ready" else "Area ${minOf(done + 1, total)} of $total"
                            }
                            Triple(bitmap, remover.usesGpu, remover.times)
                        } finally {
                            remover.close()
                        }
                    }
                }
            }
            removing = false
            outcome
                .onSuccess { (bitmap, gpu, parts) ->
                    val seconds = (System.nanoTime() - startNanos) / 1_000_000_000f
                    com.arsniper.ml.MlSpeed.note(context, "remove", System.currentTimeMillis() - (seconds * 1000).toLong(), (if (gpu) "GPU" else "CPU") + " ($parts)")
                    cleaned = bitmap
                    removeInfo = "People removed in ${formatNumber(seconds)}s " +
                        "(${if (gpu) "GPU" else "CPU"})"
                    if (autoContinue || !edit) {
                        finish(bitmap, current.mask)
                    }
                }
                .onFailure {
                    android.util.Log.e("ReviewScreen", "Removal failed", it)
                    com.arsniper.data.Breadcrumb.mark(context, "review: removal failed ${it.message?.take(200)}")
                    // לא נשארים תקועים: OK ממשיך בלי הסרה, וכל שינוי בסימון מאפשר לנסות שוב
                    errorText = "removal"
                    edit = true
                }
        }
    }

    LaunchedEffect(result) { if (!edit && result != null && !removing) startRemoval() }

    val current = result
    val cleanedBitmap = cleaned
    // עטיפה חדשה בכל שינוי, כדי ש-Compose יצייר מחדש את התמונה שהשתנתה
    val overlayImage = remember(current, overlayVersion) {
        current?.overlay?.asImageBitmap()
    }
    val cleanedImage = remember(cleanedBitmap) { cleanedBitmap?.asImageBitmap() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F14))
            .onSizeChanged { size ->
                boxWidth = size.width
                boxHeight = size.height
            }
            .pointerInput(fineTune) {
                if (fineTune) {
                    detectTapGestures(onTap = {
                        pushUndo()
                        paintAt(it)
                    })
                } else {
                    detectTapGestures(onTap = { samTap(it) })
                }
            }
            .pointerInput(fineTune) {
                if (!fineTune) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val r = result
                        if (r != null && boxWidth > 0 && boxHeight > 0) {
                            val scaledW = r.mask.width * maxOf(boxWidth.toFloat() / r.mask.width, boxHeight.toFloat() / r.mask.height)
                            val travel = (scaledW - boxWidth) / 2f
                            if (travel > 1f) panBias = (panBias - drag.x / travel).coerceIn(-1f, 1f)
                        }
                    }
                }
            }
            .pointerInput(fineTune) {
                if (fineTune) {
                    detectDragGestures(
                        onDragStart = {
                            pushUndo()
                            paintAt(it)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            paintAt(change.position)
                        }
                    )
                }
            }
    ) {
        // while the photo is scanned the player already sees it (a small copy), not a black screen
        if (current == null) preview?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (current != null && overlayImage != null) {
            Image(
                bitmap = cleanedImage ?: current.photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = androidx.compose.ui.BiasAlignment(panBias, 0f),
                modifier = Modifier.fillMaxSize()
            )
            if (cleanedImage == null) {
                Image(
                    bitmap = overlayImage,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = androidx.compose.ui.BiasAlignment(panBias, 0f),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // תמונה רחבה: חיצים להזזה ימינה ושמאלה (עובדים גם במצב צביעה, שבו גרירה צובעת)
        val wideImage = current != null && boxHeight > 0 &&
            current.mask.width.toFloat() / current.mask.height > boxWidth.toFloat() / boxHeight * 1.05f
        if (wideImage) {
            if (panBias > -0.99f) {
                OutlinedText(
                    "\u25C0", fontSize = 34.sp,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp)
                        .clickable { panBias = (panBias - 0.4f).coerceIn(-1f, 1f) }.padding(14.dp)
                )
            }
            if (panBias < 0.99f) {
                OutlinedText(
                    "\u25B6", fontSize = 34.sp,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)
                        .clickable { panBias = (panBias + 0.4f).coerceIn(-1f, 1f) }.padding(14.dp)
                )
            }
        }

        val ready = current != null && !removing
        val editing = ready && cleanedBitmap == null
        val scanning = current == null && errorText == null
        val (title, sub) = when {
            errorText != null && current == null -> "COULD NOT SCAN THE PHOTO" to "Press OK to use it as it is"
            errorText != null -> "COULD NOT REMOVE THE RED AREAS" to "Press OK to play with the photo as it is"
            scanning && !edit -> "PREPARING YOUR PHOTO..." to "Removing people, if there are any"
            scanning -> "SCANNING PHOTO..." to "Looking for people"
            removing -> "CLEANING THE PHOTO..." to progressText
            cleanedBitmap != null -> "ALL CLEAN!" to "Press OK to continue"
            samBusy -> "SELECTING..." to null
            hint != null -> hint!!.uppercase() to null
            fineTune -> if (mode == BrushMode.Add) "PAINT WHAT YOU WANT TO REMOVE" to "Drag your finger over it" else "ERASE THE RED MARKS" to "Drag your finger over what you want to keep"
            current!!.mask.coverage() == 0f -> "TAP WHAT YOU WANT TO REMOVE" to "People or things. Press OK to continue"
            else -> "RED AREAS WILL BE REMOVED" to "Tap to add more, tap red to keep it"
        }
        ReviewOverlay(
            ReviewUi(
                title, sub, scanning = scanning, busy = removing || samBusy, brush = fineTune, erase = mode == BrushMode.Erase, brushSize = brushIndex,
                canRetake = !removing, canBrush = editing, canUndo = ready && (cleanedBitmap != null || undoStack.isNotEmpty()),
                canOk = (ready && !samBusy) || (errorText != null && !removing), auto = !edit
            ),
            onRetake = onRetake,
            onEdit = {
                edit = true
                // the object model already read this photo: touches use it
                val sam = com.arsniper.ml.PhotoPrep.yieldTo()
                if (samHolder[0] == null) samHolder[0] = sam else sam?.close()
            },
            onBrush = { fineTune = !fineTune; hint = null },
            onUndo = { undoLast() },
            onErase = { mode = if (mode == BrushMode.Add) BrushMode.Erase else BrushMode.Add },
            onSize = { brushIndex = (brushIndex + 1) % BRUSH_RADII_DP.size },
            onOk = {
                when {
                    errorText != null -> onContinue()
                    cleanedBitmap != null -> finish(cleanedBitmap, current!!.mask)
                    current != null && current.mask.coverage() > 0f -> startRemoval(autoContinue = true)
                    else -> onContinue()
                }
            }
        )
    }
}

private fun formatNumber(value: Float): String = String.format(Locale.US, "%.1f", value)

/** נגיעה שמסמנת יותר מזה מהתמונה נראית כטעות (למשל קיר או רצפה) */
private const val MAX_TAP_FRACTION = 0.5f

/** פותח את SAM ומקודד את התמונה (כמה שניות). null אם המודל לא הורד או נכשל */
private fun openSam(context: Context, bitmap: Bitmap, holder: Array<Sam2Segmenter?>): Sam2Segmenter? {
    if (!ModelStore.samReady(context)) return null
    try { holder[0]?.close() } catch (e: Throwable) { }
    holder[0] = null
    val files = ModelStore.SamFiles(
        File(context.filesDir, ModelStore.SAM_ENCODER_NAME),
        File(context.filesDir, ModelStore.SAM_DECODER_NAME),
        File(context.filesDir, ModelStore.SAM_PROMPT_NAME)
    )
    var sam: Sam2Segmenter? = null
    return try {
        com.arsniper.ml.ModelGate.foreground {
            Sam2Segmenter(files).also { sam = it; it.encode(bitmap); holder[0] = it }
        }
    } catch (e: Throwable) {
        try { sam?.close() } catch (ignored: Throwable) { }
        null
    }
}

/** ממיר מסכת SAM (256x256 לוגיטים על כל התמונה) למסכה בגודל מסכת האנשים, עם החלקה */
private fun logitsToRegion(logits: FloatArray, width: Int, height: Int): BooleanArray {
    val grid = 256
    val out = BooleanArray(width * height)
    val x0 = IntArray(width)
    val x1 = IntArray(width)
    val fx = FloatArray(width)
    for (x in 0 until width) {
        val g = ((x + 0.5f) / width * grid - 0.5f).coerceIn(0f, grid - 1f)
        x0[x] = g.toInt()
        x1[x] = minOf(grid - 1, x0[x] + 1)
        fx[x] = g - x0[x]
    }
    for (y in 0 until height) {
        val g = ((y + 0.5f) / height * grid - 0.5f).coerceIn(0f, grid - 1f)
        val y0 = g.toInt()
        val y1 = minOf(grid - 1, y0 + 1)
        val fy = g - y0
        val row = y * width
        for (x in 0 until width) {
            val top = logits[y0 * grid + x0[x]] * (1f - fx[x]) + logits[y0 * grid + x1[x]] * fx[x]
            val bottom = logits[y1 * grid + x0[x]] * (1f - fx[x]) + logits[y1 * grid + x1[x]] * fx[x]
            out[row + x] = top * (1f - fy) + bottom * fy > 0f
        }
    }
    return out
}

/** how long a new photo stays on the screen with the scanning line, at most (it was 2 x the old search for people) */
private const val HOLD_MS = 26_000L

private fun analyze(context: Context, samHolder: Array<Sam2Segmenter?>, auto: () -> Boolean): ReviewResult {
    // מפנים זיכרון משלבים קודמים לפני מודל הזיהוי (OOM אחרי כמה תמונות ברצף)
    System.gc()
    com.arsniper.data.Breadcrumb.mark(context, "review: analysis start")
    val startNanos = System.nanoTime()
    val bitmap = PhotoRepository.load(context) ?: error("No photo found")
    com.arsniper.data.Breadcrumb.mark(context, "review: photo loaded ${bitmap.width}x${bitmap.height}")
    val segmenter = PersonSegmenter(context)
    com.arsniper.data.Breadcrumb.mark(context, "review: segmenter created")
    try {
        val all = segmenter.detectPeople(bitmap)
        val alone = auto()
        val rough = if (alone) segmenter.clearPeople(all) else all
        if (alone && rough.coverage() == 0f) {
            // nobody: the player goes on at once. The marks that were not sure are still here, for EDIT PHOTO
            val marks = Bitmap.createBitmap(all.width, all.height, Bitmap.Config.ARGB_8888)
            refreshOverlay(marks, all, Rect(0, 0, all.width, all.height))
            val took = (System.nanoTime() - startNanos) / 1_000_000_000f
            com.arsniper.ml.MlSpeed.note(context, "people", System.currentTimeMillis() - (took * 1000).toLong())
            return ReviewResult(bitmap, bitmap.asImageBitmap(), all, marks, took, "", nobody = true)
        }
        if (alone) com.arsniper.ml.PhotoPrep.yieldWhenRead()?.let { ready ->
            if (samHolder[0] == null) samHolder[0] = ready else ready.close()
        }
        var mask = rough
        var refineNote = ""
        com.arsniper.data.Breadcrumb.mark(context, "review: people detected, opening SAM")
        // SAM נשאר פתוח אחרי הניתוח, כדי שנגיעות יהיו מהירות
        val sam = samHolder[0] ?: openSam(context, bitmap, samHolder)
        if (sam != null && rough.coverage() > 0f) {
            try {
                val refined = PersonRefiner.refine(rough) { x, y -> sam.segment(x, y) }
                if (refined.refined > 0) {
                    mask = refined.mask
                    refineNote = " \u00B7 refined ${refined.refined}/${refined.people}"
                }
            } catch (e: Throwable) {
                refineNote = ""
            }
        }
        com.arsniper.data.Breadcrumb.mark(context, "review: analysis done")
        val overlay = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888)
        refreshOverlay(overlay, mask, Rect(0, 0, mask.width, mask.height))
        val seconds = (System.nanoTime() - startNanos) / 1_000_000_000f
        com.arsniper.ml.MlSpeed.note(context, "people", System.currentTimeMillis() - (seconds * 1000).toLong())
        return ReviewResult(
            bitmap = bitmap,
            photo = bitmap.asImageBitmap(),
            mask = mask,
            overlay = overlay,
            seconds = seconds,
            refineNote = refineNote
        )
    } finally {
        segmenter.close()
    }
}

/** מעדכן את תמונת הסימון (אדום חצי-שקוף) רק באזור שהשתנה */
private fun refreshOverlay(overlay: Bitmap, mask: PersonMask, rect: Rect) {
    val rectWidth = rect.width()
    val rectHeight = rect.height()
    if (rectWidth <= 0 || rectHeight <= 0) return

    val pixels = IntArray(rectWidth * rectHeight)
    for (y in 0 until rectHeight) {
        val maskRow = (rect.top + y) * mask.width + rect.left
        val pixelRow = y * rectWidth
        for (x in 0 until rectWidth) {
            if (mask.data[maskRow + x]) pixels[pixelRow + x] = OVERLAY_RED
        }
    }
    overlay.setPixels(pixels, 0, rectWidth, rect.left, rect.top, rectWidth, rectHeight)
}
