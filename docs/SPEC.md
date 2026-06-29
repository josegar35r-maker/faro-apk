# FARO · Especificación técnica completa

## Contexto del problema
Terremoto 7.2 + 7.5 el 24 junio 2026 en Venezuela. 50.000+ desaparecidos.
Telecomunicaciones caídas. Internet censurado (200+ dominios bloqueados).
Las familias en la diáspora no saben si sus seres queridos viven.

## Qué hace Faro
1. Emite un "estado de persona" (200 bytes) por BLE y WiFi-Direct
2. Cada teléfono con Faro retransmite lo que recibe (mesh multi-hop)
3. Cuando un teléfono del enjambre detecta señal celular, sube los estados
   acumulados a maritimexus.com/faro/api (el "puente")
4. La diáspora busca por nombre en maritimexus.com/faro sin necesitar la app

## Restricciones de diseño
- CERO internet requerido para funcionar
- CERO registro de cuenta (la identidad es una clave Ed25519 generada en el dispositivo)
- CERO servidor central que pueda ser bloqueado (el puente es opcional, no estructural)
- APK < 5 MB para distribuirse por WhatsApp (límite de adjunto)
- Funciona en Android 7.0+ (cubre ~95% de Venezuela)
- Consume < 15% de batería por hora en modo activo; < 3% en modo baliza SOS

## Módulo CRYPTO
### FaroKeyStore.kt
- Genera par Ed25519 (seed 32 bytes de SecureRandom) en primer arranque
- Guarda en Android Keystore (API 23+) o SharedPreferences cifradas (fallback)
- Expone: `getPublicKey(): ByteArray` y `sign(payload: ByteArray): ByteArray`

### PacketSigner.kt
- `sign(packet: FaroPacket): ByteArray` — firma bytes [0..103] del paquete
- `verify(raw: ByteArray): Boolean` — verifica firma antes de retransmitir

### FaroPacket.kt (data class)
```kotlin
data class FaroPacket(
    val version: Byte = 0x01,
    val type: PacketType,         // enum: A_SALVO, HERIDO, ATRAPADO, BUSQUEDA
    val timestamp: Long,
    val ttl: Short = 15,
    val name: String,             // max 20 bytes UTF-8
    val zone: String,             // max 20 bytes UTF-8
    val note: String = "",        // max 20 bytes UTF-8
    val publicKey: ByteArray,     // 32 bytes
    val signature: ByteArray,     // 64 bytes (calculada al serializar)
    val hash: ByteArray           // 32 bytes SHA-256
)
```

### PacketSerializer.kt
- `serialize(packet: FaroPacket): ByteArray` — produce exactamente 200 bytes
- `deserialize(raw: ByteArray): FaroPacket?` — null si formato inválido
- `dedupKey(raw: ByteArray): String` — hex del hash (campo offset 168)

## Módulo MESH
### BleTransport.kt
- Modo ADVERTISER: emite paquete Faro en el ManufacturerData del BLE advertisement
  - Company ID: 0xFA20 (Faro)
  - Payload: primeros 26 bytes del paquete (versión, tipo, timestamp, nombre)
  - Intervalo: 1000ms activo / 15000ms modo baliza SOS
- Modo SCANNER: escanea advertisements con company ID 0xFA20
- En Android < 26 usa BluetoothLeScanner con SCAN_MODE_LOW_POWER en background
- Graceful degradation: si dispositivo sin BLE, usa SOLO WiFi-Direct

### WifiDirectTransport.kt
- Usa WifiP2pManager para peer discovery
- Cuando encuentra peers con Faro: abre socket TCP en puerto 40404
- Transfiere paquetes completos (200 bytes) con framing: [4 bytes length][200 bytes]
- Maneja concurrencia: múltiples peers simultáneos con coroutines

### MeshManager.kt (coordinador)
- Mantiene `recentPackets: LRUCache<String, Long>(maxSize=500)` para dedup
- TTL: decrementa al retransmitir; descarta si TTL == 0
- Prioriza paquetes ATRAPADO (TTL reset a max al recibirlos)
- Expone Flow: `incomingPackets: Flow<FaroPacket>`

### PacketRouter.kt
- Recibe de BleTransport y WifiDirectTransport
- Verifica firma Ed25519 ANTES de cualquier retransmisión
- Si verificación falla: descarta silenciosamente (no retransmite, no guarda)
- Si pasa: guarda en DB + retransmite por ambos transportes

## Módulo DB/BRIDGE
### FaroDatabase.kt
- Room database, 1 tabla: `person_records`
- Retención: 72 horas (ventana crítica de rescate)
- Índices: (name, zone, type, timestamp)

