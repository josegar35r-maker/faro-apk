# Agente TEST — Tests unitarios e integración

## Prerequisito
INTEGRATION DONE en docs/AGENT_CONTRACTS.md.

## Tarea — Suite de tests completa

### Tests unitarios (JUnit 4 + Mockito)
1. **PacketSerializerTest**
   - Round-trip: serialize → deserialize, todos los campos iguales
   - Strings de 25 bytes: truncados a 20 bytes exactos
   - ByteArray de 199 bytes: deserialize devuelve null
   - ByteArray con bytes aleatorios: deserialize devuelve null

2. **PacketSignerTest**
   - Firma + verificación: pasa
   - Firma válida, payload alterado en byte 50: falla
   - Firma de ceros (inválida): falla

3. **PacketRouterTest**
   - Paquete con firma inválida: spy de BleTransport.emit() NUNCA llamado
   - Paquete válido: spy llamado exactamente 1 vez
   - Paquete con TTL=0: descartado, spy no llamado

4. **MeshManagerTest**
   - Mismo hash enviado 3 veces: sólo 1 retransmisión
   - Paquete ATRAPADO: TTL reseteado a 15

5. **PersonDaoTest** (Room in-memory database)
   - Insert + searchByName: encuentra el registro
   - Insert duplicado (mismo hash): solo 1 fila en DB
   - deleteOlderThan: registros viejos eliminados, recientes sobreviven

6. **BatteryOptimizedServiceTest**
   - Con batería al 5%: BleTransport.setSosMode(true) llamado
   - Con batería al 80%: setSosMode(false) llamado

### Tests de integración (AndroidTest)
1. Dos instancias de FaroPacket en el mismo proceso: BLE loopback
2. PacketRouter → PersonDao: paquete verificado guardado en DB
3. BridgeDetector → SyncUploader: con mock network, sync iniciado

## Cobertura mínima
- crypto/: 90%
- protocol/: 95%
- mesh/ (sin BLE real): 75%
- db/: 85%

Ejecuta: `./gradlew test` y `./gradlew connectedAndroidTest`
Reporta resultados en docs/AGENT_CONTRACTS.md.
Escribe "TEST DONE" cuando todos los tests pasen.
