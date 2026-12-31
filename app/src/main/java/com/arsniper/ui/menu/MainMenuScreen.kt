package com.arsniper.ui.menu

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.Goals
import com.arsniper.ui.components.AddCurrencyButton
import com.arsniper.ui.components.AlertDot
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.CurrencyItem
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GoldButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SmallTab
import com.arsniper.ui.components.SpriteButton
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.components.softGlow
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.theme.GameColors
import com.arsniper.ui.theme.GameType
import com.arsniper.ui.theme.LocalGameFont

/**
 * The main menu (Dean's mockup, 31 Dec): the picture and the monsters behind; the player, LOADOUT, STATS, MESSAGES, DAILY QUESTS and
 * REWARDS on the left; TROPHY ROAD, CONTINUE, MULTIPLAYER and SETTINGS on the right; PLAY in the middle. A red "!" = something waits.
 * Sizes are in units of a 852-high screen; the side columns keep their size on every phone and the middle takes what is left.
 */
@Composable
fun MainMenuScreen(
    onStart: () -> Unit,
    onShop: (tab: Int) -> Unit,
    onMultiplayer: () -> Unit,
    onArmory: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onProfile: () -> Unit = {},
    onRoad: () -> Unit = {},
    onContinue: () -> Unit = {},
    onMessages: () -> Unit = {},
    onQuests: () -> Unit = {},
    onRewards: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // המסך הראשי נפרש גם מאחורי חריץ המצלמה (אחרת נשאר פס שחור בצד); בעזיבה חוזרים להגדרה הקודמת
    val activity = LocalContext.current as? android.app.Activity
    androidx.compose.runtime.DisposableEffect(activity) {
        val window = activity?.window
        val previous = if (android.os.Build.VERSION.SDK_INT >= 28) window?.attributes?.layoutInDisplayCutoutMode else null
        if (android.os.Build.VERSION.SDK_INT >= 28 && window != null) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        onDispose {
            if (android.os.Build.VERSION.SDK_INT >= 28 && window != null && previous != null) {
                window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = previous }
            }
        }
    }
    PlayerProfile.revision.hashCode()
    // a new day while the app stayed open: new quests
    androidx.compose.runtime.LaunchedEffect(Unit) { PlayerHub.rollDay() }
    CompositionLocalProvider(LocalGameFont provides GameType.Display) {
        BoxWithConstraints(modifier = modifier.fillMaxSize().background(GameColors.Navy900).clipToBounds()) {
            val insets = WindowInsets.safeDrawing.asPaddingValues()
            val dir = LocalLayoutDirection.current
            // squarer screens (4:3 tablets) are limited by the width
            val u = minOf(maxHeight / 852f, maxWidth / 1300f)
            val margin = u * 24f
            val left = maxOf(margin, insets.calculateLeftPadding(dir))
            val right = maxOf(margin, insets.calculateRightPadding(dir))
            val top = maxOf(u * 14f, insets.calculateTopPadding())
            val colL = u * 352f
            val colR = u * 336f
            Image(painterResource(R.drawable.hub_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())

            // the monsters hang on their balloons and move a little
            val midW = maxWidth - left - right - colL - colR
            val bob by rememberInfiniteTransition(label = "bob").animateFloat(-1f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "bob")
            val monW = minOf(midW + u * 60f, u * 850f)
            val playW = minOf(midW - u * 20f, u * 640f)
            val playH = playW * (235f / 900f)
            val logoRoom = maxWidth - (left + u * 452f + u * 16f) * 2f
            val logoW = minOf(logoRoom, u * 600f)
            Image(
                painterResource(R.drawable.hub_monsters), null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 42f + playH * 0.92f + maxOf(u * 0f, maxHeight - u * 960f) * 0.4f).width(monW).height(monW * (911f / 1494f))
                    .graphicsLayer { translationY = bob * u.toPx() * 7f }
            )
            Image(painterResource(R.drawable.cg_logo), "SnapBoo", contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.TopCenter).padding(top = top).size(logoW, logoW * (177f / 708f)))

            SpriteButton(
                sprite = R.drawable.ui_btn_play, contentDescription = "Play", onClick = onStart, width = playW, height = playH,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 40f).softGlow(Color(0xFFFFC21E), playH / 2f)
            )

            // left column
            Column(Modifier.align(Alignment.TopStart).padding(start = left, top = top, bottom = u * 20f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(u * 14f)) {
                PlayerPlate(u, onProfile)
                Spacer(Modifier.height(u * 2f))
                val bh = Modifier.width(colL).weight(1f)
                MenuTile(u, R.drawable.hi_blaster, "LOADOUT", "Weapons & upgrades", bh, onClick = onArmory)
                MenuTile(u, R.drawable.hi_bars, "STATS", "My performance", bh, onClick = onStats)
                MenuTile(u, R.drawable.hi_mail, "MESSAGES", null, bh, alert = PlayerHub.unread() > 0, onClick = onMessages)
                MenuTile(u, R.drawable.hi_calendar, "DAILY QUESTS", null, bh, alert = PlayerHub.questReadyCount() > 0, onClick = onQuests)
                MenuTile(u, R.drawable.hi_gift, "REWARDS", null, bh, alert = PlayerHub.waiting() > 0, onClick = onRewards)
            }

            // right column
            Column(Modifier.align(Alignment.TopEnd).padding(end = right, top = top, bottom = u * 20f).fillMaxHeight(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(u * 14f)) {
                CompositionLocalProvider(LocalGameFont provides GameType.Family) {
                    Row(horizontalArrangement = Arrangement.spacedBy(u * 18f), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(u * 92f)) {
                        CurrencyItem(R.drawable.ui_icon_coin, PlayerProfile.coins, "Coins", u)
                        CurrencyItem(R.drawable.ui_icon_gem, PlayerProfile.diamonds, "Gems", u)
                        AddCurrencyButton(onClick = { onShop(0) }, unit = u)
                    }
                }
                RoadTile(u, Modifier.width(colR).weight(1.35f), onRoad)
                ContinueTile(u, Modifier.width(colR).weight(1.75f), onContinue)
                MenuTile(u, R.drawable.hi_friends, "MULTIPLAYER", "Play with friends", Modifier.width(colR).weight(0.95f), onClick = onMultiplayer)
                MenuTile(u, R.drawable.hi_gear, "SETTINGS", null, Modifier.width(colR).weight(0.95f), onClick = onSettings)
            }
        }
    }
}

