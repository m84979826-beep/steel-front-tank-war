package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioManager
import com.example.data.GraphicsQuality
import com.example.data.SettingsManager
import com.example.game.GameConfig
import com.example.game.GameDifficulty
import com.example.game.GameEngine
import com.example.game.MatchPhase
import com.example.game.TankRole
import com.example.game.Team
import com.example.game.WaveManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SteelFrontFeatureTest {

    @Test
    fun `difficulty table enforces exact enemy HP and respawn ad requirements`() {
        assertEquals(75f, GameDifficulty.EASY.enemyHp, 0.001f)
        assertEquals(4, GameDifficulty.EASY.respawnAdsRequired)

        assertEquals(100f, GameDifficulty.MEDIUM.enemyHp, 0.001f)
        assertEquals(3, GameDifficulty.MEDIUM.respawnAdsRequired)

        assertEquals(150f, GameDifficulty.HARD.enemyHp, 0.001f)
        assertEquals(2, GameDifficulty.HARD.respawnAdsRequired)

        assertEquals(200f, GameDifficulty.VERY_HARD.enemyHp, 0.001f)
        assertEquals(1, GameDifficulty.VERY_HARD.respawnAdsRequired)
    }

    @Test
    fun `wave manager applies selected difficulty HP to all enemies and reinforcements`() {
        val wm = WaveManager()
        for (diff in GameDifficulty.entries) {
            wm.reset()
            val wave = wm.buildInitialWaveEnemies(diff.enemyHp)
            assertEquals(GameConfig.INITIAL_ENEMY_WAVE_COUNT, wave.size)
            wave.forEach { enemy ->
                assertEquals(diff.enemyHp, enemy.maxHp, 0.001f)
                assertEquals(diff.enemyHp, enemy.hp, 0.001f)
            }
            val reinforcement = wm.spawnReinforcement(0, diff.enemyHp)
            assertEquals(diff.enemyHp, reinforcement.maxHp, 0.001f)
            assertEquals(diff.enemyHp, reinforcement.hp, 0.001f)
        }
    }

    @Test
    fun `player HP is always 300 and allies always 100 across all difficulties`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsManager(ctx)
        val audio = AudioManager(ctx, settings)
        val engine = GameEngine(settings, audio)

        // Default cold-start difficulty must be Medium
        assertEquals(GameDifficulty.MEDIUM, engine.currentDifficulty)

        for (diff in GameDifficulty.entries) {
            engine.setDifficulty(diff)
            engine.startNewMatch()

            assertEquals(300f, engine.playerTank.maxHp, 0.001f)
            assertEquals(300f, engine.playerTank.hp, 0.001f)

            val allies = engine.tanks.filter { it.team == Team.BLUE && it.role != TankRole.PLAYER }
            assertEquals(3, allies.size)
            allies.forEach { ally ->
                assertEquals(100f, ally.maxHp, 0.001f)
                assertEquals(100f, ally.hp, 0.001f)
            }

            val enemies = engine.tanks.filter { it.team == Team.RED }
            assertEquals(5, enemies.size)
            enemies.forEach { enemy ->
                assertEquals(diff.enemyHp, enemy.maxHp, 0.001f)
            }
        }
        audio.release()
    }

    @Test
    fun `multi-ad respawn requires exact ad count per difficulty and restores 300 HP`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsManager(ctx)
        val audio = AudioManager(ctx, settings)
        val engine = GameEngine(settings, audio)

        for (diff in GameDifficulty.entries) {
            engine.setDifficulty(diff)
            engine.startNewMatch()

            // Force player destruction via reflection-free engine state: simulate direct lethal hit
            val phaseField = GameEngine::class.java.getDeclaredField("phase")
            phaseField.isAccessible = true
            phaseField.set(engine, MatchPhase.PLAYER_DESTROYED)
            engine.playerTank.hp = 0f
            engine.playerTank.alive = false

            val adsField = GameEngine::class.java.getDeclaredField("respawnAdsCompleted")
            adsField.isAccessible = true
            adsField.set(engine, 0)

            for (i in 1 until diff.respawnAdsRequired) {
                val respawnedEarly = engine.recordRespawnAdReward()
                assertFalse("Should not respawn before ${diff.respawnAdsRequired} ads on $diff", respawnedEarly)
                assertEquals(MatchPhase.PLAYER_DESTROYED, engine.phase)
                assertEquals(i, engine.hudState.value.respawnAdsCompleted)
            }

            val respawnedFinal = engine.recordRespawnAdReward()
            assertTrue("Should respawn on final ad for $diff", respawnedFinal)
            assertEquals(MatchPhase.PLAYING, engine.phase)
            assertTrue(engine.playerTank.alive)
            assertEquals(300f, engine.playerTank.hp, 0.001f)
            assertEquals(300f, engine.playerTank.maxHp, 0.001f)
        }
        audio.release()
    }

    @Test
    fun `explosive weapon respects max 3 ammo, exact 50 damage, and +1 ad refill`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsManager(ctx)
        val audio = AudioManager(ctx, settings)
        val engine = GameEngine(settings, audio)
        engine.startNewMatch()

        assertEquals(3, engine.hudState.value.explosiveAmmo)
        assertEquals(3, engine.hudState.value.explosiveMaxAmmo)
        assertEquals(50f, GameConfig.PLAYER_EXPLOSIVE_DAMAGE, 0.001f)
        assertEquals(38f, GameConfig.PLAYER_DAMAGE, 0.001f)

        // Cannot exceed 3 when already full
        assertFalse(engine.grantExplosiveAmmoFromAd())
        assertEquals(3, engine.hudState.value.explosiveAmmo)

        // Fire all 3 shots (clearing short cooldown between shots)
        for (expectedLeft in listOf(2, 1, 0)) {
            val cdField = GameEngine::class.java.getDeclaredField("explosiveCooldownTimer")
            cdField.isAccessible = true
            cdField.set(engine, 0f)
            assertTrue(engine.fireExplosiveShot())
            assertEquals(expectedLeft, engine.hudState.value.explosiveAmmo)
        }

        val spawnedExplosives = engine.projectiles.filter { it.active && it.isExplosive }
        assertEquals(3, spawnedExplosives.size)
        spawnedExplosives.forEach { proj ->
            assertEquals(Team.BLUE, proj.team)
            assertEquals(engine.playerTank.id, proj.ownerId)
            assertEquals(50f, proj.damage, 0.001f)
        }

        // Cannot fire at 0 ammo
        assertFalse(engine.fireExplosiveShot())
        assertEquals(0, engine.hudState.value.explosiveAmmo)

        // 1 ad = +1 shot, 2 ads = +2 shots, 3 ads = +3 shots (capped at 3)
        assertTrue(engine.grantExplosiveAmmoFromAd())
        assertEquals(1, engine.hudState.value.explosiveAmmo)
        assertTrue(engine.grantExplosiveAmmoFromAd())
        assertEquals(2, engine.hudState.value.explosiveAmmo)
        assertTrue(engine.grantExplosiveAmmoFromAd())
        assertEquals(3, engine.hudState.value.explosiveAmmo)
        assertFalse(engine.grantExplosiveAmmoFromAd())
        assertEquals(3, engine.hudState.value.explosiveAmmo)
        audio.release()
    }

    @Test
    fun `graphics quality settings persist and differ in real rendering flags`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsManager(ctx)

        assertFalse(GraphicsQuality.LOW.useAntiAlias)
        assertFalse(GraphicsQuality.LOW.drawShadows)
        assertEquals(0, GraphicsQuality.LOW.maxTrackMarks)
        assertFalse(GraphicsQuality.LOW.drawTracers)

        assertTrue(GraphicsQuality.MEDIUM.useAntiAlias)
        assertTrue(GraphicsQuality.MEDIUM.drawShadows)
        assertTrue(GraphicsQuality.MEDIUM.maxTrackMarks > 0)
        assertFalse(GraphicsQuality.MEDIUM.drawCanopyPass)
        assertFalse(GraphicsQuality.MEDIUM.drawVignette)

        assertTrue(GraphicsQuality.HIGH.useAntiAlias)
        assertTrue(GraphicsQuality.HIGH.drawCanopyPass)
        assertTrue(GraphicsQuality.HIGH.drawVignette)
        assertTrue(GraphicsQuality.HIGH.maxParticles > GraphicsQuality.MEDIUM.maxParticles)
        assertTrue(GraphicsQuality.HIGH.maxTrackMarks > GraphicsQuality.MEDIUM.maxTrackMarks)

        settings.setGraphicsQuality(GraphicsQuality.HIGH)
        val reloaded = SettingsManager(ctx)
        assertEquals(GraphicsQuality.HIGH, reloaded.settings.value.graphicsQuality)
    }

    @Test
    fun `score persists across relaunch and is not cleared by graphics or difficulty changes`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsManager(ctx)
        settings.resetAllData()

        settings.saveLiveScore(score = 650, wave = 2)
        settings.setGraphicsQuality(GraphicsQuality.LOW)

        val audio = AudioManager(ctx, settings)
        val engine = GameEngine(settings, audio)
        engine.setDifficulty(GameDifficulty.VERY_HARD)
        engine.setDifficulty(GameDifficulty.EASY)

        val relaunched = SettingsManager(ctx)
        assertEquals(650, relaunched.settings.value.bestScore)
        assertEquals(650, relaunched.settings.value.lastScore)
        assertEquals(2, relaunched.settings.value.bestWave)
        assertEquals(GraphicsQuality.LOW, relaunched.settings.value.graphicsQuality)
        audio.release()
    }
}
