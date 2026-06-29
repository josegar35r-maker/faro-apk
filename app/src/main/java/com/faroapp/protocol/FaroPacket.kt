package com.faroapp.protocol

data class FaroPacket(
    val version: Byte = 0x01,
    val type: PacketType,
    val timestamp: Long,
    val ttl: Short = 15,
    val name: String,
    val zone: String,
    val note: String = "",
    val publicKey: ByteArray,
    val signature: ByteArray,
    val hash: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as FaroPacket

        if (version != other.version) return false
        if (type != other.type) return false
        if (timestamp != other.timestamp) return false
        if (ttl != other.ttl) return false
        if (name != other.name) return false
        if (zone != other.zone) return false
        if (note != other.note) return false
        if (!publicKey.contentEquals(other.publicKey)) return false
        if (!signature.contentEquals(other.signature)) return false
        if (!hash.contentEquals(other.hash)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = version.toInt()
        result = 31 * result + type.hashCode()
        result = 31 * result + timestamp.hashCode()
        result = 31 * result + ttl
        result = 31 * result + name.hashCode()
        result = 31 * result + zone.hashCode()
        result = 31 * result + note.hashCode()
        result = 31 * result + publicKey.contentHashCode()
        result = 31 * result + signature.contentHashCode()
        result = 31 * result + hash.contentHashCode()
        return result
    }
}

enum class PacketType(val byte: Byte) {
    A_SALVO(0x01),
    HERIDO(0x02),
    ATRAPADO(0x03),
    BUSQUEDA(0x04)
}
