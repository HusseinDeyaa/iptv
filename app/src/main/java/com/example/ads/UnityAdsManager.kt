package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

object UnityAdsManager {
    private const val TAG = "UnityAdsManager"
    const val GAME_ID = "800459262"
    const val BANNER_PLACEMENT = "BP_Banner_Android"
    const val INTERSTITIAL_PLACEMENT = "BP_Interstitial_Android"
    const val REWARDED_PLACEMENT = "BP_Rewarded_Android"

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    @Volatile
    private var isInterstitialReady = false

    @Volatile
    private var isInterstitialLoading = false

    fun init(context: Context) {
        if (UnityAds.isInitialized) {
            _isInitialized.value = true
            preloadInterstitial()
            return
        }
        if (!UnityAds.isSupported) {
            Log.w(TAG, "UnityAds is not supported on this device")
            return
        }
        UnityAds.initialize(
            context.applicationContext,
            GAME_ID,
            false,
            object : IUnityAdsInitializationListener {
                override fun onInitializationComplete() {
                    Log.d(TAG, "UnityAds initialized successfully")
                    _isInitialized.value = true
                    preloadInterstitial()
                }

                override fun onInitializationFailed(
                    error: UnityAds.UnityAdsInitializationError?,
                    message: String?
                ) {
                    Log.e(TAG, "UnityAds init failed: $error - $message")
                }
            }
        )
    }

    fun preloadInterstitial() {
        if (!_isInitialized.value && !UnityAds.isInitialized) return
        if (isInterstitialReady || isInterstitialLoading) return
        isInterstitialLoading = true

        UnityAds.load(
            INTERSTITIAL_PLACEMENT,
            object : IUnityAdsLoadListener {
                override fun onUnityAdsAdLoaded(placementId: String?) {
                    Log.d(TAG, "Interstitial loaded: $placementId")
                    isInterstitialReady = true
                    isInterstitialLoading = false
                }

                override fun onUnityAdsFailedToLoad(
                    placementId: String?,
                    error: UnityAds.UnityAdsLoadError?,
                    message: String?
                ) {
                    Log.w(TAG, "Interstitial load failed: $error - $message")
                    isInterstitialReady = false
                    isInterstitialLoading = false
                }
            }
        )
    }

    fun showInterstitialThen(activity: Activity?, onProceed: () -> Unit) {
        if (activity == null || activity.isFinishing || activity.isDestroyed || !isInterstitialReady) {
            preloadInterstitial()
            onProceed()
            return
        }

        val completed = AtomicBoolean(false)
        fun finishOnce() {
            if (completed.compareAndSet(false, true)) {
                mainHandler.post {
                    onProceed()
                }
                preloadInterstitial()
            }
        }

        isInterstitialReady = false
        UnityAds.show(
            activity,
            INTERSTITIAL_PLACEMENT,
            UnityAdsShowOptions(),
            object : IUnityAdsShowListener {
                override fun onUnityAdsShowFailure(
                    placementId: String?,
                    error: UnityAds.UnityAdsShowError?,
                    message: String?
                ) {
                    Log.w(TAG, "Interstitial show failed: $error - $message")
                    finishOnce()
                }

                override fun onUnityAdsShowStart(placementId: String?) {
                    Log.d(TAG, "Interstitial show start: $placementId")
                }

                override fun onUnityAdsShowClick(placementId: String?) = Unit

                override fun onUnityAdsShowComplete(
                    placementId: String?,
                    state: UnityAds.UnityAdsShowCompletionState?
                ) {
                    Log.d(TAG, "Interstitial show complete: $state")
                    finishOnce()
                }
            }
        )
    }
}

@Composable
fun UnityBannerAd(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val isInitialized by UnityAdsManager.isInitialized.collectAsState()
    var isBannerLoaded by remember { mutableStateOf(false) }
    var retryTrigger by remember { mutableIntStateOf(0) }

    if (activity == null) return

    val bannerView = remember(activity) {
        BannerView(activity, UnityAdsManager.BANNER_PLACEMENT, UnityBannerSize(320, 50)).apply {
            listener = object : BannerView.IListener {
                override fun onBannerLoaded(bannerAdView: BannerView?) {
                    Log.d("UnityBannerAd", "Banner loaded")
                    isBannerLoaded = true
                }

                override fun onBannerFailedToLoad(bannerAdView: BannerView?, errorInfo: BannerErrorInfo?) {
                    Log.w("UnityBannerAd", "Banner failed: ${errorInfo?.errorCode} - ${errorInfo?.errorMessage}")
                    isBannerLoaded = false
                }

                override fun onBannerShown(bannerAdView: BannerView?) = Unit
                override fun onBannerClick(bannerAdView: BannerView?) = Unit
                override fun onBannerLeftApplication(bannerAdView: BannerView?) = Unit
            }
        }
    }

    LaunchedEffect(bannerView, isInitialized, retryTrigger) {
        if (isInitialized || UnityAds.isInitialized) {
            bannerView.load()
        }
    }

    LaunchedEffect(isInitialized, isBannerLoaded) {
        if (isInitialized && !isBannerLoaded) {
            kotlinx.coroutines.delay(15_000L)
            if (!isBannerLoaded) {
                retryTrigger++
            }
        }
    }

    DisposableEffect(bannerView) {
        onDispose {
            bannerView.destroy()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .alpha(if (isBannerLoaded) 1f else 0f)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (isBannerLoaded) {
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(placeable.width, 0) { }
                }
            }
            .testTag("unity_banner_container"),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    (bannerView.parent as? android.view.ViewGroup)?.removeView(bannerView)
                    val density = ctx.resources.displayMetrics.density
                    val widthPx = (320 * density).toInt()
                    val heightPx = (50 * density).toInt()
                    addView(
                        bannerView,
                        FrameLayout.LayoutParams(
                            widthPx,
                            heightPx,
                            Gravity.CENTER
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}