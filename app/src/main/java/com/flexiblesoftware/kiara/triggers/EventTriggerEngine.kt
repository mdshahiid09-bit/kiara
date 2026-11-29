package com.flexiblesoftware.kiara.triggers

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.flexiblesoftware.kiara.KiaraApplication
import com.flexiblesoftware.kiara.R
import com.flexiblesoftware.kiara.data.db.AuditLogEntity
import com.flexiblesoftware.kiara.data.db.EventTriggerEntity
import com.flexiblesoftware.kiara.data.db.KiaraDatabase
import com.flexiblesoftware.kiara.data.prefs.KiaraPreferences
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import com.flexiblesoftware.kiara.tools.CommandExecutionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Calendar

enum class TriggerType(val key: String, val label: String, val defaultCondition: String, val conditionHint: String) {
    CHARGER_CONNECTED("CHARGER_CONNECTED", "Charger Connected", "", "Fires when power cable is plugged in"),
    CHARGER_DISCONNECTED("CHARGER_DISCONNECTED", "Charger Disconnected", "", "Fires when power cable is unplugged"),
    BATTERY_LOW("BATTERY_LOW", "Battery Low Threshold", "20", "Battery % threshold (e.g. 20)"),
    BATTERY_FULL("BATTERY_FULL", "Battery Target Reached", "90", "Battery % threshold (e.g. 90)"),
    WIFI_CONNECTED("WIFI_CONNECTED", "Wi-Fi Connected", "", "Fires when Wi-Fi network connects"),
    WIFI_DISCONNECTED("WIFI_DISCONNECTED", "Wi-Fi Disconnected", "", "Fires when Wi-Fi disconnects"),
    BT_CONNECTED("BT_CONNECTED", "Bluetooth Device Connected", "", "Fires when a Bluetooth device connects"),
    BT_DISCONNECTED("BT_DISCONNECTED", "Bluetooth Device Disconnected", "", "Fires when a Bluetooth device disconnects"),
    SCREEN_UNLOCK("SCREEN_UNLOCK", "Phone Unlocked", "", "Fires when screen is unlocked (USER_PRESENT)"),
    TIME_DAILY("TIME_DAILY", "Daily Time Schedule", "08:00", "24h time HH:MM (e.g. 08:00)"),
    APP_OPENED("APP_OPENED", "Specific App Opened", "com.whatsapp", "Package name (requires Accessibility)")
}

