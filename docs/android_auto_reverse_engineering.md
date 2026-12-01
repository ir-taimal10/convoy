# Análisis e Ingeniería Inversa de Android Auto (Gearhead 17.9+)
## Validación de Paquetes y Visibilidad de Apps en el Launcher

Este documento detalla el proceso de ingeniería inversa, desensamblado de bytecode DEX y análisis forense realizado sobre **Android Auto (Gearhead 17.9.664044-release)** en un dispositivo Samsung Galaxy S23+ (Android 14 / One UI 6.1). 

Explica por qué aplicaciones desarrolladas localmente e instaladas vía ADB/Android Studio no aparecen en la grilla de aplicaciones de la pantalla del vehículo y cómo Android Auto valida internamente los paquetes.

---

## 1. Planteamiento del Problema

Durante pruebas de ruta en vehículos reales con Android Auto, la proyección USB/Inalámbrica se establece con éxito y los servicios en segundo plano (como GPS o WebSockets) funcionan correctamente. Sin embargo:
- La aplicación **no aparece en la lista de aplicaciones (Launcher/Cajón de apps)** en la pantalla del vehículo.
- `CarAppService` nunca es instanciado por el host de Android Auto (`0` llamadas a `onCreateSession`).
- Incluso instalando el APK mediante `adb install -i "com.android.vending"`, el vehículo continúa sin mostrar el icono.

---

## 2. Metodología de Extracción e Inspección

### 2.1. Localización del APK de Android Auto (Gearhead) en el Dispositivo
```bash
adb shell pm path com.google.android.projection.gearhead
# Resultado:
# package:/data/app/~~hcAhgKKEjjKkDLtkVMG7mw==/com.google.android.projection.gearhead-qW46MJOhIaU52Pn--MKUcA==/base.apk
```

### 2.2. Extracción de `base.apk` y Descompresión Multi-DEX
```bash
adb pull /data/app/~~hcAhgKKEjjKkDLtkVMG7mw==/com.google.android.projection.gearhead-qW46MJOhIaU52Pn--MKUcA==/base.apk /tmp/gearhead_base.apk
mkdir -p /tmp/gearhead_dex
unzip -q -o /tmp/gearhead_base.apk "*.dex" -d /tmp/gearhead_dex
```

El APK contiene 4 archivos DEX principales (`classes.dex`, `classes2.dex`, `classes3.dex`, `classes4.dex`).

### 2.3. Herramientas Utilizadas
- `apkanalyzer`: Para volcar el `AndroidManifest.xml` compilado de Gearhead.
- `dexdump` (Android Build Tools 34.0.0): Para desensamblado de opcodes de la máquina virtual Dalvik/ART.
- Scripts Python para parsear la cabecera binaria DEX (`string_ids`, `type_ids`, `method_ids`, `class_defs`, `code_items`).

---

## 3. Hallazgos Técnicos y Análisis de Bytecode

### 3.1. La Clase Validadora: `CAR.VALIDATOR` (`Ljem;`)
En `classes.dex` de Gearhead, se localizó el tag de depuración `CAR.VALIDATOR` (`string_id 5683`) asociado a la clase ofuscada `Ljem;`.

Al rastrear las cadenas de texto del validador alrededor del offset `0x789d0c`, se descubrieron los siguientes mensajes de control internos:

```text
CAR.VALIDATOR
com.google.android.gms.car.application
Resource not found [%s]
com.google.android.gms.car.category.CATEGORY_PROJECTION
Skip meta-data checks; OEM application type
Skip meta-data checks; first-party skip list
Package DENIED; null package name
Package DENIED; package is disabled
Package DENIED; block listed
Package is allowed native app category [%s]
Package DENIED; Not allowed native app %s [%s]
Package is allowed native app [%s]
Package DENIED; Uses for %s not defined [%s]
Package DENIED; package not found [%s]
Package is not a first party package [%s]
Removing cached value for %s
Play store not google signed
isPackageInstalledByPlayCheck service not connected
Finsky.IsValid
Swallowing Exception thrown by remote Play Store method.
SecurityException invoking remote Play Store method.
Play store died
Package is not installed by play [%s]
Package DENIED; failed all other checks [%s]
```

### 3.2. Mecanismo de Verificación con Google Play Store (`Finsky.IsValid`)
Al momento de construir la lista de aplicaciones para el lanzador (`GhAppLauncherService`), Gearhead evalúa cada paquete del dispositivo mediante una llamada IPC remota al servicio de Google Play Store:

1. **Llamada a `Finsky.IsValid`**:
   - En el bytecode (offset `0x32babe`), Gearhead envía un `Parcel` al servicio `com.android.vending` con el nombre de paquete y la firma criptográfica.
   - En Android 14, `PackageManager` registra:
     ```text
     installerPackageName=com.android.vending
     initiatingPackageName=com.android.shell
     packageSource=1 (PACKAGE_SOURCE_OTHER)
     signatures=[f468d89e] (Debug Keystore)
     ```
   - Aunque se use la bandera `-i com.android.vending` en `adb install`, el Package Manager del sistema no altera el `initiatingPackageName`. Google Play Store consulta su base de datos en la nube y confirma que la firma de depuración no coincide con ninguna publicación oficial.
   - Resultado: `Finsky.IsValid` retorna `false`.

2. **Consecuencia si no hay bypass**:
   - Si la verificación falla, se imprime internamente:
     `Package is not installed by play [com.convoy.auto]`
     `Package DENIED; failed all other checks [com.convoy.auto]`
   - El lanzador **elimina silenciosamente** el paquete de la lista que se proyecta en el vehículo.

---

