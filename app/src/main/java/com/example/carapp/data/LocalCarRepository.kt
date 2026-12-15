package com.example.carapp.data

import android.content.SharedPreferences
import com.example.carapp.domain.validation.ServiceDates
import com.example.carapp.domain.obd.VehicleVin
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.model.FuelSource
import com.example.carapp.domain.repository.CarRepository
import org.json.JSONArray
import org.json.JSONObject

class LocalCarRepository(private val storage: LocalGarageStorage, private val today: () -> Long = ServiceDates::todayMillis) : CarRepository {
    override suspend fun getCars(): List<Car> = storage.access { preferences ->
        decodeCars(preferences.getString("cars", "[]"))
    }

    override suspend fun addCar(car: Car): Unit = storage.access { preferences ->
        val cars = decodeCars(preferences.getString("cars", "[]"))
        check(preferences.edit().putString("cars", encodeCars(cars.filterNot { it.id == car.id } + car)).commit()) { "Cannot save garage" }
    }

    override suspend fun bindVin(id: String, vin: String): Car = storage.access { preferences ->
        require(VehicleVin.valid(vin))
        val cars = decodeCars(preferences.getString("cars", "[]"))
        val car = cars.single { it.id == id }
        require(car.vin == null || car.vin == vin)
        require(cars.none { it.id != id && it.vin == vin })
        val updated = car.copy(vin = vin)
        preferences.replaceCar(cars, updated)
    }

    override suspend fun updateMileage(id: String, mileage: Int, expectedVin: String?): Car = storage.access { preferences ->
        val cars = decodeCars(preferences.getString("cars", "[]"))
        val car = cars.firstOrNull { it.id == id } ?: error("Vehicle no longer exists")
        // Recheck identity under the same storage lock as the write, even if the UI snapshot is stale.
        if (expectedVin != null) {
            require(VehicleVin.valid(expectedVin) && cars.singleOrNull { it.vin == expectedVin }?.id == id)
        }
        require(mileage >= car.mileage) { "Mileage cannot decrease" }
        val updated = car.copy(mileage = mileage, mileageUpdatedDateMillis = today())
        preferences.replaceCar(cars, updated)
    }

    override suspend fun updateCar(car: Car): Car = storage.access { preferences ->
        val cars = decodeCars(preferences.getString("cars", "[]"))
        val existing = cars.firstOrNull { it.id == car.id } ?: error("Vehicle no longer exists")
        // Preserve the current mileage and mileageUpdatedDateMillis – those are updated via updateMileage only.
        val updated = existing.copy(
            brand = car.brand,
            model = car.model,
            year = car.year,
            registration = car.registration,
            fuelSources = car.fuelSources
        )
        preferences.replaceCar(cars, updated)
    }

    override suspend fun deleteCar(id: String): Unit = storage.access { preferences ->
        val cars = decodeCars(preferences.getString("cars", "[]"))
        // Remove the car and its service history, reminders, expenses, OBD reports and photos.
        check(preferences.edit().putString("cars", encodeCars(cars.filterNot { it.id == id }))
            .remove(LocalGarageStorage.serviceKey(id)).remove(LocalGarageStorage.reminderKey(id))
            .remove(LocalGarageStorage.expenseKey(id)).remove(LocalGarageStorage.obdKey(id)).commit()) { "Cannot delete car" }
        storage.photoDirectory(id).deleteRecursively()
        Unit
    }

    private fun SharedPreferences.replaceCar(cars: List<Car>, updated: Car): Car {
        val next = cars.map { if (it.id == updated.id) updated else it }
        check(edit().putString("cars", encodeCars(next)).commit()) { "Cannot save garage" }
        return updated
    }

    private fun decodeCars(json: String?): List<Car> {
        val array = JSONArray(json)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val sourcesArray = item.optJSONArray("fuelSources")
            val fuelSources = if (sourcesArray == null) {
                emptySet()
            } else {
                buildSet {
                    for (i in 0 until sourcesArray.length()) {
                        runCatching { FuelSource.valueOf(sourcesArray.getString(i)) }.getOrNull()?.let(::add)
                    }
                }
            }
            Car(item.getString("id"), item.getString("brand"), item.getString("model"),
                item.getInt("year"), item.getInt("mileage"), item.getString("registration"),
                if (item.isNull("mileageUpdatedDateMillis")) null else item.getLong("mileageUpdatedDateMillis"),
                fuelSources, item.optString("vin").takeIf(VehicleVin::valid))
        }
    }

    private fun encodeCars(cars: List<Car>): String = JSONArray().apply {
        cars.forEach { car ->
            put(JSONObject().put("id", car.id).put("brand", car.brand).put("model", car.model)
                .put("vin", car.vin).put("year", car.year).put("mileage", car.mileage).put("registration", car.registration)
                .put("mileageUpdatedDateMillis", car.mileageUpdatedDateMillis ?: JSONObject.NULL)
                .put("fuelSources", JSONArray(car.fuelSources.map { it.name })))
        }
    }.toString()
}
