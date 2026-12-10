package com.example.carapp.ui.obd

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.ObdDependencies

@Composable
fun ObdRoute(car: Car, dependencies: ObdDependencies, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val model: ObdViewModel = viewModel(key = "obd:${car.id}", factory = ObdViewModel.Factory(car.id, dependencies))
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    val bluetoothAdapter = remember { context.getSystemService(BluetoothManager::class.java)?.adapter }
    val blePermissions = remember {
        if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasPermissions() = blePermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun locationReady() = Build.VERSION.SDK_INT >= 31 ||
        (context.getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) } == true)

    fun startIfReady() {
        if (locationReady()) model.startDeviceScan()
        else model.bluetoothProblem("Włącz lokalizację w telefonie – Android 11 i starsze wymagają jej do wyszukiwania urządzeń Bluetooth LE.")
    }

    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (bluetoothAdapter?.isEnabled == true) startIfReady()
        else model.bluetoothProblem("Bluetooth jest wyłączony. Włącz go, aby wyszukać adapter.")
    }

    fun continueScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            model.bluetoothProblem("Ten telefon nie obsługuje Bluetooth Low Energy.")
            return
        }
        if (!adapter.isEnabled) {
            runCatching { enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                .onFailure { model.bluetoothProblem("Bluetooth jest wyłączony. Włącz go, aby wyszukać adapter.") }
            return
        }
        startIfReady()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) continueScan()
        else model.bluetoothProblem(
            if (Build.VERSION.SDK_INT >= 31)
                "Brak dostępu do Bluetooth. Nadaj uprawnienie „Urządzenia w pobliżu” w ustawieniach aplikacji."
            else
                "Wyszukiwanie urządzeń Bluetooth LE na tym Androidzie wymaga uprawnienia lokalizacji. Nadaj je w ustawieniach aplikacji."
        )
    }

    fun requestScan() {
        if (hasPermissions()) continueScan() else permission.launch(blePermissions)
    }

    DisposableEffect(model, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                model.disconnect()
                model.stopDeviceScan()
            }
            if (event == Lifecycle.Event.ON_START && hasPermissions() && bluetoothAdapter?.isEnabled == true && locationReady()) {
                model.autoScan()
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            model.disconnect()
            model.stopDeviceScan()
        }
    }
    BackHandler { model.disconnect(); model.stopDeviceScan(); onBack() }
    ObdScreen(
        car = car,
        state = state,
        onBack = { model.disconnect(); model.stopDeviceScan(); onBack() },
        onScanDevices = ::requestScan,
        onStopDeviceScan = model::stopDeviceScan,
        onConnect = { if (hasPermissions()) model.connect(it) else requestScan() },
        onDemo = { model.connect(null) },
        onDisconnect = model::disconnect,
        onScan = model::scan,
        onSave = model::saveReport,
        onReloadReports = model::loadReports,
        onAppSettings = {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        },
        onShare = { report ->
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Raport OBD-II · ${car.brand} ${car.model}")
                putExtra(Intent.EXTRA_TEXT, report.shareText(car))
            }, "Udostępnij raport"))
        },
        modifier = modifier
    )
}
