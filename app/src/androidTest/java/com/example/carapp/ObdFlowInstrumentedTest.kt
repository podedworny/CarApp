package com.example.carapp

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.carapp.data.*
import com.example.carapp.data.obd.*
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.*
import com.example.carapp.ui.theme.CarAppTheme
import com.example.carapp.ui.vehicle.VehicleRoute
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ObdFlowInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-obd-flow-${UUID.randomUUID()}"
    private val storage = LocalGarageStorage(context, preferenceName = name)
    private val cars = LocalCarRepository(storage)
    private val reports = LocalObdReportRepository(storage)
    private val car = Car(id = "car-obd", brand = "Toyota", model = "Corolla", year = 2010, mileage = 85000, registration = "TEST")
    @After fun cleanup() { context.deleteSharedPreferences(name) }

    @Test fun demoCanScanSaveAndReopenReportWithoutBluetoothPermission() {
        runBlocking { cars.addCar(car) }
        val dependencies = ObdDependencies(ObdDeviceScanner { emptyFlow() },
            ObdSessionFactory { Elm327Session(DemoElmTransport(), "Demo ELM327", demo = true) }, reports)
        compose.setContent {
            CarAppTheme { Surface(Modifier.fillMaxSize()) {
                VehicleRoute(car, LocalServiceRepository(storage), cars, LocalReminderRepository(storage),
                    LocalExpenseRepository(storage), onBack = {}, onDelete = {}, obdDependencies = dependencies)
            } }
        }
        scrollTo("Diagnostyka OBD-II").performClick()
        scrollTo("Wypróbuj dane demonstracyjne").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Tryb demonstracyjny").fetchSemanticsNodes().isNotEmpty() }
        scrollTo("Obroty silnika").assertIsDisplayed()
        compose.waitUntil(5000) { compose.onAllNodesWithText("83").fetchSemanticsNodes().isNotEmpty() }
        capture("obd-live")
        scrollTo("Skan błędów").performClick()
        scrollTo("Skanuj kody błędów").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("P0133").fetchSemanticsNodes().isNotEmpty() }
        scrollTo("P0133").assertIsDisplayed()
        scrollTo("Zapisz raport przy pojeździe").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Raport zapisany").fetchSemanticsNodes().isNotEmpty() }
        val persisted = runBlocking { reports.getReports(car.id).single() }
        assertTrue(persisted.demo)
        assertEquals(listOf("P0133", "P0300"), persisted.scan.results.first().codes)
        assertTrue(persisted.scan.readings.isNotEmpty())
        compose.onNodeWithContentDescription("Powrót do pojazdu").performClick()
        scrollTo("Diagnostyka OBD-II").performClick()
        scrollTo("Raporty").performClick()
        scrollTo("Historia diagnostyki").assertIsDisplayed()
        scrollTo("Pokaż szczegóły raportu").performClick()
        scrollTo("P0133").assertIsDisplayed()
        compose.onNodeWithText("Adapter niepołączony").assertExists()
        capture("obd-report")
    }
    private fun scrollTo(text: String): SemanticsNodeInteraction {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        return compose.onNodeWithText(text)
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        val output = File(context.getExternalFilesDir(null), "ui-review/$name.png")
        output.parentFile!!.mkdirs()
        output.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("mkdir -p /data/local/tmp/carapp-ui-review")).use { it.readBytes() }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("cp ${output.absolutePath} /data/local/tmp/carapp-ui-review/$name.png")).use { it.readBytes() }
    }
}
