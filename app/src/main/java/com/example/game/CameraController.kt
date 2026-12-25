package com.example.game

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Smoothly follows the player tank across the large battlefield, clamps to world bounds,
 * and applies damped screen shake on cannon fire and explosions.
 */
class CameraController {
    var x: Float = GameConfig.BLUE_BASE_X + 180f
        private set
    var y: Float = GameConfig.BLUE_BASE_Y
        private set

    var viewWidth: Float = 1280f
        private set
    var viewHeight: Float = 720f
        private set

    private var shakeIntensity: Float = 0f
    private var shakeOffsetX: Float = 0f
    private var shakeOffsetY: Float = 0f
    private val rng = Random(7)

    fun setViewport(width: Float, height: Float) {
        if (width > 0f && height > 0f) {
            viewWidth = width
            viewHeight = height
            clamp()
        }
    }

    fun snapTo(worldX: Float, worldY: Float) {
        x = worldX
        y = worldY
        shakeIntensity = 0f
        shakeOffsetX = 0f
        shakeOffsetY = 0f
        clamp()
    }

    fun addShake(amount: Float) {
        shakeIntensity = (shakeIntensity + amount).coerceAtMost(18f)
    }

    fun update(targetX: Float, targetY: Float, targetAngle: Float, dt: Float) {
        // Slight look-ahead in facing direction so player sees oncoming threats
        val lookAheadX = targetX + cos(targetAngle) * 55f
        val lookAheadY = targetY + sin(targetAngle) * 55f
        val smooth = 1f - kotlin.math.exp(-6.2f * dt)
        x += (lookAheadX - x) * smooth
        y += (lookAheadY - y) * smooth
        clamp()

        if (shakeIntensity > 0.1f) {
            shakeOffsetX = (rng.nextFloat() * 2f - 1f) * shakeIntensity
            shakeOffsetY = (rng.nextFloat() * 2f - 1f) * shakeIntensity
            shakeIntensity *= kotlin.math.exp(-12f * dt)
        } else {
            shakeIntensity = 0f
            shakeOffsetX = 0f
            shakeOffsetY = 0f
        }
    }

    private fun clamp() {
        val halfW = viewWidth * 0.5f
        val halfH = viewHeight * 0.5f
        x = if (GameConfig.WORLD_WIDTH <= viewWidth) {
            GameConfig.WORLD_WIDTH * 0.5f
        } else {
            x.coerceIn(halfW, GameConfig.WORLD_WIDTH - halfW)
        }
        y = if (GameConfig.WORLD_HEIGHT <= viewHeight) {
            GameConfig.WORLD_HEIGHT * 0.5f
        } else {
            y.coerceIn(halfH, GameConfig.WORLD_HEIGHT - halfH)
        }
    }

    val left: Float get() = x - viewWidth * 0.5f + shakeOffsetX
    val top: Float get() = y - viewHeight * 0.5f + shakeOffsetY
    val right: Float get() = left + viewWidth
    val bottom: Float get() = top + viewHeight
}
