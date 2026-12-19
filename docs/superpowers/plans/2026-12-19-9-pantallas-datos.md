# Plan — #9 · Mostrar el estado, la ubicación, los viajes y el JSON en crudo

Repo: `techtsantana/kia-connect-android` (público). Base: `main` @ `964764e` (#8 mergeada y cerrada tras Q-T1).
Rama propuesta: `feat/9-pantallas-datos`. Issue #9: `enhancement`, `en-curso`, `prioridad:media`, «Parte de #1», sin
comentarios. Fecha: 2026-12-19. Autor: planner. Estado: **implementado** (revisión 2 del plan, con las desviaciones del final). Copia del documenter. Las
preguntas a Tomás están cerradas, y el resto entra en su OK previo a los planes de #3-#10.

> **Revisión 2 (2026-12-19).** Dos cambios:
> - **Pasada 🛡plan** (`security-feat-9-pantallas-datos-plan.md` del scratchpad, CHANGES_REQUESTED): se incorporan S1
>   (IMPORTANTE) y S2-S9 (MENORES); ninguno se rechaza.
> - **Decisiones de Tomás:**
>   - QT9-1 = (a): `FLAG_SECURE` en la vista en crudo, la ubicación, los viajes y las estadísticas. Amplía QT8-2.
>   - QT9-2: sin conmutador; la vista en crudo va siempre redactada.
>   - QT9-3: el PR lleva `Refs #9` y Tomás cierra la issue a mano tras Q-T9.
>
> Cambian:
> - Decisiones 6-8 y el ADR;
> - el Contrato de `RawJsonRedactor`, `VehicleDataViewModel`, `MapsLauncher`, `LocationScreen` y las reglas sobre
>   fuentes;
> - los pasos 1 y 7;
> - CA1-CA3, CA14, CA19, CA24 y CA25, y los CA nuevos CA3b, CA14b y CA25b;
> - Q-T9 (coste por paso, capturas, hora futura);
> - «Preguntas abiertas»;
> - la tabla «Respuesta a 🛡plan», al final.
>
> No cambia la lista de ficheros.

Copia para el repo: el documenter la deja en `docs/superpowers/plans/2026-12-19-9-pantallas-datos.md` (como #7 y #8),
sin rutas del scratchpad.

---

## Contexto

**Qué se pide (resumen propio).** Pantallas de solo lectura para el coche elegido:

- el estado por bloques: combustible, autonomía y odómetro; cierres; luces y neumáticos; 12 V; clima; avisos;
- la ubicación, con «Abrir en mapas» (intent `geo:`, sin geocodificación de terceros);
- los viajes del mes y del día, y las estadísticas;
- la vista JSON en crudo, redactada por defecto y con `FLAG_SECURE`;
- la hora del dato y la fuente, siempre visibles;
- «Forzar lectura» con un diálogo de aviso.

Además, cierra los pendientes que #7 y #8 dejaron para #9. Coincide con el cuerpo de #9 y con la fila T7 del plan de
la v1 (`docs/superpowers/plans/2026-12-16-1-v1-solo-lectura.md:118`). Única diferencia: el conmutador de la vista en crudo que preveía la v1 no
entra. Lo decidió Tomás (QT9-2).

**Comprobado en el repo (lectura de `main` @ `964764e`):**

- **Lector.** `core/read/VehicleReader.kt` ya ofrece una petición por método:
  - `cachedStatus` (`:90-93`), `parkLocation` (`:95-98`), `monthTrips` (`:100-103`), `dayTrips` (`:105-108`) y
    `drivingHistory` (`:110-113`);
  - `forceRefresh` (`:120-121`), que hace dos.

  Todos devuelven `ReadResult` con `ReadError.userMessage` en español (`core/read/ReadResult.kt:16-103`).
  `forceRefresh` exige un `BatterySnapshot` de este proceso (`:145`); sin él da `ForceDenied(BATTERY_UNKNOWN)`.
- **Presupuesto.** `core/budget/RequestBudget.kt` da `status(): BudgetStatus?` (`:68-88`) con `used`, `dailyLimit`,
  `remaining`, `serverBlockedUntilEpochMillis`, `forcedToday` y `nextForcedAllowedAtEpochMillis`. También da
  `setDailyLimit(limit)` (`:91-96`, de 50 a 150). `Battery12VPolicy.evaluate(snapshot, now)`
  (`ForceRefreshGuard.kt:47-56`) es puro y público.
- **Contenedor.** `AppContainer.kt:42` y `:49-55` exponen `budget` y `reader` como `val` públicos «para #9». Nadie
  fuera de `AppContainer.kt` los usa (comprobado con grep en `src/main`). La UI solo ve `ui/AppGateway.kt`, que no
  tiene lecturas de datos.
- **Rutas.** `ui/AppViewModel.kt`:
  - `AppRoute.Home(vehicle)` lleva la ficha mínima (`:27-28`);
  - `isSecure` vale `true` solo en `Login` e `ImportProfile` (`:180-183`);
  - `changeVehicle()` ignora el resultado de `forgetSelectedVehicle()` (`:100-105`; esto es M1 del reviewer de #8);
  - `RouteScopes` conserva el dueño si la ruta es igual (`ui/RouteScopes.kt:23-32`).
- **Inicio provisional.** `ui/home/VehicleHomeScreen.kt` no hace peticiones y muestra «Todavía no se leen datos del
  coche».
- **VIN.** No hace falta: `KiaReadApi` construye todas las lecturas con `vehicle.vehicleId` y `ccs2ProtocolSupport`
  (`data/net/KiaReadApi.kt:58,64,73,83,94,101,158`); ninguna usa el VIN. La ficha mínima
  (`SelectedVehicleCodec.minimal`, `:77-90`) lleva los dos campos. **Conclusión: #9 no necesita el VIN ni volver a
  listar.** Consecuencia: la vista en crudo no puede mostrar la entrada de la lista de vehículos (su `raw` no se
  guarda). Se acepta.
- **Datos sensibles en el `raw` del estado.** `VehicleStatus.raw` es `state.Vehicle` entero y **lleva la posición**:
  `Location.GeoCoord.Latitude/Longitude/Altitude` en `fixtures/carstatus_latest_hev.json`, `…_ice.json` y
  `…_sentinels.json`. La vista en crudo no puede limitarse a quitar el VIN: hay que redactar por clave en todo el árbol.
- **Valores especiales.** Los centinelas ya llegan como `null`: presión 255 y autonomía 4095/1023
  (`Ccs2StatusMapper.kt:23-25,134-135,217`). Para `NO_DATA` (`5921`) y `UNSUPPORTED` (`4005`) existe
  `ServerErrorKind` (`ApiError.kt:111-119`): sirven para «sin datos» en viajes y estadísticas de ICE/HEV (H3 de #7).
- **Reglas sobre fuentes que #9 toca:**
  - `UiRulesTest.noBrowser` (`core/UiRulesTest.kt:94-126`) prohíbe `startActivity(`, `ACTION_VIEW` e `Intent.ACTION_`
    en todo `src/main/java`. Un `geo:` exige una excepción explícita.
  - `UiRulesTest.secureWindowIsCentral` y `screenViewModelsUseRouteOwner`.
  - `UiRulesTest.viewModelsArePure`: los `*ViewModel.kt` sin `android.*`.
  - `WiringRulesTest.sessionIsNotExposed`.
- **No hay agentes del repo**: `.claude/` solo tiene `worktrees/`. Queda **pendiente**; nadie los crea.
- **Precedentes:**
  - patrón de ViewModel con una petición por visita: `ui/vehicles/VehiclesViewModel.kt:39-101`, con tests en
    `VehiclesViewModelTest.kt`;
  - textos en español como literales de Kotlin puro: `ReadError.userMessage` y `ProfileImportViewModel.MESSAGE_*`
    (desviación 6 de #8).

**Hecho nuevo (comentario de cierre de #8).** Q-T1 salió bien en el móvil de Tomás, con el APK release de `main`
(run 50481528120, `964764e`):

- login a la primera, con un perfil v1 de una sola identidad CCI;
- lista de vehículos;
- coche elegido;
- reapertura sin indicador de carga, así que `AndroidKeyStore` descifra en el dispositivo.

La sesión quedó abierta, **sin «Recordar contraseña»**. **No se ha hecho ninguna lectura de datos del coche contra
Kia**: #9 es la primera. Ver «Prueba real de #9 (Q-T9)».

---

## Decisión

1. **Secciones dentro de la ruta `Home`, con un solo ViewModel de datos por visita.**
   - Se añade `HomeSection` (`OVERVIEW`, `STATUS`, `LOCATION`, `TRIPS`, `STATS`, `RAW`, `SETTINGS`). Vive en
     `AppViewModel` y viaja en `Screen.section`. **No es parte de `AppRoute`**, así que cambiar de sección no cambia de
     ruta. `RouteScopes` conserva el dueño y el `VehicleDataViewModel` de la visita: los datos leídos en «Estado»
     siguen ahí al abrir «Datos en crudo», sin pedirlos otra vez.
   - Salir de `Home` (cambiar de vehículo, cerrar sesión, login, perfil) vacía el store, como en #8. Los datos del
     coche mueren con la visita.
   - **Descartado:**
     - (a) **Una ruta por sección.** `RouteScopes` vaciaría el store en cada cambio: la vista en crudo perdería el
       estado y habría que volver a pedirlo.
     - (b) **Pestañas con el estado solo en el composable.** `FLAG_SECURE` por sección no se decidiría en
       `AppViewModel` (S6 de #8) ni se probaría en JVM.
     - (c) **Navigation Compose.** Lo descartó ADR-0006.
2. **Peticiones solo por gesto del usuario.**
   - Arrancar la app y llegar a `Home` no pide nada: se conservan `AppViewModelTest.routesWithoutNetwork` y la frase
     del README.
   - Abrir una sección por **primera vez en la visita** hace su petición: «Estado» 1, «Ubicación» 1, «Viajes» 1 (el
     mes en curso), «Estadísticas» 1 (últimos 30 días).
   - Volver a esa sección en la misma visita no repite la petición. Para repetirla está el botón «Actualizar».
   - Un día de viajes, otro mes o el periodo «Desde siempre» se piden al tocarlos. Lo ya leído en la visita no se
     vuelve a pedir.
   - «Datos en crudo» y «Ajustes» no hacen peticiones a Kia.
   - Un error **no** se reintenta solo: se reintenta solo con el botón, y solo cuando el error lo ofrece.
3. **«Forzar lectura» solo con el estado ya leído en esta visita** (pendiente de #7). El botón sale en «Estado» cuando
   hay un estado cargado y el coche es CCS2. Pulsarlo abre un diálogo con:
   - lo que cuesta: despierta el coche, gasta 12 V y 2 peticiones, y tarda unos 30 s;
   - el cupo: forzadas hoy, de 2, y la siguiente permitida;
   - lo que queda del presupuesto;
   - **el dato de 12 V con su antigüedad**: «78 %, dato de hace 3 h (19/12 10:32)».

   El botón «Forzar» del diálogo solo se activa si la comprobación previa pura (`ForcePreview`) no encuentra ningún
   motivo de rechazo. `VehicleReader` sigue siendo quien decide de verdad: si deniega, el diálogo muestra su
   `userMessage`. Tras el éxito, el estado mostrado pasa a ser el forzado y la fuente dice «lectura forzada».
4. **Hora del dato y fuente, siempre visibles.**
   - «Estado»: «Dato del coche: dd/MM/aaaa HH:mm (hace X)», a partir de `VehicleStatus.updatedAt`; «Leído por la app:
     HH:mm»; y «Fuente: caché del servidor de Kia (no despierta el coche)» o «Fuente: lectura forzada (se despertó el
     coche)».
   - «Ubicación»: la hora de `ParkLocation.time`.
   - Viajes y estadísticas: el mes, el día o el periodo pedido.
   - Las horas se muestran en la zona del móvil; el día de «mes en curso», en `Europe/Madrid`, como el presupuesto.
5. **Presupuesto visible.** En «Resumen» y en «Ajustes» se muestra «Quedan N peticiones hoy (de L)», o «Kia pidió
   parar: sin peticiones hasta las HH:mm del dd/MM», o «No se puede leer el contador de peticiones». El valor se
   relee (localmente, sin petición) al abrir esas secciones y tras cada lectura. «Ajustes» lleva un `Slider` del tope,
   de 50 a 150 en saltos de 10, que llama a `setDailyLimit`; si falla, avisa.
6. **Vista en crudo redactada siempre, sin conmutador** (QT9-2, decidido por Tomás).
   - `core/RawJsonRedactor` (Kotlin puro) recorre el árbol con una profundidad máxima. Redacta (S1):
     - **subárboles enteros** de ubicación y dirección (`Location`, `GeoCoord`, `coord`, `gps…`, `address`…);
     - por **palabra de la clave**: coordenadas, VIN, secretos, identificadores (también los del módem y la línea) y
       nombres;
     - por **forma** del valor, **también dentro de un texto más largo**: VIN, UUID, email, JWT, matrícula y pares de
       coordenadas.

     Usa `Redactor`. La posición se ve en «Ubicación»; en la vista en crudo no se ve ningún campo de esos subárboles.
   - Solo muestra lo leído en esta visita: estado, ubicación, viajes del mes y del día, y estadísticas. Cada bloque
     lleva su título y su hora.
   - El texto ya redactado es lo único que llega al estado de la UI. El `raw` sin redactar no sale de
     `VehicleDataViewModel` (lo vigila una regla sobre fuentes).
   - Sin botón de copiar, así que no hace falta `EXTRA_IS_SENSITIVE`; el texto no es seleccionable. Copiar queda fuera
     de alcance.
   - Tamaño acotado (`MAX_CHARS`). Se pinta por líneas en una `LazyColumn`.
7. **«Abrir en mapas» con `geo:`, como excepción única y revisada a `noBrowser`.**
   - `ui/home/MapsLauncher.kt` es el **único** fichero de `src/main/java` que puede contener `startActivit…`,
     `Intent(`, `Intent.ACTION_VIEW` y `Uri.parse(` (S5).
   - `openInMaps(activity, latitude, longitude)` construye **dentro** la URI con `GeoUri.of(lat, lon)`, que es puro y
     está probado. Ningún llamador le pasa una URI.
   - Formato: `geo:<lat>,<lon>?q=<lat>,<lon>` con 6 decimales, `Locale.ROOT` y rangos válidos. **Sin etiqueta**, así
     que el apodo del coche no sale a la app de mapas.
   - Sin `<queries>` ni `resolveActivity`: se captura `ActivityNotFoundException` sin usar la excepción, y se avisa de
     que no hay ninguna app de mapas.
   - La regla nueva `UiRulesTest.mapsLauncherOnlyGeo` fija todo lo anterior.
   - Consecuencia, que se dice en pantalla (S5.3): al pulsar, la posición sale hacia la app de mapas que tenga
     registrado `geo:`. Si hay una predeterminada, va directa; si hay varias, Android muestra el selector. Esa app puede
     mandar la búsqueda a su servicio.
   - Es un uso que inicia el usuario con sus propios datos. «Sin terceros», en la issue, quiere decir sin
     geocodificación propia.
   - `createChooser` sigue prohibido: se respeta la app predeterminada del usuario.
8. **`FLAG_SECURE` en `RAW`, `LOCATION`, `TRIPS` y `STATS`** (QT9-1 = (a), decidido por Tomás; amplía QT8-2).
   - «Resumen», «Estado» y «Ajustes» admiten capturas: no llevan la posición ni hábitos de conducción.
   - `AppViewModel.isSecure(route, section)` lo decide, y lo aplica el `SecureWindowEffect` que ya existe. No se toca
     `SecureWindowEffect.kt`.
   - **No verificado hasta Q-T9**:
     - que el flag se aplique al cambiar de sección dentro de la misma Activity;
     - que no haya un fotograma sin flag;
     - la miniatura de recientes.
9. **La UI deja de ver `reader` y `budget`.** `AppGateway` gana ocho métodos, que `AppContainer` delega. `reader` y
   `budget` pasan a `private`, igual que `session` en #8, y `WiringRulesTest.coreIsNotExposed` lo vigila. Hoy nadie
   los usa fuera, así que no rompe nada.
10. **Textos.**
    - Los formateadores (`StatusFormat`, `TripsFormat`, `BudgetFormat` y `ForcePreview`) son Kotlin puro con literales
      en español, `Locale("es", "ES")` y zona por parámetro, para probarlos en JVM. Precedente: `ReadError.userMessage`.
    - Los títulos y botones van a `strings.xml`.
    - Las unidades no verificadas (H2 de #7) se marcan como «(unidad sin verificar)», sin convertir.
    - Los códigos de asiento se muestran como «código N».
11. **Pendientes de #8:**
    - **M1**: si «Cambiar de vehículo» no consigue borrar la selección, se navega igual y se avisa con
      `AppNotice.SELECTION_NOT_FORGOTTEN`: «No se ha podido olvidar el vehículo guardado. Si cierras la app sin elegir
      otro, volverá a salir este».
    - **M3**: `unreadable_body` deja de atribuirlo todo al bloqueo del móvil. Texto en el Contrato.
12. **Sin dependencias nuevas.** `Slider`, `LazyColumn` y `AlertDialog` vienen en material3 y foundation (BOM
    2026.12.00). El JSON con sangría sale de `Json { prettyPrint = true }` sobre `JsonElement`, que ya está en
    kotlinx-serialization-json 1.13.0 sin el plugin.

**ADR: sí.** **ADR-0007 — «Pantallas de datos: secciones de `Home`, peticiones por gesto, vista en crudo redactada y
excepción `geo:`»**, con una enmienda a las Consecuencias de ADR-0006: QT9-1 = (a) amplía la decisión QT8-2 de Tomás.
`FLAG_SECURE` ya no es solo login e importación; también son seguras las secciones `RAW`, `LOCATION`, `TRIPS` y `STATS`
de `Home`.

- **Contexto**: primera lectura real de datos; datos personales (posición, hábitos de conducción) en un repo público y
  sin tests de UI.
- **Opciones**: las de la decisión 1 (una ruta por sección, estado en el composable, Navigation); para la vista en
  crudo, conmutador o siempre redactado; para el mapa, `geo:`, coordenadas en texto y sin botón, o un mapa embebido
  (dependencia y terceros, descartado).
- **Consecuencias**: los datos solo viven lo que dura la visita a `Home`; hay una excepción con nombre a `noBrowser`;
  el `raw` de la lista de vehículos no se muestra; revisar si el uso real pide más caché en memoria.

---

## Contrato

Paquete base `io.github.techtsantana.kiaconnect`. Los nombres son literales.

### `core/RawJsonRedactor.kt` (nuevo, Kotlin puro, sin `android.*`)

```kotlin
object RawJsonRedactor {
    const val MAX_CHARS = 200_000
    const val MAX_DEPTH = 64
    const val REDACTED = "<redactado>"
    const val UNAVAILABLE = "No se puede mostrar este bloque."

    /** Copia redactada; nunca lanza. Un objeto o array a más de MAX_DEPTH niveles → JsonPrimitive(REDACTED) (S2). */
    fun redact(element: JsonElement): JsonElement

    /** redact + JSON con sangría (Json { prettyPrint = true; exceptionsWithDebugInfo = false }); si pasa de
     *  MAX_CHARS, se corta y termina en "\n… (recortado)". */
    fun toRedactedText(element: JsonElement): String
}
```

**Palabras de una clave.** Se parte la clave por camelCase, `_`, `-`, `.` y el paso entre letra y dígito, y se pasa a
minúsculas con `Locale.ROOT`:

| Clave | Palabras |
|---|---|
| `startLat` | `start`, `lat` |
| `latitudeE6` | `latitude`, `e6` |
| `vehicleId` | `vehicle`, `id` |
| `tmuNum` | `tmu`, `num` |
| `Total` | `total` |

`clave` es la clave entera en minúsculas, sin `_`, `-` ni `.`.

**Reglas**, por este orden y sobre cada par clave-valor de cada objeto, a cualquier profundidad y también dentro de los
arrays:

0. **Profundidad** (S2): un objeto o array a más de `MAX_DEPTH` niveles → `REDACTED`. La recursión no pasa de ahí, así
   que no hay `StackOverflowError`. Sin `catch (Throwable)`.
1. **Subárbol de ubicación o dirección** (S1.1). Si `clave` contiene `location`, `geocoord`, `coord`, `gps`, `position`
   o `address`, o empieza por `addr`, el valor **entero** (objeto, array o primitivo) pasa a `REDACTED`. Lo mismo si
   alguna palabra está en {`street`, `city`, `zip`, `postal`, `poi`, `destination`, `place`}.

   Coste aceptado: también se ocultan la hora de `Location.TimeStamp` y cualquier clave como `SeatPosition`. La hora y
   la posición se ven en «Ubicación».
2. **Coordenadas sueltas** (S1.1): alguna palabra está en {`lat`, `lon`, `lng`, `long`, `latitude`, `longitude`,
   `alt`, `altitude`} → `REDACTED`, sea cual sea el valor. `e6` cuenta como sufijo. Como se compara por palabra, no
   caen `Total`, `Alert` ni `Altered`.
3. **VIN**: palabra `vin` → `Redactor.vin(texto)` si es texto, y `REDACTED` si no.
4. **Secretos**: alguna palabra está en {`token`, `password`, `pin`, `secret`}, o `clave` contiene `token` →
   `Redactor.secret(...)` si es primitivo, y `REDACTED` si no.
5. **Identificadores** (S1.2), si se cumple una de estas tres condiciones:
   - la última palabra es `id` o `uid`;
   - alguna palabra está en {`uuid`, `imei`, `iccid`, `msisdn`, `imsi`, `phone`, `mobile`, `serial`, `tmu`};
   - `clave` es `serialno`, `tmunum` o `msgid`.

   Resultado: `Redactor.id(contenido)` si es un primitivo, y `REDACTED` si es un objeto o un array (S1.4). No se
   recorre por dentro.
6. **Nombres y contacto** (S1.2): `clave` en {`ownername`, `firstname`, `lastname`, `username`, `fullname`, `nickname`,
   `name`}, o alguna palabra está en {`email`, `mail`} → `REDACTED` (con `@`, `Redactor.email`).
7. **Recorrido** (S1.4): un objeto o array sin regla aplicada se recorre: sus claves con las reglas 0-7 y sus elementos
   con la regla 8.
8. **Por forma, sin anclas** (S1.3). En cualquier texto no cubierto antes, se **busca** cada forma y se sustituye solo
   el trozo encontrado:
   - VIN: `\b(?=[A-HJ-NPR-Z0-9]*[A-HJ-NPR-Z])(?=[A-HJ-NPR-Z0-9]*\d)[A-HJ-NPR-Z0-9]{17}\b` → `Redactor.vin`. Exige al
     menos una letra y un dígito: no caen fechas como `20200101130000`;
   - UUID: `\b[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}\b` → `Redactor.id`;
   - email: `[^@\s"]+@[^@\s"]+\.[^@\s"]+` → `Redactor.email`;
   - JWT: `\beyJ[A-Za-z0-9_-]+(\.[A-Za-z0-9_-]+){0,2}` → `Redactor.secret`;
   - matrícula española: `\b\d{4}[ -]?[BCDFGHJKLMNPRSTVWXYZ]{3}\b` → `REDACTED`;
   - par de coordenadas: `-?\d{1,3}\.\d{4,}\s*[,;]\s*-?\d{1,3}\.\d{4,}` → `REDACTED`.

   Los números (`JsonPrimitive` no texto) solo se redactan por clave (reglas 1-6).

Las claves se conservan. Solo se usan `as?` y `*OrNull`, como en `core/api`. Sin `!!`.

`toRedactedText` (S2): con la profundidad acotada, la codificación no puede desbordar la pila. Si aun así no se puede
codificar, devuelve `UNAVAILABLE`. Esa vía solo existe si se puede capturar sin `catch (Throwable)` ni
`catch (Exception)` en código `suspend`; si no, basta con el límite de profundidad. Nunca guarda ni muestra la
excepción.

### `ui/AppGateway.kt` (modificado: ocho métodos nuevos)

```kotlin
suspend fun cachedStatus(vehicle: Vehicle): ReadResult<VehicleStatus>
suspend fun forceRefresh(vehicle: Vehicle): ReadResult<VehicleStatus>
suspend fun parkLocation(vehicle: Vehicle): ReadResult<ParkLocation>
suspend fun monthTrips(vehicle: Vehicle, month: YearMonth): ReadResult<MonthTrips>
suspend fun dayTrips(vehicle: Vehicle, day: LocalDate): ReadResult<DayTrips>
suspend fun drivingHistory(vehicle: Vehicle, period: DrivingPeriod): ReadResult<DrivingHistory>
/** Lectura local del contador (sin petición); null si no se puede leer. */
suspend fun budgetStatus(): BudgetStatus?
/** true si limit ∈ 50..150 y se guardó. */
suspend fun setDailyLimit(limit: Int): Boolean
```

### `AppContainer.kt` (modificado)

- `private val budget = RequestBudget(limitsStore, clock)` y `private val reader = VehicleReader(...)`. Se quitan los
  KDoc «para #9» y el resto del cableado no cambia; `WiringRulesTest.budgetIsWired` sigue buscando `budget` en los
  argumentos.
- Los ocho `override` delegan uno a uno: `reader.cachedStatus(vehicle)`, …, `budget.status()` y
  `budget.setDailyLimit(limit)`.

### `ui/AppViewModel.kt` (modificado)

```kotlin
enum class HomeSection { OVERVIEW, STATUS, LOCATION, TRIPS, STATS, RAW, SETTINGS }

class Screen(val route: AppRoute, val owner: RouteStoreOwner, val secureWindow: Boolean,
             val section: HomeSection = HomeSection.OVERVIEW)
// toString añade section=…

enum class AppNotice { PASSWORD_FORGOTTEN, PASSWORD_FORGET_FAILED, LOGOUT_FAILED, SELECTION_NOT_SAVED,
                       SELECTION_NOT_FORGOTTEN }

fun openSection(section: HomeSection)   // solo con la ruta Home; mismo owner; recalcula secureWindow
```

- `go(route)`: al cambiar de ruta, la sección vuelve a `OVERVIEW`.
- `back()`: con `Home` y una sección distinta de `OVERVIEW`, pasa a `OVERVIEW` y devuelve `true`. El resto, como hoy.
- `changeVehicle()`: si `gateway.forgetSelectedVehicle()` da `false` → `_notice = SELECTION_NOT_FORGOTTEN`, y se
  navega igual a `SelectVehicle`.
- `isSecure(route, section)` = `route is Login || route is ImportProfile || (route is Home && section in
  SECURE_SECTIONS)`, con `SECURE_SECTIONS = setOf(RAW, LOCATION, TRIPS, STATS)` (QT9-1 = (a), decidido por Tomás).

### `ui/home/VehicleDataViewModel.kt` (nuevo, sin `android.*`)

```kotlin
enum class DataAction { RETRY, LOGIN, IMPORT_PROFILE, LOGOUT, NONE }
enum class StatusSource { SERVER_CACHE, FORCED }

sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    class Loaded<T>(val value: T, val fetchedAtMillis: Long) : Load<T>   // toString "Loaded(<redactado>)"
    data object NoData : Load<Nothing>                                     // ApiError.Server con kind NO_DATA o UNSUPPORTED
    data class Failed(val message: String, val action: DataAction) : Load<Nothing>
}

class StatusView(val status: VehicleStatus, val source: StatusSource)   // toString sin datos

sealed interface ForceState {
    data object Idle : ForceState
    data class Confirming(val preview: ForcePreview) : ForceState
    data object Running : ForceState
    data class Failed(val message: String) : ForceState
}

data class RawEntry(val title: String, val fetchedAtMillis: Long, val text: String)  // text ya redactado; toString sin text

class VehicleDataViewModel(
    private val gateway: AppGateway,
    val vehicle: Vehicle,                                   // ficha mínima de AppRoute.Home
    private val clock: () -> Long = System::currentTimeMillis,
    private val calendarZone: ZoneId = ZoneId.of("Europe/Madrid"),
) : ViewModel() {
    val status: StateFlow<Load<StatusView>>
    val location: StateFlow<Load<ParkLocation>>
    val month: StateFlow<YearMonth>
    val monthTrips: StateFlow<Load<MonthTrips>>
    val selectedDay: StateFlow<LocalDate?>
    val dayTrips: StateFlow<Load<DayTrips>>
    val historyPeriod: StateFlow<DrivingPeriod>
    val history: StateFlow<Load<DrivingHistory>>
    val budget: StateFlow<BudgetStatus?>          // null = sin leer o ilegible (ver budgetReadable)
    val budgetReadable: StateFlow<Boolean>
    val force: StateFlow<ForceState>
    val raw: StateFlow<List<RawEntry>>
    val notice: StateFlow<String?>                // p. ej. «No se ha podido guardar el tope»

    fun onSectionOpened(section: HomeSection)     // STATUS/LOCATION/TRIPS/STATS: carga si Idle; RAW: rehace raw; OVERVIEW/SETTINGS: relee budget
    fun refreshStatus(); fun refreshLocation(); fun refreshMonth(); fun refreshHistory()
    fun showMonth(month: YearMonth)               // ≤ mes en curso; reutiliza lo leído en la visita
    fun openDay(day: LocalDate)                   // reutiliza lo leído en la visita
    fun showHistory(period: DrivingPeriod)        // reutiliza lo leído en la visita
    fun requestForceRefresh()                     // solo con status Loaded: calcula ForcePreview → Confirming
    fun confirmForceRefresh()                     // solo desde Confirming con preview.denial == null; pasa a Running ANTES de lanzar la corrutina (S6)
    fun dismissForce()
    fun setDailyLimit(limit: Int)
    fun dismissNotice()
}
```

**Comportamiento:**

1. Crear la instancia **no** llama a `gateway`.
2. Cada `load` pone `Loading`, hace **una** llamada al `gateway` y, al terminar, relee `budgetStatus()`.
3. Mientras una carga está en `Loading`, otra llamada a la misma carga no hace nada.
4. Un `ReadError.Cancelled` devuelve el estado anterior, no `Failed`.
5. Las cachés de mes, día y periodo son mapas `private` del ViewModel. Mueren con él.
6. `rebuildRaw()` llama a `RawJsonRedactor.toRedactedText` sobre el `raw` de cada valor `Loaded`. Es el **único**
   sitio de `ui/` donde aparece `.raw`.
7. `confirmForceRefresh()` comprueba `force.value is Confirming` y pone `ForceState.Running` **de forma síncrona,
   antes** de `viewModelScope.launch` (S6.1). Un segundo toque ve `Running` y no hace nada.
8. `actionFor(error)` es la tabla de `VehiclesViewModel.kt:87-101`, más `ForceDenied`, `Unsupported` e
   `InvalidVehicle` → `NONE`. La duplicación se acepta para no tocar el código de #8, ya probado en Q-T1.
   `ReadError.Api(ApiError.Server)` con `kind` `NO_DATA` o `UNSUPPORTED` → `Load.NoData`.

### Formateadores puros (`ui/home/`, nuevos, sin `android.*`)

```kotlin
data class InfoRow(val label: String, val value: String, val warning: Boolean = false) {
    override fun toString(): String = "InfoRow(label=$label, value=<redactado>)"          // S7
}
data class InfoBlock(val title: String, val rows: List<InfoRow>)   // toString: title y número de filas (S7)

object StatusFormat {   // StatusFormat.kt
    /** Bloques en este orden: «Combustible, autonomía y odómetro», «Cierres», «Luces», «Neumáticos»,
     *  «Batería de 12 V», «Clima», «Avisos». null → «sin lectura». */
    fun blocks(status: VehicleStatus): List<InfoBlock>
    fun dataTime(updatedAt: Instant?, nowMillis: Long, zone: ZoneId): String   // «19/12/2026 10:32 (hace 2 h)» | «Hora del dato desconocida»
    fun age(fromMillis: Long, nowMillis: Long): String                          // «hace 5 min», «hace 3 h», «hace 2 días»; futuro → «ahora»
    fun source(source: StatusSource): String
}

object TripsFormat {    // TripsFormat.kt
    fun dayOf(value: String?, month: YearMonth): LocalDate?   // "yyyyMMdd" o "d"/"dd" dentro de month; otra cosa → null
    fun summary(summary: TripSummary?): List<InfoRow>         // unidades «(unidad sin verificar)»
    fun trip(trip: Trip): InfoBlock                           // hora "HHmmss" → "HH:mm"; si no, tal cual
    fun history(history: DrivingHistory): List<InfoBlock>
}

object BudgetFormat {   // BudgetFormat.kt
    fun line(status: BudgetStatus?, nowMillis: Long, zone: ZoneId): String
}

data class ForcePreview(                               // ForcePreview.kt
    val supported: Boolean,
    val batteryPercent: Int?,
    val batteryUpdatedAt: Instant?,
    val forcedToday: Int?,
    val nextAllowedAtMillis: Long?,
    val remaining: Int?,
    val denial: ForceDenial?,                          // null = se puede intentar
    val unsupported: Boolean,
) {
    // toString: solo denial y unsupported; sin porcentaje ni horas (S7)
    companion object {
        /** Mismo orden que VehicleReader: no CCS2 → unsupported; Battery12VPolicy.evaluate(BatterySnapshot.of(status), now);
         *  sin BudgetStatus → STORAGE; bloqueo o remaining < 2 → BUDGET; forcedToday ≥ 2 → DAILY_LIMIT;
         *  nextAllowedAt > now → TOO_SOON. */
        fun of(vehicle: Vehicle, status: VehicleStatus, budget: BudgetStatus?, nowMillis: Long): ForcePreview
    }
}

object GeoUri {         // GeoUri.kt
    /** "geo:%.6f,%.6f?q=%.6f,%.6f" con Locale.ROOT; null si falta un valor, si no es finito o si está fuera de
     *  [-90,90] / [-180,180]. Sin etiqueta. */
    fun of(latitude: Double?, longitude: Double?): String?
}
```

### `ui/home/MapsLauncher.kt` (nuevo, Android; la única excepción a `noBrowser`)

```kotlin
/** true si se abrió una app de mapas. Única llamada a startActivity( de src/main. La URI la construye aquí GeoUri (S5.1). */
fun openInMaps(activity: Activity, latitude: Double?, longitude: Double?): Boolean
// val uri = GeoUri.of(latitude, longitude) ?: return false
// val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))        // sin setPackage, setComponent, addFlags ni FLAG_GRANT
// try { activity.startActivity(intent); true } catch (e: ActivityNotFoundException) { false }   // sin usar e
```

### Pantallas (`ui/home/`, Compose; no se prueban en JVM)

- `VehicleHomeScreen.kt` (modificado), sección `OVERVIEW`:
  - nombre del coche y `BudgetFormat.line`;
  - botones «Estado», «Ubicación», «Viajes», «Estadísticas», «Datos en crudo» y «Ajustes»;
  - las acciones de cuenta de #8: cambiar de vehículo, actualizar el perfil, olvidar la contraseña y cerrar sesión.
  - Fuera `home_no_data`.
  - Recibe `section` y llama a la pantalla de cada sección.
- `StatusScreen.kt`: hora, fuente, «Leído por la app», bloques, «Actualizar» y «Forzar lectura» (solo con el estado
  `Loaded`). Si el coche no es CCS2, en lugar del botón un texto: «Este coche no admite la lectura forzada».
- `ForceRefreshDialog.kt`: el texto de la decisión 3. «Forzar» solo se activa si `denial == null`; si no, se muestra
  el `ReadError.ForceDenied(denial, …).userMessage` correspondiente. Con `Running`: «Despertando el coche… unos
  30 segundos».
- `LocationScreen.kt`: latitud y longitud con 6 decimales, la hora, «Abrir en mapas» y el aviso «Se envía la posición
  a la app de mapas que elijas (y esa app puede enviarla a su servicio)» (S5.3). Si `GeoUri.of` da `null`: «Sin
  posición» y sin botón.
- `TripsScreen.kt`: mes con «‹» y «›» (sin pasar del mes en curso), resumen, lista de días y, al tocar uno, sus viajes.
  `NoData` → «Kia no devuelve viajes para este coche o este periodo».
- `StatsScreen.kt`: «Últimos 30 días» y «Desde siempre», con sus bloques. `NoData` como en viajes.
- `RawJsonScreen.kt`: un bloque por `RawEntry` (título y hora) y las líneas en una `LazyColumn`, con
  `softWrap = false` y desplazamiento horizontal. Encabezado: «Datos sensibles redactados (VIN, posición,
  identificadores)». Sin `SelectionContainer`.
- `SettingsScreen.kt`:
  - «Usadas hoy: u de L», bloqueo, forzadas hoy (x de 2);
  - un `Slider` de 50 a 150 con `steps = 9`, que guarda al soltar (`onValueChangeFinished`);
  - la explicación del tope: «La app deja de llamar a Kia al llegar al tope; Kia no publica su límite».
- **Todas** las secciones de datos muestran su error con `StatusText(isError = true)` y la acción de `DataAction`, con
  los callbacks que ya tiene `KiaConnectRoot`: `onNeedsLogin(NEEDS_PASSWORD)`, `openProfileImport` y `logout`.

### `ui/KiaConnectRoot.kt` (modificado)

- En la rama `is AppRoute.Home` se crea
  `viewModel(viewModelStoreOwner = screen.owner, factory = viewModelFactory { initializer { VehicleDataViewModel(gateway, route.vehicle) } })`.
- `LaunchedEffect(screen.section) { vm.onSectionOpened(screen.section) }`.
- `BackHandler`, activo también con `Home` y una sección distinta de `OVERVIEW`, llama a `app.back()`.
- `noticeText` gana `SELECTION_NOT_FORGOTTEN`.

### `res/values/strings.xml` (modificado)

- Claves nuevas con prefijo `home_`, `status_`, `force_`, `location_`, `trips_`, `stats_`, `raw_` y `settings_`, más
  `notice_selection_not_forgotten`.
- Sin `http(s)://` ni `www.`.
- Se borra `home_no_data`.
- **M3**, `unreadable_body`:

  > No se pueden leer los datos de la cuenta guardados en este móvil. Pasa si el móvil está bloqueado o acaba de
  > reiniciarse, y también si esos datos se han dañado. Desbloquea el móvil y pulsa «Reintentar». Si sigue pasando,
  > «Cerrar sesión» los borra y empiezas de cero: tendrás que importar el perfil de firma e iniciar sesión otra vez.

### Reglas sobre fuentes (tests modificados)

- `UiRulesTest.noBrowser` (S5.2):
  - `startActivit` (prefijo: cubre `startActivity(`, `startActivities` y `startActivityForResult`), `ACTION_VIEW`,
    `Intent.ACTION_`, `Intent(` y `Uri.parse(` se admiten **solo** en
    `io/github/techtsantana/kiaconnect/ui/home/MapsLauncher.kt`, con una lista blanca explícita de pares (fichero,
    patrón);
  - además se prohíben en todo `src/main/java`, sin excepción, `"android.intent.action`, `PendingIntent`,
    `sendBroadcast` y `startService`;
  - el resto de patrones sigue prohibido en todas partes;
  - el manifiesto sigue sin `<queries>` y `res/` sigue sin URLs.
  - Comprobado en `main` @ `964764e`: hoy ningún fichero contiene `Intent(`, `Uri.parse(`, `startActivit`,
    `PendingIntent`, `sendBroadcast` ni `startService`.
- `UiRulesTest.mapsLauncherOnlyGeo` (nuevo). `MapsLauncher.kt`:
  - contiene `GeoUri.of(` y exactamente una vez `startActivity(`;
  - no contiene `http`, `https`, `www.`, `ACTION_SEND`, `createChooser`, `putExtra`, `resolveActivity`, `setPackage`,
    `setComponent`, `addFlags`, `setFlags` ni `FLAG_GRANT`;
  - `catch (e: ActivityNotFoundException)` sin `e.message`, `e.toString`, `printStackTrace` ni `throw e`;
  - **solo** `ui/home/LocationScreen.kt` llama a `openInMaps(`;
  - la firma de `openInMaps` no recibe un `String` (la URI no viene de fuera, S5.1).
- `UiRulesTest.rawOnlyThroughRedactor` (nuevo, S3):
  - en `ui/`, el identificador `raw` como palabra (`\braw\b`, que también cubre `run { raw }`, `with(x) { raw }` y
    `::raw`) solo aparece en `ui/home/VehicleDataViewModel.kt`, y cada línea que lo nombra contiene
    `RawJsonRedactor.`;
  - en `ui/`, `RawEntry(` solo se construye en ese fichero;
  - `Json {` solo aparece en `core/`.
- `UiRulesTest.noSavedSecrets` (S4): los directorios sin `rememberSaveable` pasan a ser `login`, `profile` y `home`.
  Comprobado: hoy no hay ningún `rememberSaveable` en `src/main/java`.
- `UiRulesTest.viewModelsArePure`: el filtro incluye además `StatusFormat.kt`, `TripsFormat.kt`, `BudgetFormat.kt`,
  `ForcePreview.kt` y `GeoUri.kt`, y el mínimo pasa de 5 a 11 ficheros.
- `WiringRulesTest.coreIsNotExposed` (nuevo, S8):
  - en `AppContainer.kt`, toda declaración `(val|var) (budget|reader)\b` lleva `private` delante, en la misma línea;
  - no hay ningún `fun budget` ni `fun reader`, ni un `get()` que los devuelva.

  Usar `listOf(a, b) + listOf(c, d)` si hacen falta tres o más nombres (`kia-fingerprint-triplet`).

### Formato de error

Sin cambios. Los errores llegan como `ReadError.userMessage`, ya en español y sin datos de la respuesta. Las pantallas
no añaden códigos, cuerpos ni ids.

---

## Ficheros

Lista cerrada. Fuera de ella, el implementer para y avisa.

**Nuevos (`app/src/main/java/io/github/techtsantana/kiaconnect/`):**
- `core/RawJsonRedactor.kt`
- `ui/home/VehicleDataViewModel.kt`
- `ui/home/StatusFormat.kt`
- `ui/home/TripsFormat.kt`
- `ui/home/BudgetFormat.kt`
- `ui/home/ForcePreview.kt`
- `ui/home/GeoUri.kt`
- `ui/home/MapsLauncher.kt`
- `ui/home/StatusScreen.kt`
- `ui/home/ForceRefreshDialog.kt`
- `ui/home/LocationScreen.kt`
- `ui/home/TripsScreen.kt`
- `ui/home/StatsScreen.kt`
- `ui/home/RawJsonScreen.kt`
- `ui/home/SettingsScreen.kt`

**Modificados (`app/src/main/`):**
- `java/.../AppContainer.kt`
- `java/.../ui/AppGateway.kt`
- `java/.../ui/AppViewModel.kt`
- `java/.../ui/KiaConnectRoot.kt`
- `java/.../ui/home/VehicleHomeScreen.kt`
- `res/values/strings.xml`

**Tests nuevos (`app/src/test/java/io/github/techtsantana/kiaconnect/`):**
- `core/RawJsonRedactorTest.kt`
- `ui/home/VehicleDataViewModelTest.kt`
- `ui/home/StatusFormatTest.kt`
- `ui/home/TripsFormatTest.kt`
- `ui/home/BudgetFormatTest.kt`
- `ui/home/ForcePreviewTest.kt`
- `ui/home/GeoUriTest.kt`

**Tests modificados:**
- `ui/FakeAppGateway.kt`
- `ui/AppViewModelTest.kt`
- `core/UiRulesTest.kt`
- `core/WiringRulesTest.kt`

**Documentación (documenter):**
- `AGENTS.md`
- `README.md`
- `docs/adr/0002-region-y-secretos-de-kia.md`
- `docs/adr/0003-almacen-de-secretos.md`
- `docs/adr/0005-presupuesto-de-peticiones.md`
- `docs/adr/0006-ui-viewmodel-y-vehiculo-elegido.md` (enmienda)
- `docs/adr/0007-pantallas-de-datos.md` (nuevo)
- `docs/superpowers/plans/2026-12-19-9-pantallas-datos.md` (copia de este plan, con la sección «Desviaciones» al final)

**No se tocan:**
- `core/read/*`, `core/budget/*`, `core/api/*`, `data/*` y `SecureWindowEffect.kt`;
- `AndroidManifest.xml`: sin permisos, `<queries>` ni componentes nuevos;
- `.github/workflows/*`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `.gitleaks.toml` y las fixtures.

Tampoco entra ninguna fixture nueva: los tests usan las existentes por `Fixtures.read`.

---

## Pasos

Un commit por paso; un run de CI cuando el paso lo diga. Los commits intermedios deben compilar (lección de la
desviación 3 de #8).

1. **`core/RawJsonRedactor.kt` + `RawJsonRedactorTest`.**
   - Patrón: `core/Redactor.kt:9-44` para el enmascarado, y `core/read/SelectedVehicleCodec.kt:42-60` para los
     accesores `as?` y `*OrNull` y `Json { exceptionsWithDebugInfo = false }`.
   - Los valores de los tests son sintéticos:
     - VIN de clave `TESTVIN0000001234`;
     - VIN por forma `TEST0000000001234` (17 caracteres, sin I, O ni Q, sin WMI de Kia);
     - UUID solo `00000000-0000-0000-0000-0000000000NN` (`kia-uuid-literal`);
     - coordenadas distintas de 0 **solo como literales del test**, nunca en `fixtures/`;
     - claves y textos del S1: `long`, `startLat`, `latitudeE6`, `Location.Foo`, `address`, `tmuNum`, `imei`,
       `serialNo`, `ownerName`, un VIN dentro de una frase y `"1.234567,-2.345678"` como texto (S1).
   - Valida CA1-CA3b.
2. **`AppGateway` + `AppContainer` + `FakeAppGateway` + `WiringRulesTest.coreIsNotExposed`.**
   - Patrón: `AppContainer.kt:57-85` (delegación) y `FakeAppGateway.kt:40-46,101-104` (resultado programable, puerta
     `CompletableDeferred` y `calls`).
   - `FakeAppGateway` gana `statusResult`, `forceResult`, `locationResult`, `monthResult`, `dayResult`,
     `historyResult`, `budget: BudgetStatus?`, `setLimitResult` y una puerta `statusGate`. Cada llamada se anota en
     `calls` con el nombre del método.
   - Valida CA4. **Run de CI.**
3. **Formateadores puros** (`StatusFormat`, `TripsFormat`, `BudgetFormat`, `ForcePreview` y `GeoUri`) y sus tests.
   - No hay un formateador previo: el patrón más cercano es `ReadError.userMessage` (`core/read/ReadResult.kt:16-103`)
     para los literales, y `Ccs2StatusMapperTest`/`TripStatsMapperTest` para leer fixtures con `Fixtures.read`.
   - El reviewer debe mirar las unidades y los `null`.
   - Valida CA5-CA9.
4. **`VehicleDataViewModel` + `VehicleDataViewModelTest`.**
   - Patrón: `ui/vehicles/VehiclesViewModel.kt:39-101` y `VehiclesViewModelTest.kt:29-108`, con `MainDispatcherRule`.
   - Valida CA10-CA19. **Run de CI.**
5. **`AppViewModel`**: `HomeSection`, `Screen.section`, `openSection`, `back` e `isSecure(route, section)`, más M1
   (`SELECTION_NOT_FORGOTTEN`) y sus tests en `AppViewModelTest`.
   - Patrón: `AppViewModel.kt:64-105,171-183` y `AppViewModelTest.kt:146-196` (`secureWindowOnlyOnLoginAndImport`,
     que se renombra a `secureWindowByRouteAndSection`, y `changeVehicleForgetsSelection`).
   - Valida CA20-CA23.
6. **Pantallas Compose**: `VehicleHomeScreen` (modificado), `StatusScreen`, `ForceRefreshDialog`, `LocationScreen`,
   `TripsScreen`, `StatsScreen`, `RawJsonScreen` y `SettingsScreen`, más `strings.xml` (con M3) y `KiaConnectRoot`.
   - Patrón: `ui/vehicles/VehicleSelectionScreen.kt` (fases y acciones) y los ayudantes `ScreenColumn`,
     `ScreenTitle`, `StatusText`, `BusyIndicator` y `LogoutConfirmDialog` (`ui/UnreadableScreen.kt:66-117`).
   - Botones con `heightIn(min = 48.dp)` y títulos con `heading()`, como en #8.
   - Sin tests JVM (ADR-0006); los vigilan lint y las reglas del paso 7.
7. **`MapsLauncher.kt` y las reglas** `noBrowser` (lista blanca), `mapsLauncherOnlyGeo`, `rawOnlyThroughRedactor` y
   `viewModelsArePure` (ampliada).
   - Patrón: `UiRulesTest.kt:94-126` y `:57-68`.
   - **Sin precedente** para una excepción con nombre a `noBrowser`: el reviewer y el security-auditor la revisan
     línea a línea.
   - Además, `noSavedSecrets` con `home` (S4) y `WiringRulesTest.coreIsNotExposed` endurecida (S8, ya en el paso 2).
   - Valida CA24-CA26 y CA25b. **Run de CI**, con la suite entera, lint y el paso «Componentes del manifiesto», que no debe
     cambiar.
8. **Documenter** (después del implementer y antes de la revisión): los ficheros de «Documentación», con lo
   siguiente.
   - `AGENTS.md`:
     - «Interfaz (`ui/`)» con las secciones, `FLAG_SECURE` por sección, la excepción `geo:` y las reglas nuevas;
     - «Estructura» con `core/RawJsonRedactor`;
     - «Todavía no existe» sin lo que entra en #9;
     - cerrar los «Pendiente para #9»;
     - la prueba Q-T9.
   - README: estado y «Primera prueba con la cuenta real» con Q-T1 hecha y Q-T9 pendiente.
   - ADR-0002, ADR-0003 y ADR-0005: lo confirmado en Q-T1, sin datos personales.
     - Login de la región 1 correcto a la primera con un perfil v1 de una sola identidad CCI.
     - Descifrado con `AndroidKeyStore` en el dispositivo y reapertura sin carga.
     - La cuota y la hora de reinicio siguen sin verificar.
   - ADR-0006: enmienda (`FLAG_SECURE` por sección).
   - ADR-0007: nuevo.

---

## Impacto

- **Capas.**
  - `ui/` solo habla con `AppGateway`: no nombra `VehicleReader` ni `RequestBudget`, solo los tipos de resultado de
    `core/api`, `core/read` (`ReadResult`/`ReadError`) y `core/budget` (`BudgetStatus`, `ForceDenial`,
    `Battery12VPolicy`, `BatterySnapshot`).
  - `core/RawJsonRedactor` es Kotlin puro.
  - El único fichero de `ui/` con `android.*` nuevo es `MapsLauncher.kt`, además de los composables.
  - Se respeta la tabla de capas de `AGENTS.md`.
- **Agentes del repo**: no hay `.claude/agents/`. **Pendiente**: nadie los crea.
- **Otros sistemas.** La API de Kia Connect Europa recibe por primera vez lecturas de datos (estado, ubicación,
  viajes, estadísticas, despertar). Pasa solo tras el merge y solo cuando Tomás lo pida en Q-T9. La app de mapas del
  móvil recibe la posición solo al pulsar «Abrir en mapas».
- **Datos y producción.**
  - Nada nuevo en disco: ni `SecureEntry`, ni claves de `request_limits` (el tope ya se guardaba en `dailyLimit`), ni
    caché.
  - Los datos del coche viven en el `VehicleDataViewModel` de la visita a `Home` (y en el `BatterySnapshot` del lector,
    como hasta ahora).
  - Sin migraciones. El manifiesto, los permisos y la CI no cambian.
- **Privacidad en pantalla.**
  - QT9-1 = (a): ubicación, viajes, estadísticas y vista en crudo no admiten capturas ni salen en la miniatura de
    recientes. «Resumen», «Estado» y «Ajustes» sí las admiten.
- **Coste en peticiones.** Una sesión típica (abrir «Estado», «Ubicación», «Viajes», un día y «Estadísticas») cuesta 5
  peticiones, más 2 por renovación del token si toca, más 2 por cada lectura forzada. Con el tope de 100, sobra.

## Marcha atrás

- **Cómo**: el procedimiento de `AGENTS.md`, «Marcha atrás»: un PR con `git revert <merge-commit>` sobre `main`,
  nunca push directo. Después, un run de `APK release firmado` aprobado por Tomás y reinstalar ese APK encima.
- **Qué dispara la marcha atrás**: cualquiera de estas señales.
  - `APK Android` en rojo en `main`.
  - El APK no abre, o se cierra al entrar en una sección.
  - En Q-T9, **la vista en crudo muestra un VIN completo, coordenadas o ids sin redactar**.
  - En Q-T9, **el contador baja sin que se haya pulsado nada**, o baja más de lo que dice la tabla de Q-T9.
  - La app abre algo que no es una app de mapas.
- **Quién vigila**: Tomás durante Q-T9. Cualquier hallazgo va a #9 sin datos personales.
- **Datos**: no hay migración. `request_limits` mantiene el formato v1. Si se cambió el tope en «Ajustes», la versión
  revertida lo lee igual (`dailyLimit` ya existía). No hace falta copia previa.

## Verificación

En local no hay JDK ni Android SDK: **la verificación es la CI** (`AGENTS.md`, «Verificación»).

- `gh run list -R techtsantana/kia-connect-android --workflow android.yml`, y `gh pr checks <pr>`: los jobs `build`
  (`./gradlew testDebugUnitTest lintDebug assembleDebug`, permisos del APK, componentes del manifiesto y APK release
  de prueba) y `secrets-scan` (gitleaks con las reglas propias y el canario), **en verde** sobre el SHA final.
- La suite entera, no solo los tests nuevos: los 373 tests de #8 tienen que seguir pasando (regresión), y el número
  total tiene que subir.
- Lint con `abortOnError = true`: 0 errores.
- El paso «Componentes del manifiesto del APK debug» da la **misma** lista que en #8 (cuatro componentes).
- En local:
  - `gitleaks git --redact --no-banner .` y `gitleaks dir --redact --no-banner --config .gitleaks.toml .` sin
    hallazgos;
  - `git ls-files -s gradlew` igual a `100755`;
  - grep del diff sin `http`, ni hosts, ni `println`/`Log.`.
- **No verificado hasta Q-T9**: todo lo que depende del dispositivo o de Kia (ver «Prueba real»).

## Criterios de aceptación

Todos con test JVM en CI, salvo los marcados «manual».

- **CA1** — Dado el `raw` de `carstatus_latest_hev.json` con una latitud sintética ≠ 0 en `Location.GeoCoord`, la salida
  de `RawJsonRedactor.toRedactedText` no contiene el número, y `Location` vale `<redactado>` entero (subárbol).
  Dados también `long`, `startLat`, `endLon`, `latitudeE6`, `Location.Foo`, `gpsDetail`, `address` y `city`, con
  valores sintéticos, ninguno sale en claro (S1.1). Test: `core/RawJsonRedactorTest` ›
  `redactsCoordinatesAtAnyDepth` y `redactsLocationSubtrees`.
- **CA2** — Dados `vin`, `vehicleId`, `msgId`, `accessToken`, un UUID suelto, un VIN por forma, un email, un JWT y una
  matrícula, ninguno sale en claro (VIN → `***1234`, ids → `id:` y cuatro caracteres). Lo mismo con:
  - `tmuNum`, `imei`, `iccid`, `msisdn`, `serialNo` y `uuid` (S1.2);
  - `ownerName` y `firstName`;
  - un `vehicleId` cuyo valor es un objeto (S1.4: `<redactado>` entero);
  - un VIN, un email y un UUID **dentro de una frase**, y `"1.234567,-2.345678"` como texto (S1.3): solo se sustituye
    el trozo.

  `Total`, `Alert`, `Fluid`, `Valid`, `Unit`, los números de `Odometer` y una fecha `20200101130000` quedan intactos.
  Test: `RawJsonRedactorTest` › `redactsByKeyAndShape`, `redactsModemIdsAndNames`, `redactsShapesInsideText` y
  `keepsOrdinaryKeys`.
- **CA3** — Un JSON de más de `MAX_CHARS` se recorta y termina en `… (recortado)`, y `redact` no lanza con arrays
  anidados, `null` ni primitivos sueltos. Test: `RawJsonRedactorTest` › `truncatesLargeOutput` y `neverThrows`.
- **CA3b** — Un JSON anidado a 10 000 niveles (construido en el test) da `<redactado>` a partir del nivel `MAX_DEPTH`,
  sin `StackOverflowError`, y `toRedactedText` devuelve texto (S2). Test: `RawJsonRedactorTest` › `boundsDepth`.
- **CA4** — `AppContainer` no expone `budget` ni `reader`. Test: `WiringRulesTest` › `coreIsNotExposed`
  (`budgetIsWired` y `sessionIsNotExposed` siguen verdes).
- **CA5** — Dado `carstatus_latest_sentinels.json`, la presión 255 y la autonomía 4095 salen como «sin lectura» y nunca
  como «255» ni «4095». Dado `…_hev.json`, salen los siete bloques en su orden y las unidades de autonomía, presión y
  temperatura. Test: `ui/home/StatusFormatTest` › `sentinelsShowNoReading` y `blocksInOrderWithUnits`.
- **CA6** — `dataTime` con `updatedAt` hace 2 h da «… (hace 2 h)»; con `null`, «Hora del dato desconocida»; una fecha
  futura da «ahora». Test: `StatusFormatTest` › `dataTimeAndAge`.
- **CA7** — `TripsFormat.dayOf("20200105", 2020-01)` = 2020-01-05; `dayOf("5", …)` = día 5; una forma desconocida da
  `null`, sin lanzar. Los resúmenes llevan «(unidad sin verificar)». Test: `ui/home/TripsFormatTest` ›
  `parsesDayFormats` y `marksUnverifiedUnits`.
- **CA8** — `BudgetFormat.line`: `remaining` 97 de 100 → «Quedan 97 peticiones hoy (de 100)»; con bloqueo → «… hasta
  las HH:mm del dd/MM»; con `null` → «No se puede leer el contador de peticiones». Test: `ui/home/BudgetFormatTest` ›
  `threeCases`.
- **CA9** — `ForcePreview.of` da el primer motivo en el orden del lector:
  - no CCS2 → `unsupported`;
  - sin `percent` → `BATTERY_UNKNOWN`;
  - menos de 70 % o un aviso → `BATTERY_LOW`;
  - `updatedAt` de hace 25 h → `BATTERY_STALE`, con `batteryUpdatedAt` presente para mostrar la antigüedad;
  - `remaining` 1 → `BUDGET`;
  - `forcedToday` 2 → `DAILY_LIMIT`;
  - `nextAllowedAt` futuro → `TOO_SOON`;
  - todo bien → `denial == null`.

  `GeoUri.of(40.4168, -3.7038)` = `geo:40.416800,-3.703800?q=40.416800,-3.703800` con cualquier `Locale.setDefault`.
  Fuera de rango, `NaN` o `null` → `null`. Test: `ui/home/ForcePreviewTest` › `denialOrder`; `ui/home/GeoUriTest` ›
  `formatsWithRootLocale` y `rejectsInvalid`.
- **CA10** — Crear `VehicleDataViewModel` no hace ninguna llamada al `gateway`. `onSectionOpened(OVERVIEW)` solo llama a
  `budgetStatus`, y `onSectionOpened(RAW)` a ninguna. Test: `VehicleDataViewModelTest` › `creationMakesNoRequests`.
- **CA11** — Abrir `STATUS` dos veces (o recrear el composable) hace **una** sola `cachedStatus`; `refreshStatus()`
  hace otra; dos `refreshStatus()` seguidos con la puerta cerrada hacen una. Igual en `LOCATION`, `TRIPS` y `STATS`.
  Test: `VehicleDataViewModelTest` › `sectionLoadsOncePerVisit` y `refreshIsExplicit`.
- **CA12** — `showMonth` de un mes ya leído y `openDay` de un día ya leído no llaman al `gateway`; un mes posterior al
  actual (`Europe/Madrid`) se ignora. Test: `VehicleDataViewModelTest` › `tripsReuseVisitCache`.
- **CA13** — `requestForceRefresh()` sin estado cargado no hace nada (pendiente de #7: el estado se lee antes de
  ofrecerla). Con el estado cargado pasa a `Confirming(preview)`, con `batteryUpdatedAt` igual al `updatedAt` del
  estado. `confirmForceRefresh()` con un `denial` no llama a `forceRefresh`. Test: `VehicleDataViewModelTest` ›
  `forceNeedsCachedStatusFirst` y `forceDialogShowsBatteryAge`.
- **CA14** — `confirmForceRefresh()` con `denial == null` llama una vez a `forceRefresh`. Si sale bien, el estado pasa a
  `StatusSource.FORCED` y se relee `budgetStatus`. Con `ForceDenied` o `RateLimited`, `ForceState.Failed(userMessage)`,
  y el estado anterior se conserva. Test: `VehicleDataViewModelTest` › `forceSuccessMarksSource` y
  `forceFailureKeepsStatus`.
- **CA14b** — Dos `confirmForceRefresh()` seguidos, con la puerta de `forceRefresh` cerrada, dan **una** sola llamada a
  `forceRefresh`, y `force` está en `Running` justo después del primero, sin avanzar el *dispatcher* (S6.1). Test:
  `VehicleDataViewModelTest` › `forceDoubleTapCallsOnce`.
- **CA15** — Los errores se traducen a acciones:
  - `NeedsPassword` → `LOGIN`;
  - `SigningProfileOutdated` → `IMPORT_PROFILE`;
  - `StorageUnavailable` → `LOGOUT`;
  - `BudgetExhausted`, `RateLimited` y `AccountBlocked` → `NONE`, y `retry` no llama a nada;
  - `Network` → `RETRY`;
  - `Api(Server(kind = NO_DATA))` → `Load.NoData`;
  - `Cancelled` → el estado anterior.

  Test: `VehicleDataViewModelTest` › `errorsMapToActions`, `noDataIsNotAnError` y `cancelledRestores`.
- **CA16** — Tras cada lectura (con éxito o con error), `budgetStatus` se relee una vez. Test:
  `VehicleDataViewModelTest` › `budgetRefreshedAfterEachRead`.
- **CA17** — `raw` solo tiene entradas de lo cargado en la visita. Con el estado sintético (VIN `TESTVIN0000001234` y
  latitud ≠ 0 en el `raw`), ningún `RawEntry.text` contiene `TESTVIN0000001234` ni la latitud, y `RawEntry.toString()`
  no lleva `text`. Test: `VehicleDataViewModelTest` › `rawIsRedactedAndOnlyLoaded`.
- **CA18** — `setDailyLimit(120)` llama a `gateway.setDailyLimit(120)` y relee el presupuesto; si devuelve `false`, se
  publica la `notice`. Test: `VehicleDataViewModelTest` › `setDailyLimitCallsGateway`.
- **CA19** — Ni `toString` de `Load.Loaded`, `StatusView`, `RawEntry`, `ForceState`, `ForcePreview`, `InfoRow` e
  `InfoBlock` (S7), ni ningún estado publicado, tienen coordenadas, VIN, el `vehicleId` completo, el porcentaje de
  12 V ni cifras de viajes. Test: `VehicleDataViewModelTest` › `toStringsHideData` y `StatusFormatTest` ›
  `infoRowHidesValue`.
- **CA20** — `openSection(STATUS)` desde `Home` conserva `screen.owner.generation` y el mismo `VehicleDataViewModel`
  del store. Desde otra ruta no hace nada. Al salir de `Home` y volver, la sección es `OVERVIEW` con un dueño nuevo.
  Test: `AppViewModelTest` › `sectionsKeepRouteOwner` y `leavingHomeResetsSection`.
- **CA21** — `secureWindow`:
  - `true` en `Login`, `ImportProfile` y `Home` con las secciones de `SECURE_SECTIONS`;
  - `false` en `Home` con `OVERVIEW`, `STATUS` y `SETTINGS`, y en `SelectVehicle`, `Loading` y `Unreadable`.

  Test: `AppViewModelTest` › `secureWindowByRouteAndSection`.
- **CA22** — `back()` en `Home` con una sección distinta de `OVERVIEW` vuelve a `OVERVIEW` y da `true`; en `OVERVIEW`
  da `false`. Test: `AppViewModelTest` › `backFromSectionGoesToOverview`.
- **CA23** — Con `forgetSelectedResult = false`, `changeVehicle()` navega a `SelectVehicle` y publica
  `SELECTION_NOT_FORGOTTEN` (M1). Test: `AppViewModelTest` › `changeVehicleWarnsIfNotForgotten`.
- **CA24** — Reglas de intents (S5):
  - ningún fichero salvo `ui/home/MapsLauncher.kt` contiene `startActivit`, `ACTION_VIEW`, `Intent.ACTION_`, `Intent(`
    ni `Uri.parse(`;
  - ninguno contiene `"android.intent.action`, `PendingIntent`, `sendBroadcast` ni `startService`;
  - el resto de `noBrowser` sigue igual;
  - `MapsLauncher.kt` cumple `mapsLauncherOnlyGeo`, incluido que `openInMaps` reciba coordenadas y no una URI.

  Test: `UiRulesTest` › `noBrowser` y `mapsLauncherOnlyGeo`.
- **CA25** — En `ui/`, el identificador `raw` (`\braw\b`) solo aparece en `VehicleDataViewModel.kt`, en líneas con
  `RawJsonRedactor.`, y `RawEntry(` solo se construye allí (S3). Los formateadores nuevos no importan `android.*`.
  Test: `UiRulesTest` › `rawOnlyThroughRedactor` y `viewModelsArePure`.
- **CA25b** — Ningún fichero de `ui/login`, `ui/profile` ni `ui/home` contiene `rememberSaveable` (S4). En
  `AppContainer.kt`, toda declaración de `budget` y `reader` es `private`, y no hay ningún `fun budget` ni
  `fun reader` (S8). Test: `UiRulesTest` › `noSavedSecrets` y `WiringRulesTest` › `coreIsNotExposed`.
- **CA26** — CI verde sobre el SHA final:
  - la suite completa, 373 tests de #8 o más;
  - lint con 0 errores;
  - componentes del manifiesto iguales a #8 y solo el permiso `INTERNET`;
  - `secrets-scan` verde.

  Comprobación: la URL del run (`gh pr checks <pr>`).
- **CA27 (manual, Q-T9)** — En el móvil, con el APK release de `main`, se cumple la tabla de Q-T9:
  - el coste de peticiones es el previsto;
  - la vista en crudo no muestra ni el VIN ni la posición;
  - «Abrir en mapas» abre la app de mapas;
  - las capturas fallan en las secciones protegidas (QT9-1 = (a)).

  No admite test automático: no hay emulador ni tests instrumentados en CI (ADR-0006), y depende de Kia.
- **CA28 (manual)** — `Unreadable` muestra el texto nuevo (M3), y los textos y botones de las secciones se leen con
  TalkBack y con la letra al 200 %. Mismo motivo que CA27.

---

## Prueba real de #9 (Q-T9): procedimiento para Tomás

**Objetivo.** Primera lectura de datos contra Kia, con el mínimo de peticiones y una pantalla cada vez:

- confirmar el formato real del estado, la ubicación, los viajes y las estadísticas (H1-H3 de #7);
- confirmar que el contador baja lo previsto;
- confirmar que la vista en crudo está redactada;
- y, **al final y solo si las guardas lo permiten**, una única lectura forzada.

**Coste previsto**: 5 peticiones sin la forzada (7 con ella), más 2 si toca renovar el token. Si la sesión ha caducado,
hay que repetir el login: unas 15, como en Q-T1.

**Antes (sin tocar la cuenta):**

1. El PR de #9 está mergeado, y hay un run de `APK release firmado` sobre `main` aprobado solo por Tomás. Se comprueban
   el SHA-256 y la huella del certificado frente al resumen del run (README, «APK release», pasos 1-2). Si no
   coinciden, no se instala.
2. Se instala **encima** del release de Q-T1, **sin desinstalar**: desinstalar borra la sesión y pone el contador a
   cero (ADR-0005). Si Android no deja instalar encima (H9-1, mismo `versionCode = 1`), **parar**: ni desinstalar ni
   borrar datos. Anotarlo en #9; el orquestador decide.
3. En el móvil: fecha y hora automáticas, bloqueo de pantalla, depuración USB desactivada, buena conexión. Nadie graba
   la pantalla ni captura `logcat`.
4. Mejor con el coche aparcado al aire libre y con cobertura, y que nadie lo vaya a usar en la próxima media hora.
5. En una nota aparte (no en la issue), apuntar a mano la hora de cada paso y el número de «Quedan N peticiones hoy».
6. **Antes de los pasos con capturas (11, 12 y 17)**, pausar la copia en la nube de las fotos (S9.2).
   - Si una captura **sí** sale en una sección protegida, borrarla de la galería **y de la papelera**, y no compartirla.
   - En #9 se anota solo «captura permitida en la sección X».

**Coste por lectura (S9.1).** Lo normal es **1** petición por pantalla. Puede subir, sin que sea un fallo:

| Caso | Peticiones |
|---|---|
| Hay que renovar el token antes | 3 (2 + 1) |
| Kia responde 401 con el token aún válido en el móvil | 4 (1 + 2 + 1) |
| Kia pide registrar de nuevo el dispositivo (4002) | 2 más (1 + 1) |
| **Peor caso de una lectura**, sin login | **8** |
| «Forzar lectura» | 2 normalmente, **hasta 12** en el peor caso (renovación y reenvío tras AUTH en el despertar y en la relectura, y un 4002) |
| Si sale la pantalla de login | Unas 15 más |

**Señal de «Marcha atrás»**: en un paso, N baja más que ese máximo, o baja sin haber pulsado nada.

**La prueba (en este orden, un paso cada vez; esperar a que cada pantalla termine):**

| Paso | Acción | Peticiones | Qué comprobar |
|---|---|---|---|
| 7 | Abrir la app | 0 | Sale «Resumen» del coche, **sin indicador de carga**, con «Quedan N peticiones hoy». Apuntar N |
| 8 | Cerrar la app desde recientes y abrirla | 0 | N no cambia (arrancar no pide nada) |
| 9 | «Estado» | 1 (máx. 8) | Siete bloques; «Dato del coche: … (hace …)»; «Fuente: caché del servidor de Kia». Comparar odómetro y combustible con el cuadro del coche o la app oficial. Apuntar qué bloques salen «sin lectura». **Comparar «Dato del coche» con la hora real: si sale en el futuro, anotarlo y no hacer el paso 18** (S6.2/S9.3). Volver a «Resumen»: N bajó 1 (o lo explicado en «Coste por lectura») |
| 10 | Volver a «Estado» | 0 | Mismos datos, sin carga y sin bajar N |
| 11 | «Datos en crudo» | 0 | Solo un bloque («Estado»). Buscar con la vista: **ningún VIN completo, ninguna latitud ni longitud** (salen `<redactado>`), ids como `id:` y cuatro caracteres. Intentar una captura: debe fallar (QT9-1 = a; ver el punto 6 de «Antes») |
| 12 | «Ubicación» | 1 (máx. 8) | Coordenadas y hora de aparcamiento. «Abrir en mapas» abre la app de mapas en el sitio del coche, sin pedir nada más. Volver a la app. Intentar una captura: debe fallar |
| 13 | «Viajes» | 1 (máx. 8) | El mes en curso: resumen y días. Si sale «Kia no devuelve viajes…», apuntarlo (H3) y **no** cambiar de mes |
| 14 | Tocar **un** día con viajes | 1 (máx. 8) | Lista de viajes con hora. Apuntar si las cifras parecen minutos y km (H2), sin copiarlas |
| 15 | «Estadísticas» (30 días) | 1 (máx. 8) | Bloques o «Kia no devuelve…» (H3). **No** pulsar «Desde siempre» |
| 16 | «Ajustes» | 0 | «Usadas hoy» cuadra con los pasos anteriores; tope 100. No cambiarlo |
| 17 | «Datos en crudo» otra vez | 0 | Ahora hay bloques de estado, ubicación, viajes y estadísticas, todos redactados; los de ubicación, con `coord`/`Location` como `<redactado>` entero |
| 18 | **Solo si** en «Estado» la 12 V es ≥ 70 %, sin avisos, de menos de 24 h y con una hora que no está en el futuro: «Estado» › «Forzar lectura» | 2 (máx. 12) | El diálogo muestra el porcentaje, «dato de hace …», forzadas hoy (0 de 2) y lo que queda. Pulsar «Forzar» **una vez** y esperar unos 30 s sin salir. «Fuente: lectura forzada» y una hora del dato más reciente. Si el diálogo no deja forzar, apuntar el motivo y **no** insistir |
| 19 | Cerrar la app y abrirla | 0 | «Resumen» sin carga; N igual que tras el paso 18 |

Total sin el paso 18: **5** peticiones (9, 12, 13, 14 y 15), y 7 con él, más lo de la tabla «Coste por lectura» si
hubo renovación o 4002. Si N baja más que el máximo de un paso, o baja sin pulsar nada, **parar** y anotarlo: es una
señal de «Marcha atrás».

**Si sale la pantalla de login (sesión caducada, sin «Recordar contraseña»).** Es un dato útil (H6 de #6): anotar la
fecha y los días desde Q-T1. Hacer login una vez, como en Q-T1 (paso 7 de su procedimiento, «Recordar» desmarcado), y
seguir. Coste: unas 15 peticiones más.

**Si algo falla.** Regla general: **anotar el mensaje exacto y parar esa pantalla**. No reintentar salvo donde se
indica. **Nunca borrar los datos de la app ni reinstalar para «resetear».**

| Mensaje (resumen) | Qué hacer |
|---|---|
| «Kia ha rechazado la petición por exceso de uso…» o «Kia ha bloqueado el acceso…» | **Parar toda la prueba** hasta mañana. Anotar el paso y la hora en #9. No reinstalar |
| «Kia ha pedido parar…» / «Se ha alcanzado el límite diario…» | Parar hasta mañana |
| «Kia devolvió un error (código X).» | Parar esa pantalla y anotar X y el paso. Seguir con la siguiente **solo** si X no es de límite |
| «Respuesta de Kia ilegible (MOTIVO).» / «Respuesta HTTP inesperada (n).» | Anotar MOTIVO o n y el paso. Es el síntoma de un formato distinto del sintético (H1-H3). Seguir con la siguiente pantalla; el orquestador abre la issue de seguimiento |
| «Kia no devuelve viajes / estadísticas…» | No es un error: anotarlo (H3) y seguir |
| «No se ha podido conectar…» / «El servidor de Kia no responde…» | Comprobar la red; **un** «Reintentar» pasados unos minutos |
| «La sesión ha caducado» / pantalla de login | Ver arriba |
| «La firma de la app oficial ha cambiado…» | Parar. Hace falta un perfil nuevo (como en Q-T1) |
| «No se ha podido conectar…» en «Forzar lectura» | **No** repetir la forzada: lo reservado no se devuelve (ADR-0005). Leer «Estado» normal más tarde |
| «No se encuentra ninguna app de mapas» | Anotarlo; no es un fallo de Kia |
| La app se cierra sola | Anotar el paso. No reinstalar. Señal de «Marcha atrás» |
| La vista en crudo muestra un VIN completo o coordenadas | **Parar**, no hacer capturas y anotar en #9 solo «dato sin redactar en el bloque X». Señal de «Marcha atrás» |

**Qué anotar en #9** (sin usuario, VIN, ids, coordenadas, cifras de viajes ni capturas con datos):

- hasta qué paso llegó y el coste de cada paso (los N, no los datos);
- qué bloques salieron «sin lectura»;
- si viajes y estadísticas respondieron (H1-H3);
- si la forzada se hizo, cuánto tardó, y si el diálogo mostró la antigüedad;
- si las capturas fallaron donde debían;
- si hubo renovación o login, y cuántos días después de Q-T1.

Después Tomás cierra #9 (QT9-3) y el documenter de #10 pasa lo confirmado a ADR-0005 y a `AGENTS.md`.

---

## Fuera de alcance

- Copiar la vista en crudo al portapapeles, y con ello `EXTRA_IS_SENSITIVE`: issue nueva si se quiere.
- Mostrar la entrada en crudo de la lista de vehículos, porque exigiría volver a listar o guardar el `raw`: issue nueva
  si se quiere.
- Caché en disco de los datos del coche, y conservarlos al salir de `Home`.
- Lectura forzada de coches sin CCS2 y `GET …/location` (fuera de #7).
- Un mapa embebido o geocodificación.
- Gráficos de viajes o de consumo.
- Tests de UI de Compose o instrumentados (ADR-0006). Si la UI de #9 lo justifica, lo valora el orquestador.
- Pantalla «Licencias», README de usuario, v0.1.0 y `versionCode` real → **#10**.
- Mover las acciones de cuenta de «Resumen» a «Ajustes».
- Unificar el mapeo de errores de `VehiclesViewModel` y `VehicleDataViewModel`: issue nueva de deuda si el reviewer lo
  pide.

## Preguntas abiertas

### Decisiones de Tomás (cerradas en la revisión 2)

- **QT9-1 — Cerrada: (a).** `FLAG_SECURE` en la vista en crudo, la ubicación, los viajes y las estadísticas
  (`SECURE_SECTIONS = setOf(RAW, LOCATION, TRIPS, STATS)`). «Resumen», «Estado» y «Ajustes» admiten capturas. **Amplía
  QT8-2** («solo login e importación»): el documenter lo anota en la enmienda a ADR-0006 y en ADR-0007.
  - **Opinión del auditor:** de acuerdo con (a).
    - La ubicación es lo más sensible.
    - Viajes y estadísticas son hábitos de conducción (S11 de #7).
    - Que «Estado» admita capturas es aceptable: no lleva la posición.
    - Desaconsejaba (b). (c) era aceptable, pero las estadísticas son igual de personales que los viajes.
    - No verificado hasta Q-T9: el flag al cambiar de sección dentro de la misma Activity, que no haya un fotograma sin
      flag, y la miniatura de recientes.
- **QT9-2 — Cerrada: sin conmutador.** La vista en crudo va siempre redactada. Se aparta del §C.5 y de la fila T7 del
  plan de la v1, por decisión de Tomás.
  - **Opinión del auditor:** de acuerdo, **con la condición de resolver S1**: la decisión se apoya en que el redactor
    cubra bien. S1 queda resuelto en esta revisión (Contrato de `RawJsonRedactor`, CA1-CA3b).
  - Las condiciones extra que el auditor pedía si hubiera conmutador ya no aplican: estado fuera de
    `rememberSaveable`/`SavedStateHandle`, apagarlo en `ON_STOP` y ningún texto en claro en `RawEntry`. Aun así, S4
    deja `ui/home` sin `rememberSaveable`.
- **QT9-3 — Cerrada: `Refs #9`.** El PR lleva `Refs #9` (no `Closes`), y Tomás cierra #9 a mano tras Q-T9, como en
  QT8-5.
  - **Opinión del auditor:** de acuerdo. Q-T9 es la única comprobación real del redactor y de `FLAG_SECURE`, y con la
    issue abierta la señal de «Marcha atrás» tiene dónde anotarse.

### Hipótesis y asunciones (no bloquean; las confirma la CI o Q-T9)

- **H9-1 (no verificado)** — Android instala el release de #9 encima del de Q-T1 con el mismo `versionCode = 1` (solo
  rechaza versiones menores, `INSTALL_FAILED_VERSION_DOWNGRADE`). El auditor está de acuerdo y añade que, si la firma no
  coincidiera, Android tampoco instalaría encima: es otra comprobación de que el APK es el de Tomás. Si no, Q-T9 se para en el paso 2 (no se desinstala) y el orquestador valora adelantar el
  `versionCode` de #10.
- **H9-2 (no verificado)** — La app de mapas de Tomás acepta `geo:lat,lon?q=lat,lon`. Si no, sale «No se encuentra
  ninguna app de mapas» y se anota.
- **H9-3 (heredadas H1-H3 de #7)** — El formato de `tripDayInMonth` (`yyyyMMdd`, aunque `dayOf` también acepta el día
  suelto), las unidades de los viajes, y que `tripinfo`/`drvhistory` respondan en ICE/HEV. Si no, `NoData` o
  «Respuesta de Kia ilegible», sin romper nada.
- **H9-4 (leído, no ejecutado)** — `Json { prettyPrint = true }.encodeToString(JsonElement.serializer(), …)` funciona
  sin el plugin de compilador (el serializador de `JsonElement` viene en la librería).
- **H9-5 (asunción)** — `MAX_CHARS` = 200 000 basta para el `state.Vehicle` real. Si se recorta, se anota en Q-T9.
- **H9-6 (asunción)** — Mostrar las horas en la zona del móvil y calcular el «mes en curso» en `Europe/Madrid` no
  confunde en España (las dos coinciden).
- **Legal/ToS** — Sigue pendiente de una persona (heredado de #1).

---

## Respuesta a 🛡plan

Informe: `security-feat-9-pantallas-datos-plan.md` del scratchpad de la sesión. Veredicto: **CHANGES_REQUESTED** (S1
IMPORTANTE, S2-S9 MENORES). Se incorporan todos y ninguno se rechaza. Tampoco cambia la lista de ficheros: todo cae en
ficheros que ya estaban.

| Hallazgo | Cómo queda resuelto | Dónde |
|---|---|---|
| **S1** [IMP] Huecos del `RawJsonRedactor` (`long`, claves compuestas, coordenadas en texto, ids del módem, formas ancladas, ids no primitivos) | Se parte la clave en palabras y se aplican varias capas: (1) subárbol entero de ubicación y dirección; (2) coordenadas por palabra, con `long` y `e6`; (5) ids del módem y la línea (`tmu`, `imei`, `iccid`, `msisdn`, `imsi`, `phone`, `serial`, `uuid`); (6) nombres; (8) formas buscadas **sin anclas**, sustituyendo solo el trozo (el VIN exige una letra y un dígito), más los pares de coordenadas en texto. Un id con objeto o array → `<redactado>` entero; el resto de objetos se recorre | Decisión 6; Contrato `RawJsonRedactor`; paso 1; CA1 y CA2 |
| **S2** Profundidad sin límite | `MAX_DEPTH = 64` → `<redactado>`; sin `catch (Throwable)`; `UNAVAILABLE` solo si se puede capturar sin romper la regla de `catch` | Contrato (regla 0 y `toRedactedText`); CA3b |
| **S3** `rawOnlyThroughRedactor` se salta con funciones de ámbito | La regla busca la palabra `\braw\b` (cubre `run { raw }`, `with`, `::raw`), y `RawEntry(` solo en `VehicleDataViewModel.kt` | Reglas sobre fuentes; CA25 |
| **S4** `noSavedSecrets` no cubre `ui/home` | Se suma `home` a los directorios sin `rememberSaveable` (hoy no hay ninguno en `src/main`) | Reglas; paso 7; CA25b |
| **S5** Cerrar más la excepción `geo:` | `openInMaps(activity, latitude, longitude)` construye la URI con `GeoUri.of` dentro. `startActivit` (prefijo), `Intent(` y `Uri.parse(` solo en `MapsLauncher.kt`. En todo `src/main/java` se prohíben `"android.intent.action`, `PendingIntent`, `sendBroadcast` y `startService`, y en el launcher `setPackage`, `setComponent`, `addFlags`, `setFlags` y `FLAG_GRANT`. El aviso dice que la app de mapas puede enviar la posición a su servicio. `createChooser` sigue prohibido | Decisión 7; Contrato `MapsLauncher`, `LocationScreen` y reglas; CA24 |
| **S6** Doble toque en «Forzar» y hora futura | `confirmForceRefresh()` pasa a `Running` de forma síncrona antes de lanzar. Q-T9: con «Dato del coche» en el futuro no se fuerza (preexistente de #7, no bloquea) | Contrato `VehicleDataViewModel` (comportamiento 7); CA14b; Q-T9, pasos 9 y 18 |
| **S7** CA19 sin `InfoRow`, `InfoBlock` ni `ForcePreview` | Sus `toString` no imprimen valores, porcentaje ni horas; entran en CA19 | Contrato «Formateadores»; CA19 |
| **S8** `coreIsNotExposed` se salta con `internal`/`public`/`fun` | Toda declaración `val`/`var` de `budget` o `reader` lleva `private`; ningún `fun budget`/`fun reader` ni `get()` | Reglas; CA25b |
| **S9** Q-T9: coste por paso, capturas y hora futura | Tabla «Coste por lectura»: 1 normal, 3 con renovación, 4 con 401, peor caso 8 por lectura y 12 en la forzada, unas 15 con login. Antes de las capturas, pausar la copia de fotos en la nube; si una sale, borrarla de la galería y la papelera y anotar solo la sección. Con la hora en el futuro, no forzar | Q-T9 («Antes», punto 6; «Coste por lectura»; pasos 9, 11, 12 y 18) |

**Preguntas**: QT9-1, QT9-2 y QT9-3 cerradas por Tomás, con la opinión del auditor en «Decisiones de Tomás».


---

## Desviaciones

Lo que el código hace distinto de este plan (fuente: informe del implementer y diff `964764e...feat/9-pantallas-datos`).
Lo anterior se conserva como se aprobó.

1. **El flujo `raw` del contrato se llama `rawEntries`** (campo privado `_rawEntries`). La regla `rawOnlyThroughRedactor`
   (CA25) exige que `\braw\b` aparezca en `ui/` solo en líneas que llamen a `RawJsonRedactor.`; un flujo `val raw` la
   incumplía. Se renombró en vez de relajar la regla; `RawJsonScreen` usa `vm.rawEntries`. Por lo mismo, los comentarios
   antiguos de `AppViewModel.kt` que decían «raw» ahora dicen «el JSON de la lista».
2. **Los pasos 4 y 5 van en un solo commit (`f166856`), y también el 6 y el 7 (`7e1df43`)**: cada pareja depende de la otra
   para compilar. El commit del paso 3 lleva un esqueleto de `VehicleDataViewModel.kt` (solo `DataAction` y `StatusSource`).
3. **`Locale.forLanguageTag("es-ES")`** en lugar de `Locale("es", "ES")`: es lo mismo y evita el aviso de API obsoleta.
4. **`FakeAppGateway` tiene más campos que los del plan**: las puertas `statusGate` y `forceGate` (cancelaciones y doble
   toque) y las listas de argumentos `months`, `days`, `periods` y `limits`.
5. **Un falso positivo de gitleaks llegó al remoto y se reescribió.** `kia-fingerprint-triplet` saltó con nombres de
   métodos en `VehicleDataViewModelTest.kt` (commit `f89f6f8`), que se empujó porque el push iba encadenado detrás de un
   `tail`. Se partió la lista como `listOf(a, b) + listOf(c, d)`, se corrigió el commit (ahora `f166856`) y se hizo
   `--force-with-lease` solo sobre la rama de trabajo. No era un secreto; el run `50528349104` se canceló. GitHub conserva
   `f89f6f8` accesible por SHA: su único contenido distinto son esos nombres de métodos.
6. **`RawJsonRedactor.toRedactedText` tiene `catch (e: RuntimeException)`** (código no `suspend`, la excepción no se
   guarda ni se imprime; devuelve un texto fijo). Se suma a `catch (e: ActivityNotFoundException)` de `MapsLauncher`
   como `catch` revisados fuera de la lista de `AGENTS.md` (M4 de la pasada `impl` de seguridad).
7. **Ningún título de bloque lleva fecha ni hora** (`TripsFormat.history`, viajes del día): la fecha va como primera fila
   «Fecha», cuyo valor `InfoRow.toString` redacta.
8. **`openDay`**: si se pide otra vez el mismo día, solo se repite la petición cuando su error ofrecía reintentar
   (`DataAction.RETRY`); un día con error de cuenta o de límite no vuelve a pedirse
   (`VehicleDataViewModelTest.dayRetryOnlyWhenOffered`).
9. **Cosas de interfaz no previstas**: sin app de mapas, «Abrir en mapas» avisa «No se encuentra ninguna app de mapas»; un
   día cuya fecha no se reconoce sale como texto recortado a 16 caracteres y no se puede tocar; el selector de periodo de
   «Estadísticas» son dos `FilterChip`.
10. **`mapsLauncherOnlyGeo` es más estricta que el plan (P2-3)**: exactamente un `startActivity(`, un `Intent(`, un
    `Intent.ACTION_` (que es `ACTION_VIEW`) y el literal `Intent(Intent.ACTION_VIEW, Uri.parse(`; un solo `catch`
    (`ActivityNotFoundException`) que no usa la excepción; una sola `fun` cuya firma no recibe un `String`; y
    `LocationScreen.kt` como único llamador de `openInMaps(`. Prohíbe `http`, `www.`, `ACTION_SEND`, `createChooser`,
    `putExtra`, `resolveActivity`, `setPackage`, `setComponent`, `addFlags`, `setFlags` y `FLAG_GRANT`.

**Resultado de la CI** sobre `7e1df43` (run `50529017837`): 418 tests (373 + 45 nuevos), 0 fallos, lint sin errores,
permisos y componentes del manifiesto sin cambios, `secrets-scan` verde.

**Hallazgos menores de la pasada `impl` de seguridad, abiertos** (no bloquean; el `reviewer` y Tomás deciden):
M1 `rawOnlyThroughRedactor` se salta con una desestructuración (`val (a, b, …) = place`); M2 `coreIsNotExposed` no ve un
alias público de `budget` o `reader` con otro nombre; M3 residual del redactor (las claves del JSON no se redactan, un par
de coordenadas con espacio o con menos de 4 decimales pasa, `EMAIL_SHAPE` sin límite de longitud, redacción en el hilo
principal).

**No verificado** (sin emulador ni tests de UI de Compose): `FLAG_SECURE` en `LOCATION`, `TRIPS`, `STATS` y `RAW` y la
miniatura de recientes, incluido el cambio de sección dentro de la misma Activity; la vista `geo:` con una app de mapas
real y el aviso cuando no hay ninguna; el `Slider` del tope; el desplazamiento horizontal de la vista en crudo; TalkBack y
letra al 200 %; `LocalActivity` sin valor; la navegación Atrás entre secciones; y toda lectura contra Kia (Q-T9).
