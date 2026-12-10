package com.example.carapp.ui.obd

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
    fun hasPermission() = Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(context,
        Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.refreshDevices() else model.permissionDenied()
    }
    fun requestDevices() {
        if (hasPermission()) model.refreshDevices() else if (Build.VERSION.SDK_INT >= 31) permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }
    LaunchedEffect(model) { if (hasPermission()) model.refreshDevices() }
    DisposableEffect(model, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) model.disconnect()
            if (event == Lifecycle.Event.ON_START && hasPermission()) model.refreshDevices()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer); model.disconnect() }
    }
    BackHandler { model.disconnect(); onBack() }
    ObdScreen(car, state, onBack = { model.disconnect(); onBack() }, onRefreshDevices = ::requestDevices,
        onConnect = { if (hasPermission()) model.connect(it) else requestDevices() },
        onDemo = { model.connect(null) }, onDisconnect = model::disconnect,
        onScan = model::scan, onSave = model::saveReport, onReloadReports = model::loadReports,
        onBluetoothSettings = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        onAppSettings = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) },
        onShare = { report ->
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Raport OBD-II · ${car.brand} ${car.model}")
                putExtra(Intent.EXTRA_TEXT, report.shareText(car))
            }, "Udostępnij raport"))
        }, modifier = modifier)
}
