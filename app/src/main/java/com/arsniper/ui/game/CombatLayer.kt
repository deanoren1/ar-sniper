package com.arsniper.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.arsniper.game.engine.Shot
import com.arsniper.game.engine.ShotKind
import com.arsniper.game.engine.ShotPattern
import com.arsniper.game.engine.TelegraphView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.abs

/**
 * שכבת הקרב (בתוך שכבת העולם, ולכן עוברת זום ותזוזה יחד עם התמונה):
 * הכנה לירייה (הבהוב אדום סביב המפלצת ו-"!"), וקליעים שגדלים בדרך אל השחקן עם טבעת אזהרה שמתכווצת.
 * time = שעון הלחימה בשניות (משתנה בכל פריים ומפעיל את האנימציה).
 * shotRadius מחשב את הרדיוס הנוכחי של קליע (ביחידות גובה מסך), כדי שהציור יתאים בדיוק לאזור הלחיצה.
 */
@Composable
fun CombatLayer(
    shots: List<Shot>,
    telegraphs: List<TelegraphView>,
    time: Float,
    shotRadius: (Shot) -> Float,
    modifier: Modifier = Modifier,
    /** true: גרסת הצבעים השנייה של הקליעים (ארנות קרות/עתידניות) */
    altShots: Boolean = false,
    /** העולם, לקליעים בעיצוב שלו (shot_<סוג>_<עולם>_big) */
    arena: String? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sprites = remember(altShots, arena) { ShotSprites.load(context, altShots, arena) }
    Canvas(modifier = modifier.fillMaxSize()) {
        for (t in telegraphs) drawTelegraph(t, time)
        // בציור בלבד: קליע מתקרב לא גדל מעבר לגודל שמסתיר את כפתורי ה-HUD
        // סימני הדפוסים מתחת לקליעים: איפה הסלע ינחת, ופצצת פתיל שעוד אפשר לפוצץ ליד המפלצות
        for (s in shots) if (!s.harmless && s.launched(time)) drawPatternCue(s, time, shotRadius(s))
        for (s in shots) drawShot(s, time, shotRadius(s).coerceAtMost(MAX_SHOT_DRAW_RADIUS), sprites)
    }
}

private fun DrawScope.drawPatternCue(s: Shot, time: Float, radiusUnits: Float) {
    val p = s.progressAt(time)
    when (s.pattern) {
        ShotPattern.Lob -> {
            // נקודת הנחיתה: עיגול כתום על המסך שמתכווץ ומתחזק עד שהסלע נוחת
            val land = s.posAt(s.born + s.flight)
            val c = Offset(land.x * size.width, land.y * size.height)
            val r = s.baseRadius * size.height * (1.6f - 0.6f * p)
            val a = (0.25f + 0.6f * p) * (if (p > 0.75f && (time * 12f).toInt() % 2 == 0) 0.5f else 1f)
            drawOval(
                Color(0xFFFF6D00).copy(alpha = a * 0.25f),
                topLeft = Offset(c.x - r, c.y - r * 0.45f),
                size = androidx.compose.ui.geometry.Size(r * 2f, r * 0.9f)
            )
            drawOval(
                Color(0xFFFF9100).copy(alpha = a),
                topLeft = Offset(c.x - r, c.y - r * 0.45f),
                size = androidx.compose.ui.geometry.Size(r * 2f, r * 0.9f),
                style = Stroke(width = 3f + r * 0.05f)
            )
            drawLine(Color(0xFFFF9100).copy(alpha = a), Offset(c.x - r * 0.3f, c.y), Offset(c.x + r * 0.3f, c.y), strokeWidth = 3f)
            drawLine(Color(0xFFFF9100).copy(alpha = a), Offset(c.x, c.y - r * 0.14f), Offset(c.x, c.y + r * 0.14f), strokeWidth = 3f)
        }
        ShotPattern.Fuse -> {
            if (p >= Shot.BACKFIRE_UNTIL) return
            // עוד אפשר לפוצץ אותה ליד המפלצות: טבעת צהובה מהבהבת שמתכווצת עד שנגמר החלון
            val pos = s.posAt(time)
            val c = Offset(pos.x * size.width, pos.y * size.height)
            val r = radiusUnits * size.height
            val left = 1f - p / Shot.BACKFIRE_UNTIL
            val pulse = 0.6f + 0.4f * sin(time * 16f)
            drawCircle(Color(0xFFFFEA00).copy(alpha = 0.85f * pulse), r * (1.4f + 0.8f * left), c, style = Stroke(width = 3f + r * 0.08f))
            drawArc(
                Color(0xFFFFEA00),
                startAngle = -90f,
                sweepAngle = 360f * left,
                useCenter = false,
                topLeft = Offset(c.x - r * 1.15f, c.y - r * 1.15f),
                size = androidx.compose.ui.geometry.Size(r * 2.3f, r * 2.3f),
                style = Stroke(width = 4f + r * 0.1f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
        else -> Unit
    }
}

private const val MAX_SHOT_DRAW_RADIUS = 0.17f
/** טבעת האזהרה סביב קליעים (בוטלה לבקשת דין: הקליעים עצמם בולטים מספיק) */
private const val SHOW_SHOT_RING = false
private const val MUZZLE_SECONDS = 0.09f

private fun DrawScope.drawTelegraph(t: TelegraphView, time: Float) {
    val cx = t.x * size.width
    val cy = t.y * size.height
    val r = t.radius * size.height
    val pulse = 0.5f + 0.5f * sin(time * 18f)
    if (t.enemyId == com.arsniper.game.engine.ArenaDirector.BOSS_ID && com.arsniper.game.engine.BossEntrance.portal) {
        // בוס ענק: בלי טבעת אדומה ענקית על כל הגוף. האנימציה (הרמת הידיים) היא האזהרה, ועוד סימן קריאה קטן מעל הראש
        val top = cy + r - r * 2.2f * 1.1f * 1.3f
        val ts = r * 0.45f
        drawIntoCanvas { canvas ->
            val fill = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textSize = ts * (1f + 0.15f * pulse)
                color = android.graphics.Color.rgb(255, 61, 0)
                setShadowLayer(8f, 0f, 2f, android.graphics.Color.BLACK)
            }
            canvas.nativeCanvas.drawText("!", cx, top + ts * 0.2f, fill)
        }
        return
    }
    if (t.kind == ShotKind.Burst) drawLaserSight(t, cx, cy, r, time)
    // מפלצת קרובה וגדולה: טבעת מוגבלת בגודל וסימן הקריאה נשאר בתוך המסך
    val rr = minOf(r, size.height * 0.09f)
    drawTelegraphMarks(cx, cy, rr, r, t.progress, pulse)
}

private fun DrawScope.drawTelegraphMarks(cx: Float, cy: Float, r: Float, bodyR: Float, progress: Float, pulse: Float) {
    val red = Color(0xFFFF1744)
    // הילה אדומה שמתחזקת, וטבעת שמתכווצת אל המפלצת
    drawCircle(red.copy(alpha = 0.12f + 0.25f * progress * pulse), r * 1.25f, Offset(cx, cy))
    drawCircle(
        color = red.copy(alpha = 0.85f),
        radius = r * (1.9f - 0.8f * progress),
        center = Offset(cx, cy),
        style = Stroke(width = r * 0.08f + 3f)
    )
    // סימן קריאה מעל הראש
    val textSize = r * 1.1f
    drawIntoCanvas { canvas ->
        val fill = android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            this.textSize = textSize
            color = android.graphics.Color.WHITE
        }
        val stroke = android.graphics.Paint(fill).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = textSize * 0.2f
            color = android.graphics.Color.rgb(213, 0, 0)
        }
        // מעל הראש, אבל לא מחוץ למסך
        val y = (cy - bodyR * 1.05f - r * 0.3f).coerceIn(textSize * 1.05f, size.height - textSize * 0.2f)
        canvas.nativeCanvas.drawText("!", cx, y, stroke)
        canvas.nativeCanvas.drawText("!", cx, y, fill)
    }
}

