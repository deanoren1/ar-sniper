package com.arsniper.ui.journey

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.data.StageAssets
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Difficulty
import com.arsniper.game.progress.JourneyStages
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.theme.GameButtonStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * מסך המסע של עולם: מפת העולם (רקע), 5 עיגולי שלבים על האיים, PLAY לשלב הבא,
 * ובר סגול: MY PHOTOS (עולם AI על תמונה שלך) | RANDOM (עולם ששחקן אחר שיתף).
 * כל המיקומים בקואורדינטות של תמונת הרקע (1846x852), כך שהעיגולים יושבים על האיים בכל יחס מסך.
 */

private const val BG_W = 1846f
private const val BG_H = 852f

/** מיקום עיגול על המפה: המסגרת המקורית בגיליון (x, y, רוחב, גובה בפיקסלים של הרקע) */
private class NodeSpot(val x: Float, val y: Float, val w: Float, val h: Float)

private val NODE_SPOTS = listOf(
    NodeSpot(61f, 310f, 293f, 401f),
    NodeSpot(397f, 156f, 269f, 366f),
    NodeSpot(672f, 361f, 295f, 385f),
    NodeSpot(1006f, 195f, 271f, 367f),
    NodeSpot(1377f, 138f, 414f, 532f)
)

/** הגאומטריה בתוך תמונות העיגול (פיקסלים של התמונה) */
private object NodeArt {
    // עיגול רגיל 293x401
    const val W = 293f; const val H = 401f
    val win = floatArrayOf(24f, 68f, 242f, 181f)
    val badge = floatArrayOf(149f, 54f)
    val pill = floatArrayOf(145f, 257f, 180f, 56f)
    val icon = floatArrayOf(142.5f, 328.5f)
    // הבוס 416x532
    const val BW = 416f; const val BH = 532f
    val bWin = floatArrayOf(82f, 110f, 249f, 149f)
    val bPill = floatArrayOf(207f, 347f, 178f, 40f)
    val bIcon = floatArrayOf(209.5f, 418.5f)
    const val ICON = 80f
}

/** הקטנה קלה מהגיליון סביב המשטח של העיגול, כדי שהעיגולים לא ייגעו בכותרת ובכפתורים */
private const val NODE_SCALE = 0.92f

