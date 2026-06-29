# DB/BRIDGE Module Implementation Guide

## Overview

The DB/BRIDGE module provides:
1. **Local persistence** via Room SQLite database
2. **Network connectivity detection** for upload readiness
3. **Cloud synchronization** to the Faro bridge at maritimexus.com

## Directory Structure

```
app/src/main/java/com/faroapp/
├── db/
│   ├── FaroDatabase.kt          # Room database singleton
│   ├── PersonRecord.kt          # Room entity
│   ├── PersonDao.kt             # Room DAO interface
│   ├── RecordCleanupScheduler.kt # 72h retention cleanup
│   └── DbIntegrationHelper.kt   # Initialization helper
└── bridge/
    ├── BridgeDetector.kt        # Network connectivity monitor
    └── SyncUploader.kt          # Cloud sync to maritimexus.com
```

## Quick Start

### 1. Initialize in MainActivity

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    
    val dbComponents = DbIntegrationHelper.initialize(this, lifecycleScope)
    val personDao = dbComponents.personDao
    val syncUploader = dbComponents.syncUploader
    val bridgeDetector = dbComponents.bridgeDetector
}
```

### 2. Insert a Record

```kotlin
val record = PersonRecord(
    hash = "abc123def456",
    type = "A_SALVO",
    name = "Juan García",
    zone = "Caracas, Libertador",
    note = "Safe at home",
    timestamp = System.currentTimeMillis(),
    publicKey = "ed25519pubkey...",
    hopCount = 2,
    synced = false
)

lifecycleScope.launch {
    personDao.insert(record)
}
```

### 3. Search Records

```kotlin
// Search by name (reactive, updates UI automatically)
personDao.searchByName("Juan").collect { results ->
    adapter.setData(results)
}

// Get recent activity
personDao.getRecentActivity(limit = 20).collect { timeline ->
    timelineAdapter.setData(timeline)
}

// Get by type
personDao.searchByType("HERIDO").collect { injured ->
    injuredAdapter.setData(injured)
}
```

### 4. Monitor Internet & Sync

```kotlin
// BridgeDetector automatically observes internet
// SyncUploader.triggerSync() is called when internet is available

// Optional: manually trigger sync
syncUploader.triggerSync()

// Monitor connection state
lifecycleScope.launch {
    bridgeDetector.hasInternet.collect { isConnected ->
        if (isConnected) {
            Log.d("App", "Bridge available")
        }
    }
}
```

## Architecture Decisions

### Database Strategy

- **Entity**: PersonRecord (@Entity)
- **Indices**: name, zone, type, timestamp, synced
- **Retention**: 72 hours (fallbackToDestructiveMigration)
- **Deduplication**: OnConflictStrategy.IGNORE on hash PK

### Reactive Architecture

- **Flow<>** for queries (searchByName, searchByType, getRecentActivity)
  - Automatically updates UI when data changes
  - Used by SearchFragment and HomeFragment
  
- **Suspend functions** for operations (insert, getPendingSync, markSynced)
  - Direct, immediate access
  - Used by SyncUploader for background sync

### Network Resilience

**BridgeDetector**:
- Reactive callback on network state changes
- Fallback: WorkManager periodic check (60s)
- No crash on network loss
- StateFlow<Boolean> for subscribers

**SyncUploader**:
- Only uploads when internet is available
- Silent retry on network failure
- No infinite retry loops
- Uses HttpURLConnection (native Android, no OkHttp)

### Cleanup Strategy

**RecordCleanupScheduler**:
- WorkManager periodic job (daily)
- Deletes records > 72 hours old
- Respects battery constraints
- Non-blocking (uses suspend functions)

## Testing

Run tests with:
```bash
./gradlew testDebug
```

Test files:
- `PersonDaoTest.kt` — deduplication, search, sync tracking
- `BridgeDetectorTest.kt` — network state, no crash
- `SyncUploaderTest.kt` — upload, retry, error handling
- `FaroDatabaseTest.kt` — singleton pattern
- `RecordCleanupSchedulerTest.kt` — cleanup scheduling

Critical test scenarios:
- Insert same hash twice → only 1 record persists
- getPendingSync() returns only synced=false
- Records 73h old are deleted
- Network down → no crash, no infinite retry

## API Contract

### PersonDao

```kotlin
// Insert operations
suspend fun insert(record: PersonRecord)
suspend fun insertAll(records: List<PersonRecord>)

// Search operations (reactive)
fun searchByName(query: String): Flow<List<PersonRecord>>
fun searchByType(type: String): Flow<List<PersonRecord>>
fun getRecentActivity(limit: Int = 20): Flow<List<PersonRecord>>

// Sync operations
suspend fun getPendingSync(): List<PersonRecord>
suspend fun getPendingSyncCount(): Int
suspend fun markSynced(hashes: List<String>)

// Maintenance
suspend fun deleteOlderThan(cutoffTime: Long)
suspend fun getRecordCount(): Int
```

### BridgeDetector

```kotlin
// StateFlow emits true/false for internet availability
val hasInternet: StateFlow<Boolean>

// Cleanup
fun stop()
```

### SyncUploader

```kotlin
// Manual sync trigger (also called automatically when internet available)
fun triggerSync()
```

## Deployment Notes

### APK Size Impact
- Room library: ~80 KB
- SQLite: ~40 KB
- Total DB/BRIDGE contribution: ~120 KB

### Permissions Required
```xml
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
```

### Dependencies
```gradle
implementation("androidx.room:room-runtime:2.6.1")
implementation("androidx.room:room-ktx:2.6.1")
kapt("androidx.room:room-compiler:2.6.1")
implementation("androidx.work:work-runtime-ktx:2.8.1")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
```

## Known Limitations

1. **Offline operation**: All data stored locally; sync requires internet
2. **Batch size**: No pagination for getPendingSync() - assumes < 1000 pending
3. **Duplicate detection**: By hash only - same person/zone combo with different data overwrites
4. **Network timeout**: Fixed 10s connect + 10s read; no configurable retry backoff

## Future Enhancements

- [ ] Pagination for large result sets
- [ ] Batch upload pagination (chunked by 100 records)
- [ ] Exponential backoff for sync failures
- [ ] Database encryption (EncryptedSharedPreferences backup)
- [ ] Metrics logging (records stored, synced, deleted)
- [ ] Compression for network transfers
