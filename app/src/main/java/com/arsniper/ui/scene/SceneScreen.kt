package com.arsniper.ui.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.data.PhotoRepository
import com.arsniper.game.spots.GuideImage
import com.arsniper.game.spots.HidingSpot
import com.arsniper.game.spots.SpotKind
import com.arsniper.ml.AnalysisCache
import com.arsniper.ml.Ade20kClasses
import com.arsniper.ml.ModelStore
import com.arsniper.ml.Sam2Segmenter
import com.arsniper.ml.SamAuto
import com.arsniper.ml.SceneAnalysis
import com.arsniper.ml.SceneSegmenter
import com.arsniper.ml.SceneSession
import com.arsniper.ml.UserObjects
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ViewMode { Segmentation, Depth, Spots, Photo, Objects, Tundra, Floor }

/** כמה פעמים גבוהה מרשת הניתוח הרזולוציה של ליטוש הקצוות */
private const val REFINE_SCALE = 3

/** צבע קבוע לכל קטגוריה (חצי-שקוף) */
private val CLASS_COLORS = IntArray(150) { index ->
    AndroidColor.HSVToColor(150, floatArrayOf((index * 47 % 360).toFloat(), 0.75f, 0.95f))
}

/** עצמים שמעניינים אותנו להסתתרות: מציגים אותם במקרא גם אם הם תופסים אחוז זעיר */
private val HIDING_CLASSES = listOf(
    "windowpane", "door", "ashcan", "barrel", "box", "pole", "column",
    "fence", "car", "truck", "van", "bus", "streetlight", "bench"
)

private val PREVIEW_COLOR = AndroidColor.argb(150, 255, 0, 200)

private class SceneView(
    val photo: ImageBitmap,
    val bitmap: Bitmap,
    val analysis: SceneAnalysis,
    val cacheKey: String?,
    val objects: List<FloatArray>,
    val samMasks: List<FloatArray>,
    val segmentation: ImageBitmap,
    val depth: ImageBitmap,
    val legend: List<String>,
    val spotsOverlay: ImageBitmap,
    val spotsLegend: List<String>,
    val seconds: Float,
    val tileCount: Int,
    val cached: Boolean
)

/** תוצאת עדכון רשימת העצמים שסומנו ידנית */
private class SpotsUpdate(val overlay: ImageBitmap, val legend: List<String>)

/**
 * מסך בדיקת היתכנות: מוריד (פעם אחת) את מודל הסצנה, מריץ אותו על התמונה,
 * ומציג מה המערכת "רואה": סוגי עצמים ועומק.
 * תמונה שכבר נותחה נטענת מהניתוח השמור (בלי להריץ את המודל מחדש).
 * במצב OBJ אפשר לגעת בעצם שהמערכת פספסה (SAM) ולהוסיף אותו כמחבוא.
 */
