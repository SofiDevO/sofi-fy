#!/bin/bash
#
# Script de instalación SIN sudo para Music Streaming App
# Usa SDKMAN para JDK, instalaciones locales para herramientas
# Uso: ./scripts/setup_development_no_sudo.sh
#

set -euo pipefail

# Colores
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

log_info() { echo -e "${BLUE}[INFO]${NC} $1"; }
log_success() { echo -e "${GREEN}[SUCCESS]${NC} $1"; }
log_warning() { echo -e "${YELLOW}[WARNING]${NC} $1"; }
log_error() { echo -e "${RED}[ERROR]${NC} $1"; }

echo ""
echo "=========================================="
echo " Setup (Sin Sudo) - Music Streaming App"
echo "=========================================="
echo ""

LOCAL_BIN="$HOME/.local/bin"
mkdir -p "$LOCAL_BIN"

# ============================================
# 1. Instalar JDK 17 via SDKMAN
# ============================================
echo ""
log_info "Instalando JDK 17 via SDKMAN..."

if [ -d "$HOME/.sdkman" ]; then
    log_success "SDKMAN ya instalado"
    source "$HOME/.sdkman/bin/sdkman-init.sh"
else
    log_info "Instalando SDKMAN..."
    curl -s "https://get.sdkman.io" | bash
    source "$HOME/.sdkman/bin/sdkman-init.sh"
fi

# Verificar si JDK 17 ya está instalado
if sdk list java 2>/dev/null | grep -q "17.*installed"; then
    log_success "JDK 17 ya instalado via SDKMAN"
else
    log_info "Instalando JDK 17 (Temurin)..."
    sdk install java 17.0.13-tem 2>/dev/null || sdk install java 17.0.12-tem 2>/dev/null || sdk install java 17.0.11-tem
    sdk use java 17.0.13-tem 2>/dev/null || sdk use java 17.0.12-tem 2>/dev/null || sdk use java 17.0.11-tem
    sdk default java 17.0.13-tem 2>/dev/null || sdk default java 17.0.12-tem 2>/dev/null || sdk default java 17.0.11-tem
fi

export JAVA_HOME=$(sdk home java current)
log_success "JDK 17 instalado: $JAVA_HOME"

# ============================================
# 2. Instalar Herramientas Básicas (verificar)
# ============================================
echo ""
log_info "Verificando herramientas básicas..."

for tool in unzip wget curl git; do
    if command -v "$tool" &> /dev/null; then
        log_success "$tool disponible"
    else
        log_error "$tool no encontrado. Instálalo con: sudo apt install $tool"
    fi
done

# ============================================
# 3. Instalar Android SDK (local)
# ============================================
echo ""
log_info "Instalando Android SDK..."

ANDROID_SDK_DIR="$HOME/Android/Sdk"

if [ -d "$ANDROID_SDK_DIR/cmdline-tools/latest/bin" ]; then
    log_success "Android SDK ya instalado en $ANDROID_SDK_DIR"
else
    mkdir -p "$ANDROID_SDK_DIR"
    
    CMDLINE_TOOLS_URL="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
    CMDLINE_TOOLS_ZIP="/tmp/commandlinetools-linux.zip"
    
    log_info "Descargando Android Command-line Tools..."
    wget -q --show-progress "$CMDLINE_TOOLS_URL" -O "$CMDLINE_TOOLS_ZIP"
    
    log_info "Extrayendo..."
    cd "$ANDROID_SDK_DIR"
    unzip -qo "$CMDLINE_TOOLS_ZIP"
    rm -f "$CMDLINE_TOOLS_ZIP"
    
    mkdir -p cmdline-tools/latest
    mv cmdline-tools/bin cmdline-tools/lib cmdline-tools/latest/ 2>/dev/null || true
    mv cmdline-tools/NOTICE.txt cmdline-tools/source.properties cmdline-tools/latest/ 2>/dev/null || true
    
    log_success "Android Command-line Tools instalados"
fi

# Configurar variables
export ANDROID_HOME="$ANDROID_SDK_DIR"
export ANDROID_SDK_ROOT="$ANDROID_SDK_DIR"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

# ============================================
# 4. Aceptar Licencias e Instalar Componentes
# ============================================
echo ""
log_info "Aceptando licencias de Android SDK..."
yes | sdkmanager --licenses > /dev/null 2>&1 || true
log_success "Licencias aceptadas"

echo ""
log_info "Instalando componentes de Android SDK (esto puede tardar varios minutos)..."

COMPONENTS=(
    "platform-tools"
    "platforms;android-35"
    "build-tools;35.0.0"
    "emulator"
)

for component in "${COMPONENTS[@]}"; do
    log_info "Instalando $component..."
    sdkmanager "$component" 2>&1 | grep -E "^\[|done" || true
done

log_success "Componentes instalados"

# ============================================
# 5. Instalar Kotlin (local)
# ============================================
echo ""
log_info "Instalando Kotlin..."

if [ -d "/opt/kotlinc" ] || [ -d "$HOME/.local/kotlinc" ]; then
    log_success "Kotlin ya instalado"
    export PATH="$HOME/.local/kotlinc/bin:/opt/kotlinc/bin:$PATH"
