package com.arsniper

/**
 * פתיחה ישירה של שלב או מפת עולם, לבדיקת השלבים באמולטור (stage_check.sh):
 * am start -n com.arsniper/.MainActivity --es stagetest Tundra:3   (שלב 0 = מפת העולם)
 */
object StageTest {
    @Volatile var world: String? = null
    @Volatile var stage: Int = 0

    val on: Boolean get() = world != null

    fun read(intent: android.content.Intent?) {
        val v = try { intent?.getStringExtra("stagetest") } catch (_: Exception) { null } ?: return
        world = v.substringBefore(':')
        stage = v.substringAfter(':', "0").toIntOrNull() ?: 0
    }
}
