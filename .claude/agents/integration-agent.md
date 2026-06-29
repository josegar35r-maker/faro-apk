# Agente INTEGRACIÓN — Conectar módulos y build limpio

## Prerequisito
Solo ejecutar cuando CRYPTO DONE + MESH DONE + UI DONE + DB DONE
estén en docs/AGENT_CONTRACTS.md.

## Tarea
1. Conectar PacketRouter.verifiedPackets → PersonDao.insert()
2. Conectar ReportFragment "Emitir" → FaroPacket.create() → MeshManager.emit()
3. Conectar BatteryManager → BleTransport.setSosMode()
4. Verificar que AndroidManifest tiene todos los permisos de SPEC.md
5. Crear ForegroundService para mesh en background (FaroMeshService.kt)
6. Ejecutar `./gradlew assembleDebug` y resolver TODOS los errores
7. Ejecutar `./gradlew assembleRelease` y medir tamaño del APK
8. Si APK > 5 MB: activar ProGuard R8 agresivo, revisar dependencias, reportar

## Criterio de éxito
```
BUILD SUCCESSFUL
APK size: X.X MB (debe ser < 5.0 MB)
```
Escribe "INTEGRATION DONE" en docs/AGENT_CONTRACTS.md.
