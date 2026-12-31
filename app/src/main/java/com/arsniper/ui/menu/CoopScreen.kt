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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.arsniper.R
import com.arsniper.coop.CoopClient
import com.arsniper.coop.CoopStatus
import com.arsniper.coop.CoopSync
import com.arsniper.coop.CoopTransfer
import com.arsniper.coop.RoomSync
import com.arsniper.data.PhotoLibrary
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.data.StageAssets
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.Goals
import com.arsniper.game.progress.Journey
import com.arsniper.ml.AiWorld
import com.arsniper.ml.AnalysisCache
import com.arsniper.ml.CommunityWorlds
import com.arsniper.ui.arena.CommunityState
import com.arsniper.ui.arena.SavedWorld
import com.arsniper.ui.arena.allSavedWorlds
import com.arsniper.ui.components.BlueButton
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.GoldButton
import com.arsniper.ui.components.GreenButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SmallTab
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.components.SystemPanel
import com.arsniper.ui.game.teamColor
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.ShopSafeArea
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.theme.GameType
import com.arsniper.ui.theme.LocalGameFont
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** what the host can choose: a world of his own, a photo, or a world of the journey (which every phone has already) */
internal sealed class RoomWorld(val title: String, val style: ArenaStyle) {
    class Mine(val w: SavedWorld) : RoomWorld(worldName(w.style), w.style)
    class Photo(val file: File) : RoomWorld("My photo", ArenaStyle.Classic)
    class Official(style: ArenaStyle) : RoomWorld(worldName(style), style)
}

/**
 * The room (Dean's mockup, 31 Dec), for all the multiplayer games. The host chooses the world, shares the code and starts; the others
 * see what was chosen and wait. The connection stays open during the game, so after it everybody comes back to the same room.
 */
