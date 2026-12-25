package pl.zadania.alarm.alarm

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import pl.zadania.alarm.data.TaskRepository

class AlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable { stopAlarmAndSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val taskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
            if (taskId > 0L) {
                cancelNotification(taskId)
            }
            stopAlarmAndSelf()
            return START_NOT_STICKY
        }

        val taskId = intent?.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L) ?: -1L
        val isSnooze = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false

        val task = TaskRepository.getInstance(this).getTaskByIdSync(taskId)
        if (task == null || task.isCompleted) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        val notification = NotificationHelper.buildAlarmNotification(this, task, isSnooze)
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NotificationHelper.notificationIdForTask(task.id),
            notification,
            fgType
        )

        startAlarmSound()
        startVibration()

        // Safety auto-stop after 2 minutes so the battery is never drained if unattended.
        timeoutHandler.removeCallbacks(autoStopRunnable)
        timeoutHandler.postDelayed(autoStopRunnable, AUTO_STOP_DELAY_MS)

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        timeoutHandler.removeCallbacks(autoStopRunnable)
        stopAlarmSound()
        stopVibration()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startAlarmSound() {
        stopAlarmSound()
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, alarmUri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            mediaPlayer = null
        }
    }

    private fun stopAlarmSound() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
            // Ignore cleanup errors
        } finally {
            mediaPlayer = null
        }
    }

    private fun startVibration() {
        stopVibration()
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator = vib
        if (!vib.hasVibrator()) return

        val pattern = longArrayOf(0, 600, 350, 600, 600)
        vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
    }

    private fun stopVibration() {
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
            // Ignore cleanup errors
        } finally {
            vibrator = null
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ZadaniaAlarm:AlarmWakeLock"
        ).apply {
            acquire(AUTO_STOP_DELAY_MS + 10_000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) it.release()
            }
        } catch (_: Exception) {
            // Ignore cleanup errors
        } finally {
            wakeLock = null
        }
    }

    private fun cancelNotification(taskId: Long) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NotificationHelper.notificationIdForTask(taskId))
    }

    private fun stopAlarmAndSelf() {
        stopAlarmSound()
        stopVibration()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    companion object {
        const val ACTION_START = "pl.zadania.alarm.ACTION_ALARM_SERVICE_START"
        const val ACTION_STOP = "pl.zadania.alarm.ACTION_ALARM_SERVICE_STOP"
        private const val AUTO_STOP_DELAY_MS = 2 * 60 * 1000L

        fun stop(context: Context, taskId: Long) {
            val stopIntent = Intent(context, AlarmService::class.java).apply {
                action = ACTION_STOP
                putExtra(AlarmScheduler.EXTRA_TASK_ID, taskId)
            }
            context.stopService(stopIntent)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(NotificationHelper.notificationIdForTask(taskId))
        }
    }
}
