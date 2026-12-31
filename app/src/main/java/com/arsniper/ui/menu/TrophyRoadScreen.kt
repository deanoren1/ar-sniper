package com.arsniper.ui.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.ui.components.AlertDot
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.GoldButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.softGlow
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.ShopSafeArea
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.theme.GameType
import com.arsniper.ui.theme.LocalGameFont
import kotlinx.coroutines.launch

/** the picture of a Trophy Road reward */
internal fun rewardArt(r: PlayerProfile.RoadReward): Int = when {
    r.coins >= 1000 -> R.drawable.shop_coin3
    r.coins > 0 -> R.drawable.shop_coin1
    r.cards > 0 -> R.drawable.hi_cards
    r.item == "smg" -> R.drawable.arm_w_smg
    r.item == "rocket_pod" -> R.drawable.arm_w_rocket_pod
    r.item == "skin_jungle" -> R.drawable.arm_w_skin_jungle
    r.item == "skin_galaxy" -> R.drawable.arm_w_skin_galaxy
    r.flag == "frame_gold" -> R.drawable.ds_frame
    else -> R.drawable.ds_medal
}

/** two lines at most: "JUNGLE / SKIN", "3 AI / CARDS" */
private fun rewardLines(title: String): List<String> = title.substringAfter(": ").split(' ').let { w -> if (w.size > 1) listOf(w.dropLast(1).joinToString(" "), w.last()) else w }

/**
 * TROPHY ROAD (Dean's mockup, 31 Dec): a road that scrolls sideways, a card for every reward and its node on the line under it.
 * Rewards open by the best trophy count and stay for good (they have to be claimed). Below: the present rank and the next reward.
 */
@Composable
fun TrophyRoadScreen(onBack: () -> Unit, onShop: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    PlayerProfile.revision.hashCode()
    val road = PlayerProfile.ROAD
    val start = remember { road.indices.firstOrNull { !PlayerProfile.roadClaimed(it) }?.let { maxOf(0, it - 1) } ?: 0 }
    val state = rememberLazyListState(start)
    val scope = rememberCoroutineScope()
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        Box(modifier.fillMaxSize().background(Color(0xFF041B78))) {
            Image(painterResource(R.drawable.hub_road_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            ShopSafeArea { m ->
                val u = m.u
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(u * 226f))
                    OutlinedText("Earn trophies in the journey and unlock awesome rewards!", fontSize = (u * 32f).tsp(), maxLines = 1, tight = true)
                    Spacer(Modifier.height(u * 16f))
                    Road(m, state, Modifier.fillMaxWidth().weight(1f))
                    Spacer(Modifier.height(u * 14f))
                    Row(horizontalArrangement = Arrangement.spacedBy(u * 44f), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(u * 122f)) {
                        val (f, t) = trophyBar()
                        LabelBar(m, f, "$t TROPHIES", gold = true, modifier = Modifier.width(m.w * 0.37f), h = u * 92f) { h -> Image(painterResource(R.drawable.trophy_gold), null, modifier = Modifier.size(h * 1.16f)) }
                        NextReward(m) { i -> scope.launch { state.animateScrollToItem(maxOf(0, i - 1)) } }
                    }
                    Spacer(Modifier.height(m.gutter + u * 8f))
                }
                // the header lies over the picture: back, the painted title in the middle, the counters
                Image(painterResource(R.drawable.hub_road_title), "Trophy Road", contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.TopCenter).padding(top = u * 10f).height(u * 212f))
                CompositionLocalProvider(LocalGameFont provides GameType.Family) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = u * 14f).fillMaxWidth().height(56.dp).padding(horizontal = m.gutter)) {
                        GameIconButton(GameIcon.Back, onClick = onBack, style = com.arsniper.ui.theme.GameButtonStyle.Primary, size = 56.dp)
                        Spacer(Modifier.weight(1f))
                        CurrencyBar(PlayerProfile.coins, PlayerProfile.diamonds, onPlus = onShop)
                    }
                }
            }
        }
    }
}

