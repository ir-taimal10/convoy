# Galería de Mockups a Color: Waze Audio Broadcast (Convoy Auto)

Esta galería contiene mockups vectoriales de alta fidelidad con la **identidad visual oficial y moderna de Waze**, adaptada para la funcionalidad de **difusión de audio efímero (Broadcast PTT)**.

Los gráficos SVG a continuación se renderizan directamente a todo color en cualquier visor de Markdown.

---

## Mockup 1: Pantalla Principal de Conducción con HUD de Audio en Vivo
> **Contexto:** Vista mientras conduces. Incluye la barra superior con el usuario que está hablando en tiempo real, vehículos Waze cercanos en el mapa con ondas sonoras concéntricas y el botón principal de Push-to-Talk (PTT).

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 412 892" width="100%" height="750" style="background:#0F172A; border-radius: 40px; font-family: system-ui, -apple-system, sans-serif;">
  <defs>
    <!-- Filtros de sombra estilo Waze (sombra suave con bordes marcados) -->
    <filter id="waze-shadow" x="-10%" y="-10%" width="130%" height="130%">
      <feDropShadow dx="0" dy="6" stdDeviation="0" flood-color="#090D16" flood-opacity="0.35"/>
    </filter>
    <filter id="glow-coral" x="-30%" y="-30%" width="160%" height="160%">
      <feDropShadow dx="0" dy="0" stdDeviation="10" flood-color="#FE5F55" flood-opacity="0.6"/>
    </filter>
    <filter id="glow-cyan" x="-20%" y="-20%" width="140%" height="140%">
      <feDropShadow dx="0" dy="0" stdDeviation="8" flood-color="#33CCFF" flood-opacity="0.5"/>
    </filter>
    <linearGradient id="route-gradient" x1="0%" y1="100%" x2="0%" y2="0%">
      <stop offset="0%" stop-color="#00B0FF"/>
      <stop offset="100%" stop-color="#33CCFF"/>
    </linearGradient>
    <linearGradient id="ptt-gradient" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#FF756B"/>
      <stop offset="100%" stop-color="#FE5F55"/>
    </linearGradient>
  </defs>

  <!-- MAPA DE FONDO ESTILO WAZE DARK / NOCTURNO -->
  <rect width="412" height="892" fill="#131B2B" rx="40"/>

  <!-- Parques / Áreas Verdes -->
  <path d="M-20,180 Q60,160 120,220 T210,310 L130,420 L-20,380 Z" fill="#162923" opacity="0.8"/>
  <path d="M290,520 Q360,500 430,550 L430,750 L260,710 Z" fill="#162923" opacity="0.8"/>

  <!-- Río / Agua -->
  <path d="M-10,680 C80,670 140,730 220,710 C300,690 350,730 430,720 L430,770 C350,780 290,740 210,760 C130,780 70,720 -10,730 Z" fill="#0E324C"/>

  <!-- Red de Calles Secundarias -->
  <g stroke="#26354D" stroke-width="8" stroke-linecap="round" stroke-linejoin="round" opacity="0.7">
    <path d="M-10,240 L420,210"/>
    <path d="M-10,390 L420,360"/>
    <path d="M-10,540 L420,530"/>
    <path d="M80,-10 L110,900"/>
    <path d="M320,-10 L290,900"/>
    <path d="M-10,480 L180,650 L430,620"/>
  </g>

  <!-- Autopista Principal -->
  <path d="M210,892 L205,620 Q200,480 215,360 L230,-10" stroke="#374A67" stroke-width="20" stroke-linecap="round"/>

  <!-- RUTA NAVEGADA ESTILO WAZE (Cian Brillante con Conectores) -->
  <path d="M206,780 L206,620 Q203,500 215,380 L100,385 L-10,390" 
        stroke="#0099DD" stroke-width="18" stroke-linecap="round" stroke-linejoin="round" opacity="0.4"/>
  <path d="M206,780 L206,620 Q203,500 215,380 L100,385 L-10,390" 
        stroke="url(#route-gradient)" stroke-width="12" stroke-linecap="round" stroke-linejoin="round" filter="url(#glow-cyan)"/>
  
  <!-- Flechas de Dirección en la Ruta -->
  <polygon points="206,700 200,715 212,715" fill="#FFFFFF" opacity="0.8"/>
  <polygon points="206,580 200,595 212,595" fill="#FFFFFF" opacity="0.8"/>
  <polygon points="170,382 185,376 185,388" fill="#FFFFFF" opacity="0.8"/>

  <!-- VEHÍCULOS / CONDUCTORES EN EL MAPA -->
  
  <!-- Conductor Amigo 1 (Alex) HABLANDO EN TIEMPO REAL (Con Ondas de Audio) -->
  <g transform="translate(140, 480)">
    <!-- Ondas concéntricas de audio pulsante -->
    <circle cx="0" cy="0" r="48" fill="none" stroke="#00D664" stroke-width="2" opacity="0.25">
      <animate attributeName="r" values="24;52" dur="1.6s" repeatCount="indefinite"/>
      <animate attributeName="opacity" values="0.8;0" dur="1.6s" repeatCount="indefinite"/>
    </circle>
    <circle cx="0" cy="0" r="34" fill="none" stroke="#00D664" stroke-width="2.5" opacity="0.5"/>
    <circle cx="0" cy="0" r="22" fill="#00D664" opacity="0.2"/>

    <!-- Auto Waze Verde (Alex) -->
    <ellipse cx="0" cy="2" rx="14" ry="17" fill="#00B354"/>
    <ellipse cx="0" cy="0" rx="13" ry="16" fill="#00E676"/>
    <!-- Techo / Parabrisas -->
    <ellipse cx="0" cy="-2" rx="9" ry="8" fill="#103824"/>
    <!-- Ojos característicos Waze -->
    <circle cx="-4" cy="-3" r="2.5" fill="#FFFFFF"/>
    <circle cx="-4" cy="-3" r="1.2" fill="#000000"/>
    <circle cx="4" cy="-3" r="2.5" fill="#FFFFFF"/>
    <circle cx="4" cy="-3" r="1.2" fill="#000000"/>
    
    <!-- Tag de audio sobre el auto -->
    <rect x="-38" y="-36" width="76" height="20" rx="10" fill="#00D664" filter="url(#waze-shadow)"/>
    <text x="-28" y="-22" font-size="10" font-weight="800" fill="#0A2918">🎙️ Alex</text>
    <text x="14" y="-22" font-size="9" font-weight="700" fill="#0A2918">350m</text>
  </g>

  <!-- Conductor Convoy (Sofía - En el mismo grupo púrpura) -->
  <g transform="translate(285, 340)">
    <circle cx="0" cy="0" r="20" fill="#9D4EDD" opacity="0.2"/>
    <ellipse cx="0" cy="2" rx="13" ry="16" fill="#7B2CBF"/>
    <ellipse cx="0" cy="0" rx="12" ry="15" fill="#9D4EDD"/>
    <ellipse cx="0" cy="-2" rx="8" ry="7" fill="#2E104D"/>
    <!-- Ojos Waze -->
    <circle cx="-3.5" cy="-3" r="2" fill="#FFFFFF"/>
    <circle cx="-3.5" cy="-3" r="1" fill="#000000"/>
    <circle cx="3.5" cy="-3" r="2" fill="#FFFFFF"/>
    <circle cx="3.5" cy="-3" r="1" fill="#000000"/>
    
    <!-- Badge de convoy -->
    <rect x="-32" y="-30" width="64" height="18" rx="9" fill="#1E293B" stroke="#9D4EDD" stroke-width="1.5"/>
    <text x="-24" y="-17" font-size="9" font-weight="800" fill="#E9D5FF">👥 Sofi</text>
    <text x="10" y="-17" font-size="8" font-weight="600" fill="#C084FC">1.2k</text>
  </g>

  <!-- AUTO DEL USUARIO (Centro inferior, azul Waze con cono de orientación) -->
  <g transform="translate(206, 620)">
    <!-- Cono de visión / faros -->
    <polygon points="0,0 -40,-110 40,-110" fill="#33CCFF" opacity="0.15"/>
    <circle cx="0" cy="0" r="32" fill="#33CCFF" opacity="0.2"/>
    
    <!-- Carrocería Azul Waze -->
    <ellipse cx="0" cy="3" rx="16" ry="20" fill="#0090CC"/>
    <ellipse cx="0" cy="0" rx="15" ry="19" fill="#33CCFF"/>
    <!-- Parabrisas oscuro -->
    <ellipse cx="0" cy="-3" rx="11" ry="10" fill="#0B3047"/>
    <!-- Ojos amigables Waze -->
    <ellipse cx="-5" cy="-4" rx="3" ry="3.5" fill="#FFFFFF"/>
    <circle cx="-5" cy="-4" r="1.6" fill="#000000"/>
    <ellipse cx="5" cy="-4" rx="3" ry="3.5" fill="#FFFFFF"/>
    <circle cx="5" cy="-4" r="1.6" fill="#000000"/>
    <!-- Ruedas -->
    <rect x="-17" y="-10" width="3" height="7" rx="1.5" fill="#091824"/>
    <rect x="14" y="-10" width="3" height="7" rx="1.5" fill="#091824"/>
    <rect x="-17" y="5" width="3" height="7" rx="1.5" fill="#091824"/>
    <rect x="14" y="5" width="3" height="7" rx="1.5" fill="#091824"/>
  </g>

  <!-- ELEMENTOS DE LA INTERFAZ (HUD) -->

  <!-- 1. Encabezado de Navegación Waze (Próxima Maniobra) -->
  <g transform="translate(16, 50)" filter="url(#waze-shadow)">
    <rect width="380" height="88" rx="28" fill="#33CCFF"/>
    <!-- Icono de Giro a la Izquierda -->
    <rect x="14" y="14" width="60" height="60" rx="18" fill="#FFFFFF"/>
    <path d="M52,50 L38,50 C34,50 32,48 32,44 L32,32 M26,38 L32,30 L38,38" 
          stroke="#0F172A" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
    
    <!-- Textos de Maniobra -->
    <text x="86" y="44" font-size="22" font-weight="900" fill="#091B29">En 250 m</text>
    <text x="86" y="66" font-size="14" font-weight="700" fill="#0F3550">Gira a la izquierda en Av. Vallarta</text>
  </g>

  <!-- 2. BANNER DE AUDIO BROADCAST EN VIVO (QUIÉN ESTÁ TRANSMITIENDO) -->
  <g transform="translate(16, 150)" filter="url(#waze-shadow)">
    <!-- Barra Verde Waze estilo Toast prominente -->
    <rect width="380" height="52" rx="26" fill="#00D664"/>
    
    <!-- Icono de Parlante / Onda -->
    <circle cx="34" cy="26" r="16" fill="#09381E"/>
    <path d="M28,26 L33,21 L33,31 Z M36,22 Q39,26 36,30" stroke="#00E676" stroke-width="2" stroke-linecap="round" fill="#00E676"/>
    
    <!-- Texto de Broadcast -->
    <text x="60" y="27" font-size="13" font-weight="900" fill="#082916">Alex (Líder Convoy)</text>
    <text x="60" y="42" font-size="11" font-weight="600" fill="#0C4524">"Ojo, bache grande en carril izquierdo..."</text>
    
    <!-- Espectrograma Animado en la Esquina -->
    <g transform="translate(325, 18)" stroke="#09381E" stroke-width="3" stroke-linecap="round">
      <line x1="0" y1="4" x2="0" y2="12"/>
      <line x1="6" y1="1" x2="6" y2="15"/>
      <line x1="12" y1="5" x2="12" y2="11"/>
      <line x1="18" y1="2" x2="18" y2="14"/>
    </g>
    <text x="350" y="30" font-size="10" font-weight="800" fill="#09381E">0:04</text>
  </g>

  <!-- 3. Velocímetro y Límite de Velocidad (Waze Classic) -->
  <g transform="translate(20, 680)">
    <!-- Límite de Velocidad -->
    <circle cx="30" cy="30" r="26" fill="#FFFFFF" stroke="#FE5F55" stroke-width="6" filter="url(#waze-shadow)"/>
    <text x="30" y="37" font-size="18" font-weight="900" text-anchor="middle" fill="#0F172A">80</text>
    
    <!-- Velocidad Actual -->
    <rect x="70" y="6" width="76" height="48" rx="24" fill="#1E293B" stroke="#334155" stroke-width="2" filter="url(#waze-shadow)"/>
    <text x="100" y="38" font-size="22" font-weight="900" text-anchor="middle" fill="#33CCFF">74</text>
    <text x="128" y="37" font-size="9" font-weight="700" fill="#94A3B8">km/h</text>
  </g>

  <!-- 4. Selector de Canal de Radio Activo -->
  <g transform="translate(16, 752)">
    <rect width="210" height="42" rx="21" fill="#1E293B" stroke="#33CCFF" stroke-width="2" filter="url(#waze-shadow)"/>
    <circle cx="22" cy="21" r="7" fill="#00D664"/>
    <text x="36" y="26" font-size="12" font-weight="800" fill="#F8FAFC">📻 Canal Local (3 km)</text>
    <!-- Chevron / Flecha hacia abajo -->
    <path d="M188,19 L193,24 L198,19" stroke="#94A3B8" stroke-width="2.5" stroke-linecap="round" fill="none"/>
  </g>

  <!-- 5. BOTÓN PTT (PUSH-TO-TALK) GIGANTE FLOTANTE -->
  <g transform="translate(290, 720)" filter="url(#glow-coral)">
    <!-- Anillo de pulso exterior -->
    <circle cx="45" cy="45" r="54" fill="#FE5F55" opacity="0.25"/>
    <circle cx="45" cy="45" r="46" fill="#FE5F55" opacity="0.4"/>
    
    <!-- Botón Principal Waze Coral -->
    <circle cx="45" cy="45" r="40" fill="url(#ptt-gradient)" stroke="#FFFFFF" stroke-width="3"/>
    
    <!-- Icono de Micrófono Waze -->
    <g transform="translate(33, 26)">
      <rect x="8" y="6" width="8" height="16" rx="4" fill="#FFFFFF"/>
      <path d="M4,15 C4,21 20,21 20,15" stroke="#FFFFFF" stroke-width="3" stroke-linecap="round" fill="none"/>
      <line x1="12" y1="23" x2="12" y2="28" stroke="#FFFFFF" stroke-width="3" stroke-linecap="round"/>
      <line x1="7" y1="28" x2="17" y2="28" stroke="#FFFFFF" stroke-width="3" stroke-linecap="round"/>
    </g>

    <!-- Etiqueta debajo del botón -->
    <rect x="0" y="92" width="90" height="22" rx="11" fill="#0F172A" stroke="#FE5F55" stroke-width="1.5"/>
    <text x="45" y="107" font-size="10" font-weight="900" fill="#FFFFFF" text-anchor="middle">SOSTÉN PTT</text>
  </g>

  <!-- 6. Botones Secundarios: Reportar y Convoy -->
  <!-- Botón Reportar Waze Clásico -->
  <g transform="translate(20, 810)">
    <circle cx="22" cy="22" r="22" fill="#FECA14" filter="url(#waze-shadow)"/>
    <!-- Icono de Peligro Waze -->
    <path d="M22,12 L33,30 L11,30 Z" fill="#0F172A"/>
    <circle cx="22" cy="26" r="1.5" fill="#FECA14"/>
    <line x1="22" y1="18" x2="22" y2="23" stroke="#FECA14" stroke-width="2" stroke-linecap="round"/>
  </g>

  <!-- Botón de Convoy / Lista de Amigos -->
  <g transform="translate(80, 810)">
    <circle cx="22" cy="22" r="22" fill="#9D4EDD" filter="url(#waze-shadow)"/>
    <text x="22" y="27" font-size="16" text-anchor="middle" fill="#FFFFFF">👥</text>
    <!-- Badge de amigos conectados -->
    <circle cx="34" cy="10" r="8" fill="#00D664" stroke="#1E293B" stroke-width="2"/>
    <text x="34" y="13" font-size="9" font-weight="900" fill="#0F172A" text-anchor="middle">4</text>
  </g>

