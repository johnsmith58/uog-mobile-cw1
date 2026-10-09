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
    @Test fun requestsUsePhpMethodsAndJson() {
        fakeServer(listOf(200, 200, 200, 200)) { api, requests ->
            api.checkConnection()
            api.uploadAll(snapshot(event(2, "Original")))
            assertTrue(api.updateEvent(event(2, "Changed")))
            api.deleteEvent(2)
            assertEquals("GET /retrieve.php HTTP/1.1", requests[0].first)
            assertEquals("POST /upload.php HTTP/1.1", requests[1].first)
            assertEquals("PUT /update.php?id=2 HTTP/1.1", requests[2].first)
            assertEquals("DELETE /delete.php?id=2 HTTP/1.1", requests[3].first)
            assertEquals("Original", JSONObject(requests[1].second).getJSONArray("events").getJSONObject(0).getString("name"))
            assertEquals("Changed", JSONObject(requests[2].second).getString("name"))
        }
    }

    @Test fun changedSessionsUpdateTheirEventAndDeletedEventsAreRemoved() {
        val oldEvent = event(2, "Original")
        val changed = event(2, "Original").put("sessions", JSONArray().put(
            JSONObject().put("id", 5).put("name", "New session")))
        fakeServer(listOf(200, 200)) { api, requests ->
            CloudSync.synchroniseChanges(api, snapshot(oldEvent, event(3, "Deleted")), snapshot(changed))
            assertTrue(requests[0].first.startsWith("PUT /update.php?id=2 "))
            assertEquals("New session", JSONObject(requests[0].second).getJSONArray("sessions").getJSONObject(0).getString("name"))
            assertTrue(requests[1].first.startsWith("DELETE /delete.php?id=3 "))
        }
    }

    @Test fun newEventsUseBulkUpload() {
        fakeServer(listOf(200)) { api, requests ->
            CloudSync.synchroniseChanges(api, snapshot(event(2, "Original")), snapshot(event(2, "Original"), event(4, "New")))
            assertTrue(requests.single().first.startsWith("POST /upload.php "))
            assertEquals(2, JSONObject(requests.single().second).getJSONArray("events").length())
        }
    }

    @Test fun missingUpdateFallsBackToBulkUpload() {
        fakeServer(listOf(404, 200)) { api, requests ->
            CloudSync.synchroniseChanges(api, snapshot(event(2, "Original")), snapshot(event(2, "Changed")))
            assertTrue(requests[0].first.startsWith("PUT "))
            assertTrue(requests[1].first.startsWith("POST /upload.php "))
        }
    }

    @Test fun serverErrorsDoNotCountAsSuccessAndDeleteCanBeRetried() {
        fakeServer(listOf(500, 404)) { api, _ ->
            try {
                api.uploadAll(snapshot(event(2, "Original")))
                fail("HTTP 500 must fail the upload")
            } catch (expected: IOException) { }
            api.deleteEvent(2)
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
