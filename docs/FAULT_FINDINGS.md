# FAULT Phase Findings

## Critical Faults Found: 3
## High-Severity Faults Found: 5
## Medium-Severity Faults Found: 6

---

## CRITICAL FAULTS

### [FAULT-C1] Missing Bounds Check on Name Field Truncation
- **Scenario**: F2 (Malicious Packets)
- **Severity**: CRÍTICO
- **File**: `app/src/main/java/com/faroapp/crypto/PacketSerializer.kt` line 147
- **Issue**: The `writeStringField()` method doesn't validate buffer bounds when truncating strings. If offset+maxBytes exceeds buffer.length, ArrayIndexOutOfBoundsException will occur.
- **Reproducible**: Call `PacketSerializer.serialize()` with packet name/zone/note containing strings that when UTF-8 encoded exceed buffer capacity, or call with malicious offset.
- **Impact**: App crash, DoS vulnerability via crafted packets
- **Fix**: Add explicit bounds validation before array access
- **Status**: REQUIRES FIX

### [FAULT-C2] Missing Size Validation on Deserialization
- **Scenario**: F2 (Malicious Packets)
- **Severity**: CRÍTICO
- **File**: `app/src/main/java/com/faroapp/crypto/PacketSerializer.kt` line 102-104
- **Issue**: `sliceArray()` can throw IndexOutOfBoundsException if buffer is too small. The check on line 86 only validates size==200 but doesn't prevent exceptions from boundary-crossing slices.
- **Reproducible**: Send 200-byte packet where deserialization attempts to read beyond bounds
- **Impact**: App crash on malicious packet
- **Fix**: Wrap slice operations in try-catch or validate before each slice
- **Status**: REQUIRES FIX

### [FAULT-C3] Missing Null Pointer Check on BLE/WiFi Transport Adapters
- **Scenario**: F4 (Missing Hardware)
- **Severity**: CRÍTICO
- **File**: `app/src/main/java/com/faroapp/mesh/BleTransport.kt` lines 81-101, `WifiDirectTransport.kt` lines 47-49
- **Issue**: `BleTransport` and `WifiDirectTransport` don't check if adapter/manager is null before using them. If device lacks hardware, adapter will be null and calling methods on it causes NullPointerException.
- **Reproducible**: Run on device without BLE/WiFi-Direct, trigger initialize()
- **Impact**: App crash on startup for devices without hardware
- **Fix**: Add explicit null checks and return early if adapter is unavailable
- **Status**: REQUIRES FIX

---

## HIGH-SEVERITY FAULTS

### [FAULT-H1] No Timeout on WifiDirectTransport Socket Operations
- **Scenario**: F6 (Sync Uploader Adversarial)
- **Severity**: ALTO
- **File**: `app/src/main/java/com/faroapp/mesh/WifiDirectTransport.kt` lines 93-129
- **Issue**: `handleClient()` reads from socket without timeout on the initial `readInt()`. If client sends no data, this blocks indefinitely, exhausting thread pool.
- **Reproducible**: Connect to WiFi-Direct server without sending data, server hangs
- **Impact**: Thread pool exhaustion, ANR if many clients connect
- **Fix**: Set socket timeout before reading, use select with timeout
- **Status**: REQUIRES FIX

### [FAULT-H2] SyncUploader Has No Retry Backoff Strategy
- **Scenario**: F6 (Sync Uploader Adversarial)
- **Severity**: ALTO
- **File**: `app/src/main/java/com/faroapp/bridge/SyncUploader.kt` lines 53-75
- **Issue**: `triggerSync()` is called every time BridgeDetector reports internet. If server keeps returning 500, sync is attempted immediately and continuously without exponential backoff.
- **Reproducible**: Server returns HTTP 500, observe rapid retry attempts
- **Impact**: Network congestion, battery drain, server DoS
- **Fix**: Implement exponential backoff with max 60s delay
- **Status**: REQUIRES FIX

### [FAULT-H3] dedupKey() Returns Empty String Instead of Null
- **Scenario**: F2 (Malicious Packets)
- **Severity**: ALTO
- **File**: `app/src/main/java/com/faroapp/crypto/PacketSerializer.kt` line 126-130
- **Issue**: `dedupKey()` returns "" (empty string) when packet is too small. This causes all undersized packets to map to same cache key "", bypassing dedup.
- **Reproducible**: Send packet with size < 200
- **Impact**: Dedup cache collision on undersized packets
- **Fix**: Return null or handle empty key appropriately, or validate earlier
- **Status**: REQUIRES FIX

### [FAULT-H4] MeshManagerImpl.onPacketReceived() Doesn't Validate TTL Before Extract
- **Scenario**: F2 (Malicious Packets)
- **Severity**: ALTO
- **File**: `app/src/main/java/com/faroapp/mesh/MeshManagerImpl.kt` lines 53-55
- **Issue**: Code extracts TTL from bytes 10-11 without validating packet size first (only checks size==200 but not length before access). IndexOutOfBoundsException can occur.
- **Reproducible**: Send packet with size 200 but construct malicious TTL read
- **Impact**: App crash
- **Fix**: Already has size check on line 42, but should be verified comprehensive
- **Status**: ACCEPTABLE (has basic check, but could be more robust)

