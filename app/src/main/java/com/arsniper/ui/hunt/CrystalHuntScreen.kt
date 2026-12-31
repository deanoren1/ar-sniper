package com.arsniper.ui.hunt

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.coop.CoopClient
import com.arsniper.coop.CoopStatus
import com.arsniper.coop.HuntSync
import com.arsniper.data.PlayerProfile
import com.arsniper.game.hunt.BotAct
import com.arsniper.game.hunt.CoreRules
import com.arsniper.game.hunt.BotBrain
import com.arsniper.game.hunt.BotEvent
import com.arsniper.game.hunt.BotRules
import com.arsniper.game.hunt.Bot
import com.arsniper.game.hunt.Crystal
import com.arsniper.game.hunt.CrystalKind
import com.arsniper.game.hunt.HuntRules
import com.arsniper.game.hunt.HuntState
import com.arsniper.game.model.Vec2
import com.arsniper.ui.components.GameButton
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.shop.tsp
import com.arsniper.audio.SoundPlayer
import com.arsniper.game.engine.ShotResult
import com.arsniper.game.engine.Weapon
import com.arsniper.ui.game.AmmoBar
import com.arsniper.ui.game.CrosshairOverlay
import com.arsniper.ui.game.FireButton
import com.arsniper.ui.game.Joystick
import com.arsniper.ui.game.WeaponLayer
import com.arsniper.ui.game.rememberWeaponArt
import com.arsniper.ui.theme.GameButtonStyle
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.sin

/**
 * CRYSTAL HUNT 1 נגד 1 בזירת הקריסטלים: יוצרים חדר או מצטרפים בקוד, ואז קרב של 3 דקות.
 * יורים בקריסטלים (כחול 1, סגול 2, כתום 5, קשת 10) וגם במפלצת של היריב (הבסה = 3 נקודות).
 * השחקן נשאר במקום, כמו במשחק הרגיל. אצל היריב הוא נראה כמפלצת שזזה לפי הכוונת שלו ויורה כשהוא יורה.
 * הדמויות כאן זמניות (מפלצות מהמשחק), עד שהדמויות התלת-ממדיות של דין יהיו מוכנות.
 */
private enum class HuntPhase { Lobby, Waiting, Battle, Result }

/** ציורים של הקרב. נטען לפי שם, כדי שקוד יעבוד גם לפני שכל הציורים בפנים (ואז מצויר משהו פשוט) */
internal class HuntArt(private val context: Context) {
    private fun load(name: String): ImageBitmap? {
        val id = context.resources.getIdentifier(name, "drawable", context.packageName)
        if (id == 0) return null
        return BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()
    }

    val arena = load("hunt_arena")
    val crosshair = load("hud_crosshair")

    /** פסי פריימים של כל קריסטל: הופעה, ריחוף וסיבוב, שבירה */
    val spawn = CrystalKind.values().associateWith { load("hunt_${it.key}_spawn") }
    val float = CrystalKind.values().associateWith { load("hunt_${it.key}_float") }
    val burst = CrystalKind.values().associateWith { load("hunt_${it.key}_burst") }

    /** מפלצות זמניות: כחול = מארח, אדום = אורח */
    val blueMonster = load("rig2_tundra_0_0")
    val redMonster = load("rig2_volcano_0_0")

    /** Dean's monsters (6x7 sheets from docs/blender/hunt_rig.py) */
    val botSheets = listOf("hunt_titan", "hunt_behemoth").associateWith { name -> loadBot(name) }

    private fun loadBot(name: String): BotSprite? {
        val id = context.resources.getIdentifier(name, "drawable", context.packageName)
        if (id == 0) return null
        val bmp = BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        // where the feet and the head are inside a cell (idle frame), so the monster stands on the floor at its height
        val cw = bmp.width / 6
        val ch = bmp.height / 7
        var top = ch
        var bottom = 0
        for (y in 0 until ch step 2) for (x in 0 until cw step 3) {
            if ((bmp.getPixel(x, y) ushr 24) > 80) { if (y < top) top = y; if (y > bottom) bottom = y }
        }
        if (bottom <= top) { top = 0; bottom = ch - 1 }
        return BotSprite(bmp.asImageBitmap(), top / ch.toFloat(), bottom / ch.toFloat())
    }

    /** קליע של היריב שעף לכיוון השחקן */
    val shotBlue = load("hunt_shot_blue")
    val shotRed = load("hunt_shot_red")
}

internal class BotSprite(val img: ImageBitmap, val top: Float, val feet: Float)

private const val SPAWN_FRAMES = 16
private const val FLOAT_FRAMES = 10
private const val BURST_FRAMES = 8

private class Shot(val fromX: Float, val fromY: Float, val born: Float)
private class Burst(val kind: CrystalKind, val x: Float, val y: Float, val born: Float, val mine: Boolean)
private class Popup(val text: String, val x: Float, val y: Float, val born: Float, val color: Color)

