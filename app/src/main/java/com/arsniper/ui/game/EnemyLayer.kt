package com.arsniper.ui.game

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.arsniper.game.engine.Accessories
import com.arsniper.game.engine.AccessoryKind
import com.arsniper.game.engine.AccessoryTarget
import com.arsniper.game.engine.ArenaDirector
import com.arsniper.game.engine.BossEntrance
import com.arsniper.game.engine.Hover
import com.arsniper.game.engine.WeakZones
import com.arsniper.game.engine.ZoneTarget
import com.arsniper.game.engine.Occlusion
import com.arsniper.game.engine.SceneContext
import com.arsniper.game.engine.WINDOW_HIDE_OFFSET
import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.model.EnemyState
import com.arsniper.game.model.Vec2
import com.arsniper.game.spots.HidingSpot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** משך אנימציית הפגיעה (שניות): המפלצת נופלת עם כוכבים, ואז נעלמת בענן */
private const val DEATH_SECONDS = 0.7f

/** מוות הבוס ארוך יותר: נופל, שוכב ומתפוצץ */
private const val BOSS_DEATH_SECONDS = 2.2f

private fun deathSeconds(enemy: Enemy): Float = if (enemy.id == ArenaDirector.BOSS_ID) BOSS_DEATH_SECONDS else DEATH_SECONDS

/** משך הבהוב האדום והרעידה אחרי פגיעה שלא הורגת (שניות) */
private const val HURT_SECONDS = 0.35f

/** מפלצת הבלונים: הפגיעה (בלון שנשמט, נפילה לקרקע) ארוכה יותר, כדי שהאנימציה תראה */
private fun hurtSecondsFor(enemy: Enemy): Float = if (Hover.isBalloonMonster(enemy)) 0.7f else HURT_SECONDS

/** הגיליון לפי מצב הבלונים של מפלצת הבלונים (מתה: תמיד המצב הנופל, שבו אנימציית המוות) */
private fun MonsterSprites.sheetFor(enemy: Enemy, dead: Boolean): MonsterSheet {
    val base = forEnemy(enemy.id)
    if (base.balloonStates.isEmpty() || !Hover.isBalloonMonster(enemy)) return base
    return base.balloonStates[if (dead) 0 else Hover.balloons(enemy)] ?: base
}

/** מאיזה חלק גלוי של מציץ מתחילים להציג לו מד חיים (0..1) */
private const val PEEK_BAR_EXPOSURE = 0.15f

/** גובה דמות אדם ביחידות רדיוס (ראש עד רגליים), כמו במנוע */
private const val FIGURE_HEIGHT_RADII = 2.2f

/** הגדלה כללית של המפלצות ביחס לגודל "אדם" באותו מקום */
private const val MONSTER_SCALE = 1.1f

/** הרוחב המקסימלי של מפלצת (הפריים הרחב ביותר שלה) ביחידות רדיוס */
private const val MAX_WIDTH_RADII = 3.0f

/** כמה פריימי הליכה מתחלפים בכל מחזור של phase (2π) */
private const val FRAMES_PER_CYCLE = 6f

/** ההקטנה המרבית של מפלצת שעולה מאחורי עצם צר ממנה */
private const val RISE_FIT_MIN = 0.72f

/** כמה מותר לציור לבלוט מעבר לצד העצם (1 = בדיוק עד הקצה) */
private const val RISE_FIT_SLACK = 1.04f

/** ההקטנה שחושבה למפלצת במחבוא מסוים (spotId, peek, radius: לזהות שעברה למחבוא אחר) */
private class RiseFit(val spotId: Int, val peek: Vec2, val radius: Float, val fit: Float)

private class Dying(val since: Double, val enemy: Enemy)

private class DrawItem(val enemy: Enemy, val dead: Boolean, val progress: Float)

/**
 * ציור האויבים: מפלצות מצוירות (ספרייטים), ואם הקבצים לא קיימים בפרויקט: דמות אדם פשוטה.
 * מציץ: החלק שנמצא "בתוך" העצם נחתך, כך שנראה שהוא מאחורי העצם.
 * מפלצת שיוצאת מאחורי עצם וממשיכה ללכת: מצוירת שלמה (בלי חיתוך), כדי שתמיד תהיה גלויה במלואה.
 * חלון: הדמות נחתכת באדן החלון.
 * פגיעה: המפלצת מוצגת בתנוחת פגיעה עם כוכבים ונעלמת בענן.
 */
