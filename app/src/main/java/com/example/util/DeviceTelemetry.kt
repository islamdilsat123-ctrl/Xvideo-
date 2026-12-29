package com.example.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.service.RemoteControlAccessibilityService

data class LiveTelemetry(
    val deviceName: String,
    val model: String,
    val androidVersion: String,
    val batteryPercent: Int,
    val batteryCharging: Boolean,
    val networkType: String,
    val notificationGranted: Boolean,
    val accessibilityGranted: Boolean,
    val batteryBypassGranted: Boolean,
)

object DeviceTelemetry {

    fun collect(context: Context): LiveTelemetry {
        val appContext = context.applicationContext
        val (batteryPercent, charging) = readBattery(appContext)
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercaseChar() }
        val modelName = Build.MODEL
        val fullModel = if (modelName.startsWith(manufacturer, ignoreCase = true)) {
            modelName
        } else {
            "$manufacturer $modelName"
        }.take(80)

        return LiveTelemetry(
            deviceName = fullModel.take(80),
            model = fullModel.take(80),
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})".take(40),
            batteryPercent = batteryPercent.coerceIn(0, 100),
            batteryCharging = charging,
            networkType = readNetworkType(appContext),
            notificationGranted = hasNotificationPermission(appContext),
            accessibilityGranted = isAccessibilityServiceEnabled(appContext),
            batteryBypassGranted = isIgnoringBatteryOptimizations(appContext),
        )
    }

    private fun readBattery(context: Context): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return percent to charging
    }

    private fun readNetworkType(context: Context): String {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return "Unknown"
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Tunnel"
            else -> "Connected"
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )
        val expectedClass = RemoteControlAccessibilityService::class.java.name
        val pkg = context.packageName
        return enabledServices.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
            serviceInfo.packageName == pkg && serviceInfo.name == expectedClass
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }
}
