package com.example.carapp.data.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import com.example.carapp.domain.obd.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withTimeoutOrNull

class AdapterScanner(private val context: Context) : ObdDeviceScanner {
    private val ble = BleObdScanner(context)
    private val manager = context.getSystemService(BluetoothManager::class.java)

    private fun granted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override fun scan(): Flow<List<ObdDevice>> = flow {
        val available = mutableListOf<ObdDevice>()
        val wifi = ObdDevice.wifi
        if ((Build.VERSION.SDK_INT < 37 || granted(Manifest.permission.ACCESS_LOCAL_NETWORK)) &&
            adapterNetwork(context, wifi.address) != null) available.add(wifi)

        val adapter = manager?.adapter
        val canConnect = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)
        val canScan = if (Build.VERSION.SDK_INT >= 31) granted(Manifest.permission.BLUETOOTH_SCAN)
            else granted(Manifest.permission.ACCESS_FINE_LOCATION) &&
                LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))
        var problem: String? = null
        if (adapter != null && canConnect && adapter.isEnabled) {
            available += adapter.bondedDevices.filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
                .map { ObdDevice(it.address, it.name.orEmpty(), link = ObdLink.CLASSIC) }
            if (canScan) {
                var nearby = emptyList<ObdDevice>()
                withTimeoutOrNull(4500) {
                    ble.scan().catch { problem = it.message }.collect { nearby = it }
                }
                available += nearby
                if (available.none { it.link == ObdLink.WIFI } && ObdDevices.candidates(available).isEmpty()) {
                    withTimeoutOrNull(13000) {
                        discoverClassic(context, adapter).catch { problem = it.message }.collect { available += it }
                    }
                }
            } else problem = if (Build.VERSION.SDK_INT < 31) "Włącz lokalizację, żeby telefon mógł znaleźć adapter."
                else "Zezwól na wyszukiwanie urządzeń w pobliżu."
        } else problem = if (!canConnect) "Zezwól na dostęp do urządzeń w pobliżu."
            else "Włącz Bluetooth lub połącz telefon z siecią adaptera."

        if (problem != null && available.none { it.link == ObdLink.WIFI } &&
            ObdDevices.candidates(available).isEmpty()) error(requireNotNull(problem))
        emit(available)
    }.flowOn(Dispatchers.IO)
}
