package com.suiying.glasspomodoro

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

class PomodoroApp : Application() {

    override fun onCreate() {
        super.onCreate()
        TimerRuntime.init(this)
        createNotificationChannels(this)
    }

    companion object {
        const val CHANNEL_ONGOING = "pomodoro_ongoing"
        const val CHANNEL_DONE = "pomodoro_done"

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return

            val ongoing = NotificationChannel(
                CHANNEL_ONGOING, "计时状态", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "显示正在进行的番茄钟倒计时"
                setShowBadge(false)
            }

            val done = NotificationChannel(
                CHANNEL_DONE, "完成提醒", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "专注或休息结束时的提醒"
                // 提示音与震动由服务按设置播放，通道本身保持静默
                setSound(null, null)
                enableVibration(false)
            }

            nm.createNotificationChannels(listOf(ongoing, done))
        }
    }
}
