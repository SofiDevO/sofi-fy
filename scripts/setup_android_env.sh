#!/usr/bin/env bash
# =============================================================================
# setup_android_env.sh
#
# Prepara el entorno para compilar sofi-fy (Android) en Debian/Ubuntu x86_64
# SIN sudo: todo se instala dentro de $HOME.
#
#   - JDK 17 (Temurin)        -> ~/.local/opt/jdk-17
#   - Android cmdline-tools   -> ~/Android/Sdk (o $ANDROID_SDK_ROOT)
#   - platform-tools, platforms;android-35, build-tools;35.0.0
#   - local.properties del proyecto (sdk.dir)
#   - variables de entorno en ~/.bashrc y ~/.zshrc (bloque idempotente)
#
# Requisitos previos: curl (o wget), unzip, tar y ~5 GB libres.
#
# Uso:
#   ./scripts/setup_android_env.sh                 # instala todo (sin emulador)
#   ./scripts/setup_android_env.sh --check         # solo verifica, no cambia nada
#   ./scripts/setup_android_env.sh --with-emulator # añade emulador + imagen API 35
#   ./scripts/setup_android_env.sh --apt-jdk       # JDK por apt (pide sudo)
#   ./scripts/setup_android_env.sh --project DIR   # otro proyecto Android
#
# Tras ejecutarlo: source ~/.zshrc  (o ~/.bashrc)  y  ./gradlew assembleDebug
# =============================================================================
set -euo pipefail

# --- Versiones / rutas -------------------------------------------------------
JDK_MAJOR="17"
JDK_ROOT="$HOME/.local/opt/jdk-17"
SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"
CMDLINE_TOOLS_URL="${CMDLINE_TOOLS_URL:-https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip}"
# Componentes que exige el proyecto (compileSdk/targetSdk 35, build-tools 35.0.0).
SDK_PACKAGES=("platform-tools" "platforms;android-35" "build-tools;35.0.0")

# --- Opciones ---------------------------------------------------------------
PROJECT_DIR="$(pwd)"
CHECK_ONLY=0
WITH_EMULATOR=0
APT_JDK=0
ENV_MARK="# >>> sofi-fy android env >>>"
ENV_END="# <<< sofi-fy android env <<<"

# Directorio temporal con limpieza garantizada al salir (aunque falle a medias).
TMP_DIR=""
cleanup() { [ -n "$TMP_DIR" ] && rm -rf "$TMP_DIR"; }
trap cleanup EXIT

# --- Salida -----------------------------------------------------------------
log()  { printf '\033[1;34m==>\033[0m %s\n' "$*"; }
ok()   { printf '\033[1;32m  ok\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m  !!\033[0m %s\n' "$*" >&2; }
die()  { printf '\033[1;31m  xx\033[0m %s\n' "$*" >&2; exit 1; }
have() { command -v "$1" >/dev/null 2>&1; }

usage() { sed -n '2,33p' "$0" | sed 's/^# \{0,1\}//'; }

# --- Argumentos -------------------------------------------------------------
while [ "$#" -gt 0 ]; do
  case "$1" in
    --check)         CHECK_ONLY=1 ;;
    --with-emulator) WITH_EMULATOR=1 ;;
    --apt-jdk)       APT_JDK=1 ;;
    --project)       shift; [ "$#" -gt 0 ] || die "--project necesita un directorio"; PROJECT_DIR="$1" ;;
    -h|--help)       usage; exit 0 ;;
    *)               die "Opción desconocida: $1 (usa --help)" ;;
  esac
  shift
done

PROJECT_DIR="$(cd "$PROJECT_DIR" 2>/dev/null && pwd)" || die "El proyecto no existe: $PROJECT_DIR"
[ "$WITH_EMULATOR" -eq 1 ] && SDK_PACKAGES+=("emulator" "system-images;android-35;google_apis;x86_64")

# Arquitectura para Temurin (x64 / aarch64).
case "$(uname -m)" in
  x86_64|amd64)  JDK_ARCH="x64" ;;
  aarch64|arm64) JDK_ARCH="aarch64" ;;
  *) die "Arquitectura no soportada: $(uname -m)" ;;
