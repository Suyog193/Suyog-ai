package com.example.media

import com.example.data.model.BgmMood
import com.example.data.model.StoryboardScene
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure-Kotlin procedural cinematic Background Music (BGM) synthesizer (22,050 Hz mono float PCM).
 * Generates genuine, musical multi-layer soundtracks (bass + warm chord pad + rhythmic/melodic
 * motifs) uniquely matched to each scene's [BgmMood] with smooth crossfades between scenes.
 * 100% unlimited, offline-capable, zero royalties, zero external audio assets required.
 */
object SceneBgmSynthesizer {

    const val SAMPLE_RATE = 22_050

    private data class MoodProfile(
        val bpm: Double,
        val chordsHz: List<DoubleArray>, // Each chord: [bass, root, third, fifth, melody]
        val padWarmth: Double,
        val arpIntensity: Double,
        val pulseDepth: Double,
        val droneMode: Boolean = false
    )

    private fun profileFor(mood: BgmMood): MoodProfile = when (mood) {
        BgmMood.EPIC_CINEMATIC -> MoodProfile(
            bpm = 92.0,
            chordsHz = listOf(
                doubleArrayOf(65.41, 130.81, 155.56, 196.00, 392.00), // Cm
                doubleArrayOf(51.91, 103.83, 130.81, 155.56, 311.13), // Ab
                doubleArrayOf(58.27, 116.54, 146.83, 174.61, 349.23), // Bb
                doubleArrayOf(49.00, 98.00, 123.47, 146.83, 293.66)   // G
            ),
            padWarmth = 0.56,
            arpIntensity = 0.24,
            pulseDepth = 0.32
        )
        BgmMood.ROMANTIC_ACOUSTIC -> MoodProfile(
            bpm = 74.0,
            chordsHz = listOf(
                doubleArrayOf(110.00, 220.00, 261.63, 329.63, 523.25), // Am
                doubleArrayOf(87.31, 174.61, 220.00, 261.63, 440.00),  // F
                doubleArrayOf(130.81, 261.63, 329.63, 392.00, 659.25), // C
                doubleArrayOf(98.00, 196.00, 246.94, 293.66, 587.33)   // G
            ),
            padWarmth = 0.50,
            arpIntensity = 0.34,
            pulseDepth = 0.10
        )
        BgmMood.SUSPENSE_THRILLER -> MoodProfile(
            bpm = 68.0,
            chordsHz = listOf(
                doubleArrayOf(55.00, 110.00, 130.81, 155.56, 233.08), // A dim/min tension
                doubleArrayOf(51.91, 103.83, 123.47, 155.56, 220.00),
                doubleArrayOf(55.00, 110.00, 130.81, 164.81, 246.94),
                doubleArrayOf(49.00, 98.00, 116.54, 146.83, 207.65)
            ),
            padWarmth = 0.44,
            arpIntensity = 0.16,
            pulseDepth = 0.44
        )
        BgmMood.UPBEAT_ACTION -> MoodProfile(
            bpm = 128.0,
            chordsHz = listOf(
                doubleArrayOf(73.42, 146.83, 174.61, 220.00, 440.00), // Dm
                doubleArrayOf(87.31, 174.61, 220.00, 261.63, 523.25), // F
                doubleArrayOf(65.41, 130.81, 164.81, 196.00, 392.00), // C
                doubleArrayOf(58.27, 116.54, 146.83, 174.61, 466.16)  // Bb
            ),
            padWarmth = 0.42,
            arpIntensity = 0.38,
            pulseDepth = 0.52
        )
        BgmMood.COMEDY_PLAYFUL -> MoodProfile(
            bpm = 116.0,
            chordsHz = listOf(
                doubleArrayOf(130.81, 261.63, 329.63, 392.00, 587.33), // C
                doubleArrayOf(98.00, 196.00, 246.94, 293.66, 523.25),  // G
                doubleArrayOf(110.00, 220.00, 261.63, 329.63, 659.25), // Am
                doubleArrayOf(87.31, 174.61, 220.00, 261.63, 523.25)   // F
            ),
            padWarmth = 0.30,
            arpIntensity = 0.50,
            pulseDepth = 0.24
        )
        BgmMood.CYBERPUNK_SYNTH -> MoodProfile(
            bpm = 114.0,
            chordsHz = listOf(
                doubleArrayOf(61.74, 123.47, 146.83, 185.00, 369.99), // Bm
                doubleArrayOf(49.00, 98.00, 123.47, 146.83, 293.66),  // G
                doubleArrayOf(73.42, 146.83, 185.00, 220.00, 440.00), // D
                doubleArrayOf(55.00, 110.00, 138.59, 164.81, 329.63)  // A
            ),
            padWarmth = 0.48,
            arpIntensity = 0.46,
            pulseDepth = 0.38
        )
        BgmMood.DEVOTIONAL_PEACEFUL -> MoodProfile(
            bpm = 64.0,
            chordsHz = listOf(
                doubleArrayOf(65.41, 130.81, 196.00, 261.63, 329.63), // Sa-Pa drone + Ga
                doubleArrayOf(65.41, 130.81, 196.00, 261.63, 392.00), // Sa-Pa + Pa
                doubleArrayOf(65.41, 130.81, 196.00, 261.63, 440.00), // Sa-Pa + Dha
                doubleArrayOf(65.41, 130.81, 196.00, 261.63, 329.63)  // Sa-Pa + Ga
            ),
            padWarmth = 0.58,
            arpIntensity = 0.22,
            pulseDepth = 0.08,
            droneMode = true
        )
        BgmMood.CALM_NATURE -> MoodProfile(
            bpm = 70.0,
            chordsHz = listOf(
                doubleArrayOf(87.31, 174.61, 220.00, 261.63, 329.63),  // Fmaj7
                doubleArrayOf(130.81, 261.63, 329.63, 392.00, 493.88), // Cmaj7
                doubleArrayOf(98.00, 196.00, 246.94, 293.66, 392.00),  // G
                doubleArrayOf(110.00, 220.00, 261.63, 329.63, 392.00)  // Am7
            ),
            padWarmth = 0.54,
            arpIntensity = 0.26,
            pulseDepth = 0.06
        )
    }

