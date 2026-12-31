# Guía Operativa, Pruebas en Android Auto y Despliegue

Este documento resume cómo ejecutar, probar y depurar todos los componentes de **Convoy** (Servidor + Central Vite, App Android móvil, Android Auto DHU y emulador Android Automotive OS) sin repetir descubrimientos de sesiones anteriores.

---

## 1. Backend Node.js y Central Web (Vite + D3 v7)

### Flujo de trabajo correcto
- **Código fuente de Central:** vive en `central-web/` (`src/config.js`, `src/app.js`, `src/CentralAccountsPanel.js`, `src/charts/DriverExpenseCharts.js`, `src/ConvoyAudioEngine.js`, `src/ConvoyMapEngine.js`, `src/ConvoySvgIcons.js`, `src/style.css`, `static/sw.js`).
- **Salida compilada:** `cd central-web && npm run build` compila hacia `service-api/public/` con `emptyOutDir: true` (elimina automáticamente hashes o assets anteriores en cada build, sin afectar `service-api/assets/`). **No editar `service-api/public/` manualmente.**
- **Punto único de URLs (`central-web/src/config.js`):** todas las llamadas HTTP (`/api/...`), WebSocket y descarga de APK usan rutas relativas al mismo origen por defecto (`apiBaseUrl: ''`), evitando acoplarse a `http://localhost:8090`. Si el backend cambia de host o puerto, se configura en `SERVER_CONFIG` (`src/config.js`), con `VITE_API_BASE_URL` / `VITE_WS_URL` / `VITE_BACKEND_PORT` (en `.env` o build Vite), o en runtime con `window.__CONVOY_CONFIG__`.
- **Distribución del APK desde `service-api/assets/`:** `WebService.js` expone `GET /api/app/info`, `GET|HEAD /api/app/convoy.apk` (alias `/api/app/download`) y `GET|HEAD /assets/<archivo>.apk` con `Content-Type: application/vnd.android.package-archive`. El Service Worker (`static/sw.js`) excluye `/api`, `/assets/` y `.apk` del caché.
- **Desarrollo en vivo (HMR):**
  ```bash
  node service-api/server.js       # Backend HTTP/WS en :8090
  cd central-web && npm run dev    # Vite en :5173 con proxy /api -> :8090 y WS directo a :8090
  ```
- **Notas clave de D3 v7 y Audio en Central:**
  - En `central-web/src/charts/DriverExpenseCharts.js` es obligatorio mantener `import 'd3-transition'` y una referencia activa (`_keepTransition = d3.transition`) para que Rollup/Vite no elimine por *tree-shaking* `Selection.prototype.transition`.
  - Los navegadores bloquean `AudioContext` creado dentro de WebSocket sin gesto previo del usuario; `ConvoyAudioEngine` + `app.js` desbloquean el audio en el primer clic/toque/tecla y exponen el botón de altavoz (`#btn-audio-toggle`) en la barra superior.
  - Si cambias estáticos en `central-web/`, recuerda subir `CACHE_NAME` en `central-web/static/sw.js` y compilar con `npm run build` antes de recargar con **Cmd + Shift + R**.

---

## 2. Compilación de Android (`mobile` vs `automotive`)

En [build.gradle.kts](../../mobile-app/app/build.gradle.kts) existen dos *product flavors* bajo la dimensión `formFactor` (dentro de `mobile-app/`):

| Flavor | Comando (`cd mobile-app`) | APK resultante | Uso |
| :--- | :--- | :--- | :--- |
| **`mobile`** | `./gradlew assembleMobileDebug` | `mobile-app/app/build/outputs/apk/mobile/debug/app-mobile-debug.apk` | Celular físico + proyección **Android Auto** (`app-projected`, `minSdk 26`). |
| **`automotive`** | `./gradlew assembleAutomotiveDebug` | `mobile-app/app/build/outputs/apk/automotive/debug/app-automotive-debug.apk` | Consola nativa **Android Automotive OS** (`app-automotive`, `CarAppActivity`, `minSdk 29`). |

