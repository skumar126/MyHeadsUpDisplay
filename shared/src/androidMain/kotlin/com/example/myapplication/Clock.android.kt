package com.example.myapplication

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

actual fun currentClockText(): HudClock {
    val now = Date()
    val time = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(now)
    val date = SimpleDateFormat("EEE, dd MMM", Locale.ENGLISH)
        .format(now)
        .uppercase(Locale.ENGLISH)
    return HudClock(time = time, date = date)
}
