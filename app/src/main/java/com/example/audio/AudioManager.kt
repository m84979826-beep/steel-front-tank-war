package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.example.data.SettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Offline procedural audio engine using SoundPool for low-latency SFX
 * and MediaPlayer for a subtle looping tactical percussion soundtrack.
 * Gracefully degrades if audio hardware or cache storage is unavailable.
 */
class AudioManager(
    context: Context,
    private val settingsManager: SettingsManager
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var soundPool: SoundPool? = null
    private var musicPlayer: MediaPlayer? = null

    @Volatile private var fireSoundId = 0
    @Volatile private var impactSoundId = 0
    @Volatile private var explosionSoundId = 0
    @Volatile private var clickSoundId = 0
    @Volatile private var engineSoundId = 0
    @Volatile private var victorySoundId = 0
    @Volatile private var defeatSoundId = 0

    @Volatile private var engineStreamId = 0
    @Volatile private var engineRequested = false
    @Volatile private var isReleased = false
    @Volatile private var musicPrepared = false
    @Volatile private var musicShouldPlay = false

    private val loadedSounds = mutableSetOf<Int>()

    init {
        initSoundPool()
        scope.launch {
            generateAndLoadSounds()
        }
    }

    private fun initSoundPool() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            soundPool = SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build().apply {
                    setOnLoadCompleteListener { _, sampleId, status ->
                        if (status == 0) {
                            synchronized(loadedSounds) { loadedSounds.add(sampleId) }
                        }
                    }
                }
        } catch (_: Throwable) {
            soundPool = null
        }
    }

    private fun generateAndLoadSounds() {
        if (isReleased) return
        val dir = File(appContext.cacheDir, "sf_audio").apply { mkdirs() }
        val pool = soundPool ?: return

        try {
            val fireFile = writeWav(File(dir, "sfx_fire.wav"), 22050, synthesizeFire(22050))
            val impactFile = writeWav(File(dir, "sfx_impact.wav"), 22050, synthesizeImpact(22050))
            val expFile = writeWav(File(dir, "sfx_exp.wav"), 22050, synthesizeExplosion(22050))
            val clickFile = writeWav(File(dir, "sfx_click.wav"), 22050, synthesizeClick(22050))
            val engineFile = writeWav(File(dir, "sfx_engine.wav"), 16000, synthesizeEngineLoop(16000))
            val victoryFile = writeWav(File(dir, "sfx_victory.wav"), 22050, synthesizeVictory(22050))
            val defeatFile = writeWav(File(dir, "sfx_defeat.wav"), 22050, synthesizeDefeat(22050))

            if (!isReleased) {
                fireSoundId = pool.load(fireFile.absolutePath, 1)
                impactSoundId = pool.load(impactFile.absolutePath, 1)
                explosionSoundId = pool.load(expFile.absolutePath, 1)
                clickSoundId = pool.load(clickFile.absolutePath, 1)
                engineSoundId = pool.load(engineFile.absolutePath, 1)
                victorySoundId = pool.load(victoryFile.absolutePath, 1)
                defeatSoundId = pool.load(defeatFile.absolutePath, 1)
            }

            // Music loop
            val musicFile = writeWav(File(dir, "bgm_tactical.wav"), 16000, synthesizeTacticalMusic(16000))
            if (!isReleased) {
                prepareMusicPlayer(musicFile)
            }
        } catch (_: Throwable) {
            // Silently ignore if audio cache cannot be created
        }
    }

    private fun prepareMusicPlayer(file: File) {
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                isLooping = true
                setVolume(0.28f, 0.28f)
                prepare()
            }
            musicPlayer = mp
            musicPrepared = true
            if (musicShouldPlay && settingsManager.settings.value.musicEnabled && !isReleased) {
                mp.start()
            }
        } catch (_: Throwable) {
            musicPrepared = false
        }
    }

    fun playFire(volume: Float = 1f) {
        playOneShot(fireSoundId, volume.coerceIn(0f, 1f) * 0.68f, 0.96f + Random.nextFloat() * 0.08f)
    }

    fun playImpact(volume: Float = 0.7f) {
        playOneShot(impactSoundId, volume.coerceIn(0f, 1f) * 0.55f, 0.92f + Random.nextFloat() * 0.16f)
    }

    fun playExplosion(volume: Float = 1f) {
        playOneShot(explosionSoundId, volume.coerceIn(0f, 1f) * 0.85f, 0.88f + Random.nextFloat() * 0.14f)
    }

    fun playClick() {
        playOneShot(clickSoundId, 0.55f, 1.0f)
    }

    fun playVictory() {
        playOneShot(victorySoundId, 0.72f, 1.0f)
    }

    fun playDefeat() {
        playOneShot(defeatSoundId, 0.72f, 1.0f)
    }

    private fun playOneShot(soundId: Int, volume: Float, rate: Float) {
        if (isReleased || soundId == 0 || !settingsManager.settings.value.sfxEnabled) return
        val ready = synchronized(loadedSounds) { loadedSounds.contains(soundId) }
        if (!ready) return
        try {
            soundPool?.play(soundId, volume, volume, 1, 0, rate)
        } catch (_: Throwable) {
        }
    }

    fun setEngineActive(active: Boolean) {
        if (isReleased) return
        val shouldPlay = active && settingsManager.settings.value.sfxEnabled
        if (shouldPlay == engineRequested) return
        engineRequested = shouldPlay

        val pool = soundPool ?: return
        try {
            if (shouldPlay && engineSoundId != 0) {
                val ready = synchronized(loadedSounds) { loadedSounds.contains(engineSoundId) }
                if (ready) {
                    engineStreamId = pool.play(engineSoundId, 0.16f, 0.16f, 0, -1, 1.0f)
                } else {
                    engineRequested = false
                }
            } else if (engineStreamId != 0) {
                pool.stop(engineStreamId)
                engineStreamId = 0
            }
        } catch (_: Throwable) {
            engineStreamId = 0
        }
    }

    fun playMusicIfEnabled() {
        musicShouldPlay = true
        syncMusicState()
    }

    fun pauseAll() {
        setEngineActive(false)
        try {
            if (musicPrepared && musicPlayer?.isPlaying == true) {
                musicPlayer?.pause()
            }
        } catch (_: Throwable) {
        }
    }

    fun syncMusicState() {
        if (isReleased || !musicPrepared) return
        val mp = musicPlayer ?: return
        try {
            if (musicShouldPlay && settingsManager.settings.value.musicEnabled) {
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        isReleased = true
        musicShouldPlay = false
        scope.cancel()
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
        soundPool = null
        try {
            musicPlayer?.release()
        } catch (_: Throwable) {
        }
        musicPlayer = null
    }

    // ---- Procedural Audio Synthesis ----

    private fun synthesizeFire(sampleRate: Int): ShortArray {
        val len = (sampleRate * 0.28f).toInt()
        val out = ShortArray(len)
        val rng = Random(11)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 16f)
            val boom = sin(2.0 * PI * (135.0 * exp(-t * 9.0) + 38.0) * t).toFloat()
            val noise = rng.nextFloat() * 2f - 1f
            lp += (noise - lp) * 0.28f
            val s = ((boom * 0.65f + lp * 0.55f) * env).coerceIn(-1f, 1f)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeImpact(sampleRate: Int): ShortArray {
        val len = (sampleRate * 0.16f).toInt()
        val out = ShortArray(len)
        val rng = Random(22)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 28f)
            val ping = sin(2.0 * PI * (480.0 - 220.0 * t) * t).toFloat() * 0.4f
            val grit = (rng.nextFloat() * 2f - 1f) * 0.55f
            val s = ((ping + grit) * env).coerceIn(-1f, 1f)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeExplosion(sampleRate: Int): ShortArray {
        val len = (sampleRate * 0.68f).toInt()
        val out = ShortArray(len)
        val rng = Random(33)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 5.2f)
            val sub = sin(2.0 * PI * (68.0 * exp(-t * 2.5) + 26.0) * t).toFloat() * 0.5f
            val noise = rng.nextFloat() * 2f - 1f
            lp += (noise - lp) * 0.14f
            val s = ((sub + lp * 0.9f) * env).coerceIn(-1f, 1f)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeClick(sampleRate: Int): ShortArray {
        val len = (sampleRate * 0.055f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 68f)
            val s = (sin(2.0 * PI * 980.0 * t).toFloat() * 0.6f +
                sin(2.0 * PI * 420.0 * t).toFloat() * 0.4f) * env
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeEngineLoop(sampleRate: Int): ShortArray {
        val len = (sampleRate * 0.5f).toInt()
        val out = ShortArray(len)
        val rng = Random(44)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val chug = 0.65f + 0.35f * sin(2.0 * PI * 16.0 * t).toFloat()
            val rumble = sin(2.0 * PI * 52.0 * t).toFloat() * 0.5f +
                sin(2.0 * PI * 78.0 * t).toFloat() * 0.25f
            lp += ((rng.nextFloat() * 2f - 1f) - lp) * 0.08f
            val s = ((rumble + lp * 0.35f) * chug * 0.55f).coerceIn(-1f, 1f)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeVictory(sampleRate: Int): ShortArray {
        val notes = floatArrayOf(392.0f, 523.25f, 659.25f, 783.99f)
        return synthesizeChordFanfare(sampleRate, notes, 0.14f)
    }

    private fun synthesizeDefeat(sampleRate: Int): ShortArray {
        val notes = floatArrayOf(311.13f, 277.18f, 233.08f, 196.0f)
        return synthesizeChordFanfare(sampleRate, notes, 0.19f)
    }

    private fun synthesizeChordFanfare(sampleRate: Int, freqs: FloatArray, stepSec: Float): ShortArray {
        val total = (sampleRate * (stepSec * freqs.size + 0.35f)).toInt()
        val out = ShortArray(total)
        for (i in 0 until total) {
            val t = i.toFloat() / sampleRate
            val idx = (t / stepSec).toInt().coerceAtMost(freqs.lastIndex)
            val localT = t - idx * stepSec
            val env = exp(-localT * 4.5f) * if (idx == freqs.lastIndex) exp(-localT * 1.4f) else 1f
            val f = freqs[idx].toDouble()
            val s = (sin(2.0 * PI * f * t) * 0.55 + sin(2.0 * PI * f * 1.5 * t) * 0.2).toFloat() * env * 0.6f
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeTacticalMusic(sampleRate: Int): ShortArray {
        // 4-second seamless loop at 120 BPM (8 beats)
        val duration = 4.0f
        val len = (sampleRate * duration).toInt()
        val out = ShortArray(len)
        val bassFreqs = doubleArrayOf(55.0, 55.0, 65.41, 55.0, 49.0, 49.0, 61.74, 55.0)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val beatIdx = (t / 0.5f).toInt().coerceIn(0, 7)
            val bt = t % 0.5f
            val subBt = t % 0.25f

            // Low muted military kick pulse on beats 0, 2, 4, 6
            val kickEnv = if (beatIdx % 2 == 0) exp(-bt * 16f) else exp(-bt * 24f) * 0.45f
            val kick = sin(2.0 * PI * (92.0 * exp(-bt * 18.0) + 42.0) * bt).toFloat() * kickEnv * 0.45f

            // Tactical snare tick on off-beats
            val tickEnv = if (subBt < 0.08f && (beatIdx == 1 || beatIdx == 3 || beatIdx == 5 || beatIdx == 7)) {
                exp(-subBt * 50f)
            } else 0f
            val tick = sin(2.0 * PI * 320.0 * subBt).toFloat() * tickEnv * 0.14f

            // Dark steady synth bass bed
            val bf = bassFreqs[beatIdx]
            val bassEnv = 0.55f + 0.45f * exp(-bt * 4.5f)
            val bass = (sin(2.0 * PI * bf * t) * 0.7 + sin(2.0 * PI * bf * 2.0 * t) * 0.18).toFloat() * bassEnv * 0.22f

            val s = (kick + tick + bass).coerceIn(-1f, 1f)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun writeWav(file: File, sampleRate: Int, samples: ShortArray): File {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // Byte rate
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        val pcm = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) pcm.putShort(s)

        FileOutputStream(file).use { fos ->
            fos.write(header.array())
            fos.write(pcm.array())
        }
        return file
    }
}