/** the reward to work for: the first one that is not open yet; a tap scrolls the road to it */
@Composable
private fun NextReward(m: ShopMetrics, onClick: (Int) -> Unit) {
    val u = m.u
    val best = PlayerProfile.trophiesBest
    val i = PlayerProfile.ROAD.indices.firstOrNull { best < PlayerProfile.ROAD[it].at }
    val shape = RoundedCornerShape(u * 32f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.width(m.w * 0.31f).fillMaxHeight()
            .background(Brush.verticalGradient(listOf(Color(0xF0123A8C), Color(0xF0081C50))), shape).border(u * 5f, Color(0xFF4FA8FF), shape)
            .clickable(remember { MutableInteractionSource() }, null) { onClick(i ?: PlayerProfile.ROAD.size - 1) }.padding(horizontal = u * 18f, vertical = u * 8f)
    ) {
        Image(painterResource(if (i == null) R.drawable.hi_laurel else rewardArt(PlayerProfile.ROAD[i])), null, contentScale = ContentScale.Fit, modifier = Modifier.width(u * 150f).fillMaxHeight())
        Spacer(Modifier.width(u * 14f))
        BoxWithConstraints(Modifier.weight(1f)) {
            val w = maxWidth
            Column {
                OutlinedText("NEXT REWARD", fontSize = (u * 24f).tsp(), color = Color(0xFF5FD8FF), maxLines = 1, tight = true)
                val t = if (i == null) "ALL OPEN" else PlayerProfile.ROAD[i].title.substringAfter(": ")
                OutlinedText(t, fontSize = fitFont(t, u * 36f, w), maxLines = 1, tight = true)
                val g = if (i == null) "You did it!" else "${num(PlayerProfile.ROAD[i].at - best)} trophies to go"
                OutlinedText(g, fontSize = fitFont(g, u * 27f, w), color = Ds.Gold, maxLines = 1, tight = true)
            }
        }
        Chevron(u * 44f)
    }
}

