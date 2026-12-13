package com.arsniper.ui.shop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.ui.components.OutlinedText

/** purple glow with soft light rays from the middle of the title band (reference) */
@Composable
private fun HeaderRays(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier.clipToBounds()) {
        val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.55f)
        // the glow and the rays fade out before the area's edges, so no straight edge shows
        val rad = minOf(size.width * 0.5f, size.height * 0.62f)
        drawRect(Brush.radialGradient(listOf(Color(0xDDB050FF), Color(0x777A2BE0), Color(0x00401890)), center = c, radius = rad))
        val r = rad
        val n = 28
        for (i in 0 until n step 2) {
            val a0 = (i.toFloat() / n) * 2f * Math.PI.toFloat()
            val a1 = ((i + 1).toFloat() / n) * 2f * Math.PI.toFloat()
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x + r * kotlin.math.cos(a0), c.y + r * kotlin.math.sin(a0))
                lineTo(c.x + r * kotlin.math.cos(a1), c.y + r * kotlin.math.sin(a1))
                close()
            }
            drawPath(p, Brush.radialGradient(listOf(Color(0x66F4DCFF), Color(0x00F0D0FF)), center = c, radius = rad))
        }
    }
}

/** מוצר בחנות: כמות, מחיר בדולרים, תמונה ותג אופציונלי */
private class Pack(
    val amount: String,
    val price: String,
    val art: Int,
    val badge: Int? = null,
    val title: String? = null,
    val contents: List<Pair<Int, String>> = emptyList(),
    /** the art drawn mirrored: the two new top tiers reuse the art of tier 6 until their own art arrives */
    val mirror: Boolean = false
)

// מחירים לפי מדיניות הכלכלה (Economy V1)
private val COINS = listOf(
    Pack("2,000", "$0.99", R.drawable.shop_coin1),
    Pack("5,500", "$2.99", R.drawable.shop_coin2),
    Pack("12,000", "$4.99", R.drawable.shop_coin3),
    Pack("28,000", "$9.99", R.drawable.shop_coin4, R.drawable.shop_badge_popular),
    Pack("65,000", "$19.99", R.drawable.shop_coin5),
    Pack("150,000", "$39.99", R.drawable.shop_coin6, R.drawable.shop_badge_best),
    // two more tiers (Dean: fill the row with 8 options); amounts and prices are a proposal awaiting his approval
    Pack("320,000", "$59.99", R.drawable.shop_coin5, mirror = true),
    Pack("600,000", "$99.99", R.drawable.shop_coin6, mirror = true)
)
private val DIAMONDS = listOf(
    Pack("80", "$0.99", R.drawable.shop_dia1),
    Pack("250", "$2.99", R.drawable.shop_dia2),
    Pack("550", "$4.99", R.drawable.shop_dia3),
    Pack("1,200", "$9.99", R.drawable.shop_dia4, R.drawable.shop_badge_popular),
    Pack("2,800", "$19.99", R.drawable.shop_dia5),
    Pack("6,500", "$39.99", R.drawable.shop_dia6, R.drawable.shop_badge_best),
    Pack("11,000", "$59.99", R.drawable.shop_dia5, mirror = true),
    Pack("20,000", "$99.99", R.drawable.shop_dia6, mirror = true)
)
private val AI = listOf(
    Pack("5", "$0.99", R.drawable.shop_ai1),
    Pack("15", "$2.99", R.drawable.shop_ai2),
    Pack("35", "$4.99", R.drawable.shop_ai3),
    Pack("80", "$9.99", R.drawable.shop_ai4, R.drawable.shop_badge_popular),
    Pack("200", "$19.99", R.drawable.shop_ai5),
    Pack("500", "$39.99", R.drawable.shop_ai6, R.drawable.shop_badge_best),
    Pack("800", "$59.99", R.drawable.shop_ai5, mirror = true),
    Pack("1,500", "$99.99", R.drawable.shop_ai6, mirror = true)
)
// הכמויות בחבילות עוד לא נקבעו במדיניות: הצעה ראשונה, שווי גבוה מהחבילות הבודדות
private val BUNDLES = listOf(
    Pack("", "$1.99", R.drawable.shop_bun1, title = "STARTER PACK",
        contents = listOf(R.drawable.ui_icon_coin to "5,000", R.drawable.ui_icon_gem to "100", R.drawable.arm_star to "Jungle Skin")),
    Pack("", "$4.99", R.drawable.shop_bun2, title = "HUNTER PACK",
        contents = listOf(R.drawable.ui_icon_coin to "12,000", R.drawable.ui_icon_gem to "250", R.drawable.arm_star to "Arctic Skin")),
    Pack("", "$9.99", R.drawable.shop_bun3, R.drawable.shop_badge_popular, title = "WORLD BUILDER",
        contents = listOf(R.drawable.ui_icon_coin to "28,000", R.drawable.shop_ai1 to "80 AI")),
    Pack("", "$19.99", R.drawable.shop_dia5, title = "MEGA PACK",
        contents = listOf(R.drawable.ui_icon_coin to "65,000", R.drawable.ui_icon_gem to "1,200", R.drawable.shop_ai1 to "80 AI", R.drawable.arm_star to "Volcano Skin")),
    Pack("", "$39.99", R.drawable.shop_coin6, R.drawable.shop_badge_best, title = "ULTIMATE PACK",
        contents = listOf(R.drawable.ui_icon_coin to "150,000", R.drawable.ui_icon_gem to "2,800", R.drawable.shop_ai1 to "200 AI", R.drawable.arm_star to "Gold Skin")),
    Pack("", "$2.99", R.drawable.shop_bun2, title = "WEEKEND PACK", mirror = true,
        contents = listOf(R.drawable.ui_icon_coin to "8,000", R.drawable.ui_icon_gem to "150", R.drawable.shop_ai1 to "10 AI")),
    Pack("", "$59.99", R.drawable.shop_coin6, title = "LEGEND PACK", mirror = true,
        contents = listOf(R.drawable.ui_icon_coin to "260,000", R.drawable.ui_icon_gem to "5,000", R.drawable.shop_ai1 to "400 AI", R.drawable.arm_star to "Galaxy Skin"))
)