@Composable
fun CrystalHuntScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val art = remember { HuntArt(context) }
    // Dean's opponents in real-time 3D (falls back to the sprite sheets if Filament can't start)
    val bots3d = remember { HuntBots3D(context).also { it.init() } }
    DisposableEffect(Unit) { onDispose { bots3d.destroy() } }
    var phase by remember { mutableStateOf(HuntPhase.Lobby) }
    var joinCode by remember { mutableStateOf("") }
    val server = remember { CoopClient.savedServer(context) }
    val inbox = remember { ConcurrentLinkedQueue<HuntSync.Msg>() }
    var match by remember { mutableStateOf<HuntState?>(null) }
    var startNanos by remember { mutableLongStateOf(0L) }
    var frame by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf("") }
    var reward by remember { mutableIntStateOf(0) }

    // הכוונת שלי ומצב היריב (כולם 0..1 במסך)
    var aimX by remember { mutableFloatStateOf(0.5f) }
    var aimY by remember { mutableFloatStateOf(0.5f) }
    var stick by remember { mutableStateOf(Vec2.ZERO) }
    var firing by remember { mutableStateOf(false) }
    // the same gun as the main game: the equipped weapon, its magazine and reload, its first-person art and sound
    val equippedId = remember { PlayerProfile.equipped }
    val stats = remember { PlayerProfile.equippedStats() }
    val weapon = remember { Weapon(stats.magazine, stats.reloadSeconds) }
    val weaponArt = rememberWeaponArt(equippedId, remember { PlayerProfile.handLook }, remember { PlayerProfile.handItem })
    val soundPlayer = remember { SoundPlayer(context) }
    var tracerTarget by remember { mutableStateOf<Offset?>(null) }
    /** a press fires one shot right away (like the main game); holding keeps firing only with an automatic weapon */
    var firePressed by remember { mutableStateOf(false) }
    val op = remember { OpponentView() }
    val shots = remember { ArrayList<Shot>() }
    val bursts = remember { ArrayList<Burst>() }
    val popups = remember { ArrayList<Popup>() }
    var hurtAt by remember { mutableFloatStateOf(-10f) }
    /** last time the big crystal took a hit (white flash) */
    var coreHitAt by remember { mutableFloatStateOf(-10f) }
    // VS MONSTERS
    var botsMode by remember { mutableStateOf(false) }
    var solo by remember { mutableStateOf(false) }
    var brain by remember { mutableStateOf<BotBrain?>(null) }
    val botShots = remember { ArrayList<BotShotFx>() }
    var partnerAim by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    DisposableEffect(Unit) {
        CoopClient.onText = { text -> HuntSync.parse(text)?.let { inbox.add(it) } }
        onDispose {
            HuntSync.quit()
            CoopClient.onText = null
            CoopClient.disconnect()
        }
    }

    fun beginBattle(seed: Long, iAmHost: Boolean, bots: Boolean = false) {
        botsMode = bots
        brain = if (bots) BotBrain(seed) else null
        botShots.clear()
        partnerAim = null
        match = HuntState(seed, iAmHost)
        startNanos = System.nanoTime()
        shots.clear(); bursts.clear(); popups.clear()
        aimX = 0.5f; aimY = 0.5f
        weapon.reset()
        tracerTarget = null
        op.reset()
        phase = HuntPhase.Battle
    }

    // חדר: המארח מחכה ש"האורח מוכן", ואז שולח seed ומתחילים. האורח שולח "מוכן" כל שנייה עד שהקרב מתחיל
    LaunchedEffect(phase, CoopClient.status, CoopClient.role) {
        if (phase != HuntPhase.Waiting) return@LaunchedEffect
        while (phase == HuntPhase.Waiting) {
            if (CoopClient.status == CoopStatus.Connected && CoopClient.role == "guest") HuntSync.ready()
            while (true) {
                val m = inbox.poll() ?: break
                when (m) {
                    is HuntSync.Msg.Ready -> if (CoopClient.role == "host") {
                        val seed = System.nanoTime() xor 0x5DEECE66DL
                        HuntSync.start(seed, botsMode)
                        beginBattle(seed, true, botsMode)
                    }
                    is HuntSync.Msg.Start -> if (CoopClient.role == "guest") beginBattle(m.seed, false, m.bots)
                    else -> {}
                }
            }
            kotlinx.coroutines.delay(250)
        }
    }

    // the real screen shape of this phone (hit tests in screen fractions need it), not one device's
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val screenAspect = conf.screenWidthDp.toFloat() / conf.screenHeightDp.coerceAtLeast(1)
    // לולאת הקרב
    LaunchedEffect(phase) {
        if (phase != HuntPhase.Battle) return@LaunchedEffect
        var lastNanos = System.nanoTime()
        var lastAimSent = 0f
        var autoTimer = 0f
        var lastSnap = 0f
        val aspect = screenAspect
        while (phase == HuntPhase.Battle) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1e9f).coerceIn(0f, 0.05f)
            lastNanos = now
            val m = match ?: break
            val t = (now - startNanos) / 1e9f - HuntRules.COUNTDOWN_SECONDS

            // הודעות מהיריב
            while (true) {
                val msg = inbox.poll() ?: break
                when (msg) {
                    is HuntSync.Msg.Aim -> if (botsMode) partnerAim = msg.x to msg.y else op.target(msg.x, msg.y, t)
                    is HuntSync.Msg.Fire -> if (!botsMode) {
                        op.fired(t)
                        if (m.opAlive(t)) shots.add(Shot(op.x, op.muzzleY(), t))
                    }
                    is HuntSync.Msg.Bots -> brain?.let { b ->
                        applySnapshot(b, msg.v, t)
                        m.myScore = msg.team; m.opScore = msg.monsters
                        if (msg.coreBack > m.coreBackAt + 0.05f && msg.coreBack > t) m.coreBrokenAt = t // it just broke
                        if (msg.coreHp < m.coreHp) coreHitAt = t
                        m.coreHp = msg.coreHp; m.coreBackAt = msg.coreBack
                    }
                    is HuntSync.Msg.CoreHit -> if (m.iAmHost && botsMode) {
                        coreHitAt = t
                        if (m.hitCore(t, byTeam = true)) popups.add(Popup("+${CoreRules.POINTS}", CoreRules.X, CoreRules.Y, t, Color(0xFF8AD8FF)))
                    }
                    is HuntSync.Msg.BotShot -> brain?.bots?.getOrNull(msg.bot)?.let { bot ->
                        if (msg.target == 1) {
                            botShots.add(BotShotFx(bot.muzzleX(), bot.muzzleY(t), t, bot.id))
                            if (msg.hit) { m.hitMe(t, BotRules.SHOT_DAMAGE); hurtAt = t }
                        }
                    }
                    is HuntSync.Msg.BotHit -> brain?.let { b ->
                        if (b.hit(msg.bot, t, HuntRules.HIT_DAMAGE)) {
                            m.monsterDown()
                            val bot = b.bots[msg.bot]
                            popups.add(Popup("KO! +${HuntRules.DEFEAT_POINTS}", bot.x, bot.muzzleY(t), t, Color(0xFFFFE066)))
                        }
                    }
                    is HuntSync.Msg.Hit -> {
                        if (m.hitMe(t, msg.damage)) popups.add(Popup("DEFEATED!", 0.5f, 0.42f, t, Color(0xFFFF5A5A)))
                        hurtAt = t
                    }
                    is HuntSync.Msg.Claim -> if (m.iAmHost) {
                        val c = m.crystals.getOrNull(msg.id)
                        if (c != null && (if (botsMode) m.takeForTeam(msg.id) else m.take(msg.id, byMe = false))) {
                            HuntSync.taken(msg.id, byHost = false)
                            bursts.add(Burst(c.kind, c.x(t), c.y(t), t, mine = false))
                        }
                    }
                    is HuntSync.Msg.Taken -> if (!m.iAmHost) {
                        val c = m.crystals.getOrNull(msg.id)
                        val mine = !msg.byHost
                        if (c != null && m.take(msg.id, byMe = mine)) {
                            bursts.add(Burst(c.kind, c.x(t), c.y(t), t, mine))
                            if (mine) popups.add(Popup("+${c.kind.points}", c.x(t), c.y(t), t, Color(0xFFFFE066)))
                        }
                    }
                    is HuntSync.Msg.Quit, is HuntSync.Msg.PeerLeft -> {
                        result = "OPPONENT LEFT"
                        reward = HuntRules.WIN_COINS
                        PlayerProfile.addCoins(reward)
                        phase = HuntPhase.Result
                    }
                    else -> {}
                }
            }
            if (phase != HuntPhase.Battle) break
            m.tick(t)
            op.update(dt)

            // the monsters: the host (or the solo player) runs them, the guest only animates the snapshots
            val br = brain
            if (br != null && t >= 0f && t < HuntRules.MATCH_SECONDS) {
                if (m.iAmHost) {
                    val aims = ArrayList<Pair<Float, Float>>()
                    val targets = ArrayList<Int>()
                    if (m.myAlive(t)) { aims.add(aimX to aimY); targets.add(0) }
                    if (!solo && m.partnerAlive(t)) { partnerAim?.let { aims.add(it) }; targets.add(1) }
                    for (e in br.update(t, dt, aims, targets, m.visibleCrystals(t), aspect, m.coreAlive(t))) {
                        val bot = br.bots[when (e) { is BotEvent.Shot -> e.bot; is BotEvent.Grab -> e.bot; is BotEvent.CoreShot -> e.bot }]
                        when (e) {
                            is BotEvent.Shot -> if (e.target == 0) {
                                botShots.add(BotShotFx(bot.muzzleX(), bot.muzzleY(t), t, bot.id))
                                if (e.hit) {
                                    if (m.hitMe(t, BotRules.SHOT_DAMAGE)) popups.add(Popup("DEFEATED!", 0.5f, 0.42f, t, Color(0xFFFF5A5A)))
                                    hurtAt = t
                                }
                            } else {
                                if (e.hit) m.hitPartner(t, BotRules.SHOT_DAMAGE)
                                HuntSync.botShot(e.bot, 1, e.hit)
                            }
                            is BotEvent.CoreShot -> {
                                coreHitAt = t
                                if (m.hitCore(t, byTeam = false)) popups.add(Popup("+${CoreRules.POINTS}", CoreRules.X, CoreRules.Y, t, Color(0xFFFF7A6A)))
                            }
                            is BotEvent.Grab -> {
                                val c = m.crystals.getOrNull(e.crystal)
                                if (c != null && m.take(e.crystal, byMe = false)) {
                                    bursts.add(Burst(c.kind, c.x(t), c.y(t), t, mine = false))
                                    popups.add(Popup("+${c.kind.points}", c.x(t), c.y(t), t, Color(0xFFFF7A6A)))
                                    if (!solo) HuntSync.taken(e.crystal, byHost = true)
                                }
                            }
                        }
                    }
                    if (!solo && t - lastSnap > 0.1f) {
                        lastSnap = t
                        HuntSync.bots(snapshot(br, t), m.myScore, m.opScore, m.coreHp, m.coreBackAt)
                    }
                } else {
                    for (b in br.bots) b.update(t, dt)
                }
            }

            if (t >= 0f && t < HuntRules.MATCH_SECONDS) {
                // הכוונת זזה לפי הג'ויסטיק (מהירות, כמו במשחק)
                aimX = (aimX + stick.x * dt * 0.9f).coerceIn(0.03f, 0.97f)
                aimY = (aimY + stick.y * dt * 0.9f).coerceIn(0.08f, 0.92f)
                if (t - lastAimSent > 0.066f) { HuntSync.aim(aimX, aimY); lastAimSent = t }

                // ירי כמו במשחק: לחיצה = ירייה, החזקה = ירי רצוף רק בנשק אוטומטי; מחסנית וטעינה
                weapon.update(dt)
                var wantShot = false
                if (firePressed) { firePressed = false; autoTimer = 0f; wantShot = true }
                else if (firing && stats.autoRate > 0f) {
                    autoTimer += dt
                    if (autoTimer >= 1f / stats.autoRate) { autoTimer -= 1f / stats.autoRate; wantShot = true }
                }
                if (wantShot && m.myAlive(t) && weapon.tryFire() == ShotResult.Fired) {
                    soundPlayer.playShot(equippedId)
                    tracerTarget = Offset(aimX, aimY)
                    if (!solo) HuntSync.fire(aimX, aimY)
                    val c = m.crystalAt(t, aimX, aimY, aspect)
                    val onCore = c == null && botsMode && m.coreAt(t, aimX, aimY, aspect)
                    val hitBot = if (c == null && !onCore) brain?.botAt(aimX, aimY, aspect, t) else null
                    if (c != null) {
                        if (m.hitCrystal(c)) {
                            if (m.iAmHost) {
                                if (m.take(c.id, byMe = true)) {
                                    HuntSync.taken(c.id, byHost = true)
                                    bursts.add(Burst(c.kind, c.x(t), c.y(t), t, mine = true))
                                    popups.add(Popup("+${c.kind.points}", c.x(t), c.y(t), t, Color(0xFFFFE066)))
                                }
                            } else {
                                HuntSync.claim(c.id)
                            }
                        }
                    } else if (onCore) {
                        coreHitAt = t
                        if (m.iAmHost) {
                            if (m.hitCore(t, byTeam = true)) popups.add(Popup("+${CoreRules.POINTS}", CoreRules.X, CoreRules.Y, t, Color(0xFFFFE066)))
                        } else {
                            HuntSync.coreHit()
                        }
                    } else if (hitBot != null) {
                        if (m.iAmHost) {
                            if (brain!!.hit(hitBot.id, t, HuntRules.HIT_DAMAGE)) {
                                m.monsterDown()
                                popups.add(Popup("KO! +${HuntRules.DEFEAT_POINTS}", hitBot.x, hitBot.muzzleY(t), t, Color(0xFFFFE066)))
                            }
                        } else {
                            HuntSync.botHit(hitBot.id)
                            if (hitBot.act != BotAct.Jump && hitBot.act != BotAct.Dodge) hitBot.start(BotAct.Hit, t)
                        }
                    } else if (!botsMode && m.opAlive(t) && op.contains(aimX, aimY, aspect)) {
                        HuntSync.hit(HuntRules.HIT_DAMAGE)
                        op.hurt(t)
                        if (m.hitOpponent(t, HuntRules.HIT_DAMAGE)) popups.add(Popup("KO! +${HuntRules.DEFEAT_POINTS}", op.x, op.muzzleY(), t, Color(0xFFFFE066)))
                    }
                }
            }
            shots.removeAll { t - it.born > 0.5f }
            botShots.removeAll { t - it.born > 0.5f }
            bursts.removeAll { t - it.born > 0.6f }
            popups.removeAll { t - it.born > 1.0f }

            if (t >= HuntRules.MATCH_SECONDS) {
                result = when {
                    m.myScore > m.opScore -> "VICTORY!"
                    m.myScore < m.opScore -> "DEFEAT"
                    else -> "DRAW"
                }
                if (!solo) HuntSync.bots(brain?.let { snapshot(it, t) } ?: FloatArray(0), m.myScore, m.opScore, m.coreHp, m.coreBackAt)
                reward = when (result) {
                    "VICTORY!" -> HuntRules.WIN_COINS
                    "DEFEAT" -> HuntRules.LOSE_COINS
                    else -> HuntRules.DRAW_COINS
                }
                PlayerProfile.addCoins(reward)
                phase = HuntPhase.Result
            }
            frame++
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0A0620))) {
        when (phase) {
            HuntPhase.Lobby, HuntPhase.Waiting -> HuntLobby(
                art = art,
                waiting = phase == HuntPhase.Waiting,
                code = CoopClient.code,
                status = CoopClient.message,
                joinCode = joinCode,
                onJoinCode = { joinCode = it.uppercase().take(6) },
                onCreate = { botsMode = false; solo = false; CoopClient.createRoom(server); phase = HuntPhase.Waiting },
                onTeam = { botsMode = true; solo = false; CoopClient.createRoom(server); phase = HuntPhase.Waiting },
                onSolo = { solo = true; beginBattle(System.nanoTime(), true, true) },
                onJoin = { solo = false; CoopClient.joinRoom(server, joinCode); phase = HuntPhase.Waiting },
                onCancel = { CoopClient.disconnect(); phase = HuntPhase.Lobby },
                onBack = onBack
            )

            HuntPhase.Battle -> {
                val m = match
                if (m != null) {
                    val t = (System.nanoTime() - startNanos) / 1e9f - HuntRules.COUNTDOWN_SECONDS
                    frame.hashCode()
                    val blueIsOp = !m.iAmHost
                    val br = brain
                    val use3d = br != null && bots3d.ok
                    if (use3d && br != null) {
                        val poses = br.bots.map {
                            HuntBots3D.Pose(it.id, it.sheet, it.x, it.feetY, it.height, it.lift(t), it.act, it.age(t), it.facingLeft, it.aimX)
                        }
                        SideEffect { bots3d.poses = poses }
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        drawArena(art)
                        if (br != null) {
                            for (b in br.bots.sortedBy { it.feetY }) {
                                if (use3d) drawBotShadow(b, t) else drawBot(art, b, t)
                            }
                        } else {
                            drawOpponent(art, op, m.opAlive(t), t, if (blueIsOp) art.blueMonster else art.redMonster)
                        }
                    }
                    if (use3d) HuntBots3DLayer(bots3d, Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize()) {
                        if (use3d && br != null) for (b in br.bots) drawBotBar(b, t)
                        if (br != null) drawCore(art, m, t, coreHitAt)
                        for (c in m.visibleCrystals(t)) drawCrystal(art, c, t)
                        if (br != null) for (b in br.bots) drawBotBeam(b, t)
                        for (b in bursts) drawBurst(art, b, t)
                        for (s in shots) drawShot(art, s, t, blueIsOp)
                        for (s in botShots) drawShot(art, Shot(s.fromX, s.fromY, s.born), t, blueIsOp = s.bot == 0)
                        for (p in popups) {
                            // הטקסט מצויר ב-Compose למטה; כאן רק הילה קטנה
                            val k = (t - p.born)
                            drawCircle(p.color.copy(alpha = (0.35f * (1f - k)).coerceAtLeast(0f)), size.height * 0.03f * (1f + k), Offset(p.x * size.width, (p.y - 0.05f * k) * size.height))
                        }
                        // פגיעה בי: הבזק אדום בשוליים
                        val hk = t - hurtAt
                        if (hk in 0f..0.35f) {
                            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0xAAFF2020)), center = center, radius = size.maxDimension * 0.6f), alpha = 1f - hk / 0.35f)
                        }
                    }
                    CrosshairOverlay(position = Offset(aimX, aimY))
                    // the first-person gun at the bottom, turning toward the crosshair; see-through when it covers the aim or a monster
                    if (weaponArt != null) {
                        val covers = weaponCovers(aimX, aimY, br, t, screenAspect)
                        val weaponAlpha by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (covers) 0.3f else 1f,
                            animationSpec = androidx.compose.animation.core.tween(180),
                            label = "huntWeaponAlpha"
                        )
                        com.arsniper.ui.game.ShotLayer(weaponArt, weapon, System.nanoTime(), tracerTarget)
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = weaponAlpha }) {
                            WeaponLayer(art = weaponArt, weapon = weapon, nowNanos = System.nanoTime(), tracerTarget = tracerTarget, aimX = aimX, aimY = aimY)
                        }
                    }
                    HuntHud(m, t, popups, botsMode)
                    if (t >= 0f && t < HuntRules.MATCH_SECONDS) {
                        Joystick(onMove = { stick = it }, modifier = Modifier.align(Alignment.BottomStart).padding(start = 74.dp, bottom = 32.dp))
                        AmmoBar(
                            ammo = weapon.ammo, magSize = weapon.magSize, reloading = weapon.reloading,
                            onReload = { weapon.reload() },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 34.dp)
                        )
                        FireButton(
                            onPress = { firing = true; firePressed = true },
                            onRelease = { firing = false },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = 32.dp)
                        )
                    }
                    if (!m.myAlive(t)) {
                        OutlinedText(
                            "RESPAWN IN ${(m.myRespawnAt - t).toInt() + 1}", fontSize = 30.sp, color = Color(0xFFFF6A6A),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    if (t < 0f) {
                        OutlinedText("${(-t).toInt() + 1}", fontSize = 96.sp, color = Color(0xFFFFE066), modifier = Modifier.align(Alignment.Center))
                    }
                }
            }

            HuntPhase.Result -> {
                val m = match
                if (art.arena != null) Image(art.arena, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                HuntResult(result, m?.myScore ?: 0, m?.opScore ?: 0, if (botsMode) "MONSTERS" else "RIVAL", reward, onBack)
            }
        }
    }
}