@Composable
fun CoopScreen(
    onBack: () -> Unit,
    /** the game that the room opens with; join = type a code instead of opening a room */
    mode: RoomSync.Mode = RoomSync.Mode.Coop,
    join: Boolean = false,
    /** back from a new photo and its scan: that photo is chosen */
    preselectCurrent: Boolean = false,
    onNewPhoto: (camera: Boolean) -> Unit = {},
    onCrystalHunt: () -> Unit = {},
    /** the game begins: the arena's number, and "host" / "guest" (co-op) or "versus" */
    onStart: (style: Int, role: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val server = remember { CoopClient.savedServer(context) }
    val status = CoopClient.status
    val connected = status == CoopStatus.Connected
    val host = CoopClient.role == "host"
    var error by remember { mutableStateOf("") }
    var preparing by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        CoopSync.keepConnection = false
        CoopSync.pendingStart = null
        CoopTransfer.attach(context)
        if (CoopClient.status != CoopStatus.Connected) {
            RoomSync.reset(mode)
            if (!join) CoopClient.createRoom(server)
        }
        onDispose {
            if (CoopSync.keepConnection) CoopTransfer.detach(keepHandlers = true) // the game takes the connection over
            else { CoopTransfer.detach(); CoopClient.disconnect() }
        }
    }

    // ---- the world
    val saved = remember { allSavedWorlds(context) }
    val library = remember { PhotoLibrary.list(context).filter { PhotoLibrary.isReviewed(it) }.take(24) }
    val journey = remember { Journey.worlds.mapNotNull { it.style }.filter { !it.testMode } }
    var tab by rememberSaveable { mutableStateOf(if (saved.isEmpty() && library.isEmpty()) 1 else 0) }
    var choice by remember { mutableStateOf(saved.firstOrNull()?.let { RoomWorld.Mine(it) } ?: library.firstOrNull()?.let { RoomWorld.Photo(it) } ?: RoomWorld.Official(ArenaStyle.Classic)) }
    var community by remember { mutableStateOf<SavedWorld?>(null) }
    var rolling by remember { mutableStateOf(false) }
    LaunchedEffect(choice) { error = "" }
    LaunchedEffect(preselectCurrent) {
        if (!preselectCurrent) return@LaunchedEffect
        val cur = com.arsniper.data.PhotoRepository.currentFile(context) ?: return@LaunchedEffect
        val key = runCatching { AnalysisCache.keyFor(cur) }.getOrNull() ?: return@LaunchedEffect
        library.firstOrNull { runCatching { AnalysisCache.keyFor(it) == key }.getOrDefault(false) }?.let { choice = RoomWorld.Photo(it); tab = 0 }
    }
    val picker = com.arsniper.ui.components.rememberGalleryPicker { uri -> com.arsniper.data.PickImport.start(context, uri) }
    val import = com.arsniper.data.PickImport.state
    LaunchedEffect(import) {
        if (import == com.arsniper.data.PickImport.OK) { com.arsniper.data.PickImport.consume(); onNewPhoto(false) }
        else if (import == com.arsniper.data.PickImport.FAILED) { com.arsniper.data.PickImport.consume(); error = "Could not open that photo" }
    }

    // ---- the room: who is here. Said again and again, so whoever joins late hears it too
    var clock by remember { mutableStateOf(0) }
    LaunchedEffect(status, choice, RoomSync.mode, CoopClient.peers, RoomSync.waves, RoomSync.level) {
        while (CoopClient.status == CoopStatus.Connected) {
            RoomSync.sendPresence(choice.title, choice.style.name)
            if (clock % 3 == 0) CoopClient.ping()
            clock++
            delay(1500)
        }
    }

    // ---- a guest: the host has pressed START
    val pending = CoopSync.pendingStart
    LaunchedEffect(pending) {
        val info = pending ?: return@LaunchedEffect
        // cleared only at the end: clearing it first restarts this effect and cancels the work below
        try {
            val style = ArenaStyle.values().getOrNull(info.style)
            val file = if (style == null) null else if (info.stage > 0) withContext(Dispatchers.IO) { StageAssets.install(context, style, info.stage) } else com.arsniper.data.PhotoRepository.currentFile(context)
            val key = withContext(Dispatchers.IO) { runCatching { file?.let { AnalysisCache.keyFor(it) } }.getOrNull() }
            if (key == null || key != info.key) {
                error = if (info.stage > 0) "Update the game on both phones, then try again" else "The world did not arrive. Ask the host to press START again"
            } else {
                if (info.stage > 0) PhotoLibrary.select(context, file!!)
                RoomSync.mode = info.mode
                RoomSync.match = info.rules
                RoomSync.beginGame()
                onStart(info.style, if (info.mode.coop) "guest" else "versus")
            }
        } finally { if (CoopSync.pendingStart === info) CoopSync.pendingStart = null }
    }

    // ---- the host: START
    fun start() {
        val pick = choice
        scope.launch {
            preparing = "Getting the world ready..."
            error = ""
            try {
                var stage = 0
                var server0: String? = null
                val file: File? = when (pick) {
                    is RoomWorld.Official -> { stage = (1..4).random(); withContext(Dispatchers.IO) { StageAssets.install(context, pick.style, stage) } }
                    is RoomWorld.Mine -> { server0 = AiWorld.serverStyle(pick.style); pick.w.source }
                    is RoomWorld.Photo -> pick.file
                }
                val key = withContext(Dispatchers.IO) { file?.takeIf { it.exists() }?.let { AnalysisCache.keyFor(it) } }
                if (file == null || key == null || (stage == 0 && !AnalysisCache.fileFor(context.filesDir, key).exists()) ||
                    (server0 != null && AiWorld.cachedWorldFile(context, key, server0) == null)) { error = "This world is not available any more. Choose another"; return@launch }
                PhotoLibrary.select(context, file)
                if (stage == 0) {
                    // the photo, its analysis and the world go to everybody; the game starts after all of them have saved it
                    CoopTransfer.sendCurrent(server0)
                    val needed = (CoopClient.peers - 1).coerceAtLeast(1)
                    var waited = 0
                    while (CoopTransfer.sending || CoopTransfer.readyCount < needed) {
                        delay(200)
                        preparing = CoopTransfer.sendText.ifEmpty { "Sending the world..." }
                        val t = CoopTransfer.sendText
                        if ((!CoopTransfer.sending && (t.startsWith("Sending failed") || t.startsWith("No photo"))) || CoopClient.status != CoopStatus.Connected || ++waited > 900) {
                            error = "Could not send the world. Try again"; return@launch
                        }
                    }
                }
                RoomSync.beginGame()
                CoopSync.sendStart(pick.style.ordinal, key, stage)
                onStart(pick.style.ordinal, if (RoomSync.mode.coop) "host" else "versus")
            } finally { preparing = "" }
        }
    }

    // ---- screen
    val typing = join && !connected
    val roomMode = RoomSync.mode
    MultiFrame(
        if (typing) "JOIN ROOM" else if (host || !connected) "CREATE ROOM" else "ROOM", onBack, modifier,
        end = { if (connected) com.arsniper.ui.components.MicToggle() },
        under = { m -> ModePill(m, if (typing) "TYPE THE CODE OF YOUR FRIEND" else roomMode.title) }
    ) { m ->
        val u = m.u
        if (typing) { JoinPanel(m, status == CoopStatus.Connecting) { CoopClient.joinRoom(server, it) }; return@MultiFrame }
        Column(verticalArrangement = Arrangement.spacedBy(u * 18f), modifier = Modifier.fillMaxSize()) {
            RoomPanel(m, Modifier.fillMaxWidth().weight(1f)) {
                if (!connected) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (status == CoopStatus.Error || status == CoopStatus.Closed) { Image(painterResource(R.drawable.hi_offline), null, modifier = Modifier.size(u * 220f)); Spacer(Modifier.height(u * 16f)) }
                    OutlinedText(if (status == CoopStatus.Connecting || status == CoopStatus.Idle) "Opening a room..." else CoopClient.message.ifEmpty { "Disconnected" }, fontSize = (u * 46f).tsp(), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    if (status == CoopStatus.Error || status == CoopStatus.Closed) {
                        Spacer(Modifier.height(u * 24f))
                        GreenButton(m, "NEW ROOM", u * 420f, u * 104f) { RoomSync.reset(roomMode); CoopClient.createRoom(server) }
                    }
                } else if (!host) GuestView(m)
                else Column(Modifier.fillMaxSize().padding(horizontal = u * 30f, vertical = u * 18f)) {
                    // squarer screens: the whole row gets smaller together
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val k = minOf(1f, maxWidth / (u * 1480f))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        if (!roomMode.coop && !roomMode.teams) {
                            // the games of VERSUS
                            SmallTab(m, "ENDLESS WAVES", roomMode == RoomSync.Mode.Endless, Modifier.width(u * 260f * k), u * 70f * k) { RoomSync.mode = RoomSync.Mode.Endless }
                            Spacer(Modifier.width(u * 10f))
                            SmallTab(m, "TIME ATTACK", roomMode == RoomSync.Mode.Time, Modifier.width(u * 230f * k), u * 70f * k) { RoomSync.mode = RoomSync.Mode.Time }
                            Spacer(Modifier.width(u * 10f))
                            SmallTab(m, "CRYSTAL HUNT", false, Modifier.width(u * 230f * k), u * 70f * k, onCrystalHunt)
                        } else if (roomMode.coop) {
                            val rules = com.arsniper.game.progress.TeamRules
                            val levels = com.arsniper.game.progress.TeamRules.Level.values()
                            StepChip(m, k, "WAVES", rules.wavesTitle(RoomSync.waves), u * 330f * k, rules.WAVES.indexOf(RoomSync.waves), rules.WAVES.size) { RoomSync.waves = rules.WAVES[it] }
                            Spacer(Modifier.width(u * 14f))
                            StepChip(m, k, "LEVEL", RoomSync.level.title, u * 350f * k, RoomSync.level.ordinal, levels.size) { RoomSync.level = levels[it] }
                        } else OutlinedText("SELECT WORLD", fontSize = (u * 54f).tsp(), maxLines = 1, tight = true)
                        Spacer(Modifier.weight(1f))
                        WorldTab(m, k, R.drawable.hi_photo, "MY WORLDS", tab == 0) { tab = 0 }
                        Spacer(Modifier.width(u * 10f))
                        WorldTab(m, k, R.drawable.hi_globe, "ALL WORLDS", tab == 1) { tab = 1 }
                    }
                    }
                    Spacer(Modifier.height(u * 14f))
                    Worlds(
                        m, Modifier.fillMaxWidth().weight(1f), tab, saved, library, journey, community, rolling, choice,
                        onPick = { choice = it }, onCamera = { onNewPhoto(true) }, onGallery = { picker.launch() },
                        onRandom = {
                            if (!rolling) scope.launch {
                                rolling = true; error = ""
                                try {
                                    val (w, why) = rollCommunityWorld(context)
                                    if (w != null) { community = w; choice = RoomWorld.Mine(w) } else error = if (why.isEmpty()) "No community worlds yet" else "Could not load a world ($why)"
                                } finally { rolling = false }
                            }
                        }
                    )
                    // a world of another player can be reported
                    val origin = (choice as? RoomWorld.Mine)?.w?.key?.let { k -> remember(k) { CommunityState.originId(context, k) } }
                    if (origin != null) OutlinedText(
                        "Report this world and block its creator", fontSize = (u * 26f).tsp(), color = Color(0xFFFFB4B4), outline = null, maxLines = 1, tight = true,
                        modifier = Modifier.align(Alignment.CenterHorizontally).clickable {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { CommunityWorlds.report(context, origin, block = true) }
                                if (ok) { community = null; choice = RoomWorld.Official(ArenaStyle.Classic); error = "Reported and blocked" } else error = "Could not report, try again"
                            }
                        }.padding(u * 6f)
                    )
                }
            }
            val note = error.ifEmpty { preparing }.ifEmpty { if (connected && !host && CoopTransfer.receiving) CoopTransfer.receiveText else "" }
            if (connected) RoomBar(m, host, clock, note, error.isNotEmpty(), preparing.isNotEmpty() || rolling, onStart = { start() })
        }
    }
}