/**
 * The shop (coins, diamonds, AI credits and bundles) after Dean's reference.
 * Responsive: the header is 11% of the height; the body is split 19 / 78 of the usable width (navigation / panel)
 * with equal gutters; the panel's title block and its six equal cards size everything from the space they get.
 * No payment yet: a price tells you purchases open when SnapBoo launches on Google Play.
 */
@Composable
fun CurrencyShopScreen(onBack: () -> Unit, onArmory: () -> Unit, modifier: Modifier = Modifier, initialTab: Int = 0) {
    var tab by remember { mutableStateOf(initialTab.coerceIn(0, 3)) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { if (message != null) { kotlinx.coroutines.delay(2200); message = null } }
    PlayerProfile.revision.hashCode()

    androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
    Box(modifier.fillMaxSize().background(Color(0xFF120A2E))) {
        Image(painterResource(R.drawable.shop_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        ScreenMascot(armory = false)
        // content inside the safe area (camera cutout, rounded corners); the background stays full-bleed
        ShopSafeArea { m ->
            Column(Modifier.fillMaxSize()) {
                ShopHeader(
                    m, onBack, PlayerProfile.coins, PlayerProfile.diamonds, PlayerProfile.aiTickets,
                    onCoins = { tab = 0 }, onDiamonds = { tab = 1 }, onAi = { tab = 2 },
                    // SHOP starts where the panel below starts (Dean), on every tab
                    titleStart = m.menuX + m.menuW + m.colGap
                ) { hh ->
                    Image(
                        painterResource(R.drawable.shop_hdr), null, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                        modifier = Modifier.height(hh * 0.93f).fillMaxWidth()
                    )
                }

                // menu at the same place and width as ARMORY; the main panel to almost the right edge, 4 x 2 products
                // twice the margin on the right of the panel (Dean)
                Row(Modifier.fillMaxWidth().weight(1f).padding(start = m.menuX, end = m.menuX * 2f, bottom = m.h * 0.038f)) {
                    // SHOP (goes to the Armory), then the four categories: the same menu component as ARMORY
                    val icon = { res: Int -> @Composable { mod: Modifier -> Image(painterResource(res), null, contentScale = ContentScale.Fit, modifier = mod) } }
                    val cats = listOf(
                        "COINS" to R.drawable.shopi_coins, "DIAMONDS" to R.drawable.shopi_diamonds,
                        "AI CREDITS" to R.drawable.shopi_ai, "BUNDLES" to R.drawable.shopi_bundles
                    )
                    ShopSideMenu(
                        m,
                        listOf(MenuTab("SHOP", icon(R.drawable.shopi_shop), false, onArmory)) +
                            cats.mapIndexed { i, (label, res) -> MenuTab(label, icon(res), i == tab) { tab = i } },
                        Modifier.width(m.menuW).fillMaxHeight()
                    )
                    Spacer(Modifier.width(m.colGap))
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        GlowFrame(Modifier.fillMaxSize(), corner = m.u * 92f)
                        ShopPanel(tab) { message = "Purchases open when SnapBoo launches on Google Play" }
                    }
                }
            }

            message?.let {
                OutlinedText(
                    it, fontSize = 16.sp, outline = null, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                        .background(Color(0xE6081028), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
    }
}

/** inside the big frame: the category's title block, then the six equal cards (pnu = one unit of the 1160x800 reference panel) */
@Composable
private fun ShopPanel(tab: Int, onBuy: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pnu = minOf(maxWidth / 1160f, maxHeight / 800f)
        val (headTitle, headSub, headArt) = when (tab) {
            0 -> Triple("COINS", "Upgrade weapons, abilities and more!", R.drawable.shop_coin2)
            1 -> Triple("DIAMONDS", "Get premium items, skins and more!", R.drawable.shop_dia6)
            2 -> Triple("AI CREDITS", "Create AI worlds, filters and special arenas!", R.drawable.shop_ai1)
            else -> Triple("BUNDLES", "Best value packs with coins, diamonds, AI credits and more!", R.drawable.shop_bun1)
        }
        val headIcon = when (tab) { 0 -> R.drawable.ui_icon_coin; 1 -> R.drawable.ui_icon_gem; 2 -> R.drawable.shop_ai1; else -> R.drawable.shop_bun1 }
        Column(Modifier.fillMaxSize().padding(start = pnu * 32f, end = pnu * 32f, top = pnu * 10f, bottom = pnu * 30f)) {
            // title block: glow, piles at both sides, icon + name, subtitle
            BoxWithConstraints(Modifier.fillMaxWidth().height(pnu * 176f)) {
                val pileW = maxWidth * 0.18f
                // the purple glow with light rays behind each of the two piles (Dean), not in the middle
                HeaderRays(Modifier.align(Alignment.CenterStart).width(pileW * 1.6f).fillMaxHeight().offset(x = -pileW * 0.2f))
                HeaderRays(Modifier.align(Alignment.CenterEnd).width(pileW * 1.6f).fillMaxHeight().offset(x = pileW * 0.2f))
                Image(painterResource(headArt), null, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = pnu * 10f, bottom = pnu * 4f).size(pileW, pnu * 150f))
                Image(painterResource(headArt), null, contentScale = ContentScale.Fit, alignment = Alignment.BottomEnd,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = pnu * 10f, bottom = pnu * 4f).size(pileW, pnu * 150f))
                val midW = maxWidth - pileW * 2f
                Column(Modifier.align(Alignment.Center).width(midW), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(headIcon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(pnu * 92f))
                        Spacer(Modifier.width(pnu * 14f))
                        // bigger and brighter, with a warm glow (Dean)
                        OutlinedText(
                            headTitle, fontSize = fitFont(headTitle, pnu * 104f, midW - pnu * 120f), maxLines = 1, tight = true,
                            outlineWidth = 10f,
                            brush = Brush.verticalGradient(listOf(Color(0xFFFFFBB0), Color(0xFFFFE03A), Color(0xFFFFA514))),
                            glow = Color(0xCCFFC21E)
                        )
                    }
                    OutlinedText(headSub, fontSize = fitFont(headSub, pnu * 31f, midW), textAlign = TextAlign.Center)
                }
            }
            // eight equal cards in a 4x2 grid with equal gaps (bundles, 7: 4 + 3 centred)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val g = gridCells(maxWidth, maxHeight, 4, 2, gap = pnu * 18f, minAspect = 0.8f, maxAspect = 1.5f)
                val list = when (tab) { 0 -> COINS; 1 -> DIAMONDS; 2 -> AI; else -> BUNDLES }
                list.forEachIndexed { i, p ->
                    val c = i % 4
                    val r = i / 4
                    val inRow = minOf(4, list.size - r * 4)
                    val shift = (g.cw + g.gap) * ((4 - inRow) / 2f)
                    val mod = Modifier.offset(g.x(c) + shift, g.y(r)).size(g.cw, g.ch)
                    if (tab == 3) BundleTile(p, g.cw, g.ch, mod, onBuy) else PackTile(p, g.cw, g.ch, mod, onBuy)
                }
            }
        }
    }
}

/** a pack card; sized from the card itself (cu = one unit of the 352x292 reference card) */
@Composable
private fun PackTile(p: Pack, cw: Dp, ch: Dp, modifier: Modifier, onClick: () -> Unit) {
    val cu = minOf(cw / 352f, ch / 292f)
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.shop_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(top = cu * 10f, bottom = cu * 18f)
        ) {
            OutlinedText(p.amount, fontSize = (cu * 50f).tsp())
            // the art fills the space between the amount and the price
            Image(painterResource(p.art), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth(0.77f).weight(1f).padding(vertical = cu * 4f)
                .graphicsLayer { if (p.mirror) scaleX = -1f })
            PriceButton(p.price, cu, Modifier.size(cw * 0.71f, cu * 60f))
        }
        p.badge?.let {
            Image(
                painterResource(it), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopEnd).offset(cu * 10f, cu * 50f).size(cu * 168f, cu * 74f)
            )
        }
    }
}

