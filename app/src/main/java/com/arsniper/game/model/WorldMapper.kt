package com.arsniper.game.model

import kotlin.math.max

/**
 * ממיר בין קואורדינטות התמונה (0..1) לקואורדינטות העולם של המשחק (0..1 ביחס למסך).
 * התמונה תמיד ממלאת את כל גובה המסך (לא חותכים למעלה ולמטה: שמיים, גגות וחלונות נשארים).
 * תמונה צרה מהמסך מוצגת במרכז, והצדדים מתמלאים ברקע מטושטש (BackgroundLayer).
 * תמונה רחבה מהמסך (פנורמה) נחתכת בצדדים כמו קודם.
 * אורכים בציר y וברדיוסים נמדדים ביחידות של גובה המסך.
 */
class WorldMapper(
    /** רוחב/גובה של התמונה */
    val photoAspect: Float,
    /** רוחב/גובה של המסך */
    val screenAspect: Float,
    /**
     * עולם AI רחב ממלא את כל המסך (למשל תמונה אורכית שה-AI הרחיב לצדדים): כל רוחב המסך הוא ארנה.
     * מחוץ לתמונה המקורית הרצפה נמשכת מהעמודה שבקצה התמונה (ה-AI ממשיך את אותה רצפה)
     */
    val extended: Boolean = false
) {
    // גודל התמונה כפי שהיא מוצגת, ביחידות של גובה המסך
    private val displayedWidth = photoAspect
    private val displayedHeight = 1f

    /** קצוות התמונה בעולם (0..1): בתמונה צרה מהמסך, מחוץ להם רואים רק את הרקע המטושטש */
    val photoLeft: Float get() = if (extended) 0f else max(0f, worldX(0f))
    val photoRight: Float get() = if (extended) 1f else kotlin.math.min(1f, worldX(1f))

    fun worldX(photoX: Float): Float =
        (photoX * displayedWidth + (screenAspect - displayedWidth) / 2f) / screenAspect

    fun worldY(photoY: Float): Float =
        photoY * displayedHeight + (1f - displayedHeight) / 2f

    fun photoX(worldX: Float): Float =
        (worldX * screenAspect - (screenAspect - displayedWidth) / 2f) / displayedWidth

    fun photoY(worldY: Float): Float =
        (worldY - (1f - displayedHeight) / 2f) / displayedHeight

    /** גובה בתמונה (חלק מגובה התמונה) ליחידות של גובה המסך */
    fun heightToWorld(photoHeight: Float): Float = photoHeight * displayedHeight
}
