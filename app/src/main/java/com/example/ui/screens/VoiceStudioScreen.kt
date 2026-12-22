package com.example.ui.screens

import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AIOrchestrator
import com.example.ai.AIRequest
import com.example.ai.AIType
import com.example.data.ai.GeminiAiService
import com.example.data.ai.intelligence.PromptDirectiveParser
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaManager
import com.example.data.model.AppLanguage
import com.example.media.StudioMediaExporter
import com.example.ui.components.CuteAiRobotMascot
import com.example.ui.theme.PastelPeachAccent
import com.example.ui.theme.PastelPeachBg
import com.example.ui.theme.PastelPeachBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Minimal single-prompt Voice Studio:
 * Users type what should be spoken (and optionally tone cues like "deep slow voice: ...").
 * Language, tone, pitch & speed are auto-detected with zero option chips or sliders.
 */
@Composable
fun VoiceStudioScreen(
    initialScript: String = "",
    currentLanguage: AppLanguage,
    aiService: GeminiAiService,
    aiOrchestrator: AIOrchestrator? = null,
    isGuestMode: Boolean,
    guestQuotaManager: GuestQuotaManager,
    onGuestLimitReached: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = currentLanguage == AppLanguage.HINDI

    var scriptText by remember { mutableStateOf(initialScript) }
    LaunchedEffect(initialScript) {
        if (initialScript.isNotBlank()) {
            scriptText = initialScript
        }
    }

    val detectedDirectives = remember(scriptText, currentLanguage) {
        PromptDirectiveParser.parseVoicePrompt(scriptText, currentLanguage)
    }

    var isGeneratingAudio by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var generatedWavFile by remember { mutableStateOf<File?>(null) }
    var lastDetectedToneLabel by remember { mutableStateOf("") }

    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayback() {
        runCatching {
            mediaPlayerRef.value?.stop()
            mediaPlayerRef.value?.release()
        }
        mediaPlayerRef.value = null
        isPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose { stopPlayback() }
    }

    fun playAudioFile(file: File) {
        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    isPlaying = false
                    release()
                    mediaPlayerRef.value = null
                }
                setOnErrorListener { player, _, _ ->
                    isPlaying = false
                    player.release()
                    mediaPlayerRef.value = null
                    true
                }
                prepare()
                start()
            }
            mediaPlayerRef.value = mp
            isPlaying = true
        } catch (e: Exception) {
            onShowSnackbar(
                if (isHindi) "ऑडियो चलाने में समस्या आई।" else "Could not play audio right now."
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Friendly Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = PastelPeachBg),
            border = BorderStroke(1.dp, PastelPeachBorder),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CuteAiRobotMascot(size = 64.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isHindi) "वॉइस स्टूडियो" else "Voice Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = PastelPeachAccent
                    )
                    Text(
                        text = if (isHindi) {
                            "बस लिखें — भाषा और आवाज़ का टोन अपने-आप सेट हो जाएगा"
                        } else {
                            "Just type — language & voice tone are auto-detected"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Single Prompt Box + Generate Button
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(22.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = scriptText,
                    onValueChange = { scriptText = it },
                    label = {
                        Text(if (isHindi) "टेक्स्ट लिखें" else "Voice Prompt")
                    },
                    placeholder = {
                        Text(
                            if (isHindi) {
                                "जैसे: नमस्ते दोस्तों! या deep slow voice: Welcome back…"
                            } else {
                                "e.g. Hello friends! Or deep slow voice: Welcome to the story…"
                            }
                        )
                    },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_script_input")
                )

                // Read-only auto-detected language & tone badge
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = buildString {
                            append(if (isHindi) "ऑटो: " else "Auto: ")
                            append(detectedDirectives.language.nativeLabel)
                            append(" · ")
                            append(if (isHindi) detectedDirectives.toneLabelHi else detectedDirectives.toneLabelEn)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }

                Button(
                    onClick = {
                        val clean = scriptText.trim()
                        if (clean.isBlank()) {
                            onShowSnackbar(
                                if (isHindi) "पहले कुछ टेक्स्ट लिखें!" else "Please type some words first!"
                            )
                            return@Button
                        }
                        if (isGuestMode && !guestQuotaManager.canUseFeatureInGuestMode()) {
                            onGuestLimitReached()
                            return@Button
                        }
                        val directives = PromptDirectiveParser.parseVoicePrompt(clean, currentLanguage)
                        stopPlayback()
                        scope.launch {
                            isGeneratingAudio = true
                            try {
                                val audioFile: File? = if (aiOrchestrator != null) {
                                    val res = aiOrchestrator.generate(
                                        AIRequest(
                                            type = AIType.VOICE,
                                            prompt = directives.spokenText,
                                            metadata = mapOf(
                                                "mode" to "audio",
                                                "language" to directives.language.wireValue,
                                                "pitch" to directives.pitch.toString(),
                                                "speed" to directives.speed.toString(),
                                                "preferMale" to directives.preferMale.toString(),
                                                "allowDuplicate" to "true"
                                            )
                                        )
                                    )
                                    val orchFile = res.output?.let { File(it) }?.takeIf { res.success && it.exists() && it.length() > 64L }
                                    orchFile ?: synthesizeVoiceToWavFile(
                                        context = context,
                                        text = directives.spokenText,
                                        language = directives.language,
                                        pitch = directives.pitch,
                                        speed = directives.speed,
                                        preferMale = directives.preferMale
                                    )
                                } else {
                                    synthesizeVoiceToWavFile(
                                        context = context,
                                        text = directives.spokenText,
                                        language = directives.language,
                                        pitch = directives.pitch,
                                        speed = directives.speed,
                                        preferMale = directives.preferMale
                                    )
                                }
                                if (audioFile != null && audioFile.exists() && audioFile.length() > 64L) {
                                    generatedWavFile = audioFile
                                    lastDetectedToneLabel = "${directives.language.nativeLabel} · ${
                                        if (isHindi) directives.toneLabelHi else directives.toneLabelEn
                                    }"
                                    if (isGuestMode) guestQuotaManager.recordUsage(GuestFeatureType.CHAT)
                                    playAudioFile(audioFile)
                                    onShowSnackbar(
                                        if (isHindi) "वॉइस तैयार है! अब सुनें, सेव या शेयर करें।"
                                        else "Voice ready! Playing now."
                                    )
                                } else {
                                    onShowSnackbar(
                                        if (isHindi) "इस डिवाइस पर वॉइस इंजन उपलब्ध नहीं है।"
                                        else "Voice engine is unavailable on this device right now."
                                    )
                                }
                            } finally {
                                isGeneratingAudio = false
                            }
                        }
                    },
                    enabled = !isGeneratingAudio,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PastelPeachAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("generate_voice_button")
                ) {
                    if (isGeneratingAudio) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(if (isHindi) "वॉइस बनाई जा रही है…" else "Creating Voice…")
                    } else {
                        Icon(imageVector = Icons.Filled.RecordVoiceOver, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isHindi) "आवाज़ बनाएं और सुनें" else "Generate & Play Voice",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        }

        // Playback, Download & Share Card once generated
        generatedWavFile?.takeIf { it.exists() }?.let { audioFile ->
            val audioExt = audioFile.extension.uppercase(Locale.ROOT).ifBlank { "WAV" }
            val audioMime = if (audioExt == "MP3") "audio/mpeg" else "audio/wav"
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "आपकी वॉइस तैयार है" else "Your Voice Clip",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = buildString {
                                    if (lastDetectedToneLabel.isNotBlank()) append(lastDetectedToneLabel).append(" · ")
                                    append((audioFile.length() / 1024).coerceAtLeast(1)).append(" KB ").append(audioExt)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isPlaying) stopPlayback() else playAudioFile(audioFile)
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("voice_play_stop_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Stop audio" else "Play audio",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPlaying) (if (isHindi) "रोकें" else "Stop") else (if (isHindi) "सुनें" else "Play"))
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val saved = StudioMediaExporter.saveAudioToDownloads(
                                        context = context,
                                        sourceFile = audioFile,
                                        displayTitle = scriptText.take(28).ifBlank { "suyog_voice" }
                                    )
                                    saved.onSuccess { path ->
                                        onShowSnackbar(
                                            if (isHindi) "ऑडियो सेव हो गया: $path"
                                            else "Saved audio to $path"
                                        )
                                    }.onFailure { err ->
                                        onShowSnackbar(err.localizedMessage ?: "Could not save audio.")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Save audio",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isHindi) "सेव" else "Save")
                        }
                        OutlinedButton(
                            onClick = {
                                val ok = StudioMediaExporter.shareFile(
                                    context = context,
                                    file = audioFile,
                                    mimeType = audioMime,
                                    chooserTitle = if (isHindi) "वॉइस शेयर करें" else "Share Voice"
                                )
                                if (!ok) {
                                    onShowSnackbar(if (isHindi) "ऑडियो शेयर नहीं हो सका।" else "Could not open share sheet.")
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share audio",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

private suspend fun synthesizeVoiceToWavFile(
    context: android.content.Context,
    text: String,
    language: AppLanguage,
    pitch: Float,
    speed: Float,
    preferMale: Boolean = true
): File? = withContext(Dispatchers.IO) {
    val outDir = File(context.filesDir, "studio_media").apply { mkdirs() }
    val outFile = File(outDir, "suyog_voice_${System.currentTimeMillis()}.wav")
    var ttsInstance: TextToSpeech? = null
    try {
        val ok = suspendCancellableCoroutine<Boolean> { cont ->
            var resumed = false
            fun finish(value: Boolean) {
                if (!resumed && cont.isActive) {
                    resumed = true
                    cont.resume(value)
                }
            }

            ttsInstance = TextToSpeech(context.applicationContext) { status ->
                val tts = ttsInstance
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    finish(false)
                    return@TextToSpeech
                }
                val preferredLocale = if (language == AppLanguage.HINDI) Locale.forLanguageTag("hi-IN") else Locale.US
                var activeLocale = preferredLocale
                val langSupport = runCatching { tts.setLanguage(preferredLocale) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
                    val deviceLocale = Locale.getDefault()
                    val deviceSupport = runCatching { tts.setLanguage(deviceLocale) }
                        .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                    activeLocale = if (deviceSupport != TextToSpeech.LANG_MISSING_DATA && deviceSupport != TextToSpeech.LANG_NOT_SUPPORTED) {
                        deviceLocale
                    } else {
                        runCatching { tts.setLanguage(Locale.US) }
                        Locale.US
                    }
                }
                if (preferMale) {
                    com.example.ai.DefaultCloudTtsProvider.selectPreferredMaleVoice(tts, activeLocale)?.let { maleVoice ->
                        runCatching { tts.voice = maleVoice }
                    }
                }
                tts.setPitch(pitch.coerceIn(0.6f, 1.6f))
                tts.setSpeechRate(speed.coerceIn(0.6f, 1.6f))

                val utteranceId = "suyog_voice_${System.currentTimeMillis()}"
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId) finish(true)
                    }

                    @Deprecated("Deprecated in Android API")
                    override fun onError(id: String?) {
                        if (id == utteranceId) finish(false)
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) finish(false)
                    }
                })
                val queued = tts.synthesizeToFile(text.take(1200), null, outFile, utteranceId)
                if (queued != TextToSpeech.SUCCESS) {
                    finish(false)
                }
            }
            cont.invokeOnCancellation {
                runCatching { ttsInstance?.stop() }
            }
        }
        if (ok && outFile.exists() && outFile.length() > 64L) outFile else null
    } catch (_: Exception) {
        null
    } finally {
        runCatching {
            ttsInstance?.stop()
            ttsInstance?.shutdown()
        }
    }
}
