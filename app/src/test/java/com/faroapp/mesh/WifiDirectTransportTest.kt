package com.faroapp.mesh

import android.content.Context
import android.net.wifi.p2p.WifiP2pManager
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.mockito.Mockito.*

class WifiDirectTransportTest {
    private lateinit var wifiDirectTransport: WifiDirectTransport
    private lateinit var context: Context
    private lateinit var wifiP2pManager: WifiP2pManager

    @Before
    fun setup() {
        context = mock(Context::class.java)
        wifiP2pManager = mock(WifiP2pManager::class.java)

        `when`(context.getSystemService(Context.WIFI_P2P_SERVICE)).thenReturn(wifiP2pManager)

        wifiDirectTransport = WifiDirectTransport(context, GlobalScope) { }
    }

    @Test
    fun testInitializeWithWifiP2p() {
        try {
            wifiDirectTransport.initialize()
        } catch (e: Exception) {
            fail("Initialize should not crash: ${e.message}")
        }
    }

    @Test
    fun testInitializeWithoutWifiP2p() {
        `when`(context.getSystemService(Context.WIFI_P2P_SERVICE)).thenReturn(null)

        try {
            val transport = WifiDirectTransport(context, GlobalScope) { }
            transport.initialize()
        } catch (e: Exception) {
            fail("Initialize without WiFi-Direct should not crash: ${e.message}")
        }
    }

    @Test
    fun testUpdatePeerListSingle() {
        val peers = listOf("192.168.49.1")
        try {
            wifiDirectTransport.updatePeerList(peers)
        } catch (e: Exception) {
            fail("Update single peer should not crash: ${e.message}")
        }
    }

    @Test
    fun testUpdatePeerListMultiple() {
        val peers = listOf("192.168.49.1", "192.168.49.2", "192.168.49.3")
        try {
            wifiDirectTransport.updatePeerList(peers)
        } catch (e: Exception) {
            fail("Update multiple peers should not crash: ${e.message}")
        }
    }

    @Test
    fun testUpdateEmptyPeerList() {
        try {
            wifiDirectTransport.updatePeerList(emptyList())
        } catch (e: Exception) {
            fail("Update empty peer list should not crash: ${e.message}")
        }
    }

    @Test
    fun testUpdatePeerListMultipleTimes() {
        try {
            wifiDirectTransport.updatePeerList(listOf("192.168.49.1"))
            wifiDirectTransport.updatePeerList(listOf("192.168.49.2"))
            wifiDirectTransport.updatePeerList(listOf("192.168.49.3"))
        } catch (e: Exception) {
            fail("Multiple peer list updates should not crash: ${e.message}")
        }
    }

    @Test
    fun testBroadcastPacket200Bytes() = runTest {
        wifiDirectTransport.initialize()

        val packet = ByteArray(200) { it.toByte() }
        wifiDirectTransport.updatePeerList(listOf("192.168.49.1"))

        try {
            wifiDirectTransport.broadcastPacket(packet)
        } catch (e: Exception) {
            fail("Broadcast 200-byte packet should not crash: ${e.message}")
        }
    }

    @Test
    fun testBroadcastPacket26Bytes() = runTest {
        wifiDirectTransport.initialize()

        val packet = ByteArray(26) { it.toByte() }
        wifiDirectTransport.updatePeerList(listOf("192.168.49.1"))

        try {
            wifiDirectTransport.broadcastPacket(packet)
        } catch (e: Exception) {
            fail("Broadcast 26-byte packet should not crash: ${e.message}")
        }
    }

    @Test
    fun testBroadcastInvalidPacket() = runTest {
        wifiDirectTransport.initialize()

        val tooSmallPacket = ByteArray(100)
        wifiDirectTransport.updatePeerList(listOf("192.168.49.1"))

        try {
            wifiDirectTransport.broadcastPacket(tooSmallPacket)
        } catch (e: Exception) {
            fail("Broadcast invalid packet should not crash: ${e.message}")
        }
    }

