package com.example.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and AI Studio runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

// Dedicated metadata store so we only use DebugAppCheckProviderFactory when an authorized
// debug token was actually injected via launch Intent (e.g., AI Studio emulator/CI), and
// seamlessly switch to reCAPTCHA Enterprise on every real user Android device (including
// phones where the app was shared via Quick Share, WhatsApp, or direct APK install).
private const val META_PREFS = "suyog_appcheck_meta"
private const val KEY_INJECTED_DEBUG_TOKEN = "has_injected_debug_token"

/**
 * Configures Firebase App Check for universal multi-device operation:
 * 1) If launched with an injected `FIREBASE_APPCHECK_DEBUG_TOKEN` (AI Studio emulator/CI),
 *    persists the debug secret synchronously with `.commit()` and uses `DebugAppCheckProviderFactory`.
 * 2) On ALL real Android phones (Samsung, Xiaomi, Vivo, Oppo, OnePlus, Pixel, etc.) where no
 *    debug token was injected — including both Debug APKs shared via Quick Share/WhatsApp and
 *    Release builds — installs `RecaptchaAppCheckProviderFactory` with the provisioned
 *    `recaptcha_site_key` so Gemini AI Chat, Photo, and Video work on every user's device.
 */
@SuppressLint("ApplySharedPref")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val appCheck = FirebaseAppCheck.getInstance()
        val metaPrefs = context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugStore = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )

        if (BuildConfig.DEBUG) {
            val injectedToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            if (!injectedToken.isNullOrEmpty()) {
                // CRITICAL: MUST use synchronous commit() before installing DebugAppCheckProviderFactory.
                debugStore.edit()
                    .putString(DEBUG_SECRET_KEY, injectedToken)
                    .commit()
                metaPrefs.edit()
                    .putBoolean(KEY_INJECTED_DEBUG_TOKEN, true)
                    .commit()
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "App Check configured with injected debug token.")
                return
            }

            // If this exact emulator/device previously received an injected debug token, keep using it.
            val hasVerifiedInjectedToken = metaPrefs.getBoolean(KEY_INJECTED_DEBUG_TOKEN, false) &&
                !debugStore.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
            if (hasVerifiedInjectedToken) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "App Check configured with cached injected debug token.")
                return
            }
        }

        // Universal multi-device path (all real Android phones + release builds):
        // Safely look up recaptcha_site_key via getIdentifier to prevent Resources.NotFoundException.
        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        if (resId != 0) {
            val siteKey = context.getString(resId).trim()
            if (siteKey.isNotBlank()) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for universal multi-device access.")
                return
            } else {
                Log.e(TAG, "recaptcha_site_key resource string is blank.")
            }
        } else {
            Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        }

        // Fallback only if site key resource is completely absent in a debug build.
        if (BuildConfig.DEBUG) {
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.w(TAG, "Falling back to DebugAppCheckProviderFactory (recaptcha_site_key missing).")
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
