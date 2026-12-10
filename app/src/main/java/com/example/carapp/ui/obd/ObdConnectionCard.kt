package com.example.carapp.ui.obd

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.carapp.domain.obd.ObdDevice
import com.example.carapp.domain.obd.ObdDevices
import com.example.carapp.domain.obd.ObdPid

@Composable
fun ObdConnectionCard(
    state: ObdState,
    historyOnly: Boolean,
    onScanDevices: () -> Unit,
    onStopDeviceScan: () -> Unit,
    onConnect: (ObdDevice) -> Unit,
    onDemo: () -> Unit,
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
                            ObdConnectionState.DISCONNECTED -> "Adapter niepołączony"
                            ObdConnectionState.CONNECTING -> "Łączenie ze sterownikiem…"
                            ObdConnectionState.CONNECTED -> if (state.info?.demo == true) "Tryb demonstracyjny" else "Połączono ze sterownikiem"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (state.info?.demo == true) Text("DEMO · dane przykładowe", style = MaterialTheme.typography.labelMedium)
                }
                if (state.connection != ObdConnectionState.DISCONNECTED) {
                    TextButton(onClick = onDisconnect) { Text(if (connected) "Rozłącz" else "Anuluj") }
                }
            }
            when {
                historyOnly -> Text("Zapisane raporty są dostępne bez adaptera.", style = MaterialTheme.typography.bodySmall)
                connected -> {
                    if (state.info?.demo != true) Text(state.info?.adapter.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    Text(state.info?.protocol.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Obsługiwane odczyty: ${ObdPid.entries.count { it.code in state.info!!.supportedPids }} / ${ObdPid.entries.size}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                state.connection == ObdConnectionState.CONNECTING -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Wykrywanie protokołu i dostępnych parametrów.", style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    Text(
                        "Podłącz adapter ELM327 Bluetooth LE do gniazda OBD-II i włącz zapłon. Nie paruj go w ustawieniach telefonu – aplikacja sama go wyszuka i połączy się z nim.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (state.deviceScanning) {
                        OutlinedButton(onClick = onStopDeviceScan) { Text("Zatrzymaj wyszukiwanie") }
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Wyszukiwanie adapterów w pobliżu…", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Button(onClick = onScanDevices) {
                            Text(if (state.devicesSearched) "Wyszukaj ponownie" else "Wyszukaj adapter OBD-II")
                        }
                    }
                    state.deviceError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    state.devices.forEach { device ->
                        OutlinedButton(onClick = { onConnect(device) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(device.name, style = MaterialTheme.typography.titleSmall)
                                if (ObdDevices.isLikelyObd(device.name)) {
                                    Text(
                                        "Prawdopodobnie adapter OBD-II",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                val signal = device.rssi?.let { " · sygnał $it dBm" }.orEmpty()
                                Text("${device.address}$signal", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (state.devicesSearched && !state.deviceScanning && state.devices.isEmpty() && state.deviceError == null) {
                        Text(
                            "Nie znaleziono adaptera. Sprawdź, czy adapter jest zasilany z gniazda OBD-II, czy obsługuje Bluetooth LE i czy nie jest połączony z inną aplikacją.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = onAppSettings) { Text("Uprawnienia aplikacji") }
                    }
                    OutlinedButton(onClick = onDemo) { Text("Wypróbuj dane demonstracyjne") }
                }
            }
        }
    }
}
