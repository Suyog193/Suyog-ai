package com.example

import com.example.data.ai.GeminiAiService
import com.example.data.ai.MultiEngineChatService
import com.example.data.ai.ThirdPartyMediaAiService
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaStatus
import com.example.data.local.WorkspaceStateStorage
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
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
import com.example.ui.i18n.StudioStrings
import com.example.update.CentralSoftwareUpdateConfig
import com.example.update.DeploymentStatus
import com.example.update.SemVerComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioModelsAndParserTest {

    private class InMemoryWorkspaceStorage : WorkspaceStateStorage {
        private var tab: StudioTab = StudioTab.CHAT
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
        private var appliedThemePreset: AppThemePreset = AppThemePreset.EMERALD_AMOLED
        private var appliedReleaseBundle: AppliedReleaseBundle = AppliedReleaseBundle()
        private var lastNotifiedUpdateVersionCode: Int = 0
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
        override fun hasRegisteredDeviceInstall(): Boolean = registeredDeviceInstall
        override fun markDeviceInstallRegistered() {
            registeredDeviceInstall = true
        }
        override fun getOrCreateDeviceInstallId(): String = deviceInstallId
    }

    @Test
    fun workspaceStateStorage_persistsLastTabSessionDraftsAndLanguage() {
        val store = InMemoryWorkspaceStorage()
        store.saveLastTab(StudioTab.VIDEO)
        store.saveLastWorkspaceMode(ChatWorkspaceMode.PROMPT_LAB)
        store.saveLastSessionId("session_42")
        store.saveChatDraft("Draft chat idea")
        store.saveImagePromptDraft("Neon horizon 35mm")
        store.saveVideoConceptDraft("Cyberpunk teaser trailer")
        store.saveAppLanguage(AppLanguage.HINDI)
        store.setAutoConfirmGenerationEnabled(true)
        store.saveSignedInAccount("creator@example.com", "Suyog Creator")

        assertEquals(StudioTab.VIDEO, store.getLastTab())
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
        assertTrue(enMsg.contains("Blaze"))
        assertTrue(hiMsg.contains("Blaze"))
    }

    @Test
    fun guestQuotaStatus_remainsUnlimitedAcrossChatPhotoAndVideo() {
        val fresh = GuestQuotaStatus()
        assertTrue(fresh.isUnlimited)
        assertFalse(fresh.isLimitReached)
        assertEquals(null, fresh.reachedLimitFeature)

        val heavyUsage = GuestQuotaStatus(chatUses = 250, photoUses = 180, videoUses = 95)
        assertTrue(heavyUsage.isUnlimited)
        assertFalse(heavyUsage.isLimitReached)
        assertEquals(null, heavyUsage.reachedLimitFeature)
        assertEquals(Int.MAX_VALUE, heavyUsage.chatRemaining)
        assertEquals(Int.MAX_VALUE, heavyUsage.photoRemaining)
        assertEquals(Int.MAX_VALUE, heavyUsage.videoRemaining)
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

        assertEquals(ThirdPartyImageEngine.AUTO_UNLIMITED, ThirdPartyImageEngine.fromWire("unknown"))
        assertEquals(ThirdPartyImageEngine.POLLINATIONS_FLUX, ThirdPartyImageEngine.fromWire("pollinations_flux"))
        assertEquals(ThirdPartyImageEngine.POLLINATIONS_TURBO, ThirdPartyImageEngine.fromWire("pollinations_turbo"))
        assertEquals(ThirdPartyImageEngine.AI_HORDE_SDXL, ThirdPartyImageEngine.fromWire("ai_horde_sdxl"))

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
        assertTrue(storyboard.styleSummary.contains("Unlimited 3P"))

        val timeoutMsg = ThirdPartyMediaAiService.formatThirdPartyMediaError(
            RuntimeException("Socket timeout"),
            AppLanguage.ENGLISH
        )
        assertTrue(timeoutMsg.contains("timed out"))
    }

    @Test
    fun otaReleaseBundle_andLiveWebSearchHelpers_behavePredictably() {
        assertEquals(AppThemePreset.EMERALD_AMOLED, AppThemePreset.fromWire("unknown"))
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
}
