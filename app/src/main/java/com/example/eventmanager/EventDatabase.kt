package com.example.eventmanager

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

class EventDatabase(context: Context, name: String = "events.db") :
    SQLiteOpenHelper(context, name, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                date TEXT NOT NULL,
                location TEXT NOT NULL,
                organiser TEXT NOT NULL,
                type TEXT NOT NULL,
                status TEXT NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Add migrations here if a future version changes the table.
    }

    // ContentValues and selection arguments safely handle user-entered text.
    fun save(event: Event): Boolean {
        val values = ContentValues().apply {
            put("name", event.name)
            put("date", event.date.toString())
            put("location", event.location)
            put("organiser", event.organiser)
            put("type", event.type)
            put("status", event.status)
        }
        return if (event.id == 0L) {
            writableDatabase.insertOrThrow("events", null, values) != -1L
        } else {
            writableDatabase.update("events", values, "id = ?", arrayOf(event.id.toString())) == 1
        }
    }

    fun getAll(): List<Event> {
        val events = mutableListOf<Event>()
        readableDatabase.rawQuery("SELECT * FROM events ORDER BY id DESC", null).use { cursor ->
            while (cursor.moveToNext()) events.add(readEvent(cursor))
        }
        return events
    }

    fun getById(id: Long): Event? {
        readableDatabase.rawQuery("SELECT * FROM events WHERE id = ?", arrayOf(id.toString())).use {
            return if (it.moveToFirst()) readEvent(it) else null
        }
    }

    fun delete(id: Long): Boolean =
        writableDatabase.delete("events", "id = ?", arrayOf(id.toString())) == 1

    private fun readEvent(cursor: Cursor): Event {
        fun text(column: String) = cursor.getString(cursor.getColumnIndexOrThrow(column))
        return Event(
            text("name"), LocalDate.parse(text("date")), text("location"),
            text("organiser"), text("type"), text("status"),
            cursor.getLong(cursor.getColumnIndexOrThrow("id"))
        )
    }
}
