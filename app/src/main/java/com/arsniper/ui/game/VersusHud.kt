package com.arsniper.ui.game

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import com.arsniper.R
import com.arsniper.coop.CoopClient
import com.arsniper.coop.RoomSync
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.Goals
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GoldButton
import com.arsniper.ui.components.GreenButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SmallTab
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.components.SystemPanel
import com.arsniper.ui.menu.AvatarCircle
import com.arsniper.ui.menu.num
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.shopMetrics
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.theme.GameType
import com.arsniper.ui.theme.LocalGameFont

private val Blue = Color(0xFF3FA0FF)
private val Red = Color(0xFFFF4F4F)
internal fun teamColor(team: Int) = if (team == 0) Blue else Red

/** the live scores in the corner, the best first, and the clock of TIME ATTACK next to them */
@Composable
internal fun VersusBoard(score: Int, done: Boolean, left: Int, modifier: Modifier) {
    val rows = RoomSync.board(score, done)
    val teams = RoomSync.mode.teams
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.background(Color(0xB3081230), RoundedCornerShape(10.dp)).border(1.dp, Color(0x883F92F0), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                if (teams) {
                    for (t in listOf(0, 1).sortedByDescending { RoomSync.teamScore(rows, it) }) Line(if (t == 0) "BLUE" else "RED", num(RoomSync.teamScore(rows, t)), teamColor(t), mark = rows.first { it.me }.team == t)
                } else for (r in rows) Line(if (r.me) "YOU" else r.name, if (r.left) "left" else num(r.score), if (r.me) Ds.Gold else Color.White, mark = r.me, dim = r.done || r.left)
            }
            if (left >= 0) {
                val hot = left <= 10
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(30.dp).background(Color(0xB3081230), RoundedCornerShape(50)).border(1.dp, if (hot) Red else Color(0x88FFC52E), RoundedCornerShape(50)).padding(start = 4.dp, end = 10.dp)
                ) {
                    Image(painterResource(R.drawable.hi_stopwatch), null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(4.dp))
                    OutlinedText("%d:%02d".format(left / 60, left % 60), fontSize = 17.sp, color = if (hot) Red else Color.White, maxLines = 1, tight = true)
                }
            }
        }
    }
}

@Composable
private fun Line(name: String, value: String, color: Color, mark: Boolean, dim: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(118.dp)) {
        OutlinedText(name, fontSize = 13.sp, color = if (dim) color.copy(alpha = 0.6f) else color, outline = null, maxLines = 1, tight = true, modifier = Modifier.weight(1f))
        OutlinedText(value, fontSize = 14.sp, color = if (mark) Ds.Gold else Color.White, outline = null, maxLines = 1, tight = true)
    }
}

/** the phones wait for each other, so everybody starts at the same moment */
@Composable
internal fun VersusWaiting() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalGameFont provides GameType.Display) {
            OutlinedText("WAITING FOR THE OTHER PLAYERS...", fontSize = 24.sp, maxLines = 1, tight = true, modifier = Modifier.background(Color(0xB3081230), RoundedCornerShape(50)).padding(horizontal = 24.dp, vertical = 10.dp))
        }
    }
}

