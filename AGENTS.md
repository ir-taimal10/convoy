# AGENTS.md — Convoy (Radio PTT + GPS + Control de Caja)

Guía de arranque rápido para cualquier agente que trabaje en este repositorio.
Antes de implementar cambios de UI, negocio o infraestructura, lee [`docs/specs/README.md`](docs/specs/README.md) y las especificaciones enlazadas al final.

---

## 1. Contexto de negocio e invariantes

**Convoy** opera flotas de carga pesada (**tractomulas**):
- **Roles:** Conductores (`Móvil N` en Android/Android Auto) y Central/Despacho (**Central Web**).
- **Identidad contable (`driverId`):** Se deriva de **Placa** (`plate_<PLACA>`) o **PIN** (`pin_<PIN>`).
- **Privacidad de caja:** Cada conductor ve únicamente sus propios viajes, dinero a bordo, movimientos y facturas. **Central** ve toda la flota, aprueba/gira anticipos, liquida viajes, consulta fotos de facturas y exporta reportes CSV/TSV para Google Sheets. Los IDs `central_*` nunca aparecen como conductores en la tabla de flota.
- **Globos/lugares del mapa:** Categorías `FOOD`, `HOTEL`, `TIRE_SHOP`, `WORKSHOP`, `MEETING_POINT` son **globales** (compartidas entre todas las salas) y persistidas en `service-api/data/places.json`.
- **Sincronización offline-first:** La app móvil registra movimientos en SQLite local (`ConvoyLocalLedger`) con `clientTempId` único e idempotente para sincronizar al recuperar conectividad.
- **Audio PTT efímero:** `VoiceRelayService.js` reenvía el audio en RAM entre sockets sin escribir archivos en disco.

---

## 2. Mapa del repositorio ("source of truth")

| Ruta | Responsabilidad | Nota crítica |
| :--- | :--- | :--- |
| `mobile-app/` | Proyecto Gradle Android (`app/`, `gradle/`, `gradlew`, `run-dhu.sh`, `scripts/`) | `com.my.convoy.app`, namespace `com.convoy.auto`. Dos flavors: `mobile` (minSdk 26, AA proyectado) y `automotive` (minSdk 29, AAOS). |
| `service-api/` | Backend Node.js (CommonJS, puerto `8090`) | Usa `node:sqlite` nativo (Node 24) en `service-api/data/convoy.db` + `service-api/data/receipts/` y expone el APK móvil desde `service-api/assets/`. |
| `central-web/` | **Fuente real** de Central Web (Vite 6 + D3 v7) | Compila hacia `service-api/public/` con `emptyOutDir: true`. URLs centralizadas en `src/config.js`. |
| `service-api/public/` | **Artefacto compilado** servido por Express/Node | **PROHIBIDO editar directamente**; cualquier cambio se sobrescribe en el build. |
| `docs/specs/` | Especificaciones vigentes + archivos históricos | Usar `README.md`, `PRODUCT_SPECIFICATION.md`, `UI_CONVENTIONS.md`, `WAZE_VISUAL_IDENTITY.md`, `TESTING_AND_OPERATIONS.md`. |
| `mobile-app/run-dhu.sh` | Lanzador de Desktop Head Unit (DHU) en macOS | Soporta USB directo (`-u` / AOAPv2, sin ADB) y ADB (`--adb [serial]`, puerto `5277`). |

> **Docs históricos (solo referencia v0, NO seguir):** `docs/specs/DESIGN_SPECS.md`, `docs/specs/MOCKUPS_GALLERY.md`, `docs/specs/mockup_interactive.html`.

---

## 3. Reglas técnicas e invariantes no obvios

