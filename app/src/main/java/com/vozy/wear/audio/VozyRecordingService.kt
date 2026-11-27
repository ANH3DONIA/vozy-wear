package com.vozy.wear.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.vozy.wear.MainActivity
import com.vozy.wear.model.AudioQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class VozyRecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = VozyRecorderEngine()
    private var currentOutputFile: File? = null
    private var stopwatchStartRealtimeMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        serviceScope.launch {
            engine.state.collect { state ->
                _liveState.value = state
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val noiseReduction = intent.getBooleanExtra(EXTRA_NOISE_REDUCTION, true)
                val qualityName = intent.getStringExtra(EXTRA_AUDIO_QUALITY)
                val quality = qualityName?.let {
                    runCatching { AudioQuality.valueOf(it) }.getOrNull()
                } ?: AudioQuality.STANDARD
                handleStart(noiseReduction, quality)
            }

            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> handleStop()
            ACTION_CANCEL -> handleCancel()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        engine.release()
        serviceScope.cancel()
        if (_liveState.value.status != RecordingStatus.IDLE) {
            _liveState.value = LiveRecordingState()
        }
        super.onDestroy()
    }

    private fun handleStart(noiseReductionEnabled: Boolean, quality: AudioQuality) {
        val recordingsDir = File(filesDir, RECORDINGS_DIR_NAME).apply { mkdirs() }
        val outputFile = File(recordingsDir, "vozy_${System.currentTimeMillis()}.m4a")
        currentOutputFile = outputFile
        stopwatchStartRealtimeMs = SystemClock.elapsedRealtime()

        val notification = buildRecordingNotification(isPaused = false)
        startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )

        engine.start(
            outputFile = outputFile,
            noiseReductionEnabled = noiseReductionEnabled,
            quality = quality,
        )
    }

    private fun handlePause() {
        engine.pause()
        updateNotification(isPaused = true)
    }

    private fun handleResume() {
        engine.resume()
        updateNotification(isPaused = false)
    }

    private fun handleStop() {
        serviceScope.launch {
            val completed = engine.stop()
            currentOutputFile = null
            _liveState.value = LiveRecordingState()
            if (completed != null) {
                _completedRecording.emit(completed)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun handleCancel() {
        serviceScope.launch {
            val completed = engine.stop()
            val fileToDelete = completed?.filePath?.let(::File) ?: currentOutputFile
            fileToDelete?.let { runCatching { it.delete() } }
            currentOutputFile = null
            _liveState.value = LiveRecordingState()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notificación de grabación de audio en curso"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(isPaused: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildRecordingNotification(isPaused = isPaused))
    }

    private fun buildRecordingNotification(isPaused: Boolean): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val touchIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = if (isPaused) "Grabación en pausa" else "Grabando nota de voz"
        val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Vozy")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(touchIntent)

        val ongoingStatus = if (isPaused) {
            Status.Builder()
                .addTemplate("En pausa")
                .build()
        } else {
            Status.Builder()
                .addTemplate("#time#")
                .addPart("time", Status.StopwatchPart(stopwatchStartRealtimeMs))
                .build()
        }

        val ongoingActivity = OngoingActivity.Builder(
            applicationContext,
            NOTIFICATION_ID,
            notificationBuilder,
        )
            .setStaticIcon(android.R.drawable.ic_btn_speak_now)
            .setTouchIntent(touchIntent)
            .setStatus(ongoingStatus)
            .build()

        ongoingActivity.apply(applicationContext)

        return notificationBuilder.build()
    }

    companion object {
        private const val CHANNEL_ID = "vozy_recording"
        private const val CHANNEL_NAME = "Vozy Recording"
        private const val NOTIFICATION_ID = 1001
        private const val RECORDINGS_DIR_NAME = "recordings"

        private const val ACTION_START = "com.vozy.wear.audio.ACTION_START"
        private const val ACTION_PAUSE = "com.vozy.wear.audio.ACTION_PAUSE"
        private const val ACTION_RESUME = "com.vozy.wear.audio.ACTION_RESUME"
        private const val ACTION_STOP = "com.vozy.wear.audio.ACTION_STOP"
        private const val ACTION_CANCEL = "com.vozy.wear.audio.ACTION_CANCEL"

        private const val EXTRA_NOISE_REDUCTION = "extra_noise_reduction"
        private const val EXTRA_AUDIO_QUALITY = "extra_audio_quality"

        private val _liveState = MutableStateFlow(LiveRecordingState())
        val liveState: StateFlow<LiveRecordingState> = _liveState.asStateFlow()

        private val _completedRecording = MutableSharedFlow<CompletedRecording>(extraBufferCapacity = 1)
        val completedRecording: SharedFlow<CompletedRecording> = _completedRecording.asSharedFlow()

        fun startRecording(
            context: Context,
            noiseReductionEnabled: Boolean,
            quality: AudioQuality,
        ) {
            val intent = Intent(context, VozyRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_NOISE_REDUCTION, noiseReductionEnabled)
                putExtra(EXTRA_AUDIO_QUALITY, quality.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseRecording(context: Context) {
            val intent = Intent(context, VozyRecordingService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resumeRecording(context: Context) {
            val intent = Intent(context, VozyRecordingService::class.java).apply {
                action = ACTION_RESUME
            }
            context.startService(intent)
        }

        fun stopRecording(context: Context) {
            val intent = Intent(context, VozyRecordingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun cancelRecording(context: Context) {
            val intent = Intent(context, VozyRecordingService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}