esac

# --- Herramientas base ------------------------------------------------------
require_base_tools() {
  local missing=()
  for t in unzip tar; do have "$t" || missing+=("$t"); done
  have curl || have wget || missing+=("curl/wget")
  if [ "${#missing[@]}" -gt 0 ]; then
    die "Faltan herramientas: ${missing[*]}
    Instálalas con: sudo apt-get install -y unzip tar curl wget"
  fi
}

# --- JDK 17 -----------------------------------------------------------------
JAVA_HOME_FOR_ENV=""
install_jdk() {
  if [ "$APT_JDK" -eq 1 ]; then
    local apt_home="/usr/lib/jvm/java-17-openjdk-amd64"
    if [ -x "$apt_home/bin/java" ]; then
      ok "JDK 17 (apt) ya instalado en $apt_home"
    else
      have sudo || die "Se necesita sudo para --apt-jdk."
      log "Instalando openjdk-17-jdk por apt"
      sudo apt-get update -qq
      sudo apt-get install -y openjdk-17-jdk
      ok "JDK 17 instalado por apt"
    fi
    JAVA_HOME_FOR_ENV="$apt_home"
    return
  fi

  JAVA_HOME_FOR_ENV="$JDK_ROOT/current"
  if [ -x "$JDK_ROOT/current/bin/java" ]; then
    ok "JDK 17 (Temurin) ya instalado en $JAVA_HOME_FOR_ENV"
    return
  fi

  log "Descargando JDK $JDK_MAJOR (Temurin, $JDK_ARCH)"
  mkdir -p "$JDK_ROOT"
  TMP_DIR="$(mktemp -d)"
  local url="https://api.adoptium.net/v3/binary/latest/${JDK_MAJOR}/ga/linux/${JDK_ARCH}/jdk/hotspot/normal/eclipse"
  if have curl; then
    curl -fL --retry 3 --max-time 600 -o "$TMP_DIR/jdk.tar.gz" "$url"
  else
    wget -q --show-progress -O "$TMP_DIR/jdk.tar.gz" "$url"
  fi
  tar -xzf "$TMP_DIR/jdk.tar.gz" -C "$JDK_ROOT"
  local extracted; extracted="$(find "$JDK_ROOT" -maxdepth 1 -type d -name 'jdk-*' | sort -V | tail -n1)"
  [ -n "$extracted" ] || die "No se pudo extraer el JDK."
  ln -sfn "$extracted" "$JDK_ROOT/current"
  ok "JDK instalado: $JAVA_HOME_FOR_ENV ($("$JAVA_HOME_FOR_ENV/bin/java" -version 2>&1 | head -n1))"
}

# --- Android command-line tools ---------------------------------------------
install_cmdline_tools() {
  if [ -x "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" ]; then
    ok "cmdline-tools ya instalado en $SDK_ROOT"
    return
  fi
  log "Descargando Android command-line tools"
  mkdir -p "$SDK_ROOT/cmdline-tools"
  TMP_DIR="$(mktemp -d)"
  if have curl; then
    curl -fL --retry 3 --max-time 600 -o "$TMP_DIR/tools.zip" "$CMDLINE_TOOLS_URL"
  else
    wget -q --show-progress -O "$TMP_DIR/tools.zip" "$CMDLINE_TOOLS_URL"
  fi
  unzip -q "$TMP_DIR/tools.zip" -d "$TMP_DIR"
  rm -rf "$SDK_ROOT/cmdline-tools/latest"
  mv "$TMP_DIR/cmdline-tools" "$SDK_ROOT/cmdline-tools/latest"
  ok "cmdline-tools instalado"
}

# --- Paquetes del SDK -------------------------------------------------------
install_sdk_packages() {
  export JAVA_HOME="$JAVA_HOME_FOR_ENV"
  export PATH="$JAVA_HOME/bin:$SDK_ROOT/cmdline-tools/latest/bin:$PATH"

  log "Aceptando licencias del Android SDK"
  # 'yes' recibe SIGPIPE al cerrarse sdkmanager: con pipefail hay que tolerarlo.
  yes | sdkmanager --licenses >/dev/null 2>&1 || true

  log "Instalando paquetes: ${SDK_PACKAGES[*]}"
  # --install evita el modo interactivo.
  sdkmanager --install "${SDK_PACKAGES[@]}" >/dev/null
  ok "Paquetes del SDK instalados"
}

