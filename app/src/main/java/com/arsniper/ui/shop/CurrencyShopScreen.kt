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
import com.arsniper.ui.components.CurrencyBar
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
 * החנות (מטבעות, יהלומים, קרדיטים של AI וחבילות) לפי ההדמיה הסופית.
 * אין עדיין חיבור לתשלום: לחיצה על מחיר מודיעה שהרכישות ייפתחו כשהמשחק יעלה ל-Google Play.
 */
@Composable
fun CurrencyShopScreen(onBack: () -> Unit, onArmory: () -> Unit, modifier: Modifier = Modifier, initialTab: Int = 0) {
    var tab by remember { mutableStateOf(initialTab.coerceIn(0, 3)) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { if (message != null) { kotlinx.coroutines.delay(2200); message = null } }

    BoxWithConstraints(modifier.fillMaxSize().background(Color(0xFF120A2E))) {
        Image(painterResource(R.drawable.shop_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        val unit: Dp = minOf(maxWidth / DW, maxHeight / DH)
        val offX = (maxWidth - unit * DW) / 2f
        val offY = (maxHeight - unit * DH) / 2f
        fun Modifier.at(x: Float, y: Float, w: Float, h: Float) = this.offset(offX + unit * x, offY + unit * y).size(unit * w, unit * h)

        GameIconButton(GameIcon.Back, onClick = onBack, modifier = Modifier.at(22f, 14f, 96f, 70f), size = unit * 70f)
        Image(painterResource(R.drawable.shop_hdr), null, contentScale = ContentScale.Fit, modifier = Modifier.at(470f, 2f, 420f, 100f))
        CurrencyBar(PlayerProfile.coins, PlayerProfile.diamonds, modifier = Modifier.offset(offX + unit * 1080f, offY + unit * 18f))

        // לשוניות
        val tabs = listOf(
            R.drawable.shop_tab_coins_on to R.drawable.shop_tab_coins_off,
            R.drawable.shop_tab_diamonds_on to R.drawable.shop_tab_diamonds_off,
            R.drawable.shop_tab_ai_on to R.drawable.shop_tab_ai_off,
            R.drawable.shop_tab_bundles_on to R.drawable.shop_tab_bundles_off
        )
        tabs.forEachIndexed { i, (on, off) ->
            val sel = i == tab
            Image(
                painterResource(if (sel) on else off), null, contentScale = ContentScale.Fit,
                modifier = Modifier.at(14f, 120f + i * 96f, if (sel) 312f else 286f, 88f)
                    .clickable(MutableInteractionSource(), null) { tab = i }
            )
        }
        // מעבר לחנות הנשקים
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.at(24f, 508f, 270f, 70f)
                .background(Brush.verticalGradient(listOf(Color(0xFFFF9A3C), Color(0xFFD9561A))), RoundedCornerShape(unit * 35f))
                .border(unit * 3f, Color(0xFFFFD08A), RoundedCornerShape(unit * 35f))
                .clickable(MutableInteractionSource(), null, onClick = onArmory)
        ) { OutlinedText("ARMORY  ›", fontSize = (unit.value * 32f).sp) }
        Image(painterResource(R.drawable.arm_mascot), null, contentScale = ContentScale.Fit, modifier = Modifier.at(0f, 610f, 300f, 325f))

        // כותרת הקטגוריה
        val (headTitle, headSub, headArt) = when (tab) {
            0 -> Triple("COINS", "Upgrade weapons, abilities and more!", R.drawable.shop_coin2)
            1 -> Triple("DIAMONDS", "Get premium items, skins and more!", R.drawable.shop_dia6)
            2 -> Triple("AI CREDITS", "Create AI worlds, filters and special arenas!", R.drawable.shop_ai1)
            else -> Triple("BUNDLES", "Best value packs with coins, diamonds, AI credits and more!", R.drawable.shop_bun1)
        }
        Box(
            Modifier.at(340f, 112f, 1150f, 150f)
                .background(Brush.verticalGradient(listOf(Color(0xFF3C1C86), Color(0xFF1A0C48))), RoundedCornerShape(unit * 40f))
                .border(unit * 4f, Brush.horizontalGradient(listOf(Color(0xFF7A4DFF), Color(0xFFD06BFF), Color(0xFF7A4DFF))), RoundedCornerShape(unit * 40f))
        ) {
            Image(painterResource(headArt), null, contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.CenterStart).padding(start = unit * 40f).size(unit * 200f, unit * 120f))
            Image(painterResource(headArt), null, contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.CenterEnd).padding(end = unit * 40f).size(unit * 200f, unit * 120f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.align(Alignment.Center)) {
                OutlinedText(headTitle, fontSize = (unit.value * 66f).sp, color = Color(0xFFFFD34A))
                OutlinedText(headSub, fontSize = (unit.value * 24f).sp, textAlign = TextAlign.Center)
            }
        }

        val list = when (tab) { 0 -> COINS; 1 -> DIAMONDS; 2 -> AI; else -> BUNDLES }
        list.forEachIndexed { i, p ->
            val c = i % 3
            val r = i / 3
            // בשורה השנייה של החבילות (2 פריטים) ממרכזים
            val shift = if (tab == 3 && r == 1) 185f else 0f
            val m = Modifier.at(350f + shift + c * 375f, 280f + r * 300f, 360f, 286f)
            if (tab == 3) BundleTile(p, unit, m) { message = "Purchases open when SnapBoo launches on Google Play" }
            else PackTile(p, unit, m) { message = "Purchases open when SnapBoo launches on Google Play" }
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

@Composable
private fun PackTile(p: Pack, unit: Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.shop_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        OutlinedText(p.amount, fontSize = (unit.value * 44f).sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = unit * 14f))
        Image(
            painterResource(p.art), null, contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.Center).padding(top = unit * 4f).size(unit * 240f, unit * 130f)
        )
        PriceButton(p.price, unit, Modifier.align(Alignment.BottomCenter).padding(bottom = unit * 18f))
        p.badge?.let {
            Image(painterResource(it), null, contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.TopEnd).offset(unit * 16f, unit * 56f).size(unit * 160f, unit * 66f))
        }
    }
}

@Composable
private fun BundleTile(p: Pack, unit: Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.shop_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        OutlinedText(p.title ?: "", fontSize = (unit.value * 32f).sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = unit * 14f))
        Column(
            verticalArrangement = Arrangement.spacedBy(unit * 2f),
            modifier = Modifier.align(Alignment.CenterStart).padding(start = unit * 26f, top = unit * 6f)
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
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = unit * 18f).size(unit * 140f, unit * 130f)
        )
        PriceButton(p.price, unit, Modifier.align(Alignment.BottomCenter).padding(bottom = unit * 18f))
        p.badge?.let {
            Image(painterResource(it), null, contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.TopEnd).offset(unit * 16f, unit * -18f).size(unit * 150f, unit * 60f))
        }
    }
}

@Composable
private fun PriceButton(price: String, unit: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(unit * 30f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(unit * 270f, unit * 62f)
            .background(Brush.verticalGradient(listOf(Color(0xFF7BF24A), Color(0xFF1E9E2E))), shape)
            .border(unit * 3f, Color(0xFF0C5A16), shape)
    ) { OutlinedText(price, fontSize = (unit.value * 36f).sp) }
}
