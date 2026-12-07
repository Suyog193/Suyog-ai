package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.data.model.ValidatedMediaInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object StudioMediaExporter {

    private const val THUMB_CACHE_MAX_KB = 12 * 1024 // 12 MB bounded memory cache for lag-free scrolling

    private val thumbnailCache = object : LruCache<String, Bitmap>(THUMB_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    const val FIREBASE_BLAZE_BILLING_URL =
        "https://console.firebase.google.com/project/gen-lang-client-0890278654/usage/details"

    private fun mediaRootDir(context: Context): File =
        File(context.filesDir, "studio_media").apply { mkdirs() }

    suspend fun saveBitmapToAppStorage(
        context: Context,
        bitmap: Bitmap,
        prefix: String = "studio_img"
    ): File = withContext(Dispatchers.IO) {
        val file = File(mediaRootDir(context), "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file
    }

    fun createAppVideoFile(context: Context, prefix: String = "suyog_reel"): File {
        return File(mediaRootDir(context), "${prefix}_${System.currentTimeMillis()}.mp4")
    }

    suspend fun decodeScaledBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1280
    ): Bitmap? = withContext(Dispatchers.IO) {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val origW = boundsOptions.outWidth
        val origH = boundsOptions.outHeight
        if (origW <= 0 || origH <= 0) return@withContext null

        var sampleSize = 1
        while ((origW / sampleSize) > maxDimension || (origH / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    suspend fun decodeBitmapFromPath(path: String, maxDimension: Int? = null): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        if (maxDimension == null) {
            return@withContext BitmapFactory.decodeFile(file.absolutePath)
        }
        val cacheKey = "img_${file.absolutePath}_${file.lastModified()}_$maxDimension"
        thumbnailCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { cached ->
            return@withContext cached
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return@withContext null
        var sampleSize = 1
        while ((w / sampleSize) > maxDimension || (h / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        )
        if (decoded != null && maxDimension <= 768) {
            thumbnailCache.put(cacheKey, decoded)
        }
        decoded
    }

    suspend fun extractVideoThumbnail(path: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return@withContext null
        val cacheKey = "vid_${file.absolutePath}_${file.lastModified()}"
        thumbnailCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { cached ->
            return@withContext cached
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            if (frame != null) {
                thumbnailCache.put(cacheKey, frame)
            }
            frame
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // ignore release error
            }
        }
    }

    /**
     * Validates a generated PNG/JPEG file on disk and returns its actual verified dimensions & byte size.
     * Returns null if the file is missing, empty, or undecodable.
     */
    suspend fun validateImageFile(file: File): ValidatedMediaInfo? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 128L) return@withContext null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val w = opts.outWidth
        val h = opts.outHeight
        if (w < 64 || h < 64) return@withContext null
        ValidatedMediaInfo(
            width = w,
            height = h,
            fileSizeBytes = file.length()
        )
    }

    /**
     * Validates a rendered MP4 file via MediaMetadataRetriever and returns its real encoded
     * width, height, duration, audio track presence, and byte size.
     */
    suspend fun validateVideoFile(file: File): ValidatedMediaInfo? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 1024L) return@withContext null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) == true
            if (width <= 0 || height <= 0 || durationMs <= 0L) return@withContext null
            ValidatedMediaInfo(
                width = width,
                height = height,
                fileSizeBytes = file.length(),
                durationMs = durationMs,
                hasAudioTrack = hasAudio
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // ignore release error
            }
        }
    }

    /**
     * Saves a Bitmap PNG to device Pictures/SuyogAiStudio using Android MediaStore
     * without requiring legacy storage permissions, stamped with current timestamps
     * so it appears immediately at the top of the phone's Gallery app.
     */
    suspend fun exportPngToGallery(
        context: Context,
        bitmap: Bitmap,
        displayTitle: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(!bitmap.isRecycled) { "Photo is no longer available in memory." }
            val nowMs = System.currentTimeMillis()
            val nowSec = nowMs / 1000L
            val baseName = sanitizeFileName(displayTitle, "suyog_image")
            val safeName = "$baseName.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.TITLE, baseName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.DATE_ADDED, nowSec)
                put(MediaStore.Images.Media.DATE_MODIFIED, nowSec)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.DATE_TAKEN, nowMs)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/SuyogAiStudio"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore entry for PNG export.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("PNG compression failed.")
                    }
                    out.flush()
                } ?: throw IllegalStateException("Could not open MediaStore output stream.")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    notifyLegacyMediaScanner(context, uri, "image/png")
                }
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            uri
        }
    }

    /**
     * Copies an already-saved PNG file directly to device Pictures/SuyogAiStudio via MediaStore
     * without re-decoding or losing quality.
     */
    suspend fun exportImageFileToGallery(
        context: Context,
        sourceFile: File,
        displayTitle: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "Image file was not found on this device."
            }
            val nowMs = System.currentTimeMillis()
            val nowSec = nowMs / 1000L
            val baseName = sanitizeFileName(displayTitle, "suyog_image")
            val safeName = "$baseName.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.TITLE, baseName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.SIZE, sourceFile.length())
                put(MediaStore.Images.Media.DATE_ADDED, nowSec)
                put(MediaStore.Images.Media.DATE_MODIFIED, nowSec)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.DATE_TAKEN, nowMs)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/SuyogAiStudio"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore entry for image download.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                } ?: throw IllegalStateException("Could not open MediaStore stream for image download.")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    notifyLegacyMediaScanner(context, uri, "image/png")
                }
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            uri
        }
    }

    /**
     * Exports a rendered MP4 video directly to device Movies/SuyogAiStudio via MediaStore
     * without requiring broad storage permissions, so it appears immediately in the phone Gallery.
     */
    suspend fun exportMp4ToGallery(
        context: Context,
        sourceFile: File,
        displayTitle: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "Rendered MP4 file was not found on device."
            }
            val nowMs = System.currentTimeMillis()
            val nowSec = nowMs / 1000L
            val baseName = sanitizeFileName(displayTitle, "suyog_video")
            val safeName = "$baseName.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.TITLE, baseName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.SIZE, sourceFile.length())
                put(MediaStore.Video.Media.DATE_ADDED, nowSec)
                put(MediaStore.Video.Media.DATE_MODIFIED, nowSec)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.DATE_TAKEN, nowMs)
                    put(
                        MediaStore.Video.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MOVIES}/SuyogAiStudio"
                    )
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore entry for MP4 download.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                } ?: throw IllegalStateException("Could not open MediaStore stream for MP4 download.")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    notifyLegacyMediaScanner(context, uri, "video/mp4")
                }
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            uri
        }
    }

    private fun notifyLegacyMediaScanner(context: Context, uri: Uri, mimeType: String) {
        try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val filePath = cursor.getString(0)
                    if (!filePath.isNullOrBlank()) {
                        MediaScannerConnection.scanFile(
                            context.applicationContext,
                            arrayOf(filePath),
                            arrayOf(mimeType),
                            null
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Non-fatal fallback
        }
    }

    fun openFirebaseBillingConsole(context: Context): Boolean =
        openExternalUrl(context, FIREBASE_BLAZE_BILLING_URL)

    fun openExternalUrl(context: Context, url: String): Boolean {
        if (!url.startsWith("https://", ignoreCase = true)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String): Boolean {
        return try {
            if (!file.exists()) return false
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Packages a copy of this app's own installed APK into app cache and launches
     * Android's native Share Sheet so users can share SUYOG AI STUDIO directly via
     * Quick Share, WhatsApp, Bluetooth, or Telegram with zero extra permissions.
     */
    suspend fun shareInstalledAppApk(
        context: Context,
        versionName: String,
        chooserTitle: String = "Share SUYOG AI STUDIO APK"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sourcePath = context.applicationInfo.publicSourceDir
                ?.takeIf { it.isNotBlank() }
                ?: context.applicationInfo.sourceDir
                ?: throw IllegalStateException("Installed APK package path is unavailable.")
            val sourceApk = File(sourcePath)
            require(sourceApk.exists() && sourceApk.length() > 0L) {
                "Installed APK file could not be read on this device."
            }
            val safeVer = versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
            val shareDir = File(context.cacheDir, "shared_apk").apply { mkdirs() }
            // Clean older cached APK exports to avoid wasting device storage
            shareDir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }
            val exportApk = File(shareDir, "SuyogAiStudio_v${safeVer}.apk")
            FileInputStream(sourceApk).use { input ->
                FileOutputStream(exportApk).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            withContext(Dispatchers.Main) {
                val authority = "${context.packageName}.fileprovider"
                val uri = FileProvider.getUriForFile(context, authority, exportApk)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.android.package-archive"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "SUYOG AI STUDIO v$versionName (Android APK)")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            Unit
        }
    }

    private fun sanitizeFileName(raw: String, fallback: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
        return if (cleaned.isNotBlank()) "${cleaned}_${System.currentTimeMillis() % 10_000}" else "${fallback}_${System.currentTimeMillis()}"
    }
}
