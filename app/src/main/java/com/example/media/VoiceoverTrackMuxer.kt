package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.AppLanguage
import com.example.data.model.SceneDialogueLine
import com.example.data.model.StoryboardScene
import com.example.data.model.VoiceTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

private const val TAG = "VoiceoverMuxer"

data class RichAudioMixResult(
    val attached: Boolean,
    val dialogueSynthesizedCount: Int,
    val bgmAttached: Boolean
)

/**
 * Multi-Speaker Dialogue + Scene-Adaptive Background Music (BGM) mixer & AAC muxer for MP4 reels.
 * - Synthesizes each subject's dialogue line with distinct speaker pitch & speech rate via TextToSpeech
 * - Composes a scene-matched procedural BGM track via [SceneBgmSynthesizer]
 * - Mixes spoken dialogue cleanly over BGM with smooth automatic voice-ducking
 * - Encodes to 128 kbps AAC via MediaCodec and muxes alongside the H.264 video track
 */
object VoiceoverTrackMuxer {

    private const val MIX_SAMPLE_RATE = SceneBgmSynthesizer.SAMPLE_RATE

    /**
     * Legacy single-script voiceover entrypoint preserved for backward compatibility.
     */
    suspend fun attachVoiceoverToMp4(
        context: Context,
        videoOnlyFile: File,
        narrationScript: String,
        language: AppLanguage
    ): Boolean {
        val clean = narrationScript.trim()
        if (clean.isBlank()) return false
        val syntheticScene = StoryboardScene(
            sceneNumber = 1,
            title = "Narration",
            visualPrompt = "",
            caption = clean,
            cameraMotion = com.example.data.model.CameraMotion.ZOOM_IN,
            durationSeconds = 12,
            dialogueLines = listOf(
                SceneDialogueLine(
                    speaker = "Narrator",
                    spokenTo = "Audience",
                    line = clean,
                    voiceTone = VoiceTone.NARRATOR
                )
            )
        )
        return attachRichAudioToMp4(
            context = context,
            videoOnlyFile = videoOnlyFile,
            scenes = listOf(syntheticScene),
            language = language,
            includeDialogue = true,
            includeBgm = false
        ).attached
    }

