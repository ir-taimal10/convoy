#!/usr/bin/env bash

# Convoy Auto - Android Auto DHU Launcher for Mac
set -e

find_sdk_dir() {
    for candidate in \
        "/opt/homebrew/share/android-commandlinetools" \
        "${ANDROID_SDK_ROOT:-}" \
        "${ANDROID_HOME:-}" \
        "$HOME/Library/Android/sdk"
    do
        if [ -n "$candidate" ] && [ -x "$candidate/extras/google/auto/desktop-head-unit" ]; then
            echo "$candidate"
            return 0
        fi
    done
    return 1
}

SDK_DIR=$(find_sdk_dir || true)
if [ -z "$SDK_DIR" ]; then
    echo "❌ Error: No se encontró desktop-head-unit en el SDK de Android."
    echo "   Instala 'Android Auto Desktop Head Unit Emulator' desde SDK Manager."
    exit 1
fi

ADB="$SDK_DIR/platform-tools/adb"
if [ ! -x "$ADB" ]; then
    ADB=$(command -v adb || true)
fi
DHU="$SDK_DIR/extras/google/auto/desktop-head-unit"
DEFAULT_INI="$SDK_DIR/extras/google/auto/config/default.ini"

CONFIG_ARGS=()
if [ -f "$HOME/.android/headunit.ini" ]; then
    CONFIG_ARGS=(-c "$HOME/.android/headunit.ini")
elif [ -f "$DEFAULT_INI" ]; then
    CONFIG_ARGS=(-c "$DEFAULT_INI")
fi

usage() {
    cat <<EOF
Uso: ./run-dhu.sh [opciones] [serial_adb]

Opciones:
  -u, --usb           Conecta directo por USB (AOAPv2), sin requerir ADB ni iniciar servidor 5277
  -a, --adb [serial]  Conecta usando ADB + forward tcp:5277 (por cable o Wi-Fi)
  -h, --help          Muestra esta ayuda

Sin argumentos:
  Si hay un teléfono disponible en 'adb devices', usa modo ADB (tcp:5277).
  Si no hay teléfono en ADB, usa modo USB directo (-u / AOAPv2).
EOF
}

MODE="auto"
TARGET_SERIAL=""

while [ "$#" -gt 0 ]; do
    case "$1" in
        -u|--usb)
            MODE="usb"
            shift
            ;;
        -a|--adb)
            MODE="adb"
            shift
            if [ "$#" -gt 0 ] && [[ "$1" != -* ]]; then
                TARGET_SERIAL="$1"
                shift
            fi
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        -*)
            echo "❌ Opción desconocida: $1"
            usage
            exit 1
            ;;
        *)
            MODE="adb"
            TARGET_SERIAL="$1"
            shift
            ;;
    esac
done

echo "=================================================="
echo "🚗  Iniciando Emulador de Android Auto (DHU)      "
echo "=================================================="

find_phone_serial() {
    if [ -z "$ADB" ] || [ ! -x "$ADB" ]; then
        return 0
    fi
    "$ADB" devices -l | awk '
        NR > 1 && $2 == "device" && $0 !~ /emulator_car/ {
            if ($1 !~ /^emulator-/) { found = 1; print $1; exit }
            if (fallback == "") fallback = $1
        }
        END { if (!found && fallback != "") print fallback }
    '
}

if [ "$MODE" = "auto" ]; then
    TARGET_SERIAL=$(find_phone_serial || true)
    if [ -n "$TARGET_SERIAL" ]; then
        MODE="adb"
    else
        MODE="usb"
    fi
fi

if [ "$MODE" = "usb" ]; then
    echo "🔌 Modo USB directo (-u / AOAPv2): no requiere ADB ni servidor 5277 manual."
    echo "   Conecta tu teléfono por USB con la pantalla desbloqueada y modo"
    echo "   'Transferencia de archivos / Android Auto'."
    echo "🚀 Abriendo Desktop Head Unit..."
    exec "$DHU" -u "${CONFIG_ARGS[@]}"
fi

if [ -z "$ADB" ] || [ ! -x "$ADB" ]; then
    echo "❌ Error: No se encontró adb para modo --adb."
    exit 1
fi

if [ -z "$TARGET_SERIAL" ]; then
    echo "🔍 Buscando teléfono Android conectado por ADB..."
    TARGET_SERIAL=$(find_phone_serial || true)
fi

while [ -z "$TARGET_SERIAL" ]; do
    echo ""
    echo "⚠️  No se detectó ningún teléfono Android conectado por ADB."
    echo "   (Los emuladores Android Automotive como emulator-5554 se omiten automáticamente.)"
    echo "   Sugerencia: si no necesitas ADB, ejecuta './run-dhu.sh --usb' para conectar directo por USB."
    echo "   Para usar ADB:"
    echo "   1. Conecta tu teléfono por USB (en Samsung, desactiva Bloqueador automático)."
    echo "   2. Activa 'Depuración por USB' o usa Depuración inalámbrica (adb pair + adb connect)."
    echo "   3. Acepta 'Permitir depuración por USB' en la pantalla del móvil."
    echo ""
    read -p "Presiona ENTER una vez conectado el teléfono para reintentar..."
    TARGET_SERIAL=$(find_phone_serial || true)
done

echo "📱 Usando dispositivo ADB: $TARGET_SERIAL"

# Reenviar puerto ADB
echo "🔌 Redirigiendo puerto 5277 (adb -s $TARGET_SERIAL forward tcp:5277 tcp:5277)..."
"$ADB" -s "$TARGET_SERIAL" forward tcp:5277 tcp:5277

echo "✅ Puerto redirigido con éxito."
echo ""

# Verificar si el servidor está activo en el teléfono (puerto 5277 / 0x149D)
echo "🔍 Comprobando si el servidor de Android Auto está activo en el móvil..."
IS_RUNNING=$("$ADB" -s "$TARGET_SERIAL" shell "grep -i 149D /proc/net/tcp /proc/net/tcp6 2>/dev/null" || true)

if [ -z "$IS_RUNNING" ]; then
    echo "⚠️  El servidor de la unidad principal aún NO está iniciado en tu teléfono."
    echo ""
    echo "👉 Por favor, haz esto ahora en tu móvil:"
    echo "   1. Desbloquea la pantalla."
    echo "   2. En Ajustes de Android Auto, toca 'Versión' 10 veces (si aún no eres desarrollador)."
    echo "   3. Toca el menú de 3 puntos (⋮) arriba a la derecha."
    echo "   4. Selecciona 'Iniciar servidor de la unidad principal'."
    echo ""
    echo "⏳ Esperando a que inicies el servidor en el móvil..."
    while [ -z "$IS_RUNNING" ]; do
        sleep 2
        IS_RUNNING=$("$ADB" -s "$TARGET_SERIAL" shell "grep -i 149D /proc/net/tcp /proc/net/tcp6 2>/dev/null" || true)
    done
    echo "🎉 ¡Servidor detectado en ejecución!"
    echo ""
fi

# Lanzar Desktop Head Unit
echo "🚀 Abriendo ventana de Desktop Head Unit en tu Mac..."
exec "$DHU" "${CONFIG_ARGS[@]}"

