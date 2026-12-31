# Especificación Funcional y de Producto: Convoy (Control de Caja + Radio en Ruta)

Este documento unifica el **contexto de negocio**, los **requisitos funcionales** y los **mockups** definidos para **Convoy**, integrados sobre el sistema visual descrito en [WAZE_VISUAL_IDENTITY.md](WAZE_VISUAL_IDENTITY.md) y las reglas de interfaz de [UI_CONVENTIONS.md](UI_CONVENTIONS.md).

---

## 1. Propósito y Contexto de Negocio

### 1.1. Problema Central
La función principal de **Convoy** es permitir que la **administradora del convoy (Central)** lleve en tiempo real las cuentas de **ingresos, gastos y dinero a bordo** de cada conductor (**Móvil N**, vehículos tipo **tractomula**), conservando los **soportes fotográficos (facturas)** necesarios para la **declaración de renta**.

Las capacidades sociales y de conducción (mapa estilo Waze, avatares de tractomulas, lugares favoritos en carretera y radio Push-to-Talk) son los atractivos diseñados para lograr una **adopción amigable y diaria** por parte de los conductores.

### 1.2. Actores del Sistema

| Actor | Plataforma Principal | Rol en el Negocio |
| :--- | :--- | :--- |
| **Conductor (`Móvil N`)** | App Android (Celular + Android Auto en consola) | Registra viajes, anticipos, ingresos y gastos en ruta con foto de factura; consulta su dinero a bordo; marca sitios útiles y usa la radio PTT. |
| **Administradora (`Central`)** | Web App / PWA de Despacho y Conciliación | Supervisa el dinero a bordo y gastos de cada tractomula en tiempo real, registra giros/reposiciones cuando un móvil se queda sin efectivo, liquida/cierra viajes y descarga soportes de facturas para declaración de renta. |

### 1.3. Ciclo Financiero de un Viaje

```mermaid
flowchart TD
    A["1. Contratación / Programar Viaje"] --> B["Conductor recibe ANTICIPO (+Ingreso a bordo)"]
    A --> C["Cliente transfiere SALDO restante directo a Central"]
    B --> D["2. Viaje en Curso: Gastos en Ruta"]
    D -->|"Alojamiento, comida, combustible, mantenimiento + foto factura"| E["Disminuye Dinero a Bordo (-Gasto)"]
    E --> F{"¿Se quedó sin dinero a bordo?"}
    F -->|"Sí"| G["Central gira dinero al conductor (+Ingreso / Reposición)"]
    G --> D
    F -->|"No"| H["3. Cierre / Liquidación del Viaje"]
    H --> I["Cruce de cuentas: excedente se entrega a Central"]
    I --> J["Central consolida facturas soporte para Declaración de Renta"]
```

### 1.4. Reglas de Cálculo de Caja

* **Moneda por defecto:** Pesos Colombianos (`COP`), formato con separador de miles por punto (ej. `$5.687.000`).
* **Fórmula del viaje en curso:**
  $$\text{Dinero a bordo} = \text{Saldo inicial / traslados} + \sum \text{Ingresos del viaje} - \sum \text{Gastos del viaje}$$
* **Total gastado en el viaje en curso:** $\sum \text{Gastos del viaje activo}$.
* **Estados de viaje:**
  1. `PROGRAMADO` (creado desde *Programar un viaje*: origen, destino, cliente/valor flete pactado, anticipo inicial).
  2. `EN_CURSO` (viaje activo al que se asocian los ingresos y gastos corrientes).
  3. `POR_LIQUIDAR` / `CERRADO` (cruce final de cuentas entre `Móvil N` y `Central` con entrega del excedente o saldo a favor).

---

## 2. Arquitectura de Pantallas (Basada en los Mockups)

### 2.1. Pantalla 1: Mapa Principal (Celular)

Diseño fiel al modo nocturno de Waze (`#1C2B3B`) con los siguientes controles exactos:

