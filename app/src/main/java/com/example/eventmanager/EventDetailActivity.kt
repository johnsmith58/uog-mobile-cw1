package com.example.eventmanager

import android.content.Intent
import android.content.ActivityNotFoundException
import android.provider.CalendarContract
import java.time.ZoneId
import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import java.time.format.DateTimeFormatter
import java.util.Locale

class EventDetailActivity : AppCompatActivity() {
    private lateinit var database: EventDatabase
    private var eventId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_event_detail)
        database = EventDatabase(this)
        eventId = intent.getLongExtra("event_id", 0)
        setupToolbar()
        findViewById<Button>(R.id.addToCalendarButton).setOnClickListener { addToCalendar() }
        findViewById<Button>(R.id.addSessionButton).setOnClickListener {
            startActivity(Intent(this, AddSessionActivity::class.java).putExtra("event_id", eventId))
        }
        // Search only sessions belonging to the selected event.
        findViewById<EditText>(R.id.sessionSearchInput).doAfterTextChanged {
            loadSessions()
        }
    }

    private fun setupToolbar() {
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setTitle(R.string.event_details)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh after returning from either the event form or the session form.
        loadEvent()
        if (!isFinishing) loadSessions()
    }

    private fun loadEvent() {
        try {
            val event = database.getById(eventId)
            if (event == null) {
                finish()
                return
            }
            val cover = findViewById<ImageView>(R.id.detailCoverImage)
            cover.visibility = if (event.coverImage.isEmpty()) View.GONE else View.VISIBLE
            EventPhotos.show(cover, event.coverImage)
            cover.setOnClickListener { openPhotos(listOf(event.coverImage), 0) }
            val gallery = findViewById<LinearLayout>(R.id.detailGallery)
            gallery.removeAllViews()
            val galleryVisibility = if (event.galleryImages.isEmpty()) View.GONE else View.VISIBLE
            findViewById<View>(R.id.detailGalleryTitle).visibility = galleryVisibility
            findViewById<View>(R.id.detailGalleryScroll).visibility = galleryVisibility
            event.galleryImages.forEachIndexed { index, name ->
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = getDrawable(R.drawable.input_background)
                    clipToOutline = true
                    contentDescription = getString(R.string.gallery_photo_description, index + 1)
                }
                gallery.addView(image, LinearLayout.LayoutParams((160 * resources.displayMetrics.density).toInt(), -1).apply {
                    marginEnd = (8 * resources.displayMetrics.density).toInt()
                })
                EventPhotos.show(image, name)
                image.setOnClickListener { openPhotos(event.galleryImages, index) }
            }
            findViewById<TextView>(R.id.detailEventName).text = event.name
            EventBadges.bind(findViewById(R.id.detailEventType), findViewById(R.id.detailEventStatus), event)
            findViewById<TextView>(R.id.detailEventDate).text =
                event.date.format(DateTimeFormatter.ofPattern("EEE, dd MMM uuuu"))
            findViewById<TextView>(R.id.detailEventLocation).text = event.location
            findViewById<TextView>(R.id.fullEventDetails).text = optionalValue(event.description)
            findViewById<TextView>(R.id.detailEventOrganiser).text = getString(R.string.organised_by_value, event.organiser)
            findViewById<TextView>(R.id.detailEventEmail).text = getString(R.string.email_value, optionalValue(event.contactEmail))
            findViewById<TextView>(R.id.detailEventPhone).text = getString(R.string.phone_value, optionalValue(event.contactPhone))
        } catch (error: SQLiteException) {
            showDatabaseError()
        }
    }

    private fun addToCalendar() {
        val event = try { database.getById(eventId) } catch (error: SQLiteException) {
            showDatabaseError()
            return
        } ?: return
        // The calendar insert editor displays the supplied instants in the phone's
        // timezone. Keep both endpoints inside the selected day so its inclusive
        // end-date field does not show the following day. The editor handles storage.
        val zone = ZoneId.systemDefault()
        val start = event.date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = event.date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val details = listOf(
            event.description,
            getString(R.string.organised_by_value, event.organiser),
            if (event.contactEmail.isBlank()) "" else getString(R.string.email_value, event.contactEmail),
            if (event.contactPhone.isBlank()) "" else getString(R.string.phone_value, event.contactPhone)
        ).filter { it.isNotBlank() }.joinToString("\n\n")
        val calendar = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, event.name)
            putExtra(CalendarContract.Events.EVENT_LOCATION, event.location)
            putExtra(CalendarContract.Events.DESCRIPTION, details)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
        }
        try {
            // Let the calendar app ask the user to review and save the entry.
            startActivity(calendar)
        } catch (error: ActivityNotFoundException) {
            Toast.makeText(this, R.string.calendar_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun openPhotos(images: List<String>, position: Int) {
        startActivity(Intent(this, PhotoViewerActivity::class.java)
            .putStringArrayListExtra("images", ArrayList(images))
            .putExtra("position", position))
    }

    private fun optionalValue(value: String): String {
        return if (value.isBlank()) getString(R.string.not_provided) else value
    }

    private fun loadSessions() {
        try {
            val query = findViewById<EditText>(R.id.sessionSearchInput).text.toString().trim()
            val sessions = database.getSessions(eventId, query)
            findViewById<TextView>(R.id.sessionCountText).text =
                getString(R.string.session_result_count, sessions.size, database.sessionCount(eventId))
            findViewById<TextView>(R.id.emptySessionsText).visibility =
                if (sessions.isEmpty()) View.VISIBLE else View.GONE

            // Clear old cards, then inflate one XML item for each matching session.
            val sessionList = findViewById<LinearLayout>(R.id.sessionList)
            sessionList.removeAllViews()
            for (session in sessions) {
                val card = layoutInflater.inflate(R.layout.item_session, sessionList, false)
                bindSessionCard(card, session)
                sessionList.addView(card)
            }
        } catch (error: SQLiteException) {
            showDatabaseError()
        }
    }

    // Fill an XML card with database values and connect its two action buttons.
    private fun bindSessionCard(card: View, session: EventSession) {
        card.contentDescription = getString(R.string.session_id_value, session.id)
        card.findViewById<TextView>(R.id.sessionTime).text = session.time
        card.findViewById<TextView>(R.id.sessionName).text = session.name
        card.findViewById<TextView>(R.id.sessionType).text = session.type.uppercase(Locale.getDefault())

        val speakerRoom = listOf(session.speaker, session.room).filter { it.isNotBlank() }.joinToString(" · ")

        card.findViewById<TextView>(R.id.sessionSpeakerRoom).apply {
            text = speakerRoom
            visibility = if (speakerRoom.isEmpty()) View.GONE else View.VISIBLE
        }
        card.findViewById<TextView>(R.id.sessionDescription).apply {
            text = session.description
            visibility = if (session.description.isEmpty()) View.GONE else View.VISIBLE
        }
        card.findViewById<Button>(R.id.editSessionButton).setOnClickListener {
            startActivity(Intent(this, AddSessionActivity::class.java)
                .putExtra("event_id", eventId).putExtra("session_id", session.id))
        }
        card.findViewById<Button>(R.id.deleteSessionButton).setOnClickListener {
            confirmDeleteSession(session)
        }
    }

    private fun confirmDeleteSession(session: EventSession) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_session)
            .setMessage(getString(R.string.delete_question, session.name))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                try {
                    if (database.deleteSession(session.id, eventId)) {
                        loadSessions()
                        Toast.makeText(this, R.string.session_deleted, Toast.LENGTH_SHORT).show()
                    } else showDatabaseError()
                } catch (error: SQLiteException) {
                    showDatabaseError()
                }
            }.show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_event_detail, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.actionEditEvent -> startActivity(Intent(this, AddEventActivity::class.java).putExtra("event_id", eventId))
            R.id.actionDeleteEvent -> confirmDeleteEvent()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun confirmDeleteEvent() {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_event)
            .setMessage(R.string.delete_event_sessions)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                try {
                    // The database soft-deletes the event and its sessions together.
                    if (database.delete(eventId)) {
                        setResult(RESULT_OK, Intent().putExtra("event_deleted", true))
                        finish()
                    } else showDatabaseError()
                } catch (error: SQLiteException) {
                    showDatabaseError()
                }
            }.show()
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
