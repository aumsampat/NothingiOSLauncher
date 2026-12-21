package com.aum.nothingioslauncher

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.Equalizer
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin

object AmbientSoundEngine {

    enum class Track(val label: String) {
        OFF("Off"),
        SLEEP_RAIN("Sleep · Rain"),
        CHILL_OCEAN("Chill · Ocean"),
        PRODUCTIVITY_PINK("Focus · Pink Noise"),
        WELLBEING_DRONE("Wellbeing · Warm Drone")
    }

    enum class EqPreset(val label: String) {
        FLAT("Flat"),
        BASS_BOOST("Bass Boost"),
        VOCAL("Vocal Clarity"),
        LATE_NIGHT("Late Night")
    }

    @Volatile
    var currentTrack: Track = Track.OFF
        private set

    @Volatile
    var currentEq: EqPreset = EqPreset.FLAT
        private set

    @Volatile
    private var playing = false
    private var audioThread: Thread? = null
    private var equalizer: Equalizer? = null

    fun cycleTrack(): Track {
        val all = Track.values()
        val next = all[(currentTrack.ordinal + 1) % all.size]
        setTrack(next)
        return next
    }

    fun setTrack(track: Track) {
        stop()
        currentTrack = track
        if (track == Track.OFF) return
        playing = true
        audioThread = Thread({
            runAudioLoop(track)
        }, "AmbientSoundThread").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        playing = false
        try {
            audioThread?.join(200)
        } catch (_: Exception) {
        }
        audioThread = null
        currentTrack = Track.OFF
    }

    fun cycleEqualizer(): EqPreset {
        val all = EqPreset.values()
        val next = all[(currentEq.ordinal + 1) % all.size]
        applyEqualizer(next)
        return next
    }

    fun applyEqualizer(preset: EqPreset) {
        currentEq = preset
        try {
            if (equalizer == null) {
                equalizer = Equalizer(0, 0).apply { enabled = true }
            }
            val eq = equalizer ?: return
            val bands = eq.numberOfBands.toInt()
            val minLv = eq.bandLevelRange[0].toInt()
            val maxLv = eq.bandLevelRange[1].toInt()
            val span = (maxLv - minLv) / 2
            for (b in 0 until bands) {
                val frac = if (bands > 1) b.toFloat() / (bands - 1) else 0.5f
                val boost = when (preset) {
                    EqPreset.FLAT -> 0
                    EqPreset.BASS_BOOST -> if (frac < 0.35f) (span * 0.75f).toInt() else 0
                    EqPreset.VOCAL -> if (frac in 0.3f..0.75f) (span * 0.65f).toInt() else (-span * 0.15f).toInt()
                    EqPreset.LATE_NIGHT -> if (frac < 0.25f) (-span * 0.4f).toInt() else (span * 0.2f).toInt()
                }
                eq.setBandLevel(b.toShort(), boost.coerceIn(minLv, maxLv).toShort())
            }
        } catch (_: Exception) {
        }
    }

    private fun runAudioLoop(track: Track) {
        val sampleRate = 22050
        val bufSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            return
        }

        val samples = ShortArray(bufSize / 2)
        val rng = Random()
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        var phase1 = 0.0; var phase2 = 0.0; var lfo = 0.0

        try {
            audioTrack.play()
            while (playing) {
                for (i in samples.indices) {
                    val white = rng.nextDouble() * 2.0 - 1.0
                    val sampleVal = when (track) {
                        Track.SLEEP_RAIN -> {
                            b0 = 0.96 * b0 + white * 0.04
                            b1 = 0.80 * b1 + white * 0.20
                            (b0 * 0.7 + b1 * 0.3) * 0.45
                        }
                        Track.CHILL_OCEAN -> {
                            lfo += (2.0 * PI * 0.12) / sampleRate
                            val waveEnv = 0.35 + 0.65 * (0.5 + 0.5 * sin(lfo))
                            b0 = 0.985 * b0 + white * 0.015
                            b0 * waveEnv * 1.4
                        }
                        Track.PRODUCTIVITY_PINK -> {
                            b0 = 0.997 * b0 + white * 0.029
                            b1 = 0.985 * b1 + white * 0.032
                            b2 = 0.950 * b2 + white * 0.048
                            (b0 + b1 + b2 + white * 0.01) * 0.35
                        }
                        Track.WELLBEING_DRONE -> {
                            phase1 += (2.0 * PI * 136.1) / sampleRate
                            phase2 += (2.0 * PI * 204.15) / sampleRate
                            lfo += (2.0 * PI * 0.08) / sampleRate
                            val env = 0.75 + 0.25 * sin(lfo)
                            (sin(phase1) * 0.55 + sin(phase2) * 0.35) * env * 0.28
                        }
                        Track.OFF -> 0.0
                    }
                    samples[i] = (sampleVal.coerceIn(-0.95, 0.95) * 32767.0).toInt().toShort()
                }
                audioTrack.write(samples, 0, samples.size)
            }
        } catch (_: Exception) {
        } finally {
            try {
                audioTrack.stop()
                audioTrack.release()
            } catch (_: Exception) {
            }
        }
    }
}