/** the end of a hunt, in the popup family */
@Composable
internal fun HuntResult(result: String, mine: Int, theirs: Int, rival: String, reward: Int, onBack: () -> Unit) = com.arsniper.ui.components.PopupLayer { m ->
    val crest = when (result) { "DEFEAT" -> com.arsniper.ui.components.Crest.Lose; "DRAW" -> com.arsniper.ui.components.Crest.Versus; else -> com.arsniper.ui.components.Crest.Win }
    com.arsniper.ui.components.CrestPopup(m, crest, result, width = 860f, crestW = 580f) {
        Row(horizontalArrangement = Arrangement.spacedBy(m.u * 18f)) {
            com.arsniper.ui.components.RewardTile(m, com.arsniper.R.drawable.hi_target, "$mine", "YOU", Modifier.weight(1f))
            com.arsniper.ui.components.RewardTile(m, com.arsniper.R.drawable.hi_monster, "$theirs", rival, Modifier.weight(1f))
            if (reward > 0) com.arsniper.ui.components.RewardTile(m, com.arsniper.R.drawable.shop_coin2, "+$reward", "COINS", Modifier.weight(1f))
        }
        com.arsniper.ui.components.PopButton(m, "BACK", com.arsniper.ui.components.PopColor.Green, Modifier.fillMaxWidth(), onClick = onBack)
    }
}

