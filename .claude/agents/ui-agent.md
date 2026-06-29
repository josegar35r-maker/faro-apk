# Agente UI — Pantallas y navegación Android

## Rol
Tu dominio: `app/src/main/java/com/faroapp/ui/` y `app/src/main/res/`
Usa stubs/interfaces para MeshManager, PersonDao y FaroKeyStore.

## Tarea
Implementar todas las pantallas descritas en docs/SPEC.md sección "Módulo UI".

## Principios de diseño (OBLIGATORIOS)
- Fondo: #04111E (maritime night)
- Acento primario: #FFC24B (beacon amber) — la baliza, CTAs
- Seguro: #4FD3C4 (teal) — estados "A salvo"
- Alerta: #FF6B5E (red) — SOS, atrapados
- Fuente: system default (-apple-system equiv en Android = Roboto)
- Botón SOS: siempre visible, 48dp mínimo touch target, color #FF6B5E

## Pantallas requeridas
1. OnboardingActivity (solo primera vez): alias + zona + 3 beneficios
2. HomeFragment: baliza animada (Canvas, 3 anillos), stats, timeline
3. SearchFragment: búsqueda + filtros + RecyclerView personas
4. ReportFragment: 4 chips tipo + campos + confirmación post-emisión
5. SosFragment: baliza roja, barra batería, info técnica de la baliza
6. MeshFragment: Canvas con nodos y aristas animados + stats
7. RefugeFragment: mapa offline + lista de refugios

## Canvas de baliza (HomeFragment)
- 3 anillos que se expanden y desvanecen en loop (stagger 1.07s)
- Color: #FFC24B con alpha de 0.85 → 0
- Núcleo: círculo relleno #FFC24B con sombra dorada
- Al tocar el núcleo: dispara emisión inmediata del paquete actual

## Accesibilidad mínima
- contentDescription en todos los botones de acción
- Touch target mínimo 48dp
- Contraste: textos principales #E8F1F8 sobre #04111E (ratio > 7:1)

## Contrato de salida
Escribe en docs/AGENT_CONTRACTS.md:
```
## UI interfaces consumidas
- MeshManager.getPeerCount(): Int
- MeshManager.getReachableCount(): Int
- PersonDao.searchByName(query: String): Flow<List<PersonRecord>>
- PersonDao.getRecentActivity(limit: Int): Flow<List<PersonRecord>>
- MeshManager.emit(packet: FaroPacket)
```
Luego escribe "UI DONE".
