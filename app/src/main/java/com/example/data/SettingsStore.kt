package com.example.data

import android.content.Context
import com.example.domain.model.AppSettings
import com.example.domain.model.BackgroundRefreshMode
import com.example.domain.model.FuelType
import com.example.domain.model.PollingSpeed
import com.example.domain.model.TextScaleOption
import com.example.domain.model.UnitSystem

/**
 * Lightweight local SharedPreferences store for user display & polling settings.
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("apexobd_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val units = runCatching {
            UnitSystem.valueOf(prefs.getString(KEY_UNITS, UnitSystem.METRIC.name) ?: UnitSystem.METRIC.name)
        }.getOrDefault(UnitSystem.METRIC)
        val scale = runCatching {
            TextScaleOption.valueOf(prefs.getString(KEY_TEXT_SCALE, TextScaleOption.LARGE.name) ?: TextScaleOption.LARGE.name)
        }.getOrDefault(TextScaleOption.LARGE)
        val speed = runCatching {
            PollingSpeed.valueOf(prefs.getString(KEY_POLL_SPEED, PollingSpeed.BALANCED.name) ?: PollingSpeed.BALANCED.name)
        }.getOrDefault(PollingSpeed.BALANCED)
        val bgMode = runCatching {
            BackgroundRefreshMode.valueOf(
                prefs.getString(KEY_BG_REFRESH, BackgroundRefreshMode.SMART_SAVER.name)
                    ?: BackgroundRefreshMode.SMART_SAVER.name
            )
        }.getOrDefault(BackgroundRefreshMode.SMART_SAVER)
        val fuelType = runCatching {
            FuelType.valueOf(prefs.getString(KEY_FUEL_TYPE, FuelType.GASOLINE_E0.name) ?: FuelType.GASOLINE_E0.name)
        }.getOrDefault(FuelType.GASOLINE_E0)
        return AppSettings(
            unitSystem = units,
            textScale = scale,
            pollingSpeed = speed,
            backgroundRefreshMode = bgMode,
            autoReconnect = prefs.getBoolean(KEY_AUTO_RECONNECT, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            autoSkipUnsupportedPids = prefs.getBoolean(KEY_AUTO_SKIP, true),
            shiftAlertEnabled = prefs.getBoolean(KEY_SHIFT_ALERT, true),
            demoModeEnabled = prefs.getBoolean(KEY_DEMO_MODE, false),
            matchCarSpeedometer = prefs.getBoolean(KEY_MATCH_SPEED, false),
            fuelPricePerLiter = prefs.getFloat(KEY_FUEL_PRICE, 1.45f).toDouble(),
            currencySymbol = prefs.getString(KEY_CURRENCY, "$") ?: "$",
            fuelType = fuelType,
            engineDisplacementL = prefs.getFloat(KEY_DISPLACEMENT, 2.0f).coerceIn(0.6f, 8.0f),
            fuelTankCapacityL = prefs.getFloat(KEY_TANK_CAP, 55.0f).coerceIn(20.0f, 150.0f),
            fuelCalibrationFactor = prefs.getFloat(KEY_FUEL_CAL, 1.0f).coerceIn(0.60f, 1.50f)
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_UNITS, settings.unitSystem.name)
            .putString(KEY_TEXT_SCALE, settings.textScale.name)
            .putString(KEY_POLL_SPEED, settings.pollingSpeed.name)
            .putString(KEY_BG_REFRESH, settings.backgroundRefreshMode.name)
            .putBoolean(KEY_AUTO_RECONNECT, settings.autoReconnect)
            .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
            .putBoolean(KEY_AUTO_SKIP, settings.autoSkipUnsupportedPids)
            .putBoolean(KEY_SHIFT_ALERT, settings.shiftAlertEnabled)
            .putBoolean(KEY_DEMO_MODE, settings.demoModeEnabled)
            .putBoolean(KEY_MATCH_SPEED, settings.matchCarSpeedometer)
            .putFloat(KEY_FUEL_PRICE, settings.fuelPricePerLiter.toFloat())
            .putString(KEY_CURRENCY, settings.currencySymbol)
            .putString(KEY_FUEL_TYPE, settings.fuelType.name)
            .putFloat(KEY_DISPLACEMENT, settings.engineDisplacementL)
            .putFloat(KEY_TANK_CAP, settings.fuelTankCapacityL)
            .putFloat(KEY_FUEL_CAL, settings.fuelCalibrationFactor)
            .apply()
    }

    fun loadSavedBluetoothAddress(): String = prefs.getString(KEY_SAVED_BT_ADDRESS, "") ?: ""
    fun saveSavedBluetoothAddress(address: String) = prefs.edit().putString(KEY_SAVED_BT_ADDRESS, address).apply()

    private companion object {
        const val KEY_UNITS = "unit_system"
        const val KEY_TEXT_SCALE = "text_scale"
        const val KEY_POLL_SPEED = "poll_speed"
        const val KEY_BG_REFRESH = "bg_refresh_mode"
        const val KEY_AUTO_RECONNECT = "auto_reconnect"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_AUTO_SKIP = "auto_skip_unsupported"
        const val KEY_SHIFT_ALERT = "shift_alert"
        const val KEY_DEMO_MODE = "demo_mode_enabled"
        const val KEY_MATCH_SPEED = "match_car_speedometer"
        const val KEY_FUEL_PRICE = "fuel_price_per_liter"
        const val KEY_CURRENCY = "currency_symbol"
        const val KEY_FUEL_TYPE = "fuel_type"
        const val KEY_DISPLACEMENT = "engine_displacement_l"
        const val KEY_TANK_CAP = "fuel_tank_capacity_l"
        const val KEY_FUEL_CAL = "fuel_calibration_factor"
        const val KEY_SAVED_BT_ADDRESS = "saved_bluetooth_address"
    }
}
