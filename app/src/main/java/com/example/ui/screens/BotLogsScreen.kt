package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AccessLog
import com.example.data.model.BotConfig
import com.example.data.model.CommandType
import com.example.data.model.UiState
import com.example.ui.components.AccessLogRow
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatShortTimestamp
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.NeonBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.SurfaceLevel1
import com.example.ui.theme.SurfaceLevel2
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.BotUiStatus

@Composable
fun BotLogsScreen(
    botConfigState: UiState<BotConfig?>,
    botUiStatus: BotUiStatus,
    accessLogsState: UiState<List<AccessLog>>,
    onConnectBot: (token: String, chatId: String, webhookUrl: String, enablePolling: Boolean) -> Unit,
    onTogglePolling: (enable: Boolean, chatId: String, webhookUrl: String) -> Unit,
    onSendTestPing: (chatId: String) -> Unit,
    onClearBot: () -> Unit,
    onClearLogs: (List<AccessLog>) -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current

    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var chatIdInput by remember { mutableStateOf("") }
    var webhookInput by remember { mutableStateOf("") }
    var initializedFromCloud by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var showClearLogsDialog by remember { mutableStateOf(false) }

    val cloudConfig = (botConfigState as? UiState.Success)?.data
    LaunchedEffect(cloudConfig) {
        if (!initializedFromCloud && cloudConfig != null) {
            chatIdInput = cloudConfig.authorizedChatId
            webhookInput = cloudConfig.webhookUrl
            initializedFromCloud = true
        }
    }

    val logs = (accessLogsState as? UiState.Success)?.data.orEmpty()
    val filteredLogs = if (selectedFilter == "ALL") logs else logs.filter { it.eventType == selectedFilter }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Telegram Bot & Logs",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Authenticated bot management and immutable audit trail",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceLevel1,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SegmentedTab(
                            label = "Telegram Bot",
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            tag = "tab_telegram_bot",
                            modifier = Modifier.weight(1f),
                        )
                        SegmentedTab(
                            label = "Access Logs (${logs.size})",
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            tag = "tab_access_logs",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                item {
                    NeonGlassCard(
                        borderColor = if (botUiStatus.pollingActive) StatusEmerald.copy(alpha = 0.5f)
                        else NeonBlue.copy(alpha = 0.35f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NeonBlue.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Send,
                                        contentDescription = null,
                                        tint = NeonBlue,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = if (botUiStatus.verifiedUsername.isNotBlank()) {
                                            "@${botUiStatus.verifiedUsername}"
                                        } else {
                                            "Personal Telegram Bot"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (botUiStatus.tokenStored) "Token encrypted in Keystore"
                                        else "Create a bot with @BotFather",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                            StatusPill(
                                text = when {
                                    botUiStatus.pollingActive -> "LIVE"
                                    botUiStatus.tokenStored -> "VERIFIED"
                                    else -> "OFFLINE"
                                },
                                color = when {
                                    botUiStatus.pollingActive -> StatusEmerald
                                    botUiStatus.tokenStored -> NeonBlue
                                    else -> TextMuted
                                },
                                pulsing = botUiStatus.pollingActive,
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text(if (botUiStatus.tokenStored) "Replace Bot Token (optional)" else "Telegram Bot Token") },
                            placeholder = { Text("123456:ABC-DEF...") },
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showToken) "Hide token" else "Show token",
                                    )
                                }
                            },
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telegram_token_input"),
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = chatIdInput,
                            onValueChange = { chatIdInput = it.filter { ch -> ch.isDigit() || ch == '-' } },
                            label = { Text("Authorized Chat ID") },
                            placeholder = { Text("Only this chat can run commands") },
                            supportingText = { Text("Commands from any other Telegram chat ID are blocked and logged.") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telegram_chat_id_input"),
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = webhookInput,
                            onValueChange = { webhookInput = it },
                            label = { Text("Backend Webhook URL (optional, HTTPS)") },
                            placeholder = { Text("https://your-server.example/telegram/webhook") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (botUiStatus.lastError != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = botUiStatus.lastError,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusCrimson,
                            )
                        } else if (botUiStatus.lastMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = botUiStatus.lastMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusEmerald,
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = {
                                onConnectBot(
                                    tokenInput,
                                    chatIdInput,
                                    webhookInput,
                                    chatIdInput.isNotBlank(),
                                )
                                tokenInput = ""
                            },
                            enabled = !botUiStatus.testing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonBlue,
                                contentColor = Color(0xFF00141A),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("verify_telegram_bot_button"),
                        ) {
                            if (botUiStatus.testing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF00141A),
                                )
                            } else {
                                Text(
                                    text = "Verify & Encrypt Bot Token",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SurfaceLevel2)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live Command Polling",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Listens over HTTPS every 5s for your chat ID",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                            Switch(
                                checked = botUiStatus.pollingActive,
                                onCheckedChange = { onTogglePolling(it, chatIdInput, webhookInput) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF00141A),
                                    checkedTrackColor = StatusEmerald,
                                ),
                                modifier = Modifier.testTag("bot_polling_switch"),
                            )
                        }

                        if (botUiStatus.tokenStored) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onSendTestPing(chatIdInput) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("bot_test_ping_button"),
                                ) {
                                    Text("Send Test Ping", color = NeonBlue)
                                }
                                OutlinedButton(
                                    onClick = onClearBot,
                                    border = BorderStroke(1.dp, StatusCrimson.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("bot_wipe_token_button"),
                                ) {
                                    Text("Wipe Key", color = StatusCrimson)
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "Authorized Bot Commands",
                        subtitle = "Send these directly in your Telegram bot chat",
                    )
                }

                item {
                    NeonGlassCard(borderColor = NeonPurple.copy(alpha = 0.3f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CommandType.entries.forEach { cmd ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceLevel2)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = cmd.slashCommand,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NeonBlue,
                                    )
                                    Text(
                                        text = cmd.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceLevel2)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "/help",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeonPurple,
                                )
                                Text(
                                    text = "List Authorized Commands",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                item {
                    NeonGlassCard {
                        Text(
                            text = "Webhook Backend Included",
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonPurple,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "For 24/7 server-side webhooks instead of device polling, deploy the included backend/server.js Express service with TELEGRAM_BOT_TOKEN, TELEGRAM_WEBHOOK_SECRET, and AUTHORIZED_CHAT_IDS configured in your server environment.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                // Access Logs tab
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("ALL", "COMMAND", "TELEGRAM_BOT", "CONSENT", "PAIRING", "SECURITY").forEach { filter ->
                                FilterChip(
                                    selected = selectedFilter == filter,
                                    onClick = { selectedFilter = filter },
                                    label = {
                                        Text(
                                            text = filter.replace("_", " "),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonBlue.copy(alpha = 0.2f),
                                        selectedLabelColor = NeonBlue,
                                    ),
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val report = filteredLogs.joinToString("\n") { log ->
                                    "[${formatShortTimestamp(log.createdAt)}] ${log.severity} ${log.eventType}: ${log.summary} (${log.actor})"
                                }
                                if (report.isNotBlank()) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "XVIDEO APP Access Logs")
                                        putExtra(Intent.EXTRA_TEXT, report)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Export Access Logs"))
                                }
                            },
                            modifier = Modifier.testTag("export_logs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Export logs",
                                tint = NeonBlue,
                            )
                        }
                        IconButton(
                            onClick = { showClearLogsDialog = true },
                            enabled = logs.isNotEmpty(),
                            modifier = Modifier.testTag("clear_logs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear logs",
                                tint = if (logs.isNotEmpty()) StatusAmber else TextMuted,
                            )
                        }
                    }
                }

                when (accessLogsState) {
                    is UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = NeonBlue, modifier = Modifier.size(28.dp))
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.History,
                                title = "Audit log unavailable",
                                message = accessLogsState.message,
                                accent = StatusCrimson,
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (filteredLogs.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.History,
                                    title = "No matching events",
                                    message = "All pairing requests, permission changes, and remote commands appear here in real time.",
                                    accent = NeonPurple,
                                )
                            }
                        } else {
                            items(filteredLogs, key = { it.id }) { log ->
                                AccessLogRow(log = log)
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showClearLogsDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsDialog = false },
            title = { Text("Clear Activity History?") },
            text = { Text("This deletes the visible audit log records from your cloud account.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearLogsDialog = false
                        onClearLogs(logs)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson),
                ) {
                    Text("Clear", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogsDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SegmentedTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NeonBlue.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) NeonBlue else TextSecondary,
            maxLines = 1,
        )
    }
}
