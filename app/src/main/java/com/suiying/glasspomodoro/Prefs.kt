package com.suiying.glasspomodoro

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SessionType { FOCUS, SHORT_BREAK, LONG_BREAK }

enum class Phase { IDLE, RUNNING, PAUSED }

data class TimerState(
    val mode: SessionType,
    val phase: Phase,
    val durationMs: Long,
    val remainingMs: Long,
    val endAtMs: Long
) {
    fun remainingNow(now: Long = System.currentTimeMillis()): Long =
        if (phase == Phase.RUNNING) (endAtMs - now).coerceAtLeast(0L) else remainingMs

    fun progress(now: Long = System.currentTimeMillis()): Float =
        if (durationMs <= 0L) 0f else (1f - remainingNow(now).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

class Prefs private constructor(context: Context) {

    private val sp = context.getSharedPreferences("glass_pomodoro", Context.MODE_PRIVATE)

    var focusMinutes: Int
        get() = sp.getInt(KEY_FOCUS, 25).coerceIn(5, 90)
        set(value) = sp.edit().putInt(KEY_FOCUS, value.coerceIn(5, 90)).apply()

    var shortMinutes: Int
        get() = sp.getInt(KEY_SHORT, 5).coerceIn(1, 20)
        set(value) = sp.edit().putInt(KEY_SHORT, value.coerceIn(1, 20)).apply()

    var longMinutes: Int
        get() = sp.getInt(KEY_LONG, 15).coerceIn(5, 45)
        set(value) = sp.edit().putInt(KEY_LONG, value.coerceIn(5, 45)).apply()

    var longBreakInterval: Int
        get() = sp.getInt(KEY_INTERVAL, 4).coerceIn(2, 8)
        set(value) = sp.edit().putInt(KEY_INTERVAL, value.coerceIn(2, 8)).apply()

    var autoStartBreak: Boolean
        get() = sp.getBoolean(KEY_AUTO_BREAK, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_BREAK, value).apply()

    var autoStartFocus: Boolean
        get() = sp.getBoolean(KEY_AUTO_FOCUS, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_FOCUS, value).apply()

    var sound: Boolean
        get() = sp.getBoolean(KEY_SOUND, true)
        set(value) = sp.edit().putBoolean(KEY_SOUND, value).apply()

    var vibrate: Boolean
        get() = sp.getBoolean(KEY_VIBRATE, true)
        set(value) = sp.edit().putBoolean(KEY_VIBRATE, value).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean(KEY_SCREEN_ON, true)
        set(value) = sp.edit().putBoolean(KEY_SCREEN_ON, value).apply()

    var notificationPermissionAsked: Boolean
        get() = sp.getBoolean(KEY_NOTIF_ASKED, false)
        set(value) = sp.edit().putBoolean(KEY_NOTIF_ASKED, value).apply()

    // ---- 计时状态 ----

    fun loadState(): TimerState {
        val mode = runCatching { SessionType.valueOf(sp.getString(KEY_STATE_MODE, null) ?: "") }
            .getOrDefault(SessionType.FOCUS)
        val phase = runCatching { Phase.valueOf(sp.getString(KEY_STATE_PHASE, null) ?: "") }
            .getOrDefault(Phase.IDLE)
        return TimerState(
            mode = mode,
            phase = phase,
            durationMs = sp.getLong(KEY_STATE_DURATION, 0L),
            remainingMs = sp.getLong(KEY_STATE_REMAINING, 0L),
            endAtMs = sp.getLong(KEY_STATE_END_AT, 0L)
        )
    }

    fun saveState(state: TimerState) {
        sp.edit()
            .putString(KEY_STATE_MODE, state.mode.name)
            .putString(KEY_STATE_PHASE, state.phase.name)
            .putLong(KEY_STATE_DURATION, state.durationMs)
            .putLong(KEY_STATE_REMAINING, state.remainingMs)
            .putLong(KEY_STATE_END_AT, state.endAtMs)
            .apply()
    }

    // ---- 统计 ----

    private fun ensureToday() {
        val today = todayKey()
        if (sp.getString(KEY_TODAY_DATE, null) != today) {
            sp.edit()
                .putString(KEY_TODAY_DATE, today)
                .putInt(KEY_TODAY_COUNT, 0)
                .putInt(KEY_TODAY_MINUTES, 0)
                .apply()
        }
    }

    val todayFocusCount: Int
        get() {
            ensureToday()
            return sp.getInt(KEY_TODAY_COUNT, 0)
        }

    val todayFocusMinutes: Int
        get() {
            ensureToday()
            return sp.getInt(KEY_TODAY_MINUTES, 0)
        }

    val totalFocusCount: Int
        get() = sp.getInt(KEY_TOTAL_COUNT, 0)

    val totalFocusMinutes: Int
        get() = sp.getInt(KEY_TOTAL_MINUTES, 0)

    var cycleCompleted: Int
        get() = sp.getInt(KEY_CYCLE, 0).coerceIn(0, 7)
        set(value) = sp.edit().putInt(KEY_CYCLE, value.coerceIn(0, 7)).apply()

    /** 记录一次完成的专注，返回是否触发长休息。 */
    fun recordFocusCompleted(minutes: Int): Boolean {
        ensureToday()
        val todayCount = sp.getInt(KEY_TODAY_COUNT, 0) + 1
        val todayMinutes = sp.getInt(KEY_TODAY_MINUTES, 0) + minutes
        val totalCount = sp.getInt(KEY_TOTAL_COUNT, 0) + 1
        val totalMinutes = sp.getInt(KEY_TOTAL_MINUTES, 0) + minutes
        var cycle = cycleCompleted + 1
        val longBreakDue = cycle >= longBreakInterval
        if (longBreakDue) cycle = 0
        sp.edit()
            .putInt(KEY_TODAY_COUNT, todayCount)
            .putInt(KEY_TODAY_MINUTES, todayMinutes)
            .putInt(KEY_TOTAL_COUNT, totalCount)
            .putInt(KEY_TOTAL_MINUTES, totalMinutes)
            .putInt(KEY_CYCLE, cycle)
            .apply()
        return longBreakDue
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    companion object {
        @Volatile
        private var instance: Prefs? = null

        fun of(context: Context): Prefs =
            instance ?: synchronized(this) {
                instance ?: Prefs(context.applicationContext).also { instance = it }
            }

        private const val KEY_FOCUS = "focus_min"
        private const val KEY_SHORT = "short_min"
        private const val KEY_LONG = "long_min"
        private const val KEY_INTERVAL = "long_break_interval"
        private const val KEY_AUTO_BREAK = "auto_start_break"
        private const val KEY_AUTO_FOCUS = "auto_start_focus"
        private const val KEY_SOUND = "sound"
        private const val KEY_VIBRATE = "vibrate"
        private const val KEY_SCREEN_ON = "keep_screen_on"
        private const val KEY_NOTIF_ASKED = "notif_permission_asked"

        private const val KEY_STATE_MODE = "state_mode"
        private const val KEY_STATE_PHASE = "state_phase"
        private const val KEY_STATE_DURATION = "state_duration"
        private const val KEY_STATE_REMAINING = "state_remaining"
        private const val KEY_STATE_END_AT = "state_end_at"

        private const val KEY_TODAY_DATE = "today_date"
        private const val KEY_TODAY_COUNT = "today_count"
        private const val KEY_TODAY_MINUTES = "today_minutes"
        private const val KEY_TOTAL_COUNT = "total_count"
        private const val KEY_TOTAL_MINUTES = "total_minutes"
        private const val KEY_CYCLE = "cycle_completed"
    }
}

object TimerRuntime {
    private const val MINUTE_MS = 60_000L

    private var initialized = false

    lateinit var prefs: Prefs
        private set

    @Volatile
    var state: TimerState = TimerState(SessionType.FOCUS, Phase.IDLE, 25 * MINUTE_MS, 25 * MINUTE_MS, 0L)
        private set

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        prefs = Prefs.of(context)
        val loaded = prefs.loadState()
        val defaultDuration = durationFor(prefs, loaded.mode)
        state = when {
            loaded.durationMs <= 0L ->
                TimerState(loaded.mode, Phase.IDLE, defaultDuration, defaultDuration, 0L)
            loaded.phase == Phase.RUNNING && loaded.endAtMs <= 0L ->
                TimerState(loaded.mode, Phase.IDLE, loaded.durationMs, loaded.durationMs, 0L)
            else -> loaded
        }
        initialized = true
    }

    fun durationFor(prefs: Prefs, mode: SessionType): Long = when (mode) {
        SessionType.FOCUS -> prefs.focusMinutes * MINUTE_MS
        SessionType.SHORT_BREAK -> prefs.shortMinutes * MINUTE_MS
        SessionType.LONG_BREAK -> prefs.longMinutes * MINUTE_MS
    }

    fun durationFor(mode: SessionType): Long = durationFor(prefs, mode)

    fun minutesFor(mode: SessionType): Int = when (mode) {
        SessionType.FOCUS -> prefs.focusMinutes
        SessionType.SHORT_BREAK -> prefs.shortMinutes
        SessionType.LONG_BREAK -> prefs.longMinutes
    }

    fun modeLabel(mode: SessionType): String = when (mode) {
        SessionType.FOCUS -> "专注"
        SessionType.SHORT_BREAK -> "短休息"
        SessionType.LONG_BREAK -> "长休息"
    }

    @Synchronized
    fun update(newState: TimerState) {
        state = newState
        prefs.saveState(newState)
    }

    /** 时长设置变更后同步空闲阶段的时长显示。 */
    @Synchronized
    fun syncIdleDuration() {
        val current = state
        if (current.phase == Phase.IDLE) {
            val duration = durationFor(prefs, current.mode)
            state = current.copy(durationMs = duration, remainingMs = duration, endAtMs = 0L)
            prefs.saveState(state)
        }
    }
}
