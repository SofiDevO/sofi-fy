#!/bin/bash
#
# Script de verificación del entorno de desarrollo
# Uso: ./scripts/verify_setup.sh
#

# Colores
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

PASS=0
WARN=0
FAIL=0

check_pass() {
    echo -e "  ${GREEN}✓${NC} $1"
    ((PASS++))
}

check_warn() {
    echo -e "  ${YELLOW}⚠${NC} $1"
    ((WARN++))
}

check_fail() {
    echo -e "  ${RED}✗${NC} $1"
    ((FAIL++))
}

echo ""
echo "=========================================="
echo " Verificación del Entorno de Desarrollo"
echo "=========================================="
echo ""

# Sistema Operativo
echo -e "${BLUE}Sistema Operativo:${NC}"
if [ -f /etc/os-release ]; then
    . /etc/os-release
    echo "  $PRETTY_NAME"
    check_pass "Sistema operativo soportado"
else
    check_fail "No se pudo detectar el sistema operativo"
fi
echo ""

# Arquitectura
echo -e "${BLUE}Arquitectura:${NC}"
ARCH=$(uname -m)
if [ "$ARCH" = "x86_64" ]; then
    check_pass "Arquitectura: $ARCH"
else
    check_fail "Arquitectura no soportada: $ARCH (se requiere x86_64)"
fi
echo ""

# RAM
echo -e "${BLUE}Memoria RAM:${NC}"
RAM_GB=$(free -g | awk '/Mem:/ {print $2}')
if [ "$RAM_GB" -ge 16 ]; then
    check_pass "RAM: ${RAM_GB}GB (recomendado)"
elif [ "$RAM_GB" -ge 8 ]; then
    check_warn "RAM: ${RAM_GB}GB (mínimo, se recomienda 16GB)"
else
    check_fail "RAM: ${RAM_GB}GB (mínimo 8GB requerido)"
fi
echo ""

# Disco
echo -e "${BLUE}Espacio en Disco:${NC}"
DISK_GB=$(df -BG / | tail -1 | awk '{print $4}' | sed 's/G//')
if [ "$DISK_GB" -ge 50 ]; then
    check_pass "Espacio libre: ${DISK_GB}GB (recomendado)"
elif [ "$DISK_GB" -ge 20 ]; then
    check_warn "Espacio libre: ${DISK_GB}GB (mínimo, se recomienda 50GB)"
else
    check_fail "Espacio libre: ${DISK_GB}GB (mínimo 20GB requerido)"
fi
echo ""

# Git
echo -e "${BLUE}Herramientas Básicas:${NC}"
if command -v git &> /dev/null; then
    GIT_VER=$(git --version | awk '{print $3}')
    check_pass "Git: $GIT_VER"
else
    check_fail "Git no instalado"
fi

if command -v unzip &> /dev/null; then
    check_pass "unzip instalado"
else
    check_fail "unzip no instalado"
fi

if command -v wget &> /dev/null; then
    check_pass "wget instalado"
else
    check_fail "wget no instalado"
fi

if command -v curl &> /dev/null; then
    check_pass "curl instalado"
else
    check_fail "curl no instalado"
fi
echo ""

# Java
echo -e "${BLUE}Java (JDK 17):${NC}"
if command -v java &> /dev/null; then
    JAVA_VER=$(java -version 2>&1 | head -1 | awk -F '"' '{print $2}' | cut -d'.' -f1)
    JAVA_FULL=$(java -version 2>&1 | head -1)
    if [ "$JAVA_VER" = "17" ]; then
        check_pass "Java 17 instalado: $JAVA_FULL"
    else
        check_fail "Java versión incorrecta: $JAVA_VER (se requiere 17)"
    fi
    
    if [ -n "$JAVA_HOME" ]; then
        check_pass "JAVA_HOME: $JAVA_HOME"
    else
        check_warn "JAVA_HOME no configurado"
    fi
else
    check_fail "Java no instalado"
fi
echo ""

