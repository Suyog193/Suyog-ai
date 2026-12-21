package com.example.ui.screens

import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaManager
import com.example.data.model.AppLanguage
import com.example.media.StudioMediaExporter
import com.example.ui.components.CuteAiRobotMascot
import com.example.ui.theme.PastelPeachAccent
import com.example.ui.theme.PastelPeachBg
import com.example.ui.theme.PastelPeachBorder
import com.example.ui.theme.PastelPurpleAccent
import com.example.ui.theme.PastelSkyAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

private data class VoiceStylePreset(
    val id: String,
    val labelEn: String,
    val labelHi: String,
    val pitch: Float,
    val speed: Float
)

private val FamilyVoicePresets = listOf(
    VoiceStylePreset("natural_male", "Natural Male", "नेचुरल मेल वॉइस", pitch = 0.92f, speed = 0.97f),
    VoiceStylePreset("storyteller", "Storyteller", "कहानीकार", pitch = 0.98f, speed = 0.94f),
    VoiceStylePreset("narrator", "Cinema Voice", "सिनेमा वॉइस", pitch = 0.80f, speed = 0.90f),
    VoiceStylePreset("teacher", "Calm Teacher", "शांत शिक्षक", pitch = 0.95f, speed = 0.88f),
    VoiceStylePreset("robot", "Cute Robot", "क्यूट रोबोट", pitch = 1.24f, speed = 1.05f),
    VoiceStylePreset("kid", "Cheerful Kid", "खुशमिज़ाज", pitch = 1.32f, speed = 1.02f)
)

