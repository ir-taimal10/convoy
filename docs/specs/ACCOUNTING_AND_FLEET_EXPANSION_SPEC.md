# Especificación Ampliada: Contabilidad DIAN, Manifiestos, Mantenimiento, Flujo Dual y Hojas de Cálculo

Este documento consolida los requerimientos de gestión contable y de flota junto con la **estructura de las hojas de cálculo operativas** (`<AÑO> GASTOS.xlsx` y `<AÑO> <PLACA>.xlsx`), para extender el módulo financiero de **Convoy** en Fase 3.

---

## 1. Estructura Organizacional y Espacios Independientes

La operación contempla **dos espacios contables y cuentas administrativas independientes** configurables por propietario/socio:
* **`OWNER_A`** (*Propietario / Cuenta A*)
* **`OWNER_B`** (*Propietario / Cuenta B*)

Ambos espacios comparten la misma estructura de carpetas documentales, categorías tributarias y control de flujo de caja, manteniendo separados sus ingresos, egresos, saldos bancarios disponibles y soportes para contador / DIAN.

### Menú de Módulos Administrativos (Central Web)
1. **Gestión documental y contable – DIAN**
2. **Gestión de vehículos, conductores y manifiestos**
3. **Mantenimiento y vencimientos de cada vehículo**
4. **Control financiero y flujo de dinero**
5. **Registro de gastos, lectura automática (OCR), transportadoras y obligaciones**

---

## 2. Módulo 1: Gestión Documental y Contable – DIAN

### 2.1. Categorías por Propietario (`OWNER_A` / `OWNER_B`)
Categorías contables alineadas con las pestañas de la hoja de gastos anual:

| Categoría | Pestaña en `<AÑO> GASTOS.xlsx` | Uso / Ejemplos |
| :--- | :--- | :--- |
| **Combustible** | `COMBUSTIBLE` | Estaciones recurrentes (subtabla por proveedor) y otras estaciones |
| **Peajes** | `PEAJES` | Peajes físicos y telepeaje / tag electrónico |
| **Parqueaderos** | `PARQUEADERO` | Parqueo en ruta y patios |
| **Lavaderos** | `LAVADERO` | Lavado y engrase |
| **Repuestos** | `REPUESTOS` | Compras de repuestos y partes |
| **Seguros** | `SEGUROS` | Pólizas todo riesgo, SOAT y afines |
| **Salarios** | `SALARIOS` | Nómina y pagos laborales |
| **Enturnamiento** | `ENTURNAMIENTO` | Costos de enturnamiento en puerto/patio |
| **Comparendos** | `COMPARENDOS` | Multas e infracciones de tránsito |
| **Créditos / Obligaciones** | `OBLIGACIONES` | Cuotas de créditos o convenios por acreedor |
| **Comisiones** | *(columna `comisión` en hoja vehículo)* | Comisiones de carga o gestión |
| **Seguridad social** | *(egresos / planillas)* | Aportes en línea y planillas |
| **Cargue y descargue** | *(columna en hoja vehículo)* | Cuadrillas y maniobras de carga/descarga |

### 2.2. Regla Contable Crítica: Flujo Bancario vs. Gasto Tributario DIAN
> [!IMPORTANT]
> **Los movimientos bancarios no deben convertirse automáticamente en gastos tributarios.**
> * Un **anticipo enviado a un conductor**, una **devolución de dinero** del conductor o el **pago de una cuota de crédito** son movimientos de flujo de caja / cartera, **no** facturas deducibles DIAN como una factura de combustible o repuestos.
> * Todo registro debe distinguir explícitamente su naturaleza (`TAX_EXPENSE` deducible DIAN con NIT y soporte vs. `CASH_FLOW` / `BANK_TRANSFER` / `DEBT_PAYMENT`) para facilitar la auditoría del contador.

### 2.3. Campos por Registro DIAN y Funcionalidades Clave
Cada fila documental vincula su soporte digital (PDF o foto) con:
`Fecha | Empresa / prestador | Detalle | Valor | NIT | Propietario (OWNER_A/OWNER_B) | Categoría | Placa (opcional) | Soporte URL | Hash anti-duplicado`

