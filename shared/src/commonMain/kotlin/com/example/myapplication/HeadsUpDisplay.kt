package com.example.myapplication

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Unit used to display the current speed. */
enum class SpeedUnit(val suffix: String) {
    KILOMETERS_PER_HOUR("km/h"),
    MILES_PER_HOUR("mph"),
}

data class HudState(
    val speedKmh: Int,
    val headingDegrees: Int,
    val status: String,
    val unit: SpeedUnit = SpeedUnit.KILOMETERS_PER_HOUR,
)

// Palette sampled from the instrument-cluster reference.
private val HudBg = Color.Black
private val Cyan = Color(0xFF22D3EE)
private val GaugeTrack = Color(0xFF1C4B56)
private val TickDim = Color(0xFF3A5560)
private val TextPrimary = Color(0xFFF2F7F4)
private val TextMuted = Color(0xFF8A9A94)
private val NeedleYellow = Color(0xFFFFB300)
private val StatusPaused = Color(0xFFFFB74D)

private val CardinalPoints = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

@Composable
fun HeadsUpDisplay(
    visible: Boolean,
    platformName: String,
    state: HudState,
    clock: HudClock,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it / 3 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it / 3 }) + fadeOut(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(HudBg)
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SpeedGauge(state)
                }
                Box(Modifier.weight(1.15f), contentAlignment = Alignment.Center) {
                    ClockBlock(clock)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Compass(state.headingDegrees)
                }
            }

            Footer(status = state.status, platformName = platformName)
        }
    }
}

/* ------------------------------- speed gauge ------------------------------ */

@Composable
private fun SpeedGauge(state: HudState) {
    val displaySpeed = when (state.unit) {
        SpeedUnit.KILOMETERS_PER_HOUR -> state.speedKmh
        SpeedUnit.MILES_PER_HOUR -> (state.speedKmh * 0.621371f).roundToInt()
    }
    // Full scale for the arc; real GPS speed can exceed the old simulated range.
    val progress = (state.speedKmh / 200f).coerceIn(0f, 1f)

    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth * 0.96f, maxHeight * 0.80f)
        val strokeWidth = (diameter.value * 0.02f).coerceIn(2.5f, 6f).dp

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = strokeWidth.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke / 2f, stroke / 2f)

                    drawArc(
                        color = GaugeTrack,
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    if (progress > 0f) {
                        drawArc(
                            color = Cyan,
                            startAngle = 135f,
                            sweepAngle = 270f * progress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Text(
                    text = displaySpeed.toString().padStart(3, '0'),
                    color = Cyan,
                    fontSize = (diameter.value * 0.285f).sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (diameter.value * 0.012f).sp,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = state.unit.suffix,
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/* --------------------------------- clock ---------------------------------- */

@Composable
private fun ClockBlock(clock: HudClock) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = clock.time,
            color = TextPrimary,
            fontSize = 60.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = clock.date,
            color = TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 4.sp,
        )
    }
}

/* -------------------------------- compass --------------------------------- */

@Composable
private fun Compass(headingDegrees: Int) {
    val heading = ((headingDegrees % 360) + 360) % 360
    val cardinal = CardinalPoints[((heading + 22) / 45) % 8]

    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth * 0.96f, maxHeight * 0.78f)

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(diameter)) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = this.center
                    val radius = size.minDimension / 2f - 2.dp.toPx()

                    drawCircle(
                        color = GaugeTrack,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )

                    // 24 ticks, 15 degrees apart; the cardinals are cyan and longer.
                    for (index in 0 until 24) {
                        val isCardinal = index % 6 == 0
                        val outer = radius - 2.dp.toPx()
                        val inner = radius - (if (isCardinal) 16.dp else 9.dp).toPx()
                        drawLine(
                            color = if (isCardinal) Cyan else TickDim,
                            start = pointOnCircle(center, outer, index * 15f),
                            end = pointOnCircle(center, inner, index * 15f),
                            strokeWidth = (if (isCardinal) 3.5f else 1.8f).dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Needle points to the current heading (0 = north / up).
                    rotate(degrees = heading.toFloat(), pivot = center) {
                        val halfBase = radius * 0.085f
                        val path = Path().apply {
                            moveTo(center.x, center.y - radius * 0.78f)
                            lineTo(center.x - halfBase, center.y)
                            lineTo(center.x + halfBase, center.y)
                            close()
                        }
                        drawPath(path, color = NeedleYellow)
                    }

                    drawCircle(color = Cyan, radius = 4.dp.toPx(), center = center)
                }

                val edge = diameter * 0.13f
                CardinalLabel("N", Modifier.align(Alignment.TopCenter).padding(top = edge))
                CardinalLabel("S", Modifier.align(Alignment.BottomCenter).padding(bottom = edge))
                CardinalLabel("E", Modifier.align(Alignment.CenterEnd).padding(end = edge))
                CardinalLabel("W", Modifier.align(Alignment.CenterStart).padding(start = edge))
            }

            Text(
                text = "${heading}°  $cardinal",
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun CardinalLabel(text: String, modifier: Modifier) {
    Text(
        text = text,
        color = TextPrimary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier,
    )
}

/* --------------------------------- footer --------------------------------- */

@Composable
private fun Footer(status: String, platformName: String) {
    val isLive = status.equals("GPS ready", ignoreCase = true)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (isLive) Cyan else StatusPaused),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = status,
            color = TextMuted,
            fontSize = 14.sp,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = platformName.uppercase(),
            color = TextMuted.copy(alpha = 0.65f),
            fontSize = 10.sp,
            letterSpacing = 1.sp,
        )
    }
}

/* --------------------------------- helpers -------------------------------- */

private fun pointOnCircle(center: Offset, radius: Float, degrees: Float): Offset {
    val radians = degrees * PI.toFloat() / 180f
    return Offset(
        x = center.x + radius * cos(radians),
        y = center.y + radius * sin(radians),
    )
}
