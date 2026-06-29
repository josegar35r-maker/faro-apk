# FARO APK — Cómo iniciar con Claude Code

## Pre-requisitos
- Claude Code instalado: `npm install -g @anthropic-ai/claude-code`
- Android SDK (API 24+) en PATH
- JDK 17+

## Arrancar el build multiagente

```bash
cd faro-apk
claude
```

Una vez en Claude Code, pega este prompt:

```
Lee CLAUDE.md completo. Luego lee docs/SPEC.md.

Cuando termines, lanza EN PARALELO estos 4 agentes:
- .claude/agents/crypto-agent.md
- .claude/agents/mesh-agent.md  
- .claude/agents/ui-agent.md
- .claude/agents/db-bridge-agent.md

Cuando los 4 escriban DONE en docs/AGENT_CONTRACTS.md, lanza en secuencia:
1. .claude/agents/integration-agent.md
2. .claude/agents/test-agent.md
3. .claude/agents/fault-agent.md

Reporta el tamaño final del APK release y "FARO APK READY FOR RELEASE" si pasa todos los criterios.
```

## Monitoreo
- `/agents` — ver estado de cada sub-agente en vivo
- `/tasks` — ver tareas en background
- `docs/AGENT_CONTRACTS.md` — el log de progreso de cada agente
