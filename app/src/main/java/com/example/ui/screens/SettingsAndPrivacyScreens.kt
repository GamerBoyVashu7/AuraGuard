package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.hardware.BiometricHelper
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AuraDashboardData

@Composable
fun SettingsScreen(
    data: AuraDashboardData,
    onToggleDarkTheme: (Boolean) -> Unit,
    onConfigurePin: (String) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleTwoFactor: (Boolean, (String?) -> Unit) -> Unit,
    onGenerateRecoveryCode: ((String) -> Unit) -> Unit,
    onLockVault: () -> Unit,
    onOpenPrivacyPermissions: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val aura = LocalAuraColors.current
    val vault = data.vaultState
    val biometricHardwareReady = remember { BiometricHelper.canAuthenticate(context) }

    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var generatedSecretTitle by remember { mutableStateOf<String?>(null) }
    var generatedSecretCode by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Security & Settings", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Configure Keystore PIN, biometrics, two-factor auth, recovery codes & theme.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Account Identity Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.electricBlue) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = data.userProfile?.displayName?.ifBlank { "Guardian" } ?: "Guardian",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = data.userProfile?.email.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(text = "GOOGLE AUTH", color = aura.emerald)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Device ID: ${data.currentDeviceId}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = aura.electricBlue
                )
            }
        }

        // Theme Mode
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                        Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = aura.cyberViolet)
                        Column {
                            Text("Dark Obsidian Mode", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (vault.darkThemeEnabled) "Obsidian cyber theme active" else "Crisp frost light theme active",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = vault.darkThemeEnabled,
                        onCheckedChange = onToggleDarkTheme,
                        modifier = Modifier.testTag("theme_toggle_switch")
                    )
                }
            }
        }

        // Vault Protection & Auth
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.cyberViolet) {
                Text("Device & Vault Protection", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))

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
                        Icon(Icons.Rounded.Password, contentDescription = null, tint = aura.electricBlue)
                        Column {
                            Text("6-Digit Security Vault PIN", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (vault.pinConfigured) "Configured & Keystore-hashed" else "Not configured yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = { showPinDialog = true },
                        modifier = Modifier.height(48.dp).testTag("configure_pin_button")
                    ) {
                        Text(if (vault.pinConfigured) "Change" else "Set PIN")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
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
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = aura.emerald)
                        Column {
                            Text("Biometric Unlock", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (biometricHardwareReady) "Fingerprint / face prompt ready" else "No biometric enrolled on device",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = vault.biometricEnabled,
                        enabled = biometricHardwareReady && vault.pinConfigured,
                        onCheckedChange = onToggleBiometric
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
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
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = aura.cyberViolet)
                        Column {
                            Text("Two-Factor Authentication (2FA)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (vault.twoFactorEnabled) "Session 6-digit code challenge active" else "Disabled",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = vault.twoFactorEnabled,
                        onCheckedChange = { enabled ->
                            onToggleTwoFactor(enabled) { code ->
                                if (code != null) {
                                    generatedSecretTitle = "2FA Authenticator Code Enabled"
                                    generatedSecretCode = code
                                }
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onGenerateRecoveryCode { code ->
                                generatedSecretTitle = "Account Recovery Backup Code"
                                generatedSecretCode = code
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Recovery Code")
                    }
                    if (vault.pinConfigured) {
                        FilledTonalButton(
                            onClick = onLockVault,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("lock_vault_now_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Lock Vault")
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenPrivacyPermissions,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Manage Privacy & Android Permissions")
            }
        }

        item {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(containerColor = aura.crimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Configure 6-Digit Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This PIN protects AuraGuard's security area and arms the 3-attempt intruder verification capture.")
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                        label = { Text("6-Digit PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("set_pin_dialog_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConfigurePin(pinInput)
                        pinInput = ""
                        showPinDialog = false
                    },
                    enabled = pinInput.length == 6
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (generatedSecretCode != null) {
        AlertDialog(
            onDismissRequest = { generatedSecretCode = null },
            title = { Text(generatedSecretTitle ?: "Security Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Store this code safely. It allows emergency PIN recovery or 2FA session verification.")
                    Surface(
                        color = aura.electricBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = generatedSecretCode.orEmpty(),
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = aura.electricBlue,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { generatedSecretCode = null }) { Text("Saved") }
            }
        )
    }
}

@Composable
fun PrivacyPermissionsScreen(
    data: AuraDashboardData,
    onPermissionsChanged: () -> Unit,
    onUpdateConsents: (locationHistoryConsent: Boolean, cameraConsent: Boolean) -> Unit,
    onToggleIntruderTrap: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = LocalAuraColors.current
    val perms = data.permissions
    val myDevice = data.currentDevice

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onPermissionsChanged() }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onPermissionsChanged() }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onPermissionsChanged() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Privacy & Permissions", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Every sensor and privacy feature requires explicit permission and consent.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Runtime Android Permissions
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.electricBlue) {
                Text("Android System Permissions", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))

                PermissionRow(
                    icon = Icons.Rounded.ShareLocation,
                    title = "Precise & Approximate Location",
                    subtitle = "Used only when Live or Temporary GPS sharing is enabled.",
                    granted = perms.anyLocationGranted,
                    onRequest = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))

                PermissionRow(
                    icon = Icons.Rounded.PhotoCamera,
                    title = "Front & Rear Camera",
                    subtitle = "Used for approved remote camera checks & visible 3-wrong-PIN vault alerts.",
                    granted = perms.cameraGranted,
                    onRequest = { cameraLauncher.launch(Manifest.permission.CAMERA) }
                )
                Spacer(modifier = Modifier.height(12.dp))

                PermissionRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Security Alert Notifications",
                    subtitle = "Displays visible security alerts, intruder warnings & lost-phone alarms.",
                    granted = perms.notificationsGranted,
                    onRequest = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onPermissionsChanged()
                        }
                    }
                )
            }
        }

        // Consent Toggles
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.cyberViolet) {
                Text("Member Privacy Consents", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))

                val historyConsent = myDevice?.locationHistoryConsent ?: false
                val camConsent = myDevice?.cameraConsent ?: false

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Location History Consent", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Allow family members to inspect breadcrumb coordinate history.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = historyConsent,
                        onCheckedChange = { onUpdateConsents(it, camConsent) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Remote Camera Check Consent", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Every incoming request still prompts you to Approve or Reject.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = camConsent,
                        onCheckedChange = { onUpdateConsents(historyConsent, it) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Protected Vault Intruder Capture", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Capture front-camera photo after 3 wrong AuraGuard Vault PINs (visible alert).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = data.vaultState.intruderTrapArmed,
                        onCheckedChange = onToggleIntruderTrap
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onRequest: () -> Unit
) {
    val aura = LocalAuraColors.current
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
            Icon(icon, contentDescription = title, tint = if (granted) aura.emerald else aura.amber)
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (granted) {
            StatusPill(text = "GRANTED", color = aura.emerald)
        } else {
            FilledTonalButton(
                onClick = onRequest,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Grant")
            }
        }
    }
}
