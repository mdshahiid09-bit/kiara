package com.flexiblesoftware.kiara.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.data.db.FavouriteContactEntity
import com.flexiblesoftware.kiara.data.db.MemoryEntity
import com.flexiblesoftware.kiara.data.db.NoteEntity
import com.flexiblesoftware.kiara.data.db.ProfileFieldEntity
import com.flexiblesoftware.kiara.data.db.ReminderTaskEntity
import com.flexiblesoftware.kiara.data.db.WorkflowEntity
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import kotlinx.coroutines.launch

@Composable
fun TasksAndNotesScreen(container: KiaraAppContainer) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    val tasks by container.db.productivityDao().observeTasks().collectAsState(initial = emptyList())
    val notes by container.db.productivityDao().observeNotes().collectAsState(initial = emptyList())
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Tasks (${tasks.size})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Notes (${notes.size})") })
        }

        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(if (tab == 0) "New Task / Reminder" else "Note Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (tab == 1) {
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Note Content") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        }
        Button(onClick = {
            if (title.isNotBlank()) {
                scope.launch {
                    if (tab == 0) container.db.productivityDao().upsertTask(ReminderTaskEntity(title = title.trim()))
                    else container.db.productivityDao().upsertNote(NoteEntity(title = title.trim(), body = body.trim()))
                    title = ""; body = ""
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (tab == 0) "Add Task" else "Save Note") }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tab == 0) {
                items(tasks, key = { it.id }) { t ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = t.completed, onCheckedChange = { c -> scope.launch { container.db.productivityDao().upsertTask(t.copy(completed = c)) } })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.titleMedium)
                                Text("Priority: ${t.priority}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { scope.launch { container.db.productivityDao().deleteTask(t) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete task")
                            }
                        }
                    }
                }
            } else {
                items(notes, key = { it.id }) { n ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(n.title, style = MaterialTheme.typography.titleMedium)
                                if (n.body.isNotBlank()) Text(n.body, style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = { scope.launch { container.db.productivityDao().deleteNote(n) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete note")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileAndMemoryScreen(container: KiaraAppContainer, settings: KiaraSettingsState) {
    val scope = rememberCoroutineScope()
    val profile by container.db.profileMemoryDao().observeProfile().collectAsState(initial = emptyList())
    val memories by container.db.profileMemoryDao().observeMemories().collectAsState(initial = emptyList())
    var fieldLabel by remember { mutableStateOf("Preferred Name") }
    var fieldVal by remember { mutableStateOf("") }
    var memTitle by remember { mutableStateOf("") }
    var memContent by remember { mutableStateOf("") }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("My Profile & Memory Centre", style = MaterialTheme.typography.headlineMedium)
            Text("Only details you explicitly save here become persistent memories.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Memory Active"); Switch(checked = settings.memoryEnabled, onCheckedChange = { v -> scope.launch { container.prefs.update { it.copy(memoryEnabled = v) } } })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Personalization Enabled"); Switch(checked = settings.personalizationEnabled, onCheckedChange = { v -> scope.launch { container.prefs.update { it.copy(personalizationEnabled = v) } } })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Private Mode (No Profile Sent)"); Switch(checked = settings.privateMode, onCheckedChange = { v -> scope.launch { container.prefs.update { it.copy(privateMode = v) } } })
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Save Profile Detail", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = fieldLabel, onValueChange = { fieldLabel = it }, label = { Text("Field (e.g. Preferred Name, City, Occupation, Goals)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = fieldVal, onValueChange = { fieldVal = it }, label = { Text("Value") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = {
                        if (fieldLabel.isNotBlank() && fieldVal.isNotBlank()) {
                            scope.launch {
                                val key = fieldLabel.lowercase().replace(" ", "_")
                                container.db.profileMemoryDao().upsertProfileField(ProfileFieldEntity(key, fieldLabel.trim(), fieldVal.trim()))
                                fieldVal = ""
                            }
                        }
                    }) { Text("Save Profile Field") }
                }
            }
        }
        items(profile, key = { it.fieldKey }) { pf ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column { Text(pf.label, style = MaterialTheme.typography.labelLarge, color = KiaraPalette.Cyan); Text(pf.value) }
                    IconButton(onClick = { scope.launch { container.db.profileMemoryDao().deleteProfileField(pf) } }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add Long-Term Memory", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = memTitle, onValueChange = { memTitle = it }, label = { Text("Memory Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = memContent, onValueChange = { memContent = it }, label = { Text("Memory Details") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (memTitle.isNotBlank() && memContent.isNotBlank()) {
                                scope.launch {
                                    container.db.profileMemoryDao().insertMemory(MemoryEntity(category = "Personal", title = memTitle.trim(), content = memContent.trim()))
                                    memTitle = ""; memContent = ""
                                }
                            }
                        }) { Text("Save Memory") }
                        OutlinedButton(onClick = { scope.launch { container.db.profileMemoryDao().clearMemories() } }) { Text("Clear All Memories") }
                    }
                }
            }
        }
        items(memories, key = { it.id }) { m ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) { Text(m.title, style = MaterialTheme.typography.titleMedium); Text(m.content, style = MaterialTheme.typography.bodyMedium) }
                    IconButton(onClick = { scope.launch { container.db.profileMemoryDao().deleteMemory(m) } }) { Icon(Icons.Default.Delete, contentDescription = "Delete memory") }
                }
            }
        }
    }
}

