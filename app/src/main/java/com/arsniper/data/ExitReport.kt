package com.arsniper.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

/** למה המשחק נסגר בפעם הקודמת, כשהוא נסגר בזמן ששיחקו בו ובלי חריגה רגילה. כל סגירה מוצגת פעם אחת */
object ExitReport {
    fun last(context: Context): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = am.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return null
            val prefs = context.getSharedPreferences("exit_report", Context.MODE_PRIVATE)
            val known = prefs.getLong("time", -1L)
            prefs.edit().putLong("time", info.timestamp).apply()
            // ההפעלה הראשונה אחרי העדכון: רק זוכרים, לא מציגים סגירות ישנות
            if (known < 0L || info.timestamp <= known) return null
            val why = when (info.reason) {
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "out of memory (closed by Android)"
                ApplicationExitInfo.REASON_ANR -> "not responding"
                else -> return null
            }
            // סגירה כשהמשחק היה ברקע היא רגילה
            if (info.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) return null
            "time=" + java.util.Date(info.timestamp) + "\n" + why + "\nmemory=" + info.pss / 1024 + "MB\nlast step: " +
                Breadcrumb.read(context) + "\n" + (info.description ?: "")
        } catch (_: Throwable) {
            null
        }
    }
}
