package com.example.carapp.ui.reminders

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.carapp.CarApplication

@Composable
internal fun NotificationSetting() {
    val context = LocalContext.current
    val notifications = (context.applicationContext as CarApplication).notifications
    var enabled by remember { mutableStateOf(notifications.enabled()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        enabled = notifications.enabled()
        if (enabled) notifications.refresh()
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        enabled = notifications.enabled()
        if (enabled) notifications.refresh()
    }
    if (enabled) Text("Powiadomienia systemowe włączone", style = MaterialTheme.typography.bodySmall)
    else TextButton(onClick = {
        if (Build.VERSION.SDK_INT >= 33 && !requested && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requested = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
    }) { Text("Włącz powiadomienia systemowe") }
}
