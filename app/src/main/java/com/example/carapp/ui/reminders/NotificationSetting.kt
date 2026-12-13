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
import android.content.Context
import android.content.pm.PackageManager
import com.example.carapp.notifications.ReminderNotifications
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.carapp.CarApplication

@Composable
internal fun rememberNotificationRequest(): () -> Unit {
    val context = LocalContext.current
    val notifications = (context.applicationContext as CarApplication).notifications
    val preferences = context.getSharedPreferences("notification-settings", Context.MODE_PRIVATE)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) notifications.refresh()
    }
    return {
        if (Build.VERSION.SDK_INT >= 33 && !preferences.getBoolean("asked", false) &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            preferences.edit().putBoolean("asked", true).apply()
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else notifications.refresh()
    }
}

@Composable
internal fun NotificationSetting(showTest: Boolean = false) {
    val context = LocalContext.current
    val notifications = (context.applicationContext as CarApplication).notifications
    var enabled by remember { mutableStateOf(notifications.enabled()) }
    val request = rememberNotificationRequest()
    LifecycleResumeEffect(Unit) {
        enabled = notifications.enabled()
        if (enabled) notifications.refresh()
        onPauseOrDispose { }
    }
    if (enabled) {
        Text("Powiadomienia systemowe włączone", style = MaterialTheme.typography.bodySmall)
        if (showTest) TextButton(onClick = notifications::sendTest) { Text("Wyślij powiadomienie testowe") }
    } else TextButton(onClick = {
        val asked = context.getSharedPreferences("notification-settings", Context.MODE_PRIVATE).getBoolean("asked", false)
        if (Build.VERSION.SDK_INT >= 33 && !asked &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            request()
        } else if (Build.VERSION.SDK_INT >= 26 && context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) {
            context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderNotifications.CHANNEL))
        } else if (Build.VERSION.SDK_INT >= 26) {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        } else {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
    }) { Text("Włącz powiadomienia systemowe") }
}