@Composable
private fun ModePill(m: ShopMetrics, text: String) {
    val u = m.u
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(u * 48f).background(Color(0xFF04102E), shape).padding(u * 3f).background(Brush.verticalGradient(listOf(Color(0xFF9A4DFF), Color(0xFF4A12B0))), shape).border(u * 3f, Color(0xFFC79BFF), shape).padding(horizontal = u * 28f)
    ) { OutlinedText(text, fontSize = (u * 29f).tsp(), outlineWidth = 5f, maxLines = 1, tight = true) }
}

/** the big blue panel of the room screens */
@Composable
private fun RoomPanel(m: ShopMetrics, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val u = m.u
    Box(
        modifier.background(Color(0xFF04102E), RoundedCornerShape(u * 56f)).padding(u * 5f)
            .background(Brush.verticalGradient(listOf(Color(0xFF52BEFF), Color(0xFF1A6CF0))), RoundedCornerShape(u * 52f)).padding(u * 8f)
            .background(Brush.verticalGradient(listOf(Color(0xFF123F92), Color(0xFF081F58))), RoundedCornerShape(u * 44f)).clip(RoundedCornerShape(u * 44f)),
        content = content
    )
}

/** a setting with a few values: the left side goes back, the right side goes on */
@Composable
private fun StepChip(m: ShopMetrics, k: Float, label: String, value: String, width: androidx.compose.ui.unit.Dp, index: Int, count: Int, onPick: (Int) -> Unit) {
    val u = m.u * k
    val shape = RoundedCornerShape(50)
    Box(Modifier.size(width, u * 86f).background(Color(0xFF060F33), shape).border(u * 4f, Color(0xFF3FA4FF), shape).clip(shape)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            OutlinedText(label, fontSize = (u * 22f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
            OutlinedText(value, fontSize = fitFont(value, u * 40f, width - u * 130f), color = Ds.Gold, maxLines = 1, tight = true)
        }
        Row(Modifier.fillMaxSize()) {
            for (d in listOf(-1, 1)) Box(
                Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { onPick(((index + d) % count + count) % count) }.padding(horizontal = u * 8f),
                contentAlignment = if (d < 0) Alignment.CenterStart else Alignment.CenterEnd
            ) { Box(Modifier.graphicsLayer { scaleX = d.toFloat() }) { Chevron(u * 52f) } }
        }
    }
}

@Composable
private fun WorldTab(m: ShopMetrics, k: Float, @DrawableRes icon: Int, text: String, on: Boolean, onClick: () -> Unit) {
    val u = m.u * k
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        modifier = Modifier.size(u * 330f, u * 82f).background(Brush.verticalGradient(if (on) listOf(Ds.GoldTop, Ds.GoldBottom) else listOf(Color(0xFF3FA4FF), Color(0xFF1458CC))), shape)
            .border(u * 4f, if (on) Color(0xFFFFF3B0) else Color(0xFF8FD4FF), shape).clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) {
        Image(painterResource(icon), null, modifier = Modifier.size(u * 62f))
        Spacer(Modifier.width(u * 14f))
        OutlinedText(text, fontSize = (u * 37f).tsp(), color = if (on) Ds.DarkText else Color.White, outline = if (on) null else Color(0xFF0A1230), maxLines = 1, tight = true)
    }
}

