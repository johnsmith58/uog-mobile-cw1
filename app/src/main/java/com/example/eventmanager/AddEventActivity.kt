package com.example.eventmanager

import android.app.DatePickerDialog
import android.os.Bundle
import android.database.sqlite.SQLiteException
import android.widget.Toast
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.time.LocalDate
import java.time.format.DateTimeParseException

class AddEventActivity : AppCompatActivity() {
    private lateinit var database: EventDatabase
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_add_event)
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(R.string.new_event)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val name = findViewById<EditText>(R.id.nameInput)
        val date = findViewById<EditText>(R.id.dateInput)
        val location = findViewById<EditText>(R.id.locationInput)
        val organiser = findViewById<EditText>(R.id.organiserInput)
        val type = findViewById<Spinner>(R.id.typeSpinner)
        val status = findViewById<Spinner>(R.id.statusSpinner)
        database = EventDatabase(this)
        val eventId = intent.getLongExtra("event_id", 0)
        if (eventId != 0L) {
            supportActionBar?.setTitle(R.string.edit_event)
            findViewById<Button>(R.id.submitButton).setText(R.string.save_changes)
            // Only prefill once so rotation does not overwrite unsaved changes.
            if (savedInstanceState == null) {
                val event = try { database.getById(eventId) } catch (error: SQLiteException) { null }
                if (event == null) {
                    Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
                    finish()
                    return
                }
                name.setText(event.name)
                date.setText(event.date.toString())
                location.setText(event.location)
                organiser.setText(event.organiser)
                type.setSelection(resources.getStringArray(R.array.event_types).indexOf(event.type))
                status.setSelection(resources.getStringArray(R.array.event_statuses).indexOf(event.status))
            }
        }

        // Open the calendar at the selected date, or today for a new event.
        date.setOnClickListener {
            val selected = date.text.toString().takeIf { it.isNotBlank() }
                ?.let { LocalDate.parse(it) } ?: LocalDate.now()
            DatePickerDialog(this, { _, year, month, day ->
                date.setText(LocalDate.of(year, month + 1, day).toString())
                date.error = null
            }, selected.year, selected.monthValue - 1, selected.dayOfMonth).show()
        }

        findViewById<Button>(R.id.submitButton).setOnClickListener {
            val fields = listOf(name, date, location, organiser)
            for (field in fields) {
                field.error = if (field.text.toString().isBlank()) getString(R.string.required) else null
            }
            // LocalDate rejects impossible dates, such as February 30.
            val dateText = date.text.toString().trim()
            val parsedDate = try {
                if (dateText.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) LocalDate.parse(dateText) else null
            } catch (error: DateTimeParseException) {
                null
            }
            if (date.error == null && (parsedDate == null || parsedDate.year == 0)) {
                date.error = getString(R.string.invalid_date)
            }
            val invalid = fields.firstOrNull { it.error != null }
            if (invalid != null) {
                invalid.requestFocus()
                return@setOnClickListener
            }
            val event = Event(
                name.text.toString().trim(), parsedDate!!,
                location.text.toString().trim(), organiser.text.toString().trim(),
                type.selectedItem.toString(), status.selectedItem.toString(), eventId
            )
            // New events are inserted; existing IDs update the same database row.
            try {
                if (database.save(event)) {
                    val message = if (eventId == 0L) R.string.event_created else R.string.event_updated
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                    finish()
                } else Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
            } catch (error: SQLiteException) {
                Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
            }
        }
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
