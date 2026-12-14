# Especificaciones de Diseño: Waze Audio Broadcast (Convoy Auto)
## Identidad Visual Moderna de Waze + Transmisión de Audio PTT en Tiempo Real

---

## 1. Visión General del Producto

**Convoy Auto** combina la experiencia de navegación comunitaria de **Waze** con un sistema de **Radio PTT (Push-to-Talk) y Difusión de Audio Efímero (Audio Broadcast)** entre conductores cercanos y caravanas privadas.

A diferencia de las aplicaciones de navegación convencionales donde los reportes de incidentes son estáticos o requieren teclear, esta aplicación permite a los conductores:
1. **Transmitir y escuchar alertas de voz instantáneas** ("Ojo, bache profundo en carril izquierdo", "Camión detenido en la curva") sin despegar la vista del camino.
2. **Coordinar viajes en grupo (convoys)** mediante un canal privado con mapa sincronizado y audio de baja latencia estilo radio CB de alta fidelidad con tonos Roger Beep.
3. **Escuchar el canal comunitario local (1–3 km)** de forma efímera y manos libres, atenuando automáticamente la música del coche (Audio Ducking).

---

## 2. Sistema de Diseño (Design Tokens & Waze Visual Identity)

La identidad visual toma como base el rediseño moderno de **Waze**: estética lúdica, contrastes audaces, bordes redondeados orgánicos (*squircle* y *pills*), sombras sólidas tipo neo-brutalismo suave y avatares con estados de ánimo ("Moods") que ahora incorporan **ondas sonoras dinámicas** cuando hablan.

### 2.1. Paleta Cromática Oficial

| Token | Nombre del Color | Hex Code | Uso Principal |
| :--- | :--- | :--- | :--- |
| `color-waze-cyan` | **Waze Cyan** | `#33CCFF` | Marca principal, ruta activa, botones primarios, botones de navegación. |
| `color-waze-yellow` | **Waze Sunshine** | `#FECA14` | Alertas de velocidad, advertencias, tráfico denso, estados de precaución. |
| `color-waze-coral` | **Waze Coral / PTT** | `#FE5F55` | **Botón de Broadcast PTT**, grabación activa, alertas críticas de peligro. |
| `color-waze-green` | **Meadow Green** | `#00D664` | Estado "En Línea", ruta despejada, volumen de audio óptimo, confirmaciones. |
| `color-waze-purple` | **Convoy Purple** | `#9D4EDD` | Canales privados de caravana/amigos, badges de grupo, eventos especiales. |
| `color-waze-dark` | **Midnight Black** | `#1E293B` | Tarjetas nocturnas, tipografía principal en modo claro, bordes y acentos. |
| `color-waze-asphalt`| **Asphalt Dark** | `#0F172A` | Fondo del mapa nocturno / Android Auto Car Surface. |
| `color-surface-light`| **Cloud White** | `#FFFFFF` | Superficies de tarjetas diurnas, modales, burbujas de diálogo. |
| `color-road-arterial`| **Road Light** | `#E2E8F0` / `#293548` | Calles secundarias (Día / Noche). |
| `color-road-highway` | **Highway Outline**| `#CBD5E1` / `#475569` | Autopistas principales. |

### 2.2. Tipografía y Estilo de Texto
- **Fuente Principal:** Fuente redondeada, amistosa y altamente legible (ej. *Boing*, *Nunito*, *Poppins* o *Inter Rounded*).
- **Pesos:**
  - `Black / ExtraBold (800-900)`: Encabezados de maniobra, velocímetro, números de alerta y botón PTT.
  - `Bold (700)`: Nombres de conductores, nombres de canales y títulos de tarjetas.
  - `SemiBold (600)`: Subtítulos, distancias y tiempos de audio.
  - `Medium (500)`: Texto secundario y etiquetas descriptivas.

### 2.3. Estética de Componentes (Geometría Waze)
- **Radios de Esquina:**
  - Botones y Badges: `rounded-full` (100% píldora).
  - Tarjetas flotantes y Drawers: `rounded-3xl` (28px – 32px).
  - Paneles de control y HUD: `rounded-2xl` (16px – 20px).
- **Sombras y Bordes:**
  - Sombras con carácter: `box-shadow: 0 6px 0 rgba(0,0,0,0.12)` (estilo Waze neo-brutalist amable).
  - Bordes de tarjetas: `border-2 border-slate-900/10` (día) o `border-2 border-white/10` (noche).

---

## 3. Arquitectura de Pantallas y Funcionalidades Clave

```
[ Waze Audio Broadcast Navigation ]
 │
 ├── 1. Pantalla Principal de Navegación (Driving Map + Audio HUD)
 │    ├── Indicador de maniobra superior con tiempo estimado
 │    ├── Banner dinámico de quién está hablando en tiempo real
 │    ├── Mapa con vehículos Waze + Halos de ondas de audio
 │    ├── Velocímetro Waze con límite dinámico
 │    ├── Selector de Canal (Público 3km / Caravana Privada)
 │    └── Botón Gigante Push-to-Talk (PTT) con animación de pulso
 │
 ├── 2. Estado de Transmisión Activa (PTT Overlay / Manos Libres)
 │    ├── Espectrograma de ondas de voz en vivo (Sound Waveform)
 │    ├── Contador de audio efímero (máx 15s)
 │    ├── Contador de oyentes ("18 conductores en 2.5 km")
 │    └── Acciones rápidas: Deslizar para bloquear / Cancelar
 │
 ├── 3. Centro de Canales y Grabaciones Recientes (Audio Drawer)
 │    ├── Selector de Canales: Local 3km, Convoy "Ruta Toluca", SOS
 │    ├── Feed de clips efímeros recientes (últimos 5 min, tap para reescuchar)
 │    └── Ajustes de Audio: Auto-ducking, Roger Beep, Sensibilidad Mic
 │
 └── 4. Consola de Android Auto (Vehículo / DHU 16:9 Landscape)
      ├── Interfaz adaptada a ergonomía de volante y consola táctil
      ├── Botón PTT de gran área táctil en el ActionStrip
      └── Renderizado vectorial optimizado de alto contraste
```

---

## 4. Guía de Interacción del Botón PTT (Push-To-Talk)

1. **Pulsar y Mantener (Hold to Talk):**
   - Suena tono de apertura rápido (`chirp` de 40ms a 880 Hz).
   - Se activa el micrófono y el halo rojo coral `#FE5F55` comienza a palpitar.
   - En los mapas de los demás usuarios, el avatar del auto del emisor muestra anillos expansivos de sonido.
2. **Soltar para Enviar:**
   - Se transmite el audio instantáneamente en streaming UDP/WebSocket.
   - Se emite el tono de confirmación `Roger Beep` (dos tonos cortos a 1046 Hz).
   - El audio se reproduce en los altavoces de los oyentes atenuando la música.
3. **Deslizar hacia arriba (Bloqueo Manos Libres):**
   - Permite hablar durante hasta 30 segundos sin sostener el dedo (ideal en cruces o maniobras).
4. **Deslizar a la izquierda (Cancelar):**
   - Descarta el audio sin emitirlo a la red.

