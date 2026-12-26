package com.example.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import com.example.data.AppLogger
import com.example.domain.model.TransportType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.InvocationTargetException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/** Sentinel returned when the physical socket/GATT link dies mid-command. */
const val OBD_LINK_LOST = "LINK_LOST"

/**
 * Resolves the platform [BluetoothAdapter] across API 24–37+, with a safe fallback for vendor
 * head-unit ROMs where [BluetoothManager.getAdapter] occasionally returns null.
 */
@Suppress("DEPRECATION")
internal fun resolveBluetoothAdapter(context: Context): BluetoothAdapter? {
    val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    return manager?.adapter ?: runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()
}

/**
 * Dedicated blocking stream reader for Bluetooth Classic (SPP/RFCOMM) and TCP/Wi-Fi sockets.
 *
 * Why this replaces `InputStream.available()` polling:
 * Some Android 7.x / Linux 3.10 head units (e.g., Allwinner T3 / XR829) report `available() == 0`
 * even when bytes are ready on the RFCOMM socket, causing polling loops to time out with `NO DATA`.
 * Blocking `read()` delivers bytes instantly with zero busy-waiting, detects EOF/IOException
 * immediately, and unblocks cleanly when the socket is closed on disconnect.
 */
internal class PromptStreamReader(
    private val input: InputStream,
    private val output: OutputStream,
    private val threadName: String,
    private val onLinkLost: () -> Unit
) {
    private val running = AtomicBoolean(true)
    private val rxLock = Any()
    private val rxBuffer = StringBuilder()
    @Volatile
    private var pending: CompletableDeferred<String>? = null

    private val readerThread = Thread({
        val buf = ByteArray(512)
        try {
            while (running.get()) {
                val count = input.read(buf)
                if (count == -1) {
                    handleDisconnect()
                    break
                }
                if (count > 0) {
                    val chunk = String(buf, 0, count, Charsets.US_ASCII)
                    var completed: Pair<CompletableDeferred<String>, String>? = null
                    synchronized(rxLock) {
                        rxBuffer.append(chunk)
                        if (rxBuffer.contains('>')) {
                            val active = pending
                            if (active != null && !active.isCompleted) {
                                val text = rxBuffer.toString()
                                rxBuffer.clear()
                                pending = null
                                completed = active to text
                            } else if (rxBuffer.length > 2048) {
                                rxBuffer.clear()
                            }
                        }
                    }
                    completed?.let { (deferred, text) -> deferred.complete(text) }
                }
            }
        } catch (_: IOException) {
            handleDisconnect()
        } catch (_: Throwable) {
            handleDisconnect()
        }
    }, threadName).apply {
        isDaemon = true
        start()
    }

    private fun handleDisconnect() {
        val wasRunning = running.getAndSet(false)
        val active: CompletableDeferred<String>?
        synchronized(rxLock) {
            active = pending
            pending = null
        }
        active?.complete(OBD_LINK_LOST)
        if (wasRunning) onLinkLost()
    }

    fun isRunning(): Boolean = running.get()

    suspend fun sendCommand(command: String, timeoutMs: Long): String {
        if (!running.get()) return OBD_LINK_LOST

        val deferred = CompletableDeferred<String>()
        synchronized(rxLock) {
            rxBuffer.clear()
            pending = deferred
        }

        try {
            val payload = "$command\r".toByteArray(Charsets.US_ASCII)
            output.write(payload)
            output.flush()
        } catch (_: IOException) {
            handleDisconnect()
            return OBD_LINK_LOST
        } catch (_: Throwable) {
            synchronized(rxLock) {
                if (pending === deferred) pending = null
            }
            return "CAN ERROR"
        }

        val awaited = withTimeoutOrNull(timeoutMs.milliseconds) { deferred.await() }
        if (awaited != null) return awaited

        val partial: String
        synchronized(rxLock) {
            if (pending === deferred) pending = null
            partial = rxBuffer.toString()
            rxBuffer.clear()
        }
        return if (!running.get()) OBD_LINK_LOST else if (partial.isBlank()) "NO DATA" else partial
    }

    fun stop() {
        running.set(false)
        val active: CompletableDeferred<String>?
        synchronized(rxLock) {
            active = pending
            pending = null
        }
        active?.complete(OBD_LINK_LOST)
        readerThread.interrupt()
    }
}

