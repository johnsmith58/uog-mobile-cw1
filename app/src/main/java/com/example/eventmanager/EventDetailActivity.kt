package com.example.eventmanager

import android.content.Intent
import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import java.time.format.DateTimeFormatter

class EventDetailActivity : EventScreenActivity() {
    private lateinit var database: EventDatabase
    private lateinit var title: TextView
    private lateinit var eventType: TextView
    private lateinit var eventStatus: TextView
    private lateinit var eventDate: TextView
    private lateinit var eventLocation: TextView
    private lateinit var organiser: TextView
    private lateinit var email: TextView
    private lateinit var phone: TextView
    private lateinit var details: TextView
    private lateinit var count: TextView
    private lateinit var sessions: LinearLayout
    private var query = ""
    private var eventId = 0L
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        screen(R.string.event_details)

        eventId = intent.getLongExtra("event_id", 0)

        database = EventDatabase(this)

        val badges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        content.addView(badges, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        fun badge() = TextView(this).apply {
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setBackgroundResource(R.drawable.badge_background)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            badges.addView(this, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }

        eventType = badge()
        eventStatus = badge()
        title = label("", true).apply { textSize = 24f }
        eventDate = iconLabel("", R.drawable.ic_calendar)
        eventLocation = iconLabel("", R.drawable.ic_location)

        label(getString(R.string.about_event), true)

        val about = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.input_background)
            setPadding(dp(16), dp(4), dp(16), dp(16))
        }

        content.addView(about, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        details = label("", parent = about).apply {
            id = R.id.fullEventDetails; textSize = 15f; setLineSpacing(dp(5).toFloat(), 1f)
        }
        organiser = iconLabel("", R.drawable.ic_person, about)
        email = iconLabel("", R.drawable.ic_email, about)
        phone = iconLabel("", R.drawable.ic_phone, about)
        val sessionHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        content.addView(sessionHeader, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })

        label(getString(R.string.sessions), true, sessionHeader).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }

        button(R.string.add_session, sessionHeader) {
            startActivity(Intent(this, AddSessionActivity::class.java).putExtra("event_id", eventId))
        }.apply {
            id = R.id.addSessionButton
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(8) }
            cornerRadius = dp(10)
        }

        count = label("")

        input(R.string.search_sessions, R.id.sessionSearchInput, showLabel = false).apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0)
            compoundDrawablePadding = dp(10)
        }.doAfterTextChanged {
            query = it.toString().trim(); loadSessions()
        }
        sessions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(sessions)
    }
    override fun onResume() {
        super.onResume()
        try {
            val event = database.getById(eventId)
            if (event == null) { finish(); return }
            fun optional(value: String) = value.ifEmpty { getString(R.string.not_provided) }
            title.text = event.name
            EventBadges.bind(eventType, eventStatus, event)
            eventDate.text = event.date.format(DateTimeFormatter.ofPattern("EEE, dd MMM uuuu"))
            eventLocation.text = event.location
            details.text = optional(event.description)
            organiser.text = getString(R.string.organised_by_value, event.organiser)
            email.text = getString(R.string.email_value, optional(event.contactEmail))
            phone.text = getString(R.string.phone_value, optional(event.contactPhone))
            loadSessions()
        } catch (error: SQLiteException) { databaseError() }
    }
    private fun loadSessions() {
        if (!::sessions.isInitialized) return
        try {
            val found = database.getSessions(eventId, query)

            count.text = getString(R.string.session_result_count, found.size, database.sessionCount(eventId))
            sessions.removeAllViews()

            if (found.isEmpty()) label(getString(R.string.empty_sessions), parent = sessions)

            for (session in found) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.input_background)
                    setPadding(dp(16), dp(8), dp(16), dp(12))
                }
                sessions.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
                val summary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

                card.addView(summary)
                val timeBadge = TextView(this).apply {
                    text = session.time
                    textSize = 12f
                    gravity = android.view.Gravity.CENTER
                    setTextColor(android.graphics.Color.parseColor("#345BFF"))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setBackgroundResource(R.drawable.date_background)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_time, 0, 0)
                    compoundDrawablePadding = dp(4)
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                }
                summary.addView(timeBadge, LinearLayout.LayoutParams(dp(56), -2).apply { topMargin = dp(8); marginEnd = dp(12) })

                val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                summary.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
                label(session.name, true, info).apply { textSize = 16f }
                label(session.type.uppercase(java.util.Locale.getDefault()), parent = info).apply {
                    textSize = 11f; setTextColor(android.graphics.Color.parseColor("#345BFF"))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }

                val speakerRoom = listOf(session.speaker, session.room).filter { it.isNotBlank() }.joinToString(" · ")

                if (speakerRoom.isNotEmpty()) label(speakerRoom, parent = info)

                if (session.description.isNotEmpty()) label(session.description, parent = info)

                card.contentDescription = getString(R.string.session_id_value, session.id)

                card.addView(android.view.View(this).apply { setBackgroundColor(getColor(R.color.border)) },
                    LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(12) })

                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                card.addView(actions)
                button(R.string.edit, actions) {
                    startActivity(Intent(this, AddSessionActivity::class.java)
                        .putExtra("event_id", eventId).putExtra("session_id", session.id))
                }.apply {
                    sessionActionStyle(this, R.drawable.ic_edit, false)
                }
                button(R.string.delete, actions) {
                    AlertDialog.Builder(this).setTitle(R.string.delete_session)
                        .setMessage(getString(R.string.delete_question, session.name))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.delete) { _, _ ->
                            try {
                                if (database.deleteSession(session.id, eventId)) loadSessions() else databaseError()
                            } catch (error: SQLiteException) { databaseError() }
                        }.show()
                }.apply {
                    sessionActionStyle(this, R.drawable.ic_delete, true)
                }
            }
        } catch (error: SQLiteException) { databaseError() }
    }
    private fun iconLabel(text: String, icon: Int, parent: LinearLayout = content): TextView =
        label(text, parent = parent).apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
            compoundDrawablePadding = dp(10)
        }

    private fun sessionActionStyle(button: com.google.android.material.button.MaterialButton, icon: Int, delete: Boolean) {
        val color = android.graphics.Color.parseColor(if (delete) "#C90040" else "#334155")
        button.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                topMargin = dp(10)
                if (delete) marginStart = dp(8)
            }
            minWidth = 0
            setPadding(dp(6), 0, dp(6), 0)
            textSize = 14f
            cornerRadius = dp(8)
            setTextColor(color)
            backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor(if (delete) "#FFF1F3" else "#F0F4F8"))
            setIconResource(icon)
            iconTint = android.content.res.ColorStateList.valueOf(color)
            iconSize = dp(16)
            iconPadding = dp(6)
            iconGravity = com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, R.string.edit).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(0, 2, 1, R.string.delete).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }
    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        1 -> { startActivity(Intent(this, AddEventActivity::class.java).putExtra("event_id", eventId)); true }
        2 -> {
            AlertDialog.Builder(this).setTitle(R.string.delete_event)
                .setMessage(R.string.delete_event_sessions).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    try { if (database.delete(eventId)) finish() else databaseError() }
                    catch (error: SQLiteException) { databaseError() }
                }.show(); true
        }
        else -> super.onOptionsItemSelected(item)
    }
    override fun onDestroy() { database.close(); super.onDestroy() }
}
