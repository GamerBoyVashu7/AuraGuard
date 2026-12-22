package com.example.viewmodel

import com.example.data.model.CameraRequest
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyMember
import com.example.data.model.LocationHistoryPoint
import com.example.data.model.RegisteredDevice
import com.example.data.model.RemoteAlarmCommand
import com.example.data.model.SecurityEvent
import com.example.data.model.UserProfile
import com.example.hardware.PermissionStatusSnapshot
import com.example.security.VaultPreferencesState

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class AuraDashboardData(
    val userProfile: UserProfile? = null,
    val familyGroup: FamilyGroup? = null,
    val familyMembers: List<FamilyMember> = emptyList(),
    val devices: List<RegisteredDevice> = emptyList(),
    val securityEvents: List<SecurityEvent> = emptyList(),
    val remoteAlarms: List<RemoteAlarmCommand> = emptyList(),
    val cameraRequests: List<CameraRequest> = emptyList(),
    val currentDeviceId: String = "",
    val vaultState: VaultPreferencesState = VaultPreferencesState(),
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(
        cameraGranted = false,
        fineLocationGranted = false,
        coarseLocationGranted = false,
        notificationsGranted = false
    )
) {
    val currentDevice: RegisteredDevice?
        get() = devices.firstOrNull { it.id == currentDeviceId }

    val activeIncomingAlarm: RemoteAlarmCommand?
        get() = remoteAlarms.firstOrNull {
            it.targetDeviceId == currentDeviceId &&
                it.status in listOf("pending", "delivered", "ringing")
        }

    val pendingIncomingCameraRequests: List<CameraRequest>
        get() = cameraRequests.filter {
            it.targetDeviceId == currentDeviceId && it.status in listOf("pending", "approved")
        }
}

sealed interface AiAdvisorUiState {
    data object Idle : AiAdvisorUiState
    data object Loading : AiAdvisorUiState
    data class Streaming(val text: String, val modelUsed: String) : AiAdvisorUiState
    data class Success(
        val text: String,
        val modelUsed: String,
        val searchQueries: List<String> = emptyList()
    ) : AiAdvisorUiState
    data class Error(val message: String) : AiAdvisorUiState
}
