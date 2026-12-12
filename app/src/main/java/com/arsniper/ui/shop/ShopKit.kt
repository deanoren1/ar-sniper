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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.ui.components.OutlinedText
import kotlin.math.roundToInt

/**
 * Dean's glowing panel frame (shop_frame) stretched to any size without stretching its corners:
 * the 4 corners stay as drawn, the edges and the middle stretch (9-slice).
 * @param corner how big a corner is drawn on screen
 */
@Composable
fun GlowFrame(modifier: Modifier, corner: Dp, @DrawableRes res: Int = R.drawable.shop_frame, alpha: Float = 1f) {
    val bmp: ImageBitmap = ImageBitmap.imageResource(res)
    Canvas(modifier) {
        val s = (minOf(bmp.width, bmp.height) * 0.12f).toInt() // source corner (frame rounding + border)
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
                String.format(java.util.Locale.US, "%,d", value), fontSize = (unit.value * 34f).sp,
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

/** the three pills: coins, diamonds, AI credits (positions from the designs, in design units) */
@Composable
fun TopCurrencies(
    coins: Int, diamonds: Int, ai: Int, unit: Dp, at: (Float, Float, Float, Float) -> Modifier,
    x: FloatArray, y: Float, w: FloatArray, h: Float,
    onCoins: (() -> Unit)?, onDiamonds: (() -> Unit)?, onAi: (() -> Unit)?
) {
    CurrencyPill({ Image(painterResource(R.drawable.ui_icon_coin), null, modifier = it) }, coins, unit, at(x[0], y, w[0], h), onCoins)
    CurrencyPill({ Image(painterResource(R.drawable.ui_icon_gem), null, modifier = it) }, diamonds, unit, at(x[1], y, w[1], h), onDiamonds)
    CurrencyPill({ AiChip(unit, it) }, ai, unit, at(x[2], y, w[2], h), onAi)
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
        OutlinedText("AI", fontSize = (unit.value * 20f).sp, color = Color(0xFF2FE6FF))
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
            if (arrow) OutlinedText("⬆", fontSize = (unit.value * 44f).sp, color = Color(0xFFFFC21E), modifier = Modifier.padding(end = unit * 8f))
            Box(Modifier.weight(1f), contentAlignment = if (price != null) Alignment.CenterStart else Alignment.Center) {
                OutlinedText(text, fontSize = (unit.value * 40f).sp)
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
                    OutlinedText(price, fontSize = (unit.value * 32f).sp)
                }
            }
        }
    }
}

/**
 * Responsive layout of the shop screens for any landscape phone (16:9 … 21:9, tablets down to 16:10).
 * The designs are 1672x941 (16:9). Height decides the scale (so text and buttons keep their size on every phone);
 * the extra width of wider screens ([extra], in design units) goes to the middle panels and the gaps between cards,
 * and narrower screens take it from there too, instead of shrinking everything or adding side margins.
 * Only below 16:10 does the whole design scale down by width (and centre vertically).
 */
class ShopLayout(val unit: Dp, val offX: Dp, val offY: Dp, val extra: Float)

const val SHOP_DW = 1672f
const val SHOP_DH = 941f
/** how much narrower than 16:9 the layout may get by squeezing its middle (16:10 ≈ -167) */
private const val SHOP_MIN_EXTRA = -200f

fun shopLayout(maxW: Dp, maxH: Dp): ShopLayout {
    val unit = minOf(maxH / SHOP_DH, maxW / (SHOP_DW + SHOP_MIN_EXTRA))
    val extra = maxW / unit - SHOP_DW
    val offY = (maxH - unit * SHOP_DH) / 2f
    return ShopLayout(unit, androidx.compose.ui.unit.Dp(0f), offY, extra)
}

/** card width that grows a little on wide screens (gaps take the rest) and shrinks to fit on narrow ones */
fun cardWidth(base: Float, room: Float, gap: Float, extra: Float, max: Float): Float {
    val grown = (base + extra * 0.15f).coerceAtMost(max)
    val fit = (room - 2f * gap) / 3f
    return minOf(grown, fit)
}
