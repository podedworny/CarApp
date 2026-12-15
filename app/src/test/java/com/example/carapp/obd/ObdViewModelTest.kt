package com.example.carapp.obd

import com.example.carapp.domain.obd.*
import com.example.carapp.ui.obd.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObdViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun `scan saves a real report and repeated save is ignored`() = runTest(dispatcher) {
        val repo = Reports()
        val session = Session()
        val model = model(repo, session)
        runCurrent()
        model.connect(ObdDevice("AA", "Test")); runCurrent()
        assertEquals(ObdConnectionState.CONNECTED, model.state.value.connection)
        model.scan(); model.scan(); runCurrent()
        model.saveReport(); model.saveReport(); runCurrent()
        val saved = repo.items.single()
        assertEquals("car-a", saved.carId)
        assertFalse(saved.demo)
        assertEquals(saved.id, model.state.value.savedReportId)
        assertEquals(1, repo.saveCalls)
        model.disconnect(); runCurrent()
        assertTrue(session.closed)
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
    }
    @Test fun `failed report save keeps the scan and stable identity for retry`() = runTest(dispatcher) {
        val repo = Reports().apply { fail = true }
        val model = model(repo, Session())
        runCurrent(); model.connect(ObdDevice("AA", "Test")); runCurrent(); model.scan(); runCurrent()
        val id = model.state.value.currentReport!!.id
        model.saveReport(); runCurrent()
        assertNotNull(model.state.value.reportError)
        assertNull(model.state.value.savedReportId)
        repo.fail = false
        model.saveReport(); runCurrent()
        assertEquals(id, repo.items.single().id)
        model.disconnect(); runCurrent()
    }
    @Test fun `connection timeout resets state and closes session`() = runTest(dispatcher) {
        val session = Session().apply { connectDelay = 60000 }
        val model = model(Reports(), session)
        runCurrent(); model.connect(ObdDevice("AA", "Test")); runCurrent()
        assertEquals(ObdConnectionState.CONNECTING, model.state.value.connection)
        advanceTimeBy(45001); runCurrent()
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
        assertNotNull(model.state.value.error)
        assertTrue(session.closed)
    }
    @Test fun `leaving during connection prevents a late connected state`() = runTest(dispatcher) {
        val session = Session().apply { connectDelay = 5000 }
        val model = model(Reports(), session)
        runCurrent(); model.connect(ObdDevice("AA", "Test")); runCurrent(); model.disconnect()
        advanceTimeBy(6000); runCurrent()
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
        assertTrue(session.closed)
    }
    @Test fun `poll failure does not leave the UI showing an active connection`() = runTest(dispatcher) {
        val session = Session().apply { failPoll = true }
        val model = model(Reports(), session)
        runCurrent(); model.connect(ObdDevice("AA", "Test")); runCurrent()
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
        assertNotNull(model.state.value.error)
        assertTrue(session.closed)
    }
    @Test fun `device scan publishes discovered devices and stops after timeout`() = runTest(dispatcher) {
        val model = model(Reports(), Session(), ObdDeviceScanner {
            flow {
                emit(listOf(ObdDevice("AA:BB:CC:DD:EE:FF", "OBDII", -50)))
                awaitCancellation()
            }
        })
        runCurrent()
        model.startDeviceScan(); runCurrent()
        assertTrue(model.state.value.deviceScanning)
        assertEquals(1, model.state.value.devices.size)
        assertEquals("OBDII", model.state.value.devices.single().name)
        advanceTimeBy(ObdViewModel.DEVICE_SCAN_MILLIS + 1); runCurrent()
        assertFalse(model.state.value.deviceScanning)
        assertEquals(ObdConnectionState.CONNECTED, model.state.value.connection)
        model.disconnect()
    }
    @Test fun `connecting stops active device scan`() = runTest(dispatcher) {
        var stopped = false
        val model = model(Reports(), Session(), ObdDeviceScanner {
            flow {
                emit(listOf(ObdDevice("AA:BB:CC:DD:EE:FF", "OBDII", -50)))
                try {
                    awaitCancellation()
                } finally {
                    stopped = true
                }
            }
        })
        runCurrent()
        model.startDeviceScan(); runCurrent()
        model.connect(ObdDevice("AA", "Test")); runCurrent()
        assertTrue(stopped)
        assertFalse(model.state.value.deviceScanning)
        assertEquals(ObdConnectionState.CONNECTED, model.state.value.connection)
        model.disconnect(); runCurrent()
    }
    @Test fun `scanner error sets deviceError and stops scanning`() = runTest(dispatcher) {
        val model = model(Reports(), Session(), ObdDeviceScanner {
            flow { throw IllegalStateException("Włącz Bluetooth, aby wyszukać adapter.") }
        })
        runCurrent()
        model.startDeviceScan(); runCurrent()
        assertEquals("Włącz Bluetooth, aby wyszukać adapter.", model.state.value.deviceError)
        assertFalse(model.state.value.deviceScanning)
    }
    @Test fun `restarting device scan after stop keeps second scan active`() = runTest(dispatcher) {
        val model = model(Reports(), Session(), ObdDeviceScanner {
            flow {
                emit(listOf(ObdDevice("AA:BB:CC:DD:EE:FF", "OBDII", -55)))
                awaitCancellation()
            }
        })
        runCurrent()
        model.startDeviceScan(); runCurrent()
        model.stopDeviceScan(); runCurrent()
        assertFalse(model.state.value.deviceScanning)
        model.startDeviceScan(); runCurrent()
        assertTrue(model.state.value.deviceScanning)
        model.stopDeviceScan(); runCurrent()
    }
    @Test fun `dual adapter falls back automatically and ignores nearby headphones`() = runTest(dispatcher) {
        val attempts = mutableListOf<ObdLink>()
        val devices = listOf(ObdDevice("AA", "Android-Vlink", link = ObdLink.CLASSIC),
            ObdDevice("BB", "IOS-Vlink"), ObdDevice("CC", "Headphones"))
        val vm = ObdViewModel("car", ObdDependencies(ObdDeviceScanner { flow { emit(devices) } },
            ObdSessionFactory { device ->
                attempts += device.link
                Session().apply { connectDelay = if (device.link == ObdLink.CLASSIC) 60000 else 0 }
            }, Reports()))
        vm.startDeviceScan()
        advanceTimeBy(45001)
        assertEquals(listOf(ObdLink.CLASSIC, ObdLink.BLE), attempts)
        assertEquals(ObdConnectionState.CONNECTED, vm.state.value.connection)
        vm.disconnect()
    }

    @Test fun `two different adapters require a choice`() = runTest(dispatcher) {
        val vm = model(Reports(), Session(), ObdDeviceScanner {
            flow { emit(listOf(ObdDevice("AA", "OBDII"), ObdDevice("BB", "Vgate"))) }
        })
        vm.startDeviceScan()
        runCurrent()
        assertEquals(2, vm.state.value.devices.size)
        assertEquals(ObdConnectionState.DISCONNECTED, vm.state.value.connection)
    }

    @Test fun `lost stream during scan reopens the same device once without inventing a report`() = runTest(dispatcher) {
        val device = ObdDevice("AA", "Test")
        val attempts = mutableListOf<ObdDevice>()
        val first = Session().apply { failScan = true }
        val vm = ObdViewModel("car", ObdDependencies(ObdDeviceScanner { emptyFlow() },
            ObdSessionFactory {
                attempts += it
                if (attempts.size == 1) first else Session()
            }, Reports()))
        vm.connect(device)
        runCurrent()
        vm.scan()
        runCurrent()
        assertTrue(first.closed)
        assertEquals(listOf(device, device), attempts)
        assertEquals(ObdConnectionState.CONNECTED, vm.state.value.connection)
        assertNull(vm.state.value.currentReport)
        assertNotNull(vm.state.value.scanError)
        vm.scan()
        runCurrent()
        assertNotNull(vm.state.value.currentReport)
        vm.disconnect()
    }

    private fun model(
        repo: Reports,
        session: Session,
        scanner: ObdDeviceScanner = ObdDeviceScanner { emptyFlow() }
    ) = ObdViewModel("car-a", ObdDependencies(scanner, ObdSessionFactory { session }, repo))

    private class Session : ObdSession {
        var closed = false
        var connectDelay = 0L
        var failPoll = false
        var failScan = false
        override suspend fun connect(): ObdConnectionInfo {
            delay(connectDelay)
            return ObdConnectionInfo("Test", "CAN", setOf(12))
        }
        override suspend fun readLive(): List<ObdReading> {
            check(!failPoll)
            return listOf(ObdReading(ObdPid.RPM, 900.0, 1000))
        }
        override suspend fun scan(): ObdScan {
            if (failScan) throw java.io.IOException()
            return ObdScan(1000, listOf(DtcResult(DtcKind.CONFIRMED,
                DtcReadStatus.SUCCESS, listOf("P0133"))), listOf(ObdReading(ObdPid.RPM, 900.0, 1000)))
        }
        override fun close() { closed = true }
    }
    private class Reports : ObdReportRepository {
        val items = mutableListOf<ObdReport>()
        var fail = false
        var saveCalls = 0
        override suspend fun getReports(carId: String) = items.filter { it.carId == carId }
        override suspend fun save(report: ObdReport) {
            saveCalls++; check(!fail)
            items.removeAll { it.id == report.id }; items += report
        }
    }
}
