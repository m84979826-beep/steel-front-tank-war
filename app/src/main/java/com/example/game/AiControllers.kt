package com.example.game

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Drives the 3 distinct friendly blue AI tanks (Escort, Assault, Defender)
 * and the wave-driven red enemy AI tanks (Scout, Standard, Heavy, Hunter).
 * Uses throttled target re-evaluation, obstacle avoidance, separation steering,
 * and stuck-recovery nudges to stay fluid on older devices.
 */
object AiControllers {

    private val steerScratch = FloatArray(2)
    private val rng = Random(1337)

    fun updateFriendly(
        tank: Tank,
        player: Tank,
        tanks: List<Tank>,
        obstacles: List<Obstacle>,
        blueBase: BaseStructure,
        redBase: BaseStructure,
        dt: Float,
        onFire: (Tank) -> Unit
    ) {
        if (!tank.alive) return

        // Re-evaluate target and formation point periodically
        tank.aiDecisionTimer -= dt
        if (tank.aiDecisionTimer <= 0f) {
            tank.aiDecisionTimer = 0.24f + rng.nextFloat() * 0.14f

            // Check if any red tank is threatening Blue HQ
            val baseThreat = findNearestEnemyToPoint(blueBase.x, blueBase.y, 680f, Team.BLUE, tanks)
            val nearbyEnemy = findNearestEnemyToPoint(tank.x, tank.y, tank.detectionRange, Team.BLUE, tanks)
            val playerThreat = if (player.alive) {
                findNearestEnemyToPoint(player.x, player.y, 540f, Team.BLUE, tanks)
            } else null

            when (tank.role) {
                TankRole.ALLY_DEFENDER -> {
                    if (baseThreat != null) {
                        tank.aiTargetTankId = baseThreat.id
                        tank.aiTargetBase = false
                        tank.aiTargetX = baseThreat.x
                        tank.aiTargetY = baseThreat.y
                    } else if (nearbyEnemy != null) {
                        tank.aiTargetTankId = nearbyEnemy.id
                        tank.aiTargetBase = false
                        tank.aiTargetX = nearbyEnemy.x
                        tank.aiTargetY = nearbyEnemy.y
                    } else if (player.alive) {
                        // Patrol slightly behind/right of player or near Blue HQ
                        val anchorX = if (player.x < GameConfig.MID_LINE_X) player.x - 105f else blueBase.x + 250f
                        val anchorY = if (player.x < GameConfig.MID_LINE_X) player.y + 115f else blueBase.y + sin(tank.treadOffset * 0.02f) * 180f
                        tank.aiTargetTankId = -1
                        tank.aiTargetBase = false
                        tank.aiTargetX = anchorX.coerceIn(140f, GameConfig.WORLD_WIDTH - 140f)
                        tank.aiTargetY = anchorY.coerceIn(140f, GameConfig.WORLD_HEIGHT - 140f)
                    } else {
                        tank.aiTargetTankId = -1
                        tank.aiTargetBase = false
                        tank.aiTargetX = blueBase.x + 250f
                        tank.aiTargetY = blueBase.y - 110f
                    }
                }

                TankRole.ALLY_ESCORT -> {
                    val chosen = playerThreat ?: nearbyEnemy ?: baseThreat
                    if (chosen != null) {
                        tank.aiTargetTankId = chosen.id
                        tank.aiTargetBase = false
                    } else {
                        tank.aiTargetTankId = -1
                        tank.aiTargetBase = !redBase.destroyed && player.x > GameConfig.MID_LINE_X + 260f
                    }
                    if (player.alive) {
                        // Stay offset on player's left flank so squad never forms a single line
                        val flankAngle = player.hullAngle - 2.15f
                        tank.aiTargetX = (player.x + cos(flankAngle) * 135f).coerceIn(140f, GameConfig.WORLD_WIDTH - 140f)
                        tank.aiTargetY = (player.y + sin(flankAngle) * 135f).coerceIn(140f, GameConfig.WORLD_HEIGHT - 140f)
                    } else if (chosen != null) {
                        tank.aiTargetX = chosen.x
                        tank.aiTargetY = chosen.y
                    } else {
                        tank.aiTargetX = redBase.x - 220f
                        tank.aiTargetY = redBase.y - 130f
                    }
                }

                TankRole.ALLY_ASSAULT -> {
                    val chosen = nearbyEnemy ?: playerThreat ?: baseThreat
                    if (chosen != null) {
                        tank.aiTargetTankId = chosen.id
                        tank.aiTargetBase = false
                        tank.aiTargetX = chosen.x
                        tank.aiTargetY = chosen.y
                    } else if (!redBase.destroyed) {
                        tank.aiTargetTankId = -1
                        tank.aiTargetBase = true
                        tank.aiTargetX = redBase.x - 190f
                        tank.aiTargetY = redBase.y + 125f
                    }
                    // If close to player with no enemy, lead slightly ahead on right flank
                    if (chosen == null && player.alive && hypot(player.x - tank.x, player.y - tank.y) < 380f) {
                        val aheadAngle = player.hullAngle + 0.55f
                        tank.aiTargetX = (player.x + cos(aheadAngle) * 185f).coerceIn(140f, GameConfig.WORLD_WIDTH - 140f)
                        tank.aiTargetY = (player.y + sin(aheadAngle) * 185f).coerceIn(140f, GameConfig.WORLD_HEIGHT - 140f)
                    }
                }

                else -> Unit
            }
        }

        val targetTank = findTankById(tanks, tank.aiTargetTankId)
        val aimX: Float
        val aimY: Float
        val hasFireTarget: Boolean
        val targetDist: Float

        if (targetTank != null && targetTank.alive) {
            aimX = targetTank.x
            aimY = targetTank.y
            targetDist = hypot(aimX - tank.x, aimY - tank.y)
            hasFireTarget = targetDist <= tank.attackRange
        } else if (tank.aiTargetBase && !redBase.destroyed) {
            aimX = redBase.x
            aimY = redBase.y
            targetDist = hypot(aimX - tank.x, aimY - tank.y)
            hasFireTarget = targetDist <= tank.attackRange + redBase.radius
        } else if (!redBase.destroyed && hypot(redBase.x - tank.x, redBase.y - tank.y) <= tank.attackRange + redBase.radius) {
            aimX = redBase.x
            aimY = redBase.y
            targetDist = hypot(aimX - tank.x, aimY - tank.y)
            hasFireTarget = true
        } else {
            aimX = tank.aiTargetX
            aimY = tank.aiTargetY
            targetDist = hypot(aimX - tank.x, aimY - tank.y)
            hasFireTarget = false
        }

        // Rotate turret smoothly toward aim point
        val desiredTurretAngle = atan2(aimY - tank.y, aimX - tank.x)
        tank.turretAngle = CollisionSystem.moveAngleToward(tank.turretAngle, desiredTurretAngle, 3.8f * dt)

        // Fire when aligned
        if (hasFireTarget && tank.fireTimer <= 0f) {
            val aimError = abs(CollisionSystem.normalizeAngle(desiredTurretAngle - tank.turretAngle))
            if (aimError < 0.22f) {
                onFire(tank)
            }
        }

        // Decide whether to advance or hold firing stand-off distance
        val desiredStopDist = when {
            targetTank != null && targetTank.alive -> 185f
            tank.aiTargetBase -> 210f + redBase.radius
            else -> 48f
        }
        val moveDist = hypot(tank.aiTargetX - tank.x, tank.aiTargetY - tank.y)
        val shouldMove = if (targetTank != null && targetTank.alive) {
            targetDist > desiredStopDist
        } else {
            moveDist > desiredStopDist
        }

        driveTankWithAvoidance(
            tank = tank,
            goalX = if (targetTank != null && targetTank.alive) targetTank.x else tank.aiTargetX,
            goalY = if (targetTank != null && targetTank.alive) targetTank.y else tank.aiTargetY,
            shouldMove = shouldMove,
            strafe = hasFireTarget && targetDist < desiredStopDist + 30f,
            obstacles = obstacles,
            tanks = tanks,
            dt = dt
        )
    }

