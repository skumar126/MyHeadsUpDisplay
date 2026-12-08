package com.example.myapplication

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale

actual fun currentClockText(): HudClock {
    val now = NSDate()

    val timeFormatter = NSDateFormatter().apply {
        locale = NSLocale(localeIdentifier = "en_US_POSIX")
        dateFormat = "HH:mm"
    }
    val dateFormatter = NSDateFormatter().apply {
        locale = NSLocale(localeIdentifier = "en_US_POSIX")
        dateFormat = "EEE, dd MMM"
    }

    return HudClock(
        time = timeFormatter.stringFromDate(now),
        date = dateFormatter.stringFromDate(now).uppercase(),
    )
}
