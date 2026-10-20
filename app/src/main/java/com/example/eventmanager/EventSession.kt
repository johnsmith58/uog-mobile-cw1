package com.example.eventmanager

data class EventSession(
    val id: Long = 0,
    val eventId: Long,
    val name: String,
    val time: String,
    val type: String,
    val speaker: String = "",
    val room: String = "",
    val description: String = "",
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val deletedAt: String? = null
)
