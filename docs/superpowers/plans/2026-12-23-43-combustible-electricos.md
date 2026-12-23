# Plan — #43 · Quitar el combustible falso en coches eléctricos

Fecha: 2026-12-23. Estado: **aprobado por Tomás**, con los cuatro menores de la revisión de seguridad del plan ya incorporados (textos de las notas, lo que un eléctrico sigue viendo, prueba del aviso del coche en los demás motores y Q-T43).

- Rama `fix/43-combustible-electricos`, en worktree propio, desde `origin/main` @ `db0552bc5b613dda49411eb45b96f163d6845ef7`. Un PR a `main`: `Closes #43`, `Refs #10`.
- `$J` = `app/src/main/java/io/github/techtsantana/kiaconnect`, `$T` = `app/src/test/java/io/github/techtsantana/kiaconnect`. Todas las líneas citadas son de `db0552b`.

## Contexto

Decisión de Tomás (2026-12-23): corregirlo **antes** de publicar la v0.1.0. Es la parte A de #39 reducida a lo que existe en `main` y a lo que pide la issue; la batería y la carga siguen en #39.

Comprobado en `db0552b`:

- El motor ya llega a Inicio y a «Estado» (`vehicle.engineType`, `data.vehicle.engineType`). No hacen falta peticiones ni datos nuevos.
- `StatusPath`, `UnusedFields`, `HistoryFormat` y `StatusFormat.economy` **no existen** en `main`: nada de este plan los toca.
- El repo no define agentes propios.

## Reproducción y causa raíz

- **Esperado:** un eléctrico no habla de combustible.
- **Obtenido**, con el estado leído y `Drivetrain.FuelSystem.FuelLevel` a cero (leído en el código y con fixtures sintéticas, **no reproducido en un móvil**):

| Dónde | Qué sale hoy | Origen |
|---|---|---|
| Inicio, anillo | «Combustible 0 %», rojo, «Depósito muy bajo» | `gauges` y `fuelBand`, `$J/ui/home/DashboardFormat.kt:100` |
| Inicio, aviso | Tarjeta roja «Combustible bajo», con un surtidor | `fuelAlert`, `:169`; icono fijo en `$J/ui/home/DashboardScreen.kt:123` |
| Inicio, cifra | «Autonomía» con un surtidor | `$J/ui/home/Cards.kt:111` |
| «Estado» | «Combustible: 0 %», su aviso y un surtidor en el primer bloque | `energy`, `$J/ui/home/StatusFormat.kt` |

- Si el coche no manda ese campo, el anillo dice «sin lectura», y el aviso solo sale con menos de 100 km o con el aviso del propio coche.
- **Desde cuándo:** los anillos son de #27 y el aviso de #29; `AGENTS.md:447` ya anotaba la limitación, pero solo para «poca autonomía».
- **Causa raíz:** esas funciones no reciben el motor. El cero es lo que manda el coche; lo incorrecto es interpretarlo como un depósito.
- **Test que falla en la base:** `DashboardFormatTest.electricHasNoFuel` y `StatusFormatTest.electricFuelRowsDoNotApply` (paso 2).

## Decisión

Filtrar por `EngineType.EV`, y solo por él. El motor pasa a ser **parámetro obligatorio, sin valor por defecto**, en las tres funciones que hablan de combustible: olvidarlo no compila.

### Qué se ve en un eléctrico

