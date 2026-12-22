# Plan — #36 · Enseñar todo el estado que devuelve la API y los campos sin interpretar

Fecha: 2026-12-22. Estado: **plan aprobado por Tomás** (revisión 2), con la **opción (b)** de la ficha: solo año del modelo y fecha de alta. El
color no se lee, ni se guarda, ni se enseña. Esta copia ya lo recoge; lo que el código cambió está en «Desviaciones del implementer», al final.

- Rama: `feat/36-estado-completo`, desde `main` en `db0552bc5b613dda49411eb45b96f163d6845ef7`. Un solo PR, `Closes #36`.
- **Orden:** el PR queda en borrador hasta que se publique v0.1.0. Hasta entonces no se mergea nada en `main` (`docs/publicar-version.md`, «Reglas»).
- `$J` = `app/src/main/java/io/github/techtsantana/kiaconnect`, `$T` = `app/src/test/java/io/github/techtsantana/kiaconnect`.
- `up:` = hyundai_kia_connect_api en `125bf82d93e5b7b8fd3f683acab15b11070a4ede`.
- **Revisión 2** (2026-12-22): recoge S1 a S8 de la pasada `plan` de seguridad. Resumen al final.

## Contexto

Se pide enseñar lo no eléctrico que ya llega en la lectura de estado y que la app no lee, una ficha del coche con lo que trae la lista de
vehículos, y una pantalla con los **nombres** (nunca los valores) de los campos recibidos que la app no usa. Sin peticiones nuevas.

Comprobado en el código:

- `$J/core/api/Ccs2StatusMapper.kt` lee rutas sueltas escritas como texto; `FIELD_PATHS` (:55-72) es una segunda lista. No hay una lista única.
- La lista de vehículos solo se pide en la pantalla de elegir coche (`VehiclesViewModel.load`). Con coche elegido, arrancar sale de
  `SELECTED_VEHICLE` y no pide nada (`AppViewModel.resolve`).
- `SelectedVehicleCodec` rechaza claves desconocidas y versiones distintas de 1, y ADR-0006 dejó fuera el año y la fecha de registro **a propósito**.
- `raw` no puede salir en `ui/` salvo en `VehicleDataViewModel.kt` y a través de `RawJsonRedactor` (`UiRulesTest.rawOnlyThroughRedactor`).
- El repo no define agentes propios (`.claude/` solo contiene worktrees y no está en git).

## Contraste de la investigación

Además de la copia local, se han leído las pruebas y los 29 estados CCS2 (23 con distinto juego de campos) que publica la librería en ese mismo commit,
bajo `up:tests/fixtures/` y sus subcarpetas. Son de otros coches: dicen qué formas existen, no qué manda un coche concreto.

| Punto | Punto de partida | Fuente primaria | Conclusión |
|---|---|---|---|
| Marcha | `Transmission.GearPosition` | `up:ApiImplType1.py:958-960` (`int_or_none`); `up:Vehicle.py:309`: «raw Transmission.GearPosition». Sin tabla. En las fixtures, solo 0 | «código N» |
| **Freno de estacionamiento** | `Transmission.ParkingPosition` | `up:ApiImplType1.py:955-957` lo guarda como `transmission_condition`. Está bajo `Transmission`; el único dato de freno que lee la librería es `Chassis.Brake.Fluid.Warning`. Fixtures: 1 en 20, 0 en 4, ninguna con el coche en marcha | **Corregido: no es el freno de mano**, es una posición de la transmisión sin tabla. «código N». La librería de referencia no lee el freno de mano, y así se dice; que la API no lo dé, *no verificado* |
| Modo de conducción | `Chassis.DrivingMode.State` | `up:ApiImplType1.py:946-947`, `up:Vehicle.py:247`: texto (Eco, Sport, Comfort, Snow, Smart…). Fixtures: `Normal`, `Eco`; `ECO` en `up:tests/test_hyundai_cci_api_eu.py:667` | Verificado: se enseña el texto tal cual, saneado |
| **Contacto** | `PowerSupply.Accessory`, `Ignition3` | `up:ApiImplType1.py:968-974` (`bool_or_none`), prueba `up:tests/test_ccs2_vehicle_properties.py:269-274`. En las fixtures, `Ignition3` vale 1 en 11 de 23 con `DrivingReady` 0 y `Accessory` 0 | **Corregido: `Ignition3` no equivale a «contacto dado»**. Se enseñan las dos líneas de alimentación por su nombre |
| Reposo | `RemoteControl.SleepMode` | `up:ApiImplType1.py:975-977`; `up:tests/test_ccs2_vehicle_properties.py:124`: «SleepMode=0 (asleep=False)» | Verificado |
| Parabrisas térmico | `Windshield.Front.Heat.State` | `up:ApiImplType1.py:744-746`, `bool_or_none`; `up:Vehicle.py:350`. Solo 0 en fixtures | 0/1. Un 2 sería «encendido» para la librería y «apagado» para sus actuadores vecinos: se deja «sin lectura» |
| Purificador | `Vent.AirCleaning.Indicator` | `up:ApiImplType1.py:1425-1427`. En fixtures, 1 en 9 de 12 con el coche apagado | 0/1, con el rótulo **«Indicador del purificador de aire»**: no prueba que esté funcionando |
| Volante | `SteeringWheel.Heat.RemoteControl.Step` | `up:ApiImplType1.py:741-743`, entero sin tabla; cuelga de `RemoteControl` | «nivel N», rotulado como del clima remoto. `Heat.State` sigue siendo el dato de encendido |
| Ventanillas | `Window.*.OpenLevel` | **Ya se lee** (`Ccs2StatusMapper.kt:193-206`), pero solo como «abierta». `up:utils.py:88-102`: `Open=0` con `OpenLevel>0` es abierta o entreabierta. Solo para EE. UU. hay tabla (`up:tests/test_bluelink_usa_vehicle_properties.py:136`: 1 entreabierta, 2 parcial, 3 del todo) | Corregido: no se aplica la tabla de EE. UU. a Europa. «Abierta o entreabierta (nivel N)» |
| Ficha: año, fecha, `detailInfo` | Campos de la lista | `up:tests/fixtures/vehicle_lists/eu_hyundai.json:21-30`: `year`, `regDate`, `inColor`, `outColor`, `bodyType`, `saleCarmdlEnNm`. La librería solo lee `regDate` (`ApiImplType1.py:225`). Los colores y la carrocería son **códigos sin tabla** | Solo año y fecha (opción b): del color solo llega un código. Esa fixture es de Hyundai Europa: que Kia mande lo mismo, *no verificado* |
| `regDate` | «fecha de alta» | Lleva hora con milésimas, y en la misma fixture un año 2022 tiene un `regDate` de 2025 | Parece el alta en el servicio, no la matriculación. *Inferencia*: el rótulo lo advierte |
| Rutas compuestas | `mapper-paths.txt` incompleto | Puertas, ventanillas y neumáticos se leen con rutas montadas en `door()`, `isOpen()` y `tire()` | Confirmado: la lista única sustituye también esas |