@Composable
fun EnemyLayer(
    enemies: List<Enemy>,
    scene: SceneContext?,
    modifier: Modifier = Modifier,
    /** מפתח גיליון מפלצות של הארנה (למשל "tundra"); null או גיליון חסר = הגיליון הרגיל */
    monsterSet: String? = null
) {
    val context = LocalContext.current
    val spritesAvailable = remember { MonsterSprites.isAvailable(context) }
    val spritesState = produceState<MonsterSprites?>(null, context, monsterSet) {
        if (spritesAvailable) {
            value = withContext(Dispatchers.Default) { MonsterSprites.load(context, monsterSet) }
        }
    }
    val sprites = spritesState.value
    // ציורי הפורטל של כניסת הבוס (מערבולת, ערפל, אבנים); רק בעולם שהבוס שלו נכנס מפורטל
    val portalArt = remember(BossEntrance.portal) { if (BossEntrance.portal) BossPortalArt.load(context) else null }

    val maskCache = remember(scene) { HashMap<Int, ImageBitmap>() }
    // מסכות "רק החלק הקרוב": לכל עצם ולכל עומק רגליים (מעוגל) מסכה משלו. LRU קטן כדי לא לבנות בכל פריים
    val depthMaskCache = remember(scene) {
        object : LinkedHashMap<Long, ImageBitmap>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImageBitmap>?): Boolean = size > 64
        }
    }
    // אויבים שנפגעו: זמן הפגיעה והמצב שלהם, כדי שאנימציית הפגיעה תסתיים גם אם הם כבר הוסרו מהרשימה
    val dying = remember(scene) { HashMap<Int, Dying>() }
    val finished = remember(scene) { HashSet<Int>() }
    // ההקטנה של כל מפלצת שעולה מאחורי עצם: מחושבת פעם אחת לכל מחבוא, כדי שהגודל לא יקפוץ בין פריימים
    val riseFits = remember(scene, sprites) { HashMap<Int, RiseFit>() }

    Canvas(modifier = modifier.fillMaxSize()) {
        // האביזרים נרשמים מחדש בכל ציור, כדי שהפגיעה תתאים למה שרואים עכשיו
        AccessoryRegistry.clear()
        ZoneRegistry.clear()
        BodyRegistry.clear()

        // הספרייטים עוד נטענים: לא מציירים כלום (כדי לא להבהב דמות אדם לרגע)
        if (spritesAvailable && sprites == null) return@Canvas

        val nowS = System.nanoTime() / 1e9
        val anim = ((nowS - com.arsniper.game.engine.WorldClock.lag) % 1000.0).toFloat()

        for (e in enemies) {
            if (!e.isAlive && !finished.contains(e.id) && !dying.containsKey(e.id)) {
                dying[e.id] = Dying(nowS, e)
            }
        }
        val iterator = dying.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowS - entry.value.since > deathSeconds(entry.value.enemy)) {
                finished.add(entry.key)
                iterator.remove()
            }
        }

        val items = ArrayList<DrawItem>()
        for (e in enemies) {
            if (e.isAlive) items.add(DrawItem(e, false, 0f))
        }
        if (sprites != null) {
            for ((_, d) in dying) {
                items.add(DrawItem(d.enemy, true, ((nowS - d.since) / deathSeconds(d.enemy)).toFloat().coerceIn(0f, 1f)))
            }
        }
        // מהרחוק לקרוב: הדמות שרגליה נמוכות יותר במסך (קרובה יותר) מצוירת אחרונה, מעל האחרות
        // הבוס תמיד מצויר ראשון (מאחור): מפלצת רגילה שעומדת מאחוריו לא נעלמת מאחוריו ואפשר לראות ולפגוע בה
        items.sortBy { if (it.enemy.id == ArenaDirector.BOSS_ID) -1f else depthKey(it.enemy) }

        for (item in items) {
            val enemy = item.enemy
            val isPeeker = enemy.kind == EnemyKind.Peek || enemy.kind == EnemyKind.Window
            if (!item.dead) {
                if (isPeeker && enemy.exposure < 0.02f) continue
                // דמות הולכת שמחכה מוסתרת מאחורי עצם: לא מציירים כלל
                if (enemy.kind == EnemyKind.Open && enemy.spot != null && enemy.state == EnemyState.Idle) continue
            }

            val spot = enemy.spot
            // עולה מאחורי עצם נמוך שצר מהציור שלו: מוקטן סביב הקצה העליון של העצם, כדי שהצדדים לא יבלטו וייחתכו באוויר.
            // הציור, קו החיתוך, מד החיים ומלבן הפגיעה (BodyRegistry) נגזרים כולם מ-center ומ-radius שכאן
            val fit = if (enemy.kind == EnemyKind.Peek && enemy.hidePos.y != enemy.peekPos.y && spot != null && scene != null && sprites != null) {
                val known = riseFits[enemy.id]
                if (known != null && known.spotId == spot.id && known.peek == enemy.peekPos && known.radius == enemy.radius) {
                    known.fit
                } else {
                    riseFit(sprites.sheetFor(enemy, false), enemy, spot, scene)
                        .also { riseFits[enemy.id] = RiseFit(spot.id, enemy.peekPos, enemy.radius, it) }
                }
            } else {
                1f
            }
            val radius = size.height * enemy.radius * fit
            val center = Offset(
                size.width * enemy.position.x,
                if (fit == 1f) size.height * enemy.position.y
                else size.height * (enemy.peekPos.y + (enemy.position.y - enemy.peekPos.y) * fit)
            )

            // אחרי פגיעה שלא הורגת: הבהוב אדום ורעידה קלה, שדועכים
            val sinceHurt = (nowS - enemy.hurtAt).toFloat()
            val hurtLevel = if (!item.dead && sinceHurt >= 0f && sinceHurt <= hurtSecondsFor(enemy)) {
                1f - sinceHurt / hurtSecondsFor(enemy)
            } else {
                0f
            }
            val shakePx = if (!isPeeker && hurtLevel > 0f) sin(sinceHurt * 70f) * radius * 0.12f * hurtLevel else 0f
            // מפלצת הבלונים מרחפת באוויר; כשהיא נופלת (מתה) היא צונחת אל הקרקע
            var liftPx = Hover.lift(enemy, nowS) * size.height
            // הדרקון מרחף באוויר, ויורד אל הקרקע כשהוא נוחת (השלב הכועס)
            if (enemy.id == ArenaDirector.BOSS_ID && !BossEntrance.portal) {
                val landT = if (AttackPose.bossEnraged) ((nowS - AttackPose.bossLandedAt) / AttackPose.LAND_SECONDS).toFloat().coerceIn(0f, 1f) else 0f
                liftPx += enemy.radius * size.height * (0.3f + 0.05f * sin(nowS * 2.4).toFloat()) * (1f - landT * landT * (3f - 2f * landT))
            }
            if (item.dead) {
                val fall = (item.progress * 2.5f).coerceIn(0f, 1f)
                liftPx *= 1f - fall * fall
            }
            val drawCenter = Offset(center.x + shakePx, center.y - liftPx)

            // התאמה לתאורה בתמונה: באזור כהה האויב כהה יותר, באזור בהיר בהיר יותר
            // לפי בהירות הסצנה כולה: רצפה כהה (שוקולד בעולם הממתקים, לבה) היא צבע של חומר ולא תאורה,
            // ולכן לא מחשיכה את המפלצת שעומדת עליה. רק עולם חשוך באמת מחשיך מעט
            val shade = if (scene != null) {
                (0.55f + 0.6f * (SceneTint.globalLuma ?: scene.lumaAt(enemy.position.x, enemy.position.y))).coerceIn(0.55f, 1.1f)
            } else {
                1f
            }
            val gait = Gait.of(enemy)

            // הפונקציה שמציירת את הדמות עצמה (מפלצת או דמות פשוטה), עם או בלי צל על הקרקע
            fun figure(withShadow: Boolean): DrawScope.() -> Unit = {
                if (sprites != null) {
                    drawMonster(
                        sheet = sprites.sheetFor(enemy, item.dead),
                        enemy = enemy,
                        dead = item.dead,
                        progress = item.progress,
                        center = drawCenter,
                        r = radius,
                        shade = shade,
                        shadow = withShadow,
                        anim = anim,
                        hurt = hurtLevel,
                        groundLift = liftPx,
                        ambient = SceneTint.ambientAt(scene, enemy.position.x, enemy.position.y),
                        gloss = if (scene != null) 0.07f + 0.16f * scene.lumaAt(enemy.position.x, enemy.position.y + enemy.radius) else 0f
                    )
                    // היכולת FREEZE: גבישי קרח סביב המפלצת. מצוירים כחלק מהדמות, ולכן עצם שמסתיר אותה מסתיר גם אותם
                    val clock = com.arsniper.game.engine.WorldClock
                    if (clock.frozen && !item.dead) {
                        val b = monsterBox(sprites.sheetFor(enemy, false), drawCenter, radius)
                        drawIceAround(b.cx, b.headY, b.feetY, b.halfWidth, clock.frozenFor / 0.3f, (clock.frozenLeft / 0.25f).coerceIn(0f, 1f))
                    }
                } else {
                    drawPerson(drawCenter, radius, shade, withShadow, gait)
                }
            }

            if (enemy.kind == EnemyKind.Window) {
                // יוצא מחלון: הדמות נחתכת באדן החלון, כך שנראה שהיא עומדת מאחוריו
                val sillY = (enemy.hidePos.y - WINDOW_HIDE_OFFSET * enemy.radius) * size.height
                val draw = figure(false)
                // ונחתכת לפי הצורה של החלון עצמו (מסכת החלון: קשת, מסגרת, מוטות): נראית רק בתוך הפתח,
                // לא על הקיר שמסביב, ולא בריבוע ישר
                val winSpot = enemy.spot
                if (winSpot != null && scene != null) {
                    val mask = maskCache.getOrPut(winSpot.id) { buildMask(winSpot) }
                    // צמחים וחפצים שסומנו ביד לפני החלון מכסים את המפלצת שבתוכו
                    val front = if (item.dead) emptyList() else Occlusion.nearerSpots(scene, enemy)
                    if (front.isEmpty()) {
                        drawFigureInside(draw, winSpot, mask, scene, sillY)
                    } else {
                        drawFigureBehindAll(
                            { drawFigureInside(draw, winSpot, mask, scene, sillY) }, front,
                            front.map { f -> maskCache.getOrPut(f.id) { buildMask(f) } }, scene
                        )
                    }
                } else {
                    clipRect(0f, 0f, size.width, sillY) { draw() }
                }
                // מד חיים מעל הראש: הרגליים מוסתרות, אז לא מתחתן
                if (!item.dead && sprites != null && enemy.maxHp > 1 && enemy.exposure >= PEEK_BAR_EXPOSURE) {
                    drawHealthBar(monsterBox(sprites.sheetFor(enemy, item.dead), drawCenter, radius), enemy, radius, true)
                }
            } else if (isPeeker && spot != null && scene != null) {
                // אדם שעולה מאחורי עצם נמוך (תנועה אנכית): נחתך בקצה התחתון של העצם
                val rising = isPeeker && enemy.hidePos.y != enemy.peekPos.y
                // מי שעולה מאחורי שולחן או ארגז פתוח: מתחת לקצה לא רואים ממנו כלום. קודם זרועות ורגליים בצבצו בין הרגליים של השולחן
                val mask = if (rising) maskCache.getOrPut(-1 - spot.id) { buildMask(spot, fillDown = true) }
                else maskCache.getOrPut(spot.id) { buildMask(spot) }
                // נחתך בקו הרגליים שלו כשהוא חשוף (הקרקע שמאחורי העצם): כשהוא שוקע כדי להסתתר, החלק שיורד מתחת לקרקע
                // לא נראה. קודם החיתוך היה בתחתית הגבוהה ביותר של העצם לרוחב הדמות, ובעצם עם רווח מתחת (ספסל)
                // זה היה קו המושב: הדמות נחתכה בקו ישר באוויר, גם מעבר לקצה הספסל
                val clipBottom = if (rising) enemy.peekPos.y * size.height + radius else null
                // מציץ מהצד: עצם אחר שקרוב יותר (ספה לפני דלת שהדמות מציצה ממנה) מכסה אותה גם כן
                // גם כשהוא עולה מאחורי עצם: עצמים מסומנים שעומדים לפניו (קרטונים ליד הפח) מכסים אותו
                val sideBlockers = if (!item.dead) Occlusion.nearerSpots(scene, enemy) else emptyList()
                if (sideBlockers.isNotEmpty()) {
                    val limit = Occlusion.depthLimit(Occlusion.feetDepth(scene, enemy))
                    val masks = sideBlockers.map { b ->
                        blockerMasks(listOf(b), scene, Occlusion.limitFor(scene, enemy, b, limit), maskCache, depthMaskCache)[0]
                    }
                    drawFigureBehindAll(figure(!rising), listOf(spot) + sideBlockers, listOf(mask) + masks, scene, clipBottom)
                } else {
                    drawFigureBehind(figure(!rising), spot, mask, scene, clipBottom)
                }
                // מציץ: מד החיים מעל הראש, כי הרגליים מוסתרות מאחורי העצם
                if (!item.dead && sprites != null && enemy.maxHp > 1 && enemy.exposure >= PEEK_BAR_EXPOSURE) {
                    drawHealthBar(monsterBox(sprites.sheetFor(enemy, item.dead), drawCenter, radius), enemy, radius, true)
                }
            } else {
                // עצמים שקרובים יותר למצלמה מכסים דמות הולכת שנמצאת מאחוריהם (לפי עומק הרגליים)
                // הבוס עומד מול הכול: עצמים בסצנה לא מסתירים אותו
                val blockers = if (scene != null && !item.dead && enemy.id != ArenaDirector.BOSS_ID) Occlusion.nearerSpots(scene, enemy) else emptyList()
                // רק החלק של העצם שקרוב יותר מהרגליים מכסה (קצה רחוק של מעקה ארוך לא חותך דמות שעומדת לידו)
                val depthBucket = if (blockers.isNotEmpty() && scene != null) {
                    val limit = Occlusion.depthLimit(Occlusion.feetDepth(scene, enemy))
                    if (limit.isFinite()) kotlin.math.round(kotlin.math.ln(limit) / DEPTH_BUCKET_STEP).toInt() else null
                } else {
                    null
                }
                val blockLimit = if (depthBucket != null) kotlin.math.exp(depthBucket * DEPTH_BUCKET_STEP) else Float.NaN
                if (scene != null && blockers.isNotEmpty()) {
                    val masks = blockers.map { spot ->
                        if (depthBucket == null || (!scene.touchesFloor(spot) && !spot.coverOnly)) {
                            maskCache.getOrPut(spot.id) { buildMask(spot) }
                        } else {
                            val key = (spot.id.toLong() shl 32) or (depthBucket.toLong() and 0xFFFFFFFFL)
                            depthMaskCache.getOrPut(key) { buildMask(spot, scene.analysis, blockLimit) }
                        }
                    }
                    drawFigureBehindAll(figure(true), blockers, masks, scene)
                } else {
                    // בוס שיוצא מפורטל: המערבולת מאחוריו, הערפל, ההבזק והאבנים מלפניו
                    val portalBox = if (!item.dead && sprites != null && enemy.id == ArenaDirector.BOSS_ID && BossEntrance.drawing) {
                        monsterBox(sprites.sheetFor(enemy, false), drawCenter, radius)
                    } else {
                        null
                    }
                    if (portalBox != null) drawBossPortalBack(portalBox, BossEntrance.age, anim, portalArt)
                    val draw = figure(true)
                    draw()
                    if (portalBox != null) drawBossPortalFront(portalBox, BossEntrance.age, anim, portalArt)
                }
                // נקודת תורפה שמוסתרת מאחורי עצם לא מצוירת ולא ניתנת לפגיעה
                fun covered(px: Float, py: Float): Boolean =
                    scene != null && blockers.isNotEmpty() &&
                        Occlusion.coveredBy(scene, enemy, blockers, px / size.width, py / size.height, blockLimit)
                // נקודות תורפה: מפלצת הבלונים (הבלונים), ולשאר לפי "חידת הירי" שלהן (WeakZones).
                // רק כשהמפלצת חופשית ומוצגת מלפנים (עומדת, מתכוננת לירות, או מתקרבת אל המצלמה)
                val free = (enemy.kind == EnemyKind.Open && enemy.spot == null) || enemy.kind == EnemyKind.Static
                val inPortal = enemy.id == ArenaDirector.BOSS_ID && BossEntrance.entering
                if (!item.dead && sprites != null && enemy.isAlive && free && !inPortal) {
                    val box = monsterBox(sprites.sheetFor(enemy, item.dead), drawCenter, radius)
                    val telegraphing = AttackPose.ids.contains(enemy.id)
                    if (monsterSet == "tundra") drawBreath(box, enemy.id, anim)
                    if (Hover.isBalloonMonster(enemy)) {
                        // פחות בלונים: אזור הפגיעה קטן יותר. בלי בלונים (מוממת על הקרקע) אין אזור: פוגעים בגוף
                        val share = Hover.balloons(enemy)
                        val px = box.cx
                        val py = box.headY + box.height * 0.2f
                        val rr = box.halfWidth * (0.45f + 0.15f * share.coerceAtLeast(1))
                        // הבלונים מרחפים מעל הכול: עצמים בסצנה לא מסתירים אותם
                        if (share > 0) {
                            ZoneRegistry.add(
                                ZoneTarget(enemy, WeakZones.BALLOONS, Vec2(px / size.width, py / size.height), rr * 1.15f / size.height)
                            )
                        }
                    } else if (gait.swing <= 0f || enemy.dirY > 0.5f) {
                        for (zone in WeakZones.zonesOf(WeakZones.foeByRow(enemy.id))) {
                            if (zone.onlyTelegraph && !telegraphing) continue
                            val px = box.cx + zone.x * box.halfWidth
                            val py = box.headY + zone.y * box.height
                            val rr = max(zone.radius * box.height, size.height * 0.035f)
                            if (covered(px, py)) continue
                            if (enemy.id == ArenaDirector.BOSS_ID && BossEntrance.portal) drawBossTarget(px, py, rr, zone.damage, anim)
                            else drawZoneHint(px, py, rr, zone.onlyTelegraph, anim)
                            ZoneRegistry.add(ZoneTarget(enemy, zone, Vec2(px / size.width, py / size.height), rr / size.height))
                        }
                    }
                }
                // מד חיים מתחת לרגליים, למפלצת עם יותר מפגיעה אחת (לא כשעצם מכסה אותה)
                // (לבוס יש קו חיים גדול למעלה, בלי מד נוסף מתחת לרגליים)
                if (!item.dead && sprites != null && enemy.maxHp > 1 && blockers.isEmpty() && enemy.id != ArenaDirector.BOSS_ID) {
                    drawHealthBar(monsterBox(sprites.sheetFor(enemy, item.dead), drawCenter, radius), enemy, radius, false)
                }
            }
        }
    }
}

