package com.arsniper.data

import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Goals
import com.arsniper.game.progress.Journey
import com.arsniper.game.progress.JourneyStages

/**
 * What the PROFILE, TROPHY ROAD, REWARDS, MESSAGES and DAILY QUESTS screens show and give. Everything is kept in the player's
 * profile on the phone: play time, streak, bosses, the journal of the game journey, the daily reward and quests, the
 * history of claimed rewards, which messages were read, and the look of the profile (frame, title, badge, name colour).
 */
object PlayerHub {
    private val P get() = PlayerProfile
    private const val DAY_MS = 86_400_000L

    // ---- counters ----

    val playSeconds: Int get() = P.int("hub_play_s")
    fun addPlaySeconds(s: Int) { if (s > 0) P.setInt("hub_play_s", playSeconds + s) }
    fun playTimeText(): String = (playSeconds / 60).let { m -> if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }

    val bosses: Int get() = P.int("hub_bosses")
    fun addBoss() = P.setInt("hub_bosses", bosses + 1)

    val aiWorlds: Int get() = P.int("hub_ai")
    fun addAiWorld() { P.setInt("hub_ai", aiWorlds + 1); log("ai", "1") }

    /** coins won in games (not bought, not from rewards): the daily quest counts these */
    val gameCoins: Int get() = P.int("hub_game_coins")
    fun addGameCoins(n: Int) { if (n > 0) P.setInt("hub_game_coins", gameCoins + n) }

    val bestStreak: Int get() = P.int("hub_best_streak")
    /** journey stages won one after the other */
    fun stageResult(won: Boolean) {
        val s = if (won) P.int("hub_streak") + 1 else 0
        P.setInt("hub_streak", s)
        if (s > bestStreak) P.setInt("hub_best_streak", s)
    }

    private val realWorlds get() = Journey.worlds.withIndex().filter { it.value.style?.testMode == false }
    fun worldsUnlocked(): Pair<Int, Int> = realWorlds.count { P.isUnlocked(it.value.style!!) } to realWorlds.size

    /** the stage to go on with: world number, style and stage */
    class Next(val world: Int, val style: ArenaStyle, val stage: Int, val fresh: Boolean)
    fun next(): Next {
        val i = Journey.currentIndex({ P.starsOf(it) }, P.totalStars)
        val st = Journey.worlds[i].style ?: ArenaStyle.Classic
        return Next(i + 1, st, JourneyStages.next { P.stageStars(st, it) }, P.totalStageStars() == 0)
    }

    /** the best stage so far: the farthest one with the most stars. null = none finished yet */
    fun topStage(): Triple<ArenaStyle, Int, Int>? =
        realWorlds.flatMap { w -> (1..JourneyStages.COUNT).map { Triple(w.value.style!!, it, P.stageStars(w.value.style!!, it)) } }
            .filter { it.third > 0 }.let { l -> val m = l.maxOfOrNull { it.third }; l.lastOrNull { it.third == m } }

    // ---- the journal (JOURNEY tab): every kind of event once, with its day ----

    /** at = 0: it happened before the journal existed */
    class Entry(val type: String, val arg: String, val at: Long)

    fun journal(): List<Entry> = P.str("hub_log").split('\n').mapNotNull { l ->
        val p = l.split('|'); if (p.size == 3) Entry(p[0], p[1], p[2].toLongOrNull() ?: 0L) else null
    }.reversed()

    fun log(type: String, arg: String, at: Long = System.currentTimeMillis()) {
        val old = P.str("hub_log")
        if (old.split('\n').any { it.startsWith("$type|$arg|") }) return
        P.setStr("hub_log", (old.split('\n').filter { it.isNotBlank() } + "$type|$arg|$at").takeLast(120).joinToString("\n"))
    }

    private val STAR_STEPS = listOf(10, 25, 50, 100, 150, 200, 250)
    fun onStars(total: Int) { for (s in STAR_STEPS) if (total >= s) log("stars", "$s") }
    fun onLevel(level: Int) { if (level >= 5) log("level", "${level / 5 * 5}") }
    fun onTier(best: Int) { P.tierOf(best).takeIf { it.from > 0 }?.let { log("tier", it.name) } }
    /** a boss beaten for the first time finishes the world and opens the next one */
    fun onWorldDone(style: ArenaStyle) {
        log("done", style.name)
        val i = Journey.indexOf(style)
        val next = Journey.worlds.drop(i + 1).firstOrNull { it.style?.testMode == false }?.style ?: return
        if (P.isUnlocked(next)) log("world", next.name)
    }

