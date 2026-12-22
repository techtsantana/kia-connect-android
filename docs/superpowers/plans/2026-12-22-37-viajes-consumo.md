# Plan — #37 · Resumir viajes y consumo con comparación entre meses

Fecha: 2026-12-23. Estado: **implementado y documentado en `feat/37-viajes-consumo`; sin mergear, y con Q-T37 pendiente.** Plan aprobado por Tomás (revisión 2), con la **opción (a)** de la pregunta 1: el viaje más largo sale solo de los
días abiertos en la visita, diciendo cuántos son. No hay botón para leer todo el mes. Lo que el código cambió está en «Desviaciones del
implementer», al final.

- Rama: `feat/37-viajes-consumo`, desde `feat/36-estado-completo` en `57f12a52dbdadd2b651fbcdb9c4b7364d68991a8`. Un solo PR, `Closes #37`.
- `$J` = `app/src/main/java/io/github/techtsantana/kiaconnect`, `$T` = `app/src/test/java/io/github/techtsantana/kiaconnect`.
- `up:` = hyundai_kia_connect_api en `125bf82d93e5b7b8fd3f683acab15b11070a4ede`. Al repo no va nada de ahí, tampoco cifras: este plan se copia y las capturas
  son hábitos de conducción de terceros.
- **Revisión 2** (2026-12-23): recoge S1 a S8 de la pasada `plan` de seguridad. Resumen al final.

## Rama y orden respecto a #36

**#37 sale ya de la rama de #36; no espera a `main`.** Toca los mismos ficheros (`StatusFormat.kt`, `VehicleDataViewModel.kt`, `strings.xml`, `UiRulesTest.kt`,
`AGENTS.md`, `README.md`, `docs/desarrollo.md`): salir de `main` garantizaría conflictos.

1. El implementer crea la rama con `git switch -c feat/37-viajes-consumo 57f12a52dbdadd2b651fbcdb9c4b7364d68991a8`, en su propio worktree, y comprueba la base antes de escribir.
2. PR **en borrador con base `feat/36-estado-completo`**: así el diff es solo #37. `android.yml` no filtra la base de los `pull_request`, así que la CI corre.
3. Orden de merge: publicar v0.1.0, mergear el PR 40, mergear #37. El PR 40 debe entrar con **merge commit**, como los anteriores; con squash, #37 tendría que rehacer su base.
4. Tras el merge del 40: `gh pr edit <n> --base main` y traer `main` a la rama con un merge. Eso crea un **SHA nuevo, que no tiene veredicto**. Sobre ese SHA, siempre y en este orden:
   - `APK Android`, lanzado a mano si hace falta (cambiar la base no lo lanza por sí solo);
   - `reviewer`, y después `security-auditor` en pasada `final`: el diff `main...HEAD`, la resolución de conflictos y lo que haya entrado en `main` además del PR 40.
5. **Hasta tener los tres en verde, el PR sigue en borrador y sin `listo-para-merge`.** No se mergea nunca con base `feat/36-estado-completo`: metería #37 en el PR 40 después de su revisión, y `main` no tiene protección de rama
   que lo pare. Además, `Closes #37` solo actúa si el merge es a `main`.

**Si #36 cambia:** se mergea `feat/36-estado-completo` en la rama de #37 (sin rebase ni push forzado) y se repite la CI. Si el cambio toca alguno de los ficheros de este plan, se
repiten también `reviewer` y `security-auditor`. El paso 4 se hace en cualquier caso. Si #36 se descarta, #37 se rehace sobre `main`: del #36 solo usa `InfoBlock.note` y la forma actual de `StatusFormat.energy`.

## Contexto

Se pide entender los viajes y el consumo sin sumar a mano: medias del mes, viaje más largo, ralentí, comparación con el mes anterior y reparto del consumo. Solo la comparación puede
costar una petición, y al tocarla.

Comprobado en el código:

- Viajes: `MonthTrips.summary` trae conducción, ralentí, distancia, velocidad media y máxima; `days` solo trae día y número de viajes (`$J/core/api/TripModels.kt`). Los viajes sueltos
  salen de `DayTrips`, 1 petición por día.
- `VehicleDataViewModel` ya guarda en memoria lo leído en la visita (`monthCache`, `dayCache`, `historyCache`), pero la pantalla solo ve el mes y el día abiertos.
- `TRIPS` y `STATS` están en `AppViewModel.SECURE_SECTIONS`. No se tocan.
- La app marca cada valor con «(unidad sin verificar)» (`TripsFormat.unit`).
- El repo no define agentes propios (`.claude/` solo contiene worktrees).

## Contraste de la investigación

La librería publica cuatro capturas reales de `drvhistory` en Europa, de dos coches **eléctricos** (uno Hyundai y otro Kia), en `up:tests/fixtures/updates/responses/`: `eu_drvhistory_30d.json` y
`eu_drvhistory_30d_867.json` (30 días), y `eu_drvhistory_alltime.json` y `eu_drvhistory_alltime_867.json` (desde siempre). En la revisión 2 se ha recalculado cada afirmación sobre todas. No publica ninguna de `tripinfo` en Europa.

