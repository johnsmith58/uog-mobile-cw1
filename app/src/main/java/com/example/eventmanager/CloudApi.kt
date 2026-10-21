package com.example.eventmanager

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Sends JSON to the PHP API. Call these methods on a background thread. */
class CloudApi(private val baseUrl: String) {
    fun uploadAll(data: JSONObject) {
        request("POST", "upload.php", data)
    }

    // A timeout or PHP error must not be treated as a successful upload.
    private fun request(method: String, path: String, body: JSONObject): Boolean {
        val connection = URL("${baseUrl.trimEnd('/')}/$path").openConnection() as HttpURLConnection

        try {
            connection.requestMethod = method
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")

            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = connection.responseCode

            if (code !in 200..299) throw IOException("Server returned HTTP $code")

            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!parseUploadResponse(response).optBoolean("success", false)) {
                throw IOException("The server did not accept the data")
            }

            return true
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        internal fun parseUploadResponse(response: String): JSONObject {
            val text = response.trim().removePrefix("\uFEFF")
            // Some PHP hosts prepend HTML warnings to an otherwise valid JSON response.
            // Require a complete trailing object with an explicit success field.
            for (start in text.indices.filter { text[it] == '{' }) {
                try {
                    val tokens = JSONTokener(text.substring(start))
                    val result = tokens.nextValue() as? JSONObject ?: continue
                    if (tokens.nextClean() == '\u0000' && result.has("success")) return result
                } catch (_: JSONException) {
                    // Keep looking for the response object after diagnostic output.
                }
            }
            throw IOException("The server returned an invalid upload response")
        }
    }
}
