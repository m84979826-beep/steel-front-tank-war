package com.example.game

import android.graphics.Color
import com.example.audio.AudioManager
import com.example.data.GraphicsQuality
import com.example.data.SettingsManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Core simulation engine for Steel Front: Tank War.
 * Owns game entities, object pools, fixed-step simulation, combat resolution,
 * win/loss rules, and throttled HUD updates.
 */
class GameEngine(
    private val settingsManager: SettingsManager,
    private val audioManager: AudioManager
) {
    val battlefield: BattlefieldData = BattlefieldGenerator.generate()
    val camera: CameraController = CameraController()
    val waveManager: WaveManager = WaveManager()

    @Volatile
    var phase: MatchPhase = MatchPhase.MENU
        private set

    @Volatile
    var playerInput: PlayerInput = PlayerInput()

    // World entities (synchronized lightly via state lock for thread-safe rendering)
    val stateLock = Any()

    val tanks = mutableListOf<Tank>()
    lateinit var playerTank: Tank
        private set
    lateinit var blueBase: BaseStructure
        private set
    lateinit var redBase: BaseStructure
        private set

    val projectiles = Array(GameConfig.MAX_PROJECTILES) { Projectile() }
    val particles = Array(180) { Particle() }
    val trackMarks = Array(220) { TrackMark() }
    val floatingTexts = Array(28) { FloatingText() }

    private var trackCursor = 0
    private var particleCursor = 0
    private var textCursor = 0
    private var projectileCursor = 0

    private var score: Int = 0
    private var matchTimeSeconds: Float = 0f
    private var hudEmitTimer: Float = 0f
    private var reinforcementTimer: Float = 0f
    private var reinforcementSlot: Int = 0
    private var isNewRecord: Boolean = false
    private val rng = Random(991)

    // Session-only difficulty (always starts on MEDIUM at cold launch; never resets saved score)
    var currentDifficulty: GameDifficulty = GameDifficulty.MEDIUM
        private set

    // Multi-ad respawn progress for current death
    private var respawnAdsCompleted: Int = 0

    // Player-exclusive special explosive ammunition (max 3 shots)
    private var explosiveAmmo: Int = GameConfig.PLAYER_EXPLOSIVE_MAX_AMMO
    private var explosiveCooldownTimer: Float = 0f

    private val _hudState = MutableStateFlow(HudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    val quality: GraphicsQuality
        get() = settingsManager.settings.value.graphicsQuality

    init {
        resetWorldEntities()
    }

    fun setDifficulty(difficulty: GameDifficulty) {
        synchronized(stateLock) {
            currentDifficulty = difficulty
            emitHudSnapshot()
        }
    }

    fun startNewMatch() {
        synchronized(stateLock) {
            resetWorldEntities()
            phase = MatchPhase.PLAYING
            audioManager.playMusicIfEnabled()
            emitHudSnapshot()
        }
    }

    fun pauseMatch() {
        synchronized(stateLock) {
            if (phase == MatchPhase.PLAYING) {
                phase = MatchPhase.PAUSED
                playerInput = PlayerInput()
                audioManager.setEngineActive(false)
                if (score > 0) {
                    settingsManager.saveLiveScore(score, waveManager.currentWave)
                }
                emitHudSnapshot()
            }
        }
    }

    fun resumeMatch() {
        synchronized(stateLock) {
            if (phase == MatchPhase.PAUSED) {
                phase = MatchPhase.PLAYING
                emitHudSnapshot()
            }
        }
    }

    fun returnToMenu() {
        synchronized(stateLock) {
            if (score > 0) {
                settingsManager.saveLiveScore(score, waveManager.currentWave)
            }
            phase = MatchPhase.MENU
            playerInput = PlayerInput()
            audioManager.setEngineActive(false)
            emitHudSnapshot()
        }
    }

    /**
     * Records one verified Adivery rewarded ad completion during the respawn screen.
     * Respawns the player with exactly 300 HP ONLY once the required count for the
     * active difficulty (Easy=4, Medium=3, Hard=2, Very Hard=1) is reached.
     * Returns true when this callback completed the respawn.
     */
    fun recordRespawnAdReward(): Boolean {
        synchronized(stateLock) {
            if (phase != MatchPhase.PLAYER_DESTROYED) return false
            respawnAdsCompleted = (respawnAdsCompleted + 1)
                .coerceAtMost(currentDifficulty.respawnAdsRequired)
            if (respawnAdsCompleted >= currentDifficulty.respawnAdsRequired) {
                respawnPlayerFromRewardedAd()
                return true
            }
            emitHudSnapshot()
            return false
        }
    }

    /**
     * Respawns the player tank with exactly 300 HP and resumes battle.
     * Must only be called after Adivery confirms the required rewarded ad completions.
     */
    fun respawnPlayerFromRewardedAd() {
        synchronized(stateLock) {
            if (phase != MatchPhase.PLAYER_DESTROYED) return
            respawnAdsCompleted = 0
            playerTank.maxHp = GameConfig.PLAYER_MAX_HP
            respawnTank(playerTank)
            playerTank.hp = GameConfig.PLAYER_MAX_HP
            playerInput = PlayerInput()
            phase = MatchPhase.PLAYING
            audioManager.playMusicIfEnabled()
            emitHudSnapshot()
        }
    }

    /**
     * Grants exactly one special explosive shot after a verified Adivery reward callback.
     * Never exceeds PLAYER_EXPLOSIVE_MAX_AMMO (3).
     */
    fun grantExplosiveAmmoFromAd(): Boolean {
        synchronized(stateLock) {
            if (explosiveAmmo >= GameConfig.PLAYER_EXPLOSIVE_MAX_AMMO) return false
            explosiveAmmo = (explosiveAmmo + 1).coerceAtMost(GameConfig.PLAYER_EXPLOSIVE_MAX_AMMO)
            emitHudSnapshot()
            return true
        }
    }

    /**
     * Player-exclusive edge-triggered special explosive shot.
     * Consumes exactly 1 shot and deals exactly 50 damage to enemy tanks.
     */
    fun fireExplosiveShot(): Boolean {
        synchronized(stateLock) {
            if (phase != MatchPhase.PLAYING || !playerTank.alive) return false
            if (explosiveAmmo <= 0 || explosiveCooldownTimer > 0f) return false

            val p = obtainProjectile() ?: return false
            val muzzleDist = playerTank.radius + 16f
            val mx = playerTank.x + cos(playerTank.turretAngle) * muzzleDist
            val my = playerTank.y + sin(playerTank.turretAngle) * muzzleDist

            p.active = true
            p.team = Team.BLUE
            p.ownerId = playerTank.id
            p.x = mx
            p.y = my
            p.prevX = mx
            p.prevY = my
            p.angle = playerTank.turretAngle
            p.vx = cos(playerTank.turretAngle) * GameConfig.PLAYER_EXPLOSIVE_SPEED
            p.vy = sin(playerTank.turretAngle) * GameConfig.PLAYER_EXPLOSIVE_SPEED
            p.damage = GameConfig.PLAYER_EXPLOSIVE_DAMAGE
            p.life = GameConfig.PROJECTILE_MAX_LIFE
            p.radius = GameConfig.PLAYER_EXPLOSIVE_RADIUS
            p.isExplosive = true

            explosiveAmmo--
            explosiveCooldownTimer = GameConfig.PLAYER_EXPLOSIVE_COOLDOWN
            playerTank.recoil = 10.5f
            playerTank.muzzleFlash = 1.25f

            spawnMuzzleSmoke(mx, my, playerTank.turretAngle, Team.BLUE)
            spawnParticle(mx, my, 0f, 0f, 7f, 26f, 0.25f, 0xFFFF9800.toInt(), true)
            audioManager.playFire(1.0f)
            camera.addShake(5.4f)
            emitHudSnapshot()
            return true
        }
    }

    private fun resetWorldEntities() {
        tanks.clear()
        for (p in projectiles) {
            p.active = false
            p.isExplosive = false
        }
        for (pt in particles) pt.active = false
        for (tm in trackMarks) tm.active = false
        for (ft in floatingTexts) ft.active = false

        trackCursor = 0
        particleCursor = 0
        textCursor = 0
        projectileCursor = 0
        score = 0
        matchTimeSeconds = 0f
        hudEmitTimer = 0f
        reinforcementTimer = 0f
        reinforcementSlot = 0
        isNewRecord = false
        respawnAdsCompleted = 0
        explosiveAmmo = GameConfig.PLAYER_EXPLOSIVE_MAX_AMMO
        explosiveCooldownTimer = 0f

        blueBase = BaseStructure(
            team = Team.BLUE,
            x = GameConfig.BLUE_BASE_X,
            y = GameConfig.BLUE_BASE_Y,
            radius = GameConfig.BASE_RADIUS,
            hp = GameConfig.BASE_MAX_HP,
            maxHp = GameConfig.BASE_MAX_HP
        )
        redBase = BaseStructure(
            team = Team.RED,
            x = GameConfig.RED_BASE_X,
            y = GameConfig.RED_BASE_Y,
            radius = GameConfig.BASE_RADIUS,
            hp = GameConfig.BASE_MAX_HP,
            maxHp = GameConfig.BASE_MAX_HP
        )

        // 1 Player-controlled blue tank
        playerTank = Tank(
            id = 0,
            team = Team.BLUE,
            role = TankRole.PLAYER,
            x = GameConfig.BLUE_BASE_X + 240f,
            y = GameConfig.BLUE_BASE_Y,
            hullAngle = 0f,
            turretAngle = 0f,
            radius = GameConfig.TANK_RADIUS,
            hp = GameConfig.PLAYER_MAX_HP,
            maxHp = GameConfig.PLAYER_MAX_HP,
            speed = GameConfig.PLAYER_SPEED,
            reverseSpeed = GameConfig.PLAYER_REVERSE_SPEED,
            turnRate = GameConfig.PLAYER_BASE_TURN_RATE,
            fireCooldown = GameConfig.PLAYER_FIRE_COOLDOWN,
            projectileSpeed = GameConfig.PLAYER_PROJECTILE_SPEED,
            damage = GameConfig.PLAYER_DAMAGE,
            detectionRange = 600f,
            attackRange = 540f
        )
        tanks += playerTank

        // Exactly 3 friendly blue AI tanks with distinct roles and starting positions (100 HP each)
        tanks += createFriendlyTank(
            id = 1,
            role = TankRole.ALLY_ESCORT,
            x = GameConfig.BLUE_BASE_X + 185f,
            y = GameConfig.BLUE_BASE_Y - 145f,
            hp = 100f, speed = 152f, damage = 24f, cooldown = 0.92f
        )
        tanks += createFriendlyTank(
            id = 2,
            role = TankRole.ALLY_ASSAULT,
            x = GameConfig.BLUE_BASE_X + 260f,
            y = GameConfig.BLUE_BASE_Y + 145f,
            hp = 100f, speed = 142f, damage = 28f, cooldown = 1.05f
        )
        tanks += createFriendlyTank(
            id = 3,
            role = TankRole.ALLY_DEFENDER,
            x = GameConfig.BLUE_BASE_X + 145f,
            y = GameConfig.BLUE_BASE_Y + 260f,
            hp = 100f, speed = 132f, damage = 25f, cooldown = 0.98f
        )

        // Exactly 5 enemy red AI tanks in Wave 1 with HP set by current difficulty
        waveManager.reset()
        tanks += waveManager.buildInitialWaveEnemies(currentDifficulty.enemyHp)

        camera.snapTo(playerTank.x, playerTank.y)
    }

    private fun createFriendlyTank(
        id: Int,
        role: TankRole,
        x: Float,
        y: Float,
        hp: Float,
        speed: Float,
        damage: Float,
        cooldown: Float
    ): Tank = Tank(
        id = id,
        team = Team.BLUE,
        role = role,
        x = x,
        y = y,
        hullAngle = 0f,
        turretAngle = 0f,
        radius = GameConfig.TANK_RADIUS,
        hp = hp,
        maxHp = hp,
        speed = speed,
        reverseSpeed = speed * 0.65f,
        turnRate = 2.65f,
        fireCooldown = cooldown,
        fireTimer = 0.35f * id,
        projectileSpeed = 520f,
        damage = damage,
        detectionRange = 640f,
        attackRange = 430f,
        aiStrafeSign = if (id % 2 == 0) 1f else -1f
    )

    fun update(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, GameConfig.MAX_FRAME_DT)
        if (dt <= 0f) return

        synchronized(stateLock) {
            if (phase != MatchPhase.PLAYING) {
                audioManager.setEngineActive(false)
                // Keep subtle explosion/debris particles decaying briefly on end screens
                if (phase == MatchPhase.VICTORY || phase == MatchPhase.DEFEAT) {
                    updateParticles(dt)
                    updateBasesVisuals(dt)
                }
                return
            }

            matchTimeSeconds += dt
            waveManager.updateBanner(dt)

            val sensitivity = settingsManager.settings.value.controlSensitivity
            updatePlayer(dt, sensitivity)
            updateAllTanks(dt)
            CollisionSystem.resolveTankVsTank(tanks)
            for (i in tanks.indices) {
                val t = tanks[i]
                if (!t.alive) continue
                CollisionSystem.resolveTankVsObstacles(t, battlefield.obstacles)
                CollisionSystem.resolveTankVsBase(t, blueBase)
                CollisionSystem.resolveTankVsBase(t, redBase)
                CollisionSystem.resolveTankWorldBounds(t)
            }

            updateProjectiles(dt)
            if (phase != MatchPhase.PLAYING) return
            updateParticles(dt)
            updateFloatingTexts(dt)
            updateBasesVisuals(dt)
            updateReinforcements(dt)

            camera.update(playerTank.x, playerTank.y, playerTank.turretAngle, dt)

            // Check match victory / defeat conditions
            if (redBase.destroyed) {
                score += GameConfig.SCORE_VICTORY_BONUS
                isNewRecord = settingsManager.recordMatchResult(score, waveManager.currentWave)
                phase = MatchPhase.VICTORY
                playerInput = PlayerInput()
                audioManager.setEngineActive(false)
                audioManager.playVictory()
                emitHudSnapshot()
                return
            }
            if (blueBase.destroyed) {
                isNewRecord = settingsManager.recordMatchResult(score, waveManager.currentWave)
                phase = MatchPhase.DEFEAT
                playerInput = PlayerInput()
                audioManager.setEngineActive(false)
                audioManager.playDefeat()
                emitHudSnapshot()
                return
            }

            // Throttled HUD emission (~15 Hz) avoids unnecessary Compose recompositions
            hudEmitTimer += dt
            if (hudEmitTimer >= 0.065f) {
                hudEmitTimer = 0f
                emitHudSnapshot()
            }
        }
    }

    private fun updatePlayer(dt: Float, sensitivity: Float) {
        val t = playerTank
        if (explosiveCooldownTimer > 0f) {
            explosiveCooldownTimer = (explosiveCooldownTimer - dt).coerceAtLeast(0f)
        }
        if (!t.alive) {
            audioManager.setEngineActive(false)
            return
        }

        val input = playerInput
        val turnRate = GameConfig.PLAYER_BASE_TURN_RATE * sensitivity

        var turnDir = 0f
        if (input.rotateLeft) turnDir -= 1f
        if (input.rotateRight) turnDir += 1f

        if (turnDir != 0f) {
            t.hullAngle = CollisionSystem.normalizeAngle(t.hullAngle + turnDir * turnRate * dt)
        }
        // Turret tracks hull orientation smoothly (with subtle independent lag for tactile feel)
        t.turretAngle = CollisionSystem.moveAngleToward(t.turretAngle, t.hullAngle, 6.8f * dt)

        val moveAxis = input.moveAxis.coerceIn(-1f, 1f)
        val absMove = kotlin.math.abs(moveAxis)
        if (absMove > 0.04f) {
            val speed = if (moveAxis > 0f) t.speed else t.reverseSpeed
            val effectiveMove = (moveAxis * (0.75f + 0.35f * sensitivity)).coerceIn(-1.25f, 1.25f)
            val step = speed * effectiveMove * dt
            t.x += cos(t.hullAngle) * step
            t.y += sin(t.hullAngle) * step
            t.treadOffset += step
            t.currentMoveAmount = absMove
            audioManager.setEngineActive(true)
        } else {
            t.currentMoveAmount = 0f
            audioManager.setEngineActive(false)
        }

        if (input.firing && t.fireTimer <= 0f) {
            fireProjectile(t)
            camera.addShake(3.2f)
        }
    }

    private fun updateAllTanks(dt: Float) {
        val maxTracks = quality.maxTrackMarks
        for (i in tanks.indices) {
            val t = tanks[i]
            if (!t.alive) {
                if (t.role != TankRole.PLAYER) {
                    t.respawnTimer -= dt
                    if (t.respawnTimer <= 0f) {
                        respawnTank(t)
                    }
                }
                continue
            }

            if (t.fireTimer > 0f) t.fireTimer -= dt
            if (t.recoil > 0f) t.recoil = (t.recoil - dt * 28f).coerceAtLeast(0f)
            if (t.hitFlash > 0f) t.hitFlash = (t.hitFlash - dt * 5f).coerceAtLeast(0f)
            if (t.muzzleFlash > 0f) t.muzzleFlash = (t.muzzleFlash - dt * 11f).coerceAtLeast(0f)

            if (t.team == Team.BLUE && t.role != TankRole.PLAYER) {
                AiControllers.updateFriendly(
                    tank = t,
                    player = playerTank,
                    tanks = tanks,
                    obstacles = battlefield.obstacles,
                    blueBase = blueBase,
                    redBase = redBase,
                    dt = dt,
                    onFire = ::fireProjectile
                )
            } else if (t.team == Team.RED) {
                AiControllers.updateEnemy(
                    tank = t,
                    tanks = tanks,
                    obstacles = battlefield.obstacles,
                    blueBase = blueBase,
                    redBase = redBase,
                    dt = dt,
                    onFire = ::fireProjectile
                )
            }

            // Stamp tread marks behind moving tanks
            if (maxTracks > 0 && t.currentMoveAmount > 0.15f) {
                t.trackTimer -= dt
                if (t.trackTimer <= 0f) {
                    t.trackTimer = 0.085f
                    spawnTrackMark(t)
                }
            }
        }
    }

    private fun respawnTank(tank: Tank) {
        tank.alive = true
        tank.hp = tank.maxHp
        tank.fireTimer = 0.8f
        tank.hitFlash = 0f
        tank.recoil = 0f
        tank.muzzleFlash = 0f
        tank.escapeTimer = 0f
        tank.stuckCheckTimer = 0f

        when (tank.team) {
            Team.BLUE -> {
                tank.x = tank.spawnX.coerceIn(180f, GameConfig.BLUE_BASE_X + 320f)
                tank.y = tank.spawnY.coerceIn(180f, GameConfig.WORLD_HEIGHT - 180f)
                tank.hullAngle = 0f
                tank.turretAngle = 0f
                if (tank.role == TankRole.PLAYER) {
                    camera.snapTo(tank.x, tank.y)
                }
            }
            Team.RED -> {
                tank.x = (GameConfig.RED_BASE_X - 230f).coerceIn(180f, GameConfig.WORLD_WIDTH - 180f)
                tank.y = (GameConfig.RED_BASE_Y + ((tank.id % 5) - 2) * 140f)
                    .coerceIn(180f, GameConfig.WORLD_HEIGHT - 180f)
                tank.hullAngle = kotlin.math.PI.toFloat()
                tank.turretAngle = kotlin.math.PI.toFloat()
            }
        }
        spawnSpawnRing(tank.x, tank.y, tank.team)
    }

    private fun updateReinforcements(dt: Float) {
        val desired = waveManager.desiredActiveEnemyCount()
        var currentEnemies = 0
        for (i in tanks.indices) {
            if (tanks[i].team == Team.RED) currentEnemies++
        }
        if (currentEnemies < desired) {
            reinforcementTimer += dt
            if (reinforcementTimer >= 2.2f) {
                reinforcementTimer = 0f
                val newcomer = waveManager.spawnReinforcement(reinforcementSlot++, currentDifficulty.enemyHp)
                tanks += newcomer
                spawnSpawnRing(newcomer.x, newcomer.y, Team.RED)
            }
        }
    }

    private fun fireProjectile(shooter: Tank) {
        val p = obtainProjectile() ?: return
        val muzzleDist = shooter.radius + 14f
        val mx = shooter.x + cos(shooter.turretAngle) * muzzleDist
        val my = shooter.y + sin(shooter.turretAngle) * muzzleDist

        p.active = true
        p.team = shooter.team
        p.ownerId = shooter.id
        p.x = mx
        p.y = my
        p.prevX = mx
        p.prevY = my
        p.angle = shooter.turretAngle
        p.vx = cos(shooter.turretAngle) * shooter.projectileSpeed
        p.vy = sin(shooter.turretAngle) * shooter.projectileSpeed
        p.damage = shooter.damage
        p.life = GameConfig.PROJECTILE_MAX_LIFE
        p.radius = if (shooter.role == TankRole.ENEMY_HEAVY) 7f else GameConfig.PROJECTILE_RADIUS
        p.isExplosive = false

        shooter.fireTimer = shooter.fireCooldown
        shooter.recoil = 7.5f
        shooter.muzzleFlash = 1.0f

        spawnMuzzleSmoke(mx, my, shooter.turretAngle, shooter.team)

        // Play cannon sound if near player or player fired
        val distToPlayer = hypot(shooter.x - playerTank.x, shooter.y - playerTank.y)
        if (shooter.role == TankRole.PLAYER) {
            audioManager.playFire(1.0f)
        } else if (distToPlayer < 900f) {
            val vol = (1f - distToPlayer / 900f) * 0.55f
            audioManager.playFire(vol)
        }
    }

    private fun updateProjectiles(dt: Float) {
        for (i in projectiles.indices) {
            val p = projectiles[i]
            if (!p.active) continue

            p.prevX = p.x
            p.prevY = p.y
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= dt

            if (p.life <= 0f || p.x < 0f || p.x > GameConfig.WORLD_WIDTH || p.y < 0f || p.y > GameConfig.WORLD_HEIGHT) {
                p.active = false
                continue
            }

            // Obstacles
            var consumed = false
            for (j in battlefield.obstacles.indices) {
                if (CollisionSystem.projectileHitsObstacle(p, battlefield.obstacles[j])) {
                    spawnImpactSparks(p.x, p.y, 0xFFE5A93B.toInt())
                    p.active = false
                    consumed = true
                    val d = hypot(p.x - playerTank.x, p.y - playerTank.y)
                    if (d < 700f) audioManager.playImpact((1f - d / 700f) * 0.55f)
                    break
                }
            }
            if (consumed) continue

            // Bases
            if (CollisionSystem.projectileHitsBase(p, redBase)) {
                damageBase(redBase, p)
                p.active = false
                continue
            }
            if (CollisionSystem.projectileHitsBase(p, blueBase)) {
                damageBase(blueBase, p)
                p.active = false
                continue
            }

            // Tanks
            for (j in tanks.indices) {
                val target = tanks[j]
                if (CollisionSystem.projectileHitsTank(p, target)) {
                    damageTank(target, p)
                    p.active = false
                    if (phase != MatchPhase.PLAYING) return
                    break
                }
            }
        }
    }

    private fun damageTank(target: Tank, p: Projectile) {
        val appliedDamage = if (p.isExplosive && target.team == Team.RED) {
            GameConfig.PLAYER_EXPLOSIVE_DAMAGE
        } else {
            p.damage
        }
        target.hp -= appliedDamage
        target.hitFlash = 1.0f

        if (p.isExplosive) {
            spawnExplosion(p.x, p.y, 1.35f)
            camera.addShake(8.0f)
            audioManager.playExplosion(0.85f)
        } else {
            spawnImpactSparks(p.x, p.y, if (target.team == Team.RED) 0xFFFF7043.toInt() else 0xFF64B5F6.toInt())
        }

        spawnFloatingText(
            target.x + (rng.nextFloat() - 0.5f) * 20f,
            target.y - target.radius - 8f,
            if (p.isExplosive) "-${appliedDamage.toInt()}!" else "-${appliedDamage.toInt()}",
            when {
                p.isExplosive -> 0xFFFF8F00.toInt()
                target.team == Team.RED -> 0xFFFFD54F.toInt()
                else -> 0xFFFF6B6B.toInt()
            }
        )

        val d = hypot(target.x - playerTank.x, target.y - playerTank.y)
        if (target.hp <= 0f) {
            target.hp = 0f
            target.alive = false
            target.currentMoveAmount = 0f
            spawnExplosion(target.x, target.y, if (target.role == TankRole.ENEMY_HEAVY) 1.45f else 1.0f)
            if (d < 1050f && !p.isExplosive) {
                audioManager.playExplosion((1f - d / 1050f).coerceIn(0.2f, 1.0f))
                camera.addShake(if (target.role == TankRole.PLAYER) 14f else 6.5f)
            } else if (target.role == TankRole.PLAYER) {
                camera.addShake(14f)
            }

            if (target.team == Team.RED) {
                target.respawnTimer = GameConfig.ENEMY_RESPAWN_DELAY
                val pts = waveManager.scoreForRole(target.role)
                score += pts
                spawnFloatingText(target.x, target.y - 42f, "+$pts", 0xFFE5A93B.toInt())
                if (waveManager.onEnemyDestroyed()) {
                    score += GameConfig.SCORE_WAVE_CLEAR_BONUS
                    spawnFloatingText(playerTank.x, playerTank.y - 54f, "WAVE BONUS +${GameConfig.SCORE_WAVE_CLEAR_BONUS}", 0xFF64B5F6.toInt())
                }
                settingsManager.saveLiveScore(score, waveManager.currentWave)
            } else {
                if (target.role == TankRole.PLAYER) {
                    target.respawnTimer = 0f
                    respawnAdsCompleted = 0
                    playerInput = PlayerInput()
                    audioManager.setEngineActive(false)
                    settingsManager.saveLiveScore(score, waveManager.currentWave)
                    phase = MatchPhase.PLAYER_DESTROYED
                    emitHudSnapshot()
                } else {
                    target.respawnTimer = GameConfig.FRIENDLY_RESPAWN_DELAY
                }
            }
        } else if (d < 850f && !p.isExplosive) {
            audioManager.playImpact((1f - d / 850f) * 0.7f)
            if (target.role == TankRole.PLAYER) {
                camera.addShake(4.2f)
            }
        }
    }

    private fun damageBase(base: BaseStructure, p: Projectile) {
        base.hp = (base.hp - p.damage).coerceAtLeast(0f)
        base.hitFlash = 1.0f
        if (p.isExplosive) {
            spawnExplosion(p.x, p.y, 1.2f)
            audioManager.playExplosion(0.8f)
        } else {
            spawnImpactSparks(p.x, p.y, 0xFFFFB74D.toInt())
        }
        if (base.team == Team.RED && p.team == Team.BLUE) {
            score += GameConfig.SCORE_BASE_HIT_BONUS
            settingsManager.saveLiveScore(score, waveManager.currentWave)
        }
        spawnFloatingText(
            p.x, p.y - 18f,
            "-${p.damage.toInt()}",
            if (base.team == Team.RED) 0xFFFFD54F.toInt() else 0xFFFF5252.toInt()
        )
        if (base.hp <= 0f && !base.destroyed) {
            base.destroyed = true
            base.destructionTimer = 2.0f
            spawnExplosion(base.x, base.y, 2.8f)
            spawnExplosion(base.x - 42f, base.y + 32f, 2.0f)
            spawnExplosion(base.x + 48f, base.y - 28f, 2.1f)
            audioManager.playExplosion(1.0f)
            camera.addShake(16f)
        } else {
            val d = hypot(base.x - playerTank.x, base.y - playerTank.y)
            if (d < 1000f) audioManager.playImpact((1f - d / 1000f) * 0.75f)
        }
    }

    private fun updateBasesVisuals(dt: Float) {
        updateSingleBaseVisual(blueBase, dt)
        updateSingleBaseVisual(redBase, dt)
    }

    private fun updateSingleBaseVisual(base: BaseStructure, dt: Float) {
        base.radarAngle += if (base.destroyed) 0f else dt * 1.4f
        if (base.hitFlash > 0f) base.hitFlash = (base.hitFlash - dt * 5f).coerceAtLeast(0f)
        if (base.destroyed) {
            base.destructionTimer = (base.destructionTimer - dt).coerceAtLeast(0f)
        }
        val hpRatio = base.hp / base.maxHp
        if (hpRatio < 0.65f) {
            base.smokeTimer -= dt
            if (base.smokeTimer <= 0f) {
                base.smokeTimer = if (base.destroyed) 0.14f else 0.25f
                spawnParticle(
                    x = base.x + (rng.nextFloat() - 0.5f) * 76f,
                    y = base.y + (rng.nextFloat() - 0.5f) * 76f,
                    vx = (rng.nextFloat() - 0.5f) * 20f,
                    vy = -24f - rng.nextFloat() * 20f,
                    size = 10f,
                    endSize = 30f,
                    maxLife = 1.0f,
                    color = if (hpRatio < 0.3f && rng.nextBoolean()) 0xFFFF6F00.toInt() else 0xFF3A3F45.toInt(),
                    isRing = false
                )
            }
        }
    }

    private fun updateParticles(dt: Float) {
        for (i in particles.indices) {
            val pt = particles[i]
            if (!pt.active) continue
            pt.life += dt
            if (pt.life >= pt.maxLife) {
                pt.active = false
                continue
            }
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.vx *= 0.94f
            pt.vy *= 0.94f
        }
    }

    private fun updateFloatingTexts(dt: Float) {
        for (i in floatingTexts.indices) {
            val ft = floatingTexts[i]
            if (!ft.active) continue
            ft.life += dt
            if (ft.life >= ft.maxLife) {
                ft.active = false
                continue
            }
            ft.y += ft.vy * dt
        }
    }

    private fun obtainProjectile(): Projectile? {
        val len = projectiles.size
        for (k in 0 until len) {
            val idx = (projectileCursor + k) % len
            if (!projectiles[idx].active) {
                projectileCursor = (idx + 1) % len
                return projectiles[idx]
            }
        }
        return null
    }

    private fun spawnParticle(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        size: Float,
        endSize: Float,
        maxLife: Float,
        color: Int,
        isRing: Boolean
    ) {
        val cap = quality.maxParticles.coerceAtMost(particles.size)
        if (cap <= 0) return
        val idx = particleCursor % cap
        particleCursor = (particleCursor + 1) % cap
        val pt = particles[idx]
        pt.active = true
        pt.x = x
        pt.y = y
        pt.vx = vx
        pt.vy = vy
        pt.size = size
        pt.endSize = endSize
        pt.life = 0f
        pt.maxLife = maxLife
        pt.color = color
        pt.isRing = isRing
        pt.alpha = 1f
    }

    private fun spawnTrackMark(t: Tank) {
        val cap = quality.maxTrackMarks.coerceAtMost(trackMarks.size)
        if (cap <= 0) return
        val idx = trackCursor % cap
        trackCursor = (trackCursor + 1) % cap
        val tm = trackMarks[idx]
        tm.active = true
        tm.x = t.x
        tm.y = t.y
        tm.angle = t.hullAngle
        tm.alpha = 0.28f
        tm.halfTrackWidth = t.radius * 0.56f
    }

    private fun spawnMuzzleSmoke(x: Float, y: Float, angle: Float, team: Team) {
        val count = if (quality == GraphicsQuality.LOW) 2 else 5
        val flashColor = if (team == Team.BLUE) 0xFFFFE082.toInt() else 0xFFFFAB40.toInt()
        for (i in 0 until count) {
            val spread = (rng.nextFloat() - 0.5f) * 0.7f
            val spd = 40f + rng.nextFloat() * 80f
            spawnParticle(
                x = x, y = y,
                vx = cos(angle + spread) * spd,
                vy = sin(angle + spread) * spd,
                size = 5f, endSize = 14f, maxLife = 0.28f + rng.nextFloat() * 0.16f,
                color = if (i == 0) flashColor else 0xFFCFD8DC.toInt(),
                isRing = false
            )
        }
    }

    private fun spawnImpactSparks(x: Float, y: Float, color: Int) {
        val count = if (quality == GraphicsQuality.LOW) 3 else 7
        for (i in 0 until count) {
            val a = rng.nextFloat() * 6.2831f
            val spd = 70f + rng.nextFloat() * 140f
            spawnParticle(
                x = x, y = y,
                vx = cos(a) * spd, vy = sin(a) * spd,
                size = 4f, endSize = 1f, maxLife = 0.22f + rng.nextFloat() * 0.15f,
                color = color, isRing = false
            )
        }
    }

    private fun spawnExplosion(x: Float, y: Float, scale: Float) {
        spawnParticle(x, y, 0f, 0f, 12f * scale, 62f * scale, 0.45f, 0xFFFF9800.toInt(), true)
        spawnParticle(x, y, 0f, 0f, 8f * scale, 42f * scale, 0.35f, 0xFFFFF59D.toInt(), false)
        val count = when (quality) {
            GraphicsQuality.LOW -> 7
            GraphicsQuality.MEDIUM -> 14
            GraphicsQuality.HIGH -> 22
        }
        for (i in 0 until count) {
            val a = rng.nextFloat() * 6.2831f
            val spd = (35f + rng.nextFloat() * 155f) * scale
            val col = when {
                i % 3 == 0 -> 0xFFFF5722.toInt()
                i % 3 == 1 -> 0xFFFFC107.toInt()
                else -> Color.rgb(48, 52, 58)
            }
            spawnParticle(
                x = x, y = y,
                vx = cos(a) * spd, vy = sin(a) * spd,
                size = (8f + rng.nextFloat() * 8f) * scale,
                endSize = (22f + rng.nextFloat() * 14f) * scale,
                maxLife = 0.42f + rng.nextFloat() * 0.45f,
                color = col, isRing = false
            )
        }
    }

    private fun spawnSpawnRing(x: Float, y: Float, team: Team) {
        val col = if (team == Team.BLUE) 0xFF2F8EFF.toInt() else 0xFFE53935.toInt()
        spawnParticle(x, y, 0f, 0f, 14f, 56f, 0.5f, col, true)
    }

    private fun spawnFloatingText(x: Float, y: Float, text: String, color: Int) {
        if (!quality.drawFloatingText) return
        val idx = textCursor % floatingTexts.size
        textCursor = (textCursor + 1) % floatingTexts.size
        val ft = floatingTexts[idx]
        ft.active = true
        ft.x = x
        ft.y = y
        ft.vy = -42f
        ft.text = text
        ft.color = color
        ft.life = 0f
        ft.maxLife = 0.72f
    }

    private fun emitHudSnapshot() {
        var alliesAlive = 0
        var enemiesAlive = 0
        for (i in tanks.indices) {
            val t = tanks[i]
            if (!t.alive) continue
            if (t.team == Team.BLUE && t.role != TankRole.PLAYER) alliesAlive++
            if (t.team == Team.RED) enemiesAlive++
        }
        val reloadProgress = if (playerTank.fireCooldown > 0f) {
            (1f - (playerTank.fireTimer / playerTank.fireCooldown)).coerceIn(0f, 1f)
        } else 1f

        _hudState.value = HudSnapshot(
            phase = phase,
            blueBaseHp = blueBase.hp,
            blueBaseMaxHp = blueBase.maxHp,
            redBaseHp = redBase.hp,
            redBaseMaxHp = redBase.maxHp,
            playerHp = playerTank.hp,
            playerMaxHp = playerTank.maxHp,
            playerAlive = playerTank.alive,
            playerRespawnRemaining = playerTank.respawnTimer.coerceAtLeast(0f),
            reloadProgress = reloadProgress,
            wave = waveManager.currentWave,
            enemiesAlive = enemiesAlive,
            alliesAlive = alliesAlive,
            score = score,
            isNewRecord = isNewRecord,
            bestScore = settingsManager.settings.value.bestScore,
            matchSeconds = matchTimeSeconds.toInt(),
            waveBannerText = waveManager.bannerText,
            waveBannerAlpha = waveManager.bannerAlpha,
            difficulty = currentDifficulty,
            respawnAdsCompleted = respawnAdsCompleted,
            respawnAdsRequired = currentDifficulty.respawnAdsRequired,
            explosiveAmmo = explosiveAmmo,
            explosiveMaxAmmo = GameConfig.PLAYER_EXPLOSIVE_MAX_AMMO,
            explosiveReady = explosiveAmmo > 0 && explosiveCooldownTimer <= 0f
        )
    }
}