@Composable
fun SceneScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    auto: Boolean = false,
    /** שלב רשמי של המסע: בלי חיפוש עצמים אוטומטי (SAM), כדי שהשלב ייפתח מיד */
    stage: Boolean = false,
    /** a new photo: the player may still fix it by hand (EDIT PHOTO) */
    onEdit: (() -> Unit)? = null,
    /** the next screen lets the player choose: the last part of the scan goes on behind it */
    early: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var statusText by remember { mutableStateOf("Preparing...") }
    var busy by remember { mutableStateOf(true) }
    var sceneView by remember { mutableStateOf<SceneView?>(null) }
    // התקדמות הסריקה לשחקן (0..1): ניתוח 0-0.6, הכנת מודל העצמים עד 0.7, זיהוי עצמים עד 1
    var scanProgress by remember { mutableStateOf(0f) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var viewMode by remember { mutableStateOf(ViewMode.Segmentation) }
    // תצוגת טונדרה: תמונה אפויה, האם שלבים 3–5 דולקים, והאם מראים "לפני"
    var tundraImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var tundraExtras by remember { mutableStateOf(com.arsniper.ml.ThemeBake.extrasOn(context)) }
    var tundraBefore by remember { mutableStateOf(false) }
    var tundraBusy by remember { mutableStateOf(false) }
    // עולם AI (ניסוי): התמונה שחזרה מהשרת, ואפשרות להפוך אותה לתמונת המשחק כדי לסרוק אותה מחדש
    var aiImage by remember { mutableStateOf<Bitmap?>(com.arsniper.ml.AiWorld.loadLast(context)) }
    var aiStatus by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    // טעינת תמונה מוכנה מהגלריה (למשל תוצאה של AI שכבר נוצרה), כדי לא לשלם שוב על יצירה
    val pickAi = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val bmp = try {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) {
                null
            }
            if (bmp != null) {
                aiImage = bmp
                com.arsniper.ml.AiWorld.rememberLast(context, bmp)
                aiStatus = "Loaded ${bmp.width}x${bmp.height} from the gallery. USE AI makes it the game photo"
            } else {
                aiStatus = "Could not read that image"
            }
        }
    }
    val muModels = listOf(
        "qwen3-image-to-image", "qwen-image-edit-plus", "qwen-image-edit", "seedream-5.0-flash-edit",
        "kling-o3-image-edit", "flux-kontext-pro-i2i", "flux-2-klein-9b-edit", "muse-image-edit",
    )
    var muIndex by remember { mutableStateOf(0) }
    fun runAi(view: SceneView, quality: String? = null, model: String? = null, provider: String? = null, sandbox: Boolean = false) {
        scope.launch {
            aiBusy = true
            aiStatus = "AI is creating the world (up to a minute)..."
            val result = withContext(Dispatchers.IO) {
                com.arsniper.ml.AiWorld.generate(context, "tundra_v6", view.bitmap, provider, quality, model, sandbox)
            }
            when (result) {
                is com.arsniper.ml.AiWorld.Result.Image -> {
                    aiImage = result.bitmap
                    com.arsniper.ml.AiWorld.rememberLast(context, result.bitmap)
                    aiStatus = "AI world ready (${result.provider}, ${result.bitmap.width}x${result.bitmap.height}). USE AI makes it the game photo"
                }
                is com.arsniper.ml.AiWorld.Result.Error -> aiStatus = result.message
            }
            aiBusy = false
        }
    }
    fun bakeTundra(view: SceneView, extras: Boolean) {
        scope.launch {
            tundraBusy = true
            try {
                tundraImage = withContext(Dispatchers.Default) {
                    try {
                        com.arsniper.ml.ThemeBake.bake(
                            context, com.arsniper.game.progress.ArenaStyle.Tundra, view.bitmap,
                            view.analysis, view.cacheKey ?: "lab", extras
                        )?.asImageBitmap()
                    } catch (_: Throwable) {
                        null
                    }
                }
            } finally {
                tundraBusy = false
            }
        }
    }

    // מצב סימון עצמים (SAM)
    val samHolder = remember { arrayOfNulls<Sam2Segmenter>(1) }
    val aheadHolder = remember { arrayOfNulls<com.arsniper.ml.PhotoPrep.Ahead>(1) }
    var samState by remember { mutableStateOf(0) } // 0 לא נטען, 1 טוען, 2 מוכן
    var samStatus by remember { mutableStateOf("") }
    var samBusy by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    // פנורמה (180/360) רחבה מהמסך: רואים חלק ממנה, וזזים לרוחב בגרירה או בחצים. -1 = הקצה השמאלי, 1 = הימני
    var pan by remember { mutableStateOf(0f) }
    val panAlign = androidx.compose.ui.BiasAlignment(pan, 0f)
    var legendOpen by remember { mutableStateOf(false) }

    // מצב FLOOR (כלי יוצר): צביעה ביד של איפה כן רצפה ואיפה לא, גוברת על הזיהוי
    var floorPaint by remember { mutableStateOf<com.arsniper.ml.FloorPaint?>(null) }
    var floorImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var floorValue by remember { mutableStateOf(com.arsniper.ml.FloorPaint.FLOOR) }
    var floorBrush by remember { mutableStateOf(1) }
    var floorStatus by remember { mutableStateOf("") }
    val floorBase = remember { arrayOfNulls<IntArray>(1) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var masks by remember { mutableStateOf<Array<FloatArray>?>(null) }
    var maskIndex by remember { mutableStateOf(0) }
    var previewImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var userObjects by remember { mutableStateOf<List<FloatArray>>(emptyList()) }
    var autoMasks by remember { mutableStateOf<List<FloatArray>>(emptyList()) }
    var spotsImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var debugImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var debugLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var showDebug by remember { mutableStateOf(false) }
    var spotsLines by remember { mutableStateOf<List<String>>(emptyList()) }

    DisposableEffect(Unit) {
        onDispose {
            samHolder[0]?.close()
            samHolder[0] = null
        }
    }

    LaunchedEffect(Unit) {
        com.arsniper.ml.ArenaFinish.cancel()
        SceneSession.clear()
        try {
            // תמונה שכבר נותחה: טוענים את הניתוח השמור (שניות במקום חצי דקה), בלי לגעת במודל
            if (auto && !stage) withContext(Dispatchers.Default) {
                com.arsniper.ml.PhotoPrep.join(context) { done, total ->
                    statusText = if (done == 0) "Preparing your arena..." else "Analyzing scene: part $done of $total"
                    scanProgress = 0.6f * done / maxOf(total, 1)
                }
            }
            val savedAnalysis = withContext(Dispatchers.IO) { loadSavedAnalysis(context) }
            val modelFile: File? = if (savedAnalysis != null) {
                null
            } else {
                statusText = "Checking scene model..."
                ModelStore.ensureTipsModel(context) { downloaded, total ->
                    val megabytes = downloaded / 1_000_000L
                    statusText = if (total > 0L) {
                        "Downloading scene model (one time, ~132 MB): " +
                            "$megabytes / ${total / 1_000_000L} MB (${downloaded * 100L / total}%)"
                    } else {
                        "Downloading scene model (one time): $megabytes MB"
                    }
                }
            }

            statusText = if (savedAnalysis != null) {
                "Loading your saved arena..."
            } else {
                // שלב רשמי שבכל זאת מנותח: מציגים את המפתח, כדי שנדע למה הניתוח המוכן לא נמצא
                if (stage) "Preparing scene analysis (stage cache miss: ${PhotoRepository.currentFile(context)?.let { AnalysisCache.keyFor(it).take(14) } ?: "no photo"})..."
                else "Preparing scene analysis (first run takes longer)..."
            }
            val outcome = withContext(Dispatchers.Default) {
                val job = coroutineContext
                runCatching {
                    analyzeScene(context, modelFile, savedAnalysis) { done, total ->
                        // יצאו מהמסך: הניתוח נעצר כאן, ולא ממשיך ברקע במקביל לניתוח הבא
                        job.ensureActive()
                        statusText = "Analyzing scene: part $done of $total"
                        scanProgress = 0.6f * done / maxOf(total, 1)
                    }
                }
            }
            outcome
                .onSuccess {
                    scanProgress = 0.6f
                    sceneView = it
                    userObjects = it.objects
                    autoMasks = it.samMasks
                    spotsImage = it.spotsOverlay
                    spotsLines = it.spotsLegend
                    // סימונים גדולים (7 עצמים ומעלה) נדחו בעבר בשרת: נשלחים שוב כשפותחים את העורך
                    if (!stage) it.cacheKey?.let { k ->
                        val f = UserObjects.file(context.filesDir, k, "objects")
                        if (f.length() > 400_000L) com.arsniper.ml.CreatorSync.push(context, "objects", k, f)
                    }
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    android.util.Log.e("SceneScreen", "scan failed", it)
                    com.arsniper.data.Breadcrumb.mark(context, "scene: scan failed ${it.message?.take(300)}")
                    errorText = it.message ?: it.toString()
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = e.message ?: e.toString()
        } finally {
            busy = false
        }
    }

    val current = sceneView

    // The editor shows the painted AI world of this photo, when there is one, because that is what the player sees: in SPACE 1 the wheelbarrow of
    // the photo is a space car in another place, and marks that were made on the photo cut the monsters in the air (2.1.2027)
    var world by remember { mutableStateOf<Bitmap?>(null) }
    var onWorld by remember { mutableStateOf(true) }
    LaunchedEffect(current?.cacheKey) {
        val key = current?.cacheKey
        world = if (auto || key == null) null else withContext(Dispatchers.IO) {
            try {
                File(context.filesDir, "ai_world").listFiles().orEmpty().filter { it.name.startsWith(key + "_") && it.extension == "jpg" && !it.name.contains("wide") }
                    .maxByOrNull { it.lastModified() }?.let { BitmapFactory.decodeFile(it.absolutePath) }
            } catch (_: Throwable) { null }
        }
    }
    val shownWorld = if (onWorld) world else null
    val shownImage = remember(shownWorld) { shownWorld?.asImageBitmap() }

    /** מוריד את SAM (פעם אחת), טוען ומקודד את התמונה */
    fun startSam(view: SceneView) {
        if (samState != 0) return
        // the object model worked ahead on this photo: it is open, and most of its points are done
        if (shownWorld == null) com.arsniper.ml.PhotoPrep.takeAhead(view.cacheKey)?.let {
            aheadHolder[0] = it
            samHolder[0] = it.sam
            samStatus = "Looking for hiding places..."
            scanProgress = maxOf(scanProgress, 0.7f)
            samState = 2
            return
        }
        samState = 1
        scanProgress = maxOf(scanProgress, 0.62f)
        scope.launch {
            try {
                samStatus = "Preparing object model..."
                val files = ModelStore.ensureSamModels(context) { name, downloaded, total ->
                    val mb = downloaded / 1_000_000L
                    samStatus = if (total > 0L) {
                        "Downloading object model ($name, one time): $mb / ${total / 1_000_000L} MB"
                    } else {
                        "Downloading object model ($name): $mb MB"
                    }
                }
                samStatus = "Reading the photo (a few seconds)..."
                val ms = withContext(Dispatchers.Default) {
                    val job = coroutineContext
                    com.arsniper.ml.ModelGate.foreground {
                        job.ensureActive()
                        val sam = Sam2Segmenter(files)
                        try {
                            sam.encode(shownWorld ?: view.bitmap).also {
                                // יצאו מהמסך בזמן הטעינה: אף אחד לא יסגור את המודל, אז סוגרים כאן
                                job.ensureActive()
                                samHolder[0] = sam
                            }
                        } catch (e: Throwable) {
                            sam.close()
                            throw e
                        }
                    }
                }
                val acc = samHolder[0]?.encoderAccelerator ?: "?"
                com.arsniper.ml.MlSpeed.note(context, "read", System.currentTimeMillis() - ms, acc)
                samStatus = "Tap an object (photo read in ${ms} ms, $acc)"
                scanProgress = maxOf(scanProgress, 0.7f)
                samState = 2
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                samStatus = "Object model failed: ${e.message ?: e}"
                com.arsniper.ml.MlSpeed.gpuFailed("objects", e)
                samState = 0
            }
        }
    }

    fun showMask(view: SceneView, all: Array<FloatArray>, index: Int) {
        val gw = view.analysis.width
        val gh = view.analysis.height
        scope.launch {
            val bmp = withContext(Dispatchers.Default) {
                val px = UserObjects.previewPixels(all[index], gw, gh, PREVIEW_COLOR)
                Bitmap.createBitmap(px, gw, gh, Bitmap.Config.ARGB_8888)
            }
            previewImage = bmp.asImageBitmap()
        }
    }

    /** צבעי הרצפה לפי הזיהוי (כחול), פעם אחת לכל ניתוח */
    fun floorBaseColors(view: SceneView): IntArray {
        floorBase[0]?.let { if (it.size == view.analysis.width * view.analysis.height) return it }
        val walk = BooleanArray(256)
        for (n in com.arsniper.game.engine.SceneContext.WALKABLE_NAMES) {
            val i = com.arsniper.ml.Ade20kClasses.NAMES.indexOf(n); if (i >= 0) walk[i] = true
        }
        val a = view.analysis
        val out = IntArray(a.width * a.height) { if (walk[a.labelIndex(it)]) 0x772979FF else 0 }
        floorBase[0] = out
        return out
    }

    fun renderFloor(view: SceneView) {
        val paint = floorPaint ?: return
        val base = floorBaseColors(view)
        val a = view.analysis
        val px = IntArray(a.width * a.height)
        for (y in 0 until a.height) for (x in 0 until a.width) {
            val i = y * a.width + x
            val v = paint.at((x + 0.5f) / a.width, (y + 0.5f) / a.height)
            px[i] = when (v) {
                com.arsniper.ml.FloorPaint.FLOOR -> 0x9900E676.toInt()
                com.arsniper.ml.FloorPaint.NOT_FLOOR -> 0x99FF1744.toInt()
                else -> base[i]
            }
        }
        floorImage = Bitmap.createBitmap(px, a.width, a.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    fun startFloor(view: SceneView) {
        val a = view.analysis
        val saved = SceneSession.floorPaint
        floorPaint = if (saved != null && saved.width == a.width && saved.height == a.height) saved
            else com.arsniper.ml.FloorPaint(a.width, a.height)
        floorStatus = "Paint with your finger: green = floor, red = not floor, blue = floor the model found"
        renderFloor(view)
    }

    /** נקודה על המסך -> נקודה בתמונה (0..1), כמו בתצוגה (Crop) */
    fun screenToPhoto(view: SceneView, x: Float, y: Float): Pair<Float, Float>? {
        val pw = view.bitmap.width.toFloat()
        val ph = view.bitmap.height.toFloat()
        val scale = max(boxSize.width / pw, boxSize.height / ph)
        val nx = ((x - (boxSize.width - pw * scale) * (1f + pan) / 2f) / scale) / pw
        val ny = ((y - (boxSize.height - ph * scale) / 2f) / scale) / ph
        return if (nx in 0f..1f && ny in 0f..1f) nx to ny else null
    }

    /** כמה פיקסלים של התמונה מחוץ למסך לרוחב (0 = רואים את כולה) */
    fun hiddenWidth(view: SceneView): Float {
        val scale = max(boxSize.width / view.bitmap.width.toFloat(), boxSize.height / view.bitmap.height.toFloat())
        return (view.bitmap.width * scale - boxSize.width).coerceAtLeast(0f)
    }

    /** מזיז את התמונה לרוחב (פיקסלים, חיובי = מתקדמים ימינה בתמונה) */
    fun panBy(view: SceneView, px: Float) {
        val hidden = hiddenWidth(view)
        if (hidden > 1f) pan = (pan + 2f * px / hidden).coerceIn(-1f, 1f)
    }

    fun paintFloorAt(view: SceneView, x: Float, y: Float) {
        val paint = floorPaint ?: return
        val (nx, ny) = screenToPhoto(view, x, y) ?: return
        paint.paint(nx, ny, listOf(0.015f, 0.035f, 0.07f)[floorBrush], floorValue)
        renderFloor(view)
    }

    fun saveFloor(view: SceneView) {
        val paint = floorPaint ?: return
        val key = view.cacheKey ?: return
        com.arsniper.ml.FloorPaint.save(context.filesDir, key, paint)
        com.arsniper.ml.CreatorSync.push(context, "floor", key, com.arsniper.ml.FloorPaint.file(context.filesDir, key))
        SceneSession.floorPaint = if (paint.isEmpty()) null else paint
    }

    /** מצב SPOTS: לחיצה על מחבוא מכבה אותו (לא ישמש מפלצות), לחיצה נוספת מדליקה */
    fun toggleSpot(view: SceneView, x: Float, y: Float) {
        val (nx, ny) = screenToPhoto(view, x, y) ?: return
        val key = view.cacheKey ?: return
        val off = SceneSession.spotsOff
        // קודם מכבים את מה שדולק (הקטן ביותר מתחת לאצבע). רק כשאין שם כלום דולק, הלחיצה מחזירה מחבוא שכובה.
        // קודם לחיצה שנייה על שני מחבואים חופפים הדליקה מחדש את הראשון, ואי אפשר היה להגיע לשני
        fun at(px: Float, py: Float) = SceneSession.spots.filter { com.arsniper.ml.SpotsOff.contains(it, px, py) }
        var hit = at(nx, ny).filterNot { SceneSession.isOff(it, off) }.minByOrNull { it.cellCount }
        var ring = 1
        while (hit == null && ring <= 4 && at(nx, ny).isEmpty()) {
            // אצבע רחבה ממחבוא קטן: מחפשים גם קצת מסביב
            val d = ring * 0.012f
            val ratio = view.bitmap.height.toFloat() / view.bitmap.width
            hit = (0 until 8).flatMap { k ->
                val a = k * Math.PI / 4
                at(nx + (d * ratio * kotlin.math.cos(a)).toFloat(), ny + (d * kotlin.math.sin(a)).toFloat())
            }.filterNot { SceneSession.isOff(it, off) }.minByOrNull { it.cellCount }
            ring++
        }
        val wasOff = hit == null
        val target = hit ?: at(nx, ny).minByOrNull { it.cellCount } ?: return
        val marked = SceneSession.isUserSpot(target)
        val shift = if (marked) com.arsniper.ml.SpotsOff.MARK_SHIFT else 0f
        val next = if (wasOff) {
            off.filterNot { (it.first >= com.arsniper.ml.SpotsOff.MARK_SHIFT) == marked && com.arsniper.ml.SpotsOff.contains(target, it.first - shift, it.second) }
        } else {
            val group = SceneSession.spots.filter { SceneSession.isUserSpot(it) == marked }
            val point = com.arsniper.ml.SpotsOff.ownPoint(target, group, nx, ny) ?: return
            off + ((point.first + shift) to point.second)
        }
        SceneSession.spotsOff = next
        com.arsniper.ml.SpotsOff.save(context.filesDir, key, next)
        com.arsniper.ml.CreatorSync.push(context, "spotsoff", key, com.arsniper.ml.SpotsOff.file(context.filesDir, key))
        val on = SceneSession.spots.filterNot { SceneSession.isOff(it, next) }
        spotsImage = buildSpotsOverlay(view.analysis, on).asImageBitmap()
        spotsLines = listOf(
            (if (wasOff) "Turned ON: " else "Turned OFF: ") + "${target.kind.name.lowercase()}" + (if (wasOff) "" else " (UNDO brings it back)"),
            "spots off in this photo: ${SceneSession.spots.count { SceneSession.isOff(it, next) }}"
        ) + buildSpotsLegend(on)
    }

    fun onTap(view: SceneView, x: Float, y: Float) {
        val sam = samHolder[0] ?: return
        if (samState != 2 || samBusy) return
        val pw = view.bitmap.width.toFloat()
        val ph = view.bitmap.height.toFloat()
        val cw = boxSize.width.toFloat()
        val ch = boxSize.height.toFloat()
        val scale = max(cw / pw, ch / ph)
        val offX = (cw - pw * scale) * (1f + pan) / 2f
        val offY = (ch - ph * scale) / 2f
        val nx = ((x - offX) / scale) / pw
        val ny = ((y - offY) / scale) / ph
        if (nx < 0f || nx > 1f || ny < 0f || ny > 1f) return
        samBusy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.Default) { sam.segment(nx, ny) }
                masks = result
                maskIndex = 0
                showMask(view, result, 0)
                samStatus = "Mask 1/3. ADD to keep it, or MASK to try another"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                samStatus = "Segmentation failed: ${e.message ?: e}"
            } finally {
                samBusy = false
            }
        }
    }

    /** חלונות שסומנו ביד (ADD WINDOW): נשמרים ונשלחים לשרת כמו העצמים */
    fun applyWindows(view: SceneView, list: List<FloatArray>, message: String) {
        scope.launch {
            samBusy = true
            val update = withContext(Dispatchers.Default) {
                val k = view.cacheKey ?: "none"
                UserObjects.save(context.filesDir, k, list, "windows")
                view.cacheKey?.let { com.arsniper.ml.CreatorSync.push(context, "windows", it, UserObjects.file(context.filesDir, it, "windows")) }
                SceneSession.setUserWindows(list)
                SpotsUpdate(
                    // מחבואים שכובו ב-SPOTS נשארים מוסתרים גם אחרי סימון ב-OBJ (קודם כולם חזרו לתצוגה)
                    buildSpotsOverlay(view.analysis, SceneSession.spots.filterNot { SceneSession.isOff(it) }).asImageBitmap(),
                    buildSpotsLegend(SceneSession.spots.filterNot { SceneSession.isOff(it) })
                )
            }
            spotsImage = update.overlay
            spotsLines = update.legend
            masks = null
            previewImage = null
            samStatus = message
            samBusy = false
        }
    }

    fun addWindow(view: SceneView) {
        val all = masks ?: return
        val logits = all[maskIndex]
        if (UserObjects.toSpot(view.analysis, logits, 0) == null) {
            samStatus = "That mask is too small or too big. Try MASK or tap elsewhere"
            return
        }
        val list = (SceneSession.userWindows + listOf(logits)).takeLast(UserObjects.MAX_OBJECTS)
        applyWindows(view, list, "Window added. Windows marked: ${list.size}")
    }

    fun applyObjects(view: SceneView, list: List<FloatArray>, message: String) {
        scope.launch {
            samBusy = true
            val update = withContext(Dispatchers.Default) {
                UserObjects.save(context.filesDir, view.cacheKey ?: "none", list)
                view.cacheKey?.let { k -> com.arsniper.ml.CreatorSync.push(context, "objects", k, UserObjects.file(context.filesDir, k, "objects")) }
                SceneSession.setUserObjects(list)
                SpotsUpdate(
                    // מחבואים שכובו ב-SPOTS נשארים מוסתרים גם אחרי סימון ב-OBJ (קודם כולם חזרו לתצוגה)
                    buildSpotsOverlay(view.analysis, SceneSession.spots.filterNot { SceneSession.isOff(it) }).asImageBitmap(),
                    buildSpotsLegend(SceneSession.spots.filterNot { SceneSession.isOff(it) })
                )
            }
            userObjects = list
            spotsImage = update.overlay
            spotsLines = update.legend
            masks = null
            previewImage = null
            samStatus = message
            samBusy = false
        }
    }

    /** שומר את העצמים ש-SAM מצא לבד (ריק = חוזרים לזיהוי לפי סוגים) ומעדכן את התצוגה */
    fun applyAuto(view: SceneView, list: List<FloatArray>, message: String) {
        scope.launch {
            samBusy = true
            val update = withContext(Dispatchers.Default) {
                UserObjects.save(context.filesDir, view.cacheKey ?: "none", list, SamAuto.CACHE_PREFIX, SamAuto.MAX_MASKS)
                SceneSession.setSamMasks(list)
                SpotsUpdate(
                    // מחבואים שכובו ב-SPOTS נשארים מוסתרים גם אחרי סימון ב-OBJ (קודם כולם חזרו לתצוגה)
                    buildSpotsOverlay(view.analysis, SceneSession.spots.filterNot { SceneSession.isOff(it) }).asImageBitmap(),
                    buildSpotsLegend(SceneSession.spots.filterNot { SceneSession.isOff(it) })
                )
            }
            autoMasks = list
            spotsImage = update.overlay
            spotsLines = update.legend
            masks = null
            previewImage = null
            samStatus = message
            samBusy = false
        }
    }

    /** זיהוי אוטומטי: SAM מנסה נקודות בכל התמונה ובמרכז כל מחבוא, ושומר את העצמים שמצא */
    fun runAuto(view: SceneView) {
        val sam = samHolder[0] ?: return
        if (samState != 2 || samBusy) return
        samBusy = true
        scope.launch {
            try {
                val startMs = System.currentTimeMillis()
                val found = withContext(Dispatchers.Default) {
                    val job = coroutineContext
                    SamAuto.run(
                        view.analysis,
                        SceneSession.finderSpots,
                        { x, y -> aheadHolder[0]?.segment(x, y) ?: sam.segment(x, y) },
                        { done, total ->
                            val seconds = (System.currentTimeMillis() - startMs) / 1000
                            samStatus = "Finding objects: $done / $total (${seconds}s)"
                            scanProgress = 0.7f + 0.3f * done / maxOf(total, 1)
                        },
                        // יצאו מהמסך: מפסיקים, והתוצאה החלקית לא נשמרת
                        cancelled = { !job.isActive }
                    ).also { job.ensureActive() }
                }
                val seconds = (System.currentTimeMillis() - startMs) / 1000
                com.arsniper.ml.MlSpeed.note(context, "objects", startMs)
                val overlay = SamAuto.debugOverlay
                if (overlay != null) {
                    val dw = SamAuto.debugWidth
                    val dh = SamAuto.debugHeight
                    debugImage = Bitmap.createBitmap(overlay, dw, dh, Bitmap.Config.ARGB_8888).asImageBitmap()
                    val c = SamAuto.debugCounts
                    debugLines = listOf(
                        "kept (orange): ${c["kept"] ?: 0}",
                        "RED = wall: ${c[SamAuto.R_WALL] ?: 0}",
                        "YELLOW = size: ${c[SamAuto.R_AREA] ?: 0}",
                        "GREEN = floor: ${c[SamAuto.R_FLOOR] ?: 0}",
                        "CYAN = unstable: ${c[SamAuto.R_UNSTABLE] ?: 0}",
                        "WHITE = duplicate: ${c[SamAuto.R_DUP] ?: 0}",
                        "skipped points: ${c[SamAuto.R_SKIP] ?: 0}"
                    )
                    showDebug = false
                }
                samBusy = false
                applyAuto(view, found, "Auto: found ${found.size} objects in ${seconds}s. DBG shows rejected")
            } catch (e: CancellationException) {
                samBusy = false
                throw e
            } catch (e: Throwable) {
                samBusy = false
                samStatus = "Auto failed: ${e.message ?: e}"
            }
        }
    }

    fun addCurrent(view: SceneView) {
        val all = masks ?: return
        val logits = all[maskIndex]
        val test = UserObjects.toSpot(view.analysis, logits, 0)
        if (test == null) {
            samStatus = "That mask is too small or too big. Try MASK or tap elsewhere"
            return
        }
        if (userObjects.size >= UserObjects.MAX_OBJECTS) {
            samStatus = "There are already ${UserObjects.MAX_OBJECTS} marked objects. UNDO or CLEAR first"
            return
        }
        val list = userObjects + listOf(logits)
        // A mark that was turned off in this place before would turn the new one off at once, and it was never painted orange
        val off = SceneSession.spotsOff
        val shift = com.arsniper.ml.SpotsOff.MARK_SHIFT
        val left = off.filterNot { it.first >= shift && com.arsniper.ml.SpotsOff.contains(test, it.first - shift, it.second) }
        val key = view.cacheKey
        if (left.size != off.size && key != null) {
            SceneSession.spotsOff = left
            com.arsniper.ml.SpotsOff.save(context.filesDir, key, left)
            com.arsniper.ml.CreatorSync.push(context, "spotsoff", key, com.arsniper.ml.SpotsOff.file(context.filesDir, key))
        }
        applyObjects(view, list, "Added. Objects marked: ${list.size}")
    }

    // מצב שחקן (auto): ניתוח, זיהוי עצמים אוטומטי, וממשיכים למשחק בלי לגעת בכלום
    var autoStage by remember { mutableStateOf(0) }
    var advice by remember { mutableStateOf<com.arsniper.ml.PhotoAdvice.Result?>(null) }
    // כוכבים וטיפ קצר לתמונה של שחקן, ואז ממשיכים למשחק
    suspend fun adviseAndContinue(view: SceneView) {
        advice = withContext(Dispatchers.Default) {
            runCatching {
                com.arsniper.ml.PhotoAdvice.now(view.analysis)
            }.getOrNull()
        }
        if (advice != null) kotlinx.coroutines.delay(2200)
        onContinue()
    }
    var handedOver by remember { mutableStateOf(false) }
    if (auto) {
        LaunchedEffect(handedOver) {
            if (!handedOver) return@LaunchedEffect
            samStatus = "Looking for hiding places..."
            while (com.arsniper.ml.ArenaFinish.running && com.arsniper.ml.ArenaFinish.progress < com.arsniper.ml.ArenaFinish.HAND_OVER) {
                scanProgress = com.arsniper.ml.ArenaFinish.progress
                kotlinx.coroutines.delay(60)
            }
            android.util.Log.e("REMOVETEST", "points to go on, running=${com.arsniper.ml.ArenaFinish.running}")
            scanProgress = com.arsniper.ml.ArenaFinish.HAND_OVER
            onContinue()
        }
        LaunchedEffect(current, samState, samBusy, samStatus) {
            val view = current ?: return@LaunchedEffect
            when {
                autoStage == 0 -> {
                    // פנורמה: מודל העצמים עובד על ריבוע, ולכן מדלגים עליו וממשיכים עם הזיהוי הרגיל
                    val wide = com.arsniper.ml.MlSpeed.isWide(view.analysis.width, view.analysis.height)
                    if (view.samMasks.isNotEmpty() || wide || stage) {
                        autoStage = 9
                        onContinue()
                    } else {
                        autoStage = 1
                        startSam(view)
                    }
                }
                autoStage == 1 && samState == 2 && !samBusy -> {
                    autoStage = 2
                    val sam = samHolder[0]
                    if (early && sam != null) {
                        val ahead = aheadHolder[0]
                        samHolder[0] = null // it belongs to the background work now
                        com.arsniper.ml.ArenaFinish.begin(context, view.analysis, view.cacheKey, sam) { x, y -> ahead?.segment(x, y) ?: sam.segment(x, y) }
                        handedOver = true
                    } else runAuto(view)
                }
                // מודל העצמים נכשל: ממשיכים עם הזיהוי הרגיל לפי סוגים
                autoStage == 1 && samState == 0 && samStatus.startsWith("Object model failed") -> {
                    autoStage = 9
                    adviseAndContinue(view)
                }
                autoStage == 2 && !samBusy && samStatus.startsWith("Auto") -> {
                    autoStage = 9
                    adviseAndContinue(view)
                }
            }
        }
        AutoScanOverlay(
            progress = scanProgress,
            status = when {
                errorText != null -> "Could not scan this photo.\nClose the game, open it again and try once more."
                advice != null -> advice!!.let { "★".repeat(it.stars) + "☆".repeat(3 - it.stars) + "  " + it.tip }
                current == null -> statusText
                else -> samStatus
            },
            failed = errorText != null,
            onEdit = onEdit?.takeIf { advice == null && (current == null || !com.arsniper.ml.MlSpeed.isWide(current.bitmap.width, current.bitmap.height)) }
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F14))
            .onSizeChanged { boxSize = it }
            .pointerInput(viewMode, samState, current) {
                detectTapGestures { offset ->
                    val view = current
                    if (view != null && viewMode == ViewMode.Objects) {
                        onTap(view, offset.x, offset.y)
                    }
                    if (view != null && viewMode == ViewMode.Spots) toggleSpot(view, offset.x, offset.y)
                }
            }
            // במצב FLOOR האצבע צובעת, ושם זזים רק בחצים
            .pointerInput(viewMode, current) {
                val view = current ?: return@pointerInput
                if (viewMode != ViewMode.Floor) detectHorizontalDragGestures { change, dx ->
                    change.consume()
                    panBy(view, -dx)
                }
            }
    ) {
        if (current != null) {
            val editing = viewMode == ViewMode.Objects || viewMode == ViewMode.Spots || viewMode == ViewMode.Floor || viewMode == ViewMode.Photo
            Image(
                bitmap = if (editing) shownImage ?: current.photo else current.photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = panAlign,
                modifier = Modifier.fillMaxSize()
            )
            when (viewMode) {
                ViewMode.Segmentation -> Image(
                    bitmap = current.segmentation,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = panAlign,
                    modifier = Modifier.fillMaxSize()
                )
                ViewMode.Depth -> Image(
                    bitmap = current.depth,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = panAlign,
                    modifier = Modifier.fillMaxSize()
                )
                ViewMode.Spots, ViewMode.Objects -> {
                    Image(
                        bitmap = spotsImage ?: current.spotsOverlay,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = panAlign,
                        modifier = Modifier.fillMaxSize()
                    )
                    val dbg = debugImage
                    if (viewMode == ViewMode.Objects && showDebug && dbg != null) {
                        Image(
                            bitmap = dbg,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = panAlign,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    val preview = previewImage
                    if (viewMode == ViewMode.Objects && preview != null) {
                        Image(
                            bitmap = preview,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = panAlign,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                ViewMode.Photo -> Unit
                ViewMode.Floor -> floorImage?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = panAlign,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                ViewMode.Tundra -> {
                    val baked = tundraImage
                    val ai = aiImage
                    if (ai != null && !tundraBefore) {
                        Image(
                            bitmap = ai.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = panAlign,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (baked != null && !tundraBefore) {
                        Image(
                            bitmap = baked,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = panAlign,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if (viewMode == ViewMode.Floor) {
                Box(
                    Modifier.fillMaxSize()
                        .pointerInput(current) {
                            detectTapGestures { o -> paintFloorAt(current, o.x, o.y); saveFloor(current) }
                        }
                        .pointerInput(current) {
                            detectDragGestures(
                                onDragStart = { o -> paintFloorAt(current, o.x, o.y) },
                                onDragEnd = { saveFloor(current) },
                                onDragCancel = { saveFloor(current) }
                            ) { change, _ -> paintFloorAt(current, change.position.x, change.position.y) }
                        }
                )
            }

            val legendLines = when (viewMode) {
                ViewMode.Segmentation -> current.legend
                ViewMode.Spots, ViewMode.Objects ->
                    if (viewMode == ViewMode.Objects && showDebug && debugLines.isNotEmpty()) debugLines
                    else if (spotsLines.isNotEmpty()) spotsLines else current.spotsLegend
                else -> emptyList()
            }
            if (legendLines.isNotEmpty()) {
                // רשימה נפתחת: סגורה כברירת מחדל (היא הסתירה חלק מהתמונה בזמן סימון), לחיצה פותחת/סוגרת
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable { legendOpen = !legendOpen }
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (legendOpen) "LIST ▲" else "LIST ▼ (${legendLines.size})",
                        color = Color(0xFFFFD54F),
                        fontSize = 12.sp
                    )
                    if (legendOpen) {
                        for (line in legendLines) {
                            Text(text = line, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // חצי מסך בכל לחיצה, רק בתמונה שרחבה מהמסך
        if (current != null && hiddenWidth(current) > boxSize.width * 0.15f) {
            for ((label, side, dir) in listOf(Triple("◀", Alignment.CenterStart, -1f), Triple("▶", Alignment.CenterEnd, 1f))) {
                Button(
                    onClick = { panBy(current, dir * boxSize.width * 0.5f) },
                    enabled = pan * dir < 0.999f,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xCC1565C0)),
                    modifier = Modifier.align(side).padding(horizontal = 8.dp)
                ) { Text(label, fontSize = 22.sp) }
            }
        }

        val statusLine = when {
            errorText != null -> "Scene analysis failed: $errorText"
            current != null && viewMode == ViewMode.Tundra && aiStatus.isNotEmpty() -> aiStatus
            current != null && viewMode == ViewMode.Objects && samStatus.isNotEmpty() -> samStatus
            current != null && viewMode == ViewMode.Floor && floorStatus.isNotEmpty() -> floorStatus
            current != null && current.cached ->
                "Scene loaded from saved analysis in ${String.format(Locale.US, "%.1f", current.seconds)}s"
            current != null ->
                "Scene analyzed in ${String.format(Locale.US, "%.1f", current.seconds)}s " +
                    "(${current.tileCount} parts, GPU)"
            else -> statusText
        }

        Text(
            text = statusLine,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )

        if (busy || samState == 1 || samBusy) {
            CircularProgressIndicator(color = Color(0xFFFFC52E), modifier = Modifier.align(Alignment.Center))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        ) {
            if (current != null && viewMode == ViewMode.Objects && samState == 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                    ActionButton("ADD", masks != null && !samBusy) { addCurrent(current) }
                    ActionButton("MASK ${maskIndex + 1}/3", masks != null && !samBusy) {
                        val all = masks
                        if (all != null) {
                            maskIndex = (maskIndex + 1) % 3
                            showMask(current, all, maskIndex)
                            samStatus = "Mask ${maskIndex + 1}/3. ADD to keep it"
                        }
                    }
                    ActionButton("ADD WINDOW", masks != null && !samBusy) { addWindow(current) }
                    ActionButton("CLR WIN", SceneSession.userWindows.isNotEmpty() && !samBusy) {
                        applyWindows(current, emptyList(), "Marked windows cleared")
                    }
                    ActionButton("UNDO", userObjects.isNotEmpty() && !samBusy) {
                        applyObjects(current, userObjects.dropLast(1), "Removed last. Objects marked: ${userObjects.size - 1}")
                    }
                    ActionButton("CLEAR", userObjects.isNotEmpty() && !samBusy) {
                        applyObjects(current, emptyList(), "All marked objects cleared")
                    }
                    ActionButton(if (autoMasks.isEmpty()) "AUTO" else "AUTO OFF", !samBusy) {
                        if (autoMasks.isEmpty()) runAuto(current)
                        else applyAuto(current, emptyList(), "Auto off: back to the standard detection")
                    }
                    ActionButton(if (showDebug) "DBG OFF" else "DBG", debugImage != null && !samBusy) {
                        showDebug = !showDebug
                    }
                }
            }
            if (current != null && viewMode == ViewMode.Floor) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                    FloorButton("FLOOR", floorValue == com.arsniper.ml.FloorPaint.FLOOR) { floorValue = com.arsniper.ml.FloorPaint.FLOOR }
                    FloorButton("NOT FLOOR", floorValue == com.arsniper.ml.FloorPaint.NOT_FLOOR) { floorValue = com.arsniper.ml.FloorPaint.NOT_FLOOR }
                    FloorButton("ERASE", floorValue == com.arsniper.ml.FloorPaint.NONE) { floorValue = com.arsniper.ml.FloorPaint.NONE }
                    ActionButton("BRUSH ${listOf("S", "M", "L")[floorBrush]}", true) { floorBrush = (floorBrush + 1) % 3 }
                    ActionButton("CLEAR", floorPaint?.isEmpty() == false) {
                        floorPaint?.clear()
                        saveFloor(current)
                        renderFloor(current)
                        floorStatus = "Cleared: back to the floor the model found"
                    }
                    ActionButton("COPY", floorPaint?.isEmpty() == false) {
                        val paint = floorPaint
                        if (paint != null) {
                            val name = PhotoRepository.currentFile(context)?.nameWithoutExtension ?: "photo"
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(com.arsniper.ml.FloorPaint.exportText(name, paint)))
                            floorStatus = "Copied ($name). Paste it to Claude to add it to the stage"
                        }
                    }
                }
            }
            if (current != null && viewMode == ViewMode.Spots) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                    // מחזיר את המחבוא האחרון שכובה
                    ActionButton("UNDO", SceneSession.spotsOff.isNotEmpty()) {
                        val key = current.cacheKey
                        if (key != null && SceneSession.spotsOff.isNotEmpty()) {
                            val next = SceneSession.spotsOff.dropLast(1)
                            SceneSession.spotsOff = next
                            com.arsniper.ml.SpotsOff.save(context.filesDir, key, next)
                            com.arsniper.ml.CreatorSync.push(context, "spotsoff", key, com.arsniper.ml.SpotsOff.file(context.filesDir, key))
                            val on = SceneSession.spots.filterNot { SceneSession.isOff(it, next) }
                            spotsImage = buildSpotsOverlay(current.analysis, on).asImageBitmap()
                            spotsLines = listOf("Last spot is back ON") + buildSpotsLegend(on)
                        }
                    }
                    // מחזיר בבת אחת את כל המחבואים שכובו בתמונה הזו
                    ActionButton("ALL ON", SceneSession.spotsOff.isNotEmpty()) {
                        val key = current.cacheKey
                        if (key != null) {
                            SceneSession.spotsOff = emptyList()
                            com.arsniper.ml.SpotsOff.save(context.filesDir, key, emptyList())
                            com.arsniper.ml.CreatorSync.push(context, "spotsoff", key, com.arsniper.ml.SpotsOff.file(context.filesDir, key))
                            spotsImage = buildSpotsOverlay(current.analysis, SceneSession.spots).asImageBitmap()
                            spotsLines = listOf("All spots are ON again") + buildSpotsLegend(SceneSession.spots)
                        }
                    }
                }
            }
            if (current != null && viewMode == ViewMode.Tundra) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                    ActionButton(if (tundraExtras) "3-5 ON" else "3-5 OFF", !tundraBusy) {
                        tundraExtras = !tundraExtras
                        com.arsniper.ml.ThemeBake.setExtras(context, tundraExtras)
                        bakeTundra(current, tundraExtras)
                    }
                    ActionButton(if (tundraBefore) "BEFORE" else "AFTER", tundraImage != null) {
                        tundraBefore = !tundraBefore
                    }
                    ActionButton("AI", !aiBusy) { runAi(current) }
                    ActionButton("AI HQ", !aiBusy) { runAi(current, quality = "high") }
                    ActionButton("AI BIG", !aiBusy) { runAi(current, quality = "high", model = "gpt-image-1.5") }
                    ActionButton("MU: ${muModels[muIndex]}", !aiBusy) { muIndex = (muIndex + 1) % muModels.size }
                    ActionButton("MU RUN", !aiBusy) { runAi(current, model = muModels[muIndex], provider = "muapi") }
                    ActionButton("MU TEST", !aiBusy) { runAi(current, model = muModels[muIndex], provider = "muapi", sandbox = true) }
                    ActionButton("LOAD", !aiBusy) { pickAi.launch("image/*") }
                    ActionButton("SAVE", aiImage != null) {
                        aiImage?.let { img ->
                            aiStatus = if (com.arsniper.ml.AiWorld.saveToGallery(context, img)) "Saved to Gallery (Pictures/SnapBoo)" else "Could not save to Gallery"
                        }
                    }
                    ActionButton("USE AI", aiImage != null && !aiBusy) {
                        aiImage?.let { img ->
                            // שומרים גיבוי של התמונה המקורית (פעם אחת) ומחליפים; אחר כך עוברים לתפריט וסורקים מחדש
                            val dir = File(context.filesDir, "backup").apply { mkdirs() }
                            val backup = File(dir, "original.jpg")
                            PhotoRepository.currentFile(context)?.let { cur -> if (!backup.exists()) cur.copyTo(backup) }
                            PhotoRepository.save(context, img)
                            aiStatus = "Saved as the game photo. Go back and scan it again (original backed up)"
                        }
                    }
                    ActionButton("RESTORE", File(context.filesDir, "backup/original.jpg").exists() && !aiBusy) {
                        val backup = File(context.filesDir, "backup/original.jpg")
                        BitmapFactory.decodeFile(backup.absolutePath)?.let {
                            PhotoRepository.save(context, it)
                            backup.delete()
                            aiStatus = "Original photo restored. Scan it again"
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())
            ) {
                ModeButton("SEG", ViewMode.Segmentation, viewMode, current != null) { viewMode = it }
                ModeButton("DEPTH", ViewMode.Depth, viewMode, current != null) { viewMode = it }
                ModeButton("SPOTS", ViewMode.Spots, viewMode, current != null) {
                    viewMode = it
                    // מחבואים שכובו ביד לא מוצגים; לחיצה על מחבוא מכבה/מדליקה אותו
                    if (current != null && SceneSession.spotsOff.isNotEmpty()) {
                        val on = SceneSession.spots.filterNot { s -> SceneSession.isOff(s) }
                        spotsImage = buildSpotsOverlay(current.analysis, on).asImageBitmap()
                        spotsLines = listOf("tap a spot to turn it off/on") + buildSpotsLegend(on)
                    }
                }
                ModeButton("PHOTO", ViewMode.Photo, viewMode, current != null) { viewMode = it }
                if (world != null) ActionButton(if (onWorld) "ON: AI WORLD" else "ON: MY PHOTO", samState != 1 && !samBusy) {
                    onWorld = !onWorld
                    // the object model has to read the other picture
                    samHolder[0]?.close()
                    samHolder[0] = null
                    aheadHolder[0] = null
                    masks = null
                    previewImage = null
                    samStatus = "Press OBJ to read this picture"
                    samState = 0
                    if (viewMode == ViewMode.Objects) viewMode = ViewMode.Spots
                }
                ModeButton("TUNDRA", ViewMode.Tundra, viewMode, current != null) {
                    viewMode = it
                    tundraBefore = false
                    if (current != null && tundraImage == null) bakeTundra(current, tundraExtras)
                }
                ModeButton("OBJ", ViewMode.Objects, viewMode, current != null) {
                    viewMode = it
                    if (current != null) startSam(current)
                }
                ModeButton("FLOOR", ViewMode.Floor, viewMode, current != null) {
                    viewMode = it
                    if (current != null) startFloor(current)
                }
                Button(onClick = onContinue) { Text("CONTINUE") }
            }
        }
    }
}

@Composable
private fun FloorButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) Color(0xFF2E7D32) else Color(0xFF616161))
    ) { Text(label) }
}

@Composable
private fun ActionButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A))
    ) { Text(label) }
}

