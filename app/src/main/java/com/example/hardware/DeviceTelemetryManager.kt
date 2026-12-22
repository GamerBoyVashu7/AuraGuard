package com.example.hardware

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.os.BatteryManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt

data class BatteryTelemetry(
    val level: Int,
    val charging: Boolean
)

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val label: String
)

data class PermissionStatusSnapshot(
    val cameraGranted: Boolean,
    val fineLocationGranted: Boolean,
    val coarseLocationGranted: Boolean,
    val notificationsGranted: Boolean
) {
    val anyLocationGranted: Boolean get() = fineLocationGranted || coarseLocationGranted
}

class DeviceTelemetryManager(private val context: Context) {

    private val fusedClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    fun getPermissionSnapshot(): PermissionStatusSnapshot {
        fun granted(perm: String) =
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(Manifest.permission.POST_NOTIFICATIONS)
        } else true

        return PermissionStatusSnapshot(
            cameraGranted = granted(Manifest.permission.CAMERA),
            fineLocationGranted = granted(Manifest.permission.ACCESS_FINE_LOCATION),
            coarseLocationGranted = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
            notificationsGranted = notifGranted
        )
    }

    fun readBatteryTelemetry(): BatteryTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatteryTelemetry(level = pct, charging = charging)
    }

    suspend fun getCurrentLocationFix(): LocationFix? {
        val perms = getPermissionSnapshot()
        if (!perms.anyLocationGranted) return null

        val priority = if (perms.fineLocationGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val loc: Location? = runCatching {
            val tokenSource = CancellationTokenSource()
            fusedClient.getCurrentLocation(priority, tokenSource.token).await()
                ?: fusedClient.lastLocation.await()
        }.getOrNull()

        return loc?.let {
            LocationFix(
                latitude = it.latitude,
                longitude = it.longitude,
                accuracyMeters = it.accuracy,
                label = "%.4f, %.4f".format(it.latitude, it.longitude)
            )
        }
    }

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val securityChannel = NotificationChannel(
                CHANNEL_SECURITY,
                "AuraGuard Security Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Intruder alerts, camera requests, and remote security events"
            }
            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM,
                "AuraGuard Lost-Phone Alarm",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent lost-phone alarm & recovery notifications"
            }
            mgr.createNotificationChannel(securityChannel)
            mgr.createNotificationChannel(alarmChannel)
        }
    }

    fun postSecurityNotification(title: String, body: String, isCritical: Boolean = false) {
        val perms = getPermissionSnapshot()
        if (!perms.notificationsGranted) return
        ensureNotificationChannels()
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = if (isCritical) CHANNEL_ALARM else CHANNEL_SECURITY
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isCritical) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        mgr.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }

    companion object {
        const val CHANNEL_SECURITY = "auraguard_security_alerts"
        const val CHANNEL_ALARM = "auraguard_alarm_alerts"
    }
}
