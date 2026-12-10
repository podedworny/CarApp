package com.example.carapp.obd

import com.example.carapp.domain.obd.*
import com.example.carapp.ui.obd.*
import kotlinx.coroutines.*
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

    @Test fun `demo scan stays labelled synthetic when saved and repeated save is ignored`() = runTest(dispatcher) {
        val repo = Reports()
        val session = Session()
        val model = model(repo, session)
        runCurrent()
        model.connect(null); runCurrent()
        assertEquals(ObdConnectionState.CONNECTED, model.state.value.connection)
        model.scan(); model.scan(); runCurrent()
        model.saveReport(); model.saveReport(); runCurrent()
        val saved = repo.items.single()
        assertEquals("car-a", saved.carId)
        assertTrue(saved.demo)
        assertEquals(saved.id, model.state.value.savedReportId)
        assertEquals(1, repo.saveCalls)
        model.disconnect(); runCurrent()
        assertTrue(session.closed)
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
    }
    @Test fun `failed report save keeps the scan and stable identity for retry`() = runTest(dispatcher) {
        val repo = Reports().apply { fail = true }
        val model = model(repo, Session())
        runCurrent(); model.connect(null); runCurrent(); model.scan(); runCurrent()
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
        runCurrent(); model.connect(null); runCurrent()
        assertEquals(ObdConnectionState.CONNECTING, model.state.value.connection)
        advanceTimeBy(45001); runCurrent()
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
        assertNotNull(model.state.value.error)
        assertTrue(session.closed)
    }
    @Test fun `leaving during connection prevents a late connected state`() = runTest(dispatcher) {
        val session = Session().apply { connectDelay = 5000 }
        val model = model(Reports(), session)
        runCurrent(); model.connect(null); runCurrent(); model.disconnect()
        advanceTimeBy(6000); runCurrent()
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
        assertTrue(session.closed)
    }
    @Test fun `poll failure does not leave the UI showing an active connection`() = runTest(dispatcher) {
        val session = Session().apply { failPoll = true }
        val model = model(Reports(), session)
        runCurrent(); model.connect(null); runCurrent()
        assertEquals(ObdConnectionState.DISCONNECTED, model.state.value.connection)
        assertNotNull(model.state.value.error)
        assertTrue(session.closed)
    }
    private fun model(repo: Reports, session: Session) = ObdViewModel("car-a", ObdDependencies(
        ObdDeviceProvider { emptyList() }, ObdSessionFactory { session }, repo))

    private class Session : ObdSession {
        var closed = false
        var connectDelay = 0L
        var failPoll = false
        override suspend fun connect(): ObdConnectionInfo {
            delay(connectDelay)
            return ObdConnectionInfo("Demo", "CAN", setOf(12), true)
        }
        override suspend fun readLive(): List<ObdReading> {
            check(!failPoll)
            return listOf(ObdReading(ObdPid.RPM, 900.0, 1000))
        }
        override suspend fun scan() = ObdScan(1000, listOf(DtcResult(DtcKind.CONFIRMED,
            DtcReadStatus.SUCCESS, listOf("P0133"))), listOf(ObdReading(ObdPid.RPM, 900.0, 1000)))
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
