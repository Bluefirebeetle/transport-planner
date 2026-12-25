package com.bluefirebeetle.transportplanner

import android.app.Activity
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ads: asks for consent where the law requires it (Google's consent form, shown only in Europe/UK and
 * similar regions), then starts the ads library. Everything else in the app works without it.
 */
class Ads(private val activity: Activity, private val state: AppState) {
    private val consent: ConsentInformation = UserMessagingPlatform.getConsentInformation(activity)
    private val started = AtomicBoolean(false)

    fun start() {
        val params = ConsentRequestParameters.Builder().build()
        consent.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                refreshPrivacyOption()
                if (consent.canRequestAds()) startAds()
            }
        }, {
            // No connection or other problem: use the answer saved last time, if any.
            if (consent.canRequestAds()) startAds()
        })
        // Consent given in an earlier session: start straight away.
        if (consent.canRequestAds()) startAds()
    }

    private fun refreshPrivacyOption() {
        state.adPrivacyRequired =
            consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    /** "Privacy and ad choices" in the menu, where the consent form says it must be offered. */
    fun showPrivacyOptions() {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { refreshPrivacyOption() }
    }

    private fun startAds() {
        if (!started.compareAndSet(false, true)) return
        Thread {
            MobileAds.initialize(activity) {}
            activity.runOnUiThread { state.adsReady = true }
        }.start()
    }
}

/**
 * Slim 320×50 banner under the top bar. It takes no space until an ad has loaded (so nothing jumps
 * while offline), never covers content, and retries quietly every minute after a failed load.
 */
@Composable
fun AdBanner() {
    val context = LocalContext.current
    var loaded by remember { mutableStateOf(false) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val view = remember {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = BuildConfig.ADMOB_BANNER_ID
            adListener = object : AdListener() {
                override fun onAdLoaded() { loaded = true }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    loaded = false
                    handler.postDelayed({ loadAd(AdRequest.Builder().build()) }, 60_000)
                }
            }
            loadAd(AdRequest.Builder().build())
        }
    }
    DisposableEffect(Unit) {
        onDispose { handler.removeCallbacksAndMessages(null); view.destroy() }
    }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Box(
            Modifier.fillMaxWidth().height(if (loaded) 50.dp else 0.dp).clipToBounds()
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            // The ad view always has its real size, so it can load while hidden.
            AndroidView(factory = { view }, modifier = Modifier.requiredHeight(50.dp))
        }
        if (loaded) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
