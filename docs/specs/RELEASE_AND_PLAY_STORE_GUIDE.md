# Guía Numerada para Generar, Nombrar y Publicar Nuevas Versiones de Convoy

Procedimiento estándar verificado para compilar, versionar y publicar nuevas versiones de **Convoy** (`com.my.convoy.app`) en **Google Play Console** (Prueba interna, Prueba cerrada y Producción) y en el servidor `service-api/`.

---

## 1. Reglas de Nomenclatura y Versionado

Antes de compilar una nueva entrega, actualiza `versionCode` y `versionName` en [`mobile-app/app/build.gradle.kts`](../../mobile-app/app/build.gradle.kts):

1. **`applicationId` fijo:** mantener exactamente `"com.my.convoy.app"` (ficha `4976409917881588116` en Play Console) y nombre visible **`Convoy`**.
2. **`versionCode` (entero único creciente):** incrementar en `+1` respecto al último bundle subido a Play Console (`1` → `2` → `3`...). Google Play rechaza cualquier `.aab` que reutilice un `versionCode` ya subido.
3. **`versionName` (Semantic Versioning `MAJOR.MINOR.PATCH`):**
   * **`PATCH` (`1.0.1`, `1.0.2`):** correcciones de errores, ajustes de UI menores o compatibilidad SDK sin nuevas funciones.
   * **`MINOR` (`1.1.0`, `1.2.0`):** nuevas funcionalidades compatibles (ej. nuevas pantallas Android Auto, mejoras de caja o mapa).
   * **`MAJOR` (`2.0.0`):** cambios mayores de arquitectura o hitos de fase (ej. Fase 3 contable).
4. **Nombre de versión en Play Console:** usar el formato automático `versionCode (versionName)`, por ejemplo **`2 (1.0.1)`**, **`3 (1.1.0)`**.
5. **Etiqueta Git (opcional al mezclar a `main`):** `v<versionName>` (ej. `v1.0.1`).
6. **Compatibilidad SDK:** mantener `compileSdk = 36` y `targetSdk = 36` (exigido por Google Play) y `minSdk = 26` en flavor `mobile`.

---

## 2. Verificación Previa de Firma y Servidor

7. **Keystore de subida (fuera de Git):** confirmar que existen el keystore en `~/.android/keystores/convoy-release.jks` y las credenciales locales en `mobile-app/keystore.properties` (ambos excluidos por `.gitignore`).
8. **Respaldo obligatorio:** conservar una copia segura fuera del equipo de `convoy-release.jks` y `keystore.properties`.
9. **URL de servidor por defecto:** confirmar `convoy.server.url` en `mobile-app/local.properties` (ej. `ws://<IP_PUBLICA_O_DOMINIO>:8090`).
10. **Política de privacidad activa:** confirmar que `GET /privacy.html` responde `200 OK` en el servidor (`central-web/static/privacy.html` compilado hacia `service-api/public/privacy.html`).

---

## 3. Generación del Bundle `.aab` y APK `release` Firmados

11. **Actualizar versión en Gradle:** editar `versionCode` y `versionName` en [`mobile-app/app/build.gradle.kts`](../../mobile-app/app/build.gradle.kts).
12. **Compilar artefactos firmados:** ejecutar dentro de `mobile-app/`:
    ```bash
    cd mobile-app
    ./gradlew bundleMobileRelease assembleMobileRelease
    ```
13. **Verificar salidas generadas:**
    * **App Bundle para Google Play:** `mobile-app/app/build/outputs/bundle/mobileRelease/app-mobile-release.aab`.
    * **APK `release` firmado para descarga directa:** copiado automáticamente por Gradle a `service-api/assets/convoy.apk` (expuesto en `/api/app/convoy.apk`).
14. *(Si también se actualiza Central Web)*: ejecutar `cd central-web && npm run build` para regenerar `service-api/public/`.

---

## 4. Publicación en Prueba Interna (Google Play Console)

15. Entrar a **Google Play Console** → aplicación **Convoy** (`com.my.convoy.app`) → **Pruebas → Prueba interna**.
16. En la pestaña **Testers**, confirmar que la lista **`Testers internos Convoy`** esté seleccionada (o agregar nuevos correos Gmail de conductores y guardar).
17. En **Versiones**, pulsar **Crear nueva versión** (o **Editar lanzamiento** si hay borrador).
18. En **App bundles → Subir app bundles**, arrastrar o seleccionar `mobile-app/app/build/outputs/bundle/mobileRelease/app-mobile-release.aab`.
19. Confirmar que **Nombre de la versión** muestre el nuevo `versionCode (versionName)` (ej. `2 (1.0.1)`).
20. Escribir **Notas de la versión** en `es-419` describiendo los cambios puntuales para los testers.
21. Pulsar **Siguiente** → revisar la pantalla **Revisar y confirmar** y verificar **0 errores bloqueantes**.
22. Pulsar **Guardar y publicar** (el lanzamiento queda **`Activo / Disponible para testers internos`** de forma inmediata sin esperar revisión).
23. En **Ajustes avanzados → Factores de forma**, confirmar que **`Android Auto`** figure **`Activo`**.

---

## 5. Instalación y Prueba en Celular Real + Android Auto

24. Compartir el enlace de invitación de Prueba Interna con los testers:
    `https://play.google.com/apps/internaltest/4700428751264752299`
25. En el teléfono del conductor/tester:
    * Abrir el enlace con la misma cuenta Gmail agregada a la lista y pulsar **Aceptar invitación**.
    * **Desinstalar cualquier versión `debug` previa** de `com.my.convoy.app` (o antiguas `com.convoy.auto` / `com.convoy.radio`) para evitar conflicto de firmas.
    * Instalar o actualizar **Convoy** directamente desde **Google Play Store**.
26. *(Opcional por ADB)*: confirmar origen Play Store con `adb shell pm list packages -i com.my.convoy.app` (`installer=com.android.vending`).
27. Probar en carretera o con `cd mobile-app && ./run-dhu.sh` verificando mapa, PTT en segundo plano y permanencia en el lanzador de Android Auto junto a Waze.

---

## 6. Promoción a Prueba Cerrada y Producción

28. **Promover a Prueba cerrada (obligatorio antes de Producción):**
    * Ir a **Pruebas → Prueba cerrada**, seleccionar países/regiones y la lista de testers (Google exige **mínimo 12 testers** aceptados).
    * Promover la versión probada desde **Prueba interna** (o subir el `.aab`) y enviar a revisión desde **Resumen de publicación** (esto también envía la Ficha de Play Store y las declaraciones ya completadas).
29. **Cumplir ventana de prueba cerrada:** mantener al menos **12 testers activos durante 14 días consecutivos**.
30. **Solicitar acceso a Producción:** tras los 14 días, responder el cuestionario de acceso a Producción y promover la versión verificada al canal **Producción**.

---

## 7. Cierre en Git

31. Verificar que `keystore.properties`, `*.jks`, `mobile-app/publication/assets/`, `*.apk` y `*.aab` queden fuera de Git (`git status`).
32. Hacer commit en rama de trabajo, abrir PR a `main`, revisar checks y mezclar.
