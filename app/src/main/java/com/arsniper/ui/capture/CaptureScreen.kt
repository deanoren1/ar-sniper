package com.arsniper.ui.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import com.arsniper.ui.components.rememberGalleryPicker
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import com.arsniper.data.PhotoImport
import com.arsniper.pano.HeadingTracker
import com.arsniper.pano.PanoFrame
import com.arsniper.pano.PanoramaStitcher
import com.arsniper.pano.PanoramaStore
import com.arsniper.pano.horizontalFov
import com.arsniper.pano.targetAngles
import com.arsniper.pano.wrapAngle
import com.arsniper.ui.components.OutlinedText
import kotlinx.coroutines.delay
import androidx.compose.runtime.DisposableEffect
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.IconGlyph
import com.arsniper.ui.theme.GameColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.arsniper.data.PhotoRepository

private const val TAG = "CaptureScreen"

/** הטיה (מעלות) שמעליה מתריעים, והטיה שמעליה לא מצלמים פריים */
private const val PANO_WARN_TILT_DEG = 10f
private const val PANO_MAX_TILT_DEG = 20f

/** הטיית אופק (גלגול): מעל הסף הראשון מציגים הנחיה, ומעל השני לא מצלמים */
private const val PANO_WARN_ROLL_DEG = 4f
private const val PANO_MAX_ROLL_DEG = 12f

@Composable
fun CaptureScreen(
    onPhotoCaptured: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onGalleryPicked: () -> Unit = {},
    onPanorama: () -> Unit = {}
) {
    val context = LocalContext.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
        // the models of the photo scan (once per phone) start to come while the player still takes the photo
        com.arsniper.ml.MlSpeed.prepare(context, wifiOnly = false)
        // and when they are already here, the big one is loaded now
        com.arsniper.ml.PhotoPrep.warm(context)
    }

    if (hasPermission) {
        CameraContent(onPhotoCaptured = onPhotoCaptured, onBack = onBack, onGalleryPicked = onGalleryPicked, onPanorama = onPanorama, modifier = modifier)
    } else {
        PermissionContent(
            onRequest = { launcher.launch(Manifest.permission.CAMERA) },
            onBack = onBack,
            modifier = modifier
        )
    }
}

@Composable
internal fun PermissionContent(
    onRequest: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize()) {
        com.arsniper.ui.components.SystemBackdrop()
        com.arsniper.ui.components.PhotoOverlay { m ->
            com.arsniper.ui.components.BackButton(onBack, Modifier.align(Alignment.TopStart).padding(start = m.u * 30f, top = m.u * 24f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(m.u * 36f), modifier = Modifier.align(Alignment.Center)) {
                com.arsniper.ui.components.ToolArt(com.arsniper.R.drawable.hi_camera, m.u * 220f)
                com.arsniper.ui.components.PhotoMessage(m, "THE GAME NEEDS YOUR CAMERA", "To turn a photo of your place into an arena")
                com.arsniper.ui.components.PhotoMainButton(m, "ALLOW CAMERA", 620f, onClick = onRequest)
            }
        }
    }
}

