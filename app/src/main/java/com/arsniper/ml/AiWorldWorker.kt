package com.arsniper.ml

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.util.concurrent.TimeUnit

/** יצירת עולם AI ברקע (ממשיכה גם כשיוצאים מהאפליקציה), ומתריעה כשהעולם מוכן */
class AiWorldWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val key = inputData.getString(KEY_PHOTO) ?: return Result.failure()
        val style = inputData.getString(KEY_STYLE) ?: return Result.failure()
        val src = sourceFile(ctx, key)
        if (!src.exists()) return Result.failure()
        if (AiWorld.cachedWorld(ctx, key, style) != null) return Result.success()
        // כל הרצה עולה כסף: לא יותר משתי הרצות לאותה תמונה וסגנון בתוך 10 דקות (למשל אם התהליך נהרג באמצע והעבודה התחילה מחדש)
        if (!allowStart(ctx, key, style)) {
            AiWorld.statusFile(ctx).writeText("${java.util.Date()} skipped: too many runs for this photo")
            return Result.failure()
        }
        // רץ כשירות קדמי: לא נהרג כשיוצאים מהאפליקציה, ולכן לא מתחיל מחדש (ולא מחויב שוב)
        // כרטיס AI: נגבה פעם אחת לכל תמונה וסגנון, ומוחזר אם היצירה נכשלה סופית
        com.arsniper.data.PlayerProfile.init(ctx)
        val paid = ctx.getSharedPreferences("aiworld_paid", Context.MODE_PRIVATE)
        val payKey = "${key}_$style"
        if (!paid.getBoolean(payKey, false)) {
            if (!com.arsniper.data.PlayerProfile.useTicket()) {
                AiWorld.statusFile(ctx).writeText("${java.util.Date()} skipped: no AI tickets")
                return Result.failure()
            }
            paid.edit().putBoolean(payKey, true).apply()
        }
        try { setForeground(foregroundInfo()) } catch (_: Throwable) { }
        val bmp = BitmapFactory.decodeFile(src.absolutePath) ?: return refund(paid, payKey)
        val made = AiWorld.createWorld(ctx, key, style, bmp)
        return if (made != null) {
            com.arsniper.data.PlayerHub.addAiWorld()
            notifyReady()
            Result.success()
        } else if (runAttemptCount < 1 && !AiWorld.lastError.contains("limit", true) && !AiWorld.lastError.contains("budget", true)) {
            Result.retry()
        } else {
            refund(paid, payKey)
        }
    }

    private fun refund(paid: android.content.SharedPreferences, payKey: String): Result {
        if (paid.getBoolean(payKey, false)) {
            paid.edit().remove(payKey).apply()
            com.arsniper.data.PlayerProfile.addTickets(1)
        }
        return Result.failure()
    }

    private fun allowStart(context: Context, key: String, style: String): Boolean {
        val prefs = context.getSharedPreferences("aiworld_runs", Context.MODE_PRIVATE)
        val k = "${key}_$style"
        val now = System.currentTimeMillis()
        val times = (prefs.getString(k, "") ?: "").split(",").mapNotNull { it.toLongOrNull() }.filter { now - it < 10 * 60_000L }
        if (times.size >= 2) return false
        prefs.edit().putString(k, (times + now).joinToString(",")).apply()
        return true
    }

    private fun foregroundInfo(): androidx.work.ForegroundInfo {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_RUN, "Creating worlds", NotificationManager.IMPORTANCE_LOW))
        }
        val n = NotificationCompat.Builder(ctx, CHANNEL_RUN)
            .setSmallIcon(ctx.applicationInfo.icon)
            .setContentTitle("SnapBoo")
            .setContentText("Creating your world...")
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) {
            androidx.work.ForegroundInfo(1002, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            androidx.work.ForegroundInfo(1002, n)
        }
    }

    private fun notifyReady() {
        // השחקן בתוך המשחק (למשל עוד בניתוח הסצנה): לא מקפיצים התראה, העולם מופיע בארנה כשהכול מוכן
        if (com.arsniper.MainActivity.visible) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "AI worlds", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        val pi = launch?.let { PendingIntent.getActivity(ctx, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(ctx.applicationInfo.icon)
            .setContentTitle("SnapBoo")
            .setContentText("Your world is ready! Come play.")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(1001, n)
    }

    companion object {
        private const val KEY_PHOTO = "photo"
        private const val KEY_STYLE = "style"
        private const val CHANNEL = "ai_world"
        private const val CHANNEL_RUN = "ai_world_run"

        fun sourceFile(context: Context, key: String) =
            File(File(context.filesDir, "ai_world").apply { mkdirs() }, "src_$key.jpg")

        private fun name(key: String, style: String) = "aiworld_${key}_$style"

        fun enqueue(context: Context, key: String, style: String, source: android.graphics.Bitmap) {
            val f = sourceFile(context, key)
            if (!f.exists()) {
                try {
                    f.outputStream().use { source.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
                } catch (_: Exception) {
                    return
                }
            }
            val req = OneTimeWorkRequestBuilder<AiWorldWorker>()
                .setInputData(workDataOf(KEY_PHOTO to key, KEY_STYLE to style))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 20, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(name(key, style), ExistingWorkPolicy.KEEP, req)
        }

        /** מתחיל יצירת עולם לתמונה הנוכחית ברגע שנבחרה ארנה (במקביל לניתוח); לא עושה כלום אם אין סגנון AI או שכבר קיים */
        fun startFor(context: Context, style: com.arsniper.game.progress.ArenaStyle) {
            val app = context.applicationContext
            val server = AiWorld.serverStyle(style) ?: return
            Thread {
                try {
                    val file = com.arsniper.data.PhotoRepository.currentFile(app) ?: return@Thread
                    val key = AnalysisCache.keyFor(file)
                    if (AiWorld.cachedWorld(app, key, server) != null) return@Thread
                    // אין כרטיסי AI (ולא שולם כבר על התמונה הזו): משחקים על התמונה המקורית
                    com.arsniper.data.PlayerProfile.init(app)
                    val paidBefore = app.getSharedPreferences("aiworld_paid", Context.MODE_PRIVATE).getBoolean("${key}_$server", false)
                    if (!paidBefore && com.arsniper.data.PlayerProfile.aiTickets <= 0) return@Thread
                    val bmp = com.arsniper.data.PhotoRepository.load(app) ?: return@Thread
                    // פנורמה רחבה (180/360): המודל לא יוצר יחס כזה ויהיה עיוות, אז לא מייצרים עולם AI
                    if (bmp.width.toFloat() / bmp.height >= 2.6f) return@Thread
                    enqueue(app, key, server, bmp)
                } catch (_: Throwable) {
                }
            }.start()
        }

        /** true אם העבודה נכשלה/בוטלה סופית (אין טעם להמתין) */
        fun isDead(context: Context, key: String, style: String): Boolean = try {
            val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name(key, style)).get()
            infos.isNotEmpty() && infos.all { it.state == WorkInfo.State.FAILED || it.state == WorkInfo.State.CANCELLED }
        } catch (_: Exception) {
            false
        }
    }
}