### Android (`mobile-app/`)
1. **Branding:** Nombre visible obligatorio **`Convoy`**; `applicationId = "com.my.convoy.app"`.
2. **Menús y submenús del teléfono:** Todo diálogo o menú debe abrirse con `WazeSheetHelper.show(...)`: **100% de ancho**, alineado arriba (`0dp`), esquinas superiores redondeadas `24dp`, cabecera `[←] Título [✕]` y `ScrollView` interno para soportar modo horizontal (*landscape*). Textos breves en español.
3. **Interfaz Kotlin:** Mantener `freeCompilerArgs += listOf("-Xjvm-default=all")` en `mobile-app/app/build.gradle.kts` para evitar `AbstractMethodError` en `HubListener`.
4. **Segundo plano y mapa:** `ConvoyForegroundService` sostiene `PARTIAL_WAKE_LOCK`, `WifiLock` y tipo dinámico (`MEDIA_PLAYBACK` + `LOCATION` + `MICROPHONE`) para recibir PTT con pantalla bloqueada u otras apps en primer plano. `ConvoyMapView` conserva rotación con dos dedos, ciclo de zoom en 3 niveles (`Local` → `Ciudad` → `País` anticipando el siguiente modo), indicadores de borde por color de avatar para móviles fuera de rango y caché persistente en disco (`filesDir/map_tiles_osm` en `RGB_565` con fallback de tiles padre en `TileManager`).
5. **URL del servidor y rastreo al cerrar:** Definidos vía `mobile-app/local.properties` (`convoy.server.url=ws://...`, `enable.always.track=false|true`) o propiedades Gradle (`CONVOY_SERVER_URL`, `enable.always.track`).
6. **Publicación automática de APK:** Al compilar `mobile` (`assembleMobileDebug`, `installMobileDebug` o `assembleMobileRelease` firmado), `mobile-app/app/build.gradle.kts` copia automáticamente el APK resultante a `service-api/assets/convoy.apk` (omitiendo `*-unsigned.apk`).

### Central Web (`central-web/`) y Backend (`service-api/`)
1. **Regla Vite:** Edita siempre en `central-web/` y ejecuta `npm run build` dentro de `central-web/` para regenerar `service-api/public/`. Si cambias assets estáticos o caché PWA, actualiza `central-web/static/sw.js`.
2. **Botones e ítems minimalistas solo con ícono y cero ruido visual (preferencia obligatoria estilo Waze):**
   * Al agregar cualquier botón o nuevo control en barras superiores, controles flotantes sobre el mapa o barras de acción, **evitar textos innecesarios** junto al ícono (como píldoras largas de `"Descargar la app Convoy"`). Usar **solo ícono** (con `title` + `aria-label` / `contentDescription` para tooltip y accesibilidad) en uno de los 3 estilos aprobados: squircle con acento tintado (`40×40`), squircle neutro oscuro (`40×40`), o ícono limpio sin marco (*ghost/borderless*).
   * **Prohibido** agregar píldoras o tarjetas de texto decorativo/redundante sobre el mapa o barras (`EN LÍNEA`, `SALA GENERAL`, `VELOCIDAD` / `COORDENADAS`, `Canal listo • Sala ...` sobre el PTT, o encabezados redundantes en paneles laterales); representar estado de conexión con un punto compacto (`status-dot-badge`).
3. **Punto único de URLs y descarga del APK:** `central-web/src/config.js` centraliza `apiBaseUrl`, `wsUrl` y `devBackendPort` usando rutas relativas por defecto (sin acoplar a `localhost:8090`). Central Web expone el botón solo-ícono de descarga del APK (`#btn-download-apk`) hacia `/api/app/convoy.apk` (metadatos en `/api/app/info`, archivo en `service-api/assets/convoy.apk`).
4. **Paridad visual con móvil:** Mantener un único logo en la barra superior, botón PTT carmesí (`#991B1B`) únicamente con micrófono blanco centrado, 5 avatares de vehículo sincronizados y globos limpios en el mapa.
5. **Gotcha D3 v7 (`DriverExpenseCharts.js`):** NO elimines `import 'd3-transition'` ni la referencia `_keepTransition = d3.transition`; Vite/Rollup eliminaría `Selection.prototype.transition` por tree-shaking.
6. **Audio Web en Central:** Requiere gesto de usuario para desbloquear `AudioContext` (`ConvoyAudioEngine.js`).