/** ירייה מבולבלת (המפלצת הייתה מבולבלת): מתפוגגת באמצע הדרך ולא מגיעה לשחקן. שאר הירי מצויר כרגיל */
private fun DrawScope.drawShot(s: Shot, time: Float, radiusUnits: Float, sprites: ShotSprites) {
    if (!s.harmless) {
        drawShotBody(s, time, radiusUnits, sprites)
        return
    }
    val p = ((time - s.born) / s.flight).coerceIn(0f, 1f)
    val t = ((p - 0.28f) / 0.32f).coerceIn(0f, 1f)
    val fade = 1f - t * t * (3f - 2f * t)
    if (fade <= 0.01f) return
    drawIntoCanvas { canvas ->
        val paint = androidx.compose.ui.graphics.Paint().apply { alpha = fade }
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), paint)
    }
    drawShotBody(s, time, radiusUnits, sprites)
    drawIntoCanvas { it.restore() }
}

private fun DrawScope.drawShotBody(s: Shot, time: Float, radiusUnits: Float, sprites: ShotSprites) {
    if (!s.launched(time)) return
    if (s.kind == ShotKind.Burst) {
        // הבזק לוע אצל היורה, ברגע שכל כדור יוצא
        val since = time - s.born
        if (since in 0f..MUZZLE_SECONDS && sprites.muzzles.isEmpty() && !s.harmless) {
            // בלי ציור: כוכב אור צהוב-לבן עם קרניים
            val k = 1f - since / MUZZLE_SECONDS
            val m = Offset(s.x * size.width, s.y * size.height)
            val d = size.height * 0.05f * (0.7f + 0.5f * k)
            drawCircle(
                Brush.radialGradient(0f to Color.White.copy(alpha = k), 0.35f to Color(0xFFFFEB3B).copy(alpha = 0.9f * k), 1f to Color.Transparent, center = m, radius = d * 1.6f),
                d * 1.6f, m
            )
            for (ray in 0 until 6) {
                val a = ray * 1.047f + s.id
                val len = d * (if (ray % 2 == 0) 2.2f else 1.4f)
                drawLine(Color(0xFFFFF59D).copy(alpha = k), m, Offset(m.x + cos(a) * len, m.y + sin(a) * len), strokeWidth = d * 0.25f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        if (since < MUZZLE_SECONDS && sprites.muzzles.isNotEmpty() && !s.harmless) {
            val img = sprites.muzzles[((s.id % sprites.muzzles.size) + sprites.muzzles.size) % sprites.muzzles.size]
            val k = 1f - since / MUZZLE_SECONDS
            val d = size.height * 0.11f * (0.7f + 0.5f * k)
            val m = Offset(s.x * size.width, s.y * size.height)
            drawImage(
                image = img,
                srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                srcSize = androidx.compose.ui.unit.IntSize(img.width, img.height),
                dstOffset = androidx.compose.ui.unit.IntOffset((m.x - d / 2f).toInt(), (m.y - d / 2f).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(d.toInt(), d.toInt()),
                alpha = k,
                blendMode = androidx.compose.ui.graphics.BlendMode.Screen
            )
        }
        drawTracer(s, time)
        return
    }
    if (s.kind == ShotKind.Rocket) { drawRocket(s, time, radiusUnits, sprites.rockets.getOrNull(sprites.rocketIndex) ?: sprites.rockets.firstOrNull()); return }
    if (s.kind == ShotKind.Boulder) { drawBoulder(s, time, radiusUnits, sprites); return }
    val pos = s.posAt(time)
    val cx = pos.x * size.width
    val cy = pos.y * size.height
    val bossArt = if (s.boss) sprites.bossShot else null
    // קליע הבוס: הציור שלו, וגדול יותר מקליע רגיל
    val r = radiusUnits * size.height * (if (bossArt != null) 1.35f else 1f)
    val full = s.baseRadius * size.height
    val p = ((time - s.born) / s.flight).coerceIn(0f, 1f)
    val center = Offset(cx, cy)

    // לבלונים יש פצצה משלהם לכל עולם; לשאר המפלצות: הקליע שמצויר בגיליון שלהן
    val own = if (s.boss || s.kind == ShotKind.Bomb) null else OwnShots.of(s.shooter)
    if (own != null) {
        drawOwnShot(s, own, center, r, p, time)
        return
    }
    if (bossArt != null) {
        drawShotSprite(s, bossArt, Offset(cx, cy), r, ((time - s.born) / s.flight).coerceIn(0f, 1f), time)
        return
    }
    // כדור האנרגיה: נבנה בזמן אמת (שובל, חלקיקים, ליבת שיידר). לעולם עם כדור משלו, הציור שלו יושב בתוך האנרגיה
    if (s.kind == ShotKind.Orb) {
        val orb = sprites.get(ShotKind.Orb)
        val art = if (orb != null && orb.world) orb.big else null
        drawEnergyOrb(s, time, r, p, center, orb?.glow ?: Color(0xFF7CFF4F), art)
        return
    }
    val pair = sprites.get(s.kind)
    if (pair != null) {
        drawShotSprite(s, pair, center, r, p, time)
    } else when (s.kind) {
        ShotKind.Orb -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFF40C4FF), Color(0xFF7C4DFF), Color(0x007C4DFF)),
                    center = center,
                    radius = r * 1.3f
                ),
                radius = r * 1.3f,
                center = center
            )
        }

        ShotKind.Bomb -> {
            drawCircle(Color(0x55FF5722), r * 1.3f, center)
            drawCircle(Color(0xFF263238), r, center)
            drawCircle(Color(0xFF546E7A), r * 0.35f, Offset(cx - r * 0.3f, cy - r * 0.3f))
            // פתיל עם ניצוץ
            drawCircle(Color(0xFFFFC107), r * 0.2f * (0.8f + 0.4f * sin(time * 25f)), Offset(cx + r * 0.55f, cy - r * 0.95f))
        }

        ShotKind.Gas -> {
            val green = Color(0xFF76FF03)
            for (i in 0 until 3) {
                val a = (2.0 * PI * i / 3.0).toFloat() + time * 2f
                val o = Offset(cx + cos(a) * r * 0.35f, cy + sin(a) * r * 0.35f)
                drawCircle(green.copy(alpha = 0.45f), r * 0.75f, o)
            }
            drawCircle(Color(0xFFCCFF90).copy(alpha = 0.6f), r * 0.45f, center)
        }

        ShotKind.Rock -> {
            drawCircle(Color(0xFF5D4037), r, center)
            drawCircle(Color(0xFF8D6E63), r * 0.55f, Offset(cx - r * 0.25f, cy - r * 0.25f))
            drawCircle(Color(0xFF3E2723), r * 0.25f, Offset(cx + r * 0.3f, cy + r * 0.25f))
            // סדק אחרי פגיעה ראשונה
            if (s.hp < s.maxHp) {
                drawCrack(Offset(cx, cy), r)
            }
        }

        ShotKind.Fire -> {
            // כדור אש: הילה כתומה, ליבה צהובה-לבנה, ולשונות להבה שמסתובבות
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF59D), Color(0xFFFF9800), Color(0xFFD50000), Color(0x00D50000)),
                    center = center,
                    radius = r * 1.5f
                ),
                radius = r * 1.5f,
                center = center
            )
            for (i in 0 until 6) {
                val a = (2.0 * PI * i / 6.0).toFloat() - time * 4f
                val tip = Offset(cx + cos(a) * r * 1.45f, cy + sin(a) * r * 1.45f)
                drawLine(Color(0xFFFFAB00), center, tip, strokeWidth = r * 0.28f + 2f)
            }
            drawCircle(Color(0xFFFFF176), r * 0.75f, center)
            drawCircle(Color.White, r * 0.38f, center)
            // סדק (פגיעה ראשונה בקליע בעל שני חיים)
            if (s.hp < s.maxHp) {
                drawLine(Color(0xFF3E2723), Offset(cx - r * 0.5f, cy - r * 0.6f), Offset(cx + r * 0.2f, cy + r * 0.7f), strokeWidth = r * 0.1f + 2f)
            }
        }

        ShotKind.Spike -> {
            val spikes = 8
            for (i in 0 until spikes) {
                val a = (2.0 * PI * i / spikes).toFloat() + time * 3f
                drawLine(
                    color = Color(0xFFFF5252),
                    start = center,
                    end = Offset(cx + cos(a) * r * 1.3f, cy + sin(a) * r * 1.3f),
                    strokeWidth = r * 0.22f + 2f
                )
            }
            drawCircle(Color(0xFFFFEBEE), r * 0.55f, center)
            drawCircle(Color(0xFFD50000), r * 0.3f, center)
        }

        // נותב וטיל מצוירים למעלה (drawTracer / drawRocket)
        ShotKind.Burst, ShotKind.Rocket, ShotKind.Boulder -> {}
    }

    // ירייה מטעה (המפלצת מבולבלת): מוחשכת באפור, וגם לא פוגעת כשמגיעה
    if (s.harmless) {
        drawCircle(Color(0x667F8A93), r * 1.15f, center) // שקוף למחצה: הציור של הירייה נשאר נראה מתחת
    }

    // טבעת אזהרה: מתחילה גדולה ומתכווצת עד שהיא פוגשת את הקליע, ברגע הפגיעה. בסוף מהבהבת באדום
    // לקליע מציור: הטבעת צמודה לציור (רק קצת גדולה בתחילת הדרך), כדי שהגודל יתאים
    val ringRadius = if (pair != null) r * 1.15f * (1f + 0.5f * (1f - p)) else full * (1f + 1.4f * (1f - p))
    val urgent = p > 0.7f && (time * 10f).toInt() % 2 == 0
    if (SHOW_SHOT_RING) drawCircle(
        color = if (urgent) Color(0xFFFF1744) else Color.White.copy(alpha = 0.9f),
        radius = ringRadius,
        center = center,
        style = Stroke(width = full * 0.07f + 3f)
    )
}