/** the worlds in a row, with arrows and dots; the chosen one is green */
@Composable
private fun Worlds(
    m: ShopMetrics, modifier: Modifier, tab: Int, saved: List<SavedWorld>, library: List<File>, journey: List<ArenaStyle>, community: SavedWorld?, rolling: Boolean,
    choice: RoomWorld, onPick: (RoomWorld) -> Unit, onCamera: () -> Unit, onGallery: () -> Unit, onRandom: () -> Unit
) {
    val u = m.u
    val scope = rememberCoroutineScope()
    val state = remember(tab) { androidx.compose.foundation.lazy.LazyListState() }
    val mine = remember(saved, library) { (saved.map { RoomWorld.Mine(it) to it.world.lastModified() } + library.map { RoomWorld.Photo(it) to it.lastModified() }).sortedByDescending { it.second }.map { it.first } }
    val n = if (tab == 0) mine.size + 1 else journey.size + 1
    BoxWithConstraints(modifier) {
        val dots = u * 34f
        val h = maxHeight - dots
        val gap = u * 18f
        val arrow = u * 64f
        val room = maxWidth - arrow * 2f
        // whole tiles only: as many as fit in their natural shape
        val cols = (room / (h * 0.94f)).toInt().coerceIn(3, 5)
        val w = (room - gap * (cols - 1)) / cols
        val pages = (n + cols - 1) / cols
        val page = if (!state.canScrollForward) pages - 1 else (state.firstVisibleItemIndex + cols / 2) / cols
        fun go(p: Int) { scope.launch { state.animateScrollToItem((p.coerceIn(0, pages - 1) * cols).coerceAtMost(maxOf(0, n - cols))) } }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(h)) {
            Box(Modifier.size(arrow, h).clickable(remember { MutableInteractionSource() }, null) { go(page - 1) }, contentAlignment = Alignment.CenterStart) {
                if (pages > 1) Box(Modifier.graphicsLayer { scaleX = -1f; alpha = if (page > 0) 1f else 0.35f }) { Chevron(u * 76f) }
            }
            LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.weight(1f).fillMaxHeight()) {
                items(n) { i ->
                    val size = Modifier.size(w, h)
                    if (tab == 0) {
                        if (i == mine.size) NewPhotoTile(m, size, onCamera, onGallery)
                        else {
                            val it = mine[i]
                            val file = if (it is RoomWorld.Mine) it.w.world else (it as RoomWorld.Photo).file
                            val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.path) { value = withContext(Dispatchers.IO) { PhotoLibrary.thumbnail(file, 480) }?.asImageBitmap() }
                            val on = when (choice) { is RoomWorld.Mine -> (it as? RoomWorld.Mine)?.w?.world?.path == choice.w.world.path; is RoomWorld.Photo -> (it as? RoomWorld.Photo)?.file?.path == choice.file.path; else -> false }
                            WorldTile(m, size, it.title, on, null, { onPick(it) }) { b -> bmp?.let { p -> Image(p, null, contentScale = ContentScale.Crop, modifier = b) } }
                        }
                    } else if (i == 0) {
                        val w0 = community
                        val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, w0?.world?.path) { value = w0?.let { x -> withContext(Dispatchers.IO) { PhotoLibrary.thumbnail(x.world, 480) }?.asImageBitmap() } }
                        val on = w0 != null && (choice as? RoomWorld.Mine)?.w?.world?.path == w0.world.path
                        WorldTile(m, size, if (rolling) "Looking..." else "Random", on, null, onRandom) { b ->
                            Box(b.background(Brush.verticalGradient(listOf(Color(0xFFFFA23C), Color(0xFFD9480F)))))
                            bmp?.let { p -> Image(p, null, contentScale = ContentScale.Crop, modifier = b) }
                            Image(painterResource(R.drawable.hi_dice), null, modifier = Modifier.align(Alignment.Center).padding(bottom = h * 0.16f).size(h * (if (bmp == null) 0.5f else 0.3f)))
                        }
                    } else {
                        val st = journey[i - 1]
                        val pic = drawableId("jw_bg_" + st.name.lowercase())
                        val open = PlayerProfile.isUnlocked(st)
                        WorldTile(m, size, worldName(st), (choice as? RoomWorld.Official)?.style == st, if (open) null else "locked", { onPick(RoomWorld.Official(st)) }) { b ->
                            if (pic != 0) Image(painterResource(pic), null, contentScale = ContentScale.Crop, modifier = b)
                        }
                    }
                }
            }
            Box(Modifier.size(arrow, h).clickable(remember { MutableInteractionSource() }, null) { go(page + 1) }, contentAlignment = Alignment.CenterEnd) {
                if (pages > 1 && state.canScrollForward) Chevron(u * 76f)
            }
        }
        if (pages in 2..12) Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.align(Alignment.BottomCenter)) {
            for (p in 0 until pages) Box(Modifier.size(u * 24f).background(if (p == page) Color(0xFF9AF0FF) else Color(0xFF0E3C98), CircleShape).border(u * 3f, if (p == page) Color.White else Color(0xFF2F78E0), CircleShape))
        }
    }
}

