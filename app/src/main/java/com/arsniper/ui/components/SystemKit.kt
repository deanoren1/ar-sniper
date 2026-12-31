package com.arsniper.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.ShopSafeArea
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp

/**
 * SnapBoo design system (agreed with Dean, 31 Dec 2026; docs/DESIGN_SYSTEM.md).
 * System screens (PROFILE, GOALS, SETTINGS...) are navy with gold, shop screens are purple; header, shapes and font
 * (Lilita One) are the same on both. Green = a positive action, gold = progress and the selected thing.
 * One border per component; only the selected tab and a green action may glow.
 * Every size is in design units of a 941-unit-high screen (ShopMetrics.u), so it fits every phone.
 */
object Ds {
    val BgTop = Color(0xFF102D67)
    val BgBottom = Color(0xFF071A42)
    val PanelTop = Color(0xFF142B5B)
    val PanelBottom = Color(0xFF0B1B44)
    val Well = Color(0xFF0A1738)
    val CardTop = Color(0xFF1D3C7C)
    val CardBottom = Color(0xFF10234C)
    val Border = Color(0xFF398DEB)
    val Gold = Color(0xFFFFC52E)
    val GoldTop = Color(0xFFFFE45A)
    val GoldBottom = Color(0xFFF59300)
    val GreenTop = Color(0xFF7BEB58)
    val GreenBottom = Color(0xFF1FA334)
    val Purple = Color(0xFF8739F5)
    val Muted = Color(0xFFAFC4E9)
    val Disabled = Color(0xFF3A4F80)
    val DarkText = Color(0xFF101C38)
}

/** a system screen: navy background, the shared header (back, title pill, currency pills) and the content under it */
@Composable
fun SystemScreen(
    title: String, coins: Int, diamonds: Int, onBack: () -> Unit, modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.(ShopMetrics) -> Unit = {},
    content: @Composable (ShopMetrics) -> Unit
) {
    CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
        Box(modifier.fillMaxSize()) {
            SystemBackdrop()
            ShopSafeArea { m ->
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(m.u * 14f))
                    // back button and counters as they always were on the menu screens (Dean, 31 Dec): the yellow tile, plain coins and gems
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = m.gutter)) {
                        CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Family) {
                            GameIconButton(GameIcon.Back, onClick = onBack, style = com.arsniper.ui.theme.GameButtonStyle.Primary, size = 56.dp)
                        }
                        Spacer(Modifier.width(m.u * 26f))
                        SystemTitle(title, m.headerH)
                        Spacer(Modifier.weight(1f))
                        CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Family) { CurrencyBar(coins, diamonds) }
                    }
                    Spacer(Modifier.height(m.u * 20f))
                    Box(Modifier.fillMaxWidth().weight(1f).padding(start = m.gutter, end = m.gutter, bottom = m.gutter)) { content(m) }
                }
                overlay(m)
            }
        }
    }
}

/** the title pill: the shape of the ARMORY title, navy with a gold rim and gold letters */
@Composable
fun SystemTitle(title: String, hh: Dp) {
    val k = hh / 104f
    val shape = RoundedCornerShape(k * 40f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.height(hh * 0.78f)
            .background(Brush.verticalGradient(listOf(Color(0xFF17326F), Color(0xFF0A1840))), shape)
            .border(k * 4f, Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)), shape)
            .padding(horizontal = k * 52f)
    ) { OutlinedText(title, fontSize = (k * 52f).tsp(), color = Ds.Gold, maxLines = 1, tight = true) }
}

/** navy gradient with one light line under the header */
@Composable
fun SystemBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Ds.BgTop, Ds.BgBottom)))
        drawRect(Brush.radialGradient(listOf(Color(0x552E7BE8), Color.Transparent), center = Offset(size.width * 0.62f, size.height * 0.45f), radius = size.width * 0.55f))
        val h = size.height
        val w = size.width
        val line = Path().apply {
            moveTo(0f, h * 0.168f); lineTo(w * 0.31f, h * 0.168f); lineTo(w * 0.335f, h * 0.13f)
            lineTo(w * 0.655f, h * 0.13f); lineTo(w * 0.68f, h * 0.168f); lineTo(w, h * 0.168f)
        }
        val above = Path().apply { addPath(line); lineTo(w, 0f); lineTo(0f, 0f); close() }
        drawPath(above, Color(0x55040F33))
        drawPath(line, Color(0xFF3FB4FF), style = Stroke(width = h * 0.0028f, pathEffect = PathEffect.cornerPathEffect(h * 0.02f)))
    }
}

