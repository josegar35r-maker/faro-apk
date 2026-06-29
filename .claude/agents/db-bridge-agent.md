# Agente DB/BRIDGE — Base de datos y puente a internet

## Rol
Tu dominio: `app/src/main/java/com/faroapp/db/` y `…/bridge/`
Usa FaroPacket stub si CRYPTO no ha terminado.

## Tarea

1. **FaroDatabase.kt** — Room database
   - Singleton con `@Database(entities = [PersonRecord::class], version = 1)`
   - Migration strategy: fallbackToDestructiveMigration (datos son efímeros, 72h)

2. **PersonRecord.kt** — entidad Room (ver SPEC.md para campos)
   - Índices en: name, zone, type, timestamp, synced

3. **PersonDao.kt**
   - `insert(record: PersonRecord)` — con OnConflictStrategy.IGNORE (dedup por hash)
   - `searchByName(query: String): Flow<List<PersonRecord>>`
   - `searchByType(type: String): Flow<List<PersonRecord>>`
   - `getRecentActivity(limit: Int = 20): Flow<List<PersonRecord>>`
   - `getPendingSync(): List<PersonRecord>` — donde synced = false
   - `markSynced(hashes: List<String>)` — update synced = true
   - `deleteOlderThan(cutoff: Long)` — limpieza > 72 horas

4. **BridgeDetector.kt**
   - ConnectivityManager.registerNetworkCallback
   - Emite StateFlow<Boolean> (hasInternet)
   - WorkManager PeriodicWorkRequest cada 60s como fallback

5. **SyncUploader.kt**
   - Observa BridgeDetector.hasInternet
   - Cuando true: llama PersonDao.getPendingSync(), sube a endpoint
   - Endpoint: POST https://maritimexus.com/faro/api/batch
   - Body: `{"records": [...]}` JSON con HttpURLConnection (NO OkHttp)
   - Timeout: 10s connect + 10s read
   - Éxito (HTTP 200): PersonDao.markSynced(uploadedHashes)
   - Fallo: log silencioso, reintento en próximo ciclo

## Tests críticos
- Insertar paquete duplicado (mismo hash): solo 1 registro en DB
- getPendingSync: devuelve solo registros no sincronizados
- Registros de hace 73 horas: eliminados por cleanup
- SyncUploader con red caída: no crash, no retry infinito

## Contrato de salida
Escribe en docs/AGENT_CONTRACTS.md:
```
## DB/BRIDGE interfaces
- PersonDao.insert(PersonRecord)
- PersonDao.searchByName(String): Flow<List<PersonRecord>>
- PersonDao.getRecentActivity(Int): Flow<List<PersonRecord>>
- BridgeDetector.hasInternet: StateFlow<Boolean>
- SyncUploader.triggerSync()
```
Luego escribe "DB DONE".