### [FAULT-H5] BleTransport Doesn't Validate Packet Size in advertisePacket()
- **Scenario**: F2 (Malicious Packets)
- **Severity**: ALTO
- **File**: `app/src/main/java/com/faroapp/mesh/BleTransport.kt` line 142
- **Issue**: `advertisePacket()` checks packet.size < 26 but doesn't prevent sliceArray(0..25) from throwing if packet is null. Allows NPE if called with null.
- **Reproducible**: Call advertisePacket(null)
- **Impact**: App crash
- **Fix**: Add null check and validate packet before slicing
- **Status**: REQUIRES FIX

---

## MEDIUM-SEVERITY FAULTS

### [FAULT-M1] SyncUploader.uploadBatch() Doesn't Close Connection on Error
- **Scenario**: F6 (Sync Uploader Adversarial)
- **Severity**: MEDIO
- **File**: `app/src/main/java/com/faroapp/bridge/SyncUploader.kt` lines 85-113
- **Issue**: If exception occurs after openConnection() but before responseCode check, connection is never disconnected. This leaks connection resources.
- **Reproducible**: IOException during header setup
- **Impact**: Connection leak, eventual resource exhaustion
- **Fix**: Move disconnect() to finally block or use try-with-resources
- **Status**: REQUIRES FIX

### [FAULT-M2] BleTransport.startScanning() Ignores Security Exceptions Silently
- **Scenario**: F3 (Permissions Denied)
- **Severity**: MEDIO
- **File**: `app/src/main/java/com/faroapp/mesh/BleTransport.kt` lines 128-129
- **Issue**: SecurityException caught and logged but user has no way to know BLE scanning failed. UI doesn't show degraded mode.
- **Reproducible**: Run with BLUETOOTH_SCAN denied, observe silent failure
- **Impact**: User thinks mesh is working when it's not, poor UX
- **Fix**: Emit event or StateFlow indicating BLE unavailable
- **Status**: REQUIRES FIX (UX improvement)

### [FAULT-M3] WifiDirectTransport.handleClient() Doesn't Close Stream on Error
- **Scenario**: F6 (Sync Uploader Adversarial)
- **Severity**: MEDIO
- **File**: `app/src/main/java/com/faroapp/mesh/WifiDirectTransport.kt` lines 93-129
- **Issue**: If `input.readFully()` throws exception, `input` stream is never explicitly closed (only socket is).
- **Reproducible**: Malformed packet with invalid length field
- **Impact**: Resource leak (streams)
- **Fix**: Close input stream in finally block
- **Status**: REQUIRES FIX

### [FAULT-M4] PacketSerializer.deserialize() Silently Returns Null on All Exceptions
- **Scenario**: F2 (Malicious Packets)
- **Severity**: MEDIO
- **File**: `app/src/main/java/com/faroapp/crypto/PacketSerializer.kt` lines 118-120
- **Issue**: Any exception during deserialization is swallowed and returns null. Attacker can't distinguish between malformed packet and legitimate failure. Makes debugging harder.
- **Reproducible**: Send packet with malformed timestamp
- **Impact**: Difficult to debug/audit packet handling
- **Fix**: Log exception details before returning null
- **Status**: REQUIRES FIX (logging improvement)

### [FAULT-M5] BatteryManager.stop() Doesn't Check if Receiver is Registered
- **Scenario**: F1 (Critical Battery)
- **Severity**: MEDIO
- **File**: `app/src/main/java/com/faroapp/battery/BatteryManager.kt` lines 72-81
- **Issue**: Calling `unregisterReceiver()` twice throws IllegalArgumentException. If stop() is called multiple times, second call crashes.
- **Reproducible**: Call BatteryManager.stop() twice
- **Impact**: App crash if service lifecycle triggers stop twice
- **Fix**: Wrap unregisterReceiver() in try-catch or add flag to track registration
- **Status**: REQUIRES FIX

### [FAULT-M6] SyncUploader Uses String Concatenation in Error Logs
- **Scenario**: F6 (Sync Uploader Adversarial)
- **Severity**: MEDIO
- **File**: `app/src/main/java/com/faroapp/bridge/SyncUploader.kt` line 71
- **Issue**: PersonRecord class may not have proper toString() method. Error logs "Sync error: ${e.message}, e" which may produce verbose output.
- **Reproducible**: Trigger sync error with large payload
- **Impact**: Log spam, harder to diagnose issues
- **Fix**: Use structured logging or JSONObject for error details
- **Status**: REQUIRES FIX (logging improvement)

---

## Summary by Scenario

| Scenario | Critical | High | Medium | Status |
|----------|----------|------|--------|--------|
| F1 - Battery | 0 | 0 | 1 | 1 fault to fix |
| F2 - Malicious Packets | 2 | 2 | 2 | 6 faults to fix |
| F3 - Permissions | 1 | 0 | 1 | 2 faults to fix |
| F4 - Hardware | 1 | 0 | 0 | 1 fault to fix |
| F5 - Memory | 0 | 0 | 0 | 0 faults |
| F6 - Sync | 0 | 2 | 3 | 5 faults to fix |
| F7 - Concurrency | 0 | 1 | 0 | 1 fault to fix (needs review) |
| F8 - Vintage Android | 0 | 0 | 0 | 0 faults |

---

## Total Fault Count
- **CRÍTICO**: 3 (MUST FIX before release)
- **ALTO**: 5 (MUST FIX before release)
- **MEDIO**: 6 (FIX before release if possible)
- **TOTAL**: 14 faults identified

---

## Next Steps
1. Fix all 3 CRÍTICO faults
2. Fix all 5 ALTO faults
3. Fix 6 MEDIO faults (logging and resource management)
4. Re-run tests to verify fixes
5. Confirm APK size remains < 5.0 MB
