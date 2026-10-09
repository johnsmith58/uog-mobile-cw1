package com.example.eventmanager

import android.content.res.ColorStateList
import android.graphics.Color
import android.widget.TextView

object EventBadges {
    fun bind(type: TextView, status: TextView, event: Event) {
        tint(type, event.type, when (event.type) {
            "Conference" -> "#6D28D9"
            "Workshop" -> "#995000"
            "Seminar" -> "#1565C0"
            "Social" -> "#C90040"
            else -> "#475569"
        })
        tint(status, event.status, when (event.status) {
            "Completed" -> "#087F5B"
            "Cancelled" -> "#C90040"
            else -> "#174BCB"
        })
    }
    private fun tint(view: TextView, text: String, hex: String) {
        val color = Color.parseColor(hex)
        view.text = text
        view.setTextColor(color)
        view.backgroundTintList = ColorStateList.valueOf((color and 0x00FFFFFF) or 0x18000000)
    }
}