/**
 * Bluetooth Classic (SPP / RFCOMM) transport designed for maximum compatibility with real
 * Android head units (including Allwinner T3 / API 25 / XR829 stacks) and ELM327 v1.5/v2.1 clones.
 *
 * Important head-unit compatibility rules verified via real hardware probe:
 * - Never reject an adapter because of device.type or bondState.
 * - Always call cancelDiscovery() and wait 300ms before connecting.
 * - If connect() returns without an exception, treat it as connected. Keep that socket and do not try another method.
 * - Order: secure SPP, insecure SPP, reflection createRfcommSocket(1). Close failed socket and wait 500ms first.
 * - Do not call available() on Bluetooth streams; use background thread blocking read() into thread-safe buffer.
 * - Remove every BluetoothSocket.isConnected() check.
 */
class BluetoothClassicTransport(private val context: Context) : ObdTransport {
    override val type: TransportType = TransportType.BLUETOOTH_CLASSIC
    override val displayName: String = "Bluetooth Classic (SPP)"

    private var socket: BluetoothSocket? = null
    private var reader: PromptStreamReader? = null

    @Volatile
    private var alive: Boolean = false

    override val isConnected: Boolean
        get() = alive && (reader?.isRunning() == true)

    @SuppressLint("MissingPermission")
    override suspend fun connect(endpoint: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            disconnectInternal()
            val adapter = resolveBluetoothAdapter(context)
                ?: error("Bluetooth hardware not available on this device.")
            if (!adapter.isEnabled) error("Bluetooth is turned off. Enable Bluetooth and try again.")

            val cleanedEndpoint = endpoint.trim().uppercase()
            val device: BluetoothDevice = if (cleanedEndpoint.isNotEmpty() && BluetoothAdapter.checkBluetoothAddress(cleanedEndpoint)) {
                adapter.getRemoteDevice(cleanedEndpoint)
            } else {
                adapter.bondedDevices?.firstOrNull {
                    val name = it.name.orEmpty().uppercase()
                    name.contains("OBD") || name.contains("ELM") || name.contains("VLINK") ||
                        name.contains("V-LINK") || name.contains("VEEPEAK") || name.contains("CARISTA") ||
                        name.contains("KONNWEI") || name.contains("VGATE") || name.contains("TOPDON")
                } ?: adapter.bondedDevices?.firstOrNull()
                    ?: error("No paired OBD-II Bluetooth devices found. Pair your ELM327 adapter first.")
            }

            AppLogger.info(
                "BT",
                "Target ${device.name ?: "Unknown"} (${device.address}), type=${device.type} (ignored), bondState=${device.bondState} (ignored)"
            )

            // Call cancelDiscovery() and wait 300 ms before connecting.
            val canceled = runCatching { adapter.cancelDiscovery() }.getOrDefault(false)
            AppLogger.info("BT", "cancelDiscovery()=$canceled, settling 300ms")
            delay(300.milliseconds)

            val sppUuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
            val (btSocket, openedReader) = openRfcommWithFallback(device, sppUuid)

            socket = btSocket
            reader = openedReader
            alive = true
            AppLogger.info(
                "BT",
                "Classic SPP ready for ${device.name ?: device.address}"
            )
        }
    }

    private data class OpenedSpp(
        val socket: BluetoothSocket,
        val reader: PromptStreamReader
    )

    private data class SocketAttempt(
        val label: String,
        val factory: () -> BluetoothSocket
    )

    @SuppressLint("MissingPermission")
    private suspend fun openRfcommWithFallback(device: BluetoothDevice, sppUuid: UUID): OpenedSpp {
        val attempts = listOf(
            SocketAttempt("SPP secure") { device.createRfcommSocketToServiceRecord(sppUuid) },
            SocketAttempt("SPP insecure") { device.createInsecureRfcommSocketToServiceRecord(sppUuid) },
            SocketAttempt("RFCOMM ch1") {
                val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                method.invoke(device, 1) as BluetoothSocket
            }
        )

        val stepResults = mutableListOf<String>()

        for ((index, attempt) in attempts.withIndex()) {
            if (index > 0) {
                // Close the failed socket and wait 500 ms first.
                delay(500.milliseconds)
            }

            var candidate: BluetoothSocket? = null
            var candidateReader: PromptStreamReader? = null
            val started = System.currentTimeMillis()
            try {
                candidate = attempt.factory()
                candidate.connect()
                val elapsed = System.currentTimeMillis() - started

                val inp = candidate.inputStream
                val out = candidate.outputStream
                val streamReader = PromptStreamReader(
                    input = inp,
                    output = out,
                    threadName = "ApexOBD-SPP-Reader",
                    onLinkLost = { alive = false }
                )
                candidateReader = streamReader

                AppLogger.info("BT", "${attempt.label} connected in ${elapsed}ms")
                return OpenedSpp(candidate, streamReader)
            } catch (t: Throwable) {
                val root = if (t is InvocationTargetException && t.targetException != null) t.targetException else t
                val elapsed = System.currentTimeMillis() - started
                val reason = "${root.javaClass.name}: ${root.message ?: "no message"}"
                stepResults.add("${attempt.label}: $reason")
                AppLogger.warn("BT", "${attempt.label} failed in ${elapsed}ms ($reason)")
                candidateReader?.stop()
                runCatching { candidate?.close() }
            }
        }

        val summary = stepResults.joinToString(" | ")
        error(
            "Classic SPP connection failed. Tried steps → $summary. " +
                "Check adapter power, ignition ON, and close other OBD apps (such as Torque) if open."
        )
    }

    private fun disconnectInternal() {
        alive = false
        reader?.stop()
        reader = null
        runCatching { socket?.close() }
        socket = null
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        disconnectInternal()
    }

    override suspend fun sendCommand(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val activeReader = reader ?: return@withContext OBD_LINK_LOST
        if (!alive || !activeReader.isRunning()) {
            alive = false
            return@withContext OBD_LINK_LOST
        }

        val response = activeReader.sendCommand(command, timeoutMs)
        if (response == OBD_LINK_LOST) {
            alive = false
        }
        response
    }
}

