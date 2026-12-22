package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AiAdvisorUiState
import com.example.viewmodel.AuraDashboardData

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiAdvisorBottomSheet(
    data: AuraDashboardData,
    aiState: AiAdvisorUiState,
    onAsk: (query: String, contextSummary: String, useDeepThinking: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val aura = LocalAuraColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var prompt by remember { mutableStateOf("") }
    var useDeepThinking by remember { mutableStateOf(false) }

    val contextSummary = remember(data) {
        buildString {
            appendLine("Family: ${data.familyGroup?.name ?: "Personal Mode"}")
            appendLine("Devices: ${data.devices.size} total, ${data.devices.count { it.online }} online")
            data.currentDevice?.let { dev ->
                appendLine("Current Device: ${dev.deviceName}, Battery=${dev.batteryLevel}%, GPS=${dev.sharingMode}")
                if (dev.latitude != null && dev.longitude != null) {
                    appendLine("Current Coordinates: ${dev.latitude}, ${dev.longitude}")
                }
            }
            appendLine("Unacknowledged Alerts: ${data.securityEvents.count { !it.acknowledged }}")
            appendLine("Vault PIN Configured: ${data.vaultState.pinConfigured}, 2FA: ${data.vaultState.twoFactorEnabled}")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = aura.cyberViolet)
                    Text("AI Security Advisor", style = MaterialTheme.typography.headlineSmall)
                }
                StatusPill(text = "SEARCH GROUNDED", color = aura.electricBlue)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = aura.electricBlue)
                    Column {
                        Text("Deep Threat Analysis", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (useDeepThinking) "High-reasoning security assessment" else "Fast Search-grounded response",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = useDeepThinking,
                    onCheckedChange = { useDeepThinking = it }
                )
            }

            // Quick Prompt Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Phone stolen recovery checklist",
                    "Find nearby police station & carrier support",
                    "Audit my family security posture",
                    "How to secure SIM & Google account"
                ).forEach { quick ->
                    AssistChip(
                        onClick = {
                            prompt = quick
                            onAsk(quick, contextSummary, useDeepThinking)
                        },
                        label = { Text(quick, maxLines = 1) }
                    )
                }
            }

            // Response Area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (aiState) {
                    AiAdvisorUiState.Idle -> {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Ask about lost-phone recovery, carrier IMEI blocking, nearby safe locations, or your family's current AuraGuard security configuration.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    AiAdvisorUiState.Loading -> {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Text("Consulting Security Advisor & Search grounding...")
                            }
                        }
                    }
                    is AiAdvisorUiState.Streaming -> {
                        GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.cyberViolet) {
                            Text(
                                text = aiState.modelUsed,
                                style = MaterialTheme.typography.labelSmall,
                                color = aura.cyberViolet
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(aiState.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is AiAdvisorUiState.Success -> {
                        GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = aura.emerald) {
                            Text(
                                text = "Response (${aiState.modelUsed})",
                                style = MaterialTheme.typography.labelSmall,
                                color = aura.emerald
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(aiState.text, style = MaterialTheme.typography.bodyMedium)
                            if (aiState.searchQueries.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = aura.electricBlue.copy(alpha = 0.10f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.TravelExplore, contentDescription = null, tint = aura.electricBlue, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Grounded via Search: ${aiState.searchQueries.joinToString(" • ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = aura.electricBlue
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is AiAdvisorUiState.Error -> {
                        ErrorBanner(message = aiState.message)
                    }
                }
            }

            // Input Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Ask AI Security Advisor...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_advisor_input")
                )
                FilledIconButton(
                    onClick = {
                        if (prompt.isNotBlank()) {
                            onAsk(prompt, contextSummary, useDeepThinking)
                        }
                    },
                    enabled = prompt.isNotBlank() && aiState !is AiAdvisorUiState.Loading,
                    modifier = Modifier.size(52.dp).testTag("ai_advisor_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send query")
                }
            }
        }
    }
}
