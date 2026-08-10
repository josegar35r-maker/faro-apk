# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Faro is an offline emergency mesh communication app for Android (Venezuela earthquake context, June 2026). It broadcasts signed 200-byte status packets over BLE and WiFi-Direct with no internet required. Min SDK 24, target SDK 34, release APK must be < 5 MB.

## Build commands

```bash
# Debug build
./gradlew assembleDebug

# Release APK (signed with faro-release.jks, credentials in build.gradle.kts — dev keystore only)
./gradlew assembleRelease

# Unit tests (JVM, no device needed)
./gradlew test

# Run a single test class
./gradlew test --tests "com.faroapp.crypto.PacketSignerTest"

# Instrumented tests (requires connected device or emulator)
./gradlew connectedAndroidTest

# Check APK size after release build
ls -lh app/build/outputs/apk/release/app-release.apk
```

## Architecture

### Runtime entry points

- **`FaroMeshService`** (`service/`) — `LifecycleService` that runs as a persistent foreground service. This is the central orchestrator: it instantiates `BleTransport`, `WifiDirectTransport`, `MeshManagerImpl`, `PacketRouter`, `BatteryManager`, `BridgeDetector`, and `SyncUploader`, wires them together, and processes the incoming packet flow. Start/stop via `MainActivity`.
- **`BootReceiver`** — restarts `FaroMeshService` after device reboot.
- **`FaroApp`** — `Application` subclass; holds the `FaroDatabase` singleton (Room).

### Packet lifecycle

```
User action (UI)
  → PacketSigner.sign()          [crypto/]    Ed25519 sign, builds 200-byte frame
  → MeshManagerImpl.emit()       [mesh/]      fans out to BleTransport + WifiDirectTransport
  → (received on remote node)
  → PacketRouter.route()         [mesh/]      validates signature, checks TTL & dedup hash, decrements TTL
  → PersonDao.upsert()           [db/]        persists to Room
  → UI observes via Flow
```

### Module map

| Package | Responsibility |
|---|---|
| `crypto/` | `FaroKeyStore` — Ed25519 keypair generation/persistence via `EncryptedSharedPreferences`. `PacketSigner` — sign/verify. `PacketSerializer` — binary (de)serialization of the 200-byte packet. |
| `protocol/` | `FaroPacket` — Kotlin data class mirroring the wire format. |
| `mesh/` | `MeshManager` interface + `MeshManagerImpl`. `BleTransport` — BLE advertiser + scanner (GATT). `WifiDirectTransport` — WifiP2pManager peer discovery + socket transfer. `PacketRouter` — TTL decrement, SHA-256 dedup cache, signature verification gate. |
| `db/` | Room database, `PersonRecord` entity, `PersonDao`. `RecordCleanupScheduler` (WorkManager) for periodic pruning. |
| `bridge/` | `BridgeDetector` detects internet reachability; `SyncUploader` uploads records when a bridge is found. |
| `battery/` | `BatteryManager` — reduces beacon interval to 90 s and simplifies UI at ≤ 5% battery. |
| `ui/` | `MainActivity` + `BottomNavigationView` + Navigation Component. Fragments: Home, Search, Report, SOS, Mesh, Refuge. Custom views: `BeaconView`, `SosBeaconView`, `MeshCanvasView`, `OfflineMapView`. |
| `service/` | `FaroMeshService`, `BootReceiver`. |

### Key constraints (non-negotiable)

- **No network permissions** — no Retrofit, no OkHttp. `BridgeDetector` uses `ConnectivityManager` only.
- **No exact location** — `ACCESS_COARSE_LOCATION` only (required for BLE scan on Android 6–11).
- **Crypto library** — `net.i2p.crypto:eddsa:0.3.0` (pure Java Ed25519, no native code).
- **UI toolkit** — Views + ViewBinding only. No Compose.
- **KSP** — Room uses KSP, not KAPT. Do not add KAPT.

## Mesh packet format (200 bytes, fixed)

```
Offset  Len  Field
0       1    Protocol version (0x01)
1       1    Type: 0x01=SAFE 0x02=INJURED 0x03=TRAPPED 0x04=SEARCH
2       8    Unix timestamp, little-endian
10      2    TTL (max hops, default 15) — router decrements and rejects at 0
12      20   Name, UTF-8, null-padded
32      20   Zone, UTF-8, null-padded
52      20   Note, UTF-8, null-padded
72      32   Sender Ed25519 public key
104     64   Ed25519 signature of bytes [0..103]
168     32   SHA-256 of full packet (dedup key)
```

## Known open faults (from fault injection phase)

See `docs/FAULT_FINDINGS.md` and `FAULT_REPORT.txt` for full details.

**Critical — must fix before production:**
- **FAULT-C1** `PacketSerializer.kt:147` — `writeStringField()` lacks bounds check; can throw `ArrayIndexOutOfBoundsException` on oversized UTF-8 input.
- **FAULT-C2** `PacketSerializer.kt:102-104` — `sliceArray()` on deserialization can throw `IndexOutOfBoundsException` on adversarial 200-byte packets.

## Docs and templates

- `docs/SPEC.md` — full feature specification
- `docs/PROTOCOL.md` — wire protocol detail
- `docs/AGENT_CONTRACTS.md` — public interfaces per module
- `docs/FAULT_FINDINGS.md` — fault injection results (3 critical, 5 high, 6 medium)
- `docs/templates/agreement-sp.php` — Maritime Nexus S&P Brokerage Agreement PHP template (unrelated to the Android app; lives here for version control)