/** a pressed button gets a little smaller */
@Composable
private fun Modifier.press(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    return this.graphicsLayer { val s = if (down) 0.95f else 1f; scaleX = s; scaleY = s }.clickable(src, null, onClick = onClick)
}

/** the frame of the menu tiles: a dark outer line, a light blue (or gold) rim, navy inside */
private fun Modifier.plate(u: Dp, corner: Dp, gold: Boolean = false): Modifier = this
    .background(Color(0xFF04102E), RoundedCornerShape(corner)).padding(u * 4f)
    .background(Brush.verticalGradient(if (gold) listOf(Color(0xFFFFE27A), Color(0xFFFF9A1F)) else listOf(Color(0xFF6FD0FF), Color(0xFF1F7BF0))), RoundedCornerShape(corner - u * 4f)).padding(u * 5f)
    .background(Brush.verticalGradient(if (gold) listOf(Color(0xFF7A2BD0), Color(0xFF3A0F86)) else listOf(Color(0xFF123C84), Color(0xFF081D50))), RoundedCornerShape(corner - u * 9f))

@Composable
private fun MenuTile(u: Dp, @DrawableRes icon: Int, title: String, sub: String?, modifier: Modifier, alert: Boolean = false, onClick: () -> Unit) {
    Box(modifier.press(onClick)) {
        BoxWithConstraints(Modifier.fillMaxSize().plate(u, u * 40f)) {
            val h = maxHeight
            val ic = minOf(h * 0.88f, u * 104f)
            val tw = maxWidth - ic - u * 44f
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(start = u * 14f, end = u * 14f)) {
                Image(painterResource(icon), null, modifier = Modifier.size(ic))
                Spacer(Modifier.width(u * 14f))
                Column(Modifier.weight(1f)) {
                    OutlinedText(title, fontSize = fitFont(title, u * 45f, tw), outlineWidth = 7f, maxLines = 1, tight = true)
                    if (sub != null) OutlinedText(sub, fontSize = fitFont(sub, u * 25f, tw), color = Color(0xFFBFDCFF), outline = null, maxLines = 1, tight = true)
                }
            }
        }
        if (alert) AlertDot(u * 50f, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun RoadTile(u: Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.press(onClick)) {
        BoxWithConstraints(Modifier.fillMaxSize().plate(u, u * 40f, gold = true)) {
            val h = maxHeight
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = u * 16f)) {
                Image(painterResource(R.drawable.hi_laurel), null, modifier = Modifier.size(minOf(h * 0.86f, u * 124f)))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedText("TROPHY", fontSize = (u * 40f).tsp(), outlineWidth = 7f, maxLines = 1, tight = true)
                    OutlinedText("ROAD", fontSize = (u * 40f).tsp(), outlineWidth = 7f, maxLines = 1, tight = true)
                    OutlinedText(trophyBar().second, fontSize = (u * 24f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
                }
            }
        }
        if (PlayerHub.roadReadyCount() > 0) AlertDot(u * 50f, Modifier.align(Alignment.TopEnd))
    }
}

