package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object Formatters {

    private val dateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
    }

    private val shortDateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    }

    fun bytes(size: Long): String {
        if (size <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(size.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = size / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups == 0) {
            "$size B"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[digitGroups])
        }
    }

    fun duration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun dateTime(epochMs: Long): String {
        if (epochMs <= 0L) return "Unknown date"
        return dateFormat.get()?.format(Date(epochMs)) ?: ""
    }

    fun shortDate(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        return shortDateFormat.get()?.format(Date(epochMs)) ?: ""
    }

    fun resolution(width: Int, height: Int): String {
        return if (width > 0 && height > 0) "${width}×${height}" else ""
    }
}