    /**
     * Synthesizes per-scene multi-subject dialogues (with distinct voices per speaker),
     * generates scene-matched background music, ducks BGM during speech, and muxes into [videoOnlyFile].
     */
    suspend fun attachRichAudioToMp4(
        context: Context,
        videoOnlyFile: File,
        scenes: List<StoryboardScene>,
        language: AppLanguage,
        includeDialogue: Boolean,
        includeBgm: Boolean
    ): RichAudioMixResult = withContext(Dispatchers.IO) {
        if ((!includeDialogue && !includeBgm) || scenes.isEmpty() || !videoOnlyFile.exists() || videoOnlyFile.length() < 1024L) {
            return@withContext RichAudioMixResult(false, 0, false)
        }

        val videoDurationMs = probeVideoDurationMs(videoOnlyFile)
            ?: (scenes.sumOf { it.durationSeconds.coerceAtLeast(1) } * 1000L)
        val totalSamples = ((videoDurationMs * MIX_SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(MIX_SAMPLE_RATE)

        val cacheDir = File(context.cacheDir, "voiceover_tmp").apply { mkdirs() }
        val muxedFile = File(cacheDir, "muxed_${System.currentTimeMillis()}.mp4")
        val tempWavFiles = mutableListOf<File>()

        try {
            // 1. Synthesize multi-subject dialogue segments aligned to each scene's time slot
            val dialogueBuffer = FloatArray(totalSamples)
            val speechEnvelope = FloatArray(totalSamples)
            var spokenLinesCount = 0

            if (includeDialogue) {
                val sceneLines = buildDialogueSchedule(scenes, totalSamples)
                if (sceneLines.isNotEmpty()) {
                    val synthesizedClips = synthesizeMultiSpeakerClips(
                        context = context,
                        requests = sceneLines,
                        language = language,
                        cacheDir = cacheDir,
                        tempWavFiles = tempWavFiles
                    )
                    for ((req, wavFile) in synthesizedClips) {
                        val samples = decodeWavToResampledMonoFloat(wavFile, MIX_SAMPLE_RATE) ?: continue
                        if (samples.isEmpty()) continue
                        spokenLinesCount++
                        val maxAllowed = (req.endSample - req.startSample).coerceAtLeast(0)
                        val copyLen = minOf(samples.size, maxAllowed, totalSamples - req.startSample)
                        for (i in 0 until copyLen) {
                            val idx = req.startSample + i
                            val v = samples[i]
                            dialogueBuffer[idx] = (dialogueBuffer[idx] + v).coerceIn(-1.2f, 1.2f)
                            val mag = abs(v)
                            if (mag > speechEnvelope[idx]) {
                                speechEnvelope[idx] = mag
                            }
                        }
                    }
                }
            }

            // 2. Synthesize scene-adaptive background music matching each scene's BgmMood
            val bgmBuffer = if (includeBgm) {
                SceneBgmSynthesizer.synthesizeForScenes(
                    scenes = scenes,
                    totalDurationMs = videoDurationMs,
                    sampleRate = MIX_SAMPLE_RATE
                )
            } else {
                null
            }

            if (spokenLinesCount == 0 && bgmBuffer == null) {
                return@withContext RichAudioMixResult(false, 0, false)
            }

            // 3. Mix dialogue + voice-ducked BGM into 16-bit little-endian PCM bytes
            val mixedPcm = mixDialogueAndDuckedBgmToPcm16(
                dialogue = dialogueBuffer,
                speechEnvelope = speechEnvelope,
                bgm = bgmBuffer,
                hasDialogue = spokenLinesCount > 0
            )

            // 4. Encode PCM -> 128 kbps AAC and mux into MP4
            val ok = muxVideoWithPcmAsAac(
                videoFile = videoOnlyFile,
                pcmBytes = mixedPcm,
                sampleRate = MIX_SAMPLE_RATE,
                channels = 1,
                outputMp4 = muxedFile
            )

            if (ok && muxedFile.exists() && muxedFile.length() > 1024L) {
                val backup = File(cacheDir, "backup_${System.currentTimeMillis()}.mp4")
                videoOnlyFile.copyTo(backup, overwrite = true)
                try {
                    muxedFile.copyTo(videoOnlyFile, overwrite = true)
                    backup.delete()
                    RichAudioMixResult(
                        attached = true,
                        dialogueSynthesizedCount = spokenLinesCount,
                        bgmAttached = bgmBuffer != null
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Failed replacing MP4 with rich audio muxed output", e)
                    backup.copyTo(videoOnlyFile, overwrite = true)
                    backup.delete()
                    RichAudioMixResult(false, 0, false)
                }
            } else {
                RichAudioMixResult(false, 0, false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Rich audio muxing skipped gracefully: ${e.message}")
            RichAudioMixResult(false, 0, false)
        } finally {
            tempWavFiles.forEach { runCatching { it.delete() } }
            runCatching { muxedFile.delete() }
        }
    }

    private data class ScheduledDialogueClip(
        val text: String,
        val pitch: Float,
        val speechRate: Float,
        val startSample: Int,
        val endSample: Int
    )

    private fun buildDialogueSchedule(
        scenes: List<StoryboardScene>,
        totalSamples: Int
    ): List<ScheduledDialogueClip> {
        val plannedTotalSec = scenes.sumOf { it.durationSeconds.coerceAtLeast(1) }.toDouble()
        val result = mutableListOf<ScheduledDialogueClip>()
        val speakerPitchOffsets = linkedMapOf<String, Pair<Float, Float>>()
        var cursor = 0

        scenes.forEachIndexed { idx, scene ->
            val fraction = scene.durationSeconds.coerceAtLeast(1).toDouble() / plannedTotalSec
            val segLen = if (idx == scenes.lastIndex) {
                (totalSamples - cursor).coerceAtLeast(0)
            } else {
                (totalSamples * fraction).toInt().coerceAtLeast(1)
            }
            val segStart = cursor
            val segEnd = (cursor + segLen).coerceAtMost(totalSamples)
            cursor = segEnd

            val lines = if (scene.dialogueLines.isNotEmpty()) {
                scene.dialogueLines.take(2)
            } else if (scene.caption.isNotBlank()) {
                listOf(
                    SceneDialogueLine(
                        speaker = "Narrator",
                        spokenTo = "Audience",
                        line = scene.caption,
                        voiceTone = VoiceTone.NARRATOR
                    )
                )
            } else {
                emptyList()
            }

            if (lines.isNotEmpty() && segEnd > segStart) {
                val leadIn = (MIX_SAMPLE_RATE * 0.18).toInt().coerceAtMost(segLen / 6)
                val usableLen = (segEnd - segStart - leadIn).coerceAtLeast(1)
                val slotLen = usableLen / lines.size
                lines.forEachIndexed { lineIdx, dl ->
                    val speakerKey = dl.speaker.trim().lowercase(Locale.US).ifBlank { "speaker_$lineIdx" }
                    val (pitch, rate) = speakerPitchOffsets.getOrPut(speakerKey) {
                        val basePitch = dl.voiceTone.pitch
                        val baseRate = dl.voiceTone.speechRate
                        // Guarantee distinct voices when multiple subjects converse in the same video
                        val slotOffset = when (speakerPitchOffsets.size % 3) {
                            0 -> 0.0f
                            1 -> if (basePitch < 1.0f) 0.24f else -0.18f
                            else -> 0.10f
                        }
                        ((basePitch + slotOffset).coerceIn(0.75f, 1.32f)) to baseRate.coerceIn(0.86f, 1.12f)
                    }
                    val clipStart = (segStart + leadIn + lineIdx * slotLen).coerceIn(segStart, segEnd)
                    val clipEnd = if (lineIdx == lines.lastIndex) {
                        segEnd
                    } else {
                        (clipStart + slotLen - (MIX_SAMPLE_RATE * 0.12).toInt()).coerceIn(clipStart, segEnd)
                    }
                    val cleanSpeech = dl.line.trim().take(240)
                    if (cleanSpeech.isNotBlank() && clipEnd > clipStart) {
                        result += ScheduledDialogueClip(
                            text = cleanSpeech,
                            pitch = pitch,
                            speechRate = rate,
                            startSample = clipStart,
                            endSample = clipEnd
                        )
                    }
                }
            }
        }
        return result
    }

    private suspend fun synthesizeMultiSpeakerClips(
        context: Context,
        requests: List<ScheduledDialogueClip>,
        language: AppLanguage,
        cacheDir: File,
        tempWavFiles: MutableList<File>
    ): List<Pair<ScheduledDialogueClip, File>> {
        if (requests.isEmpty()) return emptyList()
        return withTimeoutOrNull(26_000L) {
            suspendCancellableCoroutine { cont ->
                var ttsRef: TextToSpeech? = null
                val completed = mutableListOf<Pair<ScheduledDialogueClip, File>>()
                var currentIdx = 0

                fun finish() {
                    try {
                        ttsRef?.shutdown()
                    } catch (_: Exception) {
                    }
                    if (cont.isActive) {
                        cont.resume(completed.toList())
                    }
                }

                cont.invokeOnCancellation {
                    try {
                        ttsRef?.shutdown()
                    } catch (_: Exception) {
                    }
                }

                fun synthesizeNext(engine: TextToSpeech) {
                    if (currentIdx >= requests.size) {
                        finish()
                        return
                    }
                    val req = requests[currentIdx]
                    val wav = File(cacheDir, "dl_${System.currentTimeMillis()}_$currentIdx.wav")
                    tempWavFiles += wav
                    val uttId = "suyog_dl_$currentIdx"

                    engine.setPitch(req.pitch)
                    engine.setSpeechRate(req.speechRate)
                    val res = engine.synthesizeToFile(req.text, null, wav, uttId)
                    if (res != TextToSpeech.SUCCESS) {
                        currentIdx++
                        synthesizeNext(engine)
                    }
                }

                ttsRef = TextToSpeech(context.applicationContext) { status ->
                    if (status != TextToSpeech.SUCCESS) {
                        finish()
                        return@TextToSpeech
                    }
                    val engine = ttsRef ?: run {
                        finish()
                        return@TextToSpeech
                    }
                    val targetLocale = if (language == AppLanguage.HINDI) {
                        Locale.forLanguageTag("hi-IN")
                    } else {
                        Locale.US
                    }
                    val langResult = engine.setLanguage(targetLocale)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.US)
                    }

                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) {
                            val idx = currentIdx
                            val req = requests.getOrNull(idx)
                            val wav = tempWavFiles.lastOrNull()
                            if (req != null && wav != null && wav.exists() && wav.length() > 44L) {
                                completed += req to wav
                            }
                            currentIdx++
                            synthesizeNext(engine)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            currentIdx++
                            synthesizeNext(engine)
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            currentIdx++
                            synthesizeNext(engine)
                        }
                    })
                    synthesizeNext(engine)
                }
            }
        }.orEmpty()
    }

