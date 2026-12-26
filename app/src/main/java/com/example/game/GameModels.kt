package com.example.game

import androidx.compose.runtime.Immutable

enum class Team {
    BLUE,
    RED
}

enum class TankRole {
    PLAYER,
    ALLY_ESCORT,
    ALLY_ASSAULT,
    ALLY_DEFENDER,
    ENEMY_SCOUT,
    ENEMY_STANDARD,
    ENEMY_HEAVY,
    ENEMY_HUNTER
}

enum class ObstacleType {
    ROCK,
    WALL,
    TREE,
    BUNKER,
    SANDBAG
}

enum class DecalType {
    CRATER,
    SCORCH,
    OIL
}

enum class MatchPhase {
    MENU,
    PLAYING,
    PAUSED,
    PLAYER_DESTROYED,
    VICTORY,
    DEFEAT
}

data class Tank(
    val id: Int,
    val team: Team,
    val role: TankRole,
    var x: Float,
    var y: Float,
    var hullAngle: Float,
    var turretAngle: Float,
    var radius: Float,
    var hp: Float,
    var maxHp: Float,
    var speed: Float,
    var reverseSpeed: Float,
    var turnRate: Float,
    var fireCooldown: Float,
    var fireTimer: Float = 0f,
    var projectileSpeed: Float,
    var damage: Float,
    var detectionRange: Float,
    var attackRange: Float,
    var alive: Boolean = true,
    var respawnTimer: Float = 0f,
    var recoil: Float = 0f,
    var treadOffset: Float = 0f,
    var trackTimer: Float = 0f,
    var hitFlash: Float = 0f,
    var muzzleFlash: Float = 0f,
    // AI steering state
    var aiDecisionTimer: Float = 0f,
    var aiTargetX: Float = x,
    var aiTargetY: Float = y,
    var aiTargetTankId: Int = -1,
    var aiTargetBase: Boolean = false,
    var aiStrafeSign: Float = 1f,
    var stuckCheckTimer: Float = 0f,
    var lastCheckX: Float = x,
    var lastCheckY: Float = y,
    var escapeTimer: Float = 0f,
    var escapeAngle: Float = 0f,
    // Spawn point anchor
    val spawnX: Float = x,
    val spawnY: Float = y,
    val initialHullAngle: Float = hullAngle,
    // Movement speed metric for audio engine rumble
    var currentMoveAmount: Float = 0f
)

data class BaseStructure(
    val team: Team,
    val x: Float,
    val y: Float,
    val radius: Float,
    var hp: Float,
    val maxHp: Float,
    var radarAngle: Float = 0f,
    var hitFlash: Float = 0f,
    var smokeTimer: Float = 0f,
    var destroyed: Boolean = false,
    var destructionTimer: Float = 0f
)

data class Obstacle(
    val type: ObstacleType,
    val x: Float,
    val y: Float,
    val halfW: Float,
    val halfH: Float,
    val radius: Float,
    val rotation: Float = 0f,
    val blocksMovement: Boolean,
    val blocksProjectiles: Boolean,
    val seed: Int = 0
)

data class Projectile(
    var active: Boolean = false,
    var team: Team = Team.BLUE,
    var ownerId: Int = -1,
    var x: Float = 0f,
    var y: Float = 0f,
    var prevX: Float = 0f,
    var prevY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var angle: Float = 0f,
    var damage: Float = 0f,
    var life: Float = 0f,
    var radius: Float = GameConfig.PROJECTILE_RADIUS,
    var isExplosive: Boolean = false
)

data class Particle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var size: Float = 6f,
    var endSize: Float = 16f,
    var alpha: Float = 1f,
    var life: Float = 0f,
    var maxLife: Float = 0.5f,
    var color: Int = 0xFFFFFFFF.toInt(),
    var isRing: Boolean = false
)

data class TrackMark(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var angle: Float = 0f,
    var alpha: Float = 0.35f,
    var halfTrackWidth: Float = 13f
)

data class FloatingText(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vy: Float = -38f,
    var text: String = "",
    var color: Int = 0xFFFFFFFF.toInt(),
    var life: Float = 0f,
    var maxLife: Float = 0.7f
)

data class GroundDecal(
    val type: DecalType,
    val x: Float,
    val y: Float,
    val radius: Float,
    val rotation: Float
)

data class RoadSegment(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val width: Float
)

data class BattlefieldData(
    val width: Float,
    val height: Float,
    val roads: List<RoadSegment>,
    val obstacles: List<Obstacle>,
    val decals: List<GroundDecal>
)

data class PlayerInput(
    val moveAxis: Float = 0f, // -1f (reverse) .. 1f (forward)
    val rotateLeft: Boolean = false,
    val rotateRight: Boolean = false,
    val firing: Boolean = false
)

@Immutable
data class HudSnapshot(
    val phase: MatchPhase = MatchPhase.MENU,
    val blueBaseHp: Float = GameConfig.BASE_MAX_HP,
    val blueBaseMaxHp: Float = GameConfig.BASE_MAX_HP,
    val redBaseHp: Float = GameConfig.BASE_MAX_HP,
    val redBaseMaxHp: Float = GameConfig.BASE_MAX_HP,
    val playerHp: Float = GameConfig.PLAYER_MAX_HP,
    val playerMaxHp: Float = GameConfig.PLAYER_MAX_HP,
    val playerAlive: Boolean = true,
    val playerRespawnRemaining: Float = 0f,
    val reloadProgress: Float = 1f, // 0..1 (1 = ready)
    val wave: Int = 1,
    val enemiesAlive: Int = GameConfig.INITIAL_ENEMY_WAVE_COUNT,
    val alliesAlive: Int = GameConfig.INITIAL_FRIENDLY_AI_COUNT,
    val score: Int = 0,
    val isNewRecord: Boolean = false,
    val bestScore: Int = 0,
    val matchSeconds: Int = 0,
    val waveBannerText: String = "",
    val waveBannerAlpha: Float = 0f,
    val difficulty: GameDifficulty = GameDifficulty.MEDIUM,
    val respawnAdsCompleted: Int = 0,
    val respawnAdsRequired: Int = GameDifficulty.MEDIUM.respawnAdsRequired,
    val explosiveAmmo: Int = GameConfig.PLAYER_EXPLOSIVE_MAX_AMMO,
    val explosiveMaxAmmo: Int = GameConfig.PLAYER_EXPLOSIVE_MAX_AMMO,
    val explosiveReady: Boolean = true
)
