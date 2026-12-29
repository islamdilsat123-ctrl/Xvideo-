package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenShareStatus(
    val active: Boolean = false,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val framesCaptured: Long = 0L,
    val startedAtMillis: Long = 0L,
    val lastError: String? = null,
)

/**
 * Official Android MediaProjection Foreground Service.
 * Displays a persistent high-visibility notification with a one-tap Stop action
 * whenever screen sharing is active, and stops immediately when the user revokes
 * capture consent or stops the session.
 */
class ScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopCaptureInternal(error = null)
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureInternal(error = null)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, -1)
                val dataIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (dataIntent == null || resultCode == -1) {
                    _status.value = ScreenShareStatus(
                        active = false,
                        lastError = "Screen capture permission was not granted."
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundNotification()
                startProjection(resultCode, dataIntent)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val notification = buildSharingNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID_SHARING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID_SHARING, notification)
        }
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        try {
            stopCaptureInternal(error = null)
            val projectionManager = getSystemService(MediaProjectionManager::class.java)
                ?: throw IllegalStateException("MediaProjectionManager unavailable")
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("Failed to initialize MediaProjection")
            mediaProjection = projection
            projection.registerCallback(projectionCallback, mainHandler)

            val metrics = DisplayMetrics()
            val displayManager = getSystemService(DisplayManager::class.java)
            @Suppress("DEPRECATION")
            displayManager?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.getRealMetrics(metrics)
            val width = (metrics.widthPixels.takeIf { it > 0 } ?: 720).coerceAtMost(1080)
            val height = (metrics.heightPixels.takeIf { it > 0 } ?: 1280).coerceAtMost(1920)
            val density = metrics.densityDpi.takeIf { it > 0 } ?: DisplayMetrics.DENSITY_DEFAULT

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r ->
                val image = r.acquireLatestImage()
                if (image != null) {
                    image.close()
                    _status.value = _status.value.copy(
                        framesCaptured = _status.value.framesCaptured + 1L
                    )
                }
            }, mainHandler)

            virtualDisplay = projection.createVirtualDisplay(
                "XVideoAuthorizedShare",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler
            )

            _status.value = ScreenShareStatus(
                active = true,
                widthPx = width,
                heightPx = height,
                framesCaptured = 0L,
                startedAtMillis = System.currentTimeMillis(),
                lastError = null
            )
            hasGrantedIntent = true
        } catch (e: Exception) {
            stopCaptureInternal(error = e.localizedMessage ?: "Unable to start screen sharing")
            stopSelf()
        }
    }

    private fun stopCaptureInternal(error: String?) {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) { }
        virtualDisplay = null

        try {
            imageReader?.close()
        } catch (_: Exception) { }
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) { }
        mediaProjection = null

        _status.value = ScreenShareStatus(
            active = false,
            lastError = error
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopCaptureInternal(error = null)
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID_REMOTE = "xvideo_remote_access"
        const val CHANNEL_ID_ALERTS = "xvideo_security_alerts"
        private const val NOTIFICATION_ID_SHARING = 4102
        private const val ACTION_START = "com.example.action.START_SHARE"
        private const val ACTION_STOP = "com.example.action.STOP_SHARE"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        private val _status = MutableStateFlow(ScreenShareStatus())
        val status: StateFlow<ScreenShareStatus> = _status.asStateFlow()

        @Volatile
        var hasGrantedIntent: Boolean = false
            private set

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
            _status.value = ScreenShareStatus(active = false)
        }

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val remoteChannel = NotificationChannel(
                CHANNEL_ID_REMOTE,
                context.getString(R.string.notification_channel_remote_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_remote_desc)
                setShowBadge(true)
            }
            val alertsChannel = NotificationChannel(
                CHANNEL_ID_ALERTS,
                context.getString(R.string.notification_channel_alerts_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_alerts_desc)
            }
            manager.createNotificationChannel(remoteChannel)
            manager.createNotificationChannel(alertsChannel)
        }

        private fun buildSharingNotification(context: Context): Notification {
            val openAppIntent = PendingIntent.getActivity(
                context,
                100,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val stopIntent = PendingIntent.getService(
                context,
                101,
                Intent(context, ScreenShareService::class.java).apply {
                    action = ACTION_STOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_ID_REMOTE)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(context.getString(R.string.notification_sharing_title))
                .setContentText(context.getString(R.string.notification_sharing_text))
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(context.getString(R.string.notification_sharing_text))
                )
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openAppIntent)
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    context.getString(R.string.notification_action_stop),
                    stopIntent
                )
                .build()
        }
    }
}
