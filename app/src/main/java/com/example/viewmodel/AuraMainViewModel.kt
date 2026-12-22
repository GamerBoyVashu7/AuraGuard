package com.example.viewmodel

import android.os.Build
import android.util.Log
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CameraRequest
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyMember
import com.example.data.model.LocationHistoryPoint
import com.example.data.model.RegisteredDevice
import com.example.data.model.RemoteAlarmCommand
import com.example.data.model.SecurityEvent
import com.example.data.remote.AuraRepository
import com.example.hardware.AlarmAudioPlayer
import com.example.hardware.CameraCaptureHelper
import com.example.hardware.DeviceTelemetryManager
import com.example.hardware.PermissionStatusSnapshot
import com.example.security.EncryptedVaultManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AuraMainViewModel(
    private val repository: AuraRepository,
    private val vaultManager: EncryptedVaultManager,
    private val telemetryManager: DeviceTelemetryManager,
    private val alarmPlayer: AlarmAudioPlayer,
    private val currentUserId: String
) : ViewModel() {

    private val _currentDeviceId = MutableStateFlow("")
    private val _permissions = MutableStateFlow(telemetryManager.getPermissionSnapshot())
    private val _actionStatusMessage = MutableStateFlow<String?>(null)
    val actionStatusMessage: StateFlow<String?> = _actionStatusMessage.asStateFlow()

    private val _actionErrorMessage = MutableStateFlow<String?>(null)
    val actionErrorMessage: StateFlow<String?> = _actionErrorMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private val _twoFactorChallengeCode = MutableStateFlow<String?>(null)
    val twoFactorChallengeCode: StateFlow<String?> = _twoFactorChallengeCode.asStateFlow()

    private val _twoFactorVerified = MutableStateFlow(false)
    val twoFactorVerified: StateFlow<Boolean> = _twoFactorVerified.asStateFlow()

    private val _decryptedLocalHistory = MutableStateFlow<List<String>>(emptyList())
    val decryptedLocalHistory: StateFlow<List<String>> = _decryptedLocalHistory.asStateFlow()

    private val _selectedLocationDeviceId = MutableStateFlow<String?>(null)
    val selectedLocationDeviceId: StateFlow<String?> = _selectedLocationDeviceId.asStateFlow()

    private val _sessionRevoked = MutableStateFlow(false)
    val sessionRevoked: StateFlow<Boolean> = _sessionRevoked.asStateFlow()

    private var lastKnownEventIds = emptySet<String>()
    private var activeAlarmId: String? = null

    private fun <T> unwrapFirestoreError(error: Throwable, fallbackMsg: String): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallbackMsg, rootError)
        return UiState.Error(rootError.localizedMessage ?: fallbackMsg)
    }

    private val familyGroupFlow = repository.observeFamilyGroup(currentUserId)

    private val familyMembersFlow = familyGroupFlow
        .map { it?.let { fam -> fam.id to (fam.adminUid == currentUserId) } }
        .distinctUntilChanged()
        .flatMapLatest { pair ->
            if (pair == null) flowOf(emptyList())
            else repository.observeFamilyMembers(pair.first, currentUserId, pair.second)
        }

    val locationHistoryState: StateFlow<UiState<List<LocationHistoryPoint>>> =
        _selectedLocationDeviceId
            .flatMapLatest { deviceId ->
                if (deviceId.isNullOrBlank()) flowOf<UiState<List<LocationHistoryPoint>>>(UiState.Success(emptyList()))
                else repository.observeLocationHistory(deviceId, currentUserId)
                    .map<List<LocationHistoryPoint>, UiState<List<LocationHistoryPoint>>> { UiState.Success(it) }
                    .catch { emit(unwrapFirestoreError(it, "Failed to load location history")) }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Success(emptyList())
            )

    private val coreStreamsFlow = combine(
        repository.observeUserProfile(currentUserId),
        familyGroupFlow,
        familyMembersFlow,
        repository.observeDevices(currentUserId),
        repository.observeSecurityEvents(currentUserId)
    ) { profile, family, members, devices, events ->
        CoreBundle(profile, family, members, devices, events)
    }

    private val secondaryStreamsFlow = combine(
        repository.observeRemoteAlarms(currentUserId),
        repository.observeCameraRequests(currentUserId),
        vaultManager.vaultStateFlow,
        _currentDeviceId,
        _permissions
    ) { alarms, camRequests, vault, devId, perms ->
        SecondaryBundle(alarms, camRequests, vault, devId, perms)
    }

    val dashboardState: StateFlow<UiState<AuraDashboardData>> = combine(
        coreStreamsFlow,
        secondaryStreamsFlow
    ) { core, sec ->
        val data = AuraDashboardData(
            userProfile = core.profile,
            familyGroup = core.family,
            familyMembers = core.members,
            devices = core.devices,
            securityEvents = core.events,
            remoteAlarms = sec.alarms,
            cameraRequests = sec.camRequests,
            currentDeviceId = sec.deviceId,
            vaultState = sec.vault,
            permissions = sec.perms
        )
        handleReactiveSideEffects(data)
        UiState.Success(data) as UiState<AuraDashboardData>
    }.catch { error ->
        emit(unwrapFirestoreError(error, "Failed to synchronize AuraGuard dashboard"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    init {
        bootstrapSession()
        startHeartbeatLoop()
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            val deviceId = vaultManager.getOrCreateDeviceId()
            _currentDeviceId.value = deviceId
            val battery = telemetryManager.readBatteryTelemetry()
            val vault = vaultManager.vaultStateFlow.let { flow ->
                var latest = com.example.security.VaultPreferencesState()
                val job = launch { flow.collect { latest = it } }
                delay(50)
                job.cancel()
                latest
            }
            if (!vault.pinConfigured) {
                _vaultUnlocked.value = true
            }
            if (!vault.twoFactorEnabled) {
                _twoFactorVerified.value = true
            } else {
                _twoFactorChallengeCode.value = vaultManager.rotateTwoFactorCode()
            }

            val suspiciousSwitch = vaultManager.recordSessionToken(currentUserId)
            val result = repository.ensureUserAndDeviceRegistered(
                deviceId = deviceId,
                batteryLevel = battery.level,
                charging = battery.charging,
                pinEnabled = vault.pinConfigured,
                biometricEnabled = vault.biometricEnabled,
                twoFactorEnabled = vault.twoFactorEnabled,
                recoveryConfigured = vault.recoveryConfigured,
                intruderTrapArmed = vault.intruderTrapArmed
            )
            if (result.isFailure) {
                _actionErrorMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to register this device."
            } else if (suspiciousSwitch) {
                val devName = "${Build.MANUFACTURER} ${Build.MODEL}".take(80)
                repository.logSecurityEvent(
                    deviceId = deviceId,
                    deviceName = devName,
                    familyId = "",
                    memberUids = listOf(currentUserId),
                    eventType = "suspicious_login",
                    severity = "warning",
                    title = "New Account Login Detected",
                    description = "Account signed in on $devName replacing previous local session."
                )
            }
            refreshDecryptedHistory()
        }
    }

    private fun startHeartbeatLoop() {
        viewModelScope.launch {
            while (true) {
                delay(45_000L)
                val current = (dashboardState.value as? UiState.Success)?.data?.currentDevice ?: continue
                if (current.revoked) continue
                val battery = telemetryManager.readBatteryTelemetry()
                val now = System.currentTimeMillis()
                val effectiveMode = if (current.sharingMode == "temporary" &&
                    current.tempSharingUntilMs in 1..now
                ) "off" else current.sharingMode

                val fix = if (effectiveMode != "off") telemetryManager.getCurrentLocationFix() else null
                repository.updateDeviceLocationAndPrivacy(
                    device = current,
                    sharingMode = effectiveMode,
                    tempSharingUntilMs = if (effectiveMode == "off") 0L else current.tempSharingUntilMs,
                    latitude = fix?.latitude ?: current.latitude,
                    longitude = fix?.longitude ?: current.longitude,
                    locationLabel = fix?.label ?: current.locationLabel,
                    locationHistoryConsent = current.locationHistoryConsent,
                    cameraConsent = current.cameraConsent,
                    intruderTrapArmed = current.intruderTrapArmed,
                    batteryLevel = battery.level,
                    charging = battery.charging,
                    recordHistoryPoint = current.locationHistoryConsent && fix != null
                )
            }
        }
    }

    private fun handleReactiveSideEffects(data: AuraDashboardData) {
        val myDev = data.currentDevice
        if (myDev != null && myDev.revoked) {
            _sessionRevoked.value = true
        }

        // Handle incoming remote alarm targeting this device
        val incomingAlarm = data.activeIncomingAlarm
        if (incomingAlarm != null) {
            if (activeAlarmId != incomingAlarm.id) {
                activeAlarmId = incomingAlarm.id
                alarmPlayer.startSiren()
                telemetryManager.postSecurityNotification(
                    title = "LOST PHONE ALARM: ${incomingAlarm.triggeredByName}",
                    body = incomingAlarm.message,
                    isCritical = true
                )
                if (incomingAlarm.status == "pending") {
                    viewModelScope.launch {
                        repository.updateRemoteAlarmStatus(incomingAlarm.id, "ringing")
                    }
                }
            }
        } else if (activeAlarmId != null) {
            activeAlarmId = null
            alarmPlayer.stopSiren()
        }

        // Notify on newly arriving critical/warning events
        val currentEventIds = data.securityEvents.map { it.id }.toSet()
        if (lastKnownEventIds.isNotEmpty()) {
            val newEvents = data.securityEvents.filter { it.id !in lastKnownEventIds && it.ownerUid != currentUserId }
            for (evt in newEvents.take(2)) {
                telemetryManager.postSecurityNotification(
                    title = evt.title,
                    body = evt.description,
                    isCritical = evt.severity == "critical"
                )
            }
        }
        lastKnownEventIds = currentEventIds
    }

    fun refreshPermissions() {
        _permissions.value = telemetryManager.getPermissionSnapshot()
    }

    fun clearFeedback() {
        _actionStatusMessage.value = null
        _actionErrorMessage.value = null
    }

    fun selectLocationDevice(deviceId: String?) {
        _selectedLocationDeviceId.value = deviceId
    }

    fun completeOnboarding() {
        viewModelScope.launch { vaultManager.markOnboardingCompleted() }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { vaultManager.setDarkThemeEnabled(enabled) }
    }

    fun lockVault() {
        _vaultUnlocked.value = false
    }

    fun unlockVaultWithBiometric() {
        viewModelScope.launch {
            vaultManager.resetFailedPinAttempts()
            _vaultUnlocked.value = true
            _actionStatusMessage.value = "Vault unlocked via biometrics."
        }
    }

    fun verifyTwoFactor(code: String) {
        viewModelScope.launch {
            if (vaultManager.verifyTwoFactorCode(code)) {
                _twoFactorVerified.value = true
                _actionStatusMessage.value = "Two-factor verification complete."
            } else {
                _actionErrorMessage.value = "Invalid 6-digit 2FA verification code."
            }
        }
    }

    fun configureVaultPin(pin: String, onConfigured: () -> Unit = {}) {
        if (pin.length != 6 || !pin.all { it.isDigit() }) {
            _actionErrorMessage.value = "PIN must be exactly 6 digits."
            return
        }
        viewModelScope.launch {
            vaultManager.configurePin(pin)
            _vaultUnlocked.value = true
            val state = (dashboardState.value as? UiState.Success)?.data?.vaultState
            repository.syncUserSecurityFlags(
                pinEnabled = true,
                biometricEnabled = state?.biometricEnabled ?: false,
                twoFactorEnabled = state?.twoFactorEnabled ?: false,
                recoveryConfigured = state?.recoveryConfigured ?: false
            )
            _actionStatusMessage.value = "6-digit App Security PIN configured in Android Keystore."
            onConfigured()
        }
    }

    fun submitVaultPin(pin: String, lifecycleOwner: LifecycleOwner) {
        viewModelScope.launch {
            val valid = vaultManager.verifyPin(pin)
            if (valid) {
                vaultManager.resetFailedPinAttempts()
                _vaultUnlocked.value = true
                _actionErrorMessage.value = null
            } else {
                val attempts = vaultManager.incrementFailedPinAttempts()
                val data = (dashboardState.value as? UiState.Success)?.data
                val armed = data?.vaultState?.intruderTrapArmed ?: true
                val perms = telemetryManager.getPermissionSnapshot()
                _actionErrorMessage.value = "Incorrect PIN (attempt $attempts/3)."

                if (attempts >= 3 && armed) {
                    vaultManager.resetFailedPinAttempts()
                    var capturedPhoto: String? = null
                    if (perms.cameraGranted) {
                        telemetryManager.postSecurityNotification(
                            title = "Intruder Protection Triggered",
                            body = "Capturing front-camera verification after 3 failed PIN attempts.",
                            isCritical = true
                        )
                        capturedPhoto = CameraCaptureHelper.captureSingleFrameBase64(
                            context = com.example.AuraGuardContextHolder.appContext,
                            lifecycleOwner = lifecycleOwner,
                            useFrontCamera = true
                        ).getOrNull()
                    }
                    val fix = if (perms.anyLocationGranted) telemetryManager.getCurrentLocationFix() else null
                    val dev = data?.currentDevice
                    val devName = dev?.deviceName ?: "${Build.MANUFACTURER} ${Build.MODEL}"
                    val members = data?.familyGroup?.memberUids ?: listOf(currentUserId)

                    val msg = buildString {
                        append("3 consecutive wrong PIN attempts in AuraGuard Protected Vault on $devName.")
                        if (capturedPhoto != null) append(" Front-camera snapshot attached.")
                        if (fix != null) append(" Location: ${fix.label}.")
                    }
                    repository.logSecurityEvent(
                        deviceId = _currentDeviceId.value.ifBlank { "vault" },
                        deviceName = devName,
                        familyId = data?.familyGroup?.id.orEmpty(),
                        memberUids = members,
                        eventType = "wrong_pin",
                        severity = "critical",
                        title = "Intruder Alert: Wrong PIN x3",
                        description = msg,
                        latitude = fix?.latitude,
                        longitude = fix?.longitude,
                        photoBase64 = capturedPhoto
                    )
                    vaultManager.appendEncryptedAuditEntry(
                        "${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())} | WRONG_PIN_3X | $devName"
                    )
                    refreshDecryptedHistory()
                    _actionErrorMessage.value = "Security Alert dispatched to family devices."
                }
            }
        }
    }

    fun toggleBiometric(enabled: Boolean) {
        viewModelScope.launch {
            vaultManager.setBiometricEnabled(enabled)
            val state = (dashboardState.value as? UiState.Success)?.data?.vaultState
            repository.syncUserSecurityFlags(
                pinEnabled = state?.pinConfigured ?: false,
                biometricEnabled = enabled,
                twoFactorEnabled = state?.twoFactorEnabled ?: false,
                recoveryConfigured = state?.recoveryConfigured ?: false
            )
            _actionStatusMessage.value = if (enabled) "Biometric unlock enabled." else "Biometric unlock disabled."
        }
    }

    fun toggleTwoFactor(enabled: Boolean, onGeneratedCode: (String?) -> Unit) {
        viewModelScope.launch {
            val code = if (enabled) vaultManager.enableTwoFactor() else {
                vaultManager.disableTwoFactor()
                null
            }
            val state = (dashboardState.value as? UiState.Success)?.data?.vaultState
            repository.syncUserSecurityFlags(
                pinEnabled = state?.pinConfigured ?: false,
                biometricEnabled = state?.biometricEnabled ?: false,
                twoFactorEnabled = enabled,
                recoveryConfigured = state?.recoveryConfigured ?: false
            )
            onGeneratedCode(code)
            _actionStatusMessage.value = if (enabled) "2FA enabled. Save your verification code." else "2FA disabled."
        }
    }

    fun generateRecoveryBackupCode(onCode: (String) -> Unit) {
        viewModelScope.launch {
            val code = vaultManager.generateRecoveryCode()
            val state = (dashboardState.value as? UiState.Success)?.data?.vaultState
            repository.syncUserSecurityFlags(
                pinEnabled = state?.pinConfigured ?: false,
                biometricEnabled = state?.biometricEnabled ?: false,
                twoFactorEnabled = state?.twoFactorEnabled ?: false,
                recoveryConfigured = true
            )
            onCode(code)
        }
    }

    fun recoverPinWithCode(recoveryCode: String, newPin: String, onRecovered: () -> Unit) {
        if (newPin.length != 6 || !newPin.all { it.isDigit() }) {
            _actionErrorMessage.value = "New PIN must be 6 digits."
            return
        }
        viewModelScope.launch {
            if (vaultManager.verifyAndResetWithRecoveryCode(recoveryCode, newPin)) {
                _vaultUnlocked.value = true
                _actionStatusMessage.value = "PIN reset successfully via recovery code."
                onRecovered()
            } else {
                _actionErrorMessage.value = "Recovery code does not match."
            }
        }
    }

    fun toggleIntruderTrap(armed: Boolean) {
        viewModelScope.launch {
            vaultManager.setIntruderTrapArmed(armed)
            val data = (dashboardState.value as? UiState.Success)?.data ?: return@launch
            val dev = data.currentDevice ?: return@launch
            val battery = telemetryManager.readBatteryTelemetry()
            repository.updateDeviceLocationAndPrivacy(
                device = dev,
                sharingMode = dev.sharingMode,
                tempSharingUntilMs = dev.tempSharingUntilMs,
                latitude = dev.latitude,
                longitude = dev.longitude,
                locationLabel = dev.locationLabel,
                locationHistoryConsent = dev.locationHistoryConsent,
                cameraConsent = dev.cameraConsent,
                intruderTrapArmed = armed,
                batteryLevel = battery.level,
                charging = battery.charging
            )
            _actionStatusMessage.value = if (armed) {
                "Intruder selfie protection armed for Protected Vault."
            } else {
                "Intruder selfie protection paused."
            }
        }
    }

    fun createFamily(name: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val devName = (dashboardState.value as? UiState.Success)?.data?.currentDevice?.deviceName
                ?: "${Build.MANUFACTURER} ${Build.MODEL}"
            val res = repository.createFamilyGroup(name, _currentDeviceId.value, devName)
            _isBusy.value = false
            res.onSuccess { code ->
                _actionStatusMessage.value = "Family created! Share code $code or QR."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Could not create family."
            }
        }
    }

    fun regenerateInviteCode(family: FamilyGroup) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.regenerateInviteCode(family)
            _isBusy.value = false
            res.onSuccess { code ->
                _actionStatusMessage.value = "New invite code generated: $code"
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Could not regenerate code."
            }
        }
    }

    fun joinFamily(code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.requestJoinFamilyByCode(code)
            _isBusy.value = false
            res.onSuccess { famName ->
                _actionStatusMessage.value = "Request sent to $famName. Waiting for admin approval."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Invalid invitation code."
            }
        }
    }

    fun approveMember(family: FamilyGroup, member: FamilyMember) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.approveMember(family, member)
            _isBusy.value = false
            res.onSuccess {
                _actionStatusMessage.value = "${member.displayName} approved and connected."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to approve member."
            }
        }
    }

    fun removeMember(family: FamilyGroup, member: FamilyMember) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.rejectOrRemoveMember(family, member)
            _isBusy.value = false
            res.onSuccess {
                _actionStatusMessage.value = "${member.displayName} removed."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to remove member."
            }
        }
    }

    fun syncMyDeviceToFamily(family: FamilyGroup) {
        viewModelScope.launch {
            val res = repository.syncCurrentDeviceToFamily(_currentDeviceId.value, family)
            res.onSuccess {
                _actionStatusMessage.value = "This device linked to ${family.name}."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to link device."
            }
        }
    }

    fun revokeDevice(device: RegisteredDevice) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.revokeAndRemoveDevice(device)
            _isBusy.value = false
            res.onSuccess {
                _actionStatusMessage.value = "${device.deviceName} revoked."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to revoke device."
            }
        }
    }

    fun setLocationSharing(mode: String, durationMinutes: Int = 0) {
        viewModelScope.launch {
            val dev = (dashboardState.value as? UiState.Success)?.data?.currentDevice ?: return@launch
            val perms = telemetryManager.getPermissionSnapshot()
            if (mode != "off" && !perms.anyLocationGranted) {
                _actionErrorMessage.value = "Grant Location permission first in Privacy & Permissions."
                return@launch
            }
            _isBusy.value = true
            val fix = if (mode != "off") telemetryManager.getCurrentLocationFix() else null
            val battery = telemetryManager.readBatteryTelemetry()
            val untilMs = if (mode == "temporary" && durationMinutes > 0) {
                System.currentTimeMillis() + durationMinutes * 60_000L
            } else 0L

            val res = repository.updateDeviceLocationAndPrivacy(
                device = dev,
                sharingMode = mode,
                tempSharingUntilMs = untilMs,
                latitude = fix?.latitude ?: dev.latitude,
                longitude = fix?.longitude ?: dev.longitude,
                locationLabel = fix?.label ?: dev.locationLabel,
                locationHistoryConsent = dev.locationHistoryConsent,
                cameraConsent = dev.cameraConsent,
                intruderTrapArmed = dev.intruderTrapArmed,
                batteryLevel = battery.level,
                charging = battery.charging,
                recordHistoryPoint = dev.locationHistoryConsent && fix != null
            )
            _isBusy.value = false
            res.onSuccess {
                _actionStatusMessage.value = when (mode) {
                    "live" -> "Live family GPS sharing active."
                    "temporary" -> "Temporary GPS sharing active for $durationMinutes min."
                    else -> "Location sharing paused."
                }
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to update location sharing."
            }
        }
    }

    fun updatePrivacyConsents(locationHistoryConsent: Boolean, cameraConsent: Boolean) {
        viewModelScope.launch {
            val dev = (dashboardState.value as? UiState.Success)?.data?.currentDevice ?: return@launch
            val battery = telemetryManager.readBatteryTelemetry()
            val res = repository.updateDeviceLocationAndPrivacy(
                device = dev,
                sharingMode = dev.sharingMode,
                tempSharingUntilMs = dev.tempSharingUntilMs,
                latitude = dev.latitude,
                longitude = dev.longitude,
                locationLabel = dev.locationLabel,
                locationHistoryConsent = locationHistoryConsent,
                cameraConsent = cameraConsent,
                intruderTrapArmed = dev.intruderTrapArmed,
                batteryLevel = battery.level,
                charging = battery.charging
            )
            res.onSuccess {
                _actionStatusMessage.value = "Privacy consent preferences saved."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to update privacy preferences."
            }
        }
    }

    fun triggerRemoteAlarm(targetDevice: RegisteredDevice, message: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (dashboardState.value as? UiState.Success)?.data?.currentDevice?.deviceName
                ?: "${Build.MANUFACTURER} ${Build.MODEL}"
            val res = repository.triggerRemoteAlarm(targetDevice, myName, message)
            _isBusy.value = false
            res.onSuccess {
                _actionStatusMessage.value = "Alarm command dispatched to ${targetDevice.deviceName}."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to send alarm."
            }
        }
    }

    fun stopAlarm(alarm: RemoteAlarmCommand) {
        viewModelScope.launch {
            alarmPlayer.stopSiren()
            activeAlarmId = null
            val res = repository.updateRemoteAlarmStatus(alarm.id, "stopped")
            res.onSuccess {
                _actionStatusMessage.value = "Lost-phone alarm silenced."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to silence alarm."
            }
        }
    }

    fun requestRemoteCamera(targetDevice: RegisteredDevice) {
        viewModelScope.launch {
            _isBusy.value = true
            val myName = (dashboardState.value as? UiState.Success)?.data?.currentDevice?.deviceName
                ?: "${Build.MANUFACTURER} ${Build.MODEL}"
            val res = repository.requestRemoteCamera(targetDevice, myName)
            _isBusy.value = false
            res.onSuccess {
                _actionStatusMessage.value = "Camera approval request sent to ${targetDevice.deviceName}."
            }.onFailure { err ->
                _actionErrorMessage.value = err.localizedMessage ?: "Failed to send camera request."
            }
        }
    }

    fun approveAndCaptureCameraRequest(request: CameraRequest, lifecycleOwner: LifecycleOwner) {
        viewModelScope.launch {
            val perms = telemetryManager.getPermissionSnapshot()
            if (!perms.cameraGranted) {
                _actionErrorMessage.value = "Camera permission is required before approving."
                return@launch
            }
            _isBusy.value = true
            repository.respondToCameraRequest(request.id, "approved")
            telemetryManager.postSecurityNotification(
                title = "Camera Active",
                body = "Capturing single verification frame for ${request.requesterName}.",
                isCritical = false
            )
            val capture = CameraCaptureHelper.captureSingleFrameBase64(
                context = com.example.AuraGuardContextHolder.appContext,
                lifecycleOwner = lifecycleOwner,
                useFrontCamera = false
            )
            _isBusy.value = false
            capture.onSuccess { b64 ->
                repository.respondToCameraRequest(request.id, "captured", b64)
                _actionStatusMessage.value = "Snapshot securely transferred to ${request.requesterName}."
            }.onFailure { err ->
                repository.respondToCameraRequest(request.id, "ended")
                _actionErrorMessage.value = err.localizedMessage ?: "Camera capture failed."
            }
        }
    }

    fun rejectOrEndCameraRequest(request: CameraRequest, reject: Boolean) {
        viewModelScope.launch {
            val next = if (reject) "rejected" else "ended"
            repository.respondToCameraRequest(request.id, next)
            _actionStatusMessage.value = if (reject) "Camera request rejected." else "Camera session ended."
        }
    }

    fun acknowledgeAlert(eventId: String) {
        viewModelScope.launch {
            repository.acknowledgeEvent(eventId)
        }
    }

    fun refreshDecryptedHistory() {
        viewModelScope.launch {
            _decryptedLocalHistory.value = vaultManager.readDecryptedAuditEntries()
        }
    }

    override fun onCleared() {
        super.onCleared()
        alarmPlayer.stopSiren()
    }

    private data class CoreBundle(
        val profile: com.example.data.model.UserProfile?,
        val family: FamilyGroup?,
        val members: List<FamilyMember>,
        val devices: List<RegisteredDevice>,
        val events: List<SecurityEvent>
    )

    private data class SecondaryBundle(
        val alarms: List<RemoteAlarmCommand>,
        val camRequests: List<CameraRequest>,
        val vault: com.example.security.VaultPreferencesState,
        val deviceId: String,
        val perms: PermissionStatusSnapshot
    )

    private companion object {
        const val TAG = "AuraMainVM"
    }
}
