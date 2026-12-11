package com.arsniper.coop

import org.json.JSONObject

/**
 * הפרוטוקול של CRYSTAL HUNT מעל חדר ה-CO-OP (השרת רק מעביר הודעות). הודעות JSON קצרות:
 *   hr            האורח מוכן
 *   hs seed       המארח מתחיל: אותו seed = אותם קריסטלים אצל שניהם
 *   ha x y        הכוונת שלי (כ-15 פעמים בשנייה): מזיזה את המפלצת שלי אצל היריב
 *   hf x y        יריתי (אצל היריב: קליע יוצא מהמפלצת שלי לכיוונו)
 *   hh d          פגעתי במפלצת שלך (d = נזק)
 *   hc id         האורח שבר קריסטל ומבקש אותו
 *   hk id h       המארח: הקריסטל נלקח (h = 1 אם המארח לקח)
 *   hq            יצאתי מהקרב
 *   VS MONSTERS (the host runs the monsters):
 *   hb ...        snapshot of the monsters and the scores (10 per second)
 *   bz i g h      monster i shot at player g (0 = host, 1 = guest), h = 1 if it hit
 *   bh i          the guest hit monster i
 *   bc            the guest hit the big crystal
 *   (hb also carries the big crystal: c = hits left, cb = time it is back up)
 */
object HuntSync {

    sealed class Msg {
        object Ready : Msg()
        class Start(val seed: Long, val bots: Boolean) : Msg()
        class Bots(val v: FloatArray, val team: Int, val monsters: Int, val coreHp: Int, val coreBack: Float) : Msg()
        object CoreHit : Msg()
        class BotShot(val bot: Int, val target: Int, val hit: Boolean) : Msg()
        class BotHit(val bot: Int) : Msg()
        class Aim(val x: Float, val y: Float) : Msg()
        class Fire(val x: Float, val y: Float) : Msg()
        class Hit(val damage: Int) : Msg()
        class Claim(val id: Int) : Msg()
        class Taken(val id: Int, val byHost: Boolean) : Msg()
        object Quit : Msg()
        object PeerLeft : Msg()
    }

    private fun send(j: JSONObject) = CoopClient.sendText(j.toString())

    private fun r3(v: Float) = Math.round(v * 1000f) / 1000.0

    fun ready() = send(JSONObject().put("t", "hr"))
    fun start(seed: Long, bots: Boolean = false) = send(JSONObject().put("t", "hs").put("seed", seed).put("b", if (bots) 1 else 0))
    fun bots(v: FloatArray, team: Int, monsters: Int, coreHp: Int, coreBack: Float) = send(
        JSONObject().put("t", "hb").put("v", org.json.JSONArray(v.map { r3(it) })).put("s", team).put("m", monsters)
            .put("c", coreHp).put("cb", r3(coreBack))
    )
    fun coreHit() = send(JSONObject().put("t", "bc"))
    fun botShot(bot: Int, target: Int, hit: Boolean) = send(JSONObject().put("t", "bz").put("i", bot).put("g", target).put("h", if (hit) 1 else 0))
    fun botHit(bot: Int) = send(JSONObject().put("t", "bh").put("i", bot))
    fun aim(x: Float, y: Float) = send(JSONObject().put("t", "ha").put("x", r3(x)).put("y", r3(y)))
    fun fire(x: Float, y: Float) = send(JSONObject().put("t", "hf").put("x", r3(x)).put("y", r3(y)))
    fun hit(damage: Int) = send(JSONObject().put("t", "hh").put("d", damage))
    fun claim(id: Int) = send(JSONObject().put("t", "hc").put("id", id))
    fun taken(id: Int, byHost: Boolean) = send(JSONObject().put("t", "hk").put("id", id).put("h", if (byHost) 1 else 0))
    fun quit() = send(JSONObject().put("t", "hq"))

    /** מפענח הודעה מהחדר, או null אם היא לא של CRYSTAL HUNT */
    fun parse(text: String): Msg? {
        if (!text.startsWith("{")) return null
        return try {
            val j = JSONObject(text)
            when (j.optString("t")) {
                "hr" -> Msg.Ready
                "hs" -> Msg.Start(j.getLong("seed"), j.optInt("b") == 1)
                "hb" -> {
                    val a = j.getJSONArray("v")
                    Msg.Bots(
                        FloatArray(a.length()) { a.getDouble(it).toFloat() }, j.getInt("s"), j.getInt("m"),
                        j.optInt("c", 12), j.optDouble("cb", 2.0).toFloat()
                    )
                }
                "bc" -> Msg.CoreHit
                "bz" -> Msg.BotShot(j.getInt("i"), j.getInt("g"), j.getInt("h") == 1)
                "bh" -> Msg.BotHit(j.getInt("i"))
                "ha" -> Msg.Aim(j.getDouble("x").toFloat(), j.getDouble("y").toFloat())
                "hf" -> Msg.Fire(j.getDouble("x").toFloat(), j.getDouble("y").toFloat())
                "hh" -> Msg.Hit(j.getInt("d"))
                "hc" -> Msg.Claim(j.getInt("id"))
                "hk" -> Msg.Taken(j.getInt("id"), j.getInt("h") == 1)
                "hq" -> Msg.Quit
                "leave" -> Msg.PeerLeft
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}
