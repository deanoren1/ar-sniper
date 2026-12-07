package com.arsniper.ui.arena

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.data.PhotoLibrary
import com.arsniper.data.PickImport
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.ml.AiWorld
import com.arsniper.ml.AiWorldWorker
import com.arsniper.ml.CommunityWorlds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.IconGlyph
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.rememberGalleryPicker
import com.arsniper.ui.theme.GameButtonStyle
import com.arsniper.ui.theme.GameColors
import java.io.File

/** עולם AI שמור בארנה: תמונת המקור שלו, ותמונת העולם */
internal class SavedWorld(val source: File, val world: File, val style: ArenaStyle, val key: String)

/** מעקב אחרי עולמות קהילה: מה שיתפתי (מפתח -> מזהה), מה הורדתי (מפתח -> מזהה), ומה כבר ראיתי ב-RANDOM */
internal object CommunityState {
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("community_worlds", android.content.Context.MODE_PRIVATE)
    fun sharedId(context: android.content.Context, key: String): String? = prefs(context).getString("shared_$key", null)
    fun setShared(context: android.content.Context, key: String, id: String?) { prefs(context).edit().apply { if (id == null) remove("shared_$key") else putString("shared_$key", id) }.apply() }
    fun originId(context: android.content.Context, key: String): String? = prefs(context).getString("origin_$key", null)
    fun setOrigin(context: android.content.Context, key: String, id: String) { prefs(context).edit().putString("origin_$key", id).apply() }
    fun clear(context: android.content.Context, key: String) { prefs(context).edit().remove("shared_$key").remove("origin_$key").apply() }
    fun seen(context: android.content.Context): Set<String> = prefs(context).getStringSet("seen", emptySet()) ?: emptySet()
    fun addSeen(context: android.content.Context, id: String) {
        val set = seen(context).toMutableSet().apply { add(id) }
        prefs(context).edit().putStringSet("seen", set.toList().takeLast(200).toSet()).apply()
    }
}

/** מועדפים: מפתחות התמונות שסומנו בכוכב */
private object WorldFavorites {
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("world_favorites", android.content.Context.MODE_PRIVATE)
    fun all(context: android.content.Context): Set<String> = prefs(context).getStringSet("keys", emptySet()) ?: emptySet()
    fun toggle(context: android.content.Context, key: String) {
        val set = all(context).toMutableSet()
        if (!set.add(key)) set.remove(key)
        prefs(context).edit().putStringSet("keys", set).apply()
    }
    fun remove(context: android.content.Context, key: String) {
        prefs(context).edit().putStringSet("keys", all(context).toMutableSet().apply { remove(key) }).apply()
    }
}

/**
 * מוחק עולם שמור מהמכשיר: כל קבצי העולם של התמונה בארנה הזאת (גם בסגנונות ישנים) וקובץ המקור של ה-AI.
 * התמונה המקורית בספרייה נשארת, ועולמות של ארנות אחרות מאותה תמונה לא נמחקים.
 */
private fun deleteSavedWorld(context: android.content.Context, w: SavedWorld) {
    try {
        val dir = File(context.filesDir, "ai_world")
        val family = (AiWorld.serverStyle(w.style) ?: return).substringBefore("_")
        val pattern = Regex("^" + Regex.escape(w.key) + "_" + Regex.escape(family) + "(_[a-z0-9]+)?\\.jpg$")
        (dir.listFiles() ?: emptyArray()).filter { pattern.matches(it.name) }.forEach { it.delete() }
        // קובץ המקור של ה-AI נמחק רק אם לא נשארו לתמונה עולמות בארנות אחרות
        val others = (dir.listFiles() ?: emptyArray()).any { !it.name.startsWith("src_") && it.name.startsWith(w.key + "_") }
        if (!others) AiWorldWorker.sourceFile(context, w.key).delete()
        WorldFavorites.remove(context, w.key)
        CommunityState.clear(context, w.key)
    } catch (_: Exception) {
    }
}

/** כל העולמות השמורים בכל הארנות (החדש ראשון). רק כאלה שאפשר להפעיל, כלומר שתמונת המקור שלהם עדיין קיימת */
internal fun allSavedWorlds(context: android.content.Context): List<SavedWorld> {
    val result = ArrayList<SavedWorld>()
    for (style in ArenaStyle.values()) result += savedWorlds(context, style)
    return result.sortedByDescending { it.world.lastModified() }
}