/** the end: the table, live as long as somebody still plays, then who won and the coins for it */
@Composable
internal fun VersusResult(score: Int, wave: Int, coins: Int, onExit: () -> Unit) {
    var final by remember { mutableStateOf(false) }
    var prize by remember { mutableStateOf(0) }
    val rows = RoomSync.board(score, true)
    LaunchedEffect(Unit) {
        // scores that are still on the way
        kotlinx.coroutines.delay(1500)
        while (!RoomSync.othersDone()) kotlinx.coroutines.delay(300)
        kotlinx.coroutines.delay(700)
        val o = RoomSync.outcome(RoomSync.board(score, true))
        prize = if (RoomSync.others.isEmpty()) 0 else if (o > 0) com.arsniper.game.hunt.HuntRules.WIN_COINS else if (o == 0) com.arsniper.game.hunt.HuntRules.DRAW_COINS else com.arsniper.game.hunt.HuntRules.LOSE_COINS
        PlayerProfile.addCoins(prize)
        PlayerProfile.recordRun(o > 0, wave, coins)
        final = true
    }
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xCC050C26)).clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
            val m = shopMetrics(maxWidth, maxHeight)
            val u = m.u
            val o = RoomSync.outcome(rows)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 18f)) {
                val t = if (!final) "FINISHED!" else if (o > 0) (if (RoomSync.mode.teams) "YOUR TEAM WINS!" else "YOU WIN!") else if (o == 0) "DRAW!" else if (RoomSync.mode.teams) "THE OTHER TEAM WINS" else "${rows.first().name} WINS"
                OutlinedText(t, fontSize = (u * 92f).tsp(), color = if (final && o < 0) Color.White else Ds.Gold, outlineWidth = 12f, maxLines = 1, tight = true)
                SystemPanel(m, Modifier.width(u * 1040f), gold = final && o > 0) {
                    Column(Modifier.fillMaxWidth().padding(u * 26f), verticalArrangement = Arrangement.spacedBy(u * 12f)) {
                        if (RoomSync.mode.teams) Row(horizontalArrangement = Arrangement.spacedBy(u * 20f)) {
                            for (team in 0..1) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(u * 12f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(painterResource(if (team == 0) R.drawable.hi_blue else R.drawable.hi_red), null, modifier = Modifier.size(u * 84f))
                                    Spacer(Modifier.width(u * 14f))
                                    OutlinedText(num(RoomSync.teamScore(rows, team)), fontSize = (u * 62f).tsp(), color = teamColor(team), maxLines = 1, tight = true)
                                }
                                for (r in rows.filter { it.team == team }) ResultRow(m, 0, r)
                            }
                        } else rows.forEachIndexed { i, r -> ResultRow(m, i + 1, r) }
                    }
                }
                if (final) Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedText("+$prize", fontSize = (u * 48f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
                    Spacer(Modifier.width(u * 10f))
                    Image(painterResource(R.drawable.ui_icon_coin), "coins", modifier = Modifier.size(u * 56f))
                } else OutlinedText(if (RoomSync.othersDone()) "Counting the scores..." else "The others are still playing...", fontSize = (u * 38f).tsp(), color = Ds.Muted, maxLines = 1, tight = true)
                GreenButton(m, if (final) "BACK TO THE ROOM" else "LEAVE", u * 520f, u * 104f, onClick = onExit)
            }
        }
    }
}

@Composable
private fun ResultRow(m: ShopMetrics, place: Int, r: RoomSync.Row) {
    val u = m.u
    SystemCard(m, Modifier.fillMaxWidth().height(u * 96f), selected = r.me) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = u * 20f)) {
            if (place > 0) { OutlinedText("$place", fontSize = (u * 48f).tsp(), color = Ds.Gold, maxLines = 1, tight = true); Spacer(Modifier.width(u * 20f)) }
            AvatarCircle(r.avatar, u * 78f, framed = false)
            Spacer(Modifier.width(u * 18f))
            BoxWithConstraints(Modifier.weight(1f)) { OutlinedText(r.name, fontSize = fitFont(r.name, u * 42f, maxWidth), maxLines = 1, tight = true) }
            if (r.left) OutlinedText("left", fontSize = (u * 32f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
            else {
                if (!r.done) { OutlinedText("playing", fontSize = (u * 28f).tsp(), color = Color(0xFF7BEB58), outline = null, maxLines = 1, tight = true); Spacer(Modifier.width(u * 14f)) }
                OutlinedText(num(r.score), fontSize = (u * 48f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
            }
        }
    }
}

/** screenshots only */
@Composable
internal fun VersusShots() {
    Box(Modifier.fillMaxSize().background(Color(0xFF335577))) {
        VersusResult(1740, 6, 300) {}
        VersusBoard(1740, false, 74, Modifier.padding(start = 16.dp, top = 8.dp))
    }
}
