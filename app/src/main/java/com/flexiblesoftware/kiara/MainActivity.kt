package com.flexiblesoftware.kiara

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.ScreenSearchDesktop
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.ui.screens.ChatScreen
import com.flexiblesoftware.kiara.ui.screens.CustomizationStudiosScreen
import com.flexiblesoftware.kiara.ui.screens.EventTriggersScreen
import com.flexiblesoftware.kiara.ui.screens.FavouriteContactsScreen
import com.flexiblesoftware.kiara.ui.screens.ForcedUpdateGateScreen
import com.flexiblesoftware.kiara.ui.screens.HomeScreen
import com.flexiblesoftware.kiara.ui.screens.LiveVoiceScreen
import com.flexiblesoftware.kiara.ui.screens.OnboardingScreen
import com.flexiblesoftware.kiara.ui.screens.PersonaStudioScreen
import com.flexiblesoftware.kiara.ui.screens.ProfileAndMemoryScreen
import com.flexiblesoftware.kiara.ui.screens.ScreenAssistantScreen
import com.flexiblesoftware.kiara.ui.screens.SettingsScreen
import com.flexiblesoftware.kiara.ui.screens.TasksAndNotesScreen
import com.flexiblesoftware.kiara.ui.screens.UniversalSearchScreen
import com.flexiblesoftware.kiara.ui.screens.WorkflowStudioScreen
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import com.flexiblesoftware.kiara.ui.theme.KiaraTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as KiaraApplication).container
        val startRoute = intent?.getStringExtra("open_route") ?: "home"

        setContent {
            val settings by container.prefs.settings.collectAsState(initial = KiaraSettingsState())
            val updateState by container.updateManager.state.collectAsState()
            var unlocked by remember { mutableStateOf(false) }

            LaunchedEffect(settings.autoCheckUpdates, settings.githubOwner, settings.githubRepo) {
                if (settings.autoCheckUpdates && settings.onboardingCompleted) {
                    container.updateManager.checkForUpdates(settings.githubOwner, settings.githubRepo)
                }
            }

            KiaraTheme(config = settings.toThemeConfig()) {
                val mustLock = settings.appLockEnabled && container.secrets.hasAppLockPin() && !unlocked
                val pendingMandatoryUpdate = updateState.availableUpdate?.metadata?.mandatory == true

                when {
                    mustLock -> AppLockPinGate(container = container, onUnlocked = { unlocked = true })
                    !settings.onboardingCompleted -> OnboardingScreen(container = container, onFinished = {})
                    pendingMandatoryUpdate -> ForcedUpdateGateScreen(container = container, onExitApp = { finish() })
                    else -> KiaraAppShell(container = container, settings = settings, initialRoute = startRoute)
                }
            }
        }
    }
}

@Composable
private fun AppLockPinGate(container: KiaraAppContainer, onUnlocked: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("KIARA App Lock", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it },
                label = { Text("Enter PIN") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            error?.let { Text(it, color = KiaraPalette.Error, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (container.secrets.verifyAppLockPin(pin)) onUnlocked()
                    else error = "Incorrect PIN."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Unlock KIARA") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KiaraAppShell(container: KiaraAppContainer, settings: KiaraSettingsState, initialRoute: String) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "home"

    fun navigateTo(route: String) {
        scope.launch { drawerState.close() }
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    val drawerItems = listOf(
        Triple("home", "Home", Icons.Default.Home),
        Triple("chat", "AI Chat", Icons.Default.Chat),
        Triple("live_voice", "Live Voice Call (Gemini)", Icons.Default.Call),
        Triple("event_triggers", "Event Triggers (100% Real)", Icons.Default.Bolt),
        Triple("screen_assistant", "Screen Analysis & Touch", Icons.Default.ScreenSearchDesktop),
        Triple("persona_studio", "Persona Studio (100)", Icons.Default.AutoAwesome),
        Triple("tasks", "Tasks & Notes", Icons.Default.Checklist),
        Triple("profile_memory", "Profile & Memory Centre", Icons.Default.Person),
        Triple("contacts", "Favourite Contacts", Icons.Default.Contacts),
        Triple("workflows", "Workflow Studio", Icons.Default.Route),
        Triple("customization_studio", "12 Customization Studios", Icons.Default.Palette),
        Triple("universal_search", "Universal Search", Icons.Default.Search),
        Triple("settings", "Settings & Updates", Icons.Default.Settings)
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    Text(settings.assistantName, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(12.dp))
                    drawerItems.forEach { (route, label, icon) ->
                        NavigationDrawerItem(
                            label = { Text(label) },
                            selected = currentRoute == route,
                            onClick = { navigateTo(route) },
                            icon = { Icon(icon, contentDescription = null) }
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(settings.assistantName) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Open Menu")
                        }
                    },
                    actions = {
                        IconButton(onClick = { navigateTo("universal_search") }) {
                            Icon(Icons.Default.Search, contentDescription = "Universal Search")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(selected = currentRoute == "home", onClick = { navigateTo("home") }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                    NavigationBarItem(selected = currentRoute == "chat", onClick = { navigateTo("chat") }, icon = { Icon(Icons.Default.Chat, null) }, label = { Text("Chat") })
                    NavigationBarItem(selected = currentRoute == "live_voice", onClick = { navigateTo("live_voice") }, icon = { Icon(Icons.Default.Call, null) }, label = { Text("Live") })
                    NavigationBarItem(selected = currentRoute == "tasks", onClick = { navigateTo("tasks") }, icon = { Icon(Icons.Default.Checklist, null) }, label = { Text("Tasks") })
                    NavigationBarItem(selected = currentRoute == "settings", onClick = { navigateTo("settings") }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Settings") })
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = initialRoute,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable("home") { HomeScreen(container, settings, onNavigate = ::navigateTo) }
                composable("chat") { ChatScreen(container, settings) }
                composable("live_voice") { LiveVoiceScreen(container, settings, onMinimizeToHome = { navigateTo("home") }, onOpenLiveSettings = { navigateTo("settings") }) }
                composable("tasks") { TasksAndNotesScreen(container) }
                composable("event_triggers") { EventTriggersScreen(container, settings) }
                composable("screen_assistant") { ScreenAssistantScreen(container, settings) }
                composable("persona_studio") { PersonaStudioScreen(container, settings) }
                composable("profile_memory") { ProfileAndMemoryScreen(container, settings) }
                composable("contacts") { FavouriteContactsScreen(container) }
                composable("workflows") { WorkflowStudioScreen(container) }
                composable("customization_studio") { CustomizationStudiosScreen(container, settings) }
                composable("universal_search") { UniversalSearchScreen(container) }
                composable("settings") { SettingsScreen(container, settings, onNavigate = ::navigateTo) }
            }
        }
    }
}