/**
 * Simple, friendly, real AI Voice Generator powered by Android's native Text-to-Speech synthesizer
 * + Gemini AI script writer, with real WAV audio file generation, playback, and sharing.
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

    var voiceLang by remember(currentLanguage) { mutableStateOf(currentLanguage) }
    var selectedPreset by remember { mutableStateOf(FamilyVoicePresets.first()) }
    var speechRate by remember { mutableFloatStateOf(selectedPreset.speed) }
    var voicePitch by remember { mutableFloatStateOf(selectedPreset.pitch) }
    var isWritingScript by remember { mutableStateOf(false) }
    var isGeneratingAudio by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var generatedWavFile by remember { mutableStateOf<File?>(null) }
    var lastVoiceProviderLabel by remember { mutableStateOf("") }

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
                if (isHindi) "ऑडियो चलाने में समस्या आई।" else "Could not play audio: ${e.localizedMessage ?: "unknown error"}"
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
                        text = if (isHindi) "AI वॉइस जनरेटर" else "AI Voice Generator",
                        style = MaterialTheme.typography.titleLarge,
                        color = PastelPeachAccent
                    )
                    Text(
                        text = if (isHindi) {
                            "कुछ भी लिखें और प्यारी AI आवाज़ में सुनें और शेयर करें!"
                        } else {
                            "Type anything and turn it into friendly spoken audio you can play and share!"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Script Input + AI Writer helper
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(22.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isHindi) "बोलने के लिए टेक्स्ट लिखें" else "What should the voice say?",
                        style = MaterialTheme.typography.titleSmall
                    )
                    OutlinedButton(
                        onClick = {
                            if (isGuestMode && !guestQuotaManager.canUseFeatureInGuestMode()) {
                                onGuestLimitReached()
                                return@OutlinedButton
                            }
                            scope.launch {
                                isWritingScript = true
                                try {
                                    val idea = scriptText.trim().ifBlank {
                                        if (voiceLang == AppLanguage.HINDI) "एक प्यारी छोटी कहानी की शुरुआत" else "A cheerful short story intro for kids and families"
                                    }
                                    val generatedScript = if (aiOrchestrator != null) {
                                        val orchestrated = aiOrchestrator.generate(
                                            AIRequest(
                                                type = AIType.VOICE,
                                                prompt = idea,
                                                metadata = mapOf(
                                                    "mode" to "script",
                                                    "language" to voiceLang.wireValue
                                                )
                                            )
                                        )
                                        if (orchestrated.success && !orchestrated.output.isNullOrBlank()) {
                                            orchestrated.output.trim()
                                        } else {
                                            throw IllegalStateException(orchestrated.error ?: "Voice script failed")
                                        }
                                    } else {
                                        val result = aiService.streamChatTurn(
                                            mode = com.example.data.model.ChatWorkspaceMode.CHAT,
                                            historyMessages = emptyList(),
                                            userPrompt = if (voiceLang == AppLanguage.HINDI) {
                                                "इस विषय पर 2 से 3 सरल, प्यारी और बोलने लायक हिंदी पंक्तियाँ लिखें (बिना स्टार या इमोजी के): $idea"
                                            } else {
                                                "Write a warm, friendly 2-3 sentence voiceover script (plain text only, no markdown or emojis) about: $idea"
                                            },
                                            attachedImage = null,
                                            preferredLanguage = voiceLang,
                                            onChunk = {}
                                        )
                                        result.text.trim()
                                    }
                                    scriptText = generatedScript
                                    if (isGuestMode) guestQuotaManager.recordUsage(GuestFeatureType.CHAT)
                                } catch (e: Exception) {
                                    onShowSnackbar(
                                        if (isHindi) "AI स्क्रिप्ट नहीं लिख सका। कृपया इंटरनेट जांचें।"
                                        else "Could not write script right now. Check your internet."
                                    )
                                } finally {
                                    isWritingScript = false
                                }
                            }
                        },
                        enabled = !isWritingScript && !isGeneratingAudio,
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("voice_ai_write_script_button")
                    ) {
                        if (isWritingScript) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = PastelPurpleAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "AI से लिखवाएं" else "Write with AI",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                OutlinedTextField(
                    value = scriptText,
                    onValueChange = { scriptText = it },
                    placeholder = {
                        Text(
                            if (isHindi) "जैसे: नमस्ते दोस्तों! आज हम एक मज़ेदार कहानी सुनेंगे…"
                            else "Example: Hello friends! Welcome to our magical bedtime story…"
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_script_input")
                )

                // Voice Language & Style Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = voiceLang == lang,
                            onClick = { voiceLang = lang },
                            label = { Text(lang.nativeLabel) },
                            modifier = Modifier.testTag("voice_lang_${lang.wireValue}")
                        )
                    }
                }

                Text(
                    text = if (isHindi) "आवाज़ का स्टाइल चुनें" else "Pick a Voice Style",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FamilyVoicePresets.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset.id == preset.id,
                            onClick = {
                                selectedPreset = preset
                                speechRate = preset.speed
                                voicePitch = preset.pitch
                            },
                            label = { Text(if (isHindi) preset.labelHi else preset.labelEn) },
                            modifier = Modifier.testTag("voice_preset_${preset.id}")
                        )
                    }
                }

                // Simple Speed & Pitch sliders
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "बोलने की गति" else "Voice Speed",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fx", speechRate),
                            style = MaterialTheme.typography.labelMedium,
                            color = PastelSkyAccent
                        )
                    }
                    Slider(
                        value = speechRate,
                        onValueChange = { speechRate = it },
                        valueRange = 0.65f..1.45f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "आवाज़ की टोन (पिच)" else "Voice Tone (Pitch)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fx", voicePitch),
                            style = MaterialTheme.typography.labelMedium,
                            color = PastelPurpleAccent
                        )
                    }
                    Slider(
                        value = voicePitch,
                        onValueChange = { voicePitch = it },
                        valueRange = 0.65f..1.50f
                    )
                }

                // Big Rounded Generate Voice Button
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
                        stopPlayback()
                        scope.launch {
                            isGeneratingAudio = true
                            try {
                                val preferMale = selectedPreset.id in setOf("natural_male", "storyteller", "narrator", "teacher")
                                val synthesizedPair: Pair<File?, String> = if (aiOrchestrator != null) {
                                    val res = aiOrchestrator.generate(
                                        AIRequest(
                                            type = AIType.VOICE,
                                            prompt = clean,
                                            metadata = mapOf(
                                                "mode" to "audio",
                                                "language" to voiceLang.wireValue,
                                                "pitch" to voicePitch.toString(),
                                                "speed" to speechRate.toString(),
                                                "preferMale" to preferMale.toString(),
                                                "allowDuplicate" to "true"
                                            )
                                        )
                                    )
                                    val file = res.output?.let { File(it) }?.takeIf { res.success && it.exists() }
                                    file to (res.providerUsed ?: "Natural Male Voice")
                                } else {
                                    val fallbackFile = synthesizeVoiceToWavFile(
                                        context = context,
                                        text = clean,
                                        language = voiceLang,
                                        pitch = voicePitch,
                                        speed = speechRate,
                                        preferMale = preferMale
                                    )
                                    fallbackFile to "Android Natural Male TTS"
                                }
                                val audioFile = synthesizedPair.first
                                if (audioFile != null && audioFile.exists() && audioFile.length() > 64L) {
                                    generatedWavFile = audioFile
                                    lastVoiceProviderLabel = synthesizedPair.second
                                    if (isGuestMode) guestQuotaManager.recordUsage(GuestFeatureType.CHAT)
                                    playAudioFile(audioFile)
                                    onShowSnackbar(
                                        if (isHindi) "AI वॉइस तैयार है! अब सुनें, डाउनलोड या शेयर करें।"
                                        else "AI Voice ready (${synthesizedPair.second})! Playing now."
                                    )
                                } else {
                                    onShowSnackbar(
                                        if (isHindi) "इस डिवाइस पर TTS वॉइस इंजन उपलब्ध नहीं है।"
                                        else "Voice engine is unavailable right now. Please retry."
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
                        Text(if (isHindi) "वॉइस बनाई जा रही है…" else "Creating AI Voice…")
                    } else {
                        Icon(imageVector = Icons.Filled.RecordVoiceOver, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isHindi) "AI आवाज़ बनाएं और सुनें" else "Generate & Play Voice",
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
                                text = if (isHindi) "आपकी AI वॉइस तैयार है" else "Your AI Voice Clip",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = buildString {
                                    append(if (isHindi) selectedPreset.labelHi else selectedPreset.labelEn)
                                    if (lastVoiceProviderLabel.isNotBlank()) append(" · ").append(lastVoiceProviderLabel)
                                    append(" · ").append((audioFile.length() / 1024).coerceAtLeast(1)).append(" KB ").append(audioExt)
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
                                        displayTitle = scriptText.take(28).ifBlank { "suyog_ai_voice" }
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
                            modifier = Modifier.testTag("voice_download_button")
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
                                    chooserTitle = if (isHindi) "AI वॉइस शेयर करें" else "Share AI Voice"
                                )
                                if (!ok) {
                                    onShowSnackbar(if (isHindi) "ऑडियो शेयर नहीं हो सका।" else "Could not open share sheet.")
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("voice_share_button")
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
                val locale = if (language == AppLanguage.HINDI) Locale.forLanguageTag("hi-IN") else Locale.US
                tts.language = locale
                if (preferMale) {
                    com.example.ai.DefaultCloudTtsProvider.selectPreferredMaleVoice(tts, locale)?.let { maleVoice ->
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
