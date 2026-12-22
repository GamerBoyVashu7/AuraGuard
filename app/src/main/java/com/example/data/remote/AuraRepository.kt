package com.example.data.remote

import android.content.Context
import android.os.Build
import com.example.R
import com.example.data.model.CameraRequest
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyMember
import com.example.data.model.LocationHistoryPoint
import com.example.data.model.RegisteredDevice
import com.example.data.model.RemoteAlarmCommand
import com.example.data.model.SecurityEvent
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

class AuraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing AuraGuard data.")

    private fun <T> Flow<T>.handleSnapshotErrors(uid: String, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, OperationType.LIST, path)
            }
            throw error
        }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleSnapshotErrors(uid, docRef.path)
        )
    }

    fun observeFamilyGroup(uid: String): Flow<FamilyGroup?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        emitAll(
            db.collection("families")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FamilyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .handleSnapshotErrors(uid, "families")
        )
    }

    fun observeFamilyMembers(familyId: String, uid: String, isAdmin: Boolean): Flow<List<FamilyMember>> = flow {
        require(familyId.isNotBlank() && uid.isNotBlank())
        val collectionRef = db.collection("families").document(familyId).collection("members")
        val query = if (isAdmin) {
            collectionRef.whereEqualTo("adminUid", uid)
        } else {
            collectionRef.whereArrayContains("memberUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(FamilyMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .handleSnapshotErrors(uid, "families/$familyId/members")
        )
    }

    fun observeDevices(uid: String): Flow<List<RegisteredDevice>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("devices")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RegisteredDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastHeartbeatMs }
                }
                .handleSnapshotErrors(uid, "devices")
        )
    }

    fun observeLocationHistory(deviceId: String, uid: String): Flow<List<LocationHistoryPoint>> = flow {
        require(deviceId.isNotBlank() && uid.isNotBlank())
        emitAll(
            db.collection("devices").document(deviceId).collection("locationHistory")
                .whereArrayContains("memberUids", uid)
                .whereEqualTo("consentGranted", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LocationHistoryPoint::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                        .take(25)
                }
                .handleSnapshotErrors(uid, "devices/$deviceId/locationHistory")
        )
    }

    fun observeSecurityEvents(uid: String): Flow<List<SecurityEvent>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("securityEvents")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SecurityEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleSnapshotErrors(uid, "securityEvents")
        )
    }

    fun observeRemoteAlarms(uid: String): Flow<List<RemoteAlarmCommand>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("remoteAlarms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RemoteAlarmCommand::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleSnapshotErrors(uid, "remoteAlarms")
        )
    }

    fun observeCameraRequests(uid: String): Flow<List<CameraRequest>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("cameraRequests")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CameraRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleSnapshotErrors(uid, "cameraRequests")
        )
    }

    suspend fun ensureUserAndDeviceRegistered(
        deviceId: String,
        batteryLevel: Int,
        charging: Boolean,
        pinEnabled: Boolean,
        biometricEnabled: Boolean,
        twoFactorEnabled: Boolean,
        recoveryConfigured: Boolean,
        intruderTrapArmed: Boolean
    ): Result<Unit> {
        var currentPath = "users"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser ?: error("Missing authenticated user")
            val displayName = (user.displayName ?: user.email?.substringBefore("@") ?: "Guardian").take(80)
            val email = (user.email ?: "").take(200)
            val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(80)
            val osVersion = "Android ${Build.VERSION.RELEASE}".take(40)

            val userRef = db.collection("users").document(uid)
            currentPath = userRef.path
            val userSnap = userRef.get().await()
            val activeFamilyId = if (userSnap.exists()) {
                userSnap.getString("activeFamilyId").orEmpty()
            } else ""

            if (!userSnap.exists()) {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email,
                        "displayName" to displayName,
                        "activeFamilyId" to activeFamilyId,
                        "pinEnabled" to pinEnabled,
                        "biometricEnabled" to biometricEnabled,
                        "twoFactorEnabled" to twoFactorEnabled,
                        "recoveryConfigured" to recoveryConfigured,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userRef.update(
                    mapOf(
                        "displayName" to displayName,
                        "pinEnabled" to pinEnabled,
                        "biometricEnabled" to biometricEnabled,
                        "twoFactorEnabled" to twoFactorEnabled,
                        "recoveryConfigured" to recoveryConfigured,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Determine memberUids from active family if present
            val familyMemberUids = if (activeFamilyId.isNotBlank()) {
                val famSnap = db.collection("families").document(activeFamilyId).get().await()
                val raw = famSnap.get("memberUids") as? List<*>
                raw?.filterIsInstance<String>()?.takeIf { uid in it } ?: listOf(uid)
            } else listOf(uid)

            val deviceRef = db.collection("devices").document(deviceId)
            currentPath = deviceRef.path
            val devSnap = deviceRef.get().await()
            if (!devSnap.exists()) {
                deviceRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "ownerName" to displayName,
                        "familyId" to activeFamilyId,
                        "memberUids" to familyMemberUids,
                        "deviceName" to deviceName,
                        "osVersion" to osVersion,
                        "online" to true,
                        "batteryLevel" to batteryLevel.coerceIn(0, 100),
                        "charging" to charging,
                        "sharingMode" to "off",
                        "tempSharingUntilMs" to 0L,
                        "locationHistoryConsent" to false,
                        "cameraConsent" to false,
                        "intruderTrapArmed" to intruderTrapArmed,
                        "revoked" to false,
                        "lastHeartbeatMs" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                logSecurityEvent(
                    deviceId = deviceId,
                    deviceName = deviceName,
                    familyId = activeFamilyId,
                    memberUids = familyMemberUids,
                    eventType = "new_device",
                    severity = "info",
                    title = "New Device Connected",
                    description = "$deviceName ($osVersion) enrolled under $displayName's security shield."
                )
            } else {
                deviceRef.update(
                    mapOf(
                        "ownerName" to displayName,
                        "familyId" to activeFamilyId,
                        "memberUids" to familyMemberUids,
                        "online" to true,
                        "batteryLevel" to batteryLevel.coerceIn(0, 100),
                        "charging" to charging,
                        "intruderTrapArmed" to intruderTrapArmed,
                        "lastHeartbeatMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun syncUserSecurityFlags(
        pinEnabled: Boolean,
        biometricEnabled: Boolean,
        twoFactorEnabled: Boolean,
        recoveryConfigured: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "pinEnabled" to pinEnabled,
                    "biometricEnabled" to biometricEnabled,
                    "twoFactorEnabled" to twoFactorEnabled,
                    "recoveryConfigured" to recoveryConfigured,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createFamilyGroup(
        familyName: String,
        currentDeviceId: String,
        currentDeviceName: String
    ): Result<String> {
        var path = "families"
        return try {
            val uid = requireUserId()
            val cleanName = familyName.trim().take(60)
            require(cleanName.length >= 2) { "Family name must be at least 2 characters." }
            val user = auth.currentUser ?: error("Not signed in")
            val displayName = (user.displayName ?: user.email?.substringBefore("@") ?: "Admin").take(80)
            val email = (user.email ?: "").take(200)

            val familyId = "fam_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val inviteCode = generateInviteCode()
            path = "families/$familyId"

            val batch = db.batch()
            val famRef = db.collection("families").document(familyId)
            batch.set(
                famRef,
                mapOf(
                    "name" to cleanName,
                    "adminUid" to uid,
                    "inviteCode" to inviteCode,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("inviteCodes").document(inviteCode),
                mapOf(
                    "familyId" to familyId,
                    "familyName" to cleanName,
                    "adminUid" to uid,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                famRef.collection("members").document(uid),
                mapOf(
                    "uid" to uid,
                    "familyId" to familyId,
                    "adminUid" to uid,
                    "memberUids" to listOf(uid),
                    "displayName" to displayName,
                    "email" to email,
                    "role" to "admin",
                    "status" to "approved",
                    "inviteCode" to inviteCode,
                    "locationSharingMode" to "off",
                    "tempSharingUntilMs" to 0L,
                    "locationHistoryConsent" to false,
                    "cameraConsent" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "activeFamilyId" to familyId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (currentDeviceId.isNotBlank()) {
                batch.update(
                    db.collection("devices").document(currentDeviceId),
                    mapOf(
                        "familyId" to familyId,
                        "memberUids" to listOf(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            logSecurityEvent(
                deviceId = currentDeviceId.ifBlank { "primary" },
                deviceName = currentDeviceName.ifBlank { "Android Device" },
                familyId = familyId,
                memberUids = listOf(uid),
                eventType = "invite_joined",
                severity = "info",
                title = "Family Circle Created",
                description = "$cleanName created with secure invite code $inviteCode."
            )
            Result.success(inviteCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun regenerateInviteCode(family: FamilyGroup): Result<String> {
        val path = "families/${family.id}"
        return try {
            val uid = requireUserId()
            check(family.adminUid == uid) { "Only the family administrator can regenerate invite codes." }
            val newCode = generateInviteCode()
            val batch = db.batch()
            if (family.inviteCode.isNotBlank()) {
                batch.delete(db.collection("inviteCodes").document(family.inviteCode))
            }
            batch.set(
                db.collection("inviteCodes").document(newCode),
                mapOf(
                    "familyId" to family.id,
                    "familyName" to family.name,
                    "adminUid" to uid,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("families").document(family.id),
                mapOf(
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun requestJoinFamilyByCode(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase().removePrefix("AURAGUARD://JOIN/")
        var path = "inviteCodes/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 6..12 && code.matches(Regex("^[A-Z0-9_\\-]+$"))) {
                "Enter a valid 6-character invitation code."
            }
            val codeSnap = db.collection("inviteCodes").document(code).get().await()
            if (!codeSnap.exists() || codeSnap.getBoolean("active") != true) {
                return Result.failure(IllegalArgumentException("Invitation code not found or expired."))
            }
            val familyId = codeSnap.getString("familyId").orEmpty()
            val familyName = codeSnap.getString("familyName").orEmpty()
            val adminUid = codeSnap.getString("adminUid").orEmpty()
            val user = auth.currentUser ?: error("Not signed in")
            val displayName = (user.displayName ?: user.email?.substringBefore("@") ?: "Member").take(80)
            val email = (user.email ?: "").take(200)

            path = "families/$familyId/members/$uid"
            db.collection("families").document(familyId).collection("members").document(uid)
                .set(
                    mapOf(
                        "uid" to uid,
                        "familyId" to familyId,
                        "adminUid" to adminUid,
                        "memberUids" to listOf(adminUid),
                        "displayName" to displayName,
                        "email" to email,
                        "role" to "member",
                        "status" to "pending",
                        "inviteCode" to code,
                        "locationSharingMode" to "off",
                        "tempSharingUntilMs" to 0L,
                        "locationHistoryConsent" to false,
                        "cameraConsent" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            logSecurityEvent(
                deviceId = "join_request",
                deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(80),
                familyId = familyId,
                memberUids = listOf(uid, adminUid).distinct(),
                eventType = "invite_joined",
                severity = "warning",
                title = "Device Approval Requested",
                description = "$displayName requested to join $familyName. Admin approval required."
            )
            Result.success(familyName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveMember(family: FamilyGroup, member: FamilyMember): Result<Unit> {
        val path = "families/${family.id}/members/${member.uid}"
        return try {
            val uid = requireUserId()
            check(family.adminUid == uid) { "Only the family administrator can approve new devices." }
            val updatedUids = (family.memberUids + member.uid).distinct().take(20)

            val batch = db.batch()
            batch.update(
                db.collection("families").document(family.id),
                mapOf(
                    "memberUids" to updatedUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("families").document(family.id).collection("members").document(member.uid),
                mapOf(
                    "status" to "approved",
                    "memberUids" to updatedUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            // Propagate updated memberUids to existing family members & devices owned by admin
            val membersSnap = db.collection("families").document(family.id).collection("members")
                .whereEqualTo("adminUid", uid).get().await()
            for (doc in membersSnap.documents) {
                if (doc.getString("status") == "approved") {
                    doc.reference.update(
                        mapOf("memberUids" to updatedUids, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
            val devicesSnap = db.collection("devices").whereEqualTo("ownerUid", uid).get().await()
            for (doc in devicesSnap.documents) {
                doc.reference.update(
                    mapOf("memberUids" to updatedUids, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }

            logSecurityEvent(
                deviceId = "admin_approval",
                deviceName = member.displayName,
                familyId = family.id,
                memberUids = updatedUids,
                eventType = "invite_joined",
                severity = "info",
                title = "Family Member Approved",
                description = "${member.displayName} is now connected to ${family.name}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectOrRemoveMember(family: FamilyGroup, member: FamilyMember): Result<Unit> {
        val path = "families/${family.id}/members/${member.uid}"
        return try {
            val uid = requireUserId()
            check(family.adminUid == uid || member.uid == uid) { "Insufficient permission to remove member." }
            val updatedUids = family.memberUids.filterNot { it == member.uid }.ifEmpty { listOf(family.adminUid) }

            val batch = db.batch()
            batch.delete(db.collection("families").document(family.id).collection("members").document(member.uid))
            batch.update(
                db.collection("families").document(family.id),
                mapOf("memberUids" to updatedUids, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()

            logSecurityEvent(
                deviceId = "member_removed",
                deviceName = member.displayName,
                familyId = family.id,
                memberUids = updatedUids,
                eventType = "device_removed",
                severity = "warning",
                title = "Member Access Revoked",
                description = "${member.displayName} was removed from ${family.name}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncCurrentDeviceToFamily(deviceId: String, family: FamilyGroup): Result<Unit> {
        val path = "devices/$deviceId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf("activeFamilyId" to family.id, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("devices").document(deviceId).update(
                mapOf(
                    "familyId" to family.id,
                    "memberUids" to family.memberUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeAndRemoveDevice(device: RegisteredDevice): Result<Unit> {
        val path = "devices/${device.id}"
        return try {
            requireUserId()
            db.collection("devices").document(device.id).update(
                mapOf(
                    "revoked" to true,
                    "familyId" to "",
                    "memberUids" to listOf(device.ownerUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logSecurityEvent(
                deviceId = device.id,
                deviceName = device.deviceName,
                familyId = device.familyId,
                memberUids = device.memberUids,
                eventType = "device_removed",
                severity = "warning",
                title = "Device Session Revoked",
                description = "${device.deviceName} (${device.ownerName}) was revoked and disconnected."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDeviceLocationAndPrivacy(
        device: RegisteredDevice,
        sharingMode: String,
        tempSharingUntilMs: Long,
        latitude: Double?,
        longitude: Double?,
        locationLabel: String?,
        locationHistoryConsent: Boolean,
        cameraConsent: Boolean,
        intruderTrapArmed: Boolean,
        batteryLevel: Int,
        charging: Boolean,
        recordHistoryPoint: Boolean = false
    ): Result<Unit> {
        val path = "devices/${device.id}"
        return try {
            val uid = requireUserId()
            check(device.ownerUid == uid) { "Only the device owner can change their own privacy and location settings." }

            val updatePayload = mutableMapOf<String, Any?>(
                "online" to true,
                "batteryLevel" to batteryLevel.coerceIn(0, 100),
                "charging" to charging,
                "sharingMode" to sharingMode,
                "tempSharingUntilMs" to tempSharingUntilMs,
                "latitude" to latitude,
                "longitude" to longitude,
                "locationLabel" to locationLabel?.take(160),
                "locationHistoryConsent" to locationHistoryConsent,
                "cameraConsent" to cameraConsent,
                "intruderTrapArmed" to intruderTrapArmed,
                "lastHeartbeatMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("devices").document(device.id).update(updatePayload).await()

            if (device.familyId.isNotBlank()) {
                db.collection("families").document(device.familyId).collection("members").document(uid)
                    .update(
                        mapOf(
                            "locationSharingMode" to sharingMode,
                            "tempSharingUntilMs" to tempSharingUntilMs,
                            "locationHistoryConsent" to locationHistoryConsent,
                            "cameraConsent" to cameraConsent,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }

            if (recordHistoryPoint && locationHistoryConsent && latitude != null && longitude != null) {
                db.collection("devices").document(device.id).collection("locationHistory")
                    .document("pt_${System.currentTimeMillis()}")
                    .set(
                        mapOf(
                            "ownerUid" to uid,
                            "familyId" to device.familyId,
                            "memberUids" to device.memberUids.ifEmpty { listOf(uid) },
                            "latitude" to latitude,
                            "longitude" to longitude,
                            "accuracyMeters" to 15.0,
                            "consentGranted" to true,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }

            if (sharingMode != device.sharingMode) {
                val modeLabel = when (sharingMode) {
                    "live" -> "enabled continuous live location sharing"
                    "temporary" -> "enabled temporary location sharing"
                    else -> "paused location sharing"
                }
                logSecurityEvent(
                    deviceId = device.id,
                    deviceName = device.deviceName,
                    familyId = device.familyId,
                    memberUids = device.memberUids,
                    eventType = "location_change",
                    severity = "info",
                    title = "Location Sharing Updated",
                    description = "${device.ownerName} ($modeLabel) on ${device.deviceName}.",
                    latitude = if (sharingMode == "off") null else latitude,
                    longitude = if (sharingMode == "off") null else longitude
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logSecurityEvent(
        deviceId: String,
        deviceName: String,
        familyId: String,
        memberUids: List<String>,
        eventType: String,
        severity: String,
        title: String,
        description: String,
        latitude: Double? = null,
        longitude: Double? = null,
        photoBase64: String? = null
    ): Result<Unit> {
        val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "securityEvents/$eventId"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val ownerName = (user?.displayName ?: user?.email?.substringBefore("@") ?: "Guardian").take(80)
            val safeMembers = (memberUids + uid).distinct().take(20)
            val payload = mutableMapOf<String, Any?>(
                "ownerUid" to uid,
                "ownerName" to ownerName,
                "familyId" to familyId.take(128),
                "memberUids" to safeMembers,
                "deviceId" to deviceId.take(128),
                "deviceName" to deviceName.take(80),
                "eventType" to eventType,
                "severity" to severity,
                "title" to title.take(120),
                "description" to description.take(500),
                "latitude" to latitude,
                "longitude" to longitude,
                "photoBase64" to photoBase64?.take(380000),
                "acknowledged" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("securityEvents").document(eventId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeEvent(eventId: String): Result<Unit> {
        val path = "securityEvents/$eventId"
        return try {
            requireUserId()
            db.collection("securityEvents").document(eventId).update(
                mapOf("acknowledged" to true, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun triggerRemoteAlarm(
        targetDevice: RegisteredDevice,
        triggeredByDeviceName: String,
        message: String
    ): Result<String> {
        val alarmId = "alm_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "remoteAlarms/$alarmId"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val triggeredByName = (user?.displayName ?: user?.email?.substringBefore("@") ?: "Guardian").take(80)
            val members = (targetDevice.memberUids + uid).distinct().take(20)
            val cleanMsg = message.trim().ifBlank { "AuraGuard Lost-Phone Alert — Please return this device." }.take(240)

            db.collection("remoteAlarms").document(alarmId).set(
                mapOf(
                    "familyId" to targetDevice.familyId,
                    "memberUids" to members,
                    "targetDeviceId" to targetDevice.id,
                    "targetDeviceName" to targetDevice.deviceName,
                    "targetOwnerUid" to targetDevice.ownerUid,
                    "triggeredByUid" to uid,
                    "triggeredByName" to triggeredByName,
                    "triggeredByDeviceName" to triggeredByDeviceName.take(80),
                    "message" to cleanMsg,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logSecurityEvent(
                deviceId = targetDevice.id,
                deviceName = targetDevice.deviceName,
                familyId = targetDevice.familyId,
                memberUids = members,
                eventType = "alarm_triggered",
                severity = "critical",
                title = "Remote Alarm Dispatched",
                description = "$triggeredByName ($triggeredByDeviceName) triggered lost-phone alarm on ${targetDevice.deviceName}."
            )
            Result.success(alarmId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRemoteAlarmStatus(alarmId: String, status: String): Result<Unit> {
        val path = "remoteAlarms/$alarmId"
        return try {
            requireUserId()
            db.collection("remoteAlarms").document(alarmId).update(
                mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun requestRemoteCamera(
        targetDevice: RegisteredDevice,
        requesterDeviceName: String
    ): Result<String> {
        val requestId = "cam_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "cameraRequests/$requestId"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val requesterName = (user?.displayName ?: user?.email?.substringBefore("@") ?: "Guardian").take(80)
            val members = (targetDevice.memberUids + uid).distinct().take(20)

            db.collection("cameraRequests").document(requestId).set(
                mapOf(
                    "familyId" to targetDevice.familyId,
                    "memberUids" to members,
                    "requesterUid" to uid,
                    "requesterName" to requesterName,
                    "requesterDeviceName" to requesterDeviceName.take(80),
                    "targetDeviceId" to targetDevice.id,
                    "targetDeviceName" to targetDevice.deviceName,
                    "targetOwnerUid" to targetDevice.ownerUid,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logSecurityEvent(
                deviceId = targetDevice.id,
                deviceName = targetDevice.deviceName,
                familyId = targetDevice.familyId,
                memberUids = members,
                eventType = "camera_request",
                severity = "warning",
                title = "Remote Camera Requested",
                description = "$requesterName requested consent-based camera check from ${targetDevice.deviceName}."
            )
            Result.success(requestId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToCameraRequest(
        requestId: String,
        status: String,
        photoBase64: String? = null
    ): Result<Unit> {
        val path = "cameraRequests/$requestId"
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any?>(
                "status" to status,
                "photoBase64" to photoBase64?.take(380000),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("cameraRequests").document(requestId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun generateInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        return (1..6).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
    }
}