/**
 * Bluetooth Low Energy (BLE GATT) transport for modern ELM327 BLE / OBDLink CX / Veepeak adapters.
 * Waits for CCCD notification subscription confirmation before reporting ready.
 */
class BleObdTransport(private val context: Context) : ObdTransport {
    override val type: TransportType = TransportType.BLUETOOTH_LE
    override val displayName: String = "Bluetooth LE (GATT)"

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var pendingResponse: CompletableDeferred<String>? = null
    private var descriptorReady: CompletableDeferred<Unit>? = null
    private val rxBuffer = StringBuilder()

    @Volatile
    override var isConnected: Boolean = false
        private set

    // Common ELM327 BLE transparent UART service/characteristic UUIDs
    private val knownServiceUuids = listOf(
        UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb"),
        UUID.fromString("e7810a71-73ae-499d-8c15-faa9aef0c3f2"),
        UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    )
    private val cccdUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    @SuppressLint("MissingPermission")
    override suspend fun connect(endpoint: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val adapter = resolveBluetoothAdapter(context) ?: error("Bluetooth LE not available.")
            if (!adapter.isEnabled) error("Bluetooth is disabled.")
            val cleanedEndpoint = endpoint.trim().uppercase()
            if (cleanedEndpoint.isEmpty() || !BluetoothAdapter.checkBluetoothAddress(cleanedEndpoint)) {
                error("Select a BLE adapter from the scan list or enter a valid MAC address.")
            }

            AppLogger.info("BLE", "Connecting GATT to $cleanedEndpoint")
            val ready = CompletableDeferred<Unit>()
            val cccdDone = CompletableDeferred<Unit>()
            descriptorReady = cccdDone
            val device = adapter.getRemoteDevice(cleanedEndpoint)

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    AppLogger.info("BLE", "onConnectionStateChange status=$status newState=$newState")
                    if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                        runCatching { g.requestMtu(185) }
                        g.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                        isConnected = false
                        pendingResponse?.complete(OBD_LINK_LOST)
                        if (!cccdDone.isCompleted) cccdDone.complete(Unit)
                        if (!ready.isCompleted) {
                            ready.completeExceptionally(IllegalStateException("BLE disconnected (status=$status)"))
                        }
                    }
                }

                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        ready.completeExceptionally(IllegalStateException("BLE service discovery failed (status=$status)"))
                        return
                    }
                    val service = knownServiceUuids.firstNotNullOfOrNull { g.getService(it) }
                        ?: g.services.firstOrNull { svc ->
                            svc.characteristics.any {
                                (it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                            }
                        }
                    val tx = service?.characteristics?.firstOrNull {
                        (it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                    }
                    val rx = service?.characteristics?.firstOrNull {
                        (it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
                    }
                    if (tx == null || rx == null) {
                        ready.completeExceptionally(IllegalStateException("Compatible ELM327 GATT UART characteristic not found."))
                        return
                    }
                    writeChar = tx
                    g.setCharacteristicNotification(rx, true)
                    val descriptor = rx.getDescriptor(cccdUuid)
                    if (descriptor != null) {
                        val value = if ((rx.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        } else {
                            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            g.writeDescriptor(descriptor, value)
                        } else {
                            @Suppress("DEPRECATION")
                            descriptor.value = value
                            @Suppress("DEPRECATION")
                            g.writeDescriptor(descriptor)
                        }
                    } else {
                        cccdDone.complete(Unit)
                    }
                    ready.complete(Unit)
                }

                override fun onDescriptorWrite(
                    g: BluetoothGatt,
                    descriptor: BluetoothGattDescriptor,
                    status: Int
                ) {
                    if (!cccdDone.isCompleted) cccdDone.complete(Unit)
                }

                @Deprecated("Deprecated in Java")
                override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                    @Suppress("DEPRECATION")
                    val chunk = String(characteristic.value ?: return, Charsets.US_ASCII)
                    handleIncoming(chunk)
                }

                override fun onCharacteristicChanged(
                    g: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray
                ) {
                    handleIncoming(String(value, Charsets.US_ASCII))
                }
            }

            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, callback)
            }

            withTimeoutOrNull(9000.milliseconds) { ready.await() }
                ?: run {
                    runCatching { gatt?.disconnect(); gatt?.close() }
                    gatt = null
                    error("BLE connection timed out. Check adapter power and try again.")
                }

            // Wait for notification subscription so the first ATZ command reply isn't dropped
            withTimeoutOrNull(1800.milliseconds) { cccdDone.await() }
            isConnected = true
        }
    }

    private fun handleIncoming(chunk: String) {
        synchronized(rxBuffer) {
            rxBuffer.append(chunk)
            if (rxBuffer.contains('>')) {
                val out = rxBuffer.toString()
                rxBuffer.clear()
                pendingResponse?.complete(out)
            }
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() {
        isConnected = false
        pendingResponse?.complete(OBD_LINK_LOST)
        pendingResponse = null
        descriptorReady = null
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        writeChar = null
    }

    @SuppressLint("MissingPermission")
    override suspend fun sendCommand(command: String, timeoutMs: Long): String {
        val g = gatt ?: return OBD_LINK_LOST
        val ch = writeChar ?: return OBD_LINK_LOST
        if (!isConnected) return OBD_LINK_LOST

        synchronized(rxBuffer) { rxBuffer.clear() }
        val deferred = CompletableDeferred<String>()
        pendingResponse = deferred
        val bytes = "$command\r".toByteArray(Charsets.US_ASCII)
        val writeType = if ((ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        val writeOk = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(ch, bytes, writeType) == android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                ch.writeType = writeType
                @Suppress("DEPRECATION")
                ch.value = bytes
                @Suppress("DEPRECATION")
                g.writeCharacteristic(ch)
            }
        }.getOrDefault(false)

        if (!writeOk) return "CAN ERROR"
        return withTimeoutOrNull(timeoutMs.milliseconds) { deferred.await() } ?: "NO DATA"
    }
}

/**
 * TCP / Wi-Fi socket transport (default ELM327 Wi-Fi endpoint 192.168.0.10:35000).
 */
class TcpWifiTransport : ObdTransport {
    override val type: TransportType = TransportType.TCP_WIFI
    override val displayName: String = "TCP / Wi-Fi Socket"

    private var socket: Socket? = null
    private var reader: PromptStreamReader? = null

    @Volatile
    private var alive: Boolean = false

    override val isConnected: Boolean
        get() = alive && (reader?.isRunning() == true) && socket?.isClosed == false

    override suspend fun connect(endpoint: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            disconnectInternal()
            val target = endpoint.ifBlank { "192.168.0.10:35000" }
            val parts = target.split(":")
            val host = parts[0].trim()
            val port = parts.getOrNull(1)?.toIntOrNull() ?: 35000
            val s = Socket()
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, port), 3500)
            socket = s
            reader = PromptStreamReader(
                input = s.getInputStream(),
                output = s.getOutputStream(),
                threadName = "ApexOBD-TCP-Reader",
                onLinkLost = { alive = false }
            )
            alive = true
        }
    }

    private fun disconnectInternal() {
        alive = false
        reader?.stop()
        reader = null
        runCatching { socket?.close() }
        socket = null
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        disconnectInternal()
    }

    override suspend fun sendCommand(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val activeReader = reader ?: return@withContext OBD_LINK_LOST
        if (!alive || socket?.isClosed == true) return@withContext OBD_LINK_LOST

        val response = activeReader.sendCommand(command, timeoutMs)
        if (response == OBD_LINK_LOST) alive = false
        response
    }
}