    internal fun mixDialogueAndDuckedBgmToPcm16(
        dialogue: FloatArray,
        speechEnvelope: FloatArray,
        bgm: FloatArray?,
        hasDialogue: Boolean
    ): ByteArray {
        val n = dialogue.size
        val out = ByteArray(n * 2)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

        // Smooth follower for automatic voice-ducking
        var smoothSpeech = 0f
        val attack = 0.04f
        val release = 0.0018f

        for (i in 0 until n) {
            val envIn = if (hasDialogue && speechEnvelope[i] > 0.015f) 1f else 0f
            smoothSpeech += if (envIn > smoothSpeech) {
                (envIn - smoothSpeech) * attack
            } else {
                (envIn - smoothSpeech) * release
            }

            val bgmGain = if (hasDialogue) {
                // Smoothly duck BGM to 22% while a subject speaks, swell to 52% during pauses
                0.52f - 0.30f * smoothSpeech
            } else {
                0.68f
            }

            val voiceSample = if (hasDialogue) dialogue[i] * 0.94f else 0f
            val bgmSample = if (bgm != null && i < bgm.size) bgm[i] * bgmGain else 0f
            val mixed = tanh((voiceSample + bgmSample).toDouble()).toFloat()
            val pcm16 = (mixed * 32_767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            bb.putShort(i * 2, pcm16)
        }
        return out
    }

    private fun probeVideoDurationMs(videoFile: File): Long? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(videoFile.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") &&
                    fmt.containsKey(MediaFormat.KEY_DURATION)
                ) {
                    return (fmt.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(1_000L)
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private data class WavHeader(
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val dataOffset: Int,
        val dataSize: Int
    )

    private fun parseWavHeader(file: File): WavHeader? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 44) return null
                val header = ByteArray(44)
                raf.readFully(header)
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val riff = String(header, 0, 4)
                val wave = String(header, 8, 4)
                if (riff != "RIFF" || wave != "WAVE") return null
                val channels = bb.getShort(22).toInt().coerceIn(1, 2)
                val sampleRate = bb.getInt(24).coerceIn(8_000, 48_000)
                val bitsPerSample = bb.getShort(34).toInt()
                if (bitsPerSample != 16) return null
                val dataSize = (raf.length() - 44).toInt().coerceAtLeast(0)
                WavHeader(sampleRate, channels, bitsPerSample, 44, dataSize)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeWavToResampledMonoFloat(wavFile: File, targetRate: Int): FloatArray? {
        val hdr = parseWavHeader(wavFile) ?: return null
        if (hdr.dataSize <= 0) return null
        val raw = wavFile.readBytes()
        val end = (hdr.dataOffset + hdr.dataSize).coerceAtMost(raw.size)
        val byteCount = end - hdr.dataOffset
        val frameBytes = hdr.channels * 2
        val srcFrames = byteCount / frameBytes
        if (srcFrames <= 0) return null

        val bb = ByteBuffer.wrap(raw, hdr.dataOffset, srcFrames * frameBytes).order(ByteOrder.LITTLE_ENDIAN)
        val monoSrc = FloatArray(srcFrames)
        for (i in 0 until srcFrames) {
            val base = i * frameBytes
            val sample = if (hdr.channels == 2) {
                (bb.getShort(base).toFloat() + bb.getShort(base + 2).toFloat()) * 0.5f
            } else {
                bb.getShort(base).toFloat()
            }
            monoSrc[i] = sample / 32_768f
        }

        if (hdr.sampleRate == targetRate) return monoSrc
        val dstFrames = ((srcFrames.toLong() * targetRate) / hdr.sampleRate).toInt().coerceAtLeast(1)
        val resampled = FloatArray(dstFrames)
        val ratio = (srcFrames - 1).toDouble() / dstFrames.coerceAtLeast(1).toDouble()
        for (i in 0 until dstFrames) {
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceAtMost(srcFrames - 1)
            val frac = (pos - idx0).toFloat()
            resampled[i] = monoSrc[idx0] * (1f - frac) + monoSrc[idx1] * frac
        }
        return resampled
    }

    private fun muxVideoWithPcmAsAac(
        videoFile: File,
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        outputMp4: File
    ): Boolean {
        if (pcmBytes.isEmpty()) return false

        val videoExtractor = MediaExtractor()
        var audioCodec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            var videoTrackIndex = -1
            var videoFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrackIndex = i
                    videoFormat = fmt
                    break
                }
            }
            if (videoTrackIndex < 0 || videoFormat == null) return false
            videoExtractor.selectTrack(videoTrackIndex)

            val videoDurationUs = if (videoFormat.containsKey(MediaFormat.KEY_DURATION)) {
                videoFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                90_000_000L
            }

            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channels
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }

            audioCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioCodec.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioCodec.start()

            val bytesPerSampleFrame = channels * 2
            var pcmOffset = 0
            var totalSamplesFed = 0L
            var inputDone = false
            var outputDone = false
            var resolvedAudioFormat: MediaFormat? = null
            val encodedAudioSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
            val bufferInfo = MediaCodec.BufferInfo()

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = audioCodec.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val inBuffer = audioCodec.getInputBuffer(inIndex)
                        if (inBuffer != null) {
                            inBuffer.clear()
                            val remaining = pcmBytes.size - pcmOffset
                            if (remaining <= 0) {
                                audioCodec.queueInputBuffer(
                                    inIndex, 0, 0,
                                    (totalSamplesFed * 1_000_000L) / sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val chunk = remaining.coerceAtMost(inBuffer.capacity())
                                inBuffer.put(pcmBytes, pcmOffset, chunk)
                                val ptsUs = (totalSamplesFed * 1_000_000L) / sampleRate
                                audioCodec.queueInputBuffer(inIndex, 0, chunk, ptsUs, 0)
                                pcmOffset += chunk
                                totalSamplesFed += (chunk / bytesPerSampleFrame)
                            }
                        }
                    }
                }

                val outIndex = audioCodec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        resolvedAudioFormat = audioCodec.outputFormat
                    }
                    outIndex >= 0 -> {
                        val outBuf = audioCodec.getOutputBuffer(outIndex)
                        val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (outBuf != null && !isConfig && bufferInfo.size > 0 && bufferInfo.presentationTimeUs <= videoDurationUs + 250_000L) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val copy = ByteArray(bufferInfo.size)
                            outBuf.get(copy)
                            val infoCopy = MediaCodec.BufferInfo().apply {
                                offset = 0
                                size = copy.size
                                presentationTimeUs = bufferInfo.presentationTimeUs
                                flags = bufferInfo.flags
                            }
                            encodedAudioSamples.add(copy to infoCopy)
                        }
                        audioCodec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (resolvedAudioFormat == null || encodedAudioSamples.isEmpty()) return false

            muxer = MediaMuxer(outputMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(resolvedAudioFormat)
            muxer.start()
            muxerStarted = true

            val videoBuf = ByteBuffer.allocate(512 * 1024)
            val videoInfo = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = videoExtractor.readSampleData(videoBuf, 0)
                if (sampleSize < 0) break
                videoInfo.offset = 0
                videoInfo.size = sampleSize
                videoInfo.presentationTimeUs = videoExtractor.sampleTime
                videoInfo.flags = translateExtractorFlagsToCodecFlags(videoExtractor.sampleFlags)
                muxer.writeSampleData(outVideoTrack, videoBuf, videoInfo)
                videoExtractor.advance()
            }

            for ((bytes, info) in encodedAudioSamples) {
                muxer.writeSampleData(outAudioTrack, ByteBuffer.wrap(bytes), info)
            }

            return true
        } finally {
            try {
                videoExtractor.release()
            } catch (_: Exception) {
            }
            try {
                audioCodec?.stop()
            } catch (_: Exception) {
            }
            try {
                audioCodec?.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Converts MediaExtractor.SAMPLE_FLAG_* bitmask flags to MediaCodec.BUFFER_FLAG_* bitmask flags
     * so MediaMuxer receives strictly valid codec buffer flags across all Android API levels.
     */
    internal fun translateExtractorFlagsToCodecFlags(
        sampleFlags: Int,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Int {
        var codecFlags = 0
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if (sdkInt >= Build.VERSION_CODES.O &&
            (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0
        ) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return codecFlags
    }
}
