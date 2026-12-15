package com.example.carapp.ui.obd

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.ObdPid
import com.example.carapp.domain.obd.ObdPid.*

private val mainGauges = listOf(RPM, SPEED, COOLANT, FUEL_LEVEL, FUEL_RATE, OIL_TEMPERATURE, ENGINE_LOAD, RUN_TIME)
private val detailGroups = mapOf(
    "Sterownik i przepustnica" to listOf(VOLTAGE, THROTTLE),
    "Powietrze i dolot" to listOf(AMBIENT, INTAKE_TEMPERATURE, AIR_FLOW)
)

@Composable
internal fun LiveDashboard(state: ObdState, car: Car, otherCar: Car?, onBindVin: (String) -> Unit,
                           mileageError: String?, onScan: () -> Unit) {
    val supported = state.info?.supportedPids.orEmpty()
    val available = mainGauges.filter { it.code in supported }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VehicleIdentity(state, car, otherCar, onBindVin, mileageError)
        state.refreshedAt?.let {
            Text("Ostatnie odświeżenie · ${obdDate(it).substringAfter(' ')}",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Gauges(available.take(6), state)
        Button(onClick = onScan, enabled = !state.scanning && !state.saving, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.scanning) "Odczytywanie…" else "Skanuj kody błędów")
        }
        val groups = if (available.size > 6) mapOf("Dodatkowe dane silnika" to available.drop(6)) + detailGroups
            else detailGroups
        groups.forEach { (title, group) ->
            val gauges = group.filter { it.code in supported }
            if (gauges.isNotEmpty()) {
                var expanded by rememberSaveable(title) { mutableStateOf(false) }
                OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                    Text(title)
                    Spacer(Modifier.weight(1f))
                    Text(if (expanded) "Zwiń" else "Pokaż")
                }
                if (expanded) Gauges(gauges, state)
            }
        }
        if (ObdPid.entries.none { it.code in supported }) {
            Text("Sterownik nie udostępnia parametrów obsługiwanych przez ten panel.")
        } else {
            Text("Wykresy pokazują do 30 ostatnich odczytów. Parametry są odczytywane kolejno.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Gauges(pids: List<ObdPid>, state: ObdState) {
    pids.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { pid ->
                ObdParameterCard(pid, state.readings.firstOrNull { it.pid == pid },
                    state.traces[pid].orEmpty(), state.refreshedAt != null, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}