Funcionalidades requeridas:
1. Subir facturas en **PDF**, fotografías y otros soportes digitales.
2. Clasificar cada documento por **propietario**, **categoría** y **vehículo**.
3. Consultar gastos filtrados por **mes, año, vehículo y categoría**.
4. **Detección y prevención de facturas duplicadas** (por hash de archivo y/o combinación `NIT + fecha + valor + número de factura`).
5. Generación automática del **libro Excel para contador** (una hoja por categoría + consolidaciones mensuales y anuales).
6. **Descarga empaquetada de soportes** organizados por períodos (mes/año/propietario/categoría) para presentación ante la DIAN.

---

## 3. Estructura de Hojas de Cálculo Operativas

El sistema de exportación y conciliación de Central Web debe respetar la estructura de los libros de Excel/Google Sheets usados en operación:

### 3.1. Libro de Gastos Tributarios (`<AÑO> GASTOS.xlsx`)
* **Organización por pestañas:** `COMBUSTIBLE`, `REPUESTOS`, `PARQUEADERO`, `ENTURNAMIENTO`, `LAVADERO`, `PEAJES`, `SALARIOS`, `OBLIGACIONES`, `COMPARENDOS`, `SEGUROS` (más las categorías adicionales de DIAN).
* **Layout interno en categorías con proveedores recurrentes (ej. `COMBUSTIBLE`):**
  1. **Subtablas por proveedor recurrente:** encabezado con Razón Social y NIT (ej. `Proveedor EDS A — NIT <NIT>`), columnas `FECHA | VALOR` y fila `TOTAL`.
  2. **Bloque consolidado de proveedores variables (`OTRAS EDS` / otros prestadores):** columnas `FECHA | VALOR | EMPRESA / PROVEEDOR | NIT`.

### 3.2. Libro Operativo por Vehículo (`<AÑO> <PLACA>.xlsx`)
Cada vehículo (placa) maneja una sábana de viajes con **27 columnas (`A` → `AA`)**:

| Col | Campo | Descripción / Regla |
| :--- | :--- | :--- |
| `A` | `NO` | Consecutivo numérico del viaje (`1, 2, 3...`). |
| `B` | `FECHA` | Fecha del viaje (`dd/mm/aa`). |
| `C` | `ORIGEN` | Ciudad/municipio de origen. |
| `D` | `DESTINO` | Ciudad/municipio de destino. |
| `E` | `porcentaje` | Porcentaje / participación base calculada sobre el flete. |
| `F` | `FLETE` | Valor bruto total pactado del viaje. |
| `G` | `ANTICIPO EMPRESAS DE CARGA` | Anticipo entregado/girado por la transportadora. |
| `H` | `SALDO` | Saldo teórico pendiente por cobrar a la transportadora (marcado como conciliado al pagarse). |
| `I` | `CONSIGNACION` | Valor neto efectivamente consignado por la transportadora (descontando retenciones). |
| `J` | `FECHA DE CONSIGNACIÓN` | Fecha real en que ingresó la consignación a cuenta. |
| `K` | `EMPRESA` | Nombre de la empresa transportadora cliente. |
| `L` | `MANIFIESTO` | Número de manifiesto de carga (ej. `M26-00001`). |
| `M` | `RETEFUENTE` | Retención en la fuente aplicada al viaje (típicamente 1% del flete). |
| `N` | `RETEICA` | Retención de ICA aplicada según municipio/empresa. |
| `O` | `PEAJES` | Gasto de peajes del viaje. |
| `P` | `COMBUSTIBLE` | Gasto de combustible del viaje. |
| `Q` | `PARQUEO` | Gasto de parqueadero. |
| `R` | `CAMBIO DE CHEQUE` | Costo financiero por cambio de cheque/efectivo. |
| `S` | `CARGUE Y DESCARGUE` | Pago de cuadrilla / cargue y descargue. |
| `T` | `LLANTAS` | Gastos de llantas / montallantas imputados al viaje. |
| `U` | `ENTURNAMIENTO` | Pago de enturnamiento. |
| `V` | `engrase` | Engrase y lubricación rápida. |
| `W` | `comisión` | Comisión del viaje / conductor. |
| `X` | `LAVADA` | Lavado del vehículo. |
| `Y` | `OTRO` | Otros gastos varios del viaje. |
| `Z` | `TOTAL GASTOS` | Suma de columnas `O` a `Y` ($\sum \text{gastos del viaje}$). |
| `AA` | `SALDO TOTAL` | Resultado neto del viaje tras descontar `TOTAL GASTOS`. |

