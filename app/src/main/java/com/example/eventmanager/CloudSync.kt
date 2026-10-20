package com.example.eventmanager

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Uploads the phone's SQLite data to the PHP database on request. */
object CloudSync {
    // One worker prevents two uploads from running at the same time.
    private val uploadDateFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT)
        .withZone(ZoneOffset.UTC)
    private val worker = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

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
            val success = performUpload(appContext)
            mainThread.post { onComplete(success) }
        }
    }

    private fun performUpload(context: Context): Boolean {
        if (!hasInternet(context)) return false

        return try {
            val current = createSnapshot(context)
            val api = CloudApi(context.getString(R.string.cloud_api_base_url))
            api.uploadAll(current)
            true
        } catch (error: Exception) {
            // Upload failures leave the local database untouched.
            android.util.Log.e("CloudSync", "Cloud upload failed", error)
            false
        }
    }

    // SQLite keeps ISO instants; MySQL DATETIME accepts a UTC date and time without T/Z.
    private fun uploadTimestamp(value: String?): Any =
        value?.let { uploadDateFormat.format(Instant.parse(it)) } ?: JSONObject.NULL

    // Read events and their sessions together so an edit cannot produce a mixed snapshot.
    internal fun createSnapshot(context: Context, databaseName: String = "events.db"): JSONObject {
        EventDatabase(context, databaseName).use { database ->
            val sqlite = database.readableDatabase
            sqlite.beginTransaction()
            try {
                val events = JSONArray()

                for (event in database.getAll(includeDeleted = true)) {
                    val sessions = JSONArray()

                    for (session in database.getSessions(event.id, includeDeleted = true)) {
                        sessions.put(JSONObject().apply {
                            put("id", session.id)
                            put("name", session.name)
                            put("time", session.time)
                            put("type", session.type)
                            put("speaker", session.speaker)
                            put("room", session.room)
                            put("description", session.description)
                            put("created_at", uploadTimestamp(session.createdAt))
                            put("updated_at", uploadTimestamp(session.updatedAt))
                            put("deleted_at", uploadTimestamp(session.deletedAt))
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
                        put("created_at", uploadTimestamp(event.createdAt))
                        put("updated_at", uploadTimestamp(event.updatedAt))
                        put("deleted_at", uploadTimestamp(event.deletedAt))
                        put("sessions", sessions)
                        if (event.deletedAt == null) {
                            put("cover_image", if (event.coverImage.isEmpty()) JSONObject.NULL else EventPhotos.upload(context, event.coverImage))
                            put("gallery_images", JSONArray().apply {
                                event.galleryImages.forEach { put(EventPhotos.upload(context, it)) }
                            })
                        }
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
