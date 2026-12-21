package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.CreationType
import com.example.data.model.StudioCreation
import com.example.media.StudioMediaExporter
import com.example.ui.components.FullScreenMediaContent
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.SuyogLoadingBrandLogo
import com.example.ui.components.SuyogSquareAppMark
import com.example.ui.components.SuyogSymbolIcon
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.DataUiState
import com.example.ui.viewmodel.MediaStudioViewModel
import com.example.ui.viewmodel.StudioSessionViewModel
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    sessionViewModel: StudioSessionViewModel,
    mediaViewModel: MediaStudioViewModel,
    isGuestMode: Boolean = false,
    onUpgradeToGoogle: () -> Unit = {},
    onEditInImage: (prompt: String, localFilePath: String?) -> Unit,
    onReuseInVideo: (String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val strings = LocalStudioStrings.current

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val creationsState by sessionViewModel.creationsState.collectAsStateWithLifecycle()
    val pendingVaultId by sessionViewModel.pendingVaultCreationId.collectAsStateWithLifecycle()
    var selectedFilter by remember { mutableStateOf<CreationType?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedItem by remember { mutableStateOf<StudioCreation?>(null) }
    var fullScreenContent by remember { mutableStateOf<FullScreenMediaContent?>(null) }
    val listState = rememberLazyListState()

    fun openFullScreenForCreation(item: StudioCreation) {
        val localFile = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        if (localFile == null) {
            selectedItem = item
            return
        }
        when (item.type) {
            CreationType.VIDEO.wireValue -> {
                fullScreenContent = FullScreenMediaContent.Video(
                    title = item.title,
                    subtitle = "${item.aspectRatio} · ${item.durationSeconds}s MP4",
                    mp4File = localFile
                )
            }
            CreationType.IMAGE.wireValue -> {
                scope.launch {
                    val bmp = StudioMediaExporter.decodeBitmapFromPath(
                        path = localFile.absolutePath,
                        maxDimension = 2048
                    )
                    if (bmp != null) {
                        fullScreenContent = FullScreenMediaContent.Photo(
                            title = item.title,
                            subtitle = "${item.aspectRatio} · ${item.stylePreset}",
                            bitmap = bmp,
                            localFile = localFile
                        )
                    } else {
                        selectedItem = item
                    }
                }
            }
            else -> selectedItem = item
        }
    }

    fun downloadCreationToGallery(item: StudioCreation) {
        val localFile = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        if (localFile == null) {
            onShowSnackbar("Media file is not cached on this device.")
            return
        }
        when (item.type) {
            CreationType.VIDEO.wireValue -> {
                mediaViewModel.downloadRenderedMp4(
                    context = context,
                    mp4Path = localFile.absolutePath,
                    title = item.title
                )
            }
            CreationType.IMAGE.wireValue -> {
                mediaViewModel.downloadImageFileToGallery(
                    context = context,
                    filePath = localFile.absolutePath,
                    title = item.title
                )
            }
        }
    }

    LaunchedEffect(pendingVaultId, creationsState) {
        val targetId = pendingVaultId ?: return@LaunchedEffect
        val list = (creationsState as? DataUiState.Success)?.data.orEmpty()
        val found = list.firstOrNull { it.id == targetId }
        if (found != null) {
            openFullScreenForCreation(found)
            sessionViewModel.clearPendingVaultCreation()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.vaultTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (isGuestMode) {
                            if (strings.language == AppLanguage.HINDI) {
                                "गेस्ट हिस्ट्री · Google लॉगिन पर अपने आप सिंक होगी"
                            } else {
                                "Guest history · Auto-syncs to Google on sign-in"
                            }
                        } else {
                            strings.vaultSubtitle
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isGuestMode) ElectricCyan else StudioSuccess
                    )
                }
                if (isGuestMode) {
                    OutlinedButton(
                        onClick = onUpgradeToGoogle,
                        modifier = Modifier.testTag("vault_guest_sync_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudSync,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (strings.language == AppLanguage.HINDI) "सिंक करें" else "Sync",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = StudioSuccess
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.vaultSearchPlaceholder) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                dismissKeyboard()
                            }
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { dismissKeyboard() }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = {
                        dismissKeyboard()
                        selectedFilter = null
                    },
                    label = { Text(strings.filterAll) }
                )
                CreationType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedFilter == type,
                        onClick = {
                            dismissKeyboard()
                            selectedFilter = type
                        },
                        label = { Text("${type.label}s") }
                    )
                }
            }

            when (val state = creationsState) {
                is DataUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        SuyogLoadingBrandLogo()
                    }
                }

                is DataUiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is DataUiState.Success -> {
                    val filtered = state.data.filter { item ->
                        val matchesType = selectedFilter == null || item.type == selectedFilter?.wireValue
                        val matchesQuery = searchQuery.isBlank() ||
                            item.title.contains(searchQuery, ignoreCase = true) ||
                            item.prompt.contains(searchQuery, ignoreCase = true)
                        matchesType && matchesQuery
                    }

                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                SuyogSquareAppMark(
                                    size = 56.dp,
                                    cornerRadius = 16.dp,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = strings.emptyVaultTitle,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.emptyVaultSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(
                                items = filtered,
                                key = { it.id },
                                contentType = { it.type }
                            ) { item ->
                                VaultCreationCard(
                                    item = item,
                                    onTapMedia = { openFullScreenForCreation(item) },
                                    onOpenDetails = { selectedItem = item },
                                    onEdit = {
                                        if (item.type == CreationType.VIDEO.wireValue) {
                                            onReuseInVideo(item.prompt)
                                        } else {
                                            onEditInImage(item.prompt, item.localFilePath)
                                        }
                                    },
                                    onDownload = { downloadCreationToGallery(item) },
                                    onDelete = { sessionViewModel.deleteCreation(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedItem?.let { item ->
        val localFile = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        var previewBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }

        LaunchedEffect(item.id, localFile?.absolutePath) {
            if (item.type == CreationType.IMAGE.wireValue && localFile != null) {
                previewBitmap = StudioMediaExporter.decodeBitmapFromPath(
                    path = localFile.absolutePath,
                    maxDimension = 2048
                )
            }
        }

        ModalBottomSheet(
            onDismissRequest = { selectedItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge
                )
                val creationLabel = CreationType.fromWire(item.type).label
                val durationMeta = if (item.type == CreationType.VIDEO.wireValue && item.durationSeconds > 0) {
                    " · ${item.durationSeconds}s MP4"
                } else ""
                Text(
                    text = "$creationLabel · ${item.aspectRatio}$durationMeta",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )

                val safePreviewBitmap = previewBitmap?.takeIf { !it.isRecycled }
                if (safePreviewBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (safePreviewBitmap.isRecycled) return@clickable
                                selectedItem = null
                                fullScreenContent = FullScreenMediaContent.Photo(
                                    title = item.title,
                                    subtitle = "${item.aspectRatio} · ${item.stylePreset}",
                                    bitmap = safePreviewBitmap,
                                    localFile = localFile
                                )
                            }
                    ) {
                        Image(
                            bitmap = safePreviewBitmap.asImageBitmap(),
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "View full screen",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                } else if (item.type == CreationType.VIDEO.wireValue && localFile != null) {
                    var sheetVideoError by remember(item.id) { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        if (sheetVideoError) {
                            Text(
                                text = "Preview unavailable inline. Tap Download MP4 to play in Gallery.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setOnErrorListener { _, _, _ ->
                                            sheetVideoError = true
                                            true
                                        }
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = true
                                            start()
                                        }
                                        setVideoURI(Uri.fromFile(localFile))
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    selectedItem = null
                                    fullScreenContent = FullScreenMediaContent.Video(
                                        title = item.title,
                                        subtitle = "${item.aspectRatio} · ${item.durationSeconds}s MP4",
                                        mp4File = localFile
                                    )
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fullscreen,
                                    contentDescription = "Full-screen video",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                Text(
                    text = item.prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (item.sceneSummaries.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "STORYBOARD SHOTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioViolet
                        )
                        item.sceneSummaries.forEachIndexed { idx, summary ->
                            Text(
                                text = "0${idx + 1}. $summary",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(item.prompt))
                            onShowSnackbar("Prompt copied.")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }

                    if (item.type == CreationType.VIDEO.wireValue && localFile != null) {
                        Button(
                            onClick = { downloadCreationToGallery(item) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download MP4")
                        }
                    } else if (item.type == CreationType.IMAGE.wireValue && localFile != null) {
                        Button(
                            onClick = { downloadCreationToGallery(item) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save PNG")
                        }
                    } else {
                        Button(
                            onClick = {
                                selectedItem = null
                                onEditInImage(item.prompt, item.localFilePath)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (strings.language == AppLanguage.HINDI) "फ़ोटो में एडिट करें" else "Edit in Photo")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (item.type != CreationType.PROMPT.wireValue) {
                        OutlinedButton(
                            onClick = {
                                selectedItem = null
                                onEditInImage(item.prompt, if (item.type == CreationType.IMAGE.wireValue) item.localFilePath else null)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (strings.language == AppLanguage.HINDI) "फ़ोटो एडिट" else "Edit Photo",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            selectedItem = null
                            onReuseInVideo(item.prompt)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (strings.language == AppLanguage.HINDI) "वीडियो एडिट" else "Edit in Video",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (localFile != null) {
                        IconButton(
                            onClick = {
                                val mime = if (item.type == CreationType.VIDEO.wireValue) "video/mp4" else "image/png"
                                StudioMediaExporter.shareFile(context, localFile, mime, "Share ${item.title}")
                            }
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share media")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    fullScreenContent?.let { content ->
        val isHindi = strings.language == AppLanguage.HINDI
        val downloadLabel = when (content) {
            is FullScreenMediaContent.Photo ->
                if (isHindi) "गैलरी में डाउनलोड करें" else "Download Photo to Gallery"
            is FullScreenMediaContent.Video ->
                if (isHindi) "गैलरी में वीडियो डाउनलोड करें" else "Download MP4 to Gallery"
        }
        FullScreenMediaViewerDialog(
            content = content,
            downloadLabel = downloadLabel,
            shareLabel = if (isHindi) "शेयर" else "Share",
            onDownload = {
                when (content) {
                    is FullScreenMediaContent.Photo -> {
                        if (content.localFile != null) {
                            mediaViewModel.downloadImageFileToGallery(
                                context = context,
                                filePath = content.localFile.absolutePath,
                                title = content.title
                            )
                        } else {
                            mediaViewModel.exportBitmapToGallery(context, content.bitmap, content.title)
                        }
                    }
                    is FullScreenMediaContent.Video -> {
                        mediaViewModel.downloadRenderedMp4(
                            context = context,
                            mp4Path = content.mp4File.absolutePath,
                            title = content.title
                        )
                    }
                }
            },
            onShare = when (content) {
                is FullScreenMediaContent.Photo -> content.localFile?.let { file ->
                    {
                        StudioMediaExporter.shareFile(context, file, "image/png", "Share ${content.title}")
                    }
                }
                is FullScreenMediaContent.Video -> {
                    {
                        StudioMediaExporter.shareFile(context, content.mp4File, "video/mp4", "Share ${content.title}")
                    }
                }
            },
            onDismiss = { fullScreenContent = null }
        )
    }
}

@Composable
private fun VaultCreationCard(
    item: StudioCreation,
    onTapMedia: () -> Unit,
    onOpenDetails: () -> Unit,
    onEdit: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val creationType = CreationType.fromWire(item.type)
    val accent = when (creationType) {
        CreationType.IMAGE -> ElectricCyan
        CreationType.VIDEO -> KineticMagenta
        CreationType.PROMPT -> StudioViolet
    }
    val icon = when (creationType) {
        CreationType.IMAGE -> Icons.Filled.Image
        CreationType.VIDEO -> Icons.Filled.Movie
        CreationType.PROMPT -> null
    }

    val localFile = remember(item.localFilePath) {
        item.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }
    val hasDownloadableMedia = localFile != null &&
        (creationType == CreationType.IMAGE || creationType == CreationType.VIDEO)

    val thumbnail by produceState<Bitmap?>(initialValue = null, key1 = item.id, key2 = localFile?.absolutePath) {
        val path = localFile?.absolutePath ?: return@produceState
        value = when (creationType) {
            CreationType.IMAGE -> StudioMediaExporter.decodeBitmapFromPath(path, maxDimension = 240)
            CreationType.VIDEO -> StudioMediaExporter.extractVideoThumbnail(path)
            CreationType.PROMPT -> null
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = if (hasDownloadableMedia) onTapMedia else onOpenDetails)
            .testTag("vault_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .size(58.dp)
                    .clickable(onClick = if (hasDownloadableMedia) onTapMedia else onOpenDetails)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val bmp = thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "${item.title} preview — tap to open full screen",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (creationType == CreationType.VIDEO) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.58f),
                                shape = CircleShape,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play video",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(26.dp)
                        )
                    } else {
                        SuyogSymbolIcon(
                            size = 32.dp,
                            contentDescription = null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val extra = if (creationType == CreationType.VIDEO && item.durationSeconds > 0) {
                    " · ${item.durationSeconds}s MP4"
                } else ""
                val tapHint = if (hasDownloadableMedia) " · Tap to view" else ""
                Text(
                    text = "${item.type} · ${item.aspectRatio}$extra$tapHint",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("vault_edit_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Reuse and edit ${item.title} in studio",
                    tint = StudioViolet
                )
            }

            if (hasDownloadableMedia) {
                IconButton(
                    onClick = onDownload,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("vault_download_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Download ${item.title} to phone gallery",
                        tint = if (creationType == CreationType.VIDEO) StudioSuccess else ElectricCyan
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete creation",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