@Composable
fun WorldJourneyScreen(
    style: ArenaStyle,
    onBack: () -> Unit,
    onShop: () -> Unit,
    onPlayStage: (Int) -> Unit,
    onMyPhotos: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayerProfile.revision.hashCode()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stars = remember(PlayerProfile.revision) { (1..JourneyStages.COUNT).map { PlayerProfile.stageStars(style, it) } }
    fun starsOf(stage: Int) = stars.getOrElse(stage - 1) { 0 }
    val next = JourneyStages.next(::starsOf)
    val total = JourneyStages.total(::starsOf)
    val thumbs = remember(style) {
        (1..JourneyStages.COUNT).map { StageAssets.thumb(context, style, it, false)?.asImageBitmap() to StageAssets.thumb(context, style, it, true)?.asImageBitmap() }
    }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { if (message != null) { delay(2500); message = null } }

    androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
    BoxWithConstraints(modifier.fillMaxSize().background(Color(0xFF041B7E))) {
        val w = maxWidth
        val h = maxHeight
        // הרקע נכנס כולו (ברוחב או בגובה) ונצמד לתחתית; מה שנשאר מעליו או בצדדים מתמלא באותו רקע מוגדל ומוחשך
        val u: Dp = minOf(w / BG_W, h / BG_H)
        val bgW = u * BG_W
        val bgH = u * BG_H
        val bgLeft = (w - bgW) / 2
        val bgTop = h - bgH
        val bgPainter = painterResource(R.drawable.jw_bg_tundra)
        // מה שנשאר מעל המפה (מסך צר) או בצדדים (מסך רחב) מתמלא בהשתקפות של המפה עצמה, כך שאין תפר
        if (bgLeft > 0.dp) {
            Image(bgPainter, null, contentScale = ContentScale.FillBounds,
                modifier = Modifier.offset(bgLeft - bgW, bgTop).size(bgW, bgH).graphicsLayer { scaleX = -1f })
            Image(bgPainter, null, contentScale = ContentScale.FillBounds,
                modifier = Modifier.offset(bgLeft + bgW, bgTop).size(bgW, bgH).graphicsLayer { scaleX = -1f })
        }
        Image(bgPainter, null, contentScale = ContentScale.FillBounds, modifier = Modifier.offset(bgLeft, bgTop).size(bgW, bgH))
        if (bgTop > 0.dp) {
            // מסך צר: מעל המפה שמיים בצבע השמיים שלה, ומעבר רך לתוכה
            Box(Modifier.offset(bgLeft, bgTop - 1.dp).size(bgW, u * 90f)
                .background(Brush.verticalGradient(listOf(Color(0xFF041B7E), Color(0x00041B7E)))))
        }

        fun px(x: Float): Dp = bgLeft + u * x
        fun py(y: Float): Dp = bgTop + u * y

        // ---- עיגולי השלבים
        for (i in 0 until JourneyStages.COUNT) {
            val stage = i + 1
            val spot = NODE_SPOTS[i]
            val boss = stage == JourneyStages.BOSS
            val anchorY = if (boss) 0.78f else 0.75f
            val ax = spot.x + spot.w / 2
            val ay = spot.y + spot.h * anchorY
            val nw = spot.w * NODE_SCALE
            val nh = spot.h * NODE_SCALE
            val unlocked = JourneyStages.isUnlocked(stage, ::starsOf)
            StageNode(
                stage = stage,
                boss = boss,
                stars = starsOf(stage),
                unlocked = unlocked,
                current = stage == next && starsOf(stage) == 0 && unlocked,
                plain = thumbs[i].first,
                ai = thumbs[i].second,
                revealed = PlayerProfile.stageRevealed(style, stage),
                onRevealed = { PlayerProfile.markStageRevealed(style, stage) },
                unit = u * (nw / (if (boss) NodeArt.BW else NodeArt.W)),
                onClick = {
                    if (unlocked) onPlayStage(stage) else message = "Finish stage ${stage - 1} first"
                },
                modifier = Modifier.offset(px(ax - nw / 2), py(ay - nh * anchorY))
            )
        }

        // ---- שורה עליונה: חזרה וכוכבים | כותרת | מטבעות
        val ui: Dp = h / BG_H
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 12.dp, top = 8.dp)
        ) {
            GameIconButton(icon = GameIcon.Back, onClick = onBack, style = GameButtonStyle.Secondary, size = 40.dp)
            StarsCounter(total, JourneyStages.COUNT * 3)
        }
        val titleH = ui * 128f
        Image(
            painterResource(R.drawable.jw_title_tundra), style.title, contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = ui * 2f).height(titleH).width(titleH * (1153f / 268f))
        )
        CurrencyBar(
            PlayerProfile.coins, PlayerProfile.diamonds, onPlus = onShop,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 10.dp)
        )

        // ---- קושי
        val diff = PlayerProfile.difficulty
        val pillH = ui * 50f
        Row(
            horizontalArrangement = Arrangement.spacedBy(ui * 14f),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = ui * 134f)
        ) {
            for ((d, on, off) in listOf(
                Triple(Difficulty.EASY, R.drawable.wm_pill_easy_on, R.drawable.wm_pill_easy_off),
                Triple(Difficulty.NORMAL, R.drawable.wm_pill_normal_on, R.drawable.wm_pill_normal_off),
                Triple(Difficulty.HARD, R.drawable.wm_pill_hard_on, R.drawable.wm_pill_hard_off)
            )) {
                Image(
                    painterResource(if (diff == d) on else off), d.title, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(pillH * 2.58f, pillH).noRippleClick { PlayerProfile.difficulty = d }
                )
            }
        }

        // ---- כפתורים: הבר הסגול (משחק על תמונה שלך בכרטיס AI) באמצע למטה, כמו בהדמיה; PLAY מימין למטה
        // באותו גובה כמו PLAY, צמוד לשמאל (באמצע הוא היה נוגע בשלב 3)
        val photosH = u * 150f
        val photosW = u * 740f
        PhotoTicketBar(
            tickets = PlayerProfile.aiTickets,
            onClick = onMyPhotos,
            modifier = Modifier.offset(px(20f), py(BG_H - 10f) - photosH).size(photosW, photosH)
        )
        val playH = u * 150f
        val playW = playH * (684f / 255f)
        val pulse = rememberInfiniteTransition(label = "play")
        val ps by pulse.animateFloat(1f, 1.045f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "ps")
        Image(
            painterResource(R.drawable.jw_btn_play), "Play stage $next", contentScale = ContentScale.FillBounds,
            modifier = Modifier.offset(px(BG_W - 30f) - playW, py(BG_H - 10f) - playH).size(playW, playH)
                .graphicsLayer { scaleX = ps; scaleY = ps }
                .noRippleClick { onPlayStage(next) }
        )

        message?.let {
            OutlinedText(
                it, fontSize = 15.sp, color = Color.White, outline = null,
                modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(50)).background(Color(0xDD0B1636))
                    .border(2.dp, Color(0xFF2FA8FF), RoundedCornerShape(50)).padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
    }
}
}