/** איך היריב נראה אצלי: מפלצת שזזה לפי הכוונת שלו, יורה כשהוא יורה, ונפגעת כשאני פוגע */
private class OpponentView {
    var x = 0.5f
    private var targetX = 0.5f
    var vx = 0f
    var firedAt = -10f
    var hurtAt = -10f
    var facingLeft = false
    val feetY = 0.7f
    val height = 0.34f

    fun reset() { x = 0.5f; targetX = 0.5f; vx = 0f; firedAt = -10f; hurtAt = -10f }

    /** הכוונת של היריב (0..1) הופכת למיקום של המפלצת שלו בזירה */
    fun target(aimX: Float, aimY: Float, t: Float) { targetX = 0.18f + 0.64f * aimX }

    fun fired(t: Float) { firedAt = t }
    fun hurt(t: Float) { hurtAt = t }

    fun update(dt: Float) {
        val old = x
        x += (targetX - x) * (1f - kotlin.math.exp(-6f * dt))
        vx = if (dt > 0f) (x - old) / dt else 0f
        if (abs(vx) > 0.02f) facingLeft = vx < 0f
    }

    fun muzzleY() = feetY - height * 0.6f

    fun contains(px: Float, py: Float, aspect: Float): Boolean {
        val halfW = height * 0.32f / aspect
        return px in (x - halfW)..(x + halfW) && py in (feetY - height * 0.95f)..feetY
    }
}

private fun DrawScope.drawArena(art: HuntArt) {
    val img = art.arena
    if (img == null) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1A0E40), Color(0xFF3A1A70), Color(0xFF120830))))
        return
    }
    // ממלא את המסך (חיתוך במרכז)
    val s = maxOf(size.width / img.width, size.height / img.height)
    val w = img.width * s
    val h = img.height * s
    drawImage(img, dstOffset = IntOffset(((size.width - w) / 2f).toInt(), ((size.height - h) / 2f).toInt()), dstSize = IntSize(w.toInt(), h.toInt()))
}

/** פריים מתוך פס אופקי של N פריימים */
private fun DrawScope.drawStrip(img: ImageBitmap, frames: Int, frame: Int, cx: Float, cy: Float, h: Float, alpha: Float = 1f) {
    val fw = img.width / frames
    val f = frame.coerceIn(0, frames - 1)
    val w = h * fw / img.height
    drawImage(
        img, srcOffset = IntOffset(f * fw, 0), srcSize = IntSize(fw, img.height),
        dstOffset = IntOffset((cx - w / 2f).toInt(), (cy - h / 2f).toInt()), dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
        alpha = alpha
    )
}

private fun kindColor(k: CrystalKind) = when (k) {
    CrystalKind.Blue -> Color(0xFF4FC3FF)
    CrystalKind.Purple -> Color(0xFFB45CFF)
    CrystalKind.Orange -> Color(0xFFFF9A2E)
    CrystalKind.Rainbow -> Color(0xFFFF6AD5)
}

private fun DrawScope.drawCrystal(art: HuntArt, c: Crystal, t: Float) {
    val age = t - c.at
    val cx = c.x(t) * size.width
    val cy = c.y(t) * size.height
    val h = size.height * (if (c.kind == CrystalKind.Rainbow) 0.15f else 0.13f)
    // נעלם בהדרגה בשנייה האחרונה
    val fade = ((c.at + c.lifetime - t) / 0.8f).coerceIn(0f, 1f)
    val spawn = art.spawn[c.kind]
    val float = art.float[c.kind]
    if (age < 0.6f && spawn != null) {
        // רק 8 פריימי ההופעה (טבעת, קרן, הקריסטל מופיע); אחריהם ישר הריחוף
        drawStrip(spawn, SPAWN_FRAMES, (age / 0.6f * 8f).toInt().coerceAtMost(7), cx, cy, h, fade)
    } else if (float != null) {
        drawStrip(float, FLOAT_FRAMES, ((age * 10f).toInt()) % FLOAT_FRAMES, cx, cy, h, fade)
    } else {
        val col = kindColor(c.kind)
        drawCircle(col.copy(alpha = 0.35f * fade), h * 0.6f, Offset(cx, cy))
        drawCircle(col.copy(alpha = fade), h * 0.3f, Offset(cx, cy))
    }
}

private fun DrawScope.drawBurst(art: HuntArt, b: Burst, t: Float) {
    val k = ((t - b.born) / 0.6f).coerceIn(0f, 1f)
    val img = art.burst[b.kind]
    val cx = b.x * size.width
    val cy = b.y * size.height
    if (img != null) {
        drawStrip(img, BURST_FRAMES, (k * BURST_FRAMES).toInt(), cx, cy, size.height * 0.18f)
    } else {
        drawCircle(kindColor(b.kind).copy(alpha = 1f - k), size.height * (0.04f + 0.1f * k), Offset(cx, cy))
    }
}

private fun DrawScope.drawShot(art: HuntArt, s: Shot, t: Float, blueIsOp: Boolean) {
    // הקליע של היריב עף מהמפלצת שלו אל מרכז המסך ומתקרב (גדל)
    val k = ((t - s.born) / 0.45f).coerceIn(0f, 1f)
    val x = (s.fromX + (0.5f - s.fromX) * k) * size.width
    val y = (s.fromY + (0.62f - s.fromY) * k) * size.height
    val r = size.height * (0.02f + 0.09f * k * k)
    val img = if (blueIsOp) art.shotBlue else art.shotRed
    if (img != null) {
        val w = r * 2.4f
        drawImage(img, dstOffset = IntOffset((x - w / 2f).toInt(), (y - w / 2f).toInt()), dstSize = IntSize(w.toInt().coerceAtLeast(1), w.toInt().coerceAtLeast(1)), alpha = 1f - 0.3f * k)
    } else {
        val col = if (blueIsOp) Color(0xFF6FD0FF) else Color(0xFFFF8A3A)
        drawCircle(col.copy(alpha = 0.4f), r * 1.6f, Offset(x, y))
        drawCircle(Color.White, r * 0.6f, Offset(x, y))
    }
}