| Punto | Punto de partida | Fuente primaria | Conclusión |
|---|---|---|---|
| Viaje más largo del mes | No sale de `MonthTrips` | `TripStatsMapper.monthTrips`; `up:ApiImplType1.py:2397-2417` | Verificado: solo de los días abiertos |
| Entrada 0 de `drivingInfo` | Sin comentar; la app pinta «código 0» | Está en las 4 capturas y es la primera. Coincide con la suma del detalle, exacta en 3 y con menos de un 1 % de diferencia en la otra. La librería la usa como total de 30 días (`up:ApiImplType1.py:2527-2543`) | Verificado en eléctricos: es el total |
| Entrada 1 | Sin comentar | Es el total dividido entre los días con datos en las 2 de 30 días. En las 2 de «desde siempre» el cociente también es un número entero de días, pero la lista viene por meses y no se puede comprobar | *Inferencia*: se rotula con «(sin verificar)» |
| Entrada 2 | Sin comentar | Solo está en las 2 de 30 días. En una es igual al día más reciente; **en la otra no coincide con ningún día** | **Corregido en la revisión 2: no se sabe qué es.** Se queda en «código 2» |
| ¿Se pueden sumar las entradas? | Sin comentar | No: la 1 sale de la 0 | Solo se usa la 0 |
| Partes del consumo en el total | El mapper solo las lee por día | En las 4 capturas, la entrada 0 trae también `motorPwrCsp`, `climatePwrCsp`, `eDPwrCsp` y `batteryMgPwrCsp` | **Corregido: el reparto sale del total de Kia**, sin sumar días |
| ¿Las partes suman el total? | Sin comentar | Exacto en las 2 de Hyundai; en las 2 de Kia falta mucho menos de un 1 % | Hace falta tolerancia: **2 %**, elegida con margen |
| «Cuidado de la batería» | Puede venir a 0 | 0 en todas las entradas y todo el detalle de las 4 capturas | Un 0 no prueba que no gaste: se dice «Kia da 0» |
| «Desde siempre» | Parecía por días | En las 2 capturas de `periodTarget=1`, `drivingDate` es `yyyyMM`: **son meses**. Su suma da el total | **Defecto actual:** `compactDate` exige 8 cifras, así que cada mes se pinta como «Día · Fecha: sin lectura» y no hay gráfica |
| Gasolina e híbridos | Pueden venir a 0 | La librería solo pide `drvhistory` en EV y PHEV (`up:KiaUvoApiEU.py:515-518` y `:552-555`). Sin capturas de otros motores | *No verificado* |
| Unidades del consumo | Sin verificar | La librería las da como Wh (`up:Vehicle.py:69`) | Siguen marcadas: no se ha contrastado con un coche |
| Unidades de los viajes | Sin verificar | La librería dice minutos (`up:Vehicle.py:28-29`); de la distancia, nada | Siguen marcadas |
| ¿El ralentí va dentro de la conducción? | Sin comentar | Ninguna fuente lo aclara | *No verificado*: se da como proporción, no como parte |
| Consumos medios del estado | Tres, en `StatusFormat` | `StatusFormat.energy`: con unidad de tabla (`FuelEconomyUnit`) | Caben en Estadísticas sin petición si el estado ya está leído |

## Decisión

1. **«Medias del mes»**: viajes, días con viajes, distancia por viaje, distancia por día con viajes y proporción de ralentí. 0 peticiones.
2. **«Viaje más largo»**: solo de los días abiertos en la visita, diciendo cuántos son. Dice «del mes» únicamente si están abiertos todos y cuadran. 0 peticiones. Decidido: opción (a).
3. **«Comparar con el mes anterior»**: botón con su coste. La diferencia se calcula **siempre con la media por día natural**, también entre meses completos; los totales se ven al lado.
   Con menos de 7 días en alguno de los dos meses no se da diferencia. Si el mes anterior ya está leído, no cuesta nada.
4. **«En qué se va la energía»**: reparto desde la entrada total de Kia, solo si las cuatro partes llegan y cuadran con el total (2 %).
5. **«Consumo medio de combustible»** en Estadísticas, con lo que haya en el estado ya leído. Si no se ha leído, una línea dice dónde verlo.
6. **«Desde siempre» se lee por meses**: se corrige el rótulo y sale la gráfica por mes. Entra aquí porque es la comparación de consumo entre meses, sin petición nueva.

Alternativas descartadas:

