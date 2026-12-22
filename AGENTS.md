# AGENTS.md

## Fuente de verdad (OBLIGATORIO)

Antes de leer código, planear o tocar cualquier archivo de este proyecto, **lee siempre** la documentación del proyecto en:

```
/home/sofidev/obsidian-sofi/04_PROJECTS/music-streaming-app/
```

Esa carpeta es la **fuente de verdad** del proyecto (enfoque "documentación primero"). No está indexada como parte del repo; se accede con herramientas de archivos.

### Orden de lectura recomendado

1. `AGENTS.md` — reglas y convenciones de desarrollo.
2. `AI_CONTEXT.md` — estado actual, historial de versiones y decisiones.
3. El documento relevante a la tarea:
   - `01_CASES_OF_USE.md` · `02_ARCHITECTURE.md` · `03_TECH_STACK.md`
   - `04_ROADMAP.md` · `07_SCHEMAS_AND_MODELS.md` · `08_DEVELOPMENT_SETUP.md`
   - `10_PROJECT_STRUCTURE.md` · `17_REFACTOR_BACKLOG.md` · `21_OFFLINE_MODE_REFINEMENTS.md`

### Reglas

- Contrasta lo que dice la documentación con el código real del repo antes de implementar.
- Si la documentación y el código no coinciden, dilo explícitamente y decide con el usuario cuál manda; no asumas en silencio.
- Mantén la documentación sincronizada cuando completes cambios (al menos `AI_CONTEXT.md`).
- Entrega final de cada tarea en formato Conventional Commits, como pide `AGENTS.md` de la documentación.

## Entorno de build

- JDK 17, `ANDROID_HOME=~/Android/Sdk` (ver `scripts/setup_android_env.sh`).
- `./gradlew assembleDebug` · `./gradlew lintDebug` · `./gradlew test`
- Release: `./gradlew clean assembleRelease --no-configuration-cache` y verificar con `apksigner verify --print-certs`.
