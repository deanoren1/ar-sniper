package com.arsniper.ui.shop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.OutlinedText

/** מוצר בחנות: כמות, מחיר בדולרים, תמונה ותג אופציונלי */
private class Pack(
    val amount: String,
    val price: String,
    val art: Int,
    val badge: Int? = null,
    val title: String? = null,
    val contents: List<Pair<Int, String>> = emptyList()
)

// מחירים לפי מדיניות הכלכלה (Economy V1)
private val COINS = listOf(
    Pack("2,000", "$0.99", R.drawable.shop_coin1),
    Pack("5,500", "$2.99", R.drawable.shop_coin2),
    Pack("12,000", "$4.99", R.drawable.shop_coin3),
    Pack("28,000", "$9.99", R.drawable.shop_coin4, R.drawable.shop_badge_popular),
    Pack("65,000", "$19.99", R.drawable.shop_coin5),
    Pack("150,000", "$39.99", R.drawable.shop_coin6, R.drawable.shop_badge_best)
)
private val DIAMONDS = listOf(
    Pack("80", "$0.99", R.drawable.shop_dia1),
    Pack("250", "$2.99", R.drawable.shop_dia2),
    Pack("550", "$4.99", R.drawable.shop_dia3),
    Pack("1,200", "$9.99", R.drawable.shop_dia4, R.drawable.shop_badge_popular),
    Pack("2,800", "$19.99", R.drawable.shop_dia5),
    Pack("6,500", "$39.99", R.drawable.shop_dia6, R.drawable.shop_badge_best)
)
private val AI = listOf(
    Pack("5", "$0.99", R.drawable.shop_ai1),
    Pack("15", "$2.99", R.drawable.shop_ai2),
    Pack("35", "$4.99", R.drawable.shop_ai3),
    Pack("80", "$9.99", R.drawable.shop_ai4, R.drawable.shop_badge_popular),
    Pack("200", "$19.99", R.drawable.shop_ai5),
    Pack("500", "$39.99", R.drawable.shop_ai6, R.drawable.shop_badge_best)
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
        contents = listOf(R.drawable.ui_icon_coin to "150,000", R.drawable.ui_icon_gem to "2,800", R.drawable.shop_ai1 to "200 AI", R.drawable.arm_star to "Gold Skin"))
)

private const val DW = 1672f
private const val DH = 941f

/**
 * החנות (מטבעות, יהלומים, קרדיטים של AI וחבילות) לפי ההדמיה הסופית של דין (1672x941): כל המיקומים והמרווחים נמדדו ממנה.
 * אין עדיין חיבור לתשלום: לחיצה על מחיר מודיעה שהרכישות ייפתחו כשהמשחק יעלה ל-Google Play.
 */
