package com.example.myapplication

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val NavCyan = Color(0xFF40E8FF)
private val NavTextPrimary = Color(0xFFFFFFFF)
private val NavTextMuted = Color(0xFFB9C7C2)
private val NavCard = Color(0xFF0C171B)
private val NavCardBorder = Color(0xFF1E3A44)
private val NavWarn = Color(0xFFFFB74D)
private val NavChipBorder = Color(0xFF3A4A44)

/**
 * Destination entry and route planning. Rendered with the same 180° rotation
 * as the settings screen so the controls are readable when the phone is
 * mounted upside down (but not mirrored, because it is used directly).
 */
@Composable
fun NavigationScreen(
    origin: GeoPoint?,
    activeRoute: NavRoute?,
    onStartRoute: (NavRoute) -> Unit,
    onEndRoute: () -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<NavPlace>()) }
    var searching by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        searching = true
        error = null
        scope.launch {
            results = searchNavPlaces(trimmed)
            searching = false
            if (results.isEmpty()) error = "No places found. Try a different name."
        }
    }

    fun startRoute(place: NavPlace) {
        val start = origin
        if (start == null) {
            error = "Waiting for a GPS fix. Move to an open area and try again."
            return
        }
        planning = true
        error = null
        scope.launch {
            val route = planNavRoute(start, place)
            planning = false
            if (route == null) {
                error = "Could not calculate a route. Check your connection."
            } else {
                onStartRoute(route)
                results = emptyList()
                query = ""
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeContentPadding()
            .graphicsLayer { rotationZ = 180f }
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("Back", color = NavCyan, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.size(8.dp))
            Text(
                text = "Navigation",
                color = NavTextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (activeRoute != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NavCard)
                    .border(1.dp, NavCardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Navigating to",
                        color = NavTextMuted,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                    )
                    Text(
                        text = activeRoute.destinationName,
                        color = NavTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onEndRoute) {
                    Text("End", color = NavWarn, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                error = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search destination") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (searching || planning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = NavCyan,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.size(12.dp))
                Text(
                    text = if (planning) "Calculating route…" else "Searching…",
                    color = NavTextMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.size(12.dp))
            }
            TextButton(
                onClick = { runSearch() },
                enabled = !searching && !planning && query.isNotBlank(),
            ) {
                Text("Search", color = if (query.isNotBlank()) NavCyan else NavTextMuted)
            }
        }

        error?.let { message ->
            Text(
                text = message,
                color = NavWarn,
                fontSize = 14.sp,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            results.forEach { place ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !planning) { startRoute(place) }
                        .padding(vertical = 10.dp),
                ) {
                    Text(
                        text = place.name,
                        color = NavTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (place.address.isNotBlank()) {
                        Text(
                            text = place.address,
                            color = NavTextMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider(color = NavCardBorder)
            }
        }
    }
}

/* --------------------------------- banner --------------------------------- */

@Composable
fun NavigationBanner(guidance: NavigationGuidance, unit: SpeedUnit) {
    val imperial = unit == SpeedUnit.MILES_PER_HOUR
    val accent = if (guidance.offRoute) NavWarn else NavCyan
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NavCard)
            .border(1.dp, NavCardBorder, shape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ManeuverIcon(
            type = guidance.maneuver,
            modifier = Modifier.size(52.dp),
            color = accent,
        )
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (guidance.arrived) {
                    "Arrived"
                } else {
                    formatNavDistance(guidance.distanceToManeuverMeters, imperial)
                },
                color = accent,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = guidance.instruction,
                color = NavTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.size(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (guidance.arrived) "—" else formatNavDuration(guidance.remainingSeconds),
                color = NavTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = formatNavDistance(guidance.remainingMeters, imperial),
                color = NavTextMuted,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ManeuverIcon(
    type: ManeuverType,
    modifier: Modifier = Modifier,
    color: Color = NavCyan,
) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.13f
        val center = this.center
        val radius = size.minDimension / 2f

        when (type) {
            ManeuverType.ARRIVE -> {
                drawCircle(
                    color = color,
                    radius = radius * 0.82f,
                    center = center,
                    style = Stroke(width = stroke * 0.7f),
                )
                val path = Path().apply {
                    moveTo(center.x - radius * 0.42f, center.y + radius * 0.02f)
                    lineTo(center.x - radius * 0.08f, center.y + radius * 0.36f)
                    lineTo(center.x + radius * 0.48f, center.y - radius * 0.38f)
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }

            ManeuverType.ROUNDABOUT -> {
                drawArc(
                    color = color,
                    startAngle = 160f,
                    sweepAngle = 280f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                val tip = Offset(center.x, center.y - radius * 0.62f)
                val head = Path().apply {
                    moveTo(tip.x, tip.y - radius * 0.18f)
                    lineTo(tip.x - radius * 0.18f, tip.y + radius * 0.06f)
                    lineTo(tip.x + radius * 0.18f, tip.y + radius * 0.06f)
                    close()
                }
                drawPath(head, color = color)
            }

            else -> {
                val rotation = when (type) {
                    ManeuverType.SLIGHT_LEFT -> -45f
                    ManeuverType.LEFT -> -90f
                    ManeuverType.SHARP_LEFT -> -135f
                    ManeuverType.SLIGHT_RIGHT -> 45f
                    ManeuverType.RIGHT -> 90f
                    ManeuverType.SHARP_RIGHT -> 135f
                    ManeuverType.UTURN -> 180f
                    else -> 0f
                }
                rotate(degrees = rotation, pivot = center) {
                    val top = center.y - radius * 0.72f
                    val bottom = center.y + radius * 0.72f
                    drawLine(
                        color = color,
                        start = Offset(center.x, bottom),
                        end = Offset(center.x, top),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    val head = Path().apply {
                        moveTo(center.x, top - radius * 0.24f)
                        lineTo(center.x - radius * 0.26f, top + radius * 0.1f)
                        lineTo(center.x + radius * 0.26f, top + radius * 0.1f)
                        close()
                    }
                    drawPath(head, color = color)
                }
            }
        }
    }
}

/* ------------------------------ home button ------------------------------- */

@Composable
fun NavigationButton(
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .border(1.dp, if (active) NavCyan else NavChipBorder, RoundedCornerShape(percent = 50))
            .background(if (active) NavCyan.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ManeuverIcon(
            type = ManeuverType.STRAIGHT,
            modifier = Modifier.size(18.dp),
            color = if (active) NavCyan else NavTextPrimary,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = "Navigate",
            color = if (active) NavCyan else NavTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