    fun updateEnemy(
        tank: Tank,
        tanks: List<Tank>,
        obstacles: List<Obstacle>,
        blueBase: BaseStructure,
        redBase: BaseStructure,
        dt: Float,
        onFire: (Tank) -> Unit
    ) {
        if (!tank.alive) return

        tank.aiDecisionTimer -= dt
        if (tank.aiDecisionTimer <= 0f) {
            tank.aiDecisionTimer = 0.28f + rng.nextFloat() * 0.18f

            val baseThreat = findNearestEnemyToPoint(redBase.x, redBase.y, 580f, Team.RED, tanks)
            val nearbyBlue = findNearestEnemyToPoint(tank.x, tank.y, tank.detectionRange, Team.RED, tanks)
            val player = tanks.firstOrNull { it.role == TankRole.PLAYER && it.alive }

            when (tank.role) {
                TankRole.ENEMY_HUNTER -> {
                    val chosen = baseThreat ?: player ?: nearbyBlue
                    if (chosen != null) {
                        tank.aiTargetTankId = chosen.id
                        tank.aiTargetBase = false
                        tank.aiTargetX = chosen.x
                        tank.aiTargetY = chosen.y
                    } else {
                        tank.aiTargetTankId = -1
                        tank.aiTargetBase = true
                        tank.aiTargetX = blueBase.x
                        tank.aiTargetY = blueBase.y
                    }
                }

                else -> {
                    // Slight lane offset so waves spread organically across the battlefield
                    val laneOffset = ((tank.id % 3) - 1) * 210f
                    val chosen = when {
                        baseThreat != null && hypot(tank.x - redBase.x, tank.y - redBase.y) < 900f -> baseThreat
                        nearbyBlue != null -> nearbyBlue
                        else -> null
                    }
                    if (chosen != null) {
                        tank.aiTargetTankId = chosen.id
                        tank.aiTargetBase = false
                        tank.aiTargetX = chosen.x
                        tank.aiTargetY = chosen.y
                    } else {
                        tank.aiTargetTankId = -1
                        tank.aiTargetBase = true
                        val approachX = if (tank.x > GameConfig.MID_LINE_X + 120f) {
                            GameConfig.MID_LINE_X - 40f
                        } else {
                            blueBase.x + 190f
                        }
                        val approachY = if (tank.x > GameConfig.MID_LINE_X + 120f) {
                            (GameConfig.WORLD_HEIGHT * 0.5f + laneOffset).coerceIn(220f, GameConfig.WORLD_HEIGHT - 220f)
                        } else {
                            blueBase.y + laneOffset * 0.45f
                        }
                        tank.aiTargetX = approachX
                        tank.aiTargetY = approachY
                    }
                }
            }
        }

        val targetTank = findTankById(tanks, tank.aiTargetTankId)
        val aimX: Float
        val aimY: Float
        val hasFireTarget: Boolean
        val targetDist: Float

        if (targetTank != null && targetTank.alive) {
            aimX = targetTank.x
            aimY = targetTank.y
            targetDist = hypot(aimX - tank.x, aimY - tank.y)
            hasFireTarget = targetDist <= tank.attackRange
        } else if (!blueBase.destroyed && hypot(blueBase.x - tank.x, blueBase.y - tank.y) <= tank.attackRange + blueBase.radius) {
            aimX = blueBase.x
            aimY = blueBase.y
            targetDist = hypot(aimX - tank.x, aimY - tank.y)
            hasFireTarget = true
        } else {
            aimX = tank.aiTargetX
            aimY = tank.aiTargetY
            targetDist = hypot(aimX - tank.x, aimY - tank.y)
            hasFireTarget = false
        }

        val desiredTurretAngle = atan2(aimY - tank.y, aimX - tank.x)
        tank.turretAngle = CollisionSystem.moveAngleToward(tank.turretAngle, desiredTurretAngle, 3.1f * dt)

        if (hasFireTarget && tank.fireTimer <= 0f) {
            val aimError = abs(CollisionSystem.normalizeAngle(desiredTurretAngle - tank.turretAngle))
            if (aimError < 0.25f) {
                onFire(tank)
            }
        }

        val stopDist = when {
            targetTank != null && targetTank.alive -> if (tank.role == TankRole.ENEMY_HEAVY) 250f else 190f
            tank.aiTargetBase && !blueBase.destroyed &&
                hypot(blueBase.x - tank.x, blueBase.y - tank.y) <= tank.attackRange + blueBase.radius -> 210f + blueBase.radius
            else -> 40f
        }
        val shouldMove = if (targetTank != null && targetTank.alive) {
            targetDist > stopDist
        } else {
            hypot(tank.aiTargetX - tank.x, tank.aiTargetY - tank.y) > stopDist
        }

        driveTankWithAvoidance(
            tank = tank,
            goalX = if (targetTank != null && targetTank.alive) targetTank.x else tank.aiTargetX,
            goalY = if (targetTank != null && targetTank.alive) targetTank.y else tank.aiTargetY,
            shouldMove = shouldMove,
            strafe = hasFireTarget && tank.role != TankRole.ENEMY_HEAVY,
            obstacles = obstacles,
            tanks = tanks,
            dt = dt
        )
    }

