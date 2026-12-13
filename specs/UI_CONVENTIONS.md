# Convenciones de UI, Menús y Extensibilidad: Convoy

Este documento define las **reglas obligatorias de interfaz, alineación, textos y componentes** para todas las pantallas, menús y submenús de **Convoy**, de modo que cualquier funcionalidad futura (Fase 2: Caja, Viajes, Facturas, etc.) mantenga exactamente la misma experiencia Waze.

---

## 1. Identidad del Producto

| Atributo | Valor Oficial | Nota |
| :--- | :--- | :--- |
| **Nombre visible (`app_name`, `car_app_name`)** | **`Convoy`** | Nunca usar *Convoy Radio* ni *Convoy Auto* en textos visibles o lanzadores. |
| **Identificador técnico (`applicationId`)** | `com.convoy.radio` | Evita colisión/bloqueo en caché de Android Auto con el antiguo `com.convoy.auto`. |
| **Flavors Gradle (`formFactor`)** | `mobile` \| `automotive` | `mobile`: celular + Android Auto (`app-projected`). `automotive`: consola Android Automotive OS (`app-automotive` + `CarAppActivity`). |

---

## 2. Reglas de Menús, Submenús y Modales

Todos los menús principales, submenús y modales en la app Android deben cumplir estas 5 reglas sin excepción:

1. **Ancho completo (`100%` / `MATCH_PARENT`):**
   * Ocupan todo el ancho de la pantalla de borde a borde, sin márgenes laterales.
   * **Prohibido** usar `DrawerLayout` (fuerza un margen derecho de `64dp`).
   * **Prohibido** usar `AlertDialog` estándar (renderiza tarjetas estrechas con fondo claro).
2. **Alineación superior a `0dp`:**
   * Todos los menús y submenús nacen pegados a `0dp` debajo de la barra de estado (`statusBarColor = #202124`), extendiéndose hacia abajo hasta cubrir toda la altura (`MATCH_PARENT × MATCH_PARENT`).
   * Nunca deben flotar en la parte inferior ni dejar una franja del mapa visible arriba cuando tengan pocos ítems.
3. **Bordes superiores redondeados (`24dp`) y fondo `#202124`:**
   * Superficie de fondo `@drawable/bg_waze_sheet` (`#202124` con `topLeftRadius="24dp"` y `topRightRadius="24dp"`).
4. **Cabecera unificada Waze:**
   * En submenús y hojas secundarias: **`[←]  Título  [✕]`**.
   * En el menú principal (`☰`): botón **`[✕]`** arriba a la derecha.
5. **Controles internos y scroll en horizontal:**
   * Todo menú y submenú debe ser **desplazable verticalmente** (`ScrollView` con `fillViewport="true"` y `layout_weight="1"`) debajo de su cabecera fija para garantizar acceso completo en orientación horizontal (*landscape*).
   * Inputs: `@drawable/bg_waze_input` (`#22262D`, radio `14dp`, borde `1dp` `#2E3440`, texto blanco, hint `#6B7280`).
   * Divisores: `1dp` en `#2E3440`.
   * Botones de acción: píldora completa (`cornerRadius = 26dp`, altura `50dp`, `isAllCaps = false`, fuente negrita `15sp`).

---

## 3. Reglas de Minimalismo, Botones Solo-Ícono y Microtexto

La interfaz en cabina y en la ventana principal exige **cero ruido visual**, inspirada en el mapa limpio de Waze:

1. **Preferencia obligatoria de botones solo con ícono:** Todo botón o control nuevo agregado a barras superiores (`#top-bar`), controles flotantes sobre el mapa o barras de acción (`ActionStrip`) debe renderizarse **únicamente con su ícono** (sin etiquetas de texto al lado como `"Descargar la app Convoy"`, `"Cuentas"` o `"Instalar"`). Siempre incluir `title` + `aria-label` (Web) o `contentDescription` (Android) para accesibilidad y tooltip.
2. **Los 3 estilos aprobados de botón solo-ícono (`40×40` en Web / `48×48dp` en Android):**
   * **Squircle acentuado:** cuadrado redondeado (`border-radius: 10px`–`12px`) con fondo tintado suave, borde de acento e ícono en el color semántico (ej. verde `#00D664` para descargar/instalar, cian `#33CCFF` para cuentas).
   * **Squircle neutro oscuro:** cuadrado redondeado sobre superficie oscura (`rgba(255,255,255,0.06)` / `#22262D`), borde `#2E3440` e ícono blanco `#FFFFFF`.
   * **Ícono limpio sin marco (*ghost / borderless*):** solo el glifo blanco `#FFFFFF` sobre fondo transparente sin borde (ideal para cerrar, volver o acciones secundarias limpias).