class EventTriggerEngine(
    private val context: Context,
    private val db: KiaraDatabase,
    private val prefs: KiaraPreferences,
    private val commandEngine: CommandExecutionEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private var runtimeRegistered = false
    private var lastBatteryNotifiedLow = false
    private var lastBatteryNotifiedFull = false

    private val dynamicReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_USER_PRESENT -> handleEvent(TriggerType.SCREEN_UNLOCK.key)
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = (level * 100) / scale
                    handleBatteryLevel(pct)
                }
            }
        }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handleEvent(TriggerType.WIFI_CONNECTED.key)
        }
        override fun onLost(network: Network) {
            handleEvent(TriggerType.WIFI_DISCONNECTED.key)
        }
    }

    fun startMonitoringIfEnabled() {
        scope.launch {
            seedDefaultTriggersIfEmpty()
            val enabled = prefs.settings.first().eventTriggersMasterEnabled
            if (enabled) registerListeners() else unregisterListeners()
        }
    }

    suspend fun setMasterEnabled(enabled: Boolean) {
        prefs.update { it.copy(eventTriggersMasterEnabled = enabled) }
        if (enabled) registerListeners() else unregisterListeners()
    }

    private suspend fun seedDefaultTriggersIfEmpty() {
        if (db.automationDao().getAllTriggersOnce().isNotEmpty()) return
        val defaults = listOf(
            EventTriggerEntity(
                name = "Low Battery Power Save",
                triggerType = TriggerType.BATTERY_LOW.key,
                conditionValue = "20",
                actionToolName = "set_low_effects",
                actionParamsJson = "{\"enable\":\"true\"}",
                enabled = true
            ),
            EventTriggerEntity(
                name = "Charger Connected Status Alert",
                triggerType = TriggerType.CHARGER_CONNECTED.key,
                conditionValue = "",
                actionToolName = "device_status",
                actionParamsJson = "{}",
                enabled = true
            ),
            EventTriggerEntity(
                name = "Morning 08:00 Status Briefing",
                triggerType = TriggerType.TIME_DAILY.key,
                conditionValue = "08:00",
                actionToolName = "device_status",
                actionParamsJson = "{}",
                enabled = false
            ),
            EventTriggerEntity(
                name = "Wi-Fi Connected Check",
                triggerType = TriggerType.WIFI_CONNECTED.key,
                conditionValue = "",
                actionToolName = "device_status",
                actionParamsJson = "{}",
                enabled = false
            ),
            EventTriggerEntity(
                name = "Bluetooth Audio Volume Preset",
                triggerType = TriggerType.BT_CONNECTED.key,
                conditionValue = "",
                actionToolName = "set_media_volume",
                actionParamsJson = "{\"percent\":\"70\"}",
                enabled = false
            )
        )
        defaults.forEach { db.automationDao().upsertTrigger(it) }
    }

    private fun registerListeners() {
        if (runtimeRegistered) return
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(dynamicReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(dynamicReceiver, filter)
            }
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            cm.registerNetworkCallback(req, wifiCallback)
            runtimeRegistered = true
            scheduleAllTimeTriggers()
            DiagnosticLogger.info("EventTriggers", "Real Android event trigger listeners registered.")
        }.onFailure {
            DiagnosticLogger.error("EventTriggers", "Failed registering listeners: ${it.message}")
        }
    }

    private fun unregisterListeners() {
        if (!runtimeRegistered) return
        runCatching { context.unregisterReceiver(dynamicReceiver) }
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(wifiCallback)
        }
        runtimeRegistered = false
        DiagnosticLogger.info("EventTriggers", "Event trigger listeners unregistered.")
    }

    fun scheduleAllTimeTriggers() {
        scope.launch {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val triggers = db.automationDao().getEnabledTriggers().filter { it.triggerType == TriggerType.TIME_DAILY.key }
            for (t in triggers) {
                val parts = t.conditionValue.split(":")
                val hour = parts.getOrNull(0)?.toIntOrNull() ?: 8
                val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                    set(Calendar.MINUTE, min.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    5000 + t.id.toInt(),
                    Intent(context, EventTriggerReceiver::class.java).apply {
                        action = "com.flexiblesoftware.kiara.ACTION_TIME_TRIGGER"
                        putExtra("trigger_id", t.id)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
            }
        }
    }

    fun onAppOpened(packageName: String) {
        if (packageName == context.packageName) return
        handleEvent(TriggerType.APP_OPENED.key, eventValue = packageName)
    }

    private fun handleBatteryLevel(percent: Int) {
        scope.launch {
            if (!prefs.settings.first().eventTriggersMasterEnabled) return@launch
            val triggers = db.automationDao().getEnabledTriggers()
            for (t in triggers) {
                val thresh = t.conditionValue.toIntOrNull() ?: continue
                if (t.triggerType == TriggerType.BATTERY_LOW.key) {
                    if (percent <= thresh && !lastBatteryNotifiedLow) {
                        lastBatteryNotifiedLow = true
                        fireTrigger(t, "Battery reached $percent%")
                    } else if (percent > thresh + 5) {
                        lastBatteryNotifiedLow = false
                    }
                } else if (t.triggerType == TriggerType.BATTERY_FULL.key) {
                    if (percent >= thresh && !lastBatteryNotifiedFull) {
                        lastBatteryNotifiedFull = true
                        fireTrigger(t, "Battery reached $percent%")
                    } else if (percent < thresh - 5) {
                        lastBatteryNotifiedFull = false
                    }
                }
            }
        }
    }

    fun handleEvent(triggerTypeKey: String, eventValue: String = "", specificTriggerId: Long? = null) {
        scope.launch {
            if (!prefs.settings.first().eventTriggersMasterEnabled) return@launch
            val triggers = db.automationDao().getEnabledTriggers().filter {
                it.triggerType == triggerTypeKey && (specificTriggerId == null || it.id == specificTriggerId)
            }
            for (t in triggers) {
                if (triggerTypeKey == TriggerType.APP_OPENED.key &&
                    t.conditionValue.isNotBlank() &&
                    !eventValue.contains(t.conditionValue, ignoreCase = true)
                ) {
                    continue
                }
                fireTrigger(t, eventValue.ifBlank { triggerTypeKey })
            }
        }
    }

    suspend fun testFireTrigger(trigger: EventTriggerEntity): String {
        return fireTrigger(trigger, "Manual Test Fire")
    }

    private suspend fun fireTrigger(trigger: EventTriggerEntity, reason: String): String {
        val params = runCatching {
            json.parseToJsonElement(trigger.actionParamsJson).jsonObject.mapValues { it.value.jsonPrimitive.content }
        }.getOrDefault(emptyMap())

        val result = commandEngine.executeTool(trigger.actionToolName, params, source = "TRIGGER", confirmed = true)
        db.automationDao().upsertTrigger(
            trigger.copy(lastFiredAt = System.currentTimeMillis(), fireCount = trigger.fireCount + 1)
        )
        db.automationDao().insertAuditLog(
            AuditLogEntity(
                source = "TRIGGER",
                action = "${trigger.name} ($reason)",
                status = if (result.success) "SUCCESS" else "FAILED",
                details = result.verifiedOutput
            )
        )
        postTriggerNotification(trigger.name, result.verifiedOutput)
        return result.verifiedOutput
    }

    private fun postTriggerNotification(title: String, body: String) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val chId = "kiara_triggers_channel"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(NotificationChannel(chId, "KIARA Event Triggers", NotificationManager.IMPORTANCE_DEFAULT))
            }
            val notif = NotificationCompat.Builder(context, chId)
                .setSmallIcon(R.drawable.ic_kiara_notification)
                .setContentTitle("Trigger: $title")
                .setContentText(body)
                .setAutoCancel(true)
                .build()
            nm.notify((System.currentTimeMillis() % 10000).toInt() + 6000, notif)
        }
    }
}

class EventTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val engine = (context.applicationContext as? KiaraApplication)?.container?.eventTriggerEngine ?: return
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> engine.startMonitoringIfEnabled()
            Intent.ACTION_POWER_CONNECTED -> engine.handleEvent(TriggerType.CHARGER_CONNECTED.key)
            Intent.ACTION_POWER_DISCONNECTED -> engine.handleEvent(TriggerType.CHARGER_DISCONNECTED.key)
            Intent.ACTION_BATTERY_LOW -> engine.handleEvent(TriggerType.BATTERY_LOW.key)
            "android.bluetooth.device.action.ACL_CONNECTED" -> engine.handleEvent(TriggerType.BT_CONNECTED.key)
            "android.bluetooth.device.action.ACL_DISCONNECTED" -> engine.handleEvent(TriggerType.BT_DISCONNECTED.key)
            "com.flexiblesoftware.kiara.ACTION_TIME_TRIGGER" -> {
                val id = intent.getLongExtra("trigger_id", -1L).takeIf { it > 0 }
                engine.handleEvent(TriggerType.TIME_DAILY.key, specificTriggerId = id)
            }
        }
    }
}
