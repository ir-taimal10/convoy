#!/usr/bin/env bash

# Convoy Auto - Android Auto DHU Launcher for Mac
set -e

SDK_DIR="/opt/homebrew/share/android-commandlinetools"
ADB="$SDK_DIR/platform-tools/adb"
DHU="$SDK_DIR/extras/google/auto/desktop-head-unit"

echo "=================================================="
echo "🚗  Iniciando Emulador de Android Auto (DHU)      "
echo "=================================================="

# 1. Verificar binarios
if [ ! -f "$ADB" ]; then
    echo "❌ Error: No se encontró adb en $ADB"
    exit 1
fi

if [ ! -f "$DHU" ]; then
    echo "❌ Error: No se encontró el binario DHU en $DHU"
    exit 1
fi

# 2. Verificar dispositivo conectado
echo "🔍 Buscando dispositivo Android conectado por USB..."
DEVICES=$("$ADB" devices | grep -v "List of devices" | grep "device$" || true)

if [ -z "$DEVICES" ]; then
    echo ""
    echo "⚠️  No se detectó ningún dispositivo Android conectado con depuración USB habilitada."
    echo "   Por favor:"
    echo "   1. Conecta tu teléfono Android al Mac por cable USB."
    echo "   2. Asegúrate de tener activa la 'Depuración por USB' (USB Debugging)."
    echo "   3. Acepta el cuadro de diálogo 'Permitir depuración por USB' en la pantalla de tu móvil."
    echo ""
    read -p "Presiona ENTER una vez conectado el teléfono para reintentar..."
fi

# 3. Reenviar puerto ADB
echo "🔌 Redirigiendo puerto 5277 (adb forward tcp:5277 tcp:5277)..."
"$ADB" forward tcp:5277 tcp:5277

echo "✅ Puerto redirigido con éxito."
echo ""

# 4. Verificar si el servidor está activo en el teléfono (puerto 5277 / 0x149D)
echo "🔍 Comprobando si el servidor de Android Auto está activo en el móvil..."
IS_RUNNING=$("$ADB" shell "grep -i 149D /proc/net/tcp /proc/net/tcp6 2>/dev/null" || true)

if [ -z "$IS_RUNNING" ]; then
    echo "⚠️  El servidor de la unidad principal aún NO está iniciado en tu teléfono."
    echo ""
    echo "👉 Por favor, haz esto ahora en tu móvil:"
    echo "   1. Desbloquea la pantalla."
    echo "   2. En la pantalla de Android Auto, toca el menú de 3 puntos (⋮) arriba a la derecha."
    echo "   3. Selecciona 'Iniciar servidor de la unidad principal'."
    echo ""
    echo "⏳ Esperando a que inicies el servidor en el móvil..."
    while [ -z "$IS_RUNNING" ]; do
        sleep 2
        IS_RUNNING=$("$ADB" shell "grep -i 149D /proc/net/tcp /proc/net/tcp6 2>/dev/null" || true)
    done
    echo "🎉 ¡Servidor detectado en ejecución!"
    echo ""
fi

# 5. Lanzar Desktop Head Unit
echo "🚀 Abriendo ventana de Desktop Head Unit en tu Mac..."
"$DHU"