</svg>
```

---

## Mockup 2: Estado de Transmisión de Audio Activa (PTT Overlay / Manos Libres)
> **Contexto:** Se activa al pulsar y sostener el botón de Push-to-Talk o al deslizar hacia arriba para el modo de manos libres. Muestra el espectrograma en vivo, los conductores alcanzados y el temporizador del mensaje efímero.

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 412 892" width="100%" height="750" style="background:#090D16; border-radius: 40px; font-family: system-ui, -apple-system, sans-serif;">
  <defs>
    <filter id="super-glow-coral" x="-40%" y="-40%" width="180%" height="180%">
      <feDropShadow dx="0" dy="0" stdDeviation="20" flood-color="#FE5F55" flood-opacity="0.8"/>
    </filter>
  </defs>

  <!-- FONDO CON DIFUMINADO OSCURO -->
  <rect width="412" height="892" fill="#0B111D" rx="40"/>
  
  <!-- Círculos de Radar Expansivos de Transmisión -->
  <circle cx="206" cy="420" r="240" fill="none" stroke="#FE5F55" stroke-width="1.5" opacity="0.1"/>
  <circle cx="206" cy="420" r="180" fill="none" stroke="#FE5F55" stroke-width="2" opacity="0.2"/>
  <circle cx="206" cy="420" r="130" fill="none" stroke="#FE5F55" stroke-width="3" opacity="0.35"/>

  <!-- Píldora Superior: Canal al que se está hablando -->
  <g transform="translate(66, 70)">
    <rect width="280" height="44" rx="22" fill="#1E293B" stroke="#FE5F55" stroke-width="2"/>
    <circle cx="24" cy="22" r="6" fill="#FE5F55">
      <animate attributeName="opacity" values="1;0.3;1" dur="1s" repeatCount="indefinite"/>
    </circle>
    <text x="38" y="27" font-size="13" font-weight="800" fill="#FFFFFF">TRANSMITIENDO EN VIVO</text>
    <text x="220" y="27" font-size="12" font-weight="700" fill="#33CCFF">Canal 3 km</text>
  </g>

  <!-- Tarjeta Central de Transmisión -->
  <g transform="translate(36, 150)">
    <rect width="340" height="480" rx="36" fill="#162235" stroke="#334155" stroke-width="2"/>
    
    <!-- Contador de Oyentes Cercanos -->
    <g transform="translate(40, 40)">
      <rect width="260" height="48" rx="24" fill="#0F172A"/>
      <text x="130" y="28" font-size="13" font-weight="800" fill="#F8FAFC" text-anchor="middle">📢 18 conductores escuchándote</text>
      <text x="130" y="42" font-size="10" font-weight="600" fill="#94A3B8" text-anchor="middle">Radio de cobertura: 2.5 km</text>
    </g>

    <!-- BOTÓN CENTRAL DE MICRÓFONO EN VIVO (PULSANTE) -->
    <g transform="translate(170, 220)" filter="url(#super-glow-coral)">
      <circle cx="0" cy="0" r="75" fill="#FE5F55" opacity="0.3"/>
      <circle cx="0" cy="0" r="62" fill="#FE5F55" opacity="0.5"/>
      <circle cx="0" cy="0" r="50" fill="#FE5F55" stroke="#FFFFFF" stroke-width="4"/>
      
      <!-- Icono de Micrófono Grande -->
      <g transform="translate(-16, -24)">
        <rect x="10" y="8" width="12" height="24" rx="6" fill="#FFFFFF"/>
        <path d="M4,20 C4,30 28,30 28,20" stroke="#FFFFFF" stroke-width="4" stroke-linecap="round" fill="none"/>
        <line x1="16" y1="32" x2="16" y2="40" stroke="#FFFFFF" stroke-width="4" stroke-linecap="round"/>
        <line x1="8" y1="40" x2="24" y2="40" stroke="#FFFFFF" stroke-width="4" stroke-linecap="round"/>
      </g>
    </g>

    <!-- ESPECTROGRAMA DINÁMICO DE VOZ (WAVEFORM BARS) -->
    <g transform="translate(50, 340)">
      <!-- Barras de ecualizador en vivo -->
      <rect x="0" y="15" width="6" height="20" rx="3" fill="#33CCFF"/>
      <rect x="14" y="8" width="6" height="34" rx="3" fill="#33CCFF"/>
      <rect x="28" y="2" width="6" height="46" rx="3" fill="#00D664"/>
      <rect x="42" y="12" width="6" height="26" rx="3" fill="#00D664"/>
      <rect x="56" y="0" width="6" height="50" rx="3" fill="#FECA14"/>
      <rect x="70" y="8" width="6" height="34" rx="3" fill="#FECA14"/>
      <rect x="84" y="4" width="6" height="42" rx="3" fill="#FE5F55"/>
      <rect x="98" y="16" width="6" height="18" rx="3" fill="#FE5F55"/>
      <rect x="112" y="2" width="6" height="46" rx="3" fill="#FE5F55"/>
      <rect x="126" y="10" width="6" height="30" rx="3" fill="#FE5F55"/>
      <rect x="140" y="6" width="6" height="38" rx="3" fill="#FECA14"/>
      <rect x="154" y="14" width="6" height="22" rx="3" fill="#FECA14"/>
      <rect x="168" y="0" width="6" height="50" rx="3" fill="#00D664"/>
      <rect x="182" y="8" width="6" height="34" rx="3" fill="#00D664"/>
      <rect x="196" y="4" width="6" height="42" rx="3" fill="#33CCFF"/>
      <rect x="210" y="12" width="6" height="26" rx="3" fill="#33CCFF"/>
      <rect x="224" y="18" width="6" height="14" rx="3" fill="#33CCFF"/>
    </g>

    <!-- Temporizador Efímero -->
    <text x="170" y="430" font-size="28" font-weight="900" fill="#FFFFFF" text-anchor="middle">00:06 <tspan font-size="16" fill="#94A3B8">/ 00:15</tspan></text>
    <text x="170" y="452" font-size="11" font-weight="600" fill="#00D664" text-anchor="middle">● Audio efímero en memoria (sin almacenar)</text>
  </g>

  <!-- Pistas de Gestos Rápidos -->
  <g transform="translate(46, 680)">
    <!-- Bloquear Manos Libres -->
    <rect width="320" height="60" rx="30" fill="#1E293B" stroke="#334155" stroke-width="2"/>
    <text x="160" y="32" font-size="14" font-weight="800" fill="#33CCFF" text-anchor="middle">▲ Desliza arriba para Manos Libres</text>
    <text x="160" y="48" font-size="10" font-weight="600" fill="#94A3B8" text-anchor="middle">Habla hasta 30 segundos sin presionar</text>
  </g>

  <!-- Botón Cancelar -->
  <g transform="translate(136, 765)">
    <rect width="140" height="44" rx="22" fill="#334155"/>
    <text x="70" y="27" font-size="13" font-weight="800" fill="#F8FAFC" text-anchor="middle">✕ Cancelar</text>
  </g>
</svg>
```

