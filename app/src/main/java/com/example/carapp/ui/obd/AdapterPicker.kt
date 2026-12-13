package com.example.carapp.ui.obd

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.carapp.domain.obd.ObdDevice

@Composable
internal fun AdapterPicker(state: ObdState, scan: () -> Unit, stop: () -> Unit,
    connect: (ObdDevice) -> Unit, settings: () -> Unit) {
    val network = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { scan() }
    when {
        state.deviceScanning -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = stop) { Text("Anuluj") }
        }
        state.devices.size > 1 -> {
            Text("Który adapter jest Twój?")
            state.devices.forEach { device ->
                val duplicate = state.devices.count { it.name == device.name } > 1
                val label = if (duplicate) "${device.name} · ${device.address.takeLast(5)}" else device.name
                OutlinedButton(onClick = { connect(device) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
            }
            TextButton(onClick = scan) { Text("Szukaj ponownie") }
        }
        else -> {
            val problem = state.error ?: state.deviceError
            val retry = state.devicesSearched || problem != null
            Text(problem ?: if (retry) "Nie widzę adaptera. Sprawdź, czy jest podłączony i czy zapłon jest włączony."
                else "Podłącz adapter do gniazda w aucie i włącz zapłon.")
            Button(onClick = scan, modifier = Modifier.fillMaxWidth()) {
                Text(if (retry) "Spróbuj ponownie" else "Połącz z autem")
            }
            if (retry) {
                if (state.deviceError != null) TextButton(onClick = settings) { Text("Sprawdź uprawnienia") }
                TextButton(onClick = { network.launch(Intent(Settings.ACTION_WIFI_SETTINGS)) }) {
                    Text("Połącz z siecią adaptera")
                }
            }
        }
    }
}
