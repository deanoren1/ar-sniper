package com.arsniper

import android.os.Bundle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {

    override fun onStart() {
        super.onStart()
        visible = true
        com.arsniper.audio.Music.resume()
    }

    override fun onStop() {
        super.onStop()
        visible = false
        com.arsniper.audio.Music.pause()
    }

    companion object {
        /** האם המשחק פתוח מול השחקן: אז לא שולחים התראת "העולם מוכן" (המשחק מציג את העולם בעצמו) */
        @Volatile
        var visible: Boolean = false
            private set
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // משחק שנפתח מכפתור "פתיחה" של ההתקנה, ואז חזרה אליו מהאייקון: אנדרואיד פותח עותק שני מעל הראשון, והזיכרון
        // גדל ב-120MB בכל חזרה (הרובוטים, 30.12). העותק המיותר נסגר, והמשחק הקיים ממשיך מאותה נקודה
        if (!isTaskRoot && intent?.action == android.content.Intent.ACTION_MAIN && intent.hasCategory(android.content.Intent.CATEGORY_LAUNCHER)) {
            finish()
            return
        }

        // מסך מלא: מסתיר את סרגלי המערכת (נחשפים בהחלקה)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // גם באזור המצלמה הקדמית (חור במסך): בלי פס שחור בצד
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        com.arsniper.data.PlayerProfile.init(this)
        com.arsniper.data.PlayerHub.start(java.io.File(filesDir, "ai_world").listFiles()?.count { it.extension == "jpg" } ?: 0)
        StageTest.read(intent)
        // on a free connection the photo models come ahead, a little after the start, so the first photo does not wait for 415 MB
        if (!StageTest.on) window.decorView.postDelayed({ com.arsniper.ml.MlSpeed.prepare(this, wifiOnly = true) }, 15_000L)

        // התראה "העולם מוכן" כשהיצירה ברקע מסתיימת (אנדרואיד 13+)
        if (!StageTest.on && android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 77)
        }

        // יומן קריסות: שומר את סיבת הקריסה לקובץ, ובהפעלה הבאה מציג אותה (לצילום מסך)
        val crashFile = File(filesDir, "last_crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                crashFile.writeText(
                    "time=" + java.util.Date() + "\nthread=" + thread.name + "\n" +
                        android.util.Log.getStackTraceString(error).take(4000)
                )
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
        val lastCrash = try {
            // קריסה שלא הגיעה ליומן (קוד המודלים, או שהטלפון סגר את המשחק כשנגמר הזיכרון): אנדרואיד זוכר אותה
            val quiet = if (StageTest.on) null else com.arsniper.data.ExitReport.last(this)
            if (crashFile.exists()) crashFile.readText() else quiet
        } catch (_: Throwable) {
            null
        }

        setContent {
            MaterialTheme {
              androidx.compose.material3.ProvideTextStyle(
                androidx.compose.ui.text.TextStyle(fontFamily = com.arsniper.ui.theme.GameType.Family)
              ) {
                com.arsniper.audio.UiSound.init(this@MainActivity)
                androidx.compose.foundation.layout.Box(with(com.arsniper.audio.UiSound) { androidx.compose.ui.Modifier.fillMaxSize().menuClicks() }, propagateMinConstraints = true) { AppNavigation() }
                // עדכון מתוך המשחק: גרסה חדשה מ-main
                if (!StageTest.on) com.arsniper.update.UpdateDialog()
                var crashText by androidx.compose.runtime.remember { mutableStateOf(lastCrash) }
                if (crashText != null) {
                    com.arsniper.ui.components.GameDialog(
                        "THE GAME CLOSED LAST TIME", crashText ?: "", "OK",
                        { try { crashFile.delete() } catch (_: Throwable) { }; crashText = null },
                        R.drawable.hi_sad, dismiss = null, cancelable = false
                    )
                }
              }
            }
        }
    }
}
