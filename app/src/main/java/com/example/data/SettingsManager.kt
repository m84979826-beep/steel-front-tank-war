package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class GraphicsQuality(
    val level: Int,
    val maxParticles: Int,
    val maxTrackMarks: Int,
    val drawShadows: Boolean,
    val drawDecorDetails: Boolean,
    val drawCanopyPass: Boolean,
    val useAntiAlias: Boolean,
    val drawTracers: Boolean,
    val drawFloatingText: Boolean,
    val drawHazardRings: Boolean,
    val drawVignette: Boolean
) {
    LOW(
        level = 0,
        maxParticles = 30,
        maxTrackMarks = 0,
        drawShadows = false,
        drawDecorDetails = false,
        drawCanopyPass = false,
        useAntiAlias = false,
        drawTracers = false,
        drawFloatingText = false,
        drawHazardRings = false,
        drawVignette = false
    ),
    MEDIUM(
        level = 1,
        maxParticles = 95,
        maxTrackMarks = 95,
        drawShadows = true,
        drawDecorDetails = true,
        drawCanopyPass = false,
        useAntiAlias = true,
        drawTracers = true,
        drawFloatingText = true,
        drawHazardRings = true,
        drawVignette = false
    ),
    HIGH(
        level = 2,
        maxParticles = 175,
        maxTrackMarks = 210,
        drawShadows = true,
        drawDecorDetails = true,
        drawCanopyPass = true,
        useAntiAlias = true,
        drawTracers = true,
        drawFloatingText = true,
        drawHazardRings = true,
        drawVignette = true
    );

    companion object {
        fun fromStored(name: String?): GraphicsQuality =
            entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

data class GameSettings(
    val sfxEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.MEDIUM,
    val controlSensitivity: Float = 1.0f,
    val bestScore: Int = 0,
    val bestWave: Int = 1,
    val lastScore: Int = 0
)

/**
 * Lightweight SharedPreferences-backed settings and score store.
 * Strictly offline and local to the device.
 */
class SettingsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private fun readSettings(): GameSettings {
        return GameSettings(
            sfxEnabled = prefs.getBoolean(KEY_SFX, true),
            musicEnabled = prefs.getBoolean(KEY_MUSIC, true),
            graphicsQuality = GraphicsQuality.fromStored(prefs.getString(KEY_QUALITY, null)),
            controlSensitivity = prefs.getFloat(KEY_SENSITIVITY, 1.0f).coerceIn(0.5f, 1.8f),
            bestScore = prefs.getInt(KEY_BEST_SCORE, 0).coerceAtLeast(0),
            bestWave = prefs.getInt(KEY_BEST_WAVE, 1).coerceAtLeast(1),
            lastScore = prefs.getInt(KEY_LAST_SCORE, 0).coerceAtLeast(0)
        )
    }

    fun setSfxEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SFX, enabled).apply()
        _settings.value = _settings.value.copy(sfxEnabled = enabled)
    }

    fun setMusicEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MUSIC, enabled).apply()
        _settings.value = _settings.value.copy(musicEnabled = enabled)
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        prefs.edit().putString(KEY_QUALITY, quality.name).apply()
        _settings.value = _settings.value.copy(graphicsQuality = quality)
    }

    fun setControlSensitivity(value: Float) {
        val clamped = value.coerceIn(0.5f, 1.8f)
        prefs.edit().putFloat(KEY_SENSITIVITY, clamped).apply()
        _settings.value = _settings.value.copy(controlSensitivity = clamped)
    }

    /**
     * Immediately persists live player score changes so closing the app or switching
     * difficulty/graphics never loses earned score progress.
     */
    fun saveLiveScore(score: Int, wave: Int) {
        val safeScore = score.coerceAtLeast(0)
        val safeWave = wave.coerceAtLeast(1)
        val current = _settings.value
        val newBestScore = maxOf(current.bestScore, safeScore)
        val newBestWave = maxOf(current.bestWave, safeWave)
        val shouldUpdateLast = safeScore > 0 && safeScore != current.lastScore
        if (newBestScore != current.bestScore || newBestWave != current.bestWave || shouldUpdateLast) {
            val editor = prefs.edit()
                .putInt(KEY_BEST_SCORE, newBestScore)
                .putInt(KEY_BEST_WAVE, newBestWave)
            if (safeScore > 0) {
                editor.putInt(KEY_LAST_SCORE, safeScore)
            }
            editor.apply()
            _settings.value = current.copy(
                bestScore = newBestScore,
                bestWave = newBestWave,
                lastScore = if (safeScore > 0) safeScore else current.lastScore
            )
        }
    }

    fun recordMatchResult(score: Int, wave: Int): Boolean {
        val safeScore = score.coerceAtLeast(0)
        val safeWave = wave.coerceAtLeast(1)
        val current = _settings.value
        val newBestScore = maxOf(current.bestScore, safeScore)
        val newBestWave = maxOf(current.bestWave, safeWave)
        val isNewRecord = safeScore > current.bestScore && safeScore > 0
        val newLastScore = if (safeScore > 0) safeScore else current.lastScore
        if (newBestScore != current.bestScore || newBestWave != current.bestWave || newLastScore != current.lastScore) {
            prefs.edit()
                .putInt(KEY_BEST_SCORE, newBestScore)
                .putInt(KEY_BEST_WAVE, newBestWave)
                .putInt(KEY_LAST_SCORE, newLastScore)
                .apply()
            _settings.value = current.copy(
                bestScore = newBestScore,
                bestWave = newBestWave,
                lastScore = newLastScore
            )
        }
        return isNewRecord
    }

    fun resetAllData() {
        prefs.edit().clear().apply()
        _settings.value = GameSettings()
    }

    companion object {
        private const val PREFS_NAME = "steel_front_prefs"
        private const val KEY_SFX = "sfx_enabled"
        private const val KEY_MUSIC = "music_enabled"
        private const val KEY_QUALITY = "graphics_quality"
        private const val KEY_SENSITIVITY = "control_sensitivity"
        private const val KEY_BEST_SCORE = "best_score"
        private const val KEY_BEST_WAVE = "best_wave"
        private const val KEY_LAST_SCORE = "last_score"
    }
}
