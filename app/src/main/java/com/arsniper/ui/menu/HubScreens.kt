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
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Goals
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GoldButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SmallTab
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp
import com.arsniper.game.progress.Goal
import com.arsniper.ui.components.AlertDot
import com.arsniper.ui.components.BlueButton
import com.arsniper.ui.components.GreenButton
import com.arsniper.ui.components.MiniBar
import com.arsniper.ui.components.SystemPanel
import com.arsniper.ui.components.SystemScreen

/** one row of REWARDS, MESSAGES and DAILY QUESTS: icon, title and text (or a bar), and what stands on the right */
@Composable
private fun HubRow(
    m: ShopMetrics, @DrawableRes icon: Int, title: String, text: String?, height: Dp, purple: Boolean = false, gold: Boolean = false,
    modifier: Modifier = Modifier, middle: @Composable () -> Unit = {}, right: @Composable () -> Unit
) {
    val u = m.u
    val shape = RoundedCornerShape(u * 32f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(height)
            .background(Brush.verticalGradient(if (purple) listOf(Color(0xFF3B2490), Color(0xFF1D1158)) else listOf(Color(0xFF12397F), Color(0xFF0A1F50))), shape)
            .border(u * 5f, if (gold) Ds.Gold else if (purple) Color(0xFF9A62F5) else Color(0xFF3F92F0), shape).padding(horizontal = u * 24f)
    ) {
        Image(painterResource(icon), null, modifier = Modifier.size(minOf(height * 0.86f, u * 170f)))
        Spacer(Modifier.width(u * 26f))
        BoxWithConstraints(Modifier.weight(1f)) {
            val w = maxWidth
            Column {
                OutlinedText(title, fontSize = fitFont(title, u * 42f, w), maxLines = 1, tight = true)
                if (text != null) OutlinedText(text, fontSize = fitFont(text, u * 29f, w), color = Color(0xFF8FC4FF), outline = null, maxLines = 1, tight = true)
                middle()
            }
        }
        Spacer(Modifier.width(u * 20f))
        right()
    }
}

/** the prize of a row: coins, gems or anything with a picture, the amount at the bottom of the tile */
@Composable
private fun Prize(m: ShopMetrics, @DrawableRes art: Int, text: String, h: Dp) {
    val shape = RoundedCornerShape(m.u * 22f)
    Box(Modifier.padding(end = m.u * 14f).size(h * 1.08f, h).background(Color(0x99081440), shape).border(m.u * 3f, Color(0x663F92F0), shape)) {
        Image(painterResource(art), null, contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.TopCenter).padding(top = h * 0.06f).height(h * 0.66f).fillMaxWidth())
        OutlinedText(text, fontSize = fitFont(text, h * 0.32f, h * 0.98f), maxLines = 1, tight = true, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = h * 0.02f))
    }
}

@Composable
private fun Prizes(m: ShopMetrics, coins: Int, gems: Int, h: Dp) {
    if (coins > 0) Prize(m, R.drawable.shop_coin1, num(coins), h)
    if (gems > 0) Prize(m, R.drawable.ui_icon_gem, num(gems), h)
}

@Composable
private fun Empty(m: ShopMetrics, @DrawableRes art: Int, text: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(art), null, modifier = Modifier.size(m.u * 230f))
        Spacer(Modifier.height(m.u * 16f))
        OutlinedText(text, fontSize = (m.u * 38f).tsp(), maxLines = 1, tight = true)
    }
}

/**
 * REWARDS (Dean's mockup, 31 Dec). CLAIM: everything that waits (daily reward, Trophy Road, quests, goals).
 * GOALS: all the goals with their progress. HISTORY: what was claimed and when.
 */
