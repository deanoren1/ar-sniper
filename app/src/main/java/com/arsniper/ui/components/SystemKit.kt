package com.arsniper.ui.components

import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.shape.CircleShape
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
    /** an icon before the title, and a picture behind the screen (REWARDS, MESSAGES, DAILY QUESTS); null = the navy backdrop */
    @DrawableRes icon: Int? = null, @DrawableRes art: Int? = null,
    /** the green + after the counters; null = no + */
    onShop: (() -> Unit)? = null,
    overlay: @Composable BoxScope.(ShopMetrics) -> Unit = {},
    content: @Composable (ShopMetrics) -> Unit
) {
    CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
        Box(modifier.fillMaxSize()) {
            if (art == null) SystemBackdrop() else Image(painterResource(art), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            ShopSafeArea { m ->
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(m.u * 8f))
                    // back button and counters as they always were on the menu screens (Dean, 31 Dec): the yellow tile, plain coins and gems
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = m.gutter)) {
                        CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Family) {
                            GameIconButton(GameIcon.Back, onClick = onBack, style = com.arsniper.ui.theme.GameButtonStyle.Primary, size = 56.dp)
                        }
                        Spacer(Modifier.width(m.u * 26f))
                        SystemTitle(title, m.headerH, icon)
                        Spacer(Modifier.weight(1f))
                        CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Family) { CurrencyBar(coins, diamonds, onPlus = onShop) }
                    }
                    Spacer(Modifier.height(m.u * 10f))
                    Box(Modifier.fillMaxWidth().weight(1f).padding(start = m.gutter, end = m.gutter, bottom = m.gutter)) { content(m) }
                }
                overlay(m)
            }
        }
    }
}

