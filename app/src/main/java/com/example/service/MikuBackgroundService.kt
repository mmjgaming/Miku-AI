package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Play-compliant dataSync foreground service that keeps Miku AI responsive
 * while generating replies, running Studio tasks, syncing Google Drive backups,
 * or when the user enables "Keep app alive when idle" to avoid aggressive OEM kills.
 */
class MikuBackgroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _isRunning.value = false
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_TITLE
                val content = intent?.getStringExtra(EXTRA_CONTENT)?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_CONTENT
                val showProgress = intent?.getBooleanExtra(EXTRA_PROGRESS, false) ?: false

                val notification = buildNotification(title, content, showProgress)
                val startedOk = try {
                    val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    } else {
                        0
                    }
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                    true
                } catch (_: SecurityException) {
                    false
                } catch (_: IllegalStateException) {
                    false
                }
                if (!startedOk) {
                    _isRunning.value = false
                    stopSelf()
                } else {
                    _isRunning.value = true
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ enforces a time limit on dataSync foreground services; stop gracefully.
        _isRunning.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        _isRunning.value = false
        super.onDestroy()
    }

    private fun buildNotification(
        title: String,
        content: String,
        showProgress: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MikuBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            REQ_STOP_SERVICE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setProgress(0, 0, showProgress)
            .addAction(0, getString(R.string.action_stop), stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "miku_background_channel"
        const val NOTIFICATION_ID = 4101
        const val ACTION_START_OR_UPDATE = "com.example.action.BG_START_OR_UPDATE"
        const val ACTION_STOP = "com.example.action.BG_STOP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CONTENT = "extra_content"
        const val EXTRA_PROGRESS = "extra_progress"

        private const val REQ_OPEN_APP = 100
        private const val REQ_STOP_SERVICE = 101
        private const val DEFAULT_TITLE = "Miku AI is running"
        private const val DEFAULT_CONTENT = "Keeping your session and active tasks alive in the background."

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Background Activity",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Keeps Miku AI replies and Google Drive backups running reliably in the background."
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}

object BackgroundKeepAliveHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return false
        return runCatching {
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    /**
     * Play-policy compliant zero-permission intent opening Android's Battery optimization
     * list (falls back to App Info) so users can set Miku AI to Unrestricted manually.
     */
    fun createBatterySettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createAppDetailsFallbackIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun startOrUpdate(
        context: Context,
        title: String,
        content: String,
        showProgress: Boolean
    ): Boolean {
        val appContext = context.applicationContext
        val intent = Intent(appContext, MikuBackgroundService::class.java).apply {
            action = MikuBackgroundService.ACTION_START_OR_UPDATE
            putExtra(MikuBackgroundService.EXTRA_TITLE, title)
            putExtra(MikuBackgroundService.EXTRA_CONTENT, content)
            putExtra(MikuBackgroundService.EXTRA_PROGRESS, showProgress)
        }
        return try {
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                false
            } else {
                false
            }
        }
    }

    fun stop(context: Context) {
        if (!MikuBackgroundService.isRunning.value) return
        val appContext = context.applicationContext
        val stopIntent = Intent(appContext, MikuBackgroundService::class.java).apply {
            action = MikuBackgroundService.ACTION_STOP
        }
        runCatching {
            appContext.stopService(stopIntent)
        }.onFailure {
            runCatching { appContext.startService(stopIntent) }
        }
    }
}
