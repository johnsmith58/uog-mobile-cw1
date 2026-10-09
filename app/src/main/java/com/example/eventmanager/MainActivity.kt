package com.example.eventmanager

import android.content.Intent
import android.database.sqlite.SQLiteException
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    private lateinit var database: EventDatabase
    private val events = mutableListOf<Event>()
    private val adapter = EventAdapter(events, onEdit = { event ->
        startActivity(Intent(this, AddEventActivity::class.java).putExtra("event_id", event.id))
    }, onDelete = { event ->
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_event)
            .setMessage(getString(R.string.delete_question, event.name))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                try {
                    if (database.delete(event.id)) {
                        Toast.makeText(this, R.string.event_deleted, Toast.LENGTH_SHORT).show()
                        loadEvents()
                    } else showDatabaseError()
                } catch (error: SQLiteException) {
                    showDatabaseError()
                }
            }.show()
    })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        database = EventDatabase(this)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        findViewById<RecyclerView>(R.id.eventList).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }
        findViewById<Button>(R.id.addButton).setOnClickListener {
            startActivity(Intent(this, AddEventActivity::class.java))
        }
    }

    // Refresh the list when returning from the add-event page.
    override fun onResume() {
        super.onResume()
        loadEvents()
    }

    private fun loadEvents() {
        try {
            val savedEvents = database.getAll()
            events.clear()
            events.addAll(savedEvents)
        } catch (error: SQLiteException) {
            showDatabaseError()
        }
        adapter.notifyDataSetChanged()
        val count = events.size
        findViewById<TextView>(R.id.eventCount).text =
            resources.getQuantityString(R.plurals.event_count, count, count)
        findViewById<TextView>(R.id.emptyMessage).visibility =
            if (count == 0) View.VISIBLE else View.GONE
    }

    private fun showDatabaseError() {
        Toast.makeText(this, R.string.database_error, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        database.close()
        super.onDestroy()
    }
}
