package com.example.carapp.ui.service

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.example.carapp.CarApplication
import com.example.carapp.domain.model.ServiceEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun ServicePhotosRow(entry: ServiceEntry) {
    val context = LocalContext.current
    val store = (context.applicationContext as CarApplication).container.photos
    val scope = rememberCoroutineScope()
    var files by remember(entry.id) { mutableStateOf(emptyList<File>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(entry.id) { files = store.list(entry.carId, entry.id) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            error = null
            try {
                store.add(entry.carId, entry.id, uri)
                files = store.list(entry.carId, entry.id)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = "Nie udało się dodać zdjęcia. Wybierz obraz ponownie." }
            finally { busy = false }
        }
    }
    files.forEachIndexed { index, file ->
        TextButton(onClick = {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, context.contentResolver.getType(uri))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (_: android.content.ActivityNotFoundException) { error = "Brak aplikacji do otwierania zdjęć." }
        }) { Text("Otwórz zdjęcie ${index + 1}") }
    }
    OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !busy) {
        Text(if (busy) "Dodawanie zdjęcia…" else "Dodaj zdjęcie faktury lub paragonu")
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
