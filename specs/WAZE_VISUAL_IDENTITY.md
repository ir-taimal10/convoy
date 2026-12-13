# Identidad Visual Oficial de Waze Aplicada a Convoy

Este documento consolida la investigación sobre el sistema de identidad gráfica de **Waze** (rediseño **"Block by Block"** desarrollado junto a Pentagram y su sistema **Dark Mode** para conducción) adaptado como guía visual única para **Convoy** (app móvil, Android Auto y Central Web/PWA).

---

## 1. Principios de Diseño ("Block by Block")

La identidad gráfica de Waze se aleja de los estilos corporativos rígidos para priorizar **legibilidad instantánea en movimiento** y **adopción amigable**:

1. **Modularidad urbana ("Block by Block"):** tarjetas y paneles organizados como bloques limpios sobre una grilla urbana oscura, con jerarquía visual inmediata.
2. **Geometría orgánica y táctil:** uso intensivo de formas **píldora (`rounded-full`)** para botones y badges, y esquinas muy redondeadas (**`squircle` / `20px–28px`**) para drawers, modales y tarjetas flotantes.
3. **Alto contraste en cabina (Dark-First):** superficies carbón/pizarra oscuras para evitar deslumbramiento nocturno, combinadas con acentos neón saturados (cian eléctrico, verde esmeralda, rojo coral, amarillo sol) para acciones críticas.
4. **Ilustración vectorial plana (*Flat Vector*):** trazos limpios (`stroke-linecap="round"`, `stroke-linejoin="round"`), colores planos y sombras sutiles de elevación sin fotorrealismo innecesario.

---

## 2. Paleta de Colores Oficial y Adaptación Convoy

### 2.1. Colores Primarios y de Marca (Waze Core)

| Token CSS / Android | Nombre | Hex | Uso en Convoy |
| :--- | :--- | :--- | :--- |
| `--waze-cyan` | **Waze Cyan** | `#33CCFF` | Color insignia de marca, botón primario de acción, resaltado de ruta activa, borde/fondo de ícono principal y badges de navegación. |
| `--waze-cyan-deep` | **Waze Blue Deep** | `#0099FF` | Gradientes de botones primarios, círculo base de ícono de tractomula, enlaces activos. |
| `--waze-charcoal` | **Dark Charcoal (UI Base)** | `#202124` | Fondo principal del Drawer lateral, modales, hojas inferiores (*Bottom Sheets*) y pantallas de formularios/ajustes. |
| `--waze-slate` | **Dark Slate (Superficies)** | `#22262D` | Tarjetas elevadas, filas de listas (movimientos, participantes, avatares), inputs y contenedores secundarios. |
| `--waze-elevated` | **Elevated Control** | `#111317` | Botones flotantes circulares/cuadrados sobre el mapa (`☰`, `🔇`, `⌖`, `99`, velocímetro, píldora de calle). |

### 2.2. Paleta de Mapa Nocturno (Waze Night Map)

| Token | Nombre | Hex | Uso en el Lienzo del Mapa |
| :--- | :--- | :--- | :--- |
| `--map-bg` | **Asphalt Base** | `#1C2B3B` | Fondo de manzanas y terreno urbano nocturno. |
| `--map-road-local` | **Local Street** | `#2A3B4C` | Calles locales y secundarias. |
| `--map-road-arterial` | **Arterial Road** | `#374A67` | Avenidas y carreteras principales. |
| `--map-road-highway` | **Highway Core** | `#475D7F` | Autopistas / troncales nacionales. |
| `--map-park` | **Night Park** | `#1B4332` | Parques, reservas y zonas verdes. |
| `--map-water` | **Night Water** | `#0E324C` | Ríos, embalses y cuerpos de agua. |
| `--map-label` | **Street Label** | `#CBD5E1` | Etiquetas de calles y barrios (con halo `#0F172A` para legibilidad). |

### 2.3. Paleta Semántica, Alertas y Contexto Financiero