Otras rutas no eléctricas que aparecen en fixtures y la librería no lee (`FineDust`, `ArmRest`, asientos de tercera fila, `RestMode`, `Ignition1`…)
**no se interpretan**: no tienen significado documentado. Si llegan, saldrán en la pantalla nueva.

## Decisión

1. **`StatusPath`, un `enum` con todas las rutas que usa el mapper.** Los accesores del mapper solo aceptan `StatusPath`, así que leer una ruta fuera
   de la lista no compila; una prueba sobre la fuente cierra los atajos. `FIELD_PATHS` pasa a apuntar a `StatusPath`.
2. **Los nombres sin usar se calculan en `core/` al mapear** y viajan en `VehicleStatus.unusedFields`. La UI no toca `raw`.
3. **Pantalla «Campos sin interpretar»**: sección nueva de `Home` abierta desde Ajustes, sin peticiones, **con `FLAG_SECURE`** y sin copiar, compartir ni
   seleccionar.
4. **Filtro de nombres por vocabulario, con denegación por defecto.** Un nombre se enseña si todas sus palabras son del vocabulario conocido de la librería.
   El resto se cuenta, no se enseña (comparación abajo).
5. **`Green.*` va en un grupo propio**, «Batería de tracción y carga: la app todavía no los enseña».
6. **Ficha del coche en Ajustes**, guardada dentro de `SELECTED_VEHICLE` (cifrado), formato v2. Una ficha v1 sigue valiendo. Cambia ADR-0006; Tomás
   eligió la opción (b) de la pregunta 1.
7. **Lo nuevo del estado va en «Estado»; en Inicio no entra nada.**

Alternativas descartadas:

