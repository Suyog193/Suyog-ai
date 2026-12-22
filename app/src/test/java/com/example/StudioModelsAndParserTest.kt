package com.example

import com.example.data.ai.GeminiAiService
import com.example.data.ai.MultiEngineChatService
import com.example.data.ai.ThirdPartyMediaAiService
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaStatus
import com.example.data.local.WorkspaceStateStorage
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppTheme
import com.example.data.model.AppThemePreset
import com.example.data.model.AppliedReleaseBundle
import com.example.data.model.AspectRatioOption
import com.example.data.model.CameraMotion
import com.example.data.model.ChatAiEngine
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreativeFreedomLevel
import com.example.data.model.CreationStatus
import com.example.data.model.CreationType
import com.example.data.model.ImageResolutionOption
import com.example.data.model.PromptTarget
import com.example.data.model.StoryboardScene
import com.example.data.model.StudioTab
import com.example.data.model.ThirdPartyImageEngine
import com.example.data.model.VideoDurationTarget
import com.example.data.model.VideoQualityOption
import com.example.data.model.VideoStoryboard
import com.example.data.research.LiveWebContext
import com.example.data.research.LiveWebSearchService
import com.example.data.research.LiveWebSnippet
import com.example.data.research.VisualReferenceSearchService
import com.example.media.LocalGalleryPhotoEditor
import com.example.media.LocalPhotoEditIntent
import com.example.media.MultiLanguageVoiceCatalog
import com.example.media.VoiceInputHelpers
import com.example.ui.i18n.StudioStrings
import com.example.ui.viewmodel.MediaStudioViewModel
import com.example.update.CentralSoftwareUpdateConfig
import com.example.update.DeploymentStatus
import com.example.update.SemVerComparator
import kotlinx.coroutines.async
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioModelsAndParserTest {

    private class InMemoryWorkspaceStorage : WorkspaceStateStorage {
        private var tab: StudioTab = StudioTab.HOME
        private var mode: ChatWorkspaceMode = ChatWorkspaceMode.CHAT
        private var sessionId: String? = null
        private var chatDraft: String = ""
        private var imageDraft: String = ""
        private var videoDraft: String = ""
        private var language: AppLanguage = AppLanguage.ENGLISH
        private var autoConfirm: Boolean = true
        private var savedEmail: String? = null
        private var savedName: String? = null
        private var explicitlySignedOut: Boolean = false
        private var smoothnessMode: AppSmoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH
        private var hapticsEnabled: Boolean = true
        private var autoCheckUpdates: Boolean = true
        private var lastUpdateCheckMs: Long = 0L
        private var lastKnownVersionCode: Int = 0
        private var appliedCloudVersionName: String = ""
        private var appliedCloudVersionCode: Int = 0
        private var appliedCloudUpdatedAtMs: Long = 0L
        private var appTheme: AppTheme = AppTheme.LIGHT
        private var appliedThemePreset: AppThemePreset = AppThemePreset.BRIGHT_SKY_FAMILY
        private var appliedReleaseBundle: AppliedReleaseBundle = AppliedReleaseBundle()
        private var lastNotifiedUpdateVersionCode: Int = 0
        private var lastNotifiedReleaseKey: String = ""
        private var dismissedUpdateVersion: String? = null
        private var registeredDeviceInstall: Boolean = false
        private var deviceInstallId: String = "inst_test_device_01"

        override fun getLastTab(): StudioTab = tab
        override fun saveLastTab(tab: StudioTab) { this.tab = tab }
        override fun getLastWorkspaceMode(): ChatWorkspaceMode = mode
        override fun saveLastWorkspaceMode(mode: ChatWorkspaceMode) { this.mode = mode }
        override fun getLastSessionId(): String? = sessionId
        override fun saveLastSessionId(sessionId: String?) { this.sessionId = sessionId }
        override fun getChatDraft(): String = chatDraft
        override fun saveChatDraft(draft: String) { this.chatDraft = draft }
        override fun getImagePromptDraft(): String = imageDraft
        override fun saveImagePromptDraft(draft: String) { this.imageDraft = draft }
        override fun getVideoConceptDraft(): String = videoDraft
        override fun saveVideoConceptDraft(draft: String) { this.videoDraft = draft }
        override fun getAppLanguage(): AppLanguage = language
        override fun saveAppLanguage(language: AppLanguage) { this.language = language }
        override fun isAutoConfirmGenerationEnabled(): Boolean = autoConfirm
        override fun setAutoConfirmGenerationEnabled(enabled: Boolean) { this.autoConfirm = enabled }
        override fun getSavedAccountEmail(): String? = savedEmail
        override fun getSavedAccountName(): String? = savedName
        override fun saveSignedInAccount(email: String?, displayName: String?) {
            if (!email.isNullOrBlank()) savedEmail = email
            if (!displayName.isNullOrBlank()) savedName = displayName
            explicitlySignedOut = false
        }
        override fun wasExplicitlySignedOut(): Boolean = explicitlySignedOut
        override fun markExplicitlySignedOut() { explicitlySignedOut = true }
        override fun getSmoothnessMode(): AppSmoothnessMode = smoothnessMode
        override fun saveSmoothnessMode(mode: AppSmoothnessMode) { this.smoothnessMode = mode }
        override fun isHapticsEnabled(): Boolean = hapticsEnabled
        override fun setHapticsEnabled(enabled: Boolean) { this.hapticsEnabled = enabled }
        override fun isAutoCheckUpdatesEnabled(): Boolean = autoCheckUpdates
        override fun setAutoCheckUpdatesEnabled(enabled: Boolean) { this.autoCheckUpdates = enabled }
        override fun getLastUpdateCheckEpochMs(): Long = lastUpdateCheckMs
        override fun saveLastUpdateCheckEpochMs(epochMs: Long) { this.lastUpdateCheckMs = epochMs }
        override fun getLastKnownVersionCode(): Int = lastKnownVersionCode
        override fun saveLastKnownVersionCode(versionCode: Int) { this.lastKnownVersionCode = versionCode }
        override fun getAppliedCloudVersionName(): String = appliedCloudVersionName
        override fun getAppliedCloudVersionCode(): Int = appliedCloudVersionCode
        override fun getAppliedCloudUpdatedAtMs(): Long = appliedCloudUpdatedAtMs
        override fun saveAppliedCloudUpdate(versionName: String, versionCode: Int, updatedAtMs: Long) {
            appliedCloudVersionName = versionName
            appliedCloudVersionCode = versionCode
            appliedCloudUpdatedAtMs = updatedAtMs
        }
        override fun getAppTheme(): AppTheme = appTheme
        override fun saveAppTheme(theme: AppTheme) { appTheme = theme }
        override fun getAppliedThemePreset(): AppThemePreset = appliedThemePreset
        override fun saveAppliedThemePreset(preset: AppThemePreset) {
            appliedThemePreset = preset
            appliedReleaseBundle = appliedReleaseBundle.copy(themePreset = preset)
        }
        override fun getAppliedReleaseBundle(): AppliedReleaseBundle = appliedReleaseBundle
        override fun saveAppliedReleaseBundle(bundle: AppliedReleaseBundle) {
            appliedReleaseBundle = bundle
            appliedThemePreset = bundle.themePreset
        }
        override fun getLastNotifiedUpdateVersionCode(): Int = lastNotifiedUpdateVersionCode
        override fun saveLastNotifiedUpdateVersionCode(versionCode: Int) {
            lastNotifiedUpdateVersionCode = versionCode
        }
        override fun getLastNotifiedReleaseKey(): String = lastNotifiedReleaseKey
        override fun saveLastNotifiedReleaseKey(releaseKey: String) {
            lastNotifiedReleaseKey = releaseKey
        }
        override fun getDismissedUpdateVersion(): String? = dismissedUpdateVersion
        override fun saveDismissedUpdateVersion(versionName: String?) {
            dismissedUpdateVersion = versionName
        }
        override fun hasRegisteredDeviceInstall(): Boolean = registeredDeviceInstall
        override fun markDeviceInstallRegistered() {
            registeredDeviceInstall = true
        }
        override fun getOrCreateDeviceInstallId(): String = deviceInstallId
    }

    @Test
    fun workspaceStateStorage_persistsLastTabSessionDraftsAndLanguage() {
        val store = InMemoryWorkspaceStorage()
        store.saveLastTab(StudioTab.CREATE)
        store.saveLastWorkspaceMode(ChatWorkspaceMode.PROMPT_LAB)
        store.saveLastSessionId("session_42")
        store.saveChatDraft("Draft chat idea")
        store.saveImagePromptDraft("Neon horizon 35mm")
        store.saveVideoConceptDraft("Cyberpunk teaser trailer")
        store.saveAppLanguage(AppLanguage.HINDI)
        store.setAutoConfirmGenerationEnabled(true)
        store.saveSignedInAccount("creator@example.com", "Suyog Creator")

        assertEquals(StudioTab.CREATE, store.getLastTab())
        assertEquals(ChatWorkspaceMode.PROMPT_LAB, store.getLastWorkspaceMode())
        assertEquals("session_42", store.getLastSessionId())
        assertEquals("Draft chat idea", store.getChatDraft())
        assertEquals("Neon horizon 35mm", store.getImagePromptDraft())
        assertEquals("Cyberpunk teaser trailer", store.getVideoConceptDraft())
        assertEquals(AppLanguage.HINDI, store.getAppLanguage())
        assertTrue(store.isAutoConfirmGenerationEnabled())
        assertEquals("creator@example.com", store.getSavedAccountEmail())
        assertEquals("Suyog Creator", store.getSavedAccountName())
        assertFalse(store.wasExplicitlySignedOut())

        store.markExplicitlySignedOut()
        assertTrue(store.wasExplicitlySignedOut())
        store.saveSignedInAccount("creator@example.com", "Suyog Creator")
        assertFalse(store.wasExplicitlySignedOut())

        store.saveSmoothnessMode(AppSmoothnessMode.BALANCED)
        store.setHapticsEnabled(false)
        store.setAutoCheckUpdatesEnabled(false)
        store.saveLastUpdateCheckEpochMs(1_700_000_000_000L)
        assertEquals(AppSmoothnessMode.BALANCED, store.getSmoothnessMode())
        assertFalse(store.isHapticsEnabled())
        assertFalse(store.isAutoCheckUpdatesEnabled())
        assertEquals(1_700_000_000_000L, store.getLastUpdateCheckEpochMs())
        assertEquals(AppSmoothnessMode.ULTRA_SMOOTH, AppSmoothnessMode.fromWire("unknown"))
    }

    @Test
    fun videoStoryboard_calculatesTotalDurationAccurately() {
        val board = VideoStoryboard(
            title = "Neon Horizon",
            styleSummary = "Electric cyan reflections on obsidian wet asphalt",
            scenes = (1..8).map { i ->
                StoryboardScene(
                    sceneNumber = i,
                    title = "Shot $i",
                    visualPrompt = "Wide cinematic shot $i in electric rain",
                    caption = "Scene $i subtitle",
                    cameraMotion = CameraMotion.entries[i % CameraMotion.entries.size],
                    durationSeconds = 4
                )
            }
        )
        assertEquals(32, board.totalDurationSeconds)
    }

    @Test
    fun wireEnums_fallBackSafelyOnUnknownValues() {
        assertEquals(AspectRatioOption.LANDSCAPE_16_9, AspectRatioOption.fromWire("unknown"))
        assertEquals(CreationType.IMAGE, CreationType.fromWire("legacy_type"))
        assertEquals(CreationStatus.READY, CreationStatus.fromWire("unexpected"))
        assertEquals(ChatWorkspaceMode.CHAT, ChatWorkspaceMode.fromWire(null))
        assertEquals(CameraMotion.ZOOM_IN, CameraMotion.fromWire(null))
        assertEquals(ImageResolutionOption.SIZE_1K, ImageResolutionOption.fromWire("8K"))
        assertEquals(ImageResolutionOption.SIZE_4K, ImageResolutionOption.fromWire("4K"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromWire("fr"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromWire("hi"))
        assertEquals(PromptTarget.PHOTO, PromptTarget.fromWire(null))
        assertEquals(PromptTarget.VIDEO, PromptTarget.fromWire("VIDEO"))
    }

    @Test
    fun aspectRatioVideoDimensions_areDivisibleBy16ForMediaCodec() {
        AspectRatioOption.entries.forEach { option ->
            assertEquals("Width must be divisible by 16 for ${option.name}", 0, option.videoWidth % 16)
            assertEquals("Height must be divisible by 16 for ${option.name}", 0, option.videoHeight % 16)
        }
    }

    @Test
    fun bilingualStrings_provideNonEmptyEnglishAndHindiTranslations() {
        val en = StudioStrings.forLanguage(AppLanguage.ENGLISH)
        val hi = StudioStrings.forLanguage(AppLanguage.HINDI)

        assertTrue(en.continueWithGoogle.isNotBlank())
        assertTrue(hi.continueWithGoogle.isNotBlank())
        assertNotEquals(en.continueWithGoogle, hi.continueWithGoogle)
        assertNotEquals(en.vaultTitle, hi.vaultTitle)
        assertNotEquals(en.costDialogTitle, hi.costDialogTitle)
        StudioTab.entries.forEach { tab ->
            assertTrue(en.tabLabel(tab).isNotBlank())
            assertTrue(hi.tabLabel(tab).isNotBlank())
        }
    }

    @Test
    fun imageQuotaErrorFormatter_hidesRawMetricWallsAndFlagsBlazeRequirement() {
        val rawGoogleError = RuntimeException(
            "You exceeded your current quota... Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_requests, limit: 0, model: gemini-nano-banana-2.1"
        )
        assertTrue(GeminiAiService.isBlazeQuotaLimitError(rawGoogleError))

        val (enMsg, enQuota) = GeminiAiService.formatImageGenerationError(rawGoogleError, AppLanguage.ENGLISH)
        val (hiMsg, hiQuota) = GeminiAiService.formatImageGenerationError(rawGoogleError, AppLanguage.HINDI)

        assertTrue(enQuota)
        assertTrue(hiQuota)
        assertFalse(enMsg.contains("generativelanguage.googleapis.com"))
        assertFalse(hiMsg.contains("generativelanguage.googleapis.com"))
        assertFalse(enMsg.contains("Firebase", ignoreCase = true))
        assertFalse(enMsg.contains("Gemini", ignoreCase = true))
        assertFalse(enMsg.contains("Blaze", ignoreCase = true))
        assertFalse(hiMsg.contains("Firebase", ignoreCase = true))
        assertFalse(hiMsg.contains("Gemini", ignoreCase = true))
        assertFalse(hiMsg.contains("Blaze", ignoreCase = true))
        assertTrue(enMsg.contains("quota", ignoreCase = true))
        assertTrue(hiMsg.contains("कोटा"))
    }

    @Test
    fun guestQuotaStatus_enforcesStrictThreeTotalUsesBeforeGoogleSignIn() {
        val fresh = GuestQuotaStatus()
        assertFalse(fresh.isUnlimited)
        assertEquals(3, fresh.maxTotalUses)
        assertEquals(0, fresh.totalUses)
        assertEquals(3, fresh.remainingUses)
        assertFalse(fresh.isLimitReached)
        assertEquals(null, fresh.reachedLimitFeature)

        val twoUses = GuestQuotaStatus(chatUses = 1, photoUses = 1, videoUses = 0)
        assertEquals(2, twoUses.totalUses)
        assertEquals(1, twoUses.remainingUses)
        assertFalse(twoUses.isLimitReached)

        val threeUses = GuestQuotaStatus(chatUses = 1, photoUses = 1, videoUses = 1)
        assertEquals(3, threeUses.totalUses)
        assertEquals(0, threeUses.remainingUses)
        assertTrue(threeUses.isLimitReached)
        assertEquals(GuestFeatureType.VIDEO, threeUses.reachedLimitFeature)

        val overLimit = GuestQuotaStatus(chatUses = 2, photoUses = 2, videoUses = 1)
        assertEquals(5, overLimit.totalUses)
        assertEquals(0, overLimit.remainingUses)
        assertTrue(overLimit.isLimitReached)
    }

    @Test
    fun videoQualityAndDurationOptions_produceValidMediaCodecDimensionsAndTargets() {
        VideoQualityOption.entries.forEach { quality ->
            AspectRatioOption.entries.forEach { aspect ->
                val (width, height) = quality.dimensionsFor(aspect)
                assertEquals("Width must be divisible by 16 for ${quality.name}/${aspect.name}", 0, width % 16)
                assertEquals("Height must be divisible by 16 for ${quality.name}/${aspect.name}", 0, height % 16)
                assertTrue(width >= 544 && height >= 544)
            }
        }
        assertEquals(9, VideoDurationTarget.FAST_9S.targetSeconds)
        assertEquals(16, VideoDurationTarget.QUICK_16S.targetSeconds)
        assertEquals(32, VideoDurationTarget.STANDARD_32S.targetSeconds)
        assertEquals(45, VideoDurationTarget.EXTENDED_45S.targetSeconds)
        assertEquals(60, VideoDurationTarget.CINEMA_60S.targetSeconds)
        assertEquals(CreativeFreedomLevel.MEDIUM, CreativeFreedomLevel.fromWire("unknown"))
        assertEquals(VideoQualityOption.RES_1K, VideoQualityOption.fromWire("unknown"))
        assertEquals(VideoQualityOption.RES_2K, VideoQualityOption.fromWire("2K"))
        assertEquals(VideoQualityOption.RES_4K, VideoQualityOption.fromWire("4K"))
        assertEquals(VideoDurationTarget.FAST_9S, VideoDurationTarget.fromWire("unknown"))
    }

    @Test
    fun visualReferenceSearchHelpers_sanitizeQueriesStripHtmlAndEnforceOpenLicenses() {
        assertEquals(
            "Bengal tiger dramatic sunset jungle",
            VisualReferenceSearchService.sanitizeSearchQuery("Bengal tiger! @#\$% dramatic\nsunset   jungle??")
        )
        assertEquals(
            "Photo by A. Creator & Friends",
            VisualReferenceSearchService.stripHtmlTags("<a href=\"https://example.org\">Photo by <b>A. Creator</b> &amp; Friends</a>")
        )

        assertTrue(VisualReferenceSearchService.isAuthorizedOpenLicense("CC BY-SA 4.0"))
        assertTrue(VisualReferenceSearchService.isAuthorizedOpenLicense("Public domain"))
        assertTrue(VisualReferenceSearchService.isAuthorizedOpenLicense("CC0"))
        assertTrue(VisualReferenceSearchService.isAuthorizedOpenLicense("Attribution 3.0"))

        assertFalse(VisualReferenceSearchService.isAuthorizedOpenLicense(""))
        assertFalse(VisualReferenceSearchService.isAuthorizedOpenLicense("Copyrighted free use"))
        assertFalse(VisualReferenceSearchService.isAuthorizedOpenLicense("Fair use"))
        assertFalse(VisualReferenceSearchService.isAuthorizedOpenLicense("All rights reserved"))

        assertEquals(
            "https://www.pinterest.com/ideas/",
            VisualReferenceSearchService.buildPinterestExploreUrl("   ")
        )
        assertTrue(
            VisualReferenceSearchService.buildPinterestExploreUrl("neon cyberpunk portrait")
                .startsWith("https://www.pinterest.com/search/pins/?q=")
        )
    }

    @Test
    fun semVerComparator_validatesVersionsUrlsAdminAndUpdatePolicies() {
        assertTrue(SemVerComparator.isValidSemVer("1.2.0"))
        assertTrue(SemVerComparator.isValidSemVer("2.10.4"))
        assertFalse(SemVerComparator.isValidSemVer("1.2"))
        assertFalse(SemVerComparator.isValidSemVer("v1.2.0"))
        assertFalse(SemVerComparator.isValidSemVer(""))

        assertTrue(SemVerComparator.compare("1.10.0", "1.2.0") > 0)
        assertTrue(SemVerComparator.compare("2.0.0", "1.99.99") > 0)
        assertEquals(0, SemVerComparator.compare("1.2.0", "1.2.0"))
        assertTrue(SemVerComparator.compare("1.1.9", "1.2.0") < 0)

        assertTrue(SemVerComparator.isValidDeploymentUrl(""))
        assertTrue(SemVerComparator.isValidDeploymentUrl("https://play.google.com/store/apps/details?id=com.aistudio.suyogaistudio.kvnqrx"))
        assertTrue(SemVerComparator.isValidDeploymentUrl("https://suyog-ai-studio.web.app"))
        assertFalse(SemVerComparator.isValidDeploymentUrl("http://insecure.example.com"))
        assertFalse(SemVerComparator.isValidDeploymentUrl("javascript:alert(1)"))
        assertFalse(SemVerComparator.isValidDeploymentUrl("file:///sdcard/update.apk"))
        assertFalse(SemVerComparator.isValidDeploymentUrl("intent://launch"))

        assertTrue(SemVerComparator.isVerifiedOwnerAdmin("suyogssawant15@gmail.com", isEmailVerified = true))
        assertTrue(SemVerComparator.isVerifiedOwnerAdmin("  SUYOGSSAWANT15@GMAIL.COM ", isEmailVerified = true))
        assertFalse(SemVerComparator.isVerifiedOwnerAdmin("suyogssawant15@gmail.com", isEmailVerified = false))
        assertFalse(SemVerComparator.isVerifiedOwnerAdmin("other@gmail.com", isEmailVerified = true))

        val optionalConfig = CentralSoftwareUpdateConfig(
            latestVersion = "1.3.0",
            latestVersionCode = 4,
            minimumRequiredVersion = "1.0.0",
            releaseDate = "2026-12-06",
            releaseNotes = "Smart Reference Research",
            bugFixes = "Stability fixes",
            updateAvailable = true,
            forceUpdate = false,
            notificationsEnabled = true,
            updateDeploymentUrl = "https://suyog-ai-studio.web.app",
            previousVersion = "1.2.0",
            previousVersionCode = 3
        )
        assertTrue(optionalConfig.canRollback)

        val optionalEval = SemVerComparator.evaluate("1.2.0", 3, optionalConfig)
        assertTrue(optionalEval.isNewerAvailable)
        assertFalse(optionalEval.isMandatoryUpdate)
        assertTrue(optionalEval.shouldNotifyUser)

        val upToDateEval = SemVerComparator.evaluate("1.3.0", 4, optionalConfig)
        assertFalse(upToDateEval.isNewerAvailable)
        assertFalse(upToDateEval.isMandatoryUpdate)
        assertFalse(upToDateEval.shouldNotifyUser)

        val forceEval = SemVerComparator.evaluate(
            "1.2.0",
            3,
            optionalConfig.copy(forceUpdate = true, notificationsEnabled = false)
        )
        assertTrue(forceEval.isNewerAvailable)
        assertTrue(forceEval.isMandatoryUpdate)
        assertTrue(forceEval.shouldNotifyUser)

        val minRequiredEval = SemVerComparator.evaluate(
            "1.1.0",
            2,
            optionalConfig.copy(minimumRequiredVersion = "1.2.0", forceUpdate = false)
        )
        assertTrue(minRequiredEval.isMandatoryUpdate)
        assertTrue(minRequiredEval.shouldNotifyUser)

        val pausedEval = SemVerComparator.evaluate(
            "1.2.0",
            3,
            optionalConfig.copy(updateAvailable = false, forceUpdate = true)
        )
        assertFalse(pausedEval.isNewerAvailable)
        assertFalse(pausedEval.isMandatoryUpdate)
        assertFalse(pausedEval.shouldNotifyUser)

        val stagingEval = SemVerComparator.evaluate(
            "1.2.0",
            3,
            optionalConfig.copy(deploymentStatus = DeploymentStatus.STAGING, forceUpdate = true)
        )
        assertFalse(stagingEval.isNewerAvailable)
        assertFalse(stagingEval.isMandatoryUpdate)

        val rolloutEval = SemVerComparator.evaluate(
            "1.2.0",
            3,
            optionalConfig.copy(deploymentStatus = DeploymentStatus.ROLLOUT)
        )
        assertTrue(rolloutEval.isNewerAvailable)
        assertEquals(DeploymentStatus.LIVE, DeploymentStatus.fromWire("unknown"))
        assertTrue(SemVerComparator.formatDateTime(1_700_000_000_000L).isNotBlank())
        assertEquals("", SemVerComparator.formatDateTime(0L))
    }

    @Test
    fun multiEngineChatAndThirdPartyMediaHelpers_workPredictably() {
        assertEquals(ChatAiEngine.AUTO, ChatAiEngine.fromWire("unknown"))
        assertEquals(ChatAiEngine.CHATGPT, ChatAiEngine.fromWire("chatgpt"))
        assertEquals(ChatAiEngine.CLAUDE, ChatAiEngine.fromWire("claude"))
        assertEquals(ChatAiEngine.BLACKBOX, ChatAiEngine.fromWire("blackbox"))
        assertEquals(ChatAiEngine.THIRD_PARTY, ChatAiEngine.fromWire("third_party"))

        assertEquals(ThirdPartyImageEngine.AUTO, ThirdPartyImageEngine.fromWire("unknown"))
        assertEquals(ThirdPartyImageEngine.AUTO, ThirdPartyImageEngine.fromWire("pollinations_flux"))
        assertEquals(ThirdPartyImageEngine.AUTO, ThirdPartyImageEngine.fromWire("adobe_firefly_ultra"))
        assertEquals(ThirdPartyImageEngine.GOOGLE_IMAGE, ThirdPartyImageEngine.fromWire("google_image"))
        assertEquals(ThirdPartyImageEngine.OPENAI_IMAGE, ThirdPartyImageEngine.fromWire("openai_image"))

        assertEquals(null, MultiEngineChatService.parseOpenAiCompatibleText(""))
        assertEquals(null, MultiEngineChatService.parseOpenAiCompatibleText("not json"))

        assertEquals(1024 to 576, ThirdPartyMediaAiService.baseDimensionsFor(AspectRatioOption.LANDSCAPE_16_9))
        assertEquals(576 to 1024, ThirdPartyMediaAiService.baseDimensionsFor(AspectRatioOption.PORTRAIT_9_16))
        assertEquals(1280 to 720, ThirdPartyMediaAiService.targetDimensionsFor(AspectRatioOption.LANDSCAPE_16_9, ImageResolutionOption.SIZE_1K))
        assertEquals(2560 to 1440, ThirdPartyMediaAiService.targetDimensionsFor(AspectRatioOption.LANDSCAPE_16_9, ImageResolutionOption.SIZE_2K))
        assertEquals(3840 to 2160, ThirdPartyMediaAiService.targetDimensionsFor(AspectRatioOption.LANDSCAPE_16_9, ImageResolutionOption.SIZE_4K))
        assertEquals(1024, ThirdPartyMediaAiService.snapToMultipleOf64(1000))
        assertEquals(576, ThirdPartyMediaAiService.snapToMultipleOf64(576))
        assertEquals(
            """{"title":"Demo"}""",
            ThirdPartyMediaAiService.extractJsonObject("prefix ```json {\"title\":\"Demo\"} ```")
        )
        val enhanced = ThirdPartyMediaAiService.buildDeterministicEnhancedPrompt(
            rawPrompt = "Neon bike in rain",
            stylePreset = "Cinematic",
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            target = PromptTarget.PHOTO
        )
        assertTrue(enhanced.contains("Neon bike in rain"))
        assertTrue(enhanced.contains("16:9"))

        val storyboard = ThirdPartyMediaAiService.buildDeterministicStoryboard(
            concept = "Futuristic Mumbai monsoon chase",
            stylePreset = "Cinematic",
            sceneCount = 5,
            secondsPerScene = 4,
            preferredLanguage = AppLanguage.ENGLISH
        )
        assertEquals(5, storyboard.scenes.size)
        assertEquals(20, storyboard.totalDurationSeconds)
        assertTrue(storyboard.styleSummary.contains("Faithful Prompt"))
        assertTrue(storyboard.scenes.all { it.visualPrompt.contains("Futuristic Mumbai monsoon chase") })

        val timeoutMsg = ThirdPartyMediaAiService.formatThirdPartyMediaError(
            RuntimeException("Socket timeout"),
            AppLanguage.ENGLISH
        )
        assertTrue(timeoutMsg.contains("timed out"))
    }

    @Test
    fun otaReleaseBundle_andLiveWebSearchHelpers_behavePredictably() {
        assertEquals(AppThemePreset.BRIGHT_SKY_FAMILY, AppThemePreset.fromWire("unknown"))
        assertEquals(AppThemePreset.BRIGHT_SKY_FAMILY, AppThemePreset.fromWire("BRIGHT_SKY_FAMILY"))
        assertEquals(AppThemePreset.FRESH_MINT_FAMILY, AppThemePreset.fromWire("FRESH_MINT_FAMILY"))
        assertEquals(AppThemePreset.EMERALD_AMOLED, AppThemePreset.fromWire("EMERALD_AMOLED"))
        assertEquals(AppThemePreset.CLASSIC_CYAN, AppThemePreset.fromWire("CLASSIC_CYAN"))
        assertEquals(AppThemePreset.ROYAL_GOLD_AMOLED, AppThemePreset.fromWire("royal_gold_amoled"))
        assertEquals(AppThemePreset.CRIMSON_AMOLED, AppThemePreset.fromWire("CRIMSON_AMOLED"))

        val release = CentralSoftwareUpdateConfig(
            latestVersion = "1.4.0",
            latestVersionCode = 5,
            minimumRequiredVersion = "1.0.0",
            releaseDate = "2026-12-07",
            releaseNotes = "Royal Gold AMOLED theme + faster live web AI",
            bugFixes = "Fixed Firebase chat errors",
            updateAvailable = true,
            forceUpdate = false,
            notificationsEnabled = true,
            updateDeploymentUrl = "",
            themePreset = AppThemePreset.ROYAL_GOLD_AMOLED.wireValue,
            smoothnessPreset = AppSmoothnessMode.ULTRA_SMOOTH.wireValue,
            enableUnlimitedAi = true,
            enableUltra4kMedia = true,
            enablePromptEnhancer = false,
            enableMultiAiChat = true,
            enableHaptics = false
        )
        val bundle = release.toAppliedReleaseBundle()
        assertEquals("1.4.0", bundle.versionName)
        assertEquals(5, bundle.versionCode)
        assertEquals(AppThemePreset.ROYAL_GOLD_AMOLED, bundle.themePreset)
        assertEquals(AppSmoothnessMode.ULTRA_SMOOTH, bundle.smoothnessMode)
        assertTrue(bundle.enableUnlimitedAi)
        assertFalse(bundle.enablePromptEnhancer)
        assertFalse(bundle.enableHaptics)

        val store = InMemoryWorkspaceStorage()
        store.saveAppliedReleaseBundle(bundle)
        store.saveLastNotifiedUpdateVersionCode(5)
        assertFalse(store.hasRegisteredDeviceInstall())
        store.markDeviceInstallRegistered()
        assertTrue(store.hasRegisteredDeviceInstall())
        assertEquals(AppThemePreset.ROYAL_GOLD_AMOLED, store.getAppliedThemePreset())
        assertEquals(bundle, store.getAppliedReleaseBundle())
        assertEquals(5, store.getLastNotifiedUpdateVersionCode())

        assertFalse(LiveWebSearchService.shouldFetchLiveWeb("hi"))
        assertFalse(LiveWebSearchService.shouldFetchLiveWeb("namaste!"))
        assertFalse(LiveWebSearchService.shouldFetchLiveWeb("ok"))
        assertTrue(LiveWebSearchService.shouldFetchLiveWeb("Who won IPL 2025?"))
        assertTrue(LiveWebSearchService.shouldFetchLiveWeb("India prime minister latest news"))
        assertEquals(
            "latest Android 16 features",
            LiveWebSearchService.cleanSearchQuery("  latest   https://example.com Android 16   features  ")
        )
        assertEquals(
            "India won by 5 wickets & kept trophy",
            LiveWebSearchService.stripHtmlTags("<b>India</b> won by <span>5 wickets</span> &amp; kept trophy")
        )
        val ctx = LiveWebContext(
            query = "ISRO Gaganyaan",
            snippets = listOf(
                LiveWebSnippet("Gaganyaan", "Indian human spaceflight mission by ISRO.", "Wikipedia"),
                LiveWebSnippet("ISRO Update", "Uncrewed flight scheduled ahead of crewed launch.", "DuckDuckGo")
            )
        )
        assertTrue(ctx.toPromptContextBlock().contains("LIVE INTERNET SEARCH CONTEXT"))
        assertEquals("Wikipedia • DuckDuckGo", ctx.sourceSummaryLabel())
    }

    @Test
    fun fastChatbotGating_exactGalleryPhotoEdit_andPromptFidelityHelpers_workAccurately() {
        // Fast chatbot skips web wait for stories, coding, math, and greetings
        assertFalse(LiveWebSearchService.needsLiveWebLookup("Write a bedtime story for kids"))
        assertFalse(LiveWebSearchService.needsLiveWebLookup("Fix my Kotlin coroutine bug"))
        assertFalse(LiveWebSearchService.needsLiveWebLookup("25 * 48 + 12"))
        assertFalse(LiveWebSearchService.needsLiveWebLookup("kaise ho"))
        assertTrue(LiveWebSearchService.needsLiveWebLookup("Who is the current PM of India?"))
        assertTrue(LiveWebSearchService.needsLiveWebLookup("aaj ka weather kya hai"))

        // Gallery photo edit intent detection preserves exact subject and never fakes complex semantic edits
        assertEquals(
            LocalPhotoEditIntent.CLEAN_WHITE_BG,
            LocalGalleryPhotoEditor.detectEditIntent("Background clean aur white kar do")
        )
        assertEquals(
            LocalPhotoEditIntent.BLUR_BG,
            LocalGalleryPhotoEditor.detectEditIntent("Background DSLR blur karo")
        )
        assertEquals(
            LocalPhotoEditIntent.STUDIO_BG,
            LocalGalleryPhotoEditor.detectEditIntent("Replace with clean studio background")
        )
        assertEquals(
            LocalPhotoEditIntent.ENHANCE_HD,
            LocalGalleryPhotoEditor.detectEditIntent("Enhance HD clarity and lighting")
        )
        assertEquals(
            LocalPhotoEditIntent.BLACK_AND_WHITE,
            LocalGalleryPhotoEditor.detectEditIntent("Convert to black and white")
        )
        assertEquals(
            LocalPhotoEditIntent.REQUIRES_CLOUD_SEMANTIC_EDIT,
            LocalGalleryPhotoEditor.detectEditIntent("Remove the man standing behind me")
        )
        assertEquals(
            LocalPhotoEditIntent.REQUIRES_CLOUD_SEMANTIC_EDIT,
            LocalGalleryPhotoEditor.detectEditIntent("Piche se extra subject hata do")
        )

        // Hinglish / Hindi detection locks literal translation while passing clean English in 0ms
        assertTrue(GeminiAiService.likelyNeedsEnglishTranslation("ek cute kutta park mein khel raha hai"))
        assertTrue(GeminiAiService.likelyNeedsEnglishTranslation("ताजमहल के सामने एक लड़का"))
        assertFalse(GeminiAiService.likelyNeedsEnglishTranslation("A golden retriever playing in a sunny green park"))

        val editPrompt = GeminiAiService.buildStrictGalleryPhotoEditPrompt(
            rawUserInstruction = "background saaf aur white kar do",
            englishInstruction = "Clean and replace the background with pure white"
        )
        assertTrue(editPrompt.contains("EXACT ATTACHED PHOTO"))
        assertTrue(editPrompt.contains("NEVER generate a different person"))

        val faithfulPhoto = MediaStudioViewModel.buildFaithfulPhotoPrompt(
            englishUserPrompt = "A red bicycle beside a village river at sunrise",
            selectedStyle = "Photorealistic"
        )
        assertTrue(faithfulPhoto.startsWith("A red bicycle beside a village river at sunrise"))
        assertFalse(faithfulPhoto.contains("Creative freedom"))
    }

    @Test
    fun multiLanguageVoiceDictationHelpers_supportAllLanguagesAndMergeTranscriptsCleanly() {
        assertTrue(MultiLanguageVoiceCatalog.allOptions.size >= 20)
        assertEquals(MultiLanguageVoiceCatalog.AUTO_ALL, MultiLanguageVoiceCatalog.findById("unknown"))
        assertEquals("hi-IN", MultiLanguageVoiceCatalog.findById("hi_in").bcp47Tag)
        assertEquals("mr-IN", MultiLanguageVoiceCatalog.findById("mr_in").bcp47Tag)
        assertEquals("ja-JP", MultiLanguageVoiceCatalog.findById("ja_jp").bcp47Tag)
        assertEquals("ar-SA", MultiLanguageVoiceCatalog.findById("ar_sa").bcp47Tag)

        assertEquals(
            "Hello world",
            VoiceInputHelpers.mergeDraftWithTranscript("", "Hello world")
        )
        assertEquals(
            "Tell me about भारत का इतिहास",
            VoiceInputHelpers.mergeDraftWithTranscript("Tell me about ", "भारत का इतिहास")
        )
        assertEquals(
            "Line 1\nBonjour tout le monde",
            VoiceInputHelpers.mergeDraftWithTranscript("Line 1\n", "Bonjour tout le monde")
        )
        assertEquals(
            "Existing prompt",
            VoiceInputHelpers.mergeDraftWithTranscript("Existing prompt", "   ")
        )

        val quiet = VoiceInputHelpers.normalizeRmsDb(-5f)
        val loud = VoiceInputHelpers.normalizeRmsDb(12f)
        assertTrue(quiet in 0.05f..0.2f)
        assertEquals(1f, loud, 0.001f)
    }

    @Test
    fun softwareUpdateNotifications_fireOnceOnlyForNewAvailableReleasesAndNeverRepeatAfterInstall() {
        val releaseV15 = CentralSoftwareUpdateConfig(
            latestVersion = "1.5.0",
            latestVersionCode = 6,
            minimumRequiredVersion = "1.0.0",
            releaseDate = "2026-12-08",
            releaseNotes = "Voice mic + faster AI",
            bugFixes = "Notification deduplication",
            updateAvailable = true,
            forceUpdate = false,
            notificationsEnabled = true,
            deploymentStatus = DeploymentStatus.LIVE,
            updateDeploymentUrl = ""
        )

        // 1. User is on v1.4.0 (Build 5) and v1.5.0 (Build 6) is newly released -> notify ONCE
        assertTrue(
            SemVerComparator.shouldPostReleaseNotification(
                installedVersion = "1.4.0",
                installedVersionCode = 5,
                availableVersionName = "1.5.0",
                availableVersionCode = 6,
                notificationsEnabled = true,
                isMandatoryUpdate = false,
                lastNotifiedVersionCode = 5,
                lastNotifiedReleaseKey = SemVerComparator.releaseKey("1.4.0", 5),
                centralConfig = releaseV15
            )
        )

        // 2. Same v1.5.0 already notified -> NEVER notify repeatedly
        assertFalse(
            SemVerComparator.shouldPostReleaseNotification(
                installedVersion = "1.4.0",
                installedVersionCode = 5,
                availableVersionName = "1.5.0",
                availableVersionCode = 6,
                notificationsEnabled = true,
                isMandatoryUpdate = false,
                lastNotifiedVersionCode = 6,
                lastNotifiedReleaseKey = SemVerComparator.releaseKey("1.5.0", 6),
                centralConfig = releaseV15
            )
        )

        // 3. User downloaded & installed v1.5.0 (Build 6) -> NEVER notify again
        assertFalse(
            SemVerComparator.shouldPostReleaseNotification(
                installedVersion = "1.5.0",
                installedVersionCode = 6,
                availableVersionName = "1.5.0",
                availableVersionCode = 6,
                notificationsEnabled = true,
                isMandatoryUpdate = false,
                lastNotifiedVersionCode = 6,
                lastNotifiedReleaseKey = SemVerComparator.releaseKey("1.5.0", 6),
                centralConfig = releaseV15
            )
        )

        // 4. Draft/Staging or Paused next release v1.6.0 -> do NOT notify until publicly available
        val stagingV16 = releaseV15.copy(
            latestVersion = "1.6.0",
            latestVersionCode = 7,
            deploymentStatus = DeploymentStatus.STAGING
        )
        assertFalse(
            SemVerComparator.shouldPostReleaseNotification(
                installedVersion = "1.5.0",
                installedVersionCode = 6,
                availableVersionName = "1.6.0",
                availableVersionCode = 7,
                notificationsEnabled = true,
                isMandatoryUpdate = false,
                lastNotifiedVersionCode = 6,
                lastNotifiedReleaseKey = SemVerComparator.releaseKey("1.5.0", 6),
                centralConfig = stagingV16
            )
        )

        // 5. Once v1.6.0 (Build 7) is LIVE & available -> notify ONCE!
        val liveV16 = stagingV16.copy(deploymentStatus = DeploymentStatus.LIVE)
        assertTrue(
            SemVerComparator.shouldPostReleaseNotification(
                installedVersion = "1.5.0",
                installedVersionCode = 6,
                availableVersionName = "1.6.0",
                availableVersionCode = 7,
                notificationsEnabled = true,
                isMandatoryUpdate = false,
                lastNotifiedVersionCode = 6,
                lastNotifiedReleaseKey = SemVerComparator.releaseKey("1.5.0", 6),
                centralConfig = liveV16
            )
        )
    }

    @Test
    fun flagshipEngineEnumsAndUrlSafetyWorkSafely() {
        assertEquals(ChatAiEngine.GOOGLE_SEARCH, ChatAiEngine.fromWire("google_search"))
        assertEquals(ChatAiEngine.EMERGENT, ChatAiEngine.fromWire("emergent"))
        assertEquals(ThirdPartyImageEngine.GOOGLE_IMAGE, ThirdPartyImageEngine.fromWire("mode_1"))
        assertEquals(ThirdPartyImageEngine.OPENAI_IMAGE, ThirdPartyImageEngine.fromWire("mode_2"))

        val forbiddenProviderWords = listOf(
            "veo", "flow", "youtube", "firefly", "flux", "pollinations",
            "horde", "sdxl", "kixy", "chatgpt", "openai", "pinterest", "google"
        )
        ThirdPartyImageEngine.entries.forEach { engine ->
            val combined = "${engine.labelEn} ${engine.labelHi}".lowercase()
            forbiddenProviderWords.forEach { word ->
                assertFalse("Image engine label leaked '$word': $combined", combined.contains(word))
            }
        }
        com.example.data.model.VideoGenerationEngine.entries.forEach { engine ->
            val combined = "${engine.labelEn} ${engine.labelHi} ${engine.subtitleEn} ${engine.subtitleHi}".lowercase()
            forbiddenProviderWords.forEach { word ->
                assertFalse("Video engine label leaked '$word': $combined", combined.contains(word))
            }
        }

        assertEquals(
            listOf(
                com.example.data.model.VideoGenerationEngine.GOOGLE_FLOW,
                com.example.data.model.VideoGenerationEngine.YOUTUBE_ENGINE
            ),
            com.example.data.model.VideoGenerationEngine.entries
        )
    }

    @Test
    fun postEntranceAuthAndGuestRoutingFollowsRules() {
        // 1. Fresh install: right after entrance splash -> show Google Sign-In & Guest choice screen
        assertFalse(
            com.example.auth.AuthStartupRouter.shouldAttemptSilentGoogleRestore(
                hasActiveFirebaseUser = false,
                hasSavedGoogleAccount = false,
                wasExplicitlySignedOut = false
            )
        )
        assertEquals(
            com.example.auth.RootScreenStage.AUTH_SCREEN,
            com.example.auth.AuthStartupRouter.resolveRootStage(
                hasActiveGoogleUser = false,
                isSigningOut = false,
                isRestoringSession = false,
                isGuestModeActive = false
            )
        )

        // 2. User taps Guest Mode -> enters guest workspace for the session
        assertEquals(
            com.example.auth.RootScreenStage.GUEST_WORKSPACE,
            com.example.auth.AuthStartupRouter.resolveRootStage(
                hasActiveGoogleUser = false,
                isSigningOut = false,
                isRestoringSession = false,
                isGuestModeActive = true
            )
        )

        // 3. Once signed in with Google -> skips AuthScreen on all subsequent launches
        assertEquals(
            com.example.auth.RootScreenStage.GOOGLE_WORKSPACE,
            com.example.auth.AuthStartupRouter.resolveRootStage(
                hasActiveGoogleUser = true,
                isSigningOut = false,
                isRestoringSession = false,
                isGuestModeActive = false
            )
        )
        assertTrue(
            com.example.auth.AuthStartupRouter.shouldAttemptSilentGoogleRestore(
                hasActiveFirebaseUser = false,
                hasSavedGoogleAccount = true,
                wasExplicitlySignedOut = false
            )
        )

        // 4. After Google logout -> immediately returns to AuthScreen and never silent-restores on relaunch
        assertFalse(
            com.example.auth.AuthStartupRouter.shouldAttemptSilentGoogleRestore(
                hasActiveFirebaseUser = false,
                hasSavedGoogleAccount = true,
                wasExplicitlySignedOut = true
            )
        )
        assertEquals(
            com.example.auth.RootScreenStage.AUTH_SCREEN,
            com.example.auth.AuthStartupRouter.resolveRootStage(
                hasActiveGoogleUser = true,
                isSigningOut = true,
                isRestoringSession = false,
                isGuestModeActive = false
            )
        )
        assertEquals(
            com.example.auth.RootScreenStage.AUTH_SCREEN,
            com.example.auth.AuthStartupRouter.resolveRootStage(
                hasActiveGoogleUser = false,
                isSigningOut = false,
                isRestoringSession = false,
                isGuestModeActive = false
            )
        )
    }

    @Test
    fun sceneAudioDialogueBgmAndVeoPromptHelpersWorkAccurately() {
        // 1. BgmMood inference matches scene mood across genres
        assertEquals(
            com.example.data.model.BgmMood.ROMANTIC_ACOUSTIC,
            com.example.data.model.BgmMood.inferFromText("Romantic sunset wedding love story in Udaipur")
        )
        assertEquals(
            com.example.data.model.BgmMood.SUSPENSE_THRILLER,
            com.example.data.model.BgmMood.inferFromText("Dark horror mystery ghost in abandoned haveli")
        )
        assertEquals(
            com.example.data.model.BgmMood.CYBERPUNK_SYNTH,
            com.example.data.model.BgmMood.inferFromText("Futuristic neon sci-fi cyberpunk robot chase")
        )
        assertEquals(
            com.example.data.model.BgmMood.DEVOTIONAL_PEACEFUL,
            com.example.data.model.BgmMood.inferFromText("Morning temple aarti bhakti mantra sunrise")
        )
        assertEquals(
            com.example.data.model.BgmMood.COMEDY_PLAYFUL,
            com.example.data.model.BgmMood.inferFromText("Funny comedy prank cartoon dog")
        )
        assertEquals(
            com.example.data.model.BgmMood.UPBEAT_ACTION,
            com.example.data.model.BgmMood.inferFromText("High-speed sports race battle fight")
        )
        assertEquals(
            com.example.data.model.BgmMood.CALM_NATURE,
            com.example.data.model.BgmMood.inferFromText("Peaceful mountain forest river waterfall")
        )

        // 2. Multi-subject dialogue subtitle formatting & VoiceTone / VideoGenerationEngine wire fallbacks
        val line1 = com.example.data.model.SceneDialogueLine(
            speaker = "Aarav",
            spokenTo = "Meera",
            line = "Hold on, the rain is starting!",
            voiceTone = com.example.data.model.VoiceTone.DEEP_MALE
        )
        assertEquals("Aarav → Meera: \"Hold on, the rain is starting!\"", line1.formattedSubtitle())
        assertEquals(
            com.example.data.model.VideoGenerationEngine.GOOGLE_FLOW,
            com.example.data.model.VideoGenerationEngine.fromWire("unknown")
        )
        assertEquals(
            com.example.data.model.VideoGenerationEngine.GOOGLE_FLOW,
            com.example.data.model.VideoGenerationEngine.fromWire("veo_3_ultra")
        )
        assertEquals(
            com.example.data.model.VideoGenerationEngine.YOUTUBE_ENGINE,
            com.example.data.model.VideoGenerationEngine.fromWire("youtube_engine")
        )
        assertEquals(
            com.example.data.model.VideoGenerationEngine.YOUTUBE_ENGINE,
            com.example.data.model.VideoGenerationEngine.fromWire("unlimited_studio")
        )

        // 3. Procedural SceneBgmSynthesizer produces normalized non-silent audio with mood crossfades
        val scenes = listOf(
            StoryboardScene(
                sceneNumber = 1,
                title = "Opening",
                visualPrompt = "Rainy Mumbai street at night",
                caption = "Aarav spots Meera",
                cameraMotion = CameraMotion.ZOOM_IN,
                durationSeconds = 2,
                sceneAction = "Aarav runs toward Meera holding an umbrella",
                dialogueLines = listOf(line1),
                bgmMood = com.example.data.model.BgmMood.ROMANTIC_ACOUSTIC,
                bgmCue = "Soft warm acoustic guitar and strings"
            ),
            StoryboardScene(
                sceneNumber = 2,
                title = "Chase",
                visualPrompt = "Fast neon bike ride through traffic",
                caption = "They race to the station",
                cameraMotion = CameraMotion.PAN_RIGHT,
                durationSeconds = 2,
                sceneAction = "Both speed through glowing wet streets",
                dialogueLines = listOf(
                    com.example.data.model.SceneDialogueLine(
                        speaker = "Meera",
                        spokenTo = "Aarav",
                        line = "We are going to make it!",
                        voiceTone = com.example.data.model.VoiceTone.WARM_FEMALE
                    )
                ),
                bgmMood = com.example.data.model.BgmMood.UPBEAT_ACTION,
                bgmCue = "Energetic action percussion pulse"
            )
        )
        val bgmSamples = com.example.media.SceneBgmSynthesizer.synthesizeForScenes(
            scenes = scenes,
            totalDurationMs = 4_000L,
            sampleRate = 8_000
        )
        assertEquals(32_000, bgmSamples.size)
        assertTrue(bgmSamples.all { it in -1.0f..1.0f && !it.isNaN() })
        assertTrue("BGM must contain audible musical energy", bgmSamples.any { kotlin.math.abs(it) > 0.15f })

        // 4. Voice-ducked PCM mixer outputs exact 16-bit PCM byte length and lowers BGM during speech
        val n = 4_000
        val silentDialogue = FloatArray(n)
        val silentEnv = FloatArray(n)
        val activeEnv = FloatArray(n) { 0.8f }
        val flatBgm = FloatArray(n) { 0.5f }
        val unduckedPcm = com.example.media.VoiceoverTrackMuxer.mixDialogueAndDuckedBgmToPcm16(
            dialogue = silentDialogue,
            speechEnvelope = silentEnv,
            bgm = flatBgm,
            hasDialogue = true
        )
        val duckedPcm = com.example.media.VoiceoverTrackMuxer.mixDialogueAndDuckedBgmToPcm16(
            dialogue = silentDialogue,
            speechEnvelope = activeEnv,
            bgm = flatBgm,
            hasDialogue = true
        )
        assertEquals(n * 2, unduckedPcm.size)
        assertEquals(n * 2, duckedPcm.size)
        val unduckedTail = java.nio.ByteBuffer.wrap(unduckedPcm).order(java.nio.ByteOrder.LITTLE_ENDIAN).getShort((n - 10) * 2).toInt()
        val duckedTail = java.nio.ByteBuffer.wrap(duckedPcm).order(java.nio.ByteOrder.LITTLE_ENDIAN).getShort((n - 10) * 2).toInt()
        assertTrue("BGM should duck noticeably while a subject speaks", duckedTail < unduckedTail)

        // 5. Veo 3.1 rich director prompt embeds video category, actions, Subject A -> Subject B dialogue, and BGM cue
        val board = VideoStoryboard(
            title = "Monsoon Promise",
            styleSummary = "Cinematic neon romance",
            scenes = scenes,
            videoCategory = "Romantic Drama",
            storySummary = "Aarav and Meera reconnect in Mumbai rain and race to catch the last train.",
            musicTheme = "Soft acoustic guitar swelling into uplifting cinematic percussion"
        )
        val richPrompt = com.example.data.ai.Veo3VideoApiService.buildRichDirectorPrompt(
            englishConcept = "Two friends reunite in Mumbai monsoon rain",
            storyboard = board,
            stylePreset = "Cinematic",
            includeDialogue = true,
            includeBgm = true
        )
        assertTrue(richPrompt.contains("[Romantic Drama Video]"))
        assertTrue(richPrompt.contains("Aarav says to Meera"))
        assertTrue(richPrompt.contains("Background Music & Soundscape"))
    }

    @Test
    fun promptIntelligenceEngine_preservesSubjectExcludesUnwantedHumansAndDetectsContradictions() {
        // 1. Forest prompt must automatically exclude humans/faces/portraits
        val forestNeg = com.example.data.ai.intelligence.PromptIntelligenceEngine.buildStrictNegativePrompt(
            originalPrompt = "A misty green pine forest at sunrise with glowing sunbeams",
            modelNegativePrompt = "",
            userNegativePrompt = "watermark"
        )
        assertTrue(forestNeg.contains("human"))
        assertTrue(forestNeg.contains("face"))
        assertTrue(forestNeg.contains("watermark"))

        // 2. Car prompt must preserve car and exclude unrelated humans/animals
        val carPlan = com.example.data.ai.intelligence.PromptIntelligenceEngine.buildDeterministicPlan(
            rawPrompt = "Red sports car parked on a rainy Tokyo street at night",
            target = PromptTarget.PHOTO,
            stylePreset = "Photorealistic",
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9
        )
        assertTrue(carPlan.enhancedPrompt.contains("Red sports car"))
        assertTrue(carPlan.negativePrompt.contains("human"))
        assertFalse(carPlan.hasContradiction)

        // 3. Explicit human portrait request must NOT exclude humans
        val portraitNeg = com.example.data.ai.intelligence.PromptIntelligenceEngine.buildStrictNegativePrompt(
            originalPrompt = "Portrait of a smiling Indian woman in traditional silk saree",
            modelNegativePrompt = "",
            userNegativePrompt = ""
        )
        assertFalse(portraitNeg.contains("human face"))
        assertFalse(portraitNeg.contains("portrait"))

        // 4. Contradiction detection catches conflicting lighting instructions
        val (hasConflict, question) = com.example.data.ai.intelligence.PromptIntelligenceEngine
            .detectPromptContradiction("A bright sunny noon beach in pitch black midnight darkness")
        assertTrue(hasConflict)
        assertTrue(question.isNotBlank())
    }

    @Test
    fun aiGenerationRouter_handlesSeparateProviderChainsHealthFailoverRateLimitAndJobQueues() {
        val router = com.example.data.ai.intelligence.AiGenerationRouter
        router.resetForTesting()

        // 1. Separate image & video provider registries with neutral IDs
        assertEquals(
            listOf("image_engine_a", "image_engine_b"),
            router.imageProviders.map { it.id }
        )
        assertEquals(
            listOf("video_engine_a", "video_engine_b"),
            router.videoProviders.map { it.id }
        )
        assertTrue(router.imageProviders.none { it.id.contains("veo") || it.id.contains("kixy") || it.id.contains("firefly") })

        // 2. Circuit-breaker demotes failing provider and promotes healthy fallback
        val t0 = 1_750_000_000_000L
        repeat(3) {
            router.recordProviderFailure("image_engine_a", "503 overloaded", t0)
        }
        assertEquals(
            com.example.data.ai.intelligence.ProviderHealthStatus.UNAVAILABLE,
            router.healthStatusFor("image_engine_a", t0 + 1_000L)
        )
        val chain = router.selectImageProviderChain(
            preferred = ThirdPartyImageEngine.GOOGLE_IMAGE,
            nowMs = t0 + 1_000L,
            configuredOverride = { true }
        )
        assertNotEquals(ThirdPartyImageEngine.GOOGLE_IMAGE, chain.first())
        assertEquals(ThirdPartyImageEngine.OPENAI_IMAGE, chain.first())

        // 3. Sliding-window rate limiter enforces per-user cap
        assertTrue(router.tryAcquireRateLimitSlot("user_42", nowMs = t0, maxPerMinute = 2))
        assertTrue(router.tryAcquireRateLimitSlot("user_42", nowMs = t0 + 1_000L, maxPerMinute = 2))
        assertFalse(router.tryAcquireRateLimitSlot("user_42", nowMs = t0 + 2_000L, maxPerMinute = 2))
        assertTrue(router.tryAcquireRateLimitSlot("user_42", nowMs = t0 + 65_000L, maxPerMinute = 2))

        // 4. Separate Image and Video job queues track lifecycle independently
        val imgJob = router.enqueueJob("user_42", com.example.data.ai.intelligence.GenerationJobType.IMAGE, "Misty forest")
        val vidJob = router.enqueueJob("user_42", com.example.data.ai.intelligence.GenerationJobType.VIDEO, "Cyberpunk drone flight")
        router.updateJob(imgJob.jobId, com.example.data.ai.intelligence.GenerationJobType.IMAGE) {
            it.copy(status = com.example.data.ai.intelligence.GenerationJobStatus.COMPLETED, qualityScore = 94)
        }
        assertEquals(1, router.imageJobs.value.size)
        assertEquals(1, router.videoJobs.value.size)
        assertEquals(
            com.example.data.ai.intelligence.GenerationJobStatus.COMPLETED,
            router.imageJobs.value.first().status
        )
        assertEquals(
            com.example.data.ai.intelligence.GenerationJobStatus.QUEUED,
            router.videoJobs.value.first().status
        )
        router.resetForTesting()
    }

    @Test
    fun chatCreationIntentRouter_separatesImageVsVideoAndMergesFollowUpEdits() {
        val router = com.example.data.ai.intelligence.ChatCreationIntentRouter

        // 1. Never hijacks ordinary Q&A chat
        val qa = router.detectCreationSuggestion("What is the capital of Japan?", emptyList(), null)
        assertEquals(null, qa)

        // 2. Correctly detects Photo generation request
        val imgReq = router.detectCreationSuggestion(
            "Generate a photo of a misty emerald pine forest",
            emptyList(),
            null
        )
        assertTrue(imgReq != null)
        assertEquals(PromptTarget.PHOTO, imgReq?.target)
        assertTrue(imgReq!!.negativePrompt.contains("human"))

        // 3. Follow-up edit remembers prior forest context and merges camera angle & remove-human cues
        val followUp = router.detectCreationSuggestion(
            "change the camera angle and make it cinematic and remove the human",
            emptyList(),
            imgReq
        )
        assertTrue(followUp != null)
        assertEquals(PromptTarget.PHOTO, followUp?.target)
        assertTrue(followUp!!.isFollowUp)
        assertTrue(followUp.enhancedPrompt.contains("forest", ignoreCase = true))
        assertTrue(followUp.negativePrompt.contains("human"))
        assertEquals("Cinematic", followUp.stylePreset)

        // 4. Explicitly video request routes strictly to VIDEO studio, never PHOTO
        val vidReq = router.detectCreationSuggestion(
            "Create a 3D animated video of a red racing car drifting through neon rain",
            emptyList(),
            followUp
        )
        assertTrue(vidReq != null)
        assertEquals(PromptTarget.VIDEO, vidReq?.target)
    }

    @Test
    fun chatPerformanceOptimizer_routesSimpleComplexVisionCompactsHistoryAndDeduplicates() {
        val opt = com.example.data.ai.intelligence.ChatPerformanceOptimizer
        opt.resetForTesting()

        // 1. Model complexity routing
        assertEquals(
            com.example.data.ai.intelligence.ChatComplexityTier.SIMPLE_FAST,
            opt.classifyRequest("Hi, capital of India?", hasAttachedImage = false, mode = ChatWorkspaceMode.CHAT)
        )
        assertEquals(
            com.example.data.ai.intelligence.ChatComplexityTier.SIMPLE_FAST,
            opt.classifyRequest("Aaj mausam kaisa hai short me batao", hasAttachedImage = false, mode = ChatWorkspaceMode.CHAT)
        )
        assertEquals(
            com.example.data.ai.intelligence.ChatComplexityTier.COMPLEX_ADVANCED,
            opt.classifyRequest("Write Kotlin coroutine code for a thread-safe LRU cache and explain step by step", hasAttachedImage = false, mode = ChatWorkspaceMode.CHAT)
        )
        assertEquals(
            com.example.data.ai.intelligence.ChatComplexityTier.VISION_MULTIMODAL,
            opt.classifyRequest("What is in this picture?", hasAttachedImage = true, mode = ChatWorkspaceMode.CHAT)
        )

        // 2. Context summarization compacts 16-message history into 1 summary + 8 recent messages
        val longHistory = (1..16).map { i ->
            com.example.data.model.ChatMessage(
                id = "m$i",
                sessionId = "s1",
                role = if (i % 2 == 1) "user" else "model",
                text = "Turn number $i discussing Android performance optimization and AI generation."
            )
        }
        val compacted = opt.compactConversationHistory(longHistory, maxRecent = 8)
        assertEquals(8, compacted.recentMessages.size)
        val summary = compacted.olderSummaryBlock
        assertTrue(summary != null && summary.contains("8 prior turns"))

        // 3. Request deduplicator blocks accidental rapid double-tap within window, allows after window
        val t0 = 1_760_000_000_000L
        assertTrue(opt.tryAcquireDedupToken("chat", "hello world", nowMs = t0, windowMs = 1_200L))
        assertFalse(opt.tryAcquireDedupToken("chat", "hello world", nowMs = t0 + 300L, windowMs = 1_200L))
        assertTrue(opt.tryAcquireDedupToken("chat", "hello world", nowMs = t0 + 1_500L, windowMs = 1_200L))
        opt.resetForTesting()
    }

    @Test
    fun performanceTelemetryAndSpeedModes_trackRealMetricsAndConcurrentLoadWithoutFakeData() {
        val tracker = com.example.data.ai.intelligence.PerformanceTelemetryTracker
        tracker.reset()

        // 1. Zero-state honesty: zero samples before any request runs
        val initial = tracker.metrics.value
        assertEquals(0, initial.totalRequests)
        assertEquals(0, initial.chatFirstToken.sampleCount)
        assertEquals(0, initial.imageGeneration.sampleCount)
        assertEquals(0, initial.videoCompletion.sampleCount)

        // 2. Record genuine measured timings across Chat, Image, Video
        tracker.recordChatTurn("gemini-3.5-flash-lite", firstTokenMs = 820L, totalMs = 1_640L, succeeded = true, usedFallback = false)
        tracker.recordChatTurn("gemini-4-hydrogen", firstTokenMs = 1_450L, totalMs = 3_100L, succeeded = true, usedFallback = true)
        tracker.recordImageGeneration("Turbo Fast", durationMs = 4_900L, queueWaitMs = 15L, retryCount = 0, usedFallback = false, succeeded = true)
        tracker.recordVideoGeneration("Unlimited Studio", durationMs = 11_200L, queueWaitMs = 20L, retryCount = 1, usedFallback = true, succeeded = true)
        tracker.recordImageGeneration("FLUX Pro", durationMs = 6_200L, queueWaitMs = 10L, retryCount = 1, usedFallback = true, succeeded = false)

        val snap = tracker.metrics.value
        assertEquals(5, snap.totalRequests)
        assertEquals(4, snap.totalSuccesses)
        assertEquals(1, snap.totalFailures)
        assertEquals(80, snap.generationSuccessRatePercent)
        assertEquals(20, snap.apiFailureRatePercent)
        assertEquals(60, snap.providerFallbackRatePercent)
        assertEquals(2, snap.totalRetries)
        assertEquals(2, snap.chatFirstToken.sampleCount)
        assertEquals(1_135L, snap.chatFirstToken.avgMs)
        assertEquals(4_900L, snap.imageGeneration.lastMs)
        assertEquals(11_200L, snap.videoCompletion.lastMs)

        // 3. Speed modes & 6s Turbo video duration preset
        assertEquals(com.example.data.model.ImageSpeedMode.FAST, com.example.data.model.ImageSpeedMode.fromWire("FAST"))
        assertEquals(com.example.data.model.ImageSpeedMode.BALANCED, com.example.data.model.ImageSpeedMode.fromWire("unknown"))
        assertEquals(6, VideoDurationTarget.TURBO_6S.targetSeconds)
        assertEquals(2, VideoDurationTarget.TURBO_6S.sceneCount)

        // 4. Real concurrent pipeline stress benchmark (16 parallel worker threads)
        val benchStart = System.nanoTime()
        val threads = (1..16).map { idx ->
            Thread {
                com.example.data.ai.intelligence.ChatPerformanceOptimizer.classifyRequest(
                    prompt = "Concurrent prompt #$idx about a misty forest",
                    hasAttachedImage = false,
                    mode = ChatWorkspaceMode.CHAT
                )
                com.example.data.ai.intelligence.PromptIntelligenceEngine.buildDeterministicPlan(
                    rawPrompt = "Misty pine forest #$idx",
                    target = PromptTarget.PHOTO,
                    stylePreset = "Photorealistic",
                    aspectRatio = AspectRatioOption.LANDSCAPE_16_9
                )
                tracker.recordProviderCall("BenchmarkWorker", latencyMs = 5L, succeeded = true)
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        val elapsedMs = (System.nanoTime() - benchStart) / 1_000_000L
        assertTrue("16 concurrent local routing/planning calls should complete quickly (was ${elapsedMs}ms)", elapsedMs < 3_000L)
        assertTrue(tracker.metrics.value.providerStats.any { it.providerName == "BenchmarkWorker" && it.totalCalls == 16 })
        tracker.reset()
    }

    @Test
    fun voiceoverTrackMuxer_translatesExtractorFlagsToValidMediaCodecBufferFlags() {
        assertEquals(
            0,
            com.example.media.VoiceoverTrackMuxer.translateExtractorFlagsToCodecFlags(0)
        )
        assertEquals(
            android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME,
            com.example.media.VoiceoverTrackMuxer.translateExtractorFlagsToCodecFlags(
                android.media.MediaExtractor.SAMPLE_FLAG_SYNC
            )
        )
        assertEquals(
            0,
            com.example.media.VoiceoverTrackMuxer.translateExtractorFlagsToCodecFlags(
                sampleFlags = android.media.MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME,
                sdkInt = android.os.Build.VERSION_CODES.N
            )
        )
        assertEquals(
            android.media.MediaCodec.BUFFER_FLAG_PARTIAL_FRAME,
            com.example.media.VoiceoverTrackMuxer.translateExtractorFlagsToCodecFlags(
                sampleFlags = android.media.MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME,
                sdkInt = android.os.Build.VERSION_CODES.O
            )
        )
        assertEquals(
            android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME or android.media.MediaCodec.BUFFER_FLAG_PARTIAL_FRAME,
            com.example.media.VoiceoverTrackMuxer.translateExtractorFlagsToCodecFlags(
                sampleFlags = android.media.MediaExtractor.SAMPLE_FLAG_SYNC or
                    android.media.MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME or
                    android.media.MediaExtractor.SAMPLE_FLAG_ENCRYPTED,
                sdkInt = android.os.Build.VERSION_CODES.O
            )
        )
    }

    @Test
    fun studioMediaExporter_sanitizesPathTraversalAndSpecialCharacters() {
        val cleanPrefix = com.example.media.StudioMediaExporter.sanitizePrefix(
            "../../etc/passwd",
            "studio_img"
        )
        assertFalse(cleanPrefix.contains("/"))
        assertFalse(cleanPrefix.contains(".."))
        assertTrue(cleanPrefix.matches(Regex("[a-z0-9_-]+")))

        assertEquals(
            "studio_img",
            com.example.media.StudioMediaExporter.sanitizePrefix("///...", "studio_img")
        )

        val cleanName = com.example.media.StudioMediaExporter.sanitizeFileName(
            "My ../Weird? Title! 2026",
            "suyog_video"
        )
        assertFalse(cleanName.contains("/"))
        assertFalse(cleanName.contains(".."))
        assertTrue(cleanName.startsWith("my_weird_title_2026_"))

        val info = com.example.data.model.ValidatedMediaInfo(
            width = 1920,
            height = 1080,
            fileSizeBytes = 2_621_440L
        )
        assertEquals("2.5 MB", info.fileSizeLabel)
    }

    @Test
    fun appAnalyticsRepository_throttlesDuplicateOnlineHeartbeatsButFlushesStateTransitions() {
        val t0 = 1_760_000_000_000L
        val prev = com.example.data.repository.HeartbeatFingerprint(
            deviceId = "dev_abc",
            online = true,
            signedIn = true,
            appVersion = "1.2.0",
            notificationsEnabled = true,
            sentAtMs = t0
        )

        // First heartbeat (null previous) always writes
        assertFalse(
            com.example.data.repository.AppAnalyticsRepository.shouldThrottleDuplicateHeartbeat(
                previous = null,
                deviceId = "dev_abc",
                online = true,
                signedIn = true,
                appVersion = "1.2.0",
                notificationsEnabled = true,
                nowMs = t0
            )
        )

        // Identical online heartbeat within 15s is throttled
        assertTrue(
            com.example.data.repository.AppAnalyticsRepository.shouldThrottleDuplicateHeartbeat(
                previous = prev,
                deviceId = "dev_abc",
                online = true,
                signedIn = true,
                appVersion = "1.2.0",
                notificationsEnabled = true,
                nowMs = t0 + 3_000L
            )
        )

        // Identical online heartbeat after 15s is allowed
        assertFalse(
            com.example.data.repository.AppAnalyticsRepository.shouldThrottleDuplicateHeartbeat(
                previous = prev,
                deviceId = "dev_abc",
                online = true,
                signedIn = true,
                appVersion = "1.2.0",
                notificationsEnabled = true,
                nowMs = t0 + 20_000L
            )
        )

        // Offline transition (online=false) ALWAYS flushes immediately even 100ms later
        assertFalse(
            com.example.data.repository.AppAnalyticsRepository.shouldThrottleDuplicateHeartbeat(
                previous = prev,
                deviceId = "dev_abc",
                online = false,
                signedIn = true,
                appVersion = "1.2.0",
                notificationsEnabled = true,
                nowMs = t0 + 100L
            )
        )

        // Notification toggle change ALWAYS flushes immediately
        assertFalse(
            com.example.data.repository.AppAnalyticsRepository.shouldThrottleDuplicateHeartbeat(
                previous = prev,
                deviceId = "dev_abc",
                online = true,
                signedIn = true,
                appVersion = "1.2.0",
                notificationsEnabled = false,
                nowMs = t0 + 500L
            )
        )
    }

    @Test
    fun familyFiveTabNavigationTemplatesAndAiPhotoEditorToolsAreValid() {
        // 1. Exact 5-tab navigation: Home | Explore | Create | Library | Profile
        assertEquals(
            listOf(StudioTab.HOME, StudioTab.EXPLORE, StudioTab.CREATE, StudioTab.LIBRARY, StudioTab.PROFILE),
            StudioTab.entries
        )
        assertEquals(StudioTab.HOME, StudioTab.fromSavedRoute("home"))
        assertEquals(StudioTab.EXPLORE, StudioTab.fromSavedRoute("explore"))
        assertEquals(StudioTab.CREATE, StudioTab.fromSavedRoute("chat"))
        assertEquals(StudioTab.CREATE, StudioTab.fromSavedRoute("image"))
        assertEquals(StudioTab.CREATE, StudioTab.fromSavedRoute("video"))
        assertEquals(StudioTab.LIBRARY, StudioTab.fromSavedRoute("vault"))
        assertEquals(StudioTab.PROFILE, StudioTab.fromSavedRoute("profile"))
        assertEquals(StudioTab.HOME, StudioTab.fromSavedRoute("unknown"))

        // 2. All 5 Create tools + fallback
        assertEquals(5, com.example.data.model.CreateToolMode.entries.size)
        assertEquals(com.example.data.model.CreateToolMode.IMAGE, com.example.data.model.CreateToolMode.fromWire("unknown"))
        assertEquals(com.example.data.model.CreateToolMode.VOICE, com.example.data.model.CreateToolMode.fromWire("voice"))
        assertEquals(com.example.data.model.CreateToolMode.PHOTO_EDITOR, com.example.data.model.CreateToolMode.fromWire("photo_editor"))

        // 3. Family templates catalog has bilingual titles and real prompts
        assertTrue(com.example.ui.screens.FamilyTemplatesCatalog.templates.size >= 8)
        com.example.ui.screens.FamilyTemplatesCatalog.templates.forEach { tpl ->
            assertTrue(tpl.titleEn.isNotBlank() && tpl.titleHi.isNotBlank())
            assertTrue(tpl.promptEn.isNotBlank() && tpl.promptHi.isNotBlank())
        }

        // 4. All 5 AI Photo Editor endpoints match FastAPI specification
        val endpoints = com.example.data.ai.AiPhotoEditorTool.entries.map { it.endpointPath }
        assertEquals(
            listOf(
                "/remove-background",
                "/replace-background",
                "/add-object",
                "/remove-object",
                "/enhance-photo"
            ),
            endpoints
        )
        assertFalse(com.example.data.ai.AiPhotoEditorTool.REMOVE_BACKGROUND.needsPromptInput)
        assertFalse(com.example.data.ai.AiPhotoEditorTool.ENHANCE_PHOTO.needsPromptInput)
        assertTrue(com.example.data.ai.AiPhotoEditorTool.REPLACE_BACKGROUND.needsPromptInput)
        assertTrue(com.example.data.ai.AiPhotoEditorTool.ADD_OBJECT.needsPromptInput)
        assertTrue(com.example.data.ai.AiPhotoEditorTool.REMOVE_OBJECT.needsPromptInput)
    }

    @Test
    fun streamingChatEndpointAndSseParsingHelpersWorkAccurately() {
        assertEquals(
            "https://my-engine.example.com/api/chat",
            MultiEngineChatService.resolveExpressChatEndpoint("https://my-engine.example.com")
        )
        assertEquals(
            "https://my-engine.example.com/api/chat",
            MultiEngineChatService.resolveExpressChatEndpoint("https://my-engine.example.com/")
        )
        assertEquals(
            "https://my-engine.example.com/api/chat",
            MultiEngineChatService.resolveExpressChatEndpoint("https://my-engine.example.com/api/chat")
        )

        assertEquals(
            "Hello \"world\"\nLine 2",
            MultiEngineChatService.parseOpenAiSseDelta(
                """data: {"choices":[{"delta":{"content":"Hello \"world\"\nLine 2"}}]}"""
            )
        )
        assertEquals(null, MultiEngineChatService.parseOpenAiSseDelta("""data: {"choices":[{"delta":{"content":null}}]}"""))
        assertEquals(null, MultiEngineChatService.parseOpenAiSseDelta("data: [DONE]"))
        assertEquals(null, MultiEngineChatService.parseOpenAiSseDelta(": keep-alive"))
        assertEquals(null, MultiEngineChatService.parseOpenAiSseDelta(""))

        val history = listOf(
            com.example.data.model.ChatMessage(role = "user", text = "Hi"),
            com.example.data.model.ChatMessage(role = "model", text = "Hello there!")
        )
        val messagesList = MultiEngineChatService.buildChatMessagesList(
            systemInstruction = "Be helpful",
            history = history,
            userPrompt = "Tell a joke"
        )
        assertEquals(4, messagesList.size)
        assertEquals("system" to "Be helpful", messagesList[0])
        assertEquals("user" to "Hi", messagesList[1])
        assertEquals("assistant" to "Hello there!", messagesList[2])
        assertEquals("user" to "Tell a joke", messagesList[3])
    }

    @Test
    fun appThemeSelectionAndPaletteResolutionWorkAcrossLightDarkAndSystem() {
        // Wire parsing defaults to Light mode and supports Light/Dark/System
        assertEquals(AppTheme.LIGHT, AppTheme.fromWire(null))
        assertEquals(AppTheme.LIGHT, AppTheme.fromWire("unknown"))
        assertEquals(AppTheme.LIGHT, AppTheme.fromWire("light"))
        assertEquals(AppTheme.DARK, AppTheme.fromWire("DARK"))
        assertEquals(AppTheme.SYSTEM, AppTheme.fromWire("System"))

        // Storage persistence
        val store = InMemoryWorkspaceStorage()
        assertEquals(AppTheme.LIGHT, store.getAppTheme())
        store.saveAppTheme(AppTheme.DARK)
        assertEquals(AppTheme.DARK, store.getAppTheme())
        store.saveAppTheme(AppTheme.SYSTEM)
        assertEquals(AppTheme.SYSTEM, store.getAppTheme())

        // Palette resolution: Light mode always yields light palette
        val lightFromLight = com.example.ui.theme.resolveStudioPalette(
            appTheme = AppTheme.LIGHT,
            themePreset = AppThemePreset.BRIGHT_SKY_FAMILY,
            isSystemDark = true
        )
        assertTrue(lightFromLight.isLight)
        assertEquals(com.example.ui.theme.BrightSkyFamilyPalette, lightFromLight)

        val lightFromDarkPreset = com.example.ui.theme.resolveStudioPalette(
            appTheme = AppTheme.LIGHT,
            themePreset = AppThemePreset.EMERALD_AMOLED,
            isSystemDark = true
        )
        assertTrue(lightFromDarkPreset.isLight)

        // Dark mode uses MidnightSkyDarkPalette when a light preset is selected, or keeps dark preset
        val darkFromLightPreset = com.example.ui.theme.resolveStudioPalette(
            appTheme = AppTheme.DARK,
            themePreset = AppThemePreset.BRIGHT_SKY_FAMILY,
            isSystemDark = false
        )
        assertFalse(darkFromLightPreset.isLight)
        assertEquals(com.example.ui.theme.MidnightSkyDarkPalette, darkFromLightPreset)

        val darkFromDarkPreset = com.example.ui.theme.resolveStudioPalette(
            appTheme = AppTheme.DARK,
            themePreset = AppThemePreset.EMERALD_AMOLED,
            isSystemDark = false
        )
        assertFalse(darkFromDarkPreset.isLight)
        assertEquals(com.example.ui.theme.EmeraldAmoledPalette, darkFromDarkPreset)

        // System mode follows system dark state dynamically
        val systemLight = com.example.ui.theme.resolveStudioPalette(
            appTheme = AppTheme.SYSTEM,
            themePreset = AppThemePreset.BRIGHT_SKY_FAMILY,
            isSystemDark = false
        )
        assertTrue(systemLight.isLight)

        val systemDark = com.example.ui.theme.resolveStudioPalette(
            appTheme = AppTheme.SYSTEM,
            themePreset = AppThemePreset.BRIGHT_SKY_FAMILY,
            isSystemDark = true
        )
        assertFalse(systemDark.isLight)
        assertEquals(com.example.ui.theme.MidnightSkyDarkPalette, systemDark)
    }

    @Test
    fun aiOrchestratorEnforcesConcurrencyRetriesAndLoadingState() = kotlinx.coroutines.runBlocking {
        // 1. Missing provider returns clean failure
        val emptyOrchestrator = com.example.ai.AIOrchestrator(providers = emptyMap())
        val missingRes = emptyOrchestrator.generate(
            com.example.ai.AIRequest(com.example.ai.AIType.CHAT, "hello")
        )
        assertFalse(missingRes.success)
        assertEquals("Provider not configured", missingRes.error)
        assertFalse(emptyOrchestrator.loading.value)

        // 2. Transient failure retries up to 2 times and succeeds on 3rd attempt
        var callCount = 0
        val retryOrchestrator = com.example.ai.AIOrchestrator(
            providers = mapOf(
                com.example.ai.AIType.CHAT to object : com.example.ai.AIProvider {
                    override suspend fun generate(request: com.example.ai.AIRequest): com.example.ai.AIResult {
                        callCount++
                        return if (callCount < 3) {
                            com.example.ai.AIResult(success = false, error = "Temporary failure #$callCount")
                        } else {
                            com.example.ai.AIResult(success = true, output = "Recovered: ${request.prompt}")
                        }
                    }
                }
            ),
            maxConcurrentRequests = 2,
            maxRetries = 2,
            retryBaseDelayMs = 10L
        )
        val retryRes = retryOrchestrator.generate(
            com.example.ai.AIRequest(com.example.ai.AIType.CHAT, "Explain gravity")
        )
        assertTrue(retryRes.success)
        assertEquals("Recovered: Explain gravity", retryRes.output)
        assertEquals(3, retryRes.attemptsUsed)
        assertFalse(retryOrchestrator.loading.value)

        // 3. Semaphore(2) strictly bounds concurrent executions & keeps loading accurate
        val inFlight = java.util.concurrent.atomic.AtomicInteger(0)
        val peakInFlight = java.util.concurrent.atomic.AtomicInteger(0)
        val concurrentOrchestrator = com.example.ai.AIOrchestrator(
            providers = mapOf(
                com.example.ai.AIType.IMAGE to object : com.example.ai.AIProvider {
                    override suspend fun generate(request: com.example.ai.AIRequest): com.example.ai.AIResult {
                        val now = inFlight.incrementAndGet()
                        peakInFlight.updateAndGet { prev -> maxOf(prev, now) }
                        kotlinx.coroutines.delay(40L)
                        inFlight.decrementAndGet()
                        return com.example.ai.AIResult(success = true, output = "img_${request.prompt}")
                    }
                }
            ),
            maxConcurrentRequests = 2,
            maxRetries = 1,
            retryBaseDelayMs = 5L
        )

        val results = kotlinx.coroutines.coroutineScope {
            (1..5).map { idx ->
                async(kotlinx.coroutines.Dispatchers.Default) {
                    concurrentOrchestrator.generate(
                        com.example.ai.AIRequest(com.example.ai.AIType.IMAGE, "$idx")
                    )
                }
            }.map { it.await() }
        }
        assertTrue(results.all { it.success })
        assertTrue("Expected max concurrency <= 2 but observed ${peakInFlight.get()}", peakInFlight.get() <= 2)
        assertFalse(concurrentOrchestrator.loading.value)
        assertEquals(0, concurrentOrchestrator.activeJobCount.value)
        concurrentOrchestrator.shutdown()
    }

    @Test
    fun aiOrchestratorIsolatesModuleStatesFailsOverAndDeduplicates() = kotlinx.coroutines.runBlocking {
        // 1. Primary provider fails -> circuit breaker & fallback provider transparently recover
        var primaryCalls = 0
        var fallbackCalls = 0
        val primaryFailing = object : com.example.ai.AIProvider {
            override val providerName: String = "PrimaryDown"
            override suspend fun generate(request: com.example.ai.AIRequest): com.example.ai.AIResult {
                primaryCalls++
                return com.example.ai.AIResult(success = false, error = "Upstream 503")
            }
        }
        val fallbackHealthy = object : com.example.ai.AIProvider {
            override val providerName: String = "FallbackHealthy"
            override suspend fun generate(request: com.example.ai.AIRequest): com.example.ai.AIResult {
                fallbackCalls++
                return com.example.ai.AIResult(success = true, output = "ok:${request.prompt}")
            }
        }
        val orchestrator = com.example.ai.AIOrchestrator(
            providers = mapOf(com.example.ai.AIType.CHAT to primaryFailing),
            fallbackProviders = mapOf(com.example.ai.AIType.CHAT to listOf(fallbackHealthy)),
            maxConcurrentRequests = 2,
            maxRetries = 1,
            retryBaseDelayMs = 5L,
            dedupWindowMs = 800L
        )

        val first = orchestrator.generate(com.example.ai.AIRequest(com.example.ai.AIType.CHAT, "hello world"))
        assertTrue(first.success)
        assertEquals("FallbackHealthy", first.providerUsed)
        assertEquals("ok:hello world", first.output)
        assertEquals(1, fallbackCalls)
        assertTrue(primaryCalls >= 2)

        // 2. Rapid duplicate request is safely skipped without hammering providers
        val duplicate = orchestrator.generate(com.example.ai.AIRequest(com.example.ai.AIType.CHAT, "hello world"))
        assertFalse(duplicate.success)
        assertEquals(0, duplicate.attemptsUsed)
        assertEquals(1, fallbackCalls)

        // 3. Per-module telemetry isolates CHAT from IMAGE
        val chatState = orchestrator.moduleStates.value[com.example.ai.AIType.CHAT]!!
        val imageState = orchestrator.moduleStates.value[com.example.ai.AIType.IMAGE]!!
        assertFalse(chatState.isLoading)
        assertEquals(1, chatState.totalRequests)
        assertEquals(0, imageState.totalRequests)
        orchestrator.shutdown()
    }

    @Test
    fun voiceCommandRouterRoutesMultilingualCommandsAndGatesSensitiveActions() {
        // 1. Hinglish image generation with wake phrase
        val imgCmd = com.example.ai.VoiceCommandRouter.route("AI Studio, meri photo generate karo.")
        assertEquals(AppLanguage.HINDI, imgCmd.detectedLanguage)
        assertTrue(imgCmd.action is com.example.ai.VoiceCommandAction.GenerateImage)

        // 2. Hinglish cartoon video generation
        val vidCmd = com.example.ai.VoiceCommandRouter.route("Ek cartoon video banao.")
        assertEquals(AppLanguage.HINDI, vidCmd.detectedLanguage)
        assertTrue(vidCmd.action is com.example.ai.VoiceCommandAction.GenerateVideo)
        assertTrue((vidCmd.action as com.example.ai.VoiceCommandAction.GenerateVideo).prompt.contains("cartoon", ignoreCase = true))

        // 3. Theme switching (Dark / Light / System)
        val darkCmd = com.example.ai.VoiceCommandRouter.route("Dark theme enable karo.")
        assertEquals(com.example.ai.VoiceCommandAction.ChangeTheme(AppTheme.DARK), darkCmd.action)
        val lightCmd = com.example.ai.VoiceCommandRouter.route("Switch to light mode")
        assertEquals(com.example.ai.VoiceCommandAction.ChangeTheme(AppTheme.LIGHT), lightCmd.action)
        val sysCmd = com.example.ai.VoiceCommandRouter.route("Use system theme")
        assertEquals(com.example.ai.VoiceCommandAction.ChangeTheme(AppTheme.SYSTEM), sysCmd.action)

        // 4. Chat history, Library, Updates, Photo Editor, Close Assistant
        assertEquals(
            com.example.ai.VoiceCommandAction.OpenChatHistory,
            com.example.ai.VoiceCommandRouter.route("Mera chat history dikhao.").action
        )
        assertEquals(
            com.example.ai.VoiceCommandAction.CloseAssistant,
            com.example.ai.VoiceCommandRouter.route("Voice assistant band karo.").action
        )
        assertEquals(
            com.example.ai.VoiceCommandAction.OpenSoftwareUpdates,
            com.example.ai.VoiceCommandRouter.route("Check software update").action
        )
        assertTrue(
            com.example.ai.VoiceCommandRouter.route("Remove background from my photo").action
                is com.example.ai.VoiceCommandAction.OpenPhotoEditor
        )

        // 5. Destructive / sensitive actions require explicit confirmation
        val signOutCmd = com.example.ai.VoiceCommandRouter.route("Sign out of my account")
        assertTrue(signOutCmd.action is com.example.ai.VoiceCommandAction.ConfirmSensitiveAction)
        assertEquals(
            com.example.ai.SensitiveVoiceAction.SIGN_OUT,
            (signOutCmd.action as com.example.ai.VoiceCommandAction.ConfirmSensitiveAction).actionType
        )

        // 6. General question routes to AI conversation in detected language
        val generalCmd = com.example.ai.VoiceCommandRouter.route("Why is the sky blue?")
        assertEquals(AppLanguage.ENGLISH, generalCmd.detectedLanguage)
        assertTrue(generalCmd.action is com.example.ai.VoiceCommandAction.ConverseWithAi)

        // 7. Instant 0ms auto-generated replies always carry Suyog AI Studio branding
        val helloCmd = com.example.ai.VoiceCommandRouter.route("Namaste")
        assertTrue(helloCmd.action is com.example.ai.VoiceCommandAction.InstantReply)
        assertTrue(helloCmd.spokenFeedbackHi.contains("Suyog AI Studio"))
        assertTrue(helloCmd.spokenFeedbackEn.contains("Suyog AI Studio"))

        val whoCmd = com.example.ai.VoiceCommandRouter.route("Tumhara naam kya hai?")
        assertTrue(whoCmd.action is com.example.ai.VoiceCommandAction.InstantReply)
        assertTrue(whoCmd.spokenFeedbackHi.contains("Suyog AI Studio"))

        assertTrue(darkCmd.spokenFeedbackEn.contains("Suyog AI Studio"))
        assertTrue(darkCmd.spokenFeedbackHi.contains("Suyog AI Studio"))
    }

    @Test
    fun displayRefreshRateManagerSupports40To244HzAndRespectsBatterySaver() {
        val modes = listOf(
            com.example.core.DisplayModeCandidate(1, 1080, 2400, 40f),
            com.example.core.DisplayModeCandidate(2, 1080, 2400, 60f),
            com.example.core.DisplayModeCandidate(3, 1080, 2400, 90f),
            com.example.core.DisplayModeCandidate(4, 1080, 2400, 120f),
            com.example.core.DisplayModeCandidate(5, 1080, 2400, 144f),
            com.example.core.DisplayModeCandidate(6, 1080, 2400, 165f),
            com.example.core.DisplayModeCandidate(7, 1080, 2400, 240f),
            com.example.core.DisplayModeCandidate(8, 1080, 2400, 244f),
            com.example.core.DisplayModeCandidate(9, 1440, 3200, 244f)
        )

        // ULTRA_SMOOTH selects highest supported mode up to 244Hz at matching resolution
        assertEquals(
            8,
            com.example.core.DisplayRefreshRateManager.selectPreferredModeId(
                activeWidth = 1080,
                activeHeight = 2400,
                supportedModes = modes,
                smoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH,
                isBatterySaverOn = false
            )
        )
        assertEquals(
            244f,
            com.example.core.DisplayRefreshRateManager.selectPreferredRefreshRateHz(
                activeWidth = 1080,
                activeHeight = 2400,
                supportedModes = modes,
                smoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH,
                isBatterySaverOn = false
            ),
            0.01f
        )

        // BALANCED caps at 90Hz for battery efficiency
        assertEquals(
            3,
            com.example.core.DisplayRefreshRateManager.selectPreferredModeId(
                activeWidth = 1080,
                activeHeight = 2400,
                supportedModes = modes,
                smoothnessMode = AppSmoothnessMode.BALANCED,
                isBatterySaverOn = false
            )
        )

        // Battery Saver or Reduced Motion always defers to OS default (0 / 0f)
        assertEquals(
            0,
            com.example.core.DisplayRefreshRateManager.selectPreferredModeId(
                activeWidth = 1080,
                activeHeight = 2400,
                supportedModes = modes,
                smoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH,
                isBatterySaverOn = true
            )
        )
        assertEquals(
            0f,
            com.example.core.DisplayRefreshRateManager.selectPreferredRefreshRateHz(
                activeWidth = 1080,
                activeHeight = 2400,
                supportedModes = modes,
                smoothnessMode = AppSmoothnessMode.REDUCED_MOTION,
                isBatterySaverOn = false
            ),
            0.01f
        )
    }

    @Test
    fun updateChecksumVerifierCircuitBreakerAndEmailValidatorWorkSafely() {
        // 1. SHA-256 verification & manifest validation
        val sampleBytes = "suyog-ai-studio-release-payload".toByteArray(Charsets.UTF_8)
        val digest = com.example.update.UpdateChecksumVerifier.computeSha256Hex(sampleBytes)
        assertEquals(64, digest.length)
        assertTrue(com.example.update.UpdateChecksumVerifier.verifySha256(digest, digest.uppercase()))
        assertFalse(com.example.update.UpdateChecksumVerifier.verifySha256(digest, "0".repeat(64)))
        assertFalse(com.example.update.UpdateChecksumVerifier.verifySha256("short", digest))

        val validManifest = com.example.update.ApkReleaseManifest(
            packageName = "com.aistudio.suyogaistudio.kvnqrx",
            versionName = "2.0.0",
            versionCode = 12,
            minSdk = 24,
            sha256Hex = digest,
            downloadUrl = "https://updates.example.com/suyog-2.0.0.apk"
        )
        assertEquals(
            com.example.update.ManifestValidationResult.Valid,
            com.example.update.UpdateChecksumVerifier.validateManifest(
                manifest = validManifest,
                expectedPackageName = "com.aistudio.suyogaistudio.kvnqrx",
                installedVersionCode = 10,
                deviceSdkInt = 34
            )
        )
        assertTrue(
            com.example.update.UpdateChecksumVerifier.validateManifest(
                manifest = validManifest.copy(downloadUrl = "http://insecure.example.com/app.apk"),
                expectedPackageName = "com.aistudio.suyogaistudio.kvnqrx",
                installedVersionCode = 10,
                deviceSdkInt = 34
            ) is com.example.update.ManifestValidationResult.Invalid
        )
        assertTrue(
            com.example.update.UpdateChecksumVerifier.validateManifest(
                manifest = validManifest.copy(minSdk = 35),
                expectedPackageName = "com.aistudio.suyogaistudio.kvnqrx",
                installedVersionCode = 10,
                deviceSdkInt = 34
            ) is com.example.update.ManifestValidationResult.Invalid
        )

        // 2. ServiceCircuitBreaker CLOSED -> OPEN -> HALF_OPEN -> CLOSED
        var fakeTime = 1_000L
        val breaker = com.example.core.ServiceCircuitBreaker(
            failureThreshold = 2,
            resetTimeoutMs = 5_000L,
            clockMs = { fakeTime }
        )
        assertEquals(com.example.core.CircuitBreakerState.CLOSED, breaker.currentState())
        assertTrue(breaker.allowRequest())
        breaker.recordFailure()
        assertEquals(com.example.core.CircuitBreakerState.CLOSED, breaker.currentState())
        breaker.recordFailure()
        assertEquals(com.example.core.CircuitBreakerState.OPEN, breaker.currentState())
        assertFalse(breaker.allowRequest())
        fakeTime += 5_500L
        assertEquals(com.example.core.CircuitBreakerState.HALF_OPEN, breaker.currentState())
        assertTrue(breaker.allowRequest())
        breaker.recordSuccess()
        assertEquals(com.example.core.CircuitBreakerState.CLOSED, breaker.currentState())

        // 3. Email validator rejects malformed inputs
        assertTrue(com.example.auth.EmailPasswordAuthHelper.isValidEmail("user@example.com"))
        assertFalse(com.example.auth.EmailPasswordAuthHelper.isValidEmail("not-an-email"))
        assertFalse(com.example.auth.EmailPasswordAuthHelper.isValidEmail("bad email@example.com"))
    }

    @Test
    fun streamingSpeechBufferAndGoogleVoiceScoringWorkInstantly() {
        // 1. Talk-while-thinking sentence extraction works across English & Hindi (।) and skips decimals like 3.5
        val buffer = com.example.ai.StreamingSpeechBuffer()
        assertEquals(emptyList<String>(), buffer.push("Hello from Suyog"))
        val firstChunk = buffer.push("Hello from Suyog AI Studio! Android 3.5 is fast.")
        assertEquals(listOf("Hello from Suyog AI Studio!", "Android 3.5 is fast."), firstChunk)
        assertEquals(emptyList<String>(), buffer.push("Hello from Suyog AI Studio! Android 3.5 is fast. More coming"))
        assertEquals("More coming", buffer.flush("Hello from Suyog AI Studio! Android 3.5 is fast. More coming"))

        buffer.reset()
        val hiChunk = buffer.push("नमस्ते! सुयोग एआई स्टूडियो में आपका स्वागत है। ")
        assertEquals(listOf("नमस्ते!", "सुयोग एआई स्टूडियो में आपका स्वागत है।"), hiChunk)

        // 2. Google Neural/HD local voice ranking matches selected StudioVoiceProfile
        val neuralMaleScore = com.example.ai.StudioVoiceSelector.scoreVoice(
            name = "en-in-x-end-local-neural",
            country = "IN",
            targetCountry = "IN",
            quality = 500,
            isNetworkRequired = false,
            profile = com.example.ai.StudioVoiceProfile.ORION_GOOGLE_MALE
        )
        val femaleScoreForMaleProfile = com.example.ai.StudioVoiceSelector.scoreVoice(
            name = "en-us-x-sfb-network",
            country = "US",
            targetCountry = "IN",
            quality = 300,
            isNetworkRequired = true,
            profile = com.example.ai.StudioVoiceProfile.ORION_GOOGLE_MALE
        )
        assertTrue(neuralMaleScore > femaleScoreForMaleProfile)

        val neuralFemaleScore = com.example.ai.StudioVoiceSelector.scoreVoice(
            name = "hi-in-x-hia-local-neural",
            country = "IN",
            targetCountry = "IN",
            quality = 500,
            isNetworkRequired = false,
            profile = com.example.ai.StudioVoiceProfile.ARIA_GOOGLE_FEMALE
        )
        val maleScoreForFemaleProfile = com.example.ai.StudioVoiceSelector.scoreVoice(
            name = "hi-in-x-hie-network",
            country = "IN",
            targetCountry = "IN",
            quality = 300,
            isNetworkRequired = true,
            profile = com.example.ai.StudioVoiceProfile.ARIA_GOOGLE_FEMALE
        )
        assertTrue(neuralFemaleScore > maleScoreForFemaleProfile)
    }

    @Test
    fun googleImageReferenceResearcherExtractsSubjectsAndGroundsPrompts() {
        // 1. Subject extraction handles Hinglish, English, proper nouns, and skips generic abstract prompts
        assertEquals(
            "Virat Kohli",
            com.example.data.research.GoogleImageReferenceResearcher.extractPrimarySubjectQuery(
                "Virat Kohli stadium me batting 4K ultra realistic photo banao"
            )
        )
        assertEquals(
            "Chhatrapati Shivaji Maharaj",
            com.example.data.research.GoogleImageReferenceResearcher.extractPrimarySubjectQuery(
                "Chhatrapati Shivaji Maharaj horse par sword ke sath portrait banao"
            )
        )
        assertEquals(
            "Taj Mahal",
            com.example.data.research.GoogleImageReferenceResearcher.extractPrimarySubjectQuery(
                "Create an image of Taj Mahal at sunset cinematic 8k"
            )
        )
        assertEquals(
            "virat kohli",
            com.example.data.research.GoogleImageReferenceResearcher.extractPrimarySubjectQuery(
                "virat kohli ki photo banao"
            )
        )
        assertEquals(
            "",
            com.example.data.research.GoogleImageReferenceResearcher.extractPrimarySubjectQuery(
                "abstract wallpaper 4k"
            )
        )

        // 2. Summary sanitizer strips URLs, citations, and date parentheticals
        val cleanSummary = com.example.data.research.GoogleImageReferenceResearcher.summarizeReferenceForVisualPrompt(
            canonicalTitle = "Virat Kohli",
            shortIdentity = "Indian international cricketer",
            rawSummary = "Virat Kohli (born 5 November 1988) is an Indian international cricketer[1] who captained India. More at https://example.com"
        )
        assertTrue(cleanSummary.contains("Virat Kohli"))
        assertTrue(cleanSummary.contains("Indian international cricketer"))
        assertFalse(cleanSummary.contains("https://"))
        assertFalse(cleanSummary.contains("[1]"))

        // 3. Relevance guard accepts matching subject and rejects unrelated article
        assertTrue(
            com.example.data.research.GoogleImageReferenceResearcher.isRelevantSubjectMatch(
                query = "Virat Kohli",
                title = "Virat Kohli",
                summary = "Indian international cricketer"
            )
        )
        assertFalse(
            com.example.data.research.GoogleImageReferenceResearcher.isRelevantSubjectMatch(
                query = "Virat Kohli",
                title = "Eiffel Tower",
                summary = "Wrought-iron lattice tower in Paris"
            )
        )

        // 4. Prompt grounding merges reference without overwriting user scene and avoids duplicate injection
        val ref = com.example.data.research.GoogleSubjectReference(
            queryUsed = "Virat Kohli",
            canonicalTitle = "Virat Kohli",
            shortIdentity = "Indian international cricketer",
            visualContextSummary = cleanSummary,
            sourceBadge = "Google Search • Wikipedia"
        )
        val grounded = com.example.data.research.GoogleImageReferenceResearcher.buildGroundedVisualPrompt(
            baseEnhancedPrompt = "Virat Kohli batting in a packed cricket stadium under floodlights",
            stylePreset = "Cinematic Photo",
            reference = ref
        )
        assertTrue(grounded.contains("packed cricket stadium under floodlights"))
        assertTrue(grounded.contains("Authentic real-world reference"))
        assertTrue(grounded.contains("Indian international cricketer"))
        assertEquals(
            grounded,
            com.example.data.research.GoogleImageReferenceResearcher.buildGroundedVisualPrompt(
                baseEnhancedPrompt = grounded,
                stylePreset = "Cinematic Photo",
                reference = ref
            )
        )

        // 5. VideoIntelligenceEngine grounds both full video concept and per-scene keyframe prompts
        val videoEngine = com.example.data.ai.intelligence.VideoIntelligenceEngine()
        val groundedVideoConcept = videoEngine.buildGroundedVideoConcept(
            baseConcept = "Virat Kohli walking out to bat in a cheering cricket stadium",
            stylePreset = "Cinematic",
            googleReference = ref
        )
        assertTrue(groundedVideoConcept.contains("cheering cricket stadium"))
        assertTrue(groundedVideoConcept.contains("Authentic real-world reference"))
        assertTrue(groundedVideoConcept.contains("Indian international cricketer"))

        val sampleScene = StoryboardScene(
            sceneNumber = 1,
            title = "Stadium Walkout",
            visualPrompt = "Wide cinematic shot of Virat Kohli entering the cricket field",
            caption = "The King enters",
            cameraMotion = CameraMotion.ZOOM_IN,
            durationSeconds = 3
        )
        val sampleBoard = VideoStoryboard(
            title = "Virat Kohli Match Day",
            styleSummary = "Cinematic",
            characterBible = "Indian cricketer in blue jersey holding bat",
            scenes = listOf(sampleScene)
        )
        val groundedScenePrompt = videoEngine.buildSceneGenerationPrompt(
            scene = sampleScene,
            storyboard = sampleBoard,
            videoPlan = null,
            stylePreset = "Cinematic",
            googleReference = ref
        )
        assertTrue(groundedScenePrompt.contains("Authentic real-world reference"))
        assertTrue(groundedScenePrompt.contains("Indian international cricketer"))
        assertTrue(groundedScenePrompt.contains("Wide cinematic shot"))
    }

    @Test
    fun billingCatalogRevenueMathAndOwnerLedgerAggregationWorkAccurately() {
        // 1. Catalog validates all 4 official Play Billing SKUs
        assertEquals(4, com.example.billing.StudioPlanCatalog.allSkus.size)
        assertTrue(com.example.billing.StudioPlanCatalog.isValidProductId("suyog_pro_monthly"))
        assertTrue(com.example.billing.StudioPlanCatalog.isValidProductId("suyog_pro_yearly"))
        assertTrue(com.example.billing.StudioPlanCatalog.isValidProductId("suyog_credits_100"))
        assertTrue(com.example.billing.StudioPlanCatalog.isValidProductId("suyog_credits_500"))
        assertFalse(com.example.billing.StudioPlanCatalog.isValidProductId("fake_data_drain_plan"))

        // 2. Transparent INR formatting & 85% Google Play net payout calculation
        assertEquals("₹0", com.example.billing.BillingRevenueMath.formatInrFromPaise(0L))
        assertEquals("₹199", com.example.billing.BillingRevenueMath.formatInrFromPaise(19_900L))
        assertEquals("₹1,499", com.example.billing.BillingRevenueMath.formatInrFromPaise(149_900L))
        assertEquals(16_915L, com.example.billing.BillingRevenueMath.calculateNetPayoutPaise(19_900L))
        assertEquals(64, com.example.billing.BillingRevenueMath.sha256Hex("play-token-sample").length)

        // 3. Owner Revenue Ledger sums verified orders and excludes REFUNDED orders
        val orders = listOf(
            com.example.data.repository.VerifiedOrderRecord(
                orderId = "GPA.1111-2222-3333-00001",
                productId = "suyog_pro_monthly",
                planType = "SUBSCRIPTION",
                amountInrPaise = 19_900L,
                creditsGranted = 250,
                buyerEmail = "user1@example.com",
                provider = "GOOGLE_PLAY",
                status = "VERIFIED",
                createdAtMs = 1_700_000_000_000L
            ),
            com.example.data.repository.VerifiedOrderRecord(
                orderId = "GPA.1111-2222-3333-00002",
                productId = "suyog_credits_100",
                planType = "CREDIT_PACK",
                amountInrPaise = 9_900L,
                creditsGranted = 100,
                buyerEmail = "user2@example.com",
                provider = "GOOGLE_PLAY",
                status = "VERIFIED",
                createdAtMs = 1_700_000_050_000L
            ),
            com.example.data.repository.VerifiedOrderRecord(
                orderId = "GPA.1111-2222-3333-00003",
                productId = "suyog_credits_500",
                planType = "CREDIT_PACK",
                amountInrPaise = 39_900L,
                creditsGranted = 500,
                buyerEmail = "user3@example.com",
                provider = "GOOGLE_PLAY",
                status = "REFUNDED",
                createdAtMs = 1_700_000_100_000L
            )
        )
        val summary = com.example.data.repository.MonetizationRepository.aggregateRevenueSummary(orders)
        assertEquals(29_800L, summary.grossRevenueInrPaise)
        assertEquals(25_330L, summary.estimatedNetPayoutInrPaise)
        assertEquals(2, summary.verifiedOrderCount)
        assertEquals(1, summary.proSubscriberOrderCount)
        assertEquals(1, summary.creditPackOrderCount)
        assertEquals(1, summary.refundedOrderCount)
    }

    @Test
    fun appShareLinkMessageIncludesExactSharedAppUrl() {
        val expectedUrl = "https://ais-pre-4wvjr2okc4ysmbts7ljb2r-203530144698.asia-northeast1.run.app"
        assertEquals(expectedUrl, com.example.media.StudioMediaExporter.APP_SHARE_URL)
        val enMsg = com.example.media.StudioMediaExporter.buildAppShareMessage(isHindi = false)
        val hiMsg = com.example.media.StudioMediaExporter.buildAppShareMessage(isHindi = true)
        assertTrue(enMsg.contains(expectedUrl))
        assertTrue(enMsg.contains("Suyog AI Studio"))
        assertTrue(hiMsg.contains(expectedUrl))
        assertTrue(hiMsg.contains("Suyog AI Studio"))
    }
}



