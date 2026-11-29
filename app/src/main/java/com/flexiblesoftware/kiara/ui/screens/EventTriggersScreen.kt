package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.data.db.EventTriggerEntity
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.triggers.TriggerType
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventTriggersScreen(container: KiaraAppContainer, settings: KiaraSettingsState) {
    val scope = rememberCoroutineScope()
    val triggers by container.db.automationDao().observeTriggers().collectAsState(initial = emptyList())
    val logs by container.db.automationDao().observeAuditLogs().collectAsState(initial = emptyList())
    var showAddDialog by remember { mutableStateOf(false) }
    var testBanner by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Event Triggers Engine", style = MaterialTheme.typography.headlineMedium)
                Text("100% real Android listeners & schedules", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Add")
            }
        }

        // Master Engine Switch
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Master Event Triggers Engine", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (settings.eventTriggersMasterEnabled) "Active — listening to Battery, Power, Wi-Fi, Bluetooth, Unlock & Alarms"
                        else "Paused — all Android event listeners unregistered",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (settings.eventTriggersMasterEnabled) KiaraPalette.Success else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.eventTriggersMasterEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { container.eventTriggerEngine.setMasterEnabled(enabled) }
                    }
                )
            }
        }

        testBanner?.let {
            Card(colors = CardDefaults.cardColors(containerColor = KiaraPalette.SurfaceElevated)) {
                Text(it, modifier = Modifier.padding(12.dp), color = KiaraPalette.Cyan, style = MaterialTheme.typography.bodyMedium)
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(triggers, key = { it.id }) { trig ->
                val typeMeta = TriggerType.entries.firstOrNull { it.key == trig.triggerType }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(trig.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${typeMeta?.label ?: trig.triggerType}${if (trig.conditionValue.isNotBlank()) " (${trig.conditionValue})" else ""}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = KiaraPalette.Cyan
                                )
                            }
                            Switch(
                                checked = trig.enabled,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        container.db.automationDao().upsertTrigger(trig.copy(enabled = checked))
                                        container.eventTriggerEngine.scheduleAllTimeTriggers()
                                    }
                                }
                            )
                        }
                        Text("Action Tool: ${trig.actionToolName} • Fired ${trig.fireCount}x", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val out = container.eventTriggerEngine.testFireTrigger(trig)
                                    testBanner = "Test Fired '${trig.name}': $out"
                                }
                            }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Text("Test Fire")
                            }
                            IconButton(onClick = {
                                scope.launch { container.db.automationDao().deleteTrigger(trig) }
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete trigger", tint = KiaraPalette.Error)
                            }
                        }
                    }
                }
            }

            val triggerLogs = logs.filter { it.source == "TRIGGER" }.take(6)
            if (triggerLogs.isNotEmpty()) {
                item { Text("Recent Trigger Execution Log", style = MaterialTheme.typography.titleMedium) }
                items(triggerLogs) { log ->
                    Text("• [${log.status}] ${log.action}: ${log.details}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var selectedType by remember { mutableStateOf(TriggerType.CHARGER_CONNECTED) }
        var condition by remember { mutableStateOf("") }
        var selectedTool by remember { mutableStateOf("device_status") }
        var typeExpanded by remember { mutableStateOf(false) }
        var toolExpanded by remember { mutableStateOf(false) }
        val toolOptions = listOf("device_status", "set_low_effects", "toggle_flashlight", "set_media_volume", "set_brightness", "open_settings_panel")

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Create Real Event Trigger") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Trigger Name") }, singleLine = true)
                    ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = it }) {
                        OutlinedTextField(
                            value = selectedType.label,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Android Event") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                            TriggerType.entries.forEach { tt ->
                                DropdownMenuItem(text = { Text(tt.label) }, onClick = {
                                    selectedType = tt
                                    condition = tt.defaultCondition
                                    typeExpanded = false
                                })
                            }
                        }
                    }
                    if (selectedType.defaultCondition.isNotEmpty()) {
                        OutlinedTextField(value = condition, onValueChange = { condition = it }, label = { Text(selectedType.conditionHint) }, singleLine = true)
                    }
                    ExposedDropdownMenuBox(expanded = toolExpanded, onExpandedChange = { toolExpanded = it }) {
                        OutlinedTextField(
                            value = selectedTool,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("KIARA Action") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(toolExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = toolExpanded, onDismissRequest = { toolExpanded = false }) {
                            toolOptions.forEach { t ->
                                DropdownMenuItem(text = { Text(t) }, onClick = { selectedTool = t; toolExpanded = false })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            container.db.automationDao().upsertTrigger(
                                EventTriggerEntity(
                                    name = name.trim(),
                                    triggerType = selectedType.key,
                                    conditionValue = condition.trim(),
                                    actionToolName = selectedTool,
                                    enabled = true
                                )
                            )
                            container.eventTriggerEngine.scheduleAllTimeTriggers()
                            showAddDialog = false
                        }
                    }
                }) { Text("Save Trigger") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
