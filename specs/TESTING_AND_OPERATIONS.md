# Guía Operativa, Pruebas en Android Auto y Despliegue

Este documento resume cómo ejecutar, probar y depurar todos los componentes de **Convoy** (Servidor + Central Vite, App Android móvil, Android Auto DHU y emulador Android Automotive OS) sin repetir descubrimientos de sesiones anteriores.

---

## 1. Backend Node.js y Central Web (Vite + D3 v7)

### Flujo de trabajo correcto
- **Código fuente de Central:** vive en `central-web/` (`src/app.js`, `src/CentralAccountsPanel.js`, `src/charts/DriverExpenseCharts.js`, `src/ConvoyAudioEngine.js`, `src/ConvoyMapEngine.js`, `src/ConvoySvgIcons.js`, `src/style.css`, `static/sw.js`).
- **Salida compilada:** `cd central-web && npm run build` compila hacia `server/public/` con `emptyOutDir: true` (elimina automáticamente hashes o assets anteriores en cada build). **No editar `server/public/` manualmente.**
- **Desarrollo en vivo (HMR):**
  ```bash
  node server/server.js            # Backend HTTP/WS en :8090
  cd central-web && npm run dev    # Vite en :5173 con proxy /api -> :8090 y WS directo a :8090
  ```
- **Notas clave de D3 v7 y Audio en Central:**
  - En `central-web/src/charts/DriverExpenseCharts.js` es obligatorio mantener `import 'd3-transition'` y una referencia activa (`_keepTransition = d3.transition`) para que Rollup/Vite no elimine por *tree-shaking* `Selection.prototype.transition`.
  - Los navegadores bloquean `AudioContext` creado dentro de WebSocket sin gesto previo del usuario; `ConvoyAudioEngine` + `app.js` desbloquean el audio en el primer clic/toque/tecla y exponen el botón de altavoz (`#btn-audio-toggle`) en la barra superior.
  - Si cambias estáticos en `central-web/`, recuerda subir `CACHE_NAME` en `central-web/static/sw.js` y compilar con `npm run build` antes de recargar con **Cmd + Shift + R**.

---

## 2. Compilación de Android (`mobile` vs `automotive`)

