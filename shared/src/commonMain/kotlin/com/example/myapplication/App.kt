package com.example.myapplication

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val Cyan = Color(0xFF22D3EE)
private val LabelColor = Color(0xFFF2F7F4)
private val ChipBorder = Color(0xFF3A4A44)

@Composable
@Preview
fun App() {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cyan,
            onPrimary = Color.Black,
            background = Color.Black,
            surface = Color.Black,
        ),
    ) {
        var hudEnabled by rememberSaveable { mutableStateOf(true) }
        var hudMirrored by rememberSaveable { mutableStateOf(true) }
        var useMiles by rememberSaveable { mutableStateOf(false) }
        var showSettings by rememberSaveable { mutableStateOf(false) }
        var speedKmh by remember { mutableIntStateOf(0) }
        var headingDegrees by remember { mutableIntStateOf(0) }
        var gpsReading by remember { mutableStateOf(GpsReading(null, null, GpsStatus.SEARCHING)) }
        var clock by remember { mutableStateOf(currentClockText()) }
        val platformName = remember { getPlatform().name }
        val gpsSource = remember { createGpsSpeedSource() }

        DisposableEffect(gpsSource) {
            gpsSource.start { reading ->
                reading.speedMetersPerSecond?.let { speedKmh = (it * 3.6).roundToInt() }
                reading.headingDegrees?.let { headingDegrees = it.roundToInt() }
                gpsReading = reading
            }
            onDispose { gpsSource.stop() }
        }

        LaunchedEffect(Unit) {
            while (true) {
                clock = currentClockText()
                delay(1000)
            }
        }

        val status = when {
            !hudEnabled -> "PAUSED"
            gpsReading.status == GpsStatus.READY -> "GPS ready"
            gpsReading.status == GpsStatus.SEARCHING -> "Searching GPS"
            gpsReading.status == GpsStatus.PERMISSION_DENIED -> "GPS permission needed"
            else -> "GPS unavailable"
        }

        // Settings is rendered separately from the home HUD so it can use its
        // own 180° rotation while the home screen keeps its mirror behavior.
        if (showSettings) {
            SettingsScreen(
                hudEnabled = hudEnabled,
                onHudEnabledChange = { hudEnabled = it },
                hudMirrored = hudMirrored,
                onHudMirroredChange = { hudMirrored = it },
                useMiles = useMiles,
                onUseMilesChange = { useMiles = it },
                onBack = { showSettings = false },
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .safeContentPadding()
                    // Mirror the screen for windshield reflection. The display
                    // is always rotated 180° for upside-down mounting.
                    .graphicsLayer {
                        scaleX = if (hudMirrored) -1f else 1f
                        rotationZ = 180f
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HeadsUpDisplay(
                        visible = hudEnabled,
                        platformName = platformName,
                        state = HudState(
                            speedKmh = speedKmh,
                            headingDegrees = headingDegrees,
                            status = status,
                            unit = if (useMiles) SpeedUnit.MILES_PER_HOUR else SpeedUnit.KILOMETERS_PER_HOUR,
                        ),
                        clock = clock,
                        modifier = Modifier.weight(1f),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsButton(onClick = { showSettings = true })
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    hudEnabled: Boolean,
    onHudEnabledChange: (Boolean) -> Unit,
    hudMirrored: Boolean,
    onHudMirroredChange: (Boolean) -> Unit,
    useMiles: Boolean,
    onUseMilesChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeContentPadding()
            .graphicsLayer { rotationZ = 180f }
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text(
                    text = "Back",
                    color = Cyan,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.size(8.dp))
            Text(
                text = "Settings",
                color = LabelColor,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        ToggleRow(
            label = "HUD overlay",
            checked = hudEnabled,
            onCheckedChange = onHudEnabledChange,
        )
        ToggleRow(
            label = "Mirror for reflection",
            checked = hudMirrored,
            onCheckedChange = onHudMirroredChange,
        )
        UnitSelector(
            useMiles = useMiles,
            onUseMilesChange = onUseMilesChange,
        )
        Text(
            text = "The display is rotated 180° by default.",
            color = Color(0xFF8A9A94),
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Settings" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = 2.dp.toPx()
            val center = this.center
            val radius = size.minDimension / 2f

            drawCircle(
                color = LabelColor,
                radius = radius * 0.62f,
                center = center,
                style = Stroke(stroke),
            )
            for (index in 0 until 8) {
                rotate(degrees = index * 45f, pivot = center) {
                    drawLine(
                        color = LabelColor,
                        start = Offset(center.x, center.y - radius * 0.82f),
                        end = Offset(center.x, center.y - radius),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
            drawCircle(
                color = LabelColor,
                radius = stroke * 1.2f,
                center = center,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = LabelColor,
            fontWeight = FontWeight.Medium,
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun UnitSelector(
    useMiles: Boolean,
    onUseMilesChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Units",
            color = LabelColor,
            fontWeight = FontWeight.Medium,
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .border(1.dp, ChipBorder, RoundedCornerShape(percent = 50))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            UnitChip(
                label = "km/h",
                selected = !useMiles,
                onClick = { onUseMilesChange(false) },
            )
            UnitChip(
                label = "mph",
                selected = useMiles,
                onClick = { onUseMilesChange(true) },
            )
        }
    }
}

@Composable
private fun UnitChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(if (selected) Cyan else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color(0xFFB9C7C2),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
