# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

---

# FARO — APK Android · Especificación de construcción con agentes

## Misión
Construir el APK de Faro: app de comunicación mesh offline para emergencias, diseñada
para el contexto Venezuela (terremotos junio 2026). Sin internet, sin servidor,
anti-censura. Android nativo Kotlin. Menos de 5 MB. Min SDK 24 (Android 7.0).

## Comandos de build y test

```bash
# Build debug
./gradlew assembleDebug

# Build release (firmado, minificado — mide el tamaño aquí)
./gradlew assembleRelease

# Tests unitarios (no necesita dispositivo)
./gradlew test

# Tests de un solo módulo/clase
./gradlew test --tests "com.faroapp.crypto.PacketSerializerTest"

# Tests de integración (requiere emulador/dispositivo API 24+)
./gradlew connectedAndroidTest

# Ambos
./gradlew test connectedAndroidTest

# Limpiar caché de build
./gradlew clean
```

El APK release se genera en `app/build/outputs/apk/release/app-release.apk`.
El keystore está en `faro-release.jks` (alias `faro`, password `faro2026`).

## Stack técnico (no negociable)
- Lenguaje: Kotlin 1.9+ · Build: Gradle KTS · Java 17
- Min SDK: 24 · Target SDK: 34
- Mesh transport: BLE (BluetoothLeAdvertiser + Scanner) + WiFi-Direct (WifiP2pManager)
- Criptografía: `net.i2p.crypto:eddsa:0.3.0` (Ed25519 — sin dependencias nativas)
- DB local: Room 2.6 + SQLite con KSP
- UI: Views + ViewBinding (sin Compose — compatibilidad máxima)
- Tamaño APK objetivo: < 5 MB release (ProGuard + R8 habilitados)
- Cero dependencias de red (SyncUploader usa `HttpURLConnection` nativo)

> **Nota:** El spec original menciona `tweetnacl-java:1.1.2` pero el `build.gradle.kts`
> real usa `net.i2p.crypto:eddsa:0.3.0`. El código en `crypto/` usa la API de eddsa.

## Arquitectura en tiempo de ejecución

El punto de entrada principal es `FaroMeshService` (foreground service), que coordina todos los módulos:

```
FaroMeshService
├── BleTransport          ← BLE advertiser + scanner (puerto Faro: company ID 0xFA20)
├── WifiDirectTransport   ← WiFi-Direct peer discovery + TCP port 40404
├── MeshManagerImpl       ← LRU cache dedup (500 entries) + TTL management
├── PacketRouter          ← Ed25519 verify → deserialize → emit verifiedPackets Flow
├── BridgeDetector        ← ConnectivityManager + WorkManager fallback (StateFlow<Boolean>)
├── SyncUploader          ← POST a maritimexus.com/faro/api/batch cuando hay internet
└── BatteryManager        ← BroadcastReceiver para ACTION_BATTERY_CHANGED
```

**Ciclo de vida del servicio:**
- `MainActivity.onCreate()` → `startForegroundService(FaroMeshService)`
- `BootReceiver` → `startForegroundService()` al reiniciar el dispositivo
- Graceful shutdown cuando la app se cierra

**Flujo de paquete entrante:**
```
BLE/WiFi-Direct → MeshManagerImpl.incomingPackets (Flow, dedup+TTL)
  → PacketRouter (verify Ed25519 → deserialize)
  → verifiedPackets Flow
  → FaroMeshService: insert en PersonDao (synced=false) + retransmit
```

**Flujo de paquete saliente (ReportFragment):**
```
Usuario ingresa datos → FaroPacket → PacketSerializer.serialize() (200 bytes)
  → FaroKeyStore.sign() (Ed25519, bytes 0-103)
  → SHA-256 hash (bytes 0-103) → MeshManager.emit(ByteArray)
```

## Protocolo de paquete mesh (200 bytes exactos, binario)
```
Offset  Bytes  Campo
0       1      versión (0x01)
1       1      tipo: 0x01=A_SALVO 0x02=HERIDO 0x03=ATRAPADO 0x04=BUSQUEDA
2       8      timestamp Unix (little-endian)
10      2      TTL inicial (short big-endian, default 15)
12      20     nombre UTF-8 (null-padded)
32      20     zona UTF-8 (null-padded)
52      20     nota UTF-8 (null-padded)
72      32     public key Ed25519 del emisor
104     64     firma Ed25519 del payload [0..103]
168     32     hash SHA-256 del paquete completo (para dedup)
```
Los nodos retransmiten si paquete válido y TTL > 0 (TTL--). Paquetes ATRAPADO resetean TTL a 15.