@Composable
private fun ModeButton(
    label: String,
    mode: ViewMode,
    selected: ViewMode,
    enabled: Boolean,
    onSelect: (ViewMode) -> Unit
) {
    Button(
        onClick = { onSelect(mode) },
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (mode == selected) Color(0xFF1565C0) else Color(0xFF616161)
        )
    ) { Text(label) }
}

/** מחפש ניתוח שמור לתמונה הנוכחית (לפי תוכן הקובץ), או null אם אין */
private fun loadSavedAnalysis(context: Context): SceneAnalysis? {
    val file = PhotoRepository.currentFile(context) ?: return null
    return AnalysisCache.load(context.filesDir, AnalysisCache.keyFor(file))
}

private fun analyzeScene(
    context: Context,
    modelFile: File?,
    saved: SceneAnalysis?,
    onProgress: (done: Int, total: Int) -> Unit
): SceneView {
    val startNanos = System.nanoTime()
    val photo = PhotoRepository.load(context) ?: error("No photo found")
    val photoFile = PhotoRepository.currentFile(context)
    val cacheKey = photoFile?.let { AnalysisCache.keyFor(it) }

    val analysis: SceneAnalysis
    if (saved != null) {
        analysis = saved
        com.arsniper.ml.MlSpeed.noteSavedScan(context)
    } else {
        analysis = com.arsniper.ml.ModelGate.foreground {
            onProgress(0, 1)
            val segmenter = com.arsniper.ml.PhotoPrep.takeSegmenter(modelFile ?: error("Scene model missing"))
            try {
                val t = System.currentTimeMillis()
                segmenter.analyze(photo, onProgress, com.arsniper.ml.PhotoPrep.squaresFor(cacheKey, photo)).also { com.arsniper.ml.MlSpeed.noteScan(context, t, segmenter) }
            } finally {
                segmenter.close()
            }
        }
        // שומרים לפעם הבאה (אותה תמונה = ניתוח מיידי)
        if (cacheKey != null) AnalysisCache.save(context.filesDir, cacheKey, analysis)
    }

    // שומרים את הניתוח (ומוצאים מחבואים ומלטשים את הקצוות שלהם) בשביל מסך המשחק
    SceneSession.set(analysis, buildGuide(photo, analysis.width, analysis.height))
    // רצפה שסומנה ביד לתמונה הזו (מסך הסצנה, מצב FLOOR)
    SceneSession.floorPaint = cacheKey?.let { com.arsniper.ml.FloorPaint.load(context.filesDir, it) }
    SceneSession.spotsOff = cacheKey?.let { com.arsniper.ml.SpotsOff.load(context.filesDir, it) } ?: emptyList()

    // עצמים שסומנו ידנית בעבר על אותה תמונה
    val objects = if (cacheKey != null) UserObjects.load(context.filesDir, cacheKey) else emptyList()
    if (objects.isNotEmpty()) SceneSession.setUserObjects(objects)
    // חלונות שסומנו ידנית בעבר
    val windows = if (cacheKey != null) UserObjects.load(context.filesDir, cacheKey, "windows") else emptyList()
    if (windows.isNotEmpty()) SceneSession.setUserWindows(windows)

    // עצמים ש-SAM מצא לבד באותה תמונה (אם הופעל זיהוי אוטומטי בעבר)
    val samMasks = if (cacheKey != null) UserObjects.load(context.filesDir, cacheKey, SamAuto.CACHE_PREFIX) else emptyList()
    if (samMasks.isNotEmpty()) SceneSession.setSamMasks(samMasks)

    val spots = SceneSession.spots.filterNot { SceneSession.isOff(it) }
    val seconds = (System.nanoTime() - startNanos) / 1_000_000_000f

    return SceneView(
        photo = photo.asImageBitmap(),
        bitmap = photo,
        analysis = analysis,
        cacheKey = cacheKey,
        objects = objects,
        samMasks = samMasks,
        segmentation = buildSegmentationOverlay(analysis).asImageBitmap(),
        depth = buildDepthImage(analysis).asImageBitmap(),
        legend = buildLegend(analysis),
        spotsOverlay = buildSpotsOverlay(analysis, spots).asImageBitmap(),
        spotsLegend = buildSpotsLegend(spots),
        seconds = seconds,
        tileCount = analysis.tileCount,
        cached = saved != null
    )
}