    /** runs when the app starts: once, the journal gets what the player has already done; every day, the quests start again */
    fun start(aiWorldFiles: Int) {
        if (P.int("hub_v") == 0) {
            P.setInt("hub_v", 1)
            P.setInt("hub_ai", maxOf(aiWorlds, aiWorldFiles))
            val done = realWorlds.mapNotNull { it.value.style }.filter { P.starsOf(it) > 0 }
            P.setInt("hub_bosses", maxOf(bosses, done.size))
            for (st in done) { log("done", st.name, 0L); val i = Journey.indexOf(st)
                Journey.worlds.drop(i + 1).firstOrNull { it.style?.testMode == false }?.style?.takeIf { P.isUnlocked(it) }?.let { log("world", it.name, 0L) } }
            for (s in STAR_STEPS) if (P.totalStageStars() >= s) log("stars", "$s", 0L)
            if (aiWorlds > 0) log("ai", "1", 0L)
            for (t in P.TIERS) if (t.from > 0 && P.trophiesBest >= t.from) log("tier", t.name, 0L)
            if (P.level >= 5) log("level", "${P.level / 5 * 5}", 0L)
            // the 750 reward used to be a shot effect that did nothing: whoever claimed it gets the AI cards that replaced it
            if (P.hasFlag("shot_fx")) P.addTickets(3)
        }
        rollDay()
    }

    // ---- daily reward and quests ----

    /** the number of the local day */
    fun today(now: Long = System.currentTimeMillis()): Int = ((now + java.util.TimeZone.getDefault().getOffset(now)) / DAY_MS).toInt()

    enum class Count { Games, Wins, Kills, Coins, Bosses }
    private fun count(c: Count): Int = when (c) {
        Count.Games -> P.gamesPlayed; Count.Wins -> P.wins; Count.Kills -> P.kills; Count.Coins -> gameCoins; Count.Bosses -> bosses
    }

    class Quest(val slot: Int, val title: String, val count: Count, val target: Int, val coins: Int)

    /** three quests a day: play, hunt, and one that changes more */
    private val POOL = listOf(
        listOf(Quest(0, "Play 3 battles", Count.Games, 3, 100), Quest(0, "Win 2 battles", Count.Wins, 2, 120), Quest(0, "Play 4 battles", Count.Games, 4, 120)),
        listOf(Quest(1, "Defeat 50 monsters", Count.Kills, 50, 100), Quest(1, "Defeat 80 monsters", Count.Kills, 80, 140), Quest(1, "Defeat 60 monsters", Count.Kills, 60, 110)),
        listOf(Quest(2, "Collect 500 coins in battle", Count.Coins, 500, 120), Quest(2, "Defeat a boss", Count.Bosses, 1, 150), Quest(2, "Collect 800 coins in battle", Count.Coins, 800, 150), Quest(2, "Win 3 battles", Count.Wins, 3, 150))
    )
    fun quests(): List<Quest> = POOL.map { it[P.int("hub_day") % it.size] }

    /** a new day: the counters are remembered, and the quests count from here. A clock that was turned back changes nothing */
    fun rollDay() {
        val d = today()
        if (d <= P.int("hub_day")) return
        P.setInt("hub_day", d)
        for (c in Count.values()) P.setInt("hub_base_${c.name}", count(c))
        for (i in 0..3) P.setInt("hub_q$i", 0)
    }

    fun questValue(q: Quest): Int = (count(q.count) - P.int("hub_base_${q.count.name}")).coerceIn(0, q.target)
    fun questDone(q: Quest) = questValue(q) >= q.target
    fun questClaimed(q: Quest) = P.int("hub_q${q.slot}") == 1
    fun questReady(q: Quest) = questDone(q) && !questClaimed(q)
    fun claimQuest(q: Quest): Boolean {
        if (!questReady(q)) return false
        P.setInt("hub_q${q.slot}", 1); P.addCoins(q.coins); claimed(q.title, coins = q.coins)
        return true
    }

    const val BONUS_GEMS = 3
    fun bonusReady() = P.int("hub_q3") == 0 && quests().all { questDone(it) }
    fun bonusClaimed() = P.int("hub_q3") == 1
    fun claimBonus(): Boolean {
        if (!bonusReady()) return false
        P.setInt("hub_q3", 1); P.addDiamonds(BONUS_GEMS); claimed("Daily quest bonus", gems = BONUS_GEMS)
        return true
    }

    /** the daily login reward: 7 days in a row, the 7th is the big one; a missed day starts again */
    private val LOGIN = listOf(100 to 0, 120 to 0, 150 to 1, 180 to 0, 200 to 1, 250 to 0, 300 to 5)
    fun loginDay(): Int = P.int("hub_login_day").let { last -> if (last == today() - 1) P.int("hub_login_n") % 7 else if (last >= today()) (P.int("hub_login_n") + 6) % 7 else 0 }
    fun loginReward(): Pair<Int, Int> = LOGIN[loginDay()]
    fun loginReady() = P.int("hub_login_day") < today()
    fun claimLogin(): Boolean {
        if (!loginReady()) return false
        val n = loginDay(); val (c, g) = LOGIN[n]
        P.setInt("hub_login_n", n + 1); P.setInt("hub_login_day", today())
        P.addCoins(c); P.addDiamonds(g); claimed("Daily reward, day ${n + 1}", c, g)
        return true
    }

    // ---- history of rewards ----

