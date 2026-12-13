package com.arsniper.ui.shop

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.arsniper.R
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.OutlinedText
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.ui.theme.GameType

/**
 * Dean's glowing panel frame (shop_frame) stretched to any size without stretching its corners:
 * the 4 corners stay as drawn, the edges and the middle stretch (9-slice).
 * @param corner how big a corner is drawn on screen
 */
@Composable
fun GlowFrame(modifier: Modifier, corner: Dp, @DrawableRes res: Int = R.drawable.shop_frame, alpha: Float = 1f, srcFrac: Float = 0.12f) {
    val bmp: ImageBitmap = ImageBitmap.imageResource(res)
    Canvas(modifier) {
        val s = (minOf(bmp.width, bmp.height) * srcFrac).toInt() // source corner (frame rounding + border)
        val c = corner.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
        val xs = intArrayOf(0, s, bmp.width - s, bmp.width)
        val ys = intArrayOf(0, s, bmp.height - s, bmp.height)
        val xd = intArrayOf(0, c.roundToInt(), (size.width - c).roundToInt(), size.width.roundToInt())
        val yd = intArrayOf(0, c.roundToInt(), (size.height - c).roundToInt(), size.height.roundToInt())
        for (i in 0..2) for (j in 0..2) {
            val dw = xd[i + 1] - xd[i]
            val dh = yd[j + 1] - yd[j]
            if (dw <= 0 || dh <= 0) continue
            drawImage(
                bmp,
                srcOffset = IntOffset(xs[i], ys[j]), srcSize = IntSize(xs[i + 1] - xs[i], ys[j + 1] - ys[j]),
                dstOffset = IntOffset(xd[i], yd[j]), dstSize = IntSize(dw, dh),
                alpha = alpha, filterQuality = FilterQuality.High
            )
        }
    }
}

/** one currency pill of the top bar (as in the shop designs): icon, amount, green + */
@Composable
fun CurrencyPill(icon: @Composable (Modifier) -> Unit, value: Int, unit: Dp, modifier: Modifier, onPlus: (() -> Unit)?) {
    val shape = RoundedCornerShape(unit * 33f)
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF1C1650), Color(0xFF0A0828))), shape)
            .border(unit * 3f, Brush.verticalGradient(listOf(Color(0xFF6A58E0), Color(0xFF2E2390))), shape)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(start = unit * 6f, end = unit * 6f)) {
            icon(Modifier.size(unit * 58f))
            Spacer(Modifier.width(unit * 8f))
            OutlinedText(
                String.format(java.util.Locale.US, "%,d", value), fontSize = (unit * 40f).tsp(), maxLines = 1, tight = true,
                modifier = Modifier.weight(1f)
            )
            Image(
                painterResource(R.drawable.ui_btn_plus_green), null,
                modifier = Modifier.size(unit * 54f).then(
                    if (onPlus != null) Modifier.clickable(MutableInteractionSource(), null, onClick = onPlus) else Modifier
                )
            )
        }
    }
}

/** the cyan "AI" chip icon of the AI credits */
@Composable
fun AiChip(unit: Dp, modifier: Modifier) {
    Box(modifier.padding(unit * 6f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(unit * 46f)) {
            val c = Color(0xFF2FE6FF)
            val pin = size.width * 0.1f
            for (k in 0..2) {
                val p = size.width * (0.28f + k * 0.22f)
                drawLine(c, androidx.compose.ui.geometry.Offset(p, 0f), androidx.compose.ui.geometry.Offset(p, pin), strokeWidth = size.width * 0.06f)
                drawLine(c, androidx.compose.ui.geometry.Offset(p, size.height - pin), androidx.compose.ui.geometry.Offset(p, size.height), strokeWidth = size.width * 0.06f)
                drawLine(c, androidx.compose.ui.geometry.Offset(0f, p), androidx.compose.ui.geometry.Offset(pin, p), strokeWidth = size.width * 0.06f)
                drawLine(c, androidx.compose.ui.geometry.Offset(size.width - pin, p), androidx.compose.ui.geometry.Offset(size.width, p), strokeWidth = size.width * 0.06f)
            }
            drawRoundRect(
                c, topLeft = androidx.compose.ui.geometry.Offset(pin, pin),
                size = androidx.compose.ui.geometry.Size(size.width - pin * 2, size.height - pin * 2),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.12f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.width * 0.07f)
            )
        }
        OutlinedText("AI", fontSize = (unit * 20f).tsp(), color = Color(0xFF2FE6FF))
    }
}

