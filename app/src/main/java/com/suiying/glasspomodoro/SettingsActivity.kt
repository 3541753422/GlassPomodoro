package com.suiying.glasspomodoro

import android.os.Bundle
import android.widget.ImageButton
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : GlassActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TimerRuntime.init(applicationContext)
        setContentView(R.layout.activity_settings)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        val prefs = Prefs.of(this)

        setupStepper(
            R.id.rowFocus, "专注时长", "一次专注的分钟数", "分钟",
            5, 90, 5, prefs.focusMinutes
        ) {
            prefs.focusMinutes = it
            TimerRuntime.syncIdleDuration()
        }

        setupStepper(
            R.id.rowShort, "短休息", "两个番茄之间的短暂休息", "分钟",
            1, 20, 1, prefs.shortMinutes
        ) {
            prefs.shortMinutes = it
            TimerRuntime.syncIdleDuration()
        }

        setupStepper(
            R.id.rowLong, "长休息", "完成一轮循环后的较长休息", "分钟",
            5, 45, 5, prefs.longMinutes
        ) {
            prefs.longMinutes = it
            TimerRuntime.syncIdleDuration()
        }

        setupStepper(
            R.id.rowInterval, "长休息间隔", "每完成多少次专注进入长休息", "次",
            2, 8, 1, prefs.longBreakInterval
        ) {
            prefs.longBreakInterval = it
        }

        bindSwitch(R.id.switchAutoBreak, prefs.autoStartBreak) { prefs.autoStartBreak = it }
        bindSwitch(R.id.switchAutoFocus, prefs.autoStartFocus) { prefs.autoStartFocus = it }
        bindSwitch(R.id.switchSound, prefs.sound) { prefs.sound = it }
        bindSwitch(R.id.switchVibrate, prefs.vibrate) { prefs.vibrate = it }
        bindSwitch(R.id.switchScreenOn, prefs.keepScreenOn) { prefs.keepScreenOn = it }
    }

    private fun setupStepper(
        id: Int,
        title: String,
        hint: String,
        unit: String,
        min: Int,
        max: Int,
        step: Int,
        value: Int,
        onChange: (Int) -> Unit
    ) {
        val row = findViewById<StepperRow>(id)
        row.setup(title, hint, unit, min, max, step, value)
        row.onValueChanged = onChange
    }

    private fun bindSwitch(id: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
        val switch = findViewById<MaterialSwitch>(id)
        switch.isChecked = checked
        switch.setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
    }
}
