# Convoy - Radio PTT, Mapa en Ruta y Caja de Tractomulas

> [!TIP]
> **Documentación principal actualizada:** consulta **[specs/README.md](file:///Users/Ivan/DV/android-auto/specs/README.md)** (contexto de negocio e índice maestro) y **[specs/TESTING_AND_OPERATIONS.md](file:///Users/Ivan/DV/android-auto/specs/TESTING_AND_OPERATIONS.md)** (compilación `mobile`/`automotive`, Vite + D3 v7, Android Automotive OS, DHU y Samsung).

**Convoy** es una plataforma para flotas de tractomulas (`Móvil N` ↔ `Central`) compuesta por app móvil Android, proyección vehicular (**Android Auto** y **Android Automotive OS**), servidor Node.js con SQLite (`node:sqlite`) y **Central Web / PWA** construida con **Vite + D3 v7**.

Permite:
1. **Visualizar a tus amigos en el mapa en tiempo real** en la pantalla del vehículo con un tema automotriz oscuro de alto contraste, conos de orientación, velocímetro y etiquetas de convoy.
2. **Comunicación por radio Push-to-Talk (PTT) efímera**: Transmite mensajes de voz instantáneos con un solo toque desde los controles táctiles de la consola del auto o el volante, con efectos de sonido de radio CB (Roger beep) y gestión automática de Audio Focus (atenúa la música del coche al transmitir o recibir). Los mensajes son 100% efímeros: se reproducen en memoria y se descartan de inmediato.

---

## 🚘 Arquitectura para Android Auto

La aplicación está construida sobre la biblioteca oficial **Android for Cars App Library** (`androidx.car.app:app:1.4.0`):

- **`ConvoyCarAppService`** (`CarAppService`): Servicio de fondo registrado en el `AndroidManifest.xml` con categoría `androidx.car.app.category.NAVIGATION`. Permite a Android Auto y Android Automotive OS descubrir y lanzar la app en el vehículo.
- **`ConvoySession`** (`Session`): Gestiona el ciclo de vida de la sesión del automóvil y crea la pantalla inicial.
- **`CarMapScreen`** (`Screen` con `NavigationTemplate`): Pantalla principal en Android Auto. Administra `ActionStrip` (4 botones solo ícono: Menú, Sitios, Audio y Amigos) y `MapActionStrip` (PTT primario carmesí `#991B1B`, Centrar y `Action.PAN`).
- **`CarSurfaceRenderer`** (`SurfaceCallback`): Motor de renderizado vectorial sobre la superficie del automóvil con soporte de scroll/escala. Dibuja mapa oscuro, anillos de radar, globos limpios (`showTitle = false`), avatares de flota con ondas PTT y velocímetro circular (`km/h`) junto al botón PTT.
- **`ConvoyMenuScreen` / `CarRoomsScreen` / `CarPlacesScreen` / `PeersListScreen`** (`ListTemplate`): Subpantallas vehiculares (máximo 6 ítems) para consultar caja/viaje en solo lectura, cambiar de sala, centrar el mapa en sitios o compañeros y controlar el audio.
- **`PttAudioManager`**: Gestor de audio que controla:
  - Grabación con `AudioRecord` (16 kHz, PCM 16-bit).
  - Reproducción instantánea con `AudioTrack` y liberación de memoria.
  - `AudioFocusRequest` con `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` para atenuar (ducking) el audio del estéreo del auto.
  - Síntesis procedural de tonos de radio (`SoundEffects.kt`: chirp de apertura y Roger beep al finalizar).
- **`ConvoyRealtimeHub`**: Centro de telemetría y red para sincronizar posiciones y audio entre los vehículos del grupo (incluye simulación integrada de trayectorias y eventos para pruebas inmediatas).
- **`MainActivity`**: Actividad para el teléfono móvil (cuando no está conectado al auto) que permite conceder permisos de micrófono y ubicación, además de probar el botón PTT táctil.

---

## 📁 Estructura del Proyecto

```
android-auto/
├── app/
│   ├── build.gradle.kts                      # Configuración de compilación y dependencias Car App
│   ├── proguard-rules.pro                   # Reglas ProGuard para Android Auto
│   └── src/main/
│       ├── AndroidManifest.xml              # Declaración de CarAppService, metadatos y permisos
│       ├── java/com/convoy/auto/
│       │   ├── ConvoyApp.kt                 # Clase Application (Singletons de Hub y Audio)
│       │   ├── car/
│       │   │   ├── ConvoyCarAppService.kt   # Servicio principal para Android Auto
│       │   │   ├── ConvoySession.kt         # Sesión automotriz
│       │   │   └── screens/
│       │   │       ├── CarMapScreen.kt      # Mapa principal + ActionStrip/MapActionStrip (solo íconos)
│       │   │       ├── ConvoyMenuScreen.kt  # Menú vehicular (perfil/caja, salas, amigos, sitios, audio)
│       │   │       ├── CarPlacesScreen.kt   # Sitios globales cercanos en ruta
│       │   │       ├── CarRoomsScreen.kt    # Selector rápido de sala de radio
│       │   │       └── PeersListScreen.kt   # Lista de amigos conectados en el convoy
│       │   ├── map/
│       │   │   ├── CarSurfaceRenderer.kt    # Renderizado en SurfaceCallback del auto
│       │   │   └── MapModels.kt             # Modelos de coordenadas y vías
│       │   ├── ptt/
│       │   │   ├── PttAudioManager.kt       # Grabación, Audio Focus del auto y reproducción
│       │   │   ├── PttAudioPacket.kt        # Modelo de paquete de audio efímero
│       │   │   └── SoundEffects.kt          # Síntesis procedural de pitidos Roger Beep
│       │   ├── network/
│       │   │   ├── ConvoyPeer.kt            # Modelo de usuario amigo en ruta
│       │   │   └── ConvoyRealtimeHub.kt     # HUB de telemetría y difusión de audio
│       │   └── phone/
│       │       └── MainActivity.kt          # App complementaria para la pantalla del móvil
│       └── res/
│           ├── drawable/                    # Vectores (micrófonos, auto convoy, etc.)
│           ├── layout/activity_main.xml     # Diseño moderno para la pantalla del teléfono
│           ├── values/                      # Strings, paleta de colores Waze dark y temas
│           └── xml/automotive_app_desc.xml  # Descriptor XML requerido por Google Automotive
├── gradle/
│   └── libs.versions.toml                   # Catálogo de versiones de Gradle
├── build.gradle.kts                         # Build script raíz
├── settings.gradle.kts                      # Configuración de módulos
└── README.md
```

---

## 🚀 Cómo abrir y compilar en Android Studio

1. Abre **Android Studio** (versión Hedgehog, Iguana, Jellyfish o posterior).
2. Selecciona **File > Open...** y elige la carpeta `/Users/Ivan/DV/android-auto`.
3. Espera a que Gradle sincronice las dependencias del catálogo `libs.versions.toml`.
4. Conecta tu teléfono Android o inicia un emulador.
5. Presiona **Run ▶** para instalar la app en el dispositivo.
6. En la pantalla del teléfono, pulsa en **"Conceder Permisos"** para habilitar Ubicación y Micrófono.

---

## 🖥️ Cómo probar en Android Auto con el emulador oficial (DHU)

Google ofrece el **Desktop Head Unit (DHU)**, un simulador oficial que emula la pantalla táctil del vehículo en tu computadora Mac o Windows:

### 1. Instalar el DHU en Android Studio o Homebrew
- En Android Studio: **Tools > SDK Manager > SDK Tools** y marca **Android Auto Desktop Head Unit Emulator** (o con Homebrew `android-commandlinetools`, donde queda en `/opt/homebrew/share/android-commandlinetools/extras/google/auto/desktop-head-unit`).

### 2. Conectar por USB directo (`-u`, recomendado) o por ADB (`tcp:5277`)

#### Opción A: Script automático en macOS (`./run-dhu.sh`)
Conecta tu teléfono por USB (pantalla desbloqueada) y ejecuta:
```bash
./run-dhu.sh
```
- Si detecta tu teléfono en `adb devices`, usa modo **ADB (`tcp:5277`)**.
- Si no hay teléfono en ADB, usa modo **USB directo (`-u` / AOAPv2)** sin requerir depuración USB ni iniciar manualmente el servidor en el teléfono.
- Puedes forzar cualquiera de los dos con `./run-dhu.sh --usb` o `./run-dhu.sh --adb [serial]`.

#### Opción B: Comandos manuales en macOS
- **USB directo (`-u`, sin ADB):**
  ```bash
  /opt/homebrew/share/android-commandlinetools/extras/google/auto/desktop-head-unit \
    -u \
    -c /opt/homebrew/share/android-commandlinetools/extras/google/auto/config/default.ini
  ```
- **Por ADB (`tcp:5277`):**
  1. En tu teléfono Android, ve a **Ajustes > Android Auto**, toca **Versión** **10 veces seguidas** para activar el Modo Desarrollador, abre `⋮` y pulsa **Iniciar servidor de la unidad principal**.
  2. Redirige el puerto y abre el DHU (con `-s <serial>` si también hay un emulador abierto):
     ```bash
     adb forward tcp:5277 tcp:5277
     /opt/homebrew/share/android-commandlinetools/extras/google/auto/desktop-head-unit \
       -c /opt/homebrew/share/android-commandlinetools/extras/google/auto/config/default.ini
     ```

### 3. ¡Listo!
Verás aparecer la consola del automóvil de Android Auto en tu pantalla. En el lanzador de apps encontrarás el ícono de **Convoy**.
Al abrirla:
- Verás el mapa estilo nocturno con tu vehículo en el centro.
- Verás a tus compañeros en ruta con sus nombres, velocidades y distancias.
- Verás el botón superior **Push to Talk**: púlsalo para hablar por la radio efímera y escuchar el tono Roger beep al soltarlo.