| Opción | Por qué no |
|---|---|
| Comparar totales, con un aviso si el mes está a medias | El 5 de mes saldría «85 % menos». Un aviso no arregla un número que engaña |
| Comparar con los mismos días del mes anterior (1 al 22) | La API solo da el total del mes; harían falta los días sueltos, muchas peticiones |
| Proyectar el mes en curso a mes completo | Es un dato inventado |
| Leer solo el mes anterior al abrir Viajes | Petición automática, prohibida por la issue |
| Reparto sumando los días | Da otro total en una de las capturas y obliga a tratar días incompletos |
| Consumo por 100 km | Combina dos unidades sin verificar. Queda para cuando se confirmen (#39) |
| Gráfico circular o barra apilada de colores | Pide cuatro colores distinguibles en dos temas. Una barra por parte, con su texto, no depende del color |

**ADR: no.** Reutiliza las reglas de ADR-0007 (petición por gesto, caché de la visita, ventana segura). Se añade una enmienda corta a ADR-0007. El número 0013 queda libre para #38.

## Contrato

### `core/api/TripModels.kt` y `TripStatsMapper.kt`

```kotlin
// Al final, con valor por defecto null: no rompe las construcciones existentes. toString sin cambios (<redactado>).
data class DrivingPeriodStats(/* los 4 de hoy */, val engineConsumption: Double? = null, val climateConsumption: Double? = null,
    val electronicsConsumption: Double? = null, val batteryCareConsumption: Double? = null)
data class DailyDrivingStats(/* los 8 de hoy */, val month: YearMonth? = null)
```

- Claves nuevas en `drivingInfo[]`: `motorPwrCsp`, `climatePwrCsp`, `eDPwrCsp`, `batteryMgPwrCsp`, con `JsonPaths.double`.
- `drivingDate` de 8 cifras → `date`, como hoy. De 6 cifras (`yyyyMM`, **año 2000 a 2099**, mes 1 a 12, solo `0-9` ASCII) → `month` y `date = null`. Otra forma → los dos null. Nunca lanza.
  El límite de años evita leer un `yyMMdd` como un mes del año 2502.

### `ui/home/TripsSummaryFormat.kt` (nuevo, puro)

```kotlin
class ComparisonRow(val label: String, val current: String, val previous: String, val change: String)   // toString: "ComparisonRow(label=…)"
class MonthComparison(val title: String, val currentLabel: String, val previousLabel: String, val note: String, val rows: List<ComparisonRow>)
                                                                                                       // toString: "MonthComparison(rows=N)"
object TripsSummaryFormat {
    const val NOT_COMPUTABLE = "no se puede calcular"
    const val TOO_FEW_DAYS = "pocos días para comparar"
    const val MIN_DAYS = 7
    val ZONE: ZoneId                                                    // Europe/Madrid
    fun coveredDays(month: YearMonth, readAtMillis: Long): Int
    fun averages(trips: MonthTrips, readAtMillis: Long): InfoBlock?      // null si el mes no tiene viajes
    fun longestTrip(trips: MonthTrips, opened: List<DayTrips>, readAtMillis: Long): InfoBlock?   // null si el mes no tiene viajes
    fun compare(current: MonthTrips, currentReadAt: Long, previous: MonthTrips, previousReadAt: Long): MonthComparison?  // null si el anterior no tiene viajes
    fun noPrevious(month: YearMonth): String   // "No constan viajes en noviembre de 2026: no hay con qué comparar."
}
```

**Definiciones comunes.** *Válido* = no null, finito y ≥ 0. *Medible* = válido y > 0. Un mes *no tiene viajes* si `summary == null` y `days` está vacío.

- `viajes` = suma (en `Long`) de `tripCount`; null si `days` está vacío o alguna entrada no trae un número ≥ 0.
- `díasConViajes` = días distintos (`TripsFormat.dayOf`) con suma > 0; null si alguna entrada no trae día reconocible o número válido.
- `coveredDays`: con la fecha de lectura en `ZONE`: mes anterior al de lectura → `lengthOfMonth()`; el mismo → día del mes de la lectura; posterior → 0. Se usa la hora de **lectura**, no la actual:
  un mes leído el día 22 sigue siendo de 22 días aunque se mire más tarde.
- Un mes está *a medias* si su mes es el de la lectura, también el último día.

**`averages`**. Título «Medias del mes», o «Medias de lo que va de mes» si está a medias. Nota: «Lo calcula la app. Las unidades (km y min) están sin verificar.»

| Fila | Fórmula | Si no se puede |
|---|---|---|
| Viajes | `viajes` | «sin lectura» |
| Días con viajes | `díasConViajes` | «sin lectura» |
| Distancia por viaje | `distance / viajes`, 1 decimal, «km» | `NOT_COMPUTABLE` |
| Distancia por día con viajes | `distance / díasConViajes`, 1 decimal, «km» | `NOT_COMPUTABLE` |
| Ralentí | «equivale al N % del tiempo de conducción», `idleTime / driveTime × 100` | `NOT_COMPUTABLE` |

Una división solo se hace si **los dos operandos son medibles**: ningún cero entra en una media ni en un porcentaje. Si `idleTime > driveTime`, `NOT_COMPUTABLE`.

**Números enormes.** `JsonPaths.double` acepta cualquier finito. Todo resultado de una suma, división o porcentaje se comprueba con `isFinite()`; si no lo es, `NOT_COMPUTABLE`. **Ningún `roundToInt()` se llama sobre un valor sin
comprobar**: con NaN lanza y cerraría la app. Los porcentajes se calculan dividiendo primero y multiplicando por 100 después.

Porcentajes: `roundToInt()`; mayor que
0 y redondeado a 0 → «menos del 1 %». Los decimales usan `number()`, sin cambios.

**`longestTrip`**. Título «Viaje más largo». Candidatos: viajes de `opened` cuyo día es de ese mes y con distancia medible. Gana el de mayor distancia; en empate, el de fecha anterior y, dentro del
día, el primero recibido.

- Filas: «Distancia» («20 km (unidad sin verificar)») y «Cuándo» («05/01/2020 a las 08:30»; sin hora reconocible, solo la fecha).
- *Completo* si `díasConViajes` no es null, todos esos días están en `opened`, en cada uno `trips.size` es igual a su `tripCount` sumado y todas las distancias son válidas.
- Nota completa: «De todos los viajes del mes.», o «De todos los viajes de lo que va de mes, según lo leído.» si está a medias (`readAtMillis`).
- Nota parcial: «Solo de los días que has abierto: K de N. Cada día que abras cuesta 1 petición.» N = `díasConViajes`; si es null, sin «de N». K cuenta solo días con viajes.
- Sin días abiertos: sin filas y nota «Kia no lo da en el resumen del mes. Abre un día de la lista y saldrá aquí. Cada día cuesta 1 petición.»
- Con días abiertos y sin candidatos: fila «Distancia: sin lectura» y la nota parcial.

**`compare`**. Título «Comparación con noviembre de 2026» (siempre con año). `currentLabel` y `previousLabel`: «Diciembre de 2026», «Noviembre de 2026».

| Fila | Valor de cada mes | Diferencia |
|---|---|---|
| Viajes | «30 (1,4 por día)» | por día |
| Distancia | «850 km (38,6 km por día)» | por día |
| Tiempo de conducción | «1.200 min (54,5 min por día)» | por día |
| Tiempo al ralentí | igual | por día |
| Velocidad media | «42,5 km/h» | directa |

- Media por día = valor ÷ `coveredDays`. Se enseña si el valor es medible y `coveredDays > 0`; si no, solo el valor. Valor no válido → «sin lectura».
- Diferencia: `p = (a − b) / b × 100` con las medias **sin redondear**. En orden:
  1. `coveredDays` < 7 en alguno de los dos → `TOO_FEW_DAYS` en todas las filas;
  2. `a` o `b` no medible, o `p` no finito → `NOT_COMPUTABLE`;
  3. `p > 900` → «más de 10 veces más»;
  4. `r = p.roundToInt()`: 0 → «casi igual»; −100 → «casi 100 % menos» (hay viajes: no es un 100 %); positivo → «r % más»; otro negativo → «|r| % menos».
  Las cuatro primeras filas añaden « por día» en los casos 3 y 4.
- Nota con un mes a medias: «Diciembre de 2026 va por el día 22 de 31, y ese día puede estar sin acabar. Por eso la diferencia se calcula con la media por día, no con el total.»
- Nota con los dos completos: «No todos los meses duran lo mismo: la diferencia se calcula con la media por día.»
- Las dos terminan con « Las unidades (km, min y km/h) están sin verificar.»

Cambio de año: `YearMonth.minusMonths(1)`; enero de 2027 se compara con diciembre de 2026.

### `ui/home/ConsumptionFormat.kt` (nuevo, puro)

```kotlin
/** [percent] null: no se calcula y no hay barra. toString: "SharePart(label=…)". */
class SharePart(val label: String, val value: String, val percent: String?, val fraction: Float?)
/** toString: "ConsumptionShare(parts=N)". */
class ConsumptionShare(val parts: List<SharePart>, val message: String?, val regenerated: String?, val mismatch: String?)
object ConsumptionFormat { const val TOLERANCE = 0.02; fun share(history: DrivingHistory): ConsumptionShare }
```

Total = la única entrada con `drivingPeriod == 0`. `T` = su `totalConsumed`; `S` = suma de Motor, Clima, Electrónica y Cuidado de la batería.
La última fila es «en otro caso»: con `T > 0` y `S` finita, no queda ningún hueco.

| Caso, en este orden | Resultado |
|---|---|
| No hay entrada 0, hay más de una, o `T` no es válido | `parts` vacío; «Kia no da el consumo de energía de este periodo.» |
| `T == 0` | `parts` vacío; «Kia da un consumo de energía de 0 en este periodo: no hay nada que repartir.» |
| Alguna parte no válida | Partes con su valor o «sin lectura», sin porcentaje; «Kia no da todas las partes: no se calcula el reparto.» |
| `S == 0` | Partes sin porcentaje; «Kia da el total, pero todas las partes a 0: no se calcula el reparto.» |
| `S` no es finita | Partes sin porcentaje; «Las cifras de Kia no se pueden sumar: no se calcula el reparto.» |
| `S / T > 1,02` | Partes sin porcentaje; «Las partes suman más que el total que da Kia: no se calcula el reparto.» |
| `S / T < 0,98` | Porcentajes sobre `T`, con una quinta parte «Sin repartir por Kia» = `T − S` |
| En otro caso | Porcentajes sobre `S` |

- **Los porcentajes suman 100**: parte entera de cada uno, y los puntos que faltan, de uno en uno, a los de mayor resto; en empate, por orden de lista.
- Parte a 0 → `percent = "Kia da 0"`, sin barra (`fraction = null`). Mayor que 0 con 0 puntos → «menos del 1 %». El resto, «N %».
- `value`: el número y «(unidad sin verificar)». `fraction` = valor ÷ base, entre 0 y 1.
- `regenerated`: «Energía regenerada: N (unidad sin verificar). Va aparte: ni se suma ni se resta del reparto.», solo si es medible en la entrada 0.
- `mismatch`: si `T > 0`, `daily` no está vacío, todos sus `totalConsumed` son válidos, la suma es finita y `|suma / T − 1| > 0,02`: «Los días o meses de abajo suman N y Kia da un total de M. Aquí se usa el total de Kia.»

### Ficheros de formato que cambian

- `TripsFormat`: «Periodo» pasa a `0` → «total» y `1` → «media por día con datos (sin verificar)». **Cualquier otro, también el 2, sigue como «código N»**: no se sabe qué es. Un `DailyDrivingStats` con `month` sale con título
  «Mes» y primera fila «Mes: enero de 2020».
- `ChartFormat`: nuevas `consumptionPerMonth(history)` y `distancePerMonth(history): BarChartData?`, con las entradas con `month`, ascendentes, como mucho `MAX_BARS`, etiqueta `MM/yy`. Títulos «Consumo por mes» y
  «Distancia por mes». Resumen: «Consumo por mes (desde siempre): 45 (unidad sin verificar) en 2 meses con consumo; máximo 30 en 01/20.». **Si hay más de 31 meses**, el
  paréntesis dice «(últimos 31 meses con datos)», porque el total ya no es el de siempre. Las dos `…PerDay` no cambian.
- `StatusFormat`: `internal fun economy(status: VehicleStatus): List<InfoRow>`, las tres filas de consumo medio que el coche envía; vacía si no envía ninguna. `energy` la reutiliza mediante una función privada común
  con `Unavailable`, **sin cambiar su salida ni el orden de «No disponible»**.

### `VehicleDataViewModel`

```kotlin
val previousMonth: StateFlow<Load<MonthTrips>>       // Idle hasta tocar «Comparar»
val previousMonthRead: StateFlow<Boolean>            // ya está en la caché de la visita: comparar cuesta 0
val openedDays: StateFlow<OpenedDays>                // días leídos (Loaded) del mes visible, por fecha
fun compareWithPreviousMonth()

/** Mismo fichero. La lista suelta diría en su toString qué días se ha conducido. toString: "OpenedDays(days=N)". */
class OpenedDays(val days: List<DayTrips>)
```

- `compareWithPreviousMonth()`: nada si el mes visible no está `Loaded`, si `previousMonth` o `dayTrips` están en `Loading`, o si `previousMonth` ya es `Loaded` o `NoData`. Tras `Failed`, solo si `canRefresh`.
  Con el mes en `monthCache`, lo reutiliza sin petición; si no, `load(...)` con **una** `gateway.monthTrips` y lo guarda en `monthCache`: ir después a ese mes con «‹» tampoco cuesta.
- `showMonth` devuelve `previousMonth` a `Idle` y recalcula `openedDays` y `previousMonthRead`. Volver a tocar «Comparar» sale de la caché.
- `showMonth`, `openDay` y `refreshMonth` no hacen nada mientras `previousMonth` está en `Loading`: así un resultado no puede llegar a otro mes.
- «Actualizar» el mes visible conserva la comparación, que se recalcula con el dato nuevo. Un fallo no se reintenta solo y no toca el mes visible.
- `openedDays` y `previousMonthRead` se actualizan también al terminar `loadDay` y `loadMonth`. «Datos en crudo» no cambia: sigue enseñando el mes visible, no el comparado.

Sin cambios en `AppGateway`, `core/read`, `core/budget`, `core/auth`, `data/`, permisos, dependencias ni disco.

### Pantallas

`ui/home/SummaryCards.kt` (nuevo, Compose): `MonthComparisonCard(comparison)` y `ConsumptionShareCard(share)`, sobre `GlassCard`.

- Comparación: por fila, un `Column` con `semantics(mergeDescendants = true)`: nombre, «Diciembre de 2026: …», «Noviembre de 2026: …» y la diferencia. Sin verde ni rojo: conducir más no es bueno ni malo.
- Reparto: título «En qué se va la energía»; por parte, «Motor: 80 % · 1.200 (unidad sin verificar)» y una `LinearProgressIndicator` en `primary` sobre `surfaceContainer`, con `clearAndSetSemantics {}`: TalkBack
  lee el texto, que lo dice todo. Con alguna parte a 0: «Un 0 puede querer decir que el coche no lo mide.»
- `TripsScreen`, con el mes leído: «Resumen del mes» (igual) → medias → comparación → gráfica → viaje más largo → días. Las tres tarjetas nuevas, solo si el mes tiene viajes.
  - Antes de comparar: botón «Comparar con el mes anterior» y debajo `home_read_cost`, o «No gasta peticiones: ese mes ya está leído.»
  - `Loading` → `LoadingRow`; `Failed` → `LoadFailure`; `NoData` o `compare == null` → `EmptyState(noPrevious(...))`.
- `StatsScreen`: selector de periodo → combustible → reparto → gráficas (día y mes) → bloques. La tarjeta de combustible va **fuera** del `when`, para que salga aunque Kia no dé estadísticas:
  - eléctrico: no sale;
  - estado leído: las filas de `economy`, o «Consumo medio: No lo envía este coche», con la nota «Son medias que da el coche, no del periodo elegido. Dato del coche: <fecha y antigüedad>.»;
  - estado sin leer: solo el texto «El consumo medio de combustible sale aquí después de leer «Estado» (1 petición).» Sin botón y sin petición.

### `strings.xml`

`trips_compare`, `trips_compare_free`, `trips_compare_loading`, `stats_share_title`, `stats_share_zero`, `stats_fuel_title`, `stats_fuel_note` (`%1$s`), `stats_fuel_unread`. En `settings_costs`, tras «cada día de viajes, 1;»:
«comparar con el mes anterior, 1 si no lo has leído;».

## Ficheros

Lista cerrada. Fuera de ella el implementer para y avisa.

- Nuevos: `$J/ui/home/TripsSummaryFormat.kt`, `$J/ui/home/ConsumptionFormat.kt`, `$J/ui/home/SummaryCards.kt`.
- Modificados: `$J/core/api/TripModels.kt`, `$J/core/api/TripStatsMapper.kt`, `$J/ui/home/TripsFormat.kt`, `$J/ui/home/ChartFormat.kt`, `$J/ui/home/StatusFormat.kt`, `$J/ui/home/VehicleDataViewModel.kt`,
  `$J/ui/home/TripsScreen.kt`, `$J/ui/home/StatsScreen.kt`, `app/src/main/res/values/strings.xml`.
- Tests nuevos: `$T/ui/home/TripsSummaryFormatTest.kt`, `$T/ui/home/ConsumptionFormatTest.kt`; fixtures `drvhistory_30d_periods.json` y `drvhistory_alltime_months.json` en `app/src/test/resources/fixtures/`.
- Tests modificados: `$T/core/api/TripStatsMapperTest.kt`, `$T/ui/home/TripsFormatTest.kt`, `$T/ui/home/ChartFormatTest.kt`, `$T/ui/home/StatusFormatTest.kt`, `$T/ui/home/VehicleDataViewModelTest.kt`,
  `$T/ui/FakeAppGateway.kt`, `$T/core/UiRulesTest.kt`.
- Documentación (`documenter`): `AGENTS.md`, `README.md`, `docs/desarrollo.md`, `docs/publicar-version.md`, `docs/adr/0007-pantallas-de-datos.md`, `docs/adr/0011-version-publicacion-y-licencias.md`,
  `docs/superpowers/plans/2026-12-22-10-v0.1.0.md` y la copia de este plan (la deja el implementer). `docs/adr/0003-almacen-de-secretos.md` y `0004-firma-del-apk-release.md`, solo si citan Q-T10 como pendiente.

## Pasos

1. `TripModels.kt` y `TripStatsMapper.kt`: campos nuevos y `drivingDate` de mes · patrón: `TripStatsMapper.compactDate` y el bloque `daily` del mismo fichero · fixtures nuevas con **cifras inventadas**, nunca las de la
   librería; `TripStatsMapperTest`. La aserción de `drvhistory_alltime.json` se amplía con las cuatro partes que esa fixture ya trae.
2. `TripsFormat.kt` y `ChartFormat.kt`: rótulos de periodo, bloque «Mes» y gráficas por mes · patrón: `ChartFormat.perDay` y `TripsFormat.dayBlock` · `TripsFormatTest`, `ChartFormatTest`.
3. `TripsSummaryFormat.kt`: medias, viaje más largo y comparación · patrón: `ChartFormat.kt` (puro, valores no válidos a null, `toString` sin datos) · `TripsSummaryFormatTest`.
4. `ConsumptionFormat.kt` · mismo patrón. El reparto que suma 100 no tiene precedente en el repo: el `reviewer` lo mira con más detalle · `ConsumptionFormatTest`.
5. `StatusFormat.kt`: extraer `economy` · patrón: `StatusFormat.energy` · `StatusFormatTest`: los casos actuales pasan **sin tocarlos**, más uno nuevo.
6. `VehicleDataViewModel.kt` y `FakeAppGateway.kt` (`monthResults: MutableMap<YearMonth, ReadResult<MonthTrips>>`, con `monthResult` por defecto, y `monthGate`) · patrón: `openDay`/`dayCache` y `statusGate` · `VehicleDataViewModelTest`.
7. `SummaryCards.kt`, `TripsScreen.kt`, `StatsScreen.kt` y `strings.xml` · patrón: `InfoBlockCard` y `Figure` de `Cards.kt`; barra, `SettingsScreen.kt:73-78`.
8. `UiRulesTest.kt`, dos ampliaciones y ninguna otra: `viewModelsArePure` suma los dos formateadores a `named`; `overviewShowsOnlyStatus` suma a `forbidden` `.previousMonth`, `.openedDays`, `TripsSummaryFormat` y `ConsumptionFormat`,
   porque Inicio admite capturas y esos flujos llevan datos de viajes. `WiringRulesTest` no se toca.
9. CI y, después, documentación.

Avisos para el implementer:

- Nada de esto va en `Cards.kt`: es fichero de Inicio y `overviewShowsOnlyStatus` prohíbe ahí los tipos de viajes.
- Sin la palabra `raw` en `ui/` (ni en comentarios), sin animaciones y sin tres literales alfanuméricos seguidos en una lista (gitleaks).
- `TripStatsMapper.kt` ya está en `THIRD_PARTY_NOTICES.md`; los ficheros nuevos son código propio.

## Impacto

- **Capas:** `core/api` (parseo) y `ui/home`. La interfaz sigue usando solo `AppGateway`.
- **Agentes del repo:** ninguno; el repo no los define. Pendiente conocido.
- **Otros sistemas:** ninguno. Kia recibe la misma petición `tripinfo` de mes que hoy al pulsar «‹».
- **Peticiones:** como mucho 1 más por mes comparado y visita, siempre al tocar. Cuenta en el presupuesto y respeta los bloqueos, porque pasa por el mismo `gateway`.
- **Privacidad:** los viajes son hábitos de conducción. Siguen en memoria, en secciones con `FLAG_SECURE`, y ningún `toString` nuevo lleva valores.
- **#38 y #39:** no se les cierra nada. Los formateadores reciben el dato y su hora de lectura, sin saber de dónde vienen; #39 podrá añadir consumo por distancia junto al reparto.

| Riesgo | Qué se hace |
|---|---|
| Los últimos viajes pueden no haber llegado aún a Kia: el mes en curso saldría bajo | La nota dice hasta qué día va; no verificado |
| El servicio se contrató a mitad del mes anterior: su media por día sale baja | La API no lo dice. Aceptado: los totales de los dos meses están a la vista |
| La entrada 1 puede no ser la media por día en otros coches | Se rotula «(sin verificar)». El reparto y los avisos usan solo la entrada 0, la misma que usa la librería |
| Más de 31 meses en «Desde siempre» | La gráfica dice que son los últimos 31 |
| En gasolina e híbridos puede no haber nada | Cada caso tiene su texto, y la tarjeta de combustible sale igualmente |
| Pantallas más largas | Orden de más a menos útil; las listas largas quedan al final |

## Marcha atrás

- PR con `git revert -m 1 <merge>` sobre `main` y un `versionCode` mayor que el instalado (`AGENTS.md`, «Marcha atrás»). No hay datos ni formatos en disco: es reversible sin copia.
- Señal: `APK Android` en rojo en `main`, la app se cierra al abrir Viajes o Estadísticas, o el contador sube sin tocar nada. La vigilan el orquestador (CI) y Tomás (Q-T37).

## Verificación

En local no hay JDK ni SDK. Vale el run de `APK Android` (`testDebugUnitTest lintDebug assembleDebug`, más las comprobaciones de permisos, componentes, módulos y nativas) sobre el SHA final: 0 fallos, lint sin errores nuevos
(hoy 7 avisos) y permisos y módulos iguales a la base (654 tests). En local, solo `gitleaks git --redact --no-banner .`. La regresión son las suites existentes, sin borrar ni relajar casos.

## Criterios de aceptación

Tests de `TripsSummaryFormatTest`, salvo que se diga otro.

- **CA1** — Dado `tripinfo_month.json`, salen 3 viajes, 2 días, «28,3 km», «42,5 km» y «equivale al 8 % del tiempo de conducción» · `averagesOfMonth`
- **CA2** — Dado un cero, un null, un negativo o un NaN en un operando, esa fila dice «no se puede calcular» y las demás siguen; con `Double.MAX_VALUE` no lanza · `averagesNeverUseZeros`
- **CA3** — Dada una entrada sin día o sin número, «Viajes» o «Días con viajes» dicen «sin lectura» y no hay medias con ellos · `partialDaysAreNotAveraged`
- **CA4** — Dados 1 de 2 días abiertos, el viaje más largo dice «1 de 2»; con todos y cuadrando, «De todos los viajes del mes»; si el número de viajes no cuadra, sigue parcial; sin ninguno, solo la nota · `longestTripSaysItsScope`
- **CA5** — Dado diciembre de 2026 leído el día 22 con 850 km y noviembre con 1.200, sale «38,6 km por día», «40 km por día» y «3 % menos por día», y la nota dice «día 22 de 31» · `partialMonthComparesPerDay`
- **CA6** — Dado enero de 2027, se compara con «Diciembre de 2026» · `comparisonCrossesYear`
- **CA7** — Dados 6 días leídos, todas las diferencias dicen «pocos días para comparar»; con 7, hay porcentaje · `fewDaysGiveNoChange`
- **CA8** — Diferencias: 0 en un lado → «no se puede calcular»; +0,4 % → «casi igual»; más de 10 veces → «más de 10 veces más por día»; casi nada frente a mucho → «casi 100 % menos por día»; `Double.MAX_VALUE` y `Double.MIN_VALUE` no lanzan · `changeEdges`
- **CA9** — Dado un mes anterior sin viajes, `compare` da null y el texto lo dice con mes y año · `previousWithoutTrips`
- **CA10** — Dado un mes leído estando en curso y mirado ya en el siguiente, se cuentan los días de su lectura · `coveredDaysUseReadTime`
- **CA11** — Abrir Viajes hace 1 petición; comparar, 1 más; volver a tocar, ir a ese mes y volver a comparar, 0 · `VehicleDataViewModelTest` › `compareReadsPreviousMonthOnce`
- **CA12** — Con el mes anterior ya leído, comparar hace 0 peticiones y `previousMonthRead` es true · `VehicleDataViewModelTest` › `compareReusesVisitCache`
- **CA13** — Con la comparación en marcha, dos toques, cambiar de mes, abrir un día o actualizar no hacen nada · `VehicleDataViewModelTest` › `compareBlocksOtherReads`
- **CA14** — Si la petición falla, el mes visible sigue, no se reintenta sola y solo se repite si el error lo ofrece · `VehicleDataViewModelTest` › `compareFailureKeepsMonth`
- **CA15** — Reparto con total: los porcentajes suman 100; una parte a 0 dice «Kia da 0» y no lleva barra · `ConsumptionFormatTest` › `sharesAddUpTo100`
- **CA16** — Cada caso de la tabla del reparto da su mensaje, también a un lado, a otro y justo en el 2 %, y con `Double.MAX_VALUE` en las cuatro partes y en el total, sin lanzar · `ConsumptionFormatTest` › `everyCaseHasItsMessage`
- **CA17** — Dadas las entradas 0, 1 y 2, solo cuenta la 0 · `ConsumptionFormatTest` › `onlyTotalPeriodCounts`
- **CA18** — Dada una suma de días que se aparta más del 2 %, sale el aviso; con menos, no · `ConsumptionFormatTest` › `mismatchIsTold`
- **CA19** — `202001` se lee como mes; `202013`, `250205` y `20201340`, null, sin excepción · `TripStatsMapperTest` › `monthlyDetail`
- **CA20** — «Desde siempre» da bloques «Mes» y gráficas por mes; con 32 meses, el resumen dice «últimos 31 meses con datos». El periodo 1 lleva «(sin verificar)» y el 2 sale como «código 2» · `TripsFormatTest` › `monthlyBlocks` y `ChartFormatTest` › `perMonthCharts`
- **CA21** — `economy` da las filas que el coche envía, y «Estado» no cambia · `StatusFormatTest` › `economyRows` y los casos existentes
- **CA22** — Ningún `toString` nuevo lleva valores ni fechas; `OpenedDays`, solo cuántos días hay · `toStringsHideValues` en los dos tests nuevos y `VehicleDataViewModelTest` › `toStringsHideData`, ampliado con los tres flujos
- **CA23** — Las reglas de `UiRulesTest` y `WiringRulesTest` siguen verdes sin relajar ninguna, `SECURE_SECTIONS` no cambia y Inicio no puede usar los flujos ni los formateadores nuevos · suites existentes, con `overviewShowsOnlyStatus` ampliada
- **CA24** — Las tarjetas se leen en los dos temas y con TalkBack · manual: Q-T37; el repo no tiene tests de interfaz (ADR-0006)

## Prueba manual Q-T37

**Unos 5 minutos y 5 peticiones**, más 2 si hay que renovar la sesión. APK release de `main`, instalado encima y sin «Forzar lectura». Se puede hacer junto con Q-T36: el paso 4 es la misma lectura de «Estado».

| Paso | Qué se hace y qué tiene que salir | Peticiones |
|---|---|---|
| 1 | Viajes: medias y tarjeta «Viaje más largo» sin datos | 1 |
| 2 | «Comparar con el mes anterior»: dice hasta qué día va el mes y no compara totales. En los seis primeros días del mes, «pocos días para comparar». Ir a «‹» y volver no gasta | 1 |
| 3 | Abrir un día: el viaje más largo dice «1 de N» | 1 |
| 4 | Inicio → «Leer estado» | 1 |
| 5 | Estadísticas: consumo medio de combustible, y el reparto o el texto que explica por qué no sale | 1 |
| 6 | Cambiar el tema y volver a mirar los pasos 2 y 5. En Ajustes, «En esta visita» cuadra con lo gastado | 0 |

Opcional: «Desde siempre», que tiene que salir por meses (1 petición más). En la issue, solo «bien» o «mal», el paso y la pantalla: ni cifras, ni qué datos manda el coche.

## Documentación por actualizar

- `README.md`: en «Añadido después de la versión 0.1.0», medias, comparación, viaje más largo de los días abiertos y reparto. Decir que las unidades están sin verificar.
- `AGENTS.md`: sección «Viajes y consumo (#37)» (fórmulas, tolerancia, qué se sabe y qué no de los periodos 0, 1 y 2, meses en «Desde siempre», 7 días), tabla de paquetes, tests y run. Quitar lo que quede viejo.
- `docs/desarrollo.md`: fila y procedimiento de Q-T37, pendiente. `docs/adr/0007`: enmienda con la comparación por gesto.
- **Pendiente de v0.1.0, si no lo ha hecho antes otro PR:** Q-T10 pasa a «2026-12-22, global» en `docs/desarrollo.md`, `AGENTS.md`, ADR-0011 y el plan de #10. **Fuente: el comentario del
  orquestador en la issue #10** (https://github.com/techtsantana/kia-connect-android/issues/10#issuecomment-7971177274, leído: «bien», sobre el APK de `db0552b`); el `documenter` lo enlaza. Fue una respuesta global: no se da por confirmado cada paso.
- **Publicación:** mirar `gh release view v0.1.0 --json isDraft,publishedAt` al documentar. El 2026-12-22, al escribir este plan, era un **borrador** sobre `db0552b`, sin adjuntos. Solo con `isDraft = false` se
  escribe «publicada», y entonces se corrige también «Todavía no se ha ejecutado entero» de `docs/publicar-version.md`.
- **La copia del plan y toda la documentación van sin cifras de las capturas de terceros**: solo el nombre del fichero y lo que se concluye. Las fixtures del repo llevan cifras inventadas.
- La versión no sube: 0.2.0 al cerrar #36-#39.

## Fuera de alcance

- Guardar meses en disco o ver evolución (#38). Consumo por distancia y todo lo de carga (#39).
- Leer todos los días de un mes de una vez (opción (b), descartada), comparar dos meses cualesquiera y comparar estadísticas de dos periodos.
- Confirmar las unidades contra el coche: haría falta comparar con el cuadro. Issue nueva si se quiere.

## Decisiones de Tomás

1. **«Viaje más largo» del mes: opción (a)** (2026-12-23). Kia no lo da en el resumen; sale de los días que se abran, diciendo «3 de 12». No añade
   peticiones, pero **cada día que se abra sigue costando 1**, y la tarjeta lo dice.
   - Descartada la (b): un botón que leyera los días que faltan, de 1 a 31 peticiones seguidas. La cuota real de Kia no está verificada (ADR-0005) y
     una ráfaga así puede acabar en límite o en bloqueo de la cuenta. Retomarla pide plan nuevo y otra pasada de seguridad.

Asumido, sin necesidad de respuesta: 7 días como mínimo para comparar, 2 % de tolerancia y corregir «Desde siempre» en este PR.

## Revisión 2: qué cambió

| Hallazgo | Cambio |
|---|---|
| S1 | El periodo 2 ya no se interpreta: «código 2». Las inferencias se han recalculado sobre las 4 capturas |
| S2 | Tras cambiar la base a `main`: CI, `reviewer` y pasada `final` sobre el SHA nuevo; hasta entonces, borrador y sin `listo-para-merge` |
| S3 | Comprobación de finitos en sumas, divisiones y porcentajes; tabla del reparto sin huecos; casos con `Double.MAX_VALUE` |
| S4 | `overviewShowsOnlyStatus` prohíbe también los flujos y formateadores nuevos |
| S5 | Con más de 31 meses, el resumen dice «últimos 31 meses con datos» |
| S6 | `OpenedDays`, con `toString` de solo tamaño |
| S7 | El periodo 1 lleva «(sin verificar)» en la pantalla |
| S8 | «casi 100 % menos», años 2000 a 2099 y ninguna cifra de terceros |

## Desviaciones del implementer

| Punto del plan | Qué hace el código y por qué |
|---|---|
| `díasConViajes` es null si alguna entrada no se entiende | También si el mes trae totales sin lista de días: «Días con viajes: 0» al lado de una distancia sería falso. Sale «sin lectura» |
| Viaje más largo *completo* | Además, los días abiertos con viajes tienen que ser justo los del mes: si hay uno que el mes no cuenta, no cuadra y sigue parcial |
| «K de N» | K son los días abiertos cuyos viajes cuadran con los del mes. Un día abierto no se relee en la visita: si se conduce y se actualiza el mes, se queda viejo, no cuenta y la nota lo dice («puede faltar alguno»). También dice si falta alguna distancia, y calla el coste si no queda ningún día por abrir (S1 de la pasada `impl`) |
| Nota de la comparación con un mes a medias | Si el mes anterior también se leyó a medias (la visita cruza el cambio de mes), la nota nombra los dos |
| `mismatch` con la resta `suma / T − 1` | Se compara `suma / T` con 0,98 y 1,02, como en las partes: con la resta, el redondeo daba aviso justo en el 2 % |
| `ConsumptionShare` | Añade `hasZeroPart`, para que la pantalla sepa cuándo decir que un 0 puede no estar medido |
| Pasos | Las pruebas se subieron primero en rojo: la de «Desde siempre», sobre el código anterior; las demás, sobre una versión sin salvaguardas |
| Tarjeta del reparto | Dice que solo se ha comprobado con muestras de coches eléctricos (S2 de la pasada `impl`) |
| Consumo medio de combustible sin el estado leído | Un texto para cada caso: sin leer, leyendo, fallo y sin datos. Lo da `ConsumptionFormat.fuelPending`, y por eso no hay `stats_fuel_unread` en `strings.xml` (S3 de la pasada `impl`) |
