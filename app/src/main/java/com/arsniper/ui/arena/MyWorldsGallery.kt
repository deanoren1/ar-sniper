package com.arsniper.ui.arena

import androidx.compose.foundation.Image
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PhotoLibrary
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.ui.components.OutlinedText

/** סמל של כל עולם ברשימת הקטגוריות (מהעיצוב של Dean) */
internal fun worldIcon(style: ArenaStyle): Int? = when (style) {
    ArenaStyle.Classic -> R.drawable.wm_icon_all
    ArenaStyle.Toxic -> R.drawable.wm_icon_all
    ArenaStyle.Tundra -> R.drawable.wm_icon_tundra
    ArenaStyle.Jungle -> R.drawable.wm_icon_jungle
    ArenaStyle.Cyber -> R.drawable.wm_icon_cyber
    ArenaStyle.Military -> R.drawable.wm_icon_military
    ArenaStyle.Industrial -> R.drawable.wm_icon_industrial
    ArenaStyle.Ruins -> R.drawable.wm_icon_ruins
    ArenaStyle.Underwater -> R.drawable.wm_icon_underwater
    ArenaStyle.Space -> R.drawable.wm_icon_space
    ArenaStyle.Market -> R.drawable.wm_icon_market
    ArenaStyle.Forest -> R.drawable.wm_icon_forest
    ArenaStyle.Candy -> R.drawable.wm_icon_candy
    ArenaStyle.Desert -> R.drawable.wm_icon_desert
    ArenaStyle.Haunted -> R.drawable.wm_icon_haunted
    ArenaStyle.Crystal -> R.drawable.wm_icon_crystal
    ArenaStyle.Pirate -> R.drawable.wm_icon_pirate
    ArenaStyle.Volcano -> R.drawable.wm_icon_volcano
    ArenaStyle.Cloud -> R.drawable.wm_icon_cloud
    else -> null
}

/** רוחב הרשימה (מוגדלת עד קרוב לתחתית: 628/430 * 506 ≈ 745) */
private const val PANEL_W = 506f

/** שם קצר בשורה, כדי שהמספר ייכנס (Frozen Tundra → Frozen) */
private fun shortTitle(s: ArenaStyle) = when (s) {
    ArenaStyle.Tundra -> "Frozen"
    ArenaStyle.Military -> "Military"
    ArenaStyle.Ruins -> "Ruins"
    ArenaStyle.Forest -> "Forest"
    else -> niceTitle(s.title)
}

private fun niceTitle(t: String) = t.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

/** מה מציגים על כרטיס עולם: שיתוף/דיווח */
internal enum class ShareState { Share, Shared, Community, None }

/**
 * גלריית "העולמות שלי" (העיצוב של Dean): רשימת קטגוריות משמאל (הכל, מועדפים, ולפי עולם) עם חיצים,
 * ומימין 4 עולמות בעמוד עם חיצים ונקודות. בכל כרטיס: שיתוף, מחיקה, PLAY וכוכב למועדפים.
 * המיקומים בקואורדינטות של העיצוב (1895x830).
 */
