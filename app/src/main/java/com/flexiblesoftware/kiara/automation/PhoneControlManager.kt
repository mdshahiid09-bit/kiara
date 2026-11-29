package com.flexiblesoftware.kiara.automation

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import com.flexiblesoftware.kiara.security.DiagnosticLogger

data class ControlOutcome(
    val success: Boolean,
    val verifiedState: String,
    val message: String,
    val openedSettingsPanel: Boolean = false
)

class PhoneControlManager(private val context: Context) {
    private var flashlightOn = false

    fun toggleFlashlight(enable: Boolean): ControlOutcome {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull() ?: return ControlOutcome(false, "Unavailable", "No camera flash hardware detected.")
            cm.setTorchMode(cameraId, enable)
            flashlightOn = enable
            ControlOutcome(true, if (enable) "ON" else "OFF", "Flashlight turned ${if (enable) "ON" else "OFF"}.")
        }.getOrElse {
            ControlOutcome(false, "Error", "Flashlight control unavailable: ${it.message}")
        }
    }

    fun setBrightnessPercent(percent: Int): ControlOutcome {
        val clamped = percent.coerceIn(5, 100)
        if (!Settings.System.canWrite(context)) {
            openSettingsAction(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
            return ControlOutcome(false, "Permission Required", "Modify System Settings permission is required for brightness. Opened Settings.", true)
        }
        return runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            val value = (clamped * 255) / 100
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            val actual = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            val actualPct = (actual * 100) / 255
            ControlOutcome(true, "$actualPct%", "Verified screen brightness set to $actualPct%.")
        }.getOrElse {
            ControlOutcome(false, "Error", "Could not update brightness: ${it.message}")
        }
    }

    fun setMediaVolumePercent(percent: Int): ControlOutcome {
        val clamped = percent.coerceIn(0, 100)
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = (clamped * max) / 100
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            val verified = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val verifiedPct = if (max > 0) (verified * 100) / max else 0
            ControlOutcome(true, "$verifiedPct%", "Verified media volume set to $verifiedPct%.")
        }.getOrElse {
            ControlOutcome(false, "Error", "Media volume change failed: ${it.message}")
        }
    }

    fun setRingtoneVolumePercent(percent: Int): ControlOutcome {
        val clamped = percent.coerceIn(0, 100)
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_RING)
            val target = (clamped * max) / 100
            am.setStreamVolume(AudioManager.STREAM_RING, target, AudioManager.FLAG_SHOW_UI)
            val verified = am.getStreamVolume(AudioManager.STREAM_RING)
            ControlOutcome(true, "$verified/$max", "Ringtone volume updated.")
        }.getOrElse {
            ControlOutcome(false, "Restricted", "Ringtone volume may be blocked by Do Not Disturb: ${it.message}")
        }
    }

    fun setAutoRotate(enable: Boolean): ControlOutcome {
        if (!Settings.System.canWrite(context)) {
            openSettingsAction(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
            return ControlOutcome(false, "Permission Required", "Modify System Settings permission required. Opened Settings.", true)
        }
        return runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (enable) 1 else 0)
            ControlOutcome(true, if (enable) "ON" else "OFF", "Auto-rotate set to ${if (enable) "ON" else "OFF"}.")
        }.getOrElse {
            ControlOutcome(false, "Error", "Failed to update auto-rotate: ${it.message}")
        }
    }

    fun openSystemPanel(panelKey: String): ControlOutcome {
        val (action, explanation) = when (panelKey.lowercase()) {
            "wifi" -> (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS) to "Android restricts silent Wi-Fi toggling by third-party apps. Opened Wi-Fi / Internet panel."
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS to "Opened Android Bluetooth settings."
            "mobile_data" -> Settings.ACTION_DATA_ROAMING_SETTINGS to "Android restricts third-party mobile data toggles. Opened Mobile Data settings."
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS to "Android blocks third-party Airplane Mode toggles. Opened Airplane Mode settings."
            "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS to "Opened Wireless & Hotspot settings."
            "vpn" -> Settings.ACTION_VPN_SETTINGS to "Opened VPN settings."
            "battery_saver" -> Settings.ACTION_BATTERY_SAVER_SETTINGS to "Opened Battery Saver settings."
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Opened Location settings."
            "sound" -> Settings.ACTION_SOUND_SETTINGS to "Opened Sound settings."
            "notifications" -> Settings.ACTION_APP_NOTIFICATION_SETTINGS to "Opened Notification settings."
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS to "Opened Android Accessibility settings."
            else -> Settings.ACTION_SETTINGS to "Opened Android Settings."
        }
        return if (openSettingsAction(action)) {
            ControlOutcome(true, "Settings Opened", explanation, openedSettingsPanel = true)
        } else {
            ControlOutcome(false, "Unavailable", "Could not launch settings action: $action")
        }
    }

    fun openAppByName(query: String): ControlOutcome {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcherIntent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().contains(query, ignoreCase = true) ||
                it.activityInfo.packageName.contains(query, ignoreCase = true)
        } ?: return ControlOutcome(false, "Not Installed", "No installed app matched '$query'.")

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return ControlOutcome(false, "Not Launchable", "App '${match.loadLabel(pm)}' has no launch intent.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return ControlOutcome(true, match.activityInfo.packageName, "Opened ${match.loadLabel(pm)}.")
    }

    fun openPlayStoreSearch(appName: String): ControlOutcome {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(appName)}&c=apps"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(marketIntent)
            ControlOutcome(true, "Play Store Opened", "Opened Google Play Store search for '$appName'. Tap Install to confirm (Android requires manual install confirmation).")
        }.getOrElse {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${Uri.encode(appName)}&c=apps"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(webIntent)
            ControlOutcome(true, "Web Play Store Opened", "Opened Play Store in browser for '$appName'.")
        }
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return runCatching { context.packageManager.getPackageInfo(packageName, 0); true }.getOrDefault(false)
    }

    fun setAlarm(hour: Int, minute: Int, label: String): ControlOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "KIARA Alarm" })
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ControlOutcome(true, "%02d:%02d".format(hour, minute), "Alarm intent launched for %02d:%02d.".format(hour, minute))
        }.getOrElse {
            ControlOutcome(false, "Unavailable", "No alarm app available: ${it.message}")
        }
    }

    fun getBatteryAndStorageSummary(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        return "Battery: $pct% | Free Storage: ${"%.1f".format(freeGb)} GB | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }

    private fun openSettingsAction(action: String, data: Uri? = null): Boolean {
        return runCatching {
            val i = Intent(action).apply {
                if (data != null) this.data = data
                if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
            DiagnosticLogger.info("PhoneControl", "Launched system panel: $action")
            true
        }.getOrDefault(false)
    }
}