### 3.3. El Bypass de Fuentes Desconocidas (`allow_unknown_sources`)

Al buscar las referencias al flag de configuración `allow_unknown_sources` en el bytecode, se descubrió la función de consulta en `classes.dex` (offset `0x5e1b34` - `0x5e1b54`), correspondiente al método `Ljem;->D`:

```
// Desensamblado Dalvik del método Ljem;->D()Z:
0x5e1b38: const-string v0, "carservice"
0x5e1b3e: invoke-virtual {v2, v0, v1}, Context->getSharedPreferences(String, int)
0x5e1b46: const-string v0, "allow_unknown_sources"
0x5e1b4a: invoke-interface {v2, v0, v1}, SharedPreferences->getBoolean(String, boolean)
0x5e1b52: return v2
```

#### Matriz de Decisión del Validador:
$$\text{Visibilidad} = \text{Finsky.IsValid}(\text{pkg}) \lor (\text{SharedPreferences}(\text{"carservice"}).\text{getBoolean}(\text{"allow_unknown_sources"}, \text{false}))$$

- Si **`allow_unknown_sources` es `false`**: La aplicación debe estar certificada por Google Play Store; de lo contrario, es denegada.
- Si **`allow_unknown_sources` es `true`**: Gearhead omite la restricción de Google Play y permite que la app se registre en el lanzador del automóvil.

---

### 3.4. Reglas del Descriptor XML (`automotive_app_desc.xml`)

En el bytecode de `classes.dex` (offset `0x32b892`), se identificó la validación del descriptor XML declarado bajo `<meta-data android:name="com.google.android.gms.car.application" />`:

```
Package DENIED; Uses for %s not defined [%s]
```

Gearhead lee los recursos del paquete llamando a `PackageManager.getResourcesForApplication()`. Según el estándar oficial de Android for Cars App Library, las únicas capacidades válidas dentro de `<automotiveApp>` son:

```xml
<automotiveApp>
    <!-- Para apps basadas en Android for Cars App Library (Navegación, POI, IoT) -->
    <uses name="template" />
    
    <!-- Para reproductores de música / podcasts (MediaBrowserServiceCompat) -->
    <uses name="media" />
    
    <!-- Para servicios de mensajería (SMS/Chat notifications) -->
    <uses name="notification" />
</automotiveApp>
```

> **Error Común Detectado**: Incluir `<uses name="navigation" />` dentro de `<automotiveApp>` es inválido conforme a la especificación de Google. Si el analizador XML encuentra etiquetas de capacidad no registradas, puede disparar el descarte del paquete con `Uses for %s not defined`.

---

### 3.5. Categorías Soportadas en `CarAppService`

En el `AndroidManifest.xml`, el servicio de coche debe declarar las categorías correctas en su `intent-filter`:

```xml
<service
    android:name=".car.ConvoyCarAppService"
    android:exported="true"
    android:icon="@mipmap/ic_launcher"
    android:label="@string/car_app_name">
    
    <intent-filter>
        <action android:name="androidx.car.app.CarAppService" />
        <!-- Categoría Navegación (Turn-by-turn / Map Surface) -->
        <category android:name="androidx.car.app.category.NAVIGATION" />
        <!-- Categoría POI (Puntos de Interés / Localización en mapa) -->
        <category android:name="androidx.car.app.category.POI" />
    </intent-filter>

    <meta-data
        android:name="androidx.car.app.category"
        android:value="androidx.car.app.category.NAVIGATION" />
</service>
```

Declarar ambas categorías (`NAVIGATION` y `POI`) asegura compatibilidad tanto con lanzadores estrictos de navegación como con la vista general de aplicaciones de Android Auto.

---

## 4. Procedimiento de Configuración en el Teléfono

Dado que la preferencia `allow_unknown_sources` reside en el archivo interno `carservice.xml` (protegido por SELinux y el UID `10266` de Gearhead), no puede modificarse directamente por ADB sin permisos de superusuario (`root`). 

El desarrollador o usuario de pruebas debe habilitarlo a través de la interfaz de Android Auto:

1. Abrir **Ajustes** en el teléfono móvil $\rightarrow$ **Dispositivos conectados** $\rightarrow$ **Android Auto** (o buscar "Android Auto" en el menú de Ajustes).
2. Desplazarse al final de la pantalla hasta encontrar la sección **Versión**.
3. **Pulsar 10 veces continuas** sobre el texto de "Versión" hasta que aparezca la alerta:  
   *¿Permitir ajustes de desarrollo?* $\rightarrow$ Presionar **Aceptar**.
4. Tocar el menú de **3 puntos verticales** en la esquina superior derecha $\rightarrow$ seleccionar **Ajustes de desarrollador**.
5. Localizar y activar la casilla de verificación **Fuentes desconocidas** (*Unknown sources*).
6. En la opción **Modo de la aplicación** (*Application Mode*), seleccionar **Desarrollador**.
7. Regresar al menú principal de Android Auto, ingresar a **Personalizar menú de apps** (*Customize launcher*) y verificar que la aplicación de desarrollo esté marcada con su checkbox.

---

## 5. Scripts de Utilidad para Diagnóstico Rápido

### Verificar registro del servicio en el Administrador de Paquetes:
```bash
adb shell cmd package query-services -a androidx.car.app.CarAppService | grep -i convoy
```

### Abrir directamente la pantalla de Ajustes de Android Auto:
```bash
adb shell am start -n com.google.android.projection.gearhead/.companion.settings.DefaultSettingsActivity
```

### Monitorear conexiones en vivo de Android Auto:
```bash
adb logcat -v time -s ConvoyDiag:D CarAppLibrary:D CarConnection:D
```
