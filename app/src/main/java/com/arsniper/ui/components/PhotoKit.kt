package com.arsniper.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.shopMetrics
import com.arsniper.ui.theme.LocalGameFont
import com.arsniper.ui.theme.GameType

/*
 * The screens that show the player's own photo full screen: the camera, the check after the capture and the panorama view.
 * The photo stays the hero (ChatGPT's design): no frame, one blue message on top, round tools with a name plate, one green button.
 */

/** everything that lies over the photo; does not block touches between the buttons */
@Composable
fun PhotoOverlay(content: @Composable BoxScope.(ShopMetrics) -> Unit) {
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val m = shopMetrics(maxWidth, maxHeight)
            content(m)
        }
    }
}

/** the blue plate of these screens: bright blue inside, light rim, dark edge so it reads over any photo */
fun Modifier.photoPlate(m: ShopMetrics, shape: androidx.compose.ui.graphics.Shape): Modifier = this
    .background(PlateEdge, shape).padding(m.u * 5f)
    .background(Brush.verticalGradient(listOf(Color(0xFF1E57B8), Color(0xFF0D2C78))), shape).border(m.u * 6f, Color(0xFF56AEFF), shape)

private val PlateEdge = Color(0xFF07123A)

/** the message on top: one short line, and a smaller one under it */
@Composable
fun PhotoMessage(m: ShopMetrics, title: String, sub: String? = null, modifier: Modifier = Modifier, width: Float = 900f, color: Color = Color.White) {
    val u = m.u
    Column(
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        modifier = modifier.width(u * width).photoPlate(m, RoundedCornerShape(u * 52f)).padding(horizontal = u * 40f, vertical = u * 16f)
    ) {
        OutlinedText(title, fontSize = fitFont(title, u * 44f, u * (width - 100f)), color = color, maxLines = 1, tight = true, textAlign = TextAlign.Center)
        if (sub != null) OutlinedText(sub, fontSize = fitFont(sub, u * 32f, u * (width - 100f)), color = Color(0xFFCFE0FF), outline = null, maxLines = 1, tight = true, textAlign = TextAlign.Center)
    }
}

/** the row of tools at the bottom left */
@Composable
fun PhotoTools(m: ShopMetrics, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(m.u * 12f), modifier = modifier, content = content)

/** one round tool with its name on a plate; red with a gold ring = in use now */
@Composable
fun PhotoTool(m: ShopMetrics, label: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit, icon: @Composable (Dp) -> Unit) {
    val u = m.u
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier.size(u * 158f, u * 184f).alpha(if (enabled) 1f else 0.5f)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) { com.arsniper.audio.UiSound.click(); onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(u * 148f).background(PlateEdge, CircleShape).padding(u * 5f)
                .background(Brush.verticalGradient(if (selected) listOf(Color(0xFFFF6A5E), Color(0xFFCF1F26)) else listOf(Color(0xFF2F86EE), Color(0xFF0F3FA8))), CircleShape)
                .border(u * 8f, if (selected) Ds.Gold else Color(0xFF56AEFF), CircleShape)
        ) { icon(u * 82f) }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.BottomCenter).size(u * 158f, u * 54f).background(PlateEdge, RoundedCornerShape(u * 24f)).padding(u * 4f)
                .background(Color(0xFF12398F), RoundedCornerShape(u * 21f)).border(u * 4f, Color(0xFF56AEFF), RoundedCornerShape(u * 21f))
        ) { OutlinedText(label, fontSize = fitFont(label, u * 32f, u * 130f), maxLines = 1, tight = true) }
    }
}

/** the green button of these screens, in a blue ring */
@Composable
fun PhotoMainButton(m: ShopMetrics, text: String, width: Float, modifier: Modifier = Modifier, icon: GameIcon? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val u = m.u
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(u * width, u * 160f).alpha(if (enabled) 1f else 0.55f).photoPlate(m, CircleShape).padding(u * 13f)
            .background(Color(0xFF0B5A18), CircleShape).padding(bottom = u * 8f)
            .background(Brush.verticalGradient(listOf(Ds.GreenTop, Ds.GreenBottom)), CircleShape).border(u * 4f, Color(0xFFC2FF9E), CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) { com.arsniper.audio.UiSound.click(); onClick() }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 16f)) {
            if (icon != null) IconGlyph(icon, size = u * 66f)
            OutlinedText(text, fontSize = fitFont(text, u * 66f, u * (width - 90f - if (icon != null) 82f else 0f)), maxLines = 1, tight = true)
        }
    }
}