---

## 4. Comandos de build, ejecución y pruebas

### Backend y Central Web
```bash
# 1. Compilar Central Web hacia service-api/public/
cd central-web && npm run build

# 2. Desarrollo con HMR (:5173 con proxy /api -> :8090)
cd central-web && npm run dev

# 3. Levantar servidor Node (:8090)
node service-api/server.js

# 4. Smoke test del bundle servido, API y descarga de APK
curl -s http://localhost:8090/ | grep -o 'accounts-back\|btn-audio-toggle\|btn-download-apk\|/assets/index-[^"]*'
curl -s http://localhost:8090/api/app/info
```

### Android (`mobile-app/`: `mobile` y `automotive`)
```bash
# Compilar ambos flavors
cd mobile-app && ./gradlew assembleMobileDebug assembleAutomotiveDebug

# Instalar flavor móvil en dispositivo real o emulador
cd mobile-app && ./gradlew installMobileDebug
```

### Pruebas de Android Auto / AAOS en macOS
- **Emulador AAOS (recomendado para probar pantalla de carro en macOS):**
  - AVD: `convoy_automotive_api34` (`automotive_1024p_landscape`).
  - Compilar e instalar el flavor automotriz: `cd mobile-app && ./gradlew assembleAutomotiveDebug` y `adb -s <serial> install -r mobile-app/app/build/outputs/apk/automotive/debug/app-automotive-debug.apk`.
  - Ejecutar `androidx.car.app.activity.CarAppActivity` (`CarMapScreen`, `NavigationTemplate`, `SurfaceCallback`, safe insets en `CarSurfaceRenderer.drawSpeedometer`).
- **Teléfono físico (ej. Samsung `SM-S916B`) + DHU:**
  - En Samsung, desactivar *Auto Blocker* si bloquea ADB por USB.
  - Android 16+ / Android Auto 18+ (`com.google.android.verifier`) puede ocultar APKs de desarrollo no firmados tras una espera de 24 h / reinicio.
  - `convoy_pixel_api34` trae `gearhead` stub (`1.2.531830-stub`), no sirve como proyección AA completa.
  - Para DHU en Mac: `cd mobile-app && ./run-dhu.sh` (usa ADB `tcp:5277` si hay teléfono en `adb devices`, o modo USB directo `-u` / AOAPv2 si no hay ADB; usa `./run-dhu.sh --usb` o `./run-dhu.sh --adb [serial]` para forzar uno).

---

## 5. Documentación detallada (`docs/specs/`)
- Índice maestro: [`docs/specs/README.md`](docs/specs/README.md)
- Reglas de negocio y modelo contable: [`docs/specs/PRODUCT_SPECIFICATION.md`](docs/specs/PRODUCT_SPECIFICATION.md)
- Requerimientos contables y de flota (DIAN dual, manifiestos, mantenimiento, OCR y hojas de cálculo): [`docs/specs/ACCOUNTING_AND_FLEET_EXPANSION_SPEC.md`](docs/specs/ACCOUNTING_AND_FLEET_EXPANSION_SPEC.md)
- Guía numerada de versionado y publicación en Google Play: [`docs/specs/RELEASE_AND_PLAY_STORE_GUIDE.md`](docs/specs/RELEASE_AND_PLAY_STORE_GUIDE.md)
- Convenciones estrictas de UI y Android/Central: [`docs/specs/UI_CONVENTIONS.md`](docs/specs/UI_CONVENTIONS.md)
- Identidad visual Waze Dark y gráficas D3 v7: [`docs/specs/WAZE_VISUAL_IDENTITY.md`](docs/specs/WAZE_VISUAL_IDENTITY.md)
- Guía operativa, emuladores, DHU y diagnóstico: [`docs/specs/TESTING_AND_OPERATIONS.md`](docs/specs/TESTING_AND_OPERATIONS.md)
