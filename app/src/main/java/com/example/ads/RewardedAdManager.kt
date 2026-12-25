package com.example.ads

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.adivery.sdk.Adivery
import com.adivery.sdk.AdiveryListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class RewardedAdUiState {
    data object Idle : RewardedAdUiState()
    data object Loading : RewardedAdUiState()
    data object Showing : RewardedAdUiState()
    data class Error(val message: String) : RewardedAdUiState()
}

/**
 * Manages Adivery full-screen rewarded advertisements for player respawn.
 * Uses only official Adivery SDK callbacks; never grants free rewards or timer-based rewards.
 */
class RewardedAdManager(
    context: Context,
    private val onRewardConfirmed: () -> Unit,
    private val onAdShowingChanged: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _uiState = MutableStateFlow<RewardedAdUiState>(RewardedAdUiState.Idle)
    val uiState: StateFlow<RewardedAdUiState> = _uiState.asStateFlow()

    @Volatile private var listenerRegistered = false
    @Volatile private var awaitingAdToShow = false
    @Volatile private var activeAdShown = false
    @Volatile private var rewardDeliveredForCurrentSession = false
    @Volatile private var sessionToken = 0L

    private val loadTimeoutRunnable = Runnable {
        if (awaitingAdToShow && !activeAdShown) {
            awaitingAdToShow = false
            _uiState.value = RewardedAdUiState.Error(
                "Ad is currently unavailable. Please check your connection and try again."
            )
        }
    }

    private val adListener = object : AdiveryListener() {
        override fun onRewardedAdLoaded(placementId: String) {
            if (placementId != REWARDED_PLACEMENT_ID) return
            mainHandler.post {
                if (awaitingAdToShow && !activeAdShown) {
                    mainHandler.removeCallbacks(loadTimeoutRunnable)
                    showPreparedAd()
                }
            }
        }

        override fun onRewardedAdShown(placementId: String) {
            if (placementId != REWARDED_PLACEMENT_ID) return
            mainHandler.post {
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                awaitingAdToShow = false
                activeAdShown = true
                _uiState.value = RewardedAdUiState.Showing
                onAdShowingChanged(true)
            }
        }

        override fun onRewardedAdClosed(placementId: String, isRewarded: Boolean) {
            if (placementId != REWARDED_PLACEMENT_ID) return
            mainHandler.post {
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                awaitingAdToShow = false
                val wasShowing = activeAdShown
                activeAdShown = false
                onAdShowingChanged(false)

                if (isRewarded && !rewardDeliveredForCurrentSession) {
                    rewardDeliveredForCurrentSession = true
                    _uiState.value = RewardedAdUiState.Idle
                    onRewardConfirmed()
                } else if (!rewardDeliveredForCurrentSession) {
                    val message = if (wasShowing) {
                        "Ad was closed before completion. Watch the full ad to respawn."
                    } else {
                        "Unable to display the ad right now. Please try again."
                    }
                    _uiState.value = RewardedAdUiState.Error(message)
                }
            }
        }

        override fun log(placementId: String, message: String) {
            if (placementId != REWARDED_PLACEMENT_ID && placementId.isNotEmpty()) return
            val lower = message.lowercase()
            val isFailure = lower.contains("error") ||
                lower.contains("fail") ||
                lower.contains("no ad") ||
                lower.contains("unable") ||
                lower.contains("timeout") ||
                lower.contains("network")
            if (isFailure) {
                mainHandler.post {
                    if (awaitingAdToShow && !activeAdShown) {
                        mainHandler.removeCallbacks(loadTimeoutRunnable)
                        awaitingAdToShow = false
                        _uiState.value = RewardedAdUiState.Error(
                            "Ad failed to load. Please check your connection and retry."
                        )
                    }
                }
            }
        }
    }

    fun registerListener() {
        if (listenerRegistered) return
        try {
            Adivery.addPlacementListener(REWARDED_PLACEMENT_ID, adListener)
            listenerRegistered = true
        } catch (_: Throwable) {
            listenerRegistered = false
        }
    }

    fun unregisterListener() {
        mainHandler.removeCallbacks(loadTimeoutRunnable)
        awaitingAdToShow = false
        activeAdShown = false
        if (!listenerRegistered) return
        try {
            Adivery.removePlacementListener(REWARDED_PLACEMENT_ID)
        } catch (_: Throwable) {
        }
        listenerRegistered = false
    }

    /**
     * Resets per-death ad state so the player can watch a brand-new rewarded ad
     * on every respawn without duplicate callbacks carrying over.
     */
    fun resetForRespawnPrompt() {
        mainHandler.removeCallbacks(loadTimeoutRunnable)
        sessionToken++
        awaitingAdToShow = false
        activeAdShown = false
        rewardDeliveredForCurrentSession = false
        _uiState.value = RewardedAdUiState.Idle
    }

    /**
     * Called strictly when the player taps "Watch Ad & Respawn" or "Retry".
     */
    fun requestRewardedRespawnAd() {
        if (activeAdShown || awaitingAdToShow) return
        registerListener()
        sessionToken++
        val currentSession = sessionToken
        rewardDeliveredForCurrentSession = false
        awaitingAdToShow = true
        _uiState.value = RewardedAdUiState.Loading

        try {
            if (Adivery.isLoaded(REWARDED_PLACEMENT_ID)) {
                showPreparedAd()
            } else {
                Adivery.prepareRewardedAd(appContext, REWARDED_PLACEMENT_ID)
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                mainHandler.postDelayed(loadTimeoutRunnable, LOAD_TIMEOUT_MS)
            }
        } catch (_: Throwable) {
            if (sessionToken == currentSession) {
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                awaitingAdToShow = false
                _uiState.value = RewardedAdUiState.Error(
                    "Unable to request an ad right now. Please try again."
                )
            }
        }
    }

    private fun showPreparedAd() {
        try {
            if (Adivery.isLoaded(REWARDED_PLACEMENT_ID)) {
                Adivery.showAd(REWARDED_PLACEMENT_ID)
                // If showAd doesn't transition to onRewardedAdShown promptly, fail gracefully
                mainHandler.postDelayed({
                    if (awaitingAdToShow && !activeAdShown) {
                        awaitingAdToShow = false
                        _uiState.value = RewardedAdUiState.Error(
                            "Ad could not be displayed. Please retry."
                        )
                    }
                }, 4_000L)
            } else {
                Adivery.prepareRewardedAd(appContext, REWARDED_PLACEMENT_ID)
                mainHandler.postDelayed(loadTimeoutRunnable, LOAD_TIMEOUT_MS)
            }
        } catch (_: Throwable) {
            awaitingAdToShow = false
            _uiState.value = RewardedAdUiState.Error(
                "Ad could not be displayed. Please retry."
            )
        }
    }

    companion object {
        const val APP_KEY = "281d17fa-b39c-44aa-bb9c-5c0c8071471a"
        const val REWARDED_PLACEMENT_ID = "5560b9d9-7aaf-4515-9943-9d7be01d31ad"
        private const val LOAD_TIMEOUT_MS = 18_000L

        @Volatile
        private var initialized = false

        fun initialize(application: Application) {
            if (initialized) return
            try {
                Adivery.configure(application, APP_KEY)
                initialized = true
            } catch (_: Throwable) {
                // Keep app running safely if SDK initialization fails offline
            }
        }
    }
}
