package com.arsniper.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.ArmoryTab
import com.arsniper.game.progress.WeaponId

/**
 * כל האפקטים של המשחק (Dean ובנו בחרו אותם ב-ElevenLabs). הקבצים ב-res/raw נבנים ב-docs/tools/build_sounds.py,
 * שם כולם מיושרים לאותה עוצמה, כך שהאיזון בין הצלילים הוא רק כאן, ב-volume.
 *
 * vary = שינוי גובה אקראי קטן בכל ניגון, כדי שצליל שחוזר הרבה לא יישמע מוקלט.
 * gapMs = לא מנגנים אותו צליל שוב לפני שעבר הזמן הזה (שלושה כדורי פיזור שפוגעים יחד = פגיעה אחת).
 * big = אירוע גדול: כשיש יותר מדי צלילים יחד, הוא האחרון שנחתך.
 */
enum class Sfx(val res: Int, val volume: Float, val vary: Float = 0f, val gapMs: Long = 40, val big: Boolean = false) {
    // ירי: צליל לכל נשק בחנות
    ShotAssault(R.raw.shot_assault, 0.62f, 0.04f),
    ShotSmg(R.raw.shot_smg, 0.62f, 0.05f),
    ShotShotgun(R.raw.shot_shotgun, 0.68f, 0.04f),
    ShotSniper(R.raw.shot_sniper, 0.70f, 0.03f),
    ShotMinigun(R.raw.shot_minigun, 0.50f, 0.03f),
    ShotRocket(R.raw.shot_rocket, 0.68f, 0.04f),
    ShotFrost(R.raw.shot_frost, 0.64f, 0.04f),
    ShotTesla(R.raw.shot_tesla, 0.60f, 0.05f),
    ShotFlame(R.raw.shot_flame, 0.48f, 0.04f),
    ShotPortal(R.raw.shot_portal, 0.66f, 0.04f),
    ShotPulse(R.raw.shot_pulse, 0.52f, 0.04f),
    ShotBio(R.raw.shot_bio, 0.66f, 0.05f),
    ShotMortar(R.raw.shot_mortar, 0.72f, 0.04f),
    ShotGrenade(R.raw.shot_grenade, 0.70f, 0.04f),
    ShotRocketPod(R.raw.shot_rocketpod, 0.64f, 0.04f),
    ShotFreezer(R.raw.shot_freezer, 0.52f, 0.04f),
    ShotShield(R.raw.shot_shield, 0.62f, 0.04f),
    ShotDrone(R.raw.shot_drone, 0.48f, 0.05f),

    // פגיעה במפלצת: עסיסית לרובים רגילים, אנרגיה לחשמל/קרח/אנרגיה, כבדה לנשקים כבדים
    HitJuicy(R.raw.hit_juicy, 0.95f, 0.07f, 55),
    HitEnergy(R.raw.hit_energy, 0.90f, 0.06f, 55),
    HitHeavy(R.raw.hit_heavy, 1f, 0.06f, 55),
    BossHit(R.raw.sfx_boss_hit, 0.95f, 0.06f, 70),
    /** נקודת תורפה */
    WeakPoint(R.raw.sfx_weak_point, 1f, 0.03f, 55),
    MonsterDie(R.raw.sfx_monster_die, 0.95f, 0.07f, 70),
    BalloonPop(R.raw.sfx_balloon_pop, 0.85f, 0.05f),

    // מפלצות
    /** מפלצת קפצה למשחק. בשקט ולא ברצף */
    MonsterPopUp(R.raw.sfx_monster_popup, 0.45f, 0.08f, 900),
    /** מפלצת מתחילה להתכונן לירות */
    MonsterWarning(R.raw.sfx_monster_warning, 0.55f, 0.05f, 150),
    MonsterShoot(R.raw.sfx_monster_shoot, 0.60f, 0.06f, 90),
    /** קליע של מפלצת הושמד באוויר */
    ShotDestroyed(R.raw.sfx_shot_destroyed, 0.80f, 0.05f, 55),
    /** קליע (או קרח) נסדק ועוד לא הושמד */
    ShotCracked(R.raw.sfx_shot_cracked, 0.60f, 0.08f, 55),
    Explosion(R.raw.sfx_explosion, 0.90f, 0.05f, 90, big = true),

