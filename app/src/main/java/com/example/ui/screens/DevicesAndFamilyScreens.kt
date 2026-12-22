package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyMember
import com.example.data.model.RegisteredDevice
import com.example.ui.components.BatteryBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.QrCodeCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AuraDashboardData

@Composable
fun MyDevicesScreen(
    data: AuraDashboardData,
    currentUserId: String,
    onTriggerAlarm: (RegisteredDevice) -> Unit,
    onRequestCamera: (RegisteredDevice) -> Unit,
    onRevokeDevice: (RegisteredDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    var deviceToRevoke by remember { mutableStateOf<RegisteredDevice?>(null) }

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
                Column {
                    Text("Connected Devices", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${data.devices.size} endpoints registered in your security circle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = "${data.devices.count { it.online && !it.revoked }} ONLINE",
                    color = aura.emerald
                )
            }
        }

        if (data.devices.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Devices,
                    title = "No Connected Devices",
                    message = "Devices enrolled under your Google account or approved family circle appear here automatically."
                )
            }
        } else {
            items(data.devices, key = { it.id }) { device ->
                val isMine = device.ownerUid == currentUserId
                val isCurrentPhone = device.id == data.currentDeviceId
                val isAdmin = data.familyGroup?.adminUid == currentUserId
                val accent = when {
                    device.revoked -> aura.crimson
                    device.online -> aura.emerald
                    else -> aura.amber
                }

                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = accent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Smartphone,
                                contentDescription = device.deviceName,
                                tint = accent,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = if (isCurrentPhone) "${device.deviceName} (This Phone)" else device.deviceName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${device.ownerName} • ${device.osVersion}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        BatteryBadge(level = device.batteryLevel, charging = device.charging)
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = when {
                                device.revoked -> "REVOKED"
                                device.online -> "ONLINE"
                                else -> "OFFLINE"
                            },
                            color = accent
                        )
                        StatusPill(
                            text = "GPS: ${device.sharingMode.uppercase()}",
                            color = if (device.sharingMode == "off") MaterialTheme.colorScheme.onSurfaceVariant else aura.electricBlue
                        )
                    }

                    if (!device.revoked) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onTriggerAlarm(device) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Alarm")
                            }
                            FilledTonalButton(
                                onClick = { onRequestCamera(device) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Camera")
                            }
                            if (isAdmin || isMine) {
                                IconButton(
                                    onClick = { deviceToRevoke = device }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Revoke device",
                                        tint = aura.crimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deviceToRevoke?.let { dev ->
        AlertDialog(
            onDismissRequest = { deviceToRevoke = null },
            title = { Text("Remove & Revoke Device?") },
            text = {
                Text("Revoking ${dev.deviceName} disconnects it from the family circle and forces session sign-out.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeDevice(dev)
                        deviceToRevoke = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = aura.crimson)
                ) {
                    Text("Revoke Device")
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToRevoke = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun FamilyScreen(
    data: AuraDashboardData,
    currentUserId: String,
    isBusy: Boolean,
    onCreateFamily: (String) -> Unit,
    onJoinFamily: (String) -> Unit,
    onRegenerateCode: (FamilyGroup) -> Unit,
    onApproveMember: (FamilyGroup, FamilyMember) -> Unit,
    onRemoveMember: (FamilyGroup, FamilyMember) -> Unit,
    onLinkDeviceToFamily: (FamilyGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val aura = LocalAuraColors.current
    val family = data.familyGroup
    val isAdmin = family?.adminUid == currentUserId

    var newFamilyName by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }
    var showQrDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Family Security Circle", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Approve trusted family smartphones and manage invitation credentials.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (family == null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.electricBlue) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Groups, contentDescription = null, tint = aura.electricBlue)
                        Text("Create a Family Group", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Become the Family Administrator to generate invite codes, QR badges, and approve new devices.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newFamilyName,
                        onValueChange = { newFamilyName = it },
                        label = { Text("Family Circle Name (e.g. Vance Family)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_family_name_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onCreateFamily(newFamilyName) },
                        enabled = !isBusy && newFamilyName.trim().length >= 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_family_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Create Family Circle")
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.cyberViolet) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = aura.cyberViolet)
                        Text("Join Existing Family", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Enter the 6-character invitation code from your Family Administrator. Admin approval is required before device data is shared.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it.uppercase().take(12) },
                        label = { Text("6-Character Invite Code") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("join_family_code_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { onJoinFamily(joinCodeInput) },
                        enabled = !isBusy && joinCodeInput.trim().length >= 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("join_family_button")
                    ) {
                        Text("Request to Join Family")
                    }
                }
            }
        } else {
            // Active Family Circle Banner + Invite Code & QR
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.electricBlue) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(family.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = if (isAdmin) "Role: Family Administrator" else "Role: Approved Member",
                                style = MaterialTheme.typography.labelMedium,
                                color = aura.electricBlue
                            )
                        }
                        StatusPill(
                            text = family.inviteCode,
                            color = aura.cyberViolet
                        )
                    }

                    if (data.currentDevice?.familyId != family.id) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onLinkDeviceToFamily(family) },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Sync This Phone Into ${family.name}")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showQrDialog = true },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Show QR")
                        }
                        FilledTonalButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Join our ${family.name} AuraGuard circle with secure code: ${family.inviteCode}"
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Family Invite"))
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Share Code")
                        }
                        if (isAdmin) {
                            IconButton(
                                onClick = { onRegenerateCode(family) },
                                enabled = !isBusy
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Regenerate invite code",
                                    tint = aura.electricBlue
                                )
                            }
                        }
                    }
                }
            }

            // Pending Approvals (Admin only)
            val pendingMembers = data.familyMembers.filter { it.status == "pending" }
            if (isAdmin && pendingMembers.isNotEmpty()) {
                item {
                    Text(
                        text = "Pending Device Approvals (${pendingMembers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = aura.amber
                    )
                }
                items(pendingMembers, key = { "pending_${it.uid}" }) { member ->
                    GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.amber) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = member.email,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(onClick = { onRemoveMember(family, member) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Reject member", tint = aura.crimson)
                                }
                                Button(
                                    onClick = { onApproveMember(family, member) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Approve")
                                }
                            }
                        }
                    }
                }
            }

            // Approved Members
            val approvedMembers = data.familyMembers.filter { it.status == "approved" }
            item {
                Text(
                    text = "Trusted Members (${approvedMembers.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(approvedMembers, key = { "member_${it.uid}" }) { member ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(member.displayName, style = MaterialTheme.typography.titleSmall)
                                StatusPill(
                                    text = member.role.uppercase(),
                                    color = if (member.role == "admin") aura.cyberViolet else aura.electricBlue
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "GPS: ${member.locationSharingMode.uppercase()} • Cam Consent: ${if (member.cameraConsent) "ON" else "OFF"}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isAdmin && member.uid != currentUserId) {
                            IconButton(onClick = { onRemoveMember(family, member) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove member",
                                    tint = aura.crimson
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQrDialog && family != null) {
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = { Text("Scan to Join ${family.name}") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QrCodeCard(payload = "AURAGUARD://JOIN/${family.inviteCode}")
                    Text(
                        text = "Invite Code: ${family.inviteCode}",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = aura.electricBlue
                    )
                    Text(
                        text = "New members enter a pending approval state until the Family Administrator verifies them.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showQrDialog = false }) { Text("Done") }
            }
        )
    }
}
