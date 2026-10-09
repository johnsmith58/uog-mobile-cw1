package com.example.eventmanager

import android.content.Intent
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.ViewModelProvider
import android.app.DatePickerDialog
import android.database.sqlite.SQLiteException
import android.widget.Toast
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    private lateinit var database: EventDatabase
    private lateinit var uploadState: CloudUploadViewModel
    private lateinit var connectivityManager: ConnectivityManager
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                CloudSync.syncChanges(applicationContext)
            }
        }
    }
    private val events = mutableListOf<Event>()
    private val createEvent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            // A newly created event must be visible even when the previous list was filtered.
            for (id in listOf(R.id.eventSearchInput, R.id.searchDateInput, R.id.searchOrganiserInput)) {
                findViewById<EditText>(id).text.clear()
            }
            findViewById<View>(R.id.advancedFilters).visibility = View.GONE
            loadEvents()
            val position = events.indexOfFirst {
                it.name == result.data?.getStringExtra("created_event_name") &&
                    it.date.toString() == result.data?.getStringExtra("created_event_date")
            }
            if (position >= 0) findViewById<RecyclerView>(R.id.eventList).scrollToPosition(position)
        }
    }
    private val sessionCounts = mutableMapOf<Long, Int>()
    private val adapter = EventAdapter(events, onOpen = { event ->
        startActivity(Intent(this, EventDetailActivity::class.java).putExtra("event_id", event.id))
    }, sessionCounts = sessionCounts)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        database = EventDatabase(this)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityManager.registerDefaultNetworkCallback(networkCallback)
        findViewById<Button>(R.id.syncButton).setOnClickListener { confirmCloudUpload() }
        observeUploadState()

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        findViewById<RecyclerView>(R.id.eventList).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }

        for (id in listOf(R.id.eventSearchInput, R.id.searchDateInput, R.id.searchOrganiserInput)) {
            findViewById<EditText>(id).doAfterTextChanged { loadEvents() }
        }

        findViewById<EditText>(R.id.searchDateInput).apply {
            showSoftInputOnFocus = false
            setOnClickListener {
                val formatter = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT)
                val selected = try {
                    LocalDate.parse(text.toString().trim(), formatter)
                } catch (error: java.time.format.DateTimeParseException) { LocalDate.now() }
                DatePickerDialog(this@MainActivity, { _, year, month, day ->
                    setText(LocalDate.of(year, month + 1, day).format(formatter))
                    error = null
                }, selected.year, selected.monthValue - 1, selected.dayOfMonth).show()
            }
        }

        findViewById<Button>(R.id.filterButton).setOnClickListener {
            val filters = findViewById<View>(R.id.advancedFilters)
            filters.visibility = if (filters.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        findViewById<Button>(R.id.clearFiltersButton).setOnClickListener {
            for (id in listOf(R.id.eventSearchInput, R.id.searchDateInput, R.id.searchOrganiserInput)) {
                findViewById<EditText>(id).text.clear()
            }
        }

        findViewById<Button>(R.id.addButton).setOnClickListener {
            createEvent.launch(Intent(this, AddEventActivity::class.java))
        }
    }

    // Refresh the list when returning from the add-event page.
    override fun onResume() {
        super.onResume()
        loadEvents()
        // Retry pending offline changes when the user returns to the app.
        CloudSync.syncChanges(applicationContext)
    }

    private fun confirmCloudUpload() {
        if (!CloudSync.hasInternet(this)) {
            Toast.makeText(this, R.string.cloud_no_internet, Toast.LENGTH_LONG).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.cloud_sync_title)
            .setMessage(R.string.cloud_sync_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.cloud_upload) { _, _ -> uploadAllEvents() }
            .show()
    }

    private fun uploadAllEvents() {
        uploadState.startUpload()
    }

    private fun observeUploadState() {
        // The ViewModel keeps the loading state when Android recreates this screen.
        uploadState = ViewModelProvider(this)[CloudUploadViewModel::class.java]

        uploadState.uploading.observe(this) { uploading ->
            findViewById<View>(R.id.syncLoading).visibility = if (uploading) View.VISIBLE else View.GONE
            findViewById<Button>(R.id.syncButton).isEnabled = !uploading
        }

        uploadState.result.observe(this) { success ->
            if (success != null) {
                val message = if (success) R.string.cloud_sync_success else R.string.cloud_sync_failed
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                uploadState.clearResult()
            }
        }
    }

    private fun loadEvents() {
        try {
            val dateInput = findViewById<EditText>(R.id.searchDateInput)
            val dateText = dateInput.text.toString().trim()
            val date = try {
                if (dateText.matches(Regex("[0-9]{2}/[0-9]{2}/[0-9]{4}")))
                    LocalDate.parse(dateText, DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT)
                        .withResolverStyle(ResolverStyle.STRICT)).takeIf { it.year > 0 } else null
            } catch (error: java.time.format.DateTimeParseException) { null }
            dateInput.error = if (dateText.isNotEmpty() && date == null) getString(R.string.invalid_date) else null

            val savedEvents = if (dateInput.error != null) emptyList() else database.searchEvents(
                findViewById<EditText>(R.id.eventSearchInput).text.toString().trim(), date,
                findViewById<EditText>(R.id.searchOrganiserInput).text.toString().trim())

            events.clear()
            events.addAll(savedEvents)

            val all = database.getAll()

            sessionCounts.clear()
            all.forEach { sessionCounts[it.id] = database.sessionCount(it.id) }
            findViewById<TextView>(R.id.dashboardCounts).text = getString(R.string.dashboard_counts,
                all.size, sessionCounts.values.sum(), all.count { it.status == "Upcoming" })
        } catch (error: SQLiteException) {
            showDatabaseError()
        }
        adapter.notifyDataSetChanged()
        val count = events.size

        findViewById<TextView>(R.id.eventCount).text =
            resources.getQuantityString(R.plurals.event_count, count, count)
        findViewById<TextView>(R.id.emptyMessage).setText(
            if (sessionCounts.isEmpty()) R.string.empty_events else R.string.no_matching_events)
        findViewById<TextView>(R.id.emptyMessage).visibility =
            if (count == 0) View.VISIBLE else View.GONE
    }

    private fun showDatabaseError() {
        Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        connectivityManager.unregisterNetworkCallback(networkCallback)
        database.close()
        super.onDestroy()
    }
}