* **Publicación automática del APK para Central Web:** en [build.gradle.kts](../../mobile-app/app/build.gradle.kts), las tareas `copyMobileDebugApkToServer` y `copyMobileReleaseApkToServer` se ejecutan automáticamente con `assembleMobileDebug`, `installMobileDebug`, `assembleMobileRelease` e `installMobileRelease`, copiando el APK firmado resultante a `service-api/assets/convoy.apk` (y omitiendo `*-unsigned.apk` si `release` no tiene `signingConfig`). `service-api/assets/*.apk` está ignorado en `.gitignore`.
* **Regla Kotlin:** mantener `freeCompilerArgs += listOf("-Xjvm-default=all")` para evitar `AbstractMethodError` al agregar métodos por defecto en `ConvoyRealtimeHub.HubListener` con compilación incremental.
* **IP por defecto del servidor:** configurable vía `mobile-app/local.properties` (`convoy.server.url=ws://190.66.84.199:8090`) o propiedad Gradle `CONVOY_SERVER_URL`.
* **Rastreo continuo tras cerrar la app (`enable.always.track`):** configurable en `mobile-app/local.properties` (`enable.always.track=true|false`) o por parámetro Gradle (`-Penable.always.track=true` / `ENABLE_ALWAYS_TRACK`). Por defecto (`false` o ausente), al cerrar la app (deslizar en Recientes o salir con *Atrás* sin proyección Android Auto activa), se detiene `LocationTracker`, se desconecta `ConvoyWebSocketClient` (emitiendo `peer_left` inmediato) y se cierra `ConvoyForegroundService` (`START_NOT_STICKY`). Con `enable.always.track=true`, conserva el servicio `START_STICKY` y seguimiento GPS/WebSocket activo tras cerrar la UI.

---

## 3. Pruebas en Emulador de Carro (Android Automotive OS — Recomendado en Mac)

El SDK local ya cuenta con el AVD **`convoy_automotive_api34`** (`system-images;android-34-ext9;android-automotive;arm64-v8a`, perfil `automotive_1024p_landscape`), que ejecuta **Convoy** directo en pantalla vehicular sin depender de Play Store ni `gearhead`:

```bash
SDK=/opt/homebrew/share/android-commandlinetools
"$SDK/emulator/emulator" -avd convoy_automotive_api34 -no-audio -gpu auto &
"$SDK/platform-tools/adb" -s emulator-5554 wait-for-device
"$SDK/platform-tools/adb" -s emulator-5554 install -r mobile-app/app/build/outputs/apk/automotive/debug/app-automotive-debug.apk

# Permisos y GPS simulado (Cali)
"$SDK/platform-tools/adb" -s emulator-5554 shell pm grant com.my.convoy.app android.permission.RECORD_AUDIO
"$SDK/platform-tools/adb" -s emulator-5554 shell pm grant com.my.convoy.app android.permission.ACCESS_FINE_LOCATION
"$SDK/platform-tools/adb" -s emulator-5554 shell pm grant com.my.convoy.app android.permission.POST_NOTIFICATIONS
"$SDK/platform-tools/adb" -s emulator-5554 emu geo fix -76.5206396 3.3655661

# Lanzar pantalla vehicular
"$SDK/platform-tools/adb" -s emulator-5554 shell am start -n com.my.convoy.app/androidx.car.app.activity.CarAppActivity
```

---

## 4. Pruebas en Celular Real (`Samsung SM-S916B`) + Android Auto / DHU

### A. Conexión ADB en Samsung (One UI)
Si `ioreg -p IOUSB` muestra `SAMSUNG_Android` pero `adb devices` aparece vacío (solo expone clases MTP/CDC `6/2/10` sin interfaz ADB `255/66/1`):
1. En el celular entra a **Ajustes → Seguridad y privacidad → Bloqueador automático** y desactívalo temporalmente.
2. En **Opciones de desarrollador** activa **Depuración por USB** y pon **Configuración USB predeterminada** en **Transferencia de archivos / Android Auto** (desconecta y reconecta el cable USB).
3. Como alternativa sin cable, usa **Depuración inalámbrica** (`adb pair` + `adb connect`).

### B. Visibilidad en Android Auto real y bloqueo de 24h en Android reciente
1. `Convoy` usa `applicationId = "com.my.convoy.app"`. Si coexiste con las antiguas `com.convoy.auto` o `com.convoy.radio`, conviene desinstalarlas para no duplicar íconos ni whitelists.
2. En **Android 16/17 / Android Auto 18+ (`com.google.android.verifier`)**, Google reemplazó *"Orígenes desconocidos"* por **Apps de desarrolladores no verificados**:
   * Para que una APK de debug (sin firma de Google Play) aparezca en la unidad del carro, el usuario debe entrar en **Ajustes de Android Auto → Versión (tocar 10 veces) → Ajustes de desarrollador**, habilitar **Apps de desarrolladores no verificados**, **reiniciar el celular** y esperar la **demora obligatoria de 24 horas** que exige Android antes de permitir activar el switch.
   * El diagnóstico completo con logs reales del vehículo y el plan definitivo de firma `release` + **Prueba interna de Google Play** están en [ANDROID_AUTO_DIAGNOSIS_AND_RELEASE_PLAN.md](ANDROID_AUTO_DIAGNOSIS_AND_RELEASE_PLAN.md).
