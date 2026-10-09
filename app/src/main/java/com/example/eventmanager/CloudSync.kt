package com.example.eventmanager

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/** One-way sync: the phone's SQLite data is the source for the PHP database. */
object CloudSync {
    // One worker prevents two uploads from running at the same time.
    private val worker = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE)
            .getBoolean("enabled", false)
    }

    fun hasInternet(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false

        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun uploadAll(context: Context, onComplete: (Boolean) -> Unit) {
        val appContext = context.applicationContext
        worker.execute {
            val success = performSync(appContext, uploadEverything = true)
            mainThread.post { onComplete(success) }
        }
    }

    // Local saves/deletes call this. Before the first upload, data stays only on the phone.
    fun syncChanges(context: Context) {
        val appContext = context.applicationContext
        if (!isEnabled(appContext)) return
        worker.execute { performSync(appContext, uploadEverything = false) }
    }

    private fun performSync(context: Context, uploadEverything: Boolean): Boolean {
        if (!hasInternet(context)) return false

        try {
            val preferences = context.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE)
            val current = createSnapshot(context)
            val previousText = preferences.getString("last_snapshot", null)
            if (!uploadEverything && previousText == current.toString()) return true

            val api = CloudApi(context.getString(R.string.cloud_api_base_url))
            // Check that the actual PHP service is reachable before changing cloud data.
            api.checkConnection()
            if (uploadEverything || previousText == null) {
                api.uploadAll(current)
            } else {
                synchroniseChanges(api, JSONObject(previousText), current)
            }
            // Save the snapshot only after all requests succeed. Failures are retried later.
            return preferences.edit()
                .putBoolean("enabled", true)
                .putString("last_snapshot", current.toString())
                .commit()
        } catch (error: Exception) {
            // The local database is untouched. Offline/server failures remain pending.
            android.util.Log.e("CloudSync", "Cloud sync failed", error)
            return false
        }
    }

    // Compare the last successful upload with today's SQLite values, including sessions.
    internal fun synchroniseChanges(api: CloudApi, previous: JSONObject, current: JSONObject) {
        val oldEvents = eventsById(previous.getJSONArray("events"))
        val newEvents = eventsById(current.getJSONArray("events"))

        // The supplied API has no single-event insert. Upload all when new IDs appear.
        if (newEvents.keys.any { !oldEvents.containsKey(it) }) {
            api.uploadAll(current)
            return
        }
        for ((id, event) in newEvents) {
            if (event.toString() != oldEvents[id].toString()) {
                if (!api.updateEvent(event)) {
                    // The server may have been reset since the last sync.
                    api.uploadAll(current)
                    return
                }
            }
        }
        for (id in oldEvents.keys) {
            if (!newEvents.containsKey(id)) api.deleteEvent(id)
        }
    }

    private fun eventsById(events: JSONArray): Map<Long, JSONObject> {
        val result = mutableMapOf<Long, JSONObject>()

        for (index in 0 until events.length()) {
            val event = events.getJSONObject(index)
            result[event.getLong("id")] = event
        }

        return result
    }

    // Read events and their sessions together so an edit cannot produce a mixed snapshot.
    internal fun createSnapshot(context: Context, databaseName: String = "events.db"): JSONObject {
        EventDatabase(context, databaseName).use { database ->
            val sqlite = database.readableDatabase
            sqlite.beginTransaction()
            try {
                val events = JSONArray()

                for (event in database.getAll()) {
                    val sessions = JSONArray()

                    for (session in database.getSessions(event.id)) {
                        sessions.put(JSONObject().apply {
                            put("id", session.id)
                            put("name", session.name)
                            put("time", session.time)
                            put("type", session.type)
                            put("speaker", session.speaker)
                            put("room", session.room)
                            put("description", session.description)
                        })
                    }
                    events.put(JSONObject().apply {
                        put("id", event.id)
                        put("name", event.name)
                        put("date", event.date.toString())
                        put("location", event.location)
                        put("organiser", event.organiser)
                        put("type", event.type)
                        put("status", event.status)
                        put("description", event.description)
                        put("contact_email", event.contactEmail)
                        put("contact_phone", event.contactPhone)
                        put("sessions", sessions)
                    })
                }
                sqlite.setTransactionSuccessful()
                return JSONObject().put("events", events)
            } finally {
                sqlite.endTransaction()
            }
        }
    }
}
