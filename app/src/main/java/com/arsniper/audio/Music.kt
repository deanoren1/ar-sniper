package com.arsniper.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle

/**
 * מוזיקת רקע: קטע אחד לתפריטים, קטע לכל קבוצת עולמות ובוס.
 * הקטעים קצרים (כ-30 שניות), לכן הלולאה עוברת לקטע הבא בהצלבה רכה ולא קופצת לתחילתו.
 */
object Music {

    /** קטע התפריטים (מסך ראשי, מפה, חנות): Mission Ready, הקובץ res/raw/music_menu.ogg. 0 = הקובץ עוד לא קיים, אין מוזיקה */
    private fun menuTrack(context: Context): Int = context.resources.getIdentifier("music_menu", "raw", context.packageName)

    /** מוזיקת התפריטים: ממשיכה ברצף במעבר בין מסכים. אווירת העולם נעצרת */
    fun playMenu(context: Context) {
        val menu = menuTrack(context)
        if (menu == 0) { stopTrack(); return }
        ambience(null, 0)
        play(context, menu)
    }

    /** קטע הבוס */
    val BOSS = R.raw.music_beast_unleashed

    /** הקטע של כל עולם */
    fun forWorld(style: ArenaStyle): Int = when (style) {
        ArenaStyle.Classic, ArenaStyle.Sky -> R.raw.music_mobile_monster_mayhem
        // Frozen Horde Rush: 29.63 שניות = 16 תיבות (140 BPM) + זמן המעבר, כדי שהחזרה תיפול על הפעמה
        ArenaStyle.Tundra -> R.raw.music_ice_world
        ArenaStyle.Space -> R.raw.music_snow_and_space_worlds
        ArenaStyle.Jungle, ArenaStyle.Forest -> R.raw.music_nature_worlds
        ArenaStyle.Cyber, ArenaStyle.Military, ArenaStyle.Industrial, ArenaStyle.Market -> R.raw.music_city_worlds_combat
        ArenaStyle.Volcano, ArenaStyle.Toxic -> R.raw.music_lava_and_toxic_worlds
        ArenaStyle.Ruins, ArenaStyle.Haunted -> R.raw.music_spooky_worlds
        ArenaStyle.Underwater, ArenaStyle.Crystal -> R.raw.music_submerged_crystal_cave
        ArenaStyle.Candy, ArenaStyle.Cloud -> R.raw.music_happy_worlds_loop
        ArenaStyle.Desert, ArenaStyle.Pirate -> R.raw.music_dunes_and_cutlasses
    }

    /** עוצמה מתחת לאפקטים, כדי שהיריות והפגיעות יישארו בחזית */
    private const val VOLUME = 0.24f
    private const val FADE_MS = 2200L
    private const val TICK_MS = 50L

    private val handler = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var track: Int = 0
    private var current: MediaPlayer? = null
    private var fadingOut: MediaPlayer? = null
    private var fadeStart = 0L
    private var paused = false
    private var ticking = false

    /** מנגן את הקטע (או ממשיך אם הוא כבר מתנגן) */
    fun play(context: Context, res: Int) {
        app = context.applicationContext
        if (!PlayerProfile.musicOn) { stop(); track = res; return }
        if (res == track && current != null) return
        track = res
        startNext()
    }

    /** כיבוי והדלקה מההגדרות */
    fun setEnabled(context: Context, on: Boolean) {
        app = context.applicationContext
        if (!on) stop() else if (track != 0) { val t = track; track = 0; play(context, t) }
    }

    /** האפליקציה ירדה לרקע */
    fun pause() {
        paused = true
        try { current?.pause(); fadingOut?.pause(); ambPlayer?.pause() } catch (_: Exception) {}
    }

    /** האפליקציה חזרה */
    fun resume() {
        paused = false
        try { ambPlayer?.start() } catch (_: Exception) {}
        if (!PlayerProfile.musicOn) return
        try { current?.start(); fadingOut?.start() } catch (_: Exception) {}
        if (current == null && track != 0) app?.let { val t = track; track = 0; play(it, t) }
        ensureTicking()
    }

