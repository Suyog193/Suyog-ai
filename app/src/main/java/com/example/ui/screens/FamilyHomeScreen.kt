package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.CreateToolMode
import com.example.data.model.CreationType
import com.example.data.model.StudioCreation
import com.example.ui.components.CuteAiRobotMascot
import com.example.ui.theme.IsLightStudioTheme
import com.example.ui.theme.PastelMintAccent
import com.example.ui.theme.PastelMintBg
import com.example.ui.theme.PastelMintBorder
import com.example.ui.theme.PastelPeachAccent
import com.example.ui.theme.PastelPeachBg
import com.example.ui.theme.PastelPeachBorder
import com.example.ui.theme.PastelPinkAccent
import com.example.ui.theme.PastelPinkBg
import com.example.ui.theme.PastelPinkBorder
import com.example.ui.theme.PastelPurpleAccent
import com.example.ui.theme.PastelPurpleBg
import com.example.ui.theme.PastelPurpleBorder
import com.example.ui.theme.PastelSkyAccent
import com.example.ui.theme.PastelSkyBg
import com.example.ui.theme.PastelSkyBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Simple, colorful, family-friendly Home Screen:
 * - Friendly Welcome Card + Cute AI Robot assistant
 * - 1-tap cards for AI Image, AI Video, AI Chatbot, AI Voice, and Magic AI Photo Editor
 * - Trending Templates carousel
 * - Recent Creations gallery
 */