---

## 4. Módulo 2: Vehículos, Conductores y Manifiestos

Cada vehículo tiene su ficha maestra por **placa** con un **conductor asignado permanentemente** (sin perjuicio de reasignaciones históricas):

1. **Cuentas de conductores:**
   * Fotografías o PDFs de liquidaciones/cuentas enviadas por el conductor.
   * Registro de viaje: fecha, valor, gastos asociados, anticipos recibidos, **saldo anterior**, **saldo pendiente por cobrar o pagar** y observaciones.
2. **Manifiestos de carga:**
   * Archivo **PDF del manifiesto**.
   * Número de manifiesto, fecha de expedición, placa, conductor, origen y destino.
   * Valor total del viaje (`FLETE`), retenciones (`RETEFUENTE`, `RETEICA`), anticipo y saldo pendiente.

---

## 5. Módulo 3: Mantenimiento y Vencimientos por Vehículo

Control preventivo y legal por cada placa:

| Elemento | Campos / Control | Alertas e Historial |
| :--- | :--- | :--- |
| **SOAT** | Fecha de vencimiento + soporte PDF | Recordatorio automático previo al vencimiento |
| **Tecnomecánica** | Fecha de vencimiento + soporte PDF | Recordatorio automático previo al vencimiento |
| **Seguro todo riesgo** | Fecha de vencimiento + aseguradora/póliza | Recordatorio previo y enlace a pagos |
| **Filtro de aire** | Fecha último cambio y próximo cambio | Alerta por fecha o kilometraje |
| **Filtro de combustible** | Fecha último cambio y próximo cambio | Alerta por fecha o kilometraje |
| **Llantas** | Posición, fecha de instalación, estado y kilometraje | Historial de cambios y rotación |
| **Mantenimiento preventivo** | Fecha, kilometraje, trabajos realizados, taller/proveedor y costo | Historial de reparaciones y costo acumulado por vehículo |

---

## 6. Módulo 4: Control Financiero y Flujo de Dinero (Cajas Duales)

Dos cuentas administrativas independientes: **Cuenta `OWNER_A`** y **Cuenta `OWNER_B`** (cada una con entradas, salidas y saldo disponible).

### 6.1. Entradas de Dinero (`CASH_IN`)
* **Conceptos:** `Anticipos de viajes` (consignaciones de transportadoras), `Saldos de viajes` (pagos finales), `Transferencias de conductores` (devolución de excedentes) y `Otros ingresos`.
* **Campos obligatorios:** `Fecha`, `Pagador (persona/empresa)`, `NIT o identificación`, `Concepto`, `Valor`, `Cuenta bancaria receptora` (`OWNER_A` / `OWNER_B` + banco), `Vehículo relacionado`, `Conductor relacionado (si aplica)`, `Número de manifiesto o viaje (si aplica)` y `Soporte de la transacción`.

### 6.2. Salidas de Dinero (`CASH_OUT`)
* **Categorías:** `Peajes` (telepeaje / físico), `Seguridad social` (planillas y aportes en línea), `Seguros` (cuotas todo riesgo por vehículo), `Llantas` (cuotas o compras), `Bancos` (cuotas de créditos por vehículo), `Repuestos`, `Talleres`, `Conductores` (envíos para cubrir gastos de viaje) y `Otros` (gastos administrativos/operativos).
* **Campos:** identificación básica, beneficiario, fecha, vehículo asociado, medio de pago y soporte.

### 6.3. Flujos de Transferencia Empresa ↔ Conductor ↔ Transportadora
1. **Empresa → Conductor:** registra salida de dinero en la cuenta administrativa (`OWNER_A` / `OWNER_B`) **y** abono/anticipo en la cuenta del conductor (sin marcarlo como gasto DIAN).
2. **Conductor → Empresa (devolución):** registra entrada de dinero en la cuenta administrativa y disminuye el saldo pendiente del conductor.
3. **Transportadora → Empresa:** registra el ingreso del anticipo o del saldo del manifiesto y actualiza la cartera de la transportadora.

---

## 7. Módulo 5: Lectura Automática (OCR), Transportadoras y Obligaciones

