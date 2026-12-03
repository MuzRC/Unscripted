package com.muzrc.unscripted.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Enjin bunyi prosedural 100% kod Kotlin (tiada fail MP3 berat).
 * Menghasilkan kerisik api, deruan hujan lembut, ketukan kayu, dan nada penemuan.
 */
class SoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 22050

    @Volatile
    var isMuted: Boolean = false

    @Volatile
    var volumeScale: Float = 0.85f

    @Volatile
    private var isPaused: Boolean = false

    fun setAppPaused(paused: Boolean) {
        isPaused = paused
    }

    private fun canPlay(): Boolean = !isMuted && !isPaused && volumeScale > 0.01f

    fun playDiscoveryChime() {
        if (!canPlay()) return
        scope.launch {
            playTone(freq1 = 523.25, freq2 = 659.25, durationMs = 260, volume = 0.18f * volumeScale)
        }
    }

    fun playGatherTap() {
        if (!canPlay()) return
        scope.launch {
            playWoodTap(durationMs = 55, volume = 0.14f * volumeScale)
        }
    }

    fun updateAmbience(isRaining: Boolean, hasCampfire: Boolean) {
        if (!canPlay()) return
        if (!isRaining && !hasCampfire) return
        scope.launch {
            playSoftAmbienceBurst(isRaining, hasCampfire, volumeScale)
        }
    }

    private fun playTone(freq1: Double, freq2: Double, durationMs: Int, volume: Float) {
        runCatching {
            val count = (sampleRate * durationMs) / 1000
            val samples = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = exp(-4.5 * i.toDouble() / count)
                val f = if (i < count / 2) freq1 else freq2
                val v = sin(2.0 * PI * f * t) * env * volume
                samples[i] = (v * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            writePcm(samples)
        }
    }

    private fun playWoodTap(durationMs: Int, volume: Float) {
        runCatching {
            val count = (sampleRate * durationMs) / 1000
            val samples = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = exp(-14.0 * i.toDouble() / count)
                val v = (sin(2.0 * PI * 210.0 * t) * 0.7 + (Random.nextDouble() - 0.5) * 0.4) * env * volume
                samples[i] = (v * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            writePcm(samples)
        }
    }

    private fun playSoftAmbienceBurst(isRaining: Boolean, hasCampfire: Boolean, vol: Float) {
        runCatching {
            val count = (sampleRate * 450) / 1000
            val samples = ShortArray(count)
            var lp = 0.0
            for (i in 0 until count) {
                val fade = sin(PI * i.toDouble() / count)
                val white = Random.nextDouble() * 2.0 - 1.0
                lp = lp * 0.88 + white * 0.12
                var signal = 0.0
                if (isRaining) signal += lp * 0.09
                if (hasCampfire && Random.nextInt(320) == 0) signal += white * 0.16
                val v = signal * fade * vol
                samples[i] = (v * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            writePcm(samples)
        }
    }

    private fun writePcm(samples: ShortArray) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(samples.size * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        track.write(samples, 0, samples.size)
        track.play()
        val sleepMs = (samples.size * 1000L / sampleRate) + 30L
        Thread.sleep(sleepMs)
        track.stop()
        track.release()
    }
}