/** מקרא: הקטגוריות הנפוצות, ומתחתן עצמים שמעניינים אותנו להסתתרות (גם אם זעירים) */
private fun buildLegend(analysis: SceneAnalysis): List<String> {
    val lines = ArrayList<String>()
    for ((index, fraction) in analysis.topClasses(6)) {
        lines.add("${Ade20kClasses.name(index)}  ${(fraction * 100).roundToInt()}%")
    }
    lines.add("-- hiding candidates --")
    var foundAny = false
    for (name in HIDING_CLASSES) {
        val index = Ade20kClasses.NAMES.indexOf(name)
        if (index < 0) continue
        val fraction = analysis.fraction(index)
        if (fraction > 0f) {
            foundAny = true
            lines.add("$name  ${String.format(Locale.US, "%.1f", fraction * 100f)}%")
        }
    }
    if (!foundAny) lines.add("(none found)")
    return lines
}

/** תמונה שקופה בפרופורציות התמונה, עם צבע לכל סוג עצם */
private fun buildSegmentationOverlay(analysis: SceneAnalysis): Bitmap {
    val pixels = IntArray(analysis.width * analysis.height)
    for (i in pixels.indices) {
        val label = analysis.labelIndex(i)
        pixels[i] = CLASS_COLORS[label.coerceIn(0, CLASS_COLORS.size - 1)]
    }
    return Bitmap.createBitmap(pixels, analysis.width, analysis.height, Bitmap.Config.ARGB_8888)
}

