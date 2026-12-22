package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.core.safeFirebaseAuthOrNull
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "Auth"
private const val SILENT_AUTO_SIGN_IN_TIMEOUT_MS = 7_500L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun isWebFlowCancelled(error: Exception): Boolean {
    val code = (error as? FirebaseAuthException)?.errorCode.orEmpty()
    if (code == "ERROR_WEB_CONTEXT_CANCELED" || code == "ERROR_USER_CANCELLED") return true
    val msg = error.message.orEmpty().lowercase()
    return msg.contains("web_context_canceled") ||
        msg.contains("cancelled by the user") ||
        msg.contains("canceled by the user")
}

private suspend fun signInWithGoogleWebOAuth(
    activity: Activity,
    auth: FirebaseAuth
) {
    val provider = OAuthProvider.newBuilder("google.com")
        .addCustomParameter("prompt", "select_account")
        .build()
    val pending = auth.pendingAuthResult
    if (pending != null) {
        pending.await()
    } else {
        auth.startActivityForSignInWithProvider(activity, provider).await()
    }
}

private fun formatAuthError(error: Exception): String = when (error) {
    is NoCredentialException ->
        "No Google account found on this device. Add a Google account in Android Settings and tap Continue with Google again."
    is GetCredentialProviderConfigurationException ->
        "Google Play Services Credential Manager is unavailable or outdated on this device. Please update Google Play Services and retry."
    else -> error.localizedMessage?.takeIf { it.isNotBlank() }
        ?: "Google Sign-In could not complete. Please check your connection and try again."
}

/**
 * Persistent automatic sign-in check on startup.
 * Stage 1: Silently restores a previously authorized Google account with auto-select enabled.
 * Stage 2: If [allowDeviceAccountFallback] is true and Stage 1 finds no pre-authorized token
 * (e.g. after reinstall or token refresh), issues a separate single-option GetGoogleIdOption
 * request with filterByAuthorizedAccounts = false + autoSelectEnabled = true so the device's
 * saved Google account reconnects seamlessly without manual password entry.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
    allowDeviceAccountFallback: Boolean = true
) {
    val auth = safeFirebaseAuthOrNull(context)
    if (auth == null) {
        onUnauthenticated()
        return
    }
    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }

    suspend fun requestGoogleIdCredential(filterByAuthorized: Boolean): Boolean {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorized)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val activity = context.findActivity() ?: context
        val response = withTimeoutOrNull(SILENT_AUTO_SIGN_IN_TIMEOUT_MS) {
            credentialManager.getCredential(activity, request)
        }
        val cred = response?.credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            auth.signInWithCredential(
                GoogleAuthProvider.getCredential(token, null)
            ).await()
            return true
        }
        return false
    }

    scope.launch {
        try {
            if (requestGoogleIdCredential(filterByAuthorized = true)) {
                onAuthSuccess()
                return@launch
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Auto sign-in Stage 1 dismissed: ${e.message}")
            onUnauthenticated()
            return@launch
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No previously authorized credential cached; trying device Google account fallback")
        } catch (e: Exception) {
            Log.d(TAG, "Auto sign-in Stage 1 skipped: ${e.javaClass.simpleName}")
            onUnauthenticated()
            return@launch
        }

        if (!allowDeviceAccountFallback) {
            onUnauthenticated()
            return@launch
        }

        try {
            if (requestGoogleIdCredential(filterByAuthorized = false)) {
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Auto sign-in Stage 2 cancelled or dismissed: ${e.message}")
            onUnauthenticated()
        } catch (e: Exception) {
            Log.d(TAG, "Auto sign-in Stage 2 skipped: ${e.javaClass.simpleName}")
            onUnauthenticated()
        }
    }
}

/**
 * Interactive "Continue with Google" flow:
 * 1) Tries Android Credential Manager (`GetSignInWithGoogleOption`).
 * 2) If Credential Manager cannot complete (e.g., SHA-1 mismatch or missing Play Services credentials
 *    in a sideloaded APK), automatically falls back to Firebase Auth OAuth web flow (`google.com`)
 *    so users can sign in cleanly on any Android device.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val auth = safeFirebaseAuthOrNull(context)
    if (auth == null) {
        onAuthError("Google Sign-In is unavailable in this build configuration. Please continue as Guest or rebuild with google-services.json.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        val activity = context.findActivity()
            ?: run {
                onAuthError("Unable to locate foreground Activity for Google Sign-In.")
                return@launch
            }
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                Log.w(TAG, "Unexpected Credential Manager credential type; using OAuth web fallback.")
                signInWithGoogleWebOAuth(activity, auth)
                onAuthSuccess()
            }
        } catch (e: GetCredentialCancellationException) {
            val rawMsg = e.message.orEmpty().lowercase()
            val isConfigOrSilentCancel = rawMsg.contains("28444") ||
                rawMsg.contains("developer console") ||
                rawMsg.contains("not set up") ||
                rawMsg.contains("misconfigured") ||
                rawMsg.contains("reauth") ||
                rawMsg.contains("cannot find") ||
                rawMsg.contains("failed") ||
                rawMsg.contains("error") ||
                rawMsg.contains("unknown")
            if (isConfigOrSilentCancel) {
                Log.w(TAG, "Credential Manager cancelled/misconfigured (${e.message}); launching Firebase Google OAuth fallback.")
                try {
                    signInWithGoogleWebOAuth(activity, auth)
                    onAuthSuccess()
                } catch (oauthErr: CancellationException) {
                    throw oauthErr
                } catch (oauthErr: Exception) {
                    if (isWebFlowCancelled(oauthErr)) {
                        onAuthCancelled()
                    } else {
                        Log.e(TAG, "Google OAuth fallback failed", oauthErr)
                        onAuthError(formatAuthError(oauthErr))
                    }
                }
            } else {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Credential Manager failed (${e.javaClass.simpleName}: ${e.message}); launching Firebase Google OAuth fallback.")
            try {
                signInWithGoogleWebOAuth(activity, auth)
                onAuthSuccess()
            } catch (oauthErr: CancellationException) {
                throw oauthErr
            } catch (oauthErr: Exception) {
                if (isWebFlowCancelled(oauthErr)) {
                    onAuthCancelled()
                } else {
                    Log.e(TAG, "Google OAuth fallback failed", oauthErr)
                    onAuthError(formatAuthError(oauthErr))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(formatAuthError(e))
        }
    }
}

/**
 * Clears cached Google credential state and launches the Google account picker so users can switch
 * cleanly between device Google accounts without signing out into an empty screen first.
 */
