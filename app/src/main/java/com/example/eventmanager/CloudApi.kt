package com.example.eventmanager

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Sends JSON to the PHP API. Call these methods on a background thread. */
class CloudApi(private val baseUrl: String) {
    fun checkConnection() {
        request("GET", "retrieve.php")
    }

    fun uploadAll(data: JSONObject) {
        request("POST", "upload.php", data)
    }

    fun updateEvent(event: JSONObject): Boolean {
        return request("PUT", "update.php?id=${event.getLong("id")}", event, true)
    }

    fun deleteEvent(id: Long) {
        // If a previous attempt already deleted it, 404 also means the desired result is reached.
        request("DELETE", "delete.php?id=$id", allowNotFound = true)
    }

    // A timeout or PHP error must not be treated as a successful sync.
    private fun request(method: String, path: String, body: JSONObject? = null,
                        allowNotFound: Boolean = false): Boolean {
        val connection = URL("${baseUrl.trimEnd('/')}/$path").openConnection() as HttpURLConnection

        try {

            connection.requestMethod = method
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")

            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }

            val code = connection.responseCode
            if (code == 404 && allowNotFound) {
                val response = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                // Only the API's missing-event response is safe to retry this way.
                // A missing PHP file or proxy error must remain a sync failure.
                if (JSONObject(response).optString("message") == "Event not found.") return false
                throw IOException("The requested PHP endpoint was not found")
            }

            if (code !in 200..299) throw IOException("Server returned HTTP $code")

            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!JSONObject(response).optBoolean("success", false)) {
                throw IOException("The server did not accept the data")
            }

            return true
        } finally {
            connection.disconnect()
        }
    }
}
