package com.example.carapp.ui.obd

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.ObdDependencies
import com.example.carapp.domain.obd.ObdPid

@Composable
fun ObdRoute(car: Car, dependencies: ObdDependencies, garageCars: List<Car>,
             onBindVin: (String) -> Unit, onMileage: (String, Int) -> Unit,
             mileageError: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val model: ObdViewModel = viewModel(key = "obd:${car.id}", factory = ObdViewModel.Factory(car.id, dependencies))
    val state by model.state.collectAsStateWithLifecycle()
    val mileage = state.readings.firstOrNull { it.pid == ObdPid.ODOMETER }?.value?.toInt()
    val vin = state.info?.vin
    val otherCar = garageCars.firstOrNull { vin != null && it.vin == vin && it.id != car.id }
    LaunchedEffect(state.connection, mileage, vin, car.vin, otherCar?.id) {
        if (state.connection == ObdConnectionState.CONNECTED && mileage != null &&
            vin != null && car.vin == vin && otherCar == null) {
            onMileage(vin, mileage)
        }
    }
    val context = LocalContext.current
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    val bluetoothAdapter = remember { context.getSystemService(BluetoothManager::class.java)?.adapter }
    val permissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            } else add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 37) add(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) ==
        PackageManager.PERMISSION_GRANTED

    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.startDeviceScan()
    }
    fun startSearch() {
        val canEnable = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)
        if (canEnable && bluetoothAdapter?.isEnabled == false) {
            runCatching { enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                .onFailure { model.startDeviceScan() }
        } else model.startDeviceScan()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        startSearch()
    }
    fun requestScan() {
        val missing = permissions.filterNot(::granted)
        if (missing.isEmpty()) startSearch() else permission.launch(missing.toTypedArray())
    }

    DisposableEffect(model, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                model.disconnect()
                model.stopDeviceScan()
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            model.disconnect()
            model.stopDeviceScan()
        }
    }
    ObdScreen(
        car = car,
        state = state,
        mileageError = mileageError,
        otherCar = otherCar,
        onBindVin = onBindVin,
        onBack = { model.disconnect(); model.stopDeviceScan(); onBack() },
        onScanDevices = ::requestScan,
        onStopDeviceScan = model::stopDeviceScan,
        onConnect = model::connect,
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
