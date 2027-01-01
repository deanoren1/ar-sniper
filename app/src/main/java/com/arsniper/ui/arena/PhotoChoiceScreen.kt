package com.arsniper.ui.arena

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PhotoLibrary
import com.arsniper.data.PhotoRepository
import com.arsniper.data.PlayerProfile
import com.arsniper.game.engine.GameEngine
import com.arsniper.game.engine.SceneContext
import com.arsniper.game.model.WorldMapper
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Journey
import com.arsniper.ml.AiWorld
import com.arsniper.ml.AnalysisCache
import com.arsniper.ml.SceneSession
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.IconGlyph
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.theme.GameButtonStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** כמה התמונה מתאימה למשחק, לפי אותו מנוע שמציב את המפלצות */
private enum class Room { Unknown, Good, Few, None }

private val GREEN = listOf(Color(0xFF6BF26F), Color(0xFF16A234))
private val PURPLE = listOf(Color(0xFFC45CFF), Color(0xFF6A14D8))
private val GREY = listOf(Color(0xFF5A6590), Color(0xFF333D63))

/**
 * אחרי שבוחרים תמונה ב-NEW PHOTO: PLAY MY PHOTO בחינם, או CREATE AI WORLD בכרטיס אחד (ואז בוחרים סגנון).
 * המחיר כתוב על הכפתור שמתחיל את היצירה, ורק הלחיצה עליו מורידה כרטיס. סגנון שכבר נוצר מהתמונה הזאת: READY, FREE.
 * התמונה כבר נותחה, ולכן אם אין בה מספיק מחבואים האזהרה מופיעה לפני התשלום.
 */
