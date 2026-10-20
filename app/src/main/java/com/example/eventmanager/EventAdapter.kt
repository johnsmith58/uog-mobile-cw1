package com.example.eventmanager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import java.time.format.DateTimeFormatter
import java.util.Locale

class EventAdapter(
    private val events: List<Event>,
    private val onOpen: (Event) -> Unit = {},
    private val sessionCounts: Map<Long, Int> = emptyMap()
) : RecyclerView.Adapter<EventAdapter.EventHolder>() {
    class EventHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cover: ImageView = view.findViewById(R.id.eventCardCover)
        val badge: TextView = view.findViewById(R.id.dateBadge)
        val name: TextView = view.findViewById(R.id.eventName)
        val date: TextView = view.findViewById(R.id.eventDate)
        val location: TextView = view.findViewById(R.id.eventLocation)
        val organiser: TextView = view.findViewById(R.id.eventOrganiser)
        val type: TextView = view.findViewById(R.id.eventType)
        val status: TextView = view.findViewById(R.id.eventStatus)
        val description: TextView = view.findViewById(R.id.eventDescription)
        val sessions: TextView = view.findViewById(R.id.eventSessionCount)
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

        holder.cover.visibility = if (event.coverImage.isEmpty()) View.GONE else View.VISIBLE
        EventPhotos.show(holder.cover, event.coverImage)
        holder.name.text = event.name
        holder.description.text = event.description
        holder.description.visibility = if (event.description.isEmpty()) View.GONE else View.VISIBLE
        val sessionCount = sessionCounts[event.id] ?: 0
        holder.sessions.text = sessionCount.toString()
        holder.sessions.contentDescription = context.getString(R.string.event_session_count, sessionCount)
        holder.itemView.setOnClickListener { onOpen(event) }
        holder.itemView.contentDescription = context.getString(R.string.event_details) + ": " + event.name
        holder.date.text = event.date.format(DateTimeFormatter.ofPattern("EEE, MMM d, uuuu"))
        holder.badge.text = event.date.format(DateTimeFormatter.ofPattern("MMM\ndd")).uppercase(Locale.getDefault())
        holder.location.text = event.location
        holder.organiser.text = event.organiser
        holder.location.contentDescription = context.getString(R.string.location_value, event.location)
        holder.organiser.contentDescription = context.getString(R.string.organiser_value, event.organiser)

        EventBadges.bind(holder.type, holder.status, event)
    }
}
