package com.arsniper.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * פרסומת מתגמלת: צופים עד הסוף ומקבלים החייאה. נטענת ברקע בזמן המשחק, כדי שתהיה מוכנה ברגע ההפסד.
 * כרגע יחידת הבדיקה הציבורית של גוגל (פרסומת לדוגמה, בלי הכנסה). פרסומות אמיתיות: להחליף את UNIT ואת המזהה במניפסט.
 * הפרסומות לא מותאמות אישית, ובדירוג תוכן מתאים לנוער.
 */
object ReviveAd {
    private const val UNIT = "ca-app-pub-3940256099942544/5224354917"

    enum class State { None, Loading, Ready }

    var state by mutableStateOf(State.None)
        private set
    private var ad: RewardedAd? = null
    private var started = false
    private var loadedAt = 0L

    /** טוען פרסומת אם אין מוכנה (או שהיא ישנה משעה, ואז גוגל כבר לא מקבלת אותה). נקרא מהתהליכון הראשי */
    suspend fun prepare(context: Context) {
        val app = context.applicationContext
        if (state == State.Loading) return
        if (state == State.Ready && System.currentTimeMillis() - loadedAt < 55 * 60_000L) return
        state = State.Loading
        try {
            if (!started) {
                withContext(Dispatchers.IO) {
                    MobileAds.setRequestConfiguration(
                        RequestConfiguration.Builder().setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG).build()
                    )
                    MobileAds.initialize(app)
                }
                started = true
            }
            val request = AdRequest.Builder()
                .addNetworkExtrasBundle(AdMobAdapter::class.java, Bundle().apply { putString("npa", "1") }).build()
            RewardedAd.load(app, UNIT, request, object : RewardedAdLoadCallback() {
                override fun onAdLoaded(loaded: RewardedAd) {
                    ad = loaded
                    loadedAt = System.currentTimeMillis()
                    state = State.Ready
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w("SnapBoo", "revive ad: ${error.code} ${error.message}")
                    ad = null
                    state = State.None
                }
            })
        } catch (e: Throwable) {
            Log.w("SnapBoo", "revive ad failed", e)
            state = State.None
        }
    }

    /** מציג את הפרסומת. onReward נקרא אחרי שהיא נסגרה, ורק אם נצפתה עד הסוף */
    fun show(context: Context, onReward: () -> Unit) {
        val activity = context.activity() ?: return
        val current = ad ?: return
        var earned = false
        ad = null
        state = State.None
        current.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (earned) onReward()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w("SnapBoo", "revive ad show: ${error.message}")
            }
        }
        current.show(activity) { earned = true }
    }

    private tailrec fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }
}
