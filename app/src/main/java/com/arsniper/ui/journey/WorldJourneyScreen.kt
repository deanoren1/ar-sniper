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

/** האמנות של כל עולם במסע: רקע המפה, הכותרת, מרכזי האיים (פיקסלים של הרקע 1846x852), ציור הבוס אם יש */
private class JourneyArt(val bg: Int, val title: Int?, val titleAspect: Float, val sky: Color, val islands: List<Offset>, val bossArt: Boolean, val painted: List<PaintedNode>? = null)

/**
 * עיגול שלב מצויר (הציור של Dean: מסגרת, מספר, תמונה וכוכבים בציור אחד). הכוכבים שבציור נמחקו,
 * ובמקומם מצוירים כוכבים אמיתיים (זהב/אפור לפי ההתקדמות). stars: מרכזי 3 הכוכבים (x, y) בפיקסלים של הציור.
 */
private class PaintedNode(val res: Int, val w: Float, val h: Float, val stars: FloatArray, val starSize: Float)

private val PAINTED_JUNGLE = listOf(
    PaintedNode(R.drawable.jw_pn_jungle_1, 350f, 388f, floatArrayOf(114.2f, 330.3f, 177.5f, 330.2f, 240.2f, 330.4f), 68.6f),
    PaintedNode(R.drawable.jw_pn_jungle_2, 343f, 387f, floatArrayOf(107.6f, 329.2f, 171.3f, 329.1f, 234.6f, 329.1f), 68.6f),
    PaintedNode(R.drawable.jw_pn_jungle_3, 338f, 383f, floatArrayOf(107.4f, 326.0f, 169.7f, 326.2f, 232.6f, 326.1f), 66.7f),
    PaintedNode(R.drawable.jw_pn_jungle_4, 341f, 383f, floatArrayOf(108.0f, 325.6f, 170.9f, 325.4f, 233.4f, 325.5f), 67.7f),
    PaintedNode(R.drawable.jw_pn_jungle_5, 435f, 482f, floatArrayOf(150.9f, 421.0f, 216.5f, 420.9f, 281.7f, 420.5f), 72.1f)
)

private val PAINTED_CYBER = listOf(
    PaintedNode(R.drawable.jw_pn_cyber_1, 349f, 383f, floatArrayOf(111.7f, 324.8f, 174.7f, 324.9f, 237.8f, 324.7f), 66.7f),
    PaintedNode(R.drawable.jw_pn_cyber_2, 342f, 383f, floatArrayOf(109.8f, 324.7f, 172.0f, 324.6f, 234.8f, 324.8f), 66.3f),
    PaintedNode(R.drawable.jw_pn_cyber_3, 340f, 383f, floatArrayOf(108.6f, 324.7f, 171.2f, 325.2f, 233.7f, 324.7f), 66.3f),
    PaintedNode(R.drawable.jw_pn_cyber_4, 343f, 383f, floatArrayOf(108.2f, 324.9f, 170.6f, 324.9f, 232.1f, 324.1f), 66.7f),
    PaintedNode(R.drawable.jw_pn_cyber_5, 433f, 482f, floatArrayOf(152.8f, 422.9f, 215.0f, 423.0f, 276.5f, 421.6f), 67.1f)
)

/** עיגולים שנבנו עם docs/tools/map_nodes.py: אותה מסגרת ואותם מקומות לכוכבים כמו בסייבר, ובפנים ציור השלב */
private fun paintedLikeCyber(vararg res: Int): List<PaintedNode> =
    PAINTED_CYBER.mapIndexed { i, n -> PaintedNode(res[i], n.w, n.h, n.stars, n.starSize) }

private val PAINTED_CLASSIC = paintedLikeCyber(R.drawable.jw_pn_classic_1, R.drawable.jw_pn_classic_2, R.drawable.jw_pn_classic_3, R.drawable.jw_pn_classic_4, R.drawable.jw_pn_classic_5)
private val PAINTED_MILITARY = paintedLikeCyber(R.drawable.jw_pn_military_1, R.drawable.jw_pn_military_2, R.drawable.jw_pn_military_3, R.drawable.jw_pn_military_4, R.drawable.jw_pn_military_5)