3. **Probar con Desktop Head Unit (DHU) del Mac:**
   * Binario nativo arm64: `/opt/homebrew/share/android-commandlinetools/extras/google/auto/desktop-head-unit` (configuración por defecto en `/opt/homebrew/share/android-commandlinetools/extras/google/auto/config/default.ini`).
   * **Importante sobre `desktop-head-unit` sin flags:** si se ejecuta sin `-u` y sin un túnel `adb forward tcp:5277 tcp:5277` previo, intenta una sola conexión TCP a `localhost:5277` y sale de inmediato con `Connecting over ADB to localhost:5277... failed.` Si no existe `~/.android/headunit.ini`, pasa `-c .../config/default.ini` para evitar el error de carga de configuración.
   * **Opción 1 — Modo USB directo (`-u` / AOAPv2, recomendado para prueba rápida):**
     * No requiere ADB ni activar *"Iniciar servidor de unidad principal"* en el teléfono; funciona directamente sobre el protocolo accesorio USB del carro.
     * Ejecutar `cd mobile-app && ./run-dhu.sh` (si no detecta teléfono en ADB usa `-u` automáticamente) o `./run-dhu.sh --usb`, o directo:
       ```bash
       /opt/homebrew/share/android-commandlinetools/extras/google/auto/desktop-head-unit \
         -u \
         -c /opt/homebrew/share/android-commandlinetools/extras/google/auto/config/default.ini
       ```
     * Comportamiento comprobado en `SAMSUNG_Android` (`R5CWA02K2HY`): pasa de `vid=04e8, pid=6860` a modo accesorio (`vid=18d1, pid=2d00`), negocia protocolo `1.7` / TLS 1.2 (`Verify returned: ok`) y abre la proyección en pantalla.
   * **Opción 2 — Modo ADB (`tcp:5277`, cable o Wi-Fi):**
     * Útil si también necesitas `adb logcat` o instalar APKs al mismo tiempo.
     * En el celular, dentro de **Ajustes de desarrollador de Android Auto**, pulsar **"Iniciar servidor de unidad principal"** (puerto `5277` / `0x149D`), ejecutar `adb -s <serial> forward tcp:5277 tcp:5277` y luego `desktop-head-unit -c .../config/default.ini` (o usar `cd mobile-app && ./run-dhu.sh --adb [serial]`).

### B.1 Prueba básica de verificación DHU (smoke test)
1. **Prerrequisito en el teléfono:** pantalla desbloqueada y cable USB conectado al Mac (en Samsung, modo USB en **Transferencia de archivos / Android Auto**).
2. **Ejecución en el Mac:** correr `cd mobile-app && ./run-dhu.sh` (o el comando directo con `-u -c .../config/default.ini`).
3. **Salida esperada en terminal:**
   - `Loaded configuration from '.../config/default.ini'`
   - `Supports AOAPv2, starting accessory mode...`
   - `Found device ... in accessory mode (vid=18d1, pid=2d00)`
   - `Phone reported protocol version 1.7` y `Verify returned: ok`
4. **Resultado esperado en pantalla:** se abre la ventana de **Desktop Head Unit** en el Mac mostrando la interfaz de Android Auto del teléfono (aceptar en el móvil cualquier diálogo inicial de Android Auto si es la primera conexión). Cerrar la ventana o pulsar `Ctrl+C` finaliza la proyección.

### C. PTT en segundo plano y con pantalla bloqueada
Para que los mensajes PTT sigan llegando y sonando al cambiar de app o bloquear pantalla:
- `MainActivity` inicia `ConvoyForegroundService` también en modo teléfono (`FOREGROUND_SERVICE_MEDIA_PLAYBACK` + `location|microphone` cuando hay permisos), adquiere `PARTIAL_WAKE_LOCK` + `WifiLock`, y solicita `POST_NOTIFICATIONS` en Android 13+. Mientras la app esté minimizada (sin cerrarla de Recientes ni finalizar con *Atrás*), la radio PTT y el mapa siguen activos; al cerrarla explícitamente con `enable.always.track=false` (por defecto), se detienen GPS, socket y notificación.
- `ConvoyWebSocketClient` mantiene `.pingInterval(20, TimeUnit.SECONDS)` y `.retryOnConnectionFailure(true)` solo mientras la sesión está activa (`disconnect()` cancela los reintentos).
- En Samsung/One UI, excluir `com.my.convoy.app` de optimización de batería (`Ajustes → Permitir radio en segundo plano`, o por ADB: `adb shell dumpsys deviceidle whitelist +com.my.convoy.app`).

---

## 5. Notas sobre el Emulador de Teléfono (`convoy_pixel_api34`)

- Útil para probar UI móvil, zoom cercano (`DEFAULT_PHONE_ZOOM = 18`), giro con dos dedos y flujos financieros de `MainActivity`.
- Trae `com.google.android.projection.gearhead` en versión **stub de fábrica (`1.2.531830-stub`)**, por lo que **no** inicia el servidor DHU (`5277`) a menos que inicies sesión en Play Store dentro del emulador y actualices Android Auto; para probar proyección vehicular sin Play Store usa `convoy_automotive_api34` (Sección 3).