| Opción | Por qué no |
|---|---|
| Registrar en ejecución las rutas leídas | Depende de qué ramas se ejecuten (`Location.TimeStamp` solo sin `Date`) y no impide el atajo |
| Reutilizar `RawJsonRedactor` para los nombres | Redacta valores, no claves (hueco conocido de #9) |
| Guardar colores, carrocería y modelo | Los colores y la carrocería son códigos sin tabla: no dicen nada y son un dato más guardado. El modelo repite `vehicleName` |
| Ficha solo en memoria | Con coche elegido no se pide la lista: tras reabrir la app no se vería nunca |
| Pedir la lista para rellenar la ficha | Petición nueva, y la issue las prohíbe |
| Subir a v2 las fichas v1 solas | Necesita la lista, o sea, una petición automática |

**Filtro de nombres: opciones comparadas.** La utilidad se ha medido dejando fuera cada uno de los 23 juegos de campos y sacando el vocabulario de los demás y del
código de la librería (3442 rutas en total):

| Opción | Utilidad | Riesgo |
|---|---|---|
| Por forma (revisión 1), aunque se endurezca | Enseña casi todo, también palabras nuevas | Pasan `Dec22`, `MadridCentro`, `TestUser`, `Tel34` o un trozo de base64: ninguna forma separa un nombre propio de uno de campo |
| Vocabulario de segmentos enteros | Oculta 3 de 3442 | Muy bajo |
| **Vocabulario de palabras** (`FineDust` = `Fine` + `Dust`) | **Oculta 1 de 3442**, y admite combinaciones nuevas | Muy bajo: todos los ejemplos de arriba quedan ocultos |

Se elige la tercera. Contrapartida: un campo con una palabra nunca vista no enseña su nombre, solo suma en «ocultos»; ese número ya avisa de que hay algo nuevo.

**ADR: sí**, `docs/adr/0012-rutas-del-estado-y-ficha-del-coche.md`. Contexto: dos listas de rutas y una ficha que excluía año y fecha. Decide: lista única
tipada, filtro de nombres, sección protegida y ficha v2. Consecuencias: #39 añade rutas a `StatusPath` y desaparecen solas de «sin interpretar»; se guarda
algo más del coche en disco; un APK anterior no lee una ficha v2; el filtro de nombres y su riesgo residual (ver «Impacto»). Enmiendas con enlace en ADR-0003,
0006 y 0007. #38 usará el número siguiente.

## Contrato

### `core/api/StatusPath.kt` (nuevo, derivado de `ApiImplType1.py`)

`internal enum class StatusPath(val path: String)`, 89 entradas: las 80 rutas que el mapper lee hoy y 9 nuevas. Solo hojas, ningún objeto:

- `DATE`, `LOCATION_YEAR|MONTH|DAY|HOUR|MINUTE|SECOND` (`Location.TimeStamp.Year|Mon|Day|Hour|Min|Sec`), `DRIVING_READY`, `ODOMETER`.
- `FUEL_LEVEL`, `LOW_FUEL_WARNING`, `ECONOMY_ACCUMULATED|DRIVE|AFTER_REFUEL|UNIT`, `DTE_TOTAL|EV|ICE|UNIT`.
- `HOOD_OPEN`, `TRUNK_OPEN`, `SUNROOF_OPEN`; por puerta `_OPEN` y `_LOCK`; por ventanilla `_OPEN` y `_LEVEL`.
- Las 12 de luces, las 10 de neumáticos, las 4 de la 12 V, las 12 de clima y las 4 de avisos que ya están en el mapper.
- Nuevas: `GEAR_POSITION` (`Drivetrain.Transmission.GearPosition`), `PARKING_POSITION` (`Drivetrain.Transmission.ParkingPosition`), `DRIVING_MODE`
  (`Chassis.DrivingMode.State`), `ACCESSORY_POWER` (`Electronics.PowerSupply.Accessory`), `IGNITION3_POWER` (`Electronics.PowerSupply.Ignition3`),
  `SLEEP_MODE` (`RemoteControl.SleepMode`), `WINDSHIELD_HEAT` (`Body.Windshield.Front.Heat.State`), `AIR_CLEANING`
  (`Cabin.HVAC.Vent.AirCleaning.Indicator`), `STEERING_WHEEL_HEAT_STEP` (`Cabin.SteeringWheel.Heat.RemoteControl.Step`).

### `core/api/VehicleStatus.kt`

```kotlin
data class DrivingState(
    val gearCode: Int?, val parkingPositionCode: Int?, val drivingMode: String?,
    val accessoryOn: Boolean?, val ignition3On: Boolean?, val sleepModeOn: Boolean?,
)                                                  // toString: "DrivingState(<redactado>)"
// Windows: + frontLeftLevel, frontRightLevel, rearLeftLevel, rearRightLevel: Int?
// Climate: + windshieldHeatOn: Boolean?, airCleaningIndicatorOn: Boolean?, steeringWheelHeatStep: Int?
// VehicleStatus: + drivingState: DrivingState, + unusedFields: UnusedFields   (antes de notReported y raw)
```

- `StatusField` gana, al final, los nueve nombres nuevos de arriba. `Windows` y `Climate` pasan a tener `toString` redactado.
- `VehicleStatus.toString` añade `drivingState=…` y `unusedFields=…`, y sigue terminando en `raw=<omitido>)`.
- `gearCode`, `parkingPositionCode`: `JsonPaths.int`; si no, `JsonPaths.flag` como 0/1 (la librería hace `int(True)` = 1).
- Los cinco booleanos: `JsonPaths.flag` (solo 0/1; otro valor, null).
- `drivingMode`: `JsonPaths.string` recortado, solo si casa `^[A-Za-z][A-Za-z0-9+ _-]{0,15}$` o `^[0-9]{1,3}$`; si no, null.
- `*Level`: el entero si es mayor que 0 **y** `Open` no es verdadero; si no, null. `*Open` no cambia: Inicio y la silueta siguen igual.
- `averageEconomy` es null si no llega ninguna de sus cuatro hojas.

### `core/api/UnusedFields.kt` (nuevo, código propio)

```kotlin
enum class FieldGroup { UNKNOWN, ELECTRIC, LOCATION }
data class UnusedFields(val names: Map<FieldGroup, List<String>>, val hidden: Int, val truncated: Boolean) {
    // toString: "UnusedFields(names=N, hidden=N, truncated=…)"
    internal companion object { fun of(state: JsonObject): UnusedFields }
}
```

- Recorre objetos y arrays. Un array no aporta índices: sus objetos comparten la ruta con `[]` (`A.B[].C`). Hoja = primitivo, u objeto o array vacío.
  `JsonNull` no cuenta como recibido, igual que en `notReported`.
- Fuera las hojas cuya ruta esté en `StatusPath.entries`. Grupo por primer segmento: `Green` → `ELECTRIC`, `Location` → `LOCATION`, resto → `UNKNOWN`.
- **Un segmento se enseña solo si** `FieldVocabulary.isKnown(segment)`. Si uno no pasa, no se enseña nada de esa ruta ni se baja por ella: `hidden` + 1.
- **Límites:** 12 niveles, y **cada array anidado cuenta como nivel** igual que un objeto (más hondo, `hidden` + 1). El recorrido **se detiene** al llegar a 400
  nombres o a 400 ocultos, con `truncated = true`. Sin duplicados y en orden alfabético. Nunca lanza.

### `core/api/FieldVocabulary.kt` (nuevo, derivado de los nombres de campo de la librería)

`internal object FieldVocabulary { fun isKnown(segment: String): Boolean }`. Verdadero solo si se cumple todo:

- `Regex("[A-Z][A-Za-z0-9]{0,29}").matches(segment)` (**`matches`, nunca `containsMatchIn`**), con una cifra como mucho;
- partido con `[A-Z]+(?![a-z])|[A-Z][a-z]*|[a-z]+|[0-9]`, cada trozo es una cifra o una palabra de la lista, con sus mayúsculas exactas.

La lista va en **una sola cadena** separada por espacios (sin literales seguidos, por la regla `kia-fingerprint-triplet`). Es cerrada y se copia de aquí, no de la
librería: 231 palabras, todas nombres de campo publicados por ella, ningún valor.

```text
Accessory Accumulated Activation Active Advanced After Air Alarm Alert Altitude And Arm Auto Auxiliary Available Average Axle Battery Before Blower
Body Brake C Cabin Capacity Car Cert Certificate Changeable Charge Charging Chassis Chiller Class Cleaning Climate Color Combustion Company Complete
Condition Conditioning Connected Connector Consumption Contract Control Controller Cooling Coord Correlation Current Cut DTE Date Day Decimal Defog
Defrost Delivery Departure Details Discharge Door Drive Driver Drivetrain Driving Dust EV Economy Electric Electronics Enable End Energy Engine Error
Estimated Expected FOB Fail Fastening Fault Fine Fluid Fri Front Frunk Fuel Gear Geo Glass Green Grid H HVAC Hazard Head Heading Heat Heater Heating
Hex High History Hood Hour Hvac ICCB ICE Ignition Indicator Information Inlet Internal Invalid Lamp Latitude Left Level Lights Limitation Load
Location Lock Longitude Low Management Mask Max Min Mode Moment Mon OTA Odometer Off Offset Oil Open Operation Option Outside Pack Parking Passenger
Peak Plug Position Power Pre Prediction Pressure Quick RPM Range Ratio Raw Ready Real Rear Refuel Reliability Remain Remote Reservation Rest Right Row
Sat Schedule Seat Sec Selected Sensor Sequence Server Service Servicestate Setting Signal Sleep Smart So Speed Stamp Standard Start State Status
Steering Step Stop Subcode Sun Sunroof Supply Symbol System Tail Target Temp Temperature Thu Time Tire To Total Trailer Transmission Trunk Tue Turn
Type Unit Value Vehicle Vent Version Voltage Waiting Warning Washer Water Wed Wheel Window Windshield Winter Year
```

Efecto conocido: tres campos eléctricos con dos cifras (`Before10min` y similares) quedan ocultos.

### `core/api/Vehicle.kt` y `KiaResponseParser.kt`

```kotlin
data class VehicleDetails(
    val modelYear: String?,           // year:           ^(19|20)\d{2}$
    val registeredOn: String?,        // regDate:        10 primeros caracteres, fecha ISO válida; la hora se descarta
) { fun normalized(): VehicleDetails } // lo que no casa, null. toString: "VehicleDetails(<redactado>)"
```

`Vehicle` pierde `year` y `registrationDate` (nadie los enseña) y gana `details: VehicleDetails?`. **null = ficha guardada antes de esta versión**; el parser
siempre da un objeto, aunque todos sus campos sean null. Ningún otro campo de la lista entra en la ficha. Validaciones con `Regex.matches`.

### `core/read/SelectedVehicleCodec.kt`, formato v2

`{"v":2, …las claves de v1…, "details":null|{"year","regDate"}}`, cada una texto o null.

- `encode` escribe v2. `decode` acepta v1 (claves de v1, `details` = null) y v2. Clave desconocida, tipo incorrecto o valor que no sea igual a su versión
  normalizada → null, como hoy; también una clave desconocida **dentro de `details`** y un `details` en una ficha con `v` = 1. `MAX_CHARS` sigue en 1024.
- `minimal(v) == decode(encode(v))` se mantiene: de eso depende que `refresh()` no cambie el dueño de la ruta.
- `storageKey`, alias, cifrado y borrado al cerrar sesión no cambian.

### `ui/`

- `HomeSection.UNUSED_FIELDS`, última. Pestaña Ajustes; Atrás → `SETTINGS`; en `SECURE_SECTIONS`; `onSectionOpened` → `Unit`.
- `BlockKind.DRIVING`, entre `WARNINGS` y `UNAVAILABLE`. `InfoBlock` gana `note: String? = null`, al final; `InfoBlockCard` la pinta bajo el título con
  `SecondaryText`. Su `toString` no cambia.
- `StatusFormat.blocks`: tras «Avisos», bloque «Marcha y alimentación» solo si tiene filas, siempre con `note = DRIVING_NOTE`. Ninguna fila lleva `warning`.
- `class NameSection(val title: String, val help: String?, val names: List<String>)`, con `toString` = título y número de nombres.
  `UnusedFieldsFormat.sections(fields: UnusedFields): List<NameSection>` (sin grupos vacíos, en el orden de `FieldGroup`) y
  `UnusedFieldsFormat.hiddenLine(fields: UnusedFields): String?` (null con 0 ocultos) y `truncatedLine(fields: UnusedFields): String?` (null si está completa).
- `VehicleDetailsFormat.block(details: VehicleDetails?): InfoBlock`.

Textos cerrados:

| Dónde | Texto |
|---|---|
| Filas de «Marcha y alimentación» | «Marcha» → «código N»; «Posición de aparcamiento de la transmisión» → «código N»; «Modo de conducción» → el texto, o «código N»; «Alimentación de accesorios» y «Alimentación IGN3» → «Encendida» / «Apagada»; «Modo de reposo» → «Activado» / «Desactivado» |
| `DRIVING_NOTE` | «Es lo último que envió el coche y puede ser antiguo. No sirve para saber si está frenado, inmovilizado o apagado. La app no tiene el dato del freno de estacionamiento, y los códigos no tienen una tabla conocida.» |
| Clima | «Parabrisas térmico» e «Indicador del purificador de aire» → «Encendido» / «Apagado»; «Nivel del volante en el clima remoto» → «nivel N» |
| Ventanillas | Con nivel: «Abierta o entreabierta (nivel N)», con aviso como hoy. Sin nivel, igual que hoy |
| Grupos de campos | «Sin interpretar», «Batería de tracción y carga» (ayuda: «La app los reconoce, pero todavía no los enseña.»), «Posición» (ayuda: «La app usa la de la pestaña Ubicación, no esta.») |
| Ocultos | «N campos más tienen un nombre que la app no reconoce. No se enseña, por si llevara algún dato.» (con 1, en singular) |
| Lista cortada | «Hay demasiados campos: la lista está incompleta.» Va arriba, antes de los grupos |
| Cabecera de la pantalla | «Nombres de los campos que ha mandado el coche y la app no usa. Sin valores.» |
| Sin estado leído | «Todavía no se ha leído el estado en esta visita. Abre «Estado» para leerlo: esta pantalla no pide nada a Kia.» |
| Leyendo el estado | «Se está leyendo el estado. Si la lectura sale bien, la lista aparecerá aquí.» |
| Falló la lectura | «La última lectura del estado ha fallado, y la lista sale de ella. Abre «Estado» para ver el motivo.» |
| Kia no da el estado | «Kia no ha dado el estado de este coche en la última lectura, y la lista sale de él.» |
| Sin nombres ni ocultos | «La app usa todos los campos recibidos.» |
| Ficha | Título «Ficha del coche»; «Año del modelo», «Fecha de alta» (dd/MM/aaaa). Sin dato: «Kia no lo da, o no se entiende» |
| Nota de la ficha | «Es la que dio Kia al elegir el coche. La fecha puede ser la del alta en el servicio, no la de matriculación.» |
| Ficha v1 (sin filas) | «La ficha todavía no está guardada. Para verla, pulsa «Cambiar de vehículo» y elige el coche otra vez (1 petición).» |

Las notas y los textos de los formateadores son literales en Kotlin, como en `StatusFormat`; los de las pantallas, en `strings.xml`.

## Ficheros

Lista cerrada. Fuera de ella el `implementer` para y avisa.

- **Nuevos:** `$J/core/api/StatusPath.kt`, `$J/core/api/UnusedFields.kt`, `$J/core/api/FieldVocabulary.kt`, `$J/ui/home/UnusedFieldsFormat.kt`, `$J/ui/home/UnusedFieldsScreen.kt`,
  `$J/ui/home/VehicleDetailsFormat.kt`.
- **Modificados (núcleo):** `$J/core/api/Ccs2StatusMapper.kt`, `VehicleStatus.kt`, `Vehicle.kt`, `KiaResponseParser.kt`; `$J/core/read/SelectedVehicleCodec.kt`;
  `$J/core/secure/SecureStore.kt` (solo KDoc).
- **Modificados (UI):** `$J/ui/AppViewModel.kt`; en `$J/ui/home/`: `StatusFormat.kt`, `Cards.kt`, `DashboardFormat.kt` (solo la rama nueva de `title`),
  `VehicleDataViewModel.kt`, `VehicleHomeScreen.kt`, `SettingsScreen.kt`, `StatusScreen.kt` (solo KDoc); `app/src/main/res/values/strings.xml`.
- **Tests nuevos:** `$T/core/api/StatusPathTest.kt`, `$T/core/api/UnusedFieldsTest.kt`, `$T/core/api/FieldVocabularyTest.kt`, `$T/ui/home/UnusedFieldsFormatTest.kt`,
  `$T/ui/home/VehicleDetailsFormatTest.kt`.
- **Tests modificados:** `$T/core/api/Ccs2StatusMapperTest.kt`, `$T/core/api/KiaResponseParserTest.kt`, `$T/core/read/SelectedVehicleCodecTest.kt`,
  `$T/core/UiRulesTest.kt`, `$T/ui/FakeAppGateway.kt`, `$T/ui/AppViewModelTest.kt`, `$T/ui/home/StatusFormatTest.kt`, `$T/ui/home/VehicleDataViewModelTest.kt`.
- **Fixtures:** `app/src/test/resources/fixtures/carstatus_latest_hev.json` y `carstatus_latest_ice.json` (las nueve rutas nuevas, con valores sintéticos).
  `no_ccs2`, `minimal` y `sentinels` no cambian.
- **Avisos:** `THIRD_PARTY_NOTICES.md` (dos filas en la tabla de ficheros derivados, `StatusPath.kt` y `FieldVocabulary.kt`; ningún bloque cercado).
- **Documentación (`documenter`):** `docs/adr/0012-rutas-del-estado-y-ficha-del-coche.md`, enmiendas en `docs/adr/0003-*.md`, `0006-*.md` y `0007-*.md`,
  `AGENTS.md`, `README.md` (qué muestra; en privacidad, los datos exactos de la ficha, que va cifrada y cómo se borra; y que Ajustes la enseña y admite capturas), `docs/desarrollo.md` (fila Q-T36) y la copia de este plan.

**De las copias locales de la librería no se copia nada al worktree**: ni código, ni fixtures, ni ejemplos. Contiene valores de la app
oficial y listas de coches reales anonimizadas por terceros. Las rutas y las palabras que hacen falta están en este plan; los valores de fixtures y pruebas se inventan.

No se tocan `core/budget`, `core/auth`, `data/`, `AppContainer.kt`, `WiringRulesTest`, `app/build.gradle.kts`, los workflows ni `docs/releases/v0.1.0.md`.

## Pasos

Cada paso es un commit que compila y pasa las pruebas.

1. **Lista única, sin cambio de comportamiento.** `StatusPath.kt` con las 80 rutas actuales y el mapper con accesores que solo reciben `StatusPath`; una sola
   llamada a `JsonPaths.path(`. `door`, `isOpen` y `tire` reciben sus rutas como parámetros. Fila en `THIRD_PARTY_NOTICES.md`.
   · Patrón: `StatusCodes.kt:1-26` (cabecera y enum derivado) y `Ccs2StatusMapper.kt:55-76`.
   · Test: `StatusPathTest`; `Ccs2StatusMapperTest` pasa **sin tocarlo**.
2. **Campos nuevos del estado.** Las 9 rutas, `DrivingState`, los niveles, los tres de clima, `StatusField`, `FIELD_PATHS` y las fixtures `hev` e `ice`.
   · Patrón: `climate()` en `Ccs2StatusMapper.kt:269-288`. · Test: `Ccs2StatusMapperTest`.
3. **«Estado».** `BlockKind.DRIVING` (icono `ic_car`), `InfoBlock.note`, el bloque nuevo, las filas de clima y el texto de las ventanillas.
   · Patrón: `StatusFormat.battery` y `climate` (con `unavailable.row`). · Test: `StatusFormatTest`.
4. **Nombres sin usar.** `FieldVocabulary.kt` (con su fila de atribución), `UnusedFields.kt` y su cálculo en `Ccs2StatusMapper.map`.
   · Patrón: recorrido y límite de profundidad de `RawJsonRedactor.redactElement`. · Test: `FieldVocabularyTest`, `UnusedFieldsTest`.
5. **Pantalla «Campos sin interpretar».** Sección, `UnusedFieldsFormat`, `UnusedFieldsScreen` (lee `data.status`) y botón en Ajustes bajo «Datos en crudo».
   · Patrón: `LicensesScreen.kt:32-65` y las ramas de `LICENSES` en `AppViewModel` y `VehicleDataViewModel`.
   · Test: `UnusedFieldsFormatTest`, `AppViewModelTest`, `VehicleDataViewModelTest`, `UiRulesTest`.
   · Ojo: la palabra `raw` suelta, también en un comentario, hace fallar `rawOnlyThroughRedactor`.
6. **Ficha: modelo y parseo.** `VehicleDetails`, `Vehicle.details` y `vehicleFrom`. · Patrón: `KiaResponseParser.vehicleFrom`. · Test: `KiaResponseParserTest`.
7. **Ficha: formato v2.** · Patrón: el propio `SelectedVehicleCodec` (`Field`, `optionalString`). · Test: `SelectedVehicleCodecTest`.
8. **Ficha: tarjeta en Ajustes**, antes de «Cuenta». · Patrón: las tarjetas de `SettingsScreen.kt:106-131`. · Test: `VehicleDetailsFormatTest`.
9. **Documentación y ADR** (`documenter`).

Con la opción (b), elegida, los pasos 6 a 8 van sin el color.

## Impacto

- **Capas:** todo el JSON se sigue tratando en `core/`; `ui/` recibe modelos. Sin `android.*` en `core/` ni en los formateadores.
- **Reglas de `UiRulesTest`:** solo se añaden casos. `viewModelsArePure` suma los dos formateadores; regla nueva `unusedFieldsOnlyInTheirScreen`, **lista
  blanca**: en `ui/`, `\bunusedFields\b` solo en `UnusedFieldsScreen.kt` y el tipo `\bUnusedFields\b` solo ahí y en `UnusedFieldsFormat.kt`; regla nueva `fieldNamesCannotLeave`: `UnusedFieldsScreen.kt` y `RawJsonScreen.kt` sin `SelectionContainer`, `Clipboard` ni `ClipData`.
  `WiringRulesTest` no cambia.
- **Agentes del repo:** ninguno definido; consta como pendiente.
- **Peticiones, permisos, dependencias:** ninguna novedad. **Producción:** no se toca.
- **Datos en disco:** la ficha cifrada suma año y fecha de alta (sin hora). Ninguno identifica el coche por sí solo, pero **juntos y con el nombre que ya
  se guarda acotan mucho cuál es**. Los borran «Cerrar sesión», «Cambiar de vehículo» y entrar con otro usuario.
- **Capturas:** Ajustes las admite, así que la ficha puede salir en ellas y en la miniatura de recientes. Se dice en la pregunta 1 y en el README.
- **Siguientes issues:** #37 no comparte ficheros de núcleo. #38 tendrá su propia entrada del almacén y puede leer `VehicleStatus` sin cambios. #39 añade sus
  rutas a `StatusPath`; las que no use siguen en el grupo eléctrico.

| Riesgo | Tratamiento |
|---|---|
| Un nombre de campo que lleve un dato | Solo se enseñan palabras del vocabulario. **Residual:** una clave hecha solo con esas palabras y una cifra como mucho (por ejemplo `SunMon` o `Mon7`) pasaría, y la lista describe el equipamiento del coche. Ventana segura, sin copiar ni compartir, y `toString` solo da cantidades. Va también en el ADR |
| El refactor del paso 1 cambia una ruta sin querer | Va solo en su commit y con las pruebas del mapper intactas |
| Se lee la marcha como garantía de seguridad | Códigos, nota fija dentro de la tarjeta, sin colores y fuera de Inicio |
| La ficha v2 en un APK anterior | Se lee como «sin coche elegido»: pide la lista (1 petición) y se elige otra vez. No se pierde la sesión |
| Que los nombres recibidos acaben publicados | **No van a issues, PR, commits ni documentos.** En la issue, solo si hay o no campos sin interpretar y cuántos. Si hacen falta los nombres, Tomás los da por el chat, si quiere |

## Versión

- **Este PR no toca `versionName` ni `versionCode`**: siguen en 0.1.0 / 100. ADR-0011 los sube «en el PR de cada versión» y prevé que, entre dos versiones, los
  APK de `main` lleven el número de la última. Con el mismo código, Android instala encima.
- #36 a #39 van juntas en **0.2.0, `versionCode` 200** (0 × 10000 + 2 × 100 + 0). Se sube en un PR propio, al cerrar el grupo, con `docs/releases/v0.2.0.md`. Si #38 o
  #39 se retrasan, 0.2.0 sale con lo que esté listo.

## Marcha atrás

- PR con `git revert -m 1 <merge>` (`AGENTS.md`, «Marcha atrás»), con `versionCode` mayor que el instalado.
- **Datos:** la app revertida no lee la ficha v2 y pide elegir el coche (1 petición). No hace falta copia: se rehace desde la lista. La sesión y el perfil no se tocan.
- **Señales:** `APK Android` en rojo en `main`; al abrir la app sale la lista de vehículos teniendo uno elegido; «Estado» falla donde antes leía. Las vigila Tomás
  en Q-T36.

## Verificación

En local, sin JDK ni SDK: `gitleaks git --redact --no-banner .` y `git status --short`. En CI, workflow `APK Android` en verde sobre el SHA revisado:
`testDebugUnitTest lintDebug assembleDebug`, canario de gitleaks, módulos, nativas y firma de prueba. Permisos, componentes y grafo de dependencias, iguales a
`main`; lint, 0 errores y ningún aviso nuevo. La suite de la base es de 622 pruebas: ninguna desaparece.

## Criterios de aceptación

- **CA1** — Dada una ruta fuera de `StatusPath`, el mapper no puede leerla: accesores tipados, una sola `JsonPaths.path(` y ningún texto literal salvo la zona
  horaria. El comprobador se prueba también contra un fragmento malo. · `StatusPathTest` › `mapperOnlyReadsListedPaths`
- **CA2** — Toda entrada de `StatusPath` se usa en el mapper; no hay rutas repetidas ni una que sea prefijo de otra. · `StatusPathTest` › `everyPathIsUsedOnce`
- **CA3** — Dadas las fixtures `hev` e `ice`, los nueve campos salen con su valor, y `notReported` sigue siendo solo las dos autonomías. ·
  `Ccs2StatusMapperTest` › `newFieldsAreMapped`, `fullFixturesReportOnlyMissingRanges`
- **CA4** — Dado un estado sin esas claves o con `null`, los nueve están en `notReported`; con un valor ilegible (2, texto raro), no están y valen null. ·
  `Ccs2StatusMapperTest` › `newFieldsMissingOrUnreadable`
- **CA5** — Lo que no llega sale en «No disponible en este coche» como «No lo envía este coche»; lo ilegible, como «sin lectura». Sin ninguna fila, el bloque
  «Marcha y alimentación» no aparece. · `StatusFormatTest` › `drivingBlockRows`, `drivingBlockOmittedWhenNotSent`
- **CA6** — Marcha y posición salen como «código N», sin `warning`, y el bloque lleva siempre `DRIVING_NOTE`. · `StatusFormatTest` › `drivingBlockIsNotSafetyInfo`
- **CA7** — `Open` 0 y nivel 2 dan «Abierta o entreabierta (nivel 2)» con aviso; `Open` 1, «Abierta»; ambos 0, «Cerrada». · `StatusFormatTest` › `windowLevels`
- **CA8** — Dado un estado con claves desconocidas, salen sus rutas y ninguna de `StatusPath`; `Green` y `Location`, en su grupo; `null`, fuera. ·
  `UnusedFieldsTest` › `listsOnlyUnusedPaths`
- **CA9** — Dadas claves con forma de VIN, UUID, matrícula, correo o número, y también `Dec22`, `Lunes22Diciembre`, `MadridCentro`, `TestUser`, `Lat40`, `Tel34`,
  `AbCdEfGhIjKlMnOp`, siglas desconocidas o un salto de línea final, ninguna aparece ni tampoco lo que cuelga de ella, y `hidden` las cuenta. `FineDust`, `Row1` y
  toda ruta de `StatusPath` pasan. `SunMon` y `Mon7` pasan: fijados como hueco conocido. · `FieldVocabularyTest` › `unknownWordsAreHidden`, `knownFieldNamesPass`,
  `knownGap`; `UnusedFieldsTest` › `keysThatMayCarryDataAreHidden`
- **CA10** — Ningún valor del JSON aparece en los nombres ni en ningún `toString`; con 100 niveles de objetos o de arrays anidados (`[[[…]]]`), 1000 nombres válidos o 1000
  ocultos no lanza, para en el límite y marca `truncated`. Muchas hojas conocidas, nulas o repetidas no suman: llega al final y no se da por cortada. ·
  `UnusedFieldsTest` › `neverExposesValues`, `respectsLimits`, `respectsLimitsWithManyUncountedLeaves`
- **CA11** — La sección tiene ventana segura, Atrás vuelve a Ajustes y abrirla no hace ninguna petición. · `AppViewModelTest` ›
  `secureWindowByRouteAndSection`, `backFromUnusedFieldsGoesToSettings`; `VehicleDataViewModelTest` › `unusedFieldsMakesNoRequests`
- **CA12** — Ni esa pantalla ni la vista en crudo se pueden copiar, y ninguna otra pantalla usa los nombres. · `UiRulesTest` › `fieldNamesCannotLeave`,
  `unusedFieldsOnlyInTheirScreen`
- **CA12b** — Con ocultos o con la lista cortada, la pantalla lo dice y nunca afirma que la app usa todos los campos. · `UnusedFieldsFormatTest` ›
  `hiddenAndTruncatedAreTold`
- **CA13** — La ficha sale de la lista saneada; la fecha pierde la hora y lo que no casa queda en null. · `KiaResponseParserTest` › `vehicleDetailsAreNormalized`
- **CA14** — Una ficha v1 se abre con `details` null y los demás datos iguales; v2 va y vuelve igual que `minimal`; el conjunto de claves es **exactamente** el del
  contrato, también dentro de `details`; se rechazan una clave de más en cualquiera de los dos y un `details` con `v` = 1; sin VIN ni hora, y en el peor caso cabe en
  1024 caracteres. · `SelectedVehicleCodecTest` › `readsV1WithoutDetails`, `minimalEqualsRoundTrip`, `encodedHasNoVin` (igualdad exacta, como hoy), `rejectsUnknownKey`, `worstCaseFits`
- **CA15** — La tarjeta distingue ficha completa, dato que falta y ficha v1. · `VehicleDetailsFormatTest` › `threeCases`
- **CA16** — Inicio da las mismas cifras, tarjetas y silueta que antes. · `DashboardFormatTest` y `CarDiagramTest`, **sin modificar**
- **CA17** — El aspecto en los dos temas y la instalación encima. · manual, Q-T36: el repo no tiene pruebas de interfaz (ADR-0006)

### Q-T36: prueba en el móvil (2 peticiones; 4 si hay que renovar la sesión)

Con el APK release de `main`, instalado encima y sin «Forzar lectura». Reglas generales: `AGENTS.md`, «Pruebas reales». Un paso cada vez; parar ante un código de límite.

1. Abrir la app: sigue en el mismo coche, sin pedir la lista. (0)
2. Ajustes → «Ficha del coche» dice que no está guardada. (0)
3. «Cambiar de vehículo» y elegir el mismo: la tarjeta ya tiene filas. (1)
4. «Estado»: se ven «Marcha y alimentación» con su nota y las filas nuevas de Clima. (1)
5. Ajustes → «Campos sin interpretar»: solo nombres, ningún valor. Contar cuántos hay, con los ocultos aparte. Atrás vuelve a Ajustes. (0)
6. Cambiar el tema del móvil y mirar otra vez los pasos 4 y 5. (0)

En la issue, solo «bien» o «mal», el paso y la pantalla, y si **hay o no campos sin interpretar y cuántos**. Ningún valor, código ni nombre de campo recibido: los
nombres, si Tomás quiere darlos, van por el chat y no se publican.

**No verificado aunque pase:** qué significan los códigos, que los niveles de ventanilla sean iguales en Europa, los nombres de la ficha en las cuentas de Kia y la
miniatura de recientes de la sección nueva.

## Fuera de alcance

- Interpretar `Green.*` (#39), viajes (#37), historial (#38), órdenes (#23) y lectura forzada sin CCS2 (#24).
- «No lo envía este coche» para puertas, luces, capó y demás campos anteriores a #20: hoy salen como «sin lectura». Issue nueva si se quiere.
- Las rutas que ni la librería interpreta. El color y la carrocería: son códigos sin tabla.
- Tocar Inicio, compartir o exportar los nombres.

## Pregunta resuelta

1. **¿Guarda la app una ficha del coche en el móvil?** Tomás eligió la **(b), solo año del modelo y fecha de alta** (2026-12-22). Se guardan **cifrados** junto al
   coche elegido y se borran con «Cerrar sesión», «Cambiar de vehículo» o al entrar con otro usuario. Se ven en Ajustes, que **admite capturas** y sale en la
   miniatura de apps recientes. Descartadas: (a) añadir el color exterior, del que solo llega un código sin tabla, y (c) no guardar nada.

Asunciones que no bloquean: `FLAG_SECURE` en la sección nueva y sin copiar (valor por defecto pedido); `regDate` es el alta en el servicio (inferencia, dicha en
la tarjeta); el número de ADR es 0012 si nadie lo usa antes.

## Cambios de la revisión 2

| Hallazgo | Cambio |
|---|---|
| S1 | Los nombres recibidos no se publican; en la issue, solo si hay y cuántos («Impacto», Q-T36) |
| S2 | Ficha reducida (al final, a año y fecha); pregunta 1 y README con datos, cifrado, borrado y capturas |
| S3 | Lista blanca `unusedFieldsOnlyInTheirScreen` en vez de vetar solo Inicio |
| S4 | Filtro por vocabulario de palabras (`FieldVocabulary`), con comparación, `matches`, casos fijados y residual escrito |
| S5 | Los arrays cuentan como nivel, el recorrido se detiene en el límite y hay texto para la lista cortada |
| S6 | «La librería de referencia no lee el freno de estacionamiento», también en la app |
| S7 | Regla: nada de la copia de la librería entra en el worktree |
| S8 | Igualdad exacta de claves, también en `details`, y rechazo de `details` con `v` = 1 |

Tras la segunda pasada: `Mon7` como ejemplo con cifra del hueco conocido (N1) y el caso de muchas hojas que no suman (N2).

## Desviaciones del implementer

- **Ocultos sin repetir**: la misma ruta oculta en varios elementos de un array cuenta una vez, igual que los nombres. Contarla por elemento diría
  «500 campos más» de un solo campo.
- **`UnusedFieldsFormat.allUsed(fields)`**, que no estaba en el contrato: decide cuándo sale «La app usa todos los campos recibidos», para poder probar CA12b en JVM.
- **La limpieza del modo de conducción** está en `DrivingState.cleanMode` y no en el mapper, porque CA1 no deja textos literales en él.
- **`averageEconomy`** pasa a null sin ninguna de sus cuatro hojas ya en el paso 1, porque el mapper deja de leer el objeto. En pantalla no cambia nada.

Tras la revisión:

- **Texto sin lista según el caso** (`UnusedFieldsFormat.noListLine`): no leído, leyendo, sin dato o fallo. La lista anterior no se conserva al actualizar,
  porque exigiría cambiar cómo se carga «Estado».
- **`DRIVING_NOTE`** dice «La app no tiene el dato del freno de estacionamiento», en lugar de hablar de la librería (S6 fijaba el texto anterior).
- **Modo de conducción**: un valor que no sea texto o número (p. ej. un booleano) sale «sin lectura» (`JsonPaths.textOrNumber`).
- **Pruebas** `newFieldsAreNotCrossed` y `everyOptionalFieldChecksItsOwnPath`: detectan rutas cruzadas entre campos.
