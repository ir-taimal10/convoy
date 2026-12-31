# Diagnóstico en Vehículo Real y Plan de Publicación en Google Play (Android Auto)

Este documento registra la evidencia extraída directamente del teléfono físico tras la prueba en carretera (`2026-12-13`), las correcciones de ciclo de vida aplicadas en código y el **plan definitivo** para distribuir **Convoy** (`com.convoy.radio`) con firma `release` y origen Google Play (*Prueba Interna*) para uso diario sin bloqueos en vehículos reales.

---

## 1. Diagnóstico Verificado con Logs Reales (`2026-12-13`)

### 1.1. Entorno del dispositivo observado
- **Dispositivo:** Samsung Galaxy (`SM-S916B`, serial `R5CWA02K2HY`)
- **Sistema:** Android 17 (`SDK 37`)
- **Android Auto:** `com.google.android.projection.gearhead` `18.1.664474-release`
- **Verificador:** `com.google.android.verifier` `1.0.991779013`
- **Instalación comparada (`dumpsys package`):**
  - `com.convoy.radio` (`1.0.0`): `installer=null`, `initiatingPackageName=com.android.shell`, `flags=[ DEBUGGABLE ... ]` (APK debug instalado por ADB).
  - `com.waze`: `installer=com.android.vending` (Play Store).

### 1.2. Cronología exacta en `/sdcard/Android/data/com.convoy.radio/files/logs/convoy_route_test.log`

| Hora | Evento en log | Interpretación |
| :--- | :--- | :--- |
| `16:58:54 – 17:04:11` | `SURFACE_AVAIL: 800x400` → `SVC_DESTROY` | Sesión previa en DHU en Mac (al cerrar DHU hubo `IllegalArgumentException` en `lockCanvas` durante ~400 ms mientras el host liberaba el `Surface`). |
| `18:13:26 – 18:13:30` | `NET_LOST` → `CONNECT_ATTEMPT` → `CONNECTED` | Cambio de Wi-Fi a datos móviles y reconexión WebSocket en 4 s. |
| `18:19:09.481 – 18:19:10.775` | `SVC_CREATE` → `HOST_VALIDATE` (`ALLOW_ALL_HOSTS_VALIDATOR`) → `SESSION_CREATE` → `SCREEN_CREATE` → `SURFACE_AVAIL: 1800x577` → `AA-PROJ CONNECTED` | Conexión al vehículo real exitosa. |
| `18:19:21 – 18:25:14` | Múltiples `BTN_CLICK` + `TX_CHUNK` (hasta 1.057 chunks) | Radio PTT desde la pantalla del carro operando sin errores. |
| `18:28:22.569` | `[CAR-MAP] [SURFACE_DEST] Surface destroyed by host` | El usuario abrió **Waze**, que tomó el slot exclusivo de `NAVIGATION` en Android Auto. |
| `18:30:00.799 – 18:30:01.008` | `SCREEN_DESTROY` → `SVC_DESTROY` → `SERVICE_STOP` → `AA-PROJ DISCONNECTED` | Android Auto destruyó la sesión de Convoy y cerró el servicio. |
| `18:30:14`, `19:17:05`, `19:45:37`, `20:15:37` | 4 eventos `AA-PROJ CONNECTED` sin ningún `SVC_CREATE` | Android Auto siguió proyectando (con Waze), pero **no volvió a listar ni invocar `ConvoyCarAppService`** en el lanzador. En el celular, la app siguió viva transmitiendo PTT (`18:49`–`19:06`). |

### 1.3. Conclusión técnica
1. **No hubo crash de `Convoy` en el vehículo:** el manifiesto (`ConvoyCarAppService` exportado, categoría `NAVIGATION`, `automotive_app_desc.xml` con `<uses name="template" />`) y `HostValidator` funcionaron correctamente a las `18:19:09`.
2. **Desaparición del lanzador tras abrir Waze:** en Android 17 + Android Auto `18.1` + `com.google.android.verifier`, los APKs debug instalados por ADB (`installer=null`) quedan filtrados del cajón de aplicaciones al perder la sesión inicial de navegación frente a una app verificada (`Waze`), salvo que *Apps de desarrolladores no verificados / Fuentes desconocidas* haya completado su habilitación (con espera de 24 h) y la app esté marcada en *Personalizar el menú de aplicaciones*.

---

## 2. Correcciones de Ciclo de Vida Aplicadas en Código

