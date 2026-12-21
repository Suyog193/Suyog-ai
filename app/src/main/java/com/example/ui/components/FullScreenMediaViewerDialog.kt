package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioSuccess
import java.io.File

sealed interface FullScreenMediaContent {
    data class Photo(
        val title: String,
        val subtitle: String? = null,
        val bitmap: Bitmap,
        val localFile: File? = null
    ) : FullScreenMediaContent

    data class Video(
        val title: String,
        val subtitle: String? = null,
        val mp4File: File
    ) : FullScreenMediaContent
}

@Composable
fun FullScreenMediaViewerDialog(
    content: FullScreenMediaContent,
    downloadLabel: String,
    shareLabel: String,
    onDownload: () -> Unit,
    onShare: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = Color(0xFA000000),
            modifier = Modifier
                .fillMaxSize()
                .testTag("fullscreen_media_viewer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val title = when (content) {
                            is FullScreenMediaContent.Photo -> content.title
                            is FullScreenMediaContent.Video -> content.title
                        }
                        val subtitle = when (content) {
                            is FullScreenMediaContent.Photo -> content.subtitle
                            is FullScreenMediaContent.Video -> content.subtitle
                        }
                        Text(
                            text = title.ifBlank { "Suyog AI Studio" },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("fullscreen_viewer_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close full-screen preview",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Media Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (content) {
                        is FullScreenMediaContent.Photo -> {
                            var scale by remember(content.bitmap) { mutableFloatStateOf(1f) }
                            var offset by remember(content.bitmap) { mutableStateOf(Offset.Zero) }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(content.bitmap) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                if (scale > 1.05f) {
                                                    scale = 1f
                                                    offset = Offset.Zero
                                                } else {
                                                    scale = 2.25f
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(content.bitmap) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                                            scale = newScale
                                            offset = if (newScale > 1.02f) {
                                                offset + pan
                                            } else {
                                                Offset.Zero
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = content.bitmap.asImageBitmap(),
                                    contentDescription = content.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(
                                            scaleX = scale,
                                            scaleY = scale,
                                            translationX = offset.x,
                                            translationY = offset.y
                                        )
                                )
                            }
                        }

                        is FullScreenMediaContent.Video -> {
                            var videoError by remember(content.mp4File.absolutePath) { mutableStateOf(false) }
                            var reloadNonce by remember(content.mp4File.absolutePath) { mutableStateOf(0) }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (videoError) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(24.dp)
                                    ) {
                                        Text(
                                            text = "Could not play video preview on this device.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                videoError = false
                                                reloadNonce++
                                            }
                                        ) {
                                            Text("Retry Playback", color = ElectricCyan)
                                        }
                                    }
                                } else {
                                    AndroidView(
                                        factory = { ctx ->
                                            VideoView(ctx).apply {
                                                val controller = MediaController(ctx)
                                                controller.setAnchorView(this)
                                                setMediaController(controller)
                                                setOnErrorListener { _, _, _ ->
                                                    videoError = true
                                                    true
                                                }
                                                setOnPreparedListener { mp ->
                                                    mp.isLooping = true
                                                    start()
                                                }
                                                setVideoURI(Uri.fromFile(content.mp4File))
                                            }
                                        },
                                        update = { view ->
                                            val tagKey = "${content.mp4File.absolutePath}#$reloadNonce"
                                            if (view.tag != tagKey) {
                                                view.tag = tagKey
                                                view.setVideoURI(Uri.fromFile(content.mp4File))
                                                view.start()
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Download & Share Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val ctaColor = when (content) {
                        is FullScreenMediaContent.Photo -> ElectricCyan
                        is FullScreenMediaContent.Video -> StudioSuccess
                    }
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ctaColor,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("fullscreen_viewer_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = downloadLabel, style = MaterialTheme.typography.titleSmall)
                    }

                    if (onShare != null) {
                        OutlinedButton(
                            onClick = onShare,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("fullscreen_viewer_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = shareLabel,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = shareLabel, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
