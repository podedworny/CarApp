package com.example.carapp

import android.Manifest
import android.app.NotificationManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.carapp.domain.model.*
import com.example.carapp.domain.validation.ServiceDates
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneFeaturesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as CarApplication
    private val car = Car(brand = "Test", model = "Auto", year = 2010, mileage = 100, registration = "TEST")

    @Test fun launcherIconLoadsAndRenders() {
        val icon = app.packageManager.getApplicationIcon(app.packageName)
        if (Build.VERSION.SDK_INT >= 26) assertTrue(icon is android.graphics.drawable.AdaptiveIconDrawable)
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 192, 192)
        icon.draw(android.graphics.Canvas(bitmap))
        assertTrue(android.graphics.Color.green(bitmap.getPixel(96, 96)) > 200)
    }

    @Test fun importedPhotoSurvivesSourceDeletionAndIsRemovedWithCar() = runBlocking {
        val container = app.container
        container.carRepository.addCar(car)
        val folder = File(app.filesDir, "service-photos").apply { mkdirs() }
        val original = File.createTempFile("test", ".png", folder)
        try {
            val entry = ServiceEntry(carId = car.id, title = "Serwis", type = ServiceType.OTHER,
                dateMillis = ServiceDates.todayMillis(), mileage = 100, costMinor = null)
            container.serviceRepository.addEntry(entry)
            original.outputStream().use { Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.photos", original)
            container.photos.add(car.id, entry.id, uri)
            val copy = container.photos.list(car.id, entry.id).single()
            assertTrue(original.readBytes().contentEquals(copy.readBytes()))
            original.delete()
            assertTrue(copy.isFile)
            container.carRepository.deleteCar(car.id)
            assertFalse(copy.exists())
        } finally {
            original.delete()
            container.carRepository.deleteCar(car.id)
        }
    }

    @Test fun dueReminderAppearsInAndroidAndCompletionRemovesIt() = runBlocking {
        if (Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val container = app.container
        container.carRepository.addCar(car)
        val today = ServiceDates.todayMillis()
        val reminder = ServiceReminder(carId = car.id, title = "Ubezpieczenie OC", dueDateMillis = today)
        val tag = "${car.id}/${reminder.id}"
        val manager = app.getSystemService(NotificationManager::class.java)
        try {
            container.reminderRepository.saveReminder(reminder)
            // Exercise the preference listener, including asynchronous Android delivery.
            val active = kotlinx.coroutines.withTimeout(5000) {
                while (manager.activeNotifications.none { it.tag == tag }) kotlinx.coroutines.delay(50)
                manager.activeNotifications.single { it.tag == tag }
            }
            assertEquals("Ubezpieczenie OC", active.notification.extras.getCharSequence("android.title"))
            assertTrue(active.notification.extras.getCharSequence("android.text").toString().contains("dzisiaj"))
            container.reminderRepository.setCompleted(car.id, reminder.id, today)
            kotlinx.coroutines.withTimeout(5000) {
                while (manager.activeNotifications.any { it.tag == tag }) kotlinx.coroutines.delay(50)
            }
            app.notifications.sendTest()
            kotlinx.coroutines.withTimeout(5000) {
                while (manager.activeNotifications.none { it.tag == "test" }) kotlinx.coroutines.delay(50)
            }
            manager.cancel("test", 1)
        } finally { container.carRepository.deleteCar(car.id) }
    }
}
