package com.example.data

import android.content.Context
import com.example.domain.model.CUSTOM_PID_PRESETS
import com.example.domain.model.CustomPid
import com.example.domain.model.FuelFillUpRecord
import com.example.domain.model.MaintenanceItem
import com.example.domain.model.defaultMaintenanceItems
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local offline SharedPreferences JSON store for user-authored Custom PIDs,
 * Fuel Fill-Up Cost records, Service & Maintenance reminders, and current odometer.
 */
class ProToolsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("apexobd_pro_tools", Context.MODE_PRIVATE)

    fun loadCustomPids(): List<CustomPid> {
        val raw = prefs.getString(KEY_CUSTOM_PIDS, null)
        if (raw.isNullOrBlank()) {
            val defaults = CUSTOM_PID_PRESETS.take(4)
            saveCustomPids(defaults)
            return defaults
        }
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CustomPid(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            command = o.optString("command"),
                            formula = o.optString("formula"),
                            unit = o.optString("unit")
                        )
                    )
                }
            }
        }.getOrDefault(CUSTOM_PID_PRESETS.take(4))
    }

    fun saveCustomPids(list: List<CustomPid>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("command", p.command)
                    put("formula", p.formula)
                    put("unit", p.unit)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_PIDS, arr.toString()).apply()
    }

    fun loadFillUps(): List<FuelFillUpRecord> {
        val raw = prefs.getString(KEY_FILL_UPS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        FuelFillUpRecord(
                            id = o.optString("id"),
                            timestampMs = o.optLong("ts"),
                            odometerKm = o.optDouble("odo", 0.0),
                            liters = o.optDouble("liters", 0.0),
                            totalCost = o.optDouble("cost", 0.0),
                            notes = o.optString("notes", "")
                        )
                    )
                }
            }.sortedByDescending { it.timestampMs }
        }.getOrDefault(emptyList())
    }

    fun saveFillUps(list: List<FuelFillUpRecord>) {
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("ts", f.timestampMs)
                    put("odo", f.odometerKm)
                    put("liters", f.liters)
                    put("cost", f.totalCost)
                    put("notes", f.notes)
                }
            )
        }
        prefs.edit().putString(KEY_FILL_UPS, arr.toString()).apply()
    }

    fun loadMaintenance(): List<MaintenanceItem> {
        val raw = prefs.getString(KEY_MAINTENANCE, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultMaintenanceItems()
            saveMaintenance(defaults)
            return defaults
        }
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        MaintenanceItem(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            category = o.optString("cat", "General"),
                            intervalKm = o.optInt("intKm", 10_000),
                            intervalMonths = o.optInt("intMo", 12),
                            lastDoneKm = o.optInt("doneKm", 0),
                            lastDoneTimeMs = o.optLong("doneTs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(defaultMaintenanceItems())
    }

    fun saveMaintenance(list: List<MaintenanceItem>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("title", m.title)
                    put("cat", m.category)
                    put("intKm", m.intervalKm)
                    put("intMo", m.intervalMonths)
                    put("doneKm", m.lastDoneKm)
                    put("doneTs", m.lastDoneTimeMs)
                }
            )
        }
        prefs.edit().putString(KEY_MAINTENANCE, arr.toString()).apply()
    }

    fun loadOdometerKm(): Double = prefs.getFloat(KEY_ODOMETER, 0f).toDouble()

    fun saveOdometerKm(km: Double) {
        prefs.edit().putFloat(KEY_ODOMETER, km.coerceAtLeast(0.0).toFloat()).apply()
    }

    private companion object {
        const val KEY_CUSTOM_PIDS = "custom_pids_json"
        const val KEY_FILL_UPS = "fuel_fillups_json"
        const val KEY_MAINTENANCE = "maintenance_json"
        const val KEY_ODOMETER = "odometer_km"
    }
}