/** big green button with an optional price segment on the right (UPGRADE ⟶ 3,500, BUY ⟶ 1,200) */
@Composable
fun GreenActionButton(
    text: String, unit: Dp, modifier: Modifier, price: String? = null, @DrawableRes priceIcon: Int = R.drawable.ui_icon_coin,
    arrow: Boolean = false, enabled: Boolean = true, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(unit * 26f)
    val top = if (enabled) Color(0xFF8BF552) else Color(0xFF6E7A8C)
    val bottom = if (enabled) Color(0xFF1E9E2E) else Color(0xFF3A4252)
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(top, bottom)), shape)
            .border(unit * 3f, if (enabled) Color(0xFF0B5A18) else Color(0xFF262C38), shape)
            .then(if (enabled) Modifier.clickable(MutableInteractionSource(), null, onClick = onClick) else Modifier)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = unit * 14f)) {
            if (arrow) OutlinedText("⬆", fontSize = (unit * 44f).tsp(), color = Color(0xFFFFC21E), modifier = Modifier.padding(end = unit * 8f))
            Box(Modifier.weight(1f), contentAlignment = if (price != null) Alignment.CenterStart else Alignment.Center) {
                OutlinedText(text, fontSize = (unit * 40f).tsp())
            }
            if (price != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxHeight().padding(vertical = unit * 10f)
                        .background(Color(0x55004010), RoundedCornerShape(unit * 20f))
                        .padding(horizontal = unit * 12f)
                ) {
                    Image(painterResource(priceIcon), null, modifier = Modifier.size(unit * 40f))
                    Spacer(Modifier.width(unit * 6f))
                    OutlinedText(price, fontSize = (unit * 32f).tsp())
                }
            }
        }
    }
}

/** text size from a Dp, ignoring the phone's font-scale setting (a scaled-up font would overflow the fixed art) */
@Composable
fun Dp.tsp(): TextUnit = with(LocalDensity.current) { this@tsp.toSp() }

/**
 * The largest font (up to [max]) at which [text] fits on ONE line in [width].
 * Measured with the screen's real font (LocalGameFont) and the outline stroke, not estimated:
 * the old 0.56 em/char guess was too small for Oxanium capitals, so "ASSAULT RIFLE" / "FROST CANNON" wrapped.
 * [em] is kept only so older call sites compile; it is ignored.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun fitFont(text: String, max: Dp, width: Dp, em: Float = 0.56f): TextUnit {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val maxSp = max.tsp()
    val family = com.arsniper.ui.theme.LocalGameFont.current
    val textW = remember(text, maxSp, density, family) {
        measurer.measure(
            text,
            TextStyle(fontFamily = family, fontWeight = GameType.Heavy, fontSize = maxSp),
            maxLines = 1, softWrap = false
        ).size.width
    }
    val avail = with(density) { width.toPx() } - 8f // outline stroke on both ends
    if (textW <= 0 || avail <= 0f) return maxSp
    return if (textW <= avail) maxSp else (maxSp.value * (avail / textW) * 0.97f).sp
}

/**
 * The safe content area of SHOP / ARMORY. The background is drawn full-bleed by the caller; this keeps the content
 * out of the camera hole without ADDING the gutter on top of it (the screens pad m.gutter themselves): each side gets
 * max(cutout, gutter). Before, the hole side got cutout + gutter (≈100 px on the A54) against ≈25 px on the other side.
 * System bars are hidden (immersive, MainActivity), so they take nothing from the content.
 */
@Composable
fun ShopSafeArea(content: @Composable BoxScope.(ShopMetrics) -> Unit) {
    val d = LocalDensity.current
    val ld = LocalLayoutDirection.current
    val cut = WindowInsets.displayCutout
    val l = with(d) { cut.getLeft(d, ld).toDp() }
    val r = with(d) { cut.getRight(d, ld).toDp() }
    val t = with(d) { cut.getTop(d).toDp() }
    val b = with(d) { cut.getBottom(d).toDp() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val g = shopMetrics(maxWidth - l - r, maxHeight - t - b).gutter
        val zero = 0.dp
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(
                start = maxOf(l - g, zero), end = maxOf(r - g, zero),
                top = t, bottom = maxOf(b - g, zero)
            )
        ) {
            content(shopMetrics(maxWidth, maxHeight))
        }
    }
}

