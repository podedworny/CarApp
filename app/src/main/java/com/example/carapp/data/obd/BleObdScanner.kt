package com.example.carapp.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.example.carapp.domain.obd.ObdDevice
import com.example.carapp.domain.obd.ObdDeviceScanner
import com.example.carapp.domain.obd.ObdDevices
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class BleObdScanner(context: Context) : ObdDeviceScanner {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(BluetoothManager::class.java)

    @SuppressLint("MissingPermission") // ObdRoute requests BLUETOOTH_SCAN / ACCESS_FINE_LOCATION before scanning.
    override fun scan(): Flow<List<ObdDevice>> = callbackFlow {
        val adapter = manager?.adapter ?: throw IllegalStateException("Ten telefon nie ma Bluetooth.")
        check(adapter.isEnabled) { "Włącz Bluetooth, aby wyszukać adapter." }
        val scanner = adapter.bluetoothLeScanner ?: error("Bluetooth Low Energy jest niedostępny.")

        val found = LinkedHashMap<String, ObdDevice>()

        fun record(result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: runCatching { device.name }.getOrNull()
            val advertisesKnown = result.scanRecord?.serviceUuids
                ?.any { it.uuid in BleObdProfiles.ADVERTISED_SERVICES } == true
            if (name.isNullOrBlank() && !advertisesKnown) return
            val displayName = name?.takeIf { it.isNotBlank() } ?: "Adapter OBD (BLE)"
            val snapshot = synchronized(found) {
                found[device.address] = ObdDevice(device.address, displayName, result.rssi)
                ObdDevices.sorted(found.values)
            }
            trySend(snapshot)
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                record(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach(::record)
            }

            override fun onScanFailed(errorCode: Int) {
                close(
                    IllegalStateException(
                        "Nie udało się rozpocząć wyszukiwania (kod $errorCode). Wyłącz i włącz Bluetooth, potem spróbuj ponownie."
                    )
                )
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, callback)

        awaitClose {
            runCatching { scanner.stopScan(callback) }
        }
    }
}