@Composable
internal fun MyWorldsGallery(
    worlds: List<SavedWorld>,
    /** תמונות הקלאסי שכבר נותחו (קטגוריה Classic) */
    photos: List<java.io.File>,
    favorites: Set<String>,
    initialFilter: Any,
    shareState: (SavedWorld) -> ShareState,
    onBack: () -> Unit,
    onPlay: (SavedWorld) -> Unit,
    onShare: (SavedWorld) -> Unit,
    onDelete: (SavedWorld) -> Unit,
    onToggleFavorite: (SavedWorld) -> Unit,
    onCreate: () -> Unit = {},
    onPlayPhoto: (java.io.File) -> Unit = {},
    onDeletePhoto: (java.io.File) -> Unit = {},
    onConvert: (java.io.File) -> Unit = {}
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(initialFilter) }
    var listTop by remember { mutableStateOf(0) }

    // תמונות הקלאסי מוצגות ככרטיסים כמו העולמות (סגנון Classic, מפתח photo:)
    val photoWorlds = photos.map { SavedWorld(it, it, ArenaStyle.Classic, "photo:" + it.name) }
    // הכול לפי הזמן, החדש ראשון: תמונה חדשה לא נקברת אחרי כל עולמות ה-AI
    val all = remember(worlds, photos) { (worlds + photoWorlds).map { it to it.world.lastModified() }.sortedByDescending { it.second }.map { it.first } }
    // הקטגוריות: הכל, מועדפים, ואז העולמות לפי סדר המסע (קלאסי, טונדרה, ג'ונגל...)
    val arenas = com.arsniper.game.progress.Journey.worlds.mapNotNull { it.style }.filter { st -> all.any { it.style == st } }
    val categories: List<Any> = listOf<Any>("all", "fav") + arenas
    val shown = when (val f = filter) {
        "fav" -> all.filter { it.key in favorites }
        is ArenaStyle -> all.filter { it.style == f }
        else -> all
    }
    // העולמות בשתי עמודות שגוללות למעלה ולמטה; החלפת קטגוריה חוזרת לראש הרשימה
    val gridScroll = androidx.compose.foundation.rememberScrollState()
    val thumbCache = remember { HashMap<String, android.graphics.Bitmap>() }
    LaunchedEffect(filter) { gridScroll.scrollTo(0) }

    androidx.activity.compose.BackHandler { onBack() }
    Box(Modifier.fillMaxSize().background(Color(0xFF120A2A)).clickable(enabled = false) {}) {
        Image(painterResource(R.drawable.wm_gal_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // height sets the scale (down to a 1300-wide design on very narrow screens); the width the screen has
            // beyond or short of the design's 1895 goes to the world cards, so nothing letterboxes
            val unit: Dp = minOf(maxWidth / 1300f, maxHeight / 875f)
            val vw = maxWidth / unit
            // החלקה על הרשימה משמאל גוללת את הקטגוריות; העולמות מימין גוללים בעצמם (הגלילה שלהם קודמת)
            val density = androidx.compose.ui.platform.LocalDensity.current
            val rowStep = with(density) { (unit * 94f).toPx() }
            val panelRight = with(density) { (unit * 562f).toPx() }
            Box(
                Modifier.size(unit * vw, unit * 875f).pointerInput(categories.size) {
                    var dx = 0f
                    var dy = 0f
                    var onList = false
                    detectDragGestures(
                        onDragStart = { o -> dx = 0f; dy = 0f; onList = o.x < panelRight }
                    ) { change, amount ->
                        change.consume()
                        dx += amount.x
                        dy += amount.y
                        if (onList) {
                            // שורה אחת לכל גרירה של גובה שורה
                            while (dy <= -rowStep) { dy += rowStep; if (listTop + 5 < categories.size) listTop++ }
                            while (dy >= rowStep) { dy -= rowStep; if (listTop > 0) listTop-- }
                        }
                    }
                }
            ) {
                fun Modifier.at(x: Float, y: Float, w: Float, h: Float) =
                    this.then(Modifier.padding(start = unit * x, top = unit * y).size(unit * w, unit * h))

                // כותרת וחזרה
                Image(painterResource(R.drawable.wm_gal_title), null, contentScale = ContentScale.FillBounds, modifier = Modifier.at(140f, 6f, 700f, 98f))
                // יצירת עולם חדש: מצלמה/גלריה, ואז חינם או כרטיס (כתוב במסך הבחירה)
                Box(
                    Modifier.at(vw - 420f, 10f, 380f, 90f).clip(RoundedCornerShape(50))
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFC45CFF), Color(0xFF6A14D8))))
                        .border(unit * 5f, Color(0xFFFFE04A), RoundedCornerShape(50)).clickable(onClick = onCreate),
                    contentAlignment = Alignment.Center
                ) { OutlinedText("+ CREATE", fontSize = (unit.value * 44f).sp, color = Color.White, outlineWidth = 8f, maxLines = 1) }
                PressImage(R.drawable.wm_gal_back, Modifier.at(48f, 6f, 106f, 98f)) { onBack() }

                // רשימת הקטגוריות: 5 שורות בכל פעם
                Image(painterResource(R.drawable.wm_gal_panel), null, contentScale = ContentScale.FillBounds, modifier = Modifier.at(52f, 112f, PANEL_W, PANEL_W * 628f / 430f))
                // הרשימה מוגדלת עד קרוב לתחתית המסך (אותן 5 שורות, גדולות יותר)
                val k = PANEL_W / 414f
                // החיצים קטנים (ציורים נפרדים, הפאנל בלי חיצים ובלי שורות אפויות), השורות גבוהות ורחבות יותר
                val rowYs = listOf(74f, 168f, 262f, 356f, 450f)
                for (i in 0 until 5) {
                    val c = categories.getOrNull(listTop + i)
                    val x = 52f + 24f * k
                    val y = 112f + rowYs[i] * k
                    val w = 330f * k
                    val h = 86f * k
                    if (c == null) continue
                    val selected = c == filter
                    PressImage(if (selected) R.drawable.wm_gal_row_on else R.drawable.wm_gal_row, Modifier.at(x, y, w, h)) { filter = c }
                    val (icon, label) = when (c) {
                        "all" -> R.drawable.wm_icon_all to "All (${all.size})"
                        "fav" -> R.drawable.wm_fav_on to "Favorites (${all.count { it.key in favorites }})"
                        is ArenaStyle -> worldIcon(c) to "${shortTitle(c)} (${all.count { it.style == c }})"
                        else -> null to ""
                    }
                    // הסמל בתוך הכפתור (לא חורג מהקצה המעוגל)
                    if (icon != null) Image(painterResource(icon), null, contentScale = ContentScale.Fit, modifier = Modifier.at(x + h * 0.26f, y + h * 0.17f, h * 0.66f, h * 0.66f))
                    OutlinedText(
                        label, fontSize = (unit.value * 36f).sp, color = Color.White, outlineWidth = 6f,
                        modifier = Modifier.at(x + h * 0.98f, y, w - h * 0.98f - 18f, h).wrapContentSize(Alignment.Center)
                    )
                }
                // חיצים של הרשימה
                // פס הגלילה: הסמן זז לפי המקום ברשימה, ואפשר לגרור אותו או ללחוץ על הפס
                run {
                    val n = categories.size
                    val trackTop = 108f
                    val trackLen = 402f
                    val thumbLen = if (n <= 5) trackLen else maxOf(80f, trackLen * 5f / n)
                    val frac = if (n <= 5) 0f else listTop.toFloat() / (n - 5)
                    val thumbTop = trackTop + (trackLen - thumbLen) * frac
                    Image(
                        painterResource(R.drawable.wm_gal_thumb), null, contentScale = ContentScale.FillBounds,
                        modifier = Modifier.at(52f + 352f * k, 112f + thumbTop * k, 44f * k, thumbLen * k)
                    )
                    val trackPx = with(density) { (unit * trackLen * k).toPx() }
                    fun jump(y: Float) {
                        if (n <= 5) return
                        val t = ((y / trackPx) * trackLen - thumbLen / 2f) / (trackLen - thumbLen)
                        listTop = Math.round(t.coerceIn(0f, 1f) * (n - 5))
                    }
                    Box(
                        Modifier.at(52f + 340f * k, 112f + trackTop * k, 68f * k, trackLen * k)
                            .pointerInput(n) { detectTapGestures { jump(it.y) } }
                            .pointerInput(n) { detectDragGestures(onDragStart = { jump(it.y) }) { change, _ -> change.consume(); jump(change.position.y) } }
                    )
                }
                val arrowS = 50f
                val arrowX = 52f + 190f * k - arrowS / 2f
                PressImage(R.drawable.wm_gal_prev, Modifier.at(arrowX, 112f + 14f * k, arrowS, arrowS).graphicsLayer { rotationZ = 90f; alpha = if (listTop > 0) 1f else 0.4f }) { if (listTop > 0) listTop-- }
                PressImage(R.drawable.wm_gal_prev, Modifier.at(arrowX, 112f + 548f * k, arrowS, arrowS).graphicsLayer { rotationZ = -90f; alpha = if (listTop + 5 < categories.size) 1f else 0.4f }) { if (listTop + 5 < categories.size) listTop++ }

                // העולמות: שתי עמודות, גלילה למעלה ולמטה
                // הכרטיסים גדולים ככל האפשר: כל הרוחב שמימין לרשימה (החיצים עברו לשורת הנקודות למטה)
                // cards fill the width right of the list (up to the design size), the grid centred in what is left
                val cardW = minOf(650f, (vw - 572f - 30f - 12f) / 2f)
                val cardH = cardW * 530f / 972f
                val gx = 572f + ((vw - 572f - 30f) - (2f * cardW + 12f)) / 2f
                val gy = 108f
                val viewH = 875f - gy - 8f
                val rows = (shown.size + 1) / 2
                if (shown.isEmpty()) {
                    OutlinedText(
                        if (filter == "fav") "No favorites yet. Tap the star on a world." else "No worlds here yet. Create your first world!",
                        fontSize = (unit.value * 30f).sp, color = Color.White, outlineWidth = 8f, textAlign = TextAlign.Center,
                        modifier = Modifier.at(562f, 300f, vw - 562f - 40f, 200f).wrapContentSize(Alignment.Center)
                    )
                }
                Box(
                    Modifier.at(gx, gy, 2f * cardW + 12f, viewH).clip(RoundedCornerShape(unit * 24f))
                        .verticalScroll(gridScroll)
                ) {
                    Box(Modifier.size(unit * (2f * cardW + 12f), unit * maxOf(viewH, rows * (cardH + 10f)))) {
                for ((i, w) in shown.withIndex()) key(w.world.path) {
                    val x = (i % 2) * (cardW + 12f)
                    val y = (i / 2) * (cardH + 10f)
                    val s = cardW / 972f
                    // התמונות נטענות ברקע (רשימה ארוכה בגלילה), ונשמרות בזיכרון לפי הקובץ
                    val bmp by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(thumbCache[w.world.path], w.world.path) {
                        // תמיד לפי הקובץ הנוכחי: אותה תמונה יכולה להיות עולם ג'ונגל וגם עולם סייבר (אותו מפתח),
                        // ובלי זה הכרטיס הראה את התמונה של העולם הקודם אחרי החלפת קטגוריה
                        value = thumbCache[w.world.path] ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            PhotoLibrary.thumbnail(w.world, 480)
                        }?.also { thumbCache[w.world.path] = it }
                    }
                    // התמונה ממלאת את כל הכרטיס (גם מתחת לכפתורים), והכפתורים יושבים עליה
                    Box(Modifier.at(x + 38f * s, y + 36f * s, 898f * s, 460f * s).clip(RoundedCornerShape(unit * 46f * s)).background(Color(0xFF1A0B36))
                        .clickable { if (w.style == ArenaStyle.Classic) onPlayPhoto(w.world) else onPlay(w) }) {
                        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        // צילום פנורמה: סימון 180° / 360° בפינה
                        val pano = remember(w.world.path) { runCatching { PhotoLibrary.panoLabel(w.world) }.getOrNull() }
                        if (pano != null) {
                            OutlinedText(
                                (if (pano.all { it.isDigit() }) "$pano°" else pano), fontSize = (unit.value * 26f).sp, color = Color.White, outline = null,
                                modifier = Modifier.align(Alignment.TopStart).padding(unit * 10f)
                                    .background(Color(0xCC6A1FD0), RoundedCornerShape(50)).padding(horizontal = unit * 14f, vertical = unit * 2f)
                            )
                        }
                        val tag = when (shareState(w)) {
                            ShareState.Shared -> "SHARED"
                            ShareState.Community -> "COMMUNITY"
                            else -> null
                        }
                        // עולם מכל הקטגוריות: שם העולם; ועולם ששותף או שהגיע מהקהילה: סימון
                        val name = if (filter is ArenaStyle || w.style == ArenaStyle.Classic) tag else listOfNotNull(niceTitle(w.style.title), tag).joinToString(" · ")
                        if (name != null) {
                            OutlinedText(
                                name, fontSize = (unit.value * 20f).sp, color = Color.White, outline = null,
                                modifier = Modifier.align(Alignment.TopStart).padding(start = unit * 10f, top = unit * (if (pano != null) 52f else 10f))
                                    .background(Color(0xAA000000), RoundedCornerShape(50)).padding(horizontal = unit * 12f, vertical = unit * 2f)
                            )
                        }
                    }
                    Image(painterResource(R.drawable.wm_gal_frame), null, contentScale = ContentScale.FillBounds, modifier = Modifier.at(x, y, cardW, cardH))
                    // תמונה רגילה (פרטית, לא משתפים אותה): במקום השיתוף, כפתור שהופך אותה לעולם AI בכרטיס
                    val plain = w.style == ArenaStyle.Classic
                    Image(painterResource(if (plain) R.drawable.wm_gal_btn_blank else R.drawable.wm_gal_btn_share), if (plain) "Make an AI world" else "Share", contentScale = ContentScale.FillBounds, modifier = Modifier.at(x + 90f * s, y + 357f * s, 156f * s, 111f * s))
                    if (plain) Image(painterResource(R.drawable.jw_icon_ticket), null, contentScale = ContentScale.Fit, modifier = Modifier.at(x + 106f * s, y + 366f * s, 124f * s, 92f * s))
                    Image(painterResource(R.drawable.wm_gal_btn_delete), null, contentScale = ContentScale.FillBounds, modifier = Modifier.at(x + 285f * s, y + 357f * s, 158f * s, 111f * s))
                    Image(painterResource(R.drawable.wm_gal_btn_play), null, contentScale = ContentScale.FillBounds, modifier = Modifier.at(x + 480f * s, y + 353f * s, 422f * s, 118f * s))
                    // השיא בעולם הזה, והגביע שלו
                    val best by androidx.compose.runtime.produceState(0, w.world.path, com.arsniper.data.PlayerProfile.revision) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val k0 = if (w.key.startsWith("photo:")) runCatching { com.arsniper.ml.AnalysisCache.keyFor(w.source) }.getOrNull() else w.key
                            if (k0 == null) 0 else com.arsniper.data.PlayerProfile.ownBest(k0 + "_" + w.style.name)
                        }
                    }
                    if (best > 0) {
                        val medal = com.arsniper.game.progress.OwnWorld.medal(best)
                        Image(painterResource(medal?.let { com.arsniper.ui.game.medalArt(it) } ?: R.drawable.trophy_wood), medal?.title, contentScale = ContentScale.Fit,
                            modifier = Modifier.at(x + 66f * s, y + 190f * s, 160f * s, 160f * s))
                        OutlinedText("BEST: WAVE $best", fontSize = (unit.value * 56f * s).sp, color = Color.White, outlineWidth = 7f, maxLines = 1,
                            modifier = Modifier.at(x + 236f * s, y + 236f * s, 620f * s, 90f * s).wrapContentSize(Alignment.CenterStart))
                    }
                    // כוכב: זהב = מועדף, אפור = לא, באותו מקום ובאותו גודל
                    val fav = w.key in favorites
                    Image(painterResource(if (fav) R.drawable.wm_fav_on else R.drawable.wm_fav_off), null, contentScale = ContentScale.Fit,
                        modifier = Modifier.at(x + 796f * s, y + 40f * s, 122f * s, 118f * s))
                    HotArea(Modifier.at(x + 790f * s, y + 36f * s, 132f * s, 130f * s)) { onToggleFavorite(w) }
                    val classic = w.style == ArenaStyle.Classic
                    HotArea(Modifier.at(x + 88f * s, y + 357f * s, 158f * s, 110f * s)) { if (classic) onConvert(w.world) else onShare(w) }
                    HotArea(Modifier.at(x + 286f * s, y + 357f * s, 155f * s, 110f * s)) { if (classic) onDeletePhoto(w.world) else onDelete(w) }
                    HotArea(Modifier.at(x + 481f * s, y + 357f * s, 420f * s, 110f * s)) { if (classic) onPlayPhoto(w.world) else onPlay(w) }
                
                }
                    }
                }
                // פס גלילה דק מימין, רק כשיש יותר ממה שנכנס
                if (rows * (cardH + 10f) > viewH + 1f) {
                    val total = rows * (cardH + 10f)
                    val barLen = maxOf(60f, viewH * viewH / total)
                    val frac = if (gridScroll.maxValue > 0) gridScroll.value.toFloat() / gridScroll.maxValue else 0f
                    Box(Modifier.at(gx + 2f * cardW + 18f, gy + (viewH - barLen) * frac, 10f, barLen)
                        .background(Color(0xCCB98CFF), RoundedCornerShape(50)))
                }
            }
        }
    }
}

@Composable
private fun PressImage(res: Int, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Image(
        painterResource(res), null, contentScale = ContentScale.FillBounds,
        modifier = modifier
            .graphicsLayer { val s = if (pressed) 0.94f else 1f; scaleX = s; scaleY = s }
            .clickable(interactionSource = src, indication = null, onClick = onClick)
    )
}

@Composable
private fun HotArea(modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (pressed) Color(0x33FFFFFF) else Color.Transparent)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
    )
}
