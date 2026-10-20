package com.example.eventmanager

import android.app.DatePickerDialog
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import android.util.Patterns
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import android.os.Bundle
import android.database.sqlite.SQLiteException
import android.widget.Toast
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.ImageView
import android.widget.ImageButton
import android.widget.TextView
import android.widget.FrameLayout
import android.widget.GridLayout
import android.view.View
import androidx.lifecycle.ViewModelProvider
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.time.LocalDate
import java.time.format.DateTimeParseException

class AddEventActivity : AppCompatActivity() {
    private lateinit var database: EventDatabase
    private lateinit var photos: EventPhotosViewModel
    private lateinit var galleryAddButton: Button
    private val pickCover = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { photos.select(listOf(it), isCover = true) }
    }
    private val pickGallery = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(8)) { uris ->
        photos.select(uris, isCover = false)
    }
    private val pickCoverFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { photos.select(listOf(it), isCover = true) }
    }
    private val pickGalleryFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        photos.select(uris, isCover = false)
    }
    private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)

    private fun parseDate(value: String): LocalDate? = try {
        if (value.matches(Regex("[0-9]{2}/[0-9]{2}/[0-9]{4}")))
            LocalDate.parse(value, dateFormat).takeIf { it.year > 0 } else null
    } catch (error: DateTimeParseException) { null }
    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContentView(R.layout.activity_add_event)
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(R.string.new_event)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val name = findViewById<EditText>(R.id.nameInput)
        val date = findViewById<EditText>(R.id.dateInput)
        val location = findViewById<EditText>(R.id.locationInput)
        val organiser = findViewById<EditText>(R.id.organiserInput)
        val description = findViewById<EditText>(R.id.descriptionInput)
        val email = findViewById<EditText>(R.id.emailInput)
        val phone = findViewById<EditText>(R.id.phoneInput)
        val type = findViewById<Spinner>(R.id.typeSpinner)
        val status = findViewById<Spinner>(R.id.statusSpinner)

        database = EventDatabase(this)
        val eventId = intent.getLongExtra("event_id", 0)
        photos = ViewModelProvider(this)[EventPhotosViewModel::class.java]
        if (!photos.initialized) {
            val original = if (eventId != 0L) database.getById(eventId) else null
            photos.cover.value = savedInstanceState?.getString("cover_photo") ?: original?.coverImage.orEmpty()
            photos.gallery.value = savedInstanceState?.getStringArrayList("gallery_photos") ?: original?.galleryImages.orEmpty()
            photos.initialized = true
        }
        setupPhotos()

        if (eventId != 0L) {
            supportActionBar?.setTitle(R.string.edit_event)
            findViewById<Button>(R.id.submitButton).setText(R.string.save_changes)
            // Only prefill once so rotation does not overwrite unsaved changes.
            if (savedInstanceState == null) {
                val event = try { database.getById(eventId) } catch (error: SQLiteException) { null }
                if (event == null) {
                    Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
                    finish()
                    return
                }

                name.setText(event.name)
                date.setText(event.date.format(dateFormat))
                description.setText(event.description)
                email.setText(event.contactEmail)
                phone.setText(event.contactPhone)
                location.setText(event.location)
                organiser.setText(event.organiser)
                type.setSelection(resources.getStringArray(R.array.event_types).indexOf(event.type))
                status.setSelection(resources.getStringArray(R.array.event_statuses).indexOf(event.status))
            }
        }

        // Open the calendar at the selected date, or today for a new event.
        date.showSoftInputOnFocus = false
        date.setOnClickListener {
            val selected = date.text.toString().takeIf { it.isNotBlank() }
                ?.let { parseDate(it) } ?: LocalDate.now()
            DatePickerDialog(this, { _, year, month, day ->
                date.setText(LocalDate.of(year, month + 1, day).format(dateFormat))
                date.error = null
            }, selected.year, selected.monthValue - 1, selected.dayOfMonth).show()
        }

        // Save flow: validate fields → check duplicates → show review → save after confirmation.
        findViewById<Button>(R.id.submitButton).setOnClickListener {
            val required = listOf(name to R.string.required_name, date to R.string.required_date,
                location to R.string.required_location, organiser to R.string.required_organiser)
            required.forEach { (field, message) ->
                field.error = if (field.text.toString().isBlank()) getString(message) else null
            }
            val parsedDate = parseDate(date.text.toString().trim())
            if (date.error == null && parsedDate == null) date.error = getString(R.string.invalid_date)

            // Optional fields are checked only when the user provides a value.
            val emailText = email.text.toString().trim()
            val phoneText = phone.text.toString().trim()

            email.error = if (emailText.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(emailText).matches())
                getString(R.string.invalid_email) else null

            phone.error = if (phoneText.isNotEmpty() &&
                (!phoneText.matches(Regex("[+]?[0-9() -]+")) || phoneText.count { it.isDigit() } !in 7..15))
                getString(R.string.invalid_phone) else null

            val fields = listOf(name, date, location, organiser, email, phone)
            val invalid = fields.firstOrNull { it.error != null }
            if (invalid != null) {
                invalid.requestFocus()
                return@setOnClickListener
            }
            val event = Event(
                name.text.toString().trim(), parsedDate!!,
                location.text.toString().trim(), organiser.text.toString().trim(),
                type.selectedItem.toString(), status.selectedItem.toString(), eventId,
                description.text.toString().trim(), emailText, phoneText,
                coverImage = photos.cover.value.orEmpty(), galleryImages = photos.gallery.value.orEmpty()
            )
            try {
                if (database.hasDuplicate(event)) {
                    name.error = getString(R.string.duplicate_event)
                    name.requestFocus()
                    return@setOnClickListener
                }
            } catch (error: SQLiteException) {
                Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            fun optional(value: String) = value.ifEmpty { getString(R.string.not_provided) }
            // Edit closes this dialog and keeps the form values. Confirm writes to SQLite.
            AlertDialog.Builder(this)
                .setTitle(R.string.review_event)
                .setMessage(getString(R.string.review_details, event.name, event.date.format(dateFormat),
                    event.location, event.organiser, event.type, event.status,
                    optional(event.description), optional(event.contactEmail), optional(event.contactPhone)))
                .setNegativeButton(R.string.edit, null)
                .setPositiveButton(R.string.confirm_save) { _, _ ->
                    try {
                        if (database.save(event)) {
                            val message = if (eventId == 0L) R.string.event_created else R.string.event_updated
                            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                            if (eventId == 0L) {
                                setResult(RESULT_OK, Intent()
                                    .putExtra("created_event_name", event.name)
                                    .putExtra("created_event_date", event.date.toString()))
                            }
                            finish()
                        } else {
                            val message = if (database.hasDuplicate(event)) R.string.duplicate_event else R.string.database_error
                            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                        }
                    } catch (error: SQLiteException) {
                        Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
                    }
                }.show()
        }
    }

    private fun choosePhotoSource(isCover: Boolean) {
        AlertDialog.Builder(this)
            .setTitle(R.string.choose_image_source)
            .setItems(arrayOf(getString(R.string.image_source_photos), getString(R.string.image_source_files))) { _, choice ->
                if (choice == 0) {
                    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    if (isCover) pickCover.launch(request) else pickGallery.launch(request)
                } else {
                    val types = arrayOf("image/jpeg", "image/png", "image/webp")
                    if (isCover) pickCoverFile.launch(types) else pickGalleryFiles.launch(types)
                }
            }
            .show()
    }

    private fun setupPhotos() {
        galleryAddButton = findViewById(R.id.addGalleryButton)
        findViewById<View>(R.id.pickCoverButton).setOnClickListener {
            choosePhotoSource(isCover = true)
        }
        findViewById<View>(R.id.removeCoverButton).setOnClickListener { photos.cover.value = "" }
        galleryAddButton.setOnClickListener {
            choosePhotoSource(isCover = false)
        }
        photos.cover.observe(this) { name ->
            val selected = name.isNotEmpty()
            EventPhotos.show(findViewById(R.id.coverPreview), name)
            findViewById<View>(R.id.coverPreview).visibility = if (selected) View.VISIBLE else View.GONE
            findViewById<View>(R.id.coverPlaceholder).visibility = if (selected) View.GONE else View.VISIBLE
            findViewById<View>(R.id.removeCoverButton).visibility = if (selected) View.VISIBLE else View.GONE
        }
        photos.gallery.observe(this) { names ->
            val grid = findViewById<GridLayout>(R.id.galleryGrid)
            (galleryAddButton.parent as? android.view.ViewGroup)?.removeView(galleryAddButton)
            grid.removeAllViews()
            findViewById<TextView>(R.id.galleryCount).text = getString(R.string.gallery_count, names.size)
            names.forEachIndexed { index, name ->
                val tile = FrameLayout(this)
                grid.addView(tile, GridLayout.LayoutParams().apply {
                    width = 0; height = dp(96)
                    columnSpec = GridLayout.spec(index % 3, 1f)
                    rowSpec = GridLayout.spec(index / 3)
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = getDrawable(R.drawable.input_background)
                    clipToOutline = true
                    contentDescription = getString(R.string.gallery_photo_description, index + 1)
                }
                tile.addView(image, FrameLayout.LayoutParams(-1, -1))
                EventPhotos.show(image, name)
                val remove = ImageButton(this).apply {
                    setImageResource(R.drawable.ic_close)
                    background = getDrawable(R.drawable.photo_remove_background)
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    contentDescription = getString(R.string.remove_photo)
                    setOnClickListener { photos.gallery.value = photos.gallery.value.orEmpty().filter { it != name } }
                }
                tile.addView(remove, FrameLayout.LayoutParams(dp(48), dp(48), android.view.Gravity.TOP or android.view.Gravity.END))
            }
            if (names.size < 8) {
                grid.addView(galleryAddButton, GridLayout.LayoutParams().apply {
                    width = 0; height = dp(96)
                    columnSpec = GridLayout.spec(names.size % 3, 1f)
                    rowSpec = GridLayout.spec(names.size / 3)
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            val tileCount = names.size + if (names.size < 8) 1 else 0
            if (tileCount % 3 != 0) {
                for (column in tileCount % 3 until 3) {
                    grid.addView(android.widget.Space(this), GridLayout.LayoutParams().apply {
                        width = 0; height = 0
                        columnSpec = GridLayout.spec(column, 1f)
                        rowSpec = GridLayout.spec(tileCount / 3)
                    })
                }
            }
            updatePhotoButtons()
        }
        photos.busy.observe(this) { busy ->
            findViewById<View>(R.id.photoProgress).visibility = if (busy) View.VISIBLE else View.GONE
            findViewById<View>(R.id.submitButton).isEnabled = !busy
            updatePhotoButtons()
        }
        photos.error.observe(this) { error ->
            if (error) {
                Toast.makeText(this, R.string.photo_error, Toast.LENGTH_LONG).show()
                photos.error.value = false
            }
        }
    }

    private fun updatePhotoButtons() {
        val ready = photos.busy.value != true
        findViewById<View>(R.id.pickCoverButton).isEnabled = ready
        findViewById<View>(R.id.removeCoverButton).isEnabled = ready
        galleryAddButton.isEnabled = ready && photos.gallery.value.orEmpty().size < 8
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("cover_photo", photos.cover.value)
        outState.putStringArrayList("gallery_photos", ArrayList(photos.gallery.value.orEmpty()))
        super.onSaveInstanceState(outState)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onDestroy() {
        database.close()
        super.onDestroy()
    }
}
