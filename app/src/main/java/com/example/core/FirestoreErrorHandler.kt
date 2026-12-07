package com.example.core

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

/**
 * Logs structured JSON diagnostic metadata for Firestore failures while preserving auth context.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        Firebase.auth.currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

object FirestoreErrorHandler {
    fun toUserMessage(
        error: Throwable,
        operation: String,
        operationType: OperationType = OperationType.WRITE,
        path: String? = null,
        shouldLog: Boolean = false
    ): String {
        val rootError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull() ?: error

        if (shouldLog) {
            handleFirestoreError(rootError, operationType, path)
        }

        return when (rootError) {
            is FirebaseFirestoreException -> when (rootError.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Access denied for $operation. Please sign in again with your Google account."
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    "Your session expired. Sign in with Google to continue."
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Cloud sync is temporarily unavailable. Check your connection and retry."
                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                    "Cloud quota temporarily reached. Please wait a moment and try again."
                FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                    "Cloud database index or precondition is syncing. Please retry shortly."
                FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    "Invalid data format rejected by cloud rules for $operation."
                else -> rootError.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Cloud sync error during $operation."
            }

            is FirebaseNetworkException ->
                "Network connection unavailable. Reconnect to sync your studio data."

            else -> rootError.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Unexpected error during $operation."
        }
    }
}
