package com.example.obd

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import com.example.domain.model.TransportType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration.Companion.milliseconds

/**
 * Native Android USB Host (OTG) serial transport for ELM327 / OBDLink adapters.
 *
 * Supports bulk IN/OUT serial communication across common USB-UART bridges without
 * requiring external native dependencies:
 * - FTDI (FT232R/FT232H, VID 0x0403)
 * - Silicon Labs CP210x (VID 0x10C4)
 * - WCH CH340/CH341 (VID 0x1A86)
 * - Prolific PL2303 (VID 0x067B)
 * - Generic CDC-ACM / STM32 (VID 0x0483 or USB_CLASS_COMM / CDC_DATA)
 */
class UsbSerialTransport(private val context: Context) : ObdTransport {
    override val type: TransportType = TransportType.USB_SERIAL
    override val displayName: String = "USB OTG Serial"

    private var connection: UsbDeviceConnection? = null
    private var dataInterface: UsbInterface? = null
    private var inEndpoint: UsbEndpoint? = null
    private var outEndpoint: UsbEndpoint? = null
    private var isFtdiDevice = false

    @Volatile
    override var isConnected: Boolean = false
        private set

    override suspend fun connect(endpoint: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
                ?: error("USB Host API not supported on this device.")

            val obdDevice = usbManager.deviceList.values.firstOrNull { dev ->
                dev.vendorId in KNOWN_VENDORS || hasCdcInterface(dev)
            } ?: error("No USB ELM327/OBDLink adapter detected. Plug in via OTG cable and try again.")

            if (!usbManager.hasPermission(obdDevice)) {
                requestUsbPermission(usbManager, obdDevice)
                error("USB permission requested for ${obdDevice.productName ?: "OBD Adapter"}. Tap Allow, then press CONNECT again.")
            }

            val baudRate = endpoint.trim().toIntOrNull()?.takeIf { it in SUPPORTED_BAUD_RATES }
                ?: DEFAULT_BAUD_RATE

            val (iface, epIn, epOut) = findSerialEndpoints(obdDevice)
                ?: error("No compatible USB bulk IN/OUT serial endpoints found on adapter.")

            val conn = usbManager.openDevice(obdDevice)
                ?: error("Unable to open USB connection to ${obdDevice.productName ?: "OBD Adapter"}.")

            if (!conn.claimInterface(iface, true)) {
                conn.close()
                error("Unable to claim USB serial interface.")
            }

            connection = conn
            dataInterface = iface
            inEndpoint = epIn
            outEndpoint = epOut
            isFtdiDevice = obdDevice.vendorId == VID_FTDI

            configureSerialChip(conn, obdDevice.vendorId, baudRate)
            drainInputBuffer(conn, epIn)
            isConnected = true
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        isConnected = false
        val conn = connection
        val iface = dataInterface
        if (conn != null) {
            if (iface != null) runCatching { conn.releaseInterface(iface) }
            runCatching { conn.close() }
        }
        connection = null
        dataInterface = null
        inEndpoint = null
        outEndpoint = null
        isFtdiDevice = false
    }

    override suspend fun sendCommand(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val conn = connection ?: return@withContext "UNABLE TO CONNECT"
        val epOut = outEndpoint ?: return@withContext "UNABLE TO CONNECT"
        val epIn = inEndpoint ?: return@withContext "UNABLE TO CONNECT"

        val txBytes = "$command\r".toByteArray(Charsets.US_ASCII)
        val written = conn.bulkTransfer(epOut, txBytes, txBytes.size, 1000)
        if (written < 0) return@withContext "CAN ERROR"

        val deadline = System.currentTimeMillis() + timeoutMs
        val rxBuffer = ByteArray(maxOf(epIn.maxPacketSize, 64))
        val sb = StringBuilder()

        while (System.currentTimeMillis() < deadline) {
            val remaining = (deadline - System.currentTimeMillis()).toInt().coerceIn(50, 250)
            val read = conn.bulkTransfer(epIn, rxBuffer, rxBuffer.size, remaining)
            if (read > 0) {
                val offset = if (isFtdiDevice) {
                    if (read <= 2) {
                        delay(5.milliseconds)
                        continue
                    }
                    2
                } else {
                    0
                }
                val chunk = String(rxBuffer, offset, read - offset, Charsets.US_ASCII)
                sb.append(chunk)
                if (sb.contains('>')) break
            } else {
                delay(5.milliseconds)
            }
        }
        if (sb.isEmpty()) "NO DATA" else sb.toString()
    }

    private fun requestUsbPermission(usbManager: UsbManager, device: UsbDevice) {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pi = PendingIntent.getBroadcast(context, 0, intent, flags)
        runCatching { usbManager.requestPermission(device, pi) }
    }