/** מפת עומק באפור: בהיר = קרוב, כהה = רחוק */
private fun buildDepthImage(analysis: SceneAnalysis): Bitmap {
    var minDepth = Float.MAX_VALUE
    var maxDepth = -Float.MAX_VALUE
    for (value in analysis.depth) {
        if (value.isNaN() || value.isInfinite()) continue
        if (value < minDepth) minDepth = value
        if (value > maxDepth) maxDepth = value
    }
    val range = (maxDepth - minDepth).coerceAtLeast(1e-6f)

    val pixels = IntArray(analysis.width * analysis.height)
    for (i in pixels.indices) {
        val t = ((analysis.depth[i] - minDepth) / range).coerceIn(0f, 1f)
        val gray = ((1f - t) * 255f).roundToInt()
        pixels[i] = AndroidColor.argb(255, gray, gray, gray)
    }
    return Bitmap.createBitmap(pixels, analysis.width, analysis.height, Bitmap.Config.ARGB_8888)
}

private val COVER_COLOR = AndroidColor.argb(170, 255, 140, 0)
private val WINDOW_COLOR = AndroidColor.argb(170, 0, 200, 255)

/** תמונת אפור ברזולוציה גבוהה (פי REFINE_SCALE מהרשת), שעוזרת להצמיד קצוות לתמונה */
private fun buildGuide(photo: Bitmap, gridWidth: Int, gridHeight: Int): GuideImage {
    val width = gridWidth * REFINE_SCALE
    val height = gridHeight * REFINE_SCALE
    val scaled = Bitmap.createScaledBitmap(photo, width, height, true)
    val pixels = IntArray(width * height)
    scaled.getPixels(pixels, 0, width, 0, 0, width, height)
    if (scaled !== photo) scaled.recycle()

    val gray = ByteArray(width * height)
    for (i in pixels.indices) {
        val color = pixels[i]
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        gray[i] = ((r * 299 + g * 587 + b * 114) / 1000).toByte()
    }
    return GuideImage(width, height, gray, REFINE_SCALE, pixels)
}

