package com.arsniper.ui.menu

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.arsniper.R
import com.arsniper.coop.RoomSync
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.Goals
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.GoldButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SmallTab
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.ShopSafeArea
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.theme.GameType
import com.arsniper.ui.theme.LocalGameFont

/** the frame of the multiplayer screens (Dean's mockups, 31 Dec): the jungle behind, back and logo on the left, the title in its gold pill */
@Composable
internal fun MultiFrame(
    title: String, onBack: () -> Unit, modifier: Modifier = Modifier, end: @Composable (ShopMetrics) -> Unit = {},
    under: (@Composable (ShopMetrics) -> Unit)? = null, content: @Composable BoxScope.(ShopMetrics) -> Unit
) {
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        Box(modifier.fillMaxSize().background(Color(0xFF0A3E8C))) {
            Image(painterResource(R.drawable.hub_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color(0x330A1A48)))
            ShopSafeArea { m ->
                val u = m.u
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(u * 8f))
                    BoxWithConstraints(Modifier.fillMaxWidth().height(maxOf(60.dp, u * 116f)).padding(horizontal = m.gutter)) {
                        val h = maxHeight
                        val mw = maxWidth
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
                            CompositionLocalProvider(LocalGameFont provides GameType.Family) {
                                GameIconButton(GameIcon.Back, onClick = onBack, style = com.arsniper.ui.theme.GameButtonStyle.Primary, size = 56.dp)
                            }
                            Spacer(Modifier.width(u * 24f))
                            // the logo shows where there is room for it (not on 4:3 and 16:10)
                            if (mw > u * 1880f) Image(painterResource(R.drawable.cg_logo), "SnapBoo", contentScale = ContentScale.Fit, modifier = Modifier.size(u * 320f, u * 80f))
                            Spacer(Modifier.weight(1f))
                            CompositionLocalProvider(LocalGameFont provides GameType.Family) { end(m) }
                        }
                        val shape = RoundedCornerShape(50)
                        // wide screens: the pill in the middle of the screen; narrow ones: a little to the left, clear of the counters
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.align(if (mw > u * 1700f) Alignment.Center else Alignment.CenterStart).padding(start = if (mw > u * 1700f) u * 0f else 72.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.height(if (under == null) h * 0.86f else h * 0.68f).background(Color(0xFF04102E), shape).padding(u * 5f)
                                    .background(Brush.verticalGradient(listOf(Ds.GoldTop, Ds.GoldBottom)), shape).padding(u * 6f)
                                    .background(Brush.verticalGradient(listOf(Color(0xFF15204E), Color(0xFF060D2A))), shape).padding(horizontal = u * 34f)
                            ) {
                                Image(painterResource(R.drawable.hi_friends), null, modifier = Modifier.size(u * 78f))
                                Spacer(Modifier.width(u * 18f))
                                OutlinedText(title, fontSize = (u * 54f).tsp(), outlineWidth = 9f, maxLines = 1, tight = true)
                            }
                            if (under != null) Box(Modifier.offset(y = -u * 8f)) { under(m) }
                        }
                    }
                    Spacer(Modifier.height(u * 12f))
                    Box(Modifier.fillMaxWidth().weight(1f).padding(start = m.gutter + u * 12f, end = m.gutter + u * 12f, bottom = m.gutter)) { content(m) }
                }
            }
        }
    }
}

/** MULTIPLAYER (Dean's mockup, 31 Dec): CO-OP, VERSUS and TEAM VERSUS, each with CREATE ROOM and JOIN ROOM */
@Composable
fun MultiplayerScreen(onBack: () -> Unit, onRoom: (mode: RoomSync.Mode, join: Boolean) -> Unit, onShop: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    // VERSUS: which of its two games the room opens with (it can be changed in the room too)
    var versus by rememberSaveable { mutableStateOf(RoomSync.Mode.Endless) }
    MultiFrame("MULTIPLAYER", onBack, modifier, end = { CurrencyBar(PlayerProfile.coins, PlayerProfile.diamonds, onPlus = onShop) }) { m ->
        val u = m.u
        Row(horizontalArrangement = Arrangement.spacedBy(u * 20f), modifier = Modifier.fillMaxSize()) {
            val w = Modifier.weight(1f)
            ModeCard(m, "CO-OP", "PLAY TOGETHER", R.drawable.mp_coop, Color(0xFF39A8FF), Color(0xFF0B4FC4), Color(0xFF082A6E), w, { onRoom(RoomSync.Mode.Coop, false) }, { onRoom(RoomSync.Mode.Coop, true) }) {
                Chip(m, R.drawable.hi_friends, "2-3", "PLAYERS", Modifier.weight(0.8f))
                Chip(m, R.drawable.hi_arc, "VIEW MODE", "NORMAL • 180° • 360°", Modifier.weight(1.4f), goldSub = true)
            }
            ModeCard(m, "VERSUS", "COMPETE FOR THE HIGHEST SCORE", R.drawable.mp_versus, Color(0xFFB767FF), Color(0xFF6A1FD8), Color(0xFF34107E), w, { onRoom(versus, false) }, { onRoom(versus, true) }) {
                Chip(m, R.drawable.hi_friends, "1v1", "OR MORE", Modifier.weight(0.95f))
                Chip(m, R.drawable.hi_infinity, "ENDLESS", "WAVES", Modifier.weight(1f), on = versus == RoomSync.Mode.Endless) { versus = RoomSync.Mode.Endless }
                Chip(m, R.drawable.hi_stopwatch, "TIME", "ATTACK", Modifier.weight(1f), on = versus == RoomSync.Mode.Time) { versus = RoomSync.Mode.Time }
            }
            ModeCard(m, "TEAM VERSUS", "2v2 TEAM BATTLE", R.drawable.mp_team, Color(0xFFFFA02E), Color(0xFFC4560A), Color(0xFF5E2606), w, { onRoom(RoomSync.Mode.Team, false) }, { onRoom(RoomSync.Mode.Team, true) }) {
                Chip(m, R.drawable.hi_friends, "4 PLAYERS", "2 vs 2", Modifier.weight(1f))
                Chip(m, R.drawable.hi_stopwatch, "TIME ATTACK", "3 minutes", Modifier.weight(1.1f))
            }
        }
    }
}