/** the square button on the right that matches the yellow back button on the left */
@Composable
fun PhotoSquare(m: ShopMetrics, selected: Boolean, modifier: Modifier = Modifier, color: PopColor = PopColor.Blue, onClick: () -> Unit, icon: @Composable (Dp) -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(52.dp).background(PlateEdge, shape).padding(2.dp)
            .background(if (selected) Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)) else Brush.verticalGradient(listOf(color.top, color.bottom)), shape)
            .border(1.5.dp, if (selected) Color(0xFFFFF3B0) else color.rim, shape)
            .clickable(remember { MutableInteractionSource() }, null) { com.arsniper.audio.UiSound.click(); onClick() }
    ) { icon(32.dp) }
}

@Composable
fun CameraToolIcon(size: Dp, retake: Boolean = false) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    val body = Path().apply {
        addRoundRect(RoundRect(Rect(w * 0.08f, w * 0.28f, w * 0.92f, w * 0.84f), CornerRadius(w * 0.12f)))
        addRoundRect(RoundRect(Rect(w * 0.32f, w * 0.14f, w * 0.68f, w * 0.4f), CornerRadius(w * 0.08f)))
    }
    drawPath(body, Ink, style = Stroke(w * 0.12f, join = StrokeJoin.Round))
    drawPath(body, Color.White)
    val c = Offset(w * 0.5f, w * 0.56f)
    if (!retake) {
        drawCircle(Ink, w * 0.2f, c)
        drawCircle(Color.White, w * 0.12f, c)
    } else {
        drawArc(Ink, -20f, 280f, false, Offset(c.x - w * 0.15f, c.y - w * 0.15f), Size(w * 0.3f, w * 0.3f), style = Stroke(w * 0.075f, cap = StrokeCap.Round))
        val tip = Path().apply { moveTo(w * 0.72f, w * 0.38f); lineTo(w * 0.74f, w * 0.58f); lineTo(w * 0.55f, w * 0.52f); close() }
        drawPath(tip, Ink)
    }
}

@Composable
fun ToolArt(@DrawableRes art: Int, size: Dp) = Image(painterResource(art), null, modifier = Modifier.size(size))

/** the game's own waiting ring (instead of the phone's): a gold comet around a target */
@Composable
fun GameSpinner(m: ShopMetrics, modifier: Modifier = Modifier, size: Float = 170f, @DrawableRes art: Int = com.arsniper.R.drawable.hi_target) {
    val turn by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "turn")
    Box(modifier.size(m.u * size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val s = w * 0.1f
            drawCircle(Color(0xE60B1B44), w / 2f)
            drawCircle(Color(0xFF050B1C), w / 2f - s * 0.8f, style = Stroke(s * 1.5f))
            for (i in 0 until 12) drawArc(
                Ds.Gold.copy(alpha = (i + 1) / 12f), turn + i * 20f, if (i == 11) 18f else 21f, false, Offset(s * 0.8f, s * 0.8f), Size(w - s * 1.6f, w - s * 1.6f),
                style = Stroke(s, cap = if (i == 11) StrokeCap.Round else StrokeCap.Butt)
            )
        }
        Image(painterResource(art), null, modifier = Modifier.size(m.u * size * 0.46f))
    }
}

/** a bright line that sweeps over the photo while it is scanned */
@Composable
fun ScanSweep() {
    val at by rememberInfiniteTransition(label = "scan").animateFloat(-0.1f, 1.1f, infiniteRepeatable(tween(1900, easing = LinearEasing), RepeatMode.Reverse), label = "at")
    Canvas(Modifier.fillMaxSize()) {
        val x = size.width * at
        val glow = size.width * 0.09f
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x883FC8FF), Color.Transparent), x - glow, x + glow), Offset(x - glow, 0f), Size(glow * 2, size.height))
        drawRect(Color(0xFFBFEFFF), Offset(x - size.height * 0.003f, 0f), Size(size.height * 0.006f, size.height))
    }
}

