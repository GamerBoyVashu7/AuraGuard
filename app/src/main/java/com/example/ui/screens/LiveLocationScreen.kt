package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.LocationHistoryPoint
import com.example.data.model.RegisteredDevice
import com.example.ui.components.BatteryBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AuraDashboardData
import com.example.viewmodel.UiState
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveLocationScreen(
    data: AuraDashboardData,
    selectedDeviceId: String?,
    locationHistoryState: UiState<List<LocationHistoryPoint>>,
    onSetSharingMode: (mode: String, durationMinutes: Int) -> Unit,
    onSelectDevice: (String?) -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    val myDevice = data.currentDevice
    val visibleDevices = data.devices.filter { !it.revoked }
    val trackedDevices = visibleDevices.filter { it.latitude != null && it.longitude != null }
    val selectedDevice = visibleDevices.firstOrNull { it.id == selectedDeviceId } ?: myDevice ?: visibleDevices.firstOrNull()
    val hasMapsKey = BuildConfig.MAPS_API_KEY.isNotBlank() && BuildConfig.MAPS_API_KEY != "MY_MAPS_API_KEY"
    val historyPoints = (locationHistoryState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Family GPS", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Authorized real-time coordinates & consent-based location history",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val mode = myDevice?.sharingMode ?: "off"
                StatusPill(
                    text = mode.uppercase(),
                    color = when (mode) {
                        "live" -> aura.emerald
                        "temporary" -> aura.amber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    pulsing = mode != "off"
                )
            }
        }

        if (!data.permissions.anyLocationGranted) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.amber) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Location Permission Required", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Grant GPS permission to share this phone's coordinates with approved family devices.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenPermissions) {
                            Text("Grant")
                        }
                    }
                }
            }
        }

        // Interactive Map or Tactical Radar Fallback
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = aura.electricBlue,
                cornerRadius = 22.dp
            ) {
                if (hasMapsKey) {
                    val focusLat = selectedDevice?.latitude ?: trackedDevices.firstOrNull()?.latitude ?: 37.4220
                    val focusLng = selectedDevice?.longitude ?: trackedDevices.firstOrNull()?.longitude ?: -122.0841
                    val cameraPositionState = androidx.compose.runtime.remember(focusLat, focusLng) {
                        CameraPositionState(
                            position = CameraPosition.fromLatLngZoom(LatLng(focusLat, focusLng), 13f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp)
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        GoogleMap(
                            modifier = Modifier.fillMaxSize(),
                            cameraPositionState = cameraPositionState
                        ) {
                            trackedDevices.forEach { dev ->
                                val lat = dev.latitude ?: return@forEach
                                val lng = dev.longitude ?: return@forEach
                                Marker(
                                    state = MarkerState(position = LatLng(lat, lng)),
                                    title = dev.deviceName,
                                    snippet = "${dev.ownerName} • ${dev.sharingMode.uppercase()} • ${dev.batteryLevel}%"
                                )
                            }
                            if (selectedDevice?.locationHistoryConsent == true && historyPoints.size >= 2) {
                                Polyline(
                                    points = historyPoints.map { LatLng(it.latitude, it.longitude) },
                                    color = aura.electricBlue,
                                    width = 8f
                                )
                            }
                        }
                    }
                } else {
                    TacticalRadarMapCanvas(
                        devices = trackedDevices,
                        selectedDeviceId = selectedDevice?.id,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = aura.electricBlue.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.maps_key_missing_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // This Device Location Sharing Controls
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.emerald) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = aura.emerald)
                    Text("This Device Sharing Controls", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                val currentMode = myDevice?.sharingMode ?: "off"
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = currentMode == "off",
                        onClick = { onSetSharingMode("off", 0) },
                        label = { Text("Paused") },
                        leadingIcon = { Icon(Icons.Rounded.LocationOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("gps_pause_chip")
                    )
                    FilterChip(
                        selected = currentMode == "live",
                        onClick = { onSetSharingMode("live", 0) },
                        label = { Text("Live GPS") },
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("gps_live_chip")
                    )
                    FilterChip(
                        selected = currentMode == "temporary",
                        onClick = { onSetSharingMode("temporary", 15) },
                        label = { Text("Temp 15m") },
                        leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("gps_temp_15_chip")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onSetSharingMode("temporary", 60) },
                        label = { Text("Temp 1h") },
                        modifier = Modifier.testTag("gps_temp_60_chip")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onSetSharingMode("temporary", 240) },
                        label = { Text("Temp 4h") }
                    )
                }
                if (myDevice?.sharingMode == "temporary" && myDevice.tempSharingUntilMs > System.currentTimeMillis()) {
                    val until = SimpleDateFormat("HH:mm", Locale.US).format(Date(myDevice.tempSharingUntilMs))
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Temporary sharing automatically pauses at $until",
                        style = MaterialTheme.typography.labelMedium,
                        color = aura.amber
                    )
                }
            }
        }

        // Family Devices Location List
        item {
            Text("Connected Family Locations (${visibleDevices.size})", style = MaterialTheme.typography.titleLarge)
        }

        if (visibleDevices.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.LocationOn,
                    title = "No Family Devices Online",
                    message = "Approve family devices in the Family tab to view shared coordinates."
                )
            }
        } else {
            items(visibleDevices, key = { it.id }) { dev ->
                val isSelected = selectedDevice?.id == dev.id
                val coordText = if (dev.sharingMode != "off" && dev.latitude != null && dev.longitude != null) {
                    "%.5f, %.5f".format(dev.latitude, dev.longitude)
                } else if (dev.latitude != null && dev.longitude != null) {
                    "Last known: %.4f, %.4f".format(dev.latitude, dev.longitude)
                } else {
                    "Location sharing paused"
                }
                val updatedStr = if (dev.lastHeartbeatMs > 0L) {
                    SimpleDateFormat("MMM d, HH:mm:ss", Locale.US).format(Date(dev.lastHeartbeatMs))
                } else "Just now"

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = if (isSelected) aura.electricBlue else null,
                    onClick = { onSelectDevice(dev.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (dev.id == data.currentDeviceId) "${dev.deviceName} (This Phone)" else dev.deviceName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${dev.ownerName} • Updated $updatedStr",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BatteryBadge(level = dev.batteryLevel, charging = dev.charging)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = coordText,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (dev.sharingMode != "off") aura.electricBlue else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusPill(
                            text = dev.sharingMode.uppercase(),
                            color = if (dev.sharingMode == "off") MaterialTheme.colorScheme.onSurfaceVariant else aura.emerald
                        )
                    }
                }
            }
        }

        // Consent-Gated Location History
        selectedDevice?.let { target ->
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.cyberViolet) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = aura.cyberViolet)
                        Text("Location History: ${target.deviceName}", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (!target.locationHistoryConsent) {
                        Text(
                            text = "Location history is disabled because ${target.ownerName} has not granted explicit Location History Consent.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (historyPoints.isEmpty()) {
                        Text(
                            text = "Consent granted. Location history points will appear as GPS updates are recorded.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            historyPoints.take(8).forEach { pt ->
                                val time = pt.createdAt?.toDate()?.let {
                                    SimpleDateFormat("HH:mm:ss", Locale.US).format(it)
                                } ?: "--:--"
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "%.5f, %.5f".format(pt.latitude, pt.longitude),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = aura.electricBlue
                                    )
                                    Text(
                                        text = "$time • ±${pt.accuracyMeters.toInt()}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TacticalRadarMapCanvas(
    devices: List<RegisteredDevice>,
    selectedDeviceId: String?,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    val infinite = rememberInfiniteTransition(label = "radar")
    val sweepAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )

    Box(
        modifier = modifier.background(if (aura.isDark) Color(0xFF070C16) else Color(0xFFE7EFFC))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.44f

            // Concentric rings
            listOf(0.33f, 0.66f, 1.0f).forEach { factor ->
                drawCircle(
                    color = aura.electricBlue.copy(alpha = 0.25f),
                    radius = maxR * factor,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            // Crosshairs
            drawLine(
                color = aura.electricBlue.copy(alpha = 0.16f),
                start = Offset(0f, center.y),
                end = Offset(size.width, center.y),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = aura.electricBlue.copy(alpha = 0.16f),
                start = Offset(center.x, 0f),
                end = Offset(center.x, size.height),
                strokeWidth = 1.dp.toPx()
            )

            // Sweep beam
            val rad = Math.toRadians(sweepAngle.toDouble())
            val end = Offset(
                x = center.x + (cos(rad) * maxR).toFloat(),
                y = center.y + (sin(rad) * maxR).toFloat()
            )
            drawLine(
                color = aura.electricBlue.copy(alpha = 0.65f),
                start = center,
                end = end,
                strokeWidth = 2.5.dp.toPx()
            )

            // Plot beacons
            if (devices.isNotEmpty()) {
                val avgLat = devices.mapNotNull { it.latitude }.average()
                val avgLng = devices.mapNotNull { it.longitude }.average()
                devices.forEachIndexed { idx, dev ->
                    val lat = dev.latitude ?: return@forEachIndexed
                    val lng = dev.longitude ?: return@forEachIndexed
                    val dx = ((lng - avgLng) * 1800.0).toFloat().coerceIn(-maxR * 0.78f, maxR * 0.78f)
                    val dy = ((avgLat - lat) * 1800.0).toFloat().coerceIn(-maxR * 0.78f, maxR * 0.78f)
                    val pos = if (dx == 0f && dy == 0f) {
                        val angle = idx * 1.3
                        Offset(center.x + (cos(angle) * maxR * 0.25f).toFloat(), center.y + (sin(angle) * maxR * 0.25f).toFloat())
                    } else {
                        Offset(center.x + dx, center.y + dy)
                    }
                    val dotColor = if (dev.id == selectedDeviceId) aura.emerald else aura.cyberViolet
                    drawCircle(color = dotColor.copy(alpha = 0.28f), radius = 16.dp.toPx(), center = pos)
                    drawCircle(color = dotColor, radius = 6.dp.toPx(), center = pos)
                }
            } else {
                drawCircle(color = aura.electricBlue, radius = 6.dp.toPx(), center = center)
            }
        }

        Surface(
            color = aura.canvasDeep.copy(alpha = 0.78f),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "GPS RADAR • ${devices.size} BEACONS",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = aura.electricBlue,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}