# Kotlin
echo -e "${BLUE}Kotlin:${NC}"
if command -v kotlin &> /dev/null; then
    KOTLIN_VER=$(kotlin -version 2>&1 | head -1)
    check_pass "Kotlin instalado: $KOTLIN_VER"
else
    check_warn "Kotlin no instalado (opcional, Gradle lo incluye)"
fi
echo ""

# Gradle
echo -e "${BLUE}Gradle:${NC}"
if command -v gradle &> /dev/null; then
    GRADLE_VER=$(gradle -version 2>&1 | grep "Gradle" | head -1 | awk '{print $2}')
    check_pass "Gradle instalado: $GRADLE_VER"
else
    check_warn "Gradle no instalado (opcional, el proyecto usa wrapper)"
fi
echo ""

# Android SDK
echo -e "${BLUE}Android SDK:${NC}"
if [ -n "$ANDROID_HOME" ]; then
    check_pass "ANDROID_HOME: $ANDROID_HOME"
    
    if [ -d "$ANDROID_HOME/platform-tools" ]; then
        ADB_VER=$(adb version 2>&1 | head -1)
        check_pass "Platform-tools: $ADB_VER"
    else
        check_fail "Platform-tools no instalado"
    fi
    
    if [ -d "$ANDROID_HOME/platforms/android-35" ]; then
        check_pass "Android 35 platform instalado"
    else
        check_fail "Android 35 platform no instalado"
    fi
    
    if [ -d "$ANDROID_HOME/build-tools/35.0.0" ]; then
        check_pass "Build-tools 35.0.0 instalado"
    else
        check_fail "Build-tools 35.0.0 no instalado"
    fi
    
    if [ -d "$ANDROID_HOME/emulator" ]; then
        if command -v emulator &> /dev/null; then
            check_pass "Emulador instalado"
        else
            check_warn "Emulador encontrado pero no en PATH"
        fi
    else
        check_fail "Emulador no instalado"
    fi
    
    if [ -d "$ANDROID_HOME/cmdline-tools/latest" ]; then
        check_pass "Command-line tools instalado"
    else
        check_fail "Command-line tools no instalado"
    fi
else
    check_fail "ANDROID_HOME no configurado"
fi
echo ""

# Android Studio
echo -e "${BLUE}Android Studio:${NC}"
if command -v android-studio &> /dev/null || [ -d "/opt/android-studio" ] || [ -d "$HOME/android-studio" ]; then
    check_pass "Android Studio instalado"
else
    check_warn "Android Studio no instalado (recomendado para desarrollo)"
fi
echo ""

# Licencias
echo -e "${BLUE}Licencias de Android SDK:${NC}"
if [ -d "$ANDROID_HOME/licenses" ]; then
    LICENSE_COUNT=$(ls -1 "$ANDROID_HOME/licenses" 2>/dev/null | wc -l)
    if [ "$LICENSE_COUNT" -gt 0 ]; then
        check_pass "Licencias aceptadas ($LICENSE_COUNT archivos)"
    else
        check_warn "Licencias no aceptadas (ejecutar: yes | sdkmanager --licenses)"
    fi
else
    check_warn "Directorio de licencias no encontrado"
fi
echo ""

# Resumen
echo "=========================================="
echo " Resumen"
echo "=========================================="
echo ""
echo -e "  ${GREEN}Pasos:${NC} $PASS"
echo -e "  ${YELLOW}Advertencias:${NC} $WARN"
echo -e "  ${RED}Fallos:${NC} $FAIL"
echo ""

if [ $FAIL -eq 0 ]; then
    if [ $WARN -eq 0 ]; then
        echo -e "${GREEN}✓ Entorno de desarrollo completamente configurado${NC}"
    else
        echo -e "${YELLOW}⚠ Entorno funcional con advertencias${NC}"
    fi
    echo ""
    exit 0
else
    echo -e "${RED}✗ Hay componentes faltantes. Ejecuta: ./scripts/setup_development.sh${NC}"
    echo ""
    exit 1
fi