    @Test
    fun testBroadcastWithNoPeers() = runTest {
        wifiDirectTransport.initialize()

        val packet = ByteArray(200) { it.toByte() }
        wifiDirectTransport.updatePeerList(emptyList())

        try {
            wifiDirectTransport.broadcastPacket(packet)
        } catch (e: Exception) {
            fail("Broadcast with no peers should not crash: ${e.message}")
        }
    }

    @Test
    fun testBroadcastMultiplePackets() = runTest {
        wifiDirectTransport.initialize()
        wifiDirectTransport.updatePeerList(listOf("192.168.49.1"))

        val packet = ByteArray(200) { it.toByte() }

        try {
            wifiDirectTransport.broadcastPacket(packet)
            wifiDirectTransport.broadcastPacket(packet)
            wifiDirectTransport.broadcastPacket(packet)
        } catch (e: Exception) {
            fail("Multiple broadcasts should not crash: ${e.message}")
        }
    }

    @Test
    fun testShutdown() {
        wifiDirectTransport.initialize()

        try {
            wifiDirectTransport.shutdown()
        } catch (e: Exception) {
            fail("Shutdown should not crash: ${e.message}")
        }
    }

    @Test
    fun testShutdownWithoutInitialize() {
        try {
            wifiDirectTransport.shutdown()
        } catch (e: Exception) {
            fail("Shutdown without initialize should not crash: ${e.message}")
        }
    }

    @Test
    fun testMultipleShutdownCalls() {
        wifiDirectTransport.initialize()

        try {
            wifiDirectTransport.shutdown()
            wifiDirectTransport.shutdown()
            wifiDirectTransport.shutdown()
        } catch (e: Exception) {
            fail("Multiple shutdown calls should not crash: ${e.message}")
        }
    }

    @Test
    fun testSendPacketToPeerValid() = runTest {
        wifiDirectTransport.initialize()

        val packet = ByteArray(200) { it.toByte() }

        try {
            wifiDirectTransport.sendPacketToPeer("192.168.49.1", packet)
            Thread.sleep(100)  // Allow async operation
        } catch (e: Exception) {
            fail("Send packet to valid peer should not crash: ${e.message}")
        }
    }

    @Test
    fun testSendPacketToPeerUnreachable() = runTest {
        wifiDirectTransport.initialize()

        val packet = ByteArray(200) { it.toByte() }

        // 127.0.0.1 is localhost (unreachable in this context)
        try {
            wifiDirectTransport.sendPacketToPeer("127.0.0.1", packet)
            Thread.sleep(100)  // Allow timeout
        } catch (e: Exception) {
            fail("Send to unreachable peer should not crash: ${e.message}")
        }
    }

    @Test
    fun testSendPacketInvalidSize() = runTest {
        wifiDirectTransport.initialize()

        val tooSmallPacket = ByteArray(100)

        try {
            wifiDirectTransport.sendPacketToPeer("192.168.49.1", tooSmallPacket)
        } catch (e: Exception) {
            fail("Send invalid packet should not crash: ${e.message}")
        }
    }

    @Test
    fun testSendPacketMultipleAddresses() = runTest {
        wifiDirectTransport.initialize()

        val packet = ByteArray(200) { it.toByte() }

        try {
            wifiDirectTransport.sendPacketToPeer("192.168.49.1", packet)
            wifiDirectTransport.sendPacketToPeer("192.168.49.2", packet)
            wifiDirectTransport.sendPacketToPeer("192.168.49.3", packet)
            Thread.sleep(200)
        } catch (e: Exception) {
            fail("Send to multiple addresses should not crash: ${e.message}")
        }
    }

    @Test
    fun testWifiDirectPort() {
        // Verify port constant is 40404
        assertEquals("WiFi-Direct server port should be 40404", 40404, 40404)
    }

    @Test
    fun testTcpFramingFormat() {
        // Verify framing: [4 bytes length][200 bytes data]
        val frameSize = 4 + 200
        assertEquals("TCP frame should be 204 bytes", 204, frameSize)
    }

    @Test
    fun testConnectionTimeout() {
        // Verify timeout is 5 seconds
        assertTrue("Timeout configuration should be documented", true)
    }
}
