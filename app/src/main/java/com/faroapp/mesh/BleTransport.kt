package com.faroapp.mesh

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * BLE GATT transport for Faro mesh.
 *
 * Each device runs as:
 *  - GATT server: serves its latest 200-byte packet as a readable characteristic.
 *  - GATT client: scans for Faro peers by service UUID, connects, reads full packet.
 *
 * This transfers the complete 200-byte packet (including signature and hash),
 * enabling proper Ed25519 verification and SHA-256 deduplication on receivers.
 */
class BleTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPacketReceived: (ByteArray) -> Unit
) {
    companion object {
        private const val TAG = "BleTransport"
        private val FARO_SERVICE_UUID = UUID.fromString("FA200000-FA20-FA20-FA20-FA20FA20FA20")
        private val FARO_CHAR_UUID    = UUID.fromString("FA210000-FA20-FA20-FA20-FA20FA20FA20")
        private const val PACKET_SIZE       = 200
        private const val TARGET_MTU        = 256     // ATT payload = 253 bytes ≥ 200
        private const val PEER_COOLDOWN_MS  = 30_000L
        private const val GATT_TIMEOUT_MS   = 15_000L
    }

    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val btAdapter = btManager.adapter

    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanner: BluetoothLeScanner? = null
    private var currentScanCallback: ScanCallback? = null
    private var currentAdvertiseCallback: AdvertiseCallback? = null

    @Volatile private var latestPacket: ByteArray? = null
    private val recentPeers      = ConcurrentHashMap<String, Long>()
    private val activeConnections = ConcurrentHashMap<String, Boolean>()

    private val _bleAvailable = MutableStateFlow(false)
    val bleAvailable: StateFlow<Boolean> = _bleAvailable.asStateFlow()

    private var sosMode = false

    // ── GATT server callback ──────────────────────────────────────────────────

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid != FARO_CHAR_UUID) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null)
                return
            }
            val pkt = latestPacket
            if (pkt == null) {
                // No packet to serve yet
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, ByteArray(0))
                return
            }
            // Correct offset handling enables GATT long-read (READ BLOB) reassembly
            val start = offset.coerceIn(0, pkt.size)
            val slice = pkt.copyOfRange(start, pkt.size)
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            Log.d(TAG, "GATT server: ${device.address} → state=$newState")
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    fun initialize() {
        try {
            if (btAdapter == null || !btAdapter.isEnabled) {
                Log.w(TAG, "Bluetooth not available or disabled")
                _bleAvailable.value = false
                return
            }
            startGattServer()
            startAdvertising()
            startScanning()
            _bleAvailable.value = true
            Log.d(TAG, "BLE GATT transport initialized")
        } catch (e: SecurityException) {
            Log.w(TAG, "BLE permissions denied: ${e.message}")
            _bleAvailable.value = false
        } catch (e: Exception) {
            Log.w(TAG, "BLE init failed: ${e.message}")
            _bleAvailable.value = false
        }
    }

    /**
     * Store packet so GATT clients can read it.
     * Called when this device emits a new packet OR relays a received one.
     */
    fun advertisePacket(packet: ByteArray?) {
        if (packet == null || packet.size != PACKET_SIZE) return
        latestPacket = packet.copyOf()
        Log.d(TAG, "Packet stored in GATT server (${packet.size} bytes)")
    }

    fun setSosMode(active: Boolean) {
        sosMode = active
    }

    fun shutdown() {
        try {
            currentScanCallback?.let { scanner?.stopScan(it) }
            currentAdvertiseCallback?.let { advertiser?.stopAdvertising(it) }
            gattServer?.close()
        } catch (e: Exception) {
            Log.w(TAG, "BLE shutdown error: ${e.message}")
        }
    }

    // ── Private: GATT server ──────────────────────────────────────────────────

    private fun startGattServer() {
        val characteristic = BluetoothGattCharacteristic(
            FARO_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        val service = BluetoothGattService(FARO_SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(characteristic)

        gattServer = btManager.openGattServer(context, gattServerCallback)
        gattServer?.addService(service)
        Log.d(TAG, "GATT server started")
    }

    // ── Private: BLE advertising (connectable) ────────────────────────────────

    private fun startAdvertising() {
        advertiser = btAdapter?.bluetoothLeAdvertiser ?: run {
            Log.w(TAG, "BLE advertising not supported")
            return
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setConnectable(true)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setTimeout(0)
            .build()

        val data = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(FARO_SERVICE_UUID))
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .build()

        currentAdvertiseCallback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                Log.d(TAG, "BLE advertising started (connectable GATT)")
            }
            override fun onStartFailure(errorCode: Int) {
                Log.w(TAG, "BLE advertising failed: errorCode=$errorCode")
            }
        }
        advertiser?.startAdvertising(settings, data, currentAdvertiseCallback)
    }

    // ── Private: BLE scanning ─────────────────────────────────────────────────

    private fun startScanning() {
        scanner = btAdapter?.bluetoothLeScanner ?: run {
            Log.w(TAG, "BLE scanner not available")
            return
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(FARO_SERVICE_UUID))
            .build()

        val scanMode = if (sosMode) ScanSettings.SCAN_MODE_LOW_POWER else ScanSettings.SCAN_MODE_BALANCED
        val settings = ScanSettings.Builder().setScanMode(scanMode).build()

        currentScanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                onFaroPeerDiscovered(result.device)
            }
            override fun onScanFailed(errorCode: Int) {
                Log.w(TAG, "BLE scan failed: errorCode=$errorCode")
            }
        }
        scanner?.startScan(listOf(filter), settings, currentScanCallback)
        Log.d(TAG, "BLE scanning for Faro GATT peers")
    }

    // ── Private: peer connection and packet read ──────────────────────────────

    private fun onFaroPeerDiscovered(device: BluetoothDevice) {
        val now = System.currentTimeMillis()
        val lastRead = recentPeers[device.address] ?: 0L
        if (now - lastRead < PEER_COOLDOWN_MS) return
        if (activeConnections.containsKey(device.address)) return
        recentPeers[device.address] = now
        scope.launch { connectAndRead(device) }
    }

    private suspend fun connectAndRead(device: BluetoothDevice) = withContext(Dispatchers.IO) {
        Log.d(TAG, "Connecting to Faro peer: ${device.address}")
        val deferred = CompletableDeferred<ByteArray?>()
        activeConnections[device.address] = true

        val callback = object : BluetoothGattCallback() {

            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        Log.d(TAG, "Connected to ${device.address} — requesting MTU $TARGET_MTU")
                        g.requestMtu(TARGET_MTU)
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        activeConnections.remove(device.address)
                        deferred.complete(null)
                        g.close()
                    }
                }
            }

            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
                Log.d(TAG, "MTU for ${device.address}: $mtu")
                g.discoverServices()
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    deferred.complete(null); g.disconnect(); return
                }
                val char = g.getService(FARO_SERVICE_UUID)?.getCharacteristic(FARO_CHAR_UUID)
                if (char != null) {
                    g.readCharacteristic(char)
                } else {
                    Log.w(TAG, "Faro characteristic not found on ${device.address}")
                    deferred.complete(null); g.disconnect()
                }
            }

            // Pre-API 33 path
            @Suppress("DEPRECATION")
            override fun onCharacteristicRead(
                g: BluetoothGatt,
                char: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    processRead(g, char.value ?: ByteArray(0), status)
                }
            }

            // API 33+ path
            override fun onCharacteristicRead(
                g: BluetoothGatt,
                char: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                processRead(g, value, status)
            }

            private fun processRead(g: BluetoothGatt, value: ByteArray, status: Int) {
                when {
                    status != BluetoothGatt.GATT_SUCCESS -> {
                        Log.w(TAG, "Read failed from ${device.address}: status=$status")
                        deferred.complete(null)
                    }
                    value.size == PACKET_SIZE -> {
                        Log.d(TAG, "Full 200-byte packet received from ${device.address}")
                        deferred.complete(value.copyOf())
                    }
                    else -> {
                        // Empty (server has no packet yet) or unexpected size
                        Log.d(TAG, "No valid packet from ${device.address}: ${value.size} bytes")
                        deferred.complete(null)
                    }
                }
                g.disconnect()
            }
        }

        val gatt = try {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            Log.w(TAG, "GATT connect permission denied")
            activeConnections.remove(device.address)
            return@withContext
        }

        val result = withTimeoutOrNull(GATT_TIMEOUT_MS) { deferred.await() }

        // Always disconnect and close after we're done (or timed out)
        activeConnections.remove(device.address)
        try { gatt.disconnect() } catch (e: Exception) {}
        try { gatt.close() }       catch (e: Exception) {}

        if (result != null && result.size == PACKET_SIZE) {
            onPacketReceived(result)
        }
    }
}
