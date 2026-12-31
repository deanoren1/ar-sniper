package com.arsniper.coop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.TeamRules
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * The room itself: who is in it, which mode is played, the teams, and the live scores of VERSUS and TEAM VERSUS.
 *
 * CO-OP: one game that the host runs (CoopSync). VERSUS and TEAM VERSUS: every phone runs its own game on the same world,
 * and only the scores travel. So a slow connection never touches the shooting, and two, three or four players work the same.
 *
 * Messages (JSON, field t; the server passes each one on to the others):
 *  rp  everyone, every 1.5 s in the lobby: i id, n name, a avatar. From the host also: m mode, tm teams {id: 0|1}, w world, ws its style
 *  rt  guest: "put me in the other team"
 *  vr  this phone is ready to play (repeated until vg)
 *  vg  host: everybody is ready, go
 *  vs  twice a second in the game: i id, s score, h hearts, w wave, d 1 = finished
 */
object RoomSync {
    enum class Mode(val title: String, val coop: Boolean, val teams: Boolean, val seconds: Int) {
        Coop("CO-OP MODE", true, false, 0),
        Endless("VERSUS: ENDLESS WAVES", false, false, 0),
        Time("VERSUS: TIME ATTACK", false, false, 180),
        Team("TEAM VERSUS", false, true, 180)
    }

    /** [seen]: last sign of life from the lobby; [at]: last score from the game; [left]: gone from the room */
    data class Player(
        val id: Int, val name: String = "Player", val avatar: Int = 1, val team: Int = 0, val seen: Long = 0L,
        val score: Int = 0, val hearts: Int = 3, val wave: Int = 1, val done: Boolean = false, val at: Long = 0L, val left: Boolean = false,
        /** the strength of the weapon in his hand (1 = the first rifle) */
        val gun: Float = 1f
    )

    var mode by mutableStateOf(Mode.Coop)
    /** all the others in the room, by their id */
    val others = mutableStateMapOf<Int, Player>()
    var myTeam by mutableStateOf(0)
        private set
    /** guest: the world that the host has chosen (its name, and the style for the picture) */
    var world by mutableStateOf("")
    var worldStyle by mutableStateOf("")

    /** CO-OP, the host's choice: how many waves (0 = endless) and how hard, compared with the players' weapons */
    var waves by mutableStateOf(5)
    var level by mutableStateOf(TeamRules.Level.Normal)
    /** the rules of the game that has started, the same on every phone */
    @Volatile var match = TeamRules.Setup()
    fun setup() = TeamRules.Setup(waves, level, present().associate { it.id to it.gun } + (CoopClient.myId to PlayerProfile.gunPower()))

    private val ready = ConcurrentHashMap.newKeySet<Int>()
    @Volatile var go = false
        private set
    private val isHost get() = CoopClient.role == "host"
    private fun now() = System.currentTimeMillis()

    fun reset(newMode: Mode) {
        mode = newMode; others.clear(); myTeam = 0; world = ""; worldStyle = ""; ready.clear(); go = false
    }

    // ---- lobby ----

    fun sendPresence(worldTitle: String = "", style: String = "") {
        if (isHost) { world = worldTitle; worldStyle = style }
        val o = JSONObject().put("t", "rp").put("i", CoopClient.myId).put("n", PlayerProfile.playerName).put("a", PlayerProfile.avatar).put("g", PlayerProfile.gunPower().toDouble())
        if (isHost) {
            val tm = JSONObject().put("${CoopClient.myId}", myTeam)
            for (p in others.values.filter { !it.left }) tm.put("${p.id}", p.team)
            o.put("m", mode.name).put("tm", tm).put("w", worldTitle).put("ws", style).put("wv", waves).put("lv", level.name)
        }
        CoopClient.sendText(o.toString())
    }

    /** changes to the other team: the host at once, a guest asks the host */
    fun switchTeam() { if (isHost) { myTeam = 1 - myTeam; sendPresence(world, worldStyle) } else CoopClient.sendText("{\"t\":\"rt\",\"i\":${CoopClient.myId}}") }

    /** host: moves another player */
    fun switchTeam(id: Int) { others[id]?.let { others[id] = it.copy(team = 1 - it.team); sendPresence(world, worldStyle) } }

    /** in the lobby now, and not still in the last game */
    fun here(p: Player) = !p.left && now() - p.seen < 6000L
    fun present() = others.values.filter { here(it) }.sortedBy { it.id }

    /** what is missing before the host can start; null = ready */
    fun missing(): String? {
        val n = CoopClient.peers
        if (n < 2) return "Waiting for a friend"
        if (present().size < n - 1) return "Waiting for the players to come back"
        if (mode.teams) {
            val blue = present().count { it.team == 0 } + (if (myTeam == 0) 1 else 0)
            if (n == 3 || blue * 2 != n) return if (n == 3) "One more player for 2 against 2" else "Teams must be equal"
        }
        return null
    }

