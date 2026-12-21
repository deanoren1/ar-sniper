package com.arsniper.ml

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * עריכות יוצר (רצפה ביד, מחבואים שכובו, עצמים שנוספו) נשלחות לשרת מיד כשהן נשמרות,
 * כדי שאפשר יהיה להכניס אותן לשלבים רשמיים בלי להעתיק טקסט. נשמרות לפי שם התמונה ומפתח הניתוח.
 */
object CreatorSync {
    /** שם השלב שהותקן אחרון (lab344, classic_s3...): קובץ התמונה עצמו תמיד נקרא arena_photo */
    fun setLabel(context: Context, label: String) {
        context.getSharedPreferences("creator", Context.MODE_PRIVATE).edit().putString("label", label).apply()
    }

    fun push(context: Context, kind: String, key: String, file: File) {
        val name = context.getSharedPreferences("creator", Context.MODE_PRIVATE).getString("label", null)
            ?: com.arsniper.data.PhotoRepository.currentFile(context)?.nameWithoutExtension ?: return
        val host = com.arsniper.coop.CoopClient.savedServer(context).removePrefix("https://").trimEnd('/')
        val bytes = if (file.exists()) file.readBytes() else ByteArray(0)
        Thread {
            try {
                val q = "name=" + URLEncoder.encode(name, "UTF-8") + "&kind=" + kind + "&key=" + URLEncoder.encode(key, "UTF-8")
                val c = URL("https://$host/creator/put?$q").openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 15000
                c.readTimeout = 20000
                c.setRequestProperty("content-type", "application/octet-stream")
                c.outputStream.use { it.write(bytes) }
                val code = c.responseCode
                c.disconnect()
                if (code != 200) android.util.Log.w("SnapBoo", "creator sync $kind: HTTP $code")
            } catch (e: Exception) {
                android.util.Log.w("SnapBoo", "creator sync $kind failed", e)
            }
        }.start()
    }
}