/**
 * מפתח עומק לסדר הציור: גובה הרגליים במסך. מציץ/חלון: לפי מקום ההסתתרות (לא לפי מצב ההצצה הנוכחי),
 * כדי שהסדר לא יקפוץ תוך כדי עלייה.
 */
private fun depthKey(enemy: Enemy): Float =
    if (enemy.kind == EnemyKind.Peek || enemy.kind == EnemyKind.Window) {
        enemy.hidePos.y + enemy.radius
    } else {
        enemy.position.y + enemy.radius
    }

/** תנועת הליכה: phase = שלב המחזור, swing = כמה חזק מנופפים (0 = עומד, 1 = הליכה, 1.6 = ריצה) */
private class Gait(val phase: Float, val swing: Float) {
    companion object {
        val STILL = Gait(0f, 0f)

        fun of(enemy: Enemy): Gait {
            if (enemy.kind == EnemyKind.Open) {
                if (enemy.state == EnemyState.Walking) return Gait(enemy.phase, 1f)
                if (enemy.state == EnemyState.Running) return Gait(enemy.phase, 1.6f)
            }
            return STILL
        }
    }
}

/**
 * קנה המידה של הספרייט בפיקסלים (לכל פיקסל של הפריים): לפי הגובה הרצוי, ומוגבל גם לפי הרוחב.
 * מפלצות רחבות מאדם, ולכן בלי ההגבלה הן יוצאות ענקיות וחצי מהן מחוץ למסך.
 */
private fun spriteScale(sheet: MonsterSheet, r: Float): Float {
    val widest = max(
        max(sheet.idle.width, sheet.hit.width),
        sheet.walk.maxOf { it.width }
    )
    val kByHeight = r * FIGURE_HEIGHT_RADII * MONSTER_SCALE * sheet.sizeScale / sheet.idle.height
    // בוס ענק שיוצא מפורטל רחב מאוד (זרועות פרושות): לא מוגבל לרוחב של מפלצת רגילה. מעופפים: כנפיים פרושות, תא רחב יותר
    val kByWidth = r * MAX_WIDTH_RADII * (if (sheet.bossAnim != null && BossEntrance.portal) 1.8f else if (sheet.flies) 1.25f else 1f) / widest
    return min(kByHeight, kByWidth)
}

/**
 * כמה להקטין מפלצת שעולה מאחורי עצם נמוך, כדי שהציור שלה לא יהיה רחב מהעצם (RISE_FIT_MIN..1).
 * נמדד מציור העמידה (קבוע, לא תלוי בפריים המוצג), לכל צד בנפרד: המפלצת לא תמיד באמצע העצם.
 */
private fun DrawScope.riseFit(sheet: MonsterSheet, enemy: Enemy, spot: HidingSpot, scene: SceneContext): Float {
    val r = size.height * enemy.radius
    if (r <= 0f || size.width <= 0f) return 1f
    val front = if (sheet.rig == null && sheet.frontPeek) movesFor(sheet, enemy)?.front?.firstOrNull() else null
    val sprite = sheet.rig?.idleFront ?: front ?: sheet.idle
    val drawn = sprite.image.width * spriteScale(sheet, r)
    val sides = BodyRegistry.sideExtents(sprite.image)
    var fit = 1f
    for (i in 0..1) {
        val body = sides[i] * drawn
        val cover = coverExtent(enemy, spot, scene, if (i == 0) -1f else 1f, r) ?: continue
        if (body > 0f) fit = min(fit, cover * RISE_FIT_SLACK / body)
    }
    return fit.coerceIn(RISE_FIT_MIN, 1f)
}

/**
 * עד כמה העצם נמשך לצד אחד מאמצע המפלצת (פיקסלים): חציון של כמה שורות בין הקצה העליון של העצם לקו הרגליים.
 * רווח קטן (בין קרשים של ספסל) לא עוצר את המדידה. null = אין עצם בשורות האלה.
 */
private fun DrawScope.coverExtent(enemy: Enemy, spot: HidingSpot, scene: SceneContext, dir: Float, r: Float): Float? {
    val found = ArrayList<Float>()
    for (row in 1..8) {
        val y = enemy.peekPos.y + enemy.radius * 0.11f * row
        var last = -1f
        for (step in 0..50) {
            val d = step * 0.05f * r
            if (d - max(last, 0f) > 0.2f * r) break
            if (scene.spotContains(spot, enemy.peekPos.x + dir * d / size.width, y)) last = d
        }
        if (last >= 0f) found.add(last)
    }
    if (found.isEmpty()) return null
    found.sort()
    return found[found.size / 2]
}

/** התיבה שהמפלצת תופסת במסך (בלי המסגרת הלבנה), לפי אותו חישוב גודל שמשמש לציור */
private fun monsterBox(sheet: MonsterSheet, center: Offset, r: Float): MonsterBox {
    val k = spriteScale(sheet, r)
    val feetY = center.y + r
    return MonsterBox(
        cx = center.x,
        headY = feetY - sheet.idle.height * k,
        feetY = feetY,
        halfWidth = sheet.idle.width * k / 2f
    )
}

/**
 * הפריים של הבוס לפי מה שהוא עושה: מסוחרר (כוכבים), מתכווץ מפגיעה, מתכונן (הפה נפתח ונדלק לפי התקדמות ההכנה),
 * יורה (פה פתוח ואז התאוששות), או עומד (כנפיים ונשימה בלולאה הלוך-חזור).
 */
/** תגובות הפגיעה של הבוס: כל תגובה 0.3 שניות, והבאה רק אחרי שנייה */
object BossHitGate {
    private var lastSeen = 0L
    private var start = 0L
    fun showing(): Boolean {
        val at = AttackPose.bossReactAt
        if (at != lastSeen) {
            lastSeen = at
            if (at - start > 1_000_000_000L) start = at
        }
        return (System.nanoTime() - start) < 300_000_000L
    }
}

/** מעקב אחרי תנועת הבוס על המסך: הליכה (וכיוון) לפי שינוי המיקום, כך שזה עובד גם אצל אורח ב-co-op */
object BossWalk {
    private var lastX = Float.NaN
    private var lastY = 0f
    private var lastT = 0L
    private var vx = 0f
    /** כמה מחזורי צעדים עברו (לפי המרחק שהלך) */
    var phase = 0f
    val walking get() = abs(vx) > 0.012f
    val left get() = vx < 0f