/** the screen title (Dean's mockups, 31 Dec): big white letters; with an [icon] they sit on a navy plate that fades to the right */
@Composable
fun SystemTitle(title: String, hh: Dp, @DrawableRes icon: Int? = null) {
    val k = hh / 104f
    if (icon == null) {
        OutlinedText(title, fontSize = (k * 74f).tsp(), outlineWidth = 10f, maxLines = 1, tight = true)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), null, modifier = Modifier.size(k * 100f).graphicsLayer { translationX = k.toPx() * 14f }.zIndex(1f))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.height(k * 82f)
                .background(Brush.verticalGradient(listOf(Color(0xFF123A8C), Color(0xFF0A1F56))), RoundedCornerShape(topEnd = k * 40f, bottomEnd = k * 40f))
                .border(k * 3f, Color(0xFF061436), RoundedCornerShape(topEnd = k * 40f, bottomEnd = k * 40f))
                .padding(start = k * 34f, end = k * 46f)
        ) { OutlinedText(title, fontSize = (k * 62f).tsp(), outlineWidth = 9f, maxLines = 1, tight = true) }
    }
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
            .padding(horizontal = h * 0.16f)
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
        val ic = minOf(h * 0.62f, maxWidth * 0.26f)
        val tw = maxWidth - ic - h * 0.12f
        Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(icon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(ic),
            colorFilter = if (selected) androidx.compose.ui.graphics.ColorFilter.tint(Ds.DarkText) else null
        )
        Spacer(Modifier.width(h * 0.12f))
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
fun LabelBar(m: ShopMetrics, fraction: Float, label: String, gold: Boolean, modifier: Modifier, h: Dp = m.u * 74f, badge: @Composable (Dp) -> Unit) {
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
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(start = h * 1.0f, end = h * 0.3f), contentAlignment = Alignment.Center) {
            OutlinedText(label, fontSize = fitFont(label, h * 0.5f, maxWidth), maxLines = 1, tight = true)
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

/** the yellow action button of the mockups (VIEW ROAD, CLAIM on the road): dark letters or white ones on gold */
@Composable
fun GoldButton(m: ShopMetrics, text: String, width: Dp, height: Dp, modifier: Modifier = Modifier, dark: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(height * 0.46f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(width, height).softGlow(Ds.Gold, height * 0.46f)
            .background(Color(0xFF7A3B00), shape).padding(bottom = height * 0.08f)
            .background(Brush.verticalGradient(listOf(Ds.GoldTop, Color(0xFFFFB81F), Ds.GoldBottom)), shape)
            .border(m.u * 4f, Color(0xFFFFF0A8), shape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) {
        OutlinedText(
            text, fontSize = fitFont(text, height * 0.5f, width * 0.86f), color = if (dark) Color(0xFF2A1400) else Color.White,
            outline = if (dark) null else Color(0xFF5A2600), maxLines = 1, tight = true
        )
    }
}

/** the blue action button (GO, OPEN) */
@Composable
fun BlueButton(m: ShopMetrics, text: String, width: Dp, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(height * 0.42f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(width, height).background(Color(0xFF0A2A6B), shape).padding(bottom = height * 0.08f)
            .background(Brush.verticalGradient(listOf(Color(0xFF5CC0FF), Color(0xFF1668E8))), shape)
            .border(m.u * 3f, Color(0xFFA6E0FF), shape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) { OutlinedText(text, fontSize = fitFont(text, height * 0.52f, width * 0.86f), maxLines = 1, tight = true) }
}

/** the red "!" that says something waits here */
@Composable
fun AlertDot(size: Dp, modifier: Modifier = Modifier, text: String = "!") {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).background(Color(0xFF3A0008), CircleShape).padding(size * 0.03f).background(Color.White, CircleShape).padding(size * 0.07f)
            .background(Brush.verticalGradient(listOf(Color(0xFFFF5A5A), Color(0xFFD3101E))), CircleShape)
    ) { OutlinedText(text, fontSize = (size * 0.6f).tsp(), outline = null, maxLines = 1, tight = true) }
}

/** a round green check */
@Composable
fun CheckDot(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.width / 2f
        drawCircle(Color(0xFF06331A), r)
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF4CE070), Color(0xFF15A336))), r * 0.88f)
        val p = Path().apply { moveTo(r * 0.58f, r * 1.02f); lineTo(r * 0.88f, r * 1.32f); lineTo(r * 1.42f, r * 0.7f) }
        drawPath(p, Color.White, style = Stroke(width = r * 0.24f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** a bar with its text in the middle: green for quests, gold for goals */
@Composable
fun MiniBar(m: ShopMetrics, fraction: Float, label: String, height: Dp, modifier: Modifier = Modifier, gold: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Box(modifier.height(height).clip(shape).background(Color(0xFF071233)).border(m.u * 3f, Color(0xFF0A1B4A), shape), contentAlignment = Alignment.CenterStart) {
        if (fraction > 0f) Box(Modifier.fillMaxSize().padding(m.u * 5f).clip(shape)) { Box(
            Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                .background(Brush.verticalGradient(if (gold) listOf(Ds.GoldTop, Ds.GoldBottom) else listOf(Ds.GreenTop, Ds.GreenBottom)), RoundedCornerShape(topEnd = m.u * 8f, bottomEnd = m.u * 8f))
        ) }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { OutlinedText(label, fontSize = (height * 0.62f).tsp(), maxLines = 1, tight = true) }
    }
}

/** a small choice pill (sub tabs): gold with dark letters when chosen */
@Composable
fun SmallTab(m: ShopMetrics, text: String, selected: Boolean, modifier: Modifier, height: Dp = m.u * 70f, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    androidx.compose.foundation.layout.BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(height)
            .background(if (selected) Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)) else Brush.verticalGradient(listOf(Color(0xFF1B3A7C), Color(0xFF0E1F4C))), shape)
            .border(m.u * 4f, if (selected) Color(0xFFFFF3B0) else Ds.Border, shape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) {
        OutlinedText(
            text, fontSize = fitFont(text, height * 0.46f, maxWidth - height * 0.5f), color = if (selected) Ds.DarkText else Color.White,
            outline = if (selected) null else Color(0xFF0A1230), maxLines = 1, tight = true
        )
    }
}