---

## Mockup 3: Centro de Canales y Alertas de Voz Recientes (Audio Hub Drawer)
> **Contexto:** Se abre al tocar el selector de canales o deslizar desde la parte inferior. Permite alternar entre la radio pública comunitaria, caravanas de amigos privadas y reescuchar mensajes de voz recientes antes de que expiren.

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 412 892" width="100%" height="750" style="background:#0F172A; border-radius: 40px; font-family: system-ui, -apple-system, sans-serif;">
  <!-- FONDO GENERAL OSCURO -->
  <rect width="412" height="892" fill="#0F172A" rx="40"/>

  <!-- CABECERA DE LA PANTALLA -->
  <g transform="translate(24, 60)">
    <circle cx="20" cy="20" r="20" fill="#1E293B"/>
    <path d="M24,14 L16,20 L24,26" stroke="#FFFFFF" stroke-width="2.5" stroke-linecap="round" fill="none"/>
    <text x="56" y="26" font-size="22" font-weight="900" fill="#FFFFFF">Canales de Radio y Convoy</text>
  </g>

  <!-- SECCIÓN 1: CANALES DISPONIBLES -->
  <text x="24" y="130" font-size="12" font-weight="900" fill="#94A3B8" letter-spacing="1">CANALES EN TU ZONA</text>

  <!-- Canal 1: Público Comunitario (ACTIVO) -->
  <g transform="translate(20, 146)">
    <rect width="372" height="84" rx="28" fill="#1E293B" stroke="#33CCFF" stroke-width="2.5"/>
    <circle cx="44" cy="42" r="24" fill="#33CCFF"/>
    <text x="44" y="48" font-size="20" text-anchor="middle">📻</text>
    
    <text x="82" y="36" font-size="16" font-weight="900" fill="#FFFFFF">Radio Local Comunitaria</text>
    <text x="82" y="56" font-size="12" font-weight="600" fill="#94A3B8">Alcance: 3.0 km • 18 conductores activos</text>
    
    <!-- Badge SINTONIZADO -->
    <rect x="270" y="28" width="84" height="28" rx="14" fill="#00D664"/>
    <text x="312" y="46" font-size="10" font-weight="900" fill="#082916" text-anchor="middle">EN VIVO</text>
  </g>

  <!-- Canal 2: Caravana Privada (Convoy) -->
  <g transform="translate(20, 246)">
    <rect width="372" height="84" rx="28" fill="#1E293B" stroke="#475569" stroke-width="1.5"/>
    <circle cx="44" cy="42" r="24" fill="#9D4EDD"/>
    <text x="44" y="48" font-size="20" text-anchor="middle">👥</text>
    
    <text x="82" y="36" font-size="16" font-weight="900" fill="#FFFFFF">Caravana: Ruta Cuernavaca</text>
    <text x="82" y="56" font-size="12" font-weight="600" fill="#94A3B8">4 amigos conectados • Código: #CV77</text>
    
    <!-- Botón Conectar -->
    <rect x="270" y="28" width="84" height="28" rx="14" fill="#334155"/>
    <text x="312" y="46" font-size="11" font-weight="800" fill="#FFFFFF" text-anchor="middle">Unirse</text>
  </g>

  <!-- Canal 3: Emergencias & Tránsito Crítico -->
  <g transform="translate(20, 346)">
    <rect width="372" height="84" rx="28" fill="#1E293B" stroke="#475569" stroke-width="1.5"/>
    <circle cx="44" cy="42" r="24" fill="#FE5F55"/>
    <text x="44" y="48" font-size="20" text-anchor="middle">🚨</text>
    
    <text x="82" y="36" font-size="16" font-weight="900" fill="#FFFFFF">Canal SOS y Accidentes</text>
    <text x="82" y="56" font-size="12" font-weight="600" fill="#94A3B8">Prioridad máxima • Solo incidentes graves</text>
    
    <rect x="270" y="28" width="84" height="28" rx="14" fill="#334155"/>
    <text x="312" y="46" font-size="11" font-weight="800" fill="#FFFFFF" text-anchor="middle">Mudo</text>
  </g>

  <!-- SECCIÓN 2: FEED DE AUDIOS RECIENTES (EFÍMEROS) -->
  <text x="24" y="470" font-size="12" font-weight="900" fill="#94A3B8" letter-spacing="1">MENSAJES RECIENTES (EXPIRAN EN 5 MIN)</text>

  <!-- Clip de Audio 1 -->
  <g transform="translate(20, 486)">
    <rect width="372" height="74" rx="24" fill="#162235" stroke="#334155" stroke-width="1.5"/>
    <!-- Avatar Waze Verde -->
    <circle cx="38" cy="37" r="18" fill="#00E676"/>
    <text x="38" y="42" font-size="13" text-anchor="middle">🚘</text>
    
    <text x="68" y="30" font-size="14" font-weight="800" fill="#FFFFFF">Alex <tspan font-size="11" font-weight="600" fill="#00D664">(a 350 m)</tspan></text>
    <text x="68" y="50" font-size="12" font-weight="500" fill="#CBD5E1">"Ojo, bache grande en carril izquierdo..."</text>
    
    <!-- Mini Player Botón -->
    <circle cx="334" cy="37" r="18" fill="#33CCFF"/>
    <polygon points="331,30 341,37 331,44" fill="#091B29"/>
    <text x="334" y="66" font-size="9" font-weight="700" fill="#64748B" text-anchor="middle">Hace 45s</text>
  </g>

  <!-- Clip de Audio 2 -->
  <g transform="translate(20, 574)">
    <rect width="372" height="74" rx="24" fill="#162235" stroke="#334155" stroke-width="1.5"/>
    <!-- Avatar Waze Amarillo -->
    <circle cx="38" cy="37" r="18" fill="#FECA14"/>
    <text x="38" y="42" font-size="13" text-anchor="middle">🚕</text>
    
    <text x="68" y="30" font-size="14" font-weight="800" fill="#FFFFFF">Carlos Taxi <tspan font-size="11" font-weight="600" fill="#FECA14">(a 1.1 km)</tspan></text>
    <text x="68" y="50" font-size="12" font-weight="500" fill="#CBD5E1">"Retén policial avanzando lento pasando el puente"</text>
    
    <!-- Mini Player Botón -->
    <circle cx="334" cy="37" r="18" fill="#334155"/>
    <polygon points="331,30 341,37 331,44" fill="#FFFFFF"/>
    <text x="334" y="66" font-size="9" font-weight="700" fill="#64748B" text-anchor="middle">Hace 2m</text>
  </g>

  <!-- Clip de Audio 3 -->
  <g transform="translate(20, 662)">
    <rect width="372" height="74" rx="24" fill="#162235" stroke="#334155" stroke-width="1.5"/>
    <circle cx="38" cy="37" r="18" fill="#9D4EDD"/>
    <text x="38" y="42" font-size="13" text-anchor="middle">🚙</text>
    
    <text x="68" y="30" font-size="14" font-weight="800" fill="#FFFFFF">Sofía Convoy <tspan font-size="11" font-weight="600" fill="#C084FC">(a 1.8 km)</tspan></text>
    <text x="68" y="50" font-size="12" font-weight="500" fill="#CBD5E1">"Cargando combustible en la gasolinera Oxxo Gas"</text>
    
    <circle cx="334" cy="37" r="18" fill="#334155"/>
    <polygon points="331,30 341,37 331,44" fill="#FFFFFF"/>
    <text x="334" y="66" font-size="9" font-weight="700" fill="#64748B" text-anchor="middle">Hace 4m</text>
  </g>

  <!-- AJUSTES DE AUDIO RÁPIDOS -->
  <g transform="translate(20, 765)">
    <rect width="372" height="60" rx="30" fill="#1E293B"/>
    <text x="24" y="35" font-size="14" font-weight="700" fill="#FFFFFF">Atenuación automática de música (Ducking)</text>
    <!-- Switch ON -->
    <rect x="306" y="16" width="50" height="28" rx="14" fill="#00D664"/>
    <circle cx="342" cy="30" r="11" fill="#FFFFFF"/>
  </g>

