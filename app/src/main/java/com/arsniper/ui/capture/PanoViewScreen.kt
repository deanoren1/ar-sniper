package com.arsniper.ui.capture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.pano.HeadingTracker
import com.arsniper.pano.PanoramaStore
import com.arsniper.pano.wrapAngle
import androidx.compose.foundation.layout.width
import com.arsniper.ui.components.BackButton
import com.arsniper.ui.components.GameSpinner
import com.arsniper.ui.components.PhotoMessage
import com.arsniper.ui.components.PhotoOverlay
import com.arsniper.ui.components.PhotoTool
import com.arsniper.ui.components.PopButton
import com.arsniper.ui.components.PopColor
import com.arsniper.ui.components.ToolArt
import com.arsniper.ui.components.GameIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * תצוגת בדיקה של הפנורמה: גוררים עם האצבע, או מפעילים GYRO ומסובבים את הטלפון.
 * עדיין לא מחובר למשחק: נועד לבדוק שהחיבור יצא טוב.
 */
@Composable
fun PanoViewScreen(onBack: () -> Unit, onPlay: () -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    val pano by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
        value = withContext(Dispatchers.IO) { PanoramaStore.load(context)?.asImageBitmap() }
    }
    val is360 = remember { PanoramaStore.is360(context) }
    val radius = remember { PanoramaStore.radius(context) }
    var offset by remember { mutableStateOf(0f) }
    var gyro by remember { mutableStateOf(false) }
    val tracker = remember { HeadingTracker(context) }
    var viewSize by remember { mutableStateOf(IntSize(1, 1)) }

    DisposableEffect(Unit) { onDispose { tracker.stop() } }

    LaunchedEffect(gyro) {
        if (!gyro) { tracker.stop(); return@LaunchedEffect }
        tracker.start()
        var last = Float.NaN
        while (true) {
            withFrameNanos { }
            if (!tracker.ready) continue
            if (last.isNaN()) last = tracker.yaw
            val bmp = pano ?: continue
            val scale = viewSize.height.toFloat() / bmp.height
            offset += wrapAngle(tracker.yaw - last) * radius * scale
            last = tracker.yaw
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        val bmp = pano
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { _, drag -> offset -= drag.x }
                }
        ) {
            viewSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
            if (bmp != null) {
                val scale = size.height / bmp.height
                val scaledW = bmp.width * scale
                var o = offset
                if (is360) {
                    o = ((o % scaledW) + scaledW) % scaledW
                } else {
                    o = o.coerceIn(0f, (scaledW - size.width).coerceAtLeast(0f))
                }
                var x = -o
                val src = IntSize(bmp.width, bmp.height)
                while (x < size.width) {
                    drawImage(
                        bmp,
                        srcOffset = IntOffset.Zero,
                        srcSize = src,
                        dstOffset = IntOffset(x.roundToInt(), 0),
                        dstSize = IntSize(scaledW.roundToInt(), size.height.roundToInt())
                    )
                    if (!is360) break
                    x += scaledW
                }
            }
        }
        PanoOverlay(is360, gyro, ready = bmp != null, preparing = preparing, onBack = onBack, onGyro = { gyro = !gyro }, onPlay = {
            if (!preparing && bmp != null) {
                preparing = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { com.arsniper.pano.PanoGame.prepare(context, radius) }
                    preparing = false
                    if (ok) onPlay()
                }
            }
        })
    }
}

@Composable
internal fun PanoOverlay(is360: Boolean, gyro: Boolean, ready: Boolean, preparing: Boolean, onBack: () -> Unit, onGyro: () -> Unit, onPlay: () -> Unit) = PhotoOverlay { m ->
    val u = m.u
    BackButton(onBack, Modifier.align(Alignment.TopStart).padding(start = u * 48f, top = u * 44f))
    PhotoMessage(m, if (is360) "YOUR 360\u00B0 ARENA" else "YOUR 180\u00B0 ARENA", if (gyro) "Turn with the phone to look around" else "Drag to look around", Modifier.align(Alignment.TopCenter).padding(top = u * 40f), width = 760f)
    Box(Modifier.align(Alignment.TopEnd).padding(end = u * 48f, top = u * 44f)) {
        PhotoTool(m, if (gyro) "GYRO ON" else "GYRO OFF", selected = gyro, onClick = onGyro) { ToolArt(com.arsniper.R.drawable.hi_arc, it) }
    }
    if (!ready || preparing) GameSpinner(m, Modifier.align(Alignment.Center), size = 200f)
    PopButton(m, if (preparing) "GETTING READY..." else "PLAY", PopColor.Green, Modifier.align(Alignment.BottomCenter).padding(bottom = u * 54f).width(u * 460f), height = 136f,
        icon = if (preparing) null else GameIcon.Play, enabled = ready && !preparing, onClick = onPlay)
}