@Composable
fun PhotoChoiceScreen(
    /** מכפתור ה-AI על תמונה ב-MY WORLDS: ישר לבחירת הסגנון (חינם כבר יש שם) */
    startWithStyles: Boolean = false,
    onBack: () -> Unit,
    onShop: () -> Unit,
    /** הסגנון שנבחר (Classic = התמונה כמו שהיא) */
    onPlay: (ArenaStyle) -> Unit
) {
    PlayerProfile.revision.hashCode()
    val context = LocalContext.current
    val tickets = PlayerProfile.aiTickets
    var pickStyle by rememberSaveable { mutableStateOf(startWithStyles || com.arsniper.StageTest.world == "Styles") }
    var selected by rememberSaveable { mutableStateOf("") }
    val file = remember { PhotoRepository.currentFile(context) }
    val photo = remember { file?.let { PhotoLibrary.thumbnail(it, 900) }?.asImageBitmap() }
    val key = remember { file?.let { runCatching { AnalysisCache.keyFor(it) }.getOrNull() } }
    val is360 = remember { runCatching { PhotoLibrary.panoInfo(context)?.let { it.ring < 0.999f && it.ext > 0f } }.getOrNull() == true }
    // the end of the scan goes on behind this screen; what was chosen starts when it is finished
    val finishing = com.arsniper.ml.ArenaFinish.running
    var chosen by remember { mutableStateOf<ArenaStyle?>(null) }
    LaunchedEffect(chosen, finishing) { if (!finishing) chosen?.let { chosen = null; onPlay(it) } }
    val room by produceState(Room.Unknown, finishing) { if (finishing) return@produceState; value = withContext(Dispatchers.Default) { runCatching { checkRoom(photo?.let { it.width.toFloat() / it.height }) }.getOrDefault(Room.Unknown) } }
    val styles = remember { Journey.worlds.mapNotNull { it.style }.filter { AiWorld.serverStyle(it) != null } }
    val ready = remember(key) { styles.filter { isReady(context, key, it) }.toSet() }

    androidx.activity.compose.BackHandler { if (pickStyle && !startWithStyles) pickStyle = false else onBack() }
    androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
    Box(Modifier.fillMaxSize().background(Color(0xFF0A172A))) {
        Image(painterResource(R.drawable.wm_gal_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0x66081028)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val u: Dp = minOf(maxWidth / 1500f, maxHeight / 875f)
            fun f(px: Float) = (u.value * px).sp
            Box(Modifier.fillMaxWidth().padding(horizontal = u * 40f, vertical = u * 16f).height(u * 100f)) {
                com.arsniper.ui.components.BackButton(onClick = { if (pickStyle && !startWithStyles) pickStyle = false else onBack() }, modifier = Modifier.align(Alignment.CenterStart))
                OutlinedText(if (pickStyle) "CHOOSE A STYLE" else "HOW DO YOU WANT TO PLAY?", fontSize = f(if (this@BoxWithConstraints.maxWidth / u < 1700f && !pickStyle) 44f else 54f), outlineWidth = 10f, maxLines = 1, modifier = Modifier.align(Alignment.Center).offset(x = u * (if (this@BoxWithConstraints.maxWidth / u < 1700f && !pickStyle) -60f else 0f)))
                androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Family) { CurrencyBar(PlayerProfile.coins, PlayerProfile.diamonds, aiTickets = tickets, modifier = Modifier.align(Alignment.CenterEnd)) }
            }
            if (!pickStyle) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(u * 60f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = u * 136f)
                ) {
                    Choice(u, "PLAY MY PHOTO", "Your photo as it is", GREEN, { photo?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }, price = {
                        OutlinedText("FREE", fontSize = f(50f), maxLines = 1)
                    }) { chosen = ArenaStyle.Classic }
                    Choice(u, "CREATE AI WORLD", if (is360) "Not for 360° photos yet" else "Turn it into ice, jungle, space...", if (is360) GREY else PURPLE, {
                        Image(painterResource(R.drawable.wm_example_03), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }, price = { Price(u, 50f) }) { if (!is360) pickStyle = true }
                }
                val tip = com.arsniper.ml.ArenaFinish.advice
                val bottom = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 18f)
                if (finishing) FinishBar(u, bottom)
                else if (room == Room.None || room == Room.Few) RoomNote(u, room, bottom)
                else if (tip != null) OutlinedText(
                    "\u2605".repeat(tip.stars) + "\u2606".repeat(3 - tip.stars) + "  " + tip.tip, fontSize = f(28f), outline = null, maxLines = 1, color = Color(0xFFFFE04A),
                    modifier = bottom.clip(RoundedCornerShape(50)).background(Color(0xCC081028)).padding(horizontal = u * 24f, vertical = u * 6f)
                )
            } else {
                val sel = styles.firstOrNull { it.name == selected }
                Column(Modifier.align(Alignment.TopCenter).padding(top = u * 126f).width(u * 1420f)) {
                    Column(Modifier.height(u * 566f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        for (row in styles.chunked(4)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.padding(bottom = u * 14f)) {
                                for (s in row) StyleTile(u, s, s == sel, s in ready, PlayerProfile.canCreateStyle(s)) { selected = s.name }
                            }
                        }
                    }
                    val open = sel != null && (sel in ready || PlayerProfile.canCreateStyle(sel))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 30f), modifier = Modifier.fillMaxWidth().padding(top = u * 14f)) {
                        Column(Modifier.weight(1f)) {
                            OutlinedText(
                                when {
                                    sel == null -> "Pick a style for your photo"
                                    sel in ready -> "You already made this world. Playing it is always free."
                                    !open -> "Reach ${sel.title} in WORLD JOURNEY to unlock this style"
                                    tickets <= 0 -> "You have no AI tickets left. Playing your photo is still free."
                                    else -> "Uses 1 of your $tickets AI tickets. Playing it again is free."
                                }, fontSize = f(30f), outline = null, color = Color(0xFFFFF0C0), modifier = Modifier.clip(RoundedCornerShape(u * 20f)).background(Color(0xCC081028)).padding(horizontal = u * 18f, vertical = u * 6f)
                            )
                            if (sel != null && sel !in ready && open) RoomNote(u, room, Modifier.padding(top = u * 6f))
                        }
                        val get = sel != null && open && sel !in ready && tickets <= 0
                        Pill(u, if (!open) GREY else if (sel in ready) GREEN else PURPLE, Modifier.width(u * 560f).height(u * 118f), enabled = open, onClick = {
                            if (get) onShop() else chosen = sel
                        }) {
                            OutlinedText(if (!open) "CREATE" else if (sel in ready) "PLAY" else if (get) "GET TICKETS" else "CREATE", fontSize = f(50f), maxLines = 1)
                            Spacer(Modifier.width(u * 20f))
                            if (open && sel in ready) OutlinedText("FREE", fontSize = f(50f), color = Color(0xFFFFE04A), maxLines = 1) else if (!get) Price(u, 40f)
                        }
                    }
                }
            }
        }
        // chosen before the scan was finished: the same loading screen, from where the bar stopped
        if (chosen != null && finishing) Box(Modifier.fillMaxSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { }) {
            com.arsniper.ui.scene.AutoScanOverlay(com.arsniper.ml.ArenaFinish.progress, "Finishing your arena...", false)
        }
    }
    }
}

/** the last part of the scan, while the player chooses */
@Composable
private fun FinishBar(u: Dp, modifier: Modifier) = Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.width(u * 620f)) {
    OutlinedText("FINISHING YOUR ARENA...", fontSize = (u.value * 28f).sp, maxLines = 1)
    com.arsniper.ui.components.LoadingBar(progress = com.arsniper.ml.ArenaFinish.progress, height = u * 40f)
}

