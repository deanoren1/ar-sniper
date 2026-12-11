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
 */
object HuntSync {

    sealed class Msg {
        object Ready : Msg()
        class Start(val seed: Long) : Msg()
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
    fun start(seed: Long) = send(JSONObject().put("t", "hs").put("seed", seed))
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
                "hs" -> Msg.Start(j.getLong("seed"))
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
