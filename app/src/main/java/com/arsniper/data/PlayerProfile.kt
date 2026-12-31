package com.arsniper.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Catalog
import com.arsniper.game.progress.UpgradeKind
import com.arsniper.game.progress.WeaponId
import com.arsniper.game.progress.WeaponStats

/**
 * הפרופיל השמור של השחקן: מטבעות, יהלומים, נשקים בבעלותו, הנשק הנבחר ורמות השדרוג.
 * נשמר ב-SharedPreferences. revision עולה בכל שינוי, ומסכים שקוראים אותו מתעדכנים.
 */
object PlayerProfile {

    private var prefs: SharedPreferences? = null

    /** מספר שמתעדכן בכל שינוי, כדי שמסכי Compose יציירו מחדש */
    var revision by mutableStateOf(0)
        private set

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences("profile", Context.MODE_PRIVATE)
        com.arsniper.game.progress.Journey.openAll = prefs?.getBoolean("open_all_worlds", false) ?: false
        // מעבר חד פעמי לסקאלת מטבעות קטנה פי עשרה
        prefs?.let { p ->
            if (!p.getBoolean("coins_scaled", false)) {
                p.edit().putInt("coins", p.getInt("coins", 0) / 10).putBoolean("coins_scaled", true).apply()
            }
        }
        revision++
    }

    // raw access for PlayerHub (same file on the phone, same redraw)
    internal fun int(key: String, default: Int = 0): Int = getInt(key, default).also { revision.hashCode() }
    internal fun setInt(key: String, value: Int) = putInt(key, value)
    internal fun str(key: String): String = (prefs?.getString(key, "") ?: "").also { revision.hashCode() }
    internal fun setStr(key: String, value: String) { prefs?.edit()?.putString(key, value)?.apply(); revision++ }

    private fun getInt(key: String, default: Int = 0): Int = prefs?.getInt(key, default) ?: default

    private fun putInt(key: String, value: Int) {
        prefs?.edit()?.putInt(key, value)?.apply()
        revision++
    }

    val coins: Int get() = getInt("coins").also { revision.hashCode() }
    val diamonds: Int get() = getInt("diamonds").also { revision.hashCode() }

    /** מאפס מטבעות ויהלומים (לבדיקות). נשארים: נשקים ושדרוגים שנקנו, והיסטוריית סטטיסטיקה */
    fun resetCurrency() {
        putInt("coins", 0)
        putInt("diamonds", 0)
    }

    /**
     * כלי יוצר: התקדמות העולמות מתחילה מחדש, כמו שחקן חדש: כוכבים של שלבים ועולמות, חשיפת שלבים,
     * בונוסי יהלומים חד-פעמיים, נקודת המשך וסטטיסטיקות. מטבעות, יהלומים ונשקים נשארים (יש להם איפוס משלהם)
     */
    fun resetWorldProgress() {
        val p = prefs ?: return
        val e = p.edit()
        val prefixes = listOf("stage_stars_", "stage_seen_", "arena_stars_", "boss_gems_", "star3_gems_", "cp_", "stat_", "p_xp", "tr_", "once_", "road_", "own_", "hub_log", "hub_streak", "hub_best_streak", "hub_bosses", "hub_base_")
        for (k in p.all.keys) if (prefixes.any { k.startsWith(it) }) e.remove(k)
        e.apply()
        revision++
    }

    /** כלי יוצר: כל הנשקים (וגם היכולות) חוזרים לרמה הבסיסית. הנשקים שנקנו נשארים */
    fun resetWeaponLevels() {
        val p = prefs ?: return
        val e = p.edit()
        for (k in p.all.keys) if (k.startsWith("arm_lvl_") || k.startsWith("lvl_")) e.remove(k)
        e.apply()
        revision++
    }

    /** סגנון AI פתוח ליצירה: קרח וג'ונגל תמיד, והשאר כשהעולם שלהם נפתח במסע */
    fun canCreateStyle(style: ArenaStyle): Boolean = com.arsniper.game.progress.OwnWorld.canCreate(style, isUnlocked(style))

    /** כרטיסי AI: כל עולם AI חדש עולה כרטיס אחד. שחקן חדש מקבל START_TICKETS */
    val aiTickets: Int get() = getInt("ai_tickets", START_TICKETS).also { revision.hashCode() }

    fun addTickets(amount: Int) {
        if (amount > 0) putInt("ai_tickets", aiTickets + amount)
    }

    /** מוריד כרטיס אחד; false אם אין */
    fun useTicket(): Boolean {
        val n = aiTickets
        if (n <= 0) return false
        putInt("ai_tickets", n - 1)
        return true
    }

    const val START_TICKETS = 2

    fun addCoins(amount: Int) {
        if (amount > 0) {
            putInt("lifetime_coins", getInt("lifetime_coins") + amount)
            putInt("coins", coins + amount)
        }
    }

    // הגדרות
    /** מתג בדיקה: כל העולמות והשלבים פתוחים. כיבוי מחזיר את הנעילות לפי הכוכבים האמיתיים */
    var openAllWorlds: Boolean
        get() = com.arsniper.game.progress.Journey.openAll
        set(value) {
            com.arsniper.game.progress.Journey.openAll = value
            prefs?.edit()?.putBoolean("open_all_worlds", value)?.apply()
            revision++
        }

    var soundOn: Boolean
        get() = prefs?.getBoolean("sound_on", true) ?: true
        set(value) {
            prefs?.edit()?.putBoolean("sound_on", value)?.apply()
            revision++
        }

    /** מוזיקת רקע (נפרד מאפקטי הקול) */
    var musicOn: Boolean
        get() = prefs?.getBoolean("music_on", true) ?: true
        set(value) {
            prefs?.edit()?.putBoolean("music_on", value)?.apply()
            revision++
        }

    /** מד FPS על המסך במשחק (לאבחון גמגום) */
    var fpsMeter: Boolean
        get() = prefs?.getBoolean("fps_meter", false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean("fps_meter", value)?.apply()
            revision++
        }

    /** כיוון עם ג'ירו בזירה הרגילה (בפנורמה הג'ירו תמיד פועל). ברירת מחדל: כבוי */
    var gyroAim: Boolean
        get() = prefs?.getBoolean("gyro_aim", false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean("gyro_aim", value)?.apply()
            revision++
        }

    /** רגישות הג'ירו בזירה הרגילה: 0 = נמוכה, 1 = רגילה, 2 = גבוהה */
    var gyroSensitivity: Int
        get() = prefs?.getInt("gyro_sensitivity", 1) ?: 1
        set(value) {
            prefs?.edit()?.putInt("gyro_sensitivity", value.coerceIn(0, 2))?.apply()
            revision++
        }

    var vibrationOn: Boolean
        get() = prefs?.getBoolean("vibration_on", true) ?: true
        set(value) {
            prefs?.edit()?.putBoolean("vibration_on", value)?.apply()
            revision++
        }

    val playerName: String get() = (prefs?.getString("p_name", null)?.takeIf { it.isNotBlank() } ?: "Player").also { revision.hashCode() }

    // ---- פרופיל הדמות: שם, אווטאר, XP ורמה, הצגת סטטיסטיקות ----

    fun setPlayerName(name: String) {
        prefs?.edit()?.putString("p_name", name.trim().take(MAX_NAME))?.apply()
        revision++
    }

    const val MAX_NAME = 14
    const val AVATARS = 12

    /** האווטאר שנבחר (1..AVATARS) */
    val avatar: Int get() = ((getInt("p_avatar", 1).coerceAtLeast(1) - 1) % AVATARS + 1).also { revision.hashCode() }
    fun setAvatar(index: Int) = putInt("p_avatar", index.coerceIn(1, AVATARS))

    /** XP: מהריגות ומהשלמת שלבים בלבד (לא ממטבעות שנקנו). לא יורד לעולם */
    val xp: Int get() = getInt("p_xp").also { revision.hashCode() }

    /** מוסיף XP; בעליית רמה: מטבעות (50 כפול הרמה החדשה). מחזיר כמה רמות עלו */
    fun addXp(amount: Int): Int {
        if (amount <= 0) return 0
        val before = xpLevel().first
        putInt("p_xp", xp + amount)
        val after = xpLevel().first
        for (l in before + 1..after) addCoins(50 * l)
        if (after > before) PlayerHub.onLevel(after)
        return after - before
    }

    // ---- גביעים (מסמך ההתקדמות של Dean): יתרה שעולה ויורדת, שיא, דרגות ו-Trophy Road ----

    val trophies: Int get() = getInt("tr_cur").also { revision.hashCode() }
    val trophiesBest: Int get() = getInt("tr_best").also { revision.hashCode() }

    /** משנה את יתרת הגביעים (לא יורדת מתחת ל-0) ומעדכן שיא */
    fun addTrophies(delta: Int) {
        if (delta == 0) return
        val cur = (trophies + delta).coerceAtLeast(0)
        putInt("tr_cur", cur)
        if (cur > trophiesBest) { putInt("tr_best", cur); PlayerHub.onTier(cur) }
    }

    /** פעם אחת בלבד לכל מפתח (בונוס בוס, השלמת עולם): true אם עכשיו נוצל */
    fun claimOnce(key: String): Boolean {
        if (getInt("once_$key") == 1) return false
        putInt("once_$key", 1)
        return true
    }

    /** גביעים על כוכבים בשלב: 2/4/6, ועל שיפור רק ההפרש. לקרוא לפני recordStageStars */
    fun stageTrophyGain(style: ArenaStyle, stage: Int, stars: Int): Int {
        val t = intArrayOf(0, 2, 4, 6)
        val prev = t[stageStars(style, stage).coerceIn(0, 3)]
        return (t[stars.coerceIn(0, 3)] - prev).coerceAtLeast(0)
    }

    class Tier(val name: String, val from: Int, val to: Int?)
    val TIERS = listOf(Tier("ROOKIE", 0, 100), Tier("HUNTER", 100, 300), Tier("ELITE", 300, 600), Tier("MASTER", 600, 1000), Tier("LEGEND", 1000, 2000), Tier("CHAMPION", 2000, null))
    fun tierOf(t: Int): Tier = TIERS.last { t >= it.from }

    /** Trophy Road: פרסים לפי שיא הגביעים; פרס שנפתח נשאר לתמיד (צריך לאסוף) */
    class RoadReward(val at: Int, val title: String, val coins: Int = 0, val item: String? = null, val flag: String? = null)
    val ROAD = listOf(
        RoadReward(50, "500 COINS", coins = 500),
        RoadReward(100, "PROFILE FRAME", flag = "frame_gold"),
        RoadReward(200, "NEW WEAPON: SMG", item = "smg"),
        RoadReward(300, "1,000 COINS", coins = 1000),
        RoadReward(500, "JUNGLE SKIN", item = "skin_jungle"),
        RoadReward(750, "2,000 COINS", coins = 2000), // never AI cards: those are only bought, besides the START_TICKETS (Dean, 31 Dec)
        RoadReward(1000, "MASTER TITLE", flag = "title_master"),
        RoadReward(1500, "RARE WEAPON: ROCKET POD", item = "rocket_pod"),
        RoadReward(2000, "CHAMPION SKIN", item = "skin_galaxy")
    )
    fun roadClaimed(i: Int): Boolean = getInt("road_$i") == 1.also { revision.hashCode() }
    fun roadReady(i: Int): Boolean = !roadClaimed(i) && trophiesBest >= ROAD[i].at
    fun claimRoad(i: Int): Boolean {
        if (!roadReady(i)) return false
        val r = ROAD[i]
        putInt("road_$i", 1)
        if (r.coins > 0) addCoins(r.coins)
        r.item?.let { putInt("arm_own_$it", 1) }
        r.flag?.let { putInt("flag_$it", 1) }
        PlayerHub.claimed("Trophy Road: " + r.title.substringAfter(": "), coins = r.coins)
        return true
    }
    /** כל הכוכבים שנאספו בשלבי המסע */
    fun totalStageStars(): Int = com.arsniper.game.progress.Journey.worlds.mapNotNull { it.style }
        .sumOf { st -> (1..com.arsniper.game.progress.JourneyStages.COUNT).sumOf { stageStars(st, it) } }

    fun hasFlag(name: String): Boolean = getInt("flag_$name") == 1.also { revision.hashCode() }

    /** XP לעלות מרמה l לרמה l+1: 150, 200, 250... */
    fun xpForLevel(l: Int): Int = 100 + 50 * l

    /** רמה, XP בתוך הרמה, וכמה צריך לרמה הבאה */
    fun xpLevel(): Triple<Int, Int, Int> {
        var left = xp
        var l = 1
        while (left >= xpForLevel(l) && l < 999) { left -= xpForLevel(l); l++ }
        return Triple(l, left, xpForLevel(l))
    }

    /** האם להציג את הסטטיסטיקות בפרופיל (אפשר להסתיר) */
    var showStats: Boolean
        get() = (prefs?.getBoolean("p_show_stats", true) ?: true).also { revision.hashCode() }
        set(value) { prefs?.edit()?.putBoolean("p_show_stats", value)?.apply(); revision++ }

    val kills: Int get() = getInt("stat_kills").also { revision.hashCode() }
    fun addKill() = putInt("stat_kills", kills + 1)

    /**
     * נקודת המשך של ריצה: כשיוצאים מהמשחק באמצע (האפליקציה ברקע, המערכת סגרה אותה) חוזרים לאותו גל
     * ולא לגל 1. נשמר: הארנה, הגל, הלבבות והניקוד, ומתי. תקף 30 דקות ולאותה ארנה בלבד.
     */
    fun saveCheckpoint(arena: String, wave: Int, hearts: Int, score: Int) {
        prefs?.edit()
            ?.putString("cp_arena", arena)?.putInt("cp_wave", wave)?.putInt("cp_hearts", hearts)
            ?.putInt("cp_score", score)?.putLong("cp_at", System.currentTimeMillis())
            ?.apply()
    }

    class Checkpoint(val wave: Int, val hearts: Int, val score: Int)

    /** נקודת ההמשך לארנה הזו (ומוחקת אותה), או null */
    fun takeCheckpoint(arena: String): Checkpoint? {
        val p = prefs ?: return null
        val at = p.getLong("cp_at", 0L)
        val same = p.getString("cp_arena", null) == arena
        val fresh = System.currentTimeMillis() - at < CHECKPOINT_MAX_MS
        val cp = if (same && fresh && p.getInt("cp_wave", 0) > 0) Checkpoint(p.getInt("cp_wave", 0), p.getInt("cp_hearts", 3), p.getInt("cp_score", 0)) else null
        clearCheckpoint()
        return cp
    }

    fun clearCheckpoint() {
        prefs?.edit()?.remove("cp_arena")?.remove("cp_wave")?.remove("cp_hearts")?.remove("cp_score")?.remove("cp_at")?.apply()
    }

    private const val CHECKPOINT_MAX_MS = 30 * 60 * 1000L

    /** רמת הקושי הנבחרת */
    var difficulty: com.arsniper.game.progress.Difficulty
        get() = com.arsniper.game.progress.Difficulty.fromName(prefs?.getString("difficulty", null))
        set(value) {
            prefs?.edit()?.putString("difficulty", value.name)?.apply()
            revision++
        }

    /** כמה תמונות שונות כבר שוחק בהן קרב (לבונוס "זירה חדשה") */
    val photoCount: Int get() = (prefs?.getStringSet("played_photos", emptySet()) ?: emptySet()).size.also { revision.hashCode() }

    fun photoPlayed(key: String): Boolean = prefs?.getStringSet("played_photos", emptySet())?.contains(key) == true

    /** רושם תמונה שבה הסתיים קרב. מחזיר true אם זו תמונה חדשה (פעם ראשונה) */
    fun registerPhoto(key: String): Boolean {
        val p = prefs ?: return false
        val set = HashSet(p.getStringSet("played_photos", emptySet()) ?: emptySet())
        if (!set.add(key)) return false
        p.edit().putStringSet("played_photos", set).apply()
        revision++
        return true
    }


    // סטטיסטיקות
    val gamesPlayed: Int get() = getInt("stat_games").also { revision.hashCode() }
    val wins: Int get() = getInt("stat_wins").also { revision.hashCode() }
    val bestWave: Int get() = getInt("stat_best_wave").also { revision.hashCode() }
    val bestRunCoins: Int get() = getInt("stat_best_run").also { revision.hashCode() }
    val lifetimeCoins: Int get() = getInt("lifetime_coins").also { revision.hashCode() }

    /** מתעד סיום ריצה (ניצחון או הפסד) */
    fun recordRun(won: Boolean, wave: Int, runCoins: Int, newGame: Boolean = true) {
        if (newGame) putInt("stat_games", gamesPlayed + 1)
        if (won) putInt("stat_wins", wins + 1)
        if (wave > bestWave) putInt("stat_best_wave", wave)
        if (runCoins > bestRunCoins) putInt("stat_best_run", runCoins)
    }

    /** רמת שחקן לפי XP (הריגות והשלמת שלבים) */
    val level: Int get() = xpLevel().first

    /** התקדמות (0..1) לרמה הבאה */
    val levelProgress: Float
        get() {
            val (_, into, need) = xpLevel()
            return (into.toFloat() / need).coerceIn(0f, 1f)
        }

    /** ערך נוכחי של מדד יעד */
    fun metricValue(metric: com.arsniper.game.progress.GoalMetric): Int = when (metric) {
        com.arsniper.game.progress.GoalMetric.Games -> gamesPlayed
        com.arsniper.game.progress.GoalMetric.Wins -> wins
        com.arsniper.game.progress.GoalMetric.BestWave -> bestWave
        com.arsniper.game.progress.GoalMetric.Stars -> totalStars
        com.arsniper.game.progress.GoalMetric.Photos -> photoCount
    }

    fun isClaimed(goal: com.arsniper.game.progress.Goal): Boolean =
        (prefs?.getStringSet("claimed_goals", emptySet()) ?: emptySet()).contains(goal.id).also { revision.hashCode() }

    fun canClaim(goal: com.arsniper.game.progress.Goal): Boolean =
        !isClaimed(goal) && metricValue(goal.metric) >= goal.target

    /** מקבל את הפרס פעם אחת. מחזיר true אם הצליח */
    fun claim(goal: com.arsniper.game.progress.Goal): Boolean {
        if (!canClaim(goal)) return false
        val set = HashSet(prefs?.getStringSet("claimed_goals", emptySet()) ?: emptySet())
        set.add(goal.id)
        prefs?.edit()?.putStringSet("claimed_goals", set)?.apply()
        if (goal.reward.coins > 0) addCoins(goal.reward.coins)
        if (goal.reward.gems > 0) addDiamonds(goal.reward.gems)
        PlayerHub.claimed(goal.title, goal.reward.coins, goal.reward.gems)
        revision++
        return true
    }

    /** כמה פרסים מחכים לאיסוף (לנקודה על הכפתור) */
    val claimableCount: Int
        get() = com.arsniper.game.progress.Goals.all.count { canClaim(it) }

    /** סך הכוכבים בכל הארנות */
    val totalStars: Int
        get() = com.arsniper.game.progress.ArenaStyle.values().sumOf { starsOf(it) }

    fun addDiamonds(amount: Int) {
        if (amount > 0) putInt("diamonds", diamonds + amount)
    }

    /** מוריד יהלומים אם יש מספיק. מחזיר true אם הצליח */
    fun spendDiamonds(amount: Int): Boolean {
        if (diamonds < amount) return false
        putInt("diamonds", diamonds - amount)
        return true
    }

    fun owns(id: WeaponId): Boolean = id == WeaponId.Plasma || getInt("own_${id.name}") == 1

    var equipped: WeaponId
        get() {
            revision.hashCode()
            val name = prefs?.getString("equipped", WeaponId.Plasma.name) ?: WeaponId.Plasma.name
            val id = WeaponId.values().firstOrNull { it.name == name } ?: WeaponId.Plasma
            return if (owns(id)) id else WeaponId.Plasma
        }
        private set(value) {
            prefs?.edit()?.putString("equipped", value.name)?.apply()
            revision++
        }

    /** הצבע של הנשק ביד, לפי הנשק שנבחר ב-ARMORY (הירי עצמו לפי equipped) */
    val handLook: com.arsniper.game.progress.HandLook?
        get() {
            val item = com.arsniper.game.progress.Armory.item(armoryWeapon) ?: return null
            return if (item.base == equipped) item.look ?: com.arsniper.game.progress.HandLook.Orange else null
        }

    /** הנשק שנבחר ב-ARMORY (id), לציור שלו ביד. null כשיורים בנשק אחר */
    val handItem: String?
        get() = com.arsniper.game.progress.Armory.item(armoryWeapon)?.takeIf { it.base == equipped }?.id

    fun equip(id: WeaponId) {
        if (owns(id)) equipped = id
    }

    fun levelOf(id: WeaponId, kind: UpgradeKind): Int = getInt("lvl_${id.name}_${kind.name}").also { revision.hashCode() }

    /** קונה נשק במטבעות. מחזיר true אם הצליח (ואז גם נבחר) */
    fun buyWithCoins(id: WeaponId): Boolean {
        val spec = Catalog.spec(id)
        if (owns(id) || spec.price <= 0 || coins < spec.price) return false
        putInt("coins", coins - spec.price)
        putInt("own_${id.name}", 1)
        equipped = id
        return true
    }

    /** קונה נשק פרימיום ביהלומים */
    fun buyWithDiamonds(id: WeaponId): Boolean {
        val spec = Catalog.spec(id)
        if (owns(id) || spec.diamondPrice <= 0 || !spendDiamonds(spec.diamondPrice)) return false
        putInt("own_${id.name}", 1)
        equipped = id
        return true
    }

    /** משדרג נשק שבבעלותו. מחזיר true אם הצליח */
    fun upgrade(id: WeaponId, kind: UpgradeKind): Boolean {
        if (!owns(id)) return false
        val level = levelOf(id, kind)
        if (level >= Catalog.MAX_LEVEL) return false
        val cost = Catalog.upgradeCost(kind, level)
        if (coins < cost) return false
        putInt("coins", coins - cost)
        putInt("lvl_${id.name}_${kind.name}", level + 1)
        return true
    }

    /** המאפיינים של הנשק הנבחר, כולל השדרוגים. נשק מה-ARMORY: הבסיס שלו כפול המכפילים והרמה שלו */
    /** the strength of the weapon in the hand, with its level (1 = the first rifle) */
    fun gunPower(): Float = com.arsniper.game.progress.Armory.item(armoryWeapon)?.let { it.damage * com.arsniper.game.progress.Armory.levelDamage(armoryLevel(it.id)) } ?: 1f

    fun equippedStats(): WeaponStats {
        val id = equipped
        val base = Catalog.stats(
            Catalog.spec(id),
            levelOf(id, UpgradeKind.Damage),
            levelOf(id, UpgradeKind.Magazine),
            levelOf(id, UpgradeKind.Reload)
        )
        val item = com.arsniper.game.progress.Armory.item(armoryWeapon) ?: return base
        if (item.base != id) return base
        return withItem(base, item, armoryLevel(item.id))
    }

    /** הנתונים של נשק מהחנות ברמה מסוימת, בלי קשר למה שיש לשחקן (לרובוטים) */
    fun statsOf(item: com.arsniper.game.progress.ArmoryItem, level: Int): WeaponStats? =
        item.base?.let { withItem(Catalog.stats(Catalog.spec(it), 1, 1, 1), item, level) }

    private fun withItem(base: WeaponStats, item: com.arsniper.game.progress.ArmoryItem, lvl: Int): WeaponStats {
        val A = com.arsniper.game.progress.Armory
        return WeaponStats(
            damage = base.damage * item.damage * A.levelDamage(lvl),
            magazine = Math.round(base.magazine * item.magazine * A.levelMagazine(lvl)).coerceAtLeast(1),
            reloadSeconds = base.reloadSeconds * item.reload * A.levelReload(lvl),
            autoRate = base.autoRate,
            pellets = base.pellets
        )
    }

    // ---- ARMORY: 18 נשקים, סקינים ויכולות ----

    fun ownsItem(id: String): Boolean {
        revision.hashCode()
        val item = com.arsniper.game.progress.Armory.item(id) ?: return false
        return (item.coins == 0 && item.diamonds == 0) || getInt("arm_own_$id") == 1
    }

    fun armoryLevel(id: String): Int = getInt("arm_lvl_$id", 1).also { revision.hashCode() }

    /** הנשק מה-ARMORY שנבחר (ברירת מחדל: הכתום החינמי) */
    val armoryWeapon: String get() = (prefs?.getString("arm_weapon", "assault_rifle") ?: "assault_rifle").also { revision.hashCode() }
    val armorySkin: String get() = (prefs?.getString("arm_skin", "") ?: "").also { revision.hashCode() }
    val armoryAbility: String get() = (prefs?.getString("arm_ability", "") ?: "").also { revision.hashCode() }

    /** קנייה: מטבעות לנשקים ויכולות, יהלומים לסקינים. מחזיר true אם הצליח (ואז גם נבחר) */
    fun buyItem(id: String): Boolean {
        val item = com.arsniper.game.progress.Armory.item(id) ?: return false
        if (ownsItem(id)) return false
        if (item.diamonds > 0) {
            if (!spendDiamonds(item.diamonds)) return false
        } else {
            if (coins < item.coins) return false
            putInt("coins", coins - item.coins)
        }
        putInt("arm_own_$id", 1)
        equipItem(id)
        return true
    }

    fun equipItem(id: String) {
        val item = com.arsniper.game.progress.Armory.item(id) ?: return
        if (!ownsItem(id)) return
        val e = prefs?.edit() ?: return
        when (item.tab) {
            com.arsniper.game.progress.ArmoryTab.Skins -> e.putString("arm_skin", id)
            com.arsniper.game.progress.ArmoryTab.Abilities -> e.putString("arm_ability", id)
            else -> {
                e.putString("arm_weapon", id)
                // הנשק במשחק עצמו: הבסיס שלו (עד שיהיו הנשקים התלת-ממדיים)
                e.putString("equipped", item.base.name)
                e.putInt("own_${item.base.name}", 1)
            }
        }
        e.apply()
        revision++
    }

    /** הסרת הסקין: הרובה חוזר למראה המקורי */
    fun unequipSkin() {
        prefs?.edit()?.remove("arm_skin")?.apply()
        revision++
    }

    /** שדרוג נשק או יכולת לרמה הבאה (עד 5). מחזיר true אם הצליח */
    fun upgradeItem(id: String): Boolean {
        if (!ownsItem(id)) return false
        val lvl = armoryLevel(id)
        if (lvl >= com.arsniper.game.progress.Armory.MAX_LEVEL) return false
        val cost = com.arsniper.game.progress.Armory.upgradeCost(lvl)
        if (coins < cost) return false
        putInt("coins", coins - cost)
        putInt("arm_lvl_$id", lvl + 1)
        return true
    }

    /** הכוכבים הטובים ביותר שהושגו בארנה (0..3) */
    /** כוכבים של שלב במסע העולם (1..5), 0 = עוד לא עבר */
    fun stageStars(style: ArenaStyle, stage: Int): Int = getInt("stage_stars_${style.name}_$stage").also { revision.hashCode() }

    fun recordStageStars(style: ArenaStyle, stage: Int, stars: Int) {
        val value = stars.coerceIn(0, 3)
        if (value > stageStars(style, stage)) { putInt("stage_stars_${style.name}_$stage", value); PlayerHub.onStars(totalStageStars()) }
    }

    /** האם כבר הוצגה החשיפה של עולם ה-AI בעיגול של השלב (אחרי הסיום הראשון) */
    fun stageRevealed(style: ArenaStyle, stage: Int): Boolean = getInt("stage_seen_${style.name}_$stage") == 1

    fun markStageRevealed(style: ArenaStyle, stage: Int) = putInt("stage_seen_${style.name}_$stage", 1)

    fun starsOf(style: ArenaStyle): Int = getInt("arena_stars_${style.name}").also { revision.hashCode() }

    /** עולם אישי: כמה גלים הושלמו בו במשחק הטוב ביותר (id = מפתח התמונה + העולם) */
    fun ownBest(id: String): Int = getInt("own_best_$id").also { revision.hashCode() }

    /** שומר שיא חדש. מחזיר את השיא הקודם, או null אם זה לא שיא */
    fun recordOwnBest(id: String, waves: Int): Int? {
        val old = getInt("own_best_$id")
        if (waves <= old) return null
        putInt("own_best_$id", waves)
        return old
    }

    /** שומר רק אם התוצאה טובה מהקודמת */
    fun recordStars(style: ArenaStyle, stars: Int) {
        val value = stars.coerceIn(0, 3)
        val first = starsOf(style) == 0 && value > 0
        if (value > starsOf(style)) putInt("arena_stars_${style.name}", value)
        if (first) PlayerHub.onWorldDone(style)
    }

    /**
     * בונוס יהלומים של ניצחון: 5 על ניצחון בבוס ו-2 על 3 כוכבים, כל אחד פעם אחת בלבד בכל ארנה.
     * מחזיר כמה יהלומים מגיע עכשיו וסומן כנוצל (לא מוסיף לפרופיל, הקורא עושה זאת).
     */
    fun claimWinGems(style: ArenaStyle, bossWin: Boolean, threeStars: Boolean): Int {
        var total = 0
        if (bossWin && getInt("boss_gems_${style.name}") == 0) {
            putInt("boss_gems_${style.name}", 1)
            total += 5
        }
        if (threeStars && getInt("star3_gems_${style.name}") == 0) {
            putInt("star3_gems_${style.name}", 1)
            total += 2
        }
        return total
    }

    /** ארנה פתוחה לפי סדר המסע: כוכב אחד בעולם הקודם, ובפרק חדש גם סך הכוכבים של השער */
    fun isUnlocked(style: ArenaStyle): Boolean {
        val index = com.arsniper.game.progress.Journey.indexOf(style)
        if (index < 0) return style == ArenaStyle.Classic
        return com.arsniper.game.progress.Journey.isUnlocked(index, { starsOf(it) }, totalStars)
    }
}