@Composable
private fun ModeCard(
    m: ShopMetrics, title: String, sub: String, @DrawableRes art: Int, rim: Color, plate: Color, deep: Color, modifier: Modifier,
    onCreate: () -> Unit, onJoin: () -> Unit, chips: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val u = m.u
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val w = maxWidth
        val shape = RoundedCornerShape(u * 52f)
        Column(
            Modifier.fillMaxSize().padding(top = u * 22f).background(Color(0xFF04102E), shape).padding(u * 5f)
                .background(Brush.verticalGradient(listOf(rim, plate)), RoundedCornerShape(u * 48f)).padding(u * 10f)
                .clip(RoundedCornerShape(u * 38f)).background(deep)
        ) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Image(painterResource(art), null, contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter, modifier = Modifier.fillMaxSize())
                // the art melts into the dark lower part
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(u * 60f).background(Brush.verticalGradient(listOf(Color.Transparent, deep))))
                OutlinedText(
                    sub, fontSize = fitFont(sub, u * 40f, w - u * 90f), color = Color(0xFFFFE23C), outlineWidth = 8f, maxLines = 1, tight = true,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = u * 72f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(u * 10f), modifier = Modifier.fillMaxWidth().padding(horizontal = u * 14f).height(u * 92f), content = chips)
            Row(horizontalArrangement = Arrangement.spacedBy(u * 14f), modifier = Modifier.fillMaxWidth().padding(u * 14f).height(u * 124f)) {
                RoomButton(m, R.drawable.hi_create, "CREATE", "ROOM", true, Modifier.weight(1f), onCreate)
                RoomButton(m, R.drawable.hi_join, "JOIN", "ROOM", false, Modifier.weight(1f), onJoin)
            }
        }
        // the title plate sits on the edge of the card
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.TopCenter).size(w * 0.68f, u * 96f).background(Color(0xFF04102E), RoundedCornerShape(u * 40f)).padding(u * 4f)
                .background(rim, RoundedCornerShape(u * 36f)).padding(u * 6f).background(Brush.verticalGradient(listOf(plate, plate.copy(red = plate.red * 0.7f, green = plate.green * 0.7f, blue = plate.blue * 0.7f))), RoundedCornerShape(u * 30f))
        ) { OutlinedText(title, fontSize = fitFont(title, u * 62f, w * 0.68f - u * 40f), outlineWidth = 10f, maxLines = 1, tight = true) }
    }
}

/** a small fact, or a choice when it has [onClick]: the chosen one has a gold rim */
@Composable
private fun Chip(m: ShopMetrics, @DrawableRes icon: Int, a: String, b: String, modifier: Modifier, goldSub: Boolean = false, on: Boolean = false, onClick: (() -> Unit)? = null) {
    val u = m.u
    val shape = RoundedCornerShape(u * 24f)
    BoxWithConstraints(
        modifier.fillMaxHeight().background(if (on) Color(0xCC5A3A08) else Color(0x99050E30), shape).border(u * (if (on) 6f else 3f), if (on) Ds.Gold else Color(0x88BFD6FF), shape)
            .then(if (onClick != null) Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onClick) else Modifier).padding(horizontal = u * 8f),
        contentAlignment = Alignment.Center
    ) {
        val ic = minOf(u * 60f, maxWidth * 0.32f)
        val tw = maxWidth - ic - u * 8f
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(icon), null, modifier = Modifier.size(ic))
            Spacer(Modifier.width(u * 6f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedText(a, fontSize = fitFont(a, u * 31f, tw), outlineWidth = 5f, maxLines = 1, tight = true)
                OutlinedText(b, fontSize = fitFont(b, u * 27f, tw), color = if (goldSub) Color(0xFFFFE23C) else Color.White, outlineWidth = 5f, maxLines = 1, tight = true)
            }
        }
    }
}

/** green (create) or blue (join) button with an icon and two lines */
@Composable
internal fun RoomButton(m: ShopMetrics, @DrawableRes icon: Int, a: String, b: String, green: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val u = m.u
    val shape = RoundedCornerShape(u * 34f)
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxHeight().background(if (green) Color(0xFF07420F) else Color(0xFF08235C), shape).padding(bottom = u * 8f)
            .background(Brush.verticalGradient(if (green) listOf(Color(0xFF6FE04A), Color(0xFF1C9A28)) else listOf(Color(0xFF4DB8FF), Color(0xFF1560E0))), shape)
            .border(u * 4f, if (green) Color(0xFFB8FF9A) else Color(0xFFA6E0FF), shape).clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) {
        val ic = minOf(u * 82f, maxWidth * 0.36f)
        val tw = maxWidth - ic - u * 34f
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(icon), null, modifier = Modifier.size(ic))
            Spacer(Modifier.width(u * 12f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val f = minOf(fitFont(a, u * 42f, tw).value, fitFont(b, u * 42f, tw).value).sp
                OutlinedText(a, fontSize = f, outlineWidth = 7f, maxLines = 1, tight = true)
                if (b.isNotEmpty()) OutlinedText(b, fontSize = f, outlineWidth = 7f, maxLines = 1, tight = true)
            }
        }
    }
}
