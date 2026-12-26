package com.example.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

data class DiscoveredObdDevice(
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isBle: Boolean = false,
    val isLikelyObd: Boolean = false
)

/**
 * Helper for listing paired Bluetooth Classic adapters and scanning nearby BLE ELM327 devices.
 */
object BluetoothDeviceDiscovery {

    private val OBD_KEYWORDS = listOf(
        "OBD", "ELM", "VLINK", "V-LINK", "VEEPEAK", "CARISTA", "VGATE", "OBDLINK", "KONNWEI", "MUCAR", "TOPDON"
    )

    private var activeScanner: BluetoothLeScanner? = null
    private var activeCallback: ScanCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var stopRunnable: Runnable? = null

    fun hasConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedClassicDevices(context: Context): Result<List<DiscoveredObdDevice>> = runCatching {
        val adapter = resolveBluetoothAdapter(context)
            ?: error("Bluetooth hardware not available on this device.")
        if (!adapter.isEnabled) error("Bluetooth is turned off. Enable Bluetooth first.")
        if (!hasConnectPermission(context)) error("Grant Bluetooth permissions to list paired adapters.")

        adapter.bondedDevices
            .orEmpty()
            .map { dev ->
                val displayName = dev.name?.takeIf { it.isNotBlank() } ?: "Paired Device"
                DiscoveredObdDevice(
                    name = displayName,
                    address = dev.address.orEmpty().trim().uppercase(),
                    isBle = false,
                    isLikelyObd = isLikelyObdName(displayName)
                )
            }
            .filter { it.address.isNotEmpty() }
            .sortedWith(compareByDescending<DiscoveredObdDevice> { it.isLikelyObd }.thenBy { it.name })
    }

    @SuppressLint("MissingPermission")
    fun startBleScan(
        context: Context,
        durationMs: Long = 8000L,
        onDeviceFound: (DiscoveredObdDevice) -> Unit,
        onError: (String) -> Unit,
        onFinished: () -> Unit
    ) {
        stopBleScan()

        val adapter = resolveBluetoothAdapter(context)
        if (adapter == null) {
            onError("Bluetooth LE is not available on this device.")
            onFinished()
            return
        }
        if (!adapter.isEnabled) {
            onError("Bluetooth is turned off. Enable Bluetooth to scan.")
            onFinished()
            return
        }
        if (!hasScanPermission(context)) {
            onError("Grant Bluetooth permissions before scanning for BLE adapters.")
            onFinished()
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            onError("BLE scanner is unavailable. Check Bluetooth status.")
            onFinished()
            return
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val rawName = result.scanRecord?.deviceName
                    ?: if (hasConnectPermission(context)) device.name else null
                val name = rawName?.takeIf { it.isNotBlank() } ?: "BLE Device"
                onDeviceFound(
                    DiscoveredObdDevice(
                        name = name,
                        address = device.address,
                        rssi = result.rssi,
                        isBle = true,
                        isLikelyObd = isLikelyObdName(name)
                    )
                )
            }

            override fun onScanFailed(errorCode: Int) {
                stopBleScan()
                onError("BLE scan failed (code=$errorCode).")
                onFinished()
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        activeScanner = scanner
        activeCallback = callback
        val stopTask = Runnable {
            stopBleScan()
            onFinished()
        }
        stopRunnable = stopTask

        runCatching {
            scanner.startScan(null, settings, callback)
            mainHandler.postDelayed(stopTask, durationMs)
        }.onFailure {
            stopBleScan()
            onError(it.message ?: "Unable to start BLE scan.")
            onFinished()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopBleScan() {
        stopRunnable?.let { mainHandler.removeCallbacks(it) }
        stopRunnable = null
        val scanner = activeScanner
        val callback = activeCallback
        activeScanner = null
        activeCallback = null
        if (scanner != null && callback != null) {
            runCatching { scanner.stopScan(callback) }
        }
    }

    private fun isLikelyObdName(name: String): Boolean {
        val upper = name.uppercase()
        return OBD_KEYWORDS.any { upper.contains(it) }
    }
}
