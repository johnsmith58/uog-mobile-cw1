package com.example.eventmanager

import java.time.LocalDate

// The database assigns a unique ID to each saved event.
data class Event(
    val name: String,
    val date: LocalDate,
    val location: String,
    val organiser: String,
    val type: String,
    val status: String = "Upcoming",
    val id: Long = 0,
    val description: String = "",
    val contactEmail: String = "",
    val contactPhone: String = "",
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val deletedAt: String? = null,
    val coverImage: String = "",
    val galleryImages: List<String> = emptyList()
)
