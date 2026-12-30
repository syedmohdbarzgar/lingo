package org.token.english.core.ads

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.adivery.sdk.Adivery
import com.adivery.sdk.AdiveryBannerAdView
import com.adivery.sdk.BannerSize
import org.token.english.BuildConfig

/**
 * Thin wrapper around the Adivery SDK. Keys come from the untracked ads.properties
 * as BuildConfig fields (plain strings in every build; no signing-key encryption,
 * which broke under store re-signing and protected nothing). Empty ids keep every
 * call a no-op.
 */
object AdHost {
    private var configured = false
    private var appKey: String = ""
    private var bannerPlacement: String = ""
    private var interstitialPlacement: String = ""
    private var lastInterstitialShownAtMs: Long? = null

    private fun loadIds(context: Context) {
        val ctx = context.applicationContext
        appKey = BuildConfig.ADIVERY_KEY
        bannerPlacement = BuildConfig.BANNER_PLACEMENT_ID
        interstitialPlacement = BuildConfig.INTERSTITIAL_PLACEMENT_ID
    }

    /** Configures the SDK once, preferably from Application.onCreate. */
    fun configure(context: Context) {
        if (configured) return
        val app = context.applicationContext as? Application ?: return
        loadIds(app)
        if (appKey.isBlank()) return
        configured = true
        try {
            Adivery.configure(app, appKey)
            Adivery.setLoggingEnabled(BuildConfig.DEBUG)
        } catch (t: Throwable) {
            configured = false
            Log.w("LingoAds", "Adivery configure failed", t)
        }
    }

    fun bannerId(context: Context): String {
        if (bannerPlacement.isBlank()) {
            bannerPlacement = BuildConfig.BANNER_PLACEMENT_ID
        }
        return bannerPlacement
    }

    private fun interstitialId(context: Context): String {
        if (interstitialPlacement.isBlank()) {
            interstitialPlacement = BuildConfig.INTERSTITIAL_PLACEMENT_ID
        }
        return interstitialPlacement
    }

    fun prepareInterstitial(context: Context) {
        val ctx = context.applicationContext
        configure(ctx)
        val placement = interstitialId(ctx)
        if (!configured || placement.isBlank()) return
        try {
            Adivery.prepareInterstitialAd(ctx, placement)
        } catch (t: Throwable) {
            Log.w("LingoAds", "Adivery interstitial prepare failed", t)
        }
    }

    fun interstitialLoaded(context: Context): Boolean {
        val placement = interstitialId(context.applicationContext)
        if (!configured || placement.isBlank()) return false
        return try {
            Adivery.isLoaded(placement)
        } catch (_: Throwable) {
            false
        }
    }

    /** Before showing: the five-minute gap since the last full-screen ad. */
    internal fun interstitialDue(now: Long): Boolean = AdPolicy.interstitialDue(now, lastInterstitialShownAtMs)

    /** Records a completed show so the next one waits the shared gap. */
    internal fun noteInterstitialShown(now: Long) {
        lastInterstitialShownAtMs = now
    }

    internal fun resetInterstitialClock() {
        lastInterstitialShownAtMs = null
    }

    fun showInterstitial(context: Context, now: Long = System.currentTimeMillis()) {
        val placement = interstitialId(context.applicationContext)
        if (!interstitialLoaded(context)) return
        if (!interstitialDue(now)) return
        try {
            Adivery.showAd(placement)
            noteInterstitialShown(now)
            // Preload the next one only after a show, so the SDK is ready when
            // the five-minute gap has passed.
            prepareInterstitial(context)
        } catch (t: Throwable) {
            Log.w("LingoAds", "Adivery interstitial show failed", t)
        }
    }
}

/**
 * The banner slot; renders nothing when no banner id is set. The ad view keeps its
 * own 320×50 size and is centered horizontally inside the full-width slot, so it
 * never sits against one edge on wide or RTL screens.
 */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val placementId = remember(context) { AdHost.bannerId(context) }
    if (placementId.isBlank()) return
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                AdHost.configure(ctx)
                AdiveryBannerAdView(ctx).apply {
                    setPlacementId(placementId)
                    setBannerSize(BannerSize.BANNER)
                    setRetryOnError(true)
                    loadAd()
                }
            },
        )
    }
}