| Zona | Elemento | Comportamiento |
| :--- | :--- | :--- |
| **Superior Izquierda** | Botón Menú (`☰`) | Pill/squircle oscuro (`#111317`). Abre el **Drawer Lateral** con el perfil y módulo de caja. |
| **Superior Derecha (1)** | Botón Audio / Música | Acceso rápido a controles de audio/canales. |
| **Superior Derecha (2)** | Botón Silencio (`🔇`) | Silencia / reactiva la reproducción entrante del radio PTT sin salir del mapa. |
| **Superior Derecha (3)** | Badge Contador de Sala (`99`) | Círculo oscuro (`#111317`) con número en negrita (`tabular-nums`). Muestra la cantidad de usuarios conectados en la sala actual. **Al tocarlo:** abre la lista **paginada de participantes** con sus nombres y avatar. |
| **Izquierda Inferior** | Velocímetro (`0 km/h`) | Círculo oscuro con lectura de velocidad GPS en tiempo real. |
| **Izquierda Inferior (debajo)** | Botón Centrar / Zoom (`⌖`) | Ciclo de **3 niveles de zoom** al pulsar estando centrado (`Local` ~4 cuadras / `z=18` → `Ciudad` ~20 km / `z=13` → `País / Cobertura amplia` / `z=8` en móvil y vehículo, `7.5` en web → `Local`). En móvil y vehículo inicia en `Local`; en **Central Web** inicia por defecto en **`País`** (`7.5`) para supervisar la flota. El ícono siempre anticipa el **siguiente modo** al hacer clic (edificio `ic_zoom_city` para pasar a ciudad, mundo `ic_zoom_country` para pasar al mapa amplio, mira `ic_my_location` para volver a zona local o recentrar tras mover el mapa). |
| **Bordes del Mapa** | Indicadores de Móviles Fuera de Rango | Estilo radar *Need for Speed*: cuando un vehículo del convoy queda fuera del rango visible del mapa, se dibuja un indicador de color compacto en el borde correspondiente (arriba, abajo, izquierda o derecha) en la dirección real del móvil usando el **color del avatar elegido por ese participante** (`#00D664` triángulo, `#FE5F55` mula roja, `#33CCFF` mula cian, `#FECA14` mula nocturna ámbar, `#F08000` mula naranja; pulsando en `#FE5F55` si está transmitiendo PTT). Al tocarlo, enfoca la cámara hacia ese móvil. |
| **Centro del Mapa** | Lienzo Interactivo | Soporta **zoom con dos dedos (pinch-to-zoom)**, giro con dos dedos, paneo libre, avatar elegido del conductor, otros vehículos de la sala con ondas de voz cuando hablan y **globos de lugares favoritos**. Los tiles OSM descargados se conservan en caché persistente en disco (`filesDir/map_tiles_osm`, LRU máx. 150 MB) con lectura prioritaria y fallback de tiles padre para que los *zoom out* no re-descarguen mapas ya visitados. |
| **Barra Inferior Completa** | Botón Rojo Push-to-Talk (PTT) | Botón amplio de fácil acceso en color rojo intenso (`#B91C1C` / `#FE5F55` al transmitir) con ícono de micrófono blanco centrado. Transmite audio a toda la sala mientras se mantiene presionado (o modo bloqueo/toque). Sin píldoras de texto redundantes encima (`GENERAL` / `en ruta`). |

---

### 2.2. Pantalla 2: Menú Lateral / Drawer (Perfil y Caja)

Panel deslizable oscuro (`#202124`) con botón de cierre `✕` arriba a la derecha:

1. **Cabecera de Perfil:**
   * Avatar circular con iniciales (ej. `IR`) o ícono de vehículo seleccionado.
   * Nombre del conductor (ej. `Iván Ricardo`).
   * Botón píldora `Ver perfil` (lleva a edición de nombre y selector de avatar).
2. **Opciones Principales del Menú:**
   * `Programar un viaje` — Crear o activar viaje (ruta, cliente, anticipo recibido, saldo a transferir a Central).
   * `Registrar ingreso` — Formulario de monto, descripción e imagen opcional (comprobante de anticipo o transferencia de Central).
   * `Registrar gasto` — Formulario de monto, descripción, categoría (combustible, alimentación, alojamiento, mantenimiento, peaje/otros) e **imagen de factura** (cámara o galería).
   * `Movimientos` — Vista **paginada de los últimos 10 registros** por página, con filtro por **Ingresos / Gastos / Todos**, detalle de fecha, monto, descripción y vista previa de la foto de factura.
   * `Ajustes` — Acceso a configuración de perfil, avatar, sala de convoy y servidor.
3. **Bloque Destacado de Balance General (Pie del Drawer):**
   * **Dinero a bordo:** monto grande y protagonista (ej. **`$5.687.000`**).
   * **Gastado en viaje en curso:** subtítulo/indicador complementario justo debajo (ej. `Gastado en viaje actual: $813.000`) y estado del viaje activo.

---

### 2.3. Pantalla 3: Selector de Avatar ("Icono de vehículo")

