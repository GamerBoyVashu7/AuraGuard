package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.SecurityEvent
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.decodeBase64ToImageBitmap
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AuraDashboardData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecurityAlertsScreen(
    data: AuraDashboardData,
    onAcknowledgeAlert: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    var selectedFilter by remember { mutableStateOf("all") }

    val filtered = remember(data.securityEvents, selectedFilter) {
        when (selectedFilter) {
            "critical" -> data.securityEvents.filter { it.severity == "critical" }
            "wrong_pin" -> data.securityEvents.filter { it.eventType == "wrong_pin" }
            "alarm" -> data.securityEvents.filter { it.eventType == "alarm_triggered" }
            "camera" -> data.securityEvents.filter { it.eventType == "camera_request" }
            else -> data.securityEvents
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Security Alerts", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Intruder snapshots, suspicious logins & emergency triggers",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val unread = data.securityEvents.count { !it.acknowledged }
                StatusPill(
                    text = "$unread UNREAD",
                    color = if (unread > 0) aura.crimson else aura.emerald
                )
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "all" to "All",
                    "critical" to "Critical",
                    "wrong_pin" to "Wrong PIN",
                    "alarm" to "Alarms",
                    "camera" to "Camera"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.NotificationsOff,
                    title = "No Alerts Match Filter",
                    message = "Security alerts from connected devices, failed vault PIN traps, and family invites appear here."
                )
            }
        } else {
            items(filtered, key = { it.id }) { event ->
                SecurityAlertDetailCard(
                    event = event,
                    onAcknowledge = { onAcknowledgeAlert(event.id) }
                )
            }
        }
    }
}

@Composable
private fun SecurityAlertDetailCard(
    event: SecurityEvent,
    onAcknowledge: () -> Unit
) {
    val aura = LocalAuraColors.current
    val accent = when (event.severity) {
        "critical" -> aura.crimson
        "warning" -> aura.amber
        else -> aura.electricBlue
    }
    val photoBitmap = remember(event.photoBase64) { decodeBase64ToImageBitmap(event.photoBase64) }
    val timeText = event.createdAt?.toDate()?.let {
        SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.US).format(it)
    } ?: SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.US).format(Date())

    GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = accent) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(text = event.severity.uppercase(), color = accent)
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(event.title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = event.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Device: ${event.deviceName} • Owner: ${event.ownerName}",
            style = MaterialTheme.typography.labelMedium,
            color = aura.electricBlue
        )

        if (event.latitude != null && event.longitude != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = aura.amber, modifier = Modifier.size(16.dp))
                Text(
                    text = "Coords: %.5f, %.5f".format(event.latitude, event.longitude),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = aura.amber
                )
            }
        }

        if (photoBitmap != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = aura.crimson.copy(alpha = 0.10f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Front-Camera Intruder Verification Snapshot",
                        style = MaterialTheme.typography.labelMedium,
                        color = aura.crimson
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Image(
                        bitmap = photoBitmap,
                        contentDescription = "Captured security verification photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }

        if (!event.acknowledged) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onAcknowledge,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("acknowledge_alert_${event.id}")
            ) {
                Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Acknowledge Alert")
            }
        }
    }
}

@Composable
fun SecurityHistoryScreen(
    data: AuraDashboardData,
    decryptedLocalHistory: List<String>,
    onRefreshLocalHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Security History", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "AES-256-GCM encrypted on-device log & cloud family timeline",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefreshLocalHistory) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh encrypted history", tint = aura.electricBlue)
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.cyberViolet) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, tint = aura.cyberViolet)
                    Text("Keystore-Encrypted Device Log", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (decryptedLocalHistory.isEmpty()) {
                    Text(
                        text = "No local intruder attempts logged in encrypted Keystore storage yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        decryptedLocalHistory.forEach { entry ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = entry,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = aura.electricBlue)
                Text("Cloud Audit Timeline (${data.securityEvents.size})", style = MaterialTheme.typography.titleLarge)
            }
        }

        if (data.securityEvents.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Shield,
                    title = "Timeline Clear",
                    message = "All security, alarm, camera, and membership events are recorded here."
                )
            }
        } else {
            items(data.securityEvents, key = { "hist_${it.id}" }) { evt ->
                SecurityTimelineRow(event = evt, onClick = {})
            }
        }
    }
}
