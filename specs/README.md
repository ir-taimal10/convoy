# Specs & Mockups: Waze Audio Broadcast (Convoy Auto)

Este directorio contiene las especificaciones visuales, de interacción y mockups a color para la aplicación **Convoy Auto**, diseñada con la **identidad visual moderna de Waze** y enfocada en la **difusión de audio efímero (Broadcast PTT / Radio Convoy)**.

---

## 📂 Archivos en esta Carpeta

| Archivo | Descripción |
| :--- | :--- |
| **[MOCKUPS_GALLERY.md](file:///Users/Ivan/DV/android-auto/specs/MOCKUPS_GALLERY.md)** | **Galería de mockups vectoriales SVG a todo color**. Se renderizan directamente en Markdown mostrando la pantalla de navegación, el estado de transmisión PTT, el gestor de canales y la consola de Android Auto. |
| **[DESIGN_SPECS.md](file:///Users/Ivan/DV/android-auto/specs/DESIGN_SPECS.md)** | **Especificación completa del Sistema de Diseño**: Paleta cromática oficial de Waze (`#33CCFF`, `#FE5F55`, `#FECA14`, `#00D664`), tipografía, componentes rounded-pill, arquitectura de audio y flujos de usuario. |
| **[mockup_interactive.html](file:///Users/Ivan/DV/android-auto/specs/mockup_interactive.html)** | **Prototipo interactivo en HTML + Tailwind**. Permite alternar pantallas, hacer clic sostenido en el botón PTT para escuchar los tonos reales de radio CB (Roger Beep) y ver la animación de transmisión en vivo. |

---

## 🎨 Identidad Visual Waze Aplicada

1. **Estética Lúdica y Neo-Brutalismo Amable:**
   - Botones estilo píldora (`rounded-full`) con sombras marcadas (`box-shadow: 0 6px 0 rgba(...)`).
   - Tarjetas flotantes con radios de esquina pronunciados (`rounded-3xl` / 28px).
   - Avatares de vehículos con "estados de ánimo" (Moods) y ojos amigables característicos de Waze.

2. **La Innovación: Halos de Onda Sonora (Audio Halo):**
   - En el mapa, los vehículos de los conductores que están hablando en vivo emiten **anillos concéntricos de audio** (`#00D664` verde o `#33CCFF` cian).
   - Una barra flotante superior (*Audio HUD*) muestra el nombre del conductor, distancia y fragmento del mensaje.

3. **Botón PTT (Push-to-Talk) Central:**
   - Color **Waze Coral / Rojo Alerta (`#FE5F55`)** de gran tamaño táctil para accionarlo sin apartar la vista de la conducción.
   - Retroalimentación auditiva inmediata con tono de apertura (Chirp) y tono de confirmación de fin de transmisión (Roger Beep).

