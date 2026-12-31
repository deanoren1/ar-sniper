package com.arsniper.ui.capture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import com.arsniper.R
import com.arsniper.ui.components.BackButton
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.FlashToolIcon
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameSpinner
import com.arsniper.ui.components.IconGlyph
import com.arsniper.ui.components.MiniBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.PhotoMessage
import com.arsniper.ui.components.PhotoOverlay
import com.arsniper.ui.components.PhotoTool
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont

/** what the camera shows over the picture; the camera and the panorama work are in [CaptureScreen] */
class CameraUi(
    /** 0 = photo, 1 = 180, 2 = 360 */
    val mode: Int = 0,
    val panorama: Boolean = true,
    val flash: Boolean = false,
    /** a sweep in progress: how far, and a request to straighten the phone */
    val running: Boolean = false,
    val degrees: Int = 0,
    val total: Int = 180,
    val straighten: String? = null,
    val stitching: Boolean = false,
    val message: String? = null,
    val error: Boolean = false,
    val level: Int? = null,
    val canShoot: Boolean = true
)

@Composable
fun CameraOverlay(ui: CameraUi, onBack: () -> Unit, onStop: () -> Unit, onMode: (Int) -> Unit, onFlash: () -> Unit, onShoot: () -> Unit) {
    PhotoOverlay { m ->
        val u = m.u
        if (!ui.running && !ui.stitching && !ui.error) FocusMarks(m)

        if (ui.running) Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.TopStart).padding(start = u * 48f, top = u * 44f).size(u * 124f)
                .background(Brush.verticalGradient(listOf(Color(0xFFFF6A5E), Color(0xFFCF1F26))), RoundedCornerShape(u * 32f)).border(u * 4f, Color(0xFFFFB9A8), RoundedCornerShape(u * 32f))
                .clickable(remember { MutableInteractionSource() }, null, onClick = onStop)
        ) { IconGlyph(GameIcon.Close, size = u * 60f) }
        else BackButton(onBack, Modifier.align(Alignment.TopStart).padding(start = u * 48f, top = u * 44f))

        if (ui.mode == 0 && !ui.running) Box(Modifier.align(Alignment.TopEnd).padding(end = u * 48f, top = u * 44f)) {
            PhotoTool(m, if (ui.flash) "ON" else "OFF", selected = ui.flash, onClick = onFlash) { FlashToolIcon(it, ui.flash) }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 14f),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = u * 44f)
        ) {
            when {
                ui.error -> PhotoMessage(m, "THE CAMERA DID NOT OPEN", "Close other apps that use it and try again")
                ui.stitching -> PhotoMessage(m, "BUILDING YOUR PANORAMA...", "This takes a few seconds")
                ui.running -> {
                    PhotoMessage(m, ui.straighten ?: "TURN SLOWLY TO THE RIGHT", if (ui.straighten == null) "Hold the phone level" else null, color = if (ui.straighten == null) Color.White else Ds.Gold)
                    MiniBar(m, ui.degrees / ui.total.toFloat(), "${ui.degrees}\u00B0 / ${ui.total}\u00B0", u * 56f, Modifier.width(u * 620f), gold = true)
                }
                else -> {
                    if (ui.panorama) Row(
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 10f),
                        modifier = Modifier.background(Brush.verticalGradient(listOf(Ds.PanelTop.copy(alpha = 0.94f), Ds.PanelBottom.copy(alpha = 0.94f))), CircleShape).border(u * 5f, Ds.Border, CircleShape).padding(u * 13f)
                    ) {
                        ModeTab(m, "PHOTO", R.drawable.hi_photo, ui.mode == 0) { onMode(0) }
                        ModeTab(m, "180\u00B0", R.drawable.hi_arc, ui.mode == 1) { onMode(1) }
                        ModeTab(m, "360\u00B0", R.drawable.hi_globe, ui.mode == 2) { onMode(2) }
                    }
                    if (ui.message != null) PhotoMessage(m, ui.message, "Press the button to try again")
                    else if (ui.mode != 0) Row(
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 12f),
                        modifier = Modifier.background(Color(0xCC071233), CircleShape).padding(horizontal = u * 24f, vertical = u * 8f)
                    ) {
                        OutlinedText("BETA", fontSize = fitFont("BETA", u * 30f, u * 200f), color = Ds.Gold, maxLines = 1, tight = true)
                        OutlinedText("Press the button and turn right", fontSize = fitFont("Press the button and turn right", u * 32f, u * 700f), outline = null, maxLines = 1, tight = true)
                    }
                }
            }
        }

        if (ui.stitching) GameSpinner(m, Modifier.align(Alignment.Center), size = 200f, art = R.drawable.hi_photo)
        if (ui.level != null) Image(painterResource(ui.level), null, modifier = Modifier.align(Alignment.CenterStart).padding(start = u * 60f).height(u * 250f))

        if (!ui.error && !ui.stitching) Shutter(m, ui.running, ui.canShoot, Modifier.align(Alignment.BottomCenter).padding(bottom = u * 50f), onShoot)
    }
}

