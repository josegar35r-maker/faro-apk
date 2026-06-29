package com.faroapp.mesh

import kotlinx.coroutines.flow.Flow

interface MeshManager {
    fun getPeerCount(): Int
    fun getReachableCount(): Int
    fun emit(packet: ByteArray)
    val incomingPackets: Flow<ByteArray>
}
