package com.example.eventmanager

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Button
import androidx.recyclerview.widget.RecyclerView
import java.time.format.DateTimeFormatter
import java.util.Locale

class EventAdapter(
    private val events: List<Event>,
    private val onEdit: (Event) -> Unit,
    private val onDelete: (Event) -> Unit
) : RecyclerView.Adapter<EventAdapter.EventHolder>() {
    class EventHolder(view: View) : RecyclerView.ViewHolder(view) {
        val badge: TextView = view.findViewById(R.id.dateBadge)
        val name: TextView = view.findViewById(R.id.eventName)
        val date: TextView = view.findViewById(R.id.eventDate)
        val location: TextView = view.findViewById(R.id.eventLocation)
        val organiser: TextView = view.findViewById(R.id.eventOrganiser)
        val type: TextView = view.findViewById(R.id.eventType)
        val status: TextView = view.findViewById(R.id.eventStatus)
        val edit: Button = view.findViewById(R.id.editButton)
        val delete: Button = view.findViewById(R.id.deleteButton)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_event, parent, false)
        return EventHolder(view)
    }

    override fun getItemCount() = events.size

    // Bind one Event object to its RecyclerView card.
    override fun onBindViewHolder(holder: EventHolder, position: Int) {
        val event = events[position]
        val context = holder.itemView.context
        holder.name.text = event.name
        holder.date.text = event.date.format(DateTimeFormatter.ofPattern("EEE, MMM d, uuuu"))
        holder.badge.text = event.date.format(DateTimeFormatter.ofPattern("MMM\ndd")).uppercase(Locale.getDefault())
        holder.location.text = context.getString(R.string.location_value, event.location)
        holder.organiser.text = context.getString(R.string.organiser_value, event.organiser)
        holder.type.text = event.type
        holder.status.text = event.status
        holder.edit.setOnClickListener { onEdit(event) }
        holder.delete.setOnClickListener { onDelete(event) }
        val statusColour = Color.parseColor(when (event.status) {
            "Completed" -> "#087F5B"
            "Cancelled" -> "#C90040"
            else -> "#174BCB"
        })
        holder.status.setTextColor(statusColour)
        holder.status.backgroundTintList = ColorStateList.valueOf((statusColour and 0x00FFFFFF) or 0x18000000)
        val colour = Color.parseColor(when (event.type) {
            "Conference" -> "#6D28D9"
            "Workshop" -> "#995000"
            "Seminar" -> "#1565C0"
            "Social" -> "#C90040"
            else -> "#475569"
        })
        holder.type.setTextColor(colour)
        holder.type.backgroundTintList = ColorStateList.valueOf((colour and 0x00FFFFFF) or 0x18000000)
    }
}
