package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhonelinkOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RegisteredDevice
import com.example.data.model.SecurityEvent
import com.example.ui.components.BatteryBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricStatCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AuraDashboardData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    data: AuraDashboardData,
    onNavigateRoute: (String) -> Unit,
    onQuickAlarm: (RegisteredDevice) -> Unit,
    onOpenAiAdvisor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    val totalDevices = data.devices.size
    val onlineDevices = data.devices.count { it.online && !it.revoked }
    val offlineDevices = (totalDevices - onlineDevices).coerceAtLeast(0)
    val familyCount = data.familyMembers.count { it.status == "approved" }.coerceAtLeast(
        if (data.familyGroup != null) data.familyGroup.memberUids.size else 1
    )
    val wrongPinCount = data.securityEvents.count { it.eventType == "wrong_pin" }
    val criticalAlerts = data.securityEvents.count { it.severity == "critical" && !it.acknowledged }
    val myDevice = data.currentDevice

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Security Command Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                accentColor = if (criticalAlerts > 0) aura.crimson else aura.electricBlue,
                cornerRadius = 24.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_shield),
                        contentDescription = "AuraGuard Shield Command",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp)
                    ) {
                        StatusPill(
                            text = if (criticalAlerts > 0) "$criticalAlerts ACTIVE CRITICAL ALERTS" else "SHIELD OPERATIONAL",
                            color = if (criticalAlerts > 0) aura.crimson else aura.emerald,
                            pulsing = true
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = data.familyGroup?.name ?: "Personal Protection Node",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    myDevice?.let { dev ->
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "This Device: ${dev.deviceName}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "GPS: ${dev.sharingMode.uppercase()} • Vault PIN: ${if (data.vaultState.pinConfigured) "SET" else "OPEN"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BatteryBadge(level = dev.batteryLevel, charging = dev.charging)
                    } ?: Text(
                        text = "Initializing device telemetry...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2x2 Metrics Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricStatCard(
                    title = "Connected Devices",
                    value = totalDevices.toString(),
                    subtitle = "Protected endpoints",
                    icon = Icons.Rounded.Devices,
                    accentColor = aura.electricBlue,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("devices") }
                )
                MetricStatCard(
                    title = "Online Devices",
                    value = onlineDevices.toString(),
                    subtitle = "$offlineDevices offline",
                    icon = Icons.Rounded.GppGood,
                    accentColor = aura.emerald,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("devices") }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricStatCard(
                    title = "Family Members",
                    value = familyCount.toString(),
                    subtitle = if (data.familyGroup == null) "Tap to setup" else "Code ${data.familyGroup.inviteCode}",
                    icon = Icons.Rounded.Groups,
                    accentColor = aura.cyberViolet,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("family") }
                )
                MetricStatCard(
                    title = "Wrong PIN Traps",
                    value = wrongPinCount.toString(),
                    subtitle = if (data.vaultState.intruderTrapArmed) "Trap armed" else "Trap paused",
                    icon = Icons.Rounded.Password,
                    accentColor = if (wrongPinCount > 0) aura.crimson else aura.amber,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("alerts") }
                )
            }
        }

        // AI Security Advisor Launcher Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_ai_advisor_card"),
                accentColor = aura.cyberViolet,
                onClick = onOpenAiAdvisor
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(aura.cyberViolet.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "AI Security Advisor",
                            tint = aura.cyberViolet
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Security Advisor",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Search-grounded theft recovery, nearby safe zones & deep threat analysis",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(text = "GEMINI AI", color = aura.cyberViolet)
                }
            }
        }

        // Quick Alarm & Rapid Response Controls
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.crimson) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quick Alarm & Response", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onNavigateRoute("remote_alarm") }) {
                        Text("All Alarms")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val target = data.devices.firstOrNull { !it.revoked }
                if (target != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onQuickAlarm(target) },
                            colors = ButtonDefaults.buttonColors(containerColor = aura.crimson),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_alarm_button")
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Ring ${target.deviceName.take(14)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("camera_requests") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Camera Check")
                        }
                    }
                } else {
                    Text(
                        text = "No active devices registered yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Live Security Activity Timeline Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Security Activity Timeline", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { onNavigateRoute("security_history") }) {
                    Text("Full History")
                }
            }
        }

        if (data.securityEvents.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Shield,
                    title = "No Security Incidents Yet",
                    message = "All family devices are verified and operating normally. Intruder traps, alarms, and device joins appear here in real time."
                )
            }
        } else {
            items(data.securityEvents.take(5), key = { it.id }) { event ->
                SecurityTimelineRow(event = event, onClick = { onNavigateRoute("alerts") })
            }
        }
    }
}

@Composable
fun SecurityTimelineRow(
    event: SecurityEvent,
    onClick: () -> Unit
) {
    val aura = LocalAuraColors.current
    val color = when (event.severity) {
        "critical" -> aura.crimson
        "warning" -> aura.amber
        else -> aura.electricBlue
    }
    val timeText = event.createdAt?.toDate()?.let {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(it)
    } ?: SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date())

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = color,
        cornerRadius = 16.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (event.eventType) {
                        "wrong_pin" -> Icons.Rounded.Password
                        "alarm_triggered" -> Icons.Rounded.NotificationsActive
                        "camera_request" -> Icons.Rounded.PhotoCamera
                        "location_change" -> Icons.Rounded.LocationOn
                        "device_removed" -> Icons.Rounded.PhonelinkOff
                        else -> Icons.Rounded.WarningAmber
                    },
                    contentDescription = event.title,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = event.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                color = color.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = color,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
