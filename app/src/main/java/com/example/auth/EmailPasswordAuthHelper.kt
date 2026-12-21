package com.example.auth

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await

sealed interface EmailAuthOutcome {
    data class Success(val verificationEmailSent: Boolean = false) : EmailAuthOutcome
    data class PasswordResetSent(val email: String) : EmailAuthOutcome
    data class Error(val message: String) : EmailAuthOutcome
}

/**
 * Production Firebase Email & Password authentication helper supporting:
 * - Sign In (`signInWithEmailAndPassword`)
 * - Registration + Display Name + Email Verification (`createUserWithEmailAndPassword` + `sendEmailVerification`)
 * - Forgot Password (`sendPasswordResetEmail`)
 * - Never stores or logs passwords.
 */
object EmailPasswordAuthHelper {

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.length in 5..160 &&
            trimmed.contains('@') &&
            trimmed.substringAfter('@').contains('.') &&
            !trimmed.contains(' ')
    }

    suspend fun signIn(email: String, password: String): EmailAuthOutcome {
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail)) return EmailAuthOutcome.Error("Please enter a valid email address.")
        if (password.length < 6) return EmailAuthOutcome.Error("Password must be at least 6 characters.")
        return try {
            Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
            EmailAuthOutcome.Success()
        } catch (e: Exception) {
            EmailAuthOutcome.Error(mapFriendlyAuthError(e))
        }
    }

    suspend fun register(displayName: String, email: String, password: String): EmailAuthOutcome {
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail)) return EmailAuthOutcome.Error("Please enter a valid email address.")
        if (password.length < 6) return EmailAuthOutcome.Error("Password must be at least 6 characters.")
        return try {
            val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user
            val cleanName = displayName.trim()
            if (user != null && cleanName.isNotBlank()) {
                runCatching {
                    user.updateProfile(
                        UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
                    ).await()
                }
            }
            val verificationSent = runCatching {
                user?.sendEmailVerification()?.await()
                true
            }.getOrDefault(false)
            EmailAuthOutcome.Success(verificationEmailSent = verificationSent)
        } catch (e: Exception) {
            EmailAuthOutcome.Error(mapFriendlyAuthError(e))
        }
    }

    suspend fun sendPasswordReset(email: String): EmailAuthOutcome {
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail)) return EmailAuthOutcome.Error("Enter your account email to reset your password.")
        return try {
            Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
            EmailAuthOutcome.PasswordResetSent(cleanEmail)
        } catch (e: Exception) {
            EmailAuthOutcome.Error(mapFriendlyAuthError(e))
        }
    }

    private fun mapFriendlyAuthError(err: Exception): String {
        val code = (err as? FirebaseAuthException)?.errorCode.orEmpty()
        return when (code) {
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD" ->
                "Incorrect email or password. Please check and try again."
            "ERROR_USER_NOT_FOUND" ->
                "No account found with this email. Tap Create Account to register."
            "ERROR_EMAIL_ALREADY_IN_USE" ->
                "An account with this email already exists. Try signing in instead."
            "ERROR_WEAK_PASSWORD" ->
                "Please choose a stronger password (at least 6 characters)."
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email/Password sign-in is not yet enabled in Firebase Auth Console. Use Continue with Google or enable Email/Password in Firebase Console."
            else -> err.localizedMessage ?: "Authentication failed. Please try again."
        }
    }
}