    private fun driveTankWithAvoidance(
        tank: Tank,
        goalX: Float,
        goalY: Float,
        shouldMove: Boolean,
        strafe: Boolean,
        obstacles: List<Obstacle>,
        tanks: List<Tank>,
        dt: Float
    ) {
        // Stuck detection
        if (shouldMove) {
            tank.stuckCheckTimer += dt
            if (tank.stuckCheckTimer >= 1.15f) {
                val moved = hypot(tank.x - tank.lastCheckX, tank.y - tank.lastCheckY)
                if (moved < 24f) {
                    tank.escapeTimer = 0.65f
                    tank.aiStrafeSign = -tank.aiStrafeSign
                    tank.escapeAngle = tank.hullAngle + tank.aiStrafeSign * (1.3f + rng.nextFloat() * 0.7f)
                }
                tank.lastCheckX = tank.x
                tank.lastCheckY = tank.y
                tank.stuckCheckTimer = 0f
            }
        } else {
            tank.stuckCheckTimer = 0f
            tank.lastCheckX = tank.x
            tank.lastCheckY = tank.y
        }

        if (tank.escapeTimer > 0f) {
            tank.escapeTimer -= dt
            tank.hullAngle = CollisionSystem.moveAngleToward(tank.hullAngle, tank.escapeAngle, tank.turnRate * dt)
            val step = tank.speed * 0.85f * dt
            tank.x += cos(tank.hullAngle) * step
            tank.y += sin(tank.hullAngle) * step
            tank.treadOffset += step
            tank.currentMoveAmount = 0.85f
            return
        }

        if (!shouldMove && !strafe) {
            tank.currentMoveAmount = 0f
            return
        }

        val rawAngle = if (shouldMove) {
            atan2(goalY - tank.y, goalX - tank.x)
        } else {
            // Subtle tactical strafe while firing
            atan2(goalY - tank.y, goalX - tank.x) + tank.aiStrafeSign * 1.45f
        }
        val steerAngle = CollisionSystem.computeAvoidanceAngle(tank, rawAngle, obstacles, tanks, steerScratch)
        tank.hullAngle = CollisionSystem.moveAngleToward(tank.hullAngle, steerAngle, tank.turnRate * dt)

        val moveFactor = if (shouldMove) 1.0f else 0.36f
        val step = tank.speed * moveFactor * dt
        tank.x += cos(tank.hullAngle) * step
        tank.y += sin(tank.hullAngle) * step
        tank.treadOffset += step
        tank.currentMoveAmount = moveFactor
    }

    private fun findNearestEnemyToPoint(
        x: Float,
        y: Float,
        maxRange: Float,
        selfTeam: Team,
        tanks: List<Tank>
    ): Tank? {
        var best: Tank? = null
        var bestDistSq = maxRange * maxRange
        for (i in tanks.indices) {
            val t = tanks[i]
            if (!t.alive || t.team == selfTeam) continue
            val dx = t.x - x
            val dy = t.y - y
            val dSq = dx * dx + dy * dy
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                best = t
            }
        }
        return best
    }

    private fun findTankById(tanks: List<Tank>, id: Int): Tank? {
        if (id < 0) return null
        for (i in tanks.indices) {
            val t = tanks[i]
            if (t.id == id) return t
        }
        return null
    }
}
