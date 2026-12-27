package org.token.english.core.ads

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.adivery.sdk.Adivery
import com.adivery.sdk.AdiveryBannerAdView
import com.adivery.sdk.BannerSize
import org.token.english.BuildConfig

/**
 * Thin wrapper around the Adivery SDK. Every call is a no-op while its id is
 * empty, so a clone without ads.properties builds and runs without ads.
 */
object AdHost {
    private var configured = false

    val hasAppAndInterstitial: Boolean
        get() = BuildConfig.ADIVERY_APP_ID.isNotBlank() &&
            BuildConfig.ADIVERY_INTERSTITIAL_ID.isNotBlank()

    /** Configures the SDK once, only when ads are actually needed. */
    fun configure(context: Context) {
        if (configured || BuildConfig.ADIVERY_APP_ID.isBlank()) return
        val app = context.applicationContext as? Application ?: return
        configured = true
        Adivery.configure(app, BuildConfig.ADIVERY_APP_ID)
    }

    fun prepareInterstitial(context: Context) {
        if (!hasAppAndInterstitial) return
        configure(context)
        Adivery.prepareInterstitialAd(context, BuildConfig.ADIVERY_INTERSTITIAL_ID)
    }

    fun interstitialLoaded(): Boolean =
        hasAppAndInterstitial && Adivery.isLoaded(BuildConfig.ADIVERY_INTERSTITIAL_ID)

    fun showInterstitial() {
        if (!interstitialLoaded()) return
        Adivery.showAd(BuildConfig.ADIVERY_INTERSTITIAL_ID)
    }
}

/** The banner shown above the bottom bar; renders nothing when no banner id is set. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    val placementId = BuildConfig.ADIVERY_BANNER_ID
    if (placementId.isBlank()) return
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            AdHost.configure(ctx)
            AdiveryBannerAdView(ctx).apply {
                setPlacementId(placementId)
                setBannerSize(BannerSize.BANNER)
                loadAd()
            }
        },
    )
}
