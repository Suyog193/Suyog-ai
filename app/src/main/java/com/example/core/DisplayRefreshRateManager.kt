package com.example.core

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.activity.ComponentActivity
import com.example.data.model.AppSmoothnessMode

data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRateHz: Float
)

/**
 * Adaptive 40Hz–244Hz display refresh rate manager.
 *
 * - Inspects actual hardware-supported display modes at the active physical resolution.
 * - Supports 40Hz, 60Hz, 90Hz, 120Hz, 144Hz, 165Hz, 240Hz, and 244Hz displays without ever forcing unsupported modes.
 * - Automatically respects Android Battery Saver (`PowerManager.isPowerSaveMode`) and system defaults.
 */
object DisplayRefreshRateManager {

    const val MIN_SUPPORTED_HZ = 40f
    const val MAX_SUPPORTED_HZ = 244f
    const val BALANCED_TARGET_MAX_HZ = 90f

    fun isBatterySaverEnabled(context: Context): Boolean {
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isPowerSaveMode == true
        }.getOrDefault(false)
    }

    /**
     * Pure selection function so 40/60/90/120/144/165/240/244Hz + Battery Saver behavior is unit-testable.
     * Returns preferred `DisplayModeCandidate` or `null` to defer to the system default display mode.
     */
    fun selectPreferredMode(
        activeWidth: Int,
        activeHeight: Int,
        supportedModes: List<DisplayModeCandidate>,
        smoothnessMode: AppSmoothnessMode,
        isBatterySaverOn: Boolean
    ): DisplayModeCandidate? {
        if (isBatterySaverOn || smoothnessMode == AppSmoothnessMode.REDUCED_MOTION) {
            return null
        }
        val compatible = supportedModes.filter {
            it.physicalWidth == activeWidth &&
                it.physicalHeight == activeHeight &&
                it.refreshRateHz in MIN_SUPPORTED_HZ..MAX_SUPPORTED_HZ
        }
        if (compatible.isEmpty()) return null

        return when (smoothnessMode) {
            AppSmoothnessMode.ULTRA_SMOOTH -> {
                compatible.maxByOrNull { it.refreshRateHz }
            }

            AppSmoothnessMode.BALANCED -> {
                val upTo90 = compatible.filter { it.refreshRateHz <= BALANCED_TARGET_MAX_HZ }
                upTo90.maxByOrNull { it.refreshRateHz } ?: compatible.minByOrNull { it.refreshRateHz }
            }

            AppSmoothnessMode.REDUCED_MOTION -> null
        }
    }

    /**
     * Returns preferred `modeId` or `0` to defer to the system default display mode.
     */
    fun selectPreferredModeId(
        activeWidth: Int,
        activeHeight: Int,
        supportedModes: List<DisplayModeCandidate>,
        smoothnessMode: AppSmoothnessMode,
        isBatterySaverOn: Boolean
    ): Int = selectPreferredMode(
        activeWidth = activeWidth,
        activeHeight = activeHeight,
        supportedModes = supportedModes,
        smoothnessMode = smoothnessMode,
        isBatterySaverOn = isBatterySaverOn
    )?.modeId ?: 0

    /**
     * Returns preferred refresh rate in Hz (up to 244Hz) or `0f` to defer to system default.
     */
    fun selectPreferredRefreshRateHz(
        activeWidth: Int,
        activeHeight: Int,
        supportedModes: List<DisplayModeCandidate>,
        smoothnessMode: AppSmoothnessMode,
        isBatterySaverOn: Boolean
    ): Float = selectPreferredMode(
        activeWidth = activeWidth,
        activeHeight = activeHeight,
        supportedModes = supportedModes,
        smoothnessMode = smoothnessMode,
        isBatterySaverOn = isBatterySaverOn
    )?.refreshRateHz ?: 0f

    fun applyPreferredRefreshRate(activity: ComponentActivity, mode: AppSmoothnessMode) {
        try {
            val window = activity.window ?: return
            val params = window.attributes
            val batterySaver = isBatterySaverEnabled(activity)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val display = activity.display ?: return
                val active = display.mode
                val candidates = display.supportedModes.map {
                    DisplayModeCandidate(
                        modeId = it.modeId,
                        physicalWidth = it.physicalWidth,
                        physicalHeight = it.physicalHeight,
                        refreshRateHz = it.refreshRate
                    )
                }
                val selected = selectPreferredMode(
                    activeWidth = active.physicalWidth,
                    activeHeight = active.physicalHeight,
                    supportedModes = candidates,
                    smoothnessMode = mode,
                    isBatterySaverOn = batterySaver
                )
                val desiredModeId = selected?.modeId ?: 0
                val desiredHz = selected?.refreshRateHz ?: 0f

                if (params.preferredDisplayModeId != desiredModeId || params.preferredRefreshRate != desiredHz) {
                    params.preferredDisplayModeId = desiredModeId
                    params.preferredRefreshRate = desiredHz
                    window.attributes = params
                }
            } else {
                val fallbackHz = when {
                    batterySaver || mode == AppSmoothnessMode.REDUCED_MOTION -> 0f
                    mode == AppSmoothnessMode.ULTRA_SMOOTH -> MAX_SUPPORTED_HZ
                    else -> BALANCED_TARGET_MAX_HZ
                }
                if (params.preferredRefreshRate != fallbackHz) {
                    params.preferredRefreshRate = fallbackHz
                    window.attributes = params
                }
            }
        } catch (_: Exception) {
            // Non-fatal on emulators or locked vendor displays
        }
    }
}
