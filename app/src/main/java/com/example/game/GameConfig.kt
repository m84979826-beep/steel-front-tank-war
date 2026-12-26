package com.example.game

/**
 * Centralized gameplay tuning, world geometry constants, and tank stat profiles.
 */
object GameConfig {
    // World dimensions (significantly larger than any phone viewport)
    const val WORLD_WIDTH = 2800f
    const val WORLD_HEIGHT = 1800f

    // Territory dividing line
    const val MID_LINE_X = WORLD_WIDTH * 0.5f

    // Military base positions & specs
    const val BLUE_BASE_X = 290f
    const val BLUE_BASE_Y = WORLD_HEIGHT * 0.5f
    const val RED_BASE_X = WORLD_WIDTH - 290f
    const val RED_BASE_Y = WORLD_HEIGHT * 0.5f
    const val BASE_RADIUS = 88f
    const val BASE_MAX_HP = 1800f

    // Tank geometry
    const val TANK_RADIUS = 24f
    const val TURRET_BARREL_LEN = 32f

    // Player stats
    const val PLAYER_MAX_HP = 300f
    const val PLAYER_SPEED = 185f
    const val PLAYER_REVERSE_SPEED = 120f
    const val PLAYER_BASE_TURN_RATE = 2.65f // rad/s scaled by control sensitivity
    const val PLAYER_FIRE_COOLDOWN = 0.48f
    const val PLAYER_PROJECTILE_SPEED = 560f
    const val PLAYER_DAMAGE = 38f
    const val PLAYER_RESPAWN_DELAY = 3.2f

    // Player-exclusive special explosive weapon
    const val PLAYER_EXPLOSIVE_DAMAGE = 50f
    const val PLAYER_EXPLOSIVE_MAX_AMMO = 3
    const val PLAYER_EXPLOSIVE_RADIUS = 8.5f
    const val PLAYER_EXPLOSIVE_SPEED = 520f
    const val PLAYER_EXPLOSIVE_COOLDOWN = 0.55f

    // Squad counts (strictly enforced at match start)
    const val INITIAL_FRIENDLY_AI_COUNT = 3
    const val INITIAL_ENEMY_WAVE_COUNT = 5
    const val MAX_ACTIVE_ENEMIES = 9

    // Respawn delays
    const val FRIENDLY_RESPAWN_DELAY = 7.5f
    const val ENEMY_RESPAWN_DELAY = 5.5f

    // Friendly fire rule (off by default for smoother arcade feel)
    const val FRIENDLY_FIRE_ENABLED = false

    // Projectile limits
    const val PROJECTILE_RADIUS = 5.5f
    const val PROJECTILE_MAX_LIFE = 2.1f
    const val MAX_PROJECTILES = 96

    // Fixed update clamp
    const val MAX_FRAME_DT = 0.05f

    // Scoring
    const val SCORE_ENEMY_SCOUT = 100
    const val SCORE_ENEMY_STANDARD = 150
    const val SCORE_ENEMY_HEAVY = 250
    const val SCORE_ENEMY_HUNTER = 220
    const val SCORE_BASE_HIT_BONUS = 10
    const val SCORE_WAVE_CLEAR_BONUS = 300
    const val SCORE_VICTORY_BONUS = 1000
}

/**
 * Difficulty profiles controlling enemy tank HP and required rewarded ads to respawn.
 * Player tank HP is always strictly 300 HP regardless of difficulty.
 */
enum class GameDifficulty(
    val displayName: String,
    val enemyHp: Float,
    val respawnAdsRequired: Int
) {
    EASY(displayName = "Easy", enemyHp = 75f, respawnAdsRequired = 4),
    MEDIUM(displayName = "Medium", enemyHp = 100f, respawnAdsRequired = 3),
    HARD(displayName = "Hard", enemyHp = 150f, respawnAdsRequired = 2),
    VERY_HARD(displayName = "Very Hard", enemyHp = 200f, respawnAdsRequired = 1)
}