private val PAINTED_CANDY = paintedLikeCyber(R.drawable.jw_pn_candy_1, R.drawable.jw_pn_candy_2, R.drawable.jw_pn_candy_3, R.drawable.jw_pn_candy_4, R.drawable.jw_pn_candy_5)
private val PAINTED_CRYSTAL = paintedLikeCyber(R.drawable.jw_pn_crystal_1, R.drawable.jw_pn_crystal_2, R.drawable.jw_pn_crystal_3, R.drawable.jw_pn_crystal_4, R.drawable.jw_pn_crystal_5)
private val PAINTED_FOREST = paintedLikeCyber(R.drawable.jw_pn_forest_1, R.drawable.jw_pn_forest_2, R.drawable.jw_pn_forest_3, R.drawable.jw_pn_forest_4, R.drawable.jw_pn_forest_5)
private val PAINTED_HAUNTED = paintedLikeCyber(R.drawable.jw_pn_haunted_1, R.drawable.jw_pn_haunted_2, R.drawable.jw_pn_haunted_3, R.drawable.jw_pn_haunted_4, R.drawable.jw_pn_haunted_5)
private val PAINTED_INDUSTRIAL = paintedLikeCyber(R.drawable.jw_pn_industrial_1, R.drawable.jw_pn_industrial_2, R.drawable.jw_pn_industrial_3, R.drawable.jw_pn_industrial_4, R.drawable.jw_pn_industrial_5)
private val PAINTED_PIRATE = paintedLikeCyber(R.drawable.jw_pn_pirate_1, R.drawable.jw_pn_pirate_2, R.drawable.jw_pn_pirate_3, R.drawable.jw_pn_pirate_4, R.drawable.jw_pn_pirate_5)

private val PAINTED_RUINS = paintedLikeCyber(R.drawable.jw_pn_ruins_1, R.drawable.jw_pn_ruins_2, R.drawable.jw_pn_ruins_3, R.drawable.jw_pn_ruins_4, R.drawable.jw_pn_ruins_5)
private val PAINTED_SPACE = paintedLikeCyber(R.drawable.jw_pn_space_1, R.drawable.jw_pn_space_2, R.drawable.jw_pn_space_3, R.drawable.jw_pn_space_4, R.drawable.jw_pn_space_5)
private val PAINTED_UNDERWATER = paintedLikeCyber(R.drawable.jw_pn_underwater_1, R.drawable.jw_pn_underwater_2, R.drawable.jw_pn_underwater_3, R.drawable.jw_pn_underwater_4, R.drawable.jw_pn_underwater_5)
private val PAINTED_VOLCANO = paintedLikeCyber(R.drawable.jw_pn_volcano_1, R.drawable.jw_pn_volcano_2, R.drawable.jw_pn_volcano_3, R.drawable.jw_pn_volcano_4, R.drawable.jw_pn_volcano_5)

private val PAINTED_DESERT = paintedLikeCyber(R.drawable.jw_pn_desert_1, R.drawable.jw_pn_desert_2, R.drawable.jw_pn_desert_3, R.drawable.jw_pn_desert_4, R.drawable.jw_pn_desert_5)
private val PAINTED_MARKET = paintedLikeCyber(R.drawable.jw_pn_market_1, R.drawable.jw_pn_market_2, R.drawable.jw_pn_market_3, R.drawable.jw_pn_market_4, R.drawable.jw_pn_market_5)

private val PAINTED_CLOUD = paintedLikeCyber(R.drawable.jw_pn_cloud_1, R.drawable.jw_pn_cloud_2, R.drawable.jw_pn_cloud_3, R.drawable.jw_pn_cloud_4, R.drawable.jw_pn_cloud_5)

/** גודל העיגולים המצוירים ביחס לרקע המפה (רוחב עיגול רגיל כ-260 פיקסלים של הרקע) */
private const val PAINTED_SCALE = 0.74f

