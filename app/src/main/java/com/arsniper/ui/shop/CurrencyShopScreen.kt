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
import androidx.compose.ui.draw.rotate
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

/** מוצר בחנות: כמות, מחיר בדולרים, תמונה ותג אופציונלי */
private class Pack(
    val amount: String,
    val price: String,
    val art: Int,
    val badge: String? = null,
    val title: String? = null,
    val contents: List<Pair<Int, String>> = emptyList()
)

// מחירים לפי מדיניות הכלכלה (Economy V1)
private val COINS = listOf(
    Pack("2,000", "$0.99", R.drawable.shop_coin1),
    Pack("5,500", "$2.99", R.drawable.shop_coin2),
    Pack("12,000", "$4.99", R.drawable.shop_coin3),
    Pack("28,000", "$9.99", R.drawable.shop_coin4, "POPULAR"),
    Pack("65,000", "$19.99", R.drawable.shop_coin5),
    Pack("150,000", "$39.99", R.drawable.shop_coin6, "BEST VALUE")
)
private val DIAMONDS = listOf(
    Pack("80", "$0.99", R.drawable.shop_dia1),
    Pack("250", "$2.99", R.drawable.shop_dia2),
    Pack("550", "$4.99", R.drawable.shop_dia3),
    Pack("1,200", "$9.99", R.drawable.shop_dia4, "POPULAR"),
    Pack("2,800", "$19.99", R.drawable.shop_dia5),
    Pack("6,500", "$39.99", R.drawable.shop_dia6, "BEST VALUE")
)
private val AI = listOf(
    Pack("5", "$0.99", R.drawable.shop_ai1),
    Pack("15", "$2.99", R.drawable.shop_ai2),
    Pack("35", "$4.99", R.drawable.shop_ai3),
    Pack("80", "$9.99", R.drawable.shop_ai4, "POPULAR"),
    Pack("200", "$19.99", R.drawable.shop_ai5),
    Pack("500", "$39.99", R.drawable.shop_ai6, "BEST VALUE")
)
// הכמויות בחבילות עוד לא נקבעו במדיניות: הצעה ראשונה, שווי גבוה מהחבילות הבודדות
private val BUNDLES = listOf(
    Pack("", "$1.99", R.drawable.shop_bun1, title = "STARTER PACK",
        contents = listOf(R.drawable.ui_icon_coin to "5,000", R.drawable.ui_icon_gem to "100", R.drawable.arm_star to "Jungle Skin")),
    Pack("", "$4.99", R.drawable.shop_bun2, title = "HUNTER PACK",
        contents = listOf(R.drawable.ui_icon_coin to "12,000", R.drawable.ui_icon_gem to "250", R.drawable.arm_star to "Arctic Skin")),
    Pack("", "$9.99", R.drawable.shop_bun3, "POPULAR", title = "WORLD BUILDER",
        contents = listOf(R.drawable.ui_icon_coin to "28,000", R.drawable.shop_ai1 to "80 AI")),
    Pack("", "$19.99", R.drawable.shop_dia5, title = "MEGA PACK",
        contents = listOf(R.drawable.ui_icon_coin to "65,000", R.drawable.ui_icon_gem to "1,200", R.drawable.shop_ai1 to "80 AI", R.drawable.arm_star to "Volcano Skin")),
    Pack("", "$39.99", R.drawable.shop_coin6, "BEST VALUE", title = "ULTIMATE PACK",
        contents = listOf(R.drawable.ui_icon_coin to "150,000", R.drawable.ui_icon_gem to "2,800", R.drawable.shop_ai1 to "200 AI", R.drawable.arm_star to "Gold Skin"))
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
    Box(modifier.fillMaxSize().background(Color(0xFF0A192E))) {
        Image(painterResource(R.drawable.shop_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        // content inside the safe area (camera cutout, rounded corners); the background stays full-bleed
        ShopSafeArea { m ->
            Column(Modifier.fillMaxSize()) {
                ShopHeader(
                    m, onBack, PlayerProfile.coins, PlayerProfile.diamonds, PlayerProfile.aiTickets,
                    onCoins = { tab = 0 }, onDiamonds = { tab = 1 }, onAi = { tab = 2 }
                ) { hh ->
                    Image(
                        painterResource(R.drawable.shop_hdr), null, contentScale = ContentScale.Fit,
                        modifier = Modifier.height(hh * 0.93f).fillMaxWidth()
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(m.gutter),
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(start = m.gutter, end = m.gutter, bottom = m.gutter)
                ) {
                    // ARMORY (goes to the weapon shop; Dean: "SHOP" here was confusing), then the four categories: the same menu component as ARMORY
                    val icon = { res: Int -> @Composable { mod: Modifier -> Image(painterResource(res), null, contentScale = ContentScale.Fit, modifier = mod) } }
                    val cats = listOf(
                        "COINS" to R.drawable.shopi_coins, "DIAMONDS" to R.drawable.shopi_diamonds,
                        "AI CREDITS" to R.drawable.shopi_ai, "BUNDLES" to R.drawable.shopi_bundles
                    )
                    ShopSideMenu(
                        m,
                        listOf(MenuTab("ARMORY", icon(R.drawable.armi_guns), false, onArmory)) +
                            cats.mapIndexed { i, (label, res) -> MenuTab(label, icon(res), i == tab) { tab = i } },
                        Modifier.width(m.menuW).fillMaxHeight()
                    )
                    Box(Modifier.weight(79.5f).fillMaxHeight()) {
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
            BoxWithConstraints(Modifier.fillMaxWidth().height(pnu * 164f)) {
                val pileW = maxWidth * 0.2f
                Box(
                    Modifier.align(Alignment.Center).fillMaxWidth(0.62f).fillMaxHeight().background(
                        Brush.radialGradient(listOf(Color(0x995C9BFF), Color(0x335C9BFF), Color.Transparent))
                    )
                )
                Image(painterResource(headArt), null, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                    modifier = Modifier.align(Alignment.BottomStart).padding(bottom = pnu * 10f).size(pileW, pnu * 108f))
                Image(painterResource(headArt), null, contentScale = ContentScale.Fit, alignment = Alignment.CenterEnd,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = pnu * 10f).size(pileW, pnu * 108f))
                val midW = maxWidth - pileW * 2f
                Column(Modifier.align(Alignment.Center).width(midW), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(headIcon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(pnu * 92f))
                        Spacer(Modifier.width(pnu * 14f))
                        OutlinedText(headTitle, fontSize = fitFont(headTitle, pnu * 84f, midW - pnu * 110f, em = 0.66f), color = Color(0xFFFFD34A))
                    }
                    OutlinedText(headSub, fontSize = fitFont(headSub, pnu * 31f, midW), textAlign = TextAlign.Center)
                }
            }
            // six equal cards in a 3x2 grid with equal gaps (bundles: 3 + 2 centred)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val g = gridCells(maxWidth, maxHeight, 3, 2, gap = pnu * 18f, minAspect = 1.05f, maxAspect = 1.7f)
                val list = when (tab) { 0 -> COINS; 1 -> DIAMONDS; 2 -> AI; else -> BUNDLES }
                list.forEachIndexed { i, p ->
                    val c = i % 3
                    val r = i / 3
                    val shift = if (tab == 3 && r == 1) (g.cw + g.gap) / 2f else 0.dp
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
            Image(painterResource(p.art), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth(0.77f).weight(1f).padding(vertical = cu * 4f))
            PriceButton(p.price, cu, Modifier.size(cw * 0.71f, cu * 60f))
        }
        p.badge?.let { SaleBadge(it, cu, Modifier.align(Alignment.TopEnd).offset(cu * 4f, cu * 62f)) }
    }
}

@Composable
private fun BundleTile(p: Pack, cw: Dp, ch: Dp, modifier: Modifier, onClick: () -> Unit) {
    val cu = minOf(cw / 352f, ch / 292f)
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.shop_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(top = cu * 12f, bottom = cu * 18f, start = cu * 20f, end = cu * 20f)
        ) {
            val title = p.title ?: ""
            OutlinedText(title, fontSize = fitFont(title, cu * 36f, cw - cu * 60f))
            // what is inside and the picture: two halves around the middle of the card, every line fits (up to four)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(vertical = cu * 4f)) {
                val line = minOf(cu * 36f, maxHeight / p.contents.size)
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start = cu * 14f)) {
                        for ((icon, text) in p.contents) Row(Modifier.height(line), verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(icon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(line * 0.88f))
                            Spacer(Modifier.width(cu * 6f))
                            OutlinedText(text, fontSize = fitFont(text, line * 0.74f, cw * 0.5f - cu * 74f), maxLines = 1, tight = true)
                        }
                    }
                    Image(painterResource(p.art), null, contentScale = ContentScale.Fit, modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = cu * 6f))
                }
            }
            PriceButton(p.price, cu, Modifier.size(cw * 0.71f, cu * 60f))
        }
        p.badge?.let { SaleBadge(it, cu * 0.8f, Modifier.align(Alignment.TopEnd).offset(cu * 6f, cu * 46f)) }
    }
}

/** the tilted POPULAR / BEST VALUE sticker, drawn (the old pictures were cut at their edges) */
@Composable
private fun SaleBadge(text: String, cu: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(cu * 10f)
    val best = text != "POPULAR"
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.rotate(-9f).background(Color(0xFF0A0A18), shape).padding(cu * 4f)
            .background(Brush.verticalGradient(if (best) listOf(Color(0xFFFF5A4E), Color(0xFFD8101C)) else listOf(Color(0xFFFF5CEB), Color(0xFFD313B4))), RoundedCornerShape(cu * 7f))
            .padding(horizontal = cu * 12f, vertical = cu * 5f)
    ) { OutlinedText(text, fontSize = (cu * 27f).tsp(), maxLines = 1, tight = true) }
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
