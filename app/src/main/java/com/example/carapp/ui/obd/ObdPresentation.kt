package com.example.carapp.ui.obd

import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun ObdPid.label(): String = when (this) {
    ObdPid.ENGINE_LOAD -> "Obciążenie silnika"
    ObdPid.COOLANT -> "Płyn chłodzący"
    ObdPid.RPM -> "Obroty silnika"
    ObdPid.SPEED -> "Prędkość"
    ObdPid.INTAKE_TEMPERATURE -> "Temperatura dolotu"
    ObdPid.AIR_FLOW -> "Przepływ powietrza"
    ObdPid.THROTTLE -> "Przepustnica"
    ObdPid.FUEL_RATE -> "Zużycie paliwa"
    ObdPid.RUN_TIME -> "Czas pracy silnika"
    ObdPid.ODOMETER -> "Przebieg"
    ObdPid.OIL_TEMPERATURE -> "Temperatura oleju"
    ObdPid.FUEL_LEVEL -> "Poziom paliwa"
    ObdPid.AMBIENT -> "Na zewnątrz"
    ObdPid.VOLTAGE -> "Napięcie sterownika"
}
fun ObdReading.formatted(): String {
    if (pid == ObdPid.RUN_TIME) {
        val seconds = value.toInt()
        return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    }
    val format = when (pid) {
        ObdPid.VOLTAGE, ObdPid.AIR_FLOW, ObdPid.FUEL_RATE -> "%.2f"
        ObdPid.ODOMETER -> "%,.1f"
        else -> "%.0f"
    }
    return String.format(Locale.forLanguageTag("pl-PL"), format, value)
}
fun obdDate(at: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.forLanguageTag("pl-PL")).format(Date(at))
fun DtcKind.label(): String = when (this) {
    DtcKind.CONFIRMED -> "Zapisane"
    DtcKind.PENDING -> "Oczekujące"
    DtcKind.PERMANENT -> "Trwałe"
}
fun dtcDescription(code: String): String = when (code) {
    "P0133" -> "Zbyt wolna odpowiedź sondy lambda — bank 1, czujnik 1"
    "P0300" -> "Wypadanie zapłonów w wielu / losowych cylindrach"
    "P0420" -> "Sprawność katalizatora poniżej progu — bank 1"
    "P0171" -> "Zbyt uboga mieszanka — bank 1"
    else -> "Opis wymaga sprawdzenia w dokumentacji producenta pojazdu."
}
fun DtcResult.summary(): String = when (status) {
    DtcReadStatus.INCOMPLETE -> "Niepełny odczyt · powtórz skan"
    DtcReadStatus.NO_DATA -> "Brak odpowiedzi — wynik niepotwierdzony"
    DtcReadStatus.UNSUPPORTED -> "Tryb niedostępny"
    DtcReadStatus.SUCCESS -> if (codes.isEmpty()) "Brak kodów w tym trybie" else "Liczba kodów: ${codes.size}"
}
fun ObdReport.shareText(car: Car): String = buildString {
    appendLine(if (demo) "RAPORT DEMONSTRACYJNY — dane przykładowe, nie odczyt z auta" else "Raport OBD-II")
    appendLine("${car.brand} ${car.model} (${car.year}) · ${car.registration}")
    appendLine("Odczyt: ${obdDate(scan.capturedAt)}")
    appendLine("Adapter: $adapter · $protocol")
    scan.results.forEach { result ->
        appendLine("${result.kind.label()}: ${result.summary()}")
        result.codes.forEach { appendLine("$it — ${dtcDescription(it)}") }
    }
    appendLine("Parametry z sesji skanowania (nie freeze frame usterki):")
    scan.readings.forEach { appendLine("${it.pid.label()}: ${it.formatted()} ${it.pid.unit} · ${obdDate(it.capturedAt)}") }
    appendLine("Kody dotyczą diagnostyki OBD-II układu napędowego i emisji. Kod nie jest diagnozą uszkodzonej części.")
}
