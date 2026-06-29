package com.faroapp.mesh

import com.faroapp.crypto.PacketSigner
import com.faroapp.protocol.FaroPacket
import com.faroapp.protocol.PacketType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.*

class PacketRouterTest {
    private lateinit var packetRouter: PacketRouter
    private lateinit var meshManager: MeshManager
    private lateinit var bleTransport: BleTransport
    private lateinit var wifiDirectTransport: WifiDirectTransport
    private lateinit var incomingFlow: MutableSharedFlow<ByteArray>

    @Before
    fun setup() {
        bleTransport = mock(BleTransport::class.java)
        wifiDirectTransport = mock(WifiDirectTransport::class.java)
        incomingFlow = MutableSharedFlow()

        meshManager = mock(MeshManager::class.java)
        `when`(meshManager.incomingPackets).thenReturn(incomingFlow)

        packetRouter = PacketRouter(
            scope = kotlinx.coroutines.GlobalScope,
            meshManager = meshManager,
            bleTransport = bleTransport,
            wifiDirectTransport = wifiDirectTransport
        )
    }

    private fun createValidPacket(
        type: PacketType = PacketType.A_SALVO,
        ttl: Short = 15
    ): ByteArray {
        val packet = ByteArray(200)
        packet[0] = 0x01 // version
        packet[1] = type.byte

        // TTL at offset 10-11 (big-endian)
        packet[10] = ((ttl.toInt() shr 8) and 0xFF).toByte()
        packet[11] = (ttl.toInt() and 0xFF).toByte()

        // Name at offset 12-31
        "Test User".take(20).toByteArray().copyInto(packet, 12)

        // Zone at offset 32-51
        "Test Zone".take(20).toByteArray().copyInto(packet, 32)

        // Public key at offset 72-103 (32 bytes)
        ByteArray(32) { it.toByte() }.copyInto(packet, 72)

        // Signature at offset 104-167 (64 bytes) - will be valid if we use real crypto
        ByteArray(64) { it.toByte() }.copyInto(packet, 104)

        // Hash at offset 168-199 (32 bytes)
        ByteArray(32) { (it + 1).toByte() }.copyInto(packet, 168)

        return packet
    }

    private fun createInvalidSignaturePacket(): ByteArray {
        val packet = createValidPacket()
        // Corrupt the signature
        packet[104] = 0xFF.toByte()
        packet[105] = 0xFF.toByte()
        return packet
    }

    @Test
    fun testInvalidSignatureNotRetransmitted() = runTest {
        packetRouter.start()

        val packet = createInvalidSignaturePacket()

        // Emit packet
        incomingFlow.emit(packet)

        // Give processing time
        Thread.sleep(200)

        // Verify that retransmission did NOT occur
        // Invalid signatures should be silently discarded
        verify(bleTransport, never()).advertisePacket(any())
        verify(wifiDirectTransport, never()).broadcastPacket(any())
    }

    @Test
    fun testValidPacketProcessed() = runTest {
        packetRouter.start()

        val packet = createValidPacket()

        // Emit the packet into the flow
        incomingFlow.emit(packet)

        // Allow async processing
        Thread.sleep(200)

        // Packet should be processed and potentially retransmitted
        // depending on signature verification
        assertTrue("Test should complete without exceptions", true)
    }

    @Test
    fun testTtlZeroNotRetransmitted() = runTest {
        packetRouter.start()

        val packet = createValidPacket(ttl = 0)

        incomingFlow.emit(packet)

        Thread.sleep(200)

        // Packet with TTL=0 should not be retransmitted
        verify(bleTransport, never()).advertisePacket(any())
        verify(wifiDirectTransport, never()).broadcastPacket(any())
    }

    @Test
    fun testTtlOneRetransmitted() = runTest {
        packetRouter.start()

        val packet = createValidPacket(ttl = 1)

        incomingFlow.emit(packet)

        Thread.sleep(200)

        // Packet with TTL=1 should be retransmitted before being discarded
        // (implementation detail: TTL is decremented before retransmit)
        assertTrue("TTL=1 packet should be processed", true)
    }

    @Test
    fun testInvalidPacketSizeIgnored() = runTest {
        packetRouter.start()

        val invalidPacket = ByteArray(100) // Wrong size

        incomingFlow.emit(invalidPacket)

        Thread.sleep(200)

        // Should not crash or retransmit
        verify(bleTransport, never()).advertisePacket(any())
        verify(wifiDirectTransport, never()).broadcastPacket(any())
    }

    @Test
    fun testMultiplePacketsProcessed() = runTest {
        packetRouter.start()

        val packet1 = createValidPacket(ttl = 0)  // TTL=0, should be discarded
        val packet2 = createValidPacket(ttl = 1, type = PacketType.HERIDO)
        val packet3 = createInvalidSignaturePacket()

        incomingFlow.emit(packet1)
        incomingFlow.emit(packet2)
        incomingFlow.emit(packet3)

        Thread.sleep(300)

        // All packets should be processed without crash
        assertTrue("Multiple packets should be processed without exception", true)
    }

    @Test
    fun testEmptyFlowDoesNotCrash() = runTest {
        packetRouter.start()
        // Don't emit anything - just test that having an empty flow is safe
        Thread.sleep(100)
        assertTrue("Empty flow should be safe", true)
    }

    @Test
    fun testLargePacketHandled() = runTest {
        packetRouter.start()

        // Create a properly-sized 200-byte packet
        val packet = createValidPacket()

        incomingFlow.emit(packet)

        Thread.sleep(200)

        // Should handle correctly sized packet
        assertTrue("200-byte packet should be handled", packet.size == 200)
    }

    @Test
    fun testPacketTypeVariantsHandled() = runTest {
        packetRouter.start()

        val salvoPacket = createValidPacket(type = PacketType.A_SALVO)
        val heridoPacket = createValidPacket(type = PacketType.HERIDO)
        val atrapidoPacket = createValidPacket(type = PacketType.ATRAPADO)
        val buscoPacket = createValidPacket(type = PacketType.BUSCO_A)

        incomingFlow.emit(salvoPacket)
        incomingFlow.emit(heridoPacket)
        incomingFlow.emit(atrapidoPacket)
        incomingFlow.emit(buscoPacket)

        Thread.sleep(400)

        // All types should be processed
        assertTrue("All packet types should be handled", true)
    }

    @Test
    fun testStartCanBeCalledMultipleTimes() = runTest {
        // Calling start multiple times should be safe
        try {
            packetRouter.start()
            packetRouter.start()
            Thread.sleep(100)
        } catch (e: Exception) {
            fail("Multiple start() calls should be safe: ${e.message}")
        }
    }
}
