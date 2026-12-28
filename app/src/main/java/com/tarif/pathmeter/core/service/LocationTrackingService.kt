package com.tarif.pathmeter.core.service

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.tarif.pathmeter.core.di.AppContainerProvider
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.GpsTelemetrySnapshot
import com.tarif.pathmeter.core.model.RecordingState
import com.tarif.pathmeter.core.permission.PermissionRequirements
import com.tarif.pathmeter.core.tracking.GeoMath
import com.tarif.pathmeter.core.tracking.LiveTrackSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch

/**
 * Android 14-compatible foreground location service keeping live GPS speed and route recording
 * active while the screen is turned off or the user switches apps.
 *
 * Requires ONLY foreground-initiated FOREGROUND_SERVICE_LOCATION + ACCESS_FINE_LOCATION.
 */
class LocationTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observationJob: Job? = null
    private var notificationManager: NotificationManager? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        notificationManager = getSystemService(NotificationManager::class.java)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = AppContainerProvider.get(applicationContext)
        val telemetryRepo = container.telemetryRepository

        when (intent?.action) {
            ACTION_STOP -> {
                isRunning = false
                telemetryRepo.stopTracking()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }

            ACTION_PAUSE -> {
                if (!promoteToForeground(buildNotification(telemetryRepo.telemetry.value, telemetryRepo.liveTrack.value, AppSettings()))) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                telemetryRepo.pauseTracking()
                startObservingUpdates()
                return START_NOT_STICKY
            }

            ACTION_RESUME -> {
                if (!promoteToForeground(buildNotification(telemetryRepo.telemetry.value, telemetryRepo.liveTrack.value, AppSettings()))) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                telemetryRepo.resumeTracking()
                telemetryRepo.startListening()
                startObservingUpdates()
                return START_NOT_STICKY
            }

            else -> {
                val initialNotification = buildNotification(
                    telemetry = telemetryRepo.telemetry.value,
                    track = telemetryRepo.liveTrack.value,
                    settings = AppSettings(),
                )
                if (!promoteToForeground(initialNotification)) {
                    isRunning = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                telemetryRepo.startListening()
                startObservingUpdates()
                return START_NOT_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        observationJob?.cancel()
        observationJob = null
        serviceScope.cancel()
        super.onDestroy()
    }

    @OptIn(FlowPreview::class)
    private fun startObservingUpdates() {
        if (observationJob?.isActive == true) return
        val container = AppContainerProvider.get(applicationContext)
        observationJob = serviceScope.launch {
            combine(
                container.telemetryRepository.telemetry,
                container.telemetryRepository.liveTrack,
                container.settingsRepository.settings,
            ) { telemetry, track, settings ->
                Triple(telemetry, track, settings)
            }.sample(1_000L).collect { (telemetry, track, settings) ->
                if (track.recordingState == RecordingState.IDLE) {
                    isRunning = false
                    stopForegroundAndSelf()
                } else {
                    runCatching {
                        notificationManager?.notify(
                            NOTIFICATION_ID,
                            buildNotification(telemetry, track, settings),
                        )
                    }
                }
            }
        }
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        return runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        }.getOrDefault(false)
    }

    private fun stopForegroundAndSelf() {
        observationJob?.cancel()
        observationJob = null
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_tracking_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_tracking_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager?.createNotificationChannel(channel)
    }

    private fun buildNotification(
        telemetry: GpsTelemetrySnapshot,
        track: LiveTrackSnapshot,
        settings: AppSettings,
    ): Notification {
        val unit = settings.speedUnit
        val speedText = "${unit.formatSpeed(telemetry.currentSpeedMs)} ${getString(unit.labelRes)}"
        val distText = "${unit.formatDistance(track.totalDistanceMeters)} ${unit.distanceUnitLabel}"
        val timeText = GeoMath.formatDuration(track.elapsedTimeMs)
        val isPaused = track.recordingState == RecordingState.PAUSED

        val title = if (isPaused) {
            getString(R.string.notification_tracking_paused_title)
        } else {
            getString(R.string.notification_tracking_active_title)
        }
        val contentText = "$speedText · $distText · $timeText"

        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleActionIntent = PendingIntent.getService(
            this,
            if (isPaused) REQUEST_RESUME else REQUEST_PAUSE,
            Intent(this, LocationTrackingService::class.java).apply {
                action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopActionIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, LocationTrackingService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tracking)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                0,
                getString(if (isPaused) R.string.track_btn_resume else R.string.track_btn_pause),
                toggleActionIntent,
            )
            .addAction(
                0,
                getString(R.string.track_btn_stop),
                stopActionIntent,
            )
            .build()
    }

    companion object {
        const val CHANNEL_ID = "path_meter_tracking"
        const val NOTIFICATION_ID = 4001

        const val ACTION_START = "com.tarif.pathmeter.action.TRACK_START"
        const val ACTION_PAUSE = "com.tarif.pathmeter.action.TRACK_PAUSE"
        const val ACTION_RESUME = "com.tarif.pathmeter.action.TRACK_RESUME"
        const val ACTION_STOP = "com.tarif.pathmeter.action.TRACK_STOP"

        private const val REQUEST_OPEN_APP = 100
        private const val REQUEST_PAUSE = 101
        private const val REQUEST_RESUME = 102
        private const val REQUEST_STOP = 103

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!PermissionRequirements.hasFineLocation(context)) return
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            if (!isRunning) return
            isRunning = false
            runCatching {
                context.stopService(Intent(context, LocationTrackingService::class.java))
            }
        }
    }
}