</svg>
```

---

## Mockup 4: Consola en Vehículo (Android Auto / DHU Pantalla Panorámica 16:9)
> **Contexto:** Adaptación para la pantalla del vehículo en el tablero (Dashboard / Desktop Head Unit). Diseñado con objetivos táctiles gigantescos, bajo deslumbramiento y compatibilidad con botones del volante.

```xml
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 540" width="100%" height="520" style="background:#0B101D; border-radius: 24px; font-family: system-ui, -apple-system, sans-serif;">
  <defs>
    <filter id="dhu-shadow" x="-10%" y="-10%" width="130%" height="130%">
      <feDropShadow dx="0" dy="4" stdDeviation="0" flood-color="#000000" flood-opacity="0.5"/>
    </filter>
  </defs>

  <!-- MARCO DE PANTALLA AUTOMOTRIZ CON RELOJ Y BARRA LATERAL -->
  <rect width="960" height="540" fill="#0F172A" rx="24"/>

  <!-- Barra Lateral Izquierda de Android Auto -->
  <g transform="translate(0, 0)">
    <rect width="80" height="540" fill="#090D16"/>
    <!-- Ícono del Menú de Aplicaciones -->
    <circle cx="40" cy="50" r="16" fill="#334155"/>
    <circle cx="35" cy="45" r="3" fill="#FFFFFF"/>
    <circle cx="45" cy="45" r="3" fill="#FFFFFF"/>
    <circle cx="35" cy="55" r="3" fill="#FFFFFF"/>
    <circle cx="45" cy="55" r="3" fill="#FFFFFF"/>
    
    <!-- Ícono App Activa (Convoy Auto) -->
    <circle cx="40" cy="120" r="20" fill="#33CCFF"/>
    <text x="40" y="126" font-size="16" text-anchor="middle">📻</text>
    
    <!-- Ícono Notificaciones y Reloj -->
    <text x="40" y="470" font-size="14" font-weight="700" fill="#94A3B8" text-anchor="middle">09:42</text>
    <circle cx="40" cy="500" r="12" fill="#1E293B"/>
    <circle cx="40" cy="500" r="4" fill="#00D664"/>
  </g>

  <!-- CONTENIDO PRINCIPAL: MAPA DE CARRETERA -->
  <g transform="translate(80, 0)">
    <!-- Área de Mapa -->
    <rect width="880" height="540" fill="#131B2B"/>
    
    <!-- Calles / Carreteras Principales -->
    <path d="M-20,420 L900,120" stroke="#26354D" stroke-width="24" stroke-linecap="round"/>
    <path d="M420,560 L460,-20" stroke="#374A67" stroke-width="38" stroke-linecap="round"/>
    
    <!-- Ruta Activa en Cian Brillante -->
    <path d="M450,540 L450,280 L880,130" stroke="#33CCFF" stroke-width="18" stroke-linecap="round" stroke-linejoin="round" opacity="0.9"/>
    
    <!-- Auto del Usuario -->
    <g transform="translate(450, 360)">
      <polygon points="0,0 -30,-80 30,-80" fill="#33CCFF" opacity="0.2"/>
      <ellipse cx="0" cy="0" rx="20" ry="24" fill="#33CCFF" stroke="#FFFFFF" stroke-width="3"/>
      <!-- Parabrisas y Ojos -->
      <ellipse cx="0" cy="-4" rx="14" ry="12" fill="#0B3047"/>
      <circle cx="-5" cy="-5" r="3" fill="#FFFFFF"/>
      <circle cx="-5" cy="-5" r="1.5" fill="#000000"/>
      <circle cx="5" cy="-5" r="3" fill="#FFFFFF"/>
      <circle cx="5" cy="-5" r="1.5" fill="#000000"/>
    </g>

    <!-- Amigo Hablando en el Mapa (Alex) con Halo de Audio -->
    <g transform="translate(280, 220)">
      <circle cx="0" cy="0" r="36" fill="none" stroke="#00D664" stroke-width="3" opacity="0.7"/>
      <circle cx="0" cy="0" r="22" fill="#00D664" opacity="0.3"/>
      <ellipse cx="0" cy="0" rx="16" ry="20" fill="#00E676"/>
      <rect x="-35" y="-36" width="70" height="22" rx="11" fill="#00D664"/>
      <text x="0" y="-21" font-size="11" font-weight="900" fill="#072614" text-anchor="middle">🎙️ Alex (400m)</text>
    </g>

    <!-- TARJETA DE NAVEGACIÓN SUPERIOR IZQUIERDA -->
    <g transform="translate(24, 24)" filter="url(#dhu-shadow)">
      <rect width="360" height="110" rx="28" fill="#1E293B" stroke="#33CCFF" stroke-width="2"/>
      <rect x="18" y="18" width="74" height="74" rx="20" fill="#33CCFF"/>
      <!-- Flecha de maniobra -->
      <path d="M60,65 L44,65 C38,65 34,61 34,55 L34,38 M26,46 L34,36 L42,46" 
            stroke="#091B29" stroke-width="6" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
      
      <text x="108" y="52" font-size="28" font-weight="900" fill="#FFFFFF">En 500 m</text>
      <text x="108" y="78" font-size="16" font-weight="700" fill="#94A3B8">Incorporación a Carretera Federal</text>
    </g>

    <!-- BANNER DE AUDIO DINÁMICO EN LA CONSOLA (HUD SUPERIOR) -->
    <g transform="translate(400, 24)" filter="url(#dhu-shadow)">
      <rect width="450" height="60" rx="30" fill="#00D664"/>
      <circle cx="36" cy="30" r="18" fill="#0A331B"/>
      <text x="36" y="36" font-size="16" text-anchor="middle">📢</text>
      <text x="68" y="32" font-size="16" font-weight="900" fill="#072614">Alex transmitiendo...</text>
      <text x="68" y="48" font-size="12" font-weight="700" fill="#0D4726">"Tráfico detenido 2 km adelante en la curva"</text>
      <rect x="365" y="16" width="65" height="28" rx="14" fill="#0A331B"/>
      <text x="397" y="34" font-size="12" font-weight="800" fill="#00E676" text-anchor="middle">0:07</text>
    </g>

    <!-- PANEL DE CONTROL INFERIOR (ACTION STRIP CON PTT GIGANTE) -->
    <g transform="translate(24, 420)">
      <!-- Velocímetro Integrado -->
      <g filter="url(#dhu-shadow)">
        <rect width="160" height="96" rx="28" fill="#1E293B" stroke="#334155" stroke-width="2"/>
        <text x="50" y="58" font-size="44" font-weight="900" fill="#33CCFF">84</text>
        <text x="110" y="54" font-size="14" font-weight="700" fill="#94A3B8">km/h</text>
        <circle cx="130" cy="30" r="18" fill="#FFFFFF" stroke="#FE5F55" stroke-width="4"/>
        <text x="130" y="35" font-size="12" font-weight="900" fill="#000000" text-anchor="middle">90</text>
      </g>

      <!-- Selector de Canal en Consola -->
      <g transform="translate(180, 16)" filter="url(#dhu-shadow)">
        <rect width="260" height="64" rx="32" fill="#1E293B" stroke="#33CCFF" stroke-width="2"/>
        <circle cx="32" cy="32" r="10" fill="#00D664"/>
        <text x="52" y="37" font-size="15" font-weight="800" fill="#FFFFFF">Canal Comunitario (3km)</text>
      </g>

      <!-- BOTÓN PTT PARA PANTALLA TÁCTIL DEL AUTO (ZONA ULTRA-GRANDE PARA MANEJO SEGURO) -->
      <g transform="translate(560, 0)" filter="url(#dhu-shadow)">
        <rect width="290" height="96" rx="48" fill="#FE5F55" stroke="#FFFFFF" stroke-width="4"/>
        <circle cx="56" cy="48" r="28" fill="#FFFFFF"/>
        <!-- Micrófono -->
        <g transform="translate(46, 36)">
          <rect x="7" y="5" width="7" height="13" rx="3.5" fill="#FE5F55"/>
          <path d="M3,12 C3,17 18,17 18,12" stroke="#FE5F55" stroke-width="2.5" stroke-linecap="round" fill="none"/>
          <line x1="10.5" y1="18" x2="10.5" y2="22" stroke="#FE5F55" stroke-width="2.5"/>
        </g>
        <text x="96" y="44" font-size="20" font-weight="900" fill="#FFFFFF">PUSH TO TALK</text>
        <text x="96" y="66" font-size="12" font-weight="700" fill="#FFE5E5">Toca o usa botón de volante</text>
      </g>
    </g>
  </g>
</svg>
```

---

## Comparativa de Elementos UI de Waze vs. Nuestra Adaptación PTT

| Componente | Waze Estándar | Nuestra Solución de Audio Broadcast |
| :--- | :--- | :--- |
| **Avatares de Conductor** | Carrocerías Waze con ojos y estado de ánimo ("Moods"). | Carrocerías Waze + **anillos de ondas de audio pulsantes** cuando hablan. |
| **Reporte de Incidentes** | Menú táctil de 3 pasos (icono, tipo de peligro, confirmar). | **1 toque de voz (PTT):** "Ojo, bache en carril central". Manos libres y seguro. |
| **Alertas Recibidas** | Ventana emergente con icono y texto pequeño. | **Banner dinámico con streaming de audio en vivo** y atenuación automática de música. |
| **Grupos / Viajes compartidos** | Compartir ETA por enlace de WhatsApp. | **Canal de radio privado bidireccional (Convoy)** con telemetría en vivo. |
| **Interacción con el Auto** | Navegación estándar en Android Auto. | **Botón PTT nativo en ActionStrip** integrado con `AudioRecord` y `AudioTrack` de baja latencia. |

