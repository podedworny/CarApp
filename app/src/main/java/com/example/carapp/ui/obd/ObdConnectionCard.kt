package com.example.carapp.ui.obd

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.carapp.domain.obd.ObdDevice
import com.example.carapp.domain.obd.ObdPid

@Composable
fun ObdConnectionCard(
    state: ObdState,
    historyOnly: Boolean,
    onScanDevices: () -> Unit,
    onStopDeviceScan: () -> Unit,
    onConnect: (ObdDevice) -> Unit,
    onDisconnect: () -> Unit,
    onAppSettings: () -> Unit
) {
    val connected = state.connection == ObdConnectionState.CONNECTED
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.connection) {
                            ObdConnectionState.DISCONNECTED -> if (state.deviceScanning) "Szukam adaptera…" else "Adapter niepołączony"
                            ObdConnectionState.CONNECTING -> "Łączenie ze sterownikiem…"
                            ObdConnectionState.CONNECTED -> "Połączono ze sterownikiem"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (state.connection != ObdConnectionState.DISCONNECTED) {
                    TextButton(onClick = onDisconnect) { Text(if (connected) "Rozłącz" else "Anuluj") }
                }
            }
            when {
                historyOnly && !state.deviceScanning && state.connection != ObdConnectionState.CONNECTING -> Text("Zapisane raporty są dostępne bez adaptera.", style = MaterialTheme.typography.bodySmall)
                connected -> {
                    Text(state.info?.adapter.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Obsługiwane odczyty: ${ObdPid.entries.count { it.code in state.info!!.supportedPids }} / ${ObdPid.entries.size}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                state.connection == ObdConnectionState.CONNECTING -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Sprawdzam połączenie z autem…", style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    AdapterPicker(state, onScanDevices, onStopDeviceScan, onConnect, onAppSettings)
                }
            }
        }
    }
}
