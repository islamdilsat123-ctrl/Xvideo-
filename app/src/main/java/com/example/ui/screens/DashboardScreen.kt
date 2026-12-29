package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AccessLog
import com.example.data.model.CommandType
import com.example.data.model.ConnectionState
import com.example.data.model.ManagedDevice
import com.example.data.model.UiState
import com.example.service.ScreenShareStatus
import com.example.ui.components.AccessLogRow
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiTile
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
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
import com.example.util.LiveTelemetry

@Composable
fun DashboardScreen(
    userEmail: String,
    telemetry: LiveTelemetry,
    screenShareStatus: ScreenShareStatus,
    remoteControlAuthorized: Boolean,
    localFingerprint: String,
    devicesState: UiState<List<ManagedDevice>>,
    accessLogsState: UiState<List<AccessLog>>,
    botUiStatus: BotUiStatus,
    onRequestScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onRunQuickCommand: (CommandType) -> Unit,
    onRefresh: () -> Unit,
    onNavigateToDevices: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onNavigateToBotLogs: () -> Unit,
    onSignOut: () -> Unit,
) {
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val logs = (accessLogsState as? UiState.Success)?.data.orEmpty()
    val onlineCount = devices.count { it.connectionState == ConnectionState.ONLINE.name }
    val grantedPermissionsCount = listOf(
        screenShareStatus.active,
        telemetry.accessibilityGranted,
        telemetry.notificationGranted,
        telemetry.batteryBypassGranted,
    ).count { it }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "XVIDEO APP",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = userEmail.ifBlank { "Authorized Owner Console" },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("dashboard_refresh_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh telemetry",
                                tint = NeonBlue,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Sign out",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Hero Command Banner
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = SurfaceLevel1,
                    border = BorderStroke(
                        1.dp,
                        if (screenShareStatus.active) StatusAmber.copy(alpha = 0.55f)
                        else NeonBlue.copy(alpha = 0.35f),
                    ),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val previewPainter = if (LocalInspectionMode.current) {
                            painterResource(R.drawable.img_console_hero)
                        } else null
                        AsyncImage(
                            model = R.drawable.img_console_hero,
                            contentDescription = "Command console backdrop",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(186.dp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(186.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xF005070D),
                                            Color(0xB805070D),
                                            Color(0x4505070D),
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StatusPill(
                                    text = if (screenShareStatus.active) "LIVE SHARING" else "ENCRYPTED IDLE",
                                    color = if (screenShareStatus.active) StatusAmber else StatusEmerald,
                                    pulsing = screenShareStatus.active,
                                )
                                StatusPill(
                                    text = "TLS 1.3",
                                    color = NeonPurple,
                                )
                            }
                            Text(
                                text = if (screenShareStatus.active) {
                                    "Screen Sharing Active"
                                } else {
                                    "Remote Control Ready"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = if (screenShareStatus.active) {
                                    "${screenShareStatus.widthPx}×${screenShareStatus.heightPx} · ${screenShareStatus.framesCaptured} frames captured under explicit consent."
                                } else {
                                    "Session fingerprint: $localFingerprint · AES-256-GCM Keystore vault active."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Button(
                                    onClick = {
                                        if (screenShareStatus.active) onStopScreenShare()
                                        else onRequestScreenShare()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (screenShareStatus.active) StatusCrimson else NeonBlue,
                                        contentColor = if (screenShareStatus.active) Color.White else Color(0xFF00141A),
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("hero_share_toggle_button"),
                                ) {
                                    Icon(
                                        imageVector = if (screenShareStatus.active) Icons.Rounded.StopCircle else Icons.Rounded.Cast,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (screenShareStatus.active) "Stop Share" else "Share Screen",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onRunQuickCommand(CommandType.STATUS) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("hero_status_button"),
                                ) {
                                    Text(
                                        text = "Check Status",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NeonPurple,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Session Warning Banner
            item {
                AnimatedVisibility(
                    visible = screenShareStatus.active || remoteControlAuthorized,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = StatusAmber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = "Active remote access warning",
                                tint = StatusAmber,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Remote Access Notice Active",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StatusAmber,
                                )
                                Text(
                                    text = buildString {
                                        if (screenShareStatus.active) append("Screen capture active. ")
                                        if (remoteControlAuthorized) append("Remote control consent ON.")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (screenShareStatus.active) {
                                IconButton(onClick = onStopScreenShare) {
                                    Icon(
                                        imageVector = Icons.Rounded.PowerSettingsNew,
                                        contentDescription = "Emergency stop",
                                        tint = StatusCrimson,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2x2 KPI Telemetry Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KpiTile(
                            label = "DEVICES",
                            value = "${devices.size}",
                            detail = "$onlineCount online now",
                            icon = Icons.Rounded.Devices,
                            accent = NeonBlue,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onNavigateToDevices() },
                        )
                        KpiTile(
                            label = "PERMISSIONS",
                            value = "$grantedPermissionsCount / 4",
                            detail = if (remoteControlAuthorized) "Control authorized" else "Control locked",
                            icon = Icons.Rounded.Security,
                            accent = NeonPurple,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onNavigateToPermissions() },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KpiTile(
                            label = "TELEGRAM BOT",
                            value = if (botUiStatus.tokenStored) "Linked" else "Unset",
                            detail = when {
                                botUiStatus.pollingActive -> "Polling active"
                                botUiStatus.verifiedUsername.isNotBlank() -> "@${botUiStatus.verifiedUsername}"
                                else -> "Tap to configure"
                            },
                            icon = Icons.Rounded.Send,
                            accent = if (botUiStatus.pollingActive) StatusEmerald else StatusAmber,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onNavigateToBotLogs() },
                        )
                        KpiTile(
                            label = "AUDIT LOGS",
                            value = "${logs.size}",
                            detail = "Encrypted trail",
                            icon = Icons.Rounded.History,
                            accent = StatusEmerald,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onNavigateToBotLogs() },
                        )
                    }
                }
            }

            // Quick Remote Command Deck
            item {
                SectionHeader(
                    title = "Quick Commands",
                    subtitle = "Authorized actions logged to your audit trail",
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickCommandChip(
                        icon = Icons.Rounded.Smartphone,
                        label = "Status",
                        accent = NeonBlue,
                        tag = "cmd_status",
                        onClick = { onRunQuickCommand(CommandType.STATUS) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickCommandChip(
                        icon = Icons.Rounded.Lock,
                        label = "Link",
                        accent = NeonPurple,
                        tag = "cmd_connection",
                        onClick = { onRunQuickCommand(CommandType.CONNECTION_STATUS) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickCommandChip(
                        icon = if (screenShareStatus.active) Icons.Rounded.StopCircle else Icons.Rounded.Cast,
                        label = if (screenShareStatus.active) "Stop" else "Share",
                        accent = if (screenShareStatus.active) StatusAmber else StatusEmerald,
                        tag = "cmd_share",
                        onClick = {
                            if (screenShareStatus.active) onRunQuickCommand(CommandType.STOP_SHARE)
                            else onRequestScreenShare()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    QuickCommandChip(
                        icon = Icons.Rounded.PowerSettingsNew,
                        label = "Revoke",
                        accent = StatusCrimson,
                        tag = "cmd_disconnect",
                        onClick = { onRunQuickCommand(CommandType.DISCONNECT) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Local Device Telemetry Card
            item {
                NeonGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NeonBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Smartphone,
                                    contentDescription = "This Android device",
                                    tint = NeonBlue,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = telemetry.model,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = telemetry.androidVersion,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                        StatusPill(text = "THIS DEVICE", color = NeonBlue)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TelemetryMiniBadge(
                            icon = if (telemetry.batteryCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                            text = "${telemetry.batteryPercent}%${if (telemetry.batteryCharging) " ⚡" else ""}",
                            accent = if (telemetry.batteryPercent < 20) StatusAmber else StatusEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryMiniBadge(
                            icon = Icons.Rounded.Wifi,
                            text = telemetry.networkType,
                            accent = NeonBlue,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryMiniBadge(
                            icon = Icons.Rounded.Lock,
                            text = "AES-256",
                            accent = NeonPurple,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Recent Activity Feed
            item {
                SectionHeader(
                    title = "Recent Activity",
                    subtitle = "Live command and consent history",
                    actionLabel = "View All",
                    onActionClick = onNavigateToBotLogs,
                )
            }

            when (accessLogsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = NeonBlue, modifier = Modifier.size(28.dp))
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Security,
                            title = "Could not load logs",
                            message = accessLogsState.message,
                            accent = StatusCrimson,
                        )
                    }
                }

                is UiState.Success -> {
                    val previewLogs = accessLogsState.data.take(4)
                    if (previewLogs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.History,
                                title = "No activity recorded yet",
                                message = "Run a status check, pair a device, or connect your Telegram bot to populate your encrypted audit log.",
                                accent = NeonPurple,
                            )
                        }
                    } else {
                        items(previewLogs, key = { it.id }) { log ->
                            AccessLogRow(log = log)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun QuickCommandChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceLevel2,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TelemetryMiniBadge(
    icon: ImageVector,
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceLevel2)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