/**
 * הבר הסגול: התמונה נמתחת רק בקטעים החלקים (בין המצלמה לכרטיס, ואחרי הכרטיס), כך שהמצלמה, הכרטיס והקצוות לא מתעוותים.
 * בתמונה (955x204): קצה שמאלי ומצלמה 0..215, חלק 215..430, קו וכרטיס 430..720, חלק 720..905, קצה ימני 905..955.
 */
@Composable
private fun PhotoTicketBar(tickets: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val image = ImageBitmap.imageResource(R.drawable.jw_btn_photos)
    BoxWithConstraints(modifier.noRippleClick(onClick)) {
        val s = maxHeight / 204f
        val fixed = s * (215f + 290f + 50f)
        val extra = (maxWidth - fixed).coerceAtLeast(0.dp)
        val mid1 = extra * 0.42f
        val mid2 = extra - mid1
        // קטעי מקור ויעד
        val segs = listOf(
            Triple(0f, 215f, s * 215f), Triple(215f, 430f, mid1), Triple(430f, 720f, s * 290f),
            Triple(720f, 905f, mid2), Triple(905f, 955f, s * 50f)
        )
        Canvas(Modifier.fillMaxSize()) {
            var x = 0f
            for ((a, b, w) in segs) {
                val wpx = w.toPx()
                drawImage(
                    image, srcOffset = androidx.compose.ui.unit.IntOffset(a.toInt(), 0),
                    srcSize = androidx.compose.ui.unit.IntSize((b - a).toInt(), image.height),
                    dstOffset = androidx.compose.ui.unit.IntOffset(x.toInt(), 0),
                    dstSize = androidx.compose.ui.unit.IntSize(kotlin.math.ceil(wpx).toInt() + 1, size.height.toInt())
                )
                x += wpx
            }
        }
        val density = LocalDensity.current
        fun bsp(v: Float) = with(density) { (s * v).toSp() }
        val leftStart = s * 205f
        val ticketLeft = s * 215f + mid1
        androidx.compose.foundation.layout.Column(
            Modifier.offset(leftStart, 0.dp).width(s * 10f + mid1).fillMaxHeight(),
            verticalArrangement = Arrangement.Center
        ) {
            OutlinedText("PLAY ON", fontSize = bsp(38f), color = Color(0xFFFFE04A), outline = Color(0xFF2A0B5E), outlineWidth = 7f, maxLines = 1, tight = true)
            OutlinedText("MY PHOTO", fontSize = bsp(50f), color = Color.White, outline = Color(0xFF2A0B5E), outlineWidth = 9f, maxLines = 1, tight = true)
        }
        Box(
            Modifier.offset(ticketLeft + s * (540f - 430f), s * 58f).size(s * 100f, s * 90f).graphicsLayer { rotationZ = -17f },
            contentAlignment = Alignment.Center
        ) {
            OutlinedText("AI", fontSize = bsp(50f), color = Color(0xFFD8261A), outline = Color(0xFFFFF2A0), outlineWidth = 6f, maxLines = 1, tight = true)
        }
        Row(
            Modifier.offset(ticketLeft + s * (712f - 430f), 0.dp).width(s * 18f + mid2).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.Center) {
                OutlinedText("USE", fontSize = bsp(36f), color = Color(0xFFFFE04A), outline = Color(0xFF2A0B5E), outlineWidth = 7f, maxLines = 1, tight = true)
                OutlinedText("AI TICKET", fontSize = bsp(38f), color = Color.White, outline = Color(0xFF2A0B5E), outlineWidth = 8f, maxLines = 1, tight = true)
            }
            Spacer(Modifier.width(s * 8f))
            // כמה כרטיסי AI יש: עיגול זהב בולט עם המספר
            Box(
                Modifier.size(s * 62f).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFE45C), Color(0xFFFFA81C))))
                    .border(s * 4f, Color(0xFF5A2A00), androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center
            ) {
                OutlinedText("$tickets", fontSize = bsp(40f), color = Color.White, outline = Color(0xFF5A2A00), outlineWidth = 7f, maxLines = 1, tight = true)
            }
        }
    }
}

