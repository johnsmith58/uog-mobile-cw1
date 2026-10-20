package com.example.eventmanager

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Displays the whole image without the crop used by gallery thumbnails. */
class PhotoViewerActivity : AppCompatActivity() {
    private var images = emptyList<String>()
    private var position = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_photo_viewer)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.photoViewerRoot)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        images = intent.getStringArrayListExtra("images").orEmpty()
        if (images.isEmpty()) { finish(); return }
        position = (savedInstanceState?.getInt("position") ?: intent.getIntExtra("position", 0))
            .coerceIn(images.indices)
        findViewById<View>(R.id.closePhotoViewer).setOnClickListener { finish() }
        findViewById<View>(R.id.previousPhoto).setOnClickListener {
            if (position > 0) { position--; showPhoto() }
        }
        findViewById<View>(R.id.nextPhoto).setOnClickListener {
            if (position < images.lastIndex) { position++; showPhoto() }
        }
        showPhoto()
    }

    private fun showPhoto() {
        val image = findViewById<ImageView>(R.id.fullSizePhoto)
        EventPhotos.show(image, images[position])
        image.contentDescription = getString(R.string.gallery_photo_description, position + 1)
        findViewById<TextView>(R.id.photoPosition).text = getString(R.string.photo_position, position + 1, images.size)
        findViewById<View>(R.id.previousPhoto).isEnabled = position > 0
        findViewById<View>(R.id.nextPhoto).isEnabled = position < images.lastIndex
        findViewById<View>(R.id.photoNavigation).visibility = if (images.size > 1) View.VISIBLE else View.GONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("position", position)
        super.onSaveInstanceState(outState)
    }
}
