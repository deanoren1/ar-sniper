package com.arsniper.ml

import kotlinx.coroutines.CancellationException
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * מודל כבד אחד בכל רגע. המודלים (כ-300MB) רצים בקוד שלא נעצר לבד כשיוצאים מהמסך: יציאה מפנורמת 180 בזמן שהעולם שלה
 * עוד נותח ברקע, וחזרה אליה מ-MY WORLDS, הפעילו ניתוח שני במקביל והמשחק קרס. עכשיו השני מחכה לראשון (ולוקח את התוצאה
 * שלו מהדיסק), וניתוח שהשחקן מחכה לו על המסך עוצר ניתוח רקע במקום לחכות לו.
 */
object ModelGate {
    private val lock = ReentrantLock(true)

    /** כמה ניתוחים שהשחקן מחכה להם מבקשים את המודל עכשיו */
    @Volatile private var waiting = 0

    /** ניתוח שהשחקן מחכה לו: מבקש מניתוח רקע לעצור, ומחכה שיפנה את המודל */
    fun <T> foreground(block: () -> T): T {
        synchronized(this) { waiting++ }
        try {
            return lock.withLock(block)
        } finally {
            synchronized(this) { waiting-- }
        }
    }

    /** ניתוח רקע: אחד בכל פעם. בתוך block קוראים ל-checkBackground בין החלקים */
    fun <T> background(block: () -> T): T = lock.withLock(block)

    fun checkBackground() {
        if (waiting > 0) throw CancellationException("a scan on the screen needs the model")
    }
}
