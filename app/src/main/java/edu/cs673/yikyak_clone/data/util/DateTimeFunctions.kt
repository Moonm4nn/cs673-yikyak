package edu.cs673.yikyak_clone.data.util

import kotlinx.datetime.Instant
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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

    // Create an instant to human-readable formatter
    val formatter = SimpleDateFormat(
        "MMM dd, yyyy 'at' h:mm a",
        Locale.getDefault()
    )

    // Convert Instant to Date and format it
    val date = Date(instant.toEpochMilliseconds())
    return formatter.format(date)
}

/**Converts a post creation timestamp to a relative time string.
 *
 */
fun relativeTimeText(
    instant: Instant,
    nowMillis: Long = System.currentTimeMillis()
): String {

    val elapsedSeconds = (
            (nowMillis - instant.toEpochMilliseconds()) / 1000
            ).coerceAtLeast(0)

    return when {
        elapsedSeconds < 60 ->
            "Just now"

        elapsedSeconds < 3600 ->
            "${elapsedSeconds / 60}m ago"

        elapsedSeconds < 86400 ->
            "${elapsedSeconds / 3600}h ago"

        elapsedSeconds < 604800 ->
            "${elapsedSeconds / 86400}d ago"

        else ->
            instantToText(instant)
    }
}