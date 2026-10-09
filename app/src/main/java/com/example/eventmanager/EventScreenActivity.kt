package com.example.eventmanager

import android.graphics.Typeface
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton

/** Shared native toolbar, spacing and controls for event and session pages. */
abstract class EventScreenActivity : AppCompatActivity() {
    protected lateinit var content: LinearLayout
    protected fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    protected fun screen(title: Int) {
        enableEdgeToEdge()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.surface))
        }

        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val toolbar = Toolbar(this).apply { setBackgroundColor(getColor(R.color.white)) }
        root.addView(toolbar, LinearLayout.LayoutParams(-1, dp(56)))

        setSupportActionBar(toolbar)
        supportActionBar?.setTitle(title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(20))
        }
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
    }
    protected fun label(text: String, heading: Boolean = false, parent: LinearLayout = content): TextView {
        val view = TextView(this).apply {
            this.text = text
            textSize = if (heading) 20f else 14f
            setTextColor(getColor(if (heading) R.color.ink else R.color.muted))
            if (heading) setTypeface(null, Typeface.BOLD)
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        return view
    }
    protected fun input(label: Int, id: Int, kind: Int = android.text.InputType.TYPE_CLASS_TEXT, showLabel: Boolean = true): EditText {
        if (showLabel) label(getString(label), true).apply { textSize = 16f; labelFor = id }
        return EditText(this).apply {
            this.id = id
            inputType = kind
            setTextColor(getColor(R.color.ink)); textSize = 16f
            setBackgroundResource(R.drawable.input_background)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            if (kind and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) {
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                setPadding(dp(16), dp(10), dp(16), dp(12))
            }
            hint = getString(label)
            content.addView(this, LinearLayout.LayoutParams(-1, dp(if (kind and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) 112 else 56)).apply { topMargin = dp(10) })
        }
    }
    protected fun button(text: Int, parent: LinearLayout = content, action: () -> Unit): MaterialButton {
        return MaterialButton(this).apply {
            setText(text); isAllCaps = false; cornerRadius = dp(14)
            parent.addView(this, LinearLayout.LayoutParams(-1, dp(60)).apply { topMargin = dp(12) })
            setOnClickListener { action() }
        }
    }
    protected fun databaseError() = Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
    override fun onSupportNavigateUp(): Boolean { finish(); return true }
}
