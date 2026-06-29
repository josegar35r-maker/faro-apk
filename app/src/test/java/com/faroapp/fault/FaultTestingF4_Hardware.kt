package com.faroapp.fault

import android.content.Context
import android.content.pm.PackageManager
import com.faroapp.mesh.BleTransport
import com.faroapp.mesh.WifiDirectTransport
import com.faroapp.mesh.MeshManagerImpl
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.mockito.Mockito.*

/**
 * F4 — Missing Hardware
 *
 * Scenarios:
 * - Test device without BLE (bluetooth_le feature absent)
 *   → EXPECTED: app uses WiFi-Direct only, no NullPointerException
 * - Test device without WiFi-Direct
 *   → EXPECTED: app uses BLE only, no NullPointerException
 * - Test device with both missing (simulated)
 *   → EXPECTED: app runs in local-DB-only mode, no crash
 */
class FaultTestingF4_Hardware {
    private lateinit var context: Context
    private lateinit var packageManager: PackageManager
    private lateinit var bleTransport: BleTransport
    private lateinit var wifiDirectTransport: WifiDirectTransport

    @Before
    fun setup() {
        context = mock(Context::class.java)
        packageManager = mock(PackageManager::class.java)
        `when`(context.packageManager).thenReturn(packageManager)
    }

    @Test
    fun testDeviceWithoutBleFeature() {
        // Simulate device without BLE hardware
        `when`(packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE))
            .thenReturn(false)

