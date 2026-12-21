package com.example.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.MainActivity
import com.example.R

/**
 * Native Android notification helper for Suyog AI Studio software updates and notification permission status.
 * 100% Google Play Policy compliant: uses standard POST_NOTIFICATIONS runtime permission on Android 13+.
 */
object StudioNotificationHelper {

    const val CHANNEL_ID_UPDATES = "suyog_software_updates"
    const val NOTIFICATION_ID_UPDATE = 4109
    const val EXTRA_OPEN_SOFTWARE_UPDATE = "extra_open_software_update"

    fun areNotificationsEnabled(context: Context): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun ensureUpdateChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_UPDATES) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID_UPDATES,
                    "Software Updates",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Instant alerts when new Suyog AI Studio features, themes & speed updates are available."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showSoftwareUpdateNotification(
        context: Context,
        versionName: String,
        releaseNotes: String,
        isHindi: Boolean
    ): Boolean {
        if (!areNotificationsEnabled(context)) return false
        ensureUpdateChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SOFTWARE_UPDATE, true)
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_UPDATE,
            tapIntent,
            pendingFlags
        )

        val title = if (isHindi) {
            "Suyog AI Studio v$versionName अपडेट तैयार है"
        } else {
            "Suyog AI Studio v$versionName Update Available"
        }
        val body = releaseNotes.trim().takeIf { it.isNotBlank() }?.take(140) ?: if (isHindi) {
            "नई थीम, स्मूदनेस और AI फ़ीचर्स लोड करने के लिए टैप करके इंस्टॉल करें।"
        } else {
            "Tap to install the latest theme, smoothness & AI studio features inside the app."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelSoftwareUpdateNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_UPDATE)
        }
    }
}
