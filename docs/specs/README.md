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
| **Central Web (Frontend)** | `central-web/` | **Vite + D3 v7**. Editar aquí (`src/`, `index.html`, `static/`). URLs desacopladas en `src/config.js` y enlace **"Descargar la app Convoy"**. Compilar con `cd central-web && npm run build`, que limpia (`emptyOutDir: true`) y genera `service-api/public/`. **Nunca editar `service-api/public/` a mano.** |
| **Servidor Relay + API** | `service-api/` | Node.js CommonJS (`node:sqlite` en `service-api/data/convoy.db`, recibos en `service-api/data/receipts/`, lugares en `service-api/data/places.json`, APK móvil en `service-api/assets/convoy.apk`). Puerto `8090` (`ws://190.66.84.199:8090` vía DMZ). |
| **App Android / Auto** | `mobile-app/` | Proyecto Gradle Kotlin (`mobile-app/app/`, `applicationId = "com.my.convoy.app"`). Flavors `mobile` (teléfono + Android Auto proyectado; copia automáticamente su APK a `service-api/assets/convoy.apk`) y `automotive` (consola nativa Android Automotive OS). |

---

## 3. Documentos Maestros (Vigentes)

| Orden | Documento | Propósito | Estado |
| :--- | :--- | :--- | :--- |
| **1** | **[PRODUCT_SPECIFICATION.md](PRODUCT_SPECIFICATION.md)** | Modelo de negocio (Móvil N ↔ Central, anticipos, facturas para renta, liquidación), entidades de datos, endpoints y estado de fases. | Vigente |
| **2** | **[WAZE_VISUAL_IDENTITY.md](WAZE_VISUAL_IDENTITY.md)** | Paleta Waze Dark (`#202124`, `#22262D`, `#33CCFF`), tipografía, SVGs oficiales (logo, 5 globos, 5 avatares) y arquitectura Vite + D3 v7 de gráficas. | Vigente |
| **3** | **[UI_CONVENTIONS.md](UI_CONVENTIONS.md)** | Reglas obligatorias de hojas (`WazeSheetHelper`: 100% ancho, `0dp` arriba, `24dp` bordes, `ScrollView`), nombre **`Convoy`**, copy corto y paridad visual de Central Web. | Vigente |
| **4** | **[TESTING_AND_OPERATIONS.md](TESTING_AND_OPERATIONS.md)** | Guía operativa paso a paso: compilación de flavors, pruebas en Android Automotive OS (`convoy_automotive_api34`), DHU (`desktop-head-unit`), Samsung real (`SM-S916B`), PTT con pantalla bloqueada y servidor/Vite. | Vigente |
| **5** | **[ANDROID_AUTO_DIAGNOSIS_AND_RELEASE_PLAN.md](ANDROID_AUTO_DIAGNOSIS_AND_RELEASE_PLAN.md)** | Diagnóstico con logs reales de vehículo (`SM-S916B`, AA `18.1`), correcciones de ciclo de vida y plan definitivo de firma `release` + Google Play Prueba Interna. | Vigente |
| **6** | **[RELEASE_AND_PLAY_STORE_GUIDE.md](RELEASE_AND_PLAY_STORE_GUIDE.md)** | Guía numerada paso a paso para versionar, nombrar, compilar `.aab`/`.apk` firmados (`targetSdk 36`) y publicar nuevas versiones en Play Console (Prueba interna, cerrada y Producción). | Vigente |
| **7** | **[ACCOUNTING_AND_FLEET_EXPANSION_SPEC.md](ACCOUNTING_AND_FLEET_EXPANSION_SPEC.md)** | Expansión contable y de flota (cuentas duales `OWNER_A`/`OWNER_B`, DIAN vs flujo bancario, manifiestos con retenciones, vencimientos/mantenimiento, OCR de cuentas, transportadoras y obligaciones) y esquema de `<AÑO> GASTOS.xlsx` y `<AÑO> <PLACA>.xlsx`. | Vigente (Fase 3) |

---

## 4. Material Histórico / Prototipo Inicial (v0)

> [!NOTE]
> Los siguientes archivos pertenecen al prototipo exploratorio inicial (solo radio PTT, antes de incorporar caja de tractomulas, facturas, Vite y D3). Se conservan únicamente como referencia histórica y **no** rigen la arquitectura ni las reglas vigentes:

* [DESIGN_SPECS.md](DESIGN_SPECS.md) — Especificación v0 de Audio Broadcast.
* [MOCKUPS_GALLERY.md](MOCKUPS_GALLERY.md) — Galería SVG exploratoria v0.
* [mockup_interactive.html](mockup_interactive.html) — Prototipo HTML interactivo v0.