@Composable
fun CurrencyShopScreen(onBack: () -> Unit, onArmory: () -> Unit, modifier: Modifier = Modifier, initialTab: Int = 0) {
    var tab by remember { mutableStateOf(initialTab.coerceIn(0, 3)) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { if (message != null) { kotlinx.coroutines.delay(2200); message = null } }
    PlayerProfile.revision.hashCode()

    Box(modifier.fillMaxSize().background(Color(0xFF120A2E))) {
        Image(painterResource(R.drawable.shop_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        // content inside the safe area (camera cutout, rounded corners); the background stays full-bleed
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
        val lay = shopLayout(maxWidth, maxHeight)
        val unit: Dp = lay.unit
        val E = lay.extra // design units of width beyond (or short of) 16:9
        fun Modifier.at(x: Float, y: Float, w: Float, h: Float) = this.offset(lay.offX + unit * x, lay.offY + unit * y).size(unit * w, unit * h)
        val at: (Float, Float, Float, Float) -> Modifier = { x, y, w, h -> Modifier.at(x, y, w, h) }

        // שורה עליונה: חזרה, לוגו, כותרת, שלושת המטבעות
        GameIconButton(GameIcon.Back, onClick = onBack, modifier = Modifier.at(28f, 18f, 104f, 66f), size = unit * 66f)
        Image(painterResource(R.drawable.cg_logo), null, contentScale = ContentScale.Fit, modifier = Modifier.at(150f, 8f, 240f + minOf(E, 0f) * 0.6f, 82f))
        // the title sits between the logo and the coins: centred on wide screens, smaller on narrow ones
        Image(
            painterResource(R.drawable.shop_hdr), null, contentScale = ContentScale.Fit,
            modifier = Modifier.at(480f + (if (E > 0f) E * 0.5f else E * 0.45f), 3f, 428f + minOf(E, 0f) * 0.5f, 97f)
        )
        TopCurrencies(
            PlayerProfile.coins, PlayerProfile.diamonds, PlayerProfile.aiTickets, unit, at,
            x = floatArrayOf(962f + E, 1216f + E, 1450f + E), y = 16f, w = floatArrayOf(236f, 216f, 205f), h = 66f,
            onCoins = { tab = 0 }, onDiamonds = { tab = 1 }, onAi = { tab = 2 }
        )

        // לשוניות: SHOP (חנות הנשקים) ואז ארבע הקטגוריות
        Image(
            painterResource(R.drawable.shop_tab_shop_off), null, contentScale = ContentScale.Fit,
            modifier = Modifier.at(18f, 126f, 296f, 84f).clickable(MutableInteractionSource(), null, onClick = onArmory)
        )
        val tabs = listOf(
            R.drawable.shop_tab_coins_on to R.drawable.shop_tab_coins_off,
            R.drawable.shop_tab_diamonds_on to R.drawable.shop_tab_diamonds_off,
            R.drawable.shop_tab_ai_on to R.drawable.shop_tab_ai_off,
            R.drawable.shop_tab_bundles_on to R.drawable.shop_tab_bundles_off
        )
        val tabY = floatArrayOf(218f, 316f, 409f, 504f)
        tabs.forEachIndexed { i, (on, off) ->
            val sel = i == tab
            Image(
                painterResource(if (sel) on else off), null, contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                modifier = Modifier.at(18f, tabY[i], if (sel) 312f else 296f, 86f)
                    .clickable(MutableInteractionSource(), null) { tab = i }
            )
        }
        Image(painterResource(R.drawable.arm_mascot), null, contentScale = ContentScale.Fit, modifier = Modifier.at(5f, 585f, 290f, 340f))

        // הפאנל הגדול (המסגרת של דין)
        GlowFrame(Modifier.at(335f, 105f, 1160f + E, 800f), corner = unit * 92f)

        // כותרת הקטגוריה: זוהר, אייקון, שם, תת-כותרת, ערמות משני הצדדים
        val (headTitle, headSub, headArt) = when (tab) {
            0 -> Triple("COINS", "Upgrade weapons, abilities and more!", R.drawable.shop_coin2)
            1 -> Triple("DIAMONDS", "Get premium items, skins and more!", R.drawable.shop_dia6)
            2 -> Triple("AI CREDITS", "Create AI worlds, filters and special arenas!", R.drawable.shop_ai1)
            else -> Triple("BUNDLES", "Best value packs with coins, diamonds, AI credits and more!", R.drawable.shop_bun1)
        }
        Box(
            Modifier.at(560f + E / 2f, 112f, 710f, 160f).background(
                Brush.radialGradient(listOf(Color(0x99B05CFF), Color(0x33B05CFF), Color.Transparent))
            )
        )
        val pileW = 1f + minOf(E, 0f) / 400f // narrower piles on narrow screens, so the title keeps its room
        Image(painterResource(headArt), null, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, modifier = Modifier.at(388f, 160f, 260f * pileW, 108f))
        Image(painterResource(headArt), null, contentScale = ContentScale.Fit, alignment = Alignment.CenterEnd, modifier = Modifier.at(1436f + E - 228f * pileW, 160f, 228f * pileW, 108f))
        val headIcon = when (tab) { 0 -> R.drawable.ui_icon_coin; 1 -> R.drawable.ui_icon_gem; 2 -> R.drawable.shop_ai1; else -> R.drawable.shop_bun1 }
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            modifier = Modifier.at(560f + E / 2f, 118f, 710f, 96f)
        ) {
            Image(painterResource(headIcon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(unit * 96f))
            Spacer(Modifier.width(unit * 14f))
            OutlinedText(headTitle, fontSize = (unit.value * 84f).sp, color = Color(0xFFFFD34A))
        }
        Box(Modifier.at(560f + E / 2f, 210f, 710f, 44f), contentAlignment = Alignment.Center) {
            OutlinedText(headSub, fontSize = (unit.value * 31f).sp, textAlign = TextAlign.Center)
        }

        // 6 כרטיסים: 3 עמודות, שורה עליונה נמוכה יותר כמו בהדמיה
        // cards spread over the panel: a little wider on wide screens (the gaps take the rest), narrower to fit narrow ones
        val room = 1092f + E
        val tw = cardWidth(352f, room, 17f, E, 430f)
        val gap = (room - 3f * tw) / 2f
        val colX = FloatArray(3) { 366f + it * (tw + gap) }
        val rowY = floatArrayOf(280f, 558f)
        val rowH = floatArrayOf(268f, 316f)
        val list = when (tab) { 0 -> COINS; 1 -> DIAMONDS; 2 -> AI; else -> BUNDLES }
        list.forEachIndexed { i, p ->
            val c = i % 3
            val r = i / 3
            // בשורה השנייה של החבילות (2 פריטים) ממרכזים
            val shift = if (tab == 3 && r == 1) (tw + gap) / 2f else 0f
            val m = Modifier.at(colX[c] + shift, rowY[r], tw, rowH[r])
            val buy = { message = "Purchases open when SnapBoo launches on Google Play" }
            if (tab == 3) BundleTile(p, unit, tw, rowH[r], m, buy) else PackTile(p, unit, tw, rowH[r], m, buy)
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

@Composable
private fun PackTile(p: Pack, unit: Dp, w: Float, h: Float, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.shop_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        OutlinedText(p.amount, fontSize = (unit.value * 50f).sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = unit * 12f))
        // the art fills the space between the amount and the price
        Image(
            painterResource(p.art), null, contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = unit * 66f).size(unit * w * 0.77f, unit * (h - 150f))
        )
        PriceButton(p.price, unit, Modifier.align(Alignment.BottomCenter).padding(bottom = unit * 18f))
        p.badge?.let {
            Image(
                painterResource(it), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopEnd).offset(unit * 22f, unit * 50f).size(unit * 168f, unit * 74f)
            )
        }
    }
}

@Composable
private fun BundleTile(p: Pack, unit: Dp, w: Float, h: Float, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.shop_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        OutlinedText(p.title ?: "", fontSize = (unit.value * 36f).sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = unit * 14f))
        Column(
            verticalArrangement = Arrangement.spacedBy(unit * 2f),
            modifier = Modifier.align(Alignment.TopStart).padding(start = unit * 26f, top = unit * 66f)
        ) {
            for ((icon, text) in p.contents) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(icon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(unit * 34f))
                    Spacer(Modifier.width(unit * 8f))
                    OutlinedText(text, fontSize = (unit.value * 25f).sp)
                }
            }
        }
        Image(
            painterResource(p.art), null, contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = unit * 16f, top = unit * 62f).size(unit * w * 0.4f, unit * (h - 150f))
        )
        PriceButton(p.price, unit, Modifier.align(Alignment.BottomCenter).padding(bottom = unit * 18f))
        p.badge?.let {
            Image(painterResource(it), null, contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.TopEnd).offset(unit * 22f, unit * -20f).size(unit * 160f, unit * 70f))
        }
    }
}

@Composable
private fun PriceButton(price: String, unit: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(unit * 30f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(unit * 250f, unit * 60f)
            .background(Brush.verticalGradient(listOf(Color(0xFF8BF552), Color(0xFF1E9E2E))), shape)
            .border(unit * 3f, Color(0xFF0C5A16), shape)
    ) { OutlinedText(price, fontSize = (unit.value * 40f).sp) }
}
