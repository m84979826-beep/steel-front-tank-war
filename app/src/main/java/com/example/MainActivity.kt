package com.example

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.RewardPurpose
import com.example.ads.RewardedAdManager
import com.example.ads.RewardedAdUiState
import com.example.audio.AudioManager
import com.example.data.SettingsManager
import com.example.game.GameDifficulty
import com.example.game.GameEngine
import com.example.game.MatchPhase
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.GameplayScreen
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SteelFrontTheme

enum class AppDestination {
    MENU,
    SETTINGS,
    ABOUT,
    GAMEPLAY
}

class MainActivity : ComponentActivity() {

    private lateinit var settingsManager: SettingsManager
    private lateinit var audioManager: AudioManager
    private lateinit var gameEngine: GameEngine
    private lateinit var rewardedAdManager: RewardedAdManager

    private var currentDestination by mutableStateOf(AppDestination.MENU)
    // Session-only difficulty: always defaults to MEDIUM on cold app launch
    private var selectedDifficulty by mutableStateOf(GameDifficulty.MEDIUM)
    private var showAmmoRefillDialog by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        settingsManager = SettingsManager(this)
        audioManager = AudioManager(this, settingsManager)
        gameEngine = GameEngine(settingsManager, audioManager)
        gameEngine.setDifficulty(selectedDifficulty)
        rewardedAdManager = RewardedAdManager(
            context = this,
            onRewardConfirmed = { purpose ->
                when (purpose) {
                    RewardPurpose.RESPAWN -> {
                        gameEngine.recordRespawnAdReward()
                    }
                    RewardPurpose.EXPLOSIVE_AMMO -> {
                        val added = gameEngine.grantExplosiveAmmoFromAd()
                        if (added) {
                            val newCount = gameEngine.hudState.value.explosiveAmmo
                            Toast.makeText(
                                this,
                                getString(R.string.ammo_added_toast, newCount),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            },
            onAdShowingChanged = { showing ->
                if (showing) {
                    audioManager.pauseAll()
                }
            }
        )
        rewardedAdManager.registerListener()

        applyOrientationAndBars(AppDestination.MENU)

        setContent {
            SteelFrontTheme {
                val settings by settingsManager.settings.collectAsStateWithLifecycle()
                val adUiState by rewardedAdManager.uiState.collectAsStateWithLifecycle()
                AppContent(
                    destination = currentDestination,
                    settings = settings,
                    selectedDifficulty = selectedDifficulty,
                    adUiState = adUiState,
                    showAmmoRefillDialog = showAmmoRefillDialog,
                    engine = gameEngine,
                    onDifficultySelected = { diff ->
                        audioManager.playClick()
                        selectedDifficulty = diff
                        gameEngine.setDifficulty(diff)
                    },
                    onWatchAdRespawn = {
                        audioManager.playClick()
                        rewardedAdManager.requestRewardedAd(RewardPurpose.RESPAWN)
                    },
                    onOpenAmmoRefill = {
                        audioManager.playClick()
                        rewardedAdManager.resetAdUiState()
                        gameEngine.pauseMatch()
                        showAmmoRefillDialog = true
                    },
                    onWatchAdAmmo = {
                        audioManager.playClick()
                        rewardedAdManager.requestRewardedAd(RewardPurpose.EXPLOSIVE_AMMO)
                    },
                    onDismissAmmoRefill = {
                        audioManager.playClick()
                        rewardedAdManager.resetAdUiState()
                        showAmmoRefillDialog = false
                        gameEngine.resumeMatch()
                    },
                    onResetAdState = {
                        rewardedAdManager.resetAdUiState()
                    },
                    onStartGame = {
                        audioManager.playClick()
                        showAmmoRefillDialog = false
                        rewardedAdManager.resetAdUiState()
                        gameEngine.setDifficulty(selectedDifficulty)
                        navigateTo(AppDestination.GAMEPLAY)
                        gameEngine.startNewMatch()
                    },
                    onOpenSettings = {
                        audioManager.playClick()
                        navigateTo(AppDestination.SETTINGS)
                    },
                    onOpenAbout = {
                        audioManager.playClick()
                        navigateTo(AppDestination.ABOUT)
                    },
                    onBackToMenu = {
                        audioManager.playClick()
                        showAmmoRefillDialog = false
                        rewardedAdManager.resetAdUiState()
                        gameEngine.returnToMenu()
                        audioManager.pauseAll()
                        navigateTo(AppDestination.MENU)
                    },
                    onContactDeveloper = {
                        audioManager.playClick()
                        openContactLink()
                    },
                    onSfxChanged = { enabled ->
                        settingsManager.setSfxEnabled(enabled)
                        if (enabled) audioManager.playClick()
                        else audioManager.setEngineActive(false)
                    },
                    onMusicChanged = { enabled ->
                        settingsManager.setMusicEnabled(enabled)
                        audioManager.syncMusicState()
                    },
                    onQualityChanged = { q ->
                        audioManager.playClick()
                        settingsManager.setGraphicsQuality(q)
                    },
                    onSensitivityChanged = { value ->
                        settingsManager.setControlSensitivity(value)
                    },
                    onResetData = {
                        audioManager.playClick()
                        settingsManager.resetAllData()
                        audioManager.syncMusicState()
                        Toast.makeText(
                            this,
                            getString(R.string.reset_done_msg),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onPauseGame = {
                        audioManager.playClick()
                        gameEngine.pauseMatch()
                    },
                    onResumeGame = {
                        audioManager.playClick()
                        gameEngine.resumeMatch()
                    },
                    onRestartGame = {
                        audioManager.playClick()
                        showAmmoRefillDialog = false
                        rewardedAdManager.resetAdUiState()
                        gameEngine.setDifficulty(selectedDifficulty)
                        gameEngine.startNewMatch()
                    }
                )
            }
        }
    }

    private fun navigateTo(destination: AppDestination) {
        currentDestination = destination
        applyOrientationAndBars(destination)
    }

    private fun applyOrientationAndBars(destination: AppDestination) {
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        if (destination == AppDestination.GAMEPLAY) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
        }
    }

    private fun openContactLink() {
        val url = getString(R.string.contact_url)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.contact_open_error), Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.contact_open_error), Toast.LENGTH_LONG).show()
        }
    }

