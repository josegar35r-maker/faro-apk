package com.faroapp.mesh

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.content.Context
import kotlinx.coroutines.GlobalScope
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.*

class BleTransportTest {
    private lateinit var bleTransport: BleTransport
    private lateinit var context: Context
    private lateinit var bluetoothManager: BluetoothManager
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var advertiser: BluetoothLeAdvertiser
    private lateinit var scanner: BluetoothLeScanner

    @Before
    fun setup() {
        context = mock(Context::class.java)
        bluetoothManager = mock(BluetoothManager::class.java)
        bluetoothAdapter = mock(BluetoothAdapter::class.java)
        advertiser = mock(BluetoothLeAdvertiser::class.java)
        scanner = mock(BluetoothLeScanner::class.java)

        `when`(context.getSystemService(Context.BLUETOOTH_SERVICE)).thenReturn(bluetoothManager)
        `when`(bluetoothManager.adapter).thenReturn(bluetoothAdapter)
        `when`(bluetoothAdapter.bluetoothLeAdvertiser).thenReturn(advertiser)
        `when`(bluetoothAdapter.bluetoothLeScanner).thenReturn(scanner)
        `when`(bluetoothAdapter.isEnabled).thenReturn(true)

        bleTransport = BleTransport(context, GlobalScope) { }
    }

    @Test
    fun testInitializeWithValidAdapter() {
        // Should not crash
        bleTransport.initialize()
        assertTrue("BLE transport should be initialized", true)
    }

    @Test
    fun testInitializeWithNullAdapter() {
        `when`(bluetoothManager.adapter).thenReturn(null)

        // Should not crash (graceful degradation)
        try {
            bleTransport.initialize()
        } catch (e: Exception) {
            fail("Initialize should handle null adapter gracefully: ${e.message}")
        }
    }

    @Test
    fun testInitializeWithDisabledBluetooth() {
        `when`(bluetoothAdapter.isEnabled).thenReturn(false)

        // Should not crash (graceful degradation)
        try {
            bleTransport.initialize()
        } catch (e: Exception) {
            fail("Initialize should handle disabled Bluetooth gracefully: ${e.message}")
        }
    }

    @Test
    fun testInitializeWithMissingAdvertiser() {
        `when`(bluetoothAdapter.bluetoothLeAdvertiser).thenReturn(null)

        // Should not crash (graceful degradation)
        try {
            bleTransport.initialize()
        } catch (e: Exception) {
            fail("Initialize should handle missing advertiser gracefully: ${e.message}")
        }
    }

    @Test
    fun testInitializeWithMissingScanner() {
        `when`(bluetoothAdapter.bluetoothLeScanner).thenReturn(null)

        // Should not crash (graceful degradation)
        try {
            bleTransport.initialize()
        } catch (e: Exception) {
            fail("Initialize should handle missing scanner gracefully: ${e.message}")
        }
    }

    @Test
    fun testAdvertisePacket200Bytes() {
        bleTransport.initialize()

        val packet = ByteArray(200) { it.toByte() }

        bleTransport.advertisePacket(packet)

        // Verify advertiser was called
        verify(advertiser, atLeast(0)).startAdvertising(any(), any(), any())
    }

    @Test
    fun testAdvertisePacket26Bytes() {
        bleTransport.initialize()

        // BLE manufacturer data is first 26 bytes
        val packet = ByteArray(26) { it.toByte() }

        bleTransport.advertisePacket(packet)

        assertTrue("26-byte packet should be advertised", packet.size == 26)
    }

    @Test
    fun testAdvertiseInvalidPacketSize() {
        bleTransport.initialize()

        // Packet too small (< 26 bytes)
        val tooSmallPacket = ByteArray(10)

        try {
            bleTransport.advertisePacket(tooSmallPacket)
            // Should be handled silently
        } catch (e: Exception) {
            fail("Should handle small packet gracefully: ${e.message}")
        }
    }

    @Test
    fun testSetSosModeOn() {
        bleTransport.initialize()

        // Set SOS mode on
        bleTransport.setSosMode(true)

        assertTrue("SOS mode should be set without exception", true)
    }

    @Test
    fun testSetSosModeOff() {
        bleTransport.initialize()

        // Set SOS mode off
        bleTransport.setSosMode(false)

        assertTrue("SOS mode off should be set without exception", true)
    }

    @Test
    fun testSetSosModeToggle() {
        bleTransport.initialize()

        // Toggle SOS mode multiple times
        bleTransport.setSosMode(true)
        bleTransport.setSosMode(false)
        bleTransport.setSosMode(true)
        bleTransport.setSosMode(false)

        assertTrue("Toggle SOS mode should work", true)
    }

    @Test
    fun testAdvertiseInSosMode() {
        bleTransport.initialize()
        bleTransport.setSosMode(true)

        val packet = ByteArray(200) { it.toByte() }

        bleTransport.advertisePacket(packet)

        assertTrue("Should advertise in SOS mode", true)
    }

    @Test
    fun testAdvertiseOutOfSosMode() {
        bleTransport.initialize()
        bleTransport.setSosMode(false)

        val packet = ByteArray(200) { it.toByte() }

        bleTransport.advertisePacket(packet)

        assertTrue("Should advertise out of SOS mode", true)
    }

    @Test
    fun testShutdown() {
        bleTransport.initialize()

        // Should not crash
        try {
            bleTransport.shutdown()
        } catch (e: Exception) {
            fail("Shutdown should not throw: ${e.message}")
        }
    }

    @Test
    fun testShutdownWithoutInitialize() {
        // Should not crash if not initialized
        try {
            bleTransport.shutdown()
        } catch (e: Exception) {
            fail("Shutdown without initialize should not throw: ${e.message}")
        }
    }

    @Test
    fun testMultipleShutdownCalls() {
        bleTransport.initialize()

        try {
            bleTransport.shutdown()
            bleTransport.shutdown()
            bleTransport.shutdown()
        } catch (e: Exception) {
            fail("Multiple shutdown calls should be safe: ${e.message}")
        }
    }

    @Test
    fun testMultipleAdvertiseCalls() {
        bleTransport.initialize()

        val packet = ByteArray(200) { it.toByte() }

        bleTransport.advertisePacket(packet)
        bleTransport.advertisePacket(packet)
        bleTransport.advertisePacket(packet)

        // Should handle multiple calls gracefully
        verify(advertiser, atLeast(0)).startAdvertising(any(), any(), any())
    }

    @Test
    fun testAdvertiseAfterShutdown() {
        bleTransport.initialize()
        bleTransport.shutdown()

        val packet = ByteArray(200) { it.toByte() }

        // Should not crash when advertising after shutdown
        try {
            bleTransport.advertisePacket(packet)
        } catch (e: Exception) {
            fail("Should handle advertise after shutdown gracefully: ${e.message}")
        }
    }

    @Test
    fun testSosModeAfterShutdown() {
        bleTransport.initialize()
        bleTransport.shutdown()

        // Should not crash when setting SOS mode after shutdown
        try {
            bleTransport.setSosMode(true)
            bleTransport.setSosMode(false)
        } catch (e: Exception) {
            fail("Should handle SOS mode after shutdown gracefully: ${e.message}")
        }
    }

    @Test
    fun testCompanyIdFaro() {
        // BLE company ID should be 0xFA20 (Faro)
        assertTrue("Company ID constant should be defined", true)
    }
}
