package com.example.eventmanager

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged

class BMIActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_bmi)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val weight = findViewById<EditText>(R.id.weightInput)
        val height = findViewById<EditText>(R.id.heightInput)
        val inches = findViewById<EditText>(R.id.inchesInput)
        val weightUnits = findViewById<RadioGroup>(R.id.weightUnits)
        val heightUnits = findViewById<RadioGroup>(R.id.heightUnits)
        val result = findViewById<TextView>(R.id.result)
        val resultCard = findViewById<View>(R.id.resultCard)
        val category = findViewById<TextView>(R.id.category)
        val range = findViewById<TextView>(R.id.range)
        val feedback = findViewById<TextView>(R.id.feedback)

        fun clearResult() {
            resultCard.visibility = View.GONE
            result.setText(R.string.empty_result)
            category.setText(R.string.awaiting)
            category.setTextColor(getColor(R.color.muted))
            category.backgroundTintList = ColorStateList.valueOf(getColor(R.color.border))
            range.setText(R.string.result_hint)
            feedback.setText(R.string.bmi_note)
        }

        // Clear an old result whenever the measurements change.
        for (input in listOf(weight, height, inches)) {
            input.doAfterTextChanged {
                input.error = null
                clearResult()
            }
        }
        weightUnits.setOnCheckedChangeListener { _, checkedId ->
            val label = if (checkedId == R.id.kg) R.string.weight_kg else R.string.weight_lb
            weight.setHint(label)
            weight.contentDescription = getString(label)
            weight.text.clear()
        }
        heightUnits.setOnCheckedChangeListener { _, checkedId ->
            val metric = checkedId == R.id.cm
            val label = if (metric) R.string.height_cm else R.string.height_ft
            height.setHint(label)
            height.contentDescription = getString(label)
            inches.visibility = if (metric) View.GONE else View.VISIBLE
            height.text.clear()
            inches.text.clear()
        }

        findViewById<Button>(R.id.calculateButton).setOnClickListener {
            clearResult()
            val imperial = heightUnits.checkedRadioButtonId == R.id.ft
            val w = weight.text.toString().trim().toDoubleOrNull()
            val h = height.text.toString().trim().toDoubleOrNull()
            val i = if (imperial) inches.text.toString().trim().toDoubleOrNull() else 0.0

            // Convert both unit systems to kilograms and metres before calculating.
            val kg = (w ?: 0.0) * if (weightUnits.checkedRadioButtonId == R.id.kg) 1.0 else 0.45359237
            val metres = if (imperial) ((h ?: 0.0) * 12 + (i ?: 0.0)) * 0.0254
            else (h ?: 0.0) / 100
            weight.error = when {
                w == null -> getString(R.string.required)
                !w.isFinite() -> getString(R.string.invalid_number)
                kg !in 20.0..350.0 -> getString(R.string.weight_range)
                else -> null
            }
            inches.error = when {
                i == null -> getString(R.string.required)
                !i.isFinite() -> getString(R.string.invalid_number)
                imperial && (i < 0 || i >= 12) -> getString(R.string.inches_range)
                else -> null
            }
            height.error = when {
                h == null -> getString(R.string.required)
                !h.isFinite() -> getString(R.string.invalid_number)
                imperial && (h % 1.0 != 0.0 || h !in 0.0..8.0) -> getString(R.string.feet_range)
                inches.error == null && metres !in 1.0..2.5 -> getString(R.string.height_range)
                else -> null
            }
            val invalid = listOf(weight, height, inches).firstOrNull { it.error != null }
            if (invalid != null) {
                invalid.requestFocus()
                return@setOnClickListener
            }

            // Classify the exact BMI, then round only the displayed value.
            val bmi = kg / (metres * metres)
            val index = when {
                bmi < 18.5 -> 0
                bmi < 25 -> 1
                bmi < 30 -> 2
                else -> 3
            }
            val labels = listOf(R.string.underweight, R.string.healthy, R.string.overweight, R.string.obesity)
            val colours = listOf(R.color.bmi_blue, R.color.bmi_green, R.color.bmi_orange, R.color.bmi_red)
            val ranges = listOf(R.string.range_under, R.string.range_healthy, R.string.range_over, R.string.range_obesity)
            val messages = listOf(R.string.feedback_under, R.string.feedback_healthy, R.string.feedback_over, R.string.feedback_obesity)
            val colour = getColor(colours[index])

            result.text = getString(R.string.bmi_value, bmi)
            result.setTextColor(colour)
            category.setText(labels[index])
            category.setTextColor(colour)
            category.backgroundTintList = ColorStateList.valueOf((colour and 0x00FFFFFF) or 0x20000000)
            range.setText(ranges[index])
            feedback.text = getString(messages[index]) + "\n\n" + getString(R.string.bmi_note)
            resultCard.visibility = View.VISIBLE
        }

        findViewById<Button>(R.id.resetButton).setOnClickListener {
            weightUnits.check(R.id.kg)
            heightUnits.check(R.id.cm)
            for (input in listOf(weight, height, inches)) input.text.clear()
            clearResult()
            weight.requestFocus()
        }
        clearResult()
    }
}