| Token | Nombre | Hex | Uso en Convoy |
| :--- | :--- | :--- | :--- |
| `--ptt-crimson` | **PTT Crimson / Alert** | `#B91C1C` / `#FE5F55` | **Botón inferior Push-to-Talk** (reposo en `#991B1B`/`#B91C1C` con alto contraste y pulso `#FE5F55` al transmitir), alertas de saldo crítico/negativo. |
| `--waze-green` | **Meadow Green** | `#00D664` | **Dinero a bordo / Ingresos**, estado "En Línea", cursor activo de navegación, anillos de voz recibida. |
| `--waze-yellow` | **Waze Sunshine** | `#FECA14` | Advertencias, saldo bajo de viaje, categoría *Buen Comedero*, detalle de luces/cabina en tractomulas. |
| `--waze-orange` | **Warning Orange** | `#F08000` | Gastos registrados en ruta, categoría *Buen Taller* / *Montallantas*, cabinas de tractomula. |
| `--waze-purple` | **Convoy Purple** | `#9D4EDD` | Convoy privado (salas privadas), categoría *Buen Hotel* / descanso. |
| `--text-primary` | **Pure White** | `#FFFFFF` | Títulos, montos principales (`$5.687.000`), lectura de velocidad (`0 km/h`). |
| `--text-secondary` | **Muted Slate** | `#9CA3AF` | Descripciones, fechas, subtítulos y etiquetas de formulario. |
| `--border-subtle` | **Hairline Dark** | `#2E3440` | Divisores entre ítems del menú, listas de vehículos y tarjetas. |

---

## 3. Tipografía

### 3.1. Familia Tipográfica Oficial y Alternativas Open-Source

| Nivel | Fuente Original Waze | Alternativa Recomendada (Web / Android) | Motivo |
| :--- | :--- | :--- | :--- |
| **Logotipo / Display** | **Waze Boing** *(custom A2 Type, propietaria)* | **Rubik** o **Nunito** (`700–900`) | Esquinas redondeadas, amigables y geométricas que replican el carácter de *Boing* con licencia libre (Google Fonts / TTF embebible en Android). |
| **UI / Lectura rápida** | **Google Sans** / *Gotham Rounded* | **Inter** o **Plus Jakarta Sans** + `Roboto` nativo en Android | Máxima legibilidad en pantallas móviles y consolas automotrices a distancia. |
| **Cifras / Dinero / Velocidad** | Numérica tabular | `font-variant-numeric: tabular-nums` | Evita que los dígitos salten al actualizar velocidad (`km/h`), contador (`99`) o montos (`$5.687.000`). |

### 3.2. Escala Tipográfica

| Rol | Tamaño | Peso | Uso |
| :--- | :--- | :--- | :--- |
| **Balance Hero** | `28sp / 28px` | `800 (ExtraBold)` | `Dinero a bordo: $5.687.000` en el drawer y resumen de caja. |
| **Velocímetro / Contador** | `22sp / 22px` | `800 (ExtraBold)` | `0 km/h`, contador de sala `99`. |
| **Título de Pantalla / Modal** | `18sp–20sp` | `700 (Bold)` | Nombre del conductor (`Iván Ricardo`), encabezados de drawer (`Icono de vehículo`). |
| **Ítem de Menú / Lista** | `15sp–16sp` | `500–600` | `Registrar ingreso`, `Registrar gasto`, `Movimientos`, `Ajustes`. |
| **Badges / Píldoras / Etiquetas** | `12sp–13sp` | `600–700` | `Calle 42`, `Ver perfil`, unidades `km/h`, subtítulos de factura. |

---

## 4. Sistema de SVGs e Iconografía

Todos los íconos de Convoy deben construirse en **SVG vectorial plano** sobre grilla cuadrada (`24x24` para UI y `48x48` / `64x64` para mapa y avatares), sin imágenes rasterizadas borrosas.

### 4.1. Ícono Principal de la App (Tractomula Armonizada con Paleta Waze)

Responde al concepto solicitado de tractomula vista de frente dentro de un círculo azul vibrante, armonizado con `#33CCFF` → `#0099FF`, cabina `#F08000` / `#FECA14` y detalles oscuros `#1E293B`:

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 128" width="110" height="110">
  <defs>
    <linearGradient id="wazeBg" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#33CCFF"/>
      <stop offset="100%" stop-color="#0088EE"/>
    </linearGradient>
  </defs>
  <circle cx="64" cy="64" r="60" fill="url(#wazeBg)" stroke="#FFFFFF" stroke-width="4"/>
  <!-- Espejos laterales -->
  <rect x="21" y="46" width="7" height="20" rx="3.5" fill="#1E293B"/>
  <rect x="100" y="46" width="7" height="20" rx="3.5" fill="#1E293B"/>
  <!-- Techo aerodinámico -->
  <path d="M40 24 C40 19, 88 19, 88 24 L92 38 L36 38 Z" fill="#FECA14" stroke="#1E293B" stroke-width="3"/>
  <!-- Cabina principal -->
  <rect x="31" y="36" width="66" height="52" rx="12" fill="#F08000" stroke="#1E293B" stroke-width="3.5"/>
  <!-- Parabrisas -->
  <rect x="37" y="42" width="54" height="20" rx="6" fill="#1E293B"/>
  <path d="M41 46 L55 46 L46 58 L41 58 Z" fill="#33CCFF" opacity="0.35"/>
  <!-- Parrilla frontal -->
  <rect x="44" y="67" width="40" height="15" rx="4" fill="#22262D" stroke="#1E293B" stroke-width="2"/>
  <line x1="49" y1="71" x2="79" y2="71" stroke="#9CA3AF" stroke-width="2" stroke-linecap="round"/>
  <line x1="49" y1="75" x2="79" y2="75" stroke="#9CA3AF" stroke-width="2" stroke-linecap="round"/>
  <line x1="49" y1="79" x2="79" y2="79" stroke="#9CA3AF" stroke-width="2" stroke-linecap="round"/>
  <!-- Faros -->
  <circle cx="38" cy="75" r="4.5" fill="#FECA14"/>
  <circle cx="90" cy="75" r="4.5" fill="#FECA14"/>
  <!-- Defensa y llantas -->
  <rect x="28" y="85" width="72" height="10" rx="5" fill="#CBD5E1" stroke="#1E293B" stroke-width="3"/>
  <rect x="32" y="94" width="14" height="12" rx="4" fill="#111317"/>
  <rect x="82" y="94" width="14" height="12" rx="4" fill="#111317"/>
