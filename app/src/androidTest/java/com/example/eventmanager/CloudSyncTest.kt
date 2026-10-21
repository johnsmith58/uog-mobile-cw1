package com.example.eventmanager

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.net.ServerSocket
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class CloudSyncTest {
    @Test fun uploadResponseAcceptsJsonAfterPhpWarning() {
        for (prefix in listOf("", "\uFEFF", "<br /><b>Warning</b>: headers already sent<br />\n")) {
            assertTrue(CloudApi.parseUploadResponse(prefix + "{\"success\":true}").getBoolean("success"))
        }
        assertFalse(CloudApi.parseUploadResponse("{\"success\":false}").getBoolean("success"))
    }

    @Test fun uploadResponseRejectsMissingAcknowledgement() {
        for (response in listOf("", "<br />PHP error", "{}", "{\"success\":true}garbage")) {
            try {
                CloudApi.parseUploadResponse(response)
                fail("Invalid response must fail: $response")
            } catch (_: IOException) { }
        }
    }

    @Test fun uploadUsesPostAndJson() {
        fakeServer(listOf(200)) { api, requests ->
            api.uploadAll(snapshot(event(2, "Original")))
            assertEquals("POST /upload.php HTTP/1.1", requests.single().first)
            assertEquals("Original", JSONObject(requests.single().second).getJSONArray("events").getJSONObject(0).getString("name"))
        }
    }

    @Test fun serverErrorsDoNotCountAsSuccess() {
        fakeServer(listOf(500)) { api, _ ->
            try {
                api.uploadAll(snapshot(event(2, "Original")))
                fail("HTTP 500 must fail the upload")
            } catch (expected: IOException) { }
        }
    }

    @Test fun sqliteSnapshotIncludesOptionalFieldsAndSessions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "cloud-snapshot-${System.nanoTime()}.db"
        try {
            EventDatabase(context, name).use { db ->
                db.save(Event("Design", LocalDate.of(2028, 5, 18), "Hall", "Union", "Conference",
                    description = "Details", contactEmail = "hello@example.com", contactPhone = "+95 9123456789"))
                db.saveSession(EventSession(eventId = db.getAll().single().id, name = "Opening", time = "09:30", type = "Keynote"))
            }
            val event = CloudSync.createSnapshot(context, name).getJSONArray("events").getJSONObject(0)
            assertEquals("2028-05-18", event.getString("date"))
            assertEquals("hello@example.com", event.getString("contact_email"))
            assertEquals("+95 9123456789", event.getString("contact_phone"))
            assertEquals("Details", event.getString("description"))
            assertEquals("Opening", event.getJSONArray("sessions").getJSONObject(0).getString("name"))
        } finally { context.deleteDatabase(name) }
    }

    @Test fun uploadSnapshotKeepsDeletedRecordsAndTimestamps() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "deleted-snapshot-${System.nanoTime()}.db"
        try {
            EventDatabase(context, name).use { db ->
                db.save(Event("Deleted", LocalDate.of(2028, 5, 18), "Hall", "Union", "Social"))
                val id = db.getAll().single().id
                db.saveSession(EventSession(eventId = id, name = "Deleted session", time = "09:00", type = "Keynote"))
                db.delete(id)
            }
            val event = CloudSync.createSnapshot(context, name).getJSONArray("events").getJSONObject(0)
            val session = event.getJSONArray("sessions").getJSONObject(0)
            for (record in listOf(event, session)) {
                assertFalse(record.isNull("created_at"))
                assertFalse(record.isNull("updated_at"))
                assertFalse(record.isNull("deleted_at"))
                assertEquals(record.getString("deleted_at"), record.getString("updated_at"))
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun uploadFormatsTimestampsForMysqlAndPreservesNullDeletion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "mysql-timestamps-${System.nanoTime()}.db"
        try {
            EventDatabase(context, name).use { db ->
                db.save(Event("Timestamp", LocalDate.of(2028, 5, 18), "Hall", "Union", "Social"))
                db.saveSession(EventSession(eventId = db.getAll().single().id, name = "Session", time = "09:00", type = "Keynote"))
                for (table in listOf("events", "sessions")) {
                    db.writableDatabase.execSQL("UPDATE $table SET created_at = ?, updated_at = ?",
                        arrayOf("2026-10-20T13:00:00.123456789Z", "2026-10-20T14:01:02Z"))
                }
            }
            val event = CloudSync.createSnapshot(context, name).getJSONArray("events").getJSONObject(0)
            for (record in listOf(event, event.getJSONArray("sessions").getJSONObject(0))) {
                assertEquals("2026-10-20 13:00:00", record.getString("created_at"))
                assertEquals("2026-10-20 14:01:02", record.getString("updated_at"))
                assertTrue(record.has("deleted_at"))
                assertTrue(record.isNull("deleted_at"))
            }
        } finally { context.deleteDatabase(name) }
    }

    private fun event(id: Long, name: String) = JSONObject().put("id", id).put("name", name).put("sessions", JSONArray())
    private fun snapshot(vararg events: JSONObject) = JSONObject().put("events", JSONArray(events.toList()))

    // A small local HTTP server tests requests without changing the real PHP database.
    private fun fakeServer(codes: List<Int>, test: (CloudApi, MutableList<Pair<String, String>>) -> Unit) {
        val server = ServerSocket(0)
        server.soTimeout = 15000
        val requests = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String>>())
        val executor = Executors.newSingleThreadExecutor()
        val task = executor.submit {
            for (code in codes) {
                server.accept().use { socket ->
                    socket.soTimeout = 15000
                    val reader = socket.getInputStream().bufferedReader()
                    val firstLine = reader.readLine()
                    var length = 0
                    while (true) {
                        val line = reader.readLine()
                        if (line.isEmpty()) break
                        if (line.startsWith("Content-Length:", ignoreCase = true)) length = line.substringAfter(':').trim().toInt()
                    }
                    val body = CharArray(length)
                    var offset = 0
                    while (offset < length) {
                        val read = reader.read(body, offset, length - offset)
                        if (read < 0) throw IOException("Incomplete request")
                        offset += read
                    }
                    requests.add(firstLine to String(body))
                    val response = "{\"success\":${code == 200},\"message\":\"${if (code == 404) "Event not found." else "Test response"}\"}"
                    socket.getOutputStream().write(("HTTP/1.1 $code Test\r\nContent-Type: application/json\r\nContent-Length: ${response.length}\r\nConnection: close\r\n\r\n$response").toByteArray())
                }
            }
        }
        try {
            test(CloudApi("http://127.0.0.1:${server.localPort}"), requests)
            task.get(20, TimeUnit.SECONDS)
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }
}