/** the next stage of the journey, one tap away */
@Composable
private fun ContinueTile(u: Dp, modifier: Modifier, onClick: () -> Unit) {
    val n = PlayerHub.next()
    val pic = drawableId("jw_bg_" + n.style.name.lowercase())
    Column(modifier.press(onClick).plate(u, u * 40f).padding(u * 12f), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(u * 20f)
        Box(Modifier.fillMaxWidth().weight(1f).clip(shape).background(Color(0xFF0A1738)), contentAlignment = Alignment.Center) {
            if (pic != 0) Image(painterResource(pic), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.size(u * 64f)) {
                drawCircle(Color(0xB3081230))
                val s = size.width
                drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(s * 0.38f, s * 0.27f); lineTo(s * 0.75f, s * 0.5f); lineTo(s * 0.38f, s * 0.73f); close() }, Color.White)
            }
        }
        OutlinedText(if (n.fresh) "START" else "CONTINUE", fontSize = (u * 38f).tsp(), outlineWidth = 7f, maxLines = 1, tight = true)
        OutlinedText("World ${n.world} • Stage ${n.stage}", fontSize = (u * 25f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
    }
}

/** the player: avatar in its frame, name, level and the XP bar; a tap opens the profile */
@Composable
private fun PlayerPlate(u: Dp, onClick: () -> Unit) {
    val (lvl, into, need) = PlayerProfile.xpLevel()
    Box(Modifier.width(u * 440f).height(u * 138f).press(onClick)) {
        Box(Modifier.align(Alignment.CenterStart).padding(start = u * 50f).fillMaxWidth().height(u * 118f).plate(u, u * 50f)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(start = u * 94f, end = u * 18f)) {
                BoxWithConstraints(Modifier.weight(1f)) {
                    val w = maxWidth
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedText(
                                PlayerProfile.playerName, fontSize = fitFont(PlayerProfile.playerName, u * 40f, w - u * 70f), color = Color(PlayerHub.COLORS[PlayerHub.nameColor].argb),
                                maxLines = 1, tight = true, modifier = Modifier.weight(1f)
                            )
                            LevelBadge(lvl, u * 60f)
                        }
                        com.arsniper.ui.components.MiniBar(com.arsniper.ui.shop.ShopMetrics(w, u, u, u, u, u), into.toFloat() / need, "${num(into)} / ${num(need)} XP", u * 36f, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        AvatarCircle(PlayerProfile.avatar, u * 138f)
    }
}
