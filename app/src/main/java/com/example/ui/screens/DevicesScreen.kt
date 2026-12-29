package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CommandType
import com.example.data.model.ConnectionState
import com.example.data.model.ManagedDevice
import com.example.data.model.PairingStatus
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.NeonBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.SurfaceLevel2
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun DevicesScreen(
    localPairingCode: String,
    localFingerprint: String,
    devicesState: UiState<List<ManagedDevice>>,
    onRotatePairingCode: () -> Unit,
    onPairController: (name: String, model: String, code: String) -> Unit,
    onExecuteCommand: (deviceId: String, type: CommandType) -> Unit,
    onDisconnectDevice: (ManagedDevice) -> Unit,
    onRemoveDevice: (ManagedDevice) -> Unit,
) {
    var showPairDialog by remember { mutableStateOf(false) }
    var devicePendingDisconnect by remember { mutableStateOf<ManagedDevice?>(null) }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Devices & Pairing",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Encrypted pairing sessions and remote controls",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Button(
                        onClick = { showPairDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonBlue,
                            contentColor = Color(0xFF00141A),
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_pair_device_dialog_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddLink,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pair", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }

            // Local Pairing Code Card
            item {
                NeonGlassCard(borderColor = NeonPurple.copy(alpha = 0.4f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = NeonPurple,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "This Device Pairing Code",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = onRotatePairingCode,
                            modifier = Modifier.testTag("rotate_pairing_code_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rotate pairing code",
                                tint = NeonBlue,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceLevel2,
                        border = BorderStroke(1.dp, BorderHairline),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = localPairingCode.chunked(3).joinToString("  "),
                                style = MaterialTheme.typography.headlineMedium,
                                color = NeonBlue,
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "SHA-256 FP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                                Text(
                                    text = localFingerprint,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeonPurple,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Rotate this code at any time to invalidate pending pairing requests.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Authorized Devices",
                    subtitle = "Only paired devices under your account can issue commands",
                )
            }

            when (devicesState) {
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
                            icon = Icons.Rounded.Devices,
                            title = "Device sync unavailable",
                            message = devicesState.message,
                            accent = StatusCrimson,
                        )
                    }
                }

                is UiState.Success -> {
                    if (devicesState.data.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Devices,
                                title = "No devices paired",
                                message = "Tap Pair to authorize a remote controller with an encrypted session fingerprint.",
                                accent = NeonBlue,
                            )
                        }
                    } else {
                        items(devicesState.data, key = { it.id }) { device ->
                            ManagedDeviceCard(
                                device = device,
                                onStatus = { onExecuteCommand(device.id, CommandType.STATUS) },
                                onToggleShare = {
                                    onExecuteCommand(
                                        device.id,
                                        if (device.screenSharing) CommandType.STOP_SHARE else CommandType.START_SHARE
                                    )
                                },
                                onConnectionInfo = { onExecuteCommand(device.id, CommandType.CONNECTION_STATUS) },
                                onDisconnect = { devicePendingDisconnect = device },
                                onRemove = { onRemoveDevice(device) },
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showPairDialog) {
        PairDeviceDialog(
            defaultCode = localPairingCode,
            onDismiss = { showPairDialog = false },
            onConfirm = { name, model, code ->
                showPairDialog = false
                onPairController(name, model, code)
            },
        )
    }

    devicePendingDisconnect?.let { target ->
        AlertDialog(
            onDismissRequest = { devicePendingDisconnect = null },
            title = { Text("Disconnect ${target.deviceName}?") },
            text = {
                Text(
                    "This immediately revokes active remote sessions, stops screen sharing if active, and records a security event."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        devicePendingDisconnect = null
                        onDisconnectDevice(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson),
                ) {
                    Text("Disconnect", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { devicePendingDisconnect = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ManagedDeviceCard(
    device: ManagedDevice,
    onStatus: () -> Unit,
    onToggleShare: () -> Unit,
    onConnectionInfo: () -> Unit,
    onDisconnect: () -> Unit,
    onRemove: () -> Unit,
) {
    val online = device.connectionState == ConnectionState.ONLINE.name
    val paired = PairingStatus.fromRaw(device.pairingStatus)
    val accent = when {
        device.screenSharing -> StatusAmber
        online -> StatusEmerald
        else -> TextMuted
    }

    NeonGlassCard(
        borderColor = if (device.localDevice) NeonBlue.copy(alpha = 0.45f) else BorderHairline,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background((if (device.localDevice) NeonBlue else NeonPurple).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (device.localDevice) Icons.Rounded.Smartphone else Icons.Rounded.Computer,
                    contentDescription = null,
                    tint = if (device.localDevice) NeonBlue else NeonPurple,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.deviceName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${device.model} · ${device.androidVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            StatusPill(
                text = when {
                    device.screenSharing -> "SHARING"
                    paired == PairingStatus.DISCONNECTED -> "REVOKED"
                    online -> "ONLINE"
                    else -> "OFFLINE"
                },
                color = accent,
                pulsing = device.screenSharing,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceLevel2)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "FP: ${device.sessionFingerprint}",
                style = MaterialTheme.typography.labelSmall,
                color = NeonPurple,
            )
            Text(
                text = "${device.batteryPercent}% · ${device.networkType}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onStatus,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .weight(1f),
            ) {
                Text("Status", style = MaterialTheme.typography.labelLarge, color = NeonBlue)
            }
            if (device.localDevice) {
                OutlinedButton(
                    onClick = onToggleShare,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1f),
                ) {
                    Icon(
                        imageVector = if (device.screenSharing) Icons.Rounded.StopCircle else Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = if (device.screenSharing) StatusAmber else StatusEmerald,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (device.screenSharing) "Stop" else "Share",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (device.screenSharing) StatusAmber else StatusEmerald,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onConnectionInfo,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1f),
                ) {
                    Text("Verify", style = MaterialTheme.typography.labelLarge, color = NeonPurple)
                }
            }
            IconButton(
                onClick = onDisconnect,
                modifier = Modifier.testTag("disconnect_device_${device.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = "Disconnect device",
                    tint = StatusCrimson,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (!device.localDevice) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("remove_device_${device.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove paired device",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PairDeviceDialog(
    defaultCode: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, model: String, code: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var code by remember { mutableStateOf(defaultCode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair Authorized Controller") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Register a trusted laptop, tablet, or secondary phone that may send authorized commands.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device Name") },
                    placeholder = { Text("e.g. Work Laptop") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pair_device_name_input"),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Platform / Model (optional)") },
                    placeholder = { Text("e.g. Linux Desktop / Tablet") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text("6-Digit Pairing Code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pair_device_code_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, model, code) },
                enabled = name.isNotBlank() && code.length >= 6,
                modifier = Modifier.testTag("confirm_pair_device_button"),
            ) {
                Text("Pair Securely")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