    // ---- game ----

    fun beginGame() {
        ready.clear(); go = false
        for (p in others.values.toList()) if (p.left) others.remove(p.id) else others[p.id] = p.copy(score = 0, hearts = 3, wave = 1, done = false, at = now())
    }
    fun sendReady() { CoopClient.sendText("{\"t\":\"vr\",\"i\":${CoopClient.myId}}") }
    fun allReady() = others.values.filter { !it.left }.all { it.id in ready }
    fun sendGo() { go = true; CoopClient.sendText("{\"t\":\"vg\"}") }
    fun sendScore(score: Int, hearts: Int, wave: Int, done: Boolean) {
        CoopClient.sendText(JSONObject().put("t", "vs").put("i", CoopClient.myId).put("s", score).put("h", hearts).put("w", wave).put("d", if (done) 1 else 0).toString())
    }

    /** nobody else is still playing (somebody without a sign for 20 seconds counts as gone) */
    fun othersDone() = others.values.all { it.left || it.done || now() - it.at > 20_000L }

    /** the line-up at the end or during the game, the best first; me = null in [others] terms */
    class Row(val id: Int, val name: String, val avatar: Int, val team: Int, val score: Int, val done: Boolean, val left: Boolean, val me: Boolean)
    fun board(myScore: Int, myDone: Boolean): List<Row> =
        (others.values.map { Row(it.id, it.name, it.avatar, it.team, it.score, it.done, it.left, false) } +
            Row(CoopClient.myId, PlayerProfile.playerName, PlayerProfile.avatar, myTeam, myScore, myDone, false, true)).sortedWith(compareByDescending<Row> { it.score }.thenBy { it.id })
    fun teamScore(rows: List<Row>, team: Int) = rows.filter { it.team == team }.sumOf { it.score }

    /** 1 = I won, 0 = draw, -1 = I lost */
    fun outcome(rows: List<Row>): Int {
        val (mine, best) = if (mode.teams) teamScore(rows, myTeam) to teamScore(rows, 1 - myTeam)
            else rows.first { it.me }.score to (rows.filter { !it.me }.maxOfOrNull { it.score } ?: 0)
        return mine.compareTo(best).coerceIn(-1, 1)
    }

    // ---- messages (on the network thread) ----

    fun onText(j: JSONObject) {
        val id = j.optInt("i")
        when (j.optString("t")) {
            "rp" -> {
                if (id == 0 || id == CoopClient.myId) return
                val old = others[id]
                if (old == null && isHost && mode.teams) {
                    // a new player goes to the smaller team
                    val blue = others.values.count { !it.left && it.team == 0 } + (if (myTeam == 0) 1 else 0)
                    val red = others.values.count { !it.left && it.team == 1 } + (if (myTeam == 1) 1 else 0)
                    others[id] = Player(id, team = if (blue > red) 1 else 0)
                }
                others[id] = (others[id] ?: Player(id)).copy(name = j.optString("n", "Player").take(PlayerProfile.MAX_NAME), avatar = j.optInt("a", 1), gun = j.optDouble("g", 1.0).toFloat().coerceIn(0.5f, 100f), seen = now(), left = false)
                if (!isHost && j.has("m")) {
                    Mode.values().firstOrNull { it.name == j.optString("m") }?.let { if (it != mode) mode = it }
                    world = j.optString("w"); worldStyle = j.optString("ws")
                    waves = j.optInt("wv", 5); level = TeamRules.Level.values().firstOrNull { it.name == j.optString("lv") } ?: TeamRules.Level.Normal
                    val tm = j.optJSONObject("tm") ?: return
                    for (k in tm.keys()) {
                        val pid = k.toIntOrNull() ?: continue
                        if (pid == CoopClient.myId) myTeam = tm.optInt(k) else others[pid]?.let { if (it.team != tm.optInt(k)) others[pid] = it.copy(team = tm.optInt(k)) }
                    }
                }
            }
            "rt" -> if (isHost) others[id]?.let { others[id] = it.copy(team = 1 - it.team) }
            "leave" -> j.optInt("id").let { gone -> others[gone]?.let { others[gone] = it.copy(left = true) } }
            "vr" -> if (isHost) { ready.add(id); if (go) CoopClient.sendText("{\"t\":\"vg\"}") }
            "vg" -> go = true
            "vs" -> (others[id] ?: Player(id)).let {
                others[id] = it.copy(score = j.optInt("s"), hearts = j.optInt("h"), wave = j.optInt("w"), done = j.optInt("d") == 1, at = now(), left = false)
            }
        }
    }
}
