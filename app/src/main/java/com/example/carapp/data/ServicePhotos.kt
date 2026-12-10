package com.example.carapp.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import org.json.JSONArray
import java.io.File
import java.util.UUID

/** Private copies survive gallery cleanup and never require a permanent media permission. */
class ServicePhotos(private val context: Context, private val storage: LocalGarageStorage) {
    private fun directory(car: String, entry: String) = File(storage.photoDirectory(car), UUID.nameUUIDFromBytes(entry.toByteArray()).toString())

    suspend fun list(car: String, entry: String) = storage.access {
        directory(car, entry).listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }.sortedBy { it.lastModified() }
    }

    suspend fun add(car: String, entry: String, source: Uri) = storage.access { prefs ->
        val entries = JSONArray(prefs.getString(LocalGarageStorage.serviceKey(car), "[]"))
        check((0 until entries.length()).any { entries.getJSONObject(it).getString("id") == entry })
        val resolver = context.contentResolver
        val folder = directory(car, entry).apply { mkdirs() }
        val tmp = File.createTempFile(".import", ".tmp", folder)
        try {
            require(source.scheme == "content")
            checkNotNull(resolver.openInputStream(source)).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0)
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(bounds.outMimeType) ?: error("Unknown image")
            check(tmp.renameTo(File(folder, "${UUID.randomUUID()}.$ext")))
        } finally {
            tmp.delete()
        }
    }
}
