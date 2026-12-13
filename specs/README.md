# Especificaciones y Guía de Contexto: Convoy

Este directorio es la **fuente de verdad** de **Convoy** (app móvil Android para conductores de tractomulas, proyección Android Auto / Android Automotive OS y Central Web de monitoreo, caja y analítica).

> [!IMPORTANT]
> **Si estás iniciando una nueva sesión como agente:** lee primero esta página y luego los 4 documentos vigentes listados abajo. Contienen todas las reglas de negocio, identidad visual, arquitectura Vite/D3/SQLite y el procedimiento probado para compilar y validar en emuladores y en celular Samsung real.

---

## 1. Contexto de Negocio en 60 Segundos

**Convoy** coordina flotas de tractomulas (`Móvil N`) conectadas con una **Central administradora**:

1. **Radio PTT efímera y mapa en ruta:** los conductores ven su ruta en mapa nocturno estilo Waze, avatares vectoriales (`triangle` o 4 tractomulas), **globos de sitios de interés globales** (compartidos entre todas las salas) y hablan por radio Push-to-Talk en tiempo real (audio PCM 16 kHz en RAM, cero persistencia en disco).
2. **Control de caja por vehículo y viaje:**
   * Cada conductor (`Móvil N`) registra viajes (*Programar viaje*), ingresos (*Registrar ingreso*) y gastos con foto de factura para **declaración de renta** (*Registrar gasto*), y consulta sus últimos **Movimientos** paginados de a 10.
   * **Regla de visibilidad:** el conductor ve **únicamente su caja** (`Dinero a bordo` y `Gastado en viaje`); **Central** ve toda la flota, saldos, fotos de facturas, gráficas D3 por conductor y puede hacer giros (`+ Girar`), programar viajes (`+ Viaje`), liquidar cierres (`Liquidar`) y exportar reportes **CSV/TSV listos para Google Sheets**.
3. **Identidad persistente y offline-first:**
   * El conductor se identifica de forma persistente por **Placa** o **PIN** (cualquiera de los dos).
   * Los movimientos y fotos tomados sin señal en carretera se guardan en SQLite local (`ConvoyLocalLedger.kt`) y se sincronizan automáticamente con idempotencia (`clientTempId`) al recuperar red.

---

## 2. Arquitectura y Regla de Oro de Central Web (Vite)

| Módulo | Ubicación | Fuente de verdad y build |
| :--- | :--- | :--- |
| **Central Web (Frontend)** | `central-web/` | **Vite + D3 v7**. Editar aquí (`src/`, `index.html`, `static/`). URLs desacopladas en `src/config.js` y enlace **"Descargar la app Convoy"**. Compilar con `cd central-web && npm run build`, que limpia (`emptyOutDir: true`) y genera `server/public/`. **Nunca editar `server/public/` a mano.** |
| **Servidor Relay + API** | `server/` | Node.js CommonJS (`node:sqlite` en `server/data/convoy.db`, recibos en `server/data/receipts/`, lugares en `server/data/places.json`, APK móvil en `server/assets/convoy.apk`). Puerto `8090` (`ws://190.66.84.199:8090` vía DMZ). |
| **App Android / Auto** | `app/` | Kotlin (`applicationId = "com.convoy.radio"`). Flavors `mobile` (teléfono + Android Auto proyectado; copia automáticamente su APK a `server/assets/convoy.apk`) y `automotive` (consola nativa Android Automotive OS). |

---

## 3. Documentos Maestros (Vigentes)

| Orden | Documento | Propósito | Estado |
| :--- | :--- | :--- | :--- |
| **1** | **[PRODUCT_SPECIFICATION.md](file:///Users/Ivan/DV/android-auto/specs/PRODUCT_SPECIFICATION.md)** | Modelo de negocio (Móvil N ↔ Central, anticipos, facturas para renta, liquidación), entidades de datos, endpoints y estado de fases. | Vigente |
| **2** | **[WAZE_VISUAL_IDENTITY.md](file:///Users/Ivan/DV/android-auto/specs/WAZE_VISUAL_IDENTITY.md)** | Paleta Waze Dark (`#202124`, `#22262D`, `#33CCFF`), tipografía, SVGs oficiales (logo, 5 globos, 5 avatares) y arquitectura Vite + D3 v7 de gráficas. | Vigente |
| **3** | **[UI_CONVENTIONS.md](file:///Users/Ivan/DV/android-auto/specs/UI_CONVENTIONS.md)** | Reglas obligatorias de hojas (`WazeSheetHelper`: 100% ancho, `0dp` arriba, `24dp` bordes, `ScrollView`), nombre **`Convoy`**, copy corto y paridad visual de Central Web. | Vigente |
| **4** | **[TESTING_AND_OPERATIONS.md](file:///Users/Ivan/DV/android-auto/specs/TESTING_AND_OPERATIONS.md)** | Guía operativa paso a paso: compilación de flavors, pruebas en Android Automotive OS (`convoy_automotive_api34`), DHU (`desktop-head-unit`), Samsung real (`SM-S916B`), PTT con pantalla bloqueada y servidor/Vite. | Vigente |

---

## 4. Material Histórico / Prototipo Inicial (v0)

> [!NOTE]
> Los siguientes archivos pertenecen al prototipo exploratorio inicial (solo radio PTT, antes de incorporar caja de tractomulas, facturas, Vite y D3). Se conservan únicamente como referencia histórica y **no** rigen la arquitectura ni las reglas vigentes:

* [DESIGN_SPECS.md](file:///Users/Ivan/DV/android-auto/specs/DESIGN_SPECS.md) — Especificación v0 de Audio Broadcast.
* [MOCKUPS_GALLERY.md](file:///Users/Ivan/DV/android-auto/specs/MOCKUPS_GALLERY.md) — Galería SVG exploratoria v0.
* [mockup_interactive.html](file:///Users/Ivan/DV/android-auto/specs/mockup_interactive.html) — Prototipo HTML interactivo v0.