@Composable
private fun Road(m: ShopMetrics, state: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier) {
    val u = m.u
    val best = PlayerProfile.trophiesBest
    val road = PlayerProfile.ROAD
    BoxWithConstraints(modifier) {
        val gap = u * 26f
        val side = m.gutter + u * 14f
        // about five and a half cards: the cut one shows that the road goes on. On wide phones the cards keep their shape
        val lineH = u * 122f
        val ch = maxHeight - lineH - u * 26f
        val cw = minOf((maxWidth - side - gap * 5f) / 5.4f, ch * 0.78f)
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = side), modifier = Modifier.fillMaxSize()) {
            items(road.size) { i ->
                val r = road[i]
                val claimed = PlayerProfile.roadClaimed(i)
                val ready = PlayerProfile.roadReady(i)
                val reached = best >= r.at
                Column(Modifier.width(cw + gap)) {
                    Box(Modifier.size(cw, ch + u * 22f).padding(top = u * 14f)) {
                        val shape = RoundedCornerShape(u * 36f)
                        val rim = if (ready) Color(0xFFFFE45A) else if (claimed) Color(0xFF35D67C) else Color(0xFF3F8EF0)
                        // the little pointer to the node on the line
                        Canvas(Modifier.align(Alignment.BottomCenter).size(u * 46f, u * 22f)) {
                            drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close() }, rim)
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.size(cw, ch - u * 14f).then(if (ready) Modifier.softGlow(Color(0xFFFFD23C), u * 36f) else Modifier)
                                .background(
                                    if (ready) Brush.radialGradient(listOf(Color(0xFFC88A1E), Color(0xFF3A2A50), Color(0xFF17204A)))
                                    else if (claimed) Brush.verticalGradient(listOf(Color(0xF0105050), Color(0xF00A2E48)))
                                    else Brush.verticalGradient(listOf(Color(0xF0123478), Color(0xF0081C4C))), shape
                                )
                                .border(u * (if (ready) 9f else 5f), rim, shape).padding(horizontal = u * 14f, vertical = u * 16f)
                        ) {
                            Image(painterResource(rewardArt(r)), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().weight(1f))
                            val lines = rewardLines(r.title)
                            val fs = lines.minOf { l -> fitFont(l, u * 38f, cw - u * 34f).value }
                            Box(Modifier.height(u * 92f), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { for (l in lines) OutlinedText(l, fontSize = fs.sp, maxLines = 1, tight = true) }
                            }
                            Spacer(Modifier.height(u * 6f))
                            val bw = cw - u * 40f
                            val bh = u * 70f
                            if (ready) GoldButton(m, "CLAIM", bw, bh, dark = false) { PlayerProfile.claimRoad(i) }
                            else Box(
                                Modifier.size(bw, bh).background(
                                    if (claimed) Brush.verticalGradient(listOf(Color(0xFF3CC85E), Color(0xFF178A34))) else Brush.verticalGradient(listOf(Color(0xFF6480C0), Color(0xFF3C5596))), RoundedCornerShape(50)
                                ), contentAlignment = Alignment.Center
                            ) {
                                if (claimed) OutlinedText("CLAIMED", fontSize = fitFont("CLAIMED", bh * 0.46f, bw * 0.84f), maxLines = 1, tight = true)
                                else Image(painterResource(R.drawable.hi_lock), "Locked", modifier = Modifier.size(bh * 0.8f))
                            }
                        }
                        if (claimed) CheckDot(u * 62f, Modifier.align(Alignment.TopEnd)) else if (ready) AlertDot(u * 56f, Modifier.align(Alignment.TopEnd))
                    }
                    // this reward's piece of the line: from the previous node to this one, and half way on
                    Box(Modifier.width(cw + gap).height(u * 54f)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cx = cw.toPx() / 2f
                        val y = size.height / 2f
                        val t = u.toPx() * 24f
                        val step = size.width
                        val prevAt = if (i == 0) 0 else road[i - 1].at
                        val x0 = if (i == 0) 0f else cx - step
                        val seg = ((best - prevAt).toFloat() / (r.at - prevAt)).coerceIn(0f, 1f)
                        val end = if (i == road.size - 1) cx else step
                        fun bar(c: Brush, a: Float, b: Float, h: Float) = drawRect(c, Offset(a, y - h / 2f), Size(b - a, h))
                        bar(androidx.compose.ui.graphics.SolidColor(Color(0xFF06205E)), 0f, end, t * 1.36f)
                        bar(Brush.verticalGradient(listOf(Color(0xFF86AEEA), Color(0xFF4C74BC)), y - t / 2f, y + t / 2f), 0f, end, t)
                        val gold = Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom), y - t / 2f, y + t / 2f)
                        val gx = x0 + (cx - x0) * seg
                        if (gx > 0f) bar(gold, 0f, gx, t)
                        if (i < road.size - 1) {
                            val nseg = ((best - r.at).toFloat() / (road[i + 1].at - r.at)).coerceIn(0f, 1f)
                            if (nseg > 0f) bar(gold, cx, minOf(step, cx + step * nseg), t)
                        }
                        if (i == 0) drawRoundRect(if (gx > 0f) gold else androidx.compose.ui.graphics.SolidColor(Color(0xFF6E93D4)), Offset(-t * 0.5f, y - t / 2f), Size(t, t), CornerRadius(t / 2f))
                        if (!claimed) {
                            val rad = size.height / 2f
                            drawCircle(Color(0xFF06205E), rad, Offset(cx, y))
                            drawCircle(if (reached) Ds.Gold else Color(0xFF9CC2F8), rad * 0.88f, Offset(cx, y))
                            drawCircle(if (reached) Color(0xFFFFF6D0) else Color(0xFF16449E), rad * 0.52f, Offset(cx, y))
                        }
                    }
                    if (claimed) CheckDot(u * 54f, Modifier.padding(start = cw / 2f - u * 27f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.width(cw).height(u * 58f)) {
                        Image(painterResource(R.drawable.trophy_gold), null, modifier = Modifier.size(u * 48f))
                        Spacer(Modifier.width(u * 8f))
                        OutlinedText(num(r.at), fontSize = (u * 42f).tsp(), color = if (ready) Ds.Gold else Color.White, maxLines = 1, tight = true)
                    }
                }
            }
        }
    }
}