    override fun onPause() {
        super.onPause()
        if (currentDestination == AppDestination.GAMEPLAY && gameEngine.phase == MatchPhase.PLAYING) {
            gameEngine.pauseMatch()
        }
        audioManager.pauseAll()
    }

    override fun onResume() {
        super.onResume()
        applyOrientationAndBars(currentDestination)
        if (currentDestination == AppDestination.GAMEPLAY && gameEngine.phase == MatchPhase.PLAYING) {
            audioManager.syncMusicState()
        }
    }

    override fun onDestroy() {
        rewardedAdManager.unregisterListener()
        audioManager.release()
        super.onDestroy()
    }
}

@Composable
private fun AppContent(
    destination: AppDestination,
    settings: com.example.data.GameSettings,
    selectedDifficulty: GameDifficulty,
    adUiState: RewardedAdUiState,
    showAmmoRefillDialog: Boolean,
    engine: GameEngine,
    onDifficultySelected: (GameDifficulty) -> Unit,
    onWatchAdRespawn: () -> Unit,
    onOpenAmmoRefill: () -> Unit,
    onWatchAdAmmo: () -> Unit,
    onDismissAmmoRefill: () -> Unit,
    onResetAdState: () -> Unit,
    onStartGame: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onBackToMenu: () -> Unit,
    onContactDeveloper: () -> Unit,
    onSfxChanged: (Boolean) -> Unit,
    onMusicChanged: (Boolean) -> Unit,
    onQualityChanged: (com.example.data.GraphicsQuality) -> Unit,
    onSensitivityChanged: (Float) -> Unit,
    onResetData: () -> Unit,
    onPauseGame: () -> Unit,
    onResumeGame: () -> Unit,
    onRestartGame: () -> Unit
) {
    Crossfade(
        targetState = destination,
        animationSpec = tween(durationMillis = 220),
        label = "screen_crossfade"
    ) { screen ->
        when (screen) {
            AppDestination.MENU -> MainMenuScreen(
                settings = settings,
                selectedDifficulty = selectedDifficulty,
                onDifficultySelected = onDifficultySelected,
                onStartGame = onStartGame,
                onOpenSettings = onOpenSettings,
                onOpenAbout = onOpenAbout,
                onContactDeveloper = onContactDeveloper
            )

            AppDestination.SETTINGS -> SettingsScreen(
                settings = settings,
                onBack = onBackToMenu,
                onSfxChanged = onSfxChanged,
                onMusicChanged = onMusicChanged,
                onQualityChanged = onQualityChanged,
                onSensitivityChanged = onSensitivityChanged,
                onResetData = onResetData
            )

            AppDestination.ABOUT -> AboutScreen(
                onBack = onBackToMenu
            )

            AppDestination.GAMEPLAY -> GameplayScreen(
                engine = engine,
                adUiState = adUiState,
                showAmmoRefillDialog = showAmmoRefillDialog,
                onWatchAdRespawn = onWatchAdRespawn,
                onOpenAmmoRefill = onOpenAmmoRefill,
                onWatchAdAmmo = onWatchAdAmmo,
                onDismissAmmoRefill = onDismissAmmoRefill,
                onResetAdState = onResetAdState,
                onPause = onPauseGame,
                onResume = onResumeGame,
                onRestart = onRestartGame,
                onMainMenu = onBackToMenu
            )
        }
    }
}
