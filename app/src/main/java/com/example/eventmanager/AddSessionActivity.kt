package com.example.eventmanager

import android.app.TimePickerDialog
import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale

class AddSessionActivity : AppCompatActivity() {
    private lateinit var database: EventDatabase
    private lateinit var nameInput: EditText
    private lateinit var timeInput: EditText
    private lateinit var typeSpinner: Spinner
    private lateinit var speakerInput: EditText
    private lateinit var roomInput: EditText
    private lateinit var descriptionInput: EditText
    private var eventId = 0L
    private var sessionId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_add_session)
        database = EventDatabase(this)
        eventId = intent.getLongExtra("event_id", 0)
        sessionId = intent.getLongExtra("session_id", 0)
        setupToolbar()
        connectViews()

        // Android restores the inputs after rotation. Only load saved values the first time.
        if (savedInstanceState == null) loadSession()
        timeInput.setOnClickListener { showTimePicker() }
        findViewById<Button>(R.id.saveSessionButton).setOnClickListener { saveSession() }
    }

    private fun setupToolbar() {
        setSupportActionBar(findViewById(R.id.toolbar))

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(if (sessionId == 0L) R.string.add_session_title else R.string.edit_session)

        // Keep the form above the system bars and keyboard, like the Add Event page.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun connectViews() {
        nameInput = findViewById(R.id.sessionNameInput)
        timeInput = findViewById(R.id.sessionTimeInput)
        typeSpinner = findViewById(R.id.sessionTypeSpinner)
        speakerInput = findViewById(R.id.sessionSpeakerInput)
        roomInput = findViewById(R.id.sessionRoomInput)
        descriptionInput = findViewById(R.id.sessionDescriptionInput)

        findViewById<TextView>(R.id.sessionIdText).text = if (sessionId == 0L) {
            getString(R.string.generated_session_id)
        } else {
            getString(R.string.session_id_value, sessionId)
        }
        if (sessionId != 0L) findViewById<Button>(R.id.saveSessionButton).setText(R.string.save_changes)
    }

    // A session belongs to one event. Check the parent, then fill the form when editing.
    private fun loadSession() {
        try {
            if (database.getById(eventId) == null) {
                showDatabaseError()
                finish()
                return
            }
            if (sessionId == 0L) return
            val session = database.getSessions(eventId).find { it.id == sessionId }
            if (session == null) {
                showDatabaseError()
                finish()
                return
            }

            nameInput.setText(session.name)
            timeInput.setText(session.time)
            speakerInput.setText(session.speaker)
            roomInput.setText(session.room)
            descriptionInput.setText(session.description)

            val types = resources.getStringArray(R.array.session_types)
            typeSpinner.setSelection(types.indexOf(session.type).coerceAtLeast(0))
        } catch (error: SQLiteException) {
            showDatabaseError()
            finish()
        }
    }

    private fun showTimePicker() {
        // Reopen at the entered time; use 09:00 when the field is empty.
        val parts = timeInput.text.toString().split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
        val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0

        TimePickerDialog(this, { _, selectedHour, selectedMinute ->
            timeInput.setText(String.format(Locale.ROOT, "%02d:%02d", selectedHour, selectedMinute))
            timeInput.error = null
        }, hour, minute, true).show()
    }

    private fun validateInputs(): Boolean {
        nameInput.error = if (nameInput.text.isBlank()) getString(R.string.required_session_name) else null

        val time = timeInput.text.toString().trim()

        // The pattern accepts hours 00–23 and minutes 00–59.
        timeInput.error = when {
            time.isEmpty() -> getString(R.string.required_session_time)
            !time.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]")) -> getString(R.string.invalid_time)
            else -> null
        }
        if (nameInput.error != null) {
            nameInput.requestFocus()
            return false
        }
        return timeInput.error == null
    }

    private fun saveSession() {
        if (!validateInputs()) return

        val session = EventSession(
            id = sessionId,
            eventId = eventId,
            name = nameInput.text.toString().trim(),
            time = timeInput.text.toString().trim(),
            type = typeSpinner.selectedItem.toString(),
            speaker = speakerInput.text.toString().trim(),
            room = roomInput.text.toString().trim(),
            description = descriptionInput.text.toString().trim()
        )
        fun optional(value: String) = value.ifEmpty { getString(R.string.not_provided) }
        AlertDialog.Builder(this)
            .setTitle(R.string.review_session)
            .setMessage(getString(R.string.review_session_details,
                session.name, session.time, session.type,
                optional(session.speaker), optional(session.room), optional(session.description)))
            .setNegativeButton(R.string.edit, null)
            .setPositiveButton(R.string.confirm_save) { _, _ -> persistSession(session) }
            .show()
    }

    private fun persistSession(session: EventSession) {
        try {
            // Only confirmation writes to SQLite; Edit keeps all entered values.
            // ID 0 inserts a session; an existing ID updates the same session.
            if (database.saveSession(session)) {
                val message = if (sessionId == 0L) R.string.session_saved else R.string.session_updated
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                finish()
            } else {
                showDatabaseError()
            }
        } catch (error: SQLiteException) {
            showDatabaseError()
        }
    }

    private fun showDatabaseError() {
        Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onDestroy() {
        database.close()
        super.onDestroy()
    }
}