/*
 * ───────────── Responsive layout system shared by SHOP and ARMORY ─────────────
 * Nothing is placed at fixed screen coordinates. Every screen is split by percentages of the real usable area
 * (inside the camera cutout / rounded corners), and every card and panel computes its own local unit from the size
 * it actually received, so its art, text and buttons scale with the container instead of with the screen:
 *
 *   header      11% of the height: back, logo, title, currencies (identical on both screens)
 *   body        the rest, split in columns by weight (Armory 16.5 / 51.5 / 30.5, Shop 19 / 78) with equal gutters
 *   cards       sized from their grid area (3 columns x 2 rows, equal gaps), aspect ratio kept within a range
 *
 * The reference screenshots are 1672x941; "design units" below mean pixels of those references.
 */
class ShopMetrics(
    /** usable width and height */
    val w: Dp, val h: Dp,
    /** one design unit of the 1672x941 references at this screen size (for strokes and the header) */
    val u: Dp,
    /** header height (11% of the height) */
    val headerH: Dp,
    /** the one spacing step: outer margins and the gutters between columns */
    val gutter: Dp,
    /** half step: gaps between sidebar buttons */
    val small: Dp
) {
    /** the left menu sits almost against the left edge (Dean), 15% wide, the same on SHOP and ARMORY */
    val menuX: Dp get() = w * 0.009f
    val menuW: Dp get() = w * 0.15f
    /** the gap between the menu and the main area */
    val colGap: Dp get() = w * 0.012f
}

fun shopMetrics(w: Dp, h: Dp): ShopMetrics {
    // the height decides on every phone from 16:10 to 21:9; only squarer screens are limited by the width
    val u = minOf(h / 941f, w / 1505f)
    val gutter = maxOf(w * 0.0095f, u * 12f)
    return ShopMetrics(w, h, u, h * 0.11f, gutter, gutter * 0.6f)
}

/** cells of a cols x rows grid that fills [aw] x [ah] with equal horizontal and vertical [gap]s;
 *  the card aspect (width / height) stays within [minAspect]..[maxAspect], and the grid is centred in what is left */
class GridCells(val cw: Dp, val ch: Dp, val gap: Dp, val x0: Dp, val y0: Dp) {
    fun x(col: Int): Dp = x0 + (cw + gap) * col
    fun y(row: Int): Dp = y0 + (ch + gap) * row
}

fun gridCells(aw: Dp, ah: Dp, cols: Int, rows: Int, gap: Dp, minAspect: Float, maxAspect: Float): GridCells {
    var cw = (aw - gap * (cols - 1)) / cols
    var ch = (ah - gap * (rows - 1)) / rows
    val a = cw / ch
    if (a > maxAspect) cw = ch * maxAspect else if (a < minAspect) ch = cw / minAspect
    val x0 = (aw - cw * cols - gap * (cols - 1)) / 2f
    val y0 = (ah - ch * rows - gap * (rows - 1)) / 2f
    return GridCells(cw, ch, gap, x0, y0)
}

/**
 * The top bar of SHOP and ARMORY: back, logo, the screen's title, the three currencies.
 * Back, logo and currencies sit at exactly the same place and size on both screens.
 */
@Composable
fun ShopHeader(
    m: ShopMetrics, onBack: () -> Unit, coins: Int, diamonds: Int, ai: Int,
    onCoins: (() -> Unit)?, onDiamonds: (() -> Unit)?, onAi: (() -> Unit)?,
    titleAlignment: Alignment = Alignment.Center,
    /** the AI-credits pill: only in the money shop (Dean), not in ARMORY */
    showAi: Boolean = true,
    /** where the title starts, measured from the safe area's left edge (null = [titleAlignment] decides) */
    titleStart: Dp? = null,
    title: @Composable (titleH: Dp) -> Unit
) {
    val hh = m.headerH
    // the bar's own unit: 104 design units tall, but never so big that its row is wider than the screen
    val fixedW = 112f + 232f + 214f + 196f + 3f * 14f + 22f // back, pills, gaps (design units); no logo here (Dean)
    val bu = minOf(hh / 104f, (m.w - m.gutter * 2f) / (fixedW + 300f)) // keep ≥300 units for the title
    val pillH = bu * 66f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(hh).padding(horizontal = m.gutter)
    ) {
        ShopBackButton(bu, onBack)
        Spacer(Modifier.width(bu * 22f))
        if (titleStart != null) {
            val pad = maxOf(0.dp, titleStart - m.gutter - bu * (112f + 22f))
            Box(Modifier.weight(1f).fillMaxHeight().padding(start = pad), contentAlignment = Alignment.CenterStart) { title(hh) }
        } else {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = titleAlignment) { title(hh) }
        }
        Spacer(Modifier.width(bu * 14f))
        CurrencyPill({ Image(painterResource(R.drawable.ui_icon_coin), null, modifier = it) }, coins, pillH / 66f, Modifier.size(bu * 232f, pillH), onCoins)
        Spacer(Modifier.width(bu * 14f))
        CurrencyPill({ Image(painterResource(R.drawable.ui_icon_gem), null, modifier = it) }, diamonds, pillH / 66f, Modifier.size(bu * 214f, pillH), onDiamonds)
        if (showAi) {
            Spacer(Modifier.width(bu * 14f))
            CurrencyPill({ AiChip(pillH / 66f, it) }, ai, pillH / 66f, Modifier.size(bu * 196f, pillH), onAi)
        }
    }
}