// drawn tool icons, white with the dark outline of the game's icons
private val Ink = Color(0xFF08153A)

@Composable
fun BrushToolIcon(size: Dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    fun part(grow: Float, body: Color, tip: Color) {
        drawLine(body, Offset(w * 0.82f, w * 0.18f), Offset(w * 0.48f, w * 0.52f), w * 0.17f + grow, StrokeCap.Round)
        val p = Path().apply {
            moveTo(w * 0.36f, w * 0.5f); quadraticTo(w * 0.56f, w * 0.5f, w * 0.52f, w * 0.68f)
            quadraticTo(w * 0.44f, w * 0.88f, w * 0.12f, w * 0.86f); quadraticTo(w * 0.24f, w * 0.78f, w * 0.2f, w * 0.64f); quadraticTo(w * 0.22f, w * 0.5f, w * 0.36f, w * 0.5f); close()
        }
        drawPath(p, tip)
        if (grow > 0f) drawPath(p, tip, style = Stroke(grow, join = StrokeJoin.Round))
    }
    part(w * 0.12f, Ink, Ink)
    part(0f, Color.White, Color(0xFFFFE3A0))
}

@Composable
fun EraserToolIcon(size: Dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    val all = Path().apply { moveTo(w * 0.12f, w * 0.62f); lineTo(w * 0.58f, w * 0.16f); lineTo(w * 0.88f, w * 0.46f); lineTo(w * 0.46f, w * 0.88f); lineTo(w * 0.36f, w * 0.88f); close() }
    val low = Path().apply { moveTo(w * 0.12f, w * 0.62f); lineTo(w * 0.32f, w * 0.42f); lineTo(w * 0.62f, w * 0.72f); lineTo(w * 0.46f, w * 0.88f); lineTo(w * 0.36f, w * 0.88f); close() }
    drawPath(all, Ink, style = Stroke(w * 0.13f, join = StrokeJoin.Round))
    drawPath(all, Color(0xFFFF7BA5))
    drawPath(low, Color.White)
}

@Composable
fun UndoToolIcon(size: Dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    fun DrawScope.part(c: Color, grow: Float) {
        val arc = Path().apply { moveTo(w * 0.34f, w * 0.34f); lineTo(w * 0.6f, w * 0.34f); cubicTo(w * 0.96f, w * 0.34f, w * 0.96f, w * 0.82f, w * 0.6f, w * 0.82f); lineTo(w * 0.34f, w * 0.82f) }
        drawPath(arc, c, style = Stroke(w * 0.13f + grow, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val head = Path().apply { moveTo(w * 0.1f, w * 0.34f); lineTo(w * 0.4f, w * 0.12f); lineTo(w * 0.4f, w * 0.56f); close() }
        drawPath(head, c)
        if (grow > 0f) drawPath(head, c, style = Stroke(grow, join = StrokeJoin.Round))
    }
    part(Ink, w * 0.12f)
    part(Color.White, 0f)
}

/** how wide the brush is: 0, 1, 2 */
@Composable
fun BrushSizeIcon(size: Dp, index: Int) = Canvas(Modifier.size(size)) {
    val r = this.size.width * (0.14f + 0.12f * index)
    drawCircle(Ink, r + this.size.width * 0.06f)
    drawCircle(Color.White, r)
}

@Composable
fun FlashToolIcon(size: Dp, on: Boolean) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    val p = Path().apply {
        moveTo(w * 0.6f, w * 0.06f); lineTo(w * 0.2f, w * 0.56f); lineTo(w * 0.46f, w * 0.56f)
        lineTo(w * 0.38f, w * 0.94f); lineTo(w * 0.82f, w * 0.4f); lineTo(w * 0.55f, w * 0.4f); close()
    }
    drawPath(p, Ink, style = Stroke(w * 0.13f, join = StrokeJoin.Round))
    drawPath(p, if (on) Ds.Gold else Color.White)
}