### PersonRecord.kt (@Entity)
```kotlin
@Entity(tableName = "person_records")
data class PersonRecord(
    @PrimaryKey val hash: String,       // hex del hash del paquete
    val type: String,
    val name: String,
    val zone: String,
    val note: String,
    val timestamp: Long,
    val publicKey: String,              // hex
    val hopCount: Int,                  // cuántos saltos hasta llegar
    val synced: Boolean = false         // si ya se subió al puente
)
```

### BridgeDetector.kt
- Chequea conectividad cada 60 segundos con ConnectivityManager
- Si detecta red (WiFi o celular): notifica a SyncUploader
- NO hace llamadas de red directamente (respeta separación de módulos)

### SyncUploader.kt
- Sube registros `synced=false` a `https://maritimexus.com/faro/api/batch`
- Payload: JSON array de PersonRecord
- Timeout: 10 segundos. Retry: máximo 3 intentos con backoff exponencial
- Después de éxito: marca registros como `synced=true`
- Si falla: no crashea, continúa en el siguiente ciclo

## Módulo UI
### MainActivity.kt
- Single Activity con BottomNavigationView (5 tabs)
- Tabs: Inicio | Buscar | [SOS botón central] | Reportar | Refugios
- El botón SOS es prominente, rojo, siempre visible

### HomeFragment.kt
- Baliza animada (Canvas custom view con 3 anillos pulsantes)
- Estado actual del usuario (A SALVO / HERIDO / ATRAPADO / BUSCANDO)
- Estadísticas: teléfonos en enjambre, personas alcanzadas, atrapados cercanos
- Card de último puente a internet (timestamp)
- Timeline de actividad reciente del enjambre

### SearchFragment.kt
- SearchView con debounce 300ms sobre Room DAO
- Filtros por tipo (chips): Todos / A salvo / Heridos / Atrapados / Búsquedas
- RecyclerView con PersonRecordAdapter
- Card expandible con acciones: "Copiar coords" / "Enviar respuesta"

### ReportFragment.kt
- 4 chips de tipo de estado (A SALVO / HERIDO / ATRAPADO / BUSCO A...)
- Campo nombre (pre-llenado con el nombre del usuario)
- Campo zona (pre-llenado con lastKnownZone del LocationHelper)
- Campo nota (opcional, max 20 bytes)
- Botón emitir → crea y emite FaroPacket → pantalla de confirmación

### SosFragment.kt
- Baliza SOS (Canvas, anillos rojos)
- Badge "BATERÍA X%" con barra de progreso
- Explica: emite cada 90 seg, 200 bytes, firma Ed25519
- Lista de qué incluye la baliza (zona, nombre, estado, firma)
- En segundo plano: inicia BatteryOptimizedService

### MeshFragment.kt
- Canvas personalizado que dibuja los nodos y aristas del enjambre
- Nodos: Yo (amarillo), Peers (teal), Puente (blanco pulsante), Desconectados (gris)
- Animación de paquetes volando entre nodos
- Stats: nodos activos, radio estimado, puentes detectados

### RefugeFragment.kt
- Mapa offline (tile pack cacheado en assets/ para zona Caracas/La Guaira/Yaracuy)
- Puntos: Refugios (verde), Hospitales (rojo), Agua (amarillo), Yo (blanco)
- Lista debajo con distancia estimada y capacidad

## Modo batería crítica (BatteryOptimizedService)
Trigger: batería < 15% O el usuario activa SOS manualmente
- Pausa UI (solo muestra baliza SOS)
- Reduce advertising BLE a cada 15 segundos
- Suspende WiFi-Direct (solo BLE)
- Ciclo: advertise 500ms → dormir 14.5s → repetir
- Consume < 1% batería por hora en este modo

## Permisos declarados (AndroidManifest)
```xml
<uses-permission android:name="android.permission.BLUETOOTH_ADVERTISE"/>
<uses-permission android:name="android.permission.BLUETOOTH_SCAN"/>
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT"/>
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/>   <!-- requerido por BLE scan en API < 31 -->
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE"/>
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE"/>
<uses-permission android:name="android.permission.CHANGE_NETWORK_STATE"/>
<uses-permission android:name="android.permission.INTERNET"/>               <!-- SOLO para SyncUploader cuando hay señal -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>
```

## Dependencias gradle (app/build.gradle.kts)
```kotlin
dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.6")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("com.iwebpp.crypto:tweetnacl-java:1.1.2")  // Ed25519, 50KB
    // CERO Retrofit, CERO OkHttp en el módulo principal
    // SyncUploader usa HttpURLConnection nativo
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
}
```