    /** x = מרכז הבוס, feetY = הרגליים (כשהוא צועד קדימה מהכניסה הרחוקה הרגליים יורדות במסך) */
    fun track(x: Float, feetY: Float = 0f) {
        val now = System.nanoTime()
        val dt = (now - lastT) / 1e9f
        if (lastX.isNaN() || dt > 0.5f) {
            lastX = x; lastY = feetY; lastT = now; vx = 0f
            return
        }
        if (dt < 0.008f) return
        val dx = x - lastX
        val dy = feetY - lastY
        vx = vx * 0.6f + (dx / dt) * 0.4f
        // צעדים לפי כל המרחק שעבר, גם קדימה (אחרת בהתקרבות הוא "מחליק")
        phase += kotlin.math.sqrt(dx * dx + dy * dy) / STRIDE
        lastX = x
        lastY = feetY
        lastT = now
    }

    /** מרחק (חלק מרוחב המסך) של מחזור צעדים שלם (6 פריימים) */
    private const val STRIDE = 0.07f
}

private fun bossFrame(base: BossAnim, enemy: Enemy, anim: Float, hurt: Float): MonsterSprite {
    if (BossEntrance.portal) BossWalk.track(enemy.position.x, enemy.position.y + enemy.radius)
    // הדרקון בשלב הכועס: נוחת (אנימציית נחיתה), ואחר כך אותן תנוחות מהגיליון של הקרקע
    var a = base
    val land = base.land
    if (land != null && AttackPose.bossEnraged) {
        val t = (System.nanoTime() / 1e9 - AttackPose.bossLandedAt).toFloat()
        if (t < AttackPose.LAND_SECONDS && base.landing.isNotEmpty()) {
            return base.landing[(t / AttackPose.LAND_SECONDS * base.landing.size).toInt().coerceIn(0, base.landing.size - 1)]
        }
        a = land
    }
    if (AttackPose.bossStunned) return a.hit[3]
    // בוס פורטל: תגובת פגיעה קצרה ולא יותר מפעם בשנייה. בירי רצוף הוא היה תקוע כל הזמן בתנוחת פגיעה ולא זז
    if (BossEntrance.portal && hurt > 0.5f && !BossHitGate.showing()) {
        // ממשיך במה שעשה (הליכה, הכנה, עמידה); הפגיעה מורגשת בהבזק ובאפקטים
    } else if (hurt > 0.5f) {
        // בוס פורטל: פריים פגיעה לפי האזור שנפגע (ראש, חזה, יד שמאל, יד ימין)
        if (BossEntrance.portal && a.hit.size >= 4) {
            val age = (System.nanoTime() - AttackPose.bossReactAt) / 1e9f
            val i = if (age < 0.4f) when (AttackPose.bossReactZone) {
                "head" -> 0; "chest" -> 1; "handL" -> 2; "handR" -> 3; else -> 1
            } else 1
            return a.hit[i]
        }
        return a.hit[2]
    }
    val progress = AttackPose.progress[enemy.id]
    if (progress != null) return a.prep[(progress * 4f).toInt().coerceIn(0, 3)]
    val since = AttackPose.bossSinceFire
    if (since < 0.18f) return a.fire[0]
    if (since < 0.38f) return a.fire[1]
    if (since < 0.6f) return a.prep[4]
    // צועד על הרצפה: פריימי ההליכה לפי המרחק שעבר (כך הרגליים לא "מחליקות")
    if (a.walk.size == 6 && BossWalk.walking) {
        return a.walk[((BossWalk.phase * 6f).toInt() % 6 + 6) % 6]
    }
    // הלוך-חזור על פריימי העמידה: 0,1,2,3,4,5,4,3,2,1
    val n = a.idle.size
    val step = (anim * (if (AttackPose.bossEnraged) 10f else 6f)).toInt()
    val cycle = 2 * (n - 1)
    val i = ((step % cycle) + cycle) % cycle
    return a.idle[if (i < n) i else cycle - i]
}

/**
 * מציירת מפלצת: עומדת (פריים עמידה עם נשימה קלה), הולכת (4 פריימים, מתהפכת לפי כיוון ההליכה),
 * או נפגעת (תנוחת פגיעה עם כוכבים, נעלמת בענן). הרגליים ב-center.y + r, כמו הדמות הפשוטה.
 */