    /**
     * Synthesizes a smooth, continuous, scene-matched background music track matching
     * each scene's duration and [BgmMood]. Returned samples are normalized in [-1f, 1f].
     */
    fun synthesizeForScenes(
        scenes: List<StoryboardScene>,
        totalDurationMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): FloatArray {
        val safeDurationMs = totalDurationMs.coerceIn(1_000L, 90_000L)
        val totalSamples = ((safeDurationMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate)
        val output = FloatArray(totalSamples)
        if (scenes.isEmpty()) return output

        val plannedTotalSec = scenes.sumOf { it.durationSeconds.coerceAtLeast(1) }.toDouble()
        val sampleRanges = mutableListOf<Triple<Int, Int, BgmMood>>()
        var cursor = 0
        scenes.forEachIndexed { idx, scene ->
            val fraction = scene.durationSeconds.coerceAtLeast(1).toDouble() / plannedTotalSec
            val segSamples = if (idx == scenes.lastIndex) {
                (totalSamples - cursor).coerceAtLeast(0)
            } else {
                (totalSamples * fraction).toInt().coerceAtLeast(1)
            }
            val end = (cursor + segSamples).coerceAtMost(totalSamples)
            sampleRanges += Triple(cursor, end, scene.bgmMood)
            cursor = end
        }

        val crossfadeSamples = (sampleRate * 0.35).toInt()
        val fadeInSamples = (sampleRate * 0.55).toInt().coerceAtMost(totalSamples / 4)
        val fadeOutSamples = (sampleRate * 0.90).toInt().coerceAtMost(totalSamples / 3)

        for (segIdx in sampleRanges.indices) {
            val (start, end, mood) = sampleRanges[segIdx]
            val prevMood = sampleRanges.getOrNull(segIdx - 1)?.third
            val profile = profileFor(mood)
            val prevProfile = prevMood?.let { profileFor(it) }

            for (i in start until end) {
                val t = i.toDouble() / sampleRate.toDouble()
                var sample = renderMoodSample(profile, t)

                // Smooth crossfade when transitioning from a different mood in the previous scene
                if (prevProfile != null && prevMood != mood) {
                    val intoSeg = i - start
                    if (intoSeg < crossfadeSamples) {
                        val alpha = intoSeg.toDouble() / crossfadeSamples.toDouble()
                        val prevSample = renderMoodSample(prevProfile, t)
                        sample = prevSample * (1.0 - alpha) + sample * alpha
                    }
                }

                // Master fade-in & fade-out
                var env = 1.0
                if (i < fadeInSamples && fadeInSamples > 0) {
                    env *= i.toDouble() / fadeInSamples.toDouble()
                }
                val rem = totalSamples - 1 - i
                if (rem < fadeOutSamples && fadeOutSamples > 0) {
                    env *= rem.toDouble() / fadeOutSamples.toDouble()
                }

                output[i] = tanh(sample * env * 0.85).toFloat()
            }
        }
        return output
    }

    private fun renderMoodSample(profile: MoodProfile, t: Double): Double {
        val twoPi = 2.0 * PI
        val beatsPerSec = profile.bpm / 60.0
        val beatPos = t * beatsPerSec
        val barIdx = (beatPos / 4.0).toInt()
        val chord = profile.chordsHz[barIdx % profile.chordsHz.size]
        val beatFrac = beatPos - beatPos.toInt()

        // 1. Warm sub/bass foundation with subtle breath envelope
        val bassFreq = chord[0]
        val bassEnv = if (profile.droneMode) {
            0.85 + 0.15 * sin(twoPi * 0.25 * t)
        } else {
            0.65 + 0.35 * exp(-beatFrac * 2.4)
        }
        val bass = (sin(twoPi * bassFreq * t) + 0.28 * sin(twoPi * bassFreq * 2.0 * t)) * 0.30 * bassEnv

        // 2. Lush warm harmonic pad (root + third + fifth with gentle detuned chorus shimmer)
        val lfo = 0.82 + 0.18 * sin(twoPi * 0.35 * t)
        val pad = (
            sin(twoPi * chord[1] * t) +
                0.78 * sin(twoPi * chord[2] * t) +
                0.72 * sin(twoPi * chord[3] * t) +
                0.24 * sin(twoPi * (chord[2] * 1.003) * t)
            ) * (0.14 * profile.padWarmth * lfo)

        // 3. Musical arpeggio / melodic motif synced to 8th-notes
        val subBeatPos = beatPos * 2.0
        val stepIdx = subBeatPos.toInt() % 4
        val stepFrac = subBeatPos - subBeatPos.toInt()
        val arpNoteFreq = when (stepIdx) {
            0 -> chord[1] * 2.0
            1 -> chord[2] * 2.0
            2 -> chord[3] * 2.0
            else -> chord[4]
        }
        val pluckDecay = if (profile.droneMode) {
            0.45 + 0.55 * sin(PI * min(1.0, stepFrac))
        } else {
            exp(-stepFrac * 5.2)
        }
        val vibrato = if (profile.droneMode) 1.0 + 0.005 * sin(twoPi * 5.2 * t) else 1.0
        val arp = (sin(twoPi * arpNoteFreq * vibrato * t) + 0.22 * sin(twoPi * arpNoteFreq * 2.0 * t)) *
            (0.24 * profile.arpIntensity * pluckDecay)

        // 4. Soft cinematic low rhythmic kick / heartbeat pulse on beat 1 and beat 3
        val beatInBar = beatPos.toInt() % 4
        val pulse = if (profile.pulseDepth > 0.05 && (beatInBar == 0 || beatInBar == 2)) {
            val kickEnv = exp(-beatFrac * 12.0)
            val kickFreq = 58.0 + 62.0 * exp(-beatFrac * 24.0)
            sin(twoPi * kickFreq * beatFrac / beatsPerSec) * kickEnv * 0.34 * profile.pulseDepth
        } else {
            0.0
        }

        return bass + pad + arp + pulse
    }
}
