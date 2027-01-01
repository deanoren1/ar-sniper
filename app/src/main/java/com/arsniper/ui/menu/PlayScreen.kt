package com.arsniper.ui.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PickImport
import com.arsniper.data.PlayerProfile
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.rememberGalleryPicker
import com.arsniper.ui.theme.GameButtonStyle

/**
 * NEW PHOTO: מתחילים משהו חדש, מצלמה או גלריה, ואחרי זה בוחרים חינם או עולם AI (PhotoChoiceScreen).
 * אין כאן תמונות שמורות: כל מה שכבר יש נמצא ב-MY WORLDS (Dean: היה כפול).
 */
@Composable
fun PlayScreen(
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onGalleryPicked: () -> Unit
) {
    val context = LocalContext.current
    PlayerProfile.revision.hashCode()
    var failed by remember { mutableStateOf(false) }
    // הייבוא רץ ברמת התהליך (שורד בנייה מחדש של המסך אחרי חזרה מהגלריה); המסך רק מגיב לתוצאה
    val picker = rememberGalleryPicker { uri ->
        failed = false
        PickImport.start(context, uri)
    }
    val importState = PickImport.state
    val busy = importState == PickImport.BUSY
    LaunchedEffect(importState) {
        when (importState) {
            PickImport.OK -> { PickImport.consume(); onGalleryPicked() }
            PickImport.FAILED -> { PickImport.consume(); failed = true }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
    Box(Modifier.fillMaxSize().background(Color(0xFF0A172A))) {
        Image(painterResource(R.drawable.wm_gal_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0x66081028)))
        // אותן מידות ומיקומים כמו במסך הבחירה שאחריו
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val u: Dp = minOf(maxWidth / 1500f, maxHeight / 875f)
            Box(Modifier.fillMaxWidth().padding(horizontal = u * 40f, vertical = u * 16f).height(u * 100f)) {
                com.arsniper.ui.components.BackButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart))
                OutlinedText("NEW PHOTO", fontSize = (u.value * 60f).sp, outlineWidth = 10f, maxLines = 1, modifier = Modifier.align(Alignment.Center))
                androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Family) { CurrencyBar(PlayerProfile.coins, PlayerProfile.diamonds, aiTickets = PlayerProfile.aiTickets, modifier = Modifier.align(Alignment.CenterEnd)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(u * 60f), modifier = Modifier.align(Alignment.TopCenter).padding(top = u * 170f)) {
                Source(u, "TAKE PHOTO", true, listOf(Color(0xFFFFC93A), Color(0xFFE8720C)), !busy, onTakePhoto)
                Source(u, if (busy) "LOADING..." else "FROM GALLERY", false, listOf(Color(0xFF46B4FF), Color(0xFF1450D8)), !busy) { picker.launch() }
            }
            OutlinedText(
                if (failed) "Could not open that photo" + com.arsniper.data.PhotoImport.lastError.let { if (it.isEmpty()) ". Try another one." else ": ${it.take(70)}" } else "Next: play it for FREE, or turn it into an AI world for 1 ticket",
                fontSize = (u.value * 34f).sp, outline = null, textAlign = TextAlign.Center, maxLines = 1,
                color = if (failed) Color(0xFFFFB0A8) else Color(0xFFFFF0C0),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 60f).clip(RoundedCornerShape(50))
                    .background(Color(0xCC081028)).padding(horizontal = u * 34f, vertical = u * 10f)
            )
        }
    }
    }
}

/** כפתור גדול: ציור של מצלמה או גלריה במסגרת, והשם מתחתיו */
@Composable
private fun Source(u: Dp, title: String, camera: Boolean, colors: List<Color>, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(u * 56f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(u * 24f, Alignment.CenterVertically),
        modifier = Modifier.size(u * 600f, u * 460f).alpha(if (enabled) 1f else 0.6f).clip(shape)
            .background(Brush.verticalGradient(colors)).border(u * 8f, Color.White, shape).clickable(enabled = enabled, onClick = onClick)
    ) {
        Canvas(Modifier.size(u * 290f, u * 230f)) { if (camera) cameraArt() else galleryArt() }
        OutlinedText(title, fontSize = (u.value * 64f).sp, outlineWidth = 10f, maxLines = 1)
    }
}

private val INK = Color(0xFF0B1440)

/** לבן עם קו כהה, כמו האייקונים בכרטיסים של CHOOSE YOUR GAME */
private fun DrawScope.block(x: Float, y: Float, w: Float, h: Float, round: Float, line: Float) {
    val k = size.height
    drawRoundRect(INK, Offset(x * k - line * k, y * k - line * k), Size((w + 2 * line) * k, (h + 2 * line) * k), CornerRadius((round + line) * k))
    drawRoundRect(Color.White, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(round * k))
}

private fun DrawScope.cameraArt() {
    val k = size.height
    block(0.42f, 0.06f, 0.42f, 0.3f, 0.07f, 0.05f)
    block(0.08f, 0.24f, 1.10f, 0.68f, 0.13f, 0.05f)
    drawRoundRect(Color.White, Offset(0.42f * k, 0.12f * k), Size(0.42f * k, 0.3f * k), CornerRadius(0.05f * k))
    val c = Offset(0.63f * k, 0.59f * k)
    drawCircle(INK, 0.25f * k, c)
    drawCircle(Color.White, 0.18f * k, c)
    drawCircle(Color(0xFF27B7F5), 0.13f * k, c)
    drawCircle(Color.White, 0.045f * k, Offset(c.x - 0.05f * k, c.y - 0.05f * k))
    drawCircle(INK, 0.05f * k, Offset(1.03f * k, 0.38f * k))
}

private fun DrawScope.galleryArt() {
    val k = size.height
    block(0.26f, 0.06f, 0.94f, 0.66f, 0.11f, 0.05f)
    block(0.06f, 0.24f, 0.98f, 0.70f, 0.12f, 0.05f)
    drawRoundRect(Color(0xFF27B7F5), Offset(0.14f * k, 0.32f * k), Size(0.82f * k, 0.54f * k), CornerRadius(0.06f * k))
    drawCircle(Color(0xFFFFE04A), 0.07f * k, Offset(0.31f * k, 0.47f * k))
    val hills = Path().apply {
        moveTo(0.16f * k, 0.84f * k); lineTo(0.40f * k, 0.60f * k); lineTo(0.54f * k, 0.72f * k)
        lineTo(0.70f * k, 0.50f * k); lineTo(0.94f * k, 0.84f * k); close()
    }
    drawPath(hills, Color(0xFF1FA84A))
    drawPath(hills, Color(0xFF1FA84A), style = Stroke(0.03f * k, join = StrokeJoin.Round))
}
