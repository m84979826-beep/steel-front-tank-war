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

enum class RewardPurpose {
    RESPAWN,
    EXPLOSIVE_AMMO
}

sealed class RewardedAdUiState {
    data object Idle : RewardedAdUiState()
    data class Loading(val purpose: RewardPurpose) : RewardedAdUiState()
    data class Showing(val purpose: RewardPurpose) : RewardedAdUiState()
    data class Error(val purpose: RewardPurpose, val message: String) : RewardedAdUiState()
}

/**
 * Manages Adivery full-screen rewarded advertisements for both respawn and
 * player-exclusive explosive ammo refills.
 *
 * Uses only official Adivery SDK callbacks; never grants free, partial, or timer-based
 * rewards. Never launches external intents or blocks legitimate user ad clicks.
 */
class RewardedAdManager(
    context: Context,
    private val onRewardConfirmed: (RewardPurpose) -> Unit,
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
    @Volatile private var activePurpose: RewardPurpose? = null
    @Volatile private var showAttemptToken = -1L

    private val loadTimeoutRunnable = Runnable {
        if (awaitingAdToShow && !activeAdShown) {
            val purpose = activePurpose ?: RewardPurpose.RESPAWN
            awaitingAdToShow = false
            activePurpose = null
            _uiState.value = RewardedAdUiState.Error(
                purpose = purpose,
                message = "Ad is currently unavailable. Please check your connection and try again."
            )
        }
    }

    private val adListener = object : AdiveryListener() {
        override fun onRewardedAdLoaded(placementId: String) {
            if (placementId != REWARDED_PLACEMENT_ID) return
            val capturedToken = sessionToken
            mainHandler.post {
                // Only display when the user explicitly tapped to watch an ad in this active session.
                // Never auto-show on stale/background load events.
                if (sessionToken == capturedToken && awaitingAdToShow && !activeAdShown && showAttemptToken != capturedToken) {
                    mainHandler.removeCallbacks(loadTimeoutRunnable)
                    showPreparedAd(capturedToken)
                }
            }
        }

        override fun onRewardedAdShown(placementId: String) {
            if (placementId != REWARDED_PLACEMENT_ID) return
            val capturedToken = sessionToken
            mainHandler.post {
                if (sessionToken != capturedToken) return@post
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                awaitingAdToShow = false
                activeAdShown = true
                val purpose = activePurpose ?: RewardPurpose.RESPAWN
                _uiState.value = RewardedAdUiState.Showing(purpose)
                onAdShowingChanged(true)
            }
        }

        override fun onRewardedAdClicked(placementId: String) {
            // Do not block or intercept legitimate user ad call-to-action clicks.
        }

        override fun onRewardedAdClosed(placementId: String, isRewarded: Boolean) {
            if (placementId != REWARDED_PLACEMENT_ID) return
            val capturedToken = sessionToken
            mainHandler.post {
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                if (sessionToken != capturedToken && !activeAdShown) return@post

                awaitingAdToShow = false
                val wasShowing = activeAdShown
                activeAdShown = false
                val purpose = activePurpose
                activePurpose = null
                onAdShowingChanged(false)

                if (purpose == null) {
                    _uiState.value = RewardedAdUiState.Idle
                    return@post
                }

                if (isRewarded && !rewardDeliveredForCurrentSession) {
                    rewardDeliveredForCurrentSession = true
                    _uiState.value = RewardedAdUiState.Idle
                    onRewardConfirmed(purpose)
                } else if (!rewardDeliveredForCurrentSession) {
                    val message = if (wasShowing) {
                        if (purpose == RewardPurpose.RESPAWN) {
                            "Ad was closed before completion. Watch the full ad to count toward respawn."
                        } else {
                            "Ad was closed before completion. Watch the full ad to receive +1 explosive shot."
                        }
                    } else {
                        "Unable to display the ad right now. Please try again."
                    }
                    _uiState.value = RewardedAdUiState.Error(purpose, message)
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
                val capturedToken = sessionToken
                mainHandler.post {
                    if (sessionToken == capturedToken && awaitingAdToShow && !activeAdShown) {
                        mainHandler.removeCallbacks(loadTimeoutRunnable)
                        val purpose = activePurpose ?: RewardPurpose.RESPAWN
                        awaitingAdToShow = false
                        activePurpose = null
                        _uiState.value = RewardedAdUiState.Error(
                            purpose = purpose,
                            message = "Ad failed to load. Please check your connection and retry."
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
        sessionToken++
        awaitingAdToShow = false
        activeAdShown = false
        activePurpose = null
        showAttemptToken = -1L
        if (!listenerRegistered) return
        try {
            Adivery.removePlacementListener(REWARDED_PLACEMENT_ID)
        } catch (_: Throwable) {
        }
        listenerRegistered = false
    }

    /**
     * Resets transient ad UI state so the next user tap starts cleanly without
     * wiping completed multi-ad respawn counts (which are owned by GameEngine).
     */
    fun resetAdUiState() {
        mainHandler.removeCallbacks(loadTimeoutRunnable)
        sessionToken++
        awaitingAdToShow = false
        activeAdShown = false
        activePurpose = null
        showAttemptToken = -1L
        rewardDeliveredForCurrentSession = false
        _uiState.value = RewardedAdUiState.Idle
    }

    /**
     * Requests and displays one rewarded advertisement strictly in response to a user tap.
     */
    fun requestRewardedAd(purpose: RewardPurpose) {
        if (activeAdShown || awaitingAdToShow) return
        registerListener()
        sessionToken++
        val currentSession = sessionToken
        showAttemptToken = -1L
        rewardDeliveredForCurrentSession = false
        activePurpose = purpose
        awaitingAdToShow = true
        _uiState.value = RewardedAdUiState.Loading(purpose)

        try {
            if (Adivery.isLoaded(REWARDED_PLACEMENT_ID)) {
                showPreparedAd(currentSession)
            } else {
                Adivery.prepareRewardedAd(appContext, REWARDED_PLACEMENT_ID)
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                mainHandler.postDelayed(loadTimeoutRunnable, LOAD_TIMEOUT_MS)
            }
        } catch (_: Throwable) {
            if (sessionToken == currentSession) {
                mainHandler.removeCallbacks(loadTimeoutRunnable)
                awaitingAdToShow = false
                activePurpose = null
                _uiState.value = RewardedAdUiState.Error(
                    purpose = purpose,
                    message = "Unable to request an ad right now. Please try again."
                )
            }
        }
    }

    private fun showPreparedAd(currentSession: Long) {
        if (sessionToken != currentSession || !awaitingAdToShow || activeAdShown) return
        val purpose = activePurpose ?: RewardPurpose.RESPAWN
        try {
            if (Adivery.isLoaded(REWARDED_PLACEMENT_ID)) {
                showAttemptToken = currentSession
                Adivery.showAd(REWARDED_PLACEMENT_ID)
                mainHandler.postDelayed({
                    if (sessionToken == currentSession && awaitingAdToShow && !activeAdShown) {
                        awaitingAdToShow = false
                        activePurpose = null
                        _uiState.value = RewardedAdUiState.Error(
                            purpose = purpose,
                            message = "Ad could not be displayed. Please retry."
                        )
                    }
                }, 4_000L)
            } else {
                Adivery.prepareRewardedAd(appContext, REWARDED_PLACEMENT_ID)
                mainHandler.postDelayed(loadTimeoutRunnable, LOAD_TIMEOUT_MS)
            }
        } catch (_: Throwable) {
            if (sessionToken == currentSession) {
                awaitingAdToShow = false
                activePurpose = null
                _uiState.value = RewardedAdUiState.Error(
                    purpose = purpose,
                    message = "Ad could not be displayed. Please retry."
                )
            }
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