private fun artFor(style: ArenaStyle): JourneyArt = when (style) {
    ArenaStyle.Jungle -> JourneyArt(
        R.drawable.jw_bg_jungle, R.drawable.jw_title_jungle, 967f / 244f, Color(0xFF2E8FD6),
        listOf(Offset(205f, 612f), Offset(540f, 455f), Offset(840f, 628f), Offset(1175f, 485f), Offset(1610f, 545f)), bossArt = false,
        painted = PAINTED_JUNGLE
    )
    ArenaStyle.Cyber -> JourneyArt(
        R.drawable.jw_bg_cyber, R.drawable.jw_title_cyber, 974f / 262f, Color(0xFF120A3A),
        listOf(Offset(224f, 590f), Offset(523f, 420f), Offset(838f, 595f), Offset(1145f, 420f), Offset(1601f, 480f)), bossArt = false,
        painted = PAINTED_CYBER
    )
    // קלאסי: פארק עירוני שטוף שמש (אותה פריסת במות כמו בסייבר)
    ArenaStyle.Classic -> JourneyArt(
        R.drawable.jw_bg_classic, R.drawable.jw_title_classic, 974f / 223f, Color(0xFF3A9BE0),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_CLASSIC
    )
    // בסיס צבאי: אותה פריסת במות כמו בסייבר ובקלאסי
    ArenaStyle.Military -> JourneyArt(
        R.drawable.jw_bg_military, R.drawable.jw_title_military, 974f / 247f, Color(0xFF4C8FD0),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_MILITARY
    )
    // רקעי המפה של Dean לעולמות הבאים (אותה פריסת במות כמו בקלאסי). הכותרת בטקסט עד שתגיע כותרת מצוירת
    ArenaStyle.Cloud -> JourneyArt(
        R.drawable.jw_bg_cloud, R.drawable.jw_title_cloud, 873f / 384f, Color(0xFF8FCBFF),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_CLOUD
    )
    ArenaStyle.Pirate -> JourneyArt(
        R.drawable.jw_bg_pirate, R.drawable.jw_title_pirate, 895f / 381f, Color(0xFF2A9AD0),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_PIRATE
    )
    ArenaStyle.Crystal -> JourneyArt(
        R.drawable.jw_bg_crystal, R.drawable.jw_title_crystal, 847f / 384f, Color(0xFF2A1A5A),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_CRYSTAL
    )
    ArenaStyle.Haunted -> JourneyArt(
        R.drawable.jw_bg_haunted, R.drawable.jw_title_haunted, 870f / 371f, Color(0xFF1A1A3A),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_HAUNTED
    )
    ArenaStyle.Market -> JourneyArt(
        R.drawable.jw_bg_market, R.drawable.jw_title_market, 856f / 374f, Color(0xFFE09A5A),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_MARKET
    )
    ArenaStyle.Forest -> JourneyArt(
        R.drawable.jw_bg_forest, R.drawable.jw_title_forest, 860f / 334f, Color(0xFF3A8FD0),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_FOREST
    )
    ArenaStyle.Candy -> JourneyArt(
        R.drawable.jw_bg_candy, R.drawable.jw_title_candy, 858f / 386f, Color(0xFFFF9AD0),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_CANDY
    )
    ArenaStyle.Space -> JourneyArt(
        R.drawable.jw_bg_space, R.drawable.jw_title_space, 882f / 354f, Color(0xFF120A3A),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_SPACE
    )
    ArenaStyle.Underwater -> JourneyArt(
        R.drawable.jw_bg_underwater, R.drawable.jw_title_underwater, 864f / 336f, Color(0xFF0A3A6A),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_UNDERWATER
    )
    ArenaStyle.Ruins -> JourneyArt(
        R.drawable.jw_bg_ruins, R.drawable.jw_title_ruins, 854f / 370f, Color(0xFF8A6AA0),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_RUINS
    )
    ArenaStyle.Industrial -> JourneyArt(
        R.drawable.jw_bg_industrial, R.drawable.jw_title_industrial, 882f / 362f, Color(0xFF2A2A3A),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_INDUSTRIAL
    )
    ArenaStyle.Volcano -> JourneyArt(
        R.drawable.jw_bg_volcano, R.drawable.jw_title_volcano, 834f / 377f, Color(0xFF5A1A0A),
        listOf(Offset(220f, 583f), Offset(507f, 425f), Offset(834f, 590f), Offset(1141f, 425f), Offset(1581f, 494f)), bossArt = false,
        painted = PAINTED_VOLCANO
    )
    ArenaStyle.Desert -> JourneyArt(
        R.drawable.jw_bg_desert, R.drawable.jw_title_desert, 867f / 358f, Color(0xFF3A9BE0),
        listOf(Offset(220f, 583f), Offset(507f, 390f), Offset(834f, 590f), Offset(1141f, 390f), Offset(1585f, 505f)), bossArt = false,
        painted = PAINTED_DESERT
    )
    ArenaStyle.Toxic -> JourneyArt(
        R.drawable.jw_bg_toxic, R.drawable.jw_title_toxic, 997f / 235f, Color(0xFF1A2A4A),
        listOf(Offset(220f, 583f), Offset(507f, 405f), Offset(834f, 590f), Offset(1141f, 405f), Offset(1581f, 494f)), bossArt = false
    )
    else -> JourneyArt(
        R.drawable.jw_bg_tundra, R.drawable.jw_title_tundra, 1153f / 268f, Color(0xFF041B7E),
        listOf(Offset(220f, 612f), Offset(540f, 448f), Offset(840f, 632f), Offset(1182f, 492f), Offset(1612f, 528f)), bossArt = true
    )
}

