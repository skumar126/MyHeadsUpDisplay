package com.example.myapplication

/** Pre-formatted local time and date, e.g. `00:33` and `TUE, 08 DEC`. */
data class HudClock(
    val time: String,
    val date: String,
)

expect fun currentClockText(): HudClock
