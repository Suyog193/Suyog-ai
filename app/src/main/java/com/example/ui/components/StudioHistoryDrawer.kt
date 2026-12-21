package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.GuestQuotaStatus
import com.example.data.model.AppLanguage
import com.example.data.model.ChatSession
import com.example.data.model.CreationType
import com.example.data.model.StudioCreation
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurfaceLow
import com.example.ui.theme.StudioViolet
import java.io.File

@Composable
fun StudioHistoryDrawerContent(
    sessions: List<ChatSession>,
    activeSessionId: String?,
    mediaCreations: List<StudioCreation>,
    isGuestMode: Boolean = false,
    guestQuotaStatus: GuestQuotaStatus? = null,
    hasSoftwareUpdate: Boolean = false,
    onUpgradeToGoogle: () -> Unit = {},
    onOpenSoftwareUpdate: () -> Unit = {},
    onNewChat: () -> Unit,
    onSelectSession: (ChatSession) -> Unit,
    onDeleteSession: (String) -> Unit,
    onSelectCreation: (StudioCreation) -> Unit,
    onDownloadCreation: (StudioCreation) -> Unit,
    accountLabel: String,
    accountEmail: String,
    onOpenProfileSettings: () -> Unit,
    onSignOut: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val strings = LocalStudioStrings.current
    val isHindi = strings.language == AppLanguage.HINDI
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    val filteredSessions = remember(sessions, query) {
        if (query.isBlank()) sessions
        else sessions.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.lastMessagePreview.contains(query, ignoreCase = true)
        }
    }

    val filteredMedia = remember(mediaCreations, query) {
        val visualOnly = mediaCreations.filter {
            it.type == CreationType.IMAGE.wireValue || it.type == CreationType.VIDEO.wireValue
        }
        if (query.isBlank()) visualOnly.take(15)
        else visualOnly.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.prompt.contains(query, ignoreCase = true)
        }.take(15)
    }

    ModalDrawerSheet(
        drawerContainerColor = StudioSurfaceLow,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        windowInsets = WindowInsets.safeDrawing,
        modifier = Modifier
            .width(316.dp)
            .fillMaxHeight()
            .testTag("studio_history_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SuyogSidebarBrandLogo(
                    title = strings.studioHistoryTitle,
                    subtitle = if (isGuestMode) {
                        val rem = guestQuotaStatus?.remainingUses ?: 0
                        val max = guestQuotaStatus?.maxTotalUses ?: 3
                        if (isHindi) "गेस्ट · $rem/$max बाकी" else "GUEST · $rem/$max LEFT"
                    } else {
                        strings.cloudSyncedSubtitle
                    }
                )
                IconButton(
                    onClick = {
                        dismissKeyboard()
                        onCloseDrawer()
                    },
                    modifier = Modifier.testTag("drawer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close history sidebar"
                    )
                }
            }

            if (isGuestMode && guestQuotaStatus != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        ElectricCyan.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isHindi) {
                                "गेस्ट मोड: ${guestQuotaStatus.totalUses.coerceAtMost(guestQuotaStatus.maxTotalUses)}/${guestQuotaStatus.maxTotalUses} उपयोग पूरे · 3 बार के बाद अनलिमिटेड उपयोग के लिए Google साइन-इन ज़रूरी है"
                            } else {
                                "Guest Mode: ${guestQuotaStatus.totalUses.coerceAtMost(guestQuotaStatus.maxTotalUses)}/${guestQuotaStatus.maxTotalUses} uses · Google Sign-In required after 3 uses for unlimited access"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onUpgradeToGoogle,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioViolet,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .testTag("drawer_guest_google_sync_button")
                        ) {
                            Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "Google से लॉगिन और सिंक करें" else "Sign in with Google & Sync",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // New Chat CTA
            Button(
                onClick = {
                    dismissKeyboard()
                    onNewChat()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("drawer_new_chat_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.newStudioChat, style = MaterialTheme.typography.titleSmall)
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search Sidebar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(strings.filterHistoryPlaceholder, style = MaterialTheme.typography.bodySmall) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = if (query.isNotBlank()) {
                    {
                        IconButton(
                            onClick = {
                                query = ""
                                dismissKeyboard()
                            },
                            modifier = Modifier.testTag("drawer_search_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { dismissKeyboard() },
                    onDone = { dismissKeyboard() }
                ),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_search_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Scrollable History Feed (Chats + Images & Videos)
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                item(key = "section_chats_header") {
                    Text(
                        text = "${strings.chatSessionsSection} (${filteredSessions.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    )
                }

                if (filteredSessions.isEmpty()) {
                    item(key = "empty_chats") {
                        Text(
                            text = strings.emptyChatsHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(
                        items = filteredSessions,
                        key = { "chat_${it.id}" },
                        contentType = { "chat_session" }
                    ) { session ->
                        val isActive = session.id == activeSessionId
                        DrawerChatRow(
                            session = session,
                            selected = isActive,
                            onClick = {
                                dismissKeyboard()
                                onSelectSession(session)
                            },
                            onDelete = { onDeleteSession(session.id) }
                        )
                    }
                }

                item(key = "section_media_header") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${strings.imagesVideosSection} (${filteredMedia.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    )
                }

                if (filteredMedia.isEmpty()) {
                    item(key = "empty_media") {
                        Text(
                            text = strings.emptyMediaHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(filteredMedia, key = { "media_${it.id}" }) { creation ->
                        DrawerMediaRow(
                            creation = creation,
                            onClick = {
                                dismissKeyboard()
                                onSelectCreation(creation)
                            },
                            onDownload = { onDownloadCreation(creation) }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))

            // Phone-style Software Update shortcut row
            Surface(
                color = if (hasSoftwareUpdate) ElectricCyan.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (hasSoftwareUpdate) ElectricCyan.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSoftwareUpdate)
                    .testTag("drawer_software_update_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = if (hasSoftwareUpdate) ElectricCyan else StudioSuccess,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "सॉफ़्टवेयर अपडेट" else "Software Update",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = if (hasSoftwareUpdate) {
                                if (isHindi) "नया अपडेट उपलब्ध है" else "New update available"
                            } else {
                                if (isHindi) "अपडेट चेक करें · v${com.example.BuildConfig.VERSION_NAME}"
                                else "Check for updates · v${com.example.BuildConfig.VERSION_NAME}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasSoftwareUpdate) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenProfileSettings)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = accountLabel,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isGuestMode) {
                            if (isHindi) "डिवाइस पर सेव · Google से सिंक करें" else "Saved on device · Sync with Google"
                        } else {
                            accountEmail.ifBlank { strings.googleAccountLabel }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isGuestMode) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onOpenProfileSettings,
                    modifier = Modifier.testTag("drawer_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = strings.settingsTitle,
                        tint = ElectricCyan
                    )
                }
                if (isGuestMode) {
                    IconButton(
                        onClick = onUpgradeToGoogle,
                        modifier = Modifier.testTag("drawer_footer_google_signin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudSync,
                            contentDescription = "Sign in with Google",
                            tint = StudioSuccess
                        )
                    }
                } else {
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("drawer_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = strings.signOutCta,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerChatRow(
    session: ChatSession,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = BorderStroke(
            1.dp,
            if (selected) ElectricCyan else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("drawer_session_${session.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Chat,
                contentDescription = null,
                tint = if (selected) ElectricCyan else StudioViolet,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (session.lastMessagePreview.isNotBlank()) {
                    Text(
                        text = session.lastMessagePreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete chat session",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DrawerMediaRow(
    creation: StudioCreation,
    onClick: () -> Unit,
    onDownload: () -> Unit
) {
    val isVideo = creation.type == CreationType.VIDEO.wireValue
    val accent = if (isVideo) KineticMagenta else ElectricCyan
    val hasLocalFile = remember(creation.localFilePath) {
        creation.localFilePath?.let { File(it) }?.exists() == true
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("drawer_media_${creation.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isVideo) Icons.Filled.Movie else Icons.Filled.Image,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = creation.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val badge = if (isVideo && creation.durationSeconds > 0) {
                    "MP4 · ${creation.durationSeconds}s · ${creation.aspectRatio}"
                } else {
                    "PNG · ${creation.aspectRatio}"
                }
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
            if (hasLocalFile) {
                IconButton(
                    onClick = onDownload,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Download ${creation.title} to gallery",
                        tint = if (isVideo) StudioSuccess else ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
