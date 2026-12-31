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
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.shopMetrics
import com.arsniper.ui.theme.LocalGameFont
import com.arsniper.ui.theme.GameType

/*
 * The screens that show the player's own photo full screen: the camera, the check after the capture and the panorama view.
 * The photo stays the hero: a slim blue rim with gold corners, one message pill on top, tools at the bottom.
 */

/** everything that lies over the photo; does not block touches between the buttons */
@Composable
fun PhotoOverlay(content: @Composable BoxScope.(ShopMetrics) -> Unit) {
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val m = shopMetrics(maxWidth, maxHeight)
            PhotoFrame(m)
            content(m)
        }
    }
}

/** the rim: navy outside, blue line, gold corners */
@Composable
private fun PhotoFrame(m: ShopMetrics) = Canvas(Modifier.fillMaxSize()) {
    val t = m.u.toPx() * 20f
    val r = m.u.toPx() * 54f
    val inner = RoundRect(Rect(t, t, size.width - t, size.height - t), CornerRadius(r))
    val ring = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(inner) }
    drawPath(ring, Brush.verticalGradient(listOf(Ds.CardTop, Ds.PanelBottom)))
    val line = m.u.toPx() * 7f
    drawRoundRect(Color(0xFF050B1C), Offset(t, t), Size(size.width - 2 * t, size.height - 2 * t), CornerRadius(r), style = Stroke(line * 2f))
    drawRoundRect(Ds.Border, Offset(t, t), Size(size.width - 2 * t, size.height - 2 * t), CornerRadius(r), style = Stroke(line))
    val arm = m.u.toPx() * 70f
    for (cx in 0..1) for (cy in 0..1) {
        val x = if (cx == 0) t else size.width - t
        val y = if (cy == 0) t else size.height - t
        val dx = if (cx == 0) 1f else -1f
        val dy = if (cy == 0) 1f else -1f
        val p = Path().apply {
            moveTo(x, y + dy * (r + arm)); lineTo(x, y + dy * r)
            quadraticTo(x, y, x + dx * r, y); lineTo(x + dx * (r + arm), y)
        }
        drawPath(p, Color(0xFF050B1C), style = Stroke(line * 2.8f, cap = StrokeCap.Round))
        drawPath(p, Ds.Gold, style = Stroke(line * 1.7f, cap = StrokeCap.Round))
    }
}

/** the message on top: one short line, and a smaller one under it */
@Composable
fun PhotoMessage(m: ShopMetrics, title: String, sub: String? = null, modifier: Modifier = Modifier, width: Float = 900f, color: Color = Color.White) {
    val u = m.u
    val shape = RoundedCornerShape(u * 40f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        modifier = modifier.width(u * width).background(Brush.verticalGradient(listOf(Ds.PanelTop.copy(alpha = 0.94f), Ds.PanelBottom.copy(alpha = 0.94f))), shape)
            .border(u * 5f, Ds.Border, shape).padding(horizontal = u * 36f, vertical = u * 16f)
    ) {
        OutlinedText(title, fontSize = fitFont(title, u * 44f, u * (width - 80f)), color = color, maxLines = 1, tight = true, textAlign = TextAlign.Center)
        if (sub != null) OutlinedText(sub, fontSize = fitFont(sub, u * 32f, u * (width - 80f)), color = Color(0xFFCFE0FF), outline = null, maxLines = 1, tight = true, textAlign = TextAlign.Center)
    }
}

/** the tray of tools at the bottom left */
@Composable
fun PhotoTools(m: ShopMetrics, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(m.u * 44f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(m.u * 14f),
        modifier = modifier.background(Brush.verticalGradient(listOf(Ds.PanelTop.copy(alpha = 0.94f), Ds.PanelBottom.copy(alpha = 0.94f))), shape)
            .border(m.u * 5f, Ds.Border, shape).padding(m.u * 16f),
        content = content
    )
}

/** one tool: a picture and its name; gold = in use now */
@Composable
fun PhotoTool(m: ShopMetrics, label: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit, icon: @Composable (Dp) -> Unit) {
    val u = m.u
    val shape = RoundedCornerShape(u * 30f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 4f, Alignment.CenterVertically),
        modifier = Modifier.size(u * 142f, u * 136f).alpha(if (enabled) 1f else 0.45f)
            .background(if (selected) Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)) else Brush.verticalGradient(listOf(Color(0xFF3E9BF5), Color(0xFF1558C8))), shape)
            .border(u * 4f, if (selected) Color(0xFFFFF3B0) else Color(0xFFA6E0FF), shape)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) { com.arsniper.audio.UiSound.click(); onClick() }
    ) {
        icon(u * 72f)
        OutlinedText(label, fontSize = fitFont(label, u * 32f, u * 128f), maxLines = 1, tight = true)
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
    part(0f, Color.White, Color(0xFFFF4B45))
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