### 7.1. Lectura Automática (OCR) de Cuentas de Conductores
Flujo guiado de 7 pasos:
1. Subir fotografía o PDF de la cuenta enviada por el conductor.
2. Reconocer automáticamente fechas, valores y conceptos de gastos.
3. Identificar anticipos, saldos anteriores y devoluciones.
4. Calcular automáticamente los totales.
5. Presentar el borrador estructurado al administrador para **revisión y corrección humana**.
6. Guardar la cuenta aprobada junto con su fotografía/PDF original.
7. Actualizar automáticamente el control financiero del vehículo y del conductor.

### 7.2. Directorio de Empresas Transportadoras y Control de Mora
* **Registro único por empresa:** `Razón social`, `NIT`, `Datos de contacto`, historial de viajes realizados, anticipos recibidos, saldos pendientes de pago, pagos recibidos, fechas de consignación y manifiestos asociados.
* **Control de saldos y alerta de mora:** registrar valor total del manifiesto, anticipo recibido, saldo pendiente, valor efectivamente consignado y fecha de pago. **Si transcurre 1 mes (30 días) sin recibir el pago del saldo, generar una alerta automática de seguimiento.**

### 7.3. Control de Obligaciones Financieras
* **Registro por deuda/crédito:** `Entidad bancaria o persona acreedora`, `Vehículo relacionado`, `Valor de la cuota`, `Fecha límite de pago`, `Número de cuotas pendientes`, `Saldo total de la deuda`, `Historial de pagos` y `Soporte de cada pago`.

---

## 8. Modelo de Datos Propuesto sobre `service-api/data/convoy.db` (Fase 3)

Extiende las tablas existentes de Fase 2 (`drivers`, `trips`, `cash_movements`) sin romper compatibilidad:

| Tabla nueva | Campos principales | Relación con tablas actuales |
| :--- | :--- | :--- |
| **`vehicles`** | `plate` (PK), `owner_account` (`OWNER_A`\|`OWNER_B`), `assigned_driver_id`, `brand_model`, `current_odometer_km` | Vincula cada placa con su conductor fijo (`drivers.driver_id`). |
| **`carriers`** | `carrier_id` (PK), `business_name`, `nit` (UNIQUE), `contact_info` | Directorio único de empresas transportadoras (`trips.client_name`). |
| **`manifests`** | `manifest_id` (PK), `trip_id`, `vehicle_plate`, `carrier_id`, `manifest_number`, `issued_at`, `freight_total`, `retefuente`, `reteica`, `advance_amount`, `pending_balance`, `consigned_amount`, `consigned_at`, `pdf_url`, `overdue_alert_at` | Vinculado a `trips.trip_id`; alimenta columnas `E..N` de `<AÑO> <PLACA>` y alerta de 30 días. |
| **`dian_documents`** | `doc_id` (PK), `owner_account` (`OWNER_A`\|`OWNER_B`), `category`, `doc_date`, `provider_name`, `provider_nit`, `detail`, `amount`, `vehicle_plate`, `file_url`, `file_sha256`, `created_at` | Solo gastos tributarios DIAN (separado de transferencias/créditos); `file_sha256` evita duplicados. |
| **`admin_ledger`** | `entry_id` (PK), `owner_account` (`OWNER_A`\|`OWNER_B`), `direction` (`IN`\|`OUT`), `concept_or_category`, `party_name`, `party_nit`, `amount`, `bank_account`, `payment_method`, `vehicle_plate`, `driver_id`, `manifest_id`, `support_url`, `entry_date` | Cajas administrativas duales (`OWNER_A` / `OWNER_B`) + transferencias con conductores. |
| **`vehicle_maintenance`** | `item_id` (PK), `vehicle_plate`, `item_type` (`SOAT`\|`TECNO`\|`INSURANCE`\|`AIR_FILTER`\|`FUEL_FILTER`\|`TIRES`\|`PREVENTIVE`), `last_date`, `next_due_date`, `odometer_km`, `provider_name`, `cost`, `notes`, `support_url` | Vencimientos legales, mantenimientos y alertas. |
| **`financial_obligations`** | `obligation_id` (PK), `creditor_name`, `vehicle_plate`, `installment_amount`, `due_day_or_date`, `remaining_installments`, `total_debt_balance`, `status` | Créditos bancarios / acreedores (`obligation_payments` para historial + soporte). |