fun switchGoogleAccount(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAccountSwitched: () -> Unit,
    onSwitchError: (String) -> Unit
) {
    val auth = safeFirebaseAuthOrNull(context)
    if (auth == null) {
        onSwitchError("Google Sign-In is unavailable in this build configuration.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onSwitchError("Google Sign-In configuration missing.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        val activity = context.findActivity()
            ?: run {
                onSwitchError("Unable to locate foreground Activity for account switching.")
                return@launch
            }
        try {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (clearErr: Exception) {
                Log.w(TAG, "Clear credential state warning during switch: ${clearErr.message}")
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAccountSwitched()
            } else {
                signInWithGoogleWebOAuth(activity, auth)
                onAccountSwitched()
            }
        } catch (_: GetCredentialCancellationException) {
            // User dismissed the account picker; keep existing active session untouched.
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Account switch Credential Manager failed (${e.javaClass.simpleName}); using Firebase Google OAuth fallback.")
            try {
                signInWithGoogleWebOAuth(activity, auth)
                onAccountSwitched()
            } catch (oauthErr: CancellationException) {
                throw oauthErr
            } catch (oauthErr: Exception) {
                if (!isWebFlowCancelled(oauthErr)) {
                    Log.e(TAG, "Account switch OAuth fallback failed", oauthErr)
                    onSwitchError(formatAuthError(oauthErr))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Account switch failed", e)
            onSwitchError(formatAuthError(e))
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    preSignOutDelayMs: Long = 0L,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            if (preSignOutDelayMs > 0L) {
                kotlinx.coroutines.delay(preSignOutDelayMs)
            }
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