@Composable
private fun BundleTile(p: Pack, cw: Dp, ch: Dp, modifier: Modifier, onClick: () -> Unit) {
    val cu = minOf(cw / 352f, ch / 292f)
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.shop_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(top = cu * 12f, bottom = cu * 18f, start = cu * 24f, end = cu * 16f)
        ) {
            val title = p.title ?: ""
            // with a badge in the top-right corner the name keeps clear of it (it used to run under POPULAR / BEST VALUE)
            val titleW = if (p.badge != null) cw - cu * 60f - cu * 150f else cw - cu * 60f
            Box(Modifier.fillMaxWidth(), contentAlignment = if (p.badge != null) Alignment.CenterStart else Alignment.Center) {
                OutlinedText(title, fontSize = fitFont(title, cu * 36f, titleW), maxLines = 1, tight = true)
            }
            Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = cu * 4f), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(cu * 2f)) {
                    for ((icon, text) in p.contents) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(icon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(cu * 32f))
                            Spacer(Modifier.width(cu * 8f))
                            OutlinedText(text, fontSize = (cu * 24f).tsp())
                        }
                    }
                }
                Image(painterResource(p.art), null, contentScale = ContentScale.Fit, modifier = Modifier.weight(0.7f).fillMaxHeight()
                    .graphicsLayer { if (p.mirror) scaleX = -1f })
            }
            PriceButton(p.price, cu, Modifier.size(cw * 0.71f, cu * 60f))
        }
        p.badge?.let {
            Image(painterResource(it), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopEnd).offset(cu * 10f, cu * -20f).size(cu * 160f, cu * 70f))
        }
    }
}

@Composable
private fun PriceButton(price: String, unit: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(unit * 30f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF8BF552), Color(0xFF1E9E2E))), shape)
            .border(unit * 3f, Color(0xFF0C5A16), shape)
    ) { OutlinedText(price, fontSize = (unit * 40f).tsp()) }
}
