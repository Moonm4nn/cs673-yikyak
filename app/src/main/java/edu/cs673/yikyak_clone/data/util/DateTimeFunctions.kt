package edu.cs673.yikyak_clone.data.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.Date
import kotlinx.datetime.Instant

// Combine UTC dateMillis with local hour/minute to Supabase timestamptz string
fun combineDateTime(dateMillis: Long, hour: Int, minute: Int): String {
    // Get a calendar instance in UTC time zone
    val utcCalendar = Calendar.getInstance(
        TimeZone.getTimeZone("UTC")
        // Apply the extracted date
    ).apply {
        timeInMillis = dateMillis
    }

    // Convert utcCalendar to users' time zone and combines it with hour & minute
    val localCalendar = Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCalendar.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCalendar.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCalendar.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    // Create a Supabase timestamptz, UTC string formatter
    val formatter = SimpleDateFormat(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        Locale.US
    ).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    // Return the formatted date and time
    return formatter.format(localCalendar.time)
}

// Converts a Supabase timestamptz string to a human-readable string
fun timestampToText(supabaseTimestamp: String?): String {
    // If timestamp is null, return empty string
    if (supabaseTimestamp.isNullOrBlank()) return ""

    // Create a Supabase timestamptz, UTC string formatter
    val timestampToUTC = SimpleDateFormat(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        Locale.US
    ).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    // Create a UTC string to human-readable formatter
    val formatter = SimpleDateFormat(
        "MMM dd, yyyy 'at' h:mm a",
        Locale.getDefault()
    )

    // Parse the Supabase timestamptz string to a date
    val date = timestampToUTC.parse(supabaseTimestamp) ?: return ""

    // Return the formatted date and time
    return formatter.format(date)
}

// Converts instant to specific text format
fun instantToText(instant: Instant?): String {
    // If instant is null, return empty string
    if (instant == null) return ""

    // Create a instant to human-readable formatter
    val formatter = SimpleDateFormat(
        "MMM dd, yyyy 'at' h:mm a",
        Locale.getDefault()
    )

    // Convert Instant to Date and format it
    val date = Date(instant.toEpochMilliseconds())
    return formatter.format(date)
}