package com.arsniper.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.arsniper.R
import com.arsniper.game.engine.AbilityRun
import kotlin.math.sin

private fun art(kind: AbilityRun.Kind): Int = when (kind) {
    AbilityRun.Kind.Shield -> R.drawable.arm_w_ab_shield
    AbilityRun.Kind.Bomb -> R.drawable.arm_w_ab_bomb
    AbilityRun.Kind.Turret -> R.drawable.arm_w_ab_turret
    AbilityRun.Kind.Freeze -> R.drawable.arm_w_ab_freeze
    AbilityRun.Kind.Heal -> R.drawable.arm_w_ab_heal
    AbilityRun.Kind.TimeSlow -> R.drawable.arm_w_ab_timeslow
}

private fun glow(kind: AbilityRun.Kind): Color = when (kind) {
    AbilityRun.Kind.Shield -> Color(0xFF2FD8FF)
    AbilityRun.Kind.Bomb -> Color(0xFFFF9A2E)
    AbilityRun.Kind.Turret -> Color(0xFFFFC23A)
    AbilityRun.Kind.Freeze -> Color(0xFF8FE9FF)
    AbilityRun.Kind.Heal -> Color(0xFF58F06A)
    AbilityRun.Kind.TimeSlow -> Color(0xFFFFB347)
}

private val gray = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.15f) })

/** כפתור היכולת שנבחרה ב-ARMORY: הציור שלה מהחנות, וטבעת שמתמלאת בזמן הטעינה ומתרוקנת בזמן הפעולה */
@Composable
fun AbilityButton(ability: AbilityRun, enabled: Boolean, nowNanos: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = glow(ability.kind)
    val lit = ability.ready || ability.active
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(68.dp).clickable(enabled = enabled && ability.ready, onClick = onClick)) {
        Canvas(Modifier.fillMaxSize()) {
            val pulse = if (ability.ready) 0.5f + 0.5f * sin(nowNanos / 1e9f * 6f) else 0f
            val r = size.minDimension / 2f
            if (lit) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.45f + 0.25f * pulse), Color.Transparent), radius = r * 1.25f), r * 1.25f)
            drawCircle(Brush.radialGradient(listOf(Color(0xE0143A78), Color(0xE0071636)), radius = r * 0.9f), r * 0.86f)
            val inset = r * 0.14f
            val box = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(Color(0xFF16305E), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(r * 0.13f))
            val part = if (ability.active) ability.activeFraction else ability.fraction
            drawArc(if (lit) color else color.copy(alpha = 0.65f), -90f, 360f * part, false, Offset(inset, inset), box, style = Stroke(r * 0.13f, cap = StrokeCap.Round))
        }
        Image(
            painterResource(art(ability.kind)), null, Modifier.size(42.dp), contentScale = ContentScale.Fit,
            alpha = if (lit) 1f else 0.55f, colorFilter = if (lit) null else gray
        )
    }
}

/** ירייה אחרונה של הצריח, במסך (0..1) */
class TurretTracer { var x = 0f; var y = 0f; var at = 0L }

/** מה שרואים על המסך כשהיכולת פועלת: מסגרת זוהרת בצבע שלה, והצריח עצמו עם היריות שלו */
@Composable
fun AbilityEffect(ability: AbilityRun, tracer: TurretTracer, nowNanos: Long, modifier: Modifier = Modifier) {
    if (!ability.active) return
    val color = glow(ability.kind)
    val turret = if (ability.kind == AbilityRun.Kind.Turret) ImageBitmap.imageResource(R.drawable.arm_w_ab_turret) else null
    Canvas(modifier.fillMaxSize()) {
        // נכנס מהר ודועך בשנייה האחרונה
        val fade = (ability.left / 0.6f).coerceAtMost(1f) * ((ability.duration - ability.left) / 0.2f).coerceIn(0f, 1f)
        if (turret == null) {
            val breathe = 0.85f + 0.15f * sin(nowNanos / 1e9f * 4f)
            val strength = if (ability.kind == AbilityRun.Kind.TimeSlow) 0.4f else 0.6f
            drawRect(
                Brush.radialGradient(
                    0f to Color.Transparent, 0.62f to Color.Transparent, 1f to color.copy(alpha = strength * fade * breathe),
                    center = Offset(size.width / 2f, size.height / 2f), radius = size.width * 0.62f
                )
            )
        } else {
            val h = size.height * 0.2f
            val w = h * turret.width / turret.height
            val left = size.width * 0.33f - w / 2f
            val sinceShot = (nowNanos - tracer.at) / 1e9f
            val kick = if (sinceShot < 0.12f) (1f - sinceShot / 0.12f) * h * 0.06f else 0f
            val top = size.height - h * 1.02f + (1f - fade) * h + kick
            val muzzle = Offset(left + w * 0.95f, top + h * 0.15f)
            if (sinceShot in 0f..0.12f) {
                val a = 1f - sinceShot / 0.12f
                val end = Offset(tracer.x * size.width, tracer.y * size.height)
                drawLine(color.copy(alpha = 0.45f * a), muzzle, end, h * 0.1f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.95f * a), muzzle, end, h * 0.03f, StrokeCap.Round)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = a), color.copy(alpha = 0.6f * a), Color.Transparent), muzzle, h * 0.28f), h * 0.28f, muzzle)
            }
            drawImage(turret, dstOffset = IntOffset(left.toInt(), top.toInt()), dstSize = IntSize(w.toInt(), h.toInt()), alpha = fade)
        }
    }
}
