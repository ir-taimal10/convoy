#!/usr/bin/env bash
# ==============================================================================
# Convoy Auto - Route Test Diagnostic Log Reader
# ==============================================================================
# Reads and parses structured logs directly from the connected phone or logcat.
# ==============================================================================

set -e

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
CYAN='\033[0;36m'
MAGENTA='\033[0;35m'
BOLD='\033[1m'
NC='\033[0m' # No Color

echo -e "${BOLD}${CYAN}======================================================${NC}"
echo -e "${BOLD}${CYAN}   🚗 CONVOY AUTO - DIAGNÓSTICO DE PRUEBA DE RUTA    ${NC}"
echo -e "${BOLD}${CYAN}======================================================${NC}"

# Check ADB
if ! command -v adb &> /dev/null; then
    echo -e "${RED}[ERROR] adb no está instalado o no está en el PATH.${NC}"
    exit 1
fi

DEVICE=$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')
if [ -z "$DEVICE" ]; then
    echo -e "${RED}[ERROR] No hay ningún teléfono conectado por USB con depuración ADB activa.${NC}"
    exit 1
fi

echo -e "${GREEN}[INFO] Dispositivo detectado:${NC} $DEVICE"

LOG_REMOTE="/sdcard/Android/data/com.my.convoy.app/files/logs/convoy_route_test.log"
TEMP_LOG="/tmp/convoy_route_test.log"

echo -e "${BLUE}[INFO] Extrayendo archivo de log persistente del dispositivo...${NC}"

# Try to pull the persistent disk log file
if adb shell "[ -f $LOG_REMOTE ]" 2>/dev/null; then
    adb exec-out cat "$LOG_REMOTE" > "$TEMP_LOG" 2>/dev/null || true
fi

# If empty or not found, fallback to logcat ConvoyDiag
if [ ! -s "$TEMP_LOG" ]; then
    echo -e "${YELLOW}[INFO] Archivo en disco vacío o aún no creado. Leyendo buffer de logcat (tag: ConvoyDiag)...${NC}"
    adb logcat -d -s ConvoyDiag:V | grep "ConvoyDiag" > "$TEMP_LOG" || true
fi

if [ ! -s "$TEMP_LOG" ]; then
    echo -e "${YELLOW}[AVISO] No se encontraron registros de ConvoyDiag todavía.${NC}"
    echo -e "Asegúrate de que la app se ha ejecutado al menos una vez."
    exit 0
fi

TOTAL_LINES=$(wc -l < "$TEMP_LOG" | tr -d ' ')
echo -e "${GREEN}[OK] Total de eventos registrados: $TOTAL_LINES${NC}"
echo ""

echo -e "${BOLD}--- LÍNEA DE TIEMPO ESTRUCTURADA ---${NC}"
echo "--------------------------------------------------------------------------------"

ERRORS=0
WARNINGS=0
AA_EVENTS=0
PTT_EVENTS=0
NET_EVENTS=0

while IFS= read -r line; do
    if [[ "$line" =~ ^\[([0-9: \.-]+)\][[:space:]]*\[([A-Z0-9_-]+)[[:space:]]*\][[:space:]]*\[([A-Z]+)[[:space:]]*\][[:space:]]*\[([A-Z0-9_-]+)[[:space:]]*\][[:space:]]*(.*)$ ]]; then
        TS="${BASH_REMATCH[1]}"
        SUBSYS="${BASH_REMATCH[2]}"
        LEVEL="${BASH_REMATCH[3]}"
        EVENT="${BASH_REMATCH[4]}"
        DETAILS="${BASH_REMATCH[5]}"

        LVL_COLOR="$GREEN"
        if [ "$LEVEL" = "ERROR" ]; then
            LVL_COLOR="$RED"
            ERRORS=$((ERRORS + 1))
        elif [ "$LEVEL" = "WARN" ]; then
            LVL_COLOR="$YELLOW"
            WARNINGS=$((WARNINGS + 1))
        fi

        case "$SUBSYS" in
            "AA-PROJ"|"CAR-SVC"|"CAR-UI"|"CAR-MAP")
                SUBSYS_COLOR="$CYAN"
                AA_EVENTS=$((AA_EVENTS + 1))
                ICON="🚗"
                ;;
            "PTT-VOICE")
                SUBSYS_COLOR="$MAGENTA"
                PTT_EVENTS=$((PTT_EVENTS + 1))
                ICON="🎙️"
                ;;
            "WS-RELAY")
                SUBSYS_COLOR="$BLUE"
                NET_EVENTS=$((NET_EVENTS + 1))
                ICON="🌐"
                ;;
            "GPS-LOC")
                SUBSYS_COLOR="$GREEN"
                ICON="📍"
                ;;
            *)
                SUBSYS_COLOR="$YELLOW"
                ICON="⚡"
                ;;
        esac

        printf "%b %-23s %b[%-8s]%b %b[%-5s]%b %b[%-12s]%b %s\n" \
            "$ICON" "$TS" "$SUBSYS_COLOR" "$SUBSYS" "$NC" "$LVL_COLOR" "$LEVEL" "$NC" "$BOLD" "$EVENT" "$NC" "$DETAILS"
    else
        # Unparsed lines
        echo "   $line"
    fi
done < "$TEMP_LOG"

echo "--------------------------------------------------------------------------------"
echo -e "${BOLD}--- RESUMEN DE DIAGNÓSTICO ---${NC}"
echo -e "🚗 Eventos de Android Auto: $AA_EVENTS"
echo -e "🎙️ Eventos de PTT / Voz:   $PTT_EVENTS"
echo -e "🌐 Eventos de Red / Relay: $NET_EVENTS"
echo -e "⚠️  Advertencias:           $WARNINGS"
echo -e "❌ Errores:                $ERRORS"
echo "--------------------------------------------------------------------------------"