/** צבע הזוהר של כל סוג קליע (נוסף בקוד, כדי שהקליע יזהר על כל תמונה ולא ייחתך) */
private fun glowOf(kind: ShotKind): Color = when (kind) {
    ShotKind.Orb -> Color(0xFFB388FF)
    ShotKind.Bomb -> Color(0xFFFF5722)
    ShotKind.Gas -> Color(0xFF9CFF3A)
    ShotKind.Rock -> Color(0xFFFFB74D)
    ShotKind.Spike -> Color(0xFF80D8FF)
    ShotKind.Fire -> Color(0xFFFF9800)
    ShotKind.Burst -> Color(0xFFFFF59D)
    ShotKind.Rocket -> Color(0xFFFF7043)
    ShotKind.Boulder -> Color(0xFF76FF03)
}

/**
 * קו הלייזר של הרובה: מהמפלצת אל השחקן (אמצע התחתית). מתחיל דק ושקוף ומתעבה,
 * ובשליש האחרון מהבהב מהר: האות שהצרור עומד לצאת. זה הזמן לפגוע ביורה.
 */
private fun DrawScope.drawLaserSight(t: TelegraphView, cx: Float, cy: Float, r: Float, time: Float) {
    val end = Offset(Shot.targetX * size.width, Shot.targetY * size.height)
    val start = Offset(cx, cy - r * 0.1f)
    val urgent = t.progress > 0.66f
    val blink = if (urgent && (time * 14f).toInt() % 2 == 0) 0.35f else 1f
    val a = (0.25f + 0.6f * t.progress) * blink
    drawLine(Color(0xFFFF1744).copy(alpha = a * 0.35f), start, end, strokeWidth = 10f + 8f * t.progress, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    drawLine(Color(0xFFFF5252).copy(alpha = a), start, end, strokeWidth = 2.5f + 2f * t.progress, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    // נקודת הכוונה על המסך, ליד השחקן
    val dot = start + (end - start) * 0.82f
    drawCircle(Color(0xFFFF1744).copy(alpha = a), 6f + 10f * t.progress, dot)
    drawCircle(Color.White.copy(alpha = a), 3f + 3f * t.progress, dot)
}

/** כדור נותב: פס אור צהוב-לבן קצר שנמתח לאורך המסלול, עם הילה. גדל ככל שמתקרב */
private fun DrawScope.drawTracer(s: Shot, time: Float) {
    val head = s.posAt(time)
    val tail = s.posAt(time - 0.05f)
    val p = ((time - s.born) / s.flight).coerceIn(0f, 1f)
    val h = Offset(head.x * size.width, head.y * size.height)
    val t = Offset(tail.x * size.width, tail.y * size.height)
    val w = size.height * (0.006f + 0.02f * p)
    if (s.harmless) {
        drawLine(Color(0x887F8A93), t, h, strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        return
    }
    drawLine(Color(0xFFFF9100).copy(alpha = 0.35f), t, h, strokeWidth = w * 3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    drawLine(Color(0xFFFFF59D), t, h, strokeWidth = w * 1.3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    drawLine(Color.White, t + (h - t) * 0.5f, h, strokeWidth = w * 0.6f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    drawCircle(Color.White, w * 0.9f, h)
}

/**
 * סלע המקדש של הקולוסוס: מסתובב (6 פריימים), עם הילה ירוקה, שובל ניצוצות אנרגיה לאורך הקשת, וסדק ירוק אחרי כל פגיעה.
 * בלי ציור: עיגול אבן עם ספירלה.
 */
private fun DrawScope.drawBoulder(s: Shot, time: Float, radiusUnits: Float, sprites: ShotSprites) {
    val p = s.progressAt(time)
    val pos = s.posAt(time)
    val c = Offset(pos.x * size.width, pos.y * size.height)
    val r = radiusUnits * size.height
    val green = Color(0xFF76FF03)
    // שובל: ניצוצות ירוקים לאורך הדרך שכבר עבר
    for (k in 16 downTo 1) {
        val back = time - k * 0.035f
        if (back < s.born) continue
        val q = s.posAt(back)
        val o = Offset(q.x * size.width, q.y * size.height)
        val age = k / 16f
        val pr = ((back - s.born) / s.flight).coerceIn(0f, 1f)
        val rr = r * (0.18f + 0.3f * pr) * (1f - 0.5f * age)
        drawCircle(green.copy(alpha = 0.5f * (1f - age)), rr, o)
        if (k % 3 == 0) drawCircle(Color.White.copy(alpha = 0.6f * (1f - age)), rr * 0.35f, o)
    }
    drawCircle(
        Brush.radialGradient(0f to green.copy(alpha = 0.55f), 1f to Color.Transparent, center = c, radius = r * 1.9f),
        r * 1.9f, c
    )
    val frames = sprites.boulder
    if (frames.isNotEmpty()) {
        val img = frames[((time * 14f + s.id).toInt() % frames.size + frames.size) % frames.size]
        val d = r * 2.3f
        drawImage(
            image = img,
            srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
            srcSize = androidx.compose.ui.unit.IntSize(img.width, img.height),
            dstOffset = androidx.compose.ui.unit.IntOffset((c.x - d / 2f).toInt(), (c.y - d / 2f).toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(d.toInt(), d.toInt())
        )
    } else {
        // עד שיגיע ציור הסלע: סלע הג'ונגל המצויר (אבן עם גפנים), מסתובב
        val rock = sprites.get(ShotKind.Rock)?.big
        if (rock != null) {
            val d = r * 2.3f
            rotate(time * 220f + s.id * 37f, c) {
                drawImage(
                    image = rock,
                    srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    srcSize = androidx.compose.ui.unit.IntSize(rock.width, rock.height),
                    dstOffset = androidx.compose.ui.unit.IntOffset((c.x - d / 2f).toInt(), (c.y - d / 2f).toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(d.toInt(), d.toInt())
                )
            }
        } else {
            drawCircle(Color(0xFF9E9583), r, c)
            drawCircle(green, r * 0.45f, c, style = Stroke(width = r * 0.12f))
        }
    }
    // סדקים זוהרים לפי מספר הפגיעות שספג
    val cracks = s.maxHp - s.hp
    for (k in 0 until cracks) {
        val a0 = (k * 2.1f + s.id).toFloat()
        drawLine(Color.White, c, Offset(c.x + cos(a0) * r * 0.95f, c.y + sin(a0) * r * 0.95f), strokeWidth = r * 0.09f + 2f)
        drawLine(green, c, Offset(c.x + cos(a0) * r * 0.95f, c.y + sin(a0) * r * 0.95f), strokeWidth = r * 0.04f + 1f)
    }
    if (s.harmless) return
    // עוד עולה (חסין): בלי טבעת מטרה, רק זוהר. הטבעת מופיעה ברגע שאפשר לעצור אותו
    if (s.armorUntil > 0f && p < s.armorUntil) return
    val ring = r * 1.3f * (1f + 0.5f * (1f - p))
    val urgent = p > 0.7f && (time * 10f).toInt() % 2 == 0
    if (SHOW_SHOT_RING) drawCircle(if (urgent) Color(0xFFFF1744) else Color.White.copy(alpha = 0.9f), ring, c, style = Stroke(width = r * 0.08f + 3f))
}

/**
 * טיל: הציור של הטיל, להבת מנוע רכה, ועשן סמיך שנשאר במקום שבו הטיל עבר (מואר ליד הזנב, מאפיר ומתפוגג).
 * הטיל טס בקשת רחבה ונוחת בצד המסך, כך שרואים אותו מהצד כל הדרך. נסדק אחרי פגיעה אחת (סופג 2).
 */
private fun DrawScope.drawRocket(s: Shot, time: Float, radiusUnits: Float, art: ImageBitmap? = null) {
    val p = ((time - s.born) / s.flight).coerceIn(0f, 1f)
    val pos = s.posAt(time)
    val c = Offset(pos.x * size.width, pos.y * size.height)
    val r = radiusUnits * size.height
    val prev = s.posAt(time - 0.03f)
    val next = s.posAt(time + 0.03f)
    val ang = Math.toDegrees(kotlin.math.atan2((next.y - prev.y) * size.height, (next.x - prev.x) * size.width).toDouble()).toFloat()
    // מעט קיצור בסוף: הטיל בא אל השחקן
    val fore = 1f - 0.3f * (p * p)
    val w = r * 2.9f
    val rad = Math.toRadians(ang.toDouble()).toFloat()
    val back = Offset(-cos(rad), -sin(rad))
    // עשן: כל נפוחית נשארת במקום שבו הזנב היה, גדלה, עולה מעט ומתפוגגת. שוליים רכים, ואור כתום ליד המנוע
    val steps = 24
    for (k in steps downTo 1) {
        // נצמד לזמן קבוע, כדי שהנפוחיות יישארו במקומן ולא יחליקו עם הטיל
        val slot = kotlin.math.floor(time / SMOKE_STEP) - k + 1
        val at = slot * SMOKE_STEP
        if (at < s.born) continue
        val age = ((time - at) / (steps * SMOKE_STEP)).coerceIn(0f, 1f)
        val q = s.posAt(at)
        val pr = ((at - s.born) / s.flight).coerceIn(0f, 1f)
        val seed = slot * 12.9898f + s.id * 4.1f
        val j1 = sin(seed)
        val j2 = sin(seed * 1.7f + 2f)
        val rr = r * (0.3f + 0.35f * pr) * (0.75f + 1.5f * age) * (1f + 0.18f * j1)
        val o = Offset(q.x * size.width + j1 * rr * 0.35f, q.y * size.height + j2 * rr * 0.25f - age * rr * 0.5f)
        val a = 0.62f * (1f - age) * (1f - age)
        val hot = (1f - age * 5f).coerceIn(0f, 1f)
        val light = androidx.compose.ui.graphics.lerp(Color(0xFFB9B2AC), Color(0xFFFFC27A), hot)
        val dark = androidx.compose.ui.graphics.lerp(Color(0xFF6B6561), Color(0xFFE8662A), hot)
        drawCircle(
            Brush.radialGradient(
                0f to light.copy(alpha = a), 0.55f to dark.copy(alpha = a * 0.75f), 1f to dark.copy(alpha = 0f),
                center = Offset(o.x - rr * 0.22f, o.y - rr * 0.28f), radius = rr * 1.25f
            ),
            rr * 1.25f, Offset(o.x - rr * 0.22f, o.y - rr * 0.28f)
        )
    }
    val flick = 0.85f + 0.15f * sin(time * 47f + s.id) * sin(time * 31f)
    val tail = c + back * (w * fore * 0.46f)
    // אור המנוע על הסביבה
    drawCircle(Brush.radialGradient(0f to Color(0xFFFF9A3C).copy(alpha = 0.45f * flick), 1f to Color.Transparent, center = tail, radius = r * 1.5f), r * 1.5f, tail)
    rotate(ang, c) {
        val tx = c.x - w * fore * 0.44f
        val fl = r * (1.25f + 0.35f * p) * flick
        for ((len, th, col) in listOf(Triple(1f, 0.34f, Color(0xFFFF5A1F)), Triple(0.72f, 0.24f, Color(0xFFFFB02E)), Triple(0.42f, 0.14f, Color(0xFFFFF6CF)))) {
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(tx + r * 0.1f, c.y - r * th)
                quadraticBezierTo(tx - fl * len * 0.5f, c.y - r * th * 0.95f, tx - fl * len, c.y)
                quadraticBezierTo(tx - fl * len * 0.5f, c.y + r * th * 0.95f, tx + r * 0.1f, c.y + r * th)
                close()
            }
            drawPath(path, Brush.horizontalGradient(0f to col.copy(alpha = 0f), 0.55f to col.copy(alpha = 0.85f), 1f to col, startX = tx - fl * len, endX = tx + r * 0.1f))
        }
        if (art != null) {
            val h = w * art.height / art.width
            val dw = w * fore
            // צל רך מתחת לטיל, להפרדה מהרקע
            drawOval(
                Brush.radialGradient(0f to Color.Black.copy(alpha = 0.3f), 1f to Color.Transparent, center = Offset(c.x, c.y + h * 0.2f), radius = dw * 0.55f),
                topLeft = Offset(c.x - dw * 0.55f, c.y - h * 0.35f), size = androidx.compose.ui.geometry.Size(dw * 1.1f, h * 1.15f)
            )
            drawImage(
                image = art,
                srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                srcSize = androidx.compose.ui.unit.IntSize(art.width, art.height),
                dstOffset = androidx.compose.ui.unit.IntOffset((c.x - dw * 0.5f).toInt(), (c.y - h / 2f).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(dw.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
            )
        } else {
            drawRoundRect(Color(0xFF90A4AE), topLeft = Offset(c.x - w * 0.4f, c.y - r * 0.3f), size = androidx.compose.ui.geometry.Size(w * 0.8f, r * 0.6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.3f))
        }
    }
    if (s.hp < s.maxHp) drawCrack(c, r * 0.8f)
    if (s.harmless) drawCircle(Color(0x667F8A93), r * 1.2f, c)
}

private const val SMOKE_STEP = 0.034f

/** הקליע המצויר של המפלצת עצמה (ארגז, גריז, בורג, מטבעות...): השובל בציור פונה אל היורה, או סיבוב, או נדנוד */
private fun DrawScope.drawOwnShot(s: Shot, own: OwnShot, c: Offset, r: Float, p: Float, time: Float) {
    // הצד הארוך מוגבל, כדי שקליע מוארך (חבית, חץ) לא יהיה גדול מהמפלצת
    val k = minOf(r * 2.15f / own.dia, r * 2.75f / maxOf(own.image.width, own.image.height))
    val pulse = 0.85f + 0.15f * sin(time * 9f + s.id)
    fun at(t: Float): Offset { val q = s.posAt(t); return Offset(q.x * size.width, q.y * size.height) }
    // הכיוון שממנו הקליע בא, על המסך
    val before = at(time - 0.05f)
    val after = at(time + 0.02f)
    val bx = before.x - after.x
    val by = before.y - after.y
    val backDeg = if (abs(bx) + abs(by) < 0.5f) -90f else Math.toDegrees(kotlin.math.atan2(by, bx).toDouble()).toFloat()
    val turn = when (own.trailDeg) {
        OwnShot.SPIN -> time * 190f * (if (s.id % 2 == 0) 1f else -1f) + s.id * 40f
        OwnShot.UP -> 9f * sin(time * 5f + s.id)
        else -> backDeg - own.trailDeg
    }
    fun put(at: Offset, scale: Float, alpha: Float) {
        val w = (own.image.width * k * scale).toInt().coerceAtLeast(1)
        val h = (own.image.height * k * scale).toInt().coerceAtLeast(1)
        rotate(turn, at) {
            drawImage(
                own.image,
                srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                srcSize = androidx.compose.ui.unit.IntSize(own.image.width, own.image.height),
                dstOffset = androidx.compose.ui.unit.IntOffset((at.x - own.cx * k * scale).toInt(), (at.y - own.cy * k * scale).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(w, h), alpha = alpha,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
            )
        }
    }
    // הילה בצבע הקליע, וצל רך להפרדה מהרקע
    drawCircle(Brush.radialGradient(0f to own.color.copy(alpha = 0.42f * pulse), 1f to Color.Transparent, center = c, radius = r * 1.9f), r * 1.9f, c)
    drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.3f), 0.7f to Color.Black.copy(alpha = 0.18f), 1f to Color.Transparent, center = c + Offset(r * 0.1f, r * 0.16f), radius = r * 1.15f), r * 1.15f, c + Offset(r * 0.1f, r * 0.16f))
    // טשטוש תנועה: שני עותקים דהויים מאחור
    for (g in 2 downTo 1) if (time - g * 0.035f > s.born) put(at(time - g * 0.035f), 1f - 0.1f * g, 0.2f / g)
    put(c, 1f, 1f)
    if (s.hp < s.maxHp) drawCrack(c, r)
    if (s.harmless) drawCircle(Color(0x667F8A93), r * 1.15f, c)
}

/**
 * קליע מציור: מרחוק הגרסה הקטנה והפשוטה, ובהתקרבות הגרסה המפותחת (מתמזגות באמצע הדרך).
 * סביבו זוהר בצבע הסוג, ושובל קצר שנמשך אחריו. קליעים כבדים מסתובבים לאט.
 */
private fun DrawScope.drawShotSprite(s: Shot, pair: ShotPair, base: Offset, r: Float, p: Float, time: Float) {
    val color = pair.glow
    val pulse = 0.85f + 0.15f * sin(time * 9f + s.id)
    val diameter = r * 2.3f
    // תנועה בציור בלבד (המיקום הלוגי נשאר, כדי שהקשה על הקליע תמשיך לעבוד): הסטייה קטנה מרדיוס הקליע.
    // סלע: מסתובב במעגל קטן. כדור הקסם: ספירלה שנפתחת. האש: ריצוד צדדי. השאר ישרים.
    val off = when (s.kind) {
        ShotKind.Rock -> {
            val ang = time * 4.5f + s.id
            Offset(cos(ang), sin(ang)) * (r * 0.4f * (0.35f + 0.65f * p))
        }
        ShotKind.Orb -> {
            val ang = p * 13f + s.id
            Offset(cos(ang), sin(ang)) * (r * (0.1f + 0.45f * p))
        }
        ShotKind.Fire -> Offset(sin(p * 18f + s.id) * r * 0.2f, 0f)
        else -> Offset.Zero
    }
    val center = base + off
    // כדור סליים של החילזון: פריימים שגדלים ושובל מהצד שממנו הגיע, הכול בקוד
    val growSprite = pair.grow
    if (s.kind == ShotKind.Gas && growSprite != null) {
        drawSlimeFlight(s, growSprite, center, diameter, p, time)
        if (s.hp < s.maxHp) {
            drawCrack(center, r)
        }
        return
    }
    // פצצת הבלון: בלון מים/צבע בצבע העולם, מתנדנד ומתקרב (במקום הבלונים הקטנים)
    if (s.kind == ShotKind.Bomb) {
        drawWaterBalloon(center, diameter, p, time + s.id, BalloonShot.color)
        if (s.hp < s.maxHp) {
            drawCrack(center, r)
        }
        if (s.harmless) drawCircle(Color(0x667F8A93), r * 1.15f, center)
        return
    }
    // קוץ הקיפוד: קריסטל מסתובב עם הילה ושובל בקוד. טבעת האזהרה נשארת (רמז לשחקן)
    if (s.kind == ShotKind.Spike && growSprite != null) {
        drawSlimeFlight(s, growSprite, center, diameter, p, time, slime = false)
        if (s.harmless) drawCircle(Color(0x667F8A93), r * 1.15f, center)
        val ring = r * 1.15f * (1f + 0.5f * (1f - p))
        val urgentSpike = p > 0.7f && (time * 10f).toInt() % 2 == 0
        if (SHOW_SHOT_RING) drawCircle(
            color = if (urgentSpike) Color(0xFFFF1744) else Color.White.copy(alpha = 0.9f),
            radius = ring,
            center = center,
            style = Stroke(width = diameter * 0.07f + 3f)
        )
        return
    }
    // היורה בצד המסך: שובל זוהר מהצד שממנו הגיע. יורה מהחזית (באמצע): רק הילה וטבעת מסביב.
    val side = ((s.x - 0.5f) * 2f).coerceIn(-1f, 1f)
    // כדור האנרגיה תמיד עם שובל שמצביע בחזרה אל המפלצת (גם כשהיא באמצע המסך), כמו בסטוריבורד
    val useSide = pair.side != null && (abs(side) > 0.2f || s.kind == ShotKind.Orb)
    if (!useSide && abs(side) > 0.2f) {
        val dir = if (side < 0f) -1f else 1f
        val len = diameter * (0.9f + 1.1f * abs(side)) * (0.5f + 0.5f * p)
        val tail = Offset(center.x + dir * len, center.y - r * 0.15f * p)
        // כמה שכבות ברוחב יורד: שוליים רכים במקום מלבן חד
        for ((wide, strong) in listOf(1.5f to 0.1f, 1.15f to 0.14f, 0.8f to 0.18f, 0.45f to 0.22f)) drawLine(
            brush = Brush.linearGradient(
                colors = listOf(color.copy(alpha = strong), color.copy(alpha = 0f)),
                start = center, end = tail
            ),
            start = center, end = tail,
            strokeWidth = r * wide,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    } else if (!useSide) {
        drawCircle(
            color = color.copy(alpha = 0.4f * pulse),
            radius = diameter * (0.62f + 0.06f * pulse),
            center = center,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.14f + 1.5f)
        )
    }
    // צל רך מתחת: מפריד את הקליע מרקע עמוס בתמונה
    // (כדור האנרגיה בלי צל כהה: הוא מקור אור, והצל גורם לו להיראות כמו תמונה שמתקרבת)
    if (s.kind != ShotKind.Orb && !((s.kind == ShotKind.Rock || s.kind == ShotKind.Bomb || s.kind == ShotKind.Fire) && pair.flight != null)) drawCircle(Color.Black.copy(alpha = 0.28f), diameter * 0.46f, Offset(center.x + r * 0.08f, center.y + r * 0.12f))
    // זוהר בצבע הציור עצמו, מצומצם כדי לא ליצור כתם
    // (כדור האנרגיה עם ציור טיסה מצייר זוהר משלו, והזוהר הכללי נראה כעיגול אפור על הכדור כשהוא גדל)
    if (!((s.kind == ShotKind.Orb || s.kind == ShotKind.Rock || s.kind == ShotKind.Bomb || s.kind == ShotKind.Fire) && pair.flight != null)) drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.38f * pulse), color.copy(alpha = 0f)),
            center = center,
            radius = r * 1.9f
        ),
        radius = r * 1.9f,
        center = center
    )
    val spin = when (s.kind) {
        ShotKind.Rock, ShotKind.Bomb, ShotKind.Spike -> time * 24f + s.id * 37f
        else -> 0f
    }
    val mix = ((p - 0.42f) / 0.16f).coerceIn(0f, 1f)
    val fl = pair.flight
    if (s.kind == ShotKind.Orb && fl != null) {
        drawOrbFlight(s, fl, center, diameter, p, time)
        if (s.hp < s.maxHp) {
            drawCrack(center, r)
        }
        return
    }
    // סלע בוער של הענק: שובל להבות מצויר בתמונה (כמו כדור התמנון), הילה כתומה. טבעת האזהרה נשארת (רמז לשחקן)
    if ((s.kind == ShotKind.Rock || s.kind == ShotKind.Bomb || s.kind == ShotKind.Fire) && fl != null) {
        drawOrbFlight(s, fl, center, diameter, p, time, fire = true)
        if (s.hp < s.maxHp) {
            drawCrack(center, r)
        }
        if (s.harmless) drawCircle(Color(0x667F8A93), r * 1.15f, center)
        val ringRock = r * 1.15f * (1f + 0.5f * (1f - p))
        val urgentRock = p > 0.7f && (time * 10f).toInt() % 2 == 0
        if (SHOW_SHOT_RING) drawCircle(
            color = if (urgentRock) Color(0xFFFF1744) else Color.White.copy(alpha = 0.9f),
            radius = ringRock,
            center = center,
            style = Stroke(width = diameter * 0.07f + 3f)
        )
        return
    }
    if (useSide && pair.side != null) {
        // ירייה מהצד: התמונה עם השובל האלכסוני, הפוכה כשהיורה בצד שמאל. בלי סיבוב.
        val sp = pair.side
        val k = diameter / sp.dia
        val w = (sp.image.width * k).toInt().coerceAtLeast(1)
        val h = (sp.image.height * k).toInt().coerceAtLeast(1)
        val orbTrail = s.kind == ShotKind.Orb
        val flip = if (orbTrail || side >= 0f) 1f else -1f
        // השובל מצביע אחורה, לכיוון שממנו הגיע הקליע בפועל (לפי קו הטיסה על המסך)
        val backX = (s.x - Shot.targetX - s.dx) * size.width
        val backY = (s.y - Shot.targetY) * size.height
        val wanted = Math.toDegrees(kotlin.math.atan2(backY, backX).toDouble()).toFloat()
        val native = if (flip < 0f) 180f - sp.trailDeg else sp.trailDeg
        var turn = wanted - native
        while (turn > 180f) turn -= 360f
        while (turn < -180f) turn += 360f
        // שאר הקליעים: הטיה מוגבלת סביב כיוון הציור. כדור האנרגיה: השובל מסתובב לגמרי אל המפלצת
        if (orbTrail) turn = wanted - sp.trailDeg else turn = turn.coerceIn(-60f, 60f)
        rotate(turn, center) {
            withTransform({ scale(flip, 1f, center) }) {
                drawImage(
                    sp.image,
                    dstOffset = androidx.compose.ui.unit.IntOffset((center.x - sp.cx * k).toInt(), (center.y - sp.cy * k).toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(w, h)
                )
            }
        }
        if (s.kind == ShotKind.Orb) {
            // השובל מצויר בלי הכדור; הכדור עצמו מצויר מעליו ומסתובב
            rotate(spin, center) { drawSprite(pair.big, center, diameter * 1.02f, 1f) }
        }
        if (s.hp < s.maxHp) {
            drawCrack(center, r)
        }
        return
    }
    rotate(spin, center) {
        drawSprite(pair.small, center, diameter, 1f - mix)
        drawSprite(pair.big, center, diameter, mix)
        // סדק (פגיעה ראשונה בקליע בעל שני חיים)
        if (s.hp < s.maxHp) {
            drawCrack(center, r)
        }
    }
}

private fun DrawScope.drawSprite(image: androidx.compose.ui.graphics.ImageBitmap?, center: Offset, diameter: Float, alpha: Float) {
    if (image == null || alpha <= 0.01f || diameter < 1f) return
    val k = diameter / maxOf(image.width, image.height)
    val w = (image.width * k).toInt().coerceAtLeast(1)
    val h = (image.height * k).toInt().coerceAtLeast(1)
    drawImage(
        image,
        dstOffset = androidx.compose.ui.unit.IntOffset((center.x - w / 2f).toInt(), (center.y - h / 2f).toInt()),
        dstSize = androidx.compose.ui.unit.IntSize(w, h),
        alpha = alpha
    )
}


/**
 * כדור האנרגיה בטיסה: פריים לפי התקדמות הטיסה (מעבר חלק בין שניים), שובל שמצביע בחזרה אל המפלצת ומתעקל כשהיא בצד,
 * וזוהר מוסף (additive) סביב הכדור ולאורך השובל, כדי שייראה כמו מקור אור ולא כמו תמונה שמתקרבת.
 * בציור המקורי הכדור משמאל והשובל לימין; הכדור נשאר ישר והשובל מכופף פלח אחר פלח לאורך עקום.
 */
private fun DrawScope.drawOrbFlight(s: Shot, fl: FlightSprite, center: Offset, diameter: Float, p: Float, time: Float, fire: Boolean = false) {
    val k = diameter / fl.dia
    val cellW = fl.image.width / fl.frames
    val cellH = fl.image.height
    val pos = (p * (fl.frames - 1)).coerceIn(0f, (fl.frames - 1).toFloat())
    val lo = pos.toInt().coerceAtMost(fl.frames - 1)
    val hi = (lo + 1).coerceAtMost(fl.frames - 1)
    val t = pos - lo
    val backX = (s.x - Shot.targetX - s.dx) * size.width
    val backY = (s.y - Shot.targetY) * size.height
    val ang = kotlin.math.atan2(backY, backX)
    val dx = cos(ang)
    val dy = sin(ang)
    val side = ((s.x - 0.5f) * 2f).coerceIn(-1f, 1f)
    // ההטיה של העקום: רק כשהמפלצת בצד, והשובל מתעקל לכיוון מרכז המסך
    var nx = -dy
    var ny = dx
    if (nx * side > 0f) { nx = -nx; ny = -ny }
    val trailLen = (cellW - fl.cx) * k
    val bendFactor = ((abs(side) - 0.15f) / 0.5f).coerceIn(0f, 1f)
    val bend = 0.32f * trailLen * bendFactor
    val pulse = 0.85f + 0.15f * sin(time * 11f + s.id)
    // כמה הקליע כבר עבר מנקודת היציאה: השובל לא נמתח מאחורי נקודת היציאה (אחרת נראה שהקליע מגיע מעל הדמות)
    val traveled = kotlin.math.hypot(center.x - s.x * size.width, center.y - s.y * size.height)

    fun pathPoint(dist: Float): Offset {
        val u = if (trailLen > 0f) dist / trailLen else 0f
        return Offset(center.x + dx * dist + nx * bend * u * u, center.y + dy * dist + ny * bend * u * u)
    }

    // זוהר מוסף סביב הכדור ולאורך השובל
    val glowR = diameter * 1.15f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.5f * pulse), Color(if (fire) 0xFFFFB040 else 0xFFD060FF).copy(alpha = 0.32f * pulse), Color(if (fire) 0xFFFF5A10 else 0xFF7020FF).copy(alpha = 0.1f * pulse), Color.Transparent),
            center = center,
            radius = glowR
        ),
        radius = glowR,
        center = center,
        blendMode = androidx.compose.ui.graphics.BlendMode.Plus
    )
    for ((i, f) in floatArrayOf(0.5f, 0.95f, 1.45f).withIndex()) {
        if (diameter * f > traveled) continue
        val c = pathPoint(diameter * f)
        val rr = diameter * (0.55f - 0.12f * i)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(if (fire) 0xFFFF8A30 else 0xFFB050FF).copy(alpha = (0.28f - 0.07f * i) * pulse), Color.Transparent),
                center = c,
                radius = rr
            ),
            radius = rr,
            center = c,
            blendMode = androidx.compose.ui.graphics.BlendMode.Plus
        )
    }

    val frames = if (lo == hi) listOf(lo to 1f) else listOf(lo to 1f - t, hi to t)
    // השובל: פלחים צרים מכופפים לאורך העקום
    val startX = fl.cx + fl.dia * 0.45f
    val sliceW = 8
    for ((frame, a) in frames) {
        if (a <= 0.01f) continue
        var x = startX.toInt()
        while (x < cellW) {
            val w = minOf(sliceW + 1, cellW - x)
            val dist = (x + sliceW / 2f - fl.cx) * k
            // רק עד נקודת היציאה, עם דעיכה בקצה
            val fade = ((traveled - dist) / (diameter * 0.6f)).coerceIn(0f, 1f)
            if (fade <= 0.01f) { x += sliceW; continue }
            val pt = pathPoint(dist)
            val u = if (trailLen > 0f) dist / trailLen else 0f
            val tx = dx + nx * bend * 2f * u / trailLen
            val ty = dy + ny * bend * 2f * u / trailLen
            val deg = Math.toDegrees(kotlin.math.atan2(ty, tx).toDouble()).toFloat()
            val dstW = (w * k).toInt().coerceAtLeast(1)
            withTransform({ rotate(deg, pt) }) {
                drawImage(
                    fl.image,
                    srcOffset = androidx.compose.ui.unit.IntOffset(frame * cellW + x, 0),
                    srcSize = androidx.compose.ui.unit.IntSize(w, cellH),
                    dstOffset = androidx.compose.ui.unit.IntOffset((pt.x - sliceW * k / 2f).toInt(), (pt.y - fl.cy * k).toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(dstW, (cellH * k).toInt().coerceAtLeast(1)),
                    alpha = a * fade * 0.72f
                )
            }
            x += sliceW
        }
    }
    // הכדור עצמו (וההתחלה של השובל מאחוריו): ישר, מעל הפלחים
    val headW = (startX + sliceW).toInt().coerceAtMost(cellW)
    rotate(Math.toDegrees(ang.toDouble()).toFloat(), center) {
        for ((frame, a) in frames) {
            if (a <= 0.01f) continue
            drawImage(
                fl.image,
                srcOffset = androidx.compose.ui.unit.IntOffset(frame * cellW, 0),
                srcSize = androidx.compose.ui.unit.IntSize(headW, cellH),
                dstOffset = androidx.compose.ui.unit.IntOffset((center.x - fl.cx * k).toInt(), (center.y - fl.cy * k).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize((headW * k).toInt().coerceAtLeast(1), (cellH * k).toInt().coerceAtLeast(1)),
                alpha = a
            )
        }
    }
}


/**
 * כדור הסליים בטיסה: פריים לפי התקדמות הטיסה (מעבר חלק בין שניים) וריטוט קל של הגוף,
 * ושובל בקוד: עותקים דועכים של הכדור לכיוון המפלצת, וטיפות שנופלות מעט למטה.
 */
private fun DrawScope.drawSlimeFlight(s: Shot, fl: FlightSprite, center: Offset, diameter: Float, p: Float, time: Float, slime: Boolean = true) {
    val k = diameter / fl.dia
    val cell = fl.image.width / fl.frames
    // סליים: הפריימים לפי התקדמות הטיסה (הכדור גדל). קוץ: סיבוב בלולאה לפי הזמן
    val pos = if (slime) (p * (fl.frames - 1)).coerceIn(0f, (fl.frames - 1).toFloat())
    else ((time * 11f + s.id * 1.7f) % fl.frames + fl.frames) % fl.frames
    val lo = pos.toInt().coerceAtMost(fl.frames - 1)
    val hi = if (slime) (lo + 1).coerceAtMost(fl.frames - 1) else (lo + 1) % fl.frames
    val t = pos - lo
    val backX = (s.x - Shot.targetX - s.dx) * size.width
    val backY = (s.y - Shot.targetY) * size.height
    val ang = kotlin.math.atan2(backY, backX)
    val dx = cos(ang)
    val dy = sin(ang)
    val traveled = kotlin.math.hypot(center.x - s.x * size.width, center.y - s.y * size.height)
    val wob = sin(time * 13f + s.id * 1.7f)

    fun frame(frameIndex: Int, c: Offset, scale: Float, alpha: Float, wobble: Float) {
        if (alpha <= 0.01f) return
        val w = (cell * k * scale).coerceAtLeast(1f)
        val h = (fl.image.height * k * scale).coerceAtLeast(1f)
        withTransform({
            if (slime) scale(1f + 0.06f * wobble, 1f - 0.06f * wobble, c)
            else rotate(7f * wobble, c)
        }) {
            drawImage(
                fl.image,
                srcOffset = androidx.compose.ui.unit.IntOffset(frameIndex * cell, 0),
                srcSize = androidx.compose.ui.unit.IntSize(cell, fl.image.height),
                dstOffset = androidx.compose.ui.unit.IntOffset((c.x - fl.cx * k * scale).toInt(), (c.y - fl.cy * k * scale).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()),
                alpha = alpha
            )
        }
    }

    // שובל: עותקים דועכים של הכדור, ולצידם טיפות שנופלות
    val step = diameter * 0.42f
    for (i in 5 downTo 1) {
        val dist = step * i
        if (dist > traveled) continue
        val fade = ((traveled - dist) / (diameter * 0.5f)).coerceIn(0f, 1f)
        val c = Offset(center.x + dx * dist, center.y + dy * dist + dist * 0.06f)
        frame(lo, c, 1f - 0.11f * i, 0.34f * (1f - i / 6f) * fade, sin(time * 13f - i * 0.9f + s.id))
    }
    if (!slime) {
        // הילה ורודה סביב הקוץ
        drawCircle(Color(0xFFFF4DFF).copy(alpha = 0.10f), diameter * 0.75f, center)
        drawCircle(Color(0xFFFF9BFF).copy(alpha = 0.16f), diameter * 0.45f, center)
    }
    val green = Color(0xFF9CFF3A)
    for (i in 0 until (if (slime) 4 else 0)) {
        val dist = diameter * (0.55f + 0.5f * i + 0.12f * sin(time * 7f + i * 2f + s.id))
        if (dist > traveled) continue
        val fade = ((traveled - dist) / (diameter * 0.4f)).coerceIn(0f, 1f)
        val off = diameter * 0.12f * (if (i % 2 == 0) 1f else -1f)
        val c = Offset(center.x + dx * dist - dy * off, center.y + dy * dist + dx * off + dist * (0.10f + 0.04f * i))
        val rr = diameter * (0.07f - 0.011f * i)
        drawCircle(green.copy(alpha = 0.7f * fade * (1f - i * 0.18f)), rr, c)
        drawCircle(Color.White.copy(alpha = 0.55f * fade * (1f - i * 0.18f)), rr * 0.35f, Offset(c.x - rr * 0.3f, c.y - rr * 0.35f))
    }
    // הכדור עצמו
    if (lo == hi) frame(lo, center, 1f, 1f, wob) else {
        frame(lo, center, 1f, 1f - t, wob)
        frame(hi, center, 1f, t, wob)
    }
}


/** צבע בלון המים לפי העולם (נקבע במסך המשחק): שלג בקרח, רעל ירוק, ניאון בסייבר... */
object BalloonShot {
    @Volatile var color: Color = Color(0xFF2FA8FF)

    /** הציור של בלון המים בעולם הזה (shot_wballoon_<עולם>, מ-ChatGPT). null = מצויר בקוד */
    @Volatile var image: ImageBitmap? = null

    fun load(context: android.content.Context, worldKey: String?) {
        val res = context.resources
        val id = res.getIdentifier("shot_wballoon_${worldKey ?: "classic"}", "drawable", context.packageName)
            .takeIf { it != 0 } ?: res.getIdentifier("shot_wballoon_classic", "drawable", context.packageName)
        image = if (id == 0) null else runCatching {
            val o = android.graphics.BitmapFactory.Options().apply { inScaled = false }
            android.graphics.BitmapFactory.decodeResource(res, id, o)?.also { it.density = android.graphics.Bitmap.DENSITY_NONE }?.asImageBitmap()
        }.getOrNull()
    }

    fun forWorld(worldKey: String?): Color = when (worldKey) {
        "tundra" -> Color(0xFFBFEFFF)
        "toxic" -> Color(0xFF9CFF2E)
        "jungle", "forest" -> Color(0xFF3DDC5A)
        "cyber" -> Color(0xFFFF3FD8)
        "volcano" -> Color(0xFFFF6A1A)
        "candy" -> Color(0xFFFF6FB5)
        "haunted" -> Color(0xFFA45CFF)
        "underwater" -> Color(0xFF2FE0D0)
        "space" -> Color(0xFF8A7CFF)
        "military" -> Color(0xFF9DB84A)
        "industrial" -> Color(0xFFFFB020)
        else -> Color(0xFF2FA8FF)
    }
}

/** בלון מים מבריק: גוף אליפטי שמתנדנד ונמתח, קשר קטן מאחור, ברק לבן וטיפות שנוזלות */
private fun DrawScope.drawWaterBalloon(center: Offset, diameter: Float, p: Float, time: Float, color: Color) {
    val wob = sin(time * 9f)
    val art = BalloonShot.image
    if (art != null) {
        // הציור כולל את הקשר והטיפות סביב הבלון: גדול מהקוטר כדי שהבלון עצמו יהיה באותו גודל כמו קודם
        val size = diameter * 1.35f
        val sx = 1f + 0.07f * wob
        val sy = 1f - 0.07f * wob
        withTransform({
            rotate(sin(time * 3.1f) * 10f, center)
            scale(sx, sy, center)
        }) {
            drawImage(
                art,
                dstOffset = androidx.compose.ui.unit.IntOffset((center.x - size / 2f).toInt(), (center.y - size / 2f).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(size.toInt().coerceAtLeast(1), size.toInt().coerceAtLeast(1)),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
            )
        }
        return
    }
    val w = diameter * (1f + 0.06f * wob)
    val h = diameter * (1.1f - 0.06f * wob)
    val tl = Offset(center.x - w / 2f, center.y - h / 2f)
    val dark = Color(color.red * 0.45f, color.green * 0.45f, color.blue * 0.55f, 1f)
    // צל רך
    drawOval(Color.Black.copy(alpha = 0.22f), Offset(tl.x + w * 0.06f, tl.y + h * 0.1f), androidx.compose.ui.geometry.Size(w, h))
    // הקשר
    val knot = Offset(center.x + w * 0.05f, center.y + h * 0.5f)
    drawCircle(dark, diameter * 0.09f, knot)
    // הגוף
    drawOval(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.95f), color, dark),
            center = Offset(center.x - w * 0.18f, center.y - h * 0.2f), radius = maxOf(w, h) * 0.75f
        ),
        tl, androidx.compose.ui.geometry.Size(w, h)
    )
    drawOval(dark.copy(alpha = 0.8f), tl, androidx.compose.ui.geometry.Size(w, h), style = Stroke(width = diameter * 0.04f + 1f))
    // ברק
    drawOval(Color.White.copy(alpha = 0.85f), Offset(center.x - w * 0.3f, center.y - h * 0.34f), androidx.compose.ui.geometry.Size(w * 0.2f, h * 0.13f))
    // טיפות קטנות שנוזלות מהבלון כשהוא מתקרב
    for (i in 0 until 3) {
        val k = ((time * 1.6f + i / 3f) % 1f)
        drawCircle(color.copy(alpha = (1f - k) * 0.85f * p), diameter * 0.05f, Offset(knot.x + (i - 1) * diameter * 0.08f, knot.y + diameter * (0.08f + 0.35f * k)))
    }
}