/** הגאומטריה בתוך תמונות העיגול (פיקסלים של התמונה) */
private object NodeArt {
    // עיגול רגיל 293x401
    const val W = 293f; const val H = 401f
    val win = floatArrayOf(24f, 68f, 242f, 181f)
    val badge = floatArrayOf(146f, 50f)
    val pill = floatArrayOf(145f, 257f, 180f, 56f)
    val icon = floatArrayOf(142.5f, 328.5f)
    // הבוס 416x532
    // הבוס: תמונה שלמה (מסגרת, חצר קפואה, BOSS, כוכבים אפורים) 1035x974
    const val BW = 1035f; const val BH = 974f
    val bWin = floatArrayOf(70f, 215f, 900f, 650f)
    val bPill = floatArrayOf(522f, 862f, 400f, 120f)
    val bIcon = floatArrayOf(518f, 470f)
    const val ICON = 80f
    // מרכז המשטח העליון של הבסיס בתוך תמונת העיגול
    val base = floatArrayOf(146f, 292f)
    val bBase = floatArrayOf(518f, 930f)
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
    modifier: Modifier = Modifier,
    /** להשוואה: כל העיגולים בתמונה הרגילה גם אחרי שעברו */
    plainOnly: Boolean = false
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
    // כל השלבים מוכנים מראש ברקע (תמונות, עולם ה-AI והניתוח), כדי שלחיצה על שלב תפתח אותו מיד
    LaunchedEffect(style) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StageAssets.installAll(context, style) }
    }
    LaunchedEffect(message) { if (message != null) { delay(2500); message = null } }

    androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
    val art = artFor(style)
    BoxWithConstraints(modifier.fillMaxSize().background(art.sky)) {
        val w = maxWidth
        val h = maxHeight
        // הרקע נכנס כולו (ברוחב או בגובה) ונצמד לתחתית; מה שנשאר מעליו או בצדדים מתמלא באותו רקע מוגדל ומוחשך
        val u: Dp = minOf(w / BG_W, h / BG_H)
        val bgW = u * BG_W
        val bgH = u * BG_H
        val bgLeft = (w - bgW) / 2
        val bgTop = h - bgH
        val bgPainter = painterResource(art.bg)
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
                .background(Brush.verticalGradient(listOf(art.sky, art.sky.copy(alpha = 0f)))))
        }

        fun px(x: Float): Dp = bgLeft + u * x
        fun py(y: Float): Dp = bgTop + u * y

        // ---- עיגולי השלבים
        for (i in 0 until JourneyStages.COUNT) {
            val stage = i + 1
            val island = art.islands[i]
            val boss = stage == JourneyStages.BOSS && art.bossArt
            val plainBoss = stage == JourneyStages.BOSS && !art.bossArt
            val base = if (boss) NodeArt.bBase else NodeArt.base
            val scale = NODE_SCALE * (if (boss) 0.40f else if (plainBoss) 1.1f else 0.94f)
            val nw = (if (boss) NodeArt.BW else NodeArt.W) * scale
            val nh = (if (boss) NodeArt.BH else NodeArt.H) * scale
            val unlocked = JourneyStages.isUnlocked(stage, ::starsOf)
            val pn = art.painted?.getOrNull(i)
            if (pn != null) {
                // עיגול מצויר: התחתית שלו (מעט מעל הקצה) יושבת על האי
                PaintedStageNode(
                    node = pn, stage = stage, stars = starsOf(stage), unlocked = unlocked,
                    current = stage == next && starsOf(stage) == 0 && unlocked,
                    unit = u * PAINTED_SCALE,
                    onClick = { if (unlocked) onPlayStage(stage) else message = "Finish stage ${stage - 1} first" },
                    modifier = Modifier.offset(px(island.x - pn.w / 2f * PAINTED_SCALE), py(island.y - pn.h * 0.82f * PAINTED_SCALE))
                )
                continue
            }
            StageNode(
                stage = stage,
                boss = boss,
                bossRibbon = plainBoss,
                icy = art.bossArt,
                stars = starsOf(stage),
                unlocked = unlocked,
                current = stage == next && starsOf(stage) == 0 && unlocked,
                plain = thumbs[i].first,
                ai = if (plainOnly) null else thumbs[i].second,
                revealed = PlayerProfile.stageRevealed(style, stage),
                onRevealed = { PlayerProfile.markStageRevealed(style, stage) },
                unit = u * (nw / (if (boss) NodeArt.BW else NodeArt.W)),
                onClick = {
                    if (unlocked) onPlayStage(stage) else message = "Finish stage ${stage - 1} first"
                },
                modifier = Modifier.offset(px(island.x - base[0] * scale), py(island.y - base[1] * scale))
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
        // הכותרות החדשות (קישוטים מעל ומתחת לאותיות) גבוהות יותר ביחס לרוחב: מוגדלות כדי שהאותיות יהיו כמו בכותרות הראשונות
        val titleH = ui * (if (art.titleAspect < 3f) 176f else 128f)
        val titleRes = art.title
        if (titleRes != null) {
            Image(
                painterResource(titleRes), style.title, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = ui * 2f).height(titleH).width(titleH * art.titleAspect)
            )
        } else {
            androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
                OutlinedText(
                    style.title, fontSize = (titleH.value * 0.55f).sp, color = Color.White, outlineWidth = 10f, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = ui * 24f)
                )
            }
        }
        CurrencyBar(
            PlayerProfile.coins, PlayerProfile.diamonds, onPlus = onShop, aiTickets = if (style == ArenaStyle.Classic) null else PlayerProfile.aiTickets,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 10.dp)
        )

        // ---- בלי רמות קושי במסע (Dean): הקושי עולה עם העולמות והשלבים, והנשקים משתדרגים בהתאם
        LaunchedEffect(Unit) { if (PlayerProfile.difficulty != Difficulty.NORMAL) PlayerProfile.difficulty = Difficulty.NORMAL }

        // ---- כפתורים: הבר הסגול (משחק על תמונה שלך בכרטיס AI) באמצע למטה, כמו בהדמיה; PLAY מימין למטה
        // ברוחב של PLAY, צמוד משמאל אליו ובאמצע הגובה שלו
        val photosH = u * 150f
        val photosW = photosH * (684f / 255f)
        // קלאסי: בלי AI, רק PLAY
        if (style != ArenaStyle.Classic) {
            PhotoButton(
                onClick = onMyPhotos,
                modifier = Modifier.offset(px(BG_W - 14f) - photosW * 2 - u * 12f, py(BG_H - 10f) - photosH).size(photosW, photosH)
            )
        }
        val playH = u * 150f
        val playW = playH * (684f / 255f)
        val pulse = rememberInfiniteTransition(label = "play")
        val ps by pulse.animateFloat(1f, 1.045f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "ps")
        Image(
            painterResource(R.drawable.jw_btn_play), "Play stage $next", contentScale = ContentScale.FillBounds,
            modifier = Modifier.offset(px(BG_W - 14f) - playW, py(BG_H - 10f) - playH).size(playW, playH)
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

/** כפתור סגול באותה צורה וגודל כמו PLAY: מצלמה, PLAY ON MY PHOTO, וכרטיס AI (העלות: כרטיס אחד). קואורדינטות של 684x255 */
@Composable
private fun PhotoButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.noRippleClick(onClick)) {
        val s = maxHeight / 255f
        val density = LocalDensity.current
        fun bsp(v: Float) = with(density) { (s * v).toSp() }
        Image(painterResource(R.drawable.jw_btn_photo), "Play on my photo", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Image(painterResource(R.drawable.jw_icon_camera), null, modifier = Modifier.offset(s * 62f, s * 70f).size(s * 136f, s * 111f))
        androidx.compose.foundation.layout.Column(
            Modifier.offset(s * 210f, 0.dp).width(s * 280f).fillMaxHeight(),
            verticalArrangement = Arrangement.Center
        ) {
            OutlinedText("PLAY ON", fontSize = bsp(36f), color = Color(0xFFFFE04A), outline = Color(0xFF2A0B5E), outlineWidth = 8f, maxLines = 1, tight = true)
            OutlinedText("MY PHOTO", fontSize = bsp(45f), color = Color.White, outline = Color(0xFF2A0B5E), outlineWidth = 9f, maxLines = 1, tight = true)
        }
        Image(painterResource(R.drawable.jw_icon_ticket), "Costs one AI ticket", modifier = Modifier.offset(s * 494f, s * 76f).size(s * 140f, s * 99f))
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
    /** בוס בלי ציור משלו: עיגול רגיל עם סרט BOSS אדום */
    bossRibbon: Boolean = false,
    /** עולם הקרח: העיגולים עם בסיס הקרח */
    icy: Boolean = true,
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
            // התמונה הקטנה תמיד בגרסה של העולם (קרח), גם לפני שמשחקים: מתאים יותר למפה. בלי עולם: התמונה הרגילה
            (ai ?: plain)?.let {
                Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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
            painterResource(if (boss) R.drawable.jw_node_boss else if (icy) { if (unlocked) R.drawable.jw_node_gold else R.drawable.jw_node_silver } else { if (unlocked) R.drawable.jw_node_gold_noice else R.drawable.jw_node_silver_noice }),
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
        val starSize = if (boss) 118f else pill[3] * 0.86f
        val gap = if (boss) 128f else starSize * 1.08f
        for (s in 0 until 3) {
            if (boss && s >= stars) continue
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
            else -> null
        }
        if (!boss) iconRes?.let {
            Image(
                painterResource(it), null,
                modifier = Modifier.offset(unit * (icon[0] - NodeArt.ICON / 2), unit * (icon[1] - NodeArt.ICON / 2)).size(unit * NodeArt.ICON)
            )
        }
        if (bossRibbon) {
            Box(
                Modifier.offset(unit * 46f, unit * 196f).size(unit * 200f, unit * 52f)
                    .clip(RoundedCornerShape(unit * 12f))
                    .background(Brush.verticalGradient(listOf(Color(0xFFFF4A3A), Color(0xFFB3120E))))
                    .border(unit * 4f, Color(0xFFFFC83A), RoundedCornerShape(unit * 12f)),
                contentAlignment = Alignment.Center
            ) {
                OutlinedText("BOSS", fontSize = fsp(40f), color = Color(0xFFFFE04A), outline = Color(0xFF5A0A00), outlineWidth = 8f, maxLines = 1, tight = true)
            }
        }
        if (!unlocked) {
            val lockSize = if (boss) 230f else 104f
            Image(
                painterResource(R.drawable.jw_icon_lock), "Locked",
                modifier = Modifier.offset(unit * (win[0] + win[2] / 2 - lockSize / 2), unit * (win[1] + win[3] * 0.48f - lockSize / 2)).size(unit * lockSize)
            )
        }
    }
}

@Composable
private fun PaintedStageNode(
    node: PaintedNode,
    stage: Int,
    stars: Int,
    unlocked: Boolean,
    current: Boolean,
    /** dp לכל פיקסל של הציור */
    unit: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "pnode$stage")
    val bob by pulse.animateFloat(1f, if (current) 1.06f else 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "bob")
    // שלב נעול: הציור באפור כהה ומנעול באמצע
    val locked = if (unlocked) null else androidx.compose.ui.graphics.ColorFilter.colorMatrix(
        androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0.15f) }.apply { timesAssign(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
            0.7f, 0f, 0f, 0f, 0f, 0f, 0.7f, 0f, 0f, 0f, 0f, 0f, 0.7f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))) }
    )
    Box(
        modifier.size(unit * node.w, unit * node.h)
            .graphicsLayer { scaleX = bob; scaleY = bob; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.85f) }
            .noRippleClick(onClick)
    ) {
        Image(painterResource(node.res), "Stage $stage", contentScale = ContentScale.FillBounds, colorFilter = locked, modifier = Modifier.fillMaxSize())
        for (k in 0 until 3) {
            val cx = node.stars[k * 2]
            val cy = node.stars[k * 2 + 1]
            Image(
                painterResource(if (k < stars) R.drawable.wm_star_gold else R.drawable.wm_star_grey), null,
                modifier = Modifier.offset(unit * (cx - node.starSize / 2), unit * (cy - node.starSize / 2)).size(unit * node.starSize)
            )
        }
        if (!unlocked) {
            val lockSize = node.w * 0.32f
            Image(
                painterResource(R.drawable.jw_icon_lock), "Locked",
                modifier = Modifier.offset(unit * (node.w / 2 - lockSize / 2), unit * (node.h * 0.48f - lockSize / 2)).size(unit * lockSize)
            )
        }
    }
}

private fun Modifier.noRippleClick(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick)
)