/** העולמות השמורים של ארנה אחת */
private fun savedWorlds(context: android.content.Context, style: ArenaStyle): List<SavedWorld> {
    val serverStyle = AiWorld.serverStyle(style) ?: return emptyList()
    val dir = File(context.filesDir, "ai_world")
    // כל העולמות של משפחת הארנה (גם כאלה שנוצרו בסגנון ישן), אחד לכל תמונה; המועדף: הסגנון הנוכחי
    val family = serverStyle.substringBefore("_")
    val pattern = Regex("^(.+)_" + Regex.escape(family) + "(_[a-z0-9]+)?\\.jpg$")
    val byKey = (dir.listFiles() ?: emptyArray())
        .filter { !it.name.startsWith("src_") && pattern.matches(it.name) }
        .groupBy { pattern.matchEntire(it.name)!!.groupValues[1] }
    return byKey.map { (key, list) ->
        val world = list.firstOrNull { it.name == "${key}_$serverStyle.jpg" } ?: list.maxByOrNull { it.lastModified() }!!
        key to world
    }
        .sortedByDescending { it.second.lastModified() }
        .mapNotNull { (key, world) ->
            val lib = File(File(context.filesDir, "library"), "$key.jpg")
            val src = if (lib.exists()) lib else AiWorldWorker.sourceFile(context, key).takeIf { it.exists() }
            src?.let { SavedWorld(it, world, style, key) }
        }
}

/**
 * מסך בחירת אופן המשחק בארנה שנבחרה. המבנה קבוע, הרקע והצבעים לפי מוטיב הארנה.
 * כרטיסים: MY WORLDS (רק אם יש עולמות שמורים), USE LAST PHOTO (רק אם יש תמונה קודמת), NEW PHOTO (מצלמה / גלריה).
 * RANDOM (עולמות קהילה) יתווסף כשיהיו עולמות קהילה בשרת.
 */
