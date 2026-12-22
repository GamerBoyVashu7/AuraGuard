package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CameraRequest
import com.example.data.model.RegisteredDevice
import com.example.data.model.RemoteAlarmCommand
import com.example.ui.components.BatteryBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.decodeBase64ToImageBitmap
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AuraDashboardData

@Composable
fun RemoteAlarmScreen(
    data: AuraDashboardData,
    isBusy: Boolean,
    onTriggerAlarm: (RegisteredDevice, String) -> Unit,
    onStopAlarm: (RemoteAlarmCommand) -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    val activeDevices = data.devices.filter { !it.revoked }
    var selectedDeviceId by remember(activeDevices) {
        mutableStateOf(activeDevices.firstOrNull()?.id.orEmpty())
    }
    var customMessage by remember {
        mutableStateOf("Lost phone alert from AuraGuard family circle. Please respond.")
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Remote Lost-Phone Alarm", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Dispatch a full-screen warning and loud emergency siren to any authorized connected device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.crimson) {
                Text("1. Select Target Device", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                if (activeDevices.isEmpty()) {
                    Text(
                        text = "No active devices connected.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeDevices.forEach { dev ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                RadioButton(
                                    selected = selectedDeviceId == dev.id,
                                    onClick = { selectedDeviceId = dev.id }
                                )
                                Column {
                                    Text(
                                        text = if (dev.id == data.currentDeviceId) "${dev.deviceName} (This Phone)" else dev.deviceName,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${dev.ownerName} • ${if (dev.online) "Online" else "Offline"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            BatteryBadge(level = dev.batteryLevel, charging = dev.charging)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customMessage,
                        onValueChange = { customMessage = it.take(180) },
                        label = { Text("Warning Message Shown on Screen") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val target = activeDevices.firstOrNull { it.id == selectedDeviceId }
                    Button(
                        onClick = { if (target != null) onTriggerAlarm(target, customMessage) },
                        enabled = !isBusy && target != null,
                        colors = ButtonDefaults.buttonColors(containerColor = aura.crimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("dispatch_remote_alarm_button")
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Trigger Loud Lost-Phone Alarm")
                    }
                }
            }
        }

        item {
            Text("Command Delivery Status (${data.remoteAlarms.size})", style = MaterialTheme.typography.titleLarge)
        }

        if (data.remoteAlarms.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "No Alarm Commands Sent",
                    message = "When you ring a lost family device, real-time delivery and silence status appears here."
                )
            }
        } else {
            items(data.remoteAlarms, key = { it.id }) { alarm ->
                val isActive = alarm.status in listOf("pending", "delivered", "ringing")
                val statusColor = when (alarm.status) {
                    "ringing" -> aura.crimson
                    "pending", "delivered" -> aura.amber
                    else -> aura.emerald
                }
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = statusColor) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alarm.targetDeviceName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Triggered by ${alarm.triggeredByName} (${alarm.triggeredByDeviceName})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = alarm.status.uppercase(),
                            color = statusColor,
                            pulsing = isActive
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(alarm.message, style = MaterialTheme.typography.bodyMedium)
                    if (isActive) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onStopAlarm(alarm) },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = aura.crimson)
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Stop Alarm Command")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CameraRequestsScreen(
    data: AuraDashboardData,
    isBusy: Boolean,
    onRequestCamera: (RegisteredDevice) -> Unit,
    onApproveAndCapture: (CameraRequest, androidx.lifecycle.LifecycleOwner) -> Unit,
    onRejectOrEnd: (CameraRequest, reject: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activeDevices = data.devices.filter { !it.revoked }
    val incoming = data.pendingIncomingCameraRequests

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Remote Camera Security", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Explicit two-way consent camera check. Cameras never activate silently or without owner approval.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Prominent Camera-Active / Pending Approval Indicator
        if (incoming.isNotEmpty()) {
            item {
                Text("Incoming Requests for This Phone", style = MaterialTheme.typography.titleLarge, color = aura.amber)
            }
            items(incoming, key = { "in_${it.id}" }) { req ->
                val activeNow = req.status == "approved"
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = if (activeNow) aura.crimson else aura.amber
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = if (activeNow) "CAMERA ACTIVE" else "APPROVAL REQUIRED",
                            color = if (activeNow) aura.crimson else aura.amber,
                            pulsing = true
                        )
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "Camera Indicator",
                            tint = if (activeNow) aura.crimson else aura.amber
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${req.requesterName} (${req.requesterDeviceName}) requested a camera check",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Approving captures one verification frame with a visible Camera Active notification.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRejectOrEnd(req, !activeNow) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (activeNow) "End Session" else "Reject")
                        }
                        if (!activeNow) {
                            Button(
                                onClick = { onApproveAndCapture(req, lifecycleOwner) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("approve_camera_request_button")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Approve & Capture")
                            }
                        }
                    }
                }
            }
        }

        // Send Camera Request to Family Device
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.electricBlue) {
                Text("Request Camera Assistance", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                if (activeDevices.isEmpty()) {
                    Text(
                        text = "Connect an authorized device to request camera verification.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        activeDevices.forEach { dev ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.deviceName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (dev.cameraConsent) "${dev.ownerName} • Consent ON" else "${dev.ownerName} • Consent OFF",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (dev.cameraConsent) aura.emerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onRequestCamera(dev) },
                                    enabled = !isBusy,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Request")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Session History & Transferred Photos
        item {
            Text("Camera Sessions & Transfers (${data.cameraRequests.size})", style = MaterialTheme.typography.titleLarge)
        }

        if (data.cameraRequests.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.PhotoCamera,
                    title = "No Camera Sessions",
                    message = "Approved remote camera verification captures will be securely transferred here."
                )
            }
        } else {
            items(data.cameraRequests, key = { it.id }) { req ->
                val bmp = remember(req.photoBase64) { decodeBase64ToImageBitmap(req.photoBase64) }
                val pillColor = when (req.status) {
                    "captured" -> aura.emerald
                    "approved" -> aura.crimson
                    "pending" -> aura.amber
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = pillColor) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${req.requesterName} -> ${req.targetDeviceName}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "From ${req.requesterDeviceName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(text = req.status.uppercase(), color = pillColor)
                    }
                    if (bmp != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = aura.emerald.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Transferred camera verification image",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
            }
        }
    }
}