| Pantalla | Después del arreglo |
|---|---|
| Inicio, anillos | **Uno solo, «Batería de 12 V», centrado.** Nada ocupa el sitio del combustible: el nivel de la batería grande llega con #39. En un móvil de 360 dp pasa de 158 a 184 dp de diámetro. Igual antes de leer |
| Inicio, cifras | «Autonomía» y «Odómetro», con su color de siempre (100/200/300 km). El surtidor pasa a ser el icono de batería |
| Inicio, aviso | Solo con menos de 100 km: «Autonomía baja», «Autonomía: N km», con el icono de batería |
| Con `lowWarning` a `true` | Se ignora: ni aviso ni color, y su fila sale como «No aplica a este motor». Que ningún eléctrico lo use para la batería es un supuesto (H43-1) |
| Tarjeta «Avisos» | **No cambia.** Si no hay ningún aviso activo y el coche no manda el de aceite, sigue diciendo «sin lectura»: es incompleto, no falso. Se arregla en #39 |
| «Estado» | Primer bloque «Autonomía y odómetro», con el icono del odómetro. «Combustible» y «Aviso de combustible bajo» pasan a «No disponible en este coche» como «No aplica a este motor». «Nivel de aceite» y «Consumo medio desde el repostaje», como hoy (#39) |
| Motor desconocido | **Como hoy, también el aviso falso.** La app no sabe que es eléctrico; se dice en las notas y en el README |

Descartado:

- **Tratar el 0 % como «sin lectura»:** en un coche de gasolina, un cero puede ser cierto y es justo cuando importa.
- **Meter aquí el aceite y el rótulo del repostaje:** no son combustible falso y alargan un arreglo previo a publicar. `cards` queda igual.
- **Anillo de batería ya:** es #39, con campos que `main` no lee.

**ADR: no.** Es una corrección. La regla queda en `AGENTS.md`; la enmienda de ADR-0008 va con #39, que cambia los anillos de verdad.

## Contrato

`$J/ui/home/DashboardFormat.kt`:

- `fun gauges(status: VehicleStatus?, engine: EngineType): List<Gauge>` — EV: `[BATTERY_12V]`, también con `status == null`; el resto, como hoy.
- `fun fuelAlert(status: VehicleStatus?, engine: EngineType): FuelAlert?` — EV: solo con la autonomía en `CRITICAL` → `FuelAlert(PROBLEM, "Autonomía baja", "Autonomía: N km")`, sin leer `status.fuel`; el resto, como hoy.
- `title(kind)` gana `BlockKind.RANGE -> "Autonomía y odómetro"`, porque el `when` es exhaustivo.
- `figures`, `odometer`, `cards`, `FuelAlert` y `GaugeKind` no cambian.

`$J/ui/home/StatusFormat.kt`:

- `enum class BlockKind { ENERGY, RANGE, LOCKS, … }`.
- `fun blocks(status: VehicleStatus, engine: EngineType): List<InfoBlock>`.
- En EV, `energy` titula «Autonomía y odómetro», con `BlockKind.RANGE`, y manda las dos filas de combustible a `unavailable.add(label, NOT_APPLICABLE)`. Las funciones auxiliares van **después de `iceRange`** (evita un conflicto con #37).

`$J/ui/home/Cards.kt`:

- `@DrawableRes internal fun rangeIcon(engine: EngineType): Int` — EV: `R.drawable.ic_battery`; el resto: `R.drawable.ic_fuel`.
- `internal fun FigureCard(figures: List<Headline>, engine: EngineType)`; `Figure` lo recibe y usa `rangeIcon` en la autonomía.
- `kindIcon`: `BlockKind.RANGE -> R.drawable.ic_odometer`.

`$J/ui/home/DashboardScreen.kt`: pasa `vehicle.engineType` a las tres llamadas y usa `rangeIcon` en la tarjeta del aviso. `StatusScreen.kt:58` ya lo pasa: no se toca.

## Ficheros

- **Modificados:** `$J/ui/home/` › `DashboardFormat.kt`, `DashboardScreen.kt`, `StatusFormat.kt`, `Cards.kt`.
- **Tests:** `$T/ui/home/DashboardFormatTest.kt`, `$T/ui/home/StatusFormatTest.kt`, `$T/ui/theme/AppLayoutTest.kt`.
- **Documentos (documenter):** `docs/releases/v0.1.0.md`, `README.md`, `AGENTS.md`, `docs/desarrollo.md`.
- **Nuevo:** `docs/superpowers/plans/2026-12-23-43-combustible-electricos.md`.

Ni fixtures, ni `core/`, `data/`, `res/`, Gradle, workflows, reglas de fuentes ni `docs/publicar-version.md`.

## Pasos

Cada paso es un commit, con su run. Los runs de una misma rama se cancelan entre sí: esperar a que acabe uno antes de subir el siguiente. Se lanzan con el PR en borrador o con `gh workflow run android.yml --ref fix/43-combustible-electricos`.

1. **Motor obligatorio, sin cambiar comportamiento.** `DashboardFormat.kt`, `StatusFormat.kt`, `DashboardScreen.kt`. En los tests, las llamadas sin motor añaden `EngineType.UNKNOWN`; **ningún resultado esperado cambia**. Run en verde. · patrón: `StatusFormat.blocks(view.status, data.vehicle.engineType)` en `StatusScreen.kt:58`
2. **Tests en rojo.** `electricHasNoFuel`, `electricLowRangeAlert` y `electricFuelRowsDoNotApply` (títulos y filas; el `kind` se añade en el 3). El depósito a cero sale de `carstatus_latest_ice.json` con `"FuelLevel": 35` sustituido por `0`, comprobando antes que `levelPercent` vale 0. Run **en rojo solo por esos tres**: su URL es la evidencia. · patrón: `StatusFormatTest.kt:125-130`
3. **Arreglo.** El contrato en los cuatro ficheros; `otherEnginesUnchanged` en los dos tests; `blocksHaveKinds` (`:134`) espera `BlockKind.entries - setOf(BlockKind.UNAVAILABLE, BlockKind.RANGE)`; y un caso con un solo anillo en `AppLayoutTest`. Run en verde. · patrón: `evRange` e `iceRange`, `StatusFormat.kt`
4. **Documentación** (documenter).

## Versión: sigue 0.1.0 (100)

- **Instalar encima funciona.** Android solo rechaza un `versionCode` menor. Con el mismo número y la misma firma ya se confirmó en el móvil en Q-T9, Q-T20 y Q-T30 (`docs/adr/0004-firma-del-apk-release.md:64`). Se conservan la sesión y los datos.
- **Nada lo impide.** `AppVersionTest` solo comprueba que 0.1.0 sea 100. ADR-0011 ya dice que los APK entre dos versiones llevan el mismo número y se distinguen por su SHA-256.
- **Consecuencia:** el móvil muestra «0.1.0» con el APK viejo y con el nuevo. Se distinguen por el SHA-256 del fichero **antes** de instalarlo (paso 3 de `publicar-version.md`). El `$dir` tiene que ser una carpeta nueva.
- La v0.1.0 no se ha publicado: no hay nadie con otra «0.1.0» oficial.

## Documentación

- **`docs/releases/v0.1.0.md`**, «Límites conocidos», viñeta nueva:
  > En los coches eléctricos, la app no enseña todavía el nivel de la batería de tracción ni la carga, y en «Estado» todavía salen datos de motor de combustión, como el aceite. No todo lo que cambia según el motor se ha comprobado con un coche real. Si la app dice «Motor desconocido», un eléctrico puede ver «Combustible 0 %» y un aviso falso de combustible bajo.
- **`README.md`**, «Límites y riesgos»: lo mismo, en una viñeta entre «Condiciones de uso» y «Batería de 12 V» (ahí no choca con #36).
- **`AGENTS.md`**: sustituir «Limitación» (`:447-448`) por la regla (motor obligatorio, `EV` sin combustible, `UNKNOWN` como antes, `lowWarning` ignorado en `EV`: si algún eléctrico lo usara para la batería, saldría como «No aplica a este motor») y añadir la línea de #43 en «Tests», junto a la de #33. No tocar las líneas 6-7 ni 521: publicar y probar siguen pendientes, y las ramas las cambian.
- **`docs/desarrollo.md`**: copiar tal cual la fila de Q-T10 de `origin/feat/37-viajes-consumo` y añadir debajo la de Q-T43, pendiente.
- **`docs/publicar-version.md`: no cambia.** Sus pasos ya sirven para rehacer el borrador.
- Ningún texto dice ni deja entender con qué coche se ha probado.

## Después del merge: rehacer la v0.1.0

El borrador actual apunta a `db0552b` (comprobado: sin publicar y sin adjuntos). **No se publica.** Con `publicar-version.md`:

1. Merge de Tomás. CI en verde sobre el commit nuevo. No se mergea nada más hasta publicar.
2. **Tomás aprueba la firma** en `APK release firmado`.
3. Comprobar el APK nuevo en una carpeta vacía.
4. Tomás hace Q-T43.
5. Paso 6 sobre el borrador viejo: no coincide, así que se borra (sigue siendo un borrador) y se crea el nuevo en el paso 5, con el commit y el SHA-256 nuevos.
6. **Sí expreso de Tomás a ese borrador**, publicar y comprobar la etiqueta. Se cierran #10 y #1.

### Q-T43: prueba en el móvil

Unos 3 minutos. **1 petición; normalmente 3 si hay que renovar la sesión.** Vale para cualquier motor. Sin «Forzar lectura», con las reglas de «Pruebas reales».

| Paso | Qué se hace y qué tiene que salir | Peticiones |
|---|---|---|
| 0 | Borrar del móvil el APK anterior y pasar el recién comprobado con otro nombre, por ejemplo con el principio de su SHA-256: los dos dicen 0.1.0 (100) | 0 |
| 1 | Instalar encima, sin desinstalar, y abrir: sigue la sesión y el coche. En los ajustes de Android, la fecha de actualización de la app es la de ese momento | 0 |
| 2 | Ajustes → «Acerca de y licencias»: 0.1.0 | 0 |
| 3 | Inicio → «Leer estado»: anillos, cifras y avisos cuadran con el motor que pone bajo el nombre. Lo de combustible falta solo si pone «Eléctrico» | 1 |
| 4 | Abrir «Estado»: cuadra igual | 0 |

Se anota «bien» o «mal» y el paso. **Ni valores, ni qué anillos salen, ni qué motor es.** Un «bien» solo vale para el motor probado.

## Impacto

- **Capas:** solo `ui/home`. Sin peticiones, permisos, dependencias, disco ni datos nuevos.
- **Producción:** publicar en GitHub, con el sí de Tomás. Nada más.
- **Riesgo principal:** cambiar algo a los demás motores. Lo cubren los tests actuales sin tocar sus resultados, `otherEnginesUnchanged` y Q-T43, que solo vale para el motor probado.

### Conflictos con #36, #37 y #38

Cuando la v0.1.0 esté publicada, se lleva `main` a `feat/36`, de ahí a `feat/37` y de ahí a `feat/38`, **con merge, sin rebase**. Simulado con `git merge-file` y copias temporales, con ediciones equivalentes a estas; el resultado real puede variar algo. Cada conflicto se resuelve una vez, en la rama donde aparece:

| Rama | Conflicto | Resolución |
|---|---|---|
| `feat/36` | `StatusFormat.kt`: la línea de `enum class BlockKind` | Los dos: `ENERGY, RANGE, LOCKS, LIGHTS, TIRES, BATTERY_12V, CLIMATE, WARNINGS, DRIVING, UNAVAILABLE` |
| `feat/36` | `StatusFormatTest.blocksHaveKinds` | `8` de la rama y el `setOf(UNAVAILABLE, RANGE)` de `main` |
| `feat/36` | **Sin marca, pero no compila:** 6 llamadas nuevas a `blocks` sin motor en `StatusFormatTest` (`:286`, `:290`, `:302`, `:309`, `:321`, `:330`) | Añadir `EngineType.UNKNOWN` |
| `feat/37` | `StatusFormat.kt`, final de `energy`: la rama sacó los consumos a `economyRows` | La versión de la rama, con `if (electric) BlockKind.RANGE else BlockKind.ENERGY` |
| `feat/38` | **Sin marca, pero no compila:** `DashboardFormat.gauges(null)` en `VehicleDataViewModelTest.kt:771` | Añadir `EngineType.UNKNOWN` |
| Las tres | `docs/desarrollo.md`, tabla de pruebas | Conservar todas las filas |

`DashboardFormat.kt`, `DashboardScreen.kt`, `Cards.kt` y `DashboardFormatTest.kt` se fusionan solos en las tres. Los documentos no se han simulado: `AGENTS.md` y `README.md` se editan en zonas que las ramas no tocan, para evitarlo. En cada rama: run en verde y revisión del SHA nuevo.

**Queda un resto:** «Evolución» (#38) seguirá enseñando combustible 0 % en un eléctrico con el historial activado, hasta #39.

## Marcha atrás

«Marcha atrás» de `AGENTS.md`: un PR con `git revert -m 1 <merge>`, con un `versionCode` mayor que el instalado. Reversible: no hay datos ni formatos nuevos. **Señal:** CI de `main` en rojo o un «mal» en Q-T43, que vigila quien haga la prueba. Antes de publicar basta con no publicar.

## Verificación

- `APK Android` en verde sobre el SHA final: `./gradlew testDebugUnitTest lintDebug assembleDebug`, permisos, componentes y módulos sin cambios. Referencia: 622 tests, lint con 0 errores y 7 avisos.
- El run rojo del paso 2, con solo los tres tests nuevos fallando.
- `git diff --stat db0552b -- app/src/main` da solo los cuatro ficheros del plan; `app/build.gradle.kts` no aparece en el diff.
- En local: `gitleaks git --redact --no-banner .`. Aquí no se compila.

## Criterios de aceptación

- **CA0** — Llamar a `gauges`, `fuelAlert` o `blocks` sin motor no compila · manual: el `reviewer` lee las tres firmas; un test no puede comprobar que algo no compila
- **CA1** — Dado un EV con el depósito a cero y 100 km o más, con `lowWarning` en `false` o en `true`, Inicio da un solo anillo, el de 12 V, y ningún aviso; sin estado leído, también un anillo · `DashboardFormatTest` › `electricHasNoFuel`
- **CA2** — Dado un EV con menos de 100 km, sale «Autonomía baja» con «Autonomía: N km», sin «depósito» ni «aviso del coche» · `DashboardFormatTest` › `electricLowRangeAlert`
- **CA3** — Dado un EV, «Estado» titula «Autonomía y odómetro» y las dos filas de combustible salen una sola vez, como «No aplica a este motor» · `StatusFormatTest` › `electricFuelRowsDoNotApply`
- **CA4** — Dados ICE, HEV, PHEV y `UNKNOWN`, con las cinco fixtures y con el depósito a 0, `gauges` y `fuelAlert` son iguales entre sí, y «Estado» conserva título, tipo y filas de combustible. Con `lowWarning = true` y autonomía de sobra, tanto con el depósito por encima de 30 como sin lectura, sigue saliendo el aviso. El gasóleo no se distingue: la app lo recibe como `ICE`. Que `UNKNOWN` sea igual que antes lo prueban los tests anteriores, con sus resultados sin tocar · `DashboardFormatTest` y `StatusFormatTest` › `otherEnginesUnchanged`
- **CA5** — Un solo anillo ocupa una fila y mide como mucho `GAUGE_MAX_DP` · `AppLayoutTest` › `singleGauge`
- **CA6** — En un EV no hay surtidor en Inicio ni en «Estado»; en los demás, los mismos iconos que hoy · manual: el `reviewer` lee `rangeIcon`, `kindIcon` y sus usos, porque no hay tests de Compose
- **CA7** — Las notas y el README dicen lo no probado, lo que un eléctrico sigue viendo y lo de «Motor desconocido», sin insinuar con qué coche se ha probado · manual: `reviewer` y pasada `doc`, porque es redacción
- **CA8** — El APK nuevo se instala encima, conserva la sesión y la pantalla cuadra con el motor · manual: Q-T43, porque no hay emulador

## Fuera de alcance

- #39: batería, carga, aceite y «Avisos» en eléctricos, rótulo del repostaje y «Evolución».
- Reconocer un eléctrico que Kia mande con un código de tipo desconocido: no hay dato fiable para hacerlo.

## Preguntas abiertas

Para Tomás, ninguna nueva. Más adelante, sus pasos de siempre: merge, firma, prueba y sí al borrador.

Asumido, sin verificar:

- H43-1: que ningún eléctrico use el aviso de combustible para la batería baja.
- H43-2: el aspecto de un solo anillo en un móvil real.

## Desviaciones y evidencia

- **Paso 1:** el primer run ([51452959673](https://github.com/techtsantana/kia-connect-android/actions/runs/51452959673)) no compiló las pruebas, porque una llamada que ya llevaba motor recibió otro. Corregido en un commit aparte; run en verde: [51453420741](https://github.com/techtsantana/kia-connect-android/actions/runs/51453420741).
- **Paso 2, run en rojo:** [51454124303](https://github.com/techtsantana/kia-connect-android/actions/runs/51454124303), 627 pruebas y 3 fallos, solo `electricHasNoFuel`, `electricLowRangeAlert` y `electricFuelRowsDoNotApply`.
- **`otherEnginesUnchanged` se añadió en el paso 2, no en el 3**, en los dos ficheros. Pasa antes del arreglo, así que prueba que los demás motores siguen como estaban, y no solo que son iguales entre sí.
- **Documentación:** además de lo previsto, `publicar-version.md` nombra Q-T43 como prueba de la 0.1.0, y `AGENTS.md` dice que la publicación espera a #43 y que Q-T10 ya está hecha.