/**
 * המפלצת של היריב, מגיליון rig2 (6 עמודות x 9 שורות): עמידה מלפנים, הליכה מהצד כשהוא מזיז את הכוונת,
 * ירי מלפנים (עם קפיצה קטנה, כמו שדין תיאר), פגיעה, ומוות כשהוא מובס.
 */
private fun DrawScope.drawOpponent(art: HuntArt, op: OpponentView, alive: Boolean, t: Float, sheet: ImageBitmap?) {
    val feet = op.feetY * size.height
    val h = op.height * size.height
    val cx = op.x * size.width
    // צל
    drawOval(Color.Black.copy(alpha = 0.3f), Offset(cx - h * 0.3f, feet - h * 0.04f), Size(h * 0.6f, h * 0.08f))
    if (sheet == null) {
        drawCircle(Color(0xFFFF5A5A), h * 0.3f, Offset(cx, feet - h * 0.5f))
        return
    }
    val cw = sheet.width / 6
    val ch = sheet.height / 9
    val sinceFire = t - op.firedAt
    val sinceHurt = t - op.hurtAt
    var row: Int
    var col: Int
    var flip = false
    var hop = 0f
    when {
        !alive -> { row = 5; col = 5.coerceAtMost(((t * 8f).toInt() % 6)) }
        sinceHurt in 0f..0.3f -> { row = 7; col = (sinceHurt / 0.1f).toInt().coerceIn(0, 2) }
        sinceFire in 0f..0.35f -> {
            row = 7; col = 3 + (sinceFire / 0.12f).toInt().coerceIn(0, 2)
            hop = sin((sinceFire / 0.35f) * Math.PI.toFloat()) * h * 0.08f
        }
        abs(op.vx) > 0.03f -> { row = 1; col = ((t * 10f).toInt()) % 6; flip = op.facingLeft }
        else -> { row = 0; col = 0 }
    }
    val drawH = h
    val drawW = drawH * cw / ch
    val top = feet - drawH - hop
    val breathe = if (row == 0) 1f + 0.015f * sin(t * 3f) else 1f
    withTransform({
        if (flip) scale(-1f, 1f, Offset(cx, feet))
        scale(1f, breathe, Offset(cx, feet))
    }) {
        drawImage(
            sheet, srcOffset = IntOffset(col * cw, row * ch), srcSize = IntSize(cw, ch),
            dstOffset = IntOffset((cx - drawW / 2f).toInt(), top.toInt()), dstSize = IntSize(drawW.toInt(), drawH.toInt()),
            alpha = if (!alive) 0.7f else 1f
        )
    }
}

/** is the gun (from the bottom center toward the crosshair) over the crosshair or a monster? then it goes see-through */
private fun weaponCovers(aimX: Float, aimY: Float, br: BotBrain?, t: Float, va: Float): Boolean {
    val bx = 0.5f * va
    val by = 1.02f
    var dx = aimX * va - bx
    var dy = aimY - by
    val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1e-3f)
    dx /= len; dy /= len
    val ex = dx * 0.42f
    val ey = dy * 0.42f
    fun near(px: Float, py: Float): Boolean {
        val x = px * va
        val k = (((x - bx) * ex + (py - by) * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f)
        val cx = bx + ex * k
        val cy = by + ey * k
        return (x - cx) * (x - cx) + (py - cy) * (py - cy) < 0.09f * 0.09f
    }
    if (near(aimX, aimY)) return true
    return br?.bots?.any { b -> b.alive(t) && (near(b.x, b.feetY - b.height * 0.5f) || near(b.x, b.feetY - b.height * 0.9f)) } == true
}

@Composable
private fun HuntHud(m: HuntState, t: Float, popups: List<Popup>, bots: Boolean) {
    val mine = if (m.iAmHost) Color(0xFF3D8BFF) else Color(0xFFE5483A)
    val theirs = if (m.iAmHost) Color(0xFFE5483A) else Color(0xFF3D8BFF)
    val left = (HuntRules.MATCH_SECONDS - t.coerceAtLeast(0f)).coerceAtLeast(0f).toInt()
    Box(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
        ) {
            ScoreBox(if (bots) "TEAM · YOU" else if (m.iAmHost) "BLUE · YOU" else "RED · YOU", m.myScore, if (bots) Color(0xFF3D8BFF) else mine)
            OutlinedText(
                "${left / 60}:${(left % 60).toString().padStart(2, '0')}", fontSize = 26.sp,
                modifier = Modifier.background(Color(0xCC0A0A2A), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 2.dp)
            )
            ScoreBox(if (bots) "MONSTERS" else if (m.iAmHost) "RED" else "BLUE", m.opScore, if (bots) Color(0xFFE5483A) else theirs)
        }
        // חיים: שלי למטה במרכז, של היריב מעליו
        HpBar(m.myHp, mine, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).width(260.dp))
        if (!bots) HpBar(m.opHp, theirs, Modifier.align(Alignment.TopCenter).padding(top = 62.dp).width(180.dp))
        for (p in popups) {
            val k = t - p.born
            OutlinedText(
                p.text, fontSize = 26.sp, color = p.color,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 0.dp)
                    .offsetFraction(p.x, p.y - 0.06f - 0.05f * k)
            )
        }
    }
}

/** מיקום לפי חלק מהמסך (0..1) */
private fun Modifier.offsetFraction(fx: Float, fy: Float): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place((fx * constraints.maxWidth - placeable.width / 2f).toInt(), (fy * constraints.maxHeight - placeable.height / 2f).toInt())
    }
}

@Composable
private fun ScoreBox(label: String, score: Int, color: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.6f))), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 2.dp)
    ) {
        OutlinedText(label, fontSize = 11.sp, outline = null)
        OutlinedText("$score", fontSize = 26.sp)
    }
}

@Composable
private fun HpBar(hp: Int, color: Color, modifier: Modifier) {
    val f = (hp / HuntRules.MAX_HP.toFloat()).coerceIn(0f, 1f)
    Box(modifier.height(14.dp).background(Color(0xAA000000), RoundedCornerShape(7.dp))) {
        Box(Modifier.fillMaxWidth(f).height(14.dp).background(color, RoundedCornerShape(7.dp)))
    }
}