    /** עוצר את הקטע הנוכחי (במסכים בלי מוזיקה), וגם את האווירה */
    fun stopTrack() {
        track = 0
        stop()
        ambience(null, 0)
    }

    /** קול האווירה של כל עולם (לולאה שקטה) */
    fun ambienceFor(style: ArenaStyle): Int = when (style) {
        ArenaStyle.Tundra -> R.raw.amb_a01
        ArenaStyle.Jungle -> R.raw.amb_a02
        ArenaStyle.Haunted -> R.raw.amb_a03
        ArenaStyle.Cyber -> R.raw.amb_a04
        ArenaStyle.Underwater -> R.raw.amb_a05
        ArenaStyle.Volcano -> R.raw.amb_a06
        ArenaStyle.Desert -> R.raw.amb_a07
        ArenaStyle.Space -> R.raw.amb_a08
        ArenaStyle.Forest -> R.raw.amb_a09
        ArenaStyle.Pirate -> R.raw.amb_a10
        ArenaStyle.Crystal -> R.raw.amb_a11
        ArenaStyle.Toxic -> R.raw.amb_a12
        ArenaStyle.Candy -> R.raw.amb_a13
        ArenaStyle.Cloud -> R.raw.amb_a14
        ArenaStyle.Ruins -> R.raw.amb_a15
        ArenaStyle.Market -> R.raw.amb_a16
        ArenaStyle.Military -> R.raw.amb_a17
        ArenaStyle.Industrial -> R.raw.amb_a18
        ArenaStyle.Classic, ArenaStyle.Sky -> R.raw.amb_a19
    }

    private const val AMB_VOLUME = 0.22f
    private var ambPlayer: MediaPlayer? = null
    private var ambRes = 0

    /** מנגן אווירה בלולאה (res 0 = עוצר). כבוי כשאפקטי הקול כבויים */
    fun ambience(context: Context?, res: Int) {
        if (res == ambRes && ambPlayer != null) return
        release(ambPlayer); ambPlayer = null; ambRes = 0
        if (res == 0 || context == null || !PlayerProfile.soundOn) return
        ambRes = res
        ambPlayer = try {
            MediaPlayer.create(context.applicationContext, res)?.apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                isLooping = true
                setVolume(AMB_VOLUME, AMB_VOLUME)
                if (!paused) start()
            }
        } catch (_: Exception) { null }
    }

    fun stop() {
        release(current); release(fadingOut)
        current = null; fadingOut = null
    }

    private fun startNext() {
        val ctx = app ?: return
        val next = try {
            MediaPlayer.create(ctx, track)?.apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setVolume(0f, 0f)
            }
        } catch (_: Exception) { null } ?: return
        release(fadingOut)
        fadingOut = current
        current = next
        fadeStart = System.currentTimeMillis()
        if (!paused) try { next.start() } catch (_: Exception) {}
        ensureTicking()
    }

    private fun ensureTicking() {
        if (ticking) return
        ticking = true
        handler.post(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            val cur = current
            if (cur == null && fadingOut == null) { ticking = false; return }
            if (!paused) {
                val t = ((System.currentTimeMillis() - fadeStart).toFloat() / FADE_MS).coerceIn(0f, 1f)
                try { cur?.setVolume(VOLUME * t, VOLUME * t) } catch (_: Exception) {}
                val out = fadingOut
                if (out != null) {
                    if (t >= 1f) { release(out); fadingOut = null } else try { out.setVolume(VOLUME * (1f - t), VOLUME * (1f - t)) } catch (_: Exception) {}
                }
                // לפני סוף הקטע מתחילים אותו שוב בהצלבה
                if (cur != null) {
                    val left = try { cur.duration - cur.currentPosition } catch (_: Exception) { Int.MAX_VALUE }
                    if (left in 0..FADE_MS.toInt() && fadingOut == null) startNext()
                }
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    private fun release(p: MediaPlayer?) {
        try { p?.stop() } catch (_: Exception) {}
        try { p?.release() } catch (_: Exception) {}
    }
}
