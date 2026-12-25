package com.example.game

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.SurfaceHolder
import android.view.SurfaceView

/**
 * Hardware-friendly SurfaceView driving the game simulation and Canvas rendering
 * on a dedicated background thread with clean lifecycle management.
 */
@SuppressLint("ViewConstructor")
class GameSurfaceView(
    context: Context,
    private val engine: GameEngine
) : SurfaceView(context), SurfaceHolder.Callback {

    private val renderer = GameRenderer()
    private var loopThread: GameLoopThread? = null

    init {
        holder.addCallback(this)
        isFocusable = true
        keepScreenOn = true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        startLoop()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        engine.camera.setViewport(width.toFloat(), height.toFloat())
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        stopLoop()
    }

    fun startLoop() {
        if (loopThread?.isAlive == true) return
        loopThread = GameLoopThread(holder, engine, renderer).also {
            it.running = true
            it.start()
        }
    }

    fun stopLoop() {
        val thread = loopThread ?: return
        thread.running = false
        var joined = false
        while (!joined) {
            try {
                thread.join(500)
                joined = true
            } catch (_: InterruptedException) {
            }
        }
        loopThread = null
    }

    private class GameLoopThread(
        private val surfaceHolder: SurfaceHolder,
        private val engine: GameEngine,
        private val renderer: GameRenderer
    ) : Thread("SteelFrontGameLoop") {

        @Volatile
        var running: Boolean = false

        override fun run() {
            var lastTimeNanos = System.nanoTime()
            val targetFrameNanos = 16_666_667L // ~60 FPS

            while (running) {
                val frameStartNanos = System.nanoTime()
                val dt = ((frameStartNanos - lastTimeNanos) / 1_000_000_000f)
                    .coerceIn(0f, GameConfig.MAX_FRAME_DT)
                lastTimeNanos = frameStartNanos

                engine.update(dt)

                var canvas: Canvas? = null
                try {
                    canvas = surfaceHolder.lockCanvas()
                    if (canvas != null) {
                        renderer.render(canvas, engine, canvas.width, canvas.height)
                    }
                } catch (_: Throwable) {
                    // Surface may be tearing down during orientation switch
                } finally {
                    if (canvas != null) {
                        try {
                            surfaceHolder.unlockCanvasAndPost(canvas)
                        } catch (_: Throwable) {
                        }
                    }
                }

                val elapsedNanos = System.nanoTime() - frameStartNanos
                val sleepNanos = targetFrameNanos - elapsedNanos
                if (sleepNanos > 1_000_000L) {
                    try {
                        sleep(sleepNanos / 1_000_000L)
                    } catch (_: InterruptedException) {
                    }
                }
            }
        }
    }
}
