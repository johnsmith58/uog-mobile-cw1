package com.example.eventmanager

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.Instant
import org.json.JSONArray

class EventDatabase(private val context: Context, name: String = "events.db") :
    SQLiteOpenHelper(context, name, null, 5) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                date TEXT NOT NULL,
                location TEXT NOT NULL,
                organiser TEXT NOT NULL,
                type TEXT NOT NULL,
                status TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                contact_email TEXT NOT NULL DEFAULT '',
                contact_phone TEXT NOT NULL DEFAULT '',
                created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
                updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
                deleted_at TEXT,
                cover_image TEXT NOT NULL DEFAULT '',
                gallery_images TEXT NOT NULL DEFAULT '[]'
            )
        """.trimIndent())
        createSessions(db)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    private fun createSessions(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE sessions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            event_id INTEGER NOT NULL REFERENCES events(id) ON DELETE CASCADE,
            name TEXT NOT NULL, time TEXT NOT NULL, type TEXT NOT NULL,
            speaker TEXT NOT NULL DEFAULT '', room TEXT NOT NULL DEFAULT '',
            description TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
            updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
            deleted_at TEXT)""")
        db.execSQL("CREATE INDEX sessions_event_id ON sessions(event_id)")
    }

    // Upgrade older databases without removing events already saved on the device.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            for (column in listOf("description", "contact_email", "contact_phone")) {
                db.execSQL("ALTER TABLE events ADD COLUMN $column TEXT NOT NULL DEFAULT ''")
            }
        }
        if (oldVersion < 3) createSessions(db)
        if (oldVersion < 4) {
            // SQLite cannot add a column with a dynamic default to a populated table.
            // Existing rows receive the migration time; their original times are unknown.
            val now = Instant.now().toString()
            for (table in if (oldVersion < 3) listOf("events") else listOf("events", "sessions")) {
                db.execSQL("ALTER TABLE $table ADD COLUMN created_at TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE $table ADD COLUMN updated_at TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE $table ADD COLUMN deleted_at TEXT")
                db.execSQL("UPDATE $table SET created_at = ?, updated_at = ?", arrayOf(now, now))
            }
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE events ADD COLUMN cover_image TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE events ADD COLUMN gallery_images TEXT NOT NULL DEFAULT '[]'")
        }
    }

    // ContentValues and selection arguments safely handle user-entered text.
    fun save(event: Event): Boolean {
        val db = writableDatabase
        // Keep the duplicate check and write together so another save cannot slip between them.
        db.beginTransaction()

        try {
            if (hasDuplicate(event)) return false
            val values = ContentValues().apply {
                put("name", event.name)
                put("date", event.date.toString())
                put("location", event.location)
                put("organiser", event.organiser)
                put("type", event.type)
                put("status", event.status)
                put("description", event.description)
                put("contact_email", event.contactEmail)
                put("contact_phone", event.contactPhone)
                put("cover_image", event.coverImage)
                put("gallery_images", JSONArray(event.galleryImages).toString())
                put("updated_at", Instant.now().toString())
                if (event.id == 0L) put("created_at", getAsString("updated_at"))
            }

            val saved = if (event.id == 0L) {
                writableDatabase.insertOrThrow("events", null, values) != -1L
            } else {
                db.update("events", values, "id = ? AND deleted_at IS NULL", arrayOf(event.id.toString())) == 1
            }

            db.setTransactionSuccessful()
            return saved
        } finally {
            db.endTransaction()
        }
    }

    fun hasDuplicate(event: Event): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM events WHERE deleted_at IS NULL AND lower(trim(name)) = lower(trim(?)) AND date = ? AND id != ? LIMIT 1",
            arrayOf(event.name, event.date.toString(), event.id.toString())
        ).use { it.moveToFirst() }

    fun getAll(includeDeleted: Boolean = false): List<Event> {
        val events = mutableListOf<Event>()

        readableDatabase.rawQuery("SELECT * FROM events ${if (includeDeleted) "" else "WHERE deleted_at IS NULL"} ORDER BY julianday(created_at) DESC, id DESC", null).use { cursor ->
            while (cursor.moveToNext()) events.add(readEvent(cursor))
        }
        return events
    }

    fun getById(id: Long): Event? {
        readableDatabase.rawQuery("SELECT * FROM events WHERE id = ? AND deleted_at IS NULL", arrayOf(id.toString())).use {
            return if (it.moveToFirst()) readEvent(it) else null
        }
    }

    fun delete(id: Long): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = deletionValues()
            if (db.update("events", values, "id = ? AND deleted_at IS NULL", arrayOf(id.toString())) != 1) return false
            // Soft-delete active children atomically, preserving earlier deletion times.
            db.update("sessions", values, "event_id = ? AND deleted_at IS NULL", arrayOf(id.toString()))
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    private fun deletionValues() = ContentValues().apply {
        val now = Instant.now().toString()
        put("deleted_at", now)
        put("updated_at", now)
    }

    // Empty filters match everything. instr finds partial text; lower ignores letter case.
    // Question marks pass user input safely as values rather than SQL commands.
    fun searchEvents(query: String = "", date: LocalDate? = null, organiser: String = ""): List<Event> {
        val result = mutableListOf<Event>()

        readableDatabase.rawQuery("""SELECT * FROM events WHERE deleted_at IS NULL AND
            (instr(lower(name), lower(?)) > 0 OR instr(lower(description), lower(?)) > 0)
            AND (? = '' OR date = ?) AND instr(lower(organiser), lower(?)) > 0
            ORDER BY julianday(created_at) DESC, id DESC""", arrayOf(query, query, date?.toString() ?: "", date?.toString() ?: "", organiser)).use {
            while (it.moveToNext()) result.add(readEvent(it))
        }

        return result
    }

    fun sessionCount(eventId: Long): Int = readableDatabase.rawQuery(
        "SELECT count(*) FROM sessions WHERE event_id = ? AND deleted_at IS NULL", arrayOf(eventId.toString())
    ).use { it.moveToFirst(); it.getInt(0) }

    // event_id keeps each search limited to the sessions of one selected event.
    fun getSessions(eventId: Long, query: String = "", includeDeleted: Boolean = false): List<EventSession> {
        val result = mutableListOf<EventSession>()

        readableDatabase.rawQuery("""SELECT * FROM sessions WHERE event_id = ?
            ${if (includeDeleted) "" else "AND deleted_at IS NULL"}
            AND (instr(lower(name), lower(?)) > 0 OR instr(lower(description), lower(?)) > 0)
            ORDER BY time, id""", arrayOf(eventId.toString(), query, query)).use { c ->
            fun text(column: String) = c.getString(c.getColumnIndexOrThrow(column))
            while (c.moveToNext()) result.add(EventSession(
                c.getLong(c.getColumnIndexOrThrow("id")), eventId, text("name"), text("time"),
                text("type"), text("speaker"), text("room"), text("description"),
                text("created_at"), text("updated_at"), c.getString(c.getColumnIndexOrThrow("deleted_at"))))
        }

        return result
    }

    fun saveSession(session: EventSession): Boolean {
        // Deleted events cannot receive new or edited sessions.
        if (getById(session.eventId) == null) return false
        val values = ContentValues().apply {
            put("updated_at", Instant.now().toString())
            if (session.id == 0L) put("created_at", getAsString("updated_at"))
            put("event_id", session.eventId); put("name", session.name); put("time", session.time)
            put("type", session.type); put("speaker", session.speaker); put("room", session.room)
            put("description", session.description)
        }

        val saved = if (session.id == 0L) writableDatabase.insertOrThrow("sessions", null, values) > 0
        else writableDatabase.update("sessions", values, "id = ? AND event_id = ? AND deleted_at IS NULL",
            arrayOf(session.id.toString(), session.eventId.toString())) == 1
        return saved
    }

    fun deleteSession(id: Long, eventId: Long): Boolean {
        val deleted = writableDatabase.update("sessions", deletionValues(), "id = ? AND event_id = ? AND deleted_at IS NULL",
            arrayOf(id.toString(), eventId.toString())) == 1
        return deleted
    }

    private fun readEvent(cursor: Cursor): Event {
        fun text(column: String) = cursor.getString(cursor.getColumnIndexOrThrow(column))

        return Event(
            text("name"), LocalDate.parse(text("date")), text("location"),
            text("organiser"), text("type"), text("status"),
            cursor.getLong(cursor.getColumnIndexOrThrow("id")),
            text("description"), text("contact_email"), text("contact_phone"),
            text("created_at"), text("updated_at"), cursor.getString(cursor.getColumnIndexOrThrow("deleted_at")),
            text("cover_image"), JSONArray(text("gallery_images")).let { images ->
                List(images.length()) { images.getString(it) }
            }
        )
    }
}