@Composable
private fun WorldTile(m: ShopMetrics, modifier: Modifier, title: String, on: Boolean, lock: String?, onClick: () -> Unit, art: @Composable BoxScope.(Modifier) -> Unit) {
    val u = m.u
    val shape = RoundedCornerShape(u * 34f)
    BoxWithConstraints(modifier) {
        val w = maxWidth
        Box(
            Modifier.fillMaxSize().clip(shape).background(Color(0xFF0A1738)).border(u * (if (on) 10f else 5f), if (on) Color(0xFF4CF05A) else Color(0xFFA8CBFF), shape)
                .clickable(remember { MutableInteractionSource() }, null, enabled = lock == null, onClick = onClick)
        ) {
            Box(Modifier.fillMaxSize().padding(u * 4f).clip(RoundedCornerShape(u * 30f))) {
                art(Modifier.fillMaxSize())
                if (lock != null) { Box(Modifier.fillMaxSize().background(Color(0x99061030))); Image(painterResource(R.drawable.hi_lock), "Locked", modifier = Modifier.align(Alignment.Center).padding(bottom = u * 40f).size(u * 90f)) }
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xB3050C26)).padding(vertical = u * 9f), contentAlignment = Alignment.Center) {
                    val t = title.uppercase()
                    OutlinedText(t, fontSize = fitFont(t, u * 38f, w - u * 40f), outlineWidth = 7f, maxLines = 1, tight = true)
                }
            }
        }
        if (on) CheckDot(u * 66f, Modifier.align(Alignment.TopEnd).padding(u * 2f))
    }
}

