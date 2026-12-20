# Plan — #20 · Completar los datos de Estado que salen sin lectura

Fecha: 2026-12-20. Estado: **implementado** (`feat/20-cobertura-estado`), a falta de Q-T20. Copia del documenter; las respuestas de Tomás y lo que se apartó del plan están al final, en «Desviaciones».

Rama: `feat/20-cobertura-estado` (desde `main` en `9aee134`). Issue: https://github.com/techtsantana/kia-connect-android/issues/20
(`enhancement`, `en-curso`). Repo sin agentes propios (`.claude/agents/` no existe).

## Contexto

Q-T9 (comentarios de #9, 2026-12-20, sin valores), con el coche real de Tomás. El coche **no es CCS2**: la app dice «Este
coche no admite la lectura forzada», y `StatusScreen.kt:319-320` solo la ofrece con `ccs2ProtocolSupport` distinto de
null y de 0.

| Qué | Cómo sale |
|---|---|
| Autonomía eléctrica y de combustión | «sin lectura» |
| Consumo medio acumulado, del trayecto y desde el repostaje | «sin lectura» |
| Techo solar | «sin lectura» |
| Presión de cada rueda (las cuatro) | «sin lectura» |
| Aviso de fallo de la 12 V | «sin lectura» |
| Temperatura exterior | «sin lectura» |
| Asientos | «código 2» |
| Contador | 18 peticiones gastadas, frente a las 5 previstas |

El resto de Estado se lee bien: combustible, autonomía total, odómetro, cierres, luces, aviso de presión baja, 12 V, clima
y avisos.

### Qué se ha comprobado

**1. El estado de un coche sin CCS2 pasa por el mapper adecuado. No hace falta un mapper del formato antiguo para leer el
estado.**

- `KiaReadApi.cachedStatus` (`data/net/KiaReadApi.kt:57-60`) pide siempre `…/ccs2/carstatus/latest`. Manda la cabecera
  `Ccuccs2protocolsupport` con el valor del coche, que para el de Tomás es 0. `KiaResponseParser.parseCarStatus`
  (`core/api/KiaResponseParser.kt:43-46`) lo pasa siempre por `Ccs2StatusMapper`.
- Upstream hace lo mismo. En `KiaUvoApiEU.py:490-508` (copia `upstream-125bf82`), `update_vehicle_with_cached_state` pide
  `/ccs2/carstatus/latest` para **todos** los coches («The vendor app reads cached status from the CCS2 endpoint for every
  car (issue #1546)») y lo mapea con `_update_vehicle_properties_ccs2`.
- Q-T9 lo confirma: puertas, luces, 12 V, clima y avisos se leen por rutas CCS2. El servidor devuelve forma CCS2 también
  para este coche.
- El formato antiguo (`vehicleStatus.*`, con `_update_vehicle_properties`, `KiaUvoApiEU.py:600-1093`) solo aparece en la
  **lectura forzada** de coches sin CCS2 (`force_refresh_vehicle_state`, `KiaUvoApiEU.py:537-548` →
  `_get_forced_vehicle_state`, `ApiImplType1.py:2303-2314`, `GET …/status`). La app no la hace. Ver «Fuera de alcance».

**2. Las rutas de `Ccs2StatusMapper` coinciden con las de upstream** (`ApiImplType1.py:670-1420`) en todos los campos de
la tabla:

| Campo | Ruta (relativa a `state.Vehicle`) | Nuestro código | Upstream |
|---|---|---|---|
| Autonomía EV / combustión | `Drivetrain.FuelSystem.DTE.EV` / `.ICE` | `Ccs2StatusMapper.kt:117-131` | `ApiImplType1.py:1121-1180` |
| Consumos | `Drivetrain.FuelSystem.AverageFuelEconomy.{Accumulated,Drive,AfterRefuel,Unit}` | `:102-115` | `:1407-1420` |
| Techo solar | `Body.Sunroof.Glass.Open` (solo 0/1) | `:40` | `:871-873` |
| Presión por rueda | `Chassis.Axle.Row{1,2}.{Left,Right}.Tire.Pressure` + `Chassis.Axle.Tire.PressureUnit` | `:199-221` | `:890-947` |
| Fallo de la 12 V | `Electronics.Battery.Auxiliary.FailWarning` | `:237` | `:964-967` |
| Temperatura exterior | `Cabin.HVAC.OutsideTemperature.{Value,Unit}` | `:247-248` | `:722-728` |
| Asientos | `Cabin.Seat.Row{1,2}.{Driver,Passenger,Left,Right}.Climate.State` | `:253-256` | `:746-757` |

Las líneas de `Ccs2StatusMapper.kt` son las del fichero en `9aee134`.

**3. Por qué salen «sin lectura».** El mapper deja en `null` tanto lo que **no llega** (la clave no está) como lo que
**llega sin dato** (un centinela o un tipo raro). El formateador (`StatusFormat.kt:30`, `onOff`/`distance`/`unverified`)
pinta los dos casos igual: `NO_READING`. Con las rutas bien, lo más probable es que el coche no mande esas claves (H20-1):
el servidor fabrica el CCS2 de un coche antiguo y no rellena lo que el coche no tiene. **No verificado**: lo confirma
Q20-1, sin gastar peticiones nuevas si «Estado» ya está leído.

**4. La autonomía EV/ICE depende del motor.**

- En upstream (`ApiImplType1.py:1135-1180`):
  - EV: la autonomía eléctrica es la total.
  - PHEV: `DTE.EV` y `DTE.ICE`.
  - HEV/ICE: ninguna de las dos («HEV/ICE have no plug and no EV-only range»).
- Nuestro mapper las lee sin mirar el motor. `StatusFormat` no recibe el motor.
- `VehicleDataViewModel.vehicle` (la ficha mínima de `SelectedVehicleCodec`) sí lleva `typeCode` y, por tanto,
  `engineType` (`SelectedVehicleCodec.kt:77-112`, `Vehicle.kt:7-20`).

**5. Asientos.**

- Tabla `SEAT_STATUS` de upstream (`const.py:115-126`):

  | Código | Significado |
  |---|---|
  | 0 | Off |
  | 1 | On |
  | 2 | Off |
  | 3 | Low Cool |
  | 4 | Medium Cool |
  | 5 | High Cool |
  | 6 | Low Heat |
  | 7 | Medium Heat |
  | 8 | High Heat |

- El «código 2» de Q-T9 es «Apagado».
- Hoy `StatusFormat.code()` (`StatusFormat.kt:261`) imprime «código N».

**6. Unidad de los consumos.**

- Upstream tiene `FUEL_ECONOMY_UNITS` (`const.py:61-75`): 0 km/L, 1 L/100km, 2 MPG, 3 MPG (UK), 4 km/kWh, 5 kWh/100km,
  6 mi/kWh, 7 km/kg, 8 kg/100km y 9 MPGe. El comentario dice que es una enumeración común a todos los motores.
- En `ApiImplType1.py:1406` hay un comentario contradictorio («Unit enum differs per powertrain»).
- Por eso se usa la tabla, pero queda como hipótesis H20-3 hasta Q-T20.

**7. Presión por rueda.**

- Con `PressureUnit` fuera de {0, 1, 2}, upstream anula las presiones. El ejemplo es un 3 en coches con TPMS indirecto,
  «no direct sensor, kia_uvo #1786» (`ApiImplType1.py:906-923`). Nuestro mapper hace lo mismo (`Ccs2StatusMapper.kt:203`).
- 255 es «sin lectura» (coche apagado o antes de circular, `ApiImplType1.py:930-933`).
- Hoy el código de unidad se pierde y el formateador no puede distinguir los casos.

**8. Las 18 peticiones.** No es un fallo demostrado:

- Toda petición HTTP cuenta, también las del login y la renovación. `RequestBudget` es el `RequestGate` de `KiaAuthApi` y
  de `KiaReadApi` (`AppContainer.kt:51-61`).
- Lo leído vive en la visita a `Home` (`VehicleDataViewModel.kt:74-84`). Cerrar la app o salir del coche lo olvida, y
  abrir una sección vuelve a costar.
- El plan de #9 (tabla «Coste por lectura») ya preveía 3 por pantalla con renovación y unas 15 con login.
- Sin un desglose no se sabe qué pasó. Lo que falta es **explicar el contador en la app**, no tocar el presupuesto.

**9. Precedentes.** Plan de #9 (`docs/superpowers/plans/2026-12-19-9-pantallas-datos.md`), ADR-0005 (presupuesto) y
ADR-0007 (pantallas de datos). Ninguna issue cerrada trata la cobertura de campos.

## Contraste de la investigación

No hubo informe de exploración (`research-*.md`). El orquestador pasó el resumen de Q-T9 y la sospecha de un mapper
equivocado.

| Punto | Qué dice el orquestador | Fuente primaria | Conclusión |
|---|---|---|---|
| ¿Un coche sin CCS2 se interpreta con rutas CCS2 por error? | Pregunta abierta | `KiaReadApi.kt:57-60`, `KiaUvoApiEU.py:490-508` (upstream #1546) y Q-T9 (las rutas CCS2 sí leen datos) | **Corregido**: es lo correcto. La lectura en caché siempre es CCS2. El formato antiguo es solo de la forzada |
| Faltan mapeos | Hipótesis | Tabla del punto 2: rutas idénticas a upstream | **Corregido**: no falta ninguna ruta. Falta distinguir «no llega» de «sin dato» y tener en cuenta el motor |
| Asientos «código 2» | Hay que traducirlos | `const.py:115-126` | **Verificado**: 2 = apagado |
| 18 peticiones en vez de 5 | Observación | `AppContainer.kt:51-61` y la tabla de costes de #9 | **No verificado** qué se gastó; es compatible con renovación, login o reaperturas (Q20-4) |

## Decisión

**Opción elegida.**

- El mapper anota qué campos opcionales **no llegan** (clave ausente o `null`): `VehicleStatus.notReported`.
- El formateador recibe el tipo de motor y saca esos campos de su bloque a un bloque final «No disponible en este coche».
  Cada uno va con «No lo envía este coche» o «No aplica a este motor».
- «sin lectura» queda solo para lo que llega sin dato.
- Además se traducen los asientos y la unidad de los consumos, se explica el contador en «Ajustes» y se mejora el texto de
  «sin lectura forzada».
- Ninguna petición nueva a Kia y nada nuevo en disco.

**Alternativas descartadas.**

- **Ocultar del todo lo que no llega.** Es más limpio, pero el usuario no sabe si la app falla o si el coche no lo manda.
  Era justo la duda de Q-T9. Con un bloque final se ve y no estorba (Q20-3 lo deja elegir).
- **Decidir por el equipamiento** con `vehicles` (año, modelo). Upstream no tiene una tabla así y no sería verificable.
  Lo que manda el coche es la mejor señal.
- **Un tipo de tres estados (`Reading<T>`) en cada campo de `VehicleStatus`.** Toca todo el modelo, el lector, el ViewModel
  y los tests de #3, #7 y #9 por 16 campos. El conjunto `notReported` da lo mismo con un cambio aditivo.
- **Decidirlo en la UI mirando `raw`.** Rompe `UiRulesTest.rawOnlyThroughRedactor`: la UI no toca el JSON de Kia.
- **Mapper del formato antiguo y lectura forzada sin CCS2 en #20.** Es otra tarea, con riesgo para la 12 V y la cuenta.
  Ver «Fuera de alcance».
- **Desglose del contador por tipo** (login, renovación, lectura), contado en el gate. Exige envolver `RequestBudget` o
  cambiar `RequestGate.tryAcquire()`, y `WiringRulesTest.budgetIsWired` exige que `KiaAuthApi` y `KiaReadApi` reciban
  `budget` directamente. Se cambia por «en esta visita» (en memoria, sin tocar `core/budget`) y un texto que explica qué
  cuesta.

**ADR: no.**

- No elige tecnología ni frontera.
- La regla «lo que no llega va al bloque No disponible» es de presentación. La deja el `documenter` en `AGENTS.md`
  («Parseo de la API» e «Interfaz»), como enmienda breve de ADR-0007 si lo cree oportuno.

## Contrato

Todo en Kotlin puro, salvo las pantallas y `strings.xml`. Nombres literales.

### `core/api/VehicleStatus.kt`

```kotlin
/** Campos opcionales cuya clave puede no llegar según el coche (#20). */
enum class StatusField {
    RANGE_EV, RANGE_ICE,
    ECONOMY_ACCUMULATED, ECONOMY_DRIVE, ECONOMY_AFTER_REFUEL,
    SUNROOF,
    TIRE_PRESSURE_FRONT_LEFT, TIRE_PRESSURE_FRONT_RIGHT, TIRE_PRESSURE_REAR_LEFT, TIRE_PRESSURE_REAR_RIGHT,
    BATTERY_FAIL_WARNING,
    OUTSIDE_TEMPERATURE,
    SEAT_DRIVER, SEAT_PASSENGER, SEAT_REAR_LEFT, SEAT_REAR_RIGHT,
}
```

- `VehicleStatus` gana `val notReported: Set<StatusField>`, justo **antes** de `raw`.
  - Definición: la ruta de la tabla de abajo no existe en `state.Vehicle` o su valor es `JsonNull`.
  - Una clave presente con valor ilegible (texto, 255, 4095…) **no** está en el conjunto: es «sin lectura».
- `toString` añade `notReported=$notReported` (nombres de enum) antes de `raw=<omitido>`. El resto del `toString` no
  cambia.
- `Tires` gana `val pressureUnitCode: Int?`, después de `unit`. Es el entero crudo de `Chassis.Axle.Tire.PressureUnit` con
  `JsonPaths.int`. `unit` sigue igual.

Rutas de `notReported` (en `Ccs2StatusMapper`, `private val FIELD_PATHS: Map<StatusField, String>`):

| `StatusField` | Ruta |
|---|---|
| `RANGE_EV` | `Drivetrain.FuelSystem.DTE.EV` |
| `RANGE_ICE` | `Drivetrain.FuelSystem.DTE.ICE` |
| `ECONOMY_ACCUMULATED` | `Drivetrain.FuelSystem.AverageFuelEconomy.Accumulated` |
| `ECONOMY_DRIVE` | `Drivetrain.FuelSystem.AverageFuelEconomy.Drive` |
| `ECONOMY_AFTER_REFUEL` | `Drivetrain.FuelSystem.AverageFuelEconomy.AfterRefuel` |
| `SUNROOF` | `Body.Sunroof.Glass.Open` |
| `TIRE_PRESSURE_FRONT_LEFT` | `Chassis.Axle.Row1.Left.Tire.Pressure` |
| `TIRE_PRESSURE_FRONT_RIGHT` | `Chassis.Axle.Row1.Right.Tire.Pressure` |
| `TIRE_PRESSURE_REAR_LEFT` | `Chassis.Axle.Row2.Left.Tire.Pressure` |
| `TIRE_PRESSURE_REAR_RIGHT` | `Chassis.Axle.Row2.Right.Tire.Pressure` |
| `BATTERY_FAIL_WARNING` | `Electronics.Battery.Auxiliary.FailWarning` |
| `OUTSIDE_TEMPERATURE` | `Cabin.HVAC.OutsideTemperature.Value` |
| `SEAT_DRIVER` | `Cabin.Seat.Row1.Driver.Climate.State` |
| `SEAT_PASSENGER` | `Cabin.Seat.Row1.Passenger.Climate.State` |
| `SEAT_REAR_LEFT` | `Cabin.Seat.Row2.Left.Climate.State` |
| `SEAT_REAR_RIGHT` | `Cabin.Seat.Row2.Right.Climate.State` |

`Ccs2StatusMapper.map` no cambia de firma, y el resto de campos sigue igual. Regla de accesores de `core/api/`: solo
`JsonPaths.path` y `as?`.

### `core/api/StatusCodes.kt` (nuevo)

Lleva la cabecera
`// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/const.py.` y una fila en
`THIRD_PARTY_NOTICES.md` con el commit `125bf82d93e5b7b8fd3f683acab15b11070a4ede`.

```kotlin
/** `Cabin.Seat.*.Climate.State` (SEAT_STATUS de upstream). */
enum class SeatClimate {
    OFF, ON, COOL_LOW, COOL_MEDIUM, COOL_HIGH, HEAT_LOW, HEAT_MEDIUM, HEAT_HIGH;
    companion object {
        /** 0, 2 → OFF; 1 → ON; 3..5 → COOL_LOW..COOL_HIGH; 6..8 → HEAT_LOW..HEAT_HIGH; otro o null → null. */
        fun fromCode(code: Int?): SeatClimate?
    }
}

/** `AverageFuelEconomy.Unit` (FUEL_ECONOMY_UNITS de upstream). */
enum class FuelEconomyUnit(val code: Int, val symbol: String) {
    KM_PER_L(0, "km/L"), L_PER_100KM(1, "L/100 km"), MPG(2, "mpg"), MPG_UK(3, "mpg (UK)"),
    KM_PER_KWH(4, "km/kWh"), KWH_PER_100KM(5, "kWh/100 km"), MI_PER_KWH(6, "mi/kWh"),
    KM_PER_KG(7, "km/kg"), KG_PER_100KM(8, "kg/100 km"), MPGE(9, "MPGe");
    companion object { fun fromCode(code: Int?): FuelEconomyUnit? }
}
```

Solo nombres de campo y una tabla de códigos públicos, ningún valor de la app oficial. Lo que no sea esto **no** se copia
de upstream.

### `ui/home/StatusFormat.kt`

- `fun blocks(status: VehicleStatus, engine: EngineType = EngineType.UNKNOWN): List<InfoBlock>`. El parámetro nuevo lleva
  valor por defecto, así que los usos existentes compilan.
- Orden: los siete bloques de hoy y, **solo si tiene filas**, un octavo bloque `UNAVAILABLE_TITLE`.
- Constantes nuevas (`const val`):
  - `NOT_SENT = "No lo envía este coche"`
  - `NOT_APPLICABLE = "No aplica a este motor"`
  - `NO_WHEEL_SENSOR = "Este coche no la mide (sin sensor en cada rueda)"`
  - `UNAVAILABLE_TITLE = "No disponible en este coche"`
- Reglas. «→ No disponible» quiere decir que la fila sale de su bloque y va al octavo con ese valor y la misma etiqueta:

| Fila (etiqueta actual) | Regla |
|---|---|
| «Autonomía eléctrica» | EV → `distance(range.total)`; HEV, ICE → No disponible `NOT_APPLICABLE`; PHEV, UNKNOWN → `RANGE_EV ∈ notReported` → No disponible `NOT_SENT`; si no, `distance(range.ev)` (null → «sin lectura») |
| «Autonomía de combustión» | EV, HEV, ICE → No disponible `NOT_APPLICABLE`; PHEV, UNKNOWN → como la anterior con `RANGE_ICE` y `range.ice` |
| «Consumo medio acumulado» / «del trayecto» / «desde el repostaje» | `ECONOMY_*` ∈ notReported → No disponible `NOT_SENT`. Si no: valor null → «sin lectura»; con `FuelEconomyUnit.fromCode(unitCode)` → `"${number(v)} ${unit.symbol}"`; con unidad desconocida → `"${number(v)} (unidad desconocida)"` |
| «Techo solar» | `SUNROOF` ∈ notReported → No disponible `NOT_SENT`; si no, como hoy |
| Neumáticos | Ver la regla de presiones, debajo |
| «Aviso de fallo» (12 V) | `BATTERY_FAIL_WARNING` ∈ notReported → No disponible `NOT_SENT`; si no, como hoy |
| «Temperatura exterior» | `OUTSIDE_TEMPERATURE` ∈ notReported → No disponible `NOT_SENT`; si no, como hoy |
| «Asiento del conductor» / «del acompañante» / «trasero izquierdo» / «trasero derecho» | `SEAT_*` ∈ notReported → No disponible `NOT_SENT`. Si no: `SeatClimate.fromCode(code)` → «Apagado», «Encendido», «Ventilación baja», «Ventilación media», «Ventilación alta», «Calefacción baja», «Calefacción media», «Calefacción alta»; código fuera de la tabla → «código N» (se conserva); null → «sin lectura» |

Regla de presiones. Se calcula `pressuresAvailable = tires.unit != null && alguno de los cuatro TIRE_PRESSURE_* ∉
notReported`.

- Si es `true`: las filas de rueda quedan como hoy (`tireRow`).
- Si es `false`:
  - cada fila de rueda muestra solo el aviso: «Presión baja» (con `warning = true`), «Sin aviso» o «sin lectura»;
  - se añade «Presión de cada rueda» a No disponible, con `NO_WHEEL_SENSOR` si `pressureUnitCode != null &&
    tires.unit == null`, y con `NOT_SENT` en otro caso.
- «Aviso de presión baja» no cambia.

Lo demás no cambia: `NO_READING`, `UNVERIFIED` (lo sigue usando `TripsFormat`), `dataTime`, `age`, `source`, y los
`toString` de `InfoRow`/`InfoBlock`. La función privada `unverified()` deja de usarse en Estado y se borra si queda sin
uso.

### `ui/home/BudgetFormat.kt`

`fun visitLine(used: Int?): String?`:

| `used` | Resultado |
|---|---|
| null | null |
| 1 | «En esta visita: 1 petición» |
| otro N ≥ 0 | «En esta visita: N peticiones» |

### `ui/home/VehicleDataViewModel.kt`

- `val visitUsed: StateFlow<Int?>`. Se calcula **solo** dentro de `readBudget()`, sin llamadas nuevas al gateway, y no se
  guarda en disco.
- Base: el primer `BudgetStatus` no nulo de la visita, como `(day, used)`.
- Con el mismo `day`: `visitUsed = (used - base.used).coerceAtLeast(0)`.
- Con otro `day`: la base pasa a `(day nuevo, 0)` y `visitUsed = used`.
- Con `status == null`, `visitUsed` no cambia.

### `ui/home/StatusScreen.kt` y `ui/home/SettingsScreen.kt`

- `StatusScreen`: `StatusFormat.blocks(view.status, data.vehicle.engineType)`.
- `SettingsScreen`: muestra `BudgetFormat.visitLine(visitUsed)` si no es null, y el texto nuevo `settings_costs`.

### `res/values/strings.xml`

- Cambia `status_force_unsupported`: «La lectura forzada solo existe para coches con el protocolo CCS2, y este no lo
  tiene. Lo que ves es lo último que el coche envió a Kia.»
- Nueva `settings_costs`: «Cuenta cada llamada a Kia: abrir una sección por primera vez en la visita, 1; «Actualizar», 1;
  cada día de viajes, 1; renovar la sesión, 2; iniciar sesión, unas 15; «Forzar lectura», 2. Volver a una sección ya
  leída, «Datos en crudo» y «Ajustes» no cuentan. Al cerrar la app o cambiar de coche se olvida lo leído, y abrir una
  sección vuelve a costar.»

Formato de error: sin cambios. Persistencia: sin cambios (ni `SecureEntry` ni claves de `request_limits`). Red: sin
cambios.

## Ficheros

Lista cerrada. Fuera de ella el implementer para y avisa. Rutas de código bajo
`app/src/main/java/io/github/techtsantana/kiaconnect/` (= `<main>`) y de tests bajo
`app/src/test/java/io/github/techtsantana/kiaconnect/` (= `<test>`).

- Nuevos:
  - `<main>/core/api/StatusCodes.kt`
  - `app/src/test/resources/fixtures/carstatus_latest_no_ccs2.json`
  - `<test>/core/api/StatusCodesTest.kt`
- Modificados:
  - `<main>/core/api/VehicleStatus.kt`
  - `<main>/core/api/Ccs2StatusMapper.kt`
  - `<main>/ui/home/StatusFormat.kt`
  - `<main>/ui/home/StatusScreen.kt`
  - `<main>/ui/home/BudgetFormat.kt`
  - `<main>/ui/home/SettingsScreen.kt`
  - `<main>/ui/home/VehicleDataViewModel.kt`
  - `app/src/main/res/values/strings.xml`
  - `THIRD_PARTY_NOTICES.md` (fila de `core/api/StatusCodes.kt`)
- Tests modificados:
  - `<test>/core/api/Ccs2StatusMapperTest.kt`
  - `<test>/ui/home/StatusFormatTest.kt`
  - `<test>/ui/home/BudgetFormatTest.kt`
  - `<test>/ui/home/VehicleDataViewModelTest.kt`
- Documentación (del `documenter`, no del implementer):
  - `AGENTS.md`
  - `README.md`, si menciona «sin lectura» o la forzada
  - `docs/superpowers/plans/2026-12-20-20-cobertura-estado.md` (copia de este plan, como en #9)

## Pasos

1. **`carstatus_latest_no_ccs2.json`** (nuevo, sintético).
   - Hipótesis H20-1 de lo que manda un coche sin CCS2: la forma CCS2 de `carstatus_latest_ice.json` **sin**:
     - `Drivetrain.FuelSystem.DTE.EV` ni `.ICE`;
     - `Drivetrain.FuelSystem.AverageFuelEconomy`;
     - `Body.Sunroof`;
     - `Chassis.Axle.Row*.*.Tire.Pressure` (sí `PressureLow` por rueda y `Chassis.Axle.Tire.PressureLow`);
     - `Electronics.Battery.Auxiliary`;
     - `Cabin.HVAC.OutsideTemperature`.
   - Con `Chassis.Axle.Tire.PressureUnit: 3` y los cuatro `Cabin.Seat.*.Climate.State: 2`.
   - `msgId` `00000000-0000-0000-0000-000000000020`. Sin VIN, matrícula, email ni coordenadas distintas de 0.
   - Patrón: `fixtures/carstatus_latest_ice.json` (copiar su estructura y quitar claves). La valida
     `FixturePrivacyTest`, que recorre todo `fixtures/`.
   - Si Q20-1 llega antes de implementar y no coincide con esta lista, la fixture sigue la respuesta de Tomás (solo
     claves). Si una clave llega pero con un tipo que no se entiende, **parar y avisar**: eso es otro mapeo, fuera de
     esta lista.
2. **`core/api/StatusCodes.kt`** (nuevo) — `SeatClimate` y `FuelEconomyUnit` del contrato.
   - Patrón: `EngineType.fromTypeCode` (`core/api/Vehicle.kt:7-20`) y `PressureUnit` (`core/api/VehicleStatus.kt:13`).
   - Fila nueva en `THIRD_PARTY_NOTICES.md` (patrón: la fila de `Ccs2StatusMapper.kt`).
   - Test: `StatusCodesTest`, que recorre las dos tablas, incluidos 2 → OFF, 9 → null y null → null.
3. **`core/api/VehicleStatus.kt`** — `StatusField`, `VehicleStatus.notReported`, `Tires.pressureUnitCode` y el
   `toString`.
   - Patrón: el `toString` actual (`VehicleStatus.kt:43-48`).
4. **`core/api/Ccs2StatusMapper.kt`** — rellena `notReported` con `FIELD_PATHS`: ausente o `JsonNull` → dentro. También
   `pressureUnitCode = state.int("Chassis.Axle.Tire.PressureUnit")`.
   - Patrón: `updatedAt` (`Ccs2StatusMapper.kt:51-53`, que ya distingue `JsonNull`) y los atajos `at`/`int` (`:275-281`).
   - Tests nuevos en `Ccs2StatusMapperTest`:
     - `noCcs2FixtureReportsMissingFields`;
     - `fullFixturesReportOnlyMissingRanges`;
     - `jsonNullCountsAsNotReported`;
     - `unreadableValueIsReported`;
     - `pressureUnitCodeIsKept`.
   - Además se actualiza `emptyStateGivesAllNullAndNoException`: `notReported = StatusField.entries.toSet()` y
     `pressureUnitCode = null`.
5. **`ui/home/StatusFormat.kt`** — `blocks(status, engine)` con las reglas del contrato y el octavo bloque.
   - Patrón: los bloques actuales (`StatusFormat.kt:65-190`) y `setpointWord` para el texto de los códigos (`:244-249`).
   - Tests en `StatusFormatTest`, nuevos:
     - `notSentFieldsGoToUnavailableBlock`;
     - `rangesFollowEngineType`;
     - `indirectTpmsShowsWarningsOnly`;
     - `seatsShowText`;
     - `economyShowsUnit`.
   - Y se actualizan:
     - `blocksInOrderWithUnits`: «código 2» → «Apagado»; el consumo, en «L/100 km» en vez de `UNVERIFIED`; el bloque
       final con `NOT_APPLICABLE` para las autonomías de un HEV;
     - `sentinelsShowNoReading`: llamado con `EngineType.PHEV`, porque la fixture trae `DTE.EV` 1023 y `DTE.ICE`, y debe
       seguir dando «sin lectura».
6. **`ui/home/BudgetFormat.kt`** — `visitLine`.
   - Patrón: `BudgetFormat.line` (`BudgetFormat.kt:16-25`).
   - Test: `BudgetFormatTest.visitLine`.
7. **`ui/home/VehicleDataViewModel.kt`** — `visitUsed` calculado dentro de `readBudget()` (`:297-301`). No añade llamadas:
   los recuentos de `budgetStatus` de los tests actuales (`creationMakesNoRequests`, `budgetRefreshedAfterEachRead`,
   `setDailyLimitCallsGateway`, `forceSuccessMarksSource`) **no cambian**.
   - Patrón: `_budget`/`_budgetReadable` (`:101-102`, `:297-301`).
   - Tests nuevos:
     - `visitUsageCountsFromFirstRead`: base 10, luego 13 → 3;
     - `visitUsageResetsOnNewDay`.
8. **`ui/home/StatusScreen.kt`, `ui/home/SettingsScreen.kt` y `strings.xml`** — pasar `data.vehicle.engineType`, mostrar
   `visitLine` y `settings_costs`, y el texto nuevo de `status_force_unsupported`.
   - Patrón: `Text(stringResource(R.string.settings_used, …))` (`SettingsScreen.kt:37`) y `BudgetLine`
     (`VehicleHomeScreen.kt:129-139`).
   - Sin test de UI de Compose (ADR-0006). Lo cubren los tests de los pasos 5-7 y Q-T20.
9. **Verificación** — push de la rama y run verde de `APK Android`. En local, `gitleaks git --redact --no-banner .`.

## Impacto

- **Capas.**
  - `core/api` sigue siendo Kotlin puro y sin red.
  - `ui/home` solo usa tipos de `core/api` (`EngineType`, `StatusField`, `SeatClimate`, `FuelEconomyUnit`). Ya importa
    `core/api` (`StatusFormat.kt:3-8`).
  - La UI no toca `raw` (`UiRulesTest.rawOnlyThroughRedactor` se mantiene).
  - `core/budget`, `core/read`, `core/auth` y `data/` no se tocan.
  - `WiringRulesTest` y `UiRulesTest` no cambian.
- **Agentes del repo**: ninguno (`.claude/agents/` no existe). Los globales los encadena el orquestador: el
  `security-auditor` en `plan`/`impl`/`doc`/`revision`/`final`, el `documenter` y el `reviewer`.
- **Otros sistemas**: ninguno. No hay peticiones nuevas a Kia, ni endpoints, ni cabeceras.
- **Datos y producción**:
  - nada en disco;
  - `VehicleStatus` sigue solo en memoria;
  - `visitUsed`, en memoria y por visita;
  - sin migración;
  - `request_limits`, sin cambios.
- **Privacidad**:
  - el `toString` nuevo solo lleva nombres de enum;
  - la fixture nueva es sintética y la vigila `FixturePrivacyTest`;
  - el bloque «No disponible» solo dice qué no envía el coche: es equipamiento, no un dato personal;
  - las capturas siguen permitidas en «Estado», como en #9.
- **Atribución**: `StatusCodes.kt` es derivado (MIT): cabecera y fila en `THIRD_PARTY_NOTICES.md`.

## Marcha atrás

- **Cómo**: no se despliega nada. Se revierte con un PR de `git revert <merge-commit>` sobre `main` (`AGENTS.md`, «Marcha
  atrás»). No hay datos que migrar ni copia que hacer.
- **Señales**:
  - `APK Android` en rojo en `main`;
  - en Q-T20, un campo que antes se leía (combustible, odómetro, cierres, 12 V, clima) pasa a «No disponible» o a «sin
    lectura»;
  - el bloque «No disponible» muestra una fila con valor numérico;
  - el contador baja al abrir «Ajustes» o «Datos en crudo».
- **Quién vigila**: Tomás en Q-T20. Lo anota en #20 sin valores.

## Verificación

- CI: workflow `APK Android` (`.github/workflows/android.yml`) = `./gradlew testDebugUnitTest lintDebug assembleDebug`
  más `secrets-scan` (gitleaks con `.gitleaks.toml` y el canario). Evidencia: la URL del run
  (`gh pr checks <pr>`, `gh run list -R techtsantana/kia-connect-android --workflow android.yml`).
- Regresión: la suite completa (418 tests en el último run de #9) más los nuevos. Entre ellos `FixturePrivacyTest`,
  `UiRulesTest`, `WiringRulesTest`, `NoLoggingInMainSourcesTest` y `KiaResponseParserTest`.
- En local, solo `gitleaks git --redact --no-banner .` y `git status`. No hay JDK 17 ni Android SDK.

## Criterios de aceptación

- **CA1** — Dada `carstatus_latest_no_ccs2.json`, `notReported` es exactamente:

  ```
  {RANGE_EV, RANGE_ICE, ECONOMY_ACCUMULATED, ECONOMY_DRIVE, ECONOMY_AFTER_REFUEL, SUNROOF,
   TIRE_PRESSURE_FRONT_LEFT, TIRE_PRESSURE_FRONT_RIGHT, TIRE_PRESSURE_REAR_LEFT, TIRE_PRESSURE_REAR_RIGHT,
   BATTERY_FAIL_WARNING, OUTSIDE_TEMPERATURE}
  ```

  · test: `Ccs2StatusMapperTest` › `noCcs2FixtureReportsMissingFields`
- **CA2** — Dadas `carstatus_latest_hev.json` y `carstatus_latest_ice.json`, `notReported == {RANGE_EV, RANGE_ICE}` · test:
  `Ccs2StatusMapperTest` › `fullFixturesReportOnlyMissingRanges`
- **CA3** — Dado un `state` con `"OutsideTemperature": {"Value": null}`, `OUTSIDE_TEMPERATURE ∈ notReported`. Con
  `"Value": "abc"` no está, y `outsideTemperature == null` · test: `jsonNullCountsAsNotReported` y
  `unreadableValueIsReported`
- **CA4** — Con `PressureUnit` 3, `tires.unit == null` y `tires.pressureUnitCode == 3` · test: `pressureUnitCodeIsKept`
- **CA5** — Dada `carstatus_latest_no_ccs2.json` y `EngineType.ICE`:
  - el último bloque es «No disponible en este coche»;
  - contiene «Autonomía eléctrica» y «Autonomía de combustión» con `NOT_APPLICABLE`;
  - contiene los tres consumos, «Techo solar», «Aviso de fallo» y «Temperatura exterior» con `NOT_SENT`;
  - contiene «Presión de cada rueda» con `NO_WHEEL_SENSOR`;
  - **ninguna** de esas etiquetas aparece en los siete primeros bloques con «sin lectura».

  · test: `StatusFormatTest` › `notSentFieldsGoToUnavailableBlock`
- **CA6** — Autonomías por motor:
  - EV: «Autonomía eléctrica» = autonomía total y «Autonomía de combustión» en No disponible;
  - PHEV con `DTE.EV`/`DTE.ICE`: las dos en su bloque;
  - HEV e ICE: las dos en No disponible (`NOT_APPLICABLE`).

  · test: `rangesFollowEngineType`
- **CA7** — Con `PressureUnit` 3 y `PressureLow` 1 en una rueda, esa fila es «Presión baja» con `warning = true`, las otras
  «Sin aviso», y no hay ninguna unidad de presión · test: `indirectTpmsShowsWarningsOnly`
- **CA8** — Asientos con los códigos 0, 2, 1, 6 y 5 → «Apagado», «Apagado», «Encendido», «Calefacción baja» y
  «Ventilación alta». El código 42 → «código 42». Con la fixture HEV, el conductor es «Apagado» · test: `seatsShowText` y
  `blocksInOrderWithUnits`
- **CA9** — Con la fixture HEV (`Unit` 1), «Consumo medio acumulado» = «5,2 L/100 km». Con `Unit` 99 →
  «5,2 (unidad desconocida)» · test: `economyShowsUnit`
- **CA10** — `carstatus_latest_sentinels.json` con PHEV sigue dando «sin lectura» en las presiones (255), la autonomía
  total (4095) y la eléctrica (1023), y ningún texto lleva «255», «4095» ni «1023» · test: `sentinelsShowNoReading`
- **CA11** — `SeatClimate.fromCode` y `FuelEconomyUnit.fromCode` cumplen sus tablas, y fuera de ellas dan null · test:
  `StatusCodesTest`
- **CA12** — `BudgetFormat.visitLine`: null → null; 1 → «En esta visita: 1 petición»; 3 → «En esta visita: 3 peticiones» ·
  test: `BudgetFormatTest` › `visitLine`
- **CA13** — Con `used` 10 en la primera lectura del contador y 13 en la siguiente, `visitUsed` es 3. Con un `day` nuevo y
  `used` 2, es 2. Ninguna prueba existente cambia su recuento de `budgetStatus` · test: `VehicleDataViewModelTest` ›
  `visitUsageCountsFromFirstRead` y `visitUsageResetsOnNewDay`
- **CA14** — `VehicleStatus.toString()` lleva `notReported=[…]`, solo con nombres de `StatusField`, y sigue terminando en
  `raw=<omitido>`. Hoy ya imprime los demás campos, y eso no cambia · test: `Ccs2StatusMapperTest` ›
  `noCcs2FixtureReportsMissingFields`
- **CA15** — `FixturePrivacyTest` pasa con la fixture nueva, y `UiRulesTest` y `WiringRulesTest` siguen verdes sin
  cambios · test: la suite en CI
- **CA16 (manual, Q-T20)** — En el coche de Tomás, «Estado»:
  - no muestra «sin lectura» en ninguno de los campos de la tabla de Q-T9 que el coche no envía;
  - los asientos salen con texto;
  - «Ajustes» muestra «En esta visita: N» y el texto de costes.

  No admite test automático: depende del JSON real de Kia.

### Q-T20 — prueba corta para Tomás

Con el APK release de `main`, tras el merge, con la misma verificación de SHA-256 y huella que en Q-T9. Se instala encima,
sin desinstalar ni borrar datos. **Coste previsto: 1 petición** (3 si toca renovar el token; unas 15 si sale el login).

| Paso | Acción | Peticiones | Qué comprobar |
|---|---|---|---|
| 1 | Abrir la app → «Ajustes» | 0 | Apuntar «Usadas hoy». Sale el texto de costes; «En esta visita: 0 peticiones» |
| 2 | «Estado» | 1 (máx. 8) | Los asientos con texto. El bloque «No disponible en este coche» al final, con lo que no aplica. Combustible, odómetro, cierres, 12 V y clima como en Q-T9. Apuntar qué filas siguen con «sin lectura» (solo las etiquetas) |
| 3 | Comparar el consumo medio con el cuadro del coche | 0 | La unidad («L/100 km», «km/L»…) coincide con la del cuadro (H20-3). Solo «coincide» o «no coincide» |
| 4 | «Datos en crudo» | 0 | Si Q20-1 no se respondió antes: comprobar la lista de claves de Q20-1, sin copiar valores |
| 5 | «Ajustes» | 0 | «En esta visita: 1 petición» (o 3 con renovación). «Usadas hoy» subió lo mismo |

Qué se anota en #20: el coste de cada paso, las etiquetas en «No disponible» y en «sin lectura», y si coincide la unidad
del consumo. Ningún valor.

Reglas de seguridad de Q-T20 (S1 y S2 de la pasada `plan` del `security-auditor`):

- **Un solo intento de login** si aparece la pantalla de login. Si falla, parar y anotar el mensaje; no reintentar.
- **No tocar «Forzar lectura»**. Con este coche la app dice que no la admite, pero la prueba no la usa.
- **No subir capturas a la issue** (repo público: «Estado» enseña odómetro, combustible y estado del coche, y «Datos en
  crudo» está bloqueada por `FLAG_SECURE`). A #20 solo van etiquetas de filas, nombres de claves y «sí/no».
- Como en Q-T9: no borrar datos de la app ni reinstalar (pone a cero el contador de ADR-0005).

## Fuera de alcance

- **Lectura forzada en coches sin CCS2.** Es una issue nueva que propone abrir el orquestador: «Lectura forzada para
  coches sin CCS2», `enhancement`, `prioridad:baja`, después de Q-T20. Lo que exige (upstream `KiaUvoApiEU.py:537-548`,
  `ApiImplType1.py:2303-2314`, `KiaUvoApiEU.py:1121-1140`):
  - `GET …/vehicles/{id}/status`, que despierta el coche y responde en el **formato antiguo** (`vehicleStatus.*`);
  - `GET …/vehicles/{id}/location`;
  - un mapper nuevo del formato antiguo, con temperaturas por índice hexadecimal, otra forma de puertas, luces y
    neumáticos, y fixtures nuevas;
  - extender `ForceRefreshGuard` y `VehicleReader.forceRefresh`, que hoy dan `Unsupported` (`VehicleReader.kt:143-144`).

  Coste: 2 peticiones por forzada, como mínimo, y el mismo cupo de ADR-0005. Riesgos:
  - **12 V**: despierta el coche. En Q-T9 la 12 V estaba por debajo del 70 %, así que la guarda actual ni siquiera la
    permitiría;
  - **cuenta**: es un endpoint que la app no ha probado nunca, y un formato nuevo sin verificar.

  No compensa antes de saber cuánto aporta Estado con #20.
- **Desglose del contador por tipo** (login, renovación, lectura, forzada). Exige cambiar `RequestGate`/`RequestBudget` y
  `WiringRulesTest.budgetIsWired`. Es una issue aparte solo si, tras Q-T20, «En esta visita» y el texto de costes no
  bastan.
- **Interfaz visual** (iconos, imágenes): #21.
- **Otros campos de upstream** que no muestra la app (modo de conducción, marcha, aviso de aceite por motor, campos `Green.*`
  de EV/PHEV): no se pidieron.

## Preguntas abiertas

- **Q20-1 (resuelve Tomás; no bloquea).** Sirve para confirmar H20-1 y, si llega antes de implementar, para ajustar la
  fixture del paso 1.
  - Cómo: con el APK actual, abrir «Estado» (1 petición, o 0 si ya está leído en la visita) y después «Datos en crudo»
    (0). En el bloque «Estado», decir **solo si aparece cada clave**, sin copiar ningún valor:
    1. Dentro de `Drivetrain` › `FuelSystem` › `DTE`: ¿están `EV` y `ICE`?
    2. Dentro de `Drivetrain` › `FuelSystem`: ¿está `AverageFuelEconomy`? Si está, ¿tiene `Accumulated`, `Drive`,
       `AfterRefuel` y `Unit`?
    3. Dentro de `Body`: ¿está `Sunroof`? Si está, ¿tiene `Glass` › `Open`?
    4. Dentro de `Chassis` › `Axle` › `Row1` › `Left` › `Tire`: ¿está `Pressure` (además de `PressureLow`)?
    5. Dentro de `Chassis` › `Axle` › `Tire`: ¿está `PressureUnit`?
    6. Dentro de `Electronics` › `Battery`: ¿está `Auxiliary`? Si está, ¿tiene `FailWarning`?
    7. Dentro de `Cabin` › `HVAC`: ¿está `OutsideTemperature`? Si está, ¿tiene `Value` y `Unit`?
    8. Para las claves de 1 a 7 que estén: ¿su valor sale como `null`, entre comillas o como número (sin decir cuál)?
  - Qué pasa con cada respuesta:
    - si la clave no está, o vale `null`, va a «No disponible» (lo que asume el plan);
    - si va entre comillas o es un número y sigue saliendo «sin lectura», es otro mapeo, y el implementer para.
- **Q20-2 (opcional; resuelve el orquestador).** ¿Se puede pedir a Tomás qué **número** es `PressureUnit` (0, 1, 2 u
  otro)?
  - Es un código de equipamiento (unidad o TPMS indirecto), no un dato personal, pero rompe la regla de «solo claves» de
    este encargo.
  - Si no se pregunta, el plan cubre los dos casos (CA5 y CA7).
- **Q20-3 (Tomás; no bloquea).** Lo que no aplica, ¿va a un bloque final «No disponible en este coche» (lo que propone el
  plan) u se oculta del todo?
  - Ocultarlo es quitar el octavo bloque. Cambiarían CA5 y CA6, no el contrato de `core/api`.
- **Q20-4 (Tomás; no bloquea).** En Q-T9, ¿salió la pantalla de login o se pulsó «Actualizar» o se cerró la app entre
  pantallas? Explicaría las 18 peticiones (unas 15 de un login). No cambia el plan.
- **Asunción H20-1**: el coche no envía esas claves, o llegan a `null`. La confirman Q20-1 o Q-T20.
- **Asunción H20-2**: la tabla de asientos de upstream vale para Kia en Europa. Lo confirma Q-T20 con «Apagado».
- **Asunción H20-3**: `FUEL_ECONOMY_UNITS` es común a todos los motores, aunque upstream se contradice en un comentario.
  Lo confirma Q-T20, paso 3. Si no coincide, se vuelve a «(unidad sin verificar)» en una issue menor.
- **Asunción H20-4**: un `PressureUnit` fuera de 0..2 significa que no hay sensor en cada rueda (upstream, kia_uvo
  #1786).
- **Asunción H20-5**: `Home` abre siempre en «Resumen» (`AppViewModel.kt:49`, y `KiaConnectRoot.kt:112` llama a
  `onSectionOpened`), así que la base de `visitUsed` se toma antes de la primera lectura. Si no, «En esta visita» se queda
  corto en la primera lectura. No es grave y se anotaría.

## Desviaciones

Añadido por el `documenter` tras la implementación (commit `4bd5d4d`) y las decisiones de Tomás. Manda el diff.

### Decisiones de Tomás

- **Q20-3 = bloque «No disponible» al final** (la opción del plan, no ocultar). Implementado como `StatusFormat.UNAVAILABLE_TITLE`,
  octavo bloque solo si tiene filas.
- **Q20-4 = las 18 peticiones de Q-T9 fueron por pulsar «Actualizar»**, no por un login. Era la explicación compatible
  con el plan (cada «Actualizar» cuesta 1 y una renovación, 2). No hay fallo del presupuesto; se explica en «Ajustes»
  con `settings_costs` y «En esta visita».
- **Q20-1: sin respuesta.** Las claves que manda de verdad el coche siguen sin confirmarse (H20-1). La fixture
  `carstatus_latest_no_ccs2.json` sigue la hipótesis del plan.
- **Q20-2: sin respuesta.** Se desconoce el número de `PressureUnit` del coche; el código cubre los dos casos (CA5 y CA7).

### Respecto al plan

- **CI**: `android.yml` no se dispara con un push a una rama que no sea `main`, así que el run se lanzó con
  `workflow_dispatch` sobre la rama.
- `StatusCodesTest` tiene dos casos (`seatClimateTable` y `fuelEconomyUnitTable`). Los tests nombrados llevan comprobaciones
  extra sin cambiar el contrato: el caso sin código de unidad (`NOT_SENT`), un asiento que no llega, «km/L», un valor
  ilegible del consumo, y que `visitUsed` no baje de 0 ni cambie con el contador ilegible.
- Las filas de «No disponible» van en el orden en que aparecen en los bloques (combustible, cierres, neumáticos, 12 V,
  clima); el plan no fijaba orden.
- Con las presiones disponibles, una rueda suelta cuya presión no llega sigue saliendo «sin lectura» y no tiene fila propia en
  «No disponible» (el contrato no lo cubría).
- Se actualizó el KDoc de `StatusScreen` y se borró `unverified()` de `StatusFormat`; `UNVERIFIED` se conserva porque lo usa
  `TripsFormat`.
- **S3 (pasada `plan`)**: esta copia no añade modelo, año ni otro dato del coche.

### Resultado

Run de `APK Android` verde sobre `4bd5d4d`: 433 tests, 0 fallos (15 nuevos sobre los 418 de #9), lint sin errores.
https://github.com/techtsantana/kia-connect-android/actions/runs/50644485081

### No verificado

Todo lo de CA16 (Q-T20), contra Kia y en dispositivo: H20-1 (qué claves manda el coche), H20-2 (tabla de asientos en
Europa), H20-3 (unidad del consumo), H20-4 (`PressureUnit` fuera de 0..2 = sin sensor por rueda) y H20-5 (base de
«En esta visita» con «Resumen» abierto primero).
