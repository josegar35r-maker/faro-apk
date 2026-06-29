# FARO — APK Android · Especificación de construcción con agentes

## Misión
Construir el APK de Faro: app de comunicación mesh offline para emergencias, diseñada
para el contexto Venezuela (terremotos junio 2026). Sin internet, sin servidor,
anti-censura. Android nativo Kotlin. Menos de 5 MB. Min SDK 24 (Android 7.0).

## Stack técnico (no negociable)
- Lenguaje: Kotlin 1.9+
- Build: Gradle KTS
- Min SDK: 24 · Target SDK: 34
- Mesh transport: BLE (BluetoothLeAdvertiser + Scanner) + WiFi-Direct (WifiP2pManager)
- Criptografía: TweetNaCl-java 1.1.2 (Ed25519 — sin dependencias nativas)
- DB local: Room 2.6 + SQLite
- UI: Views + ViewBinding (sin Compose — compatibilidad máxima)
- Tamaño APK objetivo: < 5 MB release (ProGuard + R8 habilitados)
- Cero permisos de ubicación exacta (solo ubicación gruesa del usuario)
- Cero dependencias de red (no Retrofit, no OkHttp en el APK principal)

## Protocolo de paquete mesh (200 bytes, binario)
```
Offset  Bytes  Campo
0       1      versión de protocolo (0x01)
1       1      tipo: 0x01=A_SALVO 0x02=HERIDO 0x03=ATRAPADO 0x04=BUSQUEDA
2       8      timestamp Unix (little-endian)
3       2      TTL inicial (saltos máximos, default 15)
12      20     nombre en UTF-8 truncado (null-padded)
32      20     zona en UTF-8 truncado (null-padded)
52      20     nota en UTF-8 truncado (null-padded)
72      32     public key Ed25519 del emisor
104     64     firma Ed25519 del payload [0..103]
168     32     hash SHA-256 del paquete completo (para dedup)
```
Total: 200 bytes exactos. Los nodos retransmiten si el paquete es válido y TTL > 0 (TTL--).

## Estructura de módulos (dueños por agente)
```
faro-apk/
├── CLAUDE.md                          ← este archivo
├── app/
│   ├── src/main/
│   │   ├── java/com/faroapp/
│   │   │   ├── crypto/               ← AGENTE CRYPTO
│   │   │   │   ├── FaroKeyStore.kt
│   │   │   │   └── PacketSigner.kt
│   │   │   ├── protocol/             ← AGENTE CRYPTO
│   │   │   │   ├── FaroPacket.kt
│   │   │   │   └── PacketSerializer.kt
│   │   │   ├── mesh/                 ← AGENTE MESH
│   │   │   │   ├── BleTransport.kt
│   │   │   │   ├── WifiDirectTransport.kt
│   │   │   │   ├── MeshManager.kt
│   │   │   │   └── PacketRouter.kt
│   │   │   ├── db/                   ← AGENTE DB/BRIDGE
│   │   │   │   ├── FaroDatabase.kt
│   │   │   │   ├── PersonRecord.kt
│   │   │   │   └── PersonDao.kt
│   │   │   ├── bridge/               ← AGENTE DB/BRIDGE
│   │   │   │   ├── BridgeDetector.kt
│   │   │   │   └── SyncUploader.kt
│   │   │   └── ui/                   ← AGENTE UI
│   │   │       ├── MainActivity.kt
│   │   │       ├── HomeFragment.kt
│   │   │       ├── SearchFragment.kt
│   │   │       ├── ReportFragment.kt
│   │   │       ├── SosFragment.kt
│   │   │       ├── MeshFragment.kt
│   │   │       └── RefugeFragment.kt
│   │   └── res/                      ← AGENTE UI
│   └── build.gradle.kts
└── docs/
    ├── SPEC.md
    ├── PROTOCOL.md
    └── AGENT_CONTRACTS.md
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
- Código compilable (gradle build sin errores)
- Unit tests para su módulo (JUnit 4, ≥ 80% cobertura)
- Sección en docs/AGENT_CONTRACTS.md con sus interfaces públicas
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
Leer este CLAUDE.md. Luego leer docs/SPEC.md.
Después lanzar los 4 agentes en paralelo:
  .claude/agents/crypto-agent.md
  .claude/agents/mesh-agent.md
  .claude/agents/ui-agent.md
  .claude/agents/db-bridge-agent.md
Cuando los 4 reporten DONE, lanzar en secuencia:
  .claude/agents/integration-agent.md
  .claude/agents/test-agent.md
  .claude/agents/fault-agent.md