/**
 * מסכת המחבואים שזוהו, ברזולוציה של הליטוש (כך רואים את הקצוות המלוטשים):
 * כתום = מאחורי עצם, תכלת = חלון. שקיפות הקצה משקפת את האלפא הרכה.
 */
private fun buildSpotsOverlay(analysis: SceneAnalysis, spots: List<HidingSpot>): Bitmap {
    val width = analysis.width * REFINE_SCALE
    val height = analysis.height * REFINE_SCALE
    val pixels = IntArray(width * height)
    for (spot in spots) {
        val base = if (spot.kind == SpotKind.WINDOW) WINDOW_COLOR else COVER_COLOR
        val maxAlpha = AndroidColor.alpha(base)
        val red = AndroidColor.red(base)
        val green = AndroidColor.green(base)
        val blue = AndroidColor.blue(base)
        val alpha = spot.drawAlpha()
        // כמה פיקסלים של העל-מסכה מכסה כל פיקסל ציור
        val ratio = REFINE_SCALE / spot.drawScale
        for (ly in 0 until spot.drawHeight) {
            for (lx in 0 until spot.drawWidth) {
                val value = alpha[ly * spot.drawWidth + lx].toInt() and 0xFF
                if (value == 0) continue
                val color = AndroidColor.argb(maxAlpha * value / 255, red, green, blue)
                val x0 = (spot.drawX + lx) * ratio
                val y0 = (spot.drawY + ly) * ratio
                for (dy in 0 until ratio) {
                    for (dx in 0 until ratio) {
                        val x = x0 + dx
                        val y = y0 + dy
                        if (x < width && y < height) pixels[y * width + x] = color
                    }
                }
            }
        }
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

private fun buildSpotsLegend(spots: List<HidingSpot>): List<String> {
    val covers = spots.count { it.kind == SpotKind.COVER }
    val windows = spots.count { it.kind == SpotKind.WINDOW }
    val lines = ArrayList<String>()
    lines.add("hiding spots: $covers cover (orange)")
    lines.add("windows: $windows (blue)")
    if (SceneSession.samMasks.isNotEmpty()) lines.add("auto objects (SAM): ${SceneSession.samMasks.size}")
    if (SceneSession.userObjects.isNotEmpty()) lines.add("marked by you: ${SceneSession.userObjects.size}")
    for (spot in spots.take(8)) {
        val depthText = if (spot.depth.isNaN()) "?" else String.format(Locale.US, "%.0f m", spot.depth)
        lines.add("${Ade20kClasses.name(spot.classIndex)}  $depthText")
    }
    return lines
}

/** מסך הסריקה לשחקן: תמונת טעינה, פס התקדמות וסטטוס. אין כפתורים: הסריקה ממשיכה למשחק לבד */
@Composable
internal fun AutoScanOverlay(progress: Float, status: String, failed: Boolean, onEdit: (() -> Unit)? = null) {
    // זמני שלבים: מתי התחיל כל שלב (לפי תחילת הסטטוס), כדי לראות מה לוקח הכי הרבה זמן
    val startMs = androidx.compose.runtime.remember { System.currentTimeMillis() }
    val stages = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<String>() }
    androidx.compose.runtime.LaunchedEffect(status) {
        if (status.startsWith("★")) return@LaunchedEffect
        val name = status.substringBefore(':').substringBefore('\n').take(28)
        val secs = (System.currentTimeMillis() - startMs) / 1000
        val last = stages.lastOrNull()
        if (last == null || !last.endsWith(" $name")) stages.add("${secs}s  $name")
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(com.arsniper.ui.theme.GameColors.Navy900),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = androidx.compose.ui.res.painterResource(com.arsniper.R.drawable.loading_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (onEdit != null) com.arsniper.ui.components.PhotoOverlay { m ->
            com.arsniper.ui.components.PhotoTools(m, Modifier.align(Alignment.BottomStart).padding(start = m.u * 30f, bottom = m.u * 24f)) {
                com.arsniper.ui.components.PhotoTool(m, "EDIT PHOTO", onClick = onEdit) { com.arsniper.ui.components.BrushToolIcon(it) }
            }
        }
        if (com.arsniper.StageTest.on) Column(modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
            for (line in stages) {
                com.arsniper.ui.components.OutlinedText(line, fontSize = 10.sp, color = Color.White, outlineWidth = 4f)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp)
                .fillMaxWidth(0.5f)
        ) {
            androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
                com.arsniper.ui.components.OutlinedText(
                    status.take(260), fontSize = if (failed) 15.sp else 19.sp, color = Color.White, outlineWidth = 6f, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.background(Color(0xCC0A1F56), androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(horizontal = 20.dp, vertical = 5.dp)
                )
            }
            if (!failed) {
                Box(Modifier.size(6.dp))
                com.arsniper.ui.components.LoadingBar(progress = progress, height = 30.dp)
            }
        }
    }
}