/** the last tile of MY WORLDS: a new photo from the camera or from the gallery */
@Composable
private fun NewPhotoTile(m: ShopMetrics, modifier: Modifier, onCamera: () -> Unit, onGallery: () -> Unit) {
    val u = m.u
    Column(modifier, verticalArrangement = Arrangement.spacedBy(u * 12f)) {
        for ((ic, t, f) in listOf(Triple(R.drawable.hi_camera, "CAMERA", onCamera), Triple(R.drawable.hi_photo, "GALLERY", onGallery))) SystemCard(m, Modifier.fillMaxWidth().weight(1f).clickable(remember { MutableInteractionSource() }, null, onClick = f)) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = u * 16f), contentAlignment = Alignment.Center) {
                val i = minOf(maxHeight * 0.7f, u * 96f)
                val tw = maxWidth - i - u * 12f
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(ic), null, modifier = Modifier.size(i)); Spacer(Modifier.width(u * 12f))
                    OutlinedText(t, fontSize = fitFont(t, u * 40f, tw), maxLines = 1, tight = true)
                }
            }
        }
    }
}

/** a guest: the world the host has chosen, and what happens now */
@Composable
private fun BoxScope.GuestView(m: ShopMetrics) {
    val u = m.u
    val pic = drawableId("jw_bg_" + RoomSync.worldStyle.ifEmpty { "Classic" }.lowercase())
    if (pic != 0) Image(painterResource(pic), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33061030), Color(0xE6061030)))))
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = u * 34f), horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedText(RoomSync.world.ifEmpty { "..." }.uppercase(), fontSize = (u * 84f).tsp(), color = Ds.Gold, outlineWidth = 11f, maxLines = 1, tight = true)
        if (RoomSync.mode.coop) OutlinedText("WAVES: ${com.arsniper.game.progress.TeamRules.wavesTitle(RoomSync.waves)}   ·   LEVEL: ${RoomSync.level.title}", fontSize = (u * 42f).tsp(), color = Color(0xFF9AF0FF), maxLines = 1, tight = true)
        OutlinedText("Waiting for the host to start", fontSize = (u * 42f).tsp(), maxLines = 1, tight = true)
    }
}

