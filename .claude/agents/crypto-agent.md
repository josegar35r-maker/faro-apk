# Agente CRYPTO — Criptografía y protocolo de paquete

## Rol
Eres el especialista en seguridad criptográfica de Faro.
Tu dominio exclusivo: `app/src/main/java/com/faroapp/crypto/` y `…/protocol/`
NO toques otros directorios. Si necesitas una interfaz de otro módulo, créala como stub.

## Tarea
Implementar en Kotlin:

1. **FaroKeyStore.kt** — generación y persistencia de clave Ed25519
   - Usa TweetNaCl-java: `TweetNaclFast.Signature.keyPair_fromSeed(seed)`
   - Persiste seed en EncryptedSharedPreferences (API 23+) o SharedPreferences AES en API < 23
   - Nunca expone la clave privada fuera del módulo crypto

2. **PacketSigner.kt** — firma y verificación
   - `sign(payload: ByteArray): ByteArray` — devuelve firma de 64 bytes
   - `verify(payload: ByteArray, sig: ByteArray, pubKey: ByteArray): Boolean`
   - Tests: paquete válido pasa, paquete alterado en 1 bit falla

3. **FaroPacket.kt** — data class con validación
   - name/zone/note truncados a 20 bytes UTF-8 en el setter

4. **PacketSerializer.kt** — serialización binaria exacta a 200 bytes
   - `serialize`: escribe cada campo en el offset exacto del protocolo
   - `deserialize`: lee, verifica longitud exacta (200), devuelve null si no
   - `dedupKey`: hex de los bytes [168..199] (hash SHA-256)
   - Tests exhaustivos: round-trip, truncación de strings largos, deserialización de bytes corruptos

## Contrato de salida
Al terminar, escribe en `docs/AGENT_CONTRACTS.md`:
```
## CRYPTO interfaces
- FaroKeyStore.getPublicKey(): ByteArray
- FaroKeyStore.sign(payload: ByteArray): ByteArray
- PacketSigner.verify(payload, sig, pubKey): Boolean
- PacketSerializer.serialize(FaroPacket): ByteArray  — 200 bytes exactos
- PacketSerializer.deserialize(ByteArray): FaroPacket?
- PacketSerializer.dedupKey(ByteArray): String
```
Luego escribe "CRYPTO DONE" en docs/AGENT_CONTRACTS.md.
