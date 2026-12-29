package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class PairingStatus(val label: String) {
    PENDING("Pending"),
    PAIRED("Paired"),
    DISCONNECTED("Disconnected");

    companion object {
        fun fromRaw(raw: String): PairingStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ConnectionState(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline");

    companion object {
        fun fromRaw(raw: String): ConnectionState =
            entries.firstOrNull { it.name == raw } ?: OFFLINE
    }
}

enum class CommandType(val slashCommand: String, val label: String) {
    STATUS("/status", "Check Device Status"),
    START_SHARE("/share_start", "Start Screen Sharing"),
    STOP_SHARE("/share_stop", "Stop Screen Sharing"),
    CONNECTION_STATUS("/connection", "View Connection Status"),
    DISCONNECT("/disconnect", "Disconnect Device");

    companion object {
        fun fromRaw(raw: String): CommandType =
            entries.firstOrNull { it.name == raw } ?: STATUS
    }
}

enum class CommandSource {
    DASHBOARD,
    TELEGRAM_BOT;

    companion object {
        fun fromRaw(raw: String): CommandSource =
            entries.firstOrNull { it.name == raw } ?: DASHBOARD
    }
}

enum class CommandStatus {
    PENDING,
    EXECUTED,
    DENIED,
    FAILED;

    companion object {
        fun fromRaw(raw: String): CommandStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class LogEventType(val label: String) {
    PAIRING("Pairing"),
    CONSENT("Consent"),
    SCREEN_SHARE("Screen Share"),
    COMMAND("Command"),
    TELEGRAM_BOT("Telegram Bot"),
    SECURITY("Security"),
    DISCONNECT("Disconnect");

    companion object {
        fun fromRaw(raw: String): LogEventType =
            entries.firstOrNull { it.name == raw } ?: SECURITY
    }
}

enum class LogSeverity {
    INFO,
    SUCCESS,
    WARN,
    ALERT;

    companion object {
        fun fromRaw(raw: String): LogSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

@Keep
@IgnoreExtraProperties
data class ManagedDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val model: String = "",
    val androidVersion: String = "",
    val pairingCode: String = "",
    val sessionFingerprint: String = "",
    val pairingStatus: String = PairingStatus.PAIRED.name,
    val connectionState: String = ConnectionState.ONLINE.name,
    val screenSharing: Boolean = false,
    val remoteControlEnabled: Boolean = false,
    val screenCaptureGranted: Boolean = false,
    val accessibilityGranted: Boolean = false,
    val notificationGranted: Boolean = false,
    val batteryBypassGranted: Boolean = false,
    val batteryPercent: Long = 100L,
    val batteryCharging: Boolean = false,
    val networkType: String = "Wi-Fi",
    val encryptionCipher: String = "AES-256-GCM / TLS 1.3",
    val localDevice: Boolean = false,
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RemoteCommand(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetDeviceId: String = "",
    val commandType: String = CommandType.STATUS.name,
    val source: String = CommandSource.DASHBOARD.name,
    val status: String = CommandStatus.PENDING.name,
    val resultMessage: String = "",
    val actorLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AccessLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val eventType: String = LogEventType.SECURITY.name,
    val severity: String = LogSeverity.INFO.name,
    val summary: String = "",
    val actor: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BotConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val botUsername: String = "",
    val authorizedChatId: String = "",
    val webhookUrl: String = "",
    val pollingEnabled: Boolean = false,
    val tokenConfigured: Boolean = false,
    @ServerTimestamp val lastSyncAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
