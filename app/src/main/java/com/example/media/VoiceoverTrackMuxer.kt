package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.AppLanguage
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

private const val TAG = "VoiceoverMuxer"

/**
 * Optional on-device voiceover synthesis & AAC audio muxer for rendered MP4 reels.
 * Uses Android's built-in TextToSpeech (synthesizeToFile -> WAV) + MediaCodec AAC encoder +
 * MediaMuxer to combine spoken narration with an already-rendered H.264 MP4 track.
 * Always fails gracefully without harming the rendered video if TTS or AAC is unsupported.
 */
object VoiceoverTrackMuxer {

    suspend fun attachVoiceoverToMp4(
        context: Context,
        videoOnlyFile: File,
        narrationScript: String,
        language: AppLanguage
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanScript = narrationScript.trim()
        if (cleanScript.isBlank() || !videoOnlyFile.exists() || videoOnlyFile.length() < 1024L) {
            return@withContext false
        }

        val cacheDir = File(context.cacheDir, "voiceover_tmp").apply { mkdirs() }
        val wavFile = File(cacheDir, "vo_${System.currentTimeMillis()}.wav")
        val muxedFile = File(cacheDir, "muxed_${System.currentTimeMillis()}.mp4")

        try {
            val synthesized = synthesizeScriptToWav(context, cleanScript, language, wavFile)
            if (!synthesized || !wavFile.exists() || wavFile.length() <= 44L) {
                return@withContext false
            }

            val ok = muxVideoWithWavAsAac(videoOnlyFile, wavFile, muxedFile)
            if (ok && muxedFile.exists() && muxedFile.length() > 1024L) {
                val backup = File(cacheDir, "backup_${System.currentTimeMillis()}.mp4")
                videoOnlyFile.copyTo(backup, overwrite = true)
                try {
                    muxedFile.copyTo(videoOnlyFile, overwrite = true)
                    backup.delete()
                    true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed replacing MP4 with voiceover muxed output", e)
                    backup.copyTo(videoOnlyFile, overwrite = true)
                    backup.delete()
                    false
                }
            } else {
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voiceover muxing skipped gracefully: ${e.message}")
            false
        } finally {
            wavFile.delete()
            muxedFile.delete()
        }
    }

    private suspend fun synthesizeScriptToWav(
        context: Context,
        script: String,
        language: AppLanguage,
        targetWav: File
    ): Boolean {
        return withTimeoutOrNull(18_000L) {
            suspendCancellableCoroutine { cont ->
                var ttsRef: TextToSpeech? = null
                val utteranceId = "suyog_vo_${System.currentTimeMillis()}"

                fun finish(success: Boolean) {
                    try {
                        ttsRef?.shutdown()
                    } catch (_: Exception) {
                    }
                    if (cont.isActive) {
                        cont.resume(success)
                    }
                }

                cont.invokeOnCancellation {
                    try {
                        ttsRef?.shutdown()
                    } catch (_: Exception) {
                    }
                }

                ttsRef = TextToSpeech(context.applicationContext) { status ->
                    if (status != TextToSpeech.SUCCESS) {
                        finish(false)
                        return@TextToSpeech
                    }
                    val engine = ttsRef ?: run {
                        finish(false)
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
                    engine.setSpeechRate(0.95f)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) {
                            if (id == utteranceId) finish(true)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            if (id == utteranceId) finish(false)
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            if (id == utteranceId) finish(false)
                        }
                    })

                    val synthRes = engine.synthesizeToFile(
                        script.take(900),
                        null,
                        targetWav,
                        utteranceId
                    )
                    if (synthRes != TextToSpeech.SUCCESS) {
                        finish(false)
                    }
                }
            }
        } ?: false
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

    private fun muxVideoWithWavAsAac(
        videoFile: File,
        wavFile: File,
        outputMp4: File
    ): Boolean {
        val wavHeader = parseWavHeader(wavFile) ?: return false
        if (wavHeader.dataSize <= 0) return false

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
                60_000_000L
            }

            // Encode PCM WAV -> AAC frames in memory buffers first so MediaMuxer tracks can start cleanly
            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                wavHeader.sampleRate,
                wavHeader.channels
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }

            audioCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioCodec.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioCodec.start()

            val pcmBytes = wavFile.readBytes().copyOfRange(
                wavHeader.dataOffset,
                (wavHeader.dataOffset + wavHeader.dataSize).coerceAtMost(wavFile.length().toInt())
            )
            val bytesPerSampleFrame = wavHeader.channels * (wavHeader.bitsPerSample / 8)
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
                                    (totalSamplesFed * 1_000_000L) / wavHeader.sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val chunk = remaining.coerceAtMost(inBuffer.capacity())
                                inBuffer.put(pcmBytes, pcmOffset, chunk)
                                val ptsUs = (totalSamplesFed * 1_000_000L) / wavHeader.sampleRate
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
                        if (outBuf != null && !isConfig && bufferInfo.size > 0 && bufferInfo.presentationTimeUs <= videoDurationUs) {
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

            // Copy video samples untouched
            val videoBuf = ByteBuffer.allocate(512 * 1024)
            val videoInfo = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = videoExtractor.readSampleData(videoBuf, 0)
                if (sampleSize < 0) break
                videoInfo.offset = 0
                videoInfo.size = sampleSize
                videoInfo.presentationTimeUs = videoExtractor.sampleTime
                videoInfo.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(outVideoTrack, videoBuf, videoInfo)
                videoExtractor.advance()
            }

            // Write AAC voiceover samples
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
}