@Composable
private fun ModeTab(m: ShopMetrics, label: String, art: Int, selected: Boolean, onClick: () -> Unit) {
    val u = m.u
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 10f, Alignment.CenterHorizontally),
        modifier = Modifier.size(u * 236f, u * 92f)
            .background(if (selected) Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)) else Brush.verticalGradient(listOf(Ds.CardTop, Ds.CardBottom)), CircleShape)
            .border(u * 4f, if (selected) Color(0xFFFFF3B0) else Ds.Border, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null) { com.arsniper.audio.UiSound.click(); onClick() }
    ) {
        Image(painterResource(art), null, modifier = Modifier.size(u * 58f))
        OutlinedText(label, fontSize = fitFont(label, u * 40f, u * 130f), maxLines = 1, tight = true)
    }
}

/** the capture button: gold in a blue ring; a red square while a panorama is being swept */
@Composable
private fun Shutter(m: ShopMetrics, running: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val u = m.u
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(u * 196f).alpha(if (enabled) 1f else 0.5f)
            .background(Brush.verticalGradient(listOf(Ds.PanelTop, Ds.PanelBottom)), CircleShape).border(u * 12f, Ds.Border, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick)
    ) {
        if (running) Box(Modifier.size(u * 78f).background(Brush.verticalGradient(listOf(Color(0xFFFF6A5E), Color(0xFFCF1F26))), RoundedCornerShape(u * 16f)).border(u * 4f, Color(0xFFFFB9A8), RoundedCornerShape(u * 16f)))
        else Box(
            Modifier.size(u * 142f).background(Color(0xFF7A3B00), CircleShape).padding(bottom = u * 7f)
                .background(Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)), CircleShape).border(u * 5f, Color(0xFFFFF0A8), CircleShape)
        )
    }
}

/** four rounded corners in the middle: what will be in the arena */
@Composable
private fun FocusMarks(m: ShopMetrics) = Canvas(Modifier.fillMaxSize()) {
    val bw = size.width * 0.3f
    val bh = size.height * 0.4f
    val left = (size.width - bw) / 2f
    val top = (size.height - bh) / 2f
    val len = m.u.toPx() * 70f
    val r = m.u.toPx() * 26f
    fun mark(x: Float, y: Float, dx: Float, dy: Float) {
        val p = Path().apply { moveTo(x, y + dy * len); lineTo(x, y + dy * r); quadraticTo(x, y, x + dx * r, y); lineTo(x + dx * len, y) }
        drawPath(p, Color(0x99050B1C), style = Stroke(m.u.toPx() * 15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, Color.White, style = Stroke(m.u.toPx() * 8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    mark(left, top, 1f, 1f); mark(left + bw, top, -1f, 1f); mark(left, top + bh, 1f, -1f); mark(left + bw, top + bh, -1f, -1f)
}