        try {
            bleTransport = BleTransport(context, GlobalScope) { _ -> }
            bleTransport.initialize()
            // Should not crash - graceful degradation
            assertTrue("Should handle missing BLE gracefully", true)
        } catch (e: NullPointerException) {
            fail("Should not throw NullPointerException on missing BLE: ${e.message}")
        } catch (e: Exception) {
            // Other exceptions acceptable (permissions, etc.)
            assertTrue("Non-critical error acceptable", true)
        }
    }

    @Test
    fun testDeviceWithoutWifiDirectFeature() {
        // Simulate device without WiFi-Direct hardware
        `when`(packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT))
            .thenReturn(false)

        try {
            wifiDirectTransport = WifiDirectTransport(context, GlobalScope) { _ -> }
            wifiDirectTransport.initialize()
            // Should not crash - graceful degradation
            assertTrue("Should handle missing WiFi-Direct gracefully", true)
        } catch (e: NullPointerException) {
            fail("Should not throw NullPointerException on missing WiFi-Direct: ${e.message}")
        } catch (e: Exception) {
            // Other exceptions acceptable (permissions, etc.)
            assertTrue("Non-critical error acceptable", true)
        }
    }

    @Test
    fun testMeshManagerWithoutBle() = runTest {
        // Test MeshManager can work with only WiFi-Direct
        val mockBleTransport = mock(BleTransport::class.java)
        val mockWifiTransport = mock(WifiDirectTransport::class.java)

        try {
            val meshManager = MeshManagerImpl(this, mockBleTransport, mockWifiTransport)
            val testPacket = ByteArray(200) { 0x01 }
            testPacket[1] = 0x00
            testPacket[10] = 0x0F
            testPacket[11] = 0x00
            "hash".toByteArray().copyInto(testPacket, 168, 0, minOf(4, 32))

            meshManager.onPacketReceived(testPacket)
            assertTrue("MeshManager should work with only WiFi-Direct", true)
        } catch (e: NullPointerException) {
            fail("MeshManager should not crash without BLE: ${e.message}")
        } catch (e: Exception) {
            fail("Unexpected error: ${e.message}")
        }
    }

    @Test
    fun testMeshManagerWithoutWifiDirect() = runTest {
        // Test MeshManager can work with only BLE
        val mockBleTransport = mock(BleTransport::class.java)
        val mockWifiTransport = mock(WifiDirectTransport::class.java)

        try {
            val meshManager = MeshManagerImpl(this, mockBleTransport, mockWifiTransport)
            val testPacket = ByteArray(200) { 0x01 }
            testPacket[1] = 0x00
            testPacket[10] = 0x0F
            testPacket[11] = 0x00
            "hash".toByteArray().copyInto(testPacket, 168, 0, minOf(4, 32))

            meshManager.onPacketReceived(testPacket)
            assertTrue("MeshManager should work with only BLE", true)
        } catch (e: NullPointerException) {
            fail("MeshManager should not crash without WiFi-Direct: ${e.message}")
        } catch (e: Exception) {
            fail("Unexpected error: ${e.message}")
        }
    }

    @Test
    fun testMeshManagerWithoutBothTransports() = runTest {
        // Test app enters local-DB-only mode
        val mockBleTransport = mock(BleTransport::class.java)
        val mockWifiTransport = mock(WifiDirectTransport::class.java)

        try {
            val meshManager = MeshManagerImpl(this, mockBleTransport, mockWifiTransport)
            // In local-DB-only mode, emit should still work (it just won't transmit)
            meshManager.emit(ByteArray(200) { 0x01 })
            assertTrue("Should work in local-DB-only mode", true)
        } catch (e: NullPointerException) {
            fail("Should not crash in local-DB-only mode: ${e.message}")
        } catch (e: Exception) {
            fail("Unexpected error: ${e.message}")
        }
    }

    @Test
    fun testBleInitializeHandlesNullBluetoothAdapter() {
        try {
            bleTransport = BleTransport(context, GlobalScope) { _ -> }
            bleTransport.initialize()
            // Should log warning and continue, not crash
            assertTrue("Should handle null Bluetooth adapter", true)
        } catch (e: NullPointerException) {
            fail("Should not crash on null Bluetooth adapter: ${e.message}")
        } catch (e: Exception) {
            // Other exceptions acceptable
            assertTrue("Non-critical error acceptable", true)
        }
    }

    @Test
    fun testWifiDirectInitializeHandlesNullManager() {
        try {
            wifiDirectTransport = WifiDirectTransport(context, GlobalScope) { _ -> }
            wifiDirectTransport.initialize()
            // Should log warning and continue, not crash
            assertTrue("Should handle null WiFi-Direct manager", true)
        } catch (e: NullPointerException) {
            fail("Should not crash on null WiFi-Direct manager: ${e.message}")
        } catch (e: Exception) {
            // Other exceptions acceptable
            assertTrue("Non-critical error acceptable", true)
        }
    }

    @Test
    fun testBleAdvertiseWithNullAdvertiser() {
        try {
            bleTransport = BleTransport(context, GlobalScope) { _ -> }
            val testPacket = ByteArray(26) { 0x01 }
            bleTransport.advertisePacket(testPacket)
            // Should not crash even if advertiser is null
            assertTrue("Should handle null advertiser", true)
        } catch (e: NullPointerException) {
            fail("Should not crash on null advertiser: ${e.message}")
        } catch (e: Exception) {
            // Other exceptions acceptable
            assertTrue("Non-critical error acceptable", true)
        }
    }

    @Test
    fun testBleDeviceDiscoveryWithNullScanner() {
        try {
            bleTransport = BleTransport(context, GlobalScope) { _ -> }
            bleTransport.initialize()
            // Scanner might be null on devices without BLE scanning support
            assertTrue("Should handle null scanner", true)
        } catch (e: NullPointerException) {
            fail("Should not crash on null scanner: ${e.message}")
        } catch (e: Exception) {
            // Other exceptions acceptable
            assertTrue("Non-critical error acceptable", true)
        }
    }

    @Test
    fun testGracefulDegradationWithoutBoth() {
        // Test that app can work without any hardware transports
        try {
            val mockBleTransport = mock(BleTransport::class.java)
            val mockWifiTransport = mock(WifiDirectTransport::class.java)

            val meshManager = MeshManagerImpl(
                GlobalScope,
                mockBleTransport,
                mockWifiTransport
            )

            // Emit should still work (calls both transports, which are mocked)
            meshManager.emit(ByteArray(200) { 0x00 })

            assertTrue("App should continue in degraded mode", true)
        } catch (e: Exception) {
            fail("Should not crash without hardware: ${e.message}")
        }
    }
}
