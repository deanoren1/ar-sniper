package com.arsniper.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arsniper.R
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.shopMetrics
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.theme.GameType
import com.arsniper.ui.theme.LocalGameFont

/**
 * The popup family (ChatGPT mockup "VICTORY / DEFEAT / PAUSED", 31 Dec 2026): one navy panel with a bright blue rim, a winged title
 * crest that sticks out above it, and buttons of one shape. Everything that opens over a battle uses [CrestPopup];
 * questions and notices anywhere in the game use [GameDialog]. Sizes are in units of a 941-high screen.
 */
enum class Crest(@DrawableRes val art: Int, val aspect: Float, /** centre of the empty plate, as a part of the picture height */ val plate: Float, /** centre of the plate, as a part of the width */ val mid: Float = 0.5f) {
    Win(R.drawable.crest_win, 843f / 480f, 0.735f),
    Lose(R.drawable.crest_lose, 869f / 531f, 0.755f),
    Pause(R.drawable.crest_pause, 816f / 520f, 0.735f),
    Versus(R.drawable.crest_vs, 817f / 524f, 0.735f)
}

enum class PopColor(val top: Color, val bottom: Color, val rim: Color, val ledge: Color) {
    Green(Color(0xFF7BEB58), Color(0xFF1FA334), Color(0xFFC2FF9E), Color(0xFF0B5A18)),
    Blue(Color(0xFF55B9FF), Color(0xFF1668E8), Color(0xFFA6E0FF), Color(0xFF0A2A6B)),
    Red(Color(0xFFFF6A5E), Color(0xFFCF1F26), Color(0xFFFFB9A8), Color(0xFF6B0C12))
}

/** a dim layer over the battle that swallows touches, with the shop metrics of the whole screen and the display font */
@Composable
fun PopupLayer(modifier: Modifier = Modifier, dim: Color = Color(0xB3081028), content: @Composable (ShopMetrics) -> Unit) {
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = modifier.fillMaxSize().background(dim).then(with(com.arsniper.audio.UiSound) { Modifier.blockTaps() })
        ) { content(shopMetrics(maxWidth, maxHeight)) }
    }
}

/** a popup that is taller than the screen gets smaller as a whole, instead of squeezing its last row */
private fun Modifier.shrinkToFit(): Modifier = this.layout { child, c ->
    val p = child.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
    val room = c.maxHeight * 0.985f
    val k = if (c.hasBoundedHeight && p.height > room) room / p.height else 1f
    layout((p.width * k).toInt(), (p.height * k).toInt()) {
        p.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) }
    }
}

/** the panel with its title crest. [width] and [crestW] are in units; the content is a centred column */
@Composable
fun CrestPopup(m: ShopMetrics, crest: Crest, title: String, width: Float, modifier: Modifier = Modifier, crestW: Float = 520f, gap: Float = 20f, content: @Composable ColumnScope.() -> Unit) {
    val u = m.u
    val ch = crestW / crest.aspect
    val above = ch * 0.56f
    Box(modifier.shrinkToFit().width(u * width), contentAlignment = Alignment.TopCenter) {
        SystemPanel(m, Modifier.padding(top = u * above).fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * gap),
                modifier = Modifier.fillMaxWidth().padding(start = u * 34f, end = u * 34f, top = u * (ch - above + 14f), bottom = u * 32f), content = content
            )
        }
        Box(Modifier.size(u * crestW, u * ch)) {
            Image(painterResource(crest.art), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            Box(Modifier.padding(top = u * (ch * crest.plate - 50f)).fillMaxWidth().height(u * 100f), contentAlignment = Alignment.Center) {
                OutlinedText(title, fontSize = fitFont(title, u * (crestW * 0.15f), u * (crestW * 0.68f)), color = Ds.Gold, outlineWidth = 10f, maxLines = 1, tight = true)
            }
        }
    }
}

/** the button of the popups; [icon] or [art] before the label, [artAfter] after it */
@Composable
fun PopButton(
    m: ShopMetrics, text: String, color: PopColor, modifier: Modifier = Modifier, height: Float = 108f, icon: GameIcon? = null,
    @DrawableRes art: Int? = null, @DrawableRes artAfter: Int? = null, enabled: Boolean = true, onClick: () -> Unit
) {
    val u = m.u
    val h = u * height
    val shape = RoundedCornerShape(h * 0.32f)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(h).alpha(if (enabled) 1f else 0.5f).graphicsLayer { val k = if (pressed && enabled) 0.96f else 1f; scaleX = k; scaleY = k }
            .then(if (color == PopColor.Green && enabled) Modifier.softGlow(Color(0xFF35D65C), h * 0.32f) else Modifier)
            .background(color.ledge, shape).padding(bottom = h * 0.07f)
            .background(Brush.verticalGradient(listOf(color.top, color.bottom)), shape).border(u * 4f, color.rim, shape)
            .clickable(src, null, enabled = enabled) { com.arsniper.audio.UiSound.click(); onClick() }
    ) {
        val bw = maxWidth
        val ic = h * 0.5f
        val side = h * 0.62f
        val parts = (if (icon != null || art != null) 1 else 0) + (if (artAfter != null) 1 else 0)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) IconGlyph(icon, size = ic)
            if (art != null) Image(painterResource(art), null, modifier = Modifier.size(side))
            if (text.isNotEmpty()) {
                if (icon != null || art != null) Spacer(Modifier.width(h * 0.14f))
                OutlinedText(text, fontSize = fitFont(text, h * 0.46f, bw - h * 0.5f - side * 1.2f * parts), maxLines = 1, tight = true)
            }
            if (artAfter != null) { Spacer(Modifier.width(h * 0.12f)); Image(painterResource(artAfter), null, modifier = Modifier.size(side)) }
        }
    }
}

