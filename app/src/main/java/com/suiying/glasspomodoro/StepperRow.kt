package com.suiying.glasspomodoro

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView

class StepperRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val titleView: TextView
    private val hintView: TextView
    private val valueView: TextView
    private val unitView: TextView
    private val minusButton: ImageButton
    private val plusButton: ImageButton

    private var minValue = 1
    private var maxValue = 60
    private var stepValue = 1
    private var currentValue = 1

    var onValueChanged: ((Int) -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        LayoutInflater.from(context).inflate(R.layout.view_stepper_row, this, true)

        titleView = findViewById(R.id.stepperTitle)
        hintView = findViewById(R.id.stepperHint)
        valueView = findViewById(R.id.stepperValue)
        unitView = findViewById(R.id.stepperUnit)
        minusButton = findViewById(R.id.stepperMinus)
        plusButton = findViewById(R.id.stepperPlus)

        minusButton.setOnClickListener { changeBy(-stepValue) }
        plusButton.setOnClickListener { changeBy(stepValue) }
    }

    fun setup(title: String, hint: String, unit: String, min: Int, max: Int, step: Int, value: Int) {
        titleView.text = title
        hintView.text = hint
        hintView.visibility = if (hint.isBlank()) View.GONE else View.VISIBLE
        unitView.text = unit
        minValue = min
        maxValue = max
        stepValue = step
        currentValue = value.coerceIn(min, max)
        render()
    }

    private fun changeBy(delta: Int) {
        val next = (currentValue + delta).coerceIn(minValue, maxValue)
        if (next == currentValue) return
        currentValue = next
        render()
        onValueChanged?.invoke(currentValue)
    }

    private fun render() {
        valueView.text = currentValue.toString()
        minusButton.alpha = if (currentValue <= minValue) 0.35f else 1f
        plusButton.alpha = if (currentValue >= maxValue) 0.35f else 1f
    }
}
