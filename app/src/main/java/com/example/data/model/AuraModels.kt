package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val activeFamilyId: String = "",
    val pinEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val twoFactorEnabled: Boolean = false,
    val recoveryConfigured: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val adminUid: String = "",
    val inviteCode: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyMember(
    @DocumentId val id: String = "",
    val uid: String = "",
    val familyId: String = "",
    val adminUid: String = "",
    val memberUids: List<String> = emptyList(),
    val displayName: String = "",
    val email: String = "",
    val role: String = "member",
    val status: String = "pending",
    val inviteCode: String = "",
    val locationSharingMode: String = "off",
    val tempSharingUntilMs: Long = 0L,
    val locationHistoryConsent: Boolean = false,
    val cameraConsent: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RegisteredDevice(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val familyId: String = "",
    val memberUids: List<String> = emptyList(),
    val deviceName: String = "",
    val osVersion: String = "",
    val online: Boolean = true,
    val batteryLevel: Int = 100,
    val charging: Boolean = false,
    val sharingMode: String = "off",
    val tempSharingUntilMs: Long = 0L,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String? = null,
    val locationHistoryConsent: Boolean = false,
    val cameraConsent: Boolean = false,
    val intruderTrapArmed: Boolean = false,
    val revoked: Boolean = false,
    val lastHeartbeatMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LocationHistoryPoint(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val familyId: String = "",
    val memberUids: List<String> = emptyList(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val consentGranted: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecurityEvent(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val familyId: String = "",
    val memberUids: List<String> = emptyList(),
    val deviceId: String = "",
    val deviceName: String = "",
    val eventType: String = "new_device",
    val severity: String = "info",
    val title: String = "",
    val description: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val photoBase64: String? = null,
    val acknowledged: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteAlarmCommand(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val memberUids: List<String> = emptyList(),
    val targetDeviceId: String = "",
    val targetDeviceName: String = "",
    val targetOwnerUid: String = "",
    val triggeredByUid: String = "",
    val triggeredByName: String = "",
    val triggeredByDeviceName: String = "",
    val message: String = "",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CameraRequest(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val memberUids: List<String> = emptyList(),
    val requesterUid: String = "",
    val requesterName: String = "",
    val requesterDeviceName: String = "",
    val targetDeviceId: String = "",
    val targetDeviceName: String = "",
    val targetOwnerUid: String = "",
    val status: String = "pending",
    val photoBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