    // השחקן
    PlayerHit(R.raw.sfx_player_hit, 1f, 0.03f, 150, big = true),
    ShieldBlock(R.raw.sfx_shield_block, 0.80f, 0.04f, 70),
    Reload(R.raw.sfx_reload, 0.75f),
    Empty(R.raw.sfx_empty, 0.60f, 0.03f, 90),
    Coin(R.raw.sfx_coin, 0.40f, 0.03f, 140),
    Diamond(R.raw.sfx_diamond, 0.70f, 0f, 120),
    Pickup(R.raw.sfx_pickup, 0.70f, 0f, 80),
    Combo(R.raw.sfx_combo, 0.60f, 0f, 120),

    // יכולות
    Shockwave(R.raw.sfx_shockwave, 1f, big = true),
    ShieldUp(R.raw.sfx_shield_up, 0.80f, big = true),
    MegaBomb(R.raw.mega_bomb, 1f, big = true),
    TurretLands(R.raw.sfx_turret_land, 0.85f, big = true),
    TurretShot(R.raw.sfx_turret_shot, 0.50f, 0.06f),
    Freeze(R.raw.sfx_freeze, 0.85f, big = true),
    Heal(R.raw.sfx_heal, 0.90f, big = true),
    TimeSlow(R.raw.sfx_time_slow, 0.85f, big = true),

    // גלים, בוס וסיום
    WaveStart(R.raw.wave_start, 0.75f, big = true),
    WaveClear(R.raw.wave_clear, 0.75f, big = true),
    Win(R.raw.stage_win, 0.90f, big = true),
    Lose(R.raw.stage_lost, 0.80f, big = true),
    NewWorld(R.raw.new_world, 0.85f, big = true),
    BossAppears(R.raw.boss_appears, 0.90f, big = true),
    BossRoar(R.raw.boss_roar, 0.90f, 0.03f, 300, big = true),
    /** הבוס מתכונן להתקפה */
    BossCharge(R.raw.boss_charge, 0.75f, 0.04f, 300, big = true),
    BossDefeated(R.raw.boss_defeated, 1f, big = true),

    // תפריטים
    Button(R.raw.ui_button, 0.70f, 0.02f, 30),
    WeaponSelect(R.raw.ui_weapon_select, 0.65f),
    Upgrade(R.raw.ui_upgrade, 0.80f),
    Locked(R.raw.ui_locked, 0.70f),
    /** קנייה בחנות */
    Chest(R.raw.chest_open, 0.75f);

    companion object {
        /** מה שצריך בתפריטים בלבד */
        val MENU = setOf(Button, WeaponSelect, Upgrade, Locked, Chest)
        private val SHOTS = values().filter { it.name.startsWith("Shot") && it != ShotDestroyed && it != ShotCracked }.toSet()

        /** מה שצריך בקרב: הכול חוץ מהחנות, ומהיריות רק הנשק שביד. הפתיחה של הגל ראשונה, כי היא מתנגנת מיד */
        fun game(weapon: WeaponSound): Set<Sfx> =
            linkedSetOf(WaveStart, weapon.shot, weapon.hit) + (values().toSet() - SHOTS - setOf(WeaponSelect, Upgrade, Locked, Chest))

        /** צלילי הנשק שביד: הנשק מהחנות (itemId), ואם אין כזה לפי צורת הירי */
        fun weapon(itemId: String?, base: WeaponId): WeaponSound {
            val item = itemId?.let { Armory.item(it) }?.takeIf { it.base == base && Armory.isWeapon(it) }
            val hit = when {
                item == null -> if (base == WeaponId.Sniper) HitHeavy else HitJuicy
                item.id in ENERGY -> HitEnergy
                // להביור ומיניגאן הם "כבדים" בחנות אבל יורים ברצף: מכה כבדה 4 פעמים בשנייה מעייפת את האוזן
                item.tab == ArmoryTab.Heavy && item.base != WeaponId.Auto -> HitHeavy
                item.id == "gravity_gun" -> HitHeavy
                else -> HitJuicy
            }
            return when (item?.id) {
                "assault_rifle" -> WeaponSound(ShotAssault, hit)
                "smg" -> WeaponSound(ShotSmg, hit)
                "shotgun" -> WeaponSound(ShotShotgun, hit)
                "frost_cannon" -> WeaponSound(ShotFrost, hit)
                "pulse_rifle" -> WeaponSound(ShotPulse, hit)
                "bio_rifle" -> WeaponSound(ShotBio, hit)
                "rocket_launcher" -> WeaponSound(ShotRocket, hit)
                "mortar" -> WeaponSound(ShotMortar, hit)
                "grenade_launcher" -> WeaponSound(ShotGrenade, hit)
                "minigun" -> WeaponSound(ShotMinigun, hit)
                "flamethrower" -> WeaponSound(ShotFlame, hit)
                "rocket_pod" -> WeaponSound(ShotRocketPod, hit)
                "portal_gun" -> WeaponSound(ShotPortal, hit)
                "tesla_blaster" -> WeaponSound(ShotTesla, hit)
                "time_freezer" -> WeaponSound(ShotFreezer, hit)
                // אין לו צליל משלו: הפורטל, נמוך וכבד יותר
                "gravity_gun" -> WeaponSound(ShotPortal, hit, 0.78f)
                "shield_projector" -> WeaponSound(ShotShield, hit)
                "drone_launcher" -> WeaponSound(ShotDrone, hit)
                else -> WeaponSound(
                    when (base) {
                        WeaponId.Plasma -> ShotAssault
                        WeaponId.Auto -> ShotSmg
                        WeaponId.Spread -> ShotShotgun
                        WeaponId.Sniper -> ShotSniper
                    },
                    hit
                )
            }
        }

        private val ENERGY = setOf("frost_cannon", "pulse_rifle", "portal_gun", "tesla_blaster", "time_freezer", "shield_projector")

        /** הטעינה נגמרת עם הנקישה האחרונה: מתאימים את המהירות לזמן הטעינה של הנשק (בלי לעוות יותר מדי) */
        fun reloadRate(seconds: Float): Float = (RELOAD_CLICK_AT / seconds.coerceAtLeast(0.1f)).coerceIn(0.8f, 1.35f)
        private const val RELOAD_CLICK_AT = 1.16f
    }
}

