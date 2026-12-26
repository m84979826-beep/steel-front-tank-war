package com.example.game

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.data.GraphicsQuality
import kotlin.math.cos
import kotlin.math.sin

/**
 * Allocation-free top-down 2D Canvas renderer for Steel Front: Tank War.
 * Pre-allocates all Paint, RectF, and DashPathEffect instances for smooth 60 FPS
 * even on older 2 GB RAM devices.
 */
class GameRenderer {

    private val grassPaint = Paint().apply { color = Color.rgb(55, 70, 46) }
    private val grassTileAlt = Paint().apply { color = Color.rgb(50, 64, 42) }
    private val grassGridLine = Paint().apply {
        color = Color.argb(26, 20, 28, 18)
        strokeWidth = 2f
    }
    private val blueZonePaint = Paint().apply { color = Color.argb(32, 47, 142, 255) }
    private val redZonePaint = Paint().apply { color = Color.argb(32, 229, 57, 53) }
    private val borderLinePaint = Paint().apply {
        color = Color.argb(120, 229, 169, 59)
        strokeWidth = 4f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(22f, 18f), 0f)
    }
    private val worldBorderPaint = Paint().apply {
        color = Color.rgb(180, 130, 50)
        strokeWidth = 10f
        style = Paint.Style.STROKE
    }

    private val roadShoulderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(92, 77, 56)
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val roadFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(122, 104, 78)
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val roadCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(75, 220, 200, 155)
        strokeWidth = 3f
        pathEffect = DashPathEffect(floatArrayOf(24f, 22f), 0f)
        style = Paint.Style.STROKE
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(85, 10, 12, 10)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 20f
        textAlign = Paint.Align.CENTER
    }
    private val minimapLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 230, 236, 242)
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    private val rect = RectF()
    private val minimapRect = RectF()
    private val vignettePaint = Paint().apply { style = Paint.Style.FILL }
    private var lastQualityLevel = -1
    private var lastVignetteW = -1
    private var lastVignetteH = -1

    // Cached team palettes
    private val blueHull = Color.rgb(42, 114, 210)
    private val blueHullDark = Color.rgb(24, 68, 134)
    private val blueTurret = Color.rgb(66, 152, 248)
    private val redHull = Color.rgb(196, 48, 48)
    private val redHullDark = Color.rgb(120, 26, 28)
    private val redTurret = Color.rgb(232, 74, 70)
    private val playerAccent = Color.rgb(235, 185, 62)

    private fun applyQuality(quality: GraphicsQuality) {
        if (quality.level == lastQualityLevel) return
        lastQualityLevel = quality.level
        val aa = quality.useAntiAlias
        roadShoulderPaint.isAntiAlias = aa
        roadFillPaint.isAntiAlias = aa
        roadCenterPaint.isAntiAlias = aa
        fillPaint.isAntiAlias = aa
        strokePaint.isAntiAlias = aa
        shadowPaint.isAntiAlias = aa
        textPaint.isAntiAlias = aa
        minimapLabelPaint.isAntiAlias = aa
        shadowPaint.color = if (quality == GraphicsQuality.HIGH) {
            Color.argb(102, 8, 10, 8)
        } else {
            Color.argb(72, 10, 12, 10)
        }
    }

    fun render(canvas: Canvas, engine: GameEngine, viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) return

        val quality = engine.quality
        applyQuality(quality)
        val cam = engine.camera
        cam.setViewport(viewW.toFloat(), viewH.toFloat())

        val camLeft = cam.left
        val camTop = cam.top
        val camRight = cam.right
        val camBottom = cam.bottom

        canvas.drawColor(Color.rgb(24, 30, 22))

        canvas.save()
        canvas.translate(-camLeft, -camTop)

        drawTerrain(canvas, engine.battlefield, camLeft, camTop, camRight, camBottom, quality.drawDecorDetails)
        drawRoads(canvas, engine.battlefield, quality.drawDecorDetails)
        drawDecals(canvas, engine.battlefield, camLeft, camTop, camRight, camBottom, quality.drawDecorDetails)

        synchronized(engine.stateLock) {
            if (quality.maxTrackMarks > 0) {
                drawTrackMarks(canvas, engine.trackMarks, camLeft, camTop, camRight, camBottom)
            }
            drawBase(canvas, engine.blueBase, quality.drawShadows, quality.drawHazardRings)
            drawBase(canvas, engine.redBase, quality.drawShadows, quality.drawHazardRings)
            drawObstaclesGround(canvas, engine.battlefield.obstacles, camLeft, camTop, camRight, camBottom, quality.drawShadows)

            // Draw tanks
            for (i in engine.tanks.indices) {
                val t = engine.tanks[i]
                if (!t.alive) continue
                if (t.x + 60f < camLeft || t.x - 60f > camRight || t.y + 60f < camTop || t.y - 60f > camBottom) continue
                drawTank(canvas, t, quality)
            }

            // Draw projectiles & tracer trails
            drawProjectiles(canvas, engine.projectiles, camLeft, camTop, camRight, camBottom, quality)

            // Draw tree canopies scaled by graphics quality
            when {
                quality.drawCanopyPass -> drawTreeCanopies(
                    canvas, engine.battlefield.obstacles, camLeft, camTop, camRight, camBottom,
                    alpha = 205, drawShadows = true, layered = true
                )
                quality.drawShadows -> drawTreeCanopies(
                    canvas, engine.battlefield.obstacles, camLeft, camTop, camRight, camBottom,
                    alpha = 238, drawShadows = true, layered = true
                )
                else -> drawTreeCanopies(
                    canvas, engine.battlefield.obstacles, camLeft, camTop, camRight, camBottom,
                    alpha = 255, drawShadows = false, layered = false
                )
            }

            // Draw explosions, smoke, sparks
            drawParticles(canvas, engine.particles, camLeft, camTop, camRight, camBottom)

            // Floating damage/score numbers
            if (quality.drawFloatingText) {
                drawFloatingTexts(canvas, engine.floatingTexts, camLeft, camTop, camRight, camBottom)
            }

            // World perimeter border
            canvas.drawRect(8f, 8f, GameConfig.WORLD_WIDTH - 8f, GameConfig.WORLD_HEIGHT - 8f, worldBorderPaint)

            canvas.restore()

            // Subtle battlefield vignette on HIGH quality only
            if (quality.drawVignette) {
                drawVignette(canvas, viewW, viewH)
            }

            // Screen-space fixed tactical minimap (top-center-right below compact HUD)
            drawMinimap(canvas, engine, viewW, viewH)
        }
    }

    private fun drawVignette(canvas: Canvas, viewW: Int, viewH: Int) {
        if (viewW != lastVignetteW || viewH != lastVignetteH) {
            lastVignetteW = viewW
            lastVignetteH = viewH
            val cx = viewW * 0.5f
            val cy = viewH * 0.5f
            val r = maxOf(viewW, viewH) * 0.68f
            vignettePaint.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(105, 8, 12, 16)),
                floatArrayOf(0f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, viewW.toFloat(), viewH.toFloat(), vignettePaint)
    }

    private fun drawTerrain(
        canvas: Canvas,
        bf: BattlefieldData,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float,
        detailed: Boolean
    ) {
        canvas.drawRect(0f, 0f, bf.width, bf.height, grassPaint)

        // Subtle checkerboard grass mowing patches for clear motion perception while scrolling
        val tile = 160f
        val startCol = (camLeft / tile).toInt().coerceAtLeast(0)
        val endCol = (camRight / tile).toInt().coerceAtMost((bf.width / tile).toInt())
        val startRow = (camTop / tile).toInt().coerceAtLeast(0)
        val endRow = (camBottom / tile).toInt().coerceAtMost((bf.height / tile).toInt())

        for (r in startRow..endRow) {
            for (c in startCol..endCol) {
                if ((r + c) and 1 == 0) {
                    val x = c * tile
                    val y = r * tile
                    canvas.drawRect(x, y, x + tile, y + tile, grassTileAlt)
                }
            }
        }

        // Territory zone washes
        canvas.drawRect(0f, 0f, 760f, bf.height, blueZonePaint)
        canvas.drawRect(bf.width - 760f, 0f, bf.width, bf.height, redZonePaint)

        // Center contested line
        canvas.drawLine(GameConfig.MID_LINE_X, 20f, GameConfig.MID_LINE_X, bf.height - 20f, borderLinePaint)

        if (detailed) {
            // Subtle tactical map grid
            val g = 320f
            val gxStart = ((camLeft / g).toInt() * g).coerceAtLeast(0f)
            var gx = gxStart
            while (gx <= camRight && gx <= bf.width) {
                canvas.drawLine(gx, camTop.coerceAtLeast(0f), gx, camBottom.coerceAtMost(bf.height), grassGridLine)
                gx += g
            }
            val gyStart = ((camTop / g).toInt() * g).coerceAtLeast(0f)
            var gy = gyStart
            while (gy <= camBottom && gy <= bf.height) {
                canvas.drawLine(camLeft.coerceAtLeast(0f), gy, camRight.coerceAtMost(bf.width), gy, grassGridLine)
                gy += g
            }
        }
    }

    private fun drawRoads(canvas: Canvas, bf: BattlefieldData, detailed: Boolean) {
        for (i in bf.roads.indices) {
            val r = bf.roads[i]
            roadShoulderPaint.strokeWidth = r.width + 18f
            canvas.drawLine(r.x1, r.y1, r.x2, r.y2, roadShoulderPaint)
        }
        for (i in bf.roads.indices) {
            val r = bf.roads[i]
            roadFillPaint.strokeWidth = r.width
            canvas.drawLine(r.x1, r.y1, r.x2, r.y2, roadFillPaint)
        }
        if (detailed) {
            for (i in bf.roads.indices) {
                val r = bf.roads[i]
                canvas.drawLine(r.x1, r.y1, r.x2, r.y2, roadCenterPaint)
            }
        }
    }

    private fun drawDecals(
        canvas: Canvas,
        bf: BattlefieldData,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float,
        detailed: Boolean
    ) {
        if (!detailed) return
        for (i in bf.decals.indices) {
            val d = bf.decals[i]
            if (d.x + d.radius < camLeft || d.x - d.radius > camRight ||
                d.y + d.radius < camTop || d.y - d.radius > camBottom
            ) continue
            when (d.type) {
                DecalType.CRATER -> {
                    fillPaint.color = Color.argb(120, 56, 46, 34)
                    canvas.drawCircle(d.x, d.y, d.radius, fillPaint)
                    fillPaint.color = Color.argb(135, 34, 28, 22)
                    canvas.drawCircle(d.x, d.y, d.radius * 0.62f, fillPaint)
                }
                DecalType.SCORCH -> {
                    fillPaint.color = Color.argb(90, 26, 26, 26)
                    canvas.drawCircle(d.x, d.y, d.radius * 0.9f, fillPaint)
                }
                DecalType.OIL -> {
                    fillPaint.color = Color.argb(72, 18, 24, 26)
                    canvas.drawOval(d.x - d.radius, d.y - d.radius * 0.6f, d.x + d.radius, d.y + d.radius * 0.6f, fillPaint)
                }
            }
        }
    }

    private fun drawTrackMarks(
        canvas: Canvas,
        marks: Array<TrackMark>,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float
    ) {
        fillPaint.color = Color.argb(66, 36, 30, 22)
        for (i in marks.indices) {
            val m = marks[i]
            if (!m.active) continue
            if (m.x + 24f < camLeft || m.x - 24f > camRight || m.y + 24f < camTop || m.y - 24f > camBottom) continue
            canvas.save()
            canvas.translate(m.x, m.y)
            canvas.rotate(Math.toDegrees(m.angle.toDouble()).toFloat())
            canvas.drawRect(-6f, -m.halfTrackWidth - 3f, 6f, -m.halfTrackWidth + 3f, fillPaint)
            canvas.drawRect(-6f, m.halfTrackWidth - 3f, 6f, m.halfTrackWidth + 3f, fillPaint)
            canvas.restore()
        }
    }

    private fun drawBase(canvas: Canvas, base: BaseStructure, shadows: Boolean, hazardRings: Boolean) {
        val bx = base.x
        val by = base.y
        val r = base.radius
        val isBlue = base.team == Team.BLUE
        val teamPrimary = if (isBlue) Color.rgb(47, 142, 255) else Color.rgb(229, 57, 53)
        val teamDark = if (isBlue) Color.rgb(20, 56, 102) else Color.rgb(98, 24, 26)

        // Reinforced concrete apron
        fillPaint.color = Color.rgb(74, 80, 84)
        canvas.drawCircle(bx, by, r + 52f, fillPaint)
        strokePaint.color = teamPrimary
        strokePaint.strokeWidth = 5f
        canvas.drawCircle(bx, by, r + 48f, strokePaint)

        // Hazard perimeter tick ring (skipped on LOW quality)
        if (hazardRings) {
            strokePaint.color = Color.argb(120, 230, 180, 60)
            strokePaint.strokeWidth = 3f
            canvas.drawCircle(bx, by, r + 24f, strokePaint)
        }

        if (shadows) {
            canvas.drawCircle(bx + 8f, by + 10f, r, shadowPaint)
        }

        if (base.destroyed) {
            // Scorched rubble ruin
            fillPaint.color = Color.rgb(38, 36, 36)
            canvas.drawCircle(bx, by, r * 0.92f, fillPaint)
            fillPaint.color = Color.rgb(24, 22, 22)
            canvas.drawCircle(bx - 14f, by + 8f, r * 0.5f, fillPaint)
            canvas.drawCircle(bx + 18f, by - 14f, r * 0.35f, fillPaint)
            return
        }

        // Octagonal-like armored command fortress
        fillPaint.color = if (base.hitFlash > 0.1f) Color.WHITE else Color.rgb(92, 100, 108)
        canvas.drawCircle(bx, by, r, fillPaint)
        strokePaint.color = Color.rgb(34, 38, 42)
        strokePaint.strokeWidth = 5f
        canvas.drawCircle(bx, by, r, strokePaint)

        // Four corner armor bastions
        fillPaint.color = teamDark
        rect.set(bx - r * 0.66f, by - r * 0.66f, bx + r * 0.66f, by + r * 0.66f)
        canvas.drawRoundRect(rect, 18f, 18f, fillPaint)

        fillPaint.color = teamPrimary
        rect.set(bx - r * 0.48f, by - r * 0.48f, bx + r * 0.48f, by + r * 0.48f)
        canvas.drawRoundRect(rect, 12f, 12f, fillPaint)

        // Command bunker roof
        fillPaint.color = Color.rgb(52, 58, 66)
        canvas.drawCircle(bx, by, r * 0.36f, fillPaint)
        strokePaint.color = Color.rgb(180, 194, 206)
        strokePaint.strokeWidth = 3f
        canvas.drawCircle(bx, by, r * 0.36f, strokePaint)

        // Rotating radar dish
        canvas.save()
        canvas.translate(bx, by)
        canvas.rotate(Math.toDegrees(base.radarAngle.toDouble()).toFloat())
        fillPaint.color = Color.rgb(220, 230, 240)
        canvas.drawRect(-26f, -4f, 26f, 4f, fillPaint)
        fillPaint.color = teamPrimary
        canvas.drawCircle(0f, 0f, 8f, fillPaint)
        canvas.restore()

        // World-space health bar above base
        val barW = 148f
        val barH = 12f
        val barX = bx - barW * 0.5f
        val barY = by - r - 38f
        fillPaint.color = Color.argb(210, 16, 20, 24)
        rect.set(barX - 2f, barY - 2f, barX + barW + 2f, barY + barH + 2f)
        canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
        val ratio = (base.hp / base.maxHp).coerceIn(0f, 1f)
        fillPaint.color = teamPrimary
        rect.set(barX, barY, barX + barW * ratio, barY + barH)
        canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
    }

    private fun drawObstaclesGround(
        canvas: Canvas,
        obstacles: List<Obstacle>,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float,
        shadows: Boolean
    ) {
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (obs.type == ObstacleType.TREE) continue
            if (obs.x + obs.radius + 20f < camLeft || obs.x - obs.radius - 20f > camRight ||
                obs.y + obs.radius + 20f < camTop || obs.y - obs.radius - 20f > camBottom
            ) continue

            when (obs.type) {
                ObstacleType.WALL -> {
                    if (shadows) {
                        rect.set(obs.x - obs.halfW + 6f, obs.y - obs.halfH + 7f, obs.x + obs.halfW + 6f, obs.y + obs.halfH + 7f)
                        canvas.drawRoundRect(rect, 4f, 4f, shadowPaint)
                    }
                    fillPaint.color = Color.rgb(98, 105, 112)
                    rect.set(obs.x - obs.halfW, obs.y - obs.halfH, obs.x + obs.halfW, obs.y + obs.halfH)
                    canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
                    strokePaint.color = Color.rgb(52, 56, 62)
                    strokePaint.strokeWidth = 3f
                    canvas.drawRoundRect(rect, 4f, 4f, strokePaint)
                    // Bevel highlight cap
                    fillPaint.color = Color.rgb(124, 132, 140)
                    rect.set(obs.x - obs.halfW + 5f, obs.y - obs.halfH + 5f, obs.x + obs.halfW - 5f, obs.y + obs.halfH - 5f)
                    canvas.drawRect(rect, fillPaint)
                }

                ObstacleType.SANDBAG -> {
                    if (shadows) {
                        rect.set(obs.x - obs.halfW + 4f, obs.y - obs.halfH + 5f, obs.x + obs.halfW + 4f, obs.y + obs.halfH + 5f)
                        canvas.drawRoundRect(rect, 9f, 9f, shadowPaint)
                    }
                    fillPaint.color = Color.rgb(148, 128, 92)
                    rect.set(obs.x - obs.halfW, obs.y - obs.halfH, obs.x + obs.halfW, obs.y + obs.halfH)
                    canvas.drawRoundRect(rect, 10f, 10f, fillPaint)
                    strokePaint.color = Color.rgb(92, 76, 52)
                    strokePaint.strokeWidth = 3f
                    canvas.drawRoundRect(rect, 10f, 10f, strokePaint)
                }

                ObstacleType.BUNKER -> {
                    if (shadows) {
                        rect.set(obs.x - obs.halfW + 8f, obs.y - obs.halfH + 9f, obs.x + obs.halfW + 8f, obs.y + obs.halfH + 9f)
                        canvas.drawRoundRect(rect, 8f, 8f, shadowPaint)
                    }
                    fillPaint.color = Color.rgb(86, 92, 88)
                    rect.set(obs.x - obs.halfW, obs.y - obs.halfH, obs.x + obs.halfW, obs.y + obs.halfH)
                    canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                    strokePaint.color = Color.rgb(42, 46, 44)
                    strokePaint.strokeWidth = 4f
                    canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
                    fillPaint.color = Color.rgb(112, 118, 114)
                    rect.set(obs.x - obs.halfW + 10f, obs.y - obs.halfH + 10f, obs.x + obs.halfW - 10f, obs.y + obs.halfH - 10f)
                    canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
                    fillPaint.color = Color.rgb(36, 40, 38)
                    canvas.drawCircle(obs.x, obs.y, 10f, fillPaint)
                }

                ObstacleType.ROCK -> {
                    if (shadows) {
                        canvas.drawCircle(obs.x + 5f, obs.y + 6f, obs.radius, shadowPaint)
                    }
                    fillPaint.color = Color.rgb(104, 102, 96)
                    canvas.drawCircle(obs.x, obs.y, obs.radius, fillPaint)
                    fillPaint.color = Color.rgb(130, 128, 120)
                    canvas.drawCircle(obs.x - obs.radius * 0.2f, obs.y - obs.radius * 0.2f, obs.radius * 0.65f, fillPaint)
                    strokePaint.color = Color.rgb(66, 64, 58)
                    strokePaint.strokeWidth = 3f
                    canvas.drawCircle(obs.x, obs.y, obs.radius, strokePaint)
                }

                ObstacleType.TREE -> Unit
            }
        }
    }

    private fun drawTreeCanopies(
        canvas: Canvas,
        obstacles: List<Obstacle>,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float,
        alpha: Int,
        drawShadows: Boolean,
        layered: Boolean
    ) {
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (obs.type != ObstacleType.TREE) continue
            if (obs.x + obs.radius + 12f < camLeft || obs.x - obs.radius - 12f > camRight ||
                obs.y + obs.radius + 12f < camTop || obs.y - obs.radius - 12f > camBottom
            ) continue

            if (drawShadows) {
                fillPaint.color = Color.argb(65, 10, 16, 10)
                canvas.drawCircle(obs.x + 7f, obs.y + 8f, obs.radius * 0.96f, fillPaint)
            }

            // Outer foliage
            fillPaint.color = Color.argb(alpha, 38, 66, 36)
            canvas.drawCircle(obs.x, obs.y, obs.radius, fillPaint)

            if (layered) {
                // Mid sunlit foliage cluster
                fillPaint.color = Color.argb(alpha, 56, 92, 48)
                canvas.drawCircle(obs.x - obs.radius * 0.18f, obs.y - obs.radius * 0.18f, obs.radius * 0.7f, fillPaint)

                // Highlight crown
                fillPaint.color = Color.argb((alpha * 0.85f).toInt(), 78, 118, 62)
                canvas.drawCircle(obs.x - obs.radius * 0.25f, obs.y - obs.radius * 0.26f, obs.radius * 0.38f, fillPaint)
            }
        }
    }

    private fun drawTank(canvas: Canvas, t: Tank, quality: GraphicsQuality) {
        val shadows = quality.drawShadows
        val r = t.radius
        val isBlue = t.team == Team.BLUE
        val isPlayer = t.role == TankRole.PLAYER
        val isHeavy = t.role == TankRole.ENEMY_HEAVY
        val hullColor = when {
            t.hitFlash > 0.25f -> Color.WHITE
            isBlue -> blueHull
            else -> redHull
        }
        val hullDark = if (isBlue) blueHullDark else redHullDark
        val turretColor = when {
            t.hitFlash > 0.25f -> Color.rgb(245, 245, 245)
            isBlue -> blueTurret
            else -> redTurret
        }

        // Player tactical ground halo ring
        if (isPlayer) {
            strokePaint.color = Color.argb(170, 235, 185, 62)
            strokePaint.strokeWidth = 3f
            canvas.drawCircle(t.x, t.y, r + 9f, strokePaint)
        }

        // Shadow
        if (shadows) {
            canvas.save()
            canvas.translate(t.x + 5f, t.y + 6f)
            canvas.rotate(Math.toDegrees(t.hullAngle.toDouble()).toFloat())
            rect.set(-r * 1.05f, -r * 0.88f, r * 1.05f, r * 0.88f)
            canvas.drawRoundRect(rect, 7f, 7f, shadowPaint)
            canvas.restore()
        }

        // Hull & animated tracks
        canvas.save()
        canvas.translate(t.x, t.y)
        canvas.rotate(Math.toDegrees(t.hullAngle.toDouble()).toFloat())

        // Left & right tracks
        fillPaint.color = Color.rgb(34, 38, 42)
        rect.set(-r * 1.08f, -r * 0.90f, r * 1.08f, -r * 0.56f)
        canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
        rect.set(-r * 1.08f, r * 0.56f, r * 1.08f, r * 0.90f)
        canvas.drawRoundRect(rect, 5f, 5f, fillPaint)

        // Animated track cleats (simplified on LOW quality)
        if (quality != GraphicsQuality.LOW) {
            fillPaint.color = Color.rgb(66, 72, 78)
            val phase = ((t.treadOffset % 10f) + 10f) % 10f
            var tx = -r + phase
            while (tx < r - 2f) {
                canvas.drawRect(tx, -r * 0.88f, tx + 3.5f, -r * 0.58f, fillPaint)
                canvas.drawRect(tx, r * 0.58f, tx + 3.5f, r * 0.88f, fillPaint)
                tx += 10f
            }
        }

        // Armored body
        fillPaint.color = hullColor
        rect.set(-r * 0.92f, -r * 0.62f, r * 0.92f, r * 0.62f)
        canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
        strokePaint.color = Color.rgb(20, 24, 28)
        strokePaint.strokeWidth = 2.5f
        canvas.drawRoundRect(rect, 6f, 6f, strokePaint)

        // Rear engine vent & front armor slope
        fillPaint.color = hullDark
        canvas.drawRect(-r * 0.80f, -r * 0.44f, -r * 0.36f, r * 0.44f, fillPaint)
        if (isPlayer) {
            fillPaint.color = playerAccent
            canvas.drawRect(r * 0.60f, -r * 0.48f, r * 0.76f, r * 0.48f, fillPaint)
        } else if (isHeavy) {
            fillPaint.color = Color.rgb(255, 193, 7)
            canvas.drawRect(r * 0.55f, -r * 0.50f, r * 0.72f, r * 0.50f, fillPaint)
        }

        canvas.restore()

        // Turret & cannon
        canvas.save()
        canvas.translate(t.x, t.y)
        canvas.rotate(Math.toDegrees(t.turretAngle.toDouble()).toFloat())

        val barrelLen = if (isHeavy) r * 1.48f else r * 1.32f
        val barrelHalfW = if (isHeavy) 5.5f else 4f
        val recoilOffset = -t.recoil

        // Cannon barrel
        fillPaint.color = Color.rgb(62, 68, 76)
        canvas.drawRect(recoilOffset, -barrelHalfW, barrelLen + recoilOffset, barrelHalfW, fillPaint)
        strokePaint.color = Color.rgb(18, 22, 26)
        strokePaint.strokeWidth = 2f
        canvas.drawRect(recoilOffset, -barrelHalfW, barrelLen + recoilOffset, barrelHalfW, strokePaint)

        // Muzzle brake tip
        fillPaint.color = if (isPlayer) playerAccent else Color.rgb(110, 118, 128)
        canvas.drawRect(barrelLen - 6f + recoilOffset, -barrelHalfW - 1.5f, barrelLen + 2f + recoilOffset, barrelHalfW + 1.5f, fillPaint)

        // Muzzle flash
        if (t.muzzleFlash > 0.1f) {
            fillPaint.color = Color.argb((t.muzzleFlash * 240).toInt().coerceIn(0, 255), 255, 224, 130)
            canvas.drawCircle(barrelLen + 9f, 0f, 12f * t.muzzleFlash, fillPaint)
        }

        // Turret dome
        fillPaint.color = turretColor
        canvas.drawCircle(0f, 0f, r * 0.54f, fillPaint)
        strokePaint.color = Color.rgb(20, 24, 28)
        strokePaint.strokeWidth = 2.5f
        canvas.drawCircle(0f, 0f, r * 0.54f, strokePaint)

        // Hatch
        fillPaint.color = hullDark
        canvas.drawCircle(-r * 0.14f, 0f, r * 0.24f, fillPaint)
        canvas.restore()

        // Mini overhead health bar
        val barW = if (isHeavy) 48f else 40f
        val barH = 5.5f
        val bx = t.x - barW * 0.5f
        val by = t.y - r - 14f
        fillPaint.color = Color.argb(200, 14, 18, 22)
        canvas.drawRect(bx - 1f, by - 1f, bx + barW + 1f, by + barH + 1f, fillPaint)
        val ratio = (t.hp / t.maxHp).coerceIn(0f, 1f)
        fillPaint.color = when {
            isPlayer -> Color.rgb(76, 217, 100)
            isBlue -> Color.rgb(92, 178, 255)
            else -> Color.rgb(255, 84, 84)
        }
        canvas.drawRect(bx, by, bx + barW * ratio, by + barH, fillPaint)
    }

    private fun drawProjectiles(
        canvas: Canvas,
        projectiles: Array<Projectile>,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float,
        quality: GraphicsQuality
    ) {
        for (i in projectiles.indices) {
            val p = projectiles[i]
            if (!p.active) continue
            if (p.x + 36f < camLeft || p.x - 36f > camRight || p.y + 36f < camTop || p.y - 36f > camBottom) continue

            if (p.isExplosive) {
                // Fiery player-exclusive explosive shell
                if (quality.drawTracers) {
                    val trailLen = if (quality == GraphicsQuality.HIGH) 34f else 24f
                    strokePaint.color = Color.argb(215, 255, 110, 32)
                    strokePaint.strokeWidth = p.radius * 1.4f
                    canvas.drawLine(p.x - cos(p.angle) * trailLen, p.y - sin(p.angle) * trailLen, p.x, p.y, strokePaint)
                }
                fillPaint.color = Color.argb(120, 255, 87, 34)
                canvas.drawCircle(p.x, p.y, p.radius * 1.55f, fillPaint)
                fillPaint.color = Color.rgb(255, 214, 64)
                canvas.drawCircle(p.x, p.y, p.radius, fillPaint)
                fillPaint.color = Color.WHITE
                canvas.drawCircle(p.x, p.y, p.radius * 0.48f, fillPaint)
            } else {
                // Normal shell tracer trail (disabled on LOW quality)
                if (quality.drawTracers) {
                    val trailLen = if (quality == GraphicsQuality.HIGH) 24f else 17f
                    strokePaint.color = if (p.team == Team.BLUE) {
                        Color.argb(200, 110, 200, 255)
                    } else {
                        Color.argb(200, 255, 130, 80)
                    }
                    strokePaint.strokeWidth = p.radius * 1.1f
                    canvas.drawLine(p.x - cos(p.angle) * trailLen, p.y - sin(p.angle) * trailLen, p.x, p.y, strokePaint)
                }

                // Glowing shell core
                fillPaint.color = Color.rgb(255, 240, 180)
                canvas.drawCircle(p.x, p.y, p.radius, fillPaint)
            }
        }
    }

    private fun drawParticles(
        canvas: Canvas,
        particles: Array<Particle>,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float
    ) {
        for (i in particles.indices) {
            val pt = particles[i]
            if (!pt.active) continue
            if (pt.x + pt.endSize < camLeft || pt.x - pt.endSize > camRight ||
                pt.y + pt.endSize < camTop || pt.y - pt.endSize > camBottom
            ) continue
            val t = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            val curSize = pt.size + (pt.endSize - pt.size) * t
            val alpha = ((1f - t) * 235f).toInt().coerceIn(0, 255)
            val col = Color.argb(alpha, Color.red(pt.color), Color.green(pt.color), Color.blue(pt.color))
            if (pt.isRing) {
                strokePaint.color = col
                strokePaint.strokeWidth = (1f - t) * 7f + 1.5f
                canvas.drawCircle(pt.x, pt.y, curSize, strokePaint)
            } else {
                fillPaint.color = col
                canvas.drawCircle(pt.x, pt.y, curSize, fillPaint)
            }
        }
    }

    private fun drawFloatingTexts(
        canvas: Canvas,
        texts: Array<FloatingText>,
        camLeft: Float,
        camTop: Float,
        camRight: Float,
        camBottom: Float
    ) {
        for (i in texts.indices) {
            val ft = texts[i]
            if (!ft.active) continue
            if (ft.x < camLeft - 40f || ft.x > camRight + 40f || ft.y < camTop - 40f || ft.y > camBottom + 40f) continue
            val alpha = ((1f - ft.life / ft.maxLife) * 255f).toInt().coerceIn(0, 255)
            textPaint.color = Color.argb(alpha, Color.red(ft.color), Color.green(ft.color), Color.blue(ft.color))
            canvas.drawText(ft.text, ft.x, ft.y, textPaint)
        }
    }

    private fun drawMinimap(canvas: Canvas, engine: GameEngine, viewW: Int, viewH: Int) {
        val mapW = (viewW * 0.165f).coerceIn(138f, 220f)
        val mapH = mapW * (GameConfig.WORLD_HEIGHT / GameConfig.WORLD_WIDTH)
        val mx = (viewW - mapW) * 0.5f
        val my = (viewH * 0.14f).coerceAtLeast(74f)

        minimapRect.set(mx, my, mx + mapW, my + mapH)
        fillPaint.color = Color.argb(165, 14, 18, 24)
        canvas.drawRoundRect(minimapRect, 8f, 8f, fillPaint)
        strokePaint.color = Color.argb(165, 229, 169, 59)
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(minimapRect, 8f, 8f, strokePaint)

        val sx = mapW / GameConfig.WORLD_WIDTH
        val sy = mapH / GameConfig.WORLD_HEIGHT

        // Midline
        strokePaint.color = Color.argb(80, 255, 255, 255)
        strokePaint.strokeWidth = 1f
        canvas.drawLine(mx + mapW * 0.5f, my + 4f, mx + mapW * 0.5f, my + mapH - 4f, strokePaint)

        // Bases
        if (!engine.blueBase.destroyed) {
            fillPaint.color = Color.rgb(47, 142, 255)
            canvas.drawRect(
                mx + engine.blueBase.x * sx - 5f, my + engine.blueBase.y * sy - 5f,
                mx + engine.blueBase.x * sx + 5f, my + engine.blueBase.y * sy + 5f, fillPaint
            )
        }
        if (!engine.redBase.destroyed) {
            fillPaint.color = Color.rgb(229, 57, 53)
            canvas.drawRect(
                mx + engine.redBase.x * sx - 5f, my + engine.redBase.y * sy - 5f,
                mx + engine.redBase.x * sx + 5f, my + engine.redBase.y * sy + 5f, fillPaint
            )
        }

        // Tanks
        for (i in engine.tanks.indices) {
            val t = engine.tanks[i]
            if (!t.alive) continue
            val px = mx + t.x * sx
            val py = my + t.y * sy
            when {
                t.role == TankRole.PLAYER -> {
                    fillPaint.color = Color.rgb(235, 185, 62)
                    canvas.drawCircle(px, py, 4.2f, fillPaint)
                }
                t.team == Team.BLUE -> {
                    fillPaint.color = Color.rgb(100, 181, 246)
                    canvas.drawCircle(px, py, 2.8f, fillPaint)
                }
                else -> {
                    fillPaint.color = Color.rgb(255, 92, 92)
                    canvas.drawCircle(px, py, 2.8f, fillPaint)
                }
            }
        }

        // Camera viewport box
        val cam = engine.camera
        strokePaint.color = Color.argb(145, 255, 255, 255)
        strokePaint.strokeWidth = 1.5f
        canvas.drawRect(
            (mx + cam.left * sx).coerceAtLeast(mx),
            (my + cam.top * sy).coerceAtLeast(my),
            (mx + cam.right * sx).coerceAtMost(mx + mapW),
            (my + cam.bottom * sy).coerceAtMost(my + mapH),
            strokePaint
        )
    }
}