3. **Copy conciso donde sí aplique texto:** Reservar texto únicamente para títulos de diálogo, filas de menú, pestañas, botones de envío dentro de formularios y píldoras de estado mínimas, evitando explicaciones redundantes entre paréntesis:

| Contexto | ✅ Forma Aprobada | ❌ Evitar |
| :--- | :--- | :--- |
| **Lienzo principal móvil** | Solo íconos flotantes y velocímetro (sin píldoras `GENERAL` ni `GENERAL • N en ruta`) | Píldoras de estado o sala sobre el mapa o sobre el PTT |
| **Botón guardar formularios** | `Guardar` | `Guardar y Conectar` |
| **Botón sala por defecto** | `Sala Pública` | `Usar Sala Pública (GENERAL)` |
| **Botón nueva sala privada** | `Crear Convoy Privado` | `Crear Convoy Privado (nueva sala)` |
| **Subtítulo gasto en menú** | `Gastado en viaje: $0` | `Gastado en viaje: $0 (Fase 2)` |

---

## 4. Cómo Extender a Futuras Funcionalidades (Guía de Desarrollo)

Toda nueva pantalla o flujo de **Fase 2** (*Programar un viaje*, *Registrar ingreso*, *Registrar gasto*, *Movimientos* paginados, *Detalle de factura*) debe implementarse reutilizando **[WazeSheetHelper.kt](file:///Users/Ivan/DV/android-auto/app/src/main/java/com/convoy/auto/phone/WazeSheetHelper.kt)**:

1. Abrir el contenedor con `WazeSheetHelper.show(context, title, showBack = true, onBack = { ... })` — garantiza automáticamente `0dp` arriba, `100%` ancho, `24dp` bordes superiores y cabecera `[←] Título [✕]`.
2. Construir formularios únicamente con los helpers compartidos:
   * `WazeSheetHelper.label(context, "...")`
   * `WazeSheetHelper.input(context, "hint", value, inputType)`
   * `WazeSheetHelper.pillButton(context, "Acción", bgColorRes, textColorRes) { ... }`
   * `WazeSheetHelper.divider(context)`
3. Al navegar desde el menú principal (`☰`) hacia una subpantalla y pulsar `←`, usar `onBack = { openSideMenu() }` para mantener continuidad natural.
4. En la barra de estado y navegación de todo diálogo nuevo usar el tema `R.style.Theme_ConvoyAuto_WazeSheet` ([themes.xml](file:///Users/Ivan/DV/android-auto/app/src/main/res/values/themes.xml)).
5. En Kotlin (`app/build.gradle.kts`), mantener `freeCompilerArgs += listOf("-Xjvm-default=all")` para compilar métodos por defecto de interfaces (`HubListener`) sin riesgo de `AbstractMethodError` en compilaciones incrementales.

---

## 5. Convenciones de Central Web / PWA (Vite)

Para conservar paridad visual 1:1 entre la app del celular y Central Web:

1. **Ícono único de marca:** el logo oficial de **Convoy** (tractomula frontal Waze) aparece **únicamente en la barra superior** (`Convoy • Central`). Las vistas secundarias (ej. *Cuentas y Facturas*) no deben repetir el logo.
2. **Botón Push-to-Talk idéntico al móvil:** barra roja carmesí (`#991B1B` en reposo, `#B91C1C` al transmitir, `border-radius: 18px`, ancho completo) con **solo el micrófono blanco sólido centrado** (`#FFFFFF`), sin texto ni tinte cian.
3. **Globos del mapa y avatares sincronizados:**
   * Los 5 globos globales usan las categorías de servidor (`FOOD`, `HOTEL`, `TIRE_SHOP`, `WORKSHOP`, `MEETING_POINT`) renderizados solo con la gota SVG limpia sobre el mapa (sin tarjetas flotantes tapando calles; el detalle abre al tocarlo).
   * Los 5 avatares de vehículo (`triangle`, `truck_red`, `truck_cyan`, `truck_dark`, `truck_orange`) se dibujan en vector idéntico al móvil en mapa, lista lateral, tabla de flota y selector de gráficas.
4. **Separación de roles en flota:** los clientes con rol `CENTRAL` (`central_*`) nunca deben mostrarse como vehículos dentro de *Flota y cajas*.
5. **Barra superior y lienzo limpios sin ruido visual:** Central Web mantiene toda la barra superior (`.top-actions`) con botones **solo-ícono** (`#btn-download-apk`, `#btn-audio-toggle`, `#btn-accounts`, `#btn-pwa-install`, `#drawer-toggle`, `#btn-settings`) sin etiquetas de texto visibles (`title` y `aria-label` para tooltip), y solo un punto compacto `#conn-status` (sin píldoras `EN LÍNEA` / `SALA GENERAL`, sin tarjetas `VELOCIDAD` / `COORDENADAS` sobre el mapa, sin banner `"Canal listo • Sala ..."` sobre el PTT y sin encabezado redundante `"Vehículos en Convoy"` en el panel lateral). El enlace de descarga del APK apunta a `/api/app/convoy.apk` tanto en `#btn-download-apk` como en `#drawer-download-apk`. Todas las rutas HTTP/WS se resuelven desde un punto único ([config.js](file:///Users/Ivan/DV/android-auto/central-web/src/config.js)) usando rutas relativas al origen actual por defecto.

---

## 6. Convenciones de Android Auto / AAOS (`NavigationTemplate`)

Para mantener la pantalla del vehículo limpia, legible en movimiento y conforme a Google Car App Library:

1. **Botones solo con ícono en mapa ([CarMapScreen.kt](file:///Users/Ivan/DV/android-auto/app/src/main/java/com/convoy/auto/car/screens/CarMapScreen.kt)):**
   * `ActionStrip` (4 acciones sin título): Menú (`ic_menu`), Sitios (`ic_place_pin`), Silenciar/Activar audio (`ic_volume_on` / `ic_volume_off`) y Amigos (`ic_group_peers`).
   * `MapActionStrip` (3 controles sin título): botón primario **PTT** (`FLAG_PRIMARY | FLAG_IS_PERSISTENT`, fondo `#991B1B` / `#FE5F55` al transmitir), Centrar / Zoom 3 niveles cuyo ícono anticipa el siguiente modo (`ic_zoom_city` → `ic_zoom_country` → `ic_my_location`) y `Action.PAN`.
2. **Lienzo limpio sin textos flotantes innecesarios ([CarSurfaceRenderer.kt](file:///Users/Ivan/DV/android-auto/app/src/main/java/com/convoy/auto/map/CarSurfaceRenderer.kt)):**
   * Globos de sitios globales dibujados con `showTitle = false` (sin recuadros tapando calles).
   * Sin tarjetas de texto superior (`CONVOY ACTIVO`) ni etiqueta `"Tú"` bajo el vehículo propio.
   * Indicadores compactos de color en el borde exterior del lienzo (`0..surfaceWidth × 0..surfaceHeight`) cuando algún compañero está fuera del área visible, sin etiquetas de texto invasivas ni saltos al ocultar/mostrar controles.
   * Velocímetro circular (`0 km/h`) posicionado en la esquina inferior derecha junto a `MapActionStrip`, respetando `stableArea ?: visibleArea`.
3. **Subpantallas `ListTemplate` seguras en conducción:**
   * `ConvoyMenuScreen`, `CarRoomsScreen`, `CarPlacesScreen` y `PeersListScreen` limitan sus listas a un máximo de 6 ítems ordenados por distancia.