En [build.gradle.kts](file:///Users/Ivan/DV/android-auto/app/build.gradle.kts) existen dos *product flavors* bajo la dimensión `formFactor`:

| Flavor | Comando | APK resultante | Uso |
| :--- | :--- | :--- | :--- |
| **`mobile`** | `./gradlew assembleMobileDebug` | `app/build/outputs/apk/mobile/debug/app-mobile-debug.apk` | Celular físico + proyección **Android Auto** (`app-projected`, `minSdk 26`). |
| **`automotive`** | `./gradlew assembleAutomotiveDebug` | `app/build/outputs/apk/automotive/debug/app-automotive-debug.apk` | Consola nativa **Android Automotive OS** (`app-automotive`, `CarAppActivity`, `minSdk 29`). |

* **Regla Kotlin:** mantener `freeCompilerArgs += listOf("-Xjvm-default=all")` para evitar `AbstractMethodError` al agregar métodos por defecto en `ConvoyRealtimeHub.HubListener` con compilación incremental.
* **IP por defecto del servidor:** configurable vía `local.properties` (`convoy.server.url=ws://190.66.84.199:8090`) o propiedad Gradle `CONVOY_SERVER_URL`.

---

## 3. Pruebas en Emulador de Carro (Android Automotive OS — Recomendado en Mac)

El SDK local ya cuenta con el AVD **`convoy_automotive_api34`** (`system-images;android-34-ext9;android-automotive;arm64-v8a`, perfil `automotive_1024p_landscape`), que ejecuta **Convoy** directo en pantalla vehicular sin depender de Play Store ni `gearhead`:

```bash
SDK=/opt/homebrew/share/android-commandlinetools
"$SDK/emulator/emulator" -avd convoy_automotive_api34 -no-audio -gpu auto &
"$SDK/platform-tools/adb" -s emulator-5554 wait-for-device
"$SDK/platform-tools/adb" -s emulator-5554 install -r app/build/outputs/apk/automotive/debug/app-automotive-debug.apk

# Permisos y GPS simulado (Cali)
"$SDK/platform-tools/adb" -s emulator-5554 shell pm grant com.convoy.radio android.permission.RECORD_AUDIO
"$SDK/platform-tools/adb" -s emulator-5554 shell pm grant com.convoy.radio android.permission.ACCESS_FINE_LOCATION
"$SDK/platform-tools/adb" -s emulator-5554 shell pm grant com.convoy.radio android.permission.POST_NOTIFICATIONS
"$SDK/platform-tools/adb" -s emulator-5554 emu geo fix -76.5206396 3.3655661

# Lanzar pantalla vehicular
"$SDK/platform-tools/adb" -s emulator-5554 shell am start -n com.convoy.radio/androidx.car.app.activity.CarAppActivity
```

---

## 4. Pruebas en Celular Real (`Samsung SM-S916B`) + Android Auto / DHU

### A. Conexión ADB en Samsung (One UI)
Si `ioreg -p IOUSB` muestra `SAMSUNG_Android` pero `adb devices` aparece vacío (solo expone clases MTP/CDC `6/2/10` sin interfaz ADB `255/66/1`):
1. En el celular entra a **Ajustes → Seguridad y privacidad → Bloqueador automático** y desactívalo temporalmente.
2. En **Opciones de desarrollador** activa **Depuración por USB** y pon **Configuración USB predeterminada** en **Transferencia de archivos / Android Auto** (desconecta y reconecta el cable USB).
3. Como alternativa sin cable, usa **Depuración inalámbrica** (`adb pair` + `adb connect`).

### B. Visibilidad en Android Auto real y bloqueo de 24h en Android reciente
1. `Convoy` usa `applicationId = "com.convoy.radio"`. Si coexiste con la antigua `com.convoy.auto`, conviene desinstalar la antigua para no duplicar íconos ni whitelists.
2. En **Android 16/17 / Android Auto 18+ (`com.google.android.verifier`)**, Google reemplazó *"Orígenes desconocidos"* por **Apps de desarrolladores no verificados**:
   * Para que una APK de debug (sin firma de Google Play) aparezca en la unidad del carro, el usuario debe entrar en **Ajustes de Android Auto → Versión (tocar 10 veces) → Ajustes de desarrollador**, habilitar **Apps de desarrolladores no verificados**, **reiniciar el celular** y esperar la **demora obligatoria de 24 horas** que exige Android antes de permitir activar el switch.
3. **Probar con Desktop Head Unit (DHU) del Mac:**
   * Binario nativo arm64: `/opt/homebrew/share/android-commandlinetools/extras/google/auto/desktop-head-unit` (o usar `./run-dhu.sh [serial]`, que omite `emulator_car` y pasa `-s <serial>` al usar múltiples dispositivos).
   * En el celular, dentro de **Ajustes de desarrollador de Android Auto**, pulsar **"Iniciar servidor de unidad principal"** (debe quedar escuchando el puerto `5277`) y luego ejecutar `adb forward tcp:5277 tcp:5277` + `desktop-head-unit`.

### C. PTT en segundo plano y con pantalla bloqueada
Para que los mensajes PTT sigan llegando y sonando al cambiar de app o bloquear pantalla:
- `MainActivity` inicia `ConvoyForegroundService` también en modo teléfono (`FOREGROUND_SERVICE_MEDIA_PLAYBACK` + `location|microphone` cuando hay permisos), adquiere `PARTIAL_WAKE_LOCK` + `WifiLock`, y solicita `POST_NOTIFICATIONS` en Android 13+.
- `ConvoyWebSocketClient` mantiene `.pingInterval(20, TimeUnit.SECONDS)` y `.retryOnConnectionFailure(true)`.
- En Samsung/One UI, excluir `com.convoy.radio` de optimización de batería (`Ajustes → Permitir radio en segundo plano`, o por ADB: `adb shell dumpsys deviceidle whitelist +com.convoy.radio`).

---

## 5. Notas sobre el Emulador de Teléfono (`convoy_pixel_api34`)

- Útil para probar UI móvil, zoom cercano (`DEFAULT_PHONE_ZOOM = 18`), giro con dos dedos y flujos financieros de `MainActivity`.
- Trae `com.google.android.projection.gearhead` en versión **stub de fábrica (`1.2.531830-stub`)**, por lo que **no** inicia el servidor DHU (`5277`) a menos que inicies sesión en Play Store dentro del emulador y actualices Android Auto; para probar proyección vehicular sin Play Store usa `convoy_automotive_api34` (Sección 3).
