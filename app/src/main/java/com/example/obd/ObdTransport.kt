package com.example.obd

import com.example.domain.model.TransportType

/**
 * Clean transport abstraction layer supporting:
 * - Built-in Simulator (MockObdTransport)
 * - Bluetooth Classic (SPP / RFCOMM)
 * - Bluetooth Low Energy (BLE GATT)
 * - USB Serial OTG (FTDI/CP210x/CH340)
 * - TCP / Wi-Fi Socket (ELM327 Wi-Fi adapters)
 */
interface ObdTransport {
    val type: TransportType
    val displayName: String
    val isConnected: Boolean

    suspend fun connect(endpoint: String = ""): Result<Unit>
    suspend fun disconnect()

    /**
     * Sends a raw AT or OBD command (without trailing '\r') and suspends
     * until the ELM327 prompt character '>' is received or timeout occurs.
     */
    suspend fun sendCommand(command: String, timeoutMs: Long = 2000L): String
}