    class Claimed(val title: String, val coins: Int, val gems: Int, val at: Long)
    fun claimed(title: String, coins: Int = 0, gems: Int = 0) =
        P.setStr("hub_claims", (P.str("hub_claims").split('\n').filter { it.isNotBlank() } + "${title.replace('|', ' ')}|$coins|$gems|${System.currentTimeMillis()}").takeLast(60).joinToString("\n"))
    fun history(): List<Claimed> = P.str("hub_claims").split('\n').mapNotNull { l ->
        val p = l.split('|'); if (p.size == 4) Claimed(p[0], p[1].toIntOrNull() ?: 0, p[2].toIntOrNull() ?: 0, p[3].toLongOrNull() ?: 0L) else null
    }.reversed()

    fun roadReadyCount() = P.ROAD.indices.count { P.roadReady(it) }
    fun questReadyCount() = quests().count { questReady(it) } + (if (bonusReady()) 1 else 0)
    /** everything that waits for CLAIM */
    fun waiting() = (if (loginReady()) 1 else 0) + roadReadyCount() + questReadyCount() + Goals.all.count { P.canClaim(it) }

    // ---- messages: news that come with the app ----

    class Message(val id: String, val icon: String, val title: String, val text: String, val date: String)
    val MESSAGES = listOf(
        Message("hub", "megaphone", "New: Trophy Road and daily quests", "Three quests every day, a daily reward and a new profile.", "Dec 31"),
        Message("avatars", "gift", "12 new avatars", "Choose yours, with a frame, a title and a name color.", "Dec 31"),
        Message("skins", "blaster", "Skins on every weapon", "Buy a skin once in the armory and it fits all your weapons.", "Dec 30"),
        Message("revive", "gear", "One more chance", "Watch a short ad after a loss and go on with 2 hearts.", "Dec 28")
    )
    fun isRead(m: Message) = P.int("hub_read_${m.id}") == 1
    fun read(m: Message) { if (!isRead(m)) P.setInt("hub_read_${m.id}", 1) }
    fun unread() = MESSAGES.count { !isRead(it) }

    // ---- the look of the profile ----

    /** something to choose in CUSTOMIZE; [need] says how to open it, shown while it is locked */
    class Look(val id: Int, val name: String, val need: String, val open: () -> Boolean)

    private fun best(n: Int): () -> Boolean = { PlayerProfile.trophiesBest >= n }
    val FRAMES = listOf(
        Look(0, "GOLD RING", "", { true }),
        Look(1, "GEM", "Trophy Road 100") { PlayerProfile.hasFlag("frame_gold") },
        Look(2, "ICE", "300 trophies", best(300)),
        Look(3, "JUNGLE", "600 trophies", best(600)),
        Look(4, "FIRE", "1,000 trophies", best(1000))
    )
    val frame: Int get() = P.int("hub_frame", -1).let { f -> if (f in FRAMES.indices && FRAMES[f].open()) f else if (FRAMES[1].open()) 1 else 0 }
    fun setFrame(i: Int) { if (FRAMES[i].open()) P.setInt("hub_frame", i) }

    val TITLES = listOf(
        Look(0, "NO TITLE", "", { true }),
        Look(1, "ROOKIE HUNTER", "", { true }),
        Look(2, "SHARPSHOOTER", "Defeat 500 monsters") { PlayerProfile.kills >= 500 },
        Look(3, "BOSS SLAYER", "Defeat 10 bosses") { bosses >= 10 },
        Look(4, "WORLD TRAVELER", "Unlock 6 worlds") { worldsUnlocked().first >= 6 },
        Look(5, "STAR COLLECTOR", "Collect 100 stars") { PlayerProfile.totalStageStars() >= 100 },
        Look(6, "WORLD MAKER", "Create 5 AI worlds") { aiWorlds >= 5 },
        Look(7, "MASTER", "Trophy Road 1,000") { PlayerProfile.hasFlag("title_master") }
    )
    val title: Int get() = P.int("hub_title", -1).let { t -> if (t in TITLES.indices && TITLES[t].open()) t else if (TITLES[7].open()) 7 else 0 }
    fun setTitle(i: Int) { if (TITLES[i].open()) P.setInt("hub_title", i) }

    /** the badge next to the name: any rank that was reached; by default the present one */
    val badge: Int get() = P.int("hub_badge", -1).let { b -> if (b in P.TIERS.indices && P.trophiesBest >= P.TIERS[b].from) b else P.TIERS.indexOfFirst { it.name == P.tierOf(P.trophies).name } }
    fun setBadge(i: Int) { if (P.trophiesBest >= P.TIERS[i].from) P.setInt("hub_badge", i) }

    class NameColor(val argb: Long, val level: Int)
    val COLORS = listOf(
        NameColor(0xFFFFFFFF, 1), NameColor(0xFFFFD23C, 5), NameColor(0xFF4FD8FF, 10), NameColor(0xFF7BEB58, 15), NameColor(0xFFFF8AD8, 20), NameColor(0xFFFF9A3C, 30)
    )
    val nameColor: Int get() = P.int("hub_color").let { c -> if (c in COLORS.indices && P.level >= COLORS[c].level) c else 0 }
    fun setNameColor(i: Int) { if (P.level >= COLORS[i].level) P.setInt("hub_color", i) }
}
