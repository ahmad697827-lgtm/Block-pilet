package com.example.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.BlockPilotApplication
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service hosting MediaProjection screen capture and live
 * notification controls (Analyze, Pause/Resume, Stop).
 *
 * Complies with Android 14+ requirements:
 * 1. Calls startForeground() with FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION before getMediaProjection().
 * 2. Registers MediaProjection.Callback before createVirtualDisplay().
 */
class ScreenCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var autoAnalyzeJob: Job? = null
    private var isPaused = false
    private var lastStoredFrameMs = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopCaptureInternal(errorMessage = null)
            stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = extractResultIntent(intent)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenCaptureStateHolder.setStopped(getString(R.string.error_permission_denied))
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(buildNotification(getString(R.string.notif_body_default)))
                startProjection(resultCode, resultData)
            }

            ACTION_PAUSE_TOGGLE -> {
                isPaused = !isPaused
                ScreenCaptureStateHolder.setPaused(isPaused)
                updateNotification(
                    if (isPaused) "Capture paused. Tap Resume to continue watching blocks."
                    else ScreenCaptureStateHolder.captureState.value.lastNotificationTip
                        ?: getString(R.string.notif_body_default),
                )
            }

            ACTION_ANALYZE_NOW -> {
                val app = application as BlockPilotApplication
                serviceScope.launch {
                    updateNotification("Gemini is inspecting blocks on screen…")
                    app.container.coordinator.analyzeCurrentFrame(
                        prompt = "Inspect the blocks currently visible on screen. Explain what they do, spot any bugs, and suggest fixes.",
                        isAutoTrigger = false,
                        onStatusUpdated = { tip -> updateNotification(tip) },
                    )
                }
            }

            ACTION_STOP -> {
                stopCaptureInternal(errorMessage = null)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        stopProjectionResources()

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching {
            projectionManager.getMediaProjection(resultCode, resultData)
        }.getOrNull()

        if (projection == null) {
            ScreenCaptureStateHolder.setStopped("Unable to start screen projection on this device.")
            stopSelf()
            return
        }

        mediaProjection = projection
        isPaused = false

        captureThread = HandlerThread("BlockPilotCaptureThread").apply { start() }
        captureHandler = Handler(captureThread!!.looper)

        // Android 14+ mandates registering a callback BEFORE createVirtualDisplay().
        projection.registerCallback(projectionCallback, captureHandler)

        val (displayWidth, displayHeight, densityDpi) = getDisplayMetrics()
        val app = application as BlockPilotApplication
        val maxEdge = app.container.settingsRepository.settings.value.captureQuality.maxDimensionPx
        val scale = if (displayWidth > maxEdge || displayHeight > maxEdge) {
            minOf(maxEdge.toFloat() / displayWidth, maxEdge.toFloat() / displayHeight)
        } else {
            1f
        }
        val targetWidth = (displayWidth * scale).toInt().coerceAtLeast(320)
        val targetHeight = (displayHeight * scale).toInt().coerceAtLeast(320)

        val reader = ImageReader.newInstance(targetWidth, targetHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener({ availableReader ->
            val image = availableReader.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                if (isPaused) return@setOnImageAvailableListener
                val now = System.currentTimeMillis()
                // Throttle preview bitmap copies to ~1.2 fps so CPU/battery stays very low.
                if (now - lastStoredFrameMs < 800L) return@setOnImageAvailableListener
                lastStoredFrameMs = now
                val bitmap = imageToBitmap(image, targetWidth, targetHeight) ?: return@setOnImageAvailableListener
                val hash = FrameDiffHelper.computeDHash(bitmap)
                ScreenCaptureStateHolder.updateCapturedFrame(bitmap, hash, FrameSource.SCREEN_SHARE)
            } finally {
                image.close()
            }
        }, captureHandler)

        virtualDisplay = projection.createVirtualDisplay(
            "BlockPilotScreenCapture",
            targetWidth,
            targetHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            captureHandler,
        )

        ScreenCaptureStateHolder.setSharingStarted()
        app.container.coordinator.resetDeduplicationHash()
        updateNotification(getString(R.string.notif_body_default))
        startAutoAnalyzeLoop()
    }

    private fun startAutoAnalyzeLoop() {
        autoAnalyzeJob?.cancel()
        val app = application as BlockPilotApplication
        autoAnalyzeJob = serviceScope.launch {
            while (isActive) {
                val settings = app.container.settingsRepository.settings.value
                val intervalMs = settings.captureIntervalSeconds.coerceIn(2, 15) * 1000L
                delay(intervalMs)
                if (!isPaused && settings.autoAnalyzeEnabled && settings.hasApiKey) {
                    app.container.coordinator.analyzeCurrentFrame(
                        prompt = "Analyze the visual coding blocks currently on screen. Summarize changes, point out any bugs, and provide one clear next step.",
                        isAutoTrigger = true,
                        onStatusUpdated = { tip -> updateNotification(tip) },
                    )
                }
            }
        }
    }

    private fun imageToBitmap(image: Image, width: Int, height: Int): Bitmap? {
        return runCatching {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * width
            val paddedWidth = width + if (pixelStride > 0) rowPadding / pixelStride else 0
            val paddedBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            paddedBitmap.copyPixelsFromBuffer(buffer)
            if (paddedWidth == width) {
                paddedBitmap
            } else {
                val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                paddedBitmap.recycle()
                cropped
            }
        }.getOrNull()
    }

    private fun getDisplayMetrics(): Triple<Int, Int, Int> {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            val density = resources.displayMetrics.densityDpi
            Triple(bounds.width().coerceAtLeast(320), bounds.height().coerceAtLeast(320), density)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Triple(metrics.widthPixels.coerceAtLeast(320), metrics.heightPixels.coerceAtLeast(320), metrics.densityDpi)
        }
    }

    private fun updateNotification(bodyText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(bodyText))
    }

    private fun buildNotification(bodyText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val analyzeIntent = PendingIntent.getService(
            this,
            REQ_ANALYZE,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_ANALYZE_NOW },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pauseIntent = PendingIntent.getService(
            this,
            REQ_PAUSE,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_PAUSE_TOGGLE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            REQ_STOP,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (isPaused) {
            getString(R.string.notif_title_paused)
        } else {
            getString(R.string.notif_title_sharing)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_blocks)
            .setColor(getColor(R.color.brand_cyan))
            .setContentTitle(title)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.notif_action_analyze), analyzeIntent)
            .addAction(
                0,
                if (isPaused) getString(R.string.notif_action_resume) else getString(R.string.notif_action_pause),
                pauseIntent,
            )
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun stopCaptureInternal(errorMessage: String?) {
        autoAnalyzeJob?.cancel()
        autoAnalyzeJob = null
        stopProjectionResources()
        isPaused = false
        ScreenCaptureStateHolder.setStopped(errorMessage)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun stopProjectionResources() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        mediaProjection = null
        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null
    }

    private fun extractResultIntent(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }

    override fun onDestroy() {
        stopProjectionResources()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "blockpilot_screen_capture"
        const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.capture.ACTION_START"
        const val ACTION_PAUSE_TOGGLE = "com.example.capture.ACTION_PAUSE_TOGGLE"
        const val ACTION_ANALYZE_NOW = "com.example.capture.ACTION_ANALYZE_NOW"
        const val ACTION_STOP = "com.example.capture.ACTION_STOP"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val REQ_OPEN = 10
        private const val REQ_ANALYZE = 11
        private const val REQ_PAUSE = 12
        private const val REQ_STOP = 13

        fun createStartIntent(context: Context, resultCode: Int, resultData: Intent): Intent {
            return Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
        }

        fun createActionIntent(context: Context, action: String): Intent {
            return Intent(context, ScreenCaptureService::class.java).apply {
                this.action = action
            }
        }
    }
}
