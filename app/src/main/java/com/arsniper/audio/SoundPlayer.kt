package com.arsniper.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.arsniper.R

/** כל האפקטים של המשחק. הקבצים ב-res/raw (חוץ מהירייה, כולם מסונתזים) */
enum class Sfx(val res: Int, val volume: Float = 1f) {
    /** ירייה של השחקן */
    Shot(R.raw.sfx2_s01, 0.85f),

    /** מפלצת מתחילה להתכונן לירות */
    Telegraph(R.raw.sfx2_g21, 0.6f),

    /** קליע של מפלצת יצא */
    Launch(R.raw.sfx2_g05, 0.7f),

    /** שאגת הבוס בתחילת ההכנה */
    BossRoar(R.raw.sfx2_b02),

    /** קליע הושמד */
    Deflect(R.raw.sfx2_g23, 0.85f),

    /** קליע נסדק (עוד לא הושמד) */
    Crack(R.raw.sfx_crack),

    /** פגיעה בנקודת תורפה */
    Zone(R.raw.sfx2_g20, 0.85f),

    /** הקליע פגע בשחקן */
    PlayerHit(R.raw.sfx2_g06),

    /** מפלצת נפגעה ולא מתה */
    EnemyHurt(R.raw.sfx2_h01, 0.8f),

    /** מפלצת מתה */
    EnemyDie(R.raw.sfx2_g04, 0.9f),

    /** בלון התפוצץ */
    BalloonPop(R.raw.sfx2_g19, 0.85f),

    /** קומבו עלה */
    Combo(R.raw.sfx2_g08, 0.6f),

    WaveStart(R.raw.sfx2_b03, 0.85f),
    WaveClear(R.raw.sfx2_b04, 0.85f),
    Win(R.raw.sfx2_b05, 0.9f),
    Lose(R.raw.sfx2_b06, 0.85f),

    /** לחיצה על ירייה כשהמחסנית ריקה או בטעינה */
    Empty(R.raw.sfx2_g11, 0.7f),

    /** טעינה */
    Reload(R.raw.sfx2_g01, 0.8f),

    /** נאסף פרס */
    Pickup(R.raw.sfx2_g24, 0.8f),

    /** הלם */
    Boom(R.raw.sfx2_g12),

    /** מטבע או יהלום */
    Gem(R.raw.sfx2_g03, 0.7f),

    // נשקים (חדש, מצורפים בסוף)
    Blaster(R.raw.sfx2_s11, 0.8f),
    Minigun(R.raw.sfx2_s05, 0.7f),
    SniperShot(R.raw.sfx2_s04, 0.85f),
    Rocket(R.raw.sfx2_s06, 0.85f),
    Tesla(R.raw.sfx2_s08, 0.8f),
    Ice(R.raw.sfx2_s07, 0.8f),

    // יצורים ובוס
    MonsterGrowl(R.raw.monster_growl, 0.6f),
    MonsterSpawn(R.raw.sfx2_g22, 0.55f),
    MonsterScuttle(R.raw.monster_scuttle, 0.5f),
    MonsterChitter(R.raw.monster_chitter, 0.6f),
    DragonRoar(R.raw.sfx2_b02, 0.85f),
    BossEntrance(R.raw.sfx2_b01, 0.85f),
    WaveStartNew(R.raw.sfx2_b03, 0.8f),
    BossWindup(R.raw.sfx2_b09, 0.8f),

    // חבילה 2: פגיעות ופרסים
    HitCartoon(R.raw.sfx2_h03, 0.75f),
    DefeatPop(R.raw.sfx2_g04, 0.8f),
    ExplosionArcade(R.raw.sfx2_g07, 0.85f),
    Freeze(R.raw.sfx2_g09, 0.8f),
    CoinPickup(R.raw.sfx2_g02, 0.5f),
    GemPickup(R.raw.sfx2_g03, 0.6f),
    ComboUp(R.raw.sfx2_g08, 0.6f),
    BossHit(R.raw.sfx2_g28, 0.85f),

    // חבילה 3: ממשק ומשחק
    UiClick(R.raw.sfx2_g10, 0.5f),
    WeaponSelect(R.raw.sfx2_g25, 0.6f),
    ReloadNew(R.raw.sfx2_g01, 0.8f),
    UpgradeOk(R.raw.sfx2_g26, 0.7f),
    ChestOpen(R.raw.sfx2_b08, 0.8f),
    Victory(R.raw.sfx2_b05, 0.85f),
    Defeat(R.raw.sfx2_b06, 0.8f),
    CountTick(R.raw.sfx2_g27, 0.6f),
    PauseResume(R.raw.ui_pause_resume, 0.5f),

