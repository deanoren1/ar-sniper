package com.arsniper.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** מטבע זהב מצויר ידנית (לא אימוג'י, שמוצג שונה בכל מכשיר) */
@Composable
fun CoinIcon(size: Dp = 22.dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(com.arsniper.R.drawable.icon_coin),
        contentDescription = null,
        modifier = modifier.size(size)
    )
}

/** יהלום: האיור של המשחק */
@Composable
fun DiamondIcon(size: Dp = 22.dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(com.arsniper.R.drawable.icon_gem),
        contentDescription = null,
        modifier = modifier.size(size)
    )
}

/** מונה מטבעות וגם יהלומים בעיצוב ה-HUD החדש: שני תאים עם האייקון שבתמונה והמספר מצויר עליהם */
@Composable
fun CurrencyBar(coins: Int, diamonds: Int, modifier: Modifier = Modifier, flat: Boolean = false, scale: Float = 1f) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy((4 * scale).dp),
        modifier = modifier
    ) {
        HudCurrencyPill(true, coins, flat, scale)
        HudCurrencyPill(false, diamonds, flat, scale)
    }
}

@Composable
private fun HudCurrencyPill(coin: Boolean, value: Int, flat: Boolean, k: Float) {
    androidx.compose.foundation.layout.Box(modifier = Modifier.size(width = (100 * k).dp, height = (46 * k).dp)) {
        GlowPill(Modifier.fillMaxSize(), flat = flat)
        if (coin) CoinIcon(size = (38 * k).dp, modifier = Modifier.align(Alignment.CenterStart).padding(start = (5 * k).dp))
        else DiamondIcon(size = (38 * k).dp, modifier = Modifier.align(Alignment.CenterStart).padding(start = (5 * k).dp))
        Text(
            text = "$value",
            color = Color.White,
            fontSize = (16 * k).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = (49 * k).dp)
        )
    }
}