private fun DrawScope.drawMonster(
    sheet: MonsterSheet,
    enemy: Enemy,
    dead: Boolean,
    progress: Float,
    center: Offset,
    r: Float,
    shade: Float,
    shadow: Boolean,
    anim: Float,
    hurt: Float = 0f,
    groundLift: Float = 0f,
    ambient: Color = Color.White,
    gloss: Float = 0f
) {
    val gait = Gait.of(enemy)
    // דמות rig2 שמתכוננת לירות או שזה עתה ירתה: תמיד מלפנים, גם אם היא באמצע הליכה (לא יורה עם הגב אל השחקן)
    val rigAttacking = !dead && sheet.rig != null &&
        (AttackPose.ids.contains(enemy.id) || AttackPose.sinceLaunch.containsKey(enemy.id))
    val walking = !dead && !rigAttacking && gait.swing > 0f
    val sprite: MonsterSprite = if (dead && sheet.bossAnim != null) {
        sheet.bossAnim.death[(progress * 6f).toInt().coerceIn(0, 5)]
    } else if (dead && sheet.rig != null) {
        rigDeath(sheet.rig, enemy, progress)
    } else if (dead) {
        sheet.hit
    } else if (walking) {
        // המבט נקבע לפי כיוון ההליכה: אל המצלמה = מבט קדמי, אחרת צד (מתרחקת באלכסון = צד, לא גב אל השחקן).
        // התנועה עצמה נוצרת בקפיצות, הטיות ולחיצות של אותו ציור (החלפת תנוחות בהליכה נראתה קופצנית)
        val moves = movesFor(sheet, enemy)
        if (moves != null) {
            // פריימי הליכה אמיתיים: פריים לפי שלב המחזור (אותו קצב כמו התנועה, כך שהרגליים לא "מחליקות")
            val list = if (enemy.dirY > 0.5f) {
                moves.front
            } else if (gait.swing > 1.2f) {
                moves.run
            } else {
                moves.side
            }
            val raw = (gait.phase / (2f * PI.toFloat()) * list.size).toInt()
            list[((raw % list.size) + list.size) % list.size]
        } else if (enemy.dirY > 0.5f) sheet.idle else if (enemy.dirY < -0.5f) sheet.walk[1] else sheet.walk[0]
    } else if (sheet.flies && sheet.moves != null && !rigAttacking && hurt <= 0f) {
        // מעופף שעומד במקום: ממשיך לנפנף בכנפיים / לסובב את הפרופלור (מחזור הטיסה אל המצלמה), לא קופא בציור עמידה
        val list = sheet.moves.front
        list[(((anim * 9f + enemy.id).toInt() % list.size) + list.size) % list.size]
    } else if (sheet.rig != null) {
        rigFrame(sheet.rig, enemy, hurt, anim)
    } else if (sheet.frontPeek && (enemy.kind == EnemyKind.Peek || enemy.kind == EnemyKind.Window)) {
        // מציץ מאחורי עצם או חלון: רק מבט קדמי (נושם בלולאת העמידה של הגיליון הקדמי)
        movesFor(sheet, enemy)?.front?.firstOrNull() ?: sheet.idle
    } else if (sheet.bossAnim != null) {
        bossFrame(sheet.bossAnim, enemy, anim, hurt)
    } else if (AttackPose.ids.contains(enemy.id)) {
        // מפלצת בלונים שאיבדה בלון: גם בהכנה לירייה נשארת עם מספר הבלונים שנשאר (תמונת ההכנה המקורית היא עם שלושה)
        sheet.fewer[balloonsLeft(sheet, enemy)]?.front?.get(0) ?: sheet.peek
    } else {
        // מפלצת בלונים שאיבדה בלון: עומדת בציור של מספר הבלונים שנשאר
        sheet.fewer[balloonsLeft(sheet, enemy)]?.front?.get(0) ?: sheet.idle
    }

    // בוס שיוצא מפורטל: מוסתר בזמן שהמערבולת נפתחת, צללית כהה שמתקרבת, ואז פריצה בצבע מלא
    val entering = !dead && enemy.id == ArenaDirector.BOSS_ID && BossEntrance.portal && BossEntrance.age < BossEntrance.BURST
    val entranceAge = BossEntrance.age
    if (entering && entranceAge < BossEntrance.OPEN) return
    val cx = center.x
    val feetY = center.y + r
    // גובה הדמות בפיקסלים: הפריים עצמו (בלי מסגרת) מוקטן/מוגדל בהתאם לפריים העמידה של המפלצת
    val k = spriteScale(sheet, r)
    val targetHeight = sheet.idle.height * k

    // תנועה: נשימה כשעומדת; קפיצה, לחיצה והטיה קדימה בהליכה; התנופפות קלה לבלונים; התכווצות לפני ירייה
    var sx = 1f
    var sy = 1f
    var tilt = 0f
    var hop = 0f
    var shakeX = 0f
    if (!dead && walking && sheet.flies) {
        // טיסה: בלי קפיצות צעדים. נטייה אל כיוון הטיסה וגלישה רכה (הכנפיים כבר מנפנפות בפריימים)
        val forward = if (enemy.direction < 0f) -1f else 1f
        val sideways = abs(enemy.dirY) <= 0.5f
        tilt = (if (sideways) forward * 7f else 0f) + sin(anim * 2.3f + enemy.id) * 2f
    } else if (!dead && walking) {
        val swing = gait.swing
        val bounce = abs(sin(gait.phase))
        // עם פריימי הליכה אמיתיים התנועה כבר בציור: רק קפיצה וטלטול קלים
        val real = if (sheet.moves != null) 0.3f else 1f
        hop = bounce * targetHeight * 0.05f * swing * real
        // לחוץ בנחיתה, מתוח באוויר
        sy = 1f + 0.05f * (bounce - 0.5f) * swing * real
        sx = 1f - 0.035f * (bounce - 0.5f) * swing * real
        // הטיה קדימה בכיוון ההליכה, וטלטול לצדדים עם כל צעד
        val forward = if (enemy.direction < 0f) -1f else 1f
        val sideways = abs(enemy.dirY) <= 0.5f
        tilt = (if (sideways) forward * 3.5f * swing else 0f) + sin(gait.phase) * 3f * swing
    } else if (!dead) {
        val breath = sin(anim * (if (enemy.id == ArenaDirector.BOSS_ID && AttackPose.bossEnraged) 6f else 3.2f) + enemy.id)
        sy = 1f + 0.025f * breath
        sx = 1f - 0.015f * breath
        tilt = sin(anim * 1.3f + enemy.id) * 1f
        if (Hover.isBalloonMonster(enemy) && sheet.rig?.idleLoop == null) {
            // בלון הליום: מתנדנדת בעדינות מצד לצד
            tilt = sin(anim * 1.8f + enemy.id) * 4f
        }
        if (sheet.bossAnim == null && AttackPose.ids.contains(enemy.id)) {
            // לפני ירייה: מתנפחת קצת ורועדת
            val pulse = 1.05f + 0.025f * sin(anim * 28f)
            sx *= pulse
            sy *= pulse
            shakeX = sin(anim * 55f) * r * 0.04f
        }
    }
    // הכניסה מהפורטל: גודל, שקיפות וכמה כהה (1 = צללית מלאה)
    var entranceAlpha = 1f
    var silhouette = 0f
    if (entering) {
        if (entranceAge < BossEntrance.REVEAL) {
            val s = ((entranceAge - BossEntrance.OPEN) / (BossEntrance.REVEAL - BossEntrance.OPEN)).coerceIn(0f, 1f)
            val e = s * s * (3f - 2f * s)
            val grow = 0.72f + 0.24f * e
            sx *= grow
            sy *= grow
            entranceAlpha = (s * 1.6f).coerceIn(0f, 1f)
            silhouette = 0.93f
        } else {
            // הפריצה: קפיצה קטנה בגודל (overshoot) והצבע חוזר במהירות
            val s = ((entranceAge - BossEntrance.REVEAL) / (BossEntrance.BURST - BossEntrance.REVEAL)).coerceIn(0f, 1f)
            val pop = 0.96f + 0.12f * sin(s * PI.toFloat())
            sx *= pop
            sy *= pop
            silhouette = 0.93f * (1f - s) * (1f - s)
        }
    }
    // תגובה לפגיעה בנקודת תורפה של בוס פורטל, לפי האזור (דועכת תוך ~0.45 שניות)
    var reactDx = 0f
    var reactDy = 0f
    if (!dead && !entering && enemy.id == ArenaDirector.BOSS_ID && BossEntrance.portal) {
        val zoneId = AttackPose.bossReactZone
        val age = (System.nanoTime() - AttackPose.bossReactAt) / 1e9f
        if (zoneId != null && age in 0f..0.45f) {
            val k = (1f - age / 0.45f).let { it * it }
            when (zoneId) {
                // ראש: נזרק אחורה (קטן ועולה מעט)
                "head" -> { sx *= 1f - 0.07f * k; sy *= 1f - 0.07f * k; reactDy = -r * 0.12f * k; tilt += 4f * k * sin(age * 40f) }
                // חזה: מתכווץ ונלחץ
                "chest" -> { sx *= 1f + 0.05f * k; sy *= 1f - 0.08f * k }
                // יד: נהדף לכיוון היד שנפגעה ונוטה
                "handL" -> { tilt -= 9f * k; reactDx = -r * 0.18f * k }
                "handR" -> { tilt += 9f * k; reactDx = r * 0.18f * k }
            }
        }
    }
    val alpha = if (dead && sheet.bossAnim != null) {
        if (progress < 0.9f) 1f else (1f - (progress - 0.9f) * 10f).coerceIn(0f, 1f)
    } else if (dead && sheet.rig != null) {
        // פריימי המוות כבר מתפוגגים בציור עצמו: דוהים רק בסוף
        if (progress < 0.92f) 1f else (1f - (progress - 0.92f) * 12f).coerceIn(0f, 1f)
    } else if (dead) {
        if (progress < 0.5f) 1f else (1f - (progress - 0.5f) * 2f).coerceIn(0f, 1f)
    } else {
        entranceAlpha
    }

    // צל על הקרקע מתחת לרגליים
    if (shadow) {
        val shadowWidth = sheet.idle.width * k * 0.95f
        // מרחפת/עפה: הצל על הקרקע קטן ודהוי יותר ככל שהיא גבוהה יותר (תחושת גובה)
        val high = (groundLift / (r * 2.5f)).coerceIn(0f, 1f)
        drawGroundShadow(
            cx, feetY + groundLift - r * 0.02f, shadowWidth * (1f - 0.45f * high), r * 0.42f * (1f - 0.45f * high),
            0.8f * alpha * (0.6f + 0.4f * shade.coerceIn(0.55f, 1f)) * (1f - 0.5f * high)
        )
    }

    // המפלצות יצאו כהות מדי: רצפת בהירות גבוהה יותר
    val gray = (0.55f + 0.5f * shade).coerceIn(0.85f, 1f)
    val raging = enemy.id == ArenaDirector.BOSS_ID && AttackPose.bossEnraged && !dead
    // בוס פורטל: נפגע המון (ירי מהיר), אז הבהוב קצר וחלש בלבן ולא כתם אדום על כל הגוף
    val portalBoss = enemy.id == ArenaDirector.BOSS_ID && BossEntrance.portal
    val tint = if (silhouette > 0f) {
        ColorFilter.tint(Color(0.07f, 0.03f, 0.16f, silhouette), BlendMode.SrcAtop)
    } else if (portalBoss && hurt > 0.6f) {
        ColorFilter.tint(Color(1f, 1f, 1f, 0.35f * (hurt - 0.6f) / 0.4f), BlendMode.SrcAtop)
    } else if (portalBoss && raging) {
        ColorFilter.tint(Color(1f, 0.3f, 0.15f, 0.08f + 0.06f * sin(anim * 6f)), BlendMode.SrcAtop)
    } else if (portalBoss) {
        ColorFilter.tint(Color(gray * ambient.red, gray * ambient.green, gray * ambient.blue, 1f), BlendMode.Modulate)
    } else if (silhouette > 0f) {
        // צללית בתוך הפורטל: כמעט שחורה-סגולה, עם מעט פרטים שמבצבצים
        ColorFilter.tint(Color(0.07f, 0.03f, 0.16f, silhouette), BlendMode.SrcAtop)
    } else if (raging && hurt <= 0f) {
        // בוס כועס: גוון אדום פועם
        ColorFilter.tint(Color(1f, 0.25f, 0.2f, 0.28f + 0.14f * sin(anim * 9f)), BlendMode.SrcAtop)
    } else if (hurt > 0f) {
        // פגיעה שלא הורגת: הבהוב אדום שדועך
        ColorFilter.tint(Color(1f, 0.3f, 0.3f, 0.65f * hurt), BlendMode.SrcAtop)
    } else if (com.arsniper.game.engine.WorldClock.frozen && !dead) {
        // היכולת FREEZE: המפלצת קפואה
        ColorFilter.tint(Color(0.45f, 0.85f, 1f, 0.38f), BlendMode.SrcAtop)
    } else {
        ColorFilter.tint(Color(gray * ambient.red, gray * ambient.green, gray * ambient.blue, 1f), BlendMode.Modulate)
    }
    val width = sprite.image.width * k * sx
    val height = sprite.image.height * k * sy
    val padPx = sprite.pad * k * sy
    val left = cx - width / 2f + shakeX + reactDx
    val top = feetY + padPx - height - hop + reactDy
    val flip = if (sheet.bossAnim != null) {
        // ציור ההליכה של הבוס פונה ימינה: הולך שמאלה = מראה
        !dead && sheet.bossAnim.walk.isNotEmpty() && sprite in sheet.bossAnim.walk && BossWalk.left
    } else (walking || dead) && enemy.direction < 0f && (dead || abs(enemy.dirY) <= 0.5f)

    // מפלצת בלונים שנפגעה למוות: הבלונים התפוצצו, אז מציירים רק את הגוף (בלי החלק העליון עם הבלונים)
    // (רק לציור הישן בלי rig: לגיליונות rig יש פריימי מוות משלהם, כולל פיצוץ הבלונים)
    val cropTop = if (dead && sheet.bossAnim == null && Hover.isBalloonMonster(enemy) && sheet.rig == null) 0.4f else 0f
    val srcCut = (sprite.image.height * cropTop).toInt()
    val dstCut = height * cropTop
    // לפגיעה לפי הגוף: הפריים שמצויר עכשיו ומיקומו על המסך (ראו BodyRegistry)
    if (!dead && !entering && cropTop == 0f && size.width > 0f && size.height > 0f) {
        BodyRegistry.register(enemy.id, sprite.image, left / size.width, top / size.height, width / size.width, height / size.height, flip)
    }
    val drawSprite: DrawScope.() -> Unit = {
        val dstTop = (top + dstCut).roundToInt()
        val dstW = width.roundToInt().coerceAtLeast(1)
        val dstH = (height - dstCut).roundToInt().coerceAtLeast(1)
        val dstLeft = left.roundToInt()
        // היכולת TIME SLOW: בבואות סגולות משני צדי כל מפלצת שרואים את כולה (רחוקות יותר כשהיא הולכת)
        if (com.arsniper.game.engine.WorldClock.slow && !dead && !entering && (walking || cropTop == 0f)) for (g in GHOSTS) drawImage(
            image = sprite.image,
            dstOffset = IntOffset(dstLeft + (width * g.first * (if (walking) 1f else 0.7f)).roundToInt(), top.roundToInt()),
            dstSize = IntSize(dstW, height.roundToInt().coerceAtLeast(1)),
            alpha = alpha * g.second, colorFilter = ColorFilter.tint(Color(0.45f, 0.3f, 1f, 0.6f), BlendMode.SrcAtop)
        )
        // הצללה על הגוף: כהה יותר ליד הרצפה (הסתרה סביבתית) ובהירה למעלה. מצוירת רק על פיקסלי הדמות (שכבה + SrcAtop)
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(dstLeft.toFloat(), dstTop.toFloat(), (dstLeft + dstW).toFloat(), (dstTop + dstH).toFloat()), Paint())
            drawImage(
                image = sprite.image,
                srcOffset = IntOffset(0, srcCut),
                srcSize = IntSize(sprite.image.width, sprite.image.height - srcCut),
                dstOffset = IntOffset(dstLeft, dstTop),
                dstSize = IntSize(dstW, dstH),
                alpha = alpha,
                colorFilter = tint
            )
            if (!dead && silhouette <= 0.5f) {
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.10f),
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.34f),
                        startY = dstTop.toFloat(),
                        endY = (dstTop + dstH).toFloat()
                    ),
                    topLeft = Offset(dstLeft.toFloat(), dstTop.toFloat()),
                    size = Size(dstW.toFloat(), dstH.toFloat()),
                    blendMode = BlendMode.SrcAtop
                )
            }
            canvas.restore()
        }
    }
    // השתקפות עמומה על הרצפה מתחת לרגליים (נמוגה כלפי מטה); רק למפלצת שעומדת על הקרקע
    if (!dead && gloss > 0.02f && groundLift <= r * 0.2f && width > 1f) {
        val reflH = height * 0.45f
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(left, feetY, left + width, feetY + reflH), Paint())
            withTransform({
                scale(1f, -1f, pivot = Offset(cx, feetY))
                if (flip) scale(-1f, 1f, pivot = Offset(cx, feetY))
            }) {
                drawImage(
                    image = sprite.image,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1)),
                    alpha = (gloss * alpha).coerceIn(0f, 1f),
                    colorFilter = tint
                )
            }
            drawRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.White,
                    1f to Color.Transparent,
                    startY = feetY,
                    endY = feetY + reflH
                ),
                topLeft = Offset(left, feetY),
                size = Size(width, reflH),
                blendMode = BlendMode.DstIn
            )
            canvas.restore()
        }
    }
    rotate(tilt, Offset(cx, feetY)) {
        if (flip) {
            scale(-1f, 1f, Offset(cx, feetY)) { drawSprite() }
        } else {
            drawSprite()
        }
    }

    // בוס מת: פיצוצי אש סביב הגוף שגדלים ודועכים
    if (dead && sheet.bossAnim != null) {
        val body = Offset(cx, feetY - targetHeight * 0.3f)
        for (i in 0 until 9) {
            val local = (progress * 1.6f - i * 0.07f).coerceIn(0f, 1f)
            if (local <= 0f || local >= 1f) continue
            val angle = i * 2.4f
            val reach = targetHeight * (0.15f + 0.4f * (((i * 37) % 10) / 10f))
            val center = Offset(body.x + cos(angle) * reach * 1.4f, body.y + sin(angle) * reach * 0.6f)
            val radius = targetHeight * (0.06f + 0.16f * local)
            drawCircle(Color(0xFFFFC107).copy(alpha = (1f - local) * 0.85f), radius, center)
            drawCircle(Color(0xFFFF5722).copy(alpha = (1f - local) * 0.6f), radius * 1.5f, center)
        }
    }

    // ענן קטן בזמן הפגיעה
    if (dead && sheet.bossAnim == null && progress < 0.6f && sheet.rig?.idleLoop == null) {
        val puff = progress / 0.6f
        val puffAlpha = (1f - puff) * 0.7f
        // מפלצת בלונים: הבלונים מתפוצצים בחתיכות אדומות מעל הראש
        val balloons = Hover.isBalloonMonster(enemy)
        val bodyCenter = Offset(cx, feetY - targetHeight * (if (balloons) 0.8f else 0.45f))
        val puffColor = if (balloons) Color(0xFFFF1744) else Color.White
        for (i in 0 until 6) {
            val angle = (2.0 * PI * i / 6.0).toFloat() + 0.5f
            val distance = targetHeight * (0.15f + 0.45f * puff)
            drawCircle(
                color = puffColor.copy(alpha = puffAlpha),
                radius = targetHeight * (0.10f + 0.10f * puff),
                center = Offset(bodyCenter.x + cos(angle) * distance, bodyCenter.y + sin(angle) * distance)
            )
        }
    }
}

