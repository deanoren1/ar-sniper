package com.arsniper.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle

/** המנגינות (Dean ובנו בחרו ב-ElevenLabs). הקבצים נבנים ב-docs/tools/build_sounds.py, באותה עוצמה ובלי תפר בלולאה */
enum class Track(val res: Int) {
    Menu(R.raw.music_menu),
    /** Crystal Hunt, ומצב הניסוי של החלונות */
    Battle(R.raw.music_battle),
    Boss(R.raw.music_boss),
    Snow(R.raw.music_snow),
    Spooky(R.raw.music_spooky),
    Nature(R.raw.music_nature),
    City(R.raw.music_city),
    Happy(R.raw.music_happy),
    Desert(R.raw.music_desert),
    Water(R.raw.music_water),
    Lava(R.raw.music_lava);

    companion object {
        fun of(style: ArenaStyle): Track = when (style) {
            ArenaStyle.Tundra, ArenaStyle.Space -> Snow
            ArenaStyle.Haunted -> Spooky
            ArenaStyle.Jungle, ArenaStyle.Forest -> Nature
            ArenaStyle.Cyber, ArenaStyle.Industrial, ArenaStyle.Military -> City
            ArenaStyle.Classic, ArenaStyle.Candy, ArenaStyle.Cloud, ArenaStyle.Market -> Happy
            ArenaStyle.Desert, ArenaStyle.Ruins, ArenaStyle.Pirate -> Desert
            ArenaStyle.Underwater, ArenaStyle.Crystal -> Water
            ArenaStyle.Volcano, ArenaStyle.Toxic -> Lava
            ArenaStyle.Sky -> Battle
        }
    }
}

/**
 * מוזיקת הרקע: נגן אחד לכל האפליקציה, כך שמעבר בין מסכי התפריט לא מתחיל אותה מחדש. נקרא רק מהחוט הראשי.
 * want = מה אמור להתנגן; כשהוא משתנה הישנה נמוגה והחדשה עולה. level = הנמכה (השהיה, מסך סיום).
 */
object Music {
    private const val VOLUME = 0.34f
    private const val STEP_MS = 40L
    /** כמה מהעוצמה המלאה משתנה בכל צעד (חצי שנייה בערך) */
    private const val STEP = 0.08f

    private class Voice(val track: Track) {
        var player: MediaPlayer? = null
        var gain = 0f
        var dead = false
    }

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var want: Track? = null
    private var level = 1f
    private var foreground = false
    private var current: Voice? = null
    private val leaving = ArrayList<Voice>()
    private var ticking = false

    fun init(context: Context) {
        app = context.applicationContext
    }

    fun play(track: Track?, level: Float = 1f) {
        want = track
        this.level = level
        sync()
    }

    /** האפליקציה מול השחקן / ברקע. ברקע עוצרים מיד */
    fun foreground(on: Boolean) {
        foreground = on
        if (!on) current?.player?.let { runCatching { if (it.isPlaying) it.pause() } }
        sync()
    }

    /** גם אחרי שינוי של המתג בהגדרות */
    fun sync() {
        val target = if (PlayerProfile.musicOn) want else null
        val cur = current
        if (cur != null && cur.track != target) {
            leaving.add(cur)
            current = null
        }
        if (foreground && target != null) {
            if (current == null) current = Voice(target).also { open(it) }
            else current?.player?.let { runCatching { if (!it.isPlaying) it.start() } }
        }
        if (!ticking) {
            ticking = true
            main.post(::tick)
        }
    }

    private fun open(voice: Voice) {
        val context = app ?: return
        Thread {
            val p = try {
                context.resources.openRawResourceFd(voice.track.res).use { fd ->
                    MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                        )
                        setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                        isLooping = true
                        setVolume(0f, 0f)
                        prepare()
                    }
                }
            } catch (e: Exception) {
                Log.e("SnapSound", "music ${voice.track} failed", e)
                null
            }
            main.post {
                if (voice.dead) {
                    p?.release()
                } else {
                    voice.player = p
                    if (foreground) runCatching { p?.start() }
                    if (com.arsniper.StageTest.on) Log.i("SnapSound", "music ${voice.track} ${p?.duration}ms")
                    sync()
                }
            }
        }.start()
    }

    private fun tick() {
        var moving = false
        val it = leaving.iterator()
        while (it.hasNext()) {
            val v = it.next()
            v.gain -= STEP
            if (v.gain <= 0f || v.player == null || !foreground) {
                v.dead = true
                runCatching { v.player?.release() }
                it.remove()
            } else {
                apply(v)
                moving = true
            }
        }
        current?.let { v ->
            if (v.player != null && v.gain != level) {
                v.gain = if (v.gain < level) minOf(level, v.gain + STEP) else maxOf(level, v.gain - STEP)
                apply(v)
                moving = true
            }
        }
        if (moving) main.postDelayed(::tick, STEP_MS) else ticking = false
    }

    private fun apply(v: Voice) {
        val x = VOLUME * v.gain
        runCatching { v.player?.setVolume(x, x) }
    }
}
