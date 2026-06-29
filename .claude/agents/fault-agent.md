# Agente FAULT — Inyección de fallos y pruebas adversariales

## Prerequisito
TEST DONE en docs/AGENT_CONTRACTS.md.

## Tarea — Encontrar fallos antes del usuario

### Escenarios de fallo a probar

#### F1 — Batería crítica
- Simular batería al 1%
- Verificar: la app NO crashea, la baliza SOS sigue emitiendo
- Verificar: UI se reduce a solo el botón SOS (no consume CPU innecesario)

#### F2 — Paquetes maliciosos en la red
- Inyectar ByteArray de 200 bytes con firma Ed25519 inválida
  → ESPERADO: descartado silenciosamente, sin crash, sin retransmisión
- Inyectar ByteArray de 200 bytes con hash incorrecto (campo offset 168)
  → ESPERADO: descartado (hash no coincide con dedupKey calculado)
- Inyectar 1000 paquetes únicos por segundo (flood attack)
  → ESPERADO: LRUCache limita memoria, app no se ralentiza, sin OOM
- Inyectar paquete con nombre de 200 bytes UTF-8
  → ESPERADO: truncado a 20 bytes, no ArrayIndexOutOfBounds

#### F3 — Permisos denegados
- BLE permission denied: app inicia, muestra mensaje, usa WiFi-Direct solo
- WiFi-Direct denied: app inicia, muestra mensaje, usa BLE solo
- Ambos denegados: app inicia en modo "sin mesh" (solo reportar y buscar en DB local)
- Location permission denied (requerido por BLE scan): graceful, no crash

#### F4 — Dispositivo sin hardware
- Dispositivo sin BLE (feature bluetooth_le ausente): solo WiFi-Direct
- Dispositivo sin WiFi-Direct: solo BLE
- Dispositivo sin ambos: modo degradado sin mesh, solo DB local

#### F5 — Memoria baja
- Forzar onLowMemory(): MeshManager libera LRUCache parcialmente
- Forzar kill del proceso: app reinicia, DB intacta, clave Ed25519 intacta

#### F6 — Sync uploader adversarial
- Servidor devuelve HTTP 500: sin crash, retry con backoff
- Servidor tarda 30s (timeout > 10s): cancela la request, no bloquea UI
- Body de respuesta malformado (no JSON): sin crash
- Red desaparece a mitad de upload: retry silencioso en próximo ciclo

#### F7 — Concurrencia
- 10 paquetes llegando simultáneamente por BLE y WiFi-Direct
  → ESPERADO: todos procesados correctamente, sin race condition en DB
- Dos coroutines intentando escribir el mismo hash en Room simultáneamente
  → ESPERADO: OnConflictStrategy.IGNORE evita duplicado, sin crash

#### F8 — APK en dispositivos vintage
- Probar en Android 7.0 (API 24) emulado: funciona
- Probar en Android 8.0 (API 26) emulado: funciona  
- Probar en dispositivo con RAM 1GB: sin OOM en uso normal

## Reporte de fallo
Por cada fallo encontrado:
```
[FAULT-ID] Descripción del fallo
  Severidad: CRÍTICO / ALTO / MEDIO / BAJO
  Reproducción: pasos exactos
  Fix implementado: sí/no + descripción
  Test regresión añadido: sí/no
```

## Criterio de cierre
- Cero fallos CRÍTICOS o ALTOS sin fix
- Todos los fallos MEDIO tienen issue documentado
- Todos los F1-F8 probados y documentados

Escribe "FAULT DONE" y el resumen en docs/AGENT_CONTRACTS.md.
Escribe "FARO APK READY FOR RELEASE" si cero críticos y cero altos.