/** רמז לנקודת תורפה: טבעת דקה שפועמת; אדומה ובולטת כשהיא נחשפת רק בזמן ההכנה לירייה */
private fun DrawScope.drawZoneHint(x: Float, y: Float, radius: Float, hot: Boolean, anim: Float) {
    val pulse = 0.5f + 0.5f * sin(anim * 6f)
    val color = if (hot) Color(1f, 0.2f, 0.2f, 0.55f + 0.4f * pulse) else Color(1f, 1f, 1f, 0.16f + 0.14f * pulse)
    drawCircle(
        color = color,
        radius = radius * (0.92f + 0.08f * pulse),
        center = Offset(x, y),
        style = Stroke(width = if (hot) 4f else 2.5f)
    )
}

/**
 * נקודת תורפה של בוס: כוונת זוהרת שמסתובבת לאט עם 4 סימונים, ומספר הנזק (x3 / x2) לידה.
 * ברור למרחוק איפה כדאי לירות.
 */
private fun DrawScope.drawBossTarget(x: Float, y: Float, radius: Float, damage: Int, anim: Float) {
    val c = Offset(x, y)
    val pulse = 0.5f + 0.5f * sin(anim * 7f)
    val gold = Color(0xFFFFD54F)
    val r = radius * (0.9f + 0.08f * pulse)
    drawCircle(gold.copy(alpha = 0.10f + 0.08f * pulse), r * 1.1f, c)
    drawCircle(gold.copy(alpha = 0.75f), r, c, style = Stroke(width = 2.5f))
    rotate(anim * 60f, c) {
        for (k in 0 until 4) {
            rotate(k * 90f, c) {
                drawLine(Color.White.copy(alpha = 0.8f), Offset(c.x, c.y - r * 1.3f), Offset(c.x, c.y - r * 1.06f), strokeWidth = 3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
    drawIntoCanvas { canvas ->
        val p = android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textSize = radius * 0.4f + 12f
            color = android.graphics.Color.rgb(255, 213, 79)
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
        }
        canvas.nativeCanvas.drawText("x$damage", c.x + r * 1.45f, c.y + p.textSize * 0.35f, p)
    }
}

/** כמה בלונים נשארו למפלצת הבלונים (1..2 = פחות מהמלא), או 0 אם היא מלאה או לא מפלצת בלונים */
private fun balloonsLeft(sheet: MonsterSheet, enemy: Enemy): Int {
    if (!Hover.isBalloonMonster(enemy) || enemy.maxHp <= 0 || sheet.fewer.isEmpty()) return 0
    val left = kotlin.math.ceil(enemy.hp * 3f / enemy.maxHp).toInt()
    return if (left in 1..2) left else 0
}

/** לולאות ההליכה של המפלצת: של מספר הבלונים שנשאר אם יש ציור כזה, אחרת הרגילות */
/** מפלצת שהולכת או רצה לרוחב מוצגת מהצד; כל השאר (עומדת, מתכוננת, מציצה, מתקרבת) מלפנים */
private fun facesSide(enemy: Enemy): Boolean =
    enemy.kind == EnemyKind.Open &&
        (enemy.state == EnemyState.Walking || enemy.state == EnemyState.Running) &&
        abs(enemy.dirY) <= 0.5f

private fun rigDeath(rig: RigAnim, enemy: Enemy, progress: Float): MonsterSprite {
    val frames = if (facesSide(enemy)) rig.deathSide else rig.deathFront
    return frames[(progress * frames.size).toInt().coerceIn(0, frames.size - 1)]
}

/**
 * פריים שחרור הקליע: אם יש פריימים לצדדים, המפלצת יורה לכיוון מרכז המסך (שם הקליע מכוון):
 * משמאל ימינה, מימין שמאלה. קרוב למרכז: הפריים הרגיל ישר אל המצלמה
 */
private fun releaseFor(rig: RigAnim, enemy: Enemy): MonsterSprite? {
    val sides = rig.releaseSides ?: return rig.releaseFront
    val dx = (enemy.position.x - com.arsniper.game.engine.Shot.targetX) / com.arsniper.game.engine.Shot.across
    val far = abs(dx) > 0.28f
    return when {
        abs(dx) < 0.1f -> rig.releaseFront
        dx < 0f -> if (far) sides[3] else sides[2]
        else -> if (far) sides[0] else sides[1]
    }
}

/** מפלצת rig2 שלא הולכת ולא מתה: הכנה לירי לפי ההתקדמות, פגיעה לפי עוצמת ההבהוב, אחרת עמידה מלפנים */
private fun rigFrame(rig: RigAnim, enemy: Enemy, hurt: Float, anim: Float): MonsterSprite {
    // מפלצת בלונים מוממת על הקרקע: נופלת (בחיים האחרונים שלפני), אחר כך מסוחררת בלולאה; פגיעה נוספת: פריימי כאב
    val loop = rig.idleLoop
    if (loop != null) {
        val fall = rig.fall
        val justFell = enemy.maxHp > 0 && enemy.hp * Hover.LIVES * 2 > enemy.maxHp   // יותר מחצי "חיים" אחד: זה עתה נפלה
        if (hurt > 0f && fall != null && justFell) return fall[((1f - hurt) * fall.size).toInt().coerceIn(0, fall.size - 1)]
        if (hurt > 0.55f) return rig.hitFront[1]
        if (hurt > 0.1f) return rig.hitFront[0]
        return loop[((anim * 7f).toInt() % loop.size + loop.size) % loop.size]
    }
    if (AttackPose.ids.contains(enemy.id)) {
        val p = AttackPose.progress[enemy.id] ?: 1f
        return rig.chargeFront[(p * rig.chargeFront.size).toInt().coerceIn(0, rig.chargeFront.size - 1)]
    }
    // שחרור הקליע: שיא ההכנה, אחר כך רתיעה ונחיתה (פריימי הלהבה לא בשימוש: צבעם לא מתאים לקליע הסגול)
    val since = AttackPose.sinceLaunch[enemy.id]
    if (since != null) {
        val release = releaseFor(rig, enemy)
        return if (since < 0.12f) rig.chargeFront.last()
        else if (release != null) { if (since < 0.4f) release else rig.idleFront }
        else if (since < 0.3f) rig.fireFront[1] else rig.fireFront[2]
    }
    if (hurt > 0.55f) return rig.hitFront[1]
    if (hurt > 0.1f) return rig.hitFront[0]
    return rig.idleFront
}

private fun movesFor(sheet: MonsterSheet, enemy: Enemy): WalkSet? =
    sheet.fewer[balloonsLeft(sheet, enemy)] ?: sheet.moves

/**
 * מד חיים: פס עם תא לכל נקודת חיים. ירוק, ואז צהוב ואדום כשנשאר מעט.
 * above = false: מתחת לרגליים (מפלצת שהולכת). above = true: מעל הראש (מציץ או חלון, כשהרגליים מוסתרות).
 */
private fun DrawScope.drawHealthBar(box: MonsterBox, enemy: Enemy, r: Float, above: Boolean) {
    // לבוס יש פס חיים גדול למעלה; לא מציירים לו פס נוסף על הגוף
    if (enemy.id == ArenaDirector.BOSS_ID) return
    val total = enemy.maxHp
    val gap = max(r * 0.04f, 1.5f)
    val barHeight = max(r * 0.12f, 4f)
    // תמיד תאים, אותו מראה לכל המפלצות. למפלצת עם הרבה חיים התאים צרים יותר, ומעל MAX_HP_CELLS כל תא הוא כמה נקודות
    val cells = min(total, MAX_HP_CELLS)
    val maxWidth = max(r * 2.4f, 46f)
    val segmentWidth = min(max(r * 0.28f, 6f), (maxWidth - (cells - 1) * gap) / cells)
    val width = cells * segmentWidth + (cells - 1) * gap
    val left = box.cx - width / 2f
    val top = if (above) box.headY - barHeight - r * 0.25f else box.feetY + r * 0.2f

    drawRoundRect(
        color = Color.Black.copy(alpha = 0.55f),
        topLeft = Offset(left - gap * 1.5f, top - gap * 1.5f),
        size = Size(width + gap * 3f, barHeight + gap * 3f),
        cornerRadius = CornerRadius(barHeight * 0.7f)
    )
    val fraction = enemy.hp.toFloat() / total
    val fill = if (fraction > 0.6f) {
        Color(0xFF4CAF50)
    } else if (fraction > 0.34f) {
        Color(0xFFFFC107)
    } else {
        Color(0xFFE53935)
    }
    val lit = fraction * cells
    val corner = CornerRadius(min(barHeight, segmentWidth) * 0.5f)
    for (i in 0 until cells) {
        val at = Offset(left + i * (segmentWidth + gap), top)
        drawRoundRect(Color(0xFF3A0E0E).copy(alpha = 0.6f), at, Size(segmentWidth, barHeight), corner)
        // התא האחרון מתרוקן בהדרגה, כך שכל פגיעה נראית גם כשתא הוא כמה נקודות חיים
        val part = (lit - i).coerceIn(0f, 1f)
        if (part > 0.02f) drawRoundRect(fill, at, Size(segmentWidth * part, barHeight), corner)
    }
}

/** הבבואות של TIME SLOW: היסט (ברוחב המפלצת) ושקיפות */
private val GHOSTS = listOf(-0.62f to 0.3f, 0.62f to 0.3f, -0.32f to 0.5f, 0.32f to 0.5f)

/** הכי הרבה תאים במד החיים שמעל מפלצת */
private const val MAX_HP_CELLS = 10

/** כמה פיקסלים (ברזולוציית הציור) מצמצמים את מסכת העצם: ערך גבוה = הדמות קרובה יותר לעצם */
private const val MASK_SHRINK_PX = 2

/** שחיקה (min) של מסכה, אופקית ואז אנכית. מחוץ למסכה נחשב שקוף. */
private fun erode(alpha: ByteArray, width: Int, height: Int, radius: Int): ByteArray {
    if (radius <= 0) return alpha
    val temp = ByteArray(alpha.size)
    for (y in 0 until height) {
        for (x in 0 until width) {
            var m = 255
            for (d in -radius..radius) {
                val xx = x + d
                val v = if (xx in 0 until width) alpha[y * width + xx].toInt() and 0xFF else 0
                if (v < m) m = v
            }
            temp[y * width + x] = m.toByte()
        }
    }
    val out = ByteArray(alpha.size)
    for (y in 0 until height) {
        for (x in 0 until width) {
            var m = 255
            for (d in -radius..radius) {
                val yy = y + d
                val v = if (yy in 0 until height) temp[yy * width + x].toInt() and 0xFF else 0
                if (v < m) m = v
            }
            out[y * width + x] = m.toByte()
        }
    }
    return out
}

/**
 * מסכות של עצמים שמכסים דמות: רק החלק של כל עצם שקרוב יותר מהרגליים שלה (limit), מעוגל למטמון.
 * בלי limit (אין עומק): המסכה המלאה.
 */
private fun blockerMasks(
    blockers: List<HidingSpot>,
    scene: SceneContext,
    limit: Float,
    maskCache: HashMap<Int, ImageBitmap>,
    depthMaskCache: MutableMap<Long, ImageBitmap>
): List<ImageBitmap> {
    if (!limit.isFinite()) return blockers.map { spot -> maskCache.getOrPut(spot.id) { buildMask(spot) } }
    val bucket = kotlin.math.round(kotlin.math.ln(limit) / DEPTH_BUCKET_STEP).toInt()
    val rounded = kotlin.math.exp(bucket * DEPTH_BUCKET_STEP)
    return blockers.map { spot ->
        val key = (spot.id.toLong() shl 32) or (bucket.toLong() and 0xFFFFFFFFL)
        depthMaskCache.getOrPut(key) { buildMask(spot, scene.analysis, rounded) }
    }
}

/** צעד העיגול של עומק הרגליים (לוגריתמי, כ-4%) למטמון מסכות העומק */
private const val DEPTH_BUCKET_STEP = 0.04f

/**
 * מסכת הציור של עצם. עם maxDepth: רק הפיקסלים של העצם שעומקם קטן ממנו (קרובים יותר מהדמות) נשארים,
 * והשאר שקופים, כך שחלק רחוק של אותו עצם לא חותך את הדמות. לבן עם אלפא רכה (אחרי ליטוש הקצוות).
 */
private fun buildMask(spot: HidingSpot, analysis: com.arsniper.ml.SceneAnalysis? = null, maxDepth: Float = Float.NaN, fillDown: Boolean = false): ImageBitmap {
    val filter = analysis != null && maxDepth.isFinite()
    // drawAlpha מחזיר את המסכה המלוטשת עצמה: מעתיקים לפני שמוחקים בה
    val source = if (filter || fillDown) spot.drawAlpha().copyOf() else spot.drawAlpha()
    if (fillDown) for (x in 0 until spot.drawWidth) {
        var below = false
        for (y in 0 until spot.drawHeight) {
            val i = y * spot.drawWidth + x
            if (below) source[i] = -1 else if ((source[i].toInt() and 0xFF) >= 200) below = true
        }
    }
    if (analysis != null && filter) {
        val s = spot.drawScale
        for (y in 0 until spot.drawHeight) {
            val cy = ((spot.drawY + y) / s).coerceIn(0, analysis.height - 1)
            for (x in 0 until spot.drawWidth) {
                val i = y * spot.drawWidth + x
                if (source[i].toInt() == 0) continue
                val cx = ((spot.drawX + x) / s).coerceIn(0, analysis.width - 1)
                val d = analysis.depth[cy * analysis.width + cx]
                if (d.isFinite() && d >= maxDepth) source[i] = 0
            }
        }
    }
    // מצמצמים מעט את המסכה, כדי שלא יישאר פס רקע בין העצם לדמות
    val alpha = erode(source, spot.drawWidth, spot.drawHeight, MASK_SHRINK_PX)
    val pixels = IntArray(alpha.size)
    for (i in pixels.indices) {
        pixels[i] = ((alpha[i].toInt() and 0xFF) shl 24) or 0x00FFFFFF
    }
    return Bitmap.createBitmap(pixels, spot.drawWidth, spot.drawHeight, Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}

/** מצייר דמות מאחורי עצם: הדמות נמחקת בכל מקום שבו העצם (המסכה המלוטשת) נמצא */
private fun DrawScope.drawFigureBehind(
    drawFigure: DrawScope.() -> Unit,
    spot: HidingSpot,
    mask: ImageBitmap,
    scene: SceneContext,
    clipBottom: Float?
) {
    val mapper = scene.mapper
    val left = mapper.worldX(spot.drawMinX) * size.width
    val top = mapper.worldY(spot.drawMinY) * size.height
    val right = mapper.worldX(spot.drawMaxX) * size.width
    val bottom = mapper.worldY(spot.drawMaxY) * size.height

    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
        if (clipBottom != null) {
            clipRect(0f, 0f, size.width, clipBottom) {
                drawFigure()
            }
        } else {
            drawFigure()
        }
        drawImage(
            image = mask,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(mask.width, mask.height),
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(
                (right - left).roundToInt().coerceAtLeast(1),
                (bottom - top).roundToInt().coerceAtLeast(1)
            ),
            blendMode = BlendMode.DstOut
        )
        canvas.restore()
    }
}

/** מצייר דמות בתוך פתח (חלון): נשאר רק מה שבתוך המסכה של הפתח ומעל האדן */
private fun DrawScope.drawFigureInside(
    drawFigure: DrawScope.() -> Unit,
    spot: HidingSpot,
    mask: ImageBitmap,
    scene: SceneContext,
    sillY: Float
) {
    val mapper = scene.mapper
    val left = mapper.worldX(spot.drawMinX) * size.width
    val top = mapper.worldY(spot.drawMinY) * size.height
    val right = mapper.worldX(spot.drawMaxX) * size.width
    val bottom = mapper.worldY(spot.drawMaxY) * size.height
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
        // בלי קו אדן ישר: החלון בפרספקטיבה (מעוין), והאדן שלו באלכסון. המסכה של החלון חותכת את כל הקצוות,
        // גם את האדן, לפי הקו האמיתי שלו
        // החיתוך בדיוק בגבולות שבהם המסכה מצוירת (מספרים שלמים): אחרת נשארה שורת פיקסלים בין סוף המסכה
        // המעוגל לבין גבול החיתוך, וזה נראה כקו דק מתחת למפלצת
        val dl = left.roundToInt()
        val dt = top.roundToInt()
        val dw = (right - left).roundToInt().coerceAtLeast(1)
        val dh = (bottom - top).roundToInt().coerceAtLeast(1)
        clipRect(dl.toFloat(), dt.toFloat(), (dl + dw).toFloat(), (dt + dh - 1).toFloat()) {
            drawFigure()
        }
        drawImage(
            image = mask,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(mask.width, mask.height),
            dstOffset = IntOffset(dl, dt),
            dstSize = IntSize(dw, dh),
            blendMode = BlendMode.DstIn
        )
        canvas.restore()
    }
}

/** כמו drawFigureBehind, אבל לכמה עצמים בבת אחת: הדמות נמחקת בכל מקום שבו אחד מהעצמים הקרובים נמצא */
private fun DrawScope.drawFigureBehindAll(
    drawFigure: DrawScope.() -> Unit,
    spots: List<HidingSpot>,
    masks: List<ImageBitmap>,
    scene: SceneContext,
    clipBottom: Float? = null
) {
    val mapper = scene.mapper
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
        if (clipBottom != null) clipRect(0f, 0f, size.width, clipBottom) { drawFigure() } else drawFigure()
        for (i in spots.indices) {
            val spot = spots[i]
            val mask = masks[i]
            val left = mapper.worldX(spot.drawMinX) * size.width
            val top = mapper.worldY(spot.drawMinY) * size.height
            val right = mapper.worldX(spot.drawMaxX) * size.width
            val bottom = mapper.worldY(spot.drawMaxY) * size.height
            drawImage(
                image = mask,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(mask.width, mask.height),
                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                dstSize = IntSize(
                    (right - left).roundToInt().coerceAtLeast(1),
                    (bottom - top).roundToInt().coerceAtLeast(1)
                ),
                blendMode = BlendMode.DstOut
            )
        }
        canvas.restore()
    }
}

/** צובע בגוון כהה/בהיר יותר, לפי התאורה בתמונה */
private fun Color.shaded(factor: Float): Color = Color(
    red = (red * factor).coerceIn(0f, 1f),
    green = (green * factor).coerceIn(0f, 1f),
    blue = (blue * factor).coerceIn(0f, 1f),
    alpha = alpha
)

/**
 * דמות אדם פשוטה (גיבוי כשאין ספרייטים). center = מרכז ההיט; הרגליים ב-center.y + r, והראש ב-center.y - 1.2r.
 * הצבעים מוכהים או מובהרים לפי התאורה בתמונה (shade), ויש צל מתחת לרגליים.
 * הליכה: הרגליים והידיים מתנדנדות בניגוד זו לזו, והגוף עולה ויורד קלות עם כל צעד.
 */
/** צל רך על הרצפה: שמאל-ימין רחב, כהה במרכז ונמוג בקצוות (אליפסה מתוחה עם מעבר צבע) */
private fun DrawScope.drawGroundShadow(cx: Float, cy: Float, width: Float, height: Float, alpha: Float) {
    if (width <= 0f || height <= 0f) return
    val a = alpha.coerceIn(0f, 1f)
    withTransform({
        translate(cx, cy)
        scale(1f, height / (width / 2f), pivot = Offset.Zero)
    }) {
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                0f to Color.Black.copy(alpha = a),
                0.6f to Color.Black.copy(alpha = a * 0.7f),
                1f to Color.Transparent,
                center = Offset.Zero,
                radius = width / 2f
            ),
            radius = width / 2f,
            center = Offset.Zero
        )
    }
}

