# Checklist de release — sofi-fy

Ejecutar en orden antes de publicar cada versión (regla: liberar cada
3 tareas del backlog, salvo instrucción distinta del usuario).

1. **Backlog** — todos los items del lote marcados
   `IMPLEMENTADO <fecha> (vX.Y.Z)` en Obsidian
   `04_PROJECTS/music-streaming-app/17_REFACTOR_BACKLOG.md`.
2. **Versión** — `versionCode` y `versionName` actualizados en
   `app/build.gradle.kts`.
3. **CHANGELOG.md** — entrada nueva al inicio (fecha + resumen de los
   items del lote).
4. **Build verde** —
   `./gradlew clean assembleDebug lintDebug` sin errores.
5. **Release firmado** — `./gradlew assembleRelease --no-configuration-cache`
   → APK firmado con `keystore/sofi-fy-release.keystore` vía
   `keystore.properties` (ambos locales y gitignored; si faltan, el
   release sale **sin firmar** — nunca se firma en silencio con la clave
   de debug). El `--no-configuration-cache` es obligatorio: la decisión
   `if (keystorePropertiesFile.exists())` queda congelada en la caché de
   configuración de un run anterior y el APK saldría sin firmar.
   Verificar con apksigner (NO keytool/jarsigner: solo ven firma v1 y dan
   falsos negativos):
   `~/Android/Sdk/build-tools/35.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`
   (debe mostrar `CN=sofi-fy`).
6. **Commit + push** — `git pull --rebase origin main` antes del push
   (el repo recibe commits externos).
7. **Asset** — copiar el APK como `sofi-fy-<versión>.apk` (nunca
   `app-debug.apk` ni `app-release.apk`).
8. **Publicar** — release **estable** (sin `--prerelease`):
   `gh release create vX.Y.Z sofi-fy-X.Y.Z.apk --notes-file <notas> --target main`
9. **Verificar** — `gh release view vX.Y.Z` confirma el asset con nombre
   y tamaño correctos.
10. **Docs** — Obsidian `AI_CONTEXT.md`: línea de releases, hash de
    `main` y cola de tareas actualizados.

## Notas

- Repo privado: descargar el APK requiere sesión de GitHub.
- El APK de release (`com.sofi.music`) y el de desarrollo
  (`com.sofi.music.debug`) son aplicaciones distintas: coexisten en el
  dispositivo. Al cambiar de una a otra hay que configurar el servidor
  de nuevo (no comparten datos).
- La clave de release es definitiva: si se pierde, no se pueden publicar
  actualizaciones. Respaldar `keystore/` + `keystore.properties`.
