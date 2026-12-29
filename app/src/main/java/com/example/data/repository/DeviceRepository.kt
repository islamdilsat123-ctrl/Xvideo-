package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AccessLog
import com.example.data.model.BotConfig
import com.example.data.model.CommandSource
import com.example.data.model.CommandStatus
import com.example.data.model.CommandType
import com.example.data.model.ConnectionState
import com.example.data.model.LogEventType
import com.example.data.model.LogSeverity
import com.example.data.model.ManagedDevice
import com.example.data.model.PairingStatus
import com.example.data.model.RemoteCommand
import com.example.util.LiveTelemetry
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DeviceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    fun observeDevices(expectedUid: String): Flow<List<ManagedDevice>> = flow {
        val uid = requireUserId()
        check(uid == expectedUid) { "Active user session changed." }
        val path = "users/$uid/devices"
        emitAll(
            userRoot(uid).collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ManagedDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<ManagedDevice> { it.localDevice }
                            .thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeCommands(expectedUid: String): Flow<List<RemoteCommand>> = flow {
        val uid = requireUserId()
        check(uid == expectedUid) { "Active user session changed." }
        val path = "users/$uid/commands"
        emitAll(
            userRoot(uid).collection("commands")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RemoteCommand::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAccessLogs(expectedUid: String): Flow<List<AccessLog>> = flow {
        val uid = requireUserId()
        check(uid == expectedUid) { "Active user session changed." }
        val path = "users/$uid/access_logs"
        emitAll(
            userRoot(uid).collection("access_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(80)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AccessLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeBotConfig(expectedUid: String): Flow<BotConfig?> = flow {
        val uid = requireUserId()
        check(uid == expectedUid) { "Active user session changed." }
        val path = "users/$uid/bot_config/telegram"
        emitAll(
            userRoot(uid).collection("bot_config").document(TELEGRAM_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            BotConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    private fun handleFlowError(
        error: Throwable,
        operation: OperationType,
        path: String,
        uid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
    }

    suspend fun upsertLocalDevice(
        deviceId: String,
        telemetry: LiveTelemetry,
        pairingCode: String,
        sessionFingerprint: String,
        screenSharing: Boolean,
        screenCaptureGranted: Boolean,
        remoteControlEnabled: Boolean,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            require(deviceId.matches(VALID_ID_REGEX)) { "Invalid device ID" }
            val docRef = userRoot(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to telemetry.deviceName.take(80).ifBlank { "Android Device" },
                        "model" to telemetry.model.take(80).ifBlank { "Android" },
                        "androidVersion" to telemetry.androidVersion.take(40).ifBlank { "Android" },
                        "connectionState" to ConnectionState.ONLINE.name,
                        "screenSharing" to screenSharing,
                        "remoteControlEnabled" to remoteControlEnabled,
                        "screenCaptureGranted" to screenCaptureGranted,
                        "accessibilityGranted" to telemetry.accessibilityGranted,
                        "notificationGranted" to telemetry.notificationGranted,
                        "batteryBypassGranted" to telemetry.batteryBypassGranted,
                        "batteryPercent" to telemetry.batteryPercent.toLong().coerceIn(0L, 100L),
                        "batteryCharging" to telemetry.batteryCharging,
                        "networkType" to telemetry.networkType.take(40).ifBlank { "Unknown" },
                        "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to telemetry.deviceName.take(80).ifBlank { "Android Device" },
                        "model" to telemetry.model.take(80).ifBlank { "Android" },
                        "androidVersion" to telemetry.androidVersion.take(40).ifBlank { "Android" },
                        "pairingCode" to pairingCode.take(16).padStart(6, '0'),
                        "sessionFingerprint" to sessionFingerprint.take(128).ifBlank { "00000000" },
                        "pairingStatus" to PairingStatus.PAIRED.name,
                        "connectionState" to ConnectionState.ONLINE.name,
                        "screenSharing" to screenSharing,
                        "remoteControlEnabled" to remoteControlEnabled,
                        "screenCaptureGranted" to screenCaptureGranted,
                        "accessibilityGranted" to telemetry.accessibilityGranted,
                        "notificationGranted" to telemetry.notificationGranted,
                        "batteryBypassGranted" to telemetry.batteryBypassGranted,
                        "batteryPercent" to telemetry.batteryPercent.toLong().coerceIn(0L, 100L),
                        "batteryCharging" to telemetry.batteryCharging,
                        "networkType" to telemetry.networkType.take(40).ifBlank { "Unknown" },
                        "encryptionCipher" to CIPHER_LABEL,
                        "localDevice" to true,
                        "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun pairControllerDevice(
        deviceName: String,
        model: String,
        pairingCode: String,
        sessionFingerprint: String,
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/devices"
        return try {
            val uid = requireUserId()
            val cleanName = deviceName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Device name cannot be empty." }
            val cleanModel = model.trim().take(80).ifEmpty { "Authorized Controller" }
            val cleanCode = pairingCode.trim().take(16)
            require(cleanCode.length >= 6) { "Pairing code must be at least 6 digits." }

            val docRef = userRoot(uid).collection("devices").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "deviceName" to cleanName,
                    "model" to cleanModel,
                    "androidVersion" to "Remote Session",
                    "pairingCode" to cleanCode,
                    "sessionFingerprint" to sessionFingerprint.take(128),
                    "pairingStatus" to PairingStatus.PAIRED.name,
                    "connectionState" to ConnectionState.ONLINE.name,
                    "screenSharing" to false,
                    "remoteControlEnabled" to false,
                    "screenCaptureGranted" to false,
                    "accessibilityGranted" to false,
                    "notificationGranted" to true,
                    "batteryBypassGranted" to false,
                    "batteryPercent" to 100L,
                    "batteryCharging" to false,
                    "networkType" to "TLS 1.3 Tunnel",
                    "encryptionCipher" to CIPHER_LABEL,
                    "localDevice" to false,
                    "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rotatePairingSession(
        deviceId: String,
        pairingCode: String,
        sessionFingerprint: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pairingCode" to pairingCode.take(16),
                    "sessionFingerprint" to sessionFingerprint.take(128),
                    "pairingStatus" to PairingStatus.PAIRED.name,
                    "connectionState" to ConnectionState.ONLINE.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDeviceSessionState(
        deviceId: String,
        pairingStatus: PairingStatus? = null,
        connectionState: ConnectionState? = null,
        screenSharing: Boolean? = null,
        remoteControlEnabled: Boolean? = null,
        screenCaptureGranted: Boolean? = null,
        accessibilityGranted: Boolean? = null,
        notificationGranted: Boolean? = null,
        batteryBypassGranted: Boolean? = null,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            pairingStatus?.let { payload["pairingStatus"] = it.name }
            connectionState?.let { payload["connectionState"] = it.name }
            screenSharing?.let { payload["screenSharing"] = it }
            remoteControlEnabled?.let { payload["remoteControlEnabled"] = it }
            screenCaptureGranted?.let { payload["screenCaptureGranted"] = it }
            accessibilityGranted?.let { payload["accessibilityGranted"] = it }
            notificationGranted?.let { payload["notificationGranted"] = it }
            batteryBypassGranted?.let { payload["batteryBypassGranted"] = it }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeDevice(deviceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordCommand(
        targetDeviceId: String,
        commandType: CommandType,
        source: CommandSource,
        status: CommandStatus,
        resultMessage: String,
        actorLabel: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/commands"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("commands").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "targetDeviceId" to targetDeviceId.take(128).ifBlank { "local_unknown" },
                    "commandType" to commandType.name,
                    "source" to source.name,
                    "status" to status.name,
                    "resultMessage" to resultMessage.take(500),
                    "actorLabel" to actorLabel.take(80).ifBlank { "Owner" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendAccessLog(
        deviceId: String,
        eventType: LogEventType,
        severity: LogSeverity,
        summary: String,
        actor: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/access_logs"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("access_logs").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "deviceId" to deviceId.take(128),
                    "eventType" to eventType.name,
                    "severity" to severity.name,
                    "summary" to summary.trim().take(300).ifBlank { "Event recorded" },
                    "actor" to actor.trim().take(80).ifBlank { "System" },
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAccessLogs(logIds: List<String>): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val batch = db.batch()
            logIds.take(100).forEach { id ->
                if (id.matches(VALID_ID_REGEX)) {
                    batch.delete(userRoot(uid).collection("access_logs").document(id))
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/access_logs")
            Result.failure(e)
        }
    }

    suspend fun saveBotConfig(
        botUsername: String,
        authorizedChatId: String,
        webhookUrl: String,
        pollingEnabled: Boolean,
        tokenConfigured: Boolean,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/bot_config/$TELEGRAM_DOC_ID"
        return try {
            val uid = requireUserId()
            val cleanWebhook = webhookUrl.trim().take(300)
            require(cleanWebhook.isEmpty() || cleanWebhook.startsWith("https://")) {
                "Webhook URL must use HTTPS."
            }
            val docRef = userRoot(uid).collection("bot_config").document(TELEGRAM_DOC_ID)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "botUsername" to botUsername.trim().take(80),
                        "authorizedChatId" to authorizedChatId.trim().take(40),
                        "webhookUrl" to cleanWebhook,
                        "pollingEnabled" to pollingEnabled,
                        "tokenConfigured" to tokenConfigured,
                        "lastSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "botUsername" to botUsername.trim().take(80),
                        "authorizedChatId" to authorizedChatId.trim().take(40),
                        "webhookUrl" to cleanWebhook,
                        "pollingEnabled" to pollingEnabled,
                        "tokenConfigured" to tokenConfigured,
                        "lastSyncAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val TELEGRAM_DOC_ID = "telegram"
        const val CIPHER_LABEL = "AES-256-GCM / TLS 1.3"
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
