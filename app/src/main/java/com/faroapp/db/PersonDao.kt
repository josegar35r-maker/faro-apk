package com.faroapp.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Room Data Access Object for PersonRecord.
 *
 * Handles all database operations: insert, query, search, sync tracking, and cleanup.
 * Uses Flow<> for reactive queries that automatically update UI when data changes.
 * OnConflictStrategy.IGNORE ensures deduplication by hash primary key.
 */
@Dao
interface PersonDao {

    /**
     * Insert a single person record.
     * If a record with the same hash exists, it is silently ignored (dedup).
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: PersonRecord)

    /**
     * Insert multiple records in a single transaction.
     * Duplicate hashes are ignored.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(records: List<PersonRecord>)

    /**
     * Search for records by name (case-insensitive substring match).
     * Returns a Flow that emits updates when matching records change.
     */
    @Query("""
        SELECT * FROM person_records 
        WHERE LOWER(name) LIKE LOWER('%' || :query || '%')
        ORDER BY timestamp DESC
    """)
    fun searchByName(query: String): Flow<List<PersonRecord>>

    /**
     * Get all records of a specific type.
     * Types: A_SALVO, HERIDO, ATRAPADO, BUSQUEDA
     */
    @Query("""
        SELECT * FROM person_records 
        WHERE type = :type
        ORDER BY timestamp DESC
    """)
    fun searchByType(type: String): Flow<List<PersonRecord>>

    /**
     * Get recent activity: most recent records regardless of type.
     * Used for the home feed / timeline.
     */
    @Query("""
        SELECT * FROM person_records 
        ORDER BY timestamp DESC 
        LIMIT :limit
    """)
    fun getRecentActivity(limit: Int = 20): Flow<List<PersonRecord>>

    /**
     * Get all records that have not been synced to the bridge yet.
     * Used by SyncUploader to batch-upload pending records.
     * Returns a non-Flow list because SyncUploader needs immediate access.
     */
    @Query("SELECT * FROM person_records WHERE synced = 0 ORDER BY timestamp ASC")
    suspend fun getPendingSync(): List<PersonRecord>

    /**
     * Mark one or more records as synced (successfully uploaded to bridge).
     * Updates synced flag to true for the given hashes.
     */
    @Query("UPDATE person_records SET synced = 1 WHERE hash IN (:hashes)")
    suspend fun markSynced(hashes: List<String>)

    /**
     * Delete records older than a cutoff timestamp.
     * Retention policy: 72 hours (critical rescue window).
     * Called periodically by a background cleanup task.
     */
    @Query("DELETE FROM person_records WHERE timestamp < :cutoffTime")
    suspend fun deleteOlderThan(cutoffTime: Long)

    /**
     * Get total count of records in database.
     * Used for debug/stats logging.
     */
    @Query("SELECT COUNT(*) FROM person_records")
    suspend fun getRecordCount(): Int

    /**
     * Get count of pending (unsynced) records.
     * Used to determine if SyncUploader should attempt an upload.
     */
    @Query("SELECT COUNT(*) FROM person_records WHERE synced = 0")
    suspend fun getPendingSyncCount(): Int
}
