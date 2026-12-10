package com.example.carapp.ui.obd

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.*
import com.example.carapp.ui.components.*

private enum class ObdTab(val title: String) { LIVE("Dane na żywo"), SCAN("Skan błędów"), REPORTS("Raporty") }

@Composable
fun ObdScreen(car: Car, state: ObdState, onBack: () -> Unit, onRefreshDevices: () -> Unit,
    onConnect: (ObdDevice) -> Unit, onDemo: () -> Unit, onDisconnect: () -> Unit, onScan: () -> Unit,
    onSave: () -> Unit, onReloadReports: () -> Unit, onBluetoothSettings: () -> Unit,
    onAppSettings: () -> Unit, onShare: (ObdReport) -> Unit, modifier: Modifier = Modifier) {
    var tabName by rememberSaveable(car.id) { mutableStateOf(ObdTab.LIVE.name) }
    val tab = ObdTab.valueOf(tabName)
    val connected = state.connection == ObdConnectionState.CONNECTED
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { AppIcon(CarAppIcon.BACK, "Powrót do pojazdu") }
            Column {
                Text("Diagnostyka OBD-II", style = MaterialTheme.typography.titleMedium)
                Text("${car.brand} ${car.model}", style = MaterialTheme.typography.bodySmall)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                ObdConnectionCard(state, historyOnly = tab == ObdTab.REPORTS, onRefreshDevices,
                    onConnect, onDemo, onDisconnect, onBluetoothSettings, onAppSettings)
            }
            state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ObdTab.entries.forEach { destination ->
                        FilterChip(selected = destination == tab, onClick = { tabName = destination.name }, label = { Text(destination.title) })
                    }
                }
            }
            when (tab) {
                ObdTab.LIVE -> {
                    if (!connected) item { Text("Połącz adapter lub uruchom demo, aby zobaczyć odczyty na żywo.") }
                    else {
                        val supported = ObdPid.entries.filter { it.code in state.info!!.supportedPids }
                        if (supported.isEmpty()) item { Text("Sterownik nie udostępnia parametrów obsługiwanych przez ten panel.") }
                        supported.chunked(2).forEach { row -> item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { pid -> ObdParameterCard(pid, state.readings.firstOrNull { it.pid == pid },
                                    state.traces[pid].orEmpty(), Modifier.weight(1f)) }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        } }
                        item {
                            Text("Wykresy pokazują ostatnie 30 odczytów. Parametry są odczytywane kolejno, nie jednocześnie.", style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { tabName = ObdTab.SCAN.name; onScan() }, enabled = !state.scanning && !state.saving) { Text("Skanuj kody błędów") }
                        }
                    }
                }
                ObdTab.SCAN -> {
                    item {
                        Text("Diagnostyka silnika i emisji", style = MaterialTheme.typography.titleLarge)
                        Text("Odczyt kodów zapisanych, oczekujących i trwałych. Nie obejmuje pełnej diagnostyki ABS ani poduszek powietrznych.", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = onScan, enabled = connected && !state.scanning && !state.saving) {
                            Text(if (state.scanning) "Odczytywanie…" else "Skanuj kody błędów")
                        }
                        if (state.scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    state.currentReport?.let { report ->
                        item { ObdReportCard(report, onShare, expandedByDefault = true) }
                        item {
                            Button(onClick = onSave, enabled = !state.saving && !state.reportsLoading && state.savedReportId != report.id) {
                                Text(when { state.saving -> "Zapisywanie…"; state.savedReportId == report.id -> "Raport zapisany"; else -> "Zapisz raport przy pojeździe" })
                            }
                            state.reportError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            TextButton(onClick = { tabName = ObdTab.REPORTS.name }) { Text("Zobacz zapisane raporty") }
                        }
                    }
                }
                ObdTab.REPORTS -> {
                    item {
                        Text("Historia diagnostyki", style = MaterialTheme.typography.titleLarge)
                        Text("Raporty zapisane dla tego samochodu.", style = MaterialTheme.typography.bodySmall)
                        state.reportError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        TextButton(onClick = onReloadReports, enabled = !state.saving) { Text("Odśwież raporty") }
                    }
                    if (state.reportsLoading) item { CircularProgressIndicator() }
                    else if (state.reports.isEmpty() && state.reportError == null) item { Text("Brak zapisanych raportów. Wykonaj skan i zapisz jego wynik.") }
                    items(state.reports, key = { it.id }) { report -> ObdReportCard(report, onShare) }
                }
            }
        }
    }
}
