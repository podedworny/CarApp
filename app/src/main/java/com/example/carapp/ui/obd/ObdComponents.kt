package com.example.carapp.ui.obd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.carapp.domain.obd.*

@Composable
fun ObdParameterCard(pid: ObdPid, reading: ObdReading?, trace: List<Double>, refreshed: Boolean, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(pid.label(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(reading?.formatted() ?: "—", style = MaterialTheme.typography.headlineSmall)
            if (reading == null) {
                Text(if (refreshed) "Brak odczytu" else "Odczytywanie…",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (refreshed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Text(pid.unit, style = MaterialTheme.typography.bodySmall)
            val color = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxWidth().height(32.dp)) {
                if (trace.size >= 2) {
                    val minimum = trace.min()
                    val range = (trace.max() - minimum).coerceAtLeast(1.0)
                    val path = Path()
                    trace.forEachIndexed { index, value ->
                        val x = size.width * index / (trace.size - 1)
                        val y = size.height - 3f - ((value - minimum) / range * (size.height - 6f)).toFloat()
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
}

@Composable
fun ObdReportCard(report: ObdReport, onShare: (ObdReport) -> Unit, expandedByDefault: Boolean = false) {
    var expanded by rememberSaveable(report.id) { mutableStateOf(expandedByDefault) }
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(obdDate(report.scan.capturedAt), style = MaterialTheme.typography.titleMedium)
            if (report.demo) Text("DEMO · dane przykładowe", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(report.adapter, style = MaterialTheme.typography.bodySmall)
            report.scan.results.forEach { result ->
                Text("${result.kind.label()}: ${result.summary()}", style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Zwiń szczegóły" else "Pokaż szczegóły raportu") }
            if (expanded) {
                HorizontalDivider()
                report.scan.results.filter { it.codes.isNotEmpty() }.forEach { result ->
                    Text(result.kind.label(), style = MaterialTheme.typography.labelLarge)
                    result.codes.forEach { code ->
                        Text(code, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        Text(dtcDescription(code), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("Parametry z sesji skanowania", style = MaterialTheme.typography.titleSmall)
                if (report.scan.readings.isEmpty()) Text("Brak dostępnych parametrów.")
                report.scan.readings.forEach { reading ->
                    Text("${reading.pid.label()}: ${reading.formatted()} ${reading.pid.unit}", style = MaterialTheme.typography.bodySmall)
                }
                Text("To dane z sesji, nie freeze frame zapisany przez sterownik przy usterce.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Kod wskazuje obszar diagnostyki — nie przesądza o uszkodzonej części.", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { onShare(report) }) { Text("Udostępnij raport tekstowy") }
        }
    }
}
