package com.example.carapp.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.*
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.carapp.domain.obd.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

/** Discover an unpaired adapter so Android can prompt for pairing on RFCOMM connect. */
@SuppressLint("MissingPermission")
internal fun discoverClassic(context: Context, adapter: BluetoothAdapter) = callbackFlow<ObdDevice> {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED) {
                close()
                return
            }
            val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                ?: return
            val name = intent.getStringExtra(BluetoothDevice.EXTRA_NAME) ?: device.name ?: return
            if (device.type != BluetoothDevice.DEVICE_TYPE_LE && ObdDevices.isLikelyObd(name)) {
                trySend(ObdDevice(device.address, name, link = ObdLink.CLASSIC))
            }
        }
    }
    val filter = IntentFilter(BluetoothDevice.ACTION_FOUND).apply {
        addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
    }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    var started = false
    try {
        started = adapter.startDiscovery()
        if (!started) close()
        awaitClose()
    } finally {
        context.unregisterReceiver(receiver)
        if (started) runCatching { adapter.cancelDiscovery() }
    }
}
