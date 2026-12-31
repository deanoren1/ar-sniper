package com.arsniper.game.engine

import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.model.EnemyState
import com.arsniper.game.model.Vec2
import com.arsniper.ml.Ade20kClasses
import com.arsniper.game.spots.HidingSpot
import com.arsniper.game.spots.SpotKind
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** תוצאת ירייה */
sealed interface FireResult {
    data class Hit(val enemy: Enemy) : FireResult
    data object Miss : FireResult
}

/** כמה רדיוסים מתחת לאדן החלון נמצא מרכז האויב כשהוא מוסתר (גם ל-EnemyLayer) */
const val WINDOW_HIDE_OFFSET = 1.3f

/**
 * מנוע המשחק: Kotlin טהור, בלי תלות ב-Android.
 * הכוונת והאויבים בקואורדינטות עולם מנורמלות (0..1) ביחס למסך.
 */
class GameEngine(
    /** מהירות מלאה: חלק מרוחב העולם בשנייה (ב-zoom=1) */
    private val crosshairSpeed: Float = 0.4f,
    private val random: Random = Random.Default
) {

    private var nextEnemyId: Int = 1

    /** כמה זמן (שניות) כל דמות הולכת נתקעה במקום (מסתובבת בלי להתקדם); מי שנתקעה זמן רב מוסרת */
    private val stuckTime = HashMap<Int, Float>()
    private val turnScore = HashMap<Int, Float>()
    private var scene: SceneContext? = null

    /** הסצנה הנוכחית (לשחקן האוטומטי של בדיקת השלבים) */
    val currentScene: SceneContext? get() = scene

    /** מחליף רק את הסצנה (מחבואים חדשים) באמצע משחק, בלי לאפס כיול, קרקע ודמויות */
    /**
     * כמה רצפה יש לרוחב בגובה הרגליים של הבוס (feetY): מחזיר [min,max] של x סביב האמצע שבו יש רצפה,
     * כדי שהבוס יצעד רק על הרצפה שבתמונה. בלי ניתוח: טווח קטן באמצע.
     */
    fun floorSpan(feetY: Float): Pair<Float, Float> {
        val ctx = scene ?: return 0.38f to 0.62f
        val ys = floatArrayOf(feetY - 0.04f, feetY, feetY + 0.03f).map { it.coerceIn(0.05f, 0.97f) }
        fun floorAt(x: Float) = ys.any { ctx.isWalkable(x, it) }
        var lo = 0.5f
        var gap = 0
        var x = 0.5f
        while (x > 0.05f) { x -= 0.01f; if (floorAt(x)) { lo = x; gap = 0 } else if (++gap > 4) break }
        var hi = 0.5f
        gap = 0
        x = 0.5f
        while (x < 0.95f) { x += 0.01f; if (floorAt(x)) { hi = x; gap = 0 } else if (++gap > 4) break }
        return lo to hi
    }

    /**
     * גובה הרגליים של בוס הפורטל: השורה הראשונה (מלמעלה, בין 0.68 ל-0.88) שבה יש רצפה באמצע המסך,
     * קצת פנימה לתוך הרצפה. בלי ניתוח: 0.73 (המיקום הקבוע הקודם)
     */
    fun floorFeetY(): Float {
        val ctx = scene ?: return 0.73f
        var y = 0.68f
        while (y <= 0.88f) {
            val ok = floatArrayOf(0.44f, 0.5f, 0.56f).count { x -> ctx.isWalkable(x, y) && ctx.isWalkable(x, y + 0.03f) } >= 2
            // לא על קצה הרצפה הרחוק: הבוס גדול וקרוב, ולכן הרגליים עמוק בתוך הרצפה (אחרת נראה מרחף)
            if (ok) {
                var feet = maxOf(y + 0.08f, 0.77f)
                while (feet > y + 0.03f && !ctx.isWalkable(0.5f, feet)) feet -= 0.01f
                return feet.coerceIn(0.74f, 0.88f)
            }
            y += 0.01f
        }
        return 0.77f
    }

    /**
     * כניסה רחוקה של בוס הפורטל: הרגליים בקצה הרחוק של הרצפה שבאמצע המסך (הרצפה רציפה מהמקום הסופי שלו),
     * והגודל לפי הפרספקטיבה (רחוק = קטן). מחזיר (רגליים, רדיוס), או null אם אין רצפה רחוקה מספיק.
     */
    fun farBossStart(closeFeet: Float, closeRadius: Float): Pair<Float, Float>? {
        val ctx = scene ?: return null
        fun floorRow(y: Float) = floatArrayOf(0.44f, 0.5f, 0.56f).count { x -> ctx.isWalkable(x, y) } >= 2
        // עולים מהמקום הסופי כל עוד יש רצפה (פער קטן, כמו שלולית או צל, לא עוצר)
        var top = closeFeet
        var y = closeFeet
        var gap = 0
        while (y > 0.2f) {
            y -= 0.01f
            if (floorRow(y)) { top = y; gap = 0 } else if (++gap > 3) break
        }
        val horizon = ctx.mapper.worldY(ground.horizon)
        val below = closeFeet - horizon
        if (below < 0.1f) return null
        // לא ממש על הקצה: קצת פנימה לרצפה
        var far = top + 0.03f
        var radius = closeRadius * (far - horizon) / below
        // קטן מדי לא רואים ולא פוגעים: לא פחות מ-40% מהגודל הסופי
        val minRadius = closeRadius * 0.4f
        if (radius < minRadius) {
            radius = minRadius
            far = horizon + below * minRadius / closeRadius
        }
        if (closeFeet - far < 0.08f) return null
        return far to radius
    }

    fun swapScene(scene: SceneContext?) {
        this.scene = scene
    }

    /** מגדיר את הסצנה (או null אם אין ניתוח: אז האויבים עומדים במקומות אקראיים) */
    fun configure(scene: SceneContext?) {
        this.scene = scene
        stuckTime.clear()
        turnScore.clear()
        spotUses.clear()
        peekCounts.clear()
        this.scale = if (scene != null) calibrateScale(scene) else DEFAULT_SCALE
        this.ground = if (scene != null) GroundModel.fit(scene) else GroundModel.default()
    }

    /** מודל הקרקע: גודל אדם לפי מיקום הרגליים בתמונה (פרספקטיבה) */
    private var ground: GroundModel = GroundModel.default()

    /** כמה גדול אדם בתמונה הזו: מכויל לפי עצמים שמוכר גובהם האמיתי (רכב, שולחן, דלת...) */
    private var scale: Float = DEFAULT_SCALE

    /**
     * מכייל את קנה המידה של הסצנה: לכל עצם מוכר, גובה בתמונה * עומק / גובה אמיתי נותן את
     * המקדם k, ואז גובה אדם בתמונה = k * 1.7 / עומק. לוקחים חציון כדי שטעויות בודדות לא ישפיעו.
     * אם אין מספיק עצמים מוכרים, משתמשים בערך ברירת מחדל.
     */
    private fun calibrateScale(ctx: SceneContext): Float {
        val samples = ArrayList<Float>()
        for (spot in ctx.spots) {
            val name = Ade20kClasses.NAMES.getOrNull(spot.classIndex) ?: continue
            val real = REAL_HEIGHTS[name] ?: continue
            if (spot.depth.isNaN() || spot.depth < 0.8f) continue
            // עצם שנחתך בקצה התמונה נראה נמוך מדי
            if (spot.minX < 0.01f || spot.maxX > 0.99f || spot.minY < 0.01f || spot.maxY > 0.99f) continue
            samples.add((spot.maxY - spot.minY) * spot.depth / real)
        }
        if (samples.size < 2) return DEFAULT_SCALE
        samples.sort()
        return samples[samples.size / 2].coerceIn(MIN_SCALE, MAX_SCALE)
    }

    /**
     * input: כיוון ה-joystick (-1..1 בכל ציר)
     * aspect: רוחב המסך חלקי גובהו, כדי שהמהירות תהיה זהה פיזית בשני הצירים
     * zoom: ככל שמתקרבים, הכוונת איטית יותר (כיוון מדויק)
     */
    fun moveCrosshair(
        current: Vec2,
        input: Vec2,
        dtSeconds: Float,
        aspect: Float,
        zoom: Float = 1f,
        viewAspect: Float = aspect
    ): Vec2 {
        val dt = dtSeconds.coerceAtMost(0.05f)
        val speed = crosshairSpeed / zoom.coerceAtLeast(1f)
        val dx = input.x * speed * dt * viewAspect / aspect
        val dy = input.y * speed * dt * viewAspect
        return Vec2(
            (current.x + dx).coerceIn(0f, 1f),
            (current.y + dy).coerceIn(0f, 1f)
        )
    }

    /** ירייה: מחזירה את האויב שנפגע, או Miss אם פספסנו */
    fun fire(
        crosshair: Vec2,
        enemies: List<Enemy>,
        aspect: Float
    ): FireResult {
        val target = enemies.firstOrNull {
            HitDetector.isHit(crosshair, it, aspect, scene)
        }
        return if (target != null) FireResult.Hit(target) else FireResult.Miss
    }

    // ---------------------------------------------------------------
    // התנהגות אויבים
    // ---------------------------------------------------------------

    /** מקדם את כל האויבים החיים בפריים אחד */
    fun update(enemies: List<Enemy>, dtSeconds: Float): List<Enemy> {
        val dt = dtSeconds.coerceAtMost(0.05f)
        // דמות שיצאה מהעולם (הלכה אל מחוץ לתמונה) מוסרת, ובהמשך תיכנס דמות חדשה
        frameEnemies = enemies
        return enemies.mapNotNull { enemy ->
            if (!enemy.isAlive) {
                enemy
            } else {
                when (enemy.kind) {
                    EnemyKind.Peek, EnemyKind.Window -> stepPeeker(enemy, dt)
                    EnemyKind.Open -> stepOpen(enemy, dt, enemies)
                    EnemyKind.Static -> enemy
                }
            }
        }
    }

    private fun stepPeeker(enemy: Enemy, dt: Float): Enemy = when (enemy.state) {
        EnemyState.Hidden -> {
            val timer = enemy.timer - dt
            if (timer <= 0f) enemy.copy(state = EnemyState.Peeking, timer = 0f)
            else enemy.copy(timer = timer)
        }

        EnemyState.Peeking -> {
            val exposure = min(enemy.exposure + dt / PEEK_SECONDS, 1f)
            val moved = enemy.copy(exposure = exposure, position = placeAt(enemy, exposure))
            if (exposure >= 1f) {
                // צליפה בחלונות: הצצה קצרה, צריך לזהות ולירות מהר
                moved.copy(state = EnemyState.Exposed, timer = if (windowSniper) randomBetween(0.8f, 1.4f) else randomBetween(1.0f, 1.8f))
            } else {
                moved
            }
        }

        EnemyState.Exposed -> {
            val timer = enemy.timer - dt
            if (timer <= 0f) enemy.copy(state = EnemyState.Retreating, timer = 0f)
            else enemy.copy(timer = timer)
        }

        EnemyState.Retreating -> {
            val exposure = (enemy.exposure - dt / RETREAT_SECONDS).coerceAtLeast(0f)
            val moved = enemy.copy(exposure = exposure, position = placeAt(enemy, exposure))
            if (exposure <= 0f) {
                // אחרי שהסתתר: אחרי 2-3 הצצות עובר למחבוא אחר (לא צץ שוב ושוב מאותו מקום),
                // ובין לבין לפעמים מציץ מהצד השני של אותו מחבוא
                val peeks = (peekCounts[enemy.id] ?: 0) + 1
                peekCounts[enemy.id] = peeks
                val moveAway = enemy.kind == EnemyKind.Peek && peeks >= 2 && random.nextFloat() < (if (peeks >= 3) 1f else 0.5f)
                var relocated: Enemy? = null
                if (moveAway) {
                    relocated = spawnCover(frameEnemies.filter { it.id != enemy.id }, avoidSpot = enemy.spot?.id)
                    if (relocated != null) peekCounts[enemy.id] = 0
                }
                if (relocated == null && enemy.kind == EnemyKind.Peek && random.nextFloat() < 0.5f) {
                    relocated = enemy.spot?.let { spawnAtSpot(it) }
                }
                if (relocated != null) {
                    // אותה מפלצת במקום אחר: שומרת על החיים שנשארו לה
                    relocated.copy(
                        id = enemy.id, timer = randomBetween(1.0f, 2.5f),
                        maxHp = enemy.maxHp, hp = enemy.hp, hurtAt = enemy.hurtAt, sizeScale = enemy.sizeScale
                    )
                } else {
                    moved.copy(state = EnemyState.Hidden, timer = if (windowSniper) randomBetween(0.8f, 2.6f) else randomBetween(1.2f, 3.0f))
                }
            } else {
                moved
            }
        }

        else -> enemy
    }

    /** כמה פריימים רצופים כל דמות עומדת מחוץ לקרקע (לאיתור מפלצת על קיר) */
    private val offGroundFrames = HashMap<Int, Int>()

    private fun stepOpen(enemy: Enemy, dt: Float, all: List<Enemy>): Enemy? {
        val hiding = enemy.spot
        if (hiding != null) return stepEmerging(enemy, hiding, dt)
        if (enemy.leap > 0f) return stepLeap(enemy, dt)
        // הגנה: דמות שעומדת על משהו שאינו קרקע (קיר, עמוד) מוסרת, ובמקומה תיווצר חדשה במקום תקין.
        // תנועה לא מכניסה דמות לשם (כל צעד נבדק), אז זה רק תופס שגיאות מיקום בהיווצרות.
        scene?.let { ctx ->
            val x = enemy.position.x
            if (x >= EDGE_BAND && x <= 1f - EDGE_BAND && !groundOrLowCover(ctx, x, enemy.position.y + enemy.radius, enemy.radius)) {
                offGroundFrames[enemy.id] = (offGroundFrames[enemy.id] ?: 0) + 1
                if ((offGroundFrames[enemy.id] ?: 0) > OFF_GROUND_FRAMES) {
                    offGroundFrames.remove(enemy.id)
                    return null
                }
            } else {
                offGroundFrames.remove(enemy.id)
            }
        }
        // מפלצת בלונים בלי בלונים: מוממת על הקרקע, לא זזה
        if (Hover.isGrounded(enemy)) return stepGrounded(enemy, dt)

        val timer = enemy.timer - dt
        return when (enemy.state) {
            EnemyState.Idle -> {
                if (timer <= 0f) {
                    enemy.copy(
                        state = EnemyState.Walking,
                        timer = randomBetween(1.5f, 4f),
                        dirY = pickDepthDirection(enemy)
                    )
                } else {
                    enemy.copy(timer = timer)
                }
            }

            EnemyState.Walking -> {
                val moved = moveAlongGround(enemy, WALK_SPEED, dt, all) ?: return null
                if (isStuck(enemy, moved, dt)) return null
                if (timer <= 0f) {
                    if (random.nextFloat() < 0.3f) {
                        moved.copy(state = EnemyState.Running, timer = randomBetween(0.8f, 1.6f))
                    } else {
                        moved.copy(state = EnemyState.Idle, timer = randomBetween(0.5f, 1.5f))
                    }
                } else {
                    moved.copy(timer = timer)
                }
            }

            EnemyState.Running -> {
                val moved = moveAlongGround(enemy, RUN_SPEED, dt, all) ?: return null
                if (isStuck(enemy, moved, dt)) return null
                if (timer <= 0f) {
                    moved.copy(state = EnemyState.Walking, timer = randomBetween(1.5f, 3f))
                } else {
                    moved.copy(timer = timer)
                }
            }

            else -> enemy
        }
    }

    /**
     * מפלצת שנפלה (בלי בלונים) לא הולכת. אבל אם נפלה בקצה המסך או מאחורי עצם, אי אפשר לפגוע בה והגל לא נגמר לעולם:
     * היא נגררת לכיוון האמצע עד שרואים אותה. אם גם באמצע היא מוסתרת, היא מוסרת ובמקומה נכנסת אחרת
     */
    private fun stepGrounded(enemy: Enemy, dt: Float): Enemy? {
        val ctx = scene
        val x = enemy.position.x
        val still = enemy.copy(state = EnemyState.Idle, timer = 1f)
        val atEdge = x < GROUNDED_EDGE || x > 1f - GROUNDED_EDGE
        if (!atEdge && (ctx == null || !hiddenByNearer(ctx, x, enemy.position.y + enemy.radius, enemy.radius))) return still
        if (!atEdge && kotlin.math.abs(x - 0.5f) < 0.02f) return null
        val step = (if (x < 0.5f) 1f else -1f) * enemy.radius * WALK_SPEED * dt / (ctx?.mapper?.screenAspect ?: 2f)
        return still.copy(position = Vec2(x + step, enemy.position.y))
    }

    /**
     * האם הדמות תקועה: לא התקדמה בפריים הזה (רק הסתובבה) כבר זמן רב, למשל כשהיא צמודה לעצם
     * וכל צעד לשני הכיוונים נחסם. דמות תקועה מוסרת, ובמקומה תיכנס אחרת.
     */
    private fun isStuck(before: Enemy, after: Enemy, dt: Float): Boolean {
        // ריצוד בקצה: צעד אחד, חסימה, הסתובבות, צעד חזרה, חסימה... המיקום משתנה אז הבדיקה הרגילה לא תופסת. סופרים הסתובבויות
        val score = max((turnScore[before.id] ?: 0f) - dt * 2f, 0f) +
            if (after.direction != before.direction) 1f else 0f
        if (score >= TURN_STUCK_SCORE) {
            turnScore.remove(before.id)
            stuckTime.remove(before.id)
            return true
        }
        if (score > 0f) turnScore[before.id] = score else turnScore.remove(before.id)
        if (after.position != before.position || after.radius != before.radius) {
            stuckTime.remove(before.id)
            return false
        }
        val total = (stuckTime[before.id] ?: 0f) + dt
        if (total >= STUCK_SECONDS) {
            stuckTime.remove(before.id)
            return true
        }
        stuckTime[before.id] = total
        return false
    }

    /**
     * דמות שיוצאת מאחורי עצם: קודם מחכה מוסתרת (Idle), ואז הולכת החוצה בכיוון קבוע.
     * ברגע שהיא כולה מחוץ לעצם היא נעשית דמות רגילה.
     */
    private fun stepEmerging(enemy: Enemy, spot: HidingSpot, dt: Float): Enemy {
        if (enemy.state == EnemyState.Idle) {
            val timer = enemy.timer - dt
            return if (timer <= 0f) {
                enemy.copy(state = EnemyState.Walking, timer = 0f)
            } else {
                enemy.copy(timer = timer)
            }
        }
        val ctx = scene
        val aspect = ctx?.mapper?.screenAspect ?: 2f
        val step = enemy.direction * enemy.radius * WALK_SPEED * dt / aspect
        val newX = enemy.position.x + step
        val moved = enemy.copy(
            position = Vec2(newX, enemy.position.y),
            phase = enemy.phase + WALK_SPEED * dt * PHASE_PER_RADIUS
        )
        if (ctx == null) return moved.copy(spot = null)
        val half = FIGURE_HALF_WIDTH * enemy.radius / aspect
        val yTop = enemy.position.y - 1.2f * enemy.radius
        val yBottom = enemy.position.y + enemy.radius
        val stillBehind = coverage(ctx, spot, newX - half, newX + half, yTop, yBottom) > 0.02f
        return if (stillBehind) {
            moved
        } else {
            moved.copy(spot = null, state = EnemyState.Walking, timer = randomBetween(1.5f, 4f))
        }
    }

    /**
     * בוחר לאן הדמות הולכת בעומק: מתקרבת, מתרחקת או לרוחב. מעדיף להישאר בתוך הרצפה הנראית:
     * קרוב מאוד לתחתית המסך (או קרוב לאופק) מכוון בחזרה פנימה.
     */
    /** באוויר, בדרך מצד המסך אל נקודת הנחיתה: בלי בדיקות קרקע */
    private fun stepLeap(enemy: Enemy, dt: Float): Enemy {
        val left = enemy.leap - dt / LEAP_SECONDS
        val land = enemy.peekPos.x
        if (left <= 0f) {
            return enemy.copy(
                position = enemy.position.copy(x = land), leap = 0f, state = EnemyState.Walking,
                timer = randomBetween(2.5f, 4.5f), dirY = pickDepthDirection(enemy)
            )
        }
        val x = land + (enemy.hidePos.x - land) * left
        return enemy.copy(position = enemy.position.copy(x = x), leap = left)
    }

    private fun pickDepthDirection(enemy: Enemy): Float {
        val ctx = scene ?: return 0f
        val feetPhoto = ctx.mapper.photoY(enemy.position.y + enemy.radius)
        // קרוב מאוד למצלמה: ממשיך לרוחב (לא מסתובב עם הגב לשחקן)
        if (feetPhoto > 0.85f) return 0f
        if (feetPhoto - ground.horizon < 0.12f) return 1f
        val roll = random.nextFloat()
        // רחוקה (קטנה): כמעט תמיד ממשיכה להתקרב לשחקן
        val far = enemy.radius * FIGURE_HEIGHT_RADII < ADVANCE_HEIGHT
        return if (roll < (if (far) 0.95f else 0.65f)) 1f else if (roll < 0.72f) -1f else 0f
    }

    /**
     * הולך על הקרקע, לרוחב ואולי גם לעומק. בהליכה לעומק הרגליים עולות או יורדות במסך, והגודל משתנה
     * לפי הפרספקטיבה. אם הצעד הבא לא על קרקע, מאחורי עצם קרוב יותר, או בתוך דמות אחרת: מסתובב.
     * ליד קצה העולם אין בדיקות: כך דמות נכנסת מהקצה, ויוצאת ממנו (ואז מחזיר null: הוסרה).
     */
    private fun moveAlongGround(enemy: Enemy, speedInRadii: Float, dt: Float, all: List<Enemy>): Enemy? {
        val ctx = scene
        val aspect = ctx?.mapper?.screenAspect ?: 2f
        val halfWidth = FIGURE_HALF_WIDTH * enemy.radius / aspect
        val lateral = if (enemy.dirY != 0f) DEPTH_WALK_LATERAL else 1f
        val stepX = enemy.direction * lateral * enemy.radius * speedInRadii * dt / aspect
        val newX = enemy.position.x + stepX
        if ((enemy.direction > 0f && newX > 1f + halfWidth) || (enemy.direction < 0f && newX < -halfWidth)) {
            return null
        }
        val phase = enemy.phase + speedInRadii * dt * PHASE_PER_RADIUS

        var newFeetY = enemy.position.y + enemy.radius
        var newRadius = enemy.radius
        if (ctx != null && enemy.dirY != 0f) {
            val mapper = ctx.mapper
            val feetPhoto = mapper.photoY(newFeetY)
            val above = max(feetPhoto - ground.horizon, 0.02f)
            val dPhoto = enemy.dirY * DEPTH_SPEED * above * max(above, MIN_DEPTH_PACE) * (speedInRadii / WALK_SPEED) * dt
            val newFeetPhoto = feetPhoto + dPhoto
            // יציאה מהמסך בתחתית, ובקצה הרחוק מסתובבים
            if (mapper.worldY(newFeetPhoto) > 0.97f) return null
            if (newFeetPhoto - ground.horizon < MIN_ABOVE_HORIZON) {
                return enemy.copy(dirY = 1f)
            }
            newFeetY = mapper.worldY(newFeetPhoto)
            newRadius = radiusForFeet(newFeetY) * enemy.sizeScale
            // דמות שהולכת לעבר המצלמה לא נהיית ענקית: מגיעה לגודל מקסימלי ומסתובבת בחזרה
            // הגיעה לגודל המקסימלי: ממשיכה לרוחב, לא מסתובבת והולכת עם הגב לשחקן
            if (enemy.dirY > 0f && newRadius * FIGURE_HEIGHT_RADII > MAX_WALK_HEIGHT) {
                return enemy.copy(dirY = 0f)
            }
        }

        val inEdgeBand = newX < EDGE_BAND || newX > 1f - EDGE_BAND
        val canStep: Boolean = if (inEdgeBand) {
            true
        } else if (ctx != null) {
            // צריך קרקע, ולא להיכנס מאחורי עצם שקרוב אלינו יותר, ולא לדחוף דמות אחרת
            groundOrLowCover(ctx, newX, newFeetY, newRadius) &&
                !hiddenByNearer(ctx, newX, newFeetY, newRadius) &&
                (!overUnmasked(ctx, newX, newFeetY, newRadius) || overUnmasked(ctx, enemy.position.x, enemy.position.y + enemy.radius, enemy.radius)) &&
                !blockedByOther(enemy, newX, all, aspect)
        } else {
            newX >= 0.05f && newX <= 0.95f
        }
        return if (canStep) {
            enemy.copy(
                position = Vec2(newX, newFeetY - newRadius),
                radius = newRadius,
                phase = phase
            )
        } else if (ctx != null && enemy.dirY > 0f && enemy.radius * FIGURE_HEIGHT_RADII < ADVANCE_HEIGHT &&
            groundOrLowCover(ctx, enemy.position.x, newFeetY, newRadius) &&
            !hiddenByNearer(ctx, enemy.position.x, newFeetY, newRadius) &&
            !overUnmasked(ctx, enemy.position.x, newFeetY, newRadius) &&
            !blockedByOther(enemy, enemy.position.x, all, aspect)
        ) {
            // הצד חסום (משקוף, קיר) אבל קדימה פנוי: ממשיכה ישר אל השחקן, ולא נשארת להסתובב בפתח הדלת
            enemy.copy(position = Vec2(enemy.position.x, newFeetY - newRadius), radius = newRadius, phase = phase)
        } else {
            // חסום: מסתובבת לצד השני; מי שהלכה אל המצלמה ממשיכה לרוחב ולא חוזרת עם הגב
            enemy.copy(direction = -enemy.direction, dirY = if (enemy.dirY > 0f) 0f else -enemy.dirY)
        }
    }

    /** האם הצעד מקרב אותנו לדמות אחרת עד כדי חפיפה (רק כשהמרחק קטן מסכום הגדלים וגם קטן יותר מקודם) */
    private fun blockedByOther(enemy: Enemy, newX: Float, all: List<Enemy>, aspect: Float): Boolean {
        for (other in all) {
            if (other.id == enemy.id || !other.isAlive) continue
            if (other.kind == EnemyKind.Open) {
                if (other.spot != null && other.state == EnemyState.Idle) continue
            } else if (other.exposure < 0.3f) {
                continue
            }
            val limit = 1.05f * (enemy.radius + other.radius)
            val dy = (enemy.position.y + enemy.radius) - (other.position.y + other.radius)
            val dxOld = (enemy.position.x - other.position.x) * aspect
            val dxNew = (newX - other.position.x) * aspect
            val dOld = sqrt(dxOld * dxOld + dy * dy)
            val dNew = sqrt(dxNew * dxNew + dy * dy)
            if (dNew < limit && dNew < dOld) return true
        }
        return false
    }

    private fun placeAt(enemy: Enemy, exposure: Float): Vec2 {
        val t = exposure * exposure * (3f - 2f * exposure) // תנועה חלקה
        return Vec2(
            enemy.hidePos.x + (enemy.peekPos.x - enemy.hidePos.x) * t,
            enemy.hidePos.y + (enemy.peekPos.y - enemy.hidePos.y) * t
        )
    }

    // ---------------------------------------------------------------
    // יצירת אויבים
    // ---------------------------------------------------------------

    /** CO-OP: the side the next monster should come on: -1 left, 1 right, 0 = anywhere */
    var wantedSide: Int = 0

    /**
     * משלים את רשימת האויבים עד targetCount אויבים חיים.
     * אויבים מתים מוסרים, וחדשים נוצרים: בערך 60% מציצים/חלונות (אם יש מחבואים), השאר גלויים.
     */
    fun replenish(
        current: List<Enemy>,
        targetCount: Int,
        @Suppress("UNUSED_PARAMETER") aspect: Float,
        openOnly: Boolean = false
    ): List<Enemy> {
        val result = current.filter { it.isAlive }.toMutableList()
        var failures = 0
        var wrongSide = 0
        while (result.size < targetCount && failures < 12) {
            // openOnly: הבאה בתור מעופפת או מפלצת בלונים, שלא נכנסת למחבוא. בלי זה המנוע הציע לה מחבוא שוב ושוב והגל נתקע
            val enemy = if (openOnly && scene != null) (if (windowSniper) null else spawnEntrant(result)) else spawnOne(result, targetCount)
            // a few tries to get the wanted side; a photo with hiding places on one side only still gets its monsters
            if (enemy != null && wantedSide != 0 && wrongSide < 10 && (enemy.position.x >= 0.5f) != (wantedSide > 0)) {
                wrongSide++
                enemy.spot?.let { sp -> spotUses[sp.id]?.let { spotUses[sp.id] = it - 1 } }
                continue
            }
            if (enemy != null) result.add(enemy) else failures++
        }
        return result
    }

    /**
     * מצב צליפה בחלונות (עולם העננים): מפלצות רק בחלונות, גם בקומות גבוהות וגם קטנות ורחוקות (צריך זום),
     * הצצות קצרות יותר, ובלי מפלצות שהולכות על הרצפה.
     */
    var windowSniper: Boolean = false
    private var windowMisses = 0

    /**
     * בגלים רגילים: איזה חלק מהמפלצות מציץ מחלונות (גם בקומות גבוהות, קטנות ורחוקות, צריך זום).
     * רק אם יש בתמונה חלונות מתאימים; אחרת הן פשוט מופיעות כרגיל
     */
    var windowShare: Float = 0.25f

    /** כמה חלונות בתמונה מתאימים לצליפה (מפלצת נכנסת בהם, לא מוסתרים בממשק): לפחות 2 = אפשר גל חלונות */
    fun usableWindowCount(): Int = usableWindowCountOrNull() ?: 0

    /** כמה מחבואים בתמונה באמת עובדים (מחסות וחלונות שמפלצת נכנסת בהם ונראית). לטיפ אחרי צילום */
    fun usableHideoutCount(): Int {
        val ctx = scene ?: return 0
        return ctx.spots.count { spot -> !spot.coverOnly && (0 until 8).any { spawnAtSpot(spot, sniper = false) != null } }
    }

    /** כמו usableWindowCount, אבל null כל עוד אין סצנה (עוד לא אפשר לדעת) */
    fun usableWindowCountOrNull(): Int? {
        val ctx = scene ?: return null
        var count = 0
        for (spot in ctx.spots) {
            if (spot.kind != SpotKind.WINDOW) continue
            // המיקום בתוך החלון אקראי: כמה ניסיונות לכל חלון
            if ((0 until 4).any { spawnAtSpot(spot, sniper = true) != null }) count++
        }
        return count
    }

    private fun spawnOne(existing: List<Enemy>, targetCount: Int): Enemy? {
        val ctx = scene ?: return spawnStatic(existing)
        if (windowSniper) {
            spawnCover(existing, windowsOnly = true, sniper = true)?.let { windowMisses = 0; return it }
            // אין אף חלון שמתאים (למשל העולם המצויר מחק אותם אחרי שהשלב התחיל): ממשיכים כרגיל, כדי שהגל לא ייתקע
            if (existing.any { it.isAlive } || ++windowMisses < WINDOW_MISSES_LIMIT) return null
        }
        // חלק מהמפלצות מציצות מחלונות (אם יש בתמונה): בעיקר חלונות גבוהים ורחוקים, שצריך זום כדי לפגוע בהם
        if (windowShare > 0f && ctx.spots.any { it.kind == SpotKind.WINDOW }) {
            val inWindows = existing.count { it.isAlive && it.kind == EnemyKind.Window }
            if (inWindows < max(1, (targetCount * windowShare).roundToInt()) && random.nextFloat() < 0.6f) {
                spawnCover(existing, windowsOnly = true, sniper = true)?.let { return it }
            }
        }
        val coverCount = existing.count { it.kind == EnemyKind.Peek || it.kind == EnemyKind.Window }
        // פחות מציצים ויותר דמויות שהולכות ומתקרבות (היו כמעט רק מציצים ומעופפים)
        val coverWanted = ceil(targetCount * 0.4f).toInt()
        if (ctx.spots.isNotEmpty() && coverCount < coverWanted) {
            spawnCover(existing)?.let { return it }
        }
        // דמות הולכת: נכנסת מקצה העולם או יוצאת מאחורי עצם. אף פעם לא מופיעה סתם באמצע
        // תמונה של חזית בניין (כמעט בלי רצפה, הרבה חלונות): אם אין מקום אחר, מפלצת מציצה מחלון, גם גבוה
        return spawnEntrant(existing) ?: spawnCover(existing)
            ?: if (ctx.spots.any { it.kind == SpotKind.WINDOW }) spawnCover(existing, windowsOnly = true, sniper = true) else null
    }

    /** כמה פעמים כל מחבוא שימש בארנה הזו (כדי לגוון: מחבוא שכבר שימש מקבל פחות סיכוי) */
    private val spotUses = HashMap<Int, Int>()

    /** כמה פעמים כל מציץ הציץ מהמחבוא הנוכחי שלו */
    private val peekCounts = HashMap<Int, Int>()

    /** האויבים של הפריים הנוכחי (למעבר מציץ למחבוא פנוי אחר) */
    private var frameEnemies: List<Enemy> = emptyList()

    private fun spawnCover(existing: List<Enemy>, windowsOnly: Boolean = false, sniper: Boolean = false, avoidSpot: Int? = null): Enemy? {
        val ctx = scene ?: return null
        val usedIds = existing.mapNotNull { it.spot?.id }.toSet()
        val candidates = ctx.spots
            .filter { it.id !in usedIds && it.id != avoidSpot }
            .filter { !windowsOnly || it.kind == SpotKind.WINDOW }
            .filter { !it.coverOnly }
            // עצם גדול שסומן "קיר" הוא בדרך כלל פתח או חדר ברקע (למשל מבט דרך דלת), לא עצם להסתתר מאחוריו
            .filter { !(it.kind == SpotKind.COVER && it.classIndex == 0 && !it.userMarked && !it.standsOut && it.cellCount.toFloat() / (it.gridWidth * it.gridHeight) >= 0.04f) }
            // עדיפות למחבואים גדולים, עם מעט אקראיות; מחבוא שכבר שימש מקבל פחות סיכוי (גיוון)
            // עצם שהיוצר סימן ביד ועומד על הרצפה מקבל עדיפות, גם אם הוא קטן
            .map { it to random.nextFloat() * sqrt(it.cellCount.toFloat()) * (if (it.userMarked && ctx.touchesFloor(it)) 2.5f else if (it.standsOut) 1.6f else 1f) / (1f + 1.5f * (spotUses[it.id] ?: 0)) }
            .sortedByDescending { it.second }
            .map { it.first }
        for (spot in candidates.take(12)) {
            val enemy = spawnAtSpot(spot, sniper) ?: continue
            // מחבואים יכולים להיות קרובים זה לזה (שני משטחים זה ליד זה), לכן מרווח קטן יותר
            if (!tooClose(enemy.peekPos, enemy.radius, existing, ctx.mapper.screenAspect, 0.12f, 0.8f)) {
                spotUses[spot.id] = (spotUses[spot.id] ?: 0) + 1
                return enemy.copy(timer = randomBetween(0.3f, 2.5f))
            }
            coverFail[9]++
        }
        return null
    }

    /**
     * גובה הקרקע (y בעולם) שעליה העצם עומד, או null אם העצם לא נוגע בקרקע
     * (למשל צמרת עץ, צמח על שולחן, תקרה). בודקים כמה נקודות מתחת לקצה התחתון של העצם.
     */
    private fun groundLevel(spot: HidingSpot): Float? {
        val ctx = scene ?: return null
        val mapper = ctx.mapper
        var samples = 0
        var grounded = 0
        var bottomSum = 0f
        for (i in 0 until 5) {
            val nx = spot.minX + (spot.maxX - spot.minX) * (0.1f + 0.2f * i)
            val bottom = spot.columnBottom(nx) ?: continue
            samples++
            // עצם שנחתך בתחתית המסך (למשל משטח קרוב): הקרקע ממשיכה מתחתיו, גם אם היא לא נראית
            val cutByScreen = mapper.worldY(bottom) >= SCREEN_BOTTOM_CUT
            if (cutByScreen || ctx.isWalkable(mapper.worldX(nx), mapper.worldY(bottom + GROUND_PROBE)) ||
                (spot.userMarked && ctx.isWalkable(mapper.worldX(nx), mapper.worldY(bottom + MARK_GROUND_PROBE)))
            ) {
                grounded++
                bottomSum += bottom
            }
        }
        if (grounded == 0 || grounded * 3 < samples) return null
        return mapper.worldY(bottomSum / grounded)
    }

    /**
     * מחזיר את החלק (0..1) מנקודות הדגימה במלבד שנמצא בתוך העצם.
     * המלבן בקואורדינטות עולם: x מ-x0 עד x1 (בכל סדר), y מ-y0 עד y1.
     */
    private fun coverage(
        ctx: SceneContext,
        spot: HidingSpot,
        x0: Float,
        x1: Float,
        y0: Float,
        y1: Float
    ): Float {
        var inside = 0
        var total = 0
        for (i in 0 until COVERAGE_STEPS) {
            val x = x0 + (x1 - x0) * (i + 0.5f) / COVERAGE_STEPS
            for (j in 0 until COVERAGE_STEPS) {
                val y = y0 + (y1 - y0) * (j + 0.5f) / COVERAGE_STEPS
                total++
                if (ctx.spotContains(spot, x, y)) inside++
            }
        }
        return inside.toFloat() / total
    }

    /**
     * האם הגוף של אדם שרגליו ב-(x, feetY) היה מוסתר בפועל על ידי עצם שקרוב אלינו יותר ממנו.
     * עצם מסתיר אדם כשהוא מכסה נקודה בגוף, והבסיס שלו נמוך יותר במסך מרגלי האדם (כלומר הוא קרוב יותר).
     * אם כן, אסור לצייר את האדם שם "מלפני" העצם (כמו לעמוד על משטח). לא משתמשים בעומק, כי העומק
     * בנקודת הרגליים הוא העומק של העצם עצמו. ignore = העצם שהדמות יוצאת ממנו.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun behindNearerObject(
        ctx: SceneContext,
        x: Float,
        feetY: Float,
        r: Float,
        feetDepth: Float,
        ignore: HidingSpot? = null
    ): Boolean {
        val mapper = ctx.mapper
        val aspect = mapper.screenAspect
        // דגימה צפופה יותר (גם ראש וכתפיים, וכל רוחב הגוף): דמות לא תעמוד כשחלק ממנה נחתך בקצה מרוטש של עצם
        val ys = if (strictSpots) floatArrayOf(feetY - 0.2f * r, feetY - r, feetY - 1.8f * r, feetY - 2.4f * r) else floatArrayOf(feetY - 0.2f * r, feetY - r, feetY - 1.8f * r)
        val dxs = if (strictSpots) floatArrayOf(-1.0f, -0.5f, 0f, 0.5f, 1.0f) else floatArrayOf(-0.4f, 0f, 0.4f)
        for (spot in ctx.spots) {
            // חלון הוא פתח בקיר, לא עצם שעומד על הרצפה: הוא לא מסתיר דמות שהולכת
            if (spot === ignore || spot.kind == SpotKind.WINDOW) continue
            for (y in ys) {
                for (dx in dxs) {
                    val px = x + dx * r / aspect
                    if (!ctx.spotContains(spot, px, y)) continue
                    val bottom = spot.columnBottom(mapper.photoX(px)) ?: continue
                    if (mapper.worldY(bottom) > feetY + OCCLUDER_MARGIN) return true
                }
            }
        }
        return false
    }

    /**
     * קרקע, או נקודה שמוסתרת ע"י עצם נמוך שעומד על הרצפה קרוב יותר אלינו (שולחן, ספסל, רכב):
     * הרצפה ממשיכה מאחוריו, ולכן מפלצת יכולה ללכת שם כשרואים רק את החלק העליון שלה (הציור והפגיעה
     * כבר חותכים אותה לפי העצם). עצם גבוה שהיה מסתיר גם את הראש והחזה (קיר, ארון) לא נחשב.
     */
    private fun groundOrLowCover(ctx: SceneContext, x: Float, feetY: Float, r: Float): Boolean {
        if (ctx.isWalkable(x, feetY + GROUND_PROBE)) return true
        if (!ctx.inWalkBounds(x, feetY)) return false
        val mapper = ctx.mapper
        val probeY = feetY + GROUND_PROBE
        val px = mapper.photoX(x)
        for (spot in ctx.spots) {
            if (spot.kind == SpotKind.WINDOW) continue
            if (!ctx.spotContains(spot, x, probeY)) continue
            val bottom = spot.columnBottom(px) ?: continue
            val top = spot.columnTop(px) ?: continue
            if (mapper.worldY(bottom) <= feetY + OCCLUDER_MARGIN) continue
            if (mapper.worldY(top) < feetY - LOW_COVER_RADII * r) continue
            // העצם עצמו עומד על הרצפה (אחרת זה מדף, תמונה על הקיר...)
            val bottomWorld = mapper.worldY(bottom)
            if (bottomWorld < SCREEN_BOTTOM_CUT && !ctx.isWalkable(x, bottomWorld + GROUND_PROBE)) continue
            return true
        }
        return false
    }

    /** כמו behindNearerObject, אבל חוסם רק כשעצם קרוב יותר מסתיר את הראש והחזה (עצם נמוך מסתיר רק את הרגליים: מותר) */
    private fun hiddenByNearer(ctx: SceneContext, x: Float, feetY: Float, r: Float): Boolean {
        val mapper = ctx.mapper
        val aspect = mapper.screenAspect
        val ys = floatArrayOf(feetY - 1.8f * r, feetY - 2.3f * r)
        val dxs = if (strictSpots) floatArrayOf(-0.8f, -0.4f, 0f, 0.4f, 0.8f) else floatArrayOf(-0.4f, 0f, 0.4f)
        for (spot in ctx.spots) {
            if (spot.kind == SpotKind.WINDOW) continue
            for (y in ys) {
                for (dx in dxs) {
                    val px = x + dx * r / aspect
                    if (!ctx.spotContains(spot, px, y)) continue
                    val bottom = spot.columnBottom(mapper.photoX(px)) ?: continue
                    if (mapper.worldY(bottom) > feetY + OCCLUDER_MARGIN) return true
                }
            }
        }
        return false
    }

    /** עומק הרצפה (מטרים) לכל שורה במסך, או NaN. מחושב פעם אחת לכל סצנה */
    private var rowDepthScene: SceneContext? = null
    private val rowDepth = FloatArray(ROW_DEPTHS)

    private fun floorDepth(ctx: SceneContext, feetY: Float): Float {
        if (rowDepthScene !== ctx) {
            val values = ArrayList<Float>()
            for (row in 0 until ROW_DEPTHS) {
                values.clear()
                val y = (row + 0.5f) / ROW_DEPTHS
                for (i in 0 until 60) {
                    val x = (i + 0.5f) / 60f
                    if (!ctx.isWalkable(x, y)) continue
                    val d = ctx.depthAt(x, y)
                    if (d.isFinite() && d > 0f) values.add(d)
                }
                values.sort()
                rowDepth[row] = if (values.size < 3) Float.NaN else values[values.size / 2]
            }
            rowDepthScene = ctx
        }
        return rowDepth[(feetY * ROW_DEPTHS).toInt().coerceIn(0, ROW_DEPTHS - 1)]
    }

    /**
     * הגוף היה מצויר מעל משהו שקרוב יותר לשחקן ולא זוהה כעצם מסתיר (צמח, עמוד, קיר בצד): מפת העומק אומרת
     * שהוא לפנים, אבל אין לו מסכה שתחתוך את הדמות. הדמות פשוט לא הולכת לשם.
     */
    private fun overUnmasked(ctx: SceneContext, x: Float, feetY: Float, r: Float): Boolean {
        val floor = floorDepth(ctx, feetY)
        if (!floor.isFinite()) return false
        val limit = floor * UNMASKED_RATIO
        val aspect = ctx.mapper.screenAspect
        var near = 0
        for (i in -1..1) for (j in 0..3) {
            val px = x + i * 0.45f * r / aspect
            val py = feetY - (0.35f + 0.5f * j) * r
            if (px < 0f || px > 1f || py < 0f) continue
            val d = ctx.depthAt(px, py)
            if (!d.isFinite() || d >= limit || ctx.isWalkable(px, py)) continue
            if (ctx.spots.any { it.kind != SpotKind.WINDOW && ctx.spotContains(it, px, py) }) continue
            if (++near >= UNMASKED_POINTS) return true
        }
        return false
    }

    /**
     * האם הדמות הייתה מצוירת כאן מעל משהו קרוב יותר לשחקן. משתמש באותם כללי הסתרה כמו הציור (Occlusion):
     * עצם שבאמת חותך את הדמות בסדר, ורק נקודות קרובות שלא חותכות אותה נספרות. לבדיקת קצה התמונה.
     */
    private fun drawnOverNearer(ctx: SceneContext, enemy: Enemy, x: Float, feetY: Float, r: Float): Boolean {
        val body = enemy.copy(position = Vec2(x, feetY - r), radius = r)
        val floor = Occlusion.feetDepth(ctx, body)
        if (!floor.isFinite()) return false
        val near = Occlusion.nearerSpots(ctx, body)
        val limit = Occlusion.depthLimit(floor)
        val aspect = ctx.mapper.screenAspect
        var bad = 0
        var total = 0
        for (i in -2..2) for (j in 0..5) {
            val px = x + i * 0.3f * r / aspect
            val py = feetY - (0.3f + 0.4f * j) * r
            if (px < 0.01f || px > 0.99f || py < 0.01f || py > 0.99f) continue
            total++
            val d = ctx.depthAt(px, py)
            if (!d.isFinite() || d >= floor * UNMASKED_RATIO || ctx.isWalkable(px, py)) continue
            if (!Occlusion.coveredBy(ctx, body, near, px, py, limit)) bad++
        }
        return total > 0 && bad >= total * EDGE_OVER_SHARE
    }

    /** יוצר אויב במחבוא, רק אם בהצצה באמת רואים אותו (עצם אחר, קרוב יותר, לא מכסה אותו). null אם המקום לא מתאים */
    private fun spawnAtSpot(spot: HidingSpot, sniper: Boolean = windowSniper): Enemy? {
        val enemy = placeAtSpot(spot, sniper) ?: return null
        return if (seenWhenOut(enemy)) enemy else rej(9)
    }

    /**
     * איזה חלק מהגוף שיצא מהמחבוא נראה באמת. מפלצת שעצם שלישי מכסה אותה הייתה מזהירה ויורה בלי שרואים אותה,
     * ואי אפשר היה לפגוע בה
     */
    private fun seenWhenOut(enemy: Enemy): Boolean {
        val ctx = scene ?: return true
        val spot = enemy.spot ?: return true
        val out = enemy.copy(position = enemy.peekPos, exposure = 1f)
        val near = Occlusion.nearerSpots(ctx, out)
        if (near.isEmpty()) return true
        val limit = Occlusion.depthLimit(Occlusion.feetDepth(ctx, out))
        val aspect = ctx.mapper.screenAspect
        var free = 0
        var seen = 0
        for (i in -2..2) for (j in 0..4) {
            val x = out.position.x + i * 0.25f * out.radius / aspect
            val y = out.position.y + out.radius * (0.6f - 0.4f * j)
            // בחלון: מה שמתחת לאדן ממילא לא נראה, ולא נספר
            val behindOwn = if (spot.kind == SpotKind.WINDOW) y > out.position.y else ctx.spotContains(spot, x, y)
            if (behindOwn) continue
            free++
            if (!Occlusion.coveredBy(ctx, out, near, x, y, limit)) seen++
        }
        return free == 0 || seen + 0.01f >= free * MIN_SEEN_SHARE
    }

    private fun placeAtSpot(spot: HidingSpot, sniper: Boolean): Enemy? {
        val ctx = scene ?: return null
        val mapper = ctx.mapper
        val aspect = mapper.screenAspect

        val left = mapper.worldX(spot.minX)
        val right = mapper.worldX(spot.maxX)
        val top = mapper.worldY(spot.minY)
        val bottom = mapper.worldY(spot.maxY)
        if (right < 0.05f || left > 0.95f || bottom < 0.05f || top > 0.95f) return rej(0)

        val widthInHeights = (right - left) * aspect
        val heightInHeights = bottom - top

        if (spot.kind == SpotKind.WINDOW) {
            // מלבן נקי בתוך החלון (לא המסכה המקוטעת)
            val rect = WindowRects.of(spot) ?: return null
            val wLeft = mapper.worldX(rect.minX)
            val wRight = mapper.worldX(rect.maxX)
            val wTop = mapper.worldY(rect.minY)
            val sill = mapper.worldY(rect.maxY)
            // אדם עומד מאחורי חלון רק אם אדן החלון בגובה סביר (לא חלון גבוה ליד התקרה).
            // בצליפה בחלונות: גם חלונות בקומות גבוהות (המפלצת בחדר שמאחורי החלון)
            // חלון שהיוצר סימן ביד מותר גם גבוה יותר בגלים הרגילים (הלודג' בג'ונגל 4)
            if (sill < (if (sniper || spot.manual) SNIPER_MIN_SILL else WINDOW_MIN_SILL) || sill > 0.95f) return null
            // חלון שרואים דרכו אור יום בחוץ (שמיים, עצים: למשל חלון עליון במחסן או בסלון) הוא לא חדר:
            // מפלצת "מאחוריו" נראית מרחפת באוויר מחוץ לבניין. חלון טוב לצליפה כהה מבפנים (חדר מאחוריו)
            // (חלון שהיוצר סימן ביד עוקף את שתי הבדיקות האלה: הוא בחר אותו בכוונה)
            if (!spot.manual && looksOutside(ctx, wLeft, wRight, wTop, sill)) return null
            // חלון/דלת מרפסת עם מעקה: המפלצת צצה מעל המעקה ונראית תלויה באוויר
            if (!spot.manual && hasRailing(ctx, wLeft, wRight, wTop, sill)) return null

            var r = radiusForDepth(spot.depth)
            // המפלצת תמיד נכנסת בחלון עם מרווח (גם בגלים רגילים): קודם בגלים רגילים הגודל היה לפי העומק בלבד,
            // ובחלון צר היא מילאה את כל הפתח ונחתכה בריבוע, כמו מדבקה
            // (המפלצות רחבות מהדמות הבסיסית: אוזניים, עיניים על גבעולים, מיכלים בצדדים, ולכן מרווח גדול)
            r = min(r, min((wRight - wLeft) * aspect / (4.6f * FIGURE_HALF_WIDTH), (sill - wTop) / 2.1f))
            if (sniper) {
                // המפלצת נכנסת בחלון: אם החלון קטן (רחוק) היא קטנה בהתאם, וצריך זום כדי לפגוע בה
                val h = r * FIGURE_HEIGHT_RADII
                if (h < SNIPER_MIN_HEIGHT || h > SPOT_MAX_HEIGHT) return null
            } else if (!sizeOk(r) || (!spot.manual && r < AUTO_WINDOW_MIN_RADIUS)) {
                // חלון קטן ורחוק שזוהה לבד: הקצה שלו לא מדויק מספיק, והמפלצת נחתכה על הקיר ולא באדן
                return null
            }
            // האדם צריך להיכנס בחלון: רואים רק את החלק העליון (עד המותניים), כמו מי שמציץ מבפנים
            val halfW = FIGURE_HALF_WIDTH * r / aspect
            if (wRight - wLeft < 2.2f * halfW) return null
            if (sill - wTop < 1.3f * r) return null

            // קרוב לאמצע החלון (לא נצמדת למסגרת בצד, שם היא נחתכת בקו ישר)
            val centerX = (wLeft + wRight) / 2f + (wRight - wLeft - 2f * halfW) * 0.25f * (random.nextFloat() * 2f - 1f)
            if (centerX < 0.05f || centerX > 0.95f) return null
            // צליפה בחלונות: לא בחלון שמוסתר מאחורי הממשק (לבבות, מטבעות, זום למעלה; ג'ויסטיק וכפתור ירי למטה)
            if ((sniper || spot.manual) && underHud(centerX, sill - 1.2f * r, sill)) return null
            // "חלון" שהתחתית שלו קרובה לרצפה הוא בעצם דלת (דלת זכוכית/סורג): מפלצת שנחתכת שם נראית חתוכה באוויר.
            // אדן של חלון אמיתי גבוה מהרצפה (כמעט חצי גובה אדם). בודקים אם יש רצפה עד DOOR_SILL_RADII רדיוסים
            // מתחת לתחתית, בשלוש נקודות לרוחב (עציצים מול הדלת לא מסתירים את הרצפה בכל הרוחב)
            if (looksLikeDoor(ctx, wLeft, wRight, sill, r)) return null
            if (noSill(ctx, spot, wLeft, wRight, sill, r)) return null
            // במצב חשוף המותניים באדן: ראש וחזה בלבד נראים, והחצי התחתון חתוך באדן
            val peek = Vec2(centerX, sill)
            val hide = Vec2(centerX, sill + WINDOW_HIDE_OFFSET * r)
            return Enemy(
                id = nextEnemyId++,
                position = hide,
                radius = r,
                kind = EnemyKind.Window,
                state = EnemyState.Hidden,
                spot = spot,
                hidePos = hide,
                peekPos = peek,
                exposure = 0f,
                timer = randomBetween(0.3f, 2.5f)
            )
        } else {
            // האויב עומד על הקרקע ליד העצם: עצמים שלא נוגעים בקרקע (צמרות, תקרה...) לא מתאימים
            // עצם שהיוצר סימן ביד ולא נוגע ברצפה (צמח על אדן, כרית על ספה, אהיל): המפלצת עולה מאחוריו.
            // היא נחתכת בתוך העצם (spawnRise בודק שהוא גבוה מספיק), ולכן לא נראה חלק תלוי מתחתיו
            val footY = groundLevel(spot) ?: return if (spot.userMarked) {
                val byDepth = if (spot.depth.isFinite() && spot.depth > 0f) radiusForDepth(spot.depth) else SPOT_MAX_HEIGHT / FIGURE_HEIGHT_RADII
                val walker = radiusForFeet(bottom) * NO_FLOOR_MAX_SCALE
                val rr = min(min(min(byDepth, walker), SPOT_MAX_HEIGHT / FIGURE_HEIGHT_RADII), min(widthInHeights / RISE_WIDTH_RADII, heightInHeights / 1.5f))
                if (rr * FIGURE_HEIGHT_RADII < SPOT_MIN_HEIGHT) rej(2) else spawnRise(spot, ctx, rr, widthInHeights)
            } else rej(1)

            val goLeft = random.nextBoolean()
            val outward = if (goLeft) -1f else 1f
            val edgeX = if (goLeft) left else right

            // גודל האדם לפי העומק בנקודה שבה הוא עומד
            val r = radiusForFeet(footY)

            return if (heightInHeights >= TALL_OBJECT_RADII * r) {
                if (!sizeOk(r)) return rej(2)
                // עצם גבוה כמו אדם: האדם מציץ מהצד שלו. אם הצד הזה לא נקי (מכונית, ארגזים, עצם צמוד) מנסים את הצד השני,
                // ואם העצם רק קצת גבוה ממנו: עולה מאחוריו (הרצפה שמאחוריו גבוהה יותר במסך, אז רואים אותו מעל הקצה)
                spawnSidePeek(spot, ctx, r, footY, edgeX, outward, widthInHeights)
                    ?: spawnSidePeek(spot, ctx, r, footY, if (goLeft) right else left, -outward, widthInHeights)
                    ?: peekFromBehind(spot, ctx, r, footY, left, right, goLeft, widthInHeights)
                    ?: if (heightInHeights <= RISE_MAX_OBJECT_RADII * r && (spot.userMarked || !openUnderLabels[spot.classIndex and 0xFF])) {
                        val rr = min(min(r, SPOT_MAX_HEIGHT / FIGURE_HEIGHT_RADII), widthInHeights / RISE_WIDTH_RADII)
                        if (sizeOk(rr)) riseFitting(spot, ctx, rr, widthInHeights) else null
                    } else null
            } else {
                // עצם נמוך (רכב, פח, שולחן): האדם עולה מאחוריו ורואים רק את החלק העליון שלו.
                // הרגליים שלו מאחורי העצם (רחוק יותר מהבסיס של העצם), אז עצם קרוב לא פוסל: הדמות פשוט קטנה יותר מהגודל בבסיס
                // עצם דק ופתוח (כיסא, אופניים, גדר, עמוד): כמעט לא מסתיר כלום, אז לא עולים מאחוריו
                // (הוא עדיין מסתיר דמויות שהולכות מאחוריו). ספסל ושולחן כן: רואים את הדמות דרך הרווח מתחת
                if (!spot.userMarked && openUnderLabels[spot.classIndex and 0xFF]) return rej(11)
                val maxR = SPOT_MAX_HEIGHT / FIGURE_HEIGHT_RADII
                // עצם קרוב וצר (פח ליד המצלמה): הדמות עומדת רחוק יותר מאחוריו, ולכן קטנה מספיק כדי להיכנס ברוחבו
                val rr = min(min(r, maxR), widthInHeights / RISE_WIDTH_RADII)
                if (!sizeOk(rr)) return rej(2)
                riseFitting(spot, ctx, rr, widthInHeights)
            }
        }
    }

    /**
     * התחתית של ה"חלון" היא לא אדן: עצם קרוב יותר מסתיר אותה (קיר זכוכית של חנות מאחורי דלפקים ומסכים), או שמתחתיה
     * מיטה וכריות. מפלצת שם נחתכת בקו משונן ונראית תלויה באוויר. בחלון אמיתי הקיר שמתחת לאדן באותו מרחק כמו החלון
     */
    private fun noSill(ctx: SceneContext, spot: HidingSpot, left: Float, right: Float, sill: Float, r: Float): Boolean {
        var near = 0
        var soft = 0
        var total = 0
        val a = ctx.analysis
        for (i in 0..4) for (down in SILL_PROBES) {
            val x = left + (right - left) * (0.1f + 0.2f * i)
            val y = sill + down * r
            if (y > 0.99f) continue
            total++
            val d = ctx.depthAt(x, y)
            if (d.isFinite() && spot.depth.isFinite() && d < spot.depth * SILL_NEARER) near++
            val gx = (ctx.mapper.photoX(x) * a.width).toInt().coerceIn(0, a.width - 1)
            val gy = (ctx.mapper.photoY(y) * a.height).toInt().coerceIn(0, a.height - 1)
            if (softLabels[a.labelIndex(gy * a.width + gx)]) soft++
        }
        if (total == 0) return false
        return soft * 2 >= total || (!spot.manual && !spot.userMarked && near * 2 >= total)
    }

    private fun looksLikeDoor(ctx: SceneContext, left: Float, right: Float, bottom: Float, r: Float): Boolean {
        val steps = 8
        for (i in 0..2) {
            val x = left + (right - left) * (0.2f + 0.3f * i)
            for (k in 1..steps) {
                val y = bottom + DOOR_SILL_RADII * r * k / steps
                if (y > 0.99f) break
                if (ctx.isWalkable(x, y)) return true
            }
        }
        return false
    }

    /** האם הראש/החזה של דמות בחלון (headY..sillY, במרכז x) נופלים מתחת לכפתורים ולוחות הממשק */
    private val railingLabels: IntArray by lazy {
        listOf("railing", "bannister", "fence").map { com.arsniper.ml.Ade20kClasses.NAMES.indexOf(it) }.filter { it >= 0 }.toIntArray()
    }

    /** יש מעקה בחצי התחתון של החלון או ממש מתחתיו (מרפסת) */
    private fun hasRailing(ctx: SceneContext, left: Float, right: Float, top: Float, bottom: Float): Boolean {
        val h = bottom - top
        var hits = 0
        var n = 0
        for (fy in floatArrayOf(0.55f, 0.7f, 0.85f, 1.0f, 1.15f, 1.3f)) for (fx in floatArrayOf(0.15f, 0.3f, 0.5f, 0.7f, 0.85f)) {
            val wx = left + (right - left) * fx
            val wy = top + h * fy
            val label = ctx.analysis.labelAt(ctx.mapper.photoX(wx), ctx.mapper.photoY(wy)).toInt() and 0xFF
            if (label in railingLabels) hits++
            n++
        }
        return hits >= n * 0.15f
    }

    /** החלון בהיר בהרבה מהתמונה (אור יום מבחוץ נראה דרכו) */
    private fun looksOutside(ctx: SceneContext, left: Float, right: Float, top: Float, bottom: Float): Boolean {
        if (!ctx.hasLuma) return false
        var sum = 0f
        var n = 0
        for (fy in floatArrayOf(0.25f, 0.5f, 0.75f)) for (fx in floatArrayOf(0.2f, 0.4f, 0.6f, 0.8f)) {
            sum += ctx.lumaAt(left + (right - left) * fx, top + (bottom - top) * fy); n++
        }
        val inside = sum / n
        return inside > WINDOW_OUTSIDE_LUMA && inside > sceneLuma(ctx) + 0.12f
    }

    private var sceneLumaCache: Pair<SceneContext, Float>? = null

    /** בהירות ממוצעת של כל התמונה (דגימה) */
    private fun sceneLuma(ctx: SceneContext): Float {
        sceneLumaCache?.let { if (it.first === ctx) return it.second }
        var sum = 0f
        var n = 0
        for (iy in 1..9) for (ix in 1..15) { sum += ctx.lumaAt(ix / 16f, iy / 10f); n++ }
        val v = sum / n
        sceneLumaCache = ctx to v
        return v
    }

    private fun underHud(x: Float, headY: Float, sillY: Float): Boolean {
        // הלוחות העליונים: לבבות ומטבעות בשורה העליונה, פס הגל באמצע, זום והשהיה מימין.
        // (קודם: פס מלא לכל הרוחב עד 25% מהגובה, שפסל כמעט כל חלון בקומה העליונה גם במקומות שאין בהם כלום)
        if (headY < HUD_TOP_ROW) return true
        if (headY < HUD_TOP && x > HUD_BANNER_LEFT && x < HUD_BANNER_RIGHT) return true
        if (headY < HUD_RIGHT_BOTTOM && x > HUD_RIGHT_COLUMN) return true
        // ג'ויסטיק משמאל למטה, כפתור ירי ומד מימין למטה
        if (sillY > HUD_BOTTOM && (x < HUD_LEFT || x > HUD_RIGHT)) return true
        // הרובה בתחתית המרכז
        if (sillY > WEAPON_TOP && x > WEAPON_LEFT && x < WEAPON_RIGHT) return true
        return false
    }

    /** גודל סביר לדמות שקשורה למחבוא: לא זעירה ולא ענקית */
    private fun sizeOk(r: Float): Boolean {
        val height = r * FIGURE_HEIGHT_RADII
        return height >= SPOT_MIN_HEIGHT && height <= SPOT_MAX_HEIGHT
    }

    /**
     * העצם נמוך או לא מלא מספיק בשביל דמות בגודל הזה: אותה דמות עומדת רחוק יותר מאחוריו, ולכן קטנה יותר.
     * (קודם עציץ, ספסל וסלע נמוכים נפסלו לגמרי)
     */
    private fun riseFitting(spot: HidingSpot, ctx: SceneContext, r: Float, widthInHeights: Float): Enemy? {
        for (k in FURTHER_BACK) {
            val rr = r * k
            if (k < 1f && rr * FIGURE_HEIGHT_RADII < FURTHER_MIN_HEIGHT) break
            spawnRise(spot, ctx, rr, widthInHeights)?.let { return it }
        }
        return null
    }

    /**
     * אין מקום להציץ בגודל של בסיס העצם (העצם צר, או שהקצה שלו לא ישר לכל הגובה): הדמות עומדת כמה צעדים מאחוריו.
     * רחוק יותר = קטנה יותר, והרגליים גבוה יותר במסך, לפי מודל הרצפה
     */
    private fun peekFromBehind(
        spot: HidingSpot, ctx: SceneContext, r: Float, footY: Float, left: Float, right: Float, goLeft: Boolean, widthInHeights: Float
    ): Enemy? {
        for (k in FURTHER_BACK) {
            if (k >= 1f) continue
            val want = r * k
            if (want * FIGURE_HEIGHT_RADII < FURTHER_MIN_HEIGHT) break
            var y = footY
            while (y > 0.1f && radiusForFeet(y) > want) y -= 0.005f
            if (y <= 0.1f || footY - y > FURTHER_MAX_RISE) break
            val rr = radiusForFeet(y)
            val first = if (goLeft) left else right
            val second = if (goLeft) right else left
            val out = if (goLeft) -1f else 1f
            (spawnSidePeek(spot, ctx, rr, y, first, out, widthInHeights)
                ?: spawnSidePeek(spot, ctx, rr, y, second, -out, widthInHeights))?.let { return it }
        }
        return null
    }

    /** הקצה הצדדי של העצם (x בעולם) בשורות שבהן נמצא הגוף: החציון, או null אם העצם לא מכסה את רוב הגובה הזה */
    private fun edgeAtBody(spot: HidingSpot, ctx: SceneContext, y0: Float, y1: Float, outward: Float): Float? {
        val edges = ArrayList<Float>()
        val rows = 9
        for (i in 0 until rows) {
            edges.add(spot.rowEdge(ctx.mapper.photoY(y0 + (y1 - y0) * i / (rows - 1)), outward < 0f) ?: continue)
        }
        if (edges.size * 3 < rows * 2) return null
        edges.sort()
        return ctx.mapper.worldX(edges[edges.size / 2])
    }

    /** מציץ מהצד של עצם גבוה, בקצה נקי */
    private fun spawnSidePeek(
        spot: HidingSpot,
        ctx: SceneContext,
        r: Float,
        footY: Float,
        farEdgeX: Float,
        outward: Float,
        widthInHeights: Float
    ): Enemy? {
        val aspect = ctx.mapper.screenAspect
        if (widthInHeights < 1.8f * r) return null
        val centerY = footY - r
        if (centerY < 0.05f || centerY > 0.95f) return null
        // הקצה נמדד בגובה הגוף, ולא בנקודה הבולטת ביותר של העצם (גג של קיוסק, ענף, ידית): קודם עצם כזה נפסל תמיד
        val edgeX = edgeAtBody(spot, ctx, centerY - 1.2f * r, centerY + 0.9f * r, outward) ?: farEdgeX

        // יוצא מספיק כדי שהעין והחזה יהיו גלויים (ב-0.1 החיתוך עבר באמצע הפנים ונראה כמו חיתוך ולא כמו הצצה)
        val peekX = edgeX + outward * (SIDE_PEEK_OUT * r) / aspect
        val hideX = edgeX - outward * (0.75f * r) / aspect
        if (peekX < 0.04f || peekX > 0.96f) return null

        // בצד שבו הוא מציץ צריכה להיות קרקע
        val groundBesideX = edgeX + outward * (0.6f * r) / aspect
        if (!ctx.isWalkable(groundBesideX, footY + 0.01f)) return null

        // בדיקת קצה נקי: הקצה של העצם חייב להיות קו ברור לאורך כל גובה הדמות.
        // (1) במקום ההסתתרות הדמות כולה בתוך העצם
        val yTop = centerY - 1.2f * r
        val yBottom = centerY + 0.9f * r
        val hideHalf = (FIGURE_HALF_WIDTH + 0.05f) * r / aspect
        if (coverage(ctx, spot, hideX - hideHalf, hideX + hideHalf, yTop, yBottom) < 0.85f) return null
        // (2) בהצצה: החלק שמאחורי הקצה בתוך העצם, והחלק שבחוץ באמת בחוץ
        val behindEnd = edgeX - outward * (0.45f * r) / aspect
        if (coverage(ctx, spot, behindEnd, edgeX, yTop, yBottom) < 0.85f) return null
        // (3) הראש לבדו: שולחן או כורסה נמוכים מהדמות כיסו 85% ממנה, אבל העין שמעליהם נחתכה באוויר
        if (coverage(ctx, spot, behindEnd, edgeX, centerY - SIDE_HEAD_TOP * r, centerY - 0.7f * r) < 0.72f) return rej(10)
        val outEnd = edgeX + outward * (0.65f * r) / aspect
        if (coverage(ctx, spot, edgeX + outward * 0.02f, outEnd, yTop, yBottom) > 0.15f) return null

        // העצם חייב להיות קרוב יותר אלינו מהמקום שהדמות יוצאת אליו. דלת או קיר שטוחים (אותו עומק משני צדי הקצה)
        // נראים כמו חיתוך ישר בדמות ולא כמו הסתתרות מאחורי עצם
        val dIn = ctx.depthAt(edgeX - outward * (0.3f * r) / aspect, centerY)
        val dOut = ctx.depthAt(edgeX + outward * (0.5f * r) / aspect, centerY)
        // גם במצב המקל: מפלצת שיוצאת מצד שיש בו עצם קרוב או קיר צמוד (פח ושולחן ליד שידה) נראית תקועה בתוכו
        if (!dIn.isNaN() && !dOut.isNaN() && dOut < dIn * (if (anyEdge) 0f else SIDE_PEEK_MIN_DEPTH_GAP)) return rej(10)
        // גם בגובה הראש: מסכה שגולשת מעל שפת העצם (מים מעל עציץ אבן) נראתה גבוהה מספיק, והמפלצת נחתכה בקו ישר באוויר
        val headY = centerY - HEAD_CHECK_RADII * r
        val headIn = ctx.depthAt(edgeX - outward * (0.3f * r) / aspect, headY)
        val headOut = ctx.depthAt(edgeX + outward * (0.5f * r) / aspect, headY)
        if (!anyEdge && !dIn.isNaN() && !headIn.isNaN() && headIn > dIn * HEAD_BEHIND_RATIO &&
            (headOut.isNaN() || headOut < headIn * SIDE_PEEK_MIN_DEPTH_GAP)
        ) return rej(10)

        val peek = Vec2(peekX, centerY)
        val hide = Vec2(hideX, centerY)
        return Enemy(
            id = nextEnemyId++,
            position = hide,
            radius = r,
            kind = EnemyKind.Peek,
            state = EnemyState.Hidden,
            spot = spot,
            hidePos = hide,
            peekPos = peek,
            exposure = 0f,
            timer = randomBetween(0.3f, 2.5f)
        )
    }

    /**
     * אדם שעולה מאחורי עצם נמוך: במצב חשוף המותניים בקצה העליון של העצם, כלומר רואים ראש וחזה
     * מעל הקצה, והחלק התחתון מוסתר על ידי העצם. ההסתתרות היא ירידה מאחורי העצם.
     */
    private fun spawnRise(
        spot: HidingSpot,
        ctx: SceneContext,
        r: Float,
        widthInHeights: Float
    ): Enemy? {
        // הר באופק או שורת מושבים: אין "מאחור" שאפשר לעמוד בו, והמפלצת נראתה תלויה באוויר (סימונים של Dean, 30.12)
        if (!spot.userMarked && farOrSeatLabels[spot.classIndex and 0xFF]) return rej(11)
        // מיטה, כרית, שמיכה: משטח רך ושטוח שפונה למצלמה. דמות שעולה מתוכו נראית מעוותת, גם אם העצם סומן ביד
        if (softLabels[spot.classIndex and 0xFF]) return rej(11)
        // מדרגות: אין "מאחור", הדמות נחתכה בקו ישר מעל מדרגה. עצם שסומן ביד נשאר (סימון של ארגז על מדרגות)
        if (!spot.userMarked && stairLabels[spot.classIndex and 0xFF]) return rej(11)
        val mapper = ctx.mapper
        val aspect = mapper.screenAspect
        if (widthInHeights < RISE_WIDTH_RADII * 0.96f * r) return rej(3)

        // מיקום אופקי: הדמות כולה צריכה להיכנס ברוחב העצם (אם העצם צר: במרכז)
        val half = (FIGURE_HALF_WIDTH + 0.05f) * r / aspect
        val halfPhoto = mapper.photoX(0.5f + half) - mapper.photoX(0.5f)
        // בעצם רחב מתרחקים קצת מהקצה: ציורים רחבים בלטו מהצד ונחתכו באוויר
        val inset = max(halfPhoto, min(halfPhoto * 1.6f, (spot.maxX - spot.minX) * 0.45f))
        val lo = spot.minX + inset
        val hi = spot.maxX - inset
        var nx = if (lo < hi) lo + (hi - lo) * random.nextFloat() else (spot.minX + spot.maxX) / 2f
        // הקצה העליון צריך להיות פחות או יותר ישר לכל רוחב הגוף. בפינה של ערימת ארגזים או בגב כורסה משופע צד אחד
        // של המפלצת נחתך והשני בלט. מנסים כמה מקומות לאורך העצם, ואם אין מקום כזה בעצם שזוהה לבד: לא עולים מאחוריו
        val quarter = 0.65f * (mapper.photoX(0.5f + r / aspect) - mapper.photoX(0.5f))
        val slack = RISE_FLAT_RADII * (mapper.photoY(0.5f + r) - mapper.photoY(0.5f))
        fun flat(x: Float): Boolean {
            val mid = spot.columnTop(x) ?: return false
            return floatArrayOf(-1f, -0.6f, 0.6f, 1f).all { k ->
                val at = x + k * quarter
                val top = if (at in spot.minX..spot.maxX) spot.columnTop(at) else null
                top != null && kotlin.math.abs(top - mid) <= slack
            }
        }
        if (!flat(nx)) {
            var found = false
            if (lo < hi) for (i in 0 until RISE_TRIES) {
                val x = lo + (hi - lo) * random.nextFloat()
                if (flat(x)) { nx = x; found = true; break }
            }
            if (!found && strictSpots && !spot.userMarked) return rej(7)
        }
        val topPhoto = spot.columnTop(nx) ?: return rej(4)
        val bottomPhoto = spot.columnBottom(nx) ?: return rej(4)
        val objTop = mapper.worldY(topPhoto)
        val objBottom = mapper.worldY(bottomPhoto)
        val cx = mapper.worldX(nx)
        if (cx < 0.05f || cx > 0.95f || objTop < 0.12f || objTop > 0.95f) return rej(5)
        // לעצם צריך להיות מספיק גובה כדי להסתיר את החצי התחתון
        if (objBottom - objTop < 1.1f * r) return rej(6)

        // דמות בגודל הזה עומדת על הרצפה במרחק מסוים, והמותניים שלה שם בגובה מסוים. אם קצה העצם גבוה מזה בהרבה
        // (גג של ביתן, צמרת), היא הייתה עומדת על כלום ונראית כמו ענק שמרחף מעל העצם
        var floorY = 0.98f
        while (floorY > 0.1f && radiusForFeet(floorY) > r) floorY -= 0.005f
        val above = (floorY - (objTop + 1.1f * r)) / r
        if (above > RISE_FLOAT_RADII) return rej(12)
        // ולהפך: דמות זעירה מאחורי עצם צר וקרוב (עמודון, סוכרייה על מקל). בגודל כזה היא רחוקה, ושם רואים אותה
        // הרבה מעל העצם ולא בקצה שלו
        if (above < -RISE_SINK_RADII) return rej(12)

        // מעל הקצה העליון: פנוי (שם רואים את האדם)
        if (coverage(ctx, spot, cx - half, cx + half, objTop - 1.15f * r, objTop - 0.08f * r) > 0.15f) return rej(7)
        // מתחת לקצה: העצם מכסה
        val coverBottom = min(objTop + 1.0f * r, objBottom - 0.05f * r)
        if (coverage(ctx, spot, cx - half, cx + half, objTop + 0.08f * r, coverBottom) < (if (spot.userMarked || spot.standsOut) 0.7f else 0.85f)) return rej(8)

        // הרגליים: גם בעצם שסומן ביד אף צד של הגוף התחתון לא מציץ. גב של ספסל שיורד באלכסון כיסה את רוב הדמות,
        // והרגליים נראו באוויר ליד המושב
        val feetTop = objTop + 0.15f * r
        for (side in -1..1 step 2) {
            val a = cx + side * half * 0.35f
            val b = cx + side * half * RISE_FEET_WIDTH
            if (coverage(ctx, spot, min(a, b), max(a, b), feetTop, min(coverBottom, objTop + 0.7f * r)) < RISE_FEET_COVER) return rej(8)
        }

        // צריך מקום לעמוד מאחורי העצם. מה שרואים מעל הקצה העליון (במקום הראש) הוא מה שמאחוריו:
        // (1) צמח שגדל מתוך העצם (עץ זית בעציץ, פרחים בעדנית): הדמות נראתה כאילו היא יושבת בתוך העציץ
        // (2) קיר צמוד לעצם (עציץ ליד קיר): אין שם רצפה, אז אין לה איפה לעמוד
        if (strictSpots && !spot.userMarked) {
            var samples = 0
            var plants = 0
            val depths = ArrayList<Float>()
            for (i in 0 until 5) {
                val x = cx - half + 2f * half * (i + 0.5f) / 5f
                for (j in 0 until 3) {
                    val y = objTop - (0.25f + 0.35f * j) * r
                    if (y < 0f) continue
                    samples++
                    if (plantLabels[ctx.analysis.labelAt(ctx.mapper.photoX(x), ctx.mapper.photoY(y)) and 0xFF]) plants++
                    val d = ctx.depthAt(x, y)
                    if (d.isFinite() && d > 0f) depths.add(d)
                }
            }
            if (samples > 0 && plants * 2 >= samples) return rej(11)
            val objDepth = spot.depth
            if (depths.isNotEmpty() && objDepth.isFinite() && objDepth > 0f) {
                depths.sort()
                // סל שעומד מתחת לשולחן: מעליו יש משטח באותו מרחק, והמפלצת צוירה עליו כאילו הוא שקוף
                if (depths[depths.size * 3 / 10] < objDepth * 1.06f) return rej(11)
                val behind = depths[depths.size / 2]
                if (behind - objDepth < max(RISE_MIN_GAP_METERS, RISE_MIN_GAP_RATIO * objDepth)) return rej(11)
            }
        }

        // עצם שסומן ביד: סומכים על הסימון, אבל לא כשצמוד אליו מאחור עוד עצם (ספסל מאחורי ספסל, ופח לידו). הדמות
        // עומדת אז על הספסל השני ומכסה את הפח, ונראה כאילו רואים אותה דרכם
        if (spot.userMarked && crowdedBehind(ctx, spot, cx, half, objTop, r)) return rej(11)

        val peek = Vec2(cx, objTop)
        val hide = Vec2(cx, objTop + WINDOW_HIDE_OFFSET * r)
        return Enemy(
            id = nextEnemyId++,
            position = hide,
            radius = r,
            kind = EnemyKind.Peek,
            state = EnemyState.Hidden,
            spot = spot,
            hidePos = hide,
            peekPos = peek,
            exposure = 0f,
            timer = randomBetween(0.3f, 2.5f)
        )
    }

    /** רוב מה שמאחורי הדמות (מעל הקצה) הוא עצמים אחרים שנמצאים כמעט באותו מרחק כמו העצם שמסתיר אותה */
    private fun crowdedBehind(ctx: SceneContext, spot: HidingSpot, cx: Float, half: Float, objTop: Float, r: Float): Boolean {
        val others = ctx.spots.filter { it !== spot && it.userMarked }
        if (others.isEmpty()) return false
        val edge = ctx.depthAt(cx, objTop + 0.12f * r)
        val own = if (edge.isFinite() && edge > 0f) edge else spot.depth
        if (!own.isFinite() || own <= 0f) return false
        var total = 0
        var crowded = 0
        for (i in 0 until 7) for (j in 0 until 5) {
            val x = cx - half + 2f * half * (i + 0.5f) / 7f
            val y = objTop - (0.1f + 0.22f * j) * r
            if (y < 0f) continue
            total++
            val px = ctx.mapper.photoX(x)
            val py = ctx.mapper.photoY(y)
            if (others.none { com.arsniper.ml.SpotsOff.contains(it, px, py) }) continue
            val d = ctx.depthAt(x, y)
            if (d.isFinite() && d < own * CROWDED_DEPTH_RATIO) crowded++
        }
        return total > 0 && crowded > total * CROWDED_SHARE
    }

    /** דמות הולכת חדשה: יוצאת מאחורי עצם גבוה, נכנסת מקצה התמונה, או מגיעה מקצה הרצפה הרחוק */
    private val failCounts = IntArray(4)

    /**
     * בדיקות מחמירות למיקום דמויות (דגימת הסתרה צפופה, מציץ רק מעצם בולט). אם בתמונה כמעט אין איפה לשים
     * דמויות בכללים האלה, המסך מכבה אותן (strictSpots = false) במקום להציג "אין מקום למפלצות"
     */
    var strictSpots: Boolean = true

    /** מוצא אחרון, כשבתמונה אין שום מקום אחר: להציץ גם מצד בלי מדרגת עומק */
    var anyEdge: Boolean = false

    /** מונה סיבות דחייה של מחבואים (לאבחון): 0 מחוץ למסך, 1 אין קרקע, 2 גודל, 3-8 עולה מאחורי עצם נמוך, 9 קרוב מדי, 10 מציץ מהצד, 11 אין מקום מאחורי עצם נמוך (צמח/קיר), 12 העצם גבוה מדי: הדמות הייתה מרחפת מעליו */
    private val coverFail = IntArray(13)

    private fun rej(reason: Int): Enemy? {
        coverFail[reason]++
        return null
    }

    private fun spawnEntrant(existing: List<Enemy>): Enemy? {
        // רצפה שסומנה ביד (למשל מנחת מוגבה): חלק מהדמויות מופיעות עליה, אחרת אף אחת לא מגיעה לשם
        val painted = scene?.paintedFloor.orEmpty()
        if (painted.isNotEmpty()) {
            val onPainted = existing.count { it.isAlive && it.kind == EnemyKind.Open && onPaintedFloor(it) }
            val open = existing.count { it.isAlive && it.kind == EnemyKind.Open }
            if (onPainted <= open / 3 && random.nextFloat() < 0.5f) spawnPainted(existing, painted)?.let { return it }
        }
        // עדיפות לדמות שמגיעה מרחוק, קטנה, וגדלה בדרך אל המצלמה
        // כשכבר יש דמות רחוקה, הבאה נכנסת קרוב יותר, מהצדדים: לא כולן מאותו פתח רחוק
        val farAlive = existing.any { it.isAlive && it.kind == EnemyKind.Open && it.radius * FIGURE_HEIGHT_RADII < ADVANCE_HEIGHT }
        val order = if (farAlive) {
            if (random.nextInt(3) == 0) listOf(0, 1, 2) else listOf(1, 0, 2)
        } else when (random.nextInt(4)) {
            0 -> listOf(0, 2, 1)
            1 -> listOf(1, 2, 0)
            else -> listOf(2, 0, 1)
        }
        for (way in order) {
            val enemy = when (way) {
                0 -> spawnEmerge(existing)
                1 -> spawnEdge(existing) ?: spawnLeap(existing)
                else -> spawnFar(existing)
            }
            if (enemy != null) return enemy
            failCounts[way]++
        }
        failCounts[3]++
        return null
    }

    private fun onPaintedFloor(e: Enemy): Boolean {
        val painted = scene?.paintedFloor.orEmpty()
        val fx = e.position.x
        val fy = e.position.y + e.radius
        return painted.any { kotlin.math.abs(it.first - fx) < 0.03f && kotlin.math.abs(it.second - fy) < 0.03f }
    }

    /** דמות על רצפה שסומנה ביד: עומדת על נקודה אקראית שם והולכת לרוחב (לא קדימה: רצפה מוגבהת נגמרת בקצה) */
    private fun spawnPainted(existing: List<Enemy>, painted: List<Pair<Float, Float>>): Enemy? {
        val ctx = scene ?: return null
        val aspect = ctx.mapper.screenAspect
        repeat(20) {
            val (wx, feetY) = painted[random.nextInt(painted.size)]
            if (!ctx.isWalkable(wx, feetY + GROUND_PROBE)) return@repeat
            val r = radiusForFeet(feetY)
            if (tooClose(Vec2(wx, feetY - r), r, existing, aspect, 0.1f)) return@repeat
            if (behindNearerObject(ctx, wx, feetY, r, ctx.depthAt(wx, feetY))) return@repeat
            val candidate = Enemy(
                id = nextEnemyId,
                position = Vec2(wx, feetY - r),
                radius = r,
                kind = EnemyKind.Open,
                state = EnemyState.Walking,
                timer = randomBetween(4f, 7f),
                direction = if (random.nextBoolean()) 1f else -1f,
                dirY = 0f
            )
            if (!canRoam(candidate, existing)) return@repeat
            nextEnemyId++
            return candidate
        }
        return null
    }

    /**
     * דמות שמגיעה מהקצה הרחוק של הרצפה (למשל סוף המעבר), קטנה ממש, והולכת לעבר המצלמה.
     * מוצאים בעמודה אקראית את הנקודה הראשונה של רצפה מתחת לקו האופק.
     */
    private fun spawnFar(existing: List<Enemy>): Enemy? {
        val ctx = scene ?: return null
        val mapper = ctx.mapper
        val aspect = mapper.screenAspect

        // לכל עמודה: הנקודה הרחוקה ביותר (הגבוהה ביותר בתמונה) של רצפה מתחת לקו האופק
        val columns = ArrayList<Float>()
        val firsts = ArrayList<Float>()
        var px = 0.1f
        while (px <= 0.9f) {
            val wx = mapper.worldX(px)
            if (wx >= 0.1f && wx <= 0.9f) {
                var py = max(ground.horizon + 0.03f, 0.05f)
                while (py < 0.9f) {
                    if (ctx.isWalkable(wx, mapper.worldY(py))) {
                        columns.add(px)
                        firsts.add(py + 0.02f)
                        break
                    }
                    py += 0.01f
                }
            }
            px += 0.02f
        }
        if (columns.isEmpty()) return null
        // רק העמודות שבהן הרצפה מגיעה הכי רחוק (סוף המעבר, קצה החדר)
        val farthest = firsts.min()
        val candidates = columns.indices.filter { firsts[it] <= farthest + FAR_BAND }

        repeat(20) {
            val index = candidates[random.nextInt(candidates.size)]
            val wx = mapper.worldX(columns[index])
            val feetPhoto = firsts[index]
            val feetY = mapper.worldY(feetPhoto)
            val r = radiusForFeet(feetY)
            val figureHeight = r * FIGURE_HEIGHT_RADII
            if (figureHeight < FAR_MIN_HEIGHT || figureHeight > FAR_MAX_HEIGHT) return@repeat

            // הדרך קדימה (לעבר המצלמה) צריכה להיות קרקע
            var clear = true
            for (k in 1..FAR_PATH_STEPS) {
                if (!ctx.isWalkable(wx, mapper.worldY(feetPhoto + k * 0.03f))) {
                    clear = false
                    break
                }
            }
            if (!clear) return@repeat
            if (tooClose(Vec2(wx, feetY - r), r, existing, aspect, 0.1f)) return@repeat
            // לא מתחילים מאחורי עצם קרוב יותר (אז רואים רק חלק מהדמות דרך חורים)
            if (behindNearerObject(ctx, wx, feetY, r, ctx.depthAt(wx, feetY)) || overUnmasked(ctx, wx, feetY, r)) return@repeat

            val candidate = Enemy(
                id = nextEnemyId,
                position = Vec2(wx, feetY - r),
                radius = r,
                kind = EnemyKind.Open,
                state = EnemyState.Walking,
                timer = randomBetween(4f, 7f),
                direction = if (random.nextBoolean()) 1f else -1f,
                dirY = 1f
            )
            // חור קטן בין צמחים: הדמות לא יכולה ללכת, הייתה נתקעת ונעלמת מיד
            if (!canRoam(candidate, existing)) return@repeat
            nextEnemyId++
            return candidate
        }
        return null
    }

    /**
     * מדמה שתי שניות הליכה של דמות שעומדת להיווצר, באותם כללי תנועה כמו במשחק.
     * דמות שנתקעת (כל צעד חסום) הייתה מוסרת תוך פחות משנייה, אז לא יוצרים אותה בכלל.
     */
    private fun canRoam(candidate: Enemy, existing: List<Enemy>): Boolean {
        var e = candidate
        var still = 0f
        repeat(ROAM_STEPS) {
            val next = moveAlongGround(e, WALK_SPEED, ROAM_DT, existing) ?: return true // יצאה מהעולם: עברה בדרך
            if (next.position == e.position && next.radius == e.radius) {
                still += ROAM_DT
                if (still >= ROAM_STUCK_SECONDS) return false
            } else {
                still = 0f
            }
            e = next
        }
        return true
    }

    /**
     * דמות שמתחילה מחוץ לתמונה (בקצה ימין או שמאל) על קרקע שמתחילה שם, וצועדת פנימה.
     * בודקים שהדרך הראשונה פנימה פנויה (קרקע, בלי עצמים קרובים יותר), ושהגודל סביר.
     */
    private fun spawnEdge(existing: List<Enemy>): Enemy? =
        spawnEdge(existing, STRICT_MIN_HEIGHT, STRICT_MAX_HEIGHT)
            ?: spawnEdge(existing, RELAXED_MIN_HEIGHT, RELAXED_MAX_HEIGHT)

    private fun spawnEdge(existing: List<Enemy>, minHeight: Float, maxHeight: Float): Enemy? {
        val ctx = scene ?: return null
        val aspect = ctx.mapper.screenAspect
        repeat(EDGE_TRIES) { attempt ->
            // איזון: אם בצד אחד יש יותר דמויות, מעדיפים להכניס את הבאה מהצד השני
            val onLeft = existing.count { it.isAlive && it.position.x < 0.5f }
            val onRight = existing.count { it.isAlive && it.position.x >= 0.5f }
            // בניסיונות זוגיים בלבד, כדי שצד שאי אפשר ליצור בו דמויות (למשל מדרגות) לא יחסום את השני
            val fromLeft = if (attempt % 2 == 0 && onLeft != onRight) onLeft < onRight else random.nextBoolean()
            val inward = if (fromLeft) 1f else -1f
            // נכנסים מקצה התמונה (בתמונה צרה מהמסך: לא מהצדדים המטושטשים)
            val edgeLeft = ctx.mapper.photoLeft
            val edgeRight = ctx.mapper.photoRight
            val gateX = if (fromLeft) edgeLeft + EDGE_GATE else edgeRight - EDGE_GATE
            // יותר ניסיונות לרחוק (למעלה במסך) כדי שהחלל הגדול יתמלא בדמויות קטנות
            val farLimit = (ctx.mapper.worldY(ground.horizon) + 0.05f).coerceIn(0.3f, 0.8f)
            val feetY = farLimit + (0.95f - farLimit) * Math.pow(random.nextDouble(), 1.5).toFloat()
            // מפלצת שנכנסת מצד המסך קטנה מעט מהרגיל
            val r = radiusForFeet(feetY) * EDGE_SIZE_SCALE
            val figureHeight = r * FIGURE_HEIGHT_RADII
            if (figureHeight < minHeight || figureHeight > maxHeight) return@repeat

            // הדרך פנימה: קרקע כל הדרך, ובלי להיעלם מאחורי עצם קרוב יותר
            var clear = true
            for (k in 0..EDGE_PATH_STEPS) {
                val x = gateX + inward * k * EDGE_PATH_STEP
                if (!groundOrLowCover(ctx, x, feetY, r) || hiddenByNearer(ctx, x, feetY, r) || overUnmasked(ctx, x, feetY, r)) {
                    clear = false
                    break
                }
            }
            if (!clear) return@repeat
            if (tooClose(Vec2(gateX, feetY - r), r, existing, aspect, 0.2f)) return@repeat

            // מתחילים כולה מחוץ לעולם, כך שאי אפשר לראות אותה "צצה"
            val startX = if (fromLeft) edgeLeft - (FIGURE_HALF_WIDTH * r / aspect) - 0.01f
            else edgeRight + (FIGURE_HALF_WIDTH * r / aspect) + 0.01f
            val candidate = Enemy(
                id = nextEnemyId,
                position = Vec2(startX, feetY - r),
                radius = r,
                kind = EnemyKind.Open,
                state = EnemyState.Walking,
                timer = randomBetween(3f, 5f),
                direction = inward,
                sizeScale = EDGE_SIZE_SCALE
            )
            // גם הקטע שבין קצה התמונה לשער: לא נכנסים מעל עצם קרוב יותר שנחתך בקצה (אוטובוס, צמח, שולחן)
            val edgeX = if (fromLeft) edgeLeft else edgeRight
            for (k in 0..EDGE_ENTRY_STEPS) {
                if (drawnOverNearer(ctx, candidate, edgeX + inward * k * EDGE_ENTRY_STEP, feetY, r)) return@repeat
            }
            if (!canRoam(candidate, existing)) return@repeat
            nextEnemyId++
            return candidate
        }
        return null
    }

    /**
     * הרצפה לא מגיעה לקצה התמונה (ארון, מדרגות, קיר): הדמות קופצת פנימה מצד המסך, מעל מה שעומד שם,
     * ונוחתת על הרצפה הקרובה ביותר לצד הזה. עצמים שקרובים יותר לשחקן מכסים אותה כרגיל.
     */
    private fun spawnLeap(existing: List<Enemy>): Enemy? {
        val ctx = scene ?: return null
        val aspect = ctx.mapper.screenAspect
        repeat(LEAP_TRIES) {
            val onLeft = existing.count { it.isAlive && it.position.x < 0.5f }
            val onRight = existing.count { it.isAlive && it.position.x >= 0.5f }
            val fromLeft = if (it % 3 != 2 && onLeft != onRight) onLeft < onRight else random.nextBoolean()
            val inward = if (fromLeft) 1f else -1f
            val farLimit = (ctx.mapper.worldY(ground.horizon) + 0.05f).coerceIn(0.3f, 0.8f)
            val feetY = farLimit + (0.93f - farLimit) * random.nextFloat()
            val r = radiusForFeet(feetY) * EDGE_SIZE_SCALE
            val height = r * FIGURE_HEIGHT_RADII
            if (height < LEAP_MIN_HEIGHT || height > RELAXED_MAX_HEIGHT) return@repeat
            val edge = if (fromLeft) ctx.mapper.photoLeft else ctx.mapper.photoRight
            fun stands(x: Float) = ctx.isWalkable(x, feetY + GROUND_PROBE) && !hiddenByNearer(ctx, x, feetY, r) && !overUnmasked(ctx, x, feetY, r)
            var landX = Float.NaN
            var d = LEAP_MIN_REACH
            while (d <= LEAP_MAX_REACH) {
                val x = edge + inward * d
                // מקום לעמוד וגם להמשיך ממנו פנימה
                if (stands(x) && stands(x + inward * 0.03f) && stands(x + inward * 0.07f)) { landX = x + inward * 0.02f; break }
                d += 0.01f
            }
            if (landX.isNaN()) return@repeat
            val land = Vec2(landX, feetY - r)
            if (tooClose(land, r, existing, aspect, 0.15f)) return@repeat
            val start = Vec2(edge - inward * (FIGURE_HALF_WIDTH * 1.6f * r / aspect + 0.01f), feetY - r)
            val candidate = Enemy(
                id = nextEnemyId,
                position = land,
                radius = r,
                kind = EnemyKind.Open,
                state = EnemyState.Walking,
                timer = randomBetween(3f, 5f),
                direction = inward,
                hidePos = start,
                peekPos = land,
                sizeScale = EDGE_SIZE_SCALE
            )
            if (!canRoam(candidate, existing)) return@repeat
            nextEnemyId++
            return candidate.copy(position = start, state = EnemyState.Running, leap = 1f)
        }
        return null
    }

    /** דמות שמוסתרת לגמרי מאחורי עצם גבוה, ויוצאת ממנו אל הקרקע ומתחילה ללכת */
    private fun spawnEmerge(existing: List<Enemy>): Enemy? {
        val ctx = scene ?: return null
        val usedIds = existing.mapNotNull { it.spot?.id }.toSet()
        val candidates = ctx.spots
            .filter { it.kind != SpotKind.WINDOW && !it.coverOnly && it.id !in usedIds }
            .map { it to random.nextFloat() * sqrt(it.cellCount.toFloat()) }
            .sortedByDescending { it.second }
            .map { it.first }
        for (spot in candidates.take(12)) {
            val enemy = emergeFrom(spot, ctx) ?: continue
            if (!tooClose(enemy.position, enemy.radius, existing, ctx.mapper.screenAspect, 0.15f)) {
                return enemy
            }
        }
        return null
    }

    private fun emergeFrom(spot: HidingSpot, ctx: SceneContext): Enemy? {
        val mapper = ctx.mapper
        val aspect = mapper.screenAspect
        val left = mapper.worldX(spot.minX)
        val right = mapper.worldX(spot.maxX)
        val top = mapper.worldY(spot.minY)
        val bottom = mapper.worldY(spot.maxY)
        if (right < 0.05f || left > 0.95f || bottom < 0.05f || top > 0.95f) return null

        val footY = groundLevel(spot) ?: return null
        val goLeft = random.nextBoolean()
        val outward = if (goLeft) -1f else 1f
        val edgeX = if (goLeft) left else right
        val r = radiusForFeet(footY)
        if (!sizeOk(r)) return null
        // רק עצם גבוה מספיק כדי להסתיר דמות שלמה
        if (bottom - top < TALL_OBJECT_RADII * r) return null

        // אותן בדיקות קצה נקי כמו מציץ מהצד
        val base = spawnSidePeek(spot, ctx, r, footY, edgeX, outward, (right - left) * aspect) ?: return null

        // הדרך החוצה: קרקע, ובלי עצם קרוב יותר שיסתיר אותה
        for (k in 1..EMERGE_PATH_STEPS) {
            val x = edgeX + outward * (k * 0.9f * r) / aspect
            if (x < EDGE_BAND || x > 1f - EDGE_BAND) break
            val depth = ctx.depthAt(x, footY)
            if (!ctx.isWalkable(x, footY + GROUND_PROBE)) return null
            if (behindNearerObject(ctx, x, footY, r, depth, spot)) return null
        }

        return Enemy(
            id = base.id,
            position = base.hidePos,
            radius = r,
            kind = EnemyKind.Open,
            state = EnemyState.Idle,
            spot = spot,
            timer = randomBetween(0.3f, 3f),
            direction = outward
        )
    }

    /** גיבוי: אויב עומד במקום אקראי (כשאין ניתוח, או כשלא נמצא מקום מתאים) */
    private fun spawnStatic(existing: List<Enemy>): Enemy {
        val aspect = scene?.mapper?.screenAspect ?: 2f
        var position = randomPosition()
        repeat(15) {
            if (!tooClose(position, 0.08f, existing, aspect, 0.25f)) {
                return Enemy(id = nextEnemyId++, position = position)
            }
            position = randomPosition()
        }
        return Enemy(id = nextEnemyId++, position = position)
    }

    private fun randomPosition(): Vec2 =
        Vec2(random.nextFloat() * 0.6f + 0.2f, random.nextFloat() * 0.45f + 0.2f)

    /** האם המיקום קרוב מדי לאויב אחר: המרחק המינימלי גדל עם גודל הדמויות, כדי שלא יחפפו */
    private fun tooClose(
        position: Vec2,
        radius: Float,
        existing: List<Enemy>,
        aspect: Float,
        minDistance: Float,
        spacing: Float = 1.6f
    ): Boolean =
        existing.any { other ->
            val limit = max(minDistance, spacing * (radius + other.radius))
            val dx = (position.x - other.peekPos.x) * aspect
            val dy = position.y - other.peekPos.y
            val dx2 = (position.x - other.position.x) * aspect
            val dy2 = position.y - other.position.y
            sqrt(dx * dx + dy * dy) < limit || sqrt(dx2 * dx2 + dy2 * dy2) < limit
        }

    /** גובה אדם בעולם (חלק מגובה המסך) לפי העומק: scale * 1.7 / עומק, בקנה מידה של הסצנה */
    private fun figureHeightWorld(depthMeters: Float): Float {
        val ctx = scene ?: return 0.18f
        val depth = if (depthMeters.isNaN() || depthMeters < 0.8f) 0.8f else depthMeters
        return ctx.mapper.heightToWorld(scale * PERSON_HEIGHT_METERS * MONSTER_SIZE / depth)
    }

    /**
     * רדיוס אויב לפי עומק: גודל אמיתי ביחס לסצנה (ה-scale מכויל לפי עצמים מוכרים), בלי הגבלות
     * שמעוותות את הסדר: קרוב תמיד גדול מרחוק. מקומות שבהם האדם היה יוצא ענק או זעיר נפסלים בנפרד.
     */
    private fun radiusForDepth(depthMeters: Float): Float =
        if (scene == null) 0.08f else figureHeightWorld(depthMeters) / FIGURE_HEIGHT_RADII

    /** רדיוס אדם שעומד על הקרקע ורגליו בגובה feetY בעולם: לפי הפרספקטיבה של הרצפה */
    private fun radiusForFeet(feetWorldY: Float): Float {
        val ctx = scene ?: return 0.08f
        val photoHeight = ground.personHeight(ctx.mapper.photoY(feetWorldY)) * MONSTER_SIZE
        // רצפה לגודל: דמות רחוקה לא נהיית זעירה עד שאי אפשר לראות או לכוון אליה
        return max(ctx.mapper.heightToWorld(photoHeight) / FIGURE_HEIGHT_RADII, MIN_WALK_RADIUS)
    }

    /** how tall the auto turret is (part of the world height) when it stands at [feetWorldY]: a bit lower than a monster there */
    fun turretHeight(feetWorldY: Float): Float = (radiusForFeet(feetWorldY) * FIGURE_HEIGHT_RADII * 0.95f).coerceIn(0.13f, 0.3f)

    /**
     * Where the auto turret lands: a real piece of floor that is on the screen now, wide enough for its legs, close to the
     * player's side and clear of the joystick (left) and of the gun (right). From then on it stays there.
     */
    fun turretSpot(camera: com.arsniper.game.model.GameCamera, aspect: Float): Vec2 {
        fun world(sx: Float, sy: Float) = Vec2((sx - 0.5f) * camera.viewFraction / camera.zoom + camera.center.x, (sy - 0.5f) / camera.zoom + camera.center.y)
        val wish = world(0.36f, 0.86f).let { Vec2(it.x.coerceIn(0.03f, 0.97f), it.y.coerceIn(0.1f, 0.96f)) }
        val ctx = scene ?: return wish
        var best: Vec2? = null
        var bestD = Float.MAX_VALUE
        for (iy in 0..18) for (ix in 0..26) {
            val sx = 0.2f + ix * 0.02f
            val sy = 0.52f + iy * 0.02f
            val w = world(sx, sy)
            if (w.x !in 0.03f..0.97f || w.y !in 0.1f..0.96f) continue
            val half = turretHeight(w.y) * 0.3f / aspect
            val stands = (-2..2).count { ctx.isWalkable(w.x + half * it / 2f, w.y) }
            if (stands < 4) continue
            val d = kotlin.math.hypot((sx - 0.36f) * 1.2f, sy - 0.86f) + (5 - stands) * 0.05f
            if (d < bestD) { bestD = d; best = w }
        }
        return best ?: wish
    }

    /** שורת אבחון קצרה להצגה במשחק: מודל הקרקע ומספר הדמויות לפי סוג */
    fun debugInfo(enemies: List<Enemy>): String {
        val open = enemies.count { it.kind == EnemyKind.Open && it.isAlive }
        val cover = enemies.count { (it.kind == EnemyKind.Peek || it.kind == EnemyKind.Window) && it.isAlive }
        val spots = scene?.spots?.size ?: 0
        return "horizon %.2f  fit=%s  spots=%d  open=%d  cover=%d  fails emerge/edge/far/all=%d/%d/%d/%d  why=%s".format(
            ground.horizon, ground.fitted, spots, open, cover,
            failCounts[0], failCounts[1], failCounts[2], failCounts[3],
            coverFail.joinToString("/")
        )
    }

    private fun randomBetween(from: Float, to: Float): Float =
        from + random.nextFloat() * (to - from)

    companion object {
        /** יחס עומק מינימלי בין מחוץ לקצה לבין העצם עצמו כדי שייחשב עצם בולט */
        private const val SIDE_PEEK_MIN_DEPTH_GAP = 1.12f
        private const val PEEK_SECONDS = 0.3f

        /** דמות הולכת שלא מתקדמת כל כך הרבה זמן (שניות) נחשבת תקועה */
        private const val STUCK_SECONDS = 0.7f
        private const val TURN_STUCK_SCORE = 6f

        /** סימולציית הליכה לפני יצירת דמות: כמה צעדים, אורך צעד (שניות), ואחרי כמה זמן בלי תזוזה פוסלים */
        private const val ROAM_STEPS = 40
        private const val ROAM_DT = 0.05f
        private const val ROAM_STUCK_SECONDS = 0.3f

        /** עצם מסתיר אדם אם הבסיס שלו נמוך מרגלי האדם ביותר מזה (יחידות עולם) */
        private const val OCCLUDER_MARGIN = 0.005f
        private const val RETREAT_SECONDS = 0.25f

        /** מהירות הליכה/ריצה ברדיוסים בשנייה */
        private const val WALK_SPEED = 1.4f
        private const val RUN_SPEED = 3.2f

        /** כמה רדיאנים של מחזור הליכה לכל רדיוס שהדמות עוברת */
        private const val PHASE_PER_RADIUS = 3.5f

        /** פס בקצה העולם שבו אין בדיקות הליכה (כניסה ויציאה), ונקודת הכניסה שממנה בודקים את הדרך */
        private const val EDGE_BAND = 0.05f
        private const val EDGE_GATE = 0.07f
        private const val EDGE_PATH_STEPS = 6
        private const val EDGE_PATH_STEP = 0.04f
        // בדיקת הכניסה עצמה, מקצה התמונה ועד השער; וחלק הגוף (0..1) שמותר לכל היותר מעל משהו קרוב
        private const val EDGE_ENTRY_STEPS = 4
        private const val EDGE_ENTRY_STEP = 0.018f
        private const val EDGE_OVER_SHARE = 0.12f
        // כמה מקומות מנסים בכל צד: יותר מקודם, כי עכשיו חלק מהכניסות נפסלות
        private const val EDGE_TRIES = 50
        private const val LEAP_TRIES = 40
        private const val EMERGE_PATH_STEPS = 5

        /** הליכה לעומק: מהירות (בתמונה, ליחידה של מרחק מהאופק בריבוע), וכמה מהמהירות לרוחב נשארת */
        private const val DEPTH_SPEED = 0.8f
        /** קצב ההתקרבות המינימלי של דמות רחוקה: בפרספקטיבה מדויקת היא כמעט לא זזה, ונשארה בפתח הרחוק */
        private const val MIN_DEPTH_PACE = 0.26f

        /** עצם גבוה עד כך (ברדיוסים של הדמות): אפשר גם לעלות מאחוריו, אם אי אפשר להציץ מהצד */
        private const val RISE_MAX_OBJECT_RADII = 3.4f

        /** עומק קרוב מזה (יחסית לרצפה שמתחת לרגליים) ובלי מסכה = משהו שעומד לפני הדמות */
        private const val UNMASKED_RATIO = 0.72f
        private const val UNMASKED_POINTS = 2
        private const val ROW_DEPTHS = 100

        /** דמות נמוכה מזה (חלק מגובה המסך) נחשבת רחוקה, וממשיכה להתקדם אל השחקן */
        private const val ADVANCE_HEIGHT = 0.26f

        /** קפיצה פנימה מצד המסך: משך, גובה דמות מינימלי, וטווח הנחיתה מהקצה */
        private const val LEAP_SECONDS = 0.95f
        private const val LEAP_MIN_HEIGHT = 0.16f
        private const val LEAP_MIN_REACH = 0.05f
        private const val LEAP_MAX_REACH = 0.42f
        private const val DEPTH_WALK_LATERAL = 0.35f
        private const val MIN_ABOVE_HORIZON = 0.03f
        private const val MIN_WALK_RADIUS = 0.05f

        /** דמות שמגיעה מרחוק: טווח גובה (חלק מגובה המסך) ומספר צעדי הבדיקה קדימה */
        private const val FAR_MIN_HEIGHT = 0.06f
        private const val FAR_MAX_HEIGHT = 0.3f

        /** כמה (בתמונה) מעל הנקודה הרחוקה ביותר עוד נחשב קצה רחוק של הרצפה */
        private const val FAR_BAND = 0.08f
        private const val FAR_PATH_STEPS = 4

        /** גובה מקסימלי (חלק מגובה המסך) של דמות הולכת, כשהיא מתקרבת למצלמה */
        private const val MAX_WALK_HEIGHT = 0.40f

        /** עצם שהקצה התחתון שלו (בעולם) לפחות כאן נחשב חתוך על ידי המסך */
        private const val SCREEN_BOTTOM_CUT = 0.96f

        /** כמה (ברדיוסים) מרכז הדמות יוצא מעבר לקצה העצם כשהיא מציצה מהצד */
        private const val SIDE_PEEK_OUT = 0.32f

        /** עד איזה גובה מעל המרכז העצם חייב להסתיר את הראש של מי שמציץ מהצד */
        private const val SIDE_HEAD_TOP = 1.25f

        /** כמה (מטרים / חלק מעומק העצם) מה שמעל עצם נמוך צריך להיות רחוק ממנו, כדי שיהיה מקום לעמוד מאחוריו */
        private const val RISE_MIN_GAP_METERS = 0.6f
        private const val RISE_MIN_GAP_RATIO = 0.15f

        /** צמחייה: מעל עצם נמוך היא בדרך כלל חלק ממנו (עץ בעציץ), לא רקע שאפשר לעמוד לפניו */
        private val plantLabels = BooleanArray(256).also { t ->
            for (n in listOf("plant", "tree", "flower", "palm")) {
                val i = com.arsniper.ml.Ade20kClasses.NAMES.indexOf(n)
                if (i in 0..255) t[i] = true
            }
        }

        /** עצמים דקים ופתוחים: לא עולים מאחוריהם */
        private val softLabels = BooleanArray(256).also { t ->
            for (n in listOf("bed", "pillow", "cushion", "blanket")) Ade20kClasses.NAMES.indexOf(n).let { if (it >= 0) t[it] = true }
        }

        /** מפלצת שנפלה קרוב מזה לקצה המסך נגררת פנימה */
        private const val GROUNDED_EDGE = 0.07f

        /** כמה מותר לקצה העליון של העצם לעלות או לרדת מתחת לגוף, ברדיוסים */
        private const val RISE_FLAT_RADII = 0.6f
        private const val RISE_TRIES = 24
        private const val AUTO_WINDOW_MIN_RADIUS = 0.042f

        private val farOrSeatLabels = BooleanArray(256).also { t ->
            for (n in listOf("mountain", "hill", "seat")) Ade20kClasses.NAMES.indexOf(n).let { if (it >= 0) t[it] = true }
        }

        private val stairLabels = BooleanArray(256).also { t ->
            for (n in listOf("stairs", "stairway", "step")) Ade20kClasses.NAMES.indexOf(n).let { if (it >= 0) t[it] = true }
        }

        private val openUnderLabels = BooleanArray(256).also { t ->
            for (n in listOf(
                "chair", "swivel chair", "stool", "bicycle", "minibike",
                "fence", "railing", "bannister", "streetlight", "pole"
            )) {
                val i = com.arsniper.ml.Ade20kClasses.NAMES.indexOf(n)
                if (i in 0..255) t[i] = true
            }
        }

        /** רוחב עצם נמוך (ברדיוסים) שדמות עולה מאחוריו צריכה */
        private const val RISE_WIDTH_RADII = 2.0f

        /** כמה (ביחידות תמונה) מתחת לעצם בודקים אם יש קרקע */
        private const val GROUND_PROBE = 0.012f

        /** מתחת לאדן של חלון: איפה בודקים (ברדיוסים), ומאיזה יחס עומק מה ששם הוא עצם קרוב ולא הקיר */
        private val SILL_PROBES = floatArrayOf(0.2f, 0.45f)
        private const val SILL_NEARER = 0.78f

        /** עצם אחר מאחורי המחבוא: עד איזה יחס מרחק אין ביניהם מקום לעמוד, ואיזה חלק מהדמות מותר שיהיה מולו */
        private const val CROWDED_DEPTH_RATIO = 1.45f
        private const val CROWDED_SHARE = 0.3f

        /** חלק הגוף התחתון, בכל צד בנפרד, שהעצם חייב להסתיר */
        private const val RISE_FEET_COVER = 0.6f

        /** הרגליים והזרועות של ציורים רחבים (תמנון) בולטות מעבר לחצי הרוחב הרגיל */
        private const val RISE_FEET_WIDTH = 1.35f

        /** הצצה מהצד: הגובה של בדיקת הראש, ומאיזה יחס עומק מה שנראה שם הוא כבר רקע ולא העצם */
        private const val HEAD_CHECK_RADII = 0.8f
        private const val HEAD_BEHIND_RATIO = 1.25f

        /** כמה (ברדיוסים) דמות שעולה מאחורי עצם יכולה להיות גבוהה מהמקום שבו היא באמת הייתה עומדת */
        private const val RISE_FLOAT_RADII = 1.6f
        private const val RISE_SINK_RADII = 1.6f

        /** עצם מסומן שלא נמצאה מתחתיו רצפה: הדמות לא גדולה מזה פי מי שהולך בגובה הבסיס שלו */
        private const val NO_FLOOR_MAX_SCALE = 1.3f

        /** כמה מתחת לעצם מסומן ממשיכים לחפש רצפה (הסימון נגמר קצת לפני הבסיס) */
        private const val MARK_GROUND_PROBE = 0.05f

        /** חלק הגוף שיצא מהמחבוא שחייב להיראות */
        private const val MIN_SEEN_SHARE = 0.6f

        /** כמה ניסיונות כושלים בחלונות (כשאף מפלצת לא חיה) עד שמוותרים על צליפה בחלונות */
        private const val WINDOW_MISSES_LIMIT = 36

        /** גדלים שמנסים למחבוא: צמוד לעצם, ואז רחוק יותר מאחוריו */
        private val FURTHER_BACK = floatArrayOf(1f, 0.82f, 0.67f)

        /** דמות שהורחקה לא קטנה מזה (חלק מגובה המסך), והרגליים שלה לא עולות יותר מזה */
        private const val FURTHER_MIN_HEIGHT = 0.11f
        private const val FURTHER_MAX_RISE = 0.2f
        private const val OFF_GROUND_FRAMES = 20


        /** מכפיל על גובה אדם בכל חישובי הגודל. היה 1.235 (כל המפלצות יצאו גדולות, בלי קטנות מרחוק) */
        private const val MONSTER_SIZE = 1.0f

        /** מפלצות שנכנסות מצד המסך: קטנות ב-10% מהשאר */
        private const val EDGE_SIZE_SCALE = 0.9f

        /** עצם קרוב שהחלק העליון שלו נמוך מזה (ביחידות רדיוס מעל הרגליים) מסתיר רק את הרגליים, ואפשר ללכת מאחוריו */
        private const val LOW_COVER_RADII = 1.7f

        /** גובה אדם אמיתי, וגובה הדמות המצוירת ביחידות רדיוס */
        private const val PERSON_HEIGHT_METERS = 1.7f
        private const val FIGURE_HEIGHT_RADII = 2.2f

        /** מקדם גודל בתמונה: גובה אדם (חלק מגובה התמונה) = scale * 1.7 / עומק במטרים */
        private const val DEFAULT_SCALE = 1.2f
        private const val MIN_SCALE = 0.4f
        private const val MAX_SCALE = 2.6f

        /** טווח גובה דמות גלויה (חלק מגובה המסך): מועדף, ואם אין מקום כזה: הרחב */
        private const val STRICT_MIN_HEIGHT = 0.10f
        private const val STRICT_MAX_HEIGHT = 0.34f
        private const val RELAXED_MIN_HEIGHT = 0.07f
        private const val RELAXED_MAX_HEIGHT = 0.40f

        /** טווח גובה דמות שקשורה למחבוא או לחלון */
        private const val SPOT_MIN_HEIGHT = 0.07f
        private const val SPOT_MAX_HEIGHT = 0.40f

        /** עצם שגובהו לפחות כך (ביחידות רדיוס) נחשב גבוה: מציצים מהצד שלו, אחרת עולים מאחוריו */
        private const val TALL_OBJECT_RADII = 2.1f

        /** גבהים אמיתיים (מטרים) של עצמים נפוצים, לכיול הסצנה */
        private val REAL_HEIGHTS = mapOf(
            "car" to 1.5f, "van" to 1.9f, "bus" to 3.0f,
            "ashcan" to 0.7f, "barrel" to 0.9f, "box" to 0.5f,
            "door" to 2.05f, "desk" to 0.75f, "table" to 0.75f,
            "bench" to 0.9f, "wardrobe" to 1.9f, "bookcase" to 1.9f,
            "cabinet" to 1.0f, "bicycle" to 1.0f, "minibike" to 1.1f
        )

        /** חצי רוחב הדמות ביחידות רדיוס (כולל הידיים) */
        private const val FIGURE_HALF_WIDTH = 0.6f

        /** אדן חלון נמוך מזה (גבוה על המסך) לא מתאים לאדם עומד */
        private const val WINDOW_MIN_SILL = 0.45f

        /** צליפה בחלונות: גם חלונות גבוהים, ומפלצות קטנות יותר (רחוקות) */
        private const val SNIPER_MIN_SILL = 0.08f

        /** חלון בהיר מזה (וגם בהיר מהתמונה) = רואים דרכו את החוץ, לא חדר */
        private const val WINDOW_OUTSIDE_LUMA = 0.6f
        /** מפלצת בחלון נמוכה מזה (חלק מגובה המסך) קטנה מדי. בחלונות של ג'ונגל 4 הישן היא הייתה 0.043, ודין: \"אם היה גדול ב-20 אחוז הייתי רוצה להשאיר\" */
        private const val SNIPER_MIN_HEIGHT = 0.052f

        /** אזורי הממשק במסך (עולם 0..1): פס עליון, ופינות תחתונות עם הג'ויסטיק וכפתור הירי */
        private const val HUD_TOP = 0.25f
        private const val HUD_TOP_ROW = 0.11f
        private const val HUD_BANNER_LEFT = 0.35f
        private const val HUD_BANNER_RIGHT = 0.65f
        private const val HUD_RIGHT_COLUMN = 0.84f
        private const val HUD_RIGHT_BOTTOM = 0.45f
        private const val HUD_BOTTOM = 0.56f
        private const val HUD_LEFT = 0.29f
        private const val HUD_RIGHT = 0.76f
        private const val WEAPON_TOP = 0.6f

        /** רצפה במרחק כזה (ברדיוסי דמות) מתחת לתחתית "חלון": זו דלת */
        private const val DOOR_SILL_RADII = 0.8f
        private const val WEAPON_LEFT = 0.36f
        private const val WEAPON_RIGHT = 0.64f

        /** צפיפות הדגימה בבדיקות הכיסוי (COVERAGE_STEPS בריבוע נקודות) */
        private const val COVERAGE_STEPS = 5
    }
}