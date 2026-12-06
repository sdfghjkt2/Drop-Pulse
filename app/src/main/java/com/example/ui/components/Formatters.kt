package com.example.ui.components

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val inrFormatter: NumberFormat
    get() = NumberFormat.getNumberInstance(Locale("en", "IN"))

fun formatInr(amount: Int): String {
    if (amount <= 0) return "₹--"
    return "₹${inrFormatter.format(amount)}"
}

fun formatSignedInr(delta: Int): String {
    if (delta == 0) return "₹0"
    val sign = if (delta < 0) "-" else "+"
    return "${sign}₹${inrFormatter.format(abs(delta))}"
}

fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return "Never"
    val diffSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 10 -> "Just now"
        diffSec < 60 -> "${diffSec}s ago"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        else -> SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(timestampMs))
    }
}

fun formatChartTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(timestampMs))
}

fun formatClockTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "--"
    return SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date(timestampMs))
}

fun formatSourceLabel(source: String): String = when (source) {
    "live_scrape" -> "Scheduled scrape"
    "manual_check" -> "Manual check"
    "simulated_drop" -> "Test drop"
    "manual_edit" -> "Manual edit"
    "initial" -> "Initial"
    else -> source
}