@Composable
fun RewardsScreen(onBack: () -> Unit, onShop: (() -> Unit)? = null, initialTab: Int = 0, modifier: Modifier = Modifier) {
    PlayerProfile.revision.hashCode()
    androidx.compose.runtime.LaunchedEffect(Unit) { PlayerHub.rollDay() }
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    SystemScreen("REWARDS", PlayerProfile.coins, PlayerProfile.diamonds, onBack, modifier, icon = R.drawable.hi_gift, art = R.drawable.hub_soft_bg, onShop = onShop) { m ->
        val u = m.u
        val waiting = PlayerHub.waiting()
        Column(Modifier.fillMaxSize()) {
            Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.fillMaxWidth().padding(horizontal = u * 40f)) {
                listOf(if (waiting > 0) "CLAIM ($waiting)" else "CLAIM", "GOALS", "HISTORY").forEachIndexed { i, t ->
                    val on = tab == i
                    val shape = RoundedCornerShape(topStart = u * 30f, topEnd = u * 30f)
                    Box(Modifier.weight(1f)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth().height(u * 84f)
                                .background(Brush.verticalGradient(if (on) listOf(Ds.GoldTop, Ds.GoldBottom) else listOf(Color(0xFF1A4CA8), Color(0xFF0C2766))), shape)
                                .border(u * 4f, if (on) Color(0xFFFFF3B0) else Color(0xFF3F92F0), shape)
                                .clickable(remember { MutableInteractionSource() }, null) { tab = i }
                        ) { OutlinedText(t, fontSize = (u * 42f).tsp(), color = if (on) Ds.DarkText else Color.White, outline = if (on) null else Color(0xFF0A1230), maxLines = 1, tight = true) }
                        if (i == 0 && waiting > 0) AlertDot(u * 48f, Modifier.align(Alignment.TopEnd))
                    }
                }
            }
            SystemPanel(m, Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.fillMaxSize().padding(u * 20f).clip(RoundedCornerShape(u * 32f))) {
                    when (tab) {
                        0 -> ClaimList(m)
                        1 -> GoalList(m)
                        else -> HistoryList(m)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClaimList(m: ShopMetrics) {
    val u = m.u
    val h = u * 166f
    val bw = u * 260f
    val bh = u * 100f
    if (PlayerHub.waiting() == 0) { Empty(m, R.drawable.hi_chest, "Nothing to claim now. Come back tomorrow!"); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(u * 14f)) {
        if (PlayerHub.loginReady()) {
            val (c, g) = PlayerHub.loginReward()
            HubRow(m, R.drawable.hi_chest, "Daily reward", "Day ${PlayerHub.loginDay() + 1} of 7. Come every day for more!", h, purple = true) {
                Prizes(m, c, g, h * 0.78f); GreenButton(m, "CLAIM", bw, bh) { PlayerHub.claimLogin() }
            }
        }
        for (i in PlayerProfile.ROAD.indices) if (PlayerProfile.roadReady(i)) {
            val r = PlayerProfile.ROAD[i]
            HubRow(m, R.drawable.hi_laurel, "Trophy Road", "You reached ${num(r.at)} trophies!", h, purple = true) {
                Prize(m, rewardArt(r), if (r.coins > 0) num(r.coins) else r.title.substringAfter(": ").lowercase().replaceFirstChar { it.uppercase() }, h * 0.78f)
                GreenButton(m, "CLAIM", bw, bh) { PlayerProfile.claimRoad(i) }
            }
        }
        if (PlayerHub.bonusReady()) HubRow(m, R.drawable.hi_gift, "Daily quest bonus", "You finished all the daily quests!", h, purple = true) {
            Prizes(m, 0, PlayerHub.BONUS_GEMS, h * 0.78f); GreenButton(m, "CLAIM", bw, bh) { PlayerHub.claimBonus() }
        }
        for (q in PlayerHub.quests()) if (PlayerHub.questReady(q)) HubRow(m, R.drawable.hi_calendar, "Daily quest", q.title, h, purple = true) {
            Prizes(m, q.coins, 0, h * 0.78f); GreenButton(m, "CLAIM", bw, bh) { PlayerHub.claimQuest(q) }
        }
        for (g in Goals.all) if (PlayerProfile.canClaim(g)) HubRow(m, R.drawable.hi_shield, "Goal reached", g.title, h, purple = true) {
            Prizes(m, g.reward.coins, g.reward.gems, h * 0.78f); GreenButton(m, "CLAIM", bw, bh) { PlayerProfile.claim(g) }
        }
    }
}

@Composable
private fun GoalList(m: ShopMetrics) {
    val u = m.u
    val h = u * 150f
    // first what can be claimed, then the open ones, the finished ones last
    val goals: List<Goal> = Goals.all.sortedBy { if (PlayerProfile.canClaim(it)) 0 else if (PlayerProfile.isClaimed(it)) 2 else 1 }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(u * 14f)) {
        for (g in goals) {
            val v = PlayerProfile.metricValue(g.metric).coerceAtMost(g.target)
            val icon = when (g.metric) {
                com.arsniper.game.progress.GoalMetric.Games -> R.drawable.hi_target
                com.arsniper.game.progress.GoalMetric.Wins -> R.drawable.trophy_gold
                com.arsniper.game.progress.GoalMetric.BestWave -> R.drawable.hi_flame
                com.arsniper.game.progress.GoalMetric.Stars -> R.drawable.arm_star
                com.arsniper.game.progress.GoalMetric.Photos -> R.drawable.hi_photo
            }
            HubRow(m, icon, g.title, null, h, middle = { MiniBar(m, v.toFloat() / g.target, "$v / ${g.target}", u * 44f, Modifier.fillMaxWidth().padding(top = u * 6f)) }) {
                Prizes(m, g.reward.coins, g.reward.gems, h * 0.78f)
                Box(Modifier.width(u * 230f), contentAlignment = Alignment.Center) {
                    if (PlayerProfile.isClaimed(g)) CheckDot(u * 78f)
                    else if (PlayerProfile.canClaim(g)) GreenButton(m, "CLAIM", u * 230f, u * 92f) { PlayerProfile.claim(g) }
                    else Image(painterResource(R.drawable.hi_lock), "Not yet", modifier = Modifier.size(u * 74f))
                }
            }
        }
    }
}

private val WHEN = java.text.SimpleDateFormat("MMM d", java.util.Locale.US)

@Composable
private fun HistoryList(m: ShopMetrics) {
    val u = m.u
    val list = PlayerHub.history()
    if (list.isEmpty()) { Empty(m, R.drawable.hi_gift, "The rewards you claim will show here"); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(u * 12f)) {
        for (c in list) HubRow(m, R.drawable.hi_gift, c.title, null, u * 116f) {
            Prizes(m, c.coins, c.gems, u * 92f)
            Box(Modifier.width(u * 130f), contentAlignment = Alignment.CenterEnd) { OutlinedText(WHEN.format(java.util.Date(c.at)), fontSize = (u * 32f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true) }
        }
    }
}

/** MESSAGES (Dean's mockup, 31 Dec): the news of the game; the new ones have a red dot and a gold rim, a tap reads them */
@Composable
fun MessagesScreen(onBack: () -> Unit, onRewards: () -> Unit, onShop: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    PlayerProfile.revision.hashCode()
    SystemScreen("MESSAGES", PlayerProfile.coins, PlayerProfile.diamonds, onBack, modifier, icon = R.drawable.hi_mail, art = R.drawable.hub_soft_bg, onShop = onShop) { m ->
        val u = m.u
        // what was new when the screen opened keeps its dot until the player leaves
        val fresh = remember { PlayerHub.MESSAGES.filter { !PlayerHub.isRead(it) }.map { it.id }.toSet() }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { PlayerHub.MESSAGES.forEach { PlayerHub.read(it) } } }
        SystemPanel(m, Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(u * 24f).clip(RoundedCornerShape(u * 32f)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(u * 16f)) {
                val waiting = PlayerHub.waiting()
                if (waiting > 0) HubRow(
                    m, R.drawable.hi_chest, if (waiting == 1) "A reward is waiting" else "$waiting rewards are waiting", "Claim them before you play.", u * 158f, gold = true
                ) { BlueButton(m, "OPEN", u * 230f, u * 92f, onClick = onRewards) }
                for (msg in PlayerHub.MESSAGES) {
                    val new = msg.id in fresh
                    HubRow(m, drawableId("hi_" + msg.icon), msg.title, msg.text, u * 158f, gold = new) {
                        OutlinedText(msg.date, fontSize = (u * 34f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
                        Box(Modifier.width(u * 56f), contentAlignment = Alignment.CenterEnd) { if (new) AlertDot(u * 36f, text = "") }
                    }
                }
            }
        }
    }
}

/** DAILY QUESTS (Dean's mockup, 31 Dec): the day's progress and its bonus on the left, the three quests on the right */
@Composable
fun QuestsScreen(onBack: () -> Unit, onPlay: () -> Unit, onRewards: () -> Unit = {}, onShop: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    PlayerProfile.revision.hashCode()
    androidx.compose.runtime.LaunchedEffect(Unit) { PlayerHub.rollDay() }
    SystemScreen("DAILY QUESTS", PlayerProfile.coins, PlayerProfile.diamonds, onBack, modifier, icon = R.drawable.hi_calendar, art = R.drawable.hub_soft_bg, onShop = onShop) { m ->
        val u = m.u
        val quests = PlayerHub.quests()
        val done = quests.count { PlayerHub.questDone(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(u * 26f), modifier = Modifier.fillMaxSize().padding(horizontal = u * 20f)) {
            val shape = RoundedCornerShape(u * 46f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.weight(0.56f).fillMaxHeight()
                    .background(Brush.radialGradient(listOf(Color(0xFF7A35E8), Color(0xFF3A1590), Color(0xFF210A5C))), shape).border(u * 7f, Color(0xFFB07BFF), shape).padding(u * 32f)
            ) {
                OutlinedText("Daily Progress", fontSize = (u * 56f).tsp(), color = Ds.Gold, outline = Color(0xFF2A0A5E), outlineWidth = 10f, maxLines = 1, tight = true)
                Image(painterResource(R.drawable.hi_gift), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = u * 12f))
                MiniBar(m, done / 3f, "$done / 3", u * 70f, Modifier.fillMaxWidth())
                Spacer(Modifier.height(u * 18f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedText("Bonus: ${PlayerHub.BONUS_GEMS}", fontSize = (u * 38f).tsp(), maxLines = 1, tight = true)
                    Spacer(Modifier.width(u * 8f))
                    Image(painterResource(R.drawable.ui_icon_gem), "gems", modifier = Modifier.size(u * 48f))
                }
                Spacer(Modifier.height(u * 14f))
                Box(Modifier.height(u * 84f), contentAlignment = Alignment.Center) {
                    if (PlayerHub.bonusClaimed()) Row(verticalAlignment = Alignment.CenterVertically) {
                        CheckDot(u * 64f); Spacer(Modifier.width(u * 14f)); OutlinedText("See you tomorrow!", fontSize = (u * 36f).tsp(), maxLines = 1, tight = true)
                    } else if (PlayerHub.bonusReady()) GreenButton(m, "CLAIM", u * 300f, u * 96f) { PlayerHub.claimBonus() }
                    else OutlinedText("Finish all three quests", fontSize = (u * 34f).tsp(), color = Color(0xFFD9C8FF), outline = null, maxLines = 1, tight = true)
                }
                // the daily reward, the goals and the history live in REWARDS
                val waiting = PlayerHub.waiting()
                Box {
                    com.arsniper.ui.components.GoldButton(m, if (waiting > 0) "REWARDS ($waiting)" else "REWARDS", u * 380f, u * 92f, onClick = onRewards)
                    if (waiting > 0) AlertDot(u * 48f, Modifier.align(Alignment.TopEnd))
                }
            }
            SystemPanel(m, Modifier.weight(1f).fillMaxHeight()) {
                BoxWithConstraints(Modifier.fillMaxSize().padding(u * 24f)) {
                    val h = (maxHeight - u * 36f) / 3
                    Column(verticalArrangement = Arrangement.spacedBy(u * 18f)) {
                        for (q in quests) {
                            val v = PlayerHub.questValue(q)
                            val icon = when (q.count) {
                                PlayerHub.Count.Games -> R.drawable.hi_target
                                PlayerHub.Count.Wins -> R.drawable.trophy_gold
                                PlayerHub.Count.Kills -> R.drawable.hi_monster
                                PlayerHub.Count.Coins -> R.drawable.ui_icon_coin
                                PlayerHub.Count.Bosses -> R.drawable.hi_boss
                            }
                            val c = PlayerHub.questClaimed(q)
                            HubRow(m, icon, q.title, null, h, middle = {
                                MiniBar(m, v.toFloat() / q.target, "${num(v)} / ${num(q.target)}", u * 50f, Modifier.fillMaxWidth().padding(top = u * 8f))
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = u * 8f)) {
                                    Image(painterResource(R.drawable.ui_icon_coin), "coins", modifier = Modifier.size(u * 38f))
                                    Spacer(Modifier.width(u * 8f))
                                    OutlinedText("${q.coins}", fontSize = (u * 32f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
                                }
                            }) {
                                Box(Modifier.width(u * 240f), contentAlignment = Alignment.Center) {
                                    if (c) CheckDot(u * 96f)
                                    else if (PlayerHub.questReady(q)) GreenButton(m, "CLAIM", u * 240f, u * 104f) { PlayerHub.claimQuest(q) }
                                    else BlueButton(m, "GO", u * 240f, u * 104f, onClick = onPlay)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