/** below: the code to share while nobody is here; then the players and START */
@Composable
private fun RoomBar(m: ShopMetrics, host: Boolean, clock: Int, note: String, bad: Boolean, busy: Boolean, onStart: () -> Unit) {
    val u = m.u
    val context = LocalContext.current
    val alone = CoopClient.peers < 2
    // clock: read again every 1.5 seconds (who is still here)
    val here = clock.let { RoomSync.present() }
    val missing = clock.let { RoomSync.missing() }
    fun share() {
        val text = "Play SnapBoo with me! Multiplayer, JOIN ROOM, code: ${CoopClient.code}"
        runCatching { context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "Share the code")) }
    }
    RoomPanel(m, Modifier.fillMaxWidth().height(u * 178f)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = u * 30f)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (alone) Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.hi_friends), null, modifier = Modifier.size(u * 118f))
                    Spacer(Modifier.width(u * 18f))
                    OutlinedText("YOUR ROOM CODE", fontSize = (u * 40f).tsp(), maxLines = 1, tight = true)
                } else Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(u * 16f)) {
                        PlayerChip(m, PlayerProfile.avatar, "You", if (RoomSync.mode.teams) RoomSync.myTeam else -1) { if (RoomSync.mode.teams) RoomSync.switchTeam() }
                        for (p in here) PlayerChip(m, p.avatar, p.name, if (RoomSync.mode.teams) p.team else -1) { if (host && RoomSync.mode.teams) RoomSync.switchTeam(p.id) }
                    }
                    val t = note.ifEmpty { missing?.let { if (host && it.startsWith("Teams")) "Teams must be equal: tap a player to move" else it } ?: if (host) "Everybody is here" else if (RoomSync.mode.teams) "Tap your picture to change teams" else "Ready" }
                    OutlinedText(t, fontSize = (u * 27f).tsp(), color = if (bad) Color(0xFFFF9A9A) else Ds.Muted, outline = null, maxLines = 1, tight = true)
                }
            }
            if (alone && note.isNotEmpty()) { OutlinedText(note, fontSize = (u * 28f).tsp(), color = if (bad) Color(0xFFFF9A9A) else Ds.Muted, outline = null, maxLines = 2, modifier = Modifier.width(u * 260f)); Spacer(Modifier.width(u * 14f)) }
            val shape = RoundedCornerShape(50)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(u * 104f).background(Color(0xFF060F33), shape).border(u * 5f, Color(0xFF3FA4FF), shape)
            ) {
                OutlinedText(CoopClient.code, fontSize = (u * (if (alone) 70f else 54f)).tsp(), color = Color(0xFFFFE23C), outlineWidth = 9f, maxLines = 1, tight = true, modifier = Modifier.padding(horizontal = u * 34f))
                Box(
                    Modifier.size(u * 120f, u * 104f).background(Brush.verticalGradient(listOf(Color(0xFF4DB8FF), Color(0xFF1560E0))), shape).border(u * 4f, Color(0xFFA6E0FF), shape)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("code", CoopClient.code))
                        }, contentAlignment = Alignment.Center
                ) { Image(painterResource(R.drawable.hi_copy), "Copy the code", modifier = Modifier.size(u * 74f)) }
            }
            Spacer(Modifier.width(u * 22f))
            if (alone) Box(Modifier.size(u * 440f, u * 118f)) { RoomButton(m, R.drawable.hi_share, "SHARE CODE", "", true, Modifier.fillMaxSize()) { share() } }
            else {
                Box(Modifier.size(u * 118f, u * 110f).background(Brush.verticalGradient(listOf(Color(0xFF4DB8FF), Color(0xFF1560E0))), RoundedCornerShape(u * 34f)).border(u * 4f, Color(0xFFA6E0FF), RoundedCornerShape(u * 34f)).clickable(remember { MutableInteractionSource() }, null) { share() }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.hi_share), "Share the code", modifier = Modifier.size(u * 78f))
                }
                if (host) {
                    Spacer(Modifier.width(u * 18f))
                    val on = missing == null && !busy
                    if (on) GreenButton(m, "START GAME", u * 380f, u * 118f, onClick = onStart)
                    else Box(Modifier.size(u * 380f, u * 118f).background(Ds.Disabled, RoundedCornerShape(u * 48f)), contentAlignment = Alignment.Center) { OutlinedText(if (busy) "WAIT..." else "START GAME", fontSize = (u * 50f).tsp(), color = Color(0xFFB8C6E6), maxLines = 1, tight = true) }
                }
            }
        }
    }
}

