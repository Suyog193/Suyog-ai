package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.CreativeFreedomLevel
import com.example.data.model.SmartReferenceAnalysis
import com.example.data.model.VisualReferenceItem
import com.example.data.research.VisualReferenceSearchService
import com.example.media.StudioMediaExporter
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.KineticMagenta
import com.example.ui.viewmodel.ReferenceResearchUiState
import kotlinx.coroutines.launch

/**
 * Reusable Smart Reference Research panel shared by both AI Photo Generator and AI Video Generator.
 * Provides ON/OFF toggle, Reference Count (3–5), Creative Freedom (Low/Medium/High),
 * authorized CC/PD reference thumbnails with clickable source attribution links,
 * and collapsible AI visual decision breakdown.
 */
@Composable
fun SmartReferenceResearchPanel(
    tagPrefix: String,
    currentLanguage: AppLanguage,
    enabled: Boolean,
    referenceCount: Int,
    creativeFreedom: CreativeFreedomLevel,
    researchState: ReferenceResearchUiState,
    canResearchNow: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectReferenceCount: (Int) -> Unit,
    onSelectCreativeFreedom: (CreativeFreedomLevel) -> Unit,
    onResearchNow: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = currentLanguage == AppLanguage.HINDI
    var showDecisionDetails by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) ElectricCyan.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_smart_research_panel")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (enabled) ElectricCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.TravelExplore,
                                contentDescription = null,
                                tint = if (enabled) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isHindi) "विज़ुअल मूडबोर्ड और रेफ़रेंस रिसर्च" else "Visual Moodboard & Reference Research",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHindi) {
                                "अनलिमिटेड ओपन-लाइसेंस Pinterest-स्टाइल प्रेरणा बोर्ड"
                            } else {
                                "Unlimited open-license Pinterest-style visual discovery"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("${tagPrefix}_smart_research_switch")
                )
            }

            AnimatedVisibility(visible = enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Number of References (3-5)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "रेफ़रेंस की संख्या (3–5)" else "Number of References (3–5)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(3, 4, 5).forEach { count ->
                                FilterChip(
                                    selected = referenceCount == count,
                                    onClick = { onSelectReferenceCount(count) },
                                    label = { Text("$count Refs") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricCyan.copy(alpha = 0.18f),
                                        selectedLabelColor = ElectricCyan
                                    ),
                                    modifier = Modifier.testTag("${tagPrefix}_ref_count_$count")
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            OutlinedButton(
                                onClick = onResearchNow,
                                enabled = canResearchNow && researchState !is ReferenceResearchUiState.Searching,
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("${tagPrefix}_research_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "रिसर्च करें" else "Research",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    // Creative Freedom: Low / Medium / High
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "क्रिएटिव फ्रीडम" else "Creative Freedom",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            CreativeFreedomLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = creativeFreedom == level,
                                    onClick = { onSelectCreativeFreedom(level) },
                                    label = { Text(if (isHindi) level.labelHi else level.labelEn) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = KineticMagenta.copy(alpha = 0.2f),
                                        selectedLabelColor = KineticMagenta
                                    ),
                                    modifier = Modifier.testTag("${tagPrefix}_freedom_${level.wireValue.lowercase()}")
                                )
                            }
                        }
                    }

                    // Live Research Status / Thumbnails / AI Decision Breakdown
                    when (researchState) {
                        is ReferenceResearchUiState.Idle -> {
                            Text(
                                text = if (isHindi) {
                                    "जनरेट करने पर AI अपने-आप अनलिमिटेड ओपन सोर्स (Openverse, Art Institute, NASA व Wikimedia) से Pinterest-स्टाइल विज़ुअल प्रेरणा खोजेगा।"
                                } else {
                                    "Automatically discovers unlimited open-license references (Openverse, Art Institute CC0, NASA & Wikimedia) in a Pinterest-style moodboard when you generate."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        is ReferenceResearchUiState.Searching -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = ElectricCyan
                                    )
                                    Text(
                                        text = researchState.statusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }

                        is ReferenceResearchUiState.Unavailable -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StudioAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = StudioAmber,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = researchState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    TextButton(
                                        onClick = onResearchNow,
                                        enabled = canResearchNow,
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isHindi) "फिर से खोजें" else "Retry Search")
                                    }
                                }
                            }
                        }

                        is ReferenceResearchUiState.Ready -> {
                            val selectedCount = researchState.references.count { it.isSelectedByAi }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) {
                                        "$selectedCount/${researchState.references.size} रेफ़रेंस चुने गए · \"${researchState.queryUsed}\""
                                    } else {
                                        "$selectedCount/${researchState.references.size} inspiration pins · \"${researchState.queryUsed}\""
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioSuccess,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        val url = VisualReferenceSearchService.buildPinterestExploreUrl(researchState.queryUsed)
                                        if (!StudioMediaExporter.openExternalUrl(context, url)) {
                                            onShowMessage("Could not open Pinterest ideas.")
                                        }
                                    },
                                    modifier = Modifier.testTag("${tagPrefix}_open_pinterest_ideas")
                                ) {
                                    Text(
                                        text = if (isHindi) "Pinterest आइडियाज़" else "Pinterest Ideas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KineticMagenta
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open Pinterest visual ideas",
                                        tint = KineticMagenta,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }

                            // Pinterest-style visual inspiration pin cards with 1-tap Gallery download & source links
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                researchState.references.forEachIndexed { idx, ref ->
                                    val pinBitmap = researchState.thumbnailsById[ref.id]
                                    ReferenceThumbnailCard(
                                        reference = ref,
                                        bitmap = pinBitmap,
                                        isHindi = isHindi,
                                        testTag = "${tagPrefix}_ref_card_$idx",
                                        onOpenSource = {
                                            val opened = StudioMediaExporter.openExternalUrl(context, ref.sourcePageUrl)
                                            if (!opened) {
                                                onShowMessage("Could not open source link.")
                                            }
                                        },
                                        onDownloadReference = {
                                            if (pinBitmap == null || pinBitmap.isRecycled) {
                                                onShowMessage("Reference preview is not ready to download.")
                                            } else {
                                                scope.launch {
                                                    StudioMediaExporter.exportPngToGallery(
                                                        context = context,
                                                        bitmap = pinBitmap,
                                                        displayTitle = ref.title
                                                    ).onSuccess {
                                                        onShowMessage(
                                                            if (isHindi) "रेफ़रेंस फ़ोटो गैलरी में डाउनलोड हो गई!"
                                                            else "Reference saved to phone Gallery!"
                                                        )
                                                    }.onFailure { err ->
                                                        onShowMessage(err.localizedMessage ?: "Download failed.")
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            // AI Decision Summary (collapsible)
                            researchState.analysis?.let { analysis ->
                                SmartDecisionSummaryCard(
                                    analysis = analysis,
                                    isHindi = isHindi,
                                    expanded = showDecisionDetails,
                                    onToggleExpanded = { showDecisionDetails = !showDecisionDetails }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceThumbnailCard(
    reference: VisualReferenceItem,
    bitmap: Bitmap?,
    isHindi: Boolean,
    testTag: String,
    onOpenSource: () -> Unit,
    onDownloadReference: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (reference.isSelectedByAi) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (reference.isSelectedByAi) {
                ElectricCyan.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .width(154.dp)
            .clickable(onClick = onOpenSource)
            .testTag(testTag)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (bitmap != null && !bitmap.isRecycled) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = reference.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    shape = RoundedCornerShape(bottomEnd = 10.dp),
                    color = if (reference.isSelectedByAi) {
                        ElectricCyan.copy(alpha = 0.90f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
                    },
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        if (reference.isSelectedByAi) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = if (reference.isSelectedByAi) {
                                if (isHindi) "पिन किया" else "Pinned"
                            } else {
                                if (isHindi) "फ़िल्टर" else "Skipped"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (reference.isSelectedByAi) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (bitmap != null && !bitmap.isRecycled) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(32.dp)
                    ) {
                        IconButton(
                            onClick = onDownloadReference,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("${testTag}_download")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Download reference to gallery",
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = reference.title,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = reference.licenseName,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = reference.provider,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open reference source",
                        tint = ElectricCyan,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartDecisionSummaryCard(
    analysis: SmartReferenceAnalysis,
    isHindi: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, KineticMagenta.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onToggleExpanded)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    SuyogSymbolIcon(
                        size = 18.dp,
                        contentDescription = null
                    )
                    Text(
                        text = if (isHindi) "AI क्रिएटिव निर्णय" else "AI Creative Direction",
                        style = MaterialTheme.typography.labelLarge,
                        color = KineticMagenta
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Toggle AI creative direction details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = analysis.decisionSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    if (analysis.composition.isNotBlank()) {
                        DirectionDetailRow("Composition", analysis.composition)
                    }
                    if (analysis.lighting.isNotBlank()) {
                        DirectionDetailRow("Lighting", analysis.lighting)
                    }
                    if (analysis.colorPalette.isNotBlank()) {
                        DirectionDetailRow("Colors", analysis.colorPalette)
                    }
                    if (analysis.cameraAngle.isNotBlank()) {
                        DirectionDetailRow("Camera", analysis.cameraAngle)
                    }
                    if (analysis.mood.isNotBlank()) {
                        DirectionDetailRow("Mood", analysis.mood)
                    }
                    if (analysis.consistencyGuide.isNotBlank()) {
                        DirectionDetailRow("Consistency", analysis.consistencyGuide)
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionDetailRow(label: String, value: String) {
    Text(
        text = "$label: $value",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