## Estructura de módulos (dueños por agente)
```
faro-apk/
├── app/src/main/java/com/faroapp/
│   ├── crypto/               ← AGENTE CRYPTO
│   │   ├── FaroKeyStore.kt   (Ed25519 keypair, EncryptedSharedPreferences)
│   │   ├── PacketSigner.kt   (verify/sign)
│   │   └── PacketSerializer.kt (200-byte binary format)
│   ├── protocol/
│   │   └── FaroPacket.kt     (data class con PacketType enum)
│   ├── mesh/                 ← AGENTE MESH
│   │   ├── BleTransport.kt
│   │   ├── WifiDirectTransport.kt
│   │   ├── MeshManager.kt    (interface)
│   │   ├── MeshManagerImpl.kt (LRU dedup + TTL)
│   │   └── PacketRouter.kt
│   ├── db/                   ← AGENTE DB/BRIDGE
│   │   ├── FaroDatabase.kt   (singleton Room, fallbackToDestructiveMigration)
│   │   ├── PersonRecord.kt   (@Entity, PK=hash, retención 72h)
│   │   ├── PersonDao.kt      (suspend + Flow queries)
│   │   └── RecordCleanupScheduler.kt (WorkManager)
│   ├── bridge/               ← AGENTE DB/BRIDGE
│   │   ├── BridgeDetector.kt (StateFlow<Boolean>)
│   │   └── SyncUploader.kt   (HttpURLConnection, backoff exponencial)
│   ├── battery/
│   │   └── BatteryManager.kt (umbral <15% activa SOS, >30% desactiva)
│   ├── service/
│   │   ├── FaroMeshService.kt (coordinador, foreground service)
│   │   └── BootReceiver.kt
│   └── ui/                   ← AGENTE UI
│       ├── MainActivity.kt   (Single Activity, BottomNavigationView 5 tabs)
│       ├── OnboardingActivity.kt
│       ├── HomeFragment.kt, SearchFragment.kt, ReportFragment.kt
│       ├── SosFragment.kt, MeshFragment.kt, RefugeFragment.kt
│       └── (BeaconView, SosBeaconView, MeshCanvasView, OfflineMapView — custom views)
├── app/src/test/java/com/faroapp/
│   ├── crypto/, db/, bridge/, mesh/, battery/ — unit tests (JUnit 4 + Mockito-Kotlin)
│   └── fault/ — F1-F8 fault injection tests
├── app/src/androidTest/java/com/faroapp/
│   └── MeshPacketFlowTest, PacketRouterDbTest, BridgeDetectorSyncTest
└── docs/
    ├── SPEC.md, PROTOCOL.md
    └── AGENT_CONTRACTS.md    ← log de progreso y contratos de interfaces
```

## Reglas de orquestación para sub-agentes

### Dispatch PARALELO (sin dependencias entre sí):
- AGENTE CRYPTO — criptografía y protocolo de paquete
- AGENTE MESH — transporte BLE + WiFi-Direct
- AGENTE UI — pantallas y navegación (puede usar mocks de los módulos)
- AGENTE DB/BRIDGE — base de datos + detector de puente a internet

### Dispatch SECUENCIAL posterior:
1. Esperar que CRYPTO, MESH, UI, DB/BRIDGE terminen sus módulos
2. AGENTE INTEGRACIÓN — conecta los módulos, verifica interfaces
3. AGENTE TEST — tests unitarios + integración
4. AGENTE FAULT — inyección de fallos, adversarial, batería crítica
5. Revisión final: build release APK y mide tamaño

### Contrato de salida de cada agente
Cada agente DEBE entregar:
- Código compilable (`./gradlew assembleRelease` sin errores)
- Unit tests para su módulo (JUnit 4, ≥ 80% cobertura)
- Sección en `docs/AGENT_CONTRACTS.md` con sus interfaces públicas
- Reporte de tamaño de su contribución al APK

## Sub-Agent Routing Rules

**Parallel dispatch** (todos los criterios cumplidos):
- Módulos en directorios distintos (sin overlap de archivos)
- No comparten estado en tiempo de compilación
- Pueden usar interfaces stub mientras el otro módulo termina

**Sequential dispatch** (cualquier criterio activa):
- Agente necesita el output compilado de otro
- Modifican el mismo archivo (AndroidManifest, build.gradle.kts)
- INTEGRACIÓN siempre es secuencial después de los 4 módulos

## Criterios de aceptación global
- [ ] `./gradlew assembleRelease` sin errores ni warnings críticos
- [ ] APK release < 5 MB
- [ ] La app arranca en Android 7.0 (emulador API 24)
- [ ] BLE advertising emite sin crash en dispositivos sin BLE (graceful degradation)
- [ ] WiFi-Direct peer discovery funciona entre 2 emuladores
- [ ] Un paquete firmado con Ed25519 inválido es RECHAZADO por PacketRouter
- [ ] Con batería simulada al 5%, la baliza SOS emite cada 90 seg y la UI se reduce
- [ ] Sin permisos de internet: la app NO hace requests de red (verificado con network-security-config)
- [ ] AGENTE FAULT no encuentra fallos críticos de seguridad

## Instrucciones para comenzar
Leer este CLAUDE.md. Luego leer `docs/SPEC.md`.
Después lanzar los 4 agentes en paralelo:
  `.claude/agents/crypto-agent.md`
  `.claude/agents/mesh-agent.md`
  `.claude/agents/ui-agent.md`
  `.claude/agents/db-bridge-agent.md`
Cuando los 4 reporten DONE en `docs/AGENT_CONTRACTS.md`, lanzar en secuencia:
  `.claude/agents/integration-agent.md`
  `.claude/agents/test-agent.md`
  `.claude/agents/fault-agent.md`
