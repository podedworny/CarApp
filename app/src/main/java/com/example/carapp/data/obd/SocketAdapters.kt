package com.example.carapp.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.InetAddress
import com.example.carapp.domain.obd.ObdTransport
import java.io.IOException
import java.net.InetSocketAddress
import java.util.UUID

private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

@SuppressLint("MissingPermission")
fun classicTransport(context: Context, address: String): ObdTransport = StreamElmTransport(
    open = {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: error("Bluetooth jest niedostępny.")
        adapter.getRemoteDevice(address).createRfcommSocketToServiceRecord(spp)
    },
    establish = { socket ->
        try {
            socket.connect()
        } catch (error: IOException) {
            throw IOException("Brak połączenia Bluetooth Classic. Sprawdź parowanie i zamknij inne aplikacje OBD.", error)
        }
    },
    input = { it.inputStream },
    output = { it.outputStream }
)

@Suppress("DEPRECATION")
internal fun adapterNetwork(context: Context, address: String): android.net.Network? {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val host = InetAddress.getByName(address)
    return manager.allNetworks.firstOrNull { network ->
        val capabilities = manager.getNetworkCapabilities(network) ?: return@firstOrNull false
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            manager.getLinkProperties(network)?.routes?.any {
                !it.isDefaultRoute && it.destination.contains(host)
            } == true
    }
}

fun wifiTransport(context: Context, address: String): ObdTransport = StreamElmTransport(
    open = {
        val wifi = adapterNetwork(context, address) ?: error("Połącz telefon z siecią adaptera.")
        wifi.socketFactory.createSocket()
    },
    establish = { socket ->
        try {
            socket.connect(InetSocketAddress(address, 35000), 2500)
            socket.tcpNoDelay = true
        } catch (error: IOException) {
            throw IOException("Nie udało się połączyć z adapterem. Sprawdź, czy telefon jest w jego sieci.", error)
        }
    },
    input = { it.inputStream },
    output = { it.outputStream }
)