@Composable
internal fun HuntLobby(
    art: HuntArt,
    waiting: Boolean,
    code: String,
    status: String,
    joinCode: String,
    onJoinCode: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onTeam: () -> Unit,
    onSolo: () -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        if (art.arena != null) Image(art.arena, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0x66081028)))
        androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
            com.arsniper.ui.shop.ShopSafeArea { m ->
                val u = m.u
                fun sz(v: Float) = u * v
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(horizontal = m.gutter, vertical = u * 8f)) {
                    Box(Modifier.fillMaxWidth().height(maxOf(60.dp, u * 116f)), contentAlignment = Alignment.CenterStart) {
                        androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Family) {
                            com.arsniper.ui.components.GameIconButton(com.arsniper.ui.components.GameIcon.Back, onClick = if (waiting) onCancel else onBack, style = GameButtonStyle.Primary, size = 56.dp)
                        }
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { com.arsniper.ui.components.SystemTitle("CRYSTAL HUNT", u * 124f, com.arsniper.R.drawable.hi_target) }
                    }
                    Spacer(Modifier.weight(1f))
                    if (waiting) com.arsniper.ui.components.SystemPanel(m, Modifier.width(u * 900f)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 20f), modifier = Modifier.fillMaxWidth().padding(u * 36f)) {
                            if (code.isNotEmpty()) OutlinedText("ROOM  $code", fontSize = sz(84f).tsp(), color = com.arsniper.ui.components.Ds.Gold, maxLines = 1, tight = true)
                            OutlinedText(status.ifEmpty { "Connecting..." }, fontSize = sz(36f).tsp(), textAlign = TextAlign.Center)
                            OutlinedText("Waiting for the other player...", fontSize = sz(34f).tsp(), color = com.arsniper.ui.components.Ds.Muted, outline = null)
                            com.arsniper.ui.components.PopButton(m, "CANCEL", com.arsniper.ui.components.PopColor.Red, Modifier.width(u * 420f), onClick = onCancel)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(u * 28f), modifier = Modifier.width(minOf(u * 1500f, m.w - m.gutter * 2))) {
                            HuntCard(m, "1 VS 1", "3 minutes, the higher score wins", Modifier.weight(1f)) {
                                com.arsniper.ui.components.PopButton(m, "CREATE ROOM", com.arsniper.ui.components.PopColor.Green, Modifier.fillMaxWidth(), 116f, art = com.arsniper.R.drawable.hi_create, onClick = onCreate)
                                Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = joinCode, onValueChange = onJoinCode, singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 20.sp, textAlign = TextAlign.Center),
                                        placeholder = { Text("CODE", color = Color(0xFFAFC4E9), fontSize = 18.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = Color(0xFF0A1738), focusedContainerColor = Color(0xFF0A1738), unfocusedBorderColor = Color(0xFF398DEB), focusedBorderColor = Color(0xFFFFC52E)
                                        ),
                                        shape = RoundedCornerShape(u * 30f), modifier = Modifier.weight(1f)
                                    )
                                    com.arsniper.ui.components.PopButton(m, "JOIN", com.arsniper.ui.components.PopColor.Blue, Modifier.weight(1f), 116f, art = com.arsniper.R.drawable.hi_join, enabled = joinCode.length >= 4, onClick = onJoin)
                                }
                            }
                            HuntCard(m, "VS MONSTERS", "Beat the monster team to the crystals", Modifier.weight(1f)) {
                                com.arsniper.ui.components.PopButton(m, "PLAY SOLO", com.arsniper.ui.components.PopColor.Green, Modifier.fillMaxWidth(), 116f, art = com.arsniper.R.drawable.hi_person, onClick = onSolo)
                                com.arsniper.ui.components.PopButton(m, "TEAM ROOM (2)", com.arsniper.ui.components.PopColor.Blue, Modifier.fillMaxWidth(), 116f, art = com.arsniper.R.drawable.hi_friends, onClick = onTeam)
                            }
                        }
                        Spacer(Modifier.height(u * 24f))
                        OutlinedText(
                            "Shoot crystals: blue +1 · purple +2 · orange +5 · rainbow +10 · big crystal +15. Hit your rival's monster: KO +3.", fontSize = sz(29f).tsp(), outline = null, textAlign = TextAlign.Center,
                            modifier = Modifier.background(Color(0xB3081230), RoundedCornerShape(50)).padding(horizontal = u * 28f, vertical = u * 10f)
                        )
                    }
                    Spacer(Modifier.weight(1.3f))
                }
            }
        }
    }
}

@Composable
private fun HuntCard(m: com.arsniper.ui.shop.ShopMetrics, title: String, note: String, modifier: Modifier, content: @Composable () -> Unit) = com.arsniper.ui.components.SystemPanel(m, modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(m.u * 20f), modifier = Modifier.fillMaxWidth().padding(m.u * 32f)) {
        OutlinedText(title, fontSize = (m.u * 64f).tsp(), color = com.arsniper.ui.components.Ds.Gold, maxLines = 1, tight = true)
        OutlinedText(note, fontSize = (m.u * 30f).tsp(), color = com.arsniper.ui.components.Ds.Muted, outline = null, maxLines = 1, tight = true)
        content()
    }
}

/** screenshots only */
@Composable
internal fun HuntShots() {
    val context = LocalContext.current
    HuntLobby(remember { HuntArt(context) }, false, "", "", "", {}, {}, {}, {}, {}, {}, {})
}

private class BotShotFx(val fromX: Float, val fromY: Float, val born: Float, val bot: Int)

/** host -> guest: per monster x, act, age of the act, alive, facing left, hp */
private fun snapshot(br: BotBrain, t: Float): FloatArray {
    val v = FloatArray(br.bots.size * SNAP)
    for ((i, b) in br.bots.withIndex()) {
        val o = i * SNAP
        v[o] = b.x
        v[o + 1] = b.act.ordinal.toFloat()
        v[o + 2] = b.age(t)
        v[o + 3] = if (b.alive(t)) 1f else 0f
        v[o + 4] = if (b.facingLeft) 1f else 0f
        v[o + 5] = b.hp.toFloat()
        v[o + 6] = b.aimX
        v[o + 7] = b.aimY
    }
    return v
}

private fun applySnapshot(br: BotBrain, v: FloatArray, t: Float) {
    for ((i, b) in br.bots.withIndex()) {
        val o = i * SNAP
        if (v.size < o + SNAP) return
        b.x = v[o]
        b.targetX = b.x
        val act = BotAct.values().getOrElse(v[o + 1].toInt()) { BotAct.Idle }
        if (act != b.act || act == BotAct.Fire || act == BotAct.Jump) { b.act = act; b.actAt = t - v[o + 2] }
        b.respawnAt = if (v[o + 3] > 0.5f) -1f else t + 1f
        b.facingLeft = v[o + 4] > 0.5f
        b.hp = v[o + 5].toInt()
        b.aimX = v[o + 6]
        b.aimY = v[o + 7]
    }
}

/** values per monster in the snapshot */
private const val SNAP = 8

