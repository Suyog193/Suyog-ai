package com.example.auth

enum class RootScreenStage {
    GOOGLE_WORKSPACE,
    RESTORING_SESSION,
    GUEST_WORKSPACE,
    AUTH_SCREEN
}

/**
 * Pure routing policy for Suyog AI Studio after the entrance splash:
 * - Signed-in Google users skip the Auth/Guest choice page completely on every launch.
 * - Returning Google users whose Firebase session cache is cold (and who have NOT logged out)
 *   auto-restore their Google account instead of showing the Auth/Guest choice page.
 * - Fresh users, Guest users on cold relaunch, and users who explicitly logged out of Google
 *   land directly on [RootScreenStage.AUTH_SCREEN] right after the entrance splash, where they
 *   can freely choose either Google Sign-In or Guest Mode.
 */
object AuthStartupRouter {

    fun shouldAttemptSilentGoogleRestore(
        hasActiveFirebaseUser: Boolean,
        hasSavedGoogleAccount: Boolean,
        wasExplicitlySignedOut: Boolean
    ): Boolean {
        return !hasActiveFirebaseUser &&
            hasSavedGoogleAccount &&
            !wasExplicitlySignedOut
    }

    fun resolveRootStage(
        hasActiveGoogleUser: Boolean,
        isSigningOut: Boolean,
        isRestoringSession: Boolean,
        isGuestModeActive: Boolean
    ): RootScreenStage {
        val signedIn = hasActiveGoogleUser && !isSigningOut
        return when {
            signedIn -> RootScreenStage.GOOGLE_WORKSPACE
            isRestoringSession -> RootScreenStage.RESTORING_SESSION
            isGuestModeActive -> RootScreenStage.GUEST_WORKSPACE
            else -> RootScreenStage.AUTH_SCREEN
        }
    }
}
