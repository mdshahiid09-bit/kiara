package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.ui.theme.KiaraOrb
import com.flexiblesoftware.kiara.ui.theme.OrbState
import com.flexiblesoftware.kiara.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun CustomizationStudiosScreen(container: KiaraAppContainer, settings: KiaraSettingsState) {
    val scope = rememberCoroutineScope()
    val studios = listOf(
        "1. Orb", "2. Theme", "3. UI/UX", "4. Animation", "5. Typography", "6. Component",
        "7. Icon", "8. Voice FX", "9. Notification", "10. Interaction", "11. Accessibility", "12. Performance"
    )
    var activeStudio by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Customization & Experience Studio", style = MaterialTheme.typography.headlineMedium)
        Text("All 12 studios persist directly to DataStore and update KIARA live.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(studios) { idx, label ->
                FilterChip(selected = activeStudio == idx, onClick = { activeStudio = idx }, label = { Text(label) })
            }
        }

        // Live Preview Header
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                KiaraOrb(
                    state = OrbState.IDLE,
                    size = (settings.orbSizeDp / 2).dp,
                    glowIntensity = settings.orbGlowIntensity,
                    reducedMotion = settings.reducedMotion,
                    lowEffectsMode = settings.lowEffectsMode
                )
                Column {
                    Text("Live Preview — ${studios[activeStudio]}", style = MaterialTheme.typography.titleMedium)
                    Text("Theme: ${settings.themeMode} • Font: ${settings.fontFamily} (${"%.2f".format(settings.fontScale)}x)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (activeStudio) {
                    0 -> { // Orb Studio
                        Text("Orb Size: ${settings.orbSizeDp} dp")
                        Slider(value = settings.orbSizeDp.toFloat(), valueRange = 96f..220f, onValueChange = { v -> scope.launch { container.prefs.update { it.copy(orbSizeDp = v.toInt()) } } })
                        Text("Orb Glow Intensity: ${(settings.orbGlowIntensity * 100).toInt()}%")
                        Slider(value = settings.orbGlowIntensity, valueRange = 0f..1f, onValueChange = { v -> scope.launch { container.prefs.update { it.copy(orbGlowIntensity = v) } } })
                    }
                    1 -> { // Theme Studio
                        Text("Theme Surface Mode")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { tm ->
                                FilterChip(selected = settings.themeMode == tm.name, onClick = { scope.launch { container.prefs.update { it.copy(themeMode = tm.name) } } }, label = { Text(tm.name) })
                            }
                        }
                        Text("Accent Color Preset")
                        val accents = listOf("Cyan" to 0xFF22D3EE, "Electric Blue" to 0xFF3B82F6, "Violet" to 0xFF8B5CF6, "Rose Pink" to 0xFFEC4899)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(accents) { _, (lbl, hex) ->
                                FilterChip(selected = settings.accentColorHex == hex, onClick = { scope.launch { container.prefs.update { it.copy(accentColorHex = hex) } } }, label = { Text(lbl) })
                            }
                        }
                    }
                    2 -> { // UI/UX Designer
                        ToggleRow("Show Quick Actions on Home", settings.showQuickActionsOnHome) { v -> scope.launch { container.prefs.update { it.copy(showQuickActionsOnHome = v) } } }
                        ToggleRow("Show Recent Conversations on Home", settings.showRecentChatsOnHome) { v -> scope.launch { container.prefs.update { it.copy(showRecentChatsOnHome = v) } } }
                        ToggleRow("Show Active Tasks on Home", settings.showActiveTasksOnHome) { v -> scope.launch { container.prefs.update { it.copy(showActiveTasksOnHome = v) } } }
                    }
                    3 -> { // Animation Studio
                        Text("Animation Speed: ${"%.1f".format(settings.animationSpeed)}x")
                        Slider(value = settings.animationSpeed, valueRange = 0.5f..2.0f, onValueChange = { v -> scope.launch { container.prefs.update { it.copy(animationSpeed = v) } } })
                        ToggleRow("Reduced Motion", settings.reducedMotion) { v -> scope.launch { container.prefs.update { it.copy(reducedMotion = v) } } }
                    }
                    4 -> { // Typography Studio
                        Text("Text Scale: ${"%.2f".format(settings.fontScale)}x")
                        Slider(value = settings.fontScale, valueRange = 0.85f..1.35f, onValueChange = { v -> scope.launch { container.prefs.update { it.copy(fontScale = v) } } })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Default", "SansSerif", "Serif", "Monospace").forEach { fam ->
                                FilterChip(selected = settings.fontFamily == fam, onClick = { scope.launch { container.prefs.update { it.copy(fontFamily = fam) } } }, label = { Text(fam) })
                            }
                        }
                    }
                    5 -> { // Component Studio
                        Text("Card & Button Corner Radius: ${settings.cornerRadiusDp} dp")
                        Slider(value = settings.cornerRadiusDp.toFloat(), valueRange = 4f..28f, onValueChange = { v -> scope.launch { container.prefs.update { it.copy(cornerRadiusDp = v.toInt()) } } })
                    }
                    6 -> { // Icon Studio
                        Text("All UI icons use Material 3 vector drawables (zero emoji icons). Accent tint follows your Theme Studio accent.")
                    }
                    7 -> { // Voice Experience Studio
                        ToggleRow("Show Live Call Subtitles", settings.liveVoiceSubtitles) { v -> scope.launch { container.prefs.update { it.copy(liveVoiceSubtitles = v) } } }
                        ToggleRow("Allow Voice Barge-In / Interrupt", settings.liveVoiceBargeIn) { v -> scope.launch { container.prefs.update { it.copy(liveVoiceBargeIn = v) } } }
                    }
                    8 -> { // Notification Studio
                        Text("In-app notifications follow your theme. Native Android ongoing call & trigger notifications respect Android OS channel settings.")
                        OutlinedButton(onClick = { container.phoneControl.openSystemPanel("notifications") }) { Text("Open Android Notification Channels") }
                    }
                    9 -> { // Interaction Studio
                        ToggleRow("Haptic Feedback", settings.hapticsEnabled) { v -> scope.launch { container.prefs.update { it.copy(hapticsEnabled = v) } } }
                        ToggleRow("In-App Sound Effects", settings.soundEffectsEnabled) { v -> scope.launch { container.prefs.update { it.copy(soundEffectsEnabled = v) } } }
                    }
                    10 -> { // Accessibility Studio
                        ToggleRow("High Contrast Text", settings.highContrast) { v -> scope.launch { container.prefs.update { it.copy(highContrast = v) } } }
                        ToggleRow("Reduced Motion", settings.reducedMotion) { v -> scope.launch { container.prefs.update { it.copy(reducedMotion = v) } } }
                    }
                    else -> { // Performance Studio (4 GB RAM Optimization)
                        ToggleRow("Low-Effects Mode (4 GB RAM Friendly)", settings.lowEffectsMode) { v -> scope.launch { container.prefs.update { it.copy(lowEffectsMode = v) } } }
                        ToggleRow("Battery Saver Mode", settings.batterySaverMode) { v -> scope.launch { container.prefs.update { it.copy(batterySaverMode = v) } } }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { scope.launch { container.prefs.resetToDefaults() } },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Reset All Studios to Defaults") }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
