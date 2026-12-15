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
import kotlinx.coroutines.flow.flowOf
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

    @Test fun oneButtonConnectsAndOpensRealReportFlow() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            automation.grantRuntimePermission(context.packageName, android.Manifest.permission.BLUETOOTH_SCAN)
            automation.grantRuntimePermission(context.packageName, android.Manifest.permission.BLUETOOTH_CONNECT)
        } else automation.grantRuntimePermission(context.packageName, android.Manifest.permission.ACCESS_FINE_LOCATION)
        if (android.os.Build.VERSION.SDK_INT >= 37) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName, android.Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
        runBlocking { cars.addCar(car) }
        val dependencies = ObdDependencies(ObdDeviceScanner { flowOf(listOf(ObdDevice.wifi)) },
            ObdSessionFactory { Elm327Session(TestElmTransport(), it.name) }, reports)
        compose.setContent {
            CarAppTheme { Surface(Modifier.fillMaxSize()) {
                VehicleRoute(car, LocalServiceRepository(storage), cars, LocalReminderRepository(storage),
                    LocalExpenseRepository(storage), onBack = {}, onDelete = {}, obdDependencies = dependencies)
            } }
        }
        scrollTo("Diagnostyka OBD-II").performClick()
        listOf("BLE", "BT 3.0", "Wi-Fi", "192.168.0.10", "35000").forEach {
            compose.onNodeWithText(it).assertDoesNotExist()
        }
        scrollTo("Połącz z autem").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Połączono ze sterownikiem").fetchSemanticsNodes().isNotEmpty() }
        scrollTo("Obroty silnika").assertIsDisplayed()
        compose.waitUntil(5000) { compose.onAllNodesWithText("83").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("Licznik auta · 90000 km · bez zapisu").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(85000, runBlocking { cars.getCars().single().mileage })
        scrollTo("Przypisz VIN do auta").performClick()
        compose.onNodeWithText("Przypisz VIN").performClick()
        compose.waitUntil(10000) { runBlocking { cars.getCars().single().mileage == 90000 } }
        assertEquals("1D4GP00R55B123456", runBlocking { cars.getCars().single().vin })
        compose.onNodeWithText("Napięcie sterownika").assertDoesNotExist()
        compose.onAllNodesWithText("Ostatnie odświeżenie", substring = true).assertCountEquals(1)
        scrollTo("Brak odczytu").assertIsDisplayed()
        scrollTo("Dane na żywo")
        capture("obd-live")
        compose.onNodeWithText("Przepływ powietrza").assertDoesNotExist()
        scrollTo("Powietrze i dolot").performClick()
        scrollTo("Przepływ powietrza").assertIsDisplayed()
        scrollTo("Skan błędów").performClick()
        scrollTo("Skanuj kody błędów").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("P0133").fetchSemanticsNodes().isNotEmpty() }
        scrollTo("P0133").assertIsDisplayed()
        scrollTo("Zapisz raport przy pojeździe").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Raport zapisany").fetchSemanticsNodes().isNotEmpty() }
        val persisted = runBlocking { reports.getReports(car.id).single() }
        assertFalse(persisted.demo)
        assertEquals(DtcReadStatus.INCOMPLETE, persisted.scan.results.last().status)
        assertEquals(listOf("P0133", "P0300"), persisted.scan.results.first().codes)
        assertTrue(persisted.scan.readings.isNotEmpty())
        compose.onNodeWithContentDescription("Wróć: Dane na żywo").performClick()
        scrollTo("Połączono ze sterownikiem").assertIsDisplayed()
        scrollTo("Rozłącz").performClick()
        scrollTo("Połącz z autem").performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("VIN zgodny", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Przypisz VIN do auta").assertDoesNotExist()
        compose.onNodeWithContentDescription("Powrót do pojazdu").performClick()
        scrollTo("Diagnostyka OBD-II").performClick()
        scrollTo("Raporty").performClick()
        scrollTo("Historia diagnostyki").assertIsDisplayed()
        scrollTo("Pokaż szczegóły raportu").performClick()
        scrollTo("P0133").assertIsDisplayed()
        compose.onNodeWithText("Adapter niepołączony").assertExists()
        capture("obd-report")
    }
    @Test fun vinBindingSurvivesEditsAndGuardsMileageAcrossGarage() = runBlocking {
        val other = car.copy(id = "other", registration = "OTHER")
        val vin = "1D4GP00R55B123456"
        cars.addCar(car)
        cars.addCar(other)
        assertTrue(runCatching { cars.updateMileage(car.id, 95000, vin) }.isFailure)
        cars.bindVin(car.id, vin)
        cars.updateCar(car.copy(year = 2011))
        assertTrue(runCatching { cars.bindVin(other.id, vin) }.isFailure)
        assertTrue(runCatching { cars.bindVin(car.id, "1D4GP00R55B123457") }.isFailure)
        assertTrue(runCatching { cars.updateMileage(other.id, 95000, vin) }.isFailure)
        assertTrue(runCatching { cars.updateMileage(car.id, 95000, "1D4GP00R55B123457") }.isFailure)
        assertEquals(85000, cars.getCars().single { it.id == other.id }.mileage)
        assertEquals(90000, LocalCarRepository(storage).updateMileage(car.id, 90000, vin).mileage)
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
