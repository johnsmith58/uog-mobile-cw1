package com.example.eventmanager

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class EventDatabaseTest {
    @Test
    fun timestampsAndSoftDeletesPreserveRecords() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filename = "soft-delete-${System.nanoTime()}.db"
        try {
            EventDatabase(context, filename).use { db ->
                val original = Event("History", LocalDate.of(2028, 5, 18), "Hall", "Union", "Social")
                assertTrue(db.save(original))
                val event = db.getAll().single()
                assertNotNull(event.createdAt)
                assertEquals(event.createdAt, event.updatedAt)
                assertNull(event.deletedAt)
                // Use an old known update time to avoid depending on clock resolution.
                db.writableDatabase.execSQL("UPDATE events SET updated_at = '2000-01-01T00:00:00Z' WHERE id = ?", arrayOf(event.id))
                assertTrue(db.save(event.copy(name = "Edited")))
                val edited = db.getById(event.id)!!
                assertEquals(event.createdAt, edited.createdAt)
                assertNotEquals("2000-01-01T00:00:00Z", edited.updatedAt)
                assertTrue(db.saveSession(EventSession(eventId = event.id, name = "First", time = "09:00", type = "Keynote")))
                assertTrue(db.saveSession(EventSession(eventId = event.id, name = "Second", time = "10:00", type = "Keynote")))
                val session = db.getSessions(event.id).first()
                assertNotNull(session.createdAt)
                assertTrue(db.saveSession(session.copy(name = "Updated")))
                assertEquals(session.createdAt, db.getSessions(event.id).first().createdAt)
                assertTrue(db.deleteSession(session.id, event.id))
                val deletedSession = db.getSessions(event.id, includeDeleted = true).first()
                assertNotNull(deletedSession.deletedAt)
                assertEquals(deletedSession.deletedAt, deletedSession.updatedAt)
                assertFalse(db.saveSession(session))
                assertTrue(db.delete(event.id))
                assertFalse(db.delete(event.id))
                assertNull(db.getById(event.id))
                assertTrue(db.getAll().isEmpty())
                assertTrue(db.searchEvents().isEmpty())
                assertEquals(0, db.sessionCount(event.id))
                assertTrue(db.getSessions(event.id).isEmpty())
                val deleted = db.getAll(includeDeleted = true).single()
                assertEquals(event.createdAt, deleted.createdAt)
                assertNotNull(deleted.deletedAt)
                assertEquals(deleted.deletedAt, deleted.updatedAt)
                val sessions = db.getSessions(event.id, includeDeleted = true)
                assertEquals(2, sessions.size)
                assertTrue(sessions.all { it.deletedAt != null })
                assertEquals(deletedSession.deletedAt, sessions.first().deletedAt)
                assertFalse(db.save(event))
                assertFalse(db.saveSession(session.copy(id = 0)))
                assertTrue(db.save(original.copy(name = "Edited")))
            }
        } finally { context.deleteDatabase(filename) }
    }

    @Test
    fun eventsPersistAfterInsertUpdateAndDelete() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "events-test-${System.nanoTime()}.db"
        val original = Event("O'Brien's seminar", LocalDate.of(2028, 2, 29),
            "Hall A", "Students' Union", "Seminar", "Upcoming", description = "A student seminar",
            contactEmail = "hello@example.com", contactPhone = "+95 9123456789")
        try {
            EventDatabase(context, databaseName).use { db ->
                assertTrue(db.save(original))
                assertFalse(db.save(original.copy(name = "  O'Brien's seminar  ")))
                assertTrue(db.save(original.copy(name = "Second event")))
            }
            var id = 0L
            EventDatabase(context, databaseName).use { db ->
                val events = db.getAll()
                assertEquals(2, events.size)
                val saved = events.first { it.name == original.name }
                id = saved.id
                assertTrue(id > 0)
                assertTrue(db.save(saved))
                assertFalse(db.save(saved.copy(name = "Second event")))
                assertEquals(original.copy(id = id, createdAt = saved.createdAt, updatedAt = saved.updatedAt), saved)
                assertTrue(db.save(saved.copy(name = "Updated", status = "Completed")))
            }
            EventDatabase(context, databaseName).use { db ->
                assertEquals("Completed", db.getById(id)?.status)
                assertEquals("Updated", db.getById(id)?.name)
                assertEquals(2, db.getAll().size)
                assertTrue(db.delete(id))
            }
            EventDatabase(context, databaseName).use { db ->
                assertNull(db.getById(id))
                assertEquals("Second event", db.getAll().single().name)
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
