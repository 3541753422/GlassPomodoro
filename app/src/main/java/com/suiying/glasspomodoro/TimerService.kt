package com.suiying.glasspomodoro

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat

/**
 * 前台计时服务：负责倒计时、完成结算、通知与精确闹钟兜底。
 * 计时状态保存在 [TimerRuntime]，服务只运行在 RUNNING 阶段。
 */
class TimerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastNotifSecond = -1L
    private var lastNotifMode: SessionType? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            val state = TimerRuntime.state
            if (state.phase != Phase.RUNNING) return
            val remaining = state.remainingNow()
            if (remaining <= 0L) {
                completeSession()
                return
            }
            updateOngoingNotification(state, remaining)
            handler.postDelayed(this, TICK_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        TimerRuntime.init(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TimerRuntime.init(applicationContext)
        when (intent?.action ?: ACTION_START) {
            ACTION_START, ACTION_ALARM -> handleStart()
            ACTION_PAUSE -> handlePause()
            ACTION_RESET -> handleReset()
            ACTION_SKIP -> handleSkip()
            ACTION_SWITCH -> handleSwitch(intent?.getStringExtra(EXTRA_MODE))
            ACTION_STOP -> handleStop()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopTicker()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---- 命令处理 ----

    private fun handleStart() {
        val state = TimerRuntime.state
        val now = System.currentTimeMillis()
        when {
            state.phase == Phase.RUNNING && state.remainingNow(now) > 0L -> {
                ensureForeground(state)
                scheduleAlarm(state.endAtMs)
                startTicker()
            }
            state.phase == Phase.RUNNING -> {
                // 已到期（例如进程被回收后重新回到应用）
                ensureForeground(state)
                completeSession()
            }
            state.phase == Phase.PAUSED && state.remainingMs > 0L -> {
                val next = state.copy(
                    phase = Phase.RUNNING,
                    remainingMs = 0L,
                    endAtMs = now + state.remainingMs
                )
                TimerRuntime.update(next)
                ensureForeground(next)
                scheduleAlarm(next.endAtMs)
                startTicker()
            }
            else -> {
                val duration = TimerRuntime.durationFor(state.mode)
                val next = TimerState(state.mode, Phase.RUNNING, duration, duration, now + duration)
                TimerRuntime.update(next)
                ensureForeground(next)
                scheduleAlarm(next.endAtMs)
                startTicker()
            }
        }
    }

    private fun handlePause() {
        val state = TimerRuntime.state
        if (state.phase == Phase.RUNNING) {
            val remaining = state.remainingNow()
            TimerRuntime.update(
                state.copy(phase = Phase.PAUSED, remainingMs = remaining, endAtMs = 0L)
            )
        }
        stopTicker()
        cancelAlarm()
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun handleReset() {
        val state = TimerRuntime.state
        val duration = TimerRuntime.durationFor(state.mode)
        stopTicker()
        cancelAlarm()
        TimerRuntime.update(TimerState(state.mode, Phase.IDLE, duration, duration, 0L))
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun handleSwitch(modeName: String?) {
        val mode = modeName?.let { runCatching { SessionType.valueOf(it) }.getOrNull() } ?: return
        val duration = TimerRuntime.durationFor(mode)
        stopTicker()
        cancelAlarm()
        TimerRuntime.update(TimerState(mode, Phase.IDLE, duration, duration, 0L))
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun handleSkip() {
        val state = TimerRuntime.state
        val prefs = TimerRuntime.prefs
        val next = if (state.mode == SessionType.FOCUS) {
            if (prefs.cycleCompleted + 1 >= prefs.longBreakInterval) {
                SessionType.LONG_BREAK
            } else {
                SessionType.SHORT_BREAK
            }
        } else {
            SessionType.FOCUS
        }
        val duration = TimerRuntime.durationFor(next)
        val autoStart = if (next == SessionType.FOCUS) prefs.autoStartFocus else prefs.autoStartBreak

        stopTicker()
        cancelAlarm()

        if (autoStart) {
            val now = System.currentTimeMillis()
            val newState = TimerState(next, Phase.RUNNING, duration, duration, now + duration)
            TimerRuntime.update(newState)
            ensureForeground(newState)
            scheduleAlarm(newState.endAtMs)
            startTicker()
        } else {
            TimerRuntime.update(TimerState(next, Phase.IDLE, duration, duration, 0L))
            stopForeground(Service.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun handleStop() {
        val state = TimerRuntime.state
        val duration = TimerRuntime.durationFor(state.mode)
        stopTicker()
        cancelAlarm()
        TimerRuntime.update(TimerState(state.mode, Phase.IDLE, duration, duration, 0L))
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---- 完成结算 ----

    private fun completeSession() {
        val state = TimerRuntime.state
        if (state.phase != Phase.RUNNING) return

        val prefs = TimerRuntime.prefs
        val next: SessionType
        if (state.mode == SessionType.FOCUS) {
            val longBreakDue = prefs.recordFocusCompleted((state.durationMs / 60_000L).toInt())
            next = if (longBreakDue) SessionType.LONG_BREAK else SessionType.SHORT_BREAK
        } else {
            next = SessionType.FOCUS
        }
        val nextDuration = TimerRuntime.durationFor(next)
        val autoStart = if (next == SessionType.FOCUS) prefs.autoStartFocus else prefs.autoStartBreak

        stopTicker()
        cancelAlarm()

        playCompletionFeedback()
        showCompletionNotification(state.mode, next)

        if (autoStart) {
            val now = System.currentTimeMillis()
            val newState = TimerState(next, Phase.RUNNING, nextDuration, nextDuration, now + nextDuration)
            TimerRuntime.update(newState)
            ensureForeground(newState)
            scheduleAlarm(newState.endAtMs)
            startTicker()
        } else {
            TimerRuntime.update(TimerState(next, Phase.IDLE, nextDuration, nextDuration, 0L))
            stopForeground(Service.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    // ---- 计时循环 ----

    private fun startTicker() {
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    private fun stopTicker() {
        handler.removeCallbacks(tickRunnable)
    }

    // ---- 通知 ----

    private fun ensureForeground(state: TimerState) {
        PomodoroApp.createNotificationChannels(this)
        val notification = buildOngoingNotification(state, state.remainingNow())
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIF_ID_ONGOING, notification, fgsType)
        lastNotifSecond = -1L
        lastNotifMode = null
    }

    private fun buildOngoingNotification(state: TimerState, remaining: Long): Notification {
        val title = when (state.mode) {
            SessionType.FOCUS -> "专注中"
            SessionType.SHORT_BREAK -> "短休息"
            SessionType.LONG_BREAK -> "长休息"
        }
        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseIntent = PendingIntent.getService(
            this, 1,
            Intent(this, TimerService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 2,
            Intent(this, TimerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, PomodoroApp.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notif_timer)
            .setContentTitle(title)
            .setContentText("${formatMillis(remaining)} · 点击回到计时器")
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_notif_pause, "暂停", pauseIntent)
            .addAction(R.drawable.ic_notif_stop, "停止", stopIntent)
            .build()
    }

    private fun updateOngoingNotification(state: TimerState, remaining: Long) {
        val second = remaining / 1000L
        if (second == lastNotifSecond && state.mode == lastNotifMode) return
        lastNotifSecond = second
        lastNotifMode = state.mode

        val nm = NotificationManagerCompat.from(this)
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(NOTIF_ID_ONGOING, buildOngoingNotification(state, remaining))
        } catch (_: SecurityException) {
            // 通知权限被拒绝时静默跳过
        }
    }

    private fun showCompletionNotification(finished: SessionType, next: SessionType) {
        val prefs = TimerRuntime.prefs
        val title: String
        val text: String
        if (finished == SessionType.FOCUS) {
            title = "一轮专注完成"
            text = "休息一下：${TimerRuntime.modeLabel(next)} ${TimerRuntime.minutesFor(next)} 分钟"
        } else {
            title = "休息结束"
            text = "准备开始下一轮专注：专注 ${prefs.focusMinutes} 分钟"
        }
        val contentIntent = PendingIntent.getActivity(
            this, 3,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, PomodoroApp.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_notif_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(NOTIF_ID_DONE, notification)
        } catch (_: SecurityException) {
            // 通知权限被拒绝时静默跳过
        }
    }

    private fun playCompletionFeedback() {
        val prefs = TimerRuntime.prefs
        if (prefs.sound) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                RingtoneManager.getRingtone(applicationContext, uri)?.play()
            } catch (_: Exception) {
                // 设备无可用提示音时忽略
            }
        }
        if (prefs.vibrate) {
            try {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (getSystemService(VibratorManager::class.java))?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(
                            VibrationEffect.createOneShot(400L, VibrationEffect.DEFAULT_AMPLITUDE)
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(400L)
                    }
                }
            } catch (_: Exception) {
                // 无震动马达或权限受限时忽略
            }
        }
    }

    // ---- 精确闹钟兜底（避免深度休眠时 Handler 被延迟） ----

    private fun scheduleAlarm(triggerAtMs: Long) {
        val am = getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmIntent()
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun cancelAlarm() {
        val am = getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(alarmIntent())
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getService(
        this, 4,
        Intent(this, TimerService::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val ACTION_START = "com.suiying.glasspomodoro.action.START"
        const val ACTION_PAUSE = "com.suiying.glasspomodoro.action.PAUSE"
        const val ACTION_RESET = "com.suiying.glasspomodoro.action.RESET"
        const val ACTION_SKIP = "com.suiying.glasspomodoro.action.SKIP"
        const val ACTION_SWITCH = "com.suiying.glasspomodoro.action.SWITCH"
        const val ACTION_STOP = "com.suiying.glasspomodoro.action.STOP"
        const val ACTION_ALARM = "com.suiying.glasspomodoro.action.ALARM"
        const val EXTRA_MODE = "extra_mode"

        private const val NOTIF_ID_ONGOING = 1001
        private const val NOTIF_ID_DONE = 1002
        private const val TICK_INTERVAL_MS = 500L
    }
}
