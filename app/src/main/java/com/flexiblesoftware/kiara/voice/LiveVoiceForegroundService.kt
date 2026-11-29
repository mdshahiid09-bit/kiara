package com.flexiblesoftware.kiara.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.flexiblesoftware.kiara.KiaraApplication
import com.flexiblesoftware.kiara.MainActivity
import com.flexiblesoftware.kiara.R

class LiveVoiceForegroundService : Service() {
    companion object {
        const val CHANNEL_ID = "kiara_live_call_channel"
        const val NOTIF_ID = 4001
        const val ACTION_TOGGLE_MUTE = "com.flexiblesoftware.kiara.ACTION_TOGGLE_MUTE"
        const val ACTION_TOGGLE_SPEAKER = "com.flexiblesoftware.kiara.ACTION_TOGGLE_SPEAKER"
        const val ACTION_END_CALL = "com.flexiblesoftware.kiara.ACTION_END_CALL"

        fun refreshNotification(context: Context, state: LiveCallUiState) {
            if (!state.isInCall) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannel(nm)
            nm.notify(NOTIF_ID, buildNotification(context, state))
        }

        private fun ensureChannel(nm: NotificationManager) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "KIARA Live Voice Call",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Ongoing notification for active KIARA Gemini Live voice sessions."
                }
                nm.createNotificationChannel(ch)
            }
        }

        private fun buildNotification(context: Context, state: LiveCallUiState): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("open_route", "live_voice")
            }
            val openPi = PendingIntent.getActivity(context, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

            val mutePi = PendingIntent.getService(
                context, 1,
                Intent(context, LiveVoiceForegroundService::class.java).setAction(ACTION_TOGGLE_MUTE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val speakerPi = PendingIntent.getService(
                context, 2,
                Intent(context, LiveVoiceForegroundService::class.java).setAction(ACTION_TOGGLE_SPEAKER),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val endPi = PendingIntent.getService(
                context, 3,
                Intent(context, LiveVoiceForegroundService::class.java).setAction(ACTION_END_CALL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val mins = state.durationSeconds / 60
            val secs = state.durationSeconds % 60
            val timeStr = "%02d:%02d".format(mins, secs)
            val micLabel = if (state.audio.isMuted) "Muted" else if (state.audio.isActuallyCapturing) "Mic Active" else "Mic Idle"

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_kiara_notification)
                .setContentTitle("KIARA Live Voice • $timeStr")
                .setContentText("${state.connectionState.label} • $micLabel • ${state.audio.activeOutputDevice}")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setContentIntent(openPi)
                .addAction(0, if (state.audio.isMuted) "Unmute" else "Mute", mutePi)
                .addAction(0, if (state.audio.isSpeakerphoneOn) "Earpiece" else "Speaker", speakerPi)
                .addAction(0, "End Call", endPi)
                .build()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = (application as? KiaraApplication)?.container?.liveVoiceController
        when (intent?.action) {
            ACTION_TOGGLE_MUTE -> controller?.toggleMute()
            ACTION_TOGGLE_SPEAKER -> controller?.toggleSpeaker()
            ACTION_END_CALL -> {
                controller?.endCall()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)
        val notif = buildNotification(this, controller?.state?.value ?: LiveCallUiState(isInCall = true))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        return START_STICKY
    }
}
