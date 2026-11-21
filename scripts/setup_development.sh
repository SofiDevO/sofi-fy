#!/bin/bash
#
# Script de instalación del entorno de desarrollo para Music Streaming App
# Compatible con: Debian 12+, Ubuntu 22.04+
# Uso: ./scripts/setup_development.sh
#

set -euo pipefail

# Colores para output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Functions
log_info() {
    echo -e "${BLUE}[INFO]${NC} $1"
}

log_success() {
    echo -e "${GREEN}[SUCCESS]${NC} $1"
}

log_warning() {
    echo -e "${YELLOW}[WARNING]${NC} $1"
}

log_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

check_command() {
    if command -v "$1" &> /dev/null; then
        return 0
    else
        return 1
    fi
}

# Banner
echo ""
echo "=========================================="
echo " Music Streaming App - Setup Development"
echo "=========================================="
echo ""

# Detectar sistema operativo
if [ -f /etc/os-release ]; then
    . /etc/os-release
    OS=$NAME
    VER=$VERSION_ID
    log_info "Sistema operativo detectado: $OS $VER"
else
    log_error "No se pudo detectar el sistema operativo"
    exit 1
fi

# Detectar arquitectura
ARCH=$(uname -m)
log_info "Arquitectura: $ARCH"

if [ "$ARCH" != "x86_64" ]; then
    log_error "Solo se soporta arquitectura x86_64. Tu arquitectura: $ARCH"
    exit 1
fi

# ============================================
# 1. Verificar/Instalar JDK 17
# ============================================
echo ""
log_info "Verificando JDK 17..."

if check_command java; then
    JAVA_VER=$(java -version 2>&1 | head -1 | awk -F '"' '{print $2}' | cut -d'.' -f1)
    if [ "$JAVA_VER" = "17" ]; then
        log_success "JDK 17 ya instalado"
    else
        log_warning "Java encontrado pero versión incorrecta: $JAVA_VER (se requiere 17)"
        read -p "¿Instalar JDK 17? (s/n): " -n 1 -r
        echo
        if [[ $REPLY =~ ^[Ss]$ ]]; then
            sudo apt update
            sudo apt install -y openjdk-17-jdk
            log_success "JDK 17 instalado"
        fi
    fi
else
    log_info "JDK no encontrado. Instalando JDK 17..."
    sudo apt update
    sudo apt install -y openjdk-17-jdk
    log_success "JDK 17 instalado"
fi

# Configurar JAVA_HOME
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
if ! grep -q "JAVA_HOME" ~/.bashrc; then
    echo "" >> ~/.bashrc
    echo "# Java" >> ~/.bashrc
    echo "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64" >> ~/.bashrc
    echo 'export PATH=$JAVA_HOME/bin:$PATH' >> ~/.bashrc
    log_info "JAVA_HOME configurado en ~/.bashrc"
fi

# ============================================
# 2. Instalar Herramientas Básicas
# ============================================
echo ""
log_info "Instalando herramientas básicas..."

TOOLS_TO_INSTALL=(
    "unzip"
    "wget"
    "curl"
    "git"
)

for tool in "${TOOLS_TO_INSTALL[@]}"; do
    if ! check_command "$tool"; then
        log_info "Instalando $tool..."
        sudo apt install -y "$tool"
    else
        log_success "$tool ya instalado"
    fi
done

# ============================================
# 3. Instalar Android SDK
# ============================================
echo ""
log_info "Verificando Android SDK..."

ANDROID_SDK_DIR="$HOME/Android/Sdk"

if [ -d "$ANDROID_SDK_DIR" ] && [ -d "$ANDROID_SDK_DIR/platform-tools" ]; then
    log_success "Android SDK ya instalado en $ANDROID_SDK_DIR"
else
    log_info "Instalando Android SDK..."
    
    # Crear directorio
    mkdir -p "$ANDROID_SDK_DIR"
    
    # Descargar command-line tools
    CMDLINE_TOOLS_URL="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
    CMDLINE_TOOLS_ZIP="/tmp/commandlinetools-linux.zip"
    
    log_info "Descargando Android Command-line Tools..."
    wget -q --show-progress "$CMDLINE_TOOLS_URL" -O "$CMDLINE_TOOLS_ZIP"
    
    # Extraer
    log_info "Extrayendo..."
    cd "$ANDROID_SDK_DIR"
    unzip -q "$CMDLINE_TOOLS_ZIP"
    rm "$CMDLINE_TOOLS_ZIP"
    
    # Reorganizar estructura
    mkdir -p cmdline-tools/latest
    mv cmdline-tools/bin cmdline-tools/lib cmdline-tools/latest/ 2>/dev/null || true
    mv cmdline-tools/NOTICE.txt cmdline-tools/source.properties cmdline-tools/latest/ 2>/dev/null || true
    
    log_success "Android Command-line Tools instalados"
fi

# Configurar variables de entorno
export ANDROID_HOME="$ANDROID_SDK_DIR"
export ANDROID_SDK_ROOT="$ANDROID_SDK_DIR"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

if ! grep -q "ANDROID_HOME" ~/.bashrc; then
    echo "" >> ~/.bashrc
    echo "# Android SDK" >> ~/.bashrc
    echo "export ANDROID_HOME=$ANDROID_SDK_DIR" >> ~/.bashrc
    echo "export ANDROID_SDK_ROOT=$ANDROID_SDK_DIR" >> ~/.bashrc
    echo 'export PATH=$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH' >> ~/.bashrc
    log_info "Variables de entorno de Android configuradas en ~/.bashrc"
fi