/** main panel: navy, one border */
@Composable
fun SystemPanel(m: ShopMetrics, modifier: Modifier = Modifier, gold: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(m.u * 46f)
    Box(
        modifier.background(Brush.verticalGradient(listOf(Ds.PanelTop, Ds.PanelBottom)), shape)
            .border(m.u * 6f, if (gold) Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)) else Brush.verticalGradient(listOf(Color(0xFF5BB0FF), Color(0xFF2B6FD0))), shape),
        content = content
    )
}

/** a card inside a panel; [selected] turns its border gold */
@Composable
fun SystemCard(m: ShopMetrics, modifier: Modifier = Modifier, selected: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(m.u * 30f)
    Box(
        modifier.background(Brush.verticalGradient(listOf(Ds.CardTop, Ds.CardBottom)), shape)
            .border(m.u * (if (selected) 6f else 4f), if (selected) Ds.Gold else Ds.Border, shape),
        content = content
    )
}

/** a tab pill: gold with dark letters when selected (the only tab that glows), navy with a blue rim otherwise */
@Composable
fun SystemTab(m: ShopMetrics, text: String, @DrawableRes icon: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val h = m.u * 92f
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        modifier = modifier.height(h)
            .then(if (selected) Modifier.softGlow(Ds.Gold, h / 2f) else Modifier)
            .background(
                if (selected) Brush.verticalGradient(listOf(Ds.GoldTop, Color(0xFFFFB31A), Ds.GoldBottom))
                else Brush.verticalGradient(listOf(Color(0xFF1B3A7C), Color(0xFF0E1F4C))), shape
            )
            .border(m.u * 4f, if (selected) Color(0xFFFFF3B0) else Ds.Border, shape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .padding(horizontal = h * 0.3f)
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
        val tw = maxWidth - h * 0.78f
        Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(h * 0.62f))
        Spacer(Modifier.width(h * 0.16f))
        OutlinedText(
            text, fontSize = fitFont(text, h * 0.44f, tw), color = if (selected) Ds.DarkText else Color.White,
            outline = if (selected) null else Color(0xFF0A1230), maxLines = 1, tight = true
        )
        }
        }
    }
}

/** the green action button; [text] is fitted to the width */
@Composable
fun GreenButton(m: ShopMetrics, text: String, width: Dp, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(height * 0.42f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(width, height).softGlow(Color(0xFF35D65C), height * 0.42f)
            .background(Color(0xFF0B5A18), shape).padding(bottom = height * 0.08f)
            .background(Brush.verticalGradient(listOf(Ds.GreenTop, Ds.GreenBottom)), shape)
            .border(m.u * 3f, Color(0xFF0B5A18), shape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) { OutlinedText(text, fontSize = fitFont(text, height * 0.56f, width * 0.86f), maxLines = 1, tight = true) }
}

/** progress bar with its label inside: gold for trophies, green for XP. [badge] sits on the left end */
@Composable
fun LabelBar(m: ShopMetrics, fraction: Float, label: String, gold: Boolean, modifier: Modifier, badge: @Composable (Dp) -> Unit) {
    val h = m.u * 74f
    val shape = RoundedCornerShape(50)
    Box(modifier.height(h).clip(shape).background(Ds.Well).border(m.u * 4f, Ds.Border, shape)) {
        Row(Modifier.fillMaxSize().padding(m.u * 7f)) {
            Spacer(Modifier.width(h * 0.9f))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(topEnd = m.u * 14f, bottomEnd = m.u * 14f))
                        .background(Brush.verticalGradient(if (gold) listOf(Ds.GoldTop, Ds.GoldBottom) else listOf(Ds.GreenTop, Ds.GreenBottom)))
                )
            }
        }
        Box(Modifier.fillMaxHeight().width(h * 1.0f), contentAlignment = Alignment.Center) { badge(h * 0.72f) }
        Box(Modifier.fillMaxSize().padding(start = h * 1.0f, end = h * 0.3f), contentAlignment = Alignment.Center) {
            OutlinedText(label, fontSize = (h * 0.46f).tsp(), maxLines = 1, tight = true)
        }
    }
}

/** the soft halo allowed on the selected tab and on green actions */
fun Modifier.softGlow(color: Color, corner: Dp): Modifier = drawBehind {
    val c = corner.toPx()
    for (i in 14 downTo 1) {
        val e = i * 0.6f * 1.dp.toPx()
        drawRoundRect(color.copy(alpha = 0.022f), Offset(-e, -e), Size(size.width + 2 * e, size.height + 2 * e), CornerRadius(c + e))
    }
}

/** a sideways list melts into the panel at its right edge instead of being cut ([on] = there is more to scroll) */
fun Modifier.fadeRight(width: Dp, on: () -> Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (on()) drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - width.toPx(), endX = size.width),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
        )
    }