@Composable
fun FamilyHomeScreen(
    displayName: String,
    currentLanguage: AppLanguage,
    creations: List<StudioCreation>,
    onOpenTool: (CreateToolMode, String?) -> Unit,
    onOpenExplore: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCreation: (StudioCreation) -> Unit,
    onOpenVoiceAssistant: () -> Unit = {}
) {
    val isHindi = currentLanguage == AppLanguage.HINDI
    val firstName = remember(displayName) {
        displayName.trim().substringBefore(" ").ifBlank { if (isHindi) "दोस्त" else "Friend" }
    }
    val trendingTemplates = remember { FamilyTemplatesCatalog.templates.take(6) }
    val recentCreations = remember(creations) { creations.take(6) }
    val isLight = IsLightStudioTheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Friendly Welcome Hero Card with Cute AI Robot
        val heroGradient = if (isLight) {
            Brush.linearGradient(listOf(Color(0xFFEFF6FF), Color(0xFFF3E8FF)))
        } else {
            Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                )
            )
        }
        Card(
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(
                1.dp,
                if (isLight) Color(0xFFBFDBFE) else MaterialTheme.colorScheme.outlineVariant
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isLight) 4.dp else 0.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_welcome_hero_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(heroGradient)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CuteAiRobotMascot(size = 76.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isHindi) "नमस्ते, $firstName!" else "Hi $firstName!",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isHindi) {
                                "आज क्या मज़ेदार बनाना चाहते हैं? बस 1 टैप में शुरू करें!"
                            } else {
                                "What fun thing shall we create today? Tap any button to start!"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 1-tap Friendly Robot Chat Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = if (isLight) 2.dp else 0.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onOpenTool(CreateToolMode.CHAT, null) }
                        .testTag("home_quick_ask_robot_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = PastelPurpleAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isHindi) "AI रोबोट से कुछ भी पूछें…" else "Ask AI Robot anything…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Open AI Chat",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 1-tap Personal Voice Assistant ("AI Studio Assistant") Launch Pill
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onOpenVoiceAssistant() }
                        .testTag("home_open_voice_assistant_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = "Open Suyog AI Studio Voice Assistant",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "Suyog AI Studio Assistant से बात करें" else "Talk to Suyog AI Studio Assistant",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (isHindi) "हिंदी / English बोलें — फ़ोटो, वीडियो, डार्क मोड 1 आवाज़ में" else "Speak in Hindi or English to create & control the app",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 2. Main 2x2 Big Friendly AI Studio Buttons
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = if (isHindi) "AI से बनाएं" else "Create with AI",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BigPastelFeatureCard(
                    title = if (isHindi) "AI फ़ोटो" else "AI Image",
                    subtitle = if (isHindi) "आइडिया से सुंदर चित्र" else "Turn ideas into art",
                    icon = Icons.Filled.Image,
                    bgColor = if (isLight) PastelSkyBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = if (isLight) PastelSkyBorder else MaterialTheme.colorScheme.outlineVariant,
                    accentColor = PastelSkyAccent,
                    tag = "home_card_ai_image",
                    onClick = { onOpenTool(CreateToolMode.IMAGE, null) },
                    modifier = Modifier.weight(1f)
                )
                BigPastelFeatureCard(
                    title = if (isHindi) "AI वीडियो" else "AI Video",
                    subtitle = if (isHindi) "कहानी से रील्स बनाएं" else "Bring stories to life",
                    icon = Icons.Filled.Movie,
                    bgColor = if (isLight) PastelPurpleBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = if (isLight) PastelPurpleBorder else MaterialTheme.colorScheme.outlineVariant,
                    accentColor = PastelPurpleAccent,
                    tag = "home_card_ai_video",
                    onClick = { onOpenTool(CreateToolMode.VIDEO, null) },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BigPastelFeatureCard(
                    title = if (isHindi) "AI चैटबॉट" else "AI Chatbot",
                    subtitle = if (isHindi) "प्यारा स्मार्ट दोस्त" else "Smart friendly helper",
                    icon = Icons.Filled.ChatBubble,
                    bgColor = if (isLight) PastelMintBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = if (isLight) PastelMintBorder else MaterialTheme.colorScheme.outlineVariant,
                    accentColor = PastelMintAccent,
                    tag = "home_card_ai_chat",
                    onClick = { onOpenTool(CreateToolMode.CHAT, null) },
                    modifier = Modifier.weight(1f)
                )
                BigPastelFeatureCard(
                    title = if (isHindi) "AI वॉइस" else "AI Voice",
                    subtitle = if (isHindi) "टेक्स्ट से प्यारी आवाज़" else "Speak any story aloud",
                    icon = Icons.Filled.RecordVoiceOver,
                    bgColor = if (isLight) PastelPeachBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = if (isLight) PastelPeachBorder else MaterialTheme.colorScheme.outlineVariant,
                    accentColor = PastelPeachAccent,
                    tag = "home_card_ai_voice",
                    onClick = { onOpenTool(CreateToolMode.VOICE, null) },
                    modifier = Modifier.weight(1f)
                )
            }

            // 5th Quick Feature Banner: Magic AI Photo Editor (Remove BG, Replace BG, Add/Remove Object, Enhance HD)
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isLight) PastelPinkBg else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                border = BorderStroke(
                    1.dp,
                    if (isLight) PastelPinkBorder else MaterialTheme.colorScheme.outlineVariant
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isLight) 2.dp else 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onOpenTool(CreateToolMode.PHOTO_EDITOR, null) }
                    .testTag("home_card_ai_photo_editor")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = PastelPinkAccent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AutoFixHigh,
                                contentDescription = null,
                                tint = PastelPinkAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (isHindi) "मैजिक AI फ़ोटो एडिटर" else "Magic AI Photo Editor",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isHindi) {
                                "बैकग्राउंड हटाएं • बदलें • चीज़ें जोड़ें/हटाएं • HD बनाएं"
                            } else {
                                "Remove BG • Replace BG • Add/Erase Object • Enhance HD"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open Photo Editor",
                        tint = PastelPinkAccent
                    )
                }
            }
        }

        // 3. Trending Templates Carousel
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "ट्रेंडिंग टेम्पलेट्स" else "Trending Templates",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onOpenExplore,
                    modifier = Modifier.testTag("home_see_all_templates_button")
                ) {
                    Text(if (isHindi) "सब देखें" else "See all")
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(trendingTemplates, key = { it.id }) { tpl ->
                    val cardBg = if (isLight) tpl.pastel.bg else MaterialTheme.colorScheme.surfaceContainerHigh
                    val cardBorder = if (isLight) tpl.pastel.border else MaterialTheme.colorScheme.outlineVariant
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        border = BorderStroke(1.dp, cardBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = if (isLight) 2.dp else 0.dp),
                        modifier = Modifier
                            .width(214.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                onOpenTool(
                                    tpl.targetTool,
                                    if (isHindi) tpl.promptHi else tpl.promptEn
                                )
                            }
                            .testTag("home_template_${tpl.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = tpl.pastel.accent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (isHindi) tpl.targetTool.labelHi else tpl.targetTool.labelEn,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tpl.pastel.accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = if (isHindi) tpl.titleHi else tpl.titleEn,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isHindi) tpl.subtitleHi else tpl.subtitleEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isHindi) "1 टैप में ट्राई करें →" else "Tap to try →",
                                style = MaterialTheme.typography.labelMedium,
                                color = tpl.pastel.accent
                            )
                        }
                    }
                }
            }
        }

        // 4. Recent Creations Section
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "हाल की क्रिएशन्स" else "Recent Creations",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onOpenLibrary,
                    modifier = Modifier.testTag("home_view_all_library_button")
                ) {
                    Text(if (isHindi) "लाइब्रेरी खोलें" else "Open Library")
                }
            }

            if (recentCreations.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isHindi) "आपकी पहली क्रिएशन यहाँ दिखेगी!" else "Your creations will appear here!",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isHindi) {
                                    "ऊपर किसी भी कार्ड पर टैप करके अपनी पहली फ़ोटो या वीडियो बनाएं।"
                                } else {
                                    "Tap AI Image or AI Video above to make your very first creation."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(recentCreations, key = { it.id }) { creation ->
                        RecentCreationCard(
                            creation = creation,
                            isHindi = isHindi,
                            onClick = { onOpenCreation(creation) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
private fun BigPastelFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    bgColor: Color,
    borderColor: Color,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (IsLightStudioTheme) 2.dp else 0.dp),
        modifier = modifier
            .height(136.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecentCreationCard(
    creation: StudioCreation,
    isHindi: Boolean,
    onClick: () -> Unit
) {
    val isVideo = creation.type == CreationType.VIDEO.wireValue
    var thumbBitmap by remember(creation.localFilePath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(creation.localFilePath, isVideo) {
        val path = creation.localFilePath
        if (!path.isNullOrBlank() && !isVideo) {
            thumbBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path)
                    if (!f.exists()) null
                    else {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeFile(f.absolutePath, opts)
                    }
                }.getOrNull()
            }
        } else {
            thumbBitmap = null
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = if (IsLightStudioTheme) 2.dp else 0.dp),
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("home_recent_creation_${creation.id}")
    ) {
        Column {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(
                        if (isVideo) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    )
            ) {
                val bmp = thumbBitmap?.takeIf { !it.isRecycled }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = creation.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (isVideo) Icons.Filled.PlayCircleFilled else Icons.Filled.Image,
                        contentDescription = null,
                        tint = if (isVideo) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = creation.title.ifBlank { creation.prompt.ifBlank { if (isHindi) "क्रिएशन" else "Creation" } },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isVideo) (if (isHindi) "AI वीडियो" else "AI Video") else (if (isHindi) "AI फ़ोटो" else "AI Image"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
