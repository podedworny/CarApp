package com.example.carapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.carapp.data.LocalCarRepository
import com.example.carapp.data.LocalGarageStorage
import com.example.carapp.data.obd.LocalObdReportRepository
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.obd.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ObdReportRepositoryInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-obd-reports-${UUID.randomUUID()}"
    private val storage = LocalGarageStorage(context, preferenceName = name)
    private val cars = LocalCarRepository(storage)
    private val reports = LocalObdReportRepository(storage)
    private val car = Car(id = "car-a", brand = "Toyota", model = "Corolla", year = 2010, mileage = 85000, registration = "TEST")
    @After fun cleanup() { context.deleteSharedPreferences(name) }

    @Test fun roundTripKeepsCodesMissingModesReadingsAndDemoLabel() = runBlocking {
        cars.addCar(car)
        cars.addCar(car.copy(id = "car-b"))
        val report = report()
        reports.save(report)
        reports.save(report)
        val reopened = LocalObdReportRepository(LocalGarageStorage(context, preferenceName = name))
        assertEquals(listOf(report), reopened.getReports(car.id))
        assertTrue(reopened.getReports("car-b").isEmpty())
        assertEquals(DtcReadStatus.NO_DATA, reopened.getReports(car.id).single().scan.results.last().status)
    }
    @Test fun deletingVehicleRemovesOnlyItsReportsAndRejectsOrphanWrites() = runBlocking {
        cars.addCar(car)
        cars.addCar(car.copy(id = "car-b"))
        reports.save(report())
        val other = report().copy(id = "other", carId = "car-b", demo = false)
        reports.save(other)
        cars.deleteCar(car.id)
        assertTrue(reports.getReports(car.id).isEmpty())
        assertEquals(listOf(other), reports.getReports("car-b"))
        assertTrue(runCatching { reports.save(report()) }.isFailure)
    }
    private fun report() = ObdReport("stable-id", car.id, "Demo ELM327", "CAN", true,
        ObdScan(1000, listOf(DtcResult(DtcKind.CONFIRMED, DtcReadStatus.SUCCESS, listOf("P0133")),
            DtcResult(DtcKind.PENDING, DtcReadStatus.NO_DATA, emptyList())), listOf(ObdReading(ObdPid.RPM, 2000.0, 900))))
}
