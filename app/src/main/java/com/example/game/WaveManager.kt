package com.example.game

import kotlin.math.PI

/**
 * Manages progressive enemy waves while capping active enemy count for smooth
 * performance on low-end Android hardware.
 * Wave 1 strictly starts with exactly 5 red enemy tanks.
 */
class WaveManager {
    var currentWave: Int = 1
        private set

    var bannerText: String = "WAVE 1"
        private set
    var bannerTimer: Float = 0f
        private set

    private var waveKills: Int = 0
    private var waveKillTarget: Int = 5
    private var nextId: Int = 100

    fun reset() {
        currentWave = 1
        waveKills = 0
        waveKillTarget = 5
        nextId = 100
        showBanner("WAVE 1")
    }

    fun showBanner(text: String) {
        bannerText = text
        bannerTimer = 2.6f
    }

    fun updateBanner(dt: Float) {
        if (bannerTimer > 0f) {
            bannerTimer = (bannerTimer - dt).coerceAtLeast(0f)
        }
    }

    val bannerAlpha: Float
        get() = when {
            bannerTimer <= 0f -> 0f
            bannerTimer > 2.2f -> ((2.6f - bannerTimer) / 0.4f).coerceIn(0f, 1f)
            bannerTimer < 0.6f -> (bannerTimer / 0.6f).coerceIn(0f, 1f)
            else -> 1f
        }

    fun buildInitialWaveEnemies(enemyHp: Float): List<Tank> {
        val list = mutableListOf<Tank>()
        val spawnPoints = listOf(
            Pair(GameConfig.RED_BASE_X - 230f, GameConfig.RED_BASE_Y - 290f),
            Pair(GameConfig.RED_BASE_X - 260f, GameConfig.RED_BASE_Y - 135f),
            Pair(GameConfig.RED_BASE_X - 290f, GameConfig.RED_BASE_Y),
            Pair(GameConfig.RED_BASE_X - 260f, GameConfig.RED_BASE_Y + 135f),
            Pair(GameConfig.RED_BASE_X - 230f, GameConfig.RED_BASE_Y + 290f)
        )
        val roles = listOf(
            TankRole.ENEMY_SCOUT,
            TankRole.ENEMY_STANDARD,
            TankRole.ENEMY_HEAVY,
            TankRole.ENEMY_STANDARD,
            TankRole.ENEMY_HUNTER
        )
        for (i in 0 until GameConfig.INITIAL_ENEMY_WAVE_COUNT) {
            val (sx, sy) = spawnPoints[i]
            list += createEnemyTank(roles[i], sx, sy, wave = 1, enemyHp = enemyHp)
        }
        return list
    }

    /**
     * Records an enemy kill. Returns true when a new wave has been triggered.
     */
    fun onEnemyDestroyed(): Boolean {
        waveKills++
        if (waveKills >= waveKillTarget) {
            currentWave++
            waveKills = 0
            waveKillTarget = 5 + (currentWave - 1) * 2
            showBanner("WAVE $currentWave")
            return true
        }
        return false
    }

    fun desiredActiveEnemyCount(): Int {
        return (GameConfig.INITIAL_ENEMY_WAVE_COUNT + (currentWave - 1))
            .coerceAtMost(GameConfig.MAX_ACTIVE_ENEMIES)
    }

    fun spawnReinforcement(slotIndex: Int, enemyHp: Float): Tank {
        val yOffset = ((slotIndex % 5) - 2) * 140f
        val sx = GameConfig.RED_BASE_X - 230f - (slotIndex % 2) * 45f
        val sy = (GameConfig.RED_BASE_Y + yOffset).coerceIn(180f, GameConfig.WORLD_HEIGHT - 180f)
        val role = pickRoleForWave(currentWave, slotIndex)
        return createEnemyTank(role, sx, sy, currentWave, enemyHp)
    }

    private fun pickRoleForWave(wave: Int, slot: Int): TankRole {
        return when {
            wave <= 1 -> when (slot % 5) {
                0 -> TankRole.ENEMY_SCOUT
                2 -> TankRole.ENEMY_HEAVY
                4 -> TankRole.ENEMY_HUNTER
                else -> TankRole.ENEMY_STANDARD
            }
            wave == 2 -> when (slot % 4) {
                0 -> TankRole.ENEMY_SCOUT
                1 -> TankRole.ENEMY_STANDARD
                2 -> TankRole.ENEMY_HEAVY
                else -> TankRole.ENEMY_HUNTER
            }
            else -> when (slot % 5) {
                0 -> TankRole.ENEMY_STANDARD
                1, 3 -> TankRole.ENEMY_HEAVY
                2 -> TankRole.ENEMY_HUNTER
                else -> TankRole.ENEMY_SCOUT
            }
        }
    }

    private fun createEnemyTank(role: TankRole, x: Float, y: Float, wave: Int, enemyHp: Float): Tank {
        val dmgScale = 1f + (wave - 1) * 0.05f
        val angle = PI.toFloat() // Facing west toward Blue territory

        val maxHp: Float = enemyHp
        val speed: Float
        val turnRate: Float
        val fireCooldown: Float
        val projSpeed: Float
        val damage: Float
        val detect: Float
        val attack: Float
        val radius: Float

        when (role) {
            TankRole.ENEMY_SCOUT -> {
                speed = 152f; turnRate = 3.1f
                fireCooldown = 1.05f; projSpeed = 480f; damage = 14f * dmgScale
                detect = 520f; attack = 360f; radius = 21f
            }
            TankRole.ENEMY_HEAVY -> {
                speed = 96f; turnRate = 1.9f
                fireCooldown = 1.75f; projSpeed = 430f; damage = 28f * dmgScale
                detect = 560f; attack = 430f; radius = 28f
            }
            TankRole.ENEMY_HUNTER -> {
                speed = 136f; turnRate = 2.7f
                fireCooldown = 1.15f; projSpeed = 510f; damage = 20f * dmgScale
                detect = 780f; attack = 420f; radius = 24f
            }
            else -> {
                speed = 120f; turnRate = 2.3f
                fireCooldown = 1.35f; projSpeed = 460f; damage = 18f * dmgScale
                detect = 560f; attack = 390f; radius = 24f
            }
        }

        return Tank(
            id = nextId++,
            team = Team.RED,
            role = role,
            x = x,
            y = y,
            hullAngle = angle,
            turretAngle = angle,
            radius = radius,
            hp = maxHp,
            maxHp = maxHp,
            speed = speed,
            reverseSpeed = speed * 0.65f,
            turnRate = turnRate,
            fireCooldown = fireCooldown,
            fireTimer = 0.6f + (nextId % 4) * 0.25f,
            projectileSpeed = projSpeed,
            damage = damage,
            detectionRange = detect,
            attackRange = attack,
            aiStrafeSign = if (nextId % 2 == 0) 1f else -1f
        )
    }

    fun scoreForRole(role: TankRole): Int = when (role) {
        TankRole.ENEMY_SCOUT -> GameConfig.SCORE_ENEMY_SCOUT
        TankRole.ENEMY_STANDARD -> GameConfig.SCORE_ENEMY_STANDARD
        TankRole.ENEMY_HEAVY -> GameConfig.SCORE_ENEMY_HEAVY
        TankRole.ENEMY_HUNTER -> GameConfig.SCORE_ENEMY_HUNTER
        else -> 100
    }
}
