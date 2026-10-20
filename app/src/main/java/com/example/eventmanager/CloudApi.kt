package com.example.eventmanager

import android.util.Log
import org.json.JSONObject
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
            if (!JSONObject(response).optBoolean("success", false)) {
                throw IOException("The server did not accept the data")
            }

            return true
        } finally {
            connection.disconnect()
        }
    }
}