/** ירייה ופגיעה של נשק. rate = גובה קבוע לנשק שמשתמש בצליל של נשק אחר */
class WeaponSound(val shot: Sfx, val hit: Sfx, val rate: Float = 1f)

/** עטיפה ל-SoundPool: טוענת את האפקטים ומנגנת אותם בהשהיה נמוכה. */
class SoundPlayer(context: Context, sounds: Set<Sfx>) {

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(16)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val ids = HashMap<Sfx, Int>()
    private val ready = HashSet<Int>()
    private val lastAt = LongArray(Sfx.values().size)
    private val later = Handler(Looper.getMainLooper())

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) synchronized(ready) { ready.add(sampleId) }
            else android.util.Log.e("SnapSound", "sound $sampleId failed to load: $status")
        }
        for (sfx in sounds) ids[sfx] = soundPool.load(context, sfx.res, 1)
    }

    /** משחק משותף (מארח): שומע כל צליל שמתנגן, כדי להעביר לשותף את האפקטים המשותפים */
    @Volatile var onPlay: ((Sfx, Float) -> Unit)? = null

    /** מנגן אפקט. rate = גובה הצליל (1 = רגיל) */
    fun play(sfx: Sfx, rate: Float = 1f) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt[sfx.ordinal] < sfx.gapMs) return
        lastAt[sfx.ordinal] = now
        onPlay?.invoke(sfx, rate)
        if (!PlayerProfile.soundOn) return
        val id = ids[sfx] ?: return
        val loaded = synchronized(ready) { ready.contains(id) }
        if (com.arsniper.StageTest.on) android.util.Log.i("SnapSound", "${sfx.name}${if (loaded) "" else " NOT READY"}")
        if (!loaded) return
        val pitch = rate * (1f + sfx.vary * (kotlin.random.Random.nextFloat() * 2f - 1f))
        soundPool.play(id, sfx.volume, sfx.volume, if (sfx.big) 2 else 1, 0, pitch.coerceIn(0.5f, 2f))
    }

    fun playShot(weapon: WeaponSound) = play(weapon.shot, weapon.rate)

    /** מנגן אחרי השהיה (למשל "עולם חדש" אחרי תרועת הניצחון). מתבטל כשיוצאים מהמסך */
    fun playLater(sfx: Sfx, delayMs: Long) {
        later.postDelayed({ play(sfx) }, delayMs)
    }

    fun release() {
        later.removeCallbacksAndMessages(null)
        soundPool.release()
    }
}

/** צלילי התפריטים: נגן אחד לכל האפליקציה, כדי שלחיצה תישמע גם כשהמסך מתחלף */
object UiSound {
    private var player: SoundPlayer? = null

    fun init(context: Context) {
        if (player == null) player = SoundPlayer(context.applicationContext, Sfx.MENU)
    }

    fun play(sfx: Sfx) {
        player?.play(sfx)
    }

    fun click() = play(Sfx.Button)
}
