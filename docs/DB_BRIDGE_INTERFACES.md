# DB/BRIDGE Module — Public Interfaces

## Core Exports for Integration

The DB/BRIDGE module exposes these interfaces for other modules:

### 1. PersonDao — Local Data Access

Location: com.faroapp.db.PersonDao

Key behaviors:
- insert(): OnConflictStrategy.IGNORE (deduplicates by hash)
- searchByName/Type(): Reactive (Flow) for UI binding
- getPendingSync(): Non-Flow (immediate access for SyncUploader)
- deleteOlderThan(): Called by cleanup scheduler (72h window)

Access via:
```kotlin
val db = FaroDatabase.getInstance(context)
val dao = db.personDao()
```

### 2. FaroDatabase — Database Singleton

Location: com.faroapp.db.FaroDatabase

- getInstance(context: Context): FaroDatabase
- personDao(): PersonDao

### 3. BridgeDetector — Connectivity Monitor

Location: com.faroapp.bridge.BridgeDetector

- hasInternet: StateFlow<Boolean> (reactive internet availability)
- stop() (cleanup)

### 4. SyncUploader — Cloud Synchronization

Location: com.faroapp.bridge.SyncUploader

- triggerSync() (manual sync trigger, also automatic on internet)
- Observes BridgeDetector.hasInternet
- POSTs to https://maritimexus.com/faro/api/batch

### 5. DbIntegrationHelper — Initialization

Location: com.faroapp.db.DbIntegrationHelper

- initialize(context, lifecycleScope): Components
- Returns all initialized DB/BRIDGE components

## Data Model: PersonRecord

@Entity with fields:
- hash: String (SHA-256, PrimaryKey)
- type: String (A_SALVO, HERIDO, ATRAPADO, BUSQUEDA)
- name: String
- zone: String
- note: String
- timestamp: Long
- publicKey: String (Ed25519 hex)
- hopCount: Int
- synced: Boolean

Indices: name, zone, type, timestamp, synced

## Integration Points

### CRYPTO → DB/BRIDGE
1. After PacketSigner creates signed FaroPacket
2. Extract hash and create PersonRecord
3. Call dao.insert(record)

### MESH → DB/BRIDGE
1. When PacketRouter verifies packet
2. Create PersonRecord, increment hopCount
3. Call dao.insert(record)

### UI → DB/BRIDGE
1. SearchFragment observes dao.searchByName(query)
2. HomeFragment observes bridgeDetector.hasInternet
3. Timeline observes dao.getRecentActivity()

## Endpoint Contract

POST https://maritimexus.com/faro/api/batch

Request: {"records": [PersonRecord, ...]}
Response: HTTP 200 on success

## Test Coverage

- Deduplication: same hash → 1 record
- Pending sync: only synced=false
- Expiration: records 73h old deleted
- Network resilience: no crash on loss

