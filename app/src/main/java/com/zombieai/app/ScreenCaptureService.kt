package com.zombieai.app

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
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * User-consented screen capture. Saves one JPEG about every two seconds.
 * It does not send frames to a server or perform touch input.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var outputDirectory: File? = null
    private var frameCount = 0
    private var lastCaptureElapsedMs = 0L
    @Volatile private var stopping = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            finishCapture("화면 공유가 시스템에 의해 종료되었습니다.", stopProjection = false)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> finishCapture("화면 캡처가 종료되었습니다.", stopProjection = true)
            ACTION_START -> startCapture(intent)
        }
        return START_NOT_STICKY
    }

    private fun startCapture(intent: Intent) {
        if (projection != null) return
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val permissionData = getPermissionData(intent)
        if (resultCode != android.app.Activity.RESULT_OK || permissionData == null) {
            LiveCaptureState.failed("화면 캡처 권한을 받지 못했습니다.")
            stopSelf()
            return
        }

        try {
            createNotificationChannel()
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, permissionData)
                ?: throw IllegalStateException("화면 공유 세션을 시작할 수 없습니다.")
            projection?.registerCallback(projectionCallback, Handler(mainLooper))

            val metrics = readDisplayMetrics()
            imageReader = ImageReader.newInstance(
                metrics.widthPixels,
                metrics.heightPixels,
                PixelFormat.RGBA_8888,
                3
            )
            workerThread = HandlerThread("ZombieAI-ScreenCapture").also { it.start() }
            workerHandler = Handler(workerThread!!.looper)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            outputDirectory = File(filesDir, "live_captures/$stamp").apply {
                if (!exists() && !mkdirs()) throw IllegalStateException("캡처 폴더를 만들 수 없습니다.")
            }
            LiveCaptureState.started(outputDirectory!!.absolutePath)

            imageReader?.setOnImageAvailableListener({ reader -> captureLatestImage(reader) }, workerHandler)
            virtualDisplay = projection?.createVirtualDisplay(
                "ZombieAI-LiveCapture",
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                workerHandler
            ) ?: throw IllegalStateException("가상 디스플레이를 만들 수 없습니다.")
        } catch (error: Exception) {
            finishCapture("캡처 시작 실패: ${error.message ?: "알 수 없는 오류"}", stopProjection = true)
        }
    }

    private fun getPermissionData(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_PERMISSION_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_PERMISSION_DATA)
        }

    @Suppress("DEPRECATION")
    private fun readDisplayMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics
    }

    private fun captureLatestImage(reader: ImageReader) {
        var image: Image? = null
        try {
            image = reader.acquireLatestImage() ?: return
            val now = SystemClock.elapsedRealtime()
            if (now - lastCaptureElapsedMs < CAPTURE_INTERVAL_MS) return
            if (frameCount >= MAX_FRAMES_PER_SESSION) {
                Handler(mainLooper).post {
                    finishCapture("최대 ${MAX_FRAMES_PER_SESSION}개 프레임을 저장해 캡처를 종료했습니다.", stopProjection = true)
                }
                return
            }
            lastCaptureElapsedMs = now
            val bitmap = imageToBitmap(image) ?: return
            val directory = outputDirectory ?: return
            val output = File(directory, "frame_${(frameCount + 1).toString().padStart(4, '0')}.jpg")
            FileOutputStream(output).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            }
            bitmap.recycle()
            frameCount += 1
            LiveCaptureState.frameSaved(output.absolutePath, frameCount)
        } catch (_: Exception) {
            // Keep the capture session alive if a single frame cannot be decoded or written.
        } finally {
            image?.close()
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride <= 0 || rowStride <= 0) return null
        val rowPadding = rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        padded.copyPixelsFromBuffer(buffer)
        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        if (cropped !== padded) padded.recycle()
        return cropped
    }

    private fun finishCapture(message: String, stopProjection: Boolean) {
        if (stopping) return
        stopping = true
        try { imageReader?.setOnImageAvailableListener(null, null) } catch (_: Exception) { }
        try { virtualDisplay?.release() } catch (_: Exception) { }
        virtualDisplay = null
        try { imageReader?.close() } catch (_: Exception) { }
        imageReader = null
        val currentProjection = projection
        projection = null
        if (currentProjection != null) {
            try { currentProjection.unregisterCallback(projectionCallback) } catch (_: Exception) { }
            if (stopProjection) try { currentProjection.stop() } catch (_: Exception) { }
        }
        try { workerThread?.quitSafely() } catch (_: Exception) { }
        workerThread = null
        workerHandler = null
        LiveCaptureState.stopped(message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Zombie AI 화면 캡처",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "화면 캡처가 진행 중일 때 표시됩니다." }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Zombie AI 화면 캡처 중")
            .setContentText("화면 프레임을 이 기기에 저장하고 있습니다.")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        if (!stopping) finishCapture("화면 캡처 서비스가 종료되었습니다.", stopProjection = true)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.zombieai.app.action.START_CAPTURE"
        const val ACTION_STOP = "com.zombieai.app.action.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_PERMISSION_DATA = "capture_permission_data"
        private const val CHANNEL_ID = "zombie_ai_capture"
        private const val NOTIFICATION_ID = 7312
        private const val CAPTURE_INTERVAL_MS = 2_000L
        private const val MAX_FRAMES_PER_SESSION = 180
        private const val JPEG_QUALITY = 82
    }
}
