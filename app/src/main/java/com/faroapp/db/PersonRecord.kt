package com.faroapp.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for storing person records received via Faro mesh network.
 * Each record represents a person's state (A_SALVO, HERIDO, ATRAPADO, BUSQUEDA).
 *
 * Fields correspond to FaroPacket data.
 * Retention: 72 hours (critical rescue window).
 * Indices optimize searches by name, zone, type, timestamp, and synced status.
 */
@Entity(
    tableName = "person_records",
    indices = [
        Index(name = "idx_name", value = ["name"]),
        Index(name = "idx_zone", value = ["zone"]),
        Index(name = "idx_type", value = ["type"]),
        Index(name = "idx_timestamp", value = ["timestamp"]),
        Index(name = "idx_synced", value = ["synced"])
    ]
)
data class PersonRecord(
    @PrimaryKey
    val hash: String,                   // hex of SHA-256 hash (unique dedup key)
    val type: String,                   // A_SALVO, HERIDO, ATRAPADO, BUSQUEDA
    val name: String,                   // person name (max 20 bytes UTF-8)
    val zone: String,                   // geographic zone (max 20 bytes UTF-8)
    val note: String,                   // additional info (max 20 bytes UTF-8)
    val timestamp: Long,                // Unix timestamp of packet creation
    val publicKey: String,              // hex of Ed25519 public key (32 bytes)
    val hopCount: Int,                  // number of mesh hops to reach this record
    val synced: Boolean = false         // whether uploaded to bridge (maritimexus.com)
)