/** the reference's back button: a blue rounded tile with a thick white arrow (both SHOP and ARMORY) */
@Composable
fun ShopBackButton(bu: Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(bu * 20f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(bu * 112f, bu * 70f)
            .background(Brush.verticalGradient(listOf(Color(0xFF5BC0FF), Color(0xFF1E6BEB), Color(0xFF1450C8))), shape)
            .border(bu * 4f, Color(0xFF0A2A78), shape)
            .padding(bu * 4f)
            .border(bu * 2f, Color(0x99BFE6FF), RoundedCornerShape(bu * 16f))
            .clickable(MutableInteractionSource(), null, onClick = onClick)
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(bu * 64f, bu * 44f)) {
            val w = size.width
            val h = size.height
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.02f, h * 0.5f)
                lineTo(w * 0.42f, h * 0.02f)
                lineTo(w * 0.42f, h * 0.3f)
                lineTo(w * 0.98f, h * 0.3f)
                lineTo(w * 0.98f, h * 0.7f)
                lineTo(w * 0.42f, h * 0.7f)
                lineTo(w * 0.42f, h * 0.98f)
                close()
            }
            drawPath(path, Color(0xFF0A2A78), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.09f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawPath(path, Color.White)
        }
    }
}

/** one button of the left sidebar: its on/off art, and what it does */
/**
 * The SnapBoo monster in the bottom-left corner. Each screen has its own art and composition, measured on its approved
 * reference (1672x941; fractions of the screen height). ARMORY now uses the same chest art as SHOP (Dean); SHOP is 38%
 * tall (10% over the reference); SHOP = the monster in the chest
 * with the purple box and bullets (arm_mascot), 34.5% tall, 2.8% above the bottom edge. Drawn on the full-bleed
 * background layer, under the UI, so it sits in the scene like in the references.
 */
@Composable
fun BoxScope.ScreenMascot(armory: Boolean) {
    BoxWithConstraints(Modifier.matchParentSize()) {
        val h = maxHeight
        // both screens now use the monster in the chest with the crate and the bullets (Dean: the narrow one lacked them)
        // never under the panels: on squarer screens they start earlier, so the mascot may be smaller there
        val roomW = maxWidth * (0.009f + 0.15f + 0.012f) - h * 0.009f - h * 0.012f
        if (armory) {
            val mh = minOf(h * 0.345f, roomW / (291f / 311f))
            Image(
                painterResource(R.drawable.arm_mascot), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = h * 0.009f, bottom = h * 0.02f)
                    .size(mh * (291f / 311f), mh)
            )
        } else {
            // 10% taller than the reference measurement (Dean)
            val mh = minOf(h * 0.38f, roomW / (291f / 311f))
            Image(
                painterResource(R.drawable.arm_mascot), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = h * 0.009f, bottom = h * 0.028f)
                    .size(mh * (291f / 311f), mh)
            )
        }
    }
}

/** a soft neon glow just outside a shape's rim (stacked translucent strokes; works on every Android version) */
fun Modifier.neonGlow(shape: androidx.compose.ui.graphics.Shape, color: Color, width: Dp): Modifier = this.drawBehind {
    val o = shape.createOutline(size, layoutDirection, this)
    val w = width.toPx()
    for (i in 1..5) {
        drawOutline(o, color.copy(alpha = 0.30f * (6 - i) / 5f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * i * 1.7f))
    }
}

/** the purple neon rim of the reference (cards, the GUNS bar, the big frame): a light violet edge with a purple glow */
fun Modifier.purpleNeon(shape: androidx.compose.ui.graphics.Shape, unit: Dp): Modifier = this
    .neonGlow(shape, Color(0xFFB06CFF), unit * 3f)
    .border(unit * 3.5f, Brush.verticalGradient(listOf(Color(0xFFE6C8FF), Color(0xFFA070FF), Color(0xFF7A4CFF))), shape)