@Composable
private fun Price(u: Dp, size: Float) {
    Image(painterResource(R.drawable.jw_icon_ticket), "AI ticket", modifier = Modifier.height(u * (size * 1.5f)))
    Spacer(Modifier.width(u * 8f))
    OutlinedText("1 TICKET", fontSize = (u.value * size).sp, color = Color(0xFFFFE04A), maxLines = 1)
}

@Composable
private fun Pill(u: Dp, colors: List<Color>, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(u * 44f)
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        modifier = modifier.alpha(if (enabled) 1f else 0.6f).clip(shape).background(Brush.verticalGradient(colors))
            .border(u * 5f, Color(0xFFFFE04A), shape).clickable(enabled = enabled, onClick = onClick)
    ) { content() }
}

@Composable
private fun Choice(u: Dp, title: String, note: String, colors: List<Color>, picture: @Composable () -> Unit, price: @Composable () -> Unit, onClick: () -> Unit) {
    val w = 660f
    val h = w * 530f / 972f
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(u * w)) {
        Box(Modifier.size(u * w, u * h).clickable(onClick = onClick)) {
            Box(Modifier.fillMaxSize().padding(u * 24f).clip(RoundedCornerShape(u * 32f)).background(Color(0xFF0B1D36))) { picture() }
            Image(painterResource(R.drawable.wm_gal_frame), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
        OutlinedText(title, fontSize = (u.value * 50f).sp, outlineWidth = 9f, maxLines = 1)
        OutlinedText(note, fontSize = (u.value * 28f).sp, color = Color(0xFFD9E4FF), maxLines = 1)
        Spacer(Modifier.height(u * 10f))
        Pill(u, colors, Modifier.width(u * 460f).height(u * 118f), onClick = onClick) { price() }
    }
}

@Composable
private fun StyleTile(u: Dp, style: ArenaStyle, selected: Boolean, ready: Boolean, open: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(u * 26f)
    val art = WORLD_EXAMPLES.getOrNull(Journey.indexOf(style))
    Box(
        Modifier.size(u * 343f, u * 176f).clip(shape).background(Color(0xFF0B1D36)).clickable(onClick = onClick)
            .border(u * (if (selected) 9f else 4f), if (selected) Color(0xFFFFE04A) else Color(0xFF5C9EFF), shape)
    ) {
        if (art != null) Image(painterResource(art), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(if (open || ready) 1f else 0.55f))
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color(0xB3081230)).padding(top = u * 8f, bottom = u * 4f), contentAlignment = Alignment.Center) {
            OutlinedText(style.title, fontSize = (u.value * 30f).sp, maxLines = 1)
        }
        if (ready) OutlinedText(
            "READY  ·  FREE", fontSize = (u.value * 24f).sp, outline = null, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 14f).clip(RoundedCornerShape(50)).background(Color(0xFF16A234)).padding(horizontal = u * 16f, vertical = u * 2f)
        ) else if (open) Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 12f).clip(RoundedCornerShape(50)).background(Color(0xDD0A3678)).padding(horizontal = u * 14f, vertical = u * 2f)
        ) { Price(u, 23f) }
        else Image(painterResource(R.drawable.hi_lock), "locked", modifier = Modifier.align(Alignment.Center).padding(top = u * 34f).size(u * 84f))
    }
}

@Composable
private fun RoomNote(u: Dp, room: Room, modifier: Modifier) {
    val text = when (room) {
        Room.None -> "Monsters have no place in this photo. Try one with a visible floor and a few objects."
        Room.Few -> "Few hiding places here. A photo with tables, boxes or plants plays better."
        else -> return
    }
    OutlinedText(
        text, fontSize = (u.value * 27f).sp, outline = null, color = Color(0xFF2A1500), maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFC23A)).padding(horizontal = u * 22f, vertical = u * 5f)
    )
}

private fun isReady(context: Context, key: String?, style: ArenaStyle): Boolean {
    val server = AiWorld.serverStyle(style) ?: return false
    return key != null && AiWorld.cachedWorldFile(context, key, server) != null
}

/** אותה בדיקה שהמשחק עושה לפני הגל הראשון: האם המנוע מוצא מקום למפלצות, וכמה מחבואים יש */
private fun checkRoom(photoAspect: Float?): Room {
    val a = SceneSession.analysis ?: return Room.Unknown
    val own = a.width.toFloat() / a.height
    val aspect = if ((photoAspect ?: own) >= 2.6f) own else 2.1f
    val spots = SceneSession.playSpots()
    val engine = GameEngine()
    engine.configure(SceneContext(analysis = a, spots = spots, mapper = WorldMapper(own, aspect), luma = SceneSession.luma, paint = SceneSession.floorPaint))
    engine.strictSpots = false
    engine.anyEdge = true
    if ((0 until 6).none { engine.replenish(emptyList(), 4, aspect).size >= 2 }) return Room.None
    return if (spots.size < 3) Room.Few else Room.Good
}
