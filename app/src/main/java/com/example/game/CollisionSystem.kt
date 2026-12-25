package com.example.game

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Allocation-free collision resolution, separation steering, and line-of-sight utilities.
 */
object CollisionSystem {

    fun normalizeAngle(angle: Float): Float {
        var a = angle
        val twoPi = (2.0 * PI).toFloat()
        val pi = PI.toFloat()
        while (a > pi) a -= twoPi
        while (a < -pi) a += twoPi
        return a
    }

    fun moveAngleToward(current: Float, target: Float, maxDelta: Float): Float {
        val diff = normalizeAngle(target - current)
        return when {
            diff > maxDelta -> current + maxDelta
            diff < -maxDelta -> current - maxDelta
            else -> target
        }
    }

    fun resolveTankWorldBounds(tank: Tank) {
        val pad = tank.radius + 18f
        if (tank.x < pad) tank.x = pad
        if (tank.x > GameConfig.WORLD_WIDTH - pad) tank.x = GameConfig.WORLD_WIDTH - pad
        if (tank.y < pad) tank.y = pad
        if (tank.y > GameConfig.WORLD_HEIGHT - pad) tank.y = GameConfig.WORLD_HEIGHT - pad
    }

    fun resolveTankVsBase(tank: Tank, base: BaseStructure) {
        val minDist = tank.radius + base.radius
        val dx = tank.x - base.x
        val dy = tank.y - base.y
        val distSq = dx * dx + dy * dy
        if (distSq < minDist * minDist && distSq > 0.0001f) {
            val dist = kotlin.math.sqrt(distSq)
            val push = minDist - dist
            val nx = dx / dist
            val ny = dy / dist
            tank.x += nx * push
            tank.y += ny * push
        }
    }

    fun resolveTankVsObstacles(tank: Tank, obstacles: List<Obstacle>) {
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (!obs.blocksMovement) continue
            if (obs.type == ObstacleType.ROCK) {
                val minDist = tank.radius + obs.radius * 0.88f
                val dx = tank.x - obs.x
                val dy = tank.y - obs.y
                val distSq = dx * dx + dy * dy
                if (distSq < minDist * minDist && distSq > 0.0001f) {
                    val dist = kotlin.math.sqrt(distSq)
                    val push = minDist - dist
                    tank.x += (dx / dist) * push
                    tank.y += (dy / dist) * push
                }
            } else {
                // Axis-aligned bounding box push-out
                val closestX = tank.x.coerceIn(obs.x - obs.halfW, obs.x + obs.halfW)
                val closestY = tank.y.coerceIn(obs.y - obs.halfH, obs.y + obs.halfH)
                val dx = tank.x - closestX
                val dy = tank.y - closestY
                val distSq = dx * dx + dy * dy
                if (distSq < tank.radius * tank.radius) {
                    if (distSq > 0.0001f) {
                        val dist = kotlin.math.sqrt(distSq)
                        val push = tank.radius - dist
                        tank.x += (dx / dist) * push
                        tank.y += (dy / dist) * push
                    } else {
                        // Inside box fallback: eject along shortest axis
                        val left = (tank.x - (obs.x - obs.halfW))
                        val right = ((obs.x + obs.halfW) - tank.x)
                        val top = (tank.y - (obs.y - obs.halfH))
                        val bottom = ((obs.y + obs.halfH) - tank.y)
                        val m = minOf(left, right, top, bottom)
                        when (m) {
                            left -> tank.x = obs.x - obs.halfW - tank.radius
                            right -> tank.x = obs.x + obs.halfW + tank.radius
                            top -> tank.y = obs.y - obs.halfH - tank.radius
                            else -> tank.y = obs.y + obs.halfH + tank.radius
                        }
                    }
                }
            }
        }
    }

    fun resolveTankVsTank(tanks: List<Tank>) {
        val count = tanks.size
        for (i in 0 until count) {
            val a = tanks[i]
            if (!a.alive) continue
            for (j in i + 1 until count) {
                val b = tanks[j]
                if (!b.alive) continue
                val minDist = a.radius + b.radius + 2f
                val dx = b.x - a.x
                val dy = b.y - a.y
                val distSq = dx * dx + dy * dy
                if (distSq < minDist * minDist && distSq > 0.0001f) {
                    val dist = kotlin.math.sqrt(distSq)
                    val overlap = (minDist - dist) * 0.5f
                    val nx = dx / dist
                    val ny = dy / dist
                    a.x -= nx * overlap
                    a.y -= ny * overlap
                    b.x += nx * overlap
                    b.y += ny * overlap
                }
            }
        }
    }

    fun projectileHitsObstacle(p: Projectile, obs: Obstacle): Boolean {
        if (!obs.blocksProjectiles) return false
        return if (obs.type == ObstacleType.ROCK) {
            val dx = p.x - obs.x
            val dy = p.y - obs.y
            val r = p.radius + obs.radius * 0.85f
            dx * dx + dy * dy <= r * r
        } else {
            val closestX = p.x.coerceIn(obs.x - obs.halfW, obs.x + obs.halfW)
            val closestY = p.y.coerceIn(obs.y - obs.halfH, obs.y + obs.halfH)
            val dx = p.x - closestX
            val dy = p.y - closestY
            dx * dx + dy * dy <= p.radius * p.radius
        }
    }

    fun projectileHitsTank(p: Projectile, tank: Tank): Boolean {
        if (!tank.alive) return false
        if (p.ownerId == tank.id) return false
        if (!GameConfig.FRIENDLY_FIRE_ENABLED && p.team == tank.team) return false
        val dx = p.x - tank.x
        val dy = p.y - tank.y
        val r = p.radius + tank.radius * 0.92f
        return dx * dx + dy * dy <= r * r
    }

    fun projectileHitsBase(p: Projectile, base: BaseStructure): Boolean {
        if (base.destroyed || p.team == base.team) return false
        val dx = p.x - base.x
        val dy = p.y - base.y
        val r = p.radius + base.radius * 0.95f
        return dx * dx + dy * dy <= r * r
    }

    /**
     * Computes a lightweight repulsion vector from nearby blocking obstacles and tanks
     * so AI units smoothly steer around walls and avoid piling up.
     */
    fun computeAvoidanceAngle(
        self: Tank,
        desiredAngle: Float,
        obstacles: List<Obstacle>,
        tanks: List<Tank>,
        outVec: FloatArray
    ): Float {
        var fx = cos(desiredAngle)
        var fy = sin(desiredAngle)

        val lookDist = 92f
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (!obs.blocksMovement) continue
            val dx = self.x - obs.x
            val dy = self.y - obs.y
            val dist = hypot(dx, dy)
            val threshold = obs.radius + self.radius + lookDist
            if (dist in 0.01f..threshold) {
                val strength = ((threshold - dist) / threshold) * 2.4f
                fx += (dx / dist) * strength
                fy += (dy / dist) * strength
            }
        }

        for (i in tanks.indices) {
            val other = tanks[i]
            if (!other.alive || other.id == self.id) continue
            val dx = self.x - other.x
            val dy = self.y - other.y
            val dist = hypot(dx, dy)
            val threshold = self.radius + other.radius + 54f
            if (dist in 0.01f..threshold) {
                val strength = ((threshold - dist) / threshold) * 1.9f
                fx += (dx / dist) * strength
                fy += (dy / dist) * strength
            }
        }

        outVec[0] = fx
        outVec[1] = fy
        return if (fx * fx + fy * fy > 0.001f) atan2(fy, fx) else desiredAngle
    }
}
