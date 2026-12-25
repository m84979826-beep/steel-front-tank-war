package com.example.game

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Generates a balanced, navigable two-territory military battlefield:
 * Blue HQ (West) vs Red HQ (East) with highways, central fortified crossroads,
 * bunkers, walls, sandbag lines, boulders, craters, and tree clusters.
 */
object BattlefieldGenerator {

    fun generate(seed: Int = 4207): BattlefieldData {
        val rng = Random(seed)
        val w = GameConfig.WORLD_WIDTH
        val h = GameConfig.WORLD_HEIGHT
        val midX = w * 0.5f
        val midY = h * 0.5f

        val roads = listOf(
            // Main central east-west highway
            RoadSegment(GameConfig.BLUE_BASE_X, midY, GameConfig.RED_BASE_X, midY, 128f),
            // Northern flanking supply road
            RoadSegment(GameConfig.BLUE_BASE_X + 180f, 320f, GameConfig.RED_BASE_X - 180f, 320f, 92f),
            // Southern flanking supply road
            RoadSegment(GameConfig.BLUE_BASE_X + 180f, h - 320f, GameConfig.RED_BASE_X - 180f, h - 320f, 92f),
            // West vertical connector
            RoadSegment(GameConfig.BLUE_BASE_X + 260f, 320f, GameConfig.BLUE_BASE_X + 260f, h - 320f, 90f),
            // East vertical connector
            RoadSegment(GameConfig.RED_BASE_X - 260f, 320f, GameConfig.RED_BASE_X - 260f, h - 320f, 90f),
            // Central north-south contested road
            RoadSegment(midX, 200f, midX, h - 200f, 108f)
        )

        val obstacles = mutableListOf<Obstacle>()

        fun isClearOfBasesAndSpawns(x: Float, y: Float, pad: Float): Boolean {
            if (hypot(x - GameConfig.BLUE_BASE_X, y - GameConfig.BLUE_BASE_Y) < GameConfig.BASE_RADIUS + 180f + pad) {
                return false
            }
            if (hypot(x - GameConfig.RED_BASE_X, y - GameConfig.RED_BASE_Y) < GameConfig.BASE_RADIUS + 180f + pad) {
                return false
            }
            // Keep main horizontal lane center open
            if (abs(y - midY) < 68f + pad && abs(x - midX) < 120f) return false
            // Keep border margins clean
            if (x < 90f + pad || x > w - 90f - pad || y < 90f + pad || y > h - 90f - pad) return false
            return true
        }

        fun addWall(x: Float, y: Float, hw: Float, hh: Float, rot: Float = 0f) {
            obstacles += Obstacle(
                type = ObstacleType.WALL,
                x = x, y = y, halfW = hw, halfH = hh, radius = maxOf(hw, hh),
                rotation = rot, blocksMovement = true, blocksProjectiles = true, seed = rng.nextInt()
            )
        }

        fun addSandbag(x: Float, y: Float, hw: Float, hh: Float) {
            obstacles += Obstacle(
                type = ObstacleType.SANDBAG,
                x = x, y = y, halfW = hw, halfH = hh, radius = maxOf(hw, hh),
                blocksMovement = true, blocksProjectiles = true, seed = rng.nextInt()
            )
        }

        fun addBunker(x: Float, y: Float) {
            obstacles += Obstacle(
                type = ObstacleType.BUNKER,
                x = x, y = y, halfW = 46f, halfH = 38f, radius = 48f,
                blocksMovement = true, blocksProjectiles = true, seed = rng.nextInt()
            )
        }

        fun addRock(x: Float, y: Float, radius: Float) {
            obstacles += Obstacle(
                type = ObstacleType.ROCK,
                x = x, y = y, halfW = radius, halfH = radius, radius = radius,
                rotation = rng.nextFloat() * 6.2831f, blocksMovement = true, blocksProjectiles = true, seed = rng.nextInt()
            )
        }

        fun addTree(x: Float, y: Float, radius: Float) {
            // Trees are decorative cover tanks can brush past or partially skirt around
            obstacles += Obstacle(
                type = ObstacleType.TREE,
                x = x, y = y, halfW = radius * 0.4f, halfH = radius * 0.4f, radius = radius,
                rotation = rng.nextFloat() * 6.2831f, blocksMovement = false, blocksProjectiles = false, seed = rng.nextInt()
            )
        }

        // Symmetrical defensive base perimeters (with wide gaps for tanks to roll out)
        addSandbag(GameConfig.BLUE_BASE_X + 185f, midY - 190f, 18f, 64f)
        addSandbag(GameConfig.BLUE_BASE_X + 185f, midY + 190f, 18f, 64f)
        addSandbag(GameConfig.RED_BASE_X - 185f, midY - 190f, 18f, 64f)
        addSandbag(GameConfig.RED_BASE_X - 185f, midY + 190f, 18f, 64f)

        // Forward tactical walls on both halves
        addWall(920f, 560f, 22f, 82f)
        addWall(920f, h - 560f, 22f, 82f)
        addWall(w - 920f, 560f, 22f, 82f)
        addWall(w - 920f, h - 560f, 22f, 82f)

        // Central contested fortifications flanking the central highway
        addBunker(midX - 240f, midY - 210f)
        addBunker(midX + 240f, midY + 210f)
        addWall(midX - 150f, midY + 240f, 68f, 20f)
        addWall(midX + 150f, midY - 240f, 68f, 20f)

        // Mid-north & mid-south defensive sandbag trenches
        addSandbag(midX - 380f, 440f, 70f, 18f)
        addSandbag(midX + 380f, 440f, 70f, 18f)
        addSandbag(midX - 380f, h - 440f, 70f, 18f)
        addSandbag(midX + 380f, h - 440f, 70f, 18f)

        // Outer flank bunkers
        addBunker(midX, 200f)
        addBunker(midX, h - 200f)

        // Scattered natural boulders avoiding roads and bases
        val candidateRocks = listOf(
            Pair(740f, 210f), Pair(760f, h - 210f),
            Pair(1120f, 180f), Pair(1150f, h - 180f),
            Pair(w - 740f, 210f), Pair(w - 760f, h - 210f),
            Pair(w - 1120f, 180f), Pair(w - 1150f, h - 180f),
            Pair(1060f, 700f), Pair(w - 1060f, 700f),
            Pair(1060f, h - 700f), Pair(w - 1060f, h - 700f),
            Pair(1400f, 520f), Pair(1400f, h - 520f)
        )
        for ((rx, ry) in candidateRocks) {
            val rad = 24f + rng.nextFloat() * 14f
            if (isClearOfBasesAndSpawns(rx, ry, rad)) {
                addRock(rx, ry, rad)
            }
        }

        // Lush forest groves near perimeter and between lanes (passable canopy cover)
        val treeClusters = listOf(
            Pair(220f, 200f), Pair(310f, 160f), Pair(180f, 340f),
            Pair(220f, h - 200f), Pair(310f, h - 160f), Pair(180f, h - 340f),
            Pair(w - 220f, 200f), Pair(w - 310f, 160f), Pair(w - 180f, 340f),
            Pair(w - 220f, h - 200f), Pair(w - 310f, h - 160f), Pair(w - 180f, h - 340f),
            Pair(780f, 440f), Pair(820f, 480f), Pair(780f, h - 440f), Pair(820f, h - 480f),
            Pair(w - 780f, 440f), Pair(w - 820f, 480f), Pair(w - 780f, h - 440f), Pair(w - 820f, h - 480f),
            Pair(1220f, 430f), Pair(1580f, 430f), Pair(1220f, h - 430f), Pair(1580f, h - 430f),
            Pair(640f, 700f), Pair(640f, h - 700f), Pair(w - 640f, 700f), Pair(w - 640f, h - 700f),
            Pair(1000f, 150f), Pair(1800f, 150f), Pair(1000f, h - 150f), Pair(1800f, h - 150f)
        )
        for ((tx, ty) in treeClusters) {
            val jitterX = tx + (rng.nextFloat() - 0.5f) * 32f
            val jitterY = ty + (rng.nextFloat() - 0.5f) * 32f
            addTree(jitterX, jitterY, 32f + rng.nextFloat() * 16f)
        }

        // Ground decals: craters, scorch marks, oil puddles
        val decals = mutableListOf<GroundDecal>()
        repeat(28) {
            val dx = 220f + rng.nextFloat() * (w - 440f)
            val dy = 180f + rng.nextFloat() * (h - 360f)
            if (hypot(dx - GameConfig.BLUE_BASE_X, dy - GameConfig.BLUE_BASE_Y) > 200f &&
                hypot(dx - GameConfig.RED_BASE_X, dy - GameConfig.RED_BASE_Y) > 200f
            ) {
                val type = when {
                    it % 3 == 0 -> DecalType.CRATER
                    it % 3 == 1 -> DecalType.SCORCH
                    else -> DecalType.OIL
                }
                decals += GroundDecal(
                    type = type,
                    x = dx,
                    y = dy,
                    radius = 16f + rng.nextFloat() * 24f,
                    rotation = rng.nextFloat() * 6.2831f
                )
            }
        }

        return BattlefieldData(
            width = w,
            height = h,
            roads = roads,
            obstacles = obstacles,
            decals = decals
        )
    }
}
