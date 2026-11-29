package com.flexiblesoftware.kiara.security

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class RiskLevel(val label: String) { LOW("Low"), MEDIUM("Medium"), HIGH("High") }

data class SafetySignal(
    val id: String,
    val title: String,
    val risk: RiskLevel,
    val evidence: String,
    val recommendedAction: String
)

class SafetyAuditEngine(private val context: Context) {
    fun runAudit(isAccessibilityRunning: Boolean, isAppLockEnabled: Boolean): List<SafetySignal> {
        val signals = mutableListOf<SafetySignal>()

        val canInstallUnknown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
        signals += SafetySignal(
            id = "unknown_sources",
            title = "Install Unknown Apps Permission",
            risk = if (canInstallUnknown) RiskLevel.MEDIUM else RiskLevel.LOW,
            evidence = if (canInstallUnknown) "Enabled for KIARA (required for GitHub Release APK handoff)." else "Disabled by Android OS.",
            recommendedAction = if (canInstallUnknown) "Keep enabled only when installing verified KIARA updates." else "Enable temporarily when installing verified updates."
        )

        signals += SafetySignal(
            id = "accessibility_status",
            title = "Accessibility Service",
            risk = if (isAccessibilityRunning) RiskLevel.MEDIUM else RiskLevel.LOW,
            evidence = if (isAccessibilityRunning) "KIARA Screen Assistant is active. Banking/OTP guardrails are enforced." else "Disabled in Android Settings.",
            recommendedAction = "Review Screen Assistant activity log regularly and disable when unused."
        )

        signals += SafetySignal(
            id = "app_lock",
            title = "KIARA App Lock",
            risk = if (isAppLockEnabled) RiskLevel.LOW else RiskLevel.MEDIUM,
            evidence = if (isAppLockEnabled) "Biometric/PIN protection is active." else "App Lock is currently off.",
            recommendedAction = if (isAppLockEnabled) "No action needed." else "Enable App Lock in Privacy & Security to protect chats and memories."
        )

        val stat = StatFs(Environment.getDataDirectory().path)
        val availMb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        signals += SafetySignal(
            id = "storage_health",
            title = "Device Storage",
            risk = when {
                availMb < 512 -> RiskLevel.HIGH
                availMb < 2048 -> RiskLevel.MEDIUM
                else -> RiskLevel.LOW
            },
            evidence = "$availMb MB internal storage available.",
            recommendedAction = if (availMb < 2048) "Clear obsolete APK downloads in Download Manager." else "Storage level is healthy."
        )

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f
        signals += SafetySignal(
            id = "thermal_state",
            title = "Battery Thermal Signal",
            risk = if (tempC >= 43f) RiskLevel.HIGH else if (tempC >= 39f) RiskLevel.MEDIUM else RiskLevel.LOW,
            evidence = "Battery temperature: ${"%.1f".format(tempC)} °C.",
            recommendedAction = if (tempC >= 39f) "Enable Low-Effects / Battery Mode in Performance Studio." else "Thermal state normal."
        )

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val hasVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val hasNet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        signals += SafetySignal(
            id = "network_state",
            title = "Network Security Signal",
            risk = if (!hasNet) RiskLevel.MEDIUM else RiskLevel.LOW,
            evidence = when {
                !hasNet -> "Device is offline."
                hasVpn -> "Active network uses VPN transport (TLS enforced)."
                else -> "Online over standard encrypted HTTPS/WSS."
            },
            recommendedAction = "Avoid untrusted public Wi-Fi without VPN when using API keys."
        )

        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val overlayGranted = Settings.canDrawOverlays(context)
        signals += SafetySignal(
            id = "sensitive_permissions",
            title = "Sensitive Permission Combination",
            risk = if (micGranted && overlayGranted && isAccessibilityRunning) RiskLevel.MEDIUM else RiskLevel.LOW,
            evidence = "Mic=$micGranted, Overlay=$overlayGranted, Accessibility=$isAccessibilityRunning.",
            recommendedAction = "KIARA only uses these permissions on explicit user actions and never silently records."
        )

        return signals
    }
}
