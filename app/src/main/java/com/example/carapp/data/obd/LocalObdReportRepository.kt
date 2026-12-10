package com.example.carapp.data.obd

import com.example.carapp.data.LocalGarageStorage
import com.example.carapp.domain.obd.*
import org.json.JSONArray
import org.json.JSONObject

class LocalObdReportRepository(private val storage: LocalGarageStorage) : ObdReportRepository {
    override suspend fun getReports(carId: String): List<ObdReport> = storage.access { preferences ->
        decode(preferences.getString(LocalGarageStorage.obdKey(carId), "[]"), carId)
    }
    override suspend fun save(report: ObdReport): Unit = storage.access { preferences ->
        val cars = JSONArray(preferences.getString("cars", "[]"))
        check((0 until cars.length()).any { cars.getJSONObject(it).getString("id") == report.carId }) { "Samochód już nie istnieje." }
        val key = LocalGarageStorage.obdKey(report.carId)
        val reports = decode(preferences.getString(key, "[]"), report.carId).filterNot { it.id == report.id } + report
        val encoded = JSONArray().apply {
            reports.forEach { item ->
                put(JSONObject().put("id", item.id).put("adapter", item.adapter).put("protocol", item.protocol)
                    .put("demo", item.demo).put("at", item.scan.capturedAt)
                    .put("results", JSONArray().apply {
                        item.scan.results.forEach { result -> put(JSONObject().put("kind", result.kind.name)
                            .put("status", result.status.name).put("codes", JSONArray(result.codes))) }
                    }).put("readings", JSONArray().apply {
                        item.scan.readings.forEach { reading -> put(JSONObject().put("pid", reading.pid.name)
                            .put("value", reading.value).put("at", reading.capturedAt)) }
                    }))
            }
        }
        check(preferences.edit().putString(key, encoded.toString()).commit()) { "Nie udało się zapisać raportu." }
    }
    private fun decode(raw: String?, carId: String): List<ObdReport> {
        val array = JSONArray(raw)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val results = item.getJSONArray("results")
            val readings = item.getJSONArray("readings")
            ObdReport(item.getString("id"), carId, item.getString("adapter"), item.getString("protocol"), item.getBoolean("demo"),
                ObdScan(item.getLong("at"), List(results.length()) { i ->
                    val result = results.getJSONObject(i)
                    val codes = result.getJSONArray("codes")
                    DtcResult(DtcKind.valueOf(result.getString("kind")), DtcReadStatus.valueOf(result.getString("status")),
                        List(codes.length()) { codes.getString(it) })
                }, List(readings.length()) { i ->
                    val reading = readings.getJSONObject(i)
                    ObdReading(ObdPid.valueOf(reading.getString("pid")), reading.getDouble("value"), reading.getLong("at"))
                }))
        }.sortedByDescending { it.scan.capturedAt }
    }
}