Aunque el filtrado del cajón depende de la firma/origen del APK, los logs evidenciaron tres problemas reales al perder el foco frente a Waze que ya quedan corregidos:

1. **No apagar la radio en segundo plano al salir de Android Auto ([ConvoyCarAppService.kt](../../mobile-app/app/src/main/java/com/convoy/auto/car/ConvoyCarAppService.kt#L43-L50)):**
   * Se eliminó `ConvoyForegroundService.stop(applicationContext)` de `ConvoyCarAppService.onDestroy()`. Así, si Android Auto destruye la sesión de pantalla al cambiar a Waze, el celular mantiene activos el `WakeLock`, el `WifiLock` y la recepción/transmisión PTT en segundo plano.
2. **No detener el GPS del celular al destruir la pantalla vehicular ([CarMapScreen.kt](../../mobile-app/app/src/main/java/com/convoy/auto/car/screens/CarMapScreen.kt#L251-L259)):**
   * Se eliminó `locationTracker.stopTracking()` de `CarMapScreen.onDestroy()` para conservar el rastreo GPS en ruta desde `ConvoyApp` / `MainActivity`.
3. **Cierre limpio del bucle de render al destruir el `Surface` ([CarSurfaceRenderer.kt](../../mobile-app/app/src/main/java/com/convoy/auto/map/CarSurfaceRenderer.kt#L224-L265)):**
   * `onSurfaceDestroyed` asigna `surface = null` antes de `stopRenderLoop()` y el hilo de render sale limpiamente ante `IllegalArgumentException` / `IllegalStateException` si el host invalida el `Surface` concurrentemente, evitando spam de errores en el log.

---

## 3. Plan Definitivo: APK `release` Firmado + Prueba Interna en Google Play

Para que **Convoy** aparezca siempre en el lanzador de Android Auto en cualquier vehículo real (junto a Waze, sin depender de Opciones de desarrollador ni esperas de 24 h), el despliegue productivo debe migrar de `assembleMobileDebug` por ADB a **Google Play Prueba Interna** (*Internal Testing*).

### Parte 1 — En el proyecto (Mac / Gradle)

- [ ] **1. Generar tu llave privada de firma (`.jks`)** (solo se hace una vez, **fuera del repo**):
  ```bash
  mkdir -p ~/.android/keystores
  keytool -genkey -v \
    -keystore ~/.android/keystores/convoy-release.jks \
    -alias convoy-upload \
    -keyalg RSA -keysize 2048 -validity 10000
  ```
  > Guarda bien el keystore y las contraseñas; si los pierdes y no tienes *Play App Signing* activo, no podrás actualizar la app.

- [ ] **2. Proteger credenciales y configurar firma `release` en Gradle:**
  - [x] Agregar `*.jks`, `*.keystore` y `keystore.properties` a [`.gitignore`](../../.gitignore) para impedir cualquier commit accidental de llaves.
  - [ ] Crear `keystore.properties` en `mobile-app/keystore.properties` (**sin subirlo a Git**) con la ruta, alias y contraseñas:
    ```properties
    storeFile=/Users/<tu-usuario>/.android/keystores/convoy-release.jks
    keyAlias=convoy-upload
    storePassword=TU_STORE_PASSWORD
    keyPassword=TU_KEY_PASSWORD
    ```
  - [ ] Configurar `signingConfigs.create("release")` en [`mobile-app/app/build.gradle.kts`](../../mobile-app/app/build.gradle.kts) para que `buildTypes.release` lo use automáticamente (leyendo `keystore.properties` solo si existe, manteniendo compilación `debug` sin fricción).
  - [ ] Validar reglas R8/ProGuard en [`proguard-rules.pro`](../../mobile-app/app/proguard-rules.pro) si se habilita `isMinifyEnabled = true` (`@Keep` / `-keep` para `ConvoyCarAppService`, `ConvoySession`, modelos Car App Library, `OkHttp` y `ConvoyWebSocketClient`).
  - [ ] Ir subiendo `versionCode` (`1` → `2`, `3`...) y `versionName` en cada entrega.

- [ ] **3. Compilar los dos artefactos (dentro de `mobile-app/`):**
  - **Para Google Play Console (obligatorio `.aab`, no `.apk`):**
    ```bash
    cd mobile-app && ./gradlew bundleMobileRelease
    # Genera: mobile-app/app/build/outputs/bundle/mobileRelease/app-mobile-release.aab
    ```
  - **Para distribución directa / pruebas con APK `release` firmado (`service-api/assets/convoy.apk`):**
    ```bash
    cd mobile-app && ./gradlew assembleMobileRelease
    # copyMobileReleaseApkToServer en mobile-app/app/build.gradle.kts ya lo copia a service-api/assets/convoy.apk al estar firmado
    ```
  > **Nota:** Al usar la misma llave `convoy-release.jks` o la llave de *Play App Signing*, recuerda que un APK `release` **no puede instalarse encima de un `debug` previo** sin desinstalar primero el `debug`.

---

### Parte 2 — En Google Play Console (tu cuenta de desarrollador)

- [ ] **1. Requisitos previos de cuenta:**
  - Cuenta de Google Play Console (registro único de US\$25).
  - Si es cuenta personal creada recientemente, Google exige verificación de identidad (cédula/documento y dirección); para **Prueba interna** (*Internal Testing*) no necesitas los 12–20 testers de 14 días que pide producción, pero sí tener la cuenta verificada.

- [ ] **2. Usar la ficha `Convoy` (`com.my.convoy.app`) en Play Console:**
  - El `applicationId` debe ser exactamente `com.my.convoy.app` (para que coincida con [`mobile-app/app/build.gradle.kts`](../../mobile-app/app/build.gradle.kts) y con la app `4976409917881588116`).
  - Habilitar **Play App Signing** (recomendado por Google; tu `.jks` pasa a ser la *upload key*).

- [ ] **3. Completar declaraciones obligatorias (en Panel / Contenido de la app):**
  - **Política de privacidad:** URL pública sencilla indicando uso de ubicación GPS para mapa de flota, micrófono para radio PTT efímera sin almacenamiento y cámara/fotos para facturas.
  - **Seguridad de los datos (*Data safety*).**
  - **Acceso a la app:** explicar cómo entrar con placa/PIN de prueba si la revisión lo requiere.
  - **Factor de forma Android Auto** (*Configuración avanzada → Factores de forma → Android Auto*):
    - Verificar [`automotive_app_desc.xml`](../../mobile-app/app/src/main/res/xml/automotive_app_desc.xml) (`<uses name="template" />`) para categoría `NAVIGATION`.
    - Aceptar términos de Android Auto y subir capturas de pantalla del DHU / emulador mostrando **Convoy** funcionando en pantalla vehicular (mapa, PTT, listas de máx. 6 ítems) cumpliendo las [guías de diseño de Car App](https://developer.android.com/training/cars/design).
    - **Importante:** Google revisa específicamente que una app `NAVIGATION` cumpla las reglas de distracción al volante antes de permitir que Play Store la proyecte en carros reales.

- [ ] **4. Subir a Prueba Interna (*Internal Testing*):**
  - Ir a **Pruebas → Prueba interna → Crear nueva versión**.
  - Subir `mobile-app/app/build/outputs/bundle/mobileRelease/app-mobile-release.aab`.
  - En **Testers**, crear una lista con tu correo Gmail (el mismo de Play Store en tu Samsung `R5CWA02K2HY`) y los correos de los conductores.
  - Copiar el enlace de invitación de Prueba Interna, abrirlo en el Samsung, aceptar ser tester, **desinstalar la versión `debug` actual** e instalar **Convoy** desde Google Play Store (verificar con `adb shell pm list packages -i com.my.convoy.app` que quede con `installer=com.android.vending`).

### Fase 4 — Validación en Vehículo Real y Cierre
- [ ] Conectar el Samsung al carro **sin** depender de *Apps de desarrolladores no verificados* ni servidor DHU.
- [ ] Abrir **Convoy** en pantalla del carro → verificar mapa, zoom 3 niveles, PTT y radar de borde.
- [ ] Pulsar botón inferior izquierdo → abrir **Waze** → abrir **cajón de aplicaciones de Android Auto** → confirmar que **Convoy permanece visible** y puede volver al primer plano sin desaparecer.
- [ ] Confirmar en `convoy_route_test.log` que `ConvoyForegroundService` y `GPS-LOC` siguen activos mientras Waze está en primer plano y que `CarSurfaceRenderer` no registra errores `RENDER_ERR` al cambiar de app.
- [ ] Actualizar en Central Web el acceso de descarga (o enlace directo a la invitación de Prueba Interna / Play Store cuando esté aprobada).
