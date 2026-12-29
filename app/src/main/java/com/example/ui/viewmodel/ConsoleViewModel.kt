package com.example.ui.viewmodel

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.model.UiState
import com.example.data.remote.IncomingBotCommand
import com.example.data.remote.TelegramBotManager
import com.example.data.repository.DeviceRepository
import com.example.security.SecureVault
import com.example.service.RemoteAccessibilityState
import com.example.service.RemoteControlAccessibilityService
import com.example.service.ScreenShareService
import com.example.service.ScreenShareStatus
import com.example.util.DeviceTelemetry
import com.example.util.LiveTelemetry
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BotUiStatus(
    val testing: Boolean = false,
    val pollingActive: Boolean = false,
    val verifiedUsername: String = "",
    val tokenStored: Boolean = false,
    val lastMessage: String? = null,
    val lastError: String? = null,
)

class ConsoleViewModel(
    private val appContext: Context,
    private val repository: DeviceRepository,
    private val vault: SecureVault,
    private val botManager: TelegramBotManager,
    val currentUserId: String,
    val currentUserEmail: String,
) : ViewModel() {

    val localDeviceId: String = vault.getOrCreateLocalDeviceId()

    private val _telemetry = MutableStateFlow(DeviceTelemetry.collect(appContext))
    val telemetry: StateFlow<LiveTelemetry> = _telemetry.asStateFlow()

    val screenShareStatus: StateFlow<ScreenShareStatus> = ScreenShareService.status
    val accessibilityState: StateFlow<RemoteAccessibilityState> = RemoteControlAccessibilityService.state

    private val _localPairingCode = MutableStateFlow(vault.generatePairingCode())
    val localPairingCode: StateFlow<String> = _localPairingCode.asStateFlow()

    private val _localFingerprint = MutableStateFlow(vault.generateSessionFingerprint(localDeviceId))
    val localFingerprint: StateFlow<String> = _localFingerprint.asStateFlow()

    private val _botUiStatus = MutableStateFlow(
        BotUiStatus(tokenStored = vault.hasTelegramToken())
    )
    val botUiStatus: StateFlow<BotUiStatus> = _botUiStatus.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private var pollingJob: Job? = null
    private var latestAuthorizedChatId: String = ""

    val devicesState: StateFlow<UiState<List<ManagedDevice>>> =
        repository.observeDevices(currentUserId)
            .map<List<ManagedDevice>, UiState<List<ManagedDevice>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing devices", root)
                emit(UiState.Error(root.message ?: "Failed to load devices"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val commandsState: StateFlow<UiState<List<RemoteCommand>>> =
        repository.observeCommands(currentUserId)
            .map<List<RemoteCommand>, UiState<List<RemoteCommand>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing commands", root)
                emit(UiState.Error(root.message ?: "Failed to load commands"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val accessLogsState: StateFlow<UiState<List<AccessLog>>> =
        repository.observeAccessLogs(currentUserId)
            .map<List<AccessLog>, UiState<List<AccessLog>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing access logs", root)
                emit(UiState.Error(root.message ?: "Failed to load access logs"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val botConfigState: StateFlow<UiState<BotConfig?>> =
        repository.observeBotConfig(currentUserId)
            .map<BotConfig?, UiState<BotConfig?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing bot config", root)
                emit(UiState.Error(root.message ?: "Failed to load bot configuration"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    init {
        val savedConsent = vault.readRemoteControlConsent()
        RemoteControlAccessibilityService.setOwnerConsent(savedConsent)

        viewModelScope.launch {
            syncLocalDevice()
        }

        // Sync live screen share transitions to Firestore and audit logs
        viewModelScope.launch {
            var prevActive = screenShareStatus.value.active
            screenShareStatus.collect { status ->
                if (status.active != prevActive) {
                    prevActive = status.active
                    val t = DeviceTelemetry.collect(appContext)
                    _telemetry.value = t
                    repository.updateDeviceSessionState(
                        deviceId = localDeviceId,
                        screenSharing = status.active,
                        screenCaptureGranted = status.active || ScreenShareService.hasGrantedIntent,
                    )
                    repository.appendAccessLog(
                        deviceId = localDeviceId,
                        eventType = LogEventType.SCREEN_SHARE,
                        severity = if (status.active) LogSeverity.WARN else LogSeverity.INFO,
                        summary = if (status.active) {
                            "Screen sharing started (${status.widthPx}x${status.heightPx}) with active owner consent"
                        } else {
                            "Screen sharing stopped"
                        },
                        actor = "Local Owner"
                    )
                }
                status.lastError?.let { err ->
                    _toastMessages.tryEmit(err)
                }
            }
        }

        // Keep Telegram bot UI synced with Firestore metadata
        viewModelScope.launch {
            botConfigState.collect { state ->
                if (state is UiState.Success) {
                    val cfg = state.data
                    if (cfg != null) {
                        latestAuthorizedChatId = cfg.authorizedChatId
                        _botUiStatus.value = _botUiStatus.value.copy(
                            verifiedUsername = cfg.botUsername,
                            tokenStored = vault.hasTelegramToken(),
                        )
                        if (cfg.pollingEnabled && vault.hasTelegramToken() && cfg.authorizedChatId.isNotBlank()) {
                            startPollingLoop(cfg.authorizedChatId)
                        } else if (!cfg.pollingEnabled) {
                            stopPollingLoop()
                        }
                    }
                }
            }
        }
    }

    fun refreshTelemetryAndPermissions() {
        val fresh = DeviceTelemetry.collect(appContext)
        _telemetry.value = fresh
        viewModelScope.launch {
            repository.updateDeviceSessionState(
                deviceId = localDeviceId,
                accessibilityGranted = fresh.accessibilityGranted,
                notificationGranted = fresh.notificationGranted,
                batteryBypassGranted = fresh.batteryBypassGranted,
            )
            syncLocalDevice()
        }
    }

    suspend fun syncLocalDevice() {
        val t = DeviceTelemetry.collect(appContext)
        _telemetry.value = t
        val sharing = screenShareStatus.value.active
        val captureGranted = sharing || ScreenShareService.hasGrantedIntent
        val consent = vault.readRemoteControlConsent() && t.accessibilityGranted
        if (!t.accessibilityGranted && vault.readRemoteControlConsent()) {
            vault.saveRemoteControlConsent(false)
            RemoteControlAccessibilityService.setOwnerConsent(false)
        }
        val result = repository.upsertLocalDevice(
            deviceId = localDeviceId,
            telemetry = t,
            pairingCode = _localPairingCode.value,
            sessionFingerprint = _localFingerprint.value,
            screenSharing = sharing,
            screenCaptureGranted = captureGranted,
            remoteControlEnabled = consent,
        )
        result.onFailure {
            _toastMessages.tryEmit("Sync failed: ${it.localizedMessage ?: "Check connection"}")
        }
    }

    fun rotateLocalPairingCode() {
        val newCode = vault.generatePairingCode()
        val newFp = vault.generateSessionFingerprint(localDeviceId + newCode)
        _localPairingCode.value = newCode
        _localFingerprint.value = newFp
        viewModelScope.launch {
            repository.rotatePairingSession(localDeviceId, newCode, newFp)
                .onSuccess {
                    repository.appendAccessLog(
                        deviceId = localDeviceId,
                        eventType = LogEventType.PAIRING,
                        severity = LogSeverity.SUCCESS,
                        summary = "Rotated pairing code and SHA-256 session fingerprint ($newFp)",
                        actor = "Local Owner"
                    )
                    _toastMessages.tryEmit("New encrypted pairing code generated.")
                }
                .onFailure {
                    _toastMessages.tryEmit("Could not update pairing code.")
                }
        }
    }

    fun pairControllerDevice(name: String, model: String, pairingCode: String) {
        if (name.isBlank()) {
            _toastMessages.tryEmit("Enter a device name.")
            return
        }
        if (pairingCode.trim().length < 6) {
            _toastMessages.tryEmit("Pairing code must be at least 6 digits.")
            return
        }
        val fingerprint = vault.generateSessionFingerprint(name + pairingCode)
        viewModelScope.launch {
            repository.pairControllerDevice(name, model, pairingCode, fingerprint)
                .onSuccess { id ->
                    repository.appendAccessLog(
                        deviceId = id,
                        eventType = LogEventType.PAIRING,
                        severity = LogSeverity.SUCCESS,
                        summary = "Paired authorized controller \"$name\" (fingerprint $fingerprint)",
                        actor = "Local Owner"
                    )
                    _toastMessages.tryEmit("Controller paired securely.")
                }
                .onFailure {
                    _toastMessages.tryEmit(it.localizedMessage ?: "Pairing failed.")
                }
        }
    }

    fun disconnectDevice(device: ManagedDevice) {
        viewModelScope.launch {
            if (device.localDevice) {
                if (screenShareStatus.value.active) {
                    ScreenShareService.stop(appContext)
                }
                vault.saveRemoteControlConsent(false)
                RemoteControlAccessibilityService.setOwnerConsent(false)
            }
            repository.updateDeviceSessionState(
                deviceId = device.id,
                pairingStatus = PairingStatus.DISCONNECTED,
                connectionState = ConnectionState.OFFLINE,
                screenSharing = false,
                remoteControlEnabled = false,
            ).onSuccess {
                repository.appendAccessLog(
                    deviceId = device.id,
                    eventType = LogEventType.DISCONNECT,
                    severity = LogSeverity.WARN,
                    summary = "Disconnected \"${device.deviceName}\" and revoked active remote session",
                    actor = "Local Owner"
                )
                _toastMessages.tryEmit("${device.deviceName} disconnected.")
            }.onFailure {
                _toastMessages.tryEmit("Disconnect failed.")
            }
        }
    }

    fun removeDevice(device: ManagedDevice) {
        if (device.localDevice) {
            _toastMessages.tryEmit("Cannot delete the currently active local device.")
            return
        }
        viewModelScope.launch {
            repository.removeDevice(device.id)
                .onSuccess {
                    repository.appendAccessLog(
                        deviceId = device.id,
                        eventType = LogEventType.PAIRING,
                        severity = LogSeverity.INFO,
                        summary = "Removed paired controller \"${device.deviceName}\"",
                        actor = "Local Owner"
                    )
                    _toastMessages.tryEmit("Device removed.")
                }
                .onFailure {
                    _toastMessages.tryEmit("Could not remove device.")
                }
        }
    }

    fun setRemoteControlConsent(enabled: Boolean) {
        val t = DeviceTelemetry.collect(appContext)
        _telemetry.value = t
        if (enabled && !t.accessibilityGranted) {
            _toastMessages.tryEmit("Enable XVIDEO Remote Control in Android Accessibility Settings first.")
            return
        }
        vault.saveRemoteControlConsent(enabled)
        RemoteControlAccessibilityService.setOwnerConsent(enabled)
        viewModelScope.launch {
            repository.updateDeviceSessionState(
                deviceId = localDeviceId,
                remoteControlEnabled = enabled,
                accessibilityGranted = t.accessibilityGranted,
            )
            repository.appendAccessLog(
                deviceId = localDeviceId,
                eventType = LogEventType.CONSENT,
                severity = if (enabled) LogSeverity.WARN else LogSeverity.INFO,
                summary = if (enabled) {
                    "Device owner explicitly enabled Remote Screen Control consent"
                } else {
                    "Device owner revoked Remote Screen Control consent"
                },
                actor = "Local Owner"
            )
            _toastMessages.tryEmit(
                if (enabled) "Remote screen control authorized." else "Remote screen control revoked."
            )
        }
    }

    fun testRemoteNavigationAction(action: Int, label: String) {
        val dispatched = RemoteControlAccessibilityService.performAuthorizedGlobalAction(action, label)
        viewModelScope.launch {
            if (dispatched) {
                repository.appendAccessLog(
                    deviceId = localDeviceId,
                    eventType = LogEventType.COMMAND,
                    severity = LogSeverity.INFO,
                    summary = "Executed authorized accessibility action: $label",
                    actor = "Local Owner"
                )
            } else {
                _toastMessages.tryEmit("Enable Accessibility permission and consent toggle first.")
            }
        }
    }

    fun stopScreenSharing(actor: String = "Local Owner") {
        ScreenShareService.stop(appContext)
        viewModelScope.launch {
            repository.updateDeviceSessionState(
                deviceId = localDeviceId,
                screenSharing = false,
            )
            repository.appendAccessLog(
                deviceId = localDeviceId,
                eventType = LogEventType.SCREEN_SHARE,
                severity = LogSeverity.INFO,
                summary = "Screen sharing terminated by $actor",
                actor = actor
            )
            _toastMessages.tryEmit("Screen sharing stopped.")
        }
    }

    fun logConsentEvent(summary: String, severity: LogSeverity = LogSeverity.INFO) {
        viewModelScope.launch {
            repository.appendAccessLog(
                deviceId = localDeviceId,
                eventType = LogEventType.CONSENT,
                severity = severity,
                summary = summary,
                actor = "Local Owner"
            )
        }
    }

    fun executeRemoteCommand(
        targetDeviceId: String,
        commandType: CommandType,
        source: CommandSource = CommandSource.DASHBOARD,
        actorLabel: String = "Local Owner",
        onNeedScreenCaptureConsent: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val outcome = evaluateAndRunCommand(
                targetDeviceId = targetDeviceId,
                commandType = commandType,
                source = source,
                actorLabel = actorLabel,
                onNeedScreenCaptureConsent = onNeedScreenCaptureConsent
            )
            _toastMessages.tryEmit(outcome.second)
        }
    }

    private suspend fun evaluateAndRunCommand(
        targetDeviceId: String,
        commandType: CommandType,
        source: CommandSource,
        actorLabel: String,
        onNeedScreenCaptureConsent: () -> Unit = {},
    ): Pair<CommandStatus, String> {
        val t = DeviceTelemetry.collect(appContext)
        _telemetry.value = t
        val sharing = screenShareStatus.value.active

        val (status, message) = when (commandType) {
            CommandType.STATUS -> {
                val chargingLabel = if (t.batteryCharging) "charging" else "on battery"
                val shareLabel = if (sharing) "ACTIVE" else "stopped"
                val ctrlLabel = if (vault.readRemoteControlConsent() && t.accessibilityGranted) "AUTHORIZED" else "locked"
                CommandStatus.EXECUTED to
                    "${t.model} · Battery ${t.batteryPercent}% ($chargingLabel) · ${t.networkType} · Sharing: $shareLabel · Remote Control: $ctrlLabel"
            }

            CommandType.CONNECTION_STATUS -> {
                val count = (devicesState.value as? UiState.Success)?.data?.size ?: 1
                CommandStatus.EXECUTED to
                    "Encrypted TLS 1.3 · Cipher AES-256-GCM · Fingerprint ${_localFingerprint.value} · $count paired device(s)"
            }

            CommandType.START_SHARE -> {
                if (sharing) {
                    CommandStatus.EXECUTED to "Screen sharing is already active."
                } else if (source == CommandSource.TELEGRAM_BOT) {
                    CommandStatus.DENIED to
                        "Android requires on-device owner approval for screen capture. Open XVIDEO APP and approve the capture prompt."
                } else {
                    onNeedScreenCaptureConsent()
                    CommandStatus.PENDING to "Awaiting Android MediaProjection owner consent prompt."
                }
            }

            CommandType.STOP_SHARE -> {
                if (sharing) {
                    ScreenShareService.stop(appContext)
                    repository.updateDeviceSessionState(deviceId = localDeviceId, screenSharing = false)
                    CommandStatus.EXECUTED to "Screen sharing stopped immediately."
                } else {
                    CommandStatus.EXECUTED to "Screen sharing is already stopped."
                }
            }

            CommandType.DISCONNECT -> {
                if (sharing) {
                    ScreenShareService.stop(appContext)
                }
                vault.saveRemoteControlConsent(false)
                RemoteControlAccessibilityService.setOwnerConsent(false)
                repository.updateDeviceSessionState(
                    deviceId = targetDeviceId,
                    pairingStatus = PairingStatus.DISCONNECTED,
                    connectionState = ConnectionState.OFFLINE,
                    screenSharing = false,
                    remoteControlEnabled = false,
                )
                CommandStatus.EXECUTED to "Device disconnected and remote control consent revoked."
            }
        }

        repository.recordCommand(
            targetDeviceId = targetDeviceId,
            commandType = commandType,
            source = source,
            status = status,
            resultMessage = message,
            actorLabel = actorLabel,
        )
        repository.appendAccessLog(
            deviceId = targetDeviceId,
            eventType = if (source == CommandSource.TELEGRAM_BOT) LogEventType.TELEGRAM_BOT else LogEventType.COMMAND,
            severity = when (status) {
                CommandStatus.DENIED -> LogSeverity.WARN
                CommandStatus.FAILED -> LogSeverity.ALERT
                CommandStatus.EXECUTED -> LogSeverity.SUCCESS
                CommandStatus.PENDING -> LogSeverity.INFO
            },
            summary = "${commandType.slashCommand} → $message",
            actor = actorLabel,
        )
        return status to message
    }

    fun connectAndVerifyTelegramBot(
        rawToken: String,
        authorizedChatId: String,
        webhookUrl: String,
        enablePolling: Boolean,
    ) {
        val cleanWebhook = webhookUrl.trim()
        if (cleanWebhook.isNotEmpty() && !cleanWebhook.startsWith("https://")) {
            _botUiStatus.value = _botUiStatus.value.copy(
                lastError = "Webhook URL must start with https://"
            )
            return
        }
        val tokenToUse = rawToken.trim().ifEmpty { vault.readTelegramToken().orEmpty() }
        if (tokenToUse.isEmpty()) {
            _botUiStatus.value = _botUiStatus.value.copy(
                lastError = "Enter your personal Telegram bot token from @BotFather."
            )
            return
        }

        viewModelScope.launch {
            _botUiStatus.value = _botUiStatus.value.copy(testing = true, lastError = null, lastMessage = null)
            botManager.verifyToken(tokenToUse)
                .onSuccess { info ->
                    vault.saveTelegramToken(tokenToUse)
                    latestAuthorizedChatId = authorizedChatId.trim()
                    val saveResult = repository.saveBotConfig(
                        botUsername = info.username,
                        authorizedChatId = latestAuthorizedChatId,
                        webhookUrl = cleanWebhook,
                        pollingEnabled = enablePolling && latestAuthorizedChatId.isNotEmpty(),
                        tokenConfigured = true,
                    )
                    if (saveResult.isSuccess) {
                        _botUiStatus.value = _botUiStatus.value.copy(
                            testing = false,
                            verifiedUsername = info.username,
                            tokenStored = true,
                            lastMessage = "Verified @${info.username}. Token encrypted in Android Keystore.",
                            lastError = null,
                        )
                        repository.appendAccessLog(
                            deviceId = localDeviceId,
                            eventType = LogEventType.TELEGRAM_BOT,
                            severity = LogSeverity.SUCCESS,
                            summary = "Verified and encrypted Telegram bot @${info.username}",
                            actor = "Local Owner"
                        )
                        if (enablePolling && latestAuthorizedChatId.isNotEmpty()) {
                            startPollingLoop(latestAuthorizedChatId)
                        } else {
                            stopPollingLoop()
                        }
                    } else {
                        _botUiStatus.value = _botUiStatus.value.copy(
                            testing = false,
                            lastError = "Bot verified but failed to save cloud metadata."
                        )
                    }
                }
                .onFailure { err ->
                    _botUiStatus.value = _botUiStatus.value.copy(
                        testing = false,
                        lastError = err.localizedMessage ?: "Verification failed."
                    )
                }
        }
    }

    fun toggleBotPolling(enable: Boolean, authorizedChatId: String, webhookUrl: String) {
        if (enable && !vault.hasTelegramToken()) {
            _toastMessages.tryEmit("Connect and verify a Telegram bot token first.")
            return
        }
        val cleanChat = authorizedChatId.trim().ifEmpty { latestAuthorizedChatId }
        if (enable && cleanChat.isEmpty()) {
            _toastMessages.tryEmit("Enter your Authorized Telegram Chat ID first.")
            return
        }
        latestAuthorizedChatId = cleanChat
        viewModelScope.launch {
            repository.saveBotConfig(
                botUsername = _botUiStatus.value.verifiedUsername,
                authorizedChatId = cleanChat,
                webhookUrl = webhookUrl.trim(),
                pollingEnabled = enable,
                tokenConfigured = vault.hasTelegramToken(),
            )
            if (enable) startPollingLoop(cleanChat) else stopPollingLoop()
            repository.appendAccessLog(
                deviceId = localDeviceId,
                eventType = LogEventType.TELEGRAM_BOT,
                severity = LogSeverity.INFO,
                summary = if (enable) "Telegram command polling enabled for chat $cleanChat" else "Telegram polling paused",
                actor = "Local Owner"
            )
        }
    }

    fun clearSavedTelegramBot() {
        stopPollingLoop()
        vault.clearTelegramToken()
        latestAuthorizedChatId = ""
        viewModelScope.launch {
            repository.saveBotConfig(
                botUsername = "",
                authorizedChatId = "",
                webhookUrl = "",
                pollingEnabled = false,
                tokenConfigured = false,
            )
            repository.appendAccessLog(
                deviceId = localDeviceId,
                eventType = LogEventType.TELEGRAM_BOT,
                severity = LogSeverity.WARN,
                summary = "Disconnected Telegram bot and wiped encrypted Keystore token",
                actor = "Local Owner"
            )
            _botUiStatus.value = BotUiStatus(
                tokenStored = false,
                lastMessage = "Bot token wiped from Android Keystore."
            )
        }
    }

    private fun startPollingLoop(authorizedChatId: String) {
        if (pollingJob?.isActive == true) return
        _botUiStatus.value = _botUiStatus.value.copy(pollingActive = true)
        pollingJob = viewModelScope.launch {
            while (isActive) {
                botManager.pollUpdates(authorizedChatId).onSuccess { commands ->
                    for (cmd in commands) {
                        handleIncomingBotCommand(cmd)
                    }
                }
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }

    private fun stopPollingLoop() {
        pollingJob?.cancel()
        pollingJob = null
        _botUiStatus.value = _botUiStatus.value.copy(pollingActive = false)
    }

    private suspend fun handleIncomingBotCommand(incoming: IncomingBotCommand) {
        if (!incoming.authorized) {
            repository.appendAccessLog(
                deviceId = localDeviceId,
                eventType = LogEventType.SECURITY,
                severity = LogSeverity.ALERT,
                summary = "Blocked unauthorized Telegram command \"${incoming.rawText}\" from chat ${incoming.chatId}",
                actor = incoming.senderName,
            )
            return
        }

        if (incoming.isHelp) {
            val helpText = buildString {
                appendLine("XVIDEO APP Authorized Bot Commands")
                appendLine("/status — Live device battery, network & permissions")
                appendLine("/connection — Encryption & pairing status")
                appendLine("/share_start — Request screen share (owner consent required)")
                appendLine("/share_stop — Stop active screen sharing")
                appendLine("/disconnect — Revoke remote session immediately")
            }
            botManager.sendReply(incoming.chatId, helpText)
            return
        }

        val cmd = incoming.commandType
        if (cmd == null) {
            botManager.sendReply(
                incoming.chatId,
                "Unrecognized command. Send /help to view authorized commands."
            )
            return
        }

        val (_, resultMessage) = evaluateAndRunCommand(
            targetDeviceId = localDeviceId,
            commandType = cmd,
            source = CommandSource.TELEGRAM_BOT,
            actorLabel = "${incoming.senderName} (${incoming.chatId})"
        )
        botManager.sendReply(incoming.chatId, "[XVIDEO APP · ${cmd.slashCommand}]\n$resultMessage")
    }

    fun sendBotTestPing(chatId: String) {
        val target = chatId.trim().ifEmpty { latestAuthorizedChatId }
        if (target.isEmpty() || !vault.hasTelegramToken()) {
            _toastMessages.tryEmit("Configure and verify your Telegram bot + Chat ID first.")
            return
        }
        viewModelScope.launch {
            val t = DeviceTelemetry.collect(appContext)
            val msg = "XVIDEO APP Connected\nDevice: ${t.model}\nBattery: ${t.batteryPercent}%\nNetwork: ${t.networkType}\nFingerprint: ${_localFingerprint.value}\nSend /help for commands."
            botManager.sendReply(target, msg)
                .onSuccess {
                    _toastMessages.tryEmit("Encrypted status ping sent to Telegram.")
                    repository.appendAccessLog(
                        deviceId = localDeviceId,
                        eventType = LogEventType.TELEGRAM_BOT,
                        severity = LogSeverity.SUCCESS,
                        summary = "Sent verification ping to authorized chat $target",
                        actor = "Local Owner"
                    )
                }
                .onFailure {
                    _toastMessages.tryEmit(it.localizedMessage ?: "Failed to send ping.")
                }
        }
    }

    fun clearAllAccessLogs(logs: List<AccessLog>) {
        if (logs.isEmpty()) return
        viewModelScope.launch {
            repository.clearAccessLogs(logs.map { it.id })
                .onSuccess {
                    _toastMessages.tryEmit("Activity history cleared.")
                }
                .onFailure {
                    _toastMessages.tryEmit("Unable to clear logs.")
                }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    override fun onCleared() {
        stopPollingLoop()
        super.onCleared()
    }

    companion object {
        private const val TAG = "ConsoleVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
        private const val POLL_INTERVAL_MILLIS = 5000L
    }
}
