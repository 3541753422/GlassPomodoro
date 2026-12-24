package com.suiying.glasspomodoro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : GlassActivity() {

    private lateinit var ring: TimerRingView
    private lateinit var timerText: TextView
    private lateinit var phaseText: TextView
    private lateinit var segFocus: TextView
    private lateinit var segShort: TextView
    private lateinit var segLong: TextView
    private lateinit var btnToggle: ImageButton
    private lateinit var statCount: TextView
    private lateinit var statMinutes: TextView
    private lateinit var statTotal: TextView
    private lateinit var cycleDots: LinearLayout
    private lateinit var cycleHint: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var dotsKey = ""

    private val ticker = object : Runnable {
        override fun run() {
            refreshUi()
            handler.postDelayed(this, 250L)
        }
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        TimerRuntime.init(applicationContext)

        ring = findViewById(R.id.ring)
        timerText = findViewById(R.id.timerText)
        phaseText = findViewById(R.id.phaseText)
        segFocus = findViewById(R.id.segFocus)
        segShort = findViewById(R.id.segShort)
        segLong = findViewById(R.id.segLong)
        btnToggle = findViewById(R.id.btnToggle)
        statCount = findViewById(R.id.statCount)
        statMinutes = findViewById(R.id.statMinutes)
        statTotal = findViewById(R.id.statTotal)
        cycleDots = findViewById(R.id.cycleDots)
        cycleHint = findViewById(R.id.cycleHint)

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<ImageButton>(R.id.btnAbout).setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
        findViewById<ImageButton>(R.id.btnReset).setOnClickListener {
            sendAction(TimerService.ACTION_RESET)
        }
        findViewById<ImageButton>(R.id.btnSkip).setOnClickListener {
            sendAction(TimerService.ACTION_SKIP)
        }
        btnToggle.setOnClickListener { toggleTimer() }

        segFocus.setOnClickListener { switchMode(SessionType.FOCUS) }
        segShort.setOnClickListener { switchMode(SessionType.SHORT_BREAK) }
        segLong.setOnClickListener { switchMode(SessionType.LONG_BREAK) }
    }

    override fun onStart() {
        super.onStart()
        handler.post(ticker)
    }

    override fun onResume() {
        super.onResume()
        // 若计时处于运行状态，确保前台服务在运行（覆盖进程被回收后重开的情况）
        if (TimerRuntime.state.phase == Phase.RUNNING) {
            val intent = Intent(this, TimerService::class.java).setAction(TimerService.ACTION_START)
            ContextCompat.startForegroundService(this, intent)
        }
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(ticker)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun toggleTimer() {
        val state = TimerRuntime.state
        if (state.phase == Phase.RUNNING) {
            sendAction(TimerService.ACTION_PAUSE)
        } else {
            ensureNotificationPermission()
            val intent = Intent(this, TimerService::class.java).setAction(TimerService.ACTION_START)
            ContextCompat.startForegroundService(this, intent)
        }
    }

    private fun sendAction(action: String) {
        startService(Intent(this, TimerService::class.java).setAction(action))
        refreshUi()
    }

    private fun switchMode(mode: SessionType) {
        val state = TimerRuntime.state
        if (state.mode == mode) {
            if (state.phase != Phase.IDLE) sendAction(TimerService.ACTION_RESET)
        } else {
            startService(
                Intent(this, TimerService::class.java)
                    .setAction(TimerService.ACTION_SWITCH)
                    .putExtra(TimerService.EXTRA_MODE, mode.name)
            )
            refreshUi()
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val prefs = Prefs.of(this)
            if (!prefs.notificationPermissionAsked) {
                prefs.notificationPermissionAsked = true
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun refreshUi() {
        val state = TimerRuntime.state
        val prefs = Prefs.of(this)
        val remaining = state.remainingNow()

        timerText.text = formatMillis(remaining)
        ring.setMode(state.mode)
        ring.setProgress(state.progress())

        updateSegments(state.mode)

        phaseText.text = when (state.phase) {
            Phase.IDLE -> if (state.mode == SessionType.FOCUS) "准备开始" else "准备休息"
            Phase.RUNNING -> if (state.mode == SessionType.FOCUS) "专注中" else "休息中"
            Phase.PAUSED -> "已暂停"
        }
        btnToggle.setImageResource(
            if (state.phase == Phase.RUNNING) R.drawable.ic_pause else R.drawable.ic_play
        )

        if (state.phase == Phase.RUNNING && prefs.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        statCount.text = prefs.todayFocusCount.toString()
        statMinutes.text = prefs.todayFocusMinutes.toString()
        statTotal.text = "累计 ${prefs.totalFocusCount} 次 · ${prefs.totalFocusMinutes} 分钟"

        renderDots(
            completed = prefs.cycleCompleted,
            total = prefs.longBreakInterval,
            inLongBreak = state.mode == SessionType.LONG_BREAK && state.phase != Phase.IDLE
        )
    }

    private fun updateSegments(mode: SessionType) {
        val entries = listOf(
            segFocus to SessionType.FOCUS,
            segShort to SessionType.SHORT_BREAK,
            segLong to SessionType.LONG_BREAK
        )
        for ((view, type) in entries) {
            if (type == mode) {
                view.setBackgroundResource(R.drawable.bg_seg_selected)
                view.setTextColor(ContextCompat.getColor(this, R.color.white))
            } else {
                view.setBackgroundResource(R.drawable.bg_seg_unselected)
                view.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            }
        }
    }

    private fun renderDots(completed: Int, total: Int, inLongBreak: Boolean) {
        val key = "$completed/$total/$inLongBreak"
        if (key == dotsKey) return
        dotsKey = key

        cycleDots.removeAllViews()
        val size = (11f * resources.displayMetrics.density).toInt()
        val gap = (5f * resources.displayMetrics.density).toInt()
        for (i in 0 until total) {
            val dot = View(this)
            val lp = LinearLayout.LayoutParams(size, size)
            lp.marginEnd = gap
            dot.layoutParams = lp
            val filled = inLongBreak || i < completed
            dot.setBackgroundResource(if (filled) R.drawable.bg_dot_filled else R.drawable.bg_dot_empty)
            cycleDots.addView(dot)
        }
        cycleHint.text = if (inLongBreak) "长休息中" else "每 $total 次一轮长休息"
    }
}
