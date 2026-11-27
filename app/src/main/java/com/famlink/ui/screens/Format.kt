package com.famlink.ui.screens

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val zone: ZoneId get() = ZoneId.systemDefault()
private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val WEEKDAY get() = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
private val SHORT_DATE get() = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

fun localDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

fun formatTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(TIME)

/** Chats list: "09:38", "Yesterday", "Tue", "3 Nov". */
fun formatListTime(millis: Long): String {
    val d = localDate(millis)
    val today = LocalDate.now(zone)
    val days = ChronoUnit.DAYS.between(d, today)
    return when {
        days <= 0L -> formatTime(millis)
        days == 1L -> "Yesterday"
        days < 7L -> d.format(WEEKDAY)
        else -> d.format(SHORT_DATE)
    }
}

/** Conversation day separators: "TODAY", "YESTERDAY", "3 NOV". */
fun formatDayLabel(millis: Long): String {
    val d = localDate(millis)
    val days = ChronoUnit.DAYS.between(d, LocalDate.now(zone))
    return when (days) {
        0L -> "TODAY"
        1L -> "YESTERDAY"
        else -> d.format(SHORT_DATE).uppercase()
    }
}