@Composable
fun FavouriteContactsScreen(container: KiaraAppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts by container.db.productivityDao().observeContacts().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var relation by remember { mutableStateOf("") }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Favourite Contacts", style = MaterialTheme.typography.headlineMedium)
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = relation, onValueChange = { relation = it }, label = { Text("Nickname / Relationship (e.g. Mummy)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = {
                        if (name.isNotBlank() && phone.isNotBlank()) {
                            scope.launch {
                                container.db.productivityDao().upsertContact(FavouriteContactEntity(displayName = name.trim(), phoneNumber = phone.trim(), relationship = relation.trim()))
                                name = ""; phone = ""; relation = ""
                            }
                        }
                    }) { Text("Add Favourite Contact") }
                }
            }
        }
        items(contacts, key = { it.id }) { c ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${c.displayName}${if (c.relationship.isNotBlank()) " (${c.relationship})" else ""}", style = MaterialTheme.typography.titleMedium)
                        Text(c.phoneNumber, style = MaterialTheme.typography.bodyMedium, color = KiaraPalette.Cyan)
                    }
                    Row {
                        IconButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${c.phoneNumber}"))) }) { Icon(Icons.Default.Call, contentDescription = "Dial") }
                        IconButton(onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${c.phoneNumber}"))) }) { Icon(Icons.Default.Sms, contentDescription = "SMS") }
                        IconButton(onClick = { scope.launch { container.db.productivityDao().deleteContact(c) } }) { Icon(Icons.Default.Delete, contentDescription = "Remove") }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkflowStudioScreen(container: KiaraAppContainer) {
    val scope = rememberCoroutineScope()
    val workflows by container.db.automationDao().observeWorkflows().collectAsState(initial = emptyList())
    var wfName by remember { mutableStateOf("") }
    var wfTool by remember { mutableStateOf("device_status") }
    var feedback by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Workflow & Automation Studio", style = MaterialTheme.typography.headlineMedium)
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = wfName, onValueChange = { wfName = it }, label = { Text("Workflow Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = wfTool, onValueChange = { wfTool = it }, label = { Text("Registered Tool (e.g. device_status, set_low_effects, toggle_flashlight)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = {
                        if (wfName.isNotBlank()) {
                            scope.launch {
                                container.db.automationDao().upsertWorkflow(
                                    WorkflowEntity(name = wfName.trim(), description = "Runs $wfTool", triggerSummary = "Manual / Scheduled", actionToolName = wfTool.trim())
                                )
                                wfName = ""
                            }
                        }
                    }) { Text("Create Workflow") }
                    feedback?.let { Text(it, color = KiaraPalette.Cyan) }
                }
            }
        }
        items(workflows, key = { it.id }) { wf ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(wf.name, style = MaterialTheme.typography.titleMedium)
                        Text("Tool: ${wf.actionToolName} • ${wf.lastStatus}", style = MaterialTheme.typography.bodyMedium)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            val res = container.commandEngine.executeTool(wf.actionToolName, emptyMap(), source = "WORKFLOW", confirmed = true)
                            container.db.automationDao().upsertWorkflow(wf.copy(lastRunAt = System.currentTimeMillis(), lastStatus = if (res.success) "OK" else "FAILED"))
                            feedback = "Ran '${wf.name}': ${res.verifiedOutput}"
                        }
                    }) { Icon(Icons.Default.PlayArrow, contentDescription = "Test run") }
                    IconButton(onClick = { scope.launch { container.db.automationDao().deleteWorkflow(wf) } }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                }
            }
        }
    }
}

@Composable
fun UniversalSearchScreen(container: KiaraAppContainer) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<String>>(emptyList()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Universal Search Centre", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = query,
            onValueChange = { q ->
                query = q
                scope.launch {
                    if (q.isBlank()) { results = emptyList(); return@launch }
                    val out = mutableListOf<String>()
                    container.db.chatDao().searchMessages(q).forEach { out += "[Chat] ${it.content.take(90)}" }
                    container.db.productivityDao().searchTasks(q).forEach { out += "[Task] ${it.title}" }
                    container.db.productivityDao().searchNotes(q).forEach { out += "[Note] ${it.title}: ${it.body.take(60)}" }
                    container.db.profileMemoryDao().searchMemories(q).forEach { out += "[Memory] ${it.title}: ${it.content.take(60)}" }
                    container.db.productivityDao().searchContacts(q).forEach { out += "[Contact] ${it.displayName} (${it.phoneNumber})" }
                    results = out
                }
            },
            label = { Text("Search Chats, Tasks, Notes, Memories & Contacts") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { r ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(r, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