/** a reward tile: picture, number and (if there is room) a small label */
@Composable
fun RewardTile(m: ShopMetrics, @DrawableRes art: Int, value: String, label: String, modifier: Modifier = Modifier, height: Float = 168f, color: Color = Color.White) {
    val u = m.u
    SystemCard(m, modifier.height(u * height)) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val w = maxWidth - u * 24f
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(art), null, contentScale = ContentScale.Fit, modifier = Modifier.size(u * height * 0.5f))
                OutlinedText(value, fontSize = fitFont(value, u * height * 0.27f, w), color = color, maxLines = 1, tight = true)
                OutlinedText(label, fontSize = fitFont(label, u * 24f, w), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
            }
        }
    }
}

/** one, two or three stars, the middle one bigger; they pop in one after the other */
@Composable
fun BigStars(m: ShopMetrics, stars: Int, size: Float = 170f) {
    val pop = (0..2).map { i ->
        val a = remember { androidx.compose.animation.core.Animatable(0f) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(250L + 260L * i)
            a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 380f))
        }
        a
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(m.u * 6f)) {
        for (i in 0..2) {
            val s = m.u * (if (i == 1) size else size * 0.84f)
            Box(Modifier.size(s)) {
                Image(painterResource(R.drawable.hi_star_off), null, modifier = Modifier.fillMaxSize())
                if (i < stars) Image(painterResource(R.drawable.hi_star), null, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = pop[i].value; scaleY = pop[i].value })
            }
        }
    }
}

/** a question or a notice, the same everywhere: picture, title, text, and one or two buttons. [danger] = the confirm button is red */
@Composable
fun GameDialog(
    title: String, text: String?, confirm: String, onConfirm: () -> Unit, @DrawableRes art: Int = R.drawable.hi_shield, danger: Boolean = false,
    dismiss: String? = "CANCEL", onDismiss: () -> Unit = {}, cancelable: Boolean = true, enabled: Boolean = true,
    /** both buttons do something: an X that does nothing closes it (also the back key) */
    onClose: (() -> Unit)? = null, body: @Composable ColumnScope.(ShopMetrics) -> Unit = {}
) = Dialog(
    onDismissRequest = { if (cancelable) (onClose ?: onDismiss)() },
    properties = DialogProperties(dismissOnBackPress = cancelable, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
) { GameDialogCard(title, text, confirm, onConfirm, art, danger, dismiss, onDismiss, enabled, onClose, body) }

/** what is inside [GameDialog]; on its own for the screenshots */
@Composable
internal fun GameDialogCard(
    title: String, text: String?, confirm: String, onConfirm: () -> Unit, @DrawableRes art: Int, danger: Boolean, dismiss: String?, onDismiss: () -> Unit,
    enabled: Boolean = true, onClose: (() -> Unit)? = null, body: @Composable ColumnScope.(ShopMetrics) -> Unit = {}
) = PopupLayer(dim = Color(0x99050C26)) { m ->
    val u = m.u
    SystemPanel(m, Modifier.shrinkToFit().width(u * 1120f)) {
        Column(Modifier.fillMaxWidth().padding(u * 36f), verticalArrangement = Arrangement.spacedBy(u * 28f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 30f)) {
                Image(painterResource(art), null, contentScale = ContentScale.Fit, modifier = Modifier.size(u * 190f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(u * 14f)) {
                    BoxWithConstraints { OutlinedText(title, fontSize = fitFont(title, u * 62f, maxWidth), color = Ds.Gold, outlineWidth = 9f, maxLines = 1, tight = true) }
                    if (text != null) Column(Modifier.heightIn(max = u * 460f).verticalScroll(rememberScrollState())) {
                        CompositionLocalProvider(LocalGameFont provides GameType.Family) {
                            OutlinedText(text, fontSize = (u * 36f).tsp(), color = Color(0xFFE3ECFF), outline = null, textAlign = TextAlign.Start)
                        }
                    }
                    body(m)
                }
                if (onClose != null) PopButton(m, "", PopColor.Red, Modifier.width(u * 92f).align(Alignment.Top), 92f, icon = GameIcon.Close, onClick = onClose)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(u * 24f)) {
                if (dismiss != null) PopButton(m, dismiss, PopColor.Blue, Modifier.weight(1f), enabled = enabled, onClick = onDismiss)
                PopButton(m, confirm, if (danger) PopColor.Red else PopColor.Green, Modifier.weight(1f), enabled = enabled, onClick = onConfirm)
            }
        }
    }
}
