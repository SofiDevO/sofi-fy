# AGENTS.md

## Fuente de verdad (OBLIGATORIO)

Antes de leer código, planear o tocar cualquier archivo de este proyecto, **lee siempre** la documentación del proyecto en:

```
/home/sofidev/obsidian-sofi/04_PROJECTS/music-streaming-app/
```

Esa carpeta es la **fuente de verdad** del proyecto (enfoque "documentación primero"). No está indexada como parte del repo; se accede con herramientas de archivos.

### Orden de lectura recomendado

1. `00_INDEX.md` — mapa de navegación (arquitectura, features, datos, endpoints, pendientes).
2. `AGENTS.md` — reglas y convenciones de desarrollo.
3. `AI_CONTEXT.md` — estado actual, historial de versiones y decisiones.
4. El documento relevante a la tarea:
   - `01_CASES_OF_USE.md` · `02_ARCHITECTURE.md` · `03_TECH_STACK.md`
   - `04_ROADMAP.md` · `05_PROVIDER_APIS.md` · `07_SCHEMAS_AND_MODELS.md`
   - `08_DEVELOPMENT_SETUP.md` · `10_PROJECT_STRUCTURE.md`
   - `15_QA_FISICA.md` · `17_REFACTOR_BACKLOG.md` · `18_RESEARCH_PROVIDER_ENDPOINTS.md`
   - `19_DOWNLOADS_OFFLINE_SPEC.md` · `21_OFFLINE_MODE_REFINEMENTS.md`

### Navegación de documentación (sin dependencia del CLI de Obsidian)

- Todos los documentos tienen enlaces Markdown relativos (`[nota](./nota.md)`) y wikilinks
  `[[nota]]` para Obsidian; leerlos con herramientas de archivos funciona siempre.
- Atajo desde el repo: `./scripts/docs_nav.sh <comando>` (`index`, `open <nota>`, `read <nota>`,
  `backlinks <nota>`, `search "<texto>"`, `pending`, `check`). Detecta Obsidian abierto
  (`pgrep -x obsidian`) y su CLI para abrir/consultar; si no está abierto, lee/busca en los
  `.md` sin depender de él.
- Con Obsidian abierto (vault `obsidian-sofi`), usar `path=04_PROJECTS/music-streaming-app/<nota>.md`
  en el CLI (`obsidian open path=...`, `obsidian backlinks path=...`) para evitar ambigüedad
  con otros `00_INDEX.md` del vault.

### Reglas

- Contrasta lo que dice la documentación con el código real del repo antes de implementar.
- Si la documentación y el código no coinciden, dilo explícitamente y decide con el usuario cuál manda; no asumas en silencio.
- Mantén la documentación sincronizada cuando completes cambios (al menos `AI_CONTEXT.md`).
- Entrega final de cada tarea en formato Conventional Commits, como pide `AGENTS.md` de la documentación.

## Entorno de build

- JDK 17, `ANDROID_HOME=~/Android/Sdk` (ver `scripts/setup_android_env.sh`).
- `./gradlew assembleDebug` · `./gradlew lintDebug` (no hay tests: `./gradlew test` no ejecuta nada)
- Release: `./gradlew clean assembleRelease --no-configuration-cache` y verificar con `apksigner verify --print-certs`.
- Documentación: validar enlaces con `./scripts/docs_nav.sh check` y actualizar `AI_CONTEXT.md` al cerrar.