# ============================================
# 4. Aceptar Licencias e Instalar Componentes
# ============================================
echo ""
log_info "Aceptando licencias de Android SDK..."
yes | sdkmanager --licenses > /dev/null 2>&1 || true
log_success "Licencias aceptadas"

echo ""
log_info "Instalando componentes de Android SDK..."

COMPONENTS=(
    "platform-tools"
    "platforms;android-35"
    "build-tools;35.0.0"
    "emulator"
    "sources;android-35"
)

for component in "${COMPONENTS[@]}"; do
    log_info "Instalando $component..."
    sdkmanager "$component" > /dev/null 2>&1 || {
        log_warning "No se pudo instalar $component (puede que ya esté instalado)"
    }
done

log_success "Componentes de Android SDK instalados"

# ============================================
# 5. Instalar Kotlin (Opcional)
# ============================================
echo ""
log_info "Verificando Kotlin..."

if check_command kotlin; then
    log_success "Kotlin ya instalado"
else
    log_info "Instalando Kotlin..."
    
    KOTLIN_VERSION="2.1.0"
    KOTLIN_URL="https://github.com/JetBrains/kotlin/releases/download/v${KOTLIN_VERSION}/kotlin-compiler-${KOTLIN_VERSION}.zip"
    KOTLIN_ZIP="/tmp/kotlin-compiler.zip"
    
    wget -q --show-progress "$KOTLIN_URL" -O "$KOTLIN_ZIP"
    unzip -q "$KOTLIN_ZIP" -d /tmp/
    sudo mv /tmp/kotlinc /opt/
    rm "$KOTLIN_ZIP"
    
    if ! grep -q "kotlinc" ~/.bashrc; then
        echo "" >> ~/.bashrc
        echo "# Kotlin" >> ~/.bashrc
        echo 'export PATH=/opt/kotlinc/bin:$PATH' >> ~/.bashrc
    fi
    
    export PATH=/opt/kotlinc/bin:$PATH
    log_success "Kotlin instalado"
fi

# ============================================
# 6. Instalar Gradle (Opcional)
# ============================================
echo ""
log_info "Verificando Gradle..."

if check_command gradle; then
    log_success "Gradle ya instalado"
else
    log_info "Instalando Gradle..."
    
    GRADLE_VERSION="8.11.1"
    GRADLE_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
    GRADLE_ZIP="/tmp/gradle.zip"
    
    wget -q --show-progress "$GRADLE_URL" -O "$GRADLE_ZIP"
    unzip -q "$GRADLE_ZIP" -d /tmp/
    sudo mv /tmp/gradle-${GRADLE_VERSION} /opt/gradle
    rm "$GRADLE_ZIP"
    
    if ! grep -q "gradle" ~/.bashrc; then
        echo "" >> ~/.bashrc
        echo "# Gradle" >> ~/.bashrc
        echo 'export PATH=/opt/gradle/bin:$PATH' >> ~/.bashrc
    fi
    
    export PATH=/opt/gradle/bin:$PATH
    log_success "Gradle instalado"
fi

# ============================================
# 7. Recargar Configuración
# ============================================
echo ""
log_info "Recargando configuración de shell..."
source ~/.bashrc 2>/dev/null || true

# ============================================
# 8. Verificación Final
# ============================================
echo ""
echo "=========================================="
echo " Verificación de Instalación"
echo "=========================================="
echo ""

echo "Java:"
if check_command java; then
    java -version 2>&1 | head -1
    log_success "✓ Java instalado"
else
    log_error "✗ Java no instalado"
fi
echo ""

echo "Kotlin:"
if check_command kotlin; then
    kotlin -version 2>&1 | head -1
    log_success "✓ Kotlin instalado"
else
    log_warning "⚠ Kotlin no instalado (opcional)"
fi
echo ""

echo "Gradle:"
if check_command gradle; then
    gradle -version 2>&1 | grep "Gradle" | head -1
    log_success "✓ Gradle instalado"
else
    log_warning "⚠ Gradle no instalado (opcional, el proyecto usa wrapper)"
fi
echo ""

echo "Android SDK:"
if [ -n "$ANDROID_HOME" ]; then
    echo "ANDROID_HOME: $ANDROID_HOME"
    if [ -d "$ANDROID_HOME/platform-tools" ]; then
        adb version 2>&1 | head -1
        log_success "✓ Platform-tools instalado"
    else
        log_error "✗ Platform-tools no instalado"
    fi
    if [ -d "$ANDROID_HOME/platforms/android-35" ]; then
        log_success "✓ Android 35 platform instalado"
    else
        log_error "✗ Android 35 platform no instalado"
    fi
else
    log_error "✗ ANDROID_HOME no configurado"
fi
echo ""

echo "Emulador:"
if check_command emulator; then
    log_success "✓ Emulador instalado"
else
    log_warning "⚠ Emulador no encontrado"
fi
echo ""

# ============================================
# Resumen Final
# ============================================
echo "=========================================="
echo " Instalación Completada"
echo "=========================================="
echo ""
echo "Próximos pasos:"
echo "1. Recargar tu shell: source ~/.bashrc"
echo "2. Crear un emulador:"
echo "   sdkmanager \"system-images;android-35;google_apis;x86_64\""
echo "   avdmanager create avd -n Pixel_6_API_35 -k system-images;android-35;google_apis;x86_64 -d pixel_6"
echo "3. Clonar el proyecto y construir:"
echo "   cd ~/lab/music-streaming-app"
echo "   ./gradlew assembleDebug"
echo ""
echo "Setup guide: docs/08_DEVELOPMENT_SETUP.md in the project documentation,"
echo "or the Setup section of README.md"
echo ""
echo "¡Listo para desarrollar!"
echo ""