private fun DrawScope.drawPerson(center: Offset, r: Float, shade: Float, shadow: Boolean, gait: Gait) {
    val cx = center.x
    val feetY = center.y + r

    // צל על הקרקע, בדיוק מתחת לרגליים (נשאר על הקרקע גם כשהגוף עולה)
    if (shadow) {
        drawGroundShadow(cx, feetY - r * 0.02f, r * 1.9f, r * 0.42f, 0.6f)
    }

    val swingSin = sin(gait.phase)
    // קפיצה קלה בכל צעד (פעמיים במחזור), רק בזמן הליכה
    val bob = abs(swingSin) * 0.05f * r * gait.swing
    val cy = center.y - bob
    val legAngle = 26f * gait.swing * swingSin
    val armAngle = 22f * gait.swing * swingSin

    val cloth = Color(0xFF4A5D68).shaded(shade)
    val clothDark = Color(0xFF263238).shaded(shade)
    val skin = Color(0xFFD2A67F).shaded(shade)
    val line = Color(0xFF10181C)
    val stroke = Stroke(width = r * 0.05f)

    // רגליים: מסתובבות סביב הירך, אחת קדימה ואחת אחורה
    for (side in listOf(-1f, 1f)) {
        val topLeft = Offset(if (side < 0) cx - r * 0.36f else cx + r * 0.06f, cy + r * 0.15f)
        val legSize = Size(r * 0.3f, r * 0.85f)
        val hip = Offset(topLeft.x + legSize.width / 2f, topLeft.y)
        rotate(degrees = legAngle * side, pivot = hip) {
            drawRoundRect(clothDark, topLeft, legSize, CornerRadius(r * 0.08f))
            drawRoundRect(line, topLeft, legSize, CornerRadius(r * 0.08f), stroke)
        }
    }

    // ידיים: מתנדנדות בניגוד לרגל שבאותו צד, סביב הכתף
    for (side in listOf(-1f, 1f)) {
        val topLeft = Offset(if (side < 0) cx - r * 0.6f else cx + r * 0.42f, cy - r * 0.5f)
        val armSize = Size(r * 0.18f, r * 0.68f)
        val shoulder = Offset(topLeft.x + armSize.width / 2f, topLeft.y)
        rotate(degrees = -armAngle * side, pivot = shoulder) {
            drawRoundRect(cloth, topLeft, armSize, CornerRadius(r * 0.09f))
            drawRoundRect(line, topLeft, armSize, CornerRadius(r * 0.09f), stroke)
            drawCircle(skin, r * 0.1f, Offset(topLeft.x + r * 0.09f, cy + r * 0.22f))
        }
    }

    // גוף
    val torsoTopLeft = Offset(cx - r * 0.44f, cy - r * 0.55f)
    val torsoSize = Size(r * 0.88f, r * 0.8f)
    drawRoundRect(cloth, torsoTopLeft, torsoSize, CornerRadius(r * 0.22f))
    drawRoundRect(line, torsoTopLeft, torsoSize, CornerRadius(r * 0.22f), stroke)

    // ראש וכובע
    val headCenter = Offset(cx, cy - r * 0.9f)
    drawCircle(skin, r * 0.3f, headCenter)
    drawCircle(line, r * 0.3f, headCenter, style = stroke)
    val capTopLeft = Offset(cx - r * 0.33f, cy - r * 1.22f)
    val capSize = Size(r * 0.66f, r * 0.24f)
    drawRoundRect(clothDark, capTopLeft, capSize, CornerRadius(r * 0.12f))
    drawRoundRect(line, capTopLeft, capSize, CornerRadius(r * 0.12f), stroke)
}
/** נשימה בקור (טונדרה): אדים קטנים שעולים מהפה של המפלצת כל כמה שניות, עם הסחה קלה */
private fun DrawScope.drawBreath(box: MonsterBox, id: Int, time: Float) {
    val height = box.feetY - box.headY
    val period = 2.6f
    val t = (time + id * 0.83f) % period
    val life = 1.5f
    if (t > life) return
    val p = t / life
    val mouth = Offset(box.cx + box.halfWidth * 0.12f, box.headY + height * 0.52f)
    for (i in 0 until 3) {
        val q = (p - i * 0.12f).coerceIn(0f, 1f)
        if (q <= 0f) continue
        val rise = height * (0.10f + 0.35f * q)
        val drift = box.halfWidth * (0.15f + 0.55f * q) * (if (id % 2 == 0) 1f else -1f)
        val c = Offset(mouth.x + drift + sin((time + i) * 2f) * box.halfWidth * 0.04f, mouth.y - rise)
        val rad = height * (0.07f + 0.13f * q)
        val a = 0.32f * (1f - q) * (1f - 0.25f * i)
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = a), Color.Transparent),
                center = c,
                radius = rad
            ),
            radius = rad,
            center = c
        )
    }
}