@Composable
private fun StarsCounter(have: Int, max: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(36.dp).clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color(0xEE14245C), Color(0xEE0A1238))))
            .border(2.dp, Color(0xFFFFC83A), RoundedCornerShape(50))
            .padding(start = 4.dp, end = 12.dp)
    ) {
        Image(painterResource(R.drawable.wm_star_gold), null, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(4.dp))
        OutlinedText("$have/$max", fontSize = 18.sp, color = Color.White, outline = Color(0xFF0B1B52), outlineWidth = 6f, maxLines = 1)
        Spacer(Modifier.width(5.dp))
        OutlinedText("STARS", fontSize = 11.sp, color = Color(0xFFFFE07A), outline = Color(0xFF0B1B52), outlineWidth = 4f, maxLines = 1)
    }
}

/**
 * עיגול שלב: התמונה בחלון (רגילה עד שעוברים את השלב, ואז עולם ה-AI שלה, עם חשיפה בפעם הראשונה),
 * המסגרת (זהב פתוח, כסף נעול; לבוס מסגרת משלו), מספר, כוכבים, וסימן: וי / PLAY / מנעול.
 */
@Composable
private fun StageNode(
    stage: Int,
    boss: Boolean,
    stars: Int,
    unlocked: Boolean,
    current: Boolean,
    plain: ImageBitmap?,
    ai: ImageBitmap?,
    revealed: Boolean,
    onRevealed: () -> Unit,
    /** dp לכל פיקסל של תמונת העיגול */
    unit: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val artW = if (boss) NodeArt.BW else NodeArt.W
    val artH = if (boss) NodeArt.BH else NodeArt.H
    val win = if (boss) NodeArt.bWin else NodeArt.win
    val pill = if (boss) NodeArt.bPill else NodeArt.pill
    val icon = if (boss) NodeArt.bIcon else NodeArt.icon
    val done = stars > 0
    val density = LocalDensity.current
    fun fsp(px: Float) = with(density) { (unit * px).toSp() }

    // חשיפה: בפעם הראשונה אחרי שעברו את השלב, התמונה הרגילה הופכת לעולם ה-AI
    val reveal = remember { Animatable(if (done && revealed) 1f else 0f) }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(done, revealed) {
        if (done && !revealed) {
            delay(500)
            launch { flash.animateTo(1f, tween(250)); flash.animateTo(0f, tween(900)) }
            reveal.animateTo(1f, tween(1400))
            onRevealed()
        } else if (done) reveal.snapTo(1f)
    }
    val pulse = rememberInfiniteTransition(label = "node$stage")
    val bob by pulse.animateFloat(1f, if (current) 1.06f else 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "bob")

    Box(
        modifier.size(unit * artW, unit * artH)
            .graphicsLayer { scaleX = bob; scaleY = bob; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.78f) }
            .noRippleClick(onClick)
    ) {
        // התמונה, מעט מתחת למסגרת כדי שלא יישאר רווח (לבוס יש ציור משלו, בלי תמונה)
        if (!boss) {
        val pad = 6f
        val shape = RoundedCornerShape(unit * 30f)
        Box(
            Modifier.offset(unit * (win[0] - pad), unit * (win[1] - pad))
                .size(unit * (win[2] + pad * 2), unit * (win[3] + pad * 2))
                .clip(shape).background(Color(0xFF0B1636))
        ) {
            plain?.let {
                Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            if (done && ai != null) {
                Image(ai, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value })
            }
            if (flash.value > 0f) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.85f * flash.value), Color(0xFFB8F0FF).copy(alpha = 0.4f * flash.value), Color.Transparent),
                        center = Offset(size.width / 2, size.height / 2), radius = size.maxDimension * 0.7f
                    ))
                }
            }
        }
        }
        // המסגרת
        Image(
            painterResource(if (boss) R.drawable.jw_node_boss else if (unlocked) R.drawable.jw_node_gold else R.drawable.jw_node_silver),
            null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
        )
        // המספר (לבוס הוא כבר בתמונה)
        if (!boss) {
            Box(
                Modifier.offset(unit * (NodeArt.badge[0] - 40f), unit * (NodeArt.badge[1] - 36f)).size(unit * 80f, unit * 72f),
                contentAlignment = Alignment.Center
            ) {
                OutlinedText(
                    "$stage", fontSize = fsp(54f), color = Color.White,
                    outline = if (unlocked) Color(0xFF2A0A00) else Color(0xFF111827), outlineWidth = 9f, maxLines = 1, tight = true
                )
            }
        }
        // הכוכבים
        val starSize = pill[3] * 0.86f
        val gap = starSize * 1.08f
        for (s in 0 until 3) {
            val cx = pill[0] + (s - 1) * gap
            Image(
                painterResource(if (s < stars) R.drawable.wm_star_gold else R.drawable.wm_star_grey), null,
                modifier = Modifier.offset(unit * (cx - starSize / 2), unit * (pill[1] - starSize / 2 - 1f)).size(unit * starSize)
            )
        }
        // הסימן: וי / PLAY מתחת לעיגול; שלב נעול: מנעול גדול באמצע התמונה (לבוס, שבאמצע שלו הציור, המנעול נשאר למטה)
        val iconRes = when {
            done -> R.drawable.jw_icon_check
            unlocked -> R.drawable.jw_icon_play
            boss -> R.drawable.jw_icon_lock
            else -> null
        }
        iconRes?.let {
            Image(
                painterResource(it), null,
                modifier = Modifier.offset(unit * (icon[0] - NodeArt.ICON / 2), unit * (icon[1] - NodeArt.ICON / 2)).size(unit * NodeArt.ICON)
            )
        }
        if (!unlocked && !boss) {
            val lockSize = 104f
            Image(
                painterResource(R.drawable.jw_icon_lock), "Locked",
                modifier = Modifier.offset(unit * (win[0] + win[2] / 2 - lockSize / 2), unit * (win[1] + win[3] * 0.48f - lockSize / 2)).size(unit * lockSize)
            )
        }
    }
}

private fun Modifier.noRippleClick(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick)
)
