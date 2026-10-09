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
    fun eventsPersistAfterInsertUpdateAndDelete() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "events-test-${System.nanoTime()}.db"
        val original = Event("O'Brien's seminar", LocalDate.of(2028, 2, 29),
            "Hall A", "Students' Union", "Seminar", "Upcoming")
        try {
            EventDatabase(context, databaseName).use { db ->
                assertTrue(db.save(original))
                assertTrue(db.save(original.copy(name = "Second event")))
            }
            var id = 0L
            EventDatabase(context, databaseName).use { db ->
                val events = db.getAll()
                assertEquals(2, events.size)
                val saved = events.first { it.name == original.name }
                id = saved.id
                assertTrue(id > 0)
                assertEquals(original.copy(id = id), saved)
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