Pantalla estilo lista de Waze (encabezado `← Icono de vehículo` + `✕`, filas sobre `#202124` / `#22262D`):
* **Opción por defecto:** Triángulo / cursor direccional Convoy.
* **4 Avatares alusivos a tractomulas** (diseños vectoriales en [WAZE_VISUAL_IDENTITY.md §4.3](WAZE_VISUAL_IDENTITY.md#L139)):
  1. Mula Clásica Americana (Roja)
  2. Mula Cian Convoy
  3. Mula Nocturna (Negro / Ámbar)
  4. Mula Carga Pesada (Naranja Líder)

---

### 2.4. Flujo de Lugares Favoritos en el Mapa

* Al tocar en el mapa (o mediante botón rápido de reporte), el conductor puede crear un marcador compartido visible para toda la sala.
* **5 Categorías con globo blanco tipo Waze:**
  1. **Buen comedero** (restaurante / parador)
  2. **Buen hotel** (descanso seguro)
  3. **Buen montallantas** (llantas / pinchazos)
  4. **Buen taller** (mecánica / repuestos)
  5. **Punto de encuentro** (reagrupamiento de convoy)
* Campos del marcador: categoría, título/nombre corto, nota breve opcional (ej. *"Parqueadero amplio para tractomulas"*), coordenadas y autor.
* Al tocar un globo existente en el mapa, se muestra una tarjeta inferior con el detalle, autor y distancia.

---

### 2.5. Pantalla 4: Ajustes y Salas de Convoy

Dentro de **Ajustes**:
1. **Perfil:** editar nombre visible del conductor.
2. **Avatar:** abrir selector *Icono de vehículo* (triángulo + 4 tractomulas).
3. **Sala de Convoy:**
   * **Por defecto:** todos los usuarios entran a la **sala pública general** (`GENERAL` / `CONVOY-1`).
   * **Crear Convoy Privado:** permite crear una nueva sala privada con código/nombre propio y compartir el código con un subgrupo específico.
   * **Unirse a sala existente:** ingresar código de sala privada o volver a la sala general.
4. **Opción Avanzada:**
   * Configurar la **URL / IP del servidor** (persistente en el dispositivo, aceptando IP directa o URL `ws://` / `wss://`).

---

### 2.6. Lista de Participantes Paginada (Desde el badge `99`)

* Al tocar el número de participantes en la esquina superior derecha del mapa:
  * Se abre una hoja modal con el total conectado y la lista **paginada** de participantes (ej. 10 o 15 por página con controles Anterior / Siguiente) mostrando avatar, nombre, estado de conexión / habla y distancia aproximada.

---

### 2.7. Consola de Android Auto (Vehículo)

Por restricciones de seguridad vial de Google Car App Library (`NavigationTemplate` + `ListTemplate`):
* En la pantalla del vehículo se muestra el **mapa nocturno con los avatares de tractomulas, globos limpios de sitios de interés (`showTitle = false`) y velocímetro circular (`km/h`) junto al botón PTT** en la esquina inferior derecha.
* Todos los botones sobre el mapa son **solo íconos sin texto**:
  * **`ActionStrip` (4 botones):** Menú Convoy (`ConvoyMenuScreen`), Sitios en ruta (`CarPlacesScreen`), Silenciar/Activar radio y Lista de amigos (`PeersListScreen`).
  * **`MapActionStrip` (3 controles):** Botón primario **PTT** carmesí (`#991B1B` / `#FE5F55` al transmitir), **Centrar / Zoom 3 niveles** (`Local` `z=17` → `Ciudad` `z=13` → `País` `z=6`, actualizando el ícono dinámicamente) y **Explorar (`Action.PAN`)** con soporte de scroll, zoom táctil e indicadores de móviles fuera de rango en los bordes seguros.
* Las pantallas secundarias (`ListTemplate`, hasta 6 ítems por límite de conducción) permiten consultar resumen de caja/viaje en solo lectura, cambiar de sala de radio (`CarRoomsScreen`), centrar el mapa en amigos o sitios cercanos y silenciar el audio.
* Los formularios de **caja, cámara de facturas, creación de viajes y ajustes avanzados** permanecen en la app del **celular** (y en la **Central Web**) para no distraer durante la conducción.

---

### 2.8. Central Administradora (Web App / PWA)

Además del mapa táctico y la radio PTT que ya existen en la PWA, la Central incorpora el **Panel de Control de Caja y Flota**:
1. **Tablero de Móviles:** listado de cada conductor (`Móvil N`) con su **Dinero a bordo**, **Gastado en el viaje actual**, viaje asignado y estado de conexión.
2. **Registro de Giros / Reposiciones a Móvil:** cuando un conductor se queda sin dinero a bordo, Central registra el envío/transferencia hacia ese móvil y actualiza su saldo en tiempo real.
3. **Auditoría y Liquidación de Viaje:** vista de movimientos por móvil/viaje (ingresos, gastos, saldo esperado) y botón de **Cierre / Cruce de cuentas** registrando el excedente entregado a Central.
4. **Repositorio de Facturas y Reportes para Google Sheets:** visor y descarga de imágenes de facturas filtradas por viaje, conductor y rango de fechas, con exportación directa de **reportes en CSV / TSV listos para importar en Google Sheets** (columnas: Fecha, Móvil/Placa, Viaje, Tipo, Categoría, Descripción, Monto COP, Saldo a Bordo, URL/Soporte Factura) y descarga en ZIP para declaración de renta.
5. **Distribución directa de la App Android:** enlace visible **"Descargar la app Convoy"** para descargar `Convoy.apk` (`GET /api/app/convoy.apk`, metadatos en `GET /api/app/info`) desde `service-api/assets/convoy.apk`, generado automáticamente al compilar la variante `mobile` con Gradle.

---

## 3. Requerimientos Técnicos y Arquitectura Propuesta

> [!IMPORTANT]
> Actualmente el servidor Node.js (`RoomManager.js`, `TelemetryService.js`, `VoiceRelayService.js`) opera **100% en memoria**. Para soportar viajes, saldos de caja, lugares favoritos compartidos y fotos de facturas para declaración de renta, será necesario incorporar **persistencia real**.

### 3.1. Entidades de Datos Principales

| Entidad | Campos Clave |
| :--- | :--- |
| **`DriverProfile`** | `driverId`, `name`, `avatarId` (`triangle`, `truck_red`, `truck_cyan`, `truck_dark`, `truck_orange`), `role` (`DRIVER` \| `CENTRAL`). |
| **`Trip`** | `tripId`, `driverId`, `origin`, `destination`, `freightTotal`, `advanceAmount`, `centralTransferAmount`, `status` (`SCHEDULED` \| `ACTIVE` \| `CLOSED`), `startedAt`, `closedAt`, `settlementDiff`. |
| **`CashMovement`** | `movementId`, `tripId`, `driverId`, `type` (`INCOME` \| `EXPENSE`), `category` (`ADVANCE`, `CENTRAL_TOPUP`, `FUEL`, `FOOD`, `LODGING`, `MAINTENANCE`, `TOLL`, `PARKING`, `WASH`, `LOADING`, `QUEUEING`, `TIRES`, `COMMISSION`, `OTHER`), `amount`, `description`, `receiptImageUrl`, `createdAt`, `createdBy` (`DRIVER` \| `CENTRAL`). |
| **`FavoritePlace`** | `placeId`, `roomId`, `category` (`FOOD` \| `HOTEL` \| `TIRE_SHOP` \| `WORKSHOP` \| `MEETING_POINT`), `title`, `note`, `lat`, `lng`, `createdBy`, `createdAt`. |
| **`Room`** | `roomId`, `name`, `isPublic`, `createdBy`, `participants[]`. |

### 3.2. Persistencia y Sincronización
1. **Base de datos en el servidor:** SQLite (`better-sqlite3` o `sqlite3`) para cero configuración externa y respaldo en un solo archivo, almacenando viajes, movimientos y lugares favoritos.
2. **Almacenamiento de facturas (imágenes):** subida vía `POST /api/receipts` (multipart o base64 comprimido en JPEG/WebP ≤ 1 MB) guardadas en disco en carpeta dedicada (`service-api/data/receipts/{driverId}/{tripId}/...`) servidas de forma segura para auditoría tributaria.
3. **Sincronización en tiempo real + Offline-first en el móvil:**
   * Los movimientos registrados sin señal en carretera se guardan en cola local en el celular (SQLite/Room) y se sincronizan automáticamente con la Central al recuperar datos móviles (`NetworkCallback`).
   * Cada ingreso, gasto o giro de Central emite un evento WebSocket para refrescar el saldo al instante en el móvil y en la pantalla de Central.
4. **APIs paginadas y distribución:**
   * `GET /api/movements?driverId=...&type=ALL|INCOME|EXPENSE&page=1&limit=10` (últimos 10 paginados).
   * `GET /api/rooms/:roomId/participants?page=1&limit=15` (participantes paginados).
   * `GET /api/places?roomId=...` y `POST /api/places` (globos compartidos en mapa).
   * `GET /api/app/info` y `GET /api/app/convoy.apk` (disponibilidad y descarga del APK móvil compilado en `service-api/assets/convoy.apk`).

---

## 4. Decisiones Confirmadas y Hoja de Ruta

### 4.1. Reglas de Negocio Confirmadas
1. **Privacidad de caja:** cada conductor (`Móvil N`) ve únicamente **su propia caja, viajes y movimientos**; la **Central** tiene visibilidad total de toda la flota, saldos, liquidaciones y soportes.
2. **Globos de sitios de interés:** los marcadores (*Buen comedero*, *Buen hotel*, *Buen montallantas*, *Buen taller*, *Punto de encuentro*) son **globales para todos los usuarios** de Convoy (visibles aunque estén en salas distintas).
3. **Identificación del conductor:** acceso/vinculación persistente mediante **Placa del vehículo** o **PIN** (cualquiera de los dos), para conservar su caja, historial de viajes y facturas aunque cambie de dispositivo.
4. **Reportes en Central:** la Central Web incluirá el mapa en vivo, el tablero de cuentas por móvil/viaje y exportación de reportes compatibles con **Google Sheets** (CSV/TSV estructurado).

### 4.2. Orden de Implementación Aprobado
* **Fase 1 (Base Visual Waze + Mapa + Avatares + Salas + Globos) — ✅ Implementada:**
  * Nueva UI móvil fiel al mockup Waze Dark (`☰` menú principal a 100% ancho y `0dp` arriba, audio/mute/contador de participantes paginados, velocímetro, `⌖`, zoom con dos dedos, píldora de sala `GENERAL`, barra roja inferior PTT con micrófono blanco).
  * Todas las hojas y submenús estandarizados en [UI_CONVENTIONS.md](UI_CONVENTIONS.md) (`WazeSheetHelper.kt`, `100%` ancho, `0dp` arriba, bordes `24dp`, copy conciso).
  * Selector de avatar (*triángulo por defecto + 4 tractomulas* vectoriales) e ícono de app **Convoy** (tractomula frontal Waze).
  * Identificación por **Placa o PIN**, sala pública `GENERAL` por defecto + `Crear Convoy Privado` + ajuste avanzado de URL del servidor.
  * Globos de sitios de interés globales (5 categorías con íconos estilo casa Waze).
* **Fase 2 (Módulo de Caja, Viajes, Facturas, Central Web en Vite + D3 v7 y Exportación a Google Sheets) — ✅ Implementada:**
  * Persistencia en SQLite (`node:sqlite` en `service-api/data/convoy.db`), almacenamiento de fotos de facturas (`ReceiptStorage.js`) y cola offline-first en SQLite del móvil (`ConvoyLocalLedger.kt` + `ConvoyCashClient.kt`) con idempotencia por `clientTempId`.
  * Flujos completos de *Programar viaje*, *Registrar ingreso*, *Registrar gasto* (cámara con `FileProvider` o galería), *Movimientos* paginados de a 10 y *Dinero a bordo / Gastado en viaje* usando `WazeSheetHelper`.
  * **Central Web App (Vite + D3 v7 en `central-web/`):** mapa en vivo con globos y avatares sincronizados, botón PTT idéntico al móvil, tablero de flota/cajas (`+ Girar`, `+ Viaje`, `Liquidar`), visor de facturas, gráficas D3 por conductor (*Gasto respecto al tiempo* con banda gris de predicción y *Top categorías*) y **exportación CSV/TSV lista para Google Sheets** (`GET /api/central/export`).
* **Fase 3 (Expansión Contable y de Flota: DIAN Dual, Manifiestos, Mantenimiento, OCR y Cartera) — 📋 Especificada en [ACCOUNTING_AND_FLEET_EXPANSION_SPEC.md](ACCOUNTING_AND_FLEET_EXPANSION_SPEC.md):**
  * **Espacios y Cajas Duales (`OWNER_A` / `OWNER_B`):** separación estricta entre **gastos tributarios DIAN** (con `NIT`, soporte PDF/foto y anti-duplicados) y **movimientos bancarios / anticipos / cuotas de crédito**.
  * **Exportación fiel a hojas operativas:** libro multi-hoja `<AÑO> GASTOS.xlsx` (pestañas por categoría con subtablas por proveedor/NIT y `OTRAS EDS`) y matriz por vehículo `<AÑO> <PLACA>.xlsx` (27 columnas `NO`..`SALDO TOTAL`, incluyendo `MANIFIESTO`, `RETEFUENTE`, `RETEICA` y 11 columnas de gastos).
  * **Módulos operativos:** vencimientos y mantenimiento por placa (`SOAT`, tecnomecánica, seguro, filtros, llantas), **lectura automática (OCR)** de cuentas de conductores en 7 pasos, directorio único de **transportadoras** con alerta de mora a 1 mes, y control de **obligaciones financieras**.
