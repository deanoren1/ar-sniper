package com.arsniper.ml

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * חיבור החלקים החופפים של ניתוח התמונה לרשת אחת. Kotlin טהור.
 * קודם כל תא לקח את העומק מחלק אחד: בחפיפה המשקלים של שני חלקים יצאו שווים, והעומק קפץ ביניהם עמודה אחר עמודה
 * (פסים), עם תפר במקום שהם נפגשים. עכשיו העומק מתמזג בהדרגה, וכל חלק מותאם קודם לקנה המידה של מה שכבר יש.
 */
object TileMerge {

    private const val MIN_DEPTH = 0.05f

    /** כמה לכל היותר מתקנים את קנה המידה של חלק (ln) */
    private const val MAX_SCALE = 0.6f

    /** מוסיף חלק. depth צובר סכום משוקלל של ln(עומק) עד finish. מחזיר את תיקון קנה המידה שנעשה (ln) */
    fun add(
        tileLabels: ByteArray, labelSize: Int, tileDepth: FloatArray, depthSize: Int,
        left: Int, top: Int, side: Int, photoWidth: Int, photoHeight: Int, gridWidth: Int, gridHeight: Int,
        labels: ByteArray, depth: FloatArray, bestWeight: FloatArray, blendWeight: FloatArray
    ): Float {
        val gxStart = (left * gridWidth / photoWidth).coerceIn(0, gridWidth - 1)
        val gxEnd = (((left + side) * gridWidth + photoWidth - 1) / photoWidth).coerceIn(1, gridWidth)
        val gyStart = (top * gridHeight / photoHeight).coerceIn(0, gridHeight - 1)
        val gyEnd = (((top + side) * gridHeight + photoHeight - 1) / photoHeight).coerceIn(1, gridHeight)
        var shift = 0f
        for (pass in 0..1) {
            val ratios = ArrayList<Float>()
            for (gy in gyStart until gyEnd) {
                val v = ((gy + 0.5f) * photoHeight / gridHeight - top) / side
                if (v < 0f || v >= 1f) continue
                for (gx in gxStart until gxEnd) {
                    val u = ((gx + 0.5f) * photoWidth / gridWidth - left) / side
                    if (u < 0f || u >= 1f) continue
                    val index = gy * gridWidth + gx
                    val d = tileDepth[(v * depthSize).toInt() * depthSize + (u * depthSize).toInt()]
                    val log = ln(max(MIN_DEPTH, if (d.isFinite()) d else MIN_DEPTH))
                    if (pass == 0) {
                        if (blendWeight[index] > 0f && (gx + gy) % 3 == 0) ratios.add(depth[index] / blendWeight[index] - log)
                        continue
                    }
                    // מכפלה: תלויה בשני הצירים, ולכן אין שוויון בין חלקים שכנים
                    val weight = 16f * u * (1f - u) * v * (1f - v) + 0.001f
                    if (weight > bestWeight[index]) {
                        bestWeight[index] = weight
                        labels[index] = tileLabels[(v * labelSize).toInt() * labelSize + (u * labelSize).toInt()]
                    }
                    val soft = weight * weight
                    depth[index] += soft * (log + shift)
                    blendWeight[index] += soft
                }
            }
            if (pass == 0 && ratios.size > 50) {
                ratios.sort()
                shift = ratios[ratios.size / 2].coerceIn(-MAX_SCALE, MAX_SCALE)
            }
        }
        return shift
    }

    /** הופך את הסכומים לעומק במטרים, ושומר על קנה המידה הממוצע של כל החלקים */
    fun finish(depth: FloatArray, blendWeight: FloatArray, scales: List<Float>) {
        val mean = if (scales.isEmpty()) 0f else scales.sum() / scales.size
        for (i in depth.indices) if (blendWeight[i] > 0f) depth[i] = exp(depth[i] / blendWeight[i] - mean)
    }
}
