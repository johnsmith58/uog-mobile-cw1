package com.example.eventmanager

import android.app.TimePickerDialog
import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import java.util.Locale

class AddSessionActivity : EventScreenActivity() {
    private lateinit var database: EventDatabase
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val eventId = intent.getLongExtra("event_id", 0)
        val sessionId = intent.getLongExtra("session_id", 0)

        screen(if (sessionId == 0L) R.string.add_session_title else R.string.edit_session)

        database = EventDatabase(this)

        val existing = try {
            if (database.getById(eventId) == null) { databaseError(); finish(); return }
            if (sessionId == 0L) null else database.getSessions(eventId).find { it.id == sessionId }
        } catch (error: SQLiteException) { databaseError(); finish(); return }

        if (sessionId != 0L && existing == null) {
            databaseError(); finish(); return
        }
        label(if (existing == null) getString(R.string.generated_session_id) else getString(R.string.session_id_value, sessionId))
        label(getString(R.string.session_form_intro))

        val name = input(R.string.session_name, R.id.sessionNameInput)
        val time = input(R.string.session_time, R.id.sessionTimeInput, InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME)

        time.isFocusable = false
        time.isClickable = true
        time.showSoftInputOnFocus = false
        time.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_time, 0)
        time.compoundDrawablePadding = dp(10)

        time.setOnClickListener {
            val parts = time.text.toString().split(":")
            TimePickerDialog(this, { _, hour, minute ->
                time.setText(String.format(Locale.ROOT, "%02d:%02d", hour, minute)); time.error = null
            }, parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9,
                parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0, true).show()
        }
        label(getString(R.string.session_type), true).textSize = 16f
        val typeFrame = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.input_background)
            content.addView(this, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(10) })
        }
        val type = Spinner(this, null, android.R.attr.spinnerStyle, Spinner.MODE_DROPDOWN).apply {
            id = R.id.sessionTypeSpinner
            adapter = ArrayAdapter(this@AddSessionActivity, android.R.layout.simple_spinner_dropdown_item,
                resources.getStringArray(R.array.session_types))
            setPadding(dp(12), 0, dp(12), 0)
            typeFrame.addView(this, FrameLayout.LayoutParams(-1, -1))
        }
        val speaker = input(R.string.session_speaker, R.id.sessionSpeakerInput)
        val room = input(R.string.session_room, R.id.sessionRoomInput)
        val description = input(R.string.session_description, R.id.sessionDescriptionInput,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)

        if (savedInstanceState == null && existing != null) {
            name.setText(existing.name); time.setText(existing.time); speaker.setText(existing.speaker)
            room.setText(existing.room); description.setText(existing.description)
            type.setSelection(resources.getStringArray(R.array.session_types).indexOf(existing.type).coerceAtLeast(0))
        }

        button(if (sessionId == 0L) R.string.add_session else R.string.save_changes) {
            name.error = if (name.text.isBlank()) getString(R.string.required_session_name) else null
            time.error = when {
                time.text.isBlank() -> getString(R.string.required_session_time)
                !time.text.toString().trim().matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]")) -> getString(R.string.invalid_time)
                else -> null
            }
            val invalid = listOf(name, time).firstOrNull { it.error != null }
            if (invalid != null) { invalid.requestFocus(); return@button }
            try {
                val session = EventSession(sessionId, eventId, name.text.toString().trim(), time.text.toString().trim(),
                    type.selectedItem.toString(), speaker.text.toString().trim(), room.text.toString().trim(), description.text.toString().trim())
                if (database.saveSession(session)) {
                    Toast.makeText(this, R.string.session_saved, Toast.LENGTH_SHORT).show(); finish()
                } else databaseError()
            } catch (error: SQLiteException) { databaseError() }
        }.id = R.id.saveSessionButton
    }
    override fun onDestroy() { database.close(); super.onDestroy() }
}
