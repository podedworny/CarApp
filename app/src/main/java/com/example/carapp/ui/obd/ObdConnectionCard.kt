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
import com.example.carapp.domain.obd.ObdPid

@Composable
fun ObdConnectionCard(state: ObdState, historyOnly: Boolean, onRefresh: () -> Unit,
    onConnect: (ObdDevice) -> Unit, onDemo: () -> Unit, onDisconnect: () -> Unit,
    onBluetoothSettings: () -> Unit, onAppSettings: () -> Unit) {
    val connected = state.connection == ObdConnectionState.CONNECTED
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(when (state.connection) {
                        ObdConnectionState.DISCONNECTED -> "Adapter niepołączony"
                        ObdConnectionState.CONNECTING -> "Łączenie ze sterownikiem…"
                        ObdConnectionState.CONNECTED -> if (state.info?.demo == true) "Tryb demonstracyjny" else "Połączono ze sterownikiem"
                    }, style = MaterialTheme.typography.titleMedium)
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
                    Text("Obsługiwane odczyty: ${ObdPid.entries.count { it.code in state.info!!.supportedPids }} / ${ObdPid.entries.size}",
                        style = MaterialTheme.typography.bodySmall)
                }
                state.connection == ObdConnectionState.CONNECTING -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Wykrywanie protokołu i dostępnych parametrów.", style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    Text("Sparuj adapter ELM327 w ustawieniach telefonu i włącz zapłon. Obsługujemy Bluetooth Classic; BLE i Wi-Fi nie są jeszcze dostępne.",
                        style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onRefresh, enabled = !state.devicesLoading) { Text("Pokaż sparowane adaptery") }
                    if (state.devicesLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.deviceError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    state.devices.forEach { device ->
                        OutlinedButton(onClick = { onConnect(device) }, modifier = Modifier.fillMaxWidth()) {
                            Text("${device.name}\n${device.address}")
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = onBluetoothSettings) { Text("Ustawienia Bluetooth") }
                        TextButton(onClick = onAppSettings) { Text("Uprawnienia aplikacji") }
                    }
                    OutlinedButton(onClick = onDemo) { Text("Wypróbuj dane demonstracyjne") }
                }
            }
        }
    }
}
