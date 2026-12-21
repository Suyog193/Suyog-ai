package com.example.update

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

data class ApkReleaseManifest(
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val minSdk: Int,
    val sha256Hex: String,
    val downloadUrl: String,
    val releaseNotes: String = ""
)

sealed interface ManifestValidationResult {
    data object Valid : ManifestValidationResult
    data class Invalid(val reason: String) : ManifestValidationResult
}

/**
 * Pure security verification utilities for Android app updates:
 * - SHA-256 digest computation & constant-time verification
 * - Android minSdk compatibility check
 * - Strict package identity, version progression, and HTTPS manifest validation
 */
object UpdateChecksumVerifier {

    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { byte -> "%02x".format(Locale.ROOT, byte) }
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(Locale.ROOT, byte) }
    }

    /** Constant-time SHA-256 hex equality check to prevent timing leaks. */
    fun verifySha256(actualHex: String, expectedHex: String): Boolean {
        val a = actualHex.trim().lowercase(Locale.ROOT)
        val b = expectedHex.trim().lowercase(Locale.ROOT)
        if (!SHA256_REGEX.matches(a) || !SHA256_REGEX.matches(b)) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    fun isSdkCompatible(requiredMinSdk: Int, deviceSdkInt: Int): Boolean {
        return requiredMinSdk <= 0 || deviceSdkInt >= requiredMinSdk
    }

    fun validateManifest(
        manifest: ApkReleaseManifest,
        expectedPackageName: String,
        installedVersionCode: Int,
        deviceSdkInt: Int
    ): ManifestValidationResult {
        if (!manifest.packageName.equals(expectedPackageName, ignoreCase = false)) {
            return ManifestValidationResult.Invalid("Package name mismatch")
        }
        if (manifest.versionCode <= installedVersionCode) {
            return ManifestValidationResult.Invalid("Release version is not newer than installed build")
        }
        if (!isSdkCompatible(manifest.minSdk, deviceSdkInt)) {
            return ManifestValidationResult.Invalid("Requires Android API ${manifest.minSdk} or higher")
        }
        if (!manifest.downloadUrl.startsWith("https://", ignoreCase = true)) {
            return ManifestValidationResult.Invalid("Download URL must use HTTPS")
        }
        val cleanHash = manifest.sha256Hex.trim().lowercase(Locale.ROOT)
        if (!SHA256_REGEX.matches(cleanHash)) {
            return ManifestValidationResult.Invalid("Release SHA-256 checksum is missing or malformed")
        }
        return ManifestValidationResult.Valid
    }
}
