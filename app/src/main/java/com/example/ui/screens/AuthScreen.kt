package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.R
import com.example.auth.EmailAuthOutcome
import com.example.auth.EmailPasswordAuthHelper
import com.example.auth.onGoogleSignInClicked
import com.example.data.local.GuestQuotaStatus
import kotlinx.coroutines.launch
import com.example.data.model.AppLanguage
import com.example.data.model.StudioTab
import com.example.ui.components.SuyogLoginBrandLogo
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.AuthCanvasBg
import com.example.ui.theme.AuthCardBg
import com.example.ui.theme.AuthCardBorder
import com.example.ui.theme.AuthEmblemEnd
import com.example.ui.theme.AuthEmblemMid
import com.example.ui.theme.AuthEmblemStart
import com.example.ui.theme.AuthGlowLeftViolet
import com.example.ui.theme.AuthGlowRightRose
import com.example.ui.theme.AuthPillBg
import com.example.ui.theme.AuthPillBorder
import com.example.ui.theme.AuthPillText
import com.example.ui.theme.AuthPrimaryBtnBg
import com.example.ui.theme.AuthPrimaryBtnBorder
import com.example.ui.theme.AuthSecondaryBtnBg
import com.example.ui.theme.AuthTextMuted
import com.example.ui.theme.AuthTextPrimary
import com.example.ui.theme.EmeraldOnPrimary
import com.example.ui.theme.AuthTextSecondary
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GoogleBrandBlue
import com.example.ui.theme.GoogleBrandGreen
import com.example.ui.theme.GoogleBrandRed
import com.example.ui.theme.GoogleBrandYellow
import com.example.ui.theme.IsLightStudioTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    currentLanguage: AppLanguage,
    savedAccountEmail: String? = null,
    wasExplicitlySignedOut: Boolean = false,
    guestQuotaStatus: GuestQuotaStatus = GuestQuotaStatus(),
    onLanguageChange: (AppLanguage) -> Unit,
    onContinueAsGuest: (StudioTab?) -> Unit = {},
    onGoogleAuthSuccess: (StudioTab?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalStudioStrings.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var authMessage by remember { mutableStateOf<String?>(null) }
    var isErrorBanner by remember { mutableStateOf(false) }
    var showTermsSheet by remember { mutableStateOf(false) }
    var showEmailAuthSheet by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var desiredTabAfterAuth by remember { mutableStateOf<StudioTab?>(null) }

    fun launchGoogleSignIn(targetTab: StudioTab? = null) {
        if (isSigningIn) return
        desiredTabAfterAuth = targetTab
        isSigningIn = true
        authMessage = null
        isErrorBanner = false
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isSigningIn = false
                onGoogleAuthSuccess(desiredTabAfterAuth)
            },
            onAuthError = { msg ->
                isSigningIn = false
                isErrorBanner = true
                authMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isSigningIn = false
                isErrorBanner = false
                authMessage = if (currentLanguage == AppLanguage.HINDI) {
                    "Google साइन-इन रद्द किया गया। जारी रखने के लिए दोबारा टैप करें।"
                } else {
                    "Google sign-in dismissed. Tap Continue with Google to try again."
                }
            }
        )
    }

    var autoPromptedAfterGuestLimit by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
    }

    // If all 3 Guest Mode uses are exhausted (and user didn't just explicitly log out), go straight to Google Sign-In
    LaunchedEffect(guestQuotaStatus.isLimitReached, wasExplicitlySignedOut) {
        if (guestQuotaStatus.isLimitReached && !wasExplicitlySignedOut && !autoPromptedAfterGuestLimit) {
            autoPromptedAfterGuestLimit = true
            launchGoogleSignIn(null)
        }
    }

    val fadeIn by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "auth_fade_in"
    )
    val slideY by animateFloatAsState(
        targetValue = if (visible) 0f else 22f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "auth_slide_y"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "ambient_mist")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_glow_pulse"
    )

    val isLightTheme = IsLightStudioTheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuthCanvasBg)
    ) {
        // Fresh botanical curved header wave in Light Family theme, or subtle ambient studio mist in Dark themes
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val maxDim = w.coerceAtLeast(h)

            if (isLightTheme) {
                // Curved vibrant fresh-green organic header wave (matching clean family app aesthetic)
                val wavePath = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.27f)
                    quadraticTo(
                        w * 0.50f,
                        h * (0.37f + 0.015f * glowPulse),
                        0f,
                        h * 0.25f
                    )
                    close()
                }
                drawPath(
                    path = wavePath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF16A34A),
                            Color(0xFF22C55E),
                            Color(0xFF4ADE80)
                        ),
                        startY = 0f,
                        endY = h * 0.38f
                    )
                )

                // Soft decorative organic leaf circles on the header wave
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f),
                    radius = w * 0.28f,
                    center = Offset(w * 0.12f, h * 0.08f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
                    radius = w * 0.22f,
                    center = Offset(w * 0.88f, h * 0.16f)
                )

                // Soft warm mint ambient wash near bottom
                val bottomCenter = Offset(w * 0.50f, h * 0.92f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AuthGlowLeftViolet.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        center = bottomCenter,
                        radius = maxDim * 0.46f
                    ),
                    radius = maxDim * 0.46f,
                    center = bottomCenter
                )
            } else {
                val leftCenter = Offset(w * 0.04f, h * (0.50f + 0.04f * glowPulse))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AuthGlowLeftViolet.copy(alpha = 0.58f + 0.10f * glowPulse),
                            AuthGlowLeftViolet.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = leftCenter,
                        radius = maxDim * 0.52f
                    ),
                    radius = maxDim * 0.52f,
                    center = leftCenter
                )

                val rightCenter = Offset(w * 0.96f, h * (0.44f - 0.04f * glowPulse))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AuthGlowRightRose.copy(alpha = 0.52f + 0.10f * (1f - glowPulse)),
                            AuthGlowRightRose.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = rightCenter,
                        radius = maxDim * 0.48f
                    ),
                    radius = maxDim * 0.48f,
                    center = rightCenter
                )
            }
        }

        // Top-right EN / हिन्दी language toggle
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AppLanguage.entries.forEach { lang ->
                val selected = currentLanguage == lang
                val pillBg = if (isLightTheme) {
                    if (selected) Color.White else Color.White.copy(alpha = 0.22f)
                } else {
                    if (selected) AuthPrimaryBtnBg else AuthPillBg
                }
                val pillBorder = if (isLightTheme) {
                    if (selected) Color.White else Color.White.copy(alpha = 0.55f)
                } else {
                    if (selected) AuthEmblemMid else AuthPillBorder
                }
                val pillText = if (isLightTheme) {
                    if (selected) Color(0xFF0A5C2E) else Color.White
                } else {
                    if (selected) EmeraldOnPrimary else AuthPillText
                }
                Surface(
                    color = pillBg,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, pillBorder),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onLanguageChange(lang) }
                        .testTag("auth_lang_${lang.wireValue}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = lang.nativeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = pillText
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 64.dp)
                .graphicsLayer {
                    alpha = fadeIn
                    translationY = slideY
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Centered Elevated Family-Friendly Card
            Surface(
                color = AuthCardBg,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, AuthCardBorder),
                shadowElevation = if (isLightTheme) 12.dp else 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 26.dp, vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Suyog AI Studio Sculptural "S" Brand Lockup
                    SuyogLoginBrandLogo()

                    Spacer(modifier = Modifier.height(12.dp))

                    // Cheerful Family-Friendly Badge
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (currentLanguage == AppLanguage.HINDI) {
                                "परिवार के सभी सदस्यों के लिए सुरक्षित और आसान"
                            } else {
                                "Family-Friendly · Safe & Easy for Everyone"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = strings.tagline,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = AuthTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    authMessage?.let { currentAuthMessage ->
                        Surface(
                            color = if (isErrorBanner) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                            } else {
                                AuthSecondaryBtnBg
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isErrorBanner) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                else AuthPrimaryBtnBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                        ) {
                            Text(
                                text = currentAuthMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErrorBanner) MaterialTheme.colorScheme.onErrorContainer else AuthTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Primary Google Sign-In Button
                    AuthDarkActionButton(
                        text = if (isSigningIn) {
                            strings.signingIn
                        } else if (!savedAccountEmail.isNullOrBlank() && !wasExplicitlySignedOut) {
                            if (currentLanguage == AppLanguage.HINDI) {
                                "सेव खाते से जारी रखें"
                            } else {
                                "Continue as ${savedAccountEmail.substringBefore('@')}"
                            }
                        } else {
                            strings.continueWithGoogle
                        },
                        containerColor = AuthPrimaryBtnBg,
                        borderColor = AuthPrimaryBtnBorder,
                        textColor = EmeraldOnPrimary,
                        isLoading = isSigningIn,
                        testTagName = "google_sign_in_button",
                        leadingContent = {
                            Surface(
                                color = Color.White,
                                shape = CircleShape,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    OfficialGoogleGLogo(
                                        modifier = Modifier.size(17.dp),
                                        contentDescription = stringResource(R.string.cd_google_logo)
                                    )
                                }
                            }
                        },
                        onClick = { launchGoogleSignIn(null) }
                    )

                    if (wasExplicitlySignedOut) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = AuthPillBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, AuthPillBorder)
                        ) {
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) {
                                    "Google लॉगआउट पूरा हुआ · साइन-इन या गेस्ट चुनें"
                                } else {
                                    "Signed out of Google · Choose Sign-In or Guest"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = AuthTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    } else if (!savedAccountEmail.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = ElectricCyan.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) {
                                    "डिवाइस पर सेव: $savedAccountEmail"
                                } else {
                                    "Saved on device: $savedAccountEmail"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (!guestQuotaStatus.isLimitReached) {
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(AuthCardBorder)
                            )
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) "या" else "OR",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AuthTextMuted
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(AuthCardBorder)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Secondary Guest Mode Button (Strictly 3 Free Uses)
                        AuthDarkActionButton(
                            text = if (currentLanguage == AppLanguage.HINDI) {
                                "गेस्ट मोड (${guestQuotaStatus.remainingUses}/${guestQuotaStatus.maxTotalUses} बार बाकी)"
                            } else {
                                "Continue as Guest (${guestQuotaStatus.remainingUses}/${guestQuotaStatus.maxTotalUses} free)"
                            },
                            containerColor = AuthSecondaryBtnBg,
                            borderColor = AuthPillBorder,
                            textColor = AuthTextSecondary,
                            isLoading = false,
                            testTagName = "continue_as_guest_button",
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Filled.PersonOutline,
                                    contentDescription = null,
                                    tint = AuthTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = { onContinueAsGuest(null) }
                        )
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.40f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("guest_limit_exhausted_notice")
                        ) {
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) {
                                    "गेस्ट मोड के 3/3 फ्री उपयोग पूरे हो चुके हैं · अनलिमिटेड इस्तेमाल के लिए Google से साइन-इन करें"
                                } else {
                                    "Guest Mode 3/3 free uses completed · Sign in with Google for unlimited access"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Optional Email & Password Sign-In / Registration / Forgot Password trigger
                    TextButton(
                        onClick = { showEmailAuthSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_email_auth_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Email,
                            contentDescription = null,
                            tint = AuthEmblemEnd,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (currentLanguage == AppLanguage.HINDI) {
                                "ईमेल और पासवर्ड से साइन-इन / रजिस्टर करें"
                            } else {
                                "Sign in or Register with Email"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = AuthEmblemEnd,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (currentLanguage == AppLanguage.HINDI) {
                            "गेस्ट मोड सिर्फ़ 3 बार ही इस्तेमाल कर सकते हैं, उसके बाद सीधे Google साइन-इन ज़रूरी है। एक बार Google साइन-इन करने पर यह पेज दोबारा नहीं दिखेगा।"
                        } else {
                            "Guest Mode is limited to 3 uses, after which Google Sign-In is required. Once signed in with Google, this screen won't appear again unless you log out."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = AuthTextMuted,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Terms of Service & Privacy Policy link
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showTermsSheet = true }
                            .padding(horizontal = 12.dp)
                            .testTag("auth_terms_privacy_link")
                    ) {
                        Text(
                            text = strings.termsAndPrivacy,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = AuthTextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3 Bottom Feature Pills — tapping prompts Google Sign-In and lands on that workspace
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                FeatureModePill(
                    label = strings.pillTextToVideo,
                    tag = "pill_text_to_video",
                    onClick = { launchGoogleSignIn(StudioTab.CREATE) },
                    modifier = Modifier.weight(1f)
                )
                FeatureModePill(
                    label = strings.pillImageToVideo,
                    tag = "pill_image_to_video",
                    onClick = { launchGoogleSignIn(StudioTab.CREATE) },
                    modifier = Modifier.weight(1f)
                )
                FeatureModePill(
                    label = strings.pillAiModels,
                    tag = "pill_ai_models",
                    onClick = { launchGoogleSignIn(StudioTab.HOME) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showTermsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTermsSheet = false },
            containerColor = AuthCardBg,
            contentColor = AuthTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.termsAndPrivacy,
                    style = MaterialTheme.typography.titleLarge,
                    color = AuthTextPrimary
                )
                Text(
                    text = strings.termsBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AuthTextSecondary,
                    lineHeight = 22.sp
                )
                TextButton(
                    onClick = { showTermsSheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = strings.close,
                        color = AuthEmblemEnd,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showEmailAuthSheet) {
        EmailAuthBottomSheet(
            currentLanguage = currentLanguage,
            onDismiss = { showEmailAuthSheet = false },
            onAuthSuccess = { verificationSent ->
                showEmailAuthSheet = false
                if (verificationSent) {
                    isErrorBanner = false
                    authMessage = if (currentLanguage == AppLanguage.HINDI) {
                        "खाता बन गया! आपके ईमेल पर वेरिफिकेशन लिंक भेजा गया है।"
                    } else {
                        "Account created! A verification link has been sent to your email."
                    }
                }
                onGoogleAuthSuccess(desiredTabAfterAuth)
            }
        )
    }
}

private enum class EmailAuthTab { SIGN_IN, REGISTER, FORGOT_PASSWORD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmailAuthBottomSheet(
    currentLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onAuthSuccess: (verificationEmailSent: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(EmailAuthTab.SIGN_IN) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isFeedbackError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = AuthCardBg,
        contentColor = AuthTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when (activeTab) {
                    EmailAuthTab.SIGN_IN -> if (currentLanguage == AppLanguage.HINDI) "ईमेल से साइन-इन" else "Sign in with Email"
                    EmailAuthTab.REGISTER -> if (currentLanguage == AppLanguage.HINDI) "नया खाता बनाएं" else "Create Account"
                    EmailAuthTab.FORGOT_PASSWORD -> if (currentLanguage == AppLanguage.HINDI) "पासवर्ड रीसेट करें" else "Reset Password"
                },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = AuthTextPrimary
            )

            // Mode selector pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    EmailAuthTab.SIGN_IN to (if (currentLanguage == AppLanguage.HINDI) "साइन-इन" else "Sign In"),
                    EmailAuthTab.REGISTER to (if (currentLanguage == AppLanguage.HINDI) "रजिस्टर" else "Register"),
                    EmailAuthTab.FORGOT_PASSWORD to (if (currentLanguage == AppLanguage.HINDI) "रीसेट" else "Reset")
                ).forEach { (tab, label) ->
                    val selected = activeTab == tab
                    Surface(
                        color = if (selected) AuthPrimaryBtnBg else AuthSecondaryBtnBg,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (selected) AuthPrimaryBtnBorder else AuthPillBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = !isBusy) {
                                activeTab = tab
                                feedbackMessage = null
                                isFeedbackError = false
                            }
                            .testTag("email_auth_tab_${tab.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) EmeraldOnPrimary else AuthTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            feedbackMessage?.let { msg ->
                Surface(
                    color = if (isFeedbackError) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFeedbackError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (activeTab == EmailAuthTab.REGISTER) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(if (currentLanguage == AppLanguage.HINDI) "आपका नाम" else "Full Name") },
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_auth_name_input")
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(if (currentLanguage == AppLanguage.HINDI) "ईमेल पता" else "Email Address") },
                singleLine = true,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("email_auth_email_input")
            )

            if (activeTab != EmailAuthTab.FORGOT_PASSWORD) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (currentLanguage == AppLanguage.HINDI) "पासवर्ड (कम से कम 6 अक्षर)" else "Password (min 6 characters)") },
                    singleLine = true,
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_auth_password_input")
                )
            }

            Button(
                onClick = {
                    if (isBusy) return@Button
                    isBusy = true
                    feedbackMessage = null
                    isFeedbackError = false
                    scope.launch {
                        val outcome = when (activeTab) {
                            EmailAuthTab.SIGN_IN -> EmailPasswordAuthHelper.signIn(email, password)
                            EmailAuthTab.REGISTER -> EmailPasswordAuthHelper.register(displayName, email, password)
                            EmailAuthTab.FORGOT_PASSWORD -> EmailPasswordAuthHelper.sendPasswordReset(email)
                        }
                        isBusy = false
                        when (outcome) {
                            is EmailAuthOutcome.Success -> onAuthSuccess(outcome.verificationEmailSent)
                            is EmailAuthOutcome.PasswordResetSent -> {
                                isFeedbackError = false
                                feedbackMessage = if (currentLanguage == AppLanguage.HINDI) {
                                    "पासवर्ड रीसेट लिंक ${outcome.email} पर भेज दिया गया है।"
                                } else {
                                    "Password reset email sent to ${outcome.email}."
                                }
                            }
                            is EmailAuthOutcome.Error -> {
                                isFeedbackError = true
                                feedbackMessage = outcome.message
                            }
                        }
                    }
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AuthPrimaryBtnBg,
                    contentColor = EmeraldOnPrimary
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("email_auth_submit_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = EmeraldOnPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = when (activeTab) {
                            EmailAuthTab.SIGN_IN -> if (currentLanguage == AppLanguage.HINDI) "साइन-इन करें" else "Sign In"
                            EmailAuthTab.REGISTER -> if (currentLanguage == AppLanguage.HINDI) "खाता बनाएं" else "Create Account"
                            EmailAuthTab.FORGOT_PASSWORD -> if (currentLanguage == AppLanguage.HINDI) "रीसेट लिंक भेजें" else "Send Reset Link"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            TextButton(
                onClick = { if (!isBusy) onDismiss() },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    text = if (currentLanguage == AppLanguage.HINDI) "बंद करें" else "Close",
                    color = AuthTextSecondary
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AuthDarkActionButton(
    text: String,
    containerColor: Color,
    borderColor: Color,
    textColor: Color,
    isLoading: Boolean,
    testTagName: String,
    leadingContent: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isLoading -> 1f
            isPressed -> 0.98f
            isHovered -> 1.012f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "auth_btn_scale"
    )

    val shape = RoundedCornerShape(999.dp)

    Surface(
        color = containerColor,
        shape = shape,
        shadowElevation = if (IsLightStudioTheme) 3.dp else 0.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (isHovered) AuthEmblemMid.copy(alpha = 0.65f) else borderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                enabled = !isLoading,
                interactionSource = interactionSource,
                indication = ripple(color = AuthTextPrimary.copy(alpha = 0.12f)),
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = textColor,
                    strokeWidth = 2.dp
                )
            } else {
                leadingContent()
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeatureModePill(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        color = AuthPillBg,
        shape = shape,
        shadowElevation = if (IsLightStudioTheme) 2.dp else 0.dp,
        border = BorderStroke(1.dp, AuthPillBorder),
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = AuthPillText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun OfficialGoogleGLogo(
    modifier: Modifier = Modifier,
    contentDescription: String
) {
    Canvas(
        modifier = modifier.semantics {
            this.contentDescription = contentDescription
        }
    ) {
        val strokeWidth = size.minDimension * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val strokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        drawArc(
            color = GoogleBrandRed,
            startAngle = 212f,
            sweepAngle = 104f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = strokeStyle
        )
        drawArc(
            color = GoogleBrandYellow,
            startAngle = 148f,
            sweepAngle = 66f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = strokeStyle
        )
        drawArc(
            color = GoogleBrandGreen,
            startAngle = 42f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = strokeStyle
        )
        drawArc(
            color = GoogleBrandBlue,
            startAngle = -6f,
            sweepAngle = 52f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = strokeStyle
        )
        drawLine(
            color = GoogleBrandBlue,
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width * 0.96f, size.height * 0.50f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}
