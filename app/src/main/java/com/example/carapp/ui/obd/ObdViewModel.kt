package com.example.carapp.ui.obd

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.carapp.domain.obd.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.UUID

class ObdViewModel(private val carId: String, private val dependencies: ObdDependencies) : ViewModel() {
    private val _state = MutableStateFlow(ObdState())
    val state = _state.asStateFlow()
    private var session: ObdSession? = null
    private var activeDevice: ObdDevice? = null
    private var epoch = 0
    private var deviceScanEpoch = 0
    private var connectionJob: Job? = null
    private var pollJob: Job? = null
    private var scanJob: Job? = null
    private var devicesJob: Job? = null
    private var reportsJob: Job? = null

    init { loadReports() }

    private var alternatives = emptyList<List<ObdDevice>>()

    fun startDeviceScan() {
        val s = _state.value
        if (s.deviceScanning || s.connection != ObdConnectionState.DISCONNECTED) return
        devicesJob?.cancel()
        val generation = ++deviceScanEpoch
        alternatives = emptyList()
        _state.value = s.copy(deviceScanning = true, devicesSearched = false,
            deviceError = null, error = null, devices = emptyList())
        devicesJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(DEVICE_SCAN_MILLIS) {
                    dependencies.devices.scan().collect { list ->
                        if (generation == deviceScanEpoch) {
                            val groups = ObdDevices.candidates(list)
                            val wifi = list.filter { it.link == ObdLink.WIFI }
                            alternatives = when {
                                groups.isEmpty() && wifi.isNotEmpty() -> listOf(wifi)
                                groups.size == 1 -> listOf(groups.single() + wifi)
                                else -> groups
                            }
                            _state.value = _state.value.copy(devices = alternatives.map { it.first() })
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (generation == deviceScanEpoch) {
                    _state.value = _state.value.copy(deviceError = message(error))
                }
            }
            if (generation != deviceScanEpoch) return@launch
            _state.value = _state.value.copy(deviceScanning = false, devicesSearched = true)
            if (alternatives.size == 1) connect(alternatives.single().first())
        }
    }

    fun stopDeviceScan() {
        deviceScanEpoch++
        devicesJob?.cancel()
        devicesJob = null
        if (_state.value.deviceScanning) {
            _state.value = _state.value.copy(deviceScanning = false, devicesSearched = false, devices = emptyList())
        }
    }

    fun connect(device: ObdDevice) {
        connect(device, recovering = false)
    }

    private fun connect(device: ObdDevice, recovering: Boolean) {
        stopDeviceScan()
        disconnect()
        val generation = epoch
        val attempts = if (recovering) listOf(device) else alternatives.firstOrNull { it.first() == device } ?: listOf(device)
        _state.value = _state.value.copy(connection = ObdConnectionState.CONNECTING, info = null, refreshedAt = null, readings = emptyList(),
            traces = emptyMap(), error = null, scanError = null, currentReport = null, savedReportId = null)
        connectionJob = viewModelScope.launch {
            try {
                val info = connectFirstAvailable(attempts)
                val current = session ?: return@launch
                if (generation != epoch) return@launch
                _state.value = _state.value.copy(connection = ObdConnectionState.CONNECTED, info = info,
                    scanError = if (recovering) "Przywrócono połączenie. Powtórz skan błędów." else null)
                pollJob = viewModelScope.launch polling@{
                    try {
                        while (isActive && generation == epoch) {
                            if (!_state.value.scanning) {
                                val readings = withTimeout(45000) { current.readLive() }
                                if (generation != epoch) return@polling
                                val traces = _state.value.traces.toMutableMap()
                                readings.forEach { reading -> traces[reading.pid] = (traces[reading.pid].orEmpty() + reading.value).takeLast(30) }
                                _state.value = _state.value.copy(readings = readings, traces = traces,
                                    refreshedAt = System.currentTimeMillis())
                            }
                            delay(1200)
                        }
                    } catch (timeout: TimeoutCancellationException) { fail(generation, timeout) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) { fail(generation, error) }
                }
            } catch (timeout: TimeoutCancellationException) { fail(generation, timeout) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { fail(generation, error) }
        }
    }

    private suspend fun connectFirstAvailable(attempts: List<ObdDevice>): ObdConnectionInfo {
        for (device in attempts) {
            currentCoroutineContext().ensureActive()
            val candidate = dependencies.sessions.create(device)
            session = candidate
            try {
                return withTimeout(45000) { candidate.connect() }.also { activeDevice = device }
            } catch (error: Exception) {
                candidate.close()
                currentCoroutineContext().ensureActive()
                if (error is CancellationException && error !is TimeoutCancellationException) throw error
                if (device == attempts.last()) throw error
            }
        }
        error("Nie znaleziono adaptera.")
    }

    fun scan() {
        val current = session ?: return
        val info = _state.value.info ?: return
        if (_state.value.connection != ObdConnectionState.CONNECTED || _state.value.scanning || _state.value.saving) return
        val generation = epoch
        _state.value = _state.value.copy(scanning = true, error = null, scanError = null,
            currentReport = null, savedReportId = null, reportError = null)
        scanJob = viewModelScope.launch {
            try {
                val scan = withTimeout(45000) { current.scan() }
                if (generation == epoch) {
                    _state.value = _state.value.copy(scanning = false, currentReport = ObdReport(UUID.randomUUID().toString(),
                        carId, info.adapter, info.protocol, false, scan), savedReportId = null)
                }
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                if (generation != epoch) return@launch
                val device = activeDevice
                when {
                    error is TimeoutCancellationException || error is IOException -> {
                        // A timed-out stream may still contain a late reply. Reopen it once.
                        if (device != null) connect(device, recovering = true) else fail(generation, error)
                    }
                    error is CancellationException -> throw error
                    error is SecurityException -> fail(generation, error)
                    else -> _state.value = _state.value.copy(scanning = false,
                        scanError = "Nie udało się odczytać kodów. Powtórz skan.")
                }
            }
        }
    }

    fun saveReport() {
        val report = _state.value.currentReport ?: return
        if (_state.value.saving || _state.value.reportsLoading || _state.value.savedReportId == report.id) return
        _state.value = _state.value.copy(saving = true, reportError = null)
        viewModelScope.launch {
            try {
                dependencies.reports.save(report)
                _state.value = _state.value.copy(saving = false, savedReportId = report.id,
                    reports = (_state.value.reports.filterNot { it.id == report.id } + report).sortedByDescending { it.scan.capturedAt })
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { _state.value = _state.value.copy(saving = false, reportError = "Nie udało się zapisać raportu. Spróbuj ponownie.") }
        }
    }

    fun loadReports() {
        if (_state.value.saving) return
        reportsJob?.cancel()
        _state.value = _state.value.copy(reportsLoading = true, reportError = null)
        reportsJob = viewModelScope.launch {
            try {
                val reports = dependencies.reports.getReports(carId)
                _state.value = _state.value.copy(reports = reports, reportsLoading = false)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { _state.value = _state.value.copy(reportsLoading = false, reportError = "Nie udało się odczytać zapisanych raportów.") }
        }
    }

    fun disconnect() {
        epoch++
        session?.close()
        session = null
        activeDevice = null
        connectionJob?.cancel(); pollJob?.cancel(); scanJob?.cancel()
        _state.value = _state.value.copy(connection = ObdConnectionState.DISCONNECTED, scanning = false,
            devices = emptyList(), devicesSearched = false)
    }

    private fun fail(generation: Int, error: Exception) {
        if (generation != epoch) return
        disconnect()
        _state.value = _state.value.copy(error = message(error))
    }

    private fun message(error: Exception): String = when (error) {
        is TimeoutCancellationException -> "Adapter nie odpowiedział w wymaganym czasie. Sprawdź połączenie i zapłon, potem połącz ponownie."
        is SecurityException -> "Zezwól aplikacji na dostęp do urządzeń w pobliżu."
        is IOException -> "Nie udało się połączyć z autem. Sprawdź zapłon i zamknij inne aplikacje korzystające z adaptera."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Nie udało się odczytać danych OBD-II."
    }

    override fun onCleared() {
        stopDeviceScan()
        disconnect()
        super.onCleared()
    }

    companion object {
        const val DEVICE_SCAN_MILLIS = 20000L
    }

    class Factory(private val carId: String, private val dependencies: ObdDependencies) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ObdViewModel::class.java))
            return ObdViewModel(carId, dependencies) as T
        }
    }
}