@Composable
private fun PlayerChip(m: ShopMetrics, avatar: Int, name: String, team: Int, onClick: () -> Unit) {
    val u = m.u
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(u * 124f).clickable(remember { MutableInteractionSource() }, null, onClick = onClick)) {
        Box(Modifier.size(u * 82f).background(if (team < 0) Ds.Gold else teamColor(team), CircleShape), contentAlignment = Alignment.Center) { AvatarCircle(avatar, u * 72f, selected = false) }
        OutlinedText(name, fontSize = fitFont(name, u * 28f, u * 122f), color = if (team < 0) Color.White else teamColor(team), maxLines = 1, tight = true)
    }
}

/** the code of a friend's room: five places and the letters that codes are made of, so no keyboard covers the screen */
@Composable
private fun JoinPanel(m: ShopMetrics, busy: Boolean, onJoin: (String) -> Unit) {
    val u = m.u
    var code by rememberSaveable { mutableStateOf("") }
    RoomPanel(m, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(u * 30f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until 5) Box(
                    Modifier.size(u * 112f, u * 128f).background(Color(0xFF060F33), RoundedCornerShape(u * 26f)).border(u * 5f, if (i == code.length) Ds.Gold else Color(0xFF3FA4FF), RoundedCornerShape(u * 26f)), contentAlignment = Alignment.Center
                ) { OutlinedText(code.getOrNull(i)?.toString() ?: "", fontSize = (u * 82f).tsp(), color = Color(0xFFFFE23C), outlineWidth = 9f, maxLines = 1, tight = true) }
                Spacer(Modifier.width(u * 20f))
                if (busy) OutlinedText("Joining...", fontSize = (u * 46f).tsp(), maxLines = 1, tight = true, modifier = Modifier.width(u * 330f))
                else if (code.length == 5) GreenButton(m, "JOIN", u * 330f, u * 124f) { onJoin(code) }
                else Box(Modifier.size(u * 330f, u * 124f).background(Ds.Disabled, RoundedCornerShape(u * 50f)), contentAlignment = Alignment.Center) { OutlinedText("JOIN", fontSize = (u * 62f).tsp(), color = Color(0xFFB8C6E6), maxLines = 1, tight = true) }
            }
            Box(Modifier.height(u * 56f), contentAlignment = Alignment.Center) {
                val t = if (CoopClient.status == CoopStatus.Error || CoopClient.status == CoopStatus.Closed) CoopClient.message else ""
                if (t.isNotEmpty()) OutlinedText(t, fontSize = (u * 32f).tsp(), color = Color(0xFFFF9A9A), outline = null, maxLines = 1, tight = true)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val rows = listOf("23456789", "ABCDEFGHJKM", "NPQRSTUVWXYZ")
                val g = u * 12f
                val kh = minOf((maxHeight - g * 2f) / 3f, u * 150f)
                val kw = minOf((maxWidth - g * 11f) / 12f, kh * 1.3f)
                Column(verticalArrangement = Arrangement.spacedBy(g), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    for ((r, row) in rows.withIndex()) Row(horizontalArrangement = Arrangement.spacedBy(g)) {
                        for (c in row) Key(m, "$c", kw, kh) { if (code.length < 5) code += c }
                        if (r == 0) Key(m, "DELETE", kw * 2f + g, kh, red = true) { code = code.dropLast(1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(m: ShopMetrics, t: String, w: Dp, h: Dp, red: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(m.u * 26f)
    Box(
        Modifier.size(w, h).background(if (red) Color(0xFF5A0A12) else Color(0xFF0A2A6B), shape).padding(bottom = h * 0.07f)
            .background(Brush.verticalGradient(if (red) listOf(Color(0xFFFF7A6B), Color(0xFFD02A2A)) else listOf(Color(0xFF3F92F0), Color(0xFF1A4FBC))), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { OutlinedText(t, fontSize = fitFont(t, h * 0.56f, w * 0.84f), maxLines = 1, tight = true) }
}