/** every label of the SHOP and ARMORY menus: the menu text size is fitted to all of them, so it is one size on both */
private val MenuLabels = listOf("GUNS", "HEAVY", "SPECIAL", "SKINS", "ABILITIES", "SHOP", "COINS", "DIAMONDS", "AI CREDITS", "BUNDLES")

/** one entry of the left menu of SHOP / ARMORY */
class MenuTab(val label: String, val icon: @Composable (Modifier) -> Unit, val selected: Boolean, val onClick: () -> Unit)

/**
 * The left menu of SHOP and ARMORY, one component for both (Dean: one language): every tab is the same drawn button
 * (dark navy, blue rim, icon, white label); the selected one is the same button in yellow with an arrow tip and a dark
 * label. Both screens give the menu the same column width, so the buttons are the same size and place on both.
 * The mascot is not part of the menu: each screen draws its own (ScreenMascot).
 */
@Composable
fun ShopSideMenu(m: ShopMetrics, tabs: List<MenuTab>, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val gap = m.small
        // the reference's tab is about 3.4 times as wide as it is tall; the menu never reaches the mascot below it
        val tabH = minOf(maxWidth / 3.4f, (maxHeight * 0.55f - gap * (tabs.size - 1)) / tabs.size)
        val tip = tabH * 0.24f
        val colW = maxWidth // read here: the column's scope cannot reach the outer constraints implicitly
        // one label size for every menu button of BOTH screens: the longest label of either screen decides
        val labelW = colW - tip - tabH * 0.98f
        var labelSize = tabH.value * 0.42f
        for (l in MenuLabels) labelSize = minOf(labelSize, fitFont(l, tabH * 0.42f, labelW).value)
        val labelSp = labelSize.sp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (t in tabs) {
                val on = t.selected
                val shape = TabShape(if (on) tip else 0.dp, tabH * 0.24f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.width(if (on) colW else colW - tip).height(tabH)
                        // neon glow around the rim, as in the reference (orange on the selected tab, blue on the others)
                        .neonGlow(shape, if (on) Color(0xFFFFA21A) else Color(0xFF6E7BFF), tabH * 0.05f)
                        .background(
                            if (on) Brush.verticalGradient(listOf(Color(0xFFFFE45A), Color(0xFFFFB31A), Color(0xFFF59300)))
                            else Brush.verticalGradient(listOf(Color(0xFF2E2F9A), Color(0xFF1C1A6C), Color(0xFF15124E))),
                            shape
                        )
                        .border(
                            tabH * 0.045f,
                            if (on) Brush.verticalGradient(listOf(Color(0xFFFFF8C8), Color(0xFFFFC23A)))
                            else Brush.verticalGradient(listOf(Color(0xFFC2CBFF), Color(0xFF6A7BFF))),
                            shape
                        )
                        .clickable(MutableInteractionSource(), null, onClick = t.onClick)
                        .padding(start = tabH * 0.08f, end = tabH * 0.06f + (if (on) tip else 0.dp))
                ) {
                    Box(Modifier.size(tabH * 0.78f), contentAlignment = Alignment.Center) { t.icon(Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(tabH * 0.06f))
                    BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        // taller letters (Dean): stretched 30% vertically, with a thinner outline so they stay light
                        OutlinedText(
                            t.label, fontSize = labelSp,
                            color = if (on) Color(0xFF2A1A06) else Color.White,
                            outline = if (on) null else Color(0xFF0A0A2A), outlineWidth = 4f,
                            maxLines = 1, tight = true,
                            modifier = Modifier.graphicsLayer { scaleY = 1.3f }
                        )
                    }
                }
            }
        }
    }
}

/** rounded button; with [tip] > 0 its right end is an arrow point (the selected tab) */
class TabShape(private val tip: Dp, private val corner: Dp) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val t = with(density) { tip.toPx() }
        val r = with(density) { corner.toPx() }.coerceAtMost(size.height / 2f)
        val body = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width - t, size.height, r, r))
        }
        if (t <= 0f) return androidx.compose.ui.graphics.Outline.Generic(body)
        val arrow = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width - t - r, 0f)
            lineTo(size.width - t * 0.35f, size.height * 0.36f)
            quadraticTo(size.width, size.height * 0.5f, size.width - t * 0.35f, size.height * 0.64f)
            lineTo(size.width - t - r, size.height)
            close()
        }
        return androidx.compose.ui.graphics.Outline.Generic(
            androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Union, body, arrow)
        )
    }
}

