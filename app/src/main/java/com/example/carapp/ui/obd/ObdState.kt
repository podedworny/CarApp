package com.example.carapp.ui.obd

import com.example.carapp.domain.obd.*

enum class ObdConnectionState { DISCONNECTED, CONNECTING, CONNECTED }
data class ObdState(
    val connection: ObdConnectionState = ObdConnectionState.DISCONNECTED,
    val info: ObdConnectionInfo? = null,
    val refreshedAt: Long? = null,
    val readings: List<ObdReading> = emptyList(),
    val traces: Map<ObdPid, List<Double>> = emptyMap(),
    val devices: List<ObdDevice> = emptyList(),
    val deviceScanning: Boolean = false,
    val devicesSearched: Boolean = false,
    val deviceError: String? = null,
    val error: String? = null,
    val scanError: String? = null,
    val scanning: Boolean = false,
    val currentReport: ObdReport? = null,
    val saving: Boolean = false,
    val savedReportId: String? = null,
    val reports: List<ObdReport> = emptyList(),
    val reportsLoading: Boolean = true,
    val reportError: String? = null
)