# --- local.properties -------------------------------------------------------
write_local_properties() {
  if [ ! -f "$PROJECT_DIR/settings.gradle.kts" ] && [ ! -f "$PROJECT_DIR/settings.gradle" ] && [ ! -f "$PROJECT_DIR/gradlew" ]; then
    warn "No parece un proyecto Android ($PROJECT_DIR); omito local.properties"
    return
  fi
  local f="$PROJECT_DIR/local.properties"
  if [ -f "$f" ] && grep -q "^sdk.dir=" "$f"; then
    ok "local.properties ya existe ($(grep '^sdk.dir=' "$f"))"
    return
  fi
  printf 'sdk.dir=%s\n' "$SDK_ROOT" >> "$f"
  ok "local.properties -> sdk.dir=$SDK_ROOT"
}

# --- Variables de entorno en los rc -----------------------------------------
append_env_block() {
  local rc="$1"
  if [ -f "$rc" ] && grep -qF "$ENV_MARK" "$rc"; then
    ok "entorno ya configurado en $rc"
    return
  fi
  {
    printf '\n%s\n' "$ENV_MARK"
    printf 'export JAVA_HOME="%s"\n' "$JAVA_HOME_FOR_ENV"
    printf 'export PATH="$JAVA_HOME/bin:$PATH"\n'
    printf 'export ANDROID_HOME="%s"\n' "$SDK_ROOT"
    printf 'export ANDROID_SDK_ROOT="$ANDROID_HOME"\n'
    printf 'export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"\n'
    printf '%s\n' "$ENV_END"
  } >> "$rc"
  ok "entorno añadido a $rc"
}

write_env() {
  append_env_block "$HOME/.bashrc"
  append_env_block "$HOME/.zshrc"
}

# --- Verificación / informe -------------------------------------------------
report() {
  local fail=0
  log "Verificación"
  if [ -x "$JAVA_HOME_FOR_ENV/bin/java" ] || [ -x "$JDK_ROOT/current/bin/java" ]; then
    local jh="${JAVA_HOME_FOR_ENV:-$JDK_ROOT/current}"
    ok "java -> $("$jh/bin/java" -version 2>&1 | head -n1)"
  else warn "java no encontrado"; fail=1; fi

  if [ -x "$SDK_ROOT/platform-tools/adb" ]; then ok "adb -> $("$SDK_ROOT/platform-tools/adb" version 2>&1 | head -n1)"; else warn "platform-tools no instalado"; fail=1; fi
  [ -d "$SDK_ROOT/platforms/android-35" ] && ok "platform android-35" || { warn "platform android-35 no instalado"; fail=1; }
  [ -d "$SDK_ROOT/build-tools/35.0.0" ] && ok "build-tools 35.0.0" || { warn "build-tools 35.0.0 no instalado"; fail=1; }
  [ -f "$PROJECT_DIR/local.properties" ] && ok "local.properties presente" || warn "local.properties ausente"
  [ -f "$PROJECT_DIR/gradle/wrapper/gradle-wrapper.jar" ] && ok "Gradle wrapper presente" || warn "Gradle wrapper ausente"
  return "$fail"
}

# --- Main -------------------------------------------------------------------
require_base_tools

if [ "$CHECK_ONLY" -eq 1 ]; then
  JAVA_HOME_FOR_ENV="${JAVA_HOME:-$JDK_ROOT/current}"
  report && exit 0 || exit 1
fi

install_jdk
install_cmdline_tools
install_sdk_packages
write_local_properties
write_env

echo
report || warn "Faltan componentes; revisa los mensajes de arriba."
echo
log "Listo. Siguiente paso:"
printf '    source ~/.zshrc   # o ~/.bashrc\n'
printf '    cd %s && ./gradlew assembleDebug\n' "$PROJECT_DIR"
