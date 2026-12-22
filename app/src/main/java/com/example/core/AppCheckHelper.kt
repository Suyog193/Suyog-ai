package com.example.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.example.BuildConfig
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and AI Studio runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

// Dedicated metadata store so we only use DebugAppCheckProviderFactory when an authorized
// debug token was actually injected via launch Intent (e.g., AI Studio emulator/CI), and
// seamlessly switch to reCAPTCHA Enterprise on every real user Android device (including
// phones where the app was shared via Quick Share, WhatsApp, or direct APK install).
private const val META_PREFS = "suyog_appcheck_meta"
private const val KEY_INJECTED_DEBUG_TOKEN = "has_injected_debug_token"

/**
 * Safely verifies whether FirebaseApp is initialized (or initializes it if resources exist).
 * Prevents startup crashes in sideloaded/CI builds missing `google-services.json` resources.
 */
fun isFirebaseInitialized(context: Context): Boolean {
    return try {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            true
        } else {
            FirebaseApp.initializeApp(appContext) != null
        }
    } catch (t: Throwable) {
        Log.e(TAG, "FirebaseApp unavailable in this build configuration.", t)
        false
    }
}

/**
 * Returns `Firebase.auth` if Firebase is initialized, or `null` instead of throwing
 * `IllegalStateException: Default FirebaseApp is not initialized`.
 */
fun safeFirebaseAuthOrNull(context: Context): FirebaseAuth? {
    if (!isFirebaseInitialized(context)) return null
    return try {
        Firebase.auth
    } catch (t: Throwable) {
        Log.e(TAG, "FirebaseAuth unavailable.", t)
        null
    }
}

/**
 * Returns the named `FirebaseFirestore` instance if Firebase is initialized, or `null`
 * instead of crashing during repository construction on startup.
 */
fun safeFirestoreOrNull(context: Context, databaseId: String): FirebaseFirestore? {
    if (!isFirebaseInitialized(context)) return null
    val safeId = databaseId.trim()
    if (safeId.isEmpty()) return null
    return try {
        FirebaseFirestore.getInstance(safeId)
    } catch (t: Throwable) {
        Log.e(TAG, "FirebaseFirestore unavailable for databaseId=$safeId.", t)
        null
    }
}

/**
 * Configures Firebase App Check for universal multi-device operation:
 * 1) If launched with an injected `FIREBASE_APPCHECK_DEBUG_TOKEN` (AI Studio emulator/CI),
 *    persists the debug secret synchronously with `.commit()` and uses `DebugAppCheckProviderFactory`.
 * 2) On ALL real Android phones (Samsung, Xiaomi, Vivo, Oppo, OnePlus, Pixel, etc.) where no
 *    debug token was injected — including both Debug APKs shared via Quick Share/WhatsApp and
 *    Release builds — installs `RecaptchaAppCheckProviderFactory` with the provisioned
 *    `recaptcha_site_key` so AI features work on every user's device.
 */
@SuppressLint("ApplySharedPref")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (!isFirebaseInitialized(context)) {
            Log.e(TAG, "Skipping App Check setup because FirebaseApp is not initialized.")
            return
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
                debugStore.edit(commit = true) {
                    putString(DEBUG_SECRET_KEY, injectedToken)
                }
                metaPrefs.edit(commit = true) {
                    putBoolean(KEY_INJECTED_DEBUG_TOKEN, true)
                }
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
        // Direct R.string reference ensures R8 resource shrinking preserves recaptcha_site_key.
        val siteKey = runCatching { context.getString(R.string.recaptcha_site_key).trim() }.getOrDefault("")
        if (siteKey.isNotBlank()) {
            appCheck.installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for universal multi-device access.")
            return
        } else {
            Log.e(TAG, "recaptcha_site_key resource string is blank or missing.")
        }

        // Fallback only if site key resource is completely absent in a debug build.
        if (BuildConfig.DEBUG) {
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.w(TAG, "Falling back to DebugAppCheckProviderFactory (recaptcha_site_key missing).")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "Failed to initialize Firebase App Check", t)
    }
}
