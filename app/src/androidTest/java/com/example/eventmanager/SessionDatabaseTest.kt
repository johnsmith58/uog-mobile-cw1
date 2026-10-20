package com.example.eventmanager

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class SessionDatabaseTest {
    @Test fun searchLinkUpdateAndCascade() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filename = "sessions-${System.nanoTime()}.db"
        try {
            EventDatabase(context, filename).use { db ->
                db.save(Event("Design Summit", LocalDate.of(2028, 5, 18), "Hall", "Design Circle", "Conference",
                    description = "Inclusive products"))
                db.save(Event("Community", LocalDate.of(2028, 6, 2), "Garden", "Union", "Social"))
                val event = db.searchEvents("des").single()
                val other = db.searchEvents("community").single()
                assertEquals(event.id, db.searchEvents("products").single().id)
                assertEquals(1, db.searchEvents("", event.date, "circle").size)
                assertTrue(db.searchEvents("", other.date, "circle").isEmpty())
                assertTrue(db.saveSession(EventSession(eventId = event.id, name = "Opening", time = "09:30",
                    type = "Keynote", description = "Inclusive research", speaker = "Maya", room = "Main stage")))
                assertTrue(db.saveSession(EventSession(eventId = event.id, name = "Panel", time = "11:00", type = "Panel Discussion")))
                val saved = db.getSessions(event.id, "research").single()
                assertTrue(saved.id > 0)
                assertEquals(2, db.sessionCount(event.id))
                assertTrue(db.getSessions(other.id).isEmpty())
                assertTrue(db.saveSession(saved.copy(name = "Updated opening", room = "Room 2")))
                assertEquals("Room 2", db.getSessions(event.id, "updated").single().room)
                assertTrue(db.deleteSession(saved.id, event.id))
                assertEquals(1, db.sessionCount(event.id))
                assertTrue(db.delete(event.id))
                assertEquals(0, db.sessionCount(event.id))
                assertNotNull(db.getById(other.id))
            }
        } finally { context.deleteDatabase(filename) }
    }

    @Test fun migrateVersionThreePreservesEventsAndSessions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filename = "migration-v3-${System.nanoTime()}.db"
        try {
            EventDatabase(context, filename).use { db ->
                db.save(Event("Legacy", LocalDate.of(2028, 5, 18), "Hall", "Union", "Social"))
                db.saveSession(EventSession(eventId = db.getAll().single().id, name = "Legacy session", time = "12:00", type = "Networking"))
            }
            context.openOrCreateDatabase(filename, 0, null).use { db ->
                // Rebuild the tables as the version 3 schema, retaining their records.
                db.execSQL("PRAGMA foreign_keys = OFF")
                for (table in listOf("events", "sessions")) {
                    val columns = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                        buildList {
                            while (c.moveToNext()) {
                                val column = c.getString(c.getColumnIndexOrThrow("name"))
                                if (column !in listOf("created_at", "updated_at", "deleted_at", "cover_image", "gallery_images")) add(column)
                            }
                        }.joinToString(",")
                    }
                    db.execSQL("CREATE TABLE legacy_$table AS SELECT $columns FROM $table")
                    db.execSQL("DROP TABLE $table")
                    db.execSQL("ALTER TABLE legacy_$table RENAME TO $table")
                }
                db.version = 3
            }
            EventDatabase(context, filename).use { db ->
                val event = db.getAll().single()
                val session = db.getSessions(event.id).single()
                assertEquals("Legacy", event.name)
                assertEquals("Legacy session", session.name)
                assertFalse(event.createdAt.isNullOrEmpty())
                assertEquals(event.createdAt, event.updatedAt)
                assertEquals(event.createdAt, session.createdAt)
                assertNull(event.deletedAt)
                assertNull(session.deletedAt)
                assertTrue(db.delete(event.id))
            }
        } finally { context.deleteDatabase(filename) }
    }

    @Test fun migrateExistingEventsWithoutDataLoss() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filename = "migration-${System.nanoTime()}.db"
        try {
            context.openOrCreateDatabase(filename, 0, null).use { db ->
                db.execSQL("""CREATE TABLE events(id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL, date TEXT NOT NULL, location TEXT NOT NULL,
                    organiser TEXT NOT NULL, type TEXT NOT NULL, status TEXT NOT NULL)""")
                db.execSQL("INSERT INTO events(name,date,location,organiser,type,status) VALUES('Original','2028-05-18','Hall','Union','Social','Upcoming')")
                db.version = 1
            }
            EventDatabase(context, filename).use { db ->
                val event = db.getAll().single()
                assertEquals("Original", event.name)
                assertEquals("", event.description)
                assertEquals("", event.contactEmail)
                assertTrue(db.saveSession(EventSession(eventId = event.id, name = "New session", time = "12:00", type = "Networking")))
                assertEquals(1, db.sessionCount(event.id))
            }
        } finally { context.deleteDatabase(filename) }
    }
}