    // חבילה 4 (ElevenLabs): יריות לכל נשק בחנות, יכולות ואירועים
    Smg(R.raw.sfx2_s02, 0.7f),
    Shotgun(R.raw.sfx2_s03, 0.85f),
    Flamethrower(R.raw.sfx2_s09, 0.75f),
    PortalGun(R.raw.sfx2_s10, 0.8f),
    BioRifle(R.raw.sfx2_s12, 0.8f),
    Mortar(R.raw.sfx2_s13, 0.85f),
    GrenadeLauncher(R.raw.sfx2_s14, 0.85f),
    RocketPod(R.raw.sfx2_s15, 0.8f),
    TimeFreezer(R.raw.sfx2_s16, 0.8f),
    ShieldProjector(R.raw.sfx2_s17, 0.8f),
    DroneLauncher(R.raw.sfx2_s18, 0.8f),
    HitEnergy(R.raw.sfx2_h02, 0.75f),
    ShieldUp(R.raw.sfx2_g13, 0.8f),
    ShieldBlock(R.raw.sfx2_g14, 0.8f),
    TurretLand(R.raw.sfx2_g15, 0.8f),
    TurretShot(R.raw.sfx2_g16, 0.55f),
    Heal(R.raw.sfx2_g17, 0.8f),
    TimeSlow(R.raw.sfx2_g18, 0.8f),
    Locked(R.raw.sfx2_g29, 0.6f),
    BossDefeated(R.raw.sfx2_b07, 0.9f),
    MegaBomb(R.raw.sfx2_b10, 0.9f),
    PortalOpen(R.raw.sfx2_b11, 0.8f),
    NewWorld(R.raw.sfx2_b12, 0.85f)
}

/** עטיפה ל-SoundPool: טוענת את כל האפקטים ומנגנת אותם בהשהיה נמוכה. */
class SoundPlayer(context: Context) {

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(12)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val ids = HashMap<Sfx, Int>()
    private val ready = HashSet<Int>()

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) synchronized(ready) { ready.add(sampleId) }
        }
        for (sfx in Sfx.values()) {
            ids[sfx] = soundPool.load(context, sfx.res, 1)
        }
    }

    /** מנגן אפקט. rate = גובה הצליל (1 = רגיל), כדי לגוון חזרות */
    /** משחק משותף (מארח): שומע כל צליל שמתנגן, כדי להעביר לשותף את האפקטים המשותפים */
    @Volatile var onPlay: ((Sfx, Float) -> Unit)? = null

    fun play(sfx: Sfx, rate: Float = 1f) {
        onPlay?.invoke(sfx, rate)
        if (!com.arsniper.data.PlayerProfile.soundOn) return
        val id = ids[sfx] ?: return
        val loaded = synchronized(ready) { ready.contains(id) }
        if (loaded) soundPool.play(id, sfx.volume, sfx.volume, 1, 0, rate)
    }

    fun playShot() = play(Sfx.Shot)

    /** ירייה: לכל נשק בחנות צליל משלו (לפי הנשק שנבחר ב-ARMORY); בלי נשק מהחנות, צליל הרובה */
    fun playShot(weapon: com.arsniper.game.progress.WeaponId) {
        val item = com.arsniper.StageTest.weapon?.takeIf { com.arsniper.game.progress.Armory.item(it) != null }
            ?: com.arsniper.data.PlayerProfile.armoryWeapon.takeIf { com.arsniper.game.progress.Armory.item(it)?.base == weapon }
        play(shotFor(item))
    }

    private fun shotFor(item: String?): Sfx = when (item) {
        "smg" -> Sfx.Smg
        "shotgun" -> Sfx.Shotgun
        "frost_cannon" -> Sfx.Ice
        "pulse_rifle" -> Sfx.Blaster
        "bio_rifle" -> Sfx.BioRifle
        "rocket_launcher" -> Sfx.Rocket
        "mortar" -> Sfx.Mortar
        "grenade_launcher" -> Sfx.GrenadeLauncher
        "minigun" -> Sfx.Minigun
        "flamethrower" -> Sfx.Flamethrower
        "rocket_pod" -> Sfx.RocketPod
        "portal_gun" -> Sfx.PortalGun
        "tesla_blaster" -> Sfx.Tesla
        "time_freezer" -> Sfx.TimeFreezer
        "gravity_gun" -> Sfx.PortalGun
        "shield_projector" -> Sfx.ShieldProjector
        "drone_launcher" -> Sfx.DroneLauncher
        else -> Sfx.Shot
    }

    fun release() {
        soundPool.release()
    }
}
