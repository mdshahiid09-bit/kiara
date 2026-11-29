package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.data.prefs.AttitudeResponseMode
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.domain.persona.PersonaCatalog
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import kotlinx.coroutines.launch

@Composable
fun PersonaStudioScreen(container: KiaraAppContainer, settings: KiaraSettingsState) {
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var customAttitude by remember(settings.customAttitudeInstruction) { mutableStateOf(settings.customAttitudeInstruction) }

    val filtered = remember(search, selectedCategory) {
        PersonaCatalog.allPersonas.filter { p ->
            (selectedCategory == "All" || p.category == selectedCategory) &&
                (search.isBlank() || p.name.contains(search, true) || p.tagline.contains(search, true) || p.category.contains(search, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Persona Studio (100 Presets)", style = MaterialTheme.typography.headlineMedium)
            Text("Configurable female companion & assistant personas (not separate AI models).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Disrespect / Attitude Response Mode
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Disrespect & Attitude Response Mode", style = MaterialTheme.typography.titleMedium)
                    Text("Control how KIARA reacts if someone talks rudely or uses abusive language.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AttitudeResponseMode.entries) { mode ->
                            FilterChip(
                                selected = settings.attitudeResponseMode == mode.name,
                                onClick = { scope.launch { container.prefs.update { it.copy(attitudeResponseMode = mode.name) } } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customAttitude,
                        onValueChange = { customAttitude = it },
                        label = { Text("Custom Attitude / Clapback Rule") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Button(onClick = {
                        scope.launch { container.prefs.update { it.copy(customAttitudeInstruction = customAttitude.trim()) } }
                    }) { Text("Save Attitude Rule") }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search 100 Personas (e.g. Caring Girlfriend, Bestie, Tech)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = selectedCategory == "All", onClick = { selectedCategory = "All" }, label = { Text("All (100)") })
                }
                items(PersonaCatalog.categories) { cat ->
                    FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat) })
                }
            }
        }

        items(filtered, key = { it.id }) { persona ->
            val isActive = settings.activePersonaId == persona.id
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) KiaraPalette.SurfaceElevated else MaterialTheme.colorScheme.surface
                )
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(persona.name, style = MaterialTheme.typography.titleMedium)
                            Text("${persona.category} • Recommended Voice: ${persona.recommendedVoice}", style = MaterialTheme.typography.labelSmall, color = KiaraPalette.Cyan)
                        }
                        if (isActive) {
                            Text("ACTIVE", color = KiaraPalette.Success, style = MaterialTheme.typography.labelLarge)
                        } else {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    container.prefs.update {
                                        it.copy(activePersonaId = persona.id, geminiLiveVoice = persona.recommendedVoice)
                                    }
                                }
                            }) { Text("Activate") }
                        }
                    }
                    Text(persona.tagline, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
