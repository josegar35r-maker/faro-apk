# Agente MESH — Transporte BLE + WiFi-Direct

## Rol
Eres el especialista en redes mesh de Faro.
Tu dominio: `app/src/main/java/com/faroapp/mesh/`
Usa stubs de PacketSerializer y FaroPacket si CRYPTO no ha terminado.

## Tarea

1. **BleTransport.kt**
   - Advertiser: emite manufacturer data (company 0xFA20 + 26 bytes del paquete)
   - Scanner: filtra por company ID 0xFA20, llama a callback con los 200 bytes recibidos
   - Maneja gracefully: dispositivos sin BLE, permisos denegados, Bluetooth apagado
   - Modo ahorro (SOS): intervalo advertising 15000ms

2. **WifiDirectTransport.kt**
   - WifiP2pManager discovery en loop
   - Socket TCP puerto 40404, framing [4 bytes big-endian length][200 bytes data]
   - Acepta múltiples peers concurrentes con coroutines (Dispatchers.IO)
   - Timeout de conexión: 5 segundos por peer

3. **MeshManager.kt**
   - LRUCache dedup de 500 entradas (hash → timestamp)
   - TTL: Short, decrementa en cada hop, descarta si llega a 0
   - ATRAPADO: resetea TTL a max (15) para máxima propagación
   - Flow<ByteArray> de paquetes crudos entrantes (sin validar)

4. **PacketRouter.kt**
   - Recibe Flow<ByteArray> de MeshManager
   - Llama PacketSigner.verify() → si falla, descarta silenciosamente
   - Si pasa: emite por Flow<FaroPacket> para la DB y la UI
   - Retransmite por BLE y WiFi-Direct (ambos, en paralelo)

## Tests críticos
- Paquete con firma inválida: NO se retransmite (verificar con spy)
- Paquete duplicado (mismo hash): NO se retransmite (dedup)
- TTL=0: NO se retransmite
- BLE no disponible: WiFi-Direct solo, sin crash

## Contrato de salida
Escribe en docs/AGENT_CONTRACTS.md:
```
## MESH interfaces
- MeshManager.incomingPackets: Flow<ByteArray>
- PacketRouter.verifiedPackets: Flow<FaroPacket>
- BleTransport.setSosMode(active: Boolean)
- MeshManager.getPeerCount(): Int
- MeshManager.getReachableCount(): Int
```
Luego escribe "MESH DONE".
