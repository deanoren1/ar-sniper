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
import androidx.compose.ui.text.style.TextAlign
import com.arsniper.ui.components.GreenButton
import com.arsniper.ui.components.SystemPanel
import com.arsniper.ui.components.SystemScreen

/** MULTIPLAYER: what can be played now is big (CO-OP, CRYSTAL HUNT), what comes later is small and says SOON */
@Composable
fun MultiplayerScreen(onBack: () -> Unit, onCoop: () -> Unit, onCrystalHunt: () -> Unit = {}, modifier: Modifier = Modifier) {
    SystemScreen("MULTIPLAYER", PlayerProfile.coins, PlayerProfile.diamonds, onBack, modifier, icon = R.drawable.hi_friends, art = R.drawable.hub_soft_bg) { m ->
        val u = m.u
        Column(Modifier.fillMaxSize().padding(horizontal = u * 20f), verticalArrangement = Arrangement.spacedBy(u * 22f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(u * 26f), modifier = Modifier.fillMaxWidth().weight(1f)) {
                ModeCard(m, "CO-OP", "Two phones, one team against the monsters", R.drawable.hub_monsters, listOf(Color(0xFF2A8CFF), Color(0xFF0B2C78)), Modifier.weight(1f), onCoop)
                ModeCard(m, "CRYSTAL HUNT", "1 against 1: who collects more crystals?", R.drawable.hunt_purple_float, listOf(Color(0xFF9A55FF), Color(0xFF35108A)), Modifier.weight(1f), onCrystalHunt)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(u * 20f), modifier = Modifier.fillMaxWidth().height(u * 150f)) {
                for ((t, ic) in listOf("TEAM DEATHMATCH" to R.drawable.hi_blaster, "BOSS RACE" to R.drawable.hi_boss, "CAPTURE THE FLAG" to R.drawable.ds_ic_flag)) SystemCard(m, Modifier.weight(1f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = u * 22f)) {
                        Image(painterResource(ic), null, contentScale = ContentScale.Fit, modifier = Modifier.size(u * 96f), alpha = 0.8f)
                        Spacer(Modifier.width(u * 18f))
                        BoxWithConstraints(Modifier.weight(1f)) {
                            val w = maxWidth
                            Column {
                                OutlinedText(t, fontSize = fitFont(t, u * 36f, w), maxLines = 1, tight = true)
                                OutlinedText("2v2, coming soon", fontSize = fitFont("2v2, coming soon", u * 28f, w), color = Ds.Gold, outline = null, maxLines = 1, tight = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeCard(m: ShopMetrics, title: String, text: String, @DrawableRes art: Int, colors: List<Color>, modifier: Modifier, onClick: () -> Unit) {
    val u = m.u
    val shape = RoundedCornerShape(u * 46f)
    BoxWithConstraints(
        modifier.fillMaxHeight().background(Brush.radialGradient(colors), shape).border(u * 7f, colors[0], shape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) {
        val w = maxWidth
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(u * 24f)) {
            Image(painterResource(art), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().weight(1f))
            OutlinedText(title, fontSize = fitFont(title, u * 64f, w - u * 60f), outlineWidth = 9f, maxLines = 1, tight = true)
            OutlinedText(text, fontSize = fitFont(text, u * 32f, w - u * 60f), outlineWidth = 5f, maxLines = 1, tight = true)
            Spacer(Modifier.height(u * 14f))
            GreenButton(m, "PLAY", u * 330f, u * 96f, onClick = onClick)
        }
    }
}
