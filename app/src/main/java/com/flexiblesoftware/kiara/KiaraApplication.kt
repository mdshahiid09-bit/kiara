package com.flexiblesoftware.kiara

import android.app.Application
import com.flexiblesoftware.kiara.ai.chat.OpenAiCompatibleChatClient
import com.flexiblesoftware.kiara.automation.PhoneControlManager
import com.flexiblesoftware.kiara.data.db.KiaraDatabase
import com.flexiblesoftware.kiara.data.prefs.KiaraPreferences
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import com.flexiblesoftware.kiara.security.SafetyAuditEngine
import com.flexiblesoftware.kiara.security.SecureCredentialStore
import com.flexiblesoftware.kiara.tools.CommandExecutionEngine
import com.flexiblesoftware.kiara.triggers.EventTriggerEngine
import com.flexiblesoftware.kiara.update.GitHubUpdateManager
import com.flexiblesoftware.kiara.voice.AudioSessionManager
import com.flexiblesoftware.kiara.voice.GeminiLiveClient
import com.flexiblesoftware.kiara.voice.LiveVoiceController

class KiaraAppContainer(app: Application) {
    val prefs = KiaraPreferences(app)
    val secrets = SecureCredentialStore(app)
    val db = KiaraDatabase.getInstance(app)
    val chatClient = OpenAiCompatibleChatClient()
    val geminiLiveClient = GeminiLiveClient()
    val audioSessionManager = AudioSessionManager(app)
    val liveVoiceController = LiveVoiceController(app, geminiLiveClient, audioSessionManager)
    val phoneControl = PhoneControlManager(app)
    val commandEngine = CommandExecutionEngine(prefs, db, phoneControl)
    val eventTriggerEngine = EventTriggerEngine(app, db, prefs, commandEngine)
    val safetyAudit = SafetyAuditEngine(app)
    val updateManager = GitHubUpdateManager(app, db)
}

class KiaraApplication : Application() {
    lateinit var container: KiaraAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = KiaraAppContainer(this)
        container.eventTriggerEngine.startMonitoringIfEnabled()
        DiagnosticLogger.info("App", "KIARA v${BuildConfig.VERSION_NAME} initialized (package=${BuildConfig.APPLICATION_ID}).")
    }
}
