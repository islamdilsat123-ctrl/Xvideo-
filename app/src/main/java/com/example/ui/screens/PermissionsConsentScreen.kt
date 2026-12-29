package com.example.ui.screens

import android.accessibilityservice.AccessibilityService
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.service.RemoteAccessibilityState
import com.example.service.ScreenShareStatus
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
import com.example.ui.theme.TextSecondary
import com.example.util.LiveTelemetry

@Composable
fun PermissionsConsentScreen(
    telemetry: LiveTelemetry,
    screenShareStatus: ScreenShareStatus,
    accessibilityState: RemoteAccessibilityState,
    onRequestScreenCapture: () -> Unit,
    onStopScreenCapture: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onToggleRemoteConsent: (Boolean) -> Unit,
    onTestNavigationAction: (Int, String) -> Unit,
) {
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
                    text = "Permissions & Consent",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Official Android OS permissions · zero bypasses",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            // Explicit Owner Consent Card
            item {
                NeonGlassCard(
                    borderColor = if (accessibilityState.ownerConsentEnabled) StatusAmber.copy(alpha = 0.5f)
                    else NeonBlue.copy(alpha = 0.35f),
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
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = NeonBlue,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Device Owner Consent",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Explicit authorization gate",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        StatusPill(
                            text = if (accessibilityState.ownerConsentEnabled) "AUTHORIZED" else "LOCKED",
                            color = if (accessibilityState.ownerConsentEnabled) StatusAmber else StatusEmerald,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Remote screen control stays strictly locked until you (1) enable XVIDEO Remote Control in Android Accessibility Settings and (2) toggle authorization below. Window content and passwords are never read.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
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
                                text = "Allow Remote Screen Control",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (telemetry.accessibilityGranted) "Accessibility service connected"
                                else "Requires OS Accessibility permission first",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (telemetry.accessibilityGranted) StatusEmerald else StatusAmber,
                            )
                        }
                        Switch(
                            checked = accessibilityState.ownerConsentEnabled,
                            onCheckedChange = onToggleRemoteConsent,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF00141A),
                                checkedTrackColor = NeonBlue,
                            ),
                            modifier = Modifier.testTag("remote_control_consent_switch"),
                        )
                    }

                    if (accessibilityState.ownerConsentEnabled && telemetry.accessibilityGranted) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Test Authorized Global Actions",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonPurple,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onTestNavigationAction(
                                        AccessibilityService.GLOBAL_ACTION_BACK,
                                        "BACK"
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text("Back", color = NeonBlue)
                            }
                            OutlinedButton(
                                onClick = {
                                    onTestNavigationAction(
                                        AccessibilityService.GLOBAL_ACTION_HOME,
                                        "HOME"
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text("Home", color = NeonBlue)
                            }
                            OutlinedButton(
                                onClick = {
                                    onTestNavigationAction(
                                        AccessibilityService.GLOBAL_ACTION_RECENTS,
                                        "RECENTS"
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text("Recents", color = NeonPurple)
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Official Android Permissions",
                    subtitle = "Grant only what your workflow genuinely requires",
                )
            }

            // 1. Screen Capture (MediaProjection)
            item {
                PermissionCard(
                    icon = Icons.Rounded.Cast,
                    title = "Screen Capture (MediaProjection)",
                    description = "Required to share your screen. Displays a persistent notification with an instant Stop button whenever active.",
                    statusText = if (screenShareStatus.active) "ACTIVE" else "ON DEMAND",
                    statusColor = if (screenShareStatus.active) StatusAmber else NeonBlue,
                    buttonLabel = if (screenShareStatus.active) "Stop Sharing" else "Request Capture",
                    buttonAccent = if (screenShareStatus.active) StatusCrimson else NeonBlue,
                    tag = "permission_screen_capture_button",
                    onClick = {
                        if (screenShareStatus.active) onStopScreenCapture()
                        else onRequestScreenCapture()
                    },
                )
            }

            // 2. Accessibility Service
            item {
                PermissionCard(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Remote Control (Accessibility)",
                    description = "Optional. Needed only for authorized gestures and navigation commands. canRetrieveWindowContent is permanently disabled.",
                    statusText = if (telemetry.accessibilityGranted) "ENABLED" else "OFF",
                    statusColor = if (telemetry.accessibilityGranted) StatusEmerald else StatusAmber,
                    buttonLabel = if (telemetry.accessibilityGranted) "Manage in Settings" else "Open Settings",
                    buttonAccent = NeonPurple,
                    tag = "permission_accessibility_button",
                    onClick = onOpenAccessibilitySettings,
                )
            }

            // 3. Notifications
            item {
                PermissionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Remote Access Notifications",
                    description = "Ensures you always see an unmistakable alert when screen sharing, pairing, or bot commands run.",
                    statusText = if (telemetry.notificationGranted) "GRANTED" else "REQUIRED",
                    statusColor = if (telemetry.notificationGranted) StatusEmerald else StatusCrimson,
                    buttonLabel = if (telemetry.notificationGranted) "Permission Granted" else "Allow Notifications",
                    buttonAccent = StatusEmerald,
                    buttonEnabled = !telemetry.notificationGranted,
                    tag = "permission_notifications_button",
                    onClick = onRequestNotifications,
                )
            }

            // 4. Background Operation (Battery Exemption)
            item {
                PermissionCard(
                    icon = Icons.Rounded.BatterySaver,
                    title = "Background Operation",
                    description = "Allows your authorized Telegram bot listener to respond reliably without aggressive OS standby kills.",
                    statusText = if (telemetry.batteryBypassGranted) "UNRESTRICTED" else "OPTIMIZED",
                    statusColor = if (telemetry.batteryBypassGranted) StatusEmerald else NeonBlue,
                    buttonLabel = if (telemetry.batteryBypassGranted) "Unrestricted" else "Allow Background",
                    buttonAccent = NeonBlue,
                    buttonEnabled = !telemetry.batteryBypassGranted,
                    tag = "permission_battery_button",
                    onClick = onRequestBatteryOptimization,
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    statusText: String,
    statusColor: Color,
    buttonLabel: String,
    buttonAccent: Color,
    tag: String,
    buttonEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    NeonGlassCard(borderColor = BorderHairline) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(buttonAccent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = buttonAccent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusPill(text = statusText, color = statusColor)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onClick,
            enabled = buttonEnabled,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonAccent,
                contentColor = if (buttonAccent == StatusCrimson) Color.White else Color(0xFF00141A),
                disabledContainerColor = SurfaceLevel2,
                disabledContentColor = TextSecondary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(tag),
        ) {
            Text(
                text = buttonLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}