@Composable
private fun CameraContent(
    onPhotoCaptured: () -> Unit,
    onBack: () -> Unit,
    onGalleryPicked: () -> Unit,
    onPanorama: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = context as ComponentActivity

    val previewView = remember { PreviewView(context) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1920, 1080),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
            )
            .build()
    }

    // תמונות לפנורמה: מנתח התמונה מוסר פריים רק כשמבקשים (wantFrame)
    val wantFrame = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val frameSink = remember { arrayOfNulls<(Bitmap) -> Unit>(1) }
    val analysis = remember {
        ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    )
                    .build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
    }
    var panoAvailable by remember { mutableStateOf(true) }

    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val executor = ContextCompat.getMainExecutor(context)

        providerFuture.addListener({
            try {
                val cameraProvider = providerFuture.get()
                provider = cameraProvider

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                cameraProvider.unbindAll()
                try {
                    analysis.setAnalyzer(java.util.concurrent.Executors.newSingleThreadExecutor()) { proxy ->
                        try {
                            if (wantFrame.getAndSet(false)) {
                                val raw = proxy.toBitmap()
                                val matrix = Matrix().apply { postRotate(proxy.imageInfo.rotationDegrees.toFloat()) }
                                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                                val targetW = 960
                                val scaled = if (rotated.width > targetW)
                                    Bitmap.createScaledBitmap(rotated, targetW, rotated.height * targetW / rotated.width, true)
                                else rotated
                                executor.execute { frameSink[0]?.invoke(scaled) }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Frame grab failed", e)
                        } finally {
                            proxy.close()
                        }
                    }
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, analysis
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Bind with analysis failed, panorama disabled", e)
                    panoAvailable = false
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Camera bind failed", e)
                cameraError = true
            }
        }, executor)

        onDispose { provider?.unbindAll() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        val scope = rememberCoroutineScope()
        var importing by remember { mutableStateOf(false) }
        var flashOn by remember { mutableStateOf(false) }
        // 0 = תמונה, 1 = פנורמה 180, 2 = פנורמה 360
        var mode by remember { mutableStateOf(0) }
        val tracker = remember { HeadingTracker(context) }
        val fov = remember { horizontalFov(context) }
        var panoRunning by remember { mutableStateOf(false) }
        var panoStitching by remember { mutableStateOf(false) }
        var panoAngle by remember { mutableStateOf(0f) }
        var panoTotal by remember { mutableStateOf(1f) }
        var panoMessage by remember { mutableStateOf<String?>(null) }
        // הטיית המצלמה למעלה/למטה (מעלות) בזמן סריקה: אם גדולה, מבקשים ליישר
        var panoPitchDeg by remember { mutableStateOf(0f) }
        var panoRollDeg by remember { mutableStateOf(0f) }
        val displayRotation = androidx.compose.ui.platform.LocalView.current.display?.rotation ?: android.view.Surface.ROTATION_90
        val picker = rememberGalleryPicker { uri ->
            run {
                importing = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { PhotoImport.importFromUri(context, uri) }
                    importing = false
                    if (ok) onGalleryPicked()
                }
            }
        }

        DisposableEffect(Unit) { onDispose { tracker.stop(); wantFrame.set(false); frameSink[0] = null } }

        fun startPanorama() {
            if (!tracker.available) { panoMessage = "THIS PHONE HAS NO TURN SENSOR"; return }
            val is360 = mode == 2
            val targets = targetAngles(fov, is360)
            val frames = ArrayList<PanoFrame>()
            panoTotal = if (is360) (2 * Math.PI).toFloat() else Math.PI.toFloat()
            panoAngle = 0f
            panoMessage = null
            panoRunning = true
            tracker.start()
            scope.launch {
                // ממתינים לקריאה ראשונה מהחיישן
                var waited = 0
                while (!tracker.ready && waited < 100) { delay(20); waited++ }
                var lastYaw = tracker.yaw
                var unwrapped = 0f
                var index = 0
                var pending = false
                var pendingPhi = 0f
                var pendingPitch = 0f
                frameSink[0] = { bmp ->
                    val px = IntArray(bmp.width * bmp.height)
                    bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                    frames.add(PanoFrame(px, bmp.width, bmp.height, pendingPhi, pendingPitch))
                    index++
                    pending = false
                }
                while (panoRunning && index < targets.size) {
                    withFrameNanos { }
                    // הצילום האחרון יכול להשלים בזמן ההמתנה לפריים, ואז אין עוד יעד
                    if (index >= targets.size) break
                    val y = tracker.yaw
                    unwrapped += wrapAngle(y - lastYaw)
                    lastYaw = y
                    panoAngle = unwrapped.coerceIn(0f, panoTotal)
                    panoPitchDeg = Math.toDegrees(tracker.pitch.toDouble()).toFloat()
                    panoRollDeg = Math.toDegrees(tracker.roll.toDouble()).toFloat()
                    // לא מצלמים כשהטלפון מוטה חזק: מחכים שיישרו, כדי שהתפרים יהיו נקיים
                    if (!pending && unwrapped >= targets[index] && kotlin.math.abs(panoPitchDeg) < PANO_MAX_TILT_DEG && kotlin.math.abs(panoRollDeg) < PANO_MAX_ROLL_DEG) {
                        pending = true
                        pendingPhi = unwrapped
                        pendingPitch = tracker.pitch
                        wantFrame.set(true)
                    }
                }
                frameSink[0] = null
                wantFrame.set(false)
                tracker.stop()
                if (!panoRunning || frames.isEmpty()) {
                    panoRunning = false
                    return@launch
                }
                panoRunning = false
                panoStitching = true
                val result = withContext(Dispatchers.Default) {
                    try { PanoramaStitcher.stitch(frames, fov, is360) } catch (e: Throwable) { Log.e(TAG, "stitch failed", e); null }
                }
                if (result != null) {
                    withContext(Dispatchers.IO) { PanoramaStore.save(context, result, is360) }
                    panoStitching = false
                    onPanorama()
                } else {
                    panoStitching = false
                    panoMessage = "COULD NOT BUILD THE PANORAMA"
                }
            }
        }

        val rollSigned = if (displayRotation == android.view.Surface.ROTATION_270) -panoRollDeg else panoRollDeg
        val rollOff = kotlin.math.abs(panoRollDeg) >= PANO_WARN_ROLL_DEG
        val pitchOff = kotlin.math.abs(panoPitchDeg) >= PANO_WARN_TILT_DEG
        CameraOverlay(
            CameraUi(
                mode = mode, panorama = panoAvailable, flash = flashOn, running = panoRunning,
                degrees = Math.toDegrees(panoAngle.toDouble()).toInt(), total = Math.toDegrees(panoTotal.toDouble()).roundToInt(),
                straighten = if (pitchOff) (if (panoPitchDeg > 0f) "TILT THE PHONE DOWN" else "TILT THE PHONE UP") else null,
                stitching = panoStitching, message = panoMessage, error = cameraError,
                // מדריך יישור בזמן סריקה: V ירוק כשהטלפון ישר, X עם חץ כשהוא מוטה לצד
                level = when {
                    !panoRunning -> null
                    rollOff -> if (rollSigned > 0f) com.arsniper.R.drawable.lvl_left else com.arsniper.R.drawable.lvl_right
                    !pitchOff -> com.arsniper.R.drawable.lvl_ok
                    else -> null
                },
                canShoot = !isCapturing && !importing
            ),
            onBack = onBack, onStop = { panoRunning = false }, onMode = { mode = it; panoMessage = null },
            onFlash = { flashOn = !flashOn; imageCapture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF },
            onShoot = {
                if (mode == 0) {
                    if (!isCapturing) {
                        isCapturing = true
                        takePhoto(
                            context = context,
                            imageCapture = imageCapture,
                            viewAspect = if (previewView.width > 0 && previewView.height > 0 &&
                                previewView.scaleType == PreviewView.ScaleType.FILL_CENTER) previewView.width.toFloat() / previewView.height else 0f,
                            onSaved = onPhotoCaptured,
                            onFailure = { isCapturing = false }
                        )
                    }
                } else if (panoRunning) {
                    panoRunning = false
                } else {
                    startPanorama()
                }
            }
        )
    }
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    /** יחס הרוחב/גובה של התצוגה על המסך (מה שהשחקן כיוון), 0 = בלי חיתוך */
    viewAspect: Float,
    onSaved: () -> Unit,
    onFailure: () -> Unit
) {
    imageCapture.takePicture(
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val rotation = image.imageInfo.rotationDegrees
                    val raw = image.toBitmap()

                    // סיבוב לפי הכיוון (במצלמה האחורית אין צורך בהיפוך אופקי)
                    val matrix = Matrix().apply {
                        postRotate(rotation.toFloat())
                    }
                    val rotated = Bitmap.createBitmap(
                        raw, 0, 0, raw.width, raw.height, matrix, true
                    )
                    // מה שרואים זה מה שמקבלים: התצוגה ממלאת את המסך (חותכת למעלה ולמטה), אז חותכים את התמונה באותו יחס.
                    // כך צילום מתוך המשחק כבר ממלא את המסך ולא צריך להרחיב אותו בצדדים
                    val bitmap = if (viewAspect > 0f && rotated.width.toFloat() / rotated.height < viewAspect - 0.01f) {
                        val h = (rotated.width / viewAspect).toInt().coerceIn(1, rotated.height)
                        Bitmap.createBitmap(rotated, 0, (rotated.height - h) / 2, rotated.width, h)
                    } else rotated

                    PhotoRepository.save(context, bitmap)
                    onSaved()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to process photo", e)
                    onFailure()
                } finally {
                    image.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e(TAG, "Capture failed", exception)
                onFailure()
            }
        }
    )
}