@Composable
fun ArenaModeScreen(
    style: ArenaStyle,
    onBack: () -> Unit,
    onShop: () -> Unit,
    onUseLast: (File) -> Unit,
    onPlayWorld: (File, ArenaStyle, String?) -> Unit,
    onCamera: () -> Unit,
    onGalleryImported: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayerProfile.revision.hashCode()
    val context = LocalContext.current
    val lastFile = remember { PhotoLibrary.list(context).firstOrNull { PhotoLibrary.isReviewed(it) } }
    val lastThumb = remember(lastFile) { lastFile?.let { PhotoLibrary.thumbnail(it, 480) } }
    // האם לתמונה האחרונה כבר יש עולם AI בארנה הזו (אז נטען מיד), או שייווצר עולם חדש
    val aiStyleName = com.arsniper.ml.AiWorld.serverStyle(style)
    val lastWorldReady = remember(lastFile, aiStyleName) {
        if (lastFile == null || aiStyleName == null) false
        else try {
            com.arsniper.ml.AiWorld.cachedWorldFile(context, com.arsniper.ml.AnalysisCache.keyFor(lastFile), aiStyleName) != null
        } catch (_: Exception) { false }
    }
    var worldsRevision by remember { mutableStateOf(0) }
    val worlds = remember(style, worldsRevision) { allSavedWorlds(context) }
    val thisArenaWorlds = remember(worlds) { worlds.filter { it.style == style } }
    var favorites by remember { mutableStateOf(WorldFavorites.all(context)) }
    var filter by remember { mutableStateOf<Any>(style) } // ArenaStyle, או "fav", או "all"
    val worldThumbs = remember(worlds, style) { worlds.filter { it.style == style }.take(4).map { PhotoLibrary.thumbnail(it.world, 240) } }
    var message by remember { mutableStateOf<String?>(null) }
    var showWorlds by remember { mutableStateOf(false) }
    // קלאסי (בלי AI): "העולמות שלי" הם התמונות שכבר צילמת ונותחו, ו-RANDOM מגריל אחת מהן (בלי אינטרנט)
    var photosRevision by remember { mutableStateOf(0) }
    val classicPhotos = remember(photosRevision) {
        if (aiStyleName == null) PhotoLibrary.list(context).filter { PhotoLibrary.isReviewed(it) } else emptyList()
    }
    var showPhotos by remember { mutableStateOf(false) }
    var confirmDeletePhoto by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var aiLeft by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(Unit) { aiLeft = withContext(Dispatchers.IO) { AiWorld.quotaLeft(context) } }
    var confirmShare by remember { mutableStateOf<SavedWorld?>(null) }
    var confirmReport by remember { mutableStateOf<String?>(null) }
    var communityRevision by remember { mutableStateOf(0) }
    var confirmDelete by remember { mutableStateOf<SavedWorld?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val picker = rememberGalleryPicker { uri -> PickImport.start(context, uri) }
    val importState = PickImport.state
    LaunchedEffect(importState) {
        when (importState) {
            PickImport.OK -> { PickImport.consume(); onGalleryImported() }
            PickImport.FAILED -> { PickImport.consume(); message = "Could not open that photo" }
            else -> Unit
        }
    }
    LaunchedEffect(message) {
        if (message != null) { kotlinx.coroutines.delay(2500); message = null }
    }

    val journeyIndex = com.arsniper.game.progress.Journey.indexOf(style)
    // טעינה מוקדמת של המפלצות של העולם ברקע, כדי שהכניסה למשחק תהיה מהירה
    androidx.compose.runtime.LaunchedEffect(style) {
        withContext(Dispatchers.Default) { runCatching { com.arsniper.ui.game.MonsterSprites.load(context, style.worldKey) } }
    }
    val titleRes = WORLD_TITLES.getOrNull(journeyIndex)
    val bgRes = WORLD_BACKGROUNDS.getOrNull(journeyIndex)
    var outOfTickets by remember { mutableStateOf(false) }
    var officialBusy by remember { mutableStateOf(false) }
    // יצירת עולם AI עולה כרטיס: בלי כרטיסים מציגים חלון במקום לפתוח מצלמה או גלריה
    fun createWith(action: () -> Unit) {
        if (aiStyleName != null && PlayerProfile.aiTickets <= 0) outOfTickets = true else action()
    }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF050B1C))) {
        // רקע העולם
        if (bgRes != null) {
            Image(androidx.compose.ui.res.painterResource(bgRes), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val tint = Color(style.tint)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(tint, Color(0xFF0B1B3A), 0.55f), lerp(tint, Color(0xFF050B1C), 0.8f)))))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66000000), Color(0x11000000), Color(0x55000000)))))

        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight
            val topH = h * 0.12f
            // שורה עליונה: חזרה, כוכבים, שם העולם, מטבעות
            Box(Modifier.fillMaxWidth().height(topH).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.CenterStart)) {
                    GameIconButton(icon = GameIcon.Back, onClick = onBack, style = GameButtonStyle.Primary, size = 38.dp)
                    val maxStars = 3 * com.arsniper.game.progress.Journey.worlds.count { it.style != null && !it.style.testMode }
                    OutlinedText(
                        "★ ${PlayerProfile.totalStars}/$maxStars", fontSize = 15.sp, color = Color.White, outline = null,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1636))
                            .border(2.dp, Color(0xFFFFC83A), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 3.dp)
                    )
                }
                if (titleRes != null) {
                    Image(
                        androidx.compose.ui.res.painterResource(titleRes), style.title, contentScale = ContentScale.Fit,
                        // כותרת גדולה, בשורה של המטבעות (לתמונות הכותרת יש שוליים שקופים)
                        modifier = Modifier.align(Alignment.Center).fillMaxHeight().fillMaxWidth(0.42f)
                            .graphicsLayer { scaleX = 1.55f; scaleY = 1.55f }
                    )
                } else {
                    OutlinedText(style.title, fontSize = 22.sp, color = Color.White, outlineWidth = 10f, modifier = Modifier.align(Alignment.Center))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.CenterEnd)) {
                    CurrencyBar(PlayerProfile.coins, PlayerProfile.diamonds)
                    GameIconButton(icon = GameIcon.Cart, onClick = onShop, style = GameButtonStyle.Secondary, size = 38.dp)
                }
            }

            // קושי: שורה מתחת לכותרת
            val diff = PlayerProfile.difficulty
            val pillH = h * 0.075f
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topH)
            ) {
                for ((d, res) in listOf(
                    com.arsniper.game.progress.Difficulty.EASY to if (diff == com.arsniper.game.progress.Difficulty.EASY) com.arsniper.R.drawable.wm_pill_easy_on else com.arsniper.R.drawable.wm_pill_easy_off,
                    com.arsniper.game.progress.Difficulty.NORMAL to if (diff == com.arsniper.game.progress.Difficulty.NORMAL) com.arsniper.R.drawable.wm_pill_normal_on else com.arsniper.R.drawable.wm_pill_normal_off,
                    com.arsniper.game.progress.Difficulty.HARD to if (diff == com.arsniper.game.progress.Difficulty.HARD) com.arsniper.R.drawable.wm_pill_hard_on else com.arsniper.R.drawable.wm_pill_hard_off
                )) {
                    BoardImage(res, Modifier.size(pillH * 2.58f, pillH), onClick = { PlayerProfile.difficulty = d })
                }
            }

            // הכרטיסים (מהעיצוב, בקואורדינטות של התמונה 1432x626): CREATE, QUICK PLAY, MY WORLDS, RANDOM
            val cardsTop = topH + pillH + 6.dp
            val availW = w * 0.96f
            val availH = h - cardsTop - 2.dp
            val unit = minOf(availW / MENU_W, availH / MENU_H) // dp לכל פיקסל בעיצוב
            Box(
                Modifier.align(Alignment.TopCenter)
                    .padding(top = cardsTop + (availH - unit * MENU_H) / 2)
                    .size(unit * MENU_W, unit * MENU_H)
            ) {
                fun Modifier.at(x: Float, y: Float, ww: Float, hh: Float) =
                    this.then(Modifier.padding(start = unit * x, top = unit * y).size(unit * ww, unit * hh))

                // חלון CREATE: דוגמה לפני/אחרי של העולם
                Box(Modifier.at(60f, 116f, 608f, 351f).clip(RoundedCornerShape(unit * 40f)).background(Color(0xFF1A0B36))) {
                    WORLD_EXAMPLES.getOrNull(journeyIndex)?.let {
                        Image(androidx.compose.ui.res.painterResource(it), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                // חלון QUICK PLAY: תמונה של השלב המוכן (בינתיים תמונת העולם)
                Box(Modifier.at(722f, 141f, 307f, 238f).clip(RoundedCornerShape(unit * 30f)).background(Color(0xFF0B1636))) {
                    if (bgRes != null) Image(androidx.compose.ui.res.painterResource(bgRes), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                BoardImage(if (aiStyleName != null) com.arsniper.R.drawable.wm_menu else com.arsniper.R.drawable.wm_menu_classic, Modifier.fillMaxSize())

                if (aiStyleName != null) {
                    // כרטיסי AI: המספר מתעדכן
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.at(604f, 42f, 90f, 46f).wrapContentSize(Alignment.CenterStart)
                    ) {
                        OutlinedText("AI ", fontSize = (unit.value * 30f).sp, color = Color.White, outlineWidth = 6f)
                        OutlinedText("${PlayerProfile.aiTickets}", fontSize = (unit.value * 32f).sp, color = Color(0xFFFFD21F), outlineWidth = 6f)
                    }
                } else {
                    // קלאסי: בלי AI ובלי כרטיסים; מצלמה או גלריה, בחינם
                    OutlinedText(
                        "MY PHOTO", fontSize = (unit.value * 40f).sp, color = Color.White, outlineWidth = 8f,
                        modifier = Modifier.at(200f, 34f, 360f, 60f).wrapContentSize(Alignment.CenterStart)
                    )
                    Box(
                        Modifier.at(548f, 38f, 140f, 54f)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.verticalGradient(listOf(Color(0xFF3A1070), Color(0xFF22084A))))
                            .border((unit.value * 4f).dp, Color(0xFF39E26A), RoundedCornerShape(50)),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedText("FREE", fontSize = (unit.value * 34f).sp, color = Color(0xFF6BFF8E), outlineWidth = 6f)
                    }
                }

                // הכוכבים של העולם
                val stars = PlayerProfile.starsOf(style)
                Box(
                    Modifier.at(730f, 398f, 262f, 78f)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.verticalGradient(listOf(Color(0xFF0A2390), Color(0xFF020F5E))))
                        .border((unit.value * 4f).dp, Color(0xFF2FA8FF), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(unit * 8f), verticalAlignment = Alignment.CenterVertically) {
                        for (i in 0 until 3) {
                            Image(
                                androidx.compose.ui.res.painterResource(if (i < stars) com.arsniper.R.drawable.wm_star_gold else com.arsniper.R.drawable.wm_star_grey),
                                null, modifier = Modifier.size(unit * 60f)
                            )
                        }
                    }
                }

                HotSpot(Modifier.at(52f, 489f, 270f, 85f)) { createWith(onCamera) }
                HotSpot(Modifier.at(337f, 489f, 275f, 85f)) { createWith { picker.launch() } }
                // QUICK PLAY: השלב המוכן (בינתיים העולם הרשמי מהשרת)
                HotSpot(Modifier.at(687f, 492f, 310f, 82f)) {
                    val serverStyle = aiStyleName
                    if (officialBusy) return@HotSpot
                    if (serverStyle == null) { message = "No official world for this arena yet"; return@HotSpot }
                    officialBusy = true
                    message = "Loading the official world..."
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { CommunityWorlds.downloadOfficial(context, serverStyle) }
                        officialBusy = false
                        when (result) {
                            is CommunityWorlds.Result.Ok -> { message = null; onPlayWorld(result.value.first, style, null) }
                            is CommunityWorlds.Result.Error ->
                                message = if (result.message == "none") "The official world is coming soon" else "No connection to load the official world"
                        }
                    }
                }
                HotSpot(Modifier.at(1067f, 9f, 355f, 295f)) {
                    if (aiStyleName == null) {
                        if (classicPhotos.isEmpty()) message = "No photos yet: take your first photo!" else showPhotos = true
                        return@HotSpot
                    }
                    if (thisArenaWorlds.isEmpty()) message = "No saved worlds yet: create your first world!" else { filter = style; showWorlds = true }
                }
                HotSpot(Modifier.at(1042f, 319f, 360f, 295f)) {
                    if (aiStyleName == null) {
                        // קלאסי: תמונה אקראית מהתמונות שלך (לא האחרונה, אם יש יותר מאחת)
                        val pick = classicPhotos.drop(if (classicPhotos.size > 1) 1 else 0).randomOrNull()
                        if (pick == null) message = "Take your first photo to play!" else onUseLast(pick)
                        return@HotSpot
                    }
                    val serverStyle = AiWorld.serverStyle(style)
                    if (busy) return@HotSpot
                    if (serverStyle == null) { message = "No worlds to explore for this arena"; return@HotSpot }
                    busy = true
                    message = "Looking for a world..."
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            CommunityWorlds.downloadRandom(context, serverStyle, CommunityState.seen(context))
                        }
                        busy = false
                        when (result) {
                            is CommunityWorlds.Result.Ok -> {
                                message = null
                                val (file, id) = result.value
                                CommunityState.setOrigin(context, file.nameWithoutExtension, id)
                                CommunityState.addSeen(context, id)
                                onPlayWorld(file, style, null)
                            }
                            is CommunityWorlds.Result.Error ->
                                message = if (result.message == "none") "No worlds here yet. Create one and share it!" else "RANDOM needs an internet connection"
                        }
                    }
                }
            }
        }

        if (outOfTickets) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { outOfTickets = false },
                title = { androidx.compose.material3.Text("Out of AI tickets") },
                text = { androidx.compose.material3.Text("Every new AI world uses one ticket. Get more tickets in the shop, or play the official world, RANDOM and your saved worlds for free.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { outOfTickets = false; onShop() }) { androidx.compose.material3.Text("SHOP") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { outOfTickets = false }) { androidx.compose.material3.Text("CLOSE") }
                }
            )
        }

        if (showPhotos) {
            // קלאסי: התמונות שכבר נותחו, לחיצה משחקת מיד (בלי סקירה ובלי ניתוח מחדש)
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xF0050B1C)).clickable { showPhotos = false },
                contentAlignment = Alignment.Center
            ) {
                androidx.activity.compose.BackHandler { showPhotos = false }
                GameIconButton(
                    icon = GameIcon.Back, onClick = { showPhotos = false }, style = GameButtonStyle.Primary, size = 36.dp,
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.clickable(enabled = false) {}
                ) {
                    OutlinedText("MY PHOTOS", fontSize = 24.sp, color = Color.White, outlineWidth = 10f)
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp)
                    ) {
                        items(classicPhotos.size) { i ->
                            val f = classicPhotos[i]
                            val bmp = remember(f.path) { PhotoLibrary.thumbnail(f, 480) }
                            Box(
                                modifier = Modifier
                                    .size(width = 230.dp, height = 140.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(3.dp, Color(0xFF8E4DFF), RoundedCornerShape(16.dp))
                                    .background(Color(0x55000000))
                                    .clickable { showPhotos = false; onUseLast(f) }
                            ) {
                                if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                OutlinedText("DELETE", fontSize = 11.sp, color = Color.White, outline = null,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 76.dp, bottom = 6.dp)
                                        .background(Color(0xCC8A1F2B), RoundedCornerShape(10.dp))
                                        .clickable { confirmDeletePhoto = f }
                                        .padding(horizontal = 8.dp, vertical = 3.dp))
                                OutlinedText("PLAY", fontSize = 14.sp, color = Color.White, outline = null,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                        .background(Color(0xFF1E9E45), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 2.dp))
                            }
                        }
                    }
                    OutlinedText("Tap outside to close", fontSize = 12.sp, color = GameColors.Ice, outline = null)
                }
            }
        }
        confirmDeletePhoto?.let { f ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmDeletePhoto = null },
                title = { androidx.compose.material3.Text("Delete this photo?") },
                text = { androidx.compose.material3.Text("The photo will be removed from the game on this device and cannot be recovered. Photos in your phone gallery are not affected.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        confirmDeletePhoto = null
                        PhotoLibrary.delete(f)
                        photosRevision++
                        if (classicPhotos.size <= 1) showPhotos = false
                    }) { androidx.compose.material3.Text("DELETE") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { confirmDeletePhoto = null }) { androidx.compose.material3.Text("CANCEL") }
                }
            )
        }

        if (showWorlds) {
            // גלריית העולמות: סינון לפי ארנה או מועדפים, כוכב לכל עולם, ולחיצה מפעילה אותו
            val shown = when (val f = filter) {
                "fav" -> worlds.filter { it.key in favorites }
                "all" -> worlds
                is ArenaStyle -> worlds.filter { it.style == f }
                else -> worlds
            }
            val arenasWithWorlds = ArenaStyle.values().filter { st -> worlds.any { it.style == st } }
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xF0050B1C)).clickable { showWorlds = false },
                contentAlignment = Alignment.Center
            ) {
                androidx.activity.compose.BackHandler { showWorlds = false }
                GameIconButton(
                    icon = GameIcon.Back, onClick = { showWorlds = false }, style = GameButtonStyle.Primary, size = 36.dp,
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.clickable(enabled = false) {}
                ) {
                    OutlinedText("MY WORLDS", fontSize = 24.sp, color = Color.White, outlineWidth = 10f)
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp)
                    ) {
                        item { FilterChip("ALL (${worlds.size})", filter == "all") { filter = "all" } }
                        item { FilterChip("★ (${worlds.count { it.key in favorites }})", filter == "fav") { filter = "fav" } }
                        items(arenasWithWorlds.size) { i ->
                            val st = arenasWithWorlds[i]
                            FilterChip("${st.title} (${worlds.count { it.style == st }})", filter == st) { filter = st }
                        }
                    }
                    if (shown.isEmpty()) {
                        OutlinedText(
                            if (filter == "fav") "No favorites yet. Tap the star on a world." else "No worlds here yet.",
                            fontSize = 14.sp, color = GameColors.Ice, outline = null,
                            modifier = Modifier.padding(vertical = 40.dp)
                        )
                    } else {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp)
                        ) {
                            items(shown.size) { i ->
                                val w = shown[i]
                                val bmp = remember(w) { PhotoLibrary.thumbnail(w.world, 480) }
                                val fav = w.key in favorites
                                Box(
                                    modifier = Modifier
                                        .size(width = 230.dp, height = 140.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(3.dp, Color(0xFF8E4DFF), RoundedCornerShape(16.dp))
                                        .background(Color(0x55000000))
                                        .clickable { onPlayWorld(w.source, w.style, w.key) }
                                ) {
                                    if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    OutlinedText(w.style.title, fontSize = 11.sp, color = Color.White, outline = null,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                            .background(Color(0xAA000000), RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 1.dp))
                                    OutlinedText(if (fav) "★" else "☆", fontSize = 22.sp, color = if (fav) GameColors.Yellow else Color.White, outline = null,
                                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                                            .background(Color(0xAA000000), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp)
                                            .clickable {
                                                WorldFavorites.toggle(context, w.key)
                                                favorites = WorldFavorites.all(context)
                                            })
                                    val origin = remember(w, communityRevision) { CommunityState.originId(context, w.key) }
                                    val sharedId = remember(w, communityRevision) { CommunityState.sharedId(context, w.key) }
                                    val canShare = w.world.name == "${w.key}_${AiWorld.serverStyle(w.style)}.jpg"
                                    val label = when {
                                        origin != null -> "REPORT"
                                        sharedId != null -> "UNSHARE"
                                        canShare -> "SHARE"
                                        else -> null
                                    }
                                    if (label != null) {
                                        OutlinedText(label, fontSize = 11.sp, color = Color.White, outline = null,
                                            modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                                .background(Color(0xCC1A2550), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    when {
                                                        origin != null -> confirmReport = origin
                                                        sharedId != null -> scope.launch {
                                                            val ok = withContext(Dispatchers.IO) { CommunityWorlds.unshare(context, sharedId) }
                                                            if (ok) { CommunityState.setShared(context, w.key, null); communityRevision++ }
                                                            message = if (ok) "World removed from the community" else "Could not remove, try again"
                                                        }
                                                        else -> confirmShare = w
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                    OutlinedText("DELETE", fontSize = 11.sp, color = Color.White, outline = null,
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 76.dp, bottom = 6.dp)
                                            .background(Color(0xCC8A1F2B), RoundedCornerShape(10.dp))
                                            .clickable { confirmDelete = w }
                                            .padding(horizontal = 8.dp, vertical = 3.dp))
                                    OutlinedText("PLAY", fontSize = 14.sp, color = Color.White, outline = null,
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                            .background(Color(0xFF1E9E45), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                    OutlinedText("Tap outside to close", fontSize = 12.sp, color = GameColors.Ice, outline = null)
                }
            }
        }
        confirmDelete?.let { w ->
            val sharedId = CommunityState.sharedId(context, w.key)
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmDelete = null },
                title = { androidx.compose.material3.Text("Delete this world?") },
                text = {
                    androidx.compose.material3.Text(
                        "The AI world will be deleted from this device and cannot be recovered." +
                            (if (sharedId != null) " It will also be removed from the community." else "") +
                            " Your original photo stays in your library."
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        confirmDelete = null
                        scope.launch {
                            if (sharedId != null) {
                                val ok = withContext(Dispatchers.IO) { CommunityWorlds.unshare(context, sharedId) }
                                if (!ok) { message = "Could not remove it from the community, so nothing was deleted. Try again"; return@launch }
                            }
                            withContext(Dispatchers.IO) { deleteSavedWorld(context, w) }
                            favorites = WorldFavorites.all(context)
                            communityRevision++
                            worldsRevision++
                            message = "World deleted"
                        }
                    }) { androidx.compose.material3.Text("DELETE") }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmDelete = null }) { androidx.compose.material3.Text("CANCEL") } }
            )
        }
        confirmReport?.let { id ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmReport = null },
                title = { androidx.compose.material3.Text("Report this world?") },
                text = { androidx.compose.material3.Text("Report inappropriate or unsafe content. You can also block its creator so you never see their worlds again.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        confirmReport = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { CommunityWorlds.report(context, id, block = true) }
                            message = if (ok) "Thanks. The world was reported and its creator blocked" else "Could not report, try again"
                        }
                    }) { androidx.compose.material3.Text("REPORT & BLOCK CREATOR") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        confirmReport = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { CommunityWorlds.report(context, id) }
                            message = if (ok) "Thanks, the world was reported" else "Could not report, try again"
                        }
                    }) { androidx.compose.material3.Text("REPORT ONLY") }
                }
            )
        }
        confirmShare?.let { w ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmShare = null },
                title = { androidx.compose.material3.Text("Share this world?") },
                text = { androidx.compose.material3.Text("This world will be public: any other SnapBoo player can see and play it, and the place in it may be recognizable. The AI world image and its scene layout (objects and depth) will be uploaded. Your original photo is not uploaded. Share only places you are allowed to show. Others can report it, and you can remove it any time with UNSHARE.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        confirmShare = null
                        val serverStyle = AiWorld.serverStyle(w.style)
                        if (serverStyle != null) scope.launch {
                            val result = withContext(Dispatchers.IO) { CommunityWorlds.share(context, w.key, serverStyle, w.world) }
                            when (result) {
                                is CommunityWorlds.Result.Ok -> { CommunityState.setShared(context, w.key, result.value); communityRevision++; message = "Shared with the community" }
                                is CommunityWorlds.Result.Error -> message = "Could not share (${result.message})"
                            }
                        }
                    }) { androidx.compose.material3.Text("SHARE") }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmShare = null }) { androidx.compose.material3.Text("CANCEL") } }
            )
        }
        message?.let {
            OutlinedText(
                it, fontSize = 14.sp, outline = null, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                    .background(Color(0xE6081028), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}

/** הלוח בקואורדינטות של העיצוב המקורי (3000x1690): התחלה ומידות */
private const val MENU_W = 1432f
private const val MENU_H = 626f

/** שלטי השם והרקעים של העולמות, לפי הסדר במסע */
private val WORLD_TITLES = listOf(
    com.arsniper.R.drawable.wm_title_01, com.arsniper.R.drawable.wm_title_02, com.arsniper.R.drawable.wm_title_03,
    com.arsniper.R.drawable.wm_title_04, com.arsniper.R.drawable.wm_title_05, com.arsniper.R.drawable.wm_title_06,
    com.arsniper.R.drawable.wm_title_07, com.arsniper.R.drawable.wm_title_08, com.arsniper.R.drawable.wm_title_09,
    com.arsniper.R.drawable.wm_title_10, com.arsniper.R.drawable.wm_title_11, com.arsniper.R.drawable.wm_title_12,
    com.arsniper.R.drawable.wm_title_13, com.arsniper.R.drawable.wm_title_14, com.arsniper.R.drawable.wm_title_15,
    com.arsniper.R.drawable.wm_title_16, com.arsniper.R.drawable.wm_title_17, com.arsniper.R.drawable.wm_title_18
)
private val WORLD_EXAMPLES = listOf(
    com.arsniper.R.drawable.wm_example_01, com.arsniper.R.drawable.wm_example_02, com.arsniper.R.drawable.wm_example_03,
    com.arsniper.R.drawable.wm_example_04, com.arsniper.R.drawable.wm_example_05, com.arsniper.R.drawable.wm_example_06,
    com.arsniper.R.drawable.wm_example_07, com.arsniper.R.drawable.wm_example_08, com.arsniper.R.drawable.wm_example_09,
    com.arsniper.R.drawable.wm_example_10, com.arsniper.R.drawable.wm_example_11, com.arsniper.R.drawable.wm_example_12,
    com.arsniper.R.drawable.wm_example_13, com.arsniper.R.drawable.wm_example_14, com.arsniper.R.drawable.wm_example_15,
    com.arsniper.R.drawable.wm_example_16, com.arsniper.R.drawable.wm_example_17, com.arsniper.R.drawable.wm_example_18
)
private val WORLD_BACKGROUNDS = listOf(
    com.arsniper.R.drawable.wm_bg_01, com.arsniper.R.drawable.wm_bg_02, com.arsniper.R.drawable.wm_bg_03,
    com.arsniper.R.drawable.wm_bg_04, com.arsniper.R.drawable.wm_bg_05, com.arsniper.R.drawable.wm_bg_06,
    com.arsniper.R.drawable.wm_bg_07, com.arsniper.R.drawable.wm_bg_08, com.arsniper.R.drawable.wm_bg_09,
    com.arsniper.R.drawable.wm_bg_10, com.arsniper.R.drawable.wm_bg_11, com.arsniper.R.drawable.wm_bg_12,
    com.arsniper.R.drawable.wm_bg_13, com.arsniper.R.drawable.wm_bg_14, com.arsniper.R.drawable.wm_bg_15,
    com.arsniper.R.drawable.wm_bg_16, com.arsniper.R.drawable.wm_bg_17, com.arsniper.R.drawable.wm_bg_18
)

/** תמונה מהעיצוב; לחיצה מקטינה אותה מעט */
@Composable
private fun BoardImage(res: Int, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Image(
        androidx.compose.ui.res.painterResource(res), null, contentScale = ContentScale.FillBounds,
        modifier = modifier
            .then(if (onClick != null) Modifier.graphicsLayer { val k = if (pressed) 0.95f else 1f; scaleX = k; scaleY = k } else Modifier)
            .then(if (onClick != null) Modifier.clickable(interactionSource = src, indication = null, onClick = onClick) else Modifier)
    )
}

/** אזור לחיצה שקוף מעל כפתור שמצויר בתוך כרטיס */
@Composable
private fun HotSpot(modifier: Modifier, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (pressed) Color(0x33FFFFFF) else Color.Transparent)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
    )
}

private fun lerp(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f
)

@Composable
private fun ModeCard(
    title: String,
    color: Color,
    caption: String,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.95f), lerp(color, Color.Black, 0.55f))))
            .border(3.dp, color.copy(alpha = 0.9f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(10.dp)
    ) {
        OutlinedText(title, fontSize = 18.sp, color = Color.White, outlineWidth = 8f)
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
        OutlinedText(caption, fontSize = 12.sp, color = Color.White, outline = null, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SourceButton(text: String, icon: GameIcon, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF5BE67F), Color(0xFF1E9E45))))
            .border(2.dp, Color(0xFFBFFFD0), shape)
            .clickable(onClick = onClick)
    ) {
        IconGlyph(icon, size = 28.dp)
        OutlinedText(text, fontSize = 14.sp, color = Color.White, outline = null)
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    OutlinedText(
        text, fontSize = 13.sp, color = Color.White, outline = null,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) Color(0xFF6A2BD9) else Color(0xFF1A2550))
            .border(2.dp, if (selected) Color(0xFFC9A7FF) else Color(0xFF3A4A8A), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}
