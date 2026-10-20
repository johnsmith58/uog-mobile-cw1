package com.example.eventmanager

import android.app.Application
import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.widget.ImageView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Photos are owned by the app, so gallery permissions and original files can change safely. */
object EventPhotos {
    fun file(context: Context, name: String): File {
        require(name.matches(Regex("[a-f0-9-]+\\.jpg"))) { "Invalid photo name" }
        return File(File(context.filesDir, "event_photos"), name)
    }

    fun import(context: Context, uri: Uri): String {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            require(info.mimeType in listOf("image/jpeg", "image/png", "image/webp"))
            val scale = minOf(1.0, 1280.0 / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize(maxOf(1, (info.size.width * scale).roundToInt()),
                maxOf(1, (info.size.height * scale).roundToInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            var quality = 82
            var bytes: ByteArray
            do {
                bytes = ByteArrayOutputStream().use { output ->
                    check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output))
                    output.toByteArray()
                }
                quality -= 10
            } while (bytes.size > 512 * 1024 && quality >= 22)
            require(bytes.size <= 512 * 1024)
            val name = "${UUID.randomUUID()}.jpg"
            val target = file(context, name)
            target.parentFile!!.mkdirs()
            target.writeBytes(bytes)
            return name
        } finally { bitmap.recycle() }
    }

    fun show(view: ImageView, name: String) {
        view.setImageDrawable(null)
        if (name.isNotEmpty()) view.setImageURI(Uri.fromFile(file(view.context, name)))
    }

    fun upload(context: Context, name: String): org.json.JSONObject = org.json.JSONObject().apply {
        put("name", name)
        put("mime_type", "image/jpeg")
        put("data", Base64.encodeToString(file(context, name).readBytes(), Base64.NO_WRAP))
    }
}

/** Retains photo selections and work across rotation and photo-picker activity recreation. */
class EventPhotosViewModel(application: Application) : AndroidViewModel(application) {
    val cover = MutableLiveData("")
    val gallery = MutableLiveData<List<String>>(emptyList())
    val busy = MutableLiveData(false)
    val error = MutableLiveData(false)
    var initialized = false
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun select(uris: List<Uri>, isCover: Boolean) {
        if (busy.value == true || uris.isEmpty()) return
        busy.value = true
        val available = if (isCover) 1 else 8 - (gallery.value?.size ?: 0)
        worker.execute {
            var failed = false
            val names = uris.take(available).mapNotNull { uri ->
                try { EventPhotos.import(getApplication(), uri) }
                catch (exception: Exception) { failed = true; null }
            }
            main.post {
                if (isCover) names.firstOrNull()?.let { cover.value = it }
                else gallery.value = gallery.value.orEmpty() + names
                busy.value = false
                error.value = failed
            }
        }
    }

    override fun onCleared() { worker.shutdown() }
}