</svg>
```

### 4.2. Pines / Globos de Sitios de Interés en el Mapa (Estilo Casa Waze)

Todos los lugares favoritos compartidos usan la **silueta de gota/globo blanca** (`#FFFFFF`) con aro interno colorido según categoría y un ícono plano centrado:

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 360 88" width="360" height="88">
  <!-- 1. Buen Comedero (#FECA14) -->
  <g transform="translate(8,4)">
    <path d="M28 2 C13 2 2 13 2 28 C2 46 28 72 28 72 C28 72 54 46 54 28 C54 13 43 2 28 2 Z" fill="#FFFFFF" stroke="#1E293B" stroke-width="2.5"/>
    <circle cx="28" cy="27" r="18" fill="#FECA14"/>
    <path d="M21 18 V27 M24 18 V27 M21 27 C21 30 24 30 24 27 M22.5 30 V37 M32 18 V37 M32 18 C36 18 36 27 32 27" stroke="#1E293B" stroke-width="2.4" stroke-linecap="round" fill="none"/>
  </g>
  <!-- 2. Buen Hotel (#9D4EDD) -->
  <g transform="translate(78,4)">
    <path d="M28 2 C13 2 2 13 2 28 C2 46 28 72 28 72 C28 72 54 46 54 28 C54 13 43 2 28 2 Z" fill="#FFFFFF" stroke="#1E293B" stroke-width="2.5"/>
    <circle cx="28" cy="27" r="18" fill="#9D4EDD"/>
    <path d="M17 33 V22 M17 28 H39 V33 M21 25 A2.5 2.5 0 1 0 26 25 A2.5 2.5 0 1 0 21 25 M27 28 V24 H36 C38 24 39 25.5 39 28" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" fill="none"/>
  </g>
  <!-- 3. Buen Montallantas (#33CCFF) -->
  <g transform="translate(148,4)">
    <path d="M28 2 C13 2 2 13 2 28 C2 46 28 72 28 72 C28 72 54 46 54 28 C54 13 43 2 28 2 Z" fill="#FFFFFF" stroke="#1E293B" stroke-width="2.5"/>
    <circle cx="28" cy="27" r="18" fill="#33CCFF"/>
    <circle cx="28" cy="27" r="10" fill="none" stroke="#1E293B" stroke-width="4.5"/>
    <circle cx="28" cy="27" r="3.5" fill="#1E293B"/>
  </g>
  <!-- 4. Buen Taller (#F08000) -->
  <g transform="translate(218,4)">
    <path d="M28 2 C13 2 2 13 2 28 C2 46 28 72 28 72 C28 72 54 46 54 28 C54 13 43 2 28 2 Z" fill="#FFFFFF" stroke="#1E293B" stroke-width="2.5"/>
    <circle cx="28" cy="27" r="18" fill="#F08000"/>
    <path d="M33 19 C30 19 28 21 28 24 L20 32 A2.5 2.5 0 0 0 23.5 35.5 L31.5 27.5 C34.5 27.5 36.5 25.5 36.5 22.5 L33.5 24 L31.5 22 Z" fill="#FFFFFF"/>
  </g>
  <!-- 5. Punto de Encuentro (#00D664) -->
  <g transform="translate(288,4)">
    <path d="M28 2 C13 2 2 13 2 28 C2 46 28 72 28 72 C28 72 54 46 54 28 C54 13 43 2 28 2 Z" fill="#FFFFFF" stroke="#1E293B" stroke-width="2.5"/>
    <circle cx="28" cy="27" r="18" fill="#00D664"/>
    <path d="M21 36 V18 L36 22 L21 27" stroke="#1E293B" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" fill="#FFFFFF"/>
  </g>
</svg>
```

| Categoría | Color del Globo | Símbolo SVG |
| :--- | :--- | :--- |
| **Buen comedero** | `#FECA14` (Waze Sunshine) | Tenedor y cuchillo |
| **Buen hotel** | `#9D4EDD` (Convoy Purple) | Cama / descanso |
| **Buen montallantas** | `#33CCFF` (Waze Cyan) | Llanta / rin |
| **Buen taller** | `#F08000` (Warning Orange) | Llave mecánica |
| **Punto de encuentro** | `#00D664` (Meadow Green) | Bandera de reunión |

### 4.3. Avatares de Vehículo (Triángulo por Defecto + 4 Tractomulas)

Para la vista cenital del mapa y el selector estilo Waze (*"Icono de vehículo"*):

1. **Default — Flecha / Triángulo Convoy:** cursor direccional estilo Waze (`#33CCFF` o `#00D664` con halo translúcido).
2. **Mula Clásica Americana (Roja `#FE5F55`):** cabezote largo cromado con doble tubo de escape y tráiler blanco.
3. **Mula Cian Convoy (`#33CCFF`):** tractocamión moderno aerodinámico con techo deflector y contorno oscuro.
4. **Mula Nocturna / Stealth (`#22262D` + acentos `#FECA14`):** cabezote negro mate con luces ámbar de carretera.
5. **Mula Carga Pesada (`#F08000`):** tractor naranja industrial de alta visibilidad para líder de caravana.

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 360 90" width="360" height="90">
  <!-- 0. Default Triángulo -->
  <g transform="translate(36,45)">
    <circle r="26" fill="#00D664" opacity="0.22"/>
    <circle r="18" fill="#202124" stroke="#00D664" stroke-width="2.5"/>
    <polygon points="0,-11 10,9 0,5 -10,9" fill="#00D664"/>
  </g>
  <!-- 1. Mula Roja Americana -->
  <g transform="translate(108,45)">
    <rect x="-12" y="-26" width="24" height="30" rx="5" fill="#E2E8F0" stroke="#1E293B" stroke-width="2"/>
    <rect x="-10" y="-32" width="20" height="22" rx="5" fill="#FE5F55" stroke="#1E293B" stroke-width="2"/>
    <rect x="-7" y="-26" width="14" height="6" rx="2" fill="#1E293B"/>
    <rect x="-12" y="4" width="24" height="24" rx="3" fill="#CBD5E1" stroke="#1E293B" stroke-width="2"/>
  </g>
  <!-- 2. Mula Cian Convoy -->
  <g transform="translate(180,45)">
    <rect x="-11" y="-30" width="22" height="24" rx="6" fill="#33CCFF" stroke="#1E293B" stroke-width="2"/>
    <rect x="-7" y="-25" width="14" height="6" rx="2" fill="#1E293B"/>
    <rect x="-12" y="-4" width="24" height="32" rx="3" fill="#F8FAFC" stroke="#1E293B" stroke-width="2"/>
    <line x1="0" y1="-2" x2="0" y2="26" stroke="#33CCFF" stroke-width="2"/>
  </g>
  <!-- 3. Mula Nocturna -->
  <g transform="translate(252,45)">
    <rect x="-11" y="-30" width="22" height="24" rx="6" fill="#22262D" stroke="#FECA14" stroke-width="2"/>
    <rect x="-7" y="-25" width="14" height="6" rx="2" fill="#33CCFF" opacity="0.6"/>
    <rect x="-12" y="-4" width="24" height="32" rx="3" fill="#334155" stroke="#FECA14" stroke-width="1.5"/>
  </g>
  <!-- 4. Mula Naranja Líder -->
  <g transform="translate(324,45)">
    <rect x="-11" y="-30" width="22" height="24" rx="6" fill="#F08000" stroke="#1E293B" stroke-width="2"/>
    <rect x="-7" y="-25" width="14" height="6" rx="2" fill="#1E293B"/>
    <rect x="-12" y="-4" width="24" height="32" rx="3" fill="#FDE68A" stroke="#1E293B" stroke-width="2"/>
  </g>
</svg>
```

### 4.4. Íconos de Navegación, Menú y Caja (Estilo Lineal Flat 24×24)

* **Trazo estándar:** `stroke="currentColor"`, `stroke-width="2"`, `stroke-linecap="round"`, `stroke-linejoin="round"`, `fill="none"`.
* **Regla de minimalismo (Icon-Only First):** En barras superiores y controles flotantes sobre el mapa, usar **únicamente íconos sin texto** bajo 3 variantes visuales: **squircle acentuado** (fondo tintado + borde + ícono de color), **squircle neutro oscuro** (`#22262D` / `rgba(255,255,255,0.06)` + borde `#2E3440` + ícono `#FFFFFF`) o **ícono sin marco (*ghost*)** en blanco `#FFFFFF` sin fondo ni borde.
* **Controles de Mapa:** Menú (`☰`), Audio/Música, Silencio (`🔇`), Centrar / Zoom 3 niveles (`⌖` Local → Ciudad → País), Indicadores de borde para móviles fuera de rango, Contador de sala (`99`), Descargar APK, Cuentas, Ajustes y Micrófono PTT (blanco sólido `#FFFFFF` dentro del botón amplio rojo `#991B1B`/`#FE5F55`).
* **Menú Drawer:**
  * `Programar un viaje` (reloj/ruta)
  * `Registrar ingreso` (signo `+` / billete / flecha entrante `#00D664`)
  * `Registrar gasto` (recibo / factura `#F08000`)
  * `Movimientos` (lista paginada / historial)
  * `Ajustes` (engranaje)

---

## 5. Reglas de Consistencia Entre Plataformas

| Superficie | Regla Visual |
| :--- | :--- |
| **App Celular (Android)** | Fondo de mapa nocturno `#1C2B3B`, botones flotantes `#111317`, barra inferior PTT rojo ancho completo con micrófono blanco. |
| **Menús, Drawer y Modales (Sheets)** | **Todos** ocupan el **100% del ancho**, van alineados arriba a **`0dp`** debajo de la barra de estado, usan fondo `#202124` con **esquinas superiores redondeadas (`24dp`)** y cabecera `[←] Título [✕]`, inputs `#22262D`, divisores `#2E3440` y botones píldora. Ver detalle en [UI_CONVENTIONS.md](file:///Users/Ivan/DV/android-auto/specs/UI_CONVENTIONS.md). |
| **Central Web / PWA** | Misma paleta (`#202124`, `#22262D`, `#33CCFF`, `#00D664`, `#FE5F55`), mapa oscuro OpenStreetMap con filtro Waze Night y tarjetas modulares *Block by Block* para conciliación de caja y descarga de facturas. |
| **Android Auto (Consola)** | Solo elementos esenciales de conducción (mapa vectorial de alto contraste, vehículos con avatares/ondas de voz, acción rápida PTT y contador de amigos), cumpliendo límites de distracción al volante de Google Car App Library. |

---

## 6. Arquitectura Frontend y Gráficas Interactivas en Central (Vite + D3 v7)

El frontend de Central vive en `central-web/` (**Vite**) y compila directamente a `server/public/`. Para analítica financiera por conductor se usa **D3 v7** (`d3` + `import 'd3-transition'` reteniendo `d3.transition` para evitar *tree-shaking* de `Selection.prototype.transition`):

1. **Gráfica de Gasto Respecto al Tiempo (`ExpenseTimeChart`):**
   * **Franja gris de predicción / corredor esperado:** área suavizada (`d3.curveMonotoneX`, `rgba(145, 145, 150, 0.24)`).
   * **Línea sólida de valor real:** trazo `#33CCFF` dentro del corredor y `#FE5F55` fuera de banda mediante `clipPath` con `fill-rule="evenodd"`, acompañada de barras sutiles y *crosshair* con tooltip COP.
   * **Eje temporal legible:** espaciado inteligente en las etiquetas del eje X para evitar solapamientos al final del rango.
2. **Torta / Dona por Categorías (`CategoryDonutChart`):**
   * Anillo con `padAngle(0.045)` y `cornerRadius(6)`, contador central `#N CATEGORÍAS` y leyenda derecha con barra vertical de color y monto COP en `tabular-nums`.
   * Microinteracción bidireccional: al tocar o pasar el cursor sobre un arco o fila de leyenda, se expande el segmento (`+6px`), se atenúan los demás (`opacity: 0.35`) y el centro muestra `% + categoría + COP`.
   * Paleta fija por categoría: `Combustible` (`#F08000`), `Peaje` (`#33CCFF`), `Alimentación` (`#FECA14`), `Alojamiento` (`#9D4EDD`), `Mantenimiento` (`#00D664`), `Otros` (`#7C93B0`).
