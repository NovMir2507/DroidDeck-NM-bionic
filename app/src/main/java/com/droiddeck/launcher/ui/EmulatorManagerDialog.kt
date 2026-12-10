package com.droiddeck.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.droiddeck.launcher.HomeRomLibrary

@Composable
internal fun EmulatorManagerDialog(onDismiss: () -> Unit, pendingRom: HomeRomLibrary.Rom? = null, onInstallDone: () -> Unit = {}) {
    val context = LocalContext.current
    val prompt = pendingRom?.let { rom -> HomeRomLibrary.emulators.firstOrNull { it.platform == rom.platform } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (prompt != null) "Emulator required" else "Emulator manager") },
        text = {
            Column {
                if (prompt != null) {
                    Text("${prompt.name} is needed to open ${pendingRom?.title}. You can install it from Google Play or another trusted source.")
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(HomeRomLibrary.installIntent(prompt)) }
                            onInstallDone()
                            onDismiss()
                        }) { Text("Find / install") }
                    }
                }
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HomeRomLibrary.emulators, key = { it.platform }) { emulator ->
                        val installed = emulator.installedPackage(context) != null
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(emulator.name, style = MaterialTheme.typography.titleMedium)
                                    Text(emulator.platform.uppercase(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(enabled = !installed, onClick = {
                                    runCatching { context.startActivity(HomeRomLibrary.installIntent(emulator)) }
                                }) { Text(if (installed) "Installed" else "Install") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
