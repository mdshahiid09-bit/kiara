package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.BuildConfig
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.ui.theme.KiaraOrb
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import com.flexiblesoftware.kiara.ui.theme.OrbState
import com.flexiblesoftware.kiara.update.UpdateStage
import kotlinx.coroutines.launch

@Composable
fun ForcedUpdateGateScreen(
    container: KiaraAppContainer,
    onExitApp: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val state by container.updateManager.state.collectAsState()
    val update = state.availableUpdate ?: return

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            KiaraOrb(
                state = when (state.stage) {
                    UpdateStage.DOWNLOADING, UpdateStage.VERIFYING -> OrbState.PROCESSING
                    UpdateStage.READY_TO_INSTALL -> OrbState.HAPPY
                    UpdateStage.ERROR -> OrbState.ERROR
                    else -> OrbState.EXCITED
                },
                size = 136.dp
            )
            Text(
                if (update.metadata.mandatory) "Mandatory KIARA Update" else "KIARA Update Available",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                "Current: v${BuildConfig.VERSION_NAME}  →  New: v${update.metadata.versionName}",
                style = MaterialTheme.typography.titleMedium,
                color = KiaraPalette.Cyan
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("What's New", style = MaterialTheme.typography.titleMedium)
                    Text(update.metadata.changelog.ifBlank { "Security and feature improvements." }, style = MaterialTheme.typography.bodyMedium)
                    if (update.metadata.publishedAt.isNotBlank()) {
                        Text("Published: ${update.metadata.publishedAt}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (state.stage == UpdateStage.DOWNLOADING || state.stage == UpdateStage.VERIFYING) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { state.progressPercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = KiaraPalette.Cyan
                    )
                    val speedKb = state.speedBytesPerSec / 1024
                    Text(
                        "${state.statusMessage} • ${speedKb} KB/s • ETA ${state.etaSeconds}s",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Text(state.statusMessage, style = MaterialTheme.typography.bodyMedium)
            }

            state.errorMessage?.let { err ->
                Text(err, color = KiaraPalette.Error, style = MaterialTheme.typography.bodyMedium)
            }

            when (state.stage) {
                UpdateStage.READY_TO_INSTALL -> {
                    Button(
                        onClick = {
                            state.downloadedApkFile?.let { file ->
                                container.updateManager.launchAndroidInstaller(file)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Install Verified Update") }
                }
                UpdateStage.DOWNLOADING -> {
                    OutlinedButton(
                        onClick = { container.updateManager.cancelDownload() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Cancel Download") }
                }
                else -> {
                    Button(
                        onClick = { scope.launch { container.updateManager.downloadAndVerifyUpdate() } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Download & Verify APK") }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { container.phoneControl.openSystemPanel("wifi") },
                    modifier = Modifier.weight(1f)
                ) { Text("Network Settings") }

                if (!update.metadata.mandatory) {
                    OutlinedButton(
                        onClick = { container.updateManager.dismissOptionalUpdate() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Later") }
                } else {
                    OutlinedButton(
                        onClick = onExitApp,
                        modifier = Modifier.weight(1f)
                    ) { Text("Exit App") }
                }
            }
        }
    }
}