else
    KOTLIN_VERSION="2.1.0"
    KOTLIN_URL="https://github.com/JetBrains/kotlin/releases/download/v${KOTLIN_VERSION}/kotlin-compiler-${KOTLIN_VERSION}.zip"
    KOTLIN_ZIP="/tmp/kotlin-compiler.zip"
    KOTLIN_DIR="$HOME/.local/kotlinc"
    
    wget -q --show-progress "$KOTLIN_URL" -O "$KOTLIN_ZIP"
    unzip -qo "$KOTLIN_ZIP" -d /tmp/
    mv /tmp/kotlinc "$KOTLIN_DIR"
    rm -f "$KOTLIN_ZIP"
    
    export PATH="$KOTLIN_DIR/bin:$PATH"
    log_success "Kotlin instalado en $KOTLIN_DIR"
fi

# ============================================
# 6. Instalar Gradle (local)
# ============================================
echo ""
log_info "Instalando Gradle..."

if [ -d "/opt/gradle" ] || [ -d "$HOME/.local/gradle" ]; then
    log_success "Gradle ya instalado"
    export PATH="$HOME/.local/gradle/bin:/opt/gradle/bin:$PATH"
else
    GRADLE_VERSION="8.11.1"
    GRADLE_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
    GRADLE_ZIP="/tmp/gradle.zip"
    GRADLE_DIR="$HOME/.local/gradle"
    
    wget -q --show-progress "$GRADLE_URL" -O "$GRADLE_ZIP"
    unzip -qo "$GRADLE_ZIP" -d /tmp/
    mv /tmp/gradle-${GRADLE_VERSION} "$GRADLE_DIR"
    rm -f "$GRADLE_ZIP"
    
    export PATH="$GRADLE_DIR/bin:$PATH"
    log_success "Gradle instalado en $GRADLE_DIR"
fi

# ============================================
# 7. Actualizar ~/.bashrc
# ============================================
echo ""
log_info "Actualizando ~/.bashrc..."

BASHRC_MARKER="# >>> music-streaming-app env >>>"

if ! grep -q "$BASHRC_MARKER" ~/.bashrc; then
    cat >> ~/.bashrc << EOF

$BASHRC_MARKER
# Java (SDKMAN)
export JAVA_HOME="$HOME/.sdkman/candidates/java/current"
export PATH="\$JAVA_HOME/bin:\$PATH"

# Android SDK
export ANDROID_HOME="$ANDROID_SDK_DIR"
export ANDROID_SDK_ROOT="$ANDROID_SDK_DIR"
export PATH="\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$ANDROID_HOME/emulator:\$PATH"

# Kotlin
if [ -d "$HOME/.local/kotlinc" ]; then
    export PATH="$HOME/.local/kotlinc/bin:\$PATH"
fi

# Gradle
if [ -d "$HOME/.local/gradle" ]; then
    export PATH="$HOME/.local/gradle/bin:\$PATH"
fi
# <<< music-streaming-app env <<<
EOF
    log_success "~/.bashrc actualizado"
else
    log_info "~/.bashrc ya contiene la configuración"
fi

# ============================================
# 8. Verificación Final
# ============================================
echo ""
echo "=========================================="
echo " Verificación Final"
echo "=========================================="
echo ""

# Recargar entorno
source ~/.bashrc 2>/dev/null || true
source "$HOME/.sdkman/bin/sdkman-init.sh" 2>/dev/null || true

echo "Java:"
if command -v java &> /dev/null; then
    java -version 2>&1 | head -1
    log_success "✓ Java instalado"
else
    log_error "✗ Java no encontrado"
fi
echo ""

echo "Kotlin:"
if command -v kotlin &> /dev/null; then
    kotlin -version 2>&1 | head -1
    log_success "✓ Kotlin instalado"
else
    log_warning "⚠ Kotlin no encontrado"
fi
echo ""

echo "Gradle:"
if command -v gradle &> /dev/null; then
    gradle -version 2>&1 | grep "Gradle" | head -1
    log_success "✓ Gradle instalado"
else
    log_warning "⚠ Gradle no encontrado"
fi
echo ""

echo "Android SDK:"
echo "  ANDROID_HOME: $ANDROID_HOME"
if [ -d "$ANDROID_HOME/platform-tools" ]; then
    adb version 2>&1 | head -1
    log_success "✓ Platform-tools instalado"
else
    log_error "✗ Platform-tools no encontrado"
fi
if [ -d "$ANDROID_HOME/platforms/android-35" ]; then
    log_success "✓ Android 35 platform instalado"
else
    log_error "✗ Android 35 platform no encontrado"
fi
echo ""

echo "=========================================="
echo " Instalación Completada"
echo "=========================================="
echo ""
echo "IMPORTANTE: Ejecuta 'source ~/.bashrc' para aplicar los cambios"
echo "o abre una nueva terminal."
echo ""
echo "Para crear un emulador Android:"
echo "  sdkmanager 'system-images;android-35;google_apis;x86_64'"
echo "  avdmanager create avd -n Pixel_6_API_35 -k system-images;android-35;google_apis;x86_64 -d pixel_6"
echo ""