    private fun hasCdcInterface(device: UsbDevice): Boolean {
        for (i in 0 until device.interfaceCount) {
            val cls = device.getInterface(i).interfaceClass
            if (cls == UsbConstants.USB_CLASS_COMM || cls == UsbConstants.USB_CLASS_CDC_DATA) {
                return true
            }
        }
        return false
    }

    private fun findSerialEndpoints(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint>? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            var epIn: UsbEndpoint? = null
            var epOut: UsbEndpoint? = null
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) epIn = ep
                    else if (ep.direction == UsbConstants.USB_DIR_OUT) epOut = ep
                }
            }
            if (epIn != null && epOut != null) {
                return Triple(iface, epIn, epOut)
            }
        }
        return null
    }

    private fun configureSerialChip(conn: UsbDeviceConnection, vendorId: Int, baudRate: Int) {
        when (vendorId) {
            VID_FTDI -> configureFtdi(conn, baudRate)
            VID_CP210X -> configureCp210x(conn, baudRate)
            VID_CH340 -> configureCh340(conn, baudRate)
            else -> configureCdcAcm(conn, baudRate) // PL2303, STM32/OBDLink, generic CDC
        }
    }

    private fun configureFtdi(conn: UsbDeviceConnection, baudRate: Int) {
        // Reset, set baud divisor (base clock 3 MHz), 8N1, assert DTR/RTS
        val reqTypeOut = 0x40
        conn.controlTransfer(reqTypeOut, 0x00, 0x0000, 0, null, 0, 500)
        val divisor = (3_000_000 / baudRate).coerceIn(1, 0x3FFF)
        conn.controlTransfer(reqTypeOut, 0x03, divisor, 0, null, 0, 500)
        conn.controlTransfer(reqTypeOut, 0x04, 0x0008, 0, null, 0, 500)
        conn.controlTransfer(reqTypeOut, 0x01, 0x0303, 0, null, 0, 500)
    }

    private fun configureCp210x(conn: UsbDeviceConnection, baudRate: Int) {
        val reqTypeOut = 0x41
        conn.controlTransfer(reqTypeOut, 0x00, 0x0001, 0, null, 0, 500) // IFC_ENABLE
        val baudBytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(baudRate).array()
        conn.controlTransfer(reqTypeOut, 0x1E, 0, 0, baudBytes, baudBytes.size, 500) // SET_BAUDRATE
        conn.controlTransfer(reqTypeOut, 0x03, 0x0800, 0, null, 0, 500) // 8N1
        conn.controlTransfer(reqTypeOut, 0x07, 0x0303, 0, null, 0, 500) // DTR/RTS
    }

    private fun configureCh340(conn: UsbDeviceConnection, baudRate: Int) {
        val reqTypeOut = 0x40
        conn.controlTransfer(reqTypeOut, 0xA1, 0, 0, null, 0, 500) // init
        val factor = when (baudRate) {
            115200 -> 0xCC03
            9600 -> 0xB202
            else -> 0x6403 // 38400 default
        }
        conn.controlTransfer(reqTypeOut, 0x9A, 0x1312, factor, null, 0, 500)
        conn.controlTransfer(reqTypeOut, 0x9A, 0x2518, 0x00C3, null, 0, 500) // 8N1
        conn.controlTransfer(reqTypeOut, 0xA4, 0x009F, 0, null, 0, 500) // DTR/RTS
    }

    private fun configureCdcAcm(conn: UsbDeviceConnection, baudRate: Int) {
        val reqTypeOut = 0x21
        val lineCoding = ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(baudRate)
            .put(0.toByte()) // 1 stop bit
            .put(0.toByte()) // no parity
            .put(8.toByte()) // 8 data bits
            .array()
        conn.controlTransfer(reqTypeOut, 0x20, 0, 0, lineCoding, lineCoding.size, 500)
        conn.controlTransfer(reqTypeOut, 0x22, 0x03, 0, null, 0, 500) // DTR + RTS
    }

    private fun drainInputBuffer(conn: UsbDeviceConnection, epIn: UsbEndpoint) {
        val tmp = ByteArray(maxOf(epIn.maxPacketSize, 64))
        repeat(4) {
            val n = conn.bulkTransfer(epIn, tmp, tmp.size, 40)
            if (n <= 0) return
        }
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.example.apexobd.USB_PERMISSION"
        private const val DEFAULT_BAUD_RATE = 38400
        private val SUPPORTED_BAUD_RATES = setOf(9600, 38400, 57600, 115200)

        private const val VID_FTDI = 0x0403   // 1027
        private const val VID_CP210X = 0x10C4 // 4292
        private const val VID_PL2303 = 0x067B // 1659
        private const val VID_CH340 = 0x1A86  // 6790
        private const val VID_STM32 = 0x0483  // 1155
        private val KNOWN_VENDORS = setOf(VID_FTDI, VID_CP210X, VID_PL2303, VID_CH340, VID_STM32)
    }
}