/** the big crystal: the rainbow crystal's spin frames, large, over the floor circle, with a ring of hits left */
private fun DrawScope.drawCore(art: HuntArt, m: HuntState, t: Float, hitAt: Float) {
    val cx = CoreRules.X * size.width
    val h = size.height * 0.27f
    if (!m.coreAlive(t)) {
        // broke: a big burst, then a faint glow where the next one will come
        val k = (t - m.coreBrokenAt) / 0.7f
        val cy = CoreRules.Y * size.height
        val img = art.burst[CrystalKind.Rainbow]
        if (k in 0f..1f) {
            if (img != null) drawStrip(img, BURST_FRAMES, (k * BURST_FRAMES).toInt(), cx, cy, h * 1.6f)
            else drawCircle(Color(0xFFFF6AD5).copy(alpha = 1f - k), h * (0.3f + 0.5f * k), Offset(cx, cy))
        }
        val soon = 1f - ((m.coreBackAt - t) / 2f).coerceIn(0f, 1f)
        if (soon > 0f) drawCircle(Color(0xFFB45CFF).copy(alpha = 0.25f * soon), h * 0.35f * soon, Offset(cx, cy))
        return
    }
    val age = t - m.coreBackAt
    val cy = (CoreRules.Y + 0.012f * sin(t * 1.7f)) * size.height
    val pulse = 0.85f + 0.15f * sin(t * 3.1f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0x88C070FF), Color(0x33FF6AD5), Color.Transparent), center = Offset(cx, cy), radius = h * 0.75f * pulse),
        h * 0.75f * pulse, Offset(cx, cy)
    )
    val spawn = art.spawn[CrystalKind.Rainbow]
    val float = art.float[CrystalKind.Rainbow]
    if (age < 0.8f && spawn != null) {
        drawStrip(spawn, SPAWN_FRAMES, (age / 0.8f * 8f).toInt().coerceAtMost(7), cx, cy, h)
    } else if (float != null) {
        drawStrip(float, FLOAT_FRAMES, ((age * 7f).toInt()) % FLOAT_FRAMES, cx, cy, h)
    } else {
        drawCircle(Color(0xFFFF6AD5), h * 0.3f, Offset(cx, cy))
    }
    val hk = t - hitAt
    if (hk in 0f..0.12f) drawCircle(Color.White.copy(alpha = 0.45f * (1f - hk / 0.12f)), h * 0.32f, Offset(cx, cy))
    // hits left
    val r = h * 0.46f
    drawArc(Color(0x66000000), 0f, 360f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(width = h * 0.035f))
    drawArc(
        Color(0xFFFFE066), -90f, 360f * m.coreHp / CoreRules.HITS.toFloat(), false,
        Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(width = h * 0.035f, cap = StrokeCap.Round)
    )
}

/** a monster shooting its crystal: a short laser from its gun to the crystal */
private fun DrawScope.drawBotBeam(b: Bot, t: Float) {
    if (b.act != BotAct.Fire || b.aimX < 0f) return
    val k = b.age(t) / 0.16f
    if (k !in 0f..1f) return
    val from = Offset(b.muzzleX() * size.width, b.muzzleY(t) * size.height)
    val to = Offset(b.aimX * size.width, b.aimY * size.height)
    val col = if (b.id == 0) Color(0xFF7FE0FF) else Color(0xFFFF8A3A)
    val a = 1f - k
    drawLine(col.copy(alpha = 0.35f * a), from, to, strokeWidth = size.height * 0.018f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.9f * a), from, to, strokeWidth = size.height * 0.005f, cap = StrokeCap.Round)
    drawCircle(col.copy(alpha = 0.6f * a), size.height * 0.02f, to)
}

/** one monster: its sheet row by what it does, standing on its floor line, with a small health bar */
private fun DrawScope.drawBot(art: HuntArt, b: Bot, t: Float) {
    val sprite = art.botSheets[b.sheet]
    val lift = b.lift(t) * size.height
    val feet = b.feetY * size.height
    val h = b.height * size.height
    val cx = b.x * size.width
    val dead = !b.alive(t) || b.act == BotAct.Dead
    drawBotShadow(b, t)
    if (sprite == null) {
        drawCircle(if (b.id == 0) Color(0xFF6FD0FF) else Color(0xFFFF6A3A), h * 0.3f, Offset(cx, feet - lift - h * 0.5f))
        return
    }
    val img = sprite.img
    val cw = img.width / 6
    val ch = img.height / 7
    val row = if (dead) 6 else b.act.row
    val k = (b.age(t) / b.act.seconds)
    val col = when (b.act) {
        BotAct.Idle, BotAct.Walk -> ((b.age(t) / b.act.seconds) * 6f).toInt().mod(6)
        else -> (k * 6f).toInt().coerceIn(0, 5)
    }
    // the cell is scaled so that head-to-feet = the monster's height on screen
    val scale = h / ((sprite.feet - sprite.top) * ch)
    val dw = cw * scale
    val dh = ch * scale
    val top = feet - lift - sprite.feet * dh
    run {
        drawImage(
            img, srcOffset = IntOffset(col * cw, row * ch), srcSize = IntSize(cw, ch),
            dstOffset = IntOffset((cx - dw / 2f).toInt(), top.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()),
            alpha = if (dead) (1f - ((t - b.actAt) - 0.9f).coerceIn(0f, 1f)) else 1f
        )
    }
    drawBotBar(b, t)
}

/** the bot's shadow on its floor line, smaller while it is in the air */
private fun DrawScope.drawBotShadow(b: Bot, t: Float) {
    if (b.act == BotAct.Dead && b.age(t) > 2.4f) return
    val feet = b.feetY * size.height
    val h = b.height * size.height
    val cx = b.x * size.width
    val sh = 1f - (b.lift(t) / 0.13f) * 0.4f
    drawOval(Color.Black.copy(alpha = 0.32f * sh), Offset(cx - h * 0.3f * sh, feet - h * 0.04f), Size(h * 0.6f * sh, h * 0.08f))
}

/** small health bar over the bot's head */
private fun DrawScope.drawBotBar(b: Bot, t: Float) {
    if (!b.alive(t) || b.act == BotAct.Dead) return
    val feet = b.feetY * size.height
    val h = b.height * size.height
    val cx = b.x * size.width
    val lift = b.lift(t) * size.height
    val bw = h * 0.5f
    val by = feet - lift - h * 1.05f
    drawRect(Color(0xAA000000), Offset(cx - bw / 2f, by), Size(bw, h * 0.035f))
    drawRect(if (b.id == 0) Color(0xFF6FD0FF) else Color(0xFFFF7A3A), Offset(cx - bw / 2f, by), Size(bw * b.hp / BotRules.HP.toFloat(), h * 0.035f))
}
