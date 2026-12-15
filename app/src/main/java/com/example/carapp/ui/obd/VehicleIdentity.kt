package com.example.carapp.ui.obd

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.ObdPid

@Composable
internal fun VehicleIdentity(state: ObdState, car: Car, otherCar: Car?, onBindVin: (String) -> Unit, error: String?) {
    val vin = state.info?.vin
    val km = state.readings.firstOrNull { it.pid == ObdPid.ODOMETER }?.value?.toInt()
    val mismatch = otherCar != null || (car.vin != null && vin != null && car.vin != vin)
    val matched = vin != null && car.vin == vin && !mismatch
    val description = when {
        vin == null -> "Brak VIN z auta. Automatyczny zapis przebiegu wyłączony."
        otherCar != null -> "Rozpoznano ${otherCar.brand} ${otherCar.model} · ${otherCar.registration}. Otwórz to auto w garażu. Zapis zablokowany."
        mismatch -> "VIN nie pasuje do wybranego auta. Zapis zablokowany."
        matched -> "VIN zgodny · …${vin.takeLast(6)}"
        else -> "Nowy VIN · …${vin.takeLast(6)}. Zapis przebiegu wymaga przypisania."
    }
    Text(description, style = MaterialTheme.typography.bodySmall,
        color = if (mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    if (vin != null && car.vin == null && otherCar == null) {
        var confirm by remember(car.id, vin) { mutableStateOf(false) }
        OutlinedButton(onClick = { confirm = true }) { Text("Przypisz VIN do auta") }
        if (confirm) AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Czy to Twoje auto?") },
            text = {
                Text("${car.brand} ${car.model} · ${car.registration}\nVIN $vin\n\nSprawdź numer w polu E dowodu rejestracyjnego. Po przypisaniu aplikacja będzie automatycznie aktualizować przebieg tego auta.")
            },
            confirmButton = { TextButton(onClick = { confirm = false; onBindVin(vin) }) { Text("Przypisz VIN") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Anuluj") } }
        )
    }
    val lower = matched && km != null && km < car.mileage
    Text(when {
        ObdPid.ODOMETER.code !in state.info?.supportedPids.orEmpty() -> "Przebieg z garażu · ${car.mileage} km. Auto nie udostępnia licznika."
        km == null -> "Przebieg · oczekiwanie na dwa zgodne odczyty"
        !matched -> "Licznik auta · $km km · bez zapisu"
        lower -> "Licznik $km km · w garażu ${car.mileage} km. Zachowano wyższy przebieg."
        else -> "Przebieg · $km km"
    }, style = MaterialTheme.typography.titleSmall,
        color = if (lower) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
