# AGENTS.md — kia-connect-android

Actualizado: 2026-12-23

App Android nativa (Kotlin + Jetpack Compose) de **solo lectura** para ver datos de un Kia vía la API no oficial de Kia Connect Europa. Repo
público, un único permiso (`INTERNET`). **Versión 0.1.0 (`versionCode` 100): la v1 (#1) está completa en el código. La release v0.1.0 es un
borrador en GitHub, sin publicar** (comprobado el 2026-12-23); su prueba en el móvil, Q-T10, dio «bien». Llevará etiqueta y notas, **sin APK**
([ADR-0011](docs/adr/0011-version-publicacion-y-licencias.md)). Lo de #36, #37 y #38 es posterior a la 0.1.0 y no va en ella.

La UI solo habla con `AppGateway`; tras elegir coche, `Home` ofrece diez secciones con una barra inferior de cuatro pestañas. Lo confirmado en un móvil
real y lo que falta está en «Pruebas reales»; lo que solo se apoya en MockWebServer, vectores sintéticos o tests JVM sigue sin probar contra Kia.
Para quien usa la app, el [`README.md`](README.md); para compilarla, [`docs/desarrollo.md`](docs/desarrollo.md). Stack y build:
[`docs/adr/0001-stack-y-build.md`](docs/adr/0001-stack-y-build.md).

## Estructura y capas

Módulo único `:app`, paquete `io.github.techtsantana.kiaconnect` (`app/src/main/java/...`).

| Paquete | Qué es | Regla |
|---|---|---|
| `core/` | Kotlin puro (`Redactor`) | Sin `android.*`: debe poder testearse en JVM |
| `core/api/` | Parseo de respuestas de Kia (#3, #7): `KiaResponseParser` (`parseVehicles`, `parseCarStatus`, ubicación, viajes de mes y día, estadísticas de conducción y sobre del despertar), modelos `Vehicle`, `VehicleStatus` y `TripModels.kt` (`ParkLocation`, `MonthTrips`, `DayTrips`, `DrivingHistory`…), `StatusCodes.kt` (#20: `SeatClimate`, `FuelEconomyUnit`), `UnusedFields` y `VehicleDetails` (#36), `ApiResult`/`ApiError`, y los internos `Ccs2StatusMapper`, `StatusPath` y `FieldVocabulary` (#36), `TripStatsMapper` y `JsonPaths` | Kotlin puro, sin red. Ver «Parseo de la API» y «Estado completo (#36)» |
| `core/secure/` | Almacén cifrado (#4): `SecureStore`/`SecureEntry` (conjunto cerrado de entradas), `AesGcmCipher` + `DecryptResult`, `KeyProvider`, `AccountSecrets` (política de la cuenta) | Kotlin puro (`javax.crypto` sí, `android.*` no). Ver «Almacén de secretos» |
| `data/secure/` | `DataStoreSecureStore` (sin `android.*`, se prueba en JVM), `AndroidKeystoreKeyProvider` y `SecureStoreFactory` | `android.*` solo en el proveedor y la fábrica |
| `core/auth/` | Login y sesión (#6): `SessionManager` (`login`, `accessGrant`, `onAccessRejected`, `logout`, `importSigningProfile`, `forgetPassword`, `state`, `profileStatus`, `selectedVehicle`, `saveSelectedVehicle`, `forgetSelectedVehicle` y, desde #38, los del historial), `AuthApi`, `SigningProfile`/`SigningProfileParser`, `CciFingerprint`, `CcapiStamp`, `PasswordCipher`, `CciResponseParser`, `SignInRedirect`, `TokenSet`/`TokenSetCodec`, `AuthResult`/`AuthError`, `LoginThrottle`, `RequestGate` | Kotlin puro (`javax.crypto` sí, `android.*` no). Único import de OkHttp: `HttpUrl` en `SignInRedirect`. Ver «Autenticación y red» |
| `core/budget/` | Presupuesto (#7): `RequestBudget` (implementa `RequestGate`; `tryAcquire`, `reportRateLimited`, `isBlocked`, `status`, `setDailyLimit`), `ForceRefreshGuard` (cupo de lecturas forzadas, `Battery12VPolicy`, `PrepaidPermit`), `LimitsRules`, `LimitsState`/`LimitsStore`, `BudgetCalendar` | Kotlin puro, sin `android.*` ni OkHttp. Ver «Presupuesto y lectura» |
| `core/read/` | `VehicleReader` (`vehicles`, `cachedStatus`, `parkLocation`, `monthTrips`, `dayTrips`, `drivingHistory`, `forceRefresh`, `cancelAllAndForget`), `ReadApi`/`CallOutcome`, `ReadResult`/`ReadError` | Kotlin puro; solo usa tipos de `core/api`, `core/auth` y `core/budget` |
| `core/readings/` | Historial de lecturas (#38): `ReadingHistory.kt` (tipos y `ReadingRules`), `ReadingHistoryCodec` y `ReadingRecorder` | Kotlin puro; usa `core/api`, `core/auth` y `core/read`, y ninguno de ellos depende de él. Ver «Historial de lecturas (#38)» |
| `data/budget/` | `DataStoreLimitsStore` (sin `android.*`, se prueba en JVM) y `LimitsStoreFactory` | `android.*` solo en la fábrica, que solo llama `AppContainer` |
| `data/net/` | `KiaAuthApi` (implementa `AuthApi`), `KiaReadApi` (implementa `ReadApi`), `KiaEuEndpoints`, `KiaHttpClientFactory`, `InMemoryCookieJar`, `CallAwait` | OkHttp, sin `android.*`; se prueba en JVM con MockWebServer |
| `core/read/SelectedVehicleCodec.kt` | Ficha mínima del vehículo elegido (#8), con año y fecha de alta desde #36 (formato v2): `encode`, `decode`, `minimal`; sin VIN ni `raw` | Kotlin puro |
| `core/RawJsonRedactor.kt` | Redactor del JSON en crudo (#9): `redact(JsonElement)` y `toRedactedText`; subárboles de ubicación, claves por palabra y valores por forma | Kotlin puro. Ver «Interfaz (`ui/`)» |
| `AppContainer.kt` / `KiaConnectApp.kt` | Instancia única de `SecureStore` y de `RequestBudget` por proceso y cableado; implementa `AppGateway`; `session`, `budget`, `reader` y `recorder` son `private` | `SecureStoreFactory.create` solo se llama aquí (`SingleSecureStoreTest`) |
| `ui/` | Compose y ViewModel (#8). `AppGateway` (frontera), `AppViewModel` (`AppRoute`, `Screen`), `RouteScopes`, `KiaConnectRoot`, `SecureWindowEffect`, `UnreadableScreen`; subpaquetes `login/`, `profile/` (`BoundedTextReader`, `ProfileSources`), `vehicles/`, `home/` y `theme/` (`Theme.kt`, desde #21 `AppColors.kt` y desde #27 `AppLayout.kt` y `Surfaces.kt`); `AppViewModel` gana `HomeTab`; `home/LevelBands.kt` (#29, puro): umbrales y textos de los escalones; `home/LicensesScreen.kt` y `home/LicenseCatalog.kt` (#10); `home/UnusedFieldsScreen.kt`, `home/UnusedFieldsFormat.kt` y `home/VehicleDetailsFormat.kt` (#36); `home/TripsSummaryFormat.kt`, `home/ConsumptionFormat.kt` y `home/SummaryCards.kt` (#37); `home/HistoryScreen.kt`, `home/HistoryCards.kt` y `home/HistoryFormat.kt` (#38). Ver «Interfaz (`ui/`)», «Interfaz nueva (#21)», «Mejoras v3 (#29)», «Licencias y versión (#10)», «Estado completo (#36)», «Viajes y consumo (#37)» e «Historial de lecturas (#38)» | La UI solo conoce `AppGateway`; los `*ViewModel`, `RouteScopes` y `BoundedTextReader` no importan `android.*` |
| `MainActivity.kt` | Punto de entrada: `KiaConnectRoot(container)` | |
| `app/src/main/assets/licenses/` | Textos de licencia de la app y de terceros (#10) | Solo `.txt`, y solo los abre `LicensesScreen.kt` (`UiRulesTest.assetsAreClosed`) |
| `tools/car-model/` | Script `generate_car_glb.py` (Python, solo biblioteca estándar) que genera `app/src/main/res/raw/car_v1.glb`, y su `README.md` (#27, #30) | Fuera de `app/`; la CI lo regenera y compara byte a byte. Ver «Coche 3D nuevo (#30)» |

`data/` tiene `data/secure/`, `data/budget/` y `data/net/`. Tests JVM en `app/src/test/`; fixtures en
`app/src/test/resources/fixtures/`.

### Parseo de la API (`core/api/`)

- Entrada: el cuerpo (`String`) y el código HTTP opcional. Salida: `ApiResult.Success(valor)` o
  `ApiResult.Failure(ApiError)`. Los errores son valores, no excepciones.
- `ApiError` = `Server` (códigos `retCode`/`resCode` saneados, `ServerErrorKind.fromResCode`), `Http` o
  `Malformed(MalformedReason)`. Ninguno lleva cuerpo, cabeceras ni traza; `Server` valida en `init` y
  `copy()` no puede saltarse el saneado (`@ConsistentCopyVisibility`).
- **Regla de accesores** en `core/api/` de producción: solo `as?` y los `*OrNull`; nada de `.jsonObject`,
  `.int`, `.content`, `toInt()` ni `!!`, porque sus mensajes de excepción llevan el valor. Además
  `KiaResponseParser` captura cualquier fallo como `Malformed(UNEXPECTED_SHAPE)` sin guardar la excepción.
- `VehicleStatus` conserva el JSON entero en `raw`; un dato que no se entiende queda en `null`. `ParkLocation.raw` guarda
  solo el objeto de ubicación del que se leen las coordenadas (`gpsDetail` si es un objeto no vacío, si no `resMsg`; S10).
- `VehicleStatus.notReported` (#20, `Set<StatusField>`): los campos opcionales cuya ruta no existe en el estado o vale
  `JsonNull` (`Ccs2StatusMapper.FIELD_PATHS`: autonomías EV/combustión, tres consumos, techo solar, presión de cada rueda,
  fallo de la 12 V, temperatura exterior, los cuatro asientos y, desde #36, los nueve campos nuevos). Un valor presente pero ilegible (255, 4095, texto) **no** entra:
  eso es «sin lectura». `Tires.pressureUnitCode` guarda el entero crudo de la unidad de presión. `toString` imprime los
  nombres de `StatusField` y sigue terminando en `raw=<omitido>`.
- `StatusCodes.kt` (#20) deriva de hyundai_kia_connect_api (`const.py`) y está en `THIRD_PARTY_NOTICES.md`: `SeatClimate.fromCode`
  (0 y 2 apagado, 1 encendido, 3-5 ventilación, 6-8 calefacción) y `FuelEconomyUnit.fromCode` (0..9); fuera de la tabla, `null`.
- Los `toString` de los modelos de viaje y estadísticas no imprimen datos de conducción (S11): `TripSummary`,
  `DayTripCount`, `Trip`, `DrivingPeriodStats` y `DailyDrivingStats` dan `<Clase>(<redactado>)`, y `MonthTrips`,
  `DayTrips` y `DrivingHistory` solo tamaños y `raw=<omitido>` (`TripStatsMapperTest.toStringHidesDrivingData`).
- Códigos de límite: `ServerErrorKind.RATE_LIMIT` (`4292`, `5091`, `BK02`, `BK03`, `E200`, `429-NNN`) y
  `ACCOUNT_BLOCKED` (`BK01`).
- Varios ficheros llevan cabecera de atribución MIT y están en `THIRD_PARTY_NOTICES.md` (derivan de
  hyundai_kia_connect_api). Un fichero nuevo derivado de ahí debe añadirse a esa tabla.
- `FixturePrivacyTest` recorre todos los ficheros bajo `fixtures/` y falla ante VIN (también por prefijo WMI
  de Kia), matrícula, email, JWT, UUID que no sea `00000000-0000-0000-0000-0000000000NN` o coordenadas
  distintas de `0`. Sus mensajes dan fichero, detector y posición, nunca el valor. Los tests de
  `core/api/` no usan `println`. Las fixtures solo pueden ser sintéticas (regla de «Datos sensibles»).
- Los tests localizan las fixtures con la propiedad de sistema `kia.fixturesDir`, fijada en
  `app/build.gradle.kts` (`Fixtures.kt`).

### Almacén de secretos (`core/secure/`, `data/secure/`)

Decisión y consecuencias: [`docs/adr/0003-almacen-de-secretos.md`](docs/adr/0003-almacen-de-secretos.md).

- API: `SecureStore` (`get`, `put`, `remove`, `getOrPut`, `clear`); ningún método lanza, los fallos son `null` o
  `false`. `storedEntries()` (entradas con blob, sin descifrar). `SecureStoreFactory.create(context)` lo monta con DataStore
  (`secure_store`) y la clave de `AndroidKeyStore` (alias `kia_securestore_aes_gcm_v1`); solo lo llama `AppContainer`.
- Formato `[0x01][IV 12 B][ciphertext ‖ tag]`, IV generado por el `Cipher`, AAD = versión + `storageKey`.
  `AEADBadTagException` o formato inválido = `Corrupt` (se borra esa entrada); cualquier otro fallo =
  `KeyUnavailable` (no se borra nada). Cambiar `storageKey`, alias, nombre de fichero o formato deja ilegible lo guardado.
- `SecureEntry` es un conjunto cerrado (`USERNAME`, `PASSWORD`, `SESSION_TOKENS`, `DEVICE_ID`, `SIGNING_PROFILE`,
  `SELECTED_VEHICLE`, `READING_HISTORY`): los tokens CCI y CCS van juntos en `SESSION_TOKENS` (JSON con `v`, `TokenSetCodec`), ver
  [ADR-0002](docs/adr/0002-region-y-secretos-de-kia.md); `SELECTED_VEHICLE` (#8, v2 desde #36) es la ficha mínima del coche elegido, ver
  «Interfaz (`ui/`)». `READING_HISTORY` (#38) lleva cuatro datos del coche por día, solo si se acepta. Nada más del coche entra: ni el resto del estado, ni ubicación, ni viajes.
  Añadir una entrada exige actualizar `entriesAreTheClosedSet`.
- Código `suspend` (`DataStoreSecureStore`, `AccountSecrets`): solo se captura `IOException` y la excepción privada
  de aborto de `getOrPut`; nunca `catch (Exception|Throwable)` ni `runCatching` (tragarían la `CancellationException`).
  `catch (Exception)` solo en `AesGcmCipher` y `AndroidKeystoreKeyProvider`; fuera del código `suspend`, otros dos `catch` revisados (#9): `RuntimeException` en `RawJsonRedactor.toRedactedText` y `ActivityNotFoundException` en `MapsLauncher`. Ningún `catch` guarda ni imprime la excepción.
- `AndroidKeystoreKeyProvider` genera la clave solo si el alias no existe; con alias presente y fallo, propaga y no
  regenera. Ninguna clave de software ni `SoftwareKeyProvider`/`InMemoryPreferencesDataStore` en `src/main` (son de test).
- `AccountSecrets`: la contraseña solo se guarda con «recordar» (`saveLogin(..., rememberPassword)`);
  `logout()` borra entradas y clave; `deviceId()` es un UUID aleatorio, no derivado del hardware.
- Pendientes de #4, resueltos en #6: una sola instancia de `SecureStore` por proceso (`AppContainer`,
  `SingleSecureStoreTest`) y `logout()` que sube una época, cancela y espera lo que haya en marcha y borra bajo el
  `Mutex` de `SessionManager` (`SessionManagerTest`). Resuelto en #8: la pantalla `Unreadable` ofrece
  «Cerrar sesión» cuando `state()` es `Unreadable` o el perfil guardado no se puede leer.

### Autenticación y red (`core/auth/`, `data/net/`)

Decisión: [ADR-0002](docs/adr/0002-region-y-secretos-de-kia.md). Formato del perfil de firma:
[`docs/perfil-de-firma.md`](docs/perfil-de-firma.md). Plan y desviaciones:
`docs/superpowers/plans/2026-12-17-6-login-kia-europa.md`.

- Flujo de la región 1 (registro del dispositivo, *authorize*, clave RSA, *signin*, canje del código a CCI, canje CCI
  a CCS) y renovación con `refreshCci` + canje CCS. Sin rutas *legacy*: un rechazo 9035/9036/9037 es
  `SigningProfileOutdated`. Los errores son valores (`AuthResult.Failure(AuthError)`), con `userMessage` en español
  y sin cuerpo, cabeceras ni excepción.
- Los valores de la app oficial salen del perfil de firma (`SIGNING_PROFILE`); **los hosts van en el código**, solo en
  `KiaEuEndpoints.PRODUCTION`, y no se copian a documentación.
- Red: OkHttp sin interceptores, `retryOnConnectionFailure(false)`, `followRedirects(false)` (las redirecciones de
  *authorize* las sigue `KiaAuthApi`, solo al mismo origen que el IDP), sin caché, `CookieJar.NO_COOKIES` (el login usa
  un jar en memoria por intento). Tiempos: 5 s conexión, 30 s lectura y escritura, 40 s por llamada.
  `network_security_config.xml`: sin texto plano y solo anclas `system`. Sin certificate pinning.
- `RequestGate.tryAcquire()` se consulta antes de **cada** petición, saltos de redirección incluidos; desde #7 lo
  implementa `RequestBudget` (`UNLIMITED` solo existe en `RequestGate.kt`). `LoginThrottle`: 3 `InvalidCredentials`
  seguidos bloquean 15 min, persistido en `request_limits`. HTTP 429 o un código de límite en cualquier paso, y el
  bloqueo del WAF, cierran el presupuesto (`reportRateLimited`); en el registro del dispositivo no hay plan B
  (`AuthError.RateLimited`/`Blocked`).
- Todo valor que viene del servidor y va a una cabecera se valida por forma antes (OkHttp lanza con el valor en el
  mensaje). Las URL se construyen solo con `HttpUrl.Builder`/`resolve`/`toHttpUrlOrNull`; `toHttpUrl()` y
  `Request.Builder.url(String)` no se usan con datos. Los `catch` de código `suspend` siguen la regla de «Almacén».
- `SessionManager`: un `Mutex` y una época; `login`, `accessGrant`, `onAccessRejected`, `onDeviceRejected` (4002: nuevo registro del dispositivo) y `logout` se serializan. `AccessGrant` lleva token, `deviceId` y perfil. Tras
  un refresh fallido hace un solo login con la contraseña recordada; si da `InvalidCredentials` olvida la contraseña
  y devuelve `NeedsPassword`.
- Desde #8: `state()` da `Unreadable` con `SESSION_TOKENS` y sin `DEVICE_ID`; `loadProfile` da `StorageUnavailable` (no
  `SigningProfileMissing`) si `SIGNING_PROFILE` está guardado y no se puede leer (M5); `profileStatus()` es
  `MISSING`/`VALID`/`INVALID`/`UNREADABLE`; `fullLogin` borra `SELECTED_VEHICLE` y, desde #38, el historial si entra otro usuario (S3, comparación
  exacta; el re-login del mismo usuario los conserva); y `KiaAuthApi.send()` convierte un 429 en cualquier paso en
  `AuthError.RateLimited` (antes solo en el registro).
- Siete ficheros nuevos de #6 derivan de hyundai_kia_connect_api (`e1b02afe`) y están en `THIRD_PARTY_NOTICES.md`.

### Presupuesto y lectura (`core/budget/`, `core/read/`, `data/budget/`, `data/net/KiaReadApi.kt`)

Decisión y consecuencias: [ADR-0005](docs/adr/0005-presupuesto-de-peticiones.md). Plan y desviaciones:
`docs/superpowers/plans/2026-12-18-7-lectura-con-presupuesto.md`.

- Una sola instancia de `RequestBudget` (`AppContainer.budget`) es el `RequestGate` de `KiaAuthApi` y de `KiaReadApi`.
  Cuenta antes de enviar; tope 50..150 (100 por defecto, `setDailyLimit`); día de `Europe/Madrid`; sin reintentos
  ocultos (como mucho un ciclo AUTH y un 4002 por operación, ambos contados).
- Código de límite (ver «Parseo de la API»), HTTP 429 o WAF: bloqueo hasta la más tardía entre medianoche de Madrid y
  de UTC. `BK01` da `ReadError.AccountBlocked`; el resto `RateLimited`.
- `VehicleReader`: cada método hace **una** petición (`forceRefresh`, dos), con *single-flight* por operación y
  vehículo (la entrada se quita al terminar; no es caché). `cachedStatus` ya no encadena ubicación ni estadísticas: la UI
  pide cada cosa. En memoria solo guarda un `BatterySnapshot` por vehículo (nivel, avisos y hora), nunca el estado.
- `forceRefresh`: solo CCS2 (si no, `Unsupported`). Exige 12 V conocida ≥ 70 %, sin avisos y de menos de 24 h; 2 al día
  y 1 cada 30 min; reserva `used + 2` con dos `PrepaidPermit`. Un permiso exime de contar, **no de un bloqueo** (S8,
  `RequestGate.isBlocked()`). Lo reservado no se devuelve. Espera de 25 s entre el despertar y `/latest`.
- **Persistencia**: `request_limits` (Preferences DataStore, **sin cifrar**: contadores y marcas de tiempo, formato `v = 1`,
  claves en `DataStoreLimitsStore`), fuera del backup y fuera de `logout()`. Un fichero ilegible = agotado hasta mañana. Desde #27 no es el único fichero sin cifrar: la marca `car3d_pending` (vacía, ver «Rediseño v2 (#27)») es el otro.
  Ahí no va ningún dato del coche.
- Sin trabajo en segundo plano (`WiringRulesTest.noBackgroundWork`). `LimitsStoreFactory.create` solo se llama en
  `AppContainer` (`WiringRulesTest`).
- Tres ficheros nuevos derivan de hyundai_kia_connect_api (`125bf82`): `VehicleReader.kt`, `KiaReadApi.kt` y
  `TripStatsMapper.kt`, en `THIRD_PARTY_NOTICES.md`.
- **Confirmado en Q-T9 (#9)**: ubicación, viajes y estadísticas responden, y el contador (`request_limits`) funciona en un móvil. **No verificado**: la cuota,
  la hora de reinicio, las unidades, que un 401 sobre el despertar no despierte el coche (H7) y la renovación del token.

**Reglas que quedaron de #7, #8 y #9:**
- «Forzar lectura» solo sale con el estado ya leído en la visita (si no, `BATTERY_UNKNOWN`). Las peticiones que quedan y el bloqueo salen en Inicio y Ajustes; el tope, en Ajustes.
- S7 de #7: `AppContainer.session` es `private`; la UI usa `AppGateway.logout()` (`AppContainer.logout()`: lector primero,
  sesión después). Lo vigila `WiringRulesTest.sessionIsNotExposed`.
- Vehículo elegido persistido en `SELECTED_VEHICLE`, cifrado y sin VIN; con coche elegido, arrancar no hace peticiones (sin él, la lista de vehículos se pide al entrar).
- «Cerrar sesión» ante `Unreadable` y ante un perfil guardado ilegible (M5); en un login en marcha solo se ofrece
  «Cerrar sesión», no «Cancelar» (S12).
- Importar el perfil y olvidar la contraseña solo vía `SessionManager`, a través de `AppGateway`.
- `FLAG_SECURE` en login e importación (ampliado en #9, ver «Interfaz (`ui/`)»); ningún `Location` ni redirección se abre en un navegador (`UiRulesTest.noBrowser`).
- `ParkLocation.toString` ya no imprime la hora.

### Interfaz (`ui/`)

Decisión y alternativas: [ADR-0006](docs/adr/0006-ui-viewmodel-y-vehiculo-elegido.md). Plan y desviaciones:
`docs/superpowers/plans/2026-12-19-8-pantallas-login.md`.

- **Rutas** (`AppViewModel`): `Loading`, `Unreadable`, `ImportProfile(FIRST_RUN|INVALID|UPDATE)`,
  `Login(SIGN_IN|NEEDS_PASSWORD)`, `SelectVehicle`, `Home(vehículo mínimo)`. `refresh()` las resuelve solo con
  `sessionState()`, `profileStatus()` y `selectedVehicle()`: **no llama a `vehicles()`**.
- **`RouteScopes`**: un `ViewModelStore` por visita a una ruta, que se vacía al cambiar de ruta y en `logout()`; con la
  misma ruta el dueño se conserva (girar no repite la petición). Todo `viewModel(` de pantalla lleva
  `viewModelStoreOwner = screen.owner`; solo `AppViewModel` va en el store de la Activity.
- **Estado y secretos**: usuario y contraseña viven en `remember { TextFieldState() }`, nunca en `rememberSaveable`,
  `rememberTextFieldState` ni `SavedStateHandle`; los ViewModel los reciben como argumentos y sus estados no los llevan.
  El `toString` de los estados no incluye texto del perfil.
- **`FLAG_SECURE`**: `Screen.secureWindow` es `true` en `Login`, `ImportProfile` y, dentro de `Home`, en las secciones de
  `AppViewModel.SECURE_SECTIONS` (`RAW`, `LOCATION`, `TRIPS` y `STATS`; #9, QT9-1 = (a), amplía QT8-2; y `UNUSED_FIELDS`, #36; y `HISTORY`, #38); lo aplica un único
  `SecureWindowEffect` en `KiaConnectRoot`. El resto (`OVERVIEW`, `STATUS`, `SETTINGS`, la lista de vehículos) admite capturas, también la ficha del coche de Ajustes (#36); desde #21, tras «Leer estado» la miniatura de recientes de Inicio muestra el estado (S5, aceptado, ver «Interfaz nueva (#21)»).
- **Importar el perfil**: «Abrir fichero…» (SAF `OpenDocument`, sin permiso persistente; `BoundedTextReader`: UTF-8
  estricto, `4 × MAX_CHARS` bytes) y «Pegar del portapapeles» (solo se lee en el `onClick`, con `.text`, nunca
  `coerceToText`; más de `MAX_CHARS` da `TOO_LARGE` sin `toString()`). El portapapeles se borra siempre que se ha leído
  texto (`clearPrimaryClip()` en API 28+; en 26-27 se pide al usuario). El historial del teclado no se borra: la vía
  preferente es el fichero. `readUri` captura `IOException` y `RuntimeException` sin guardarlas.
- **Vehículo elegido**: `SelectedVehicleCodec` (JSON v2 desde #36: `vehicleId`, `nickname`, `vehicleName`, `typeCode`, `ccs2` y `details` con `year` y
  `regDate`; la v1, sin `details`, se sigue leyendo), conjunto de claves cerrado, como mucho 1024 caracteres, nombres recortados, sin caracteres de control. `Home` solo guarda `minimal(v)`. Las filas de la lista muestran
  `***` y cuatro caracteres del VIN.
- **Sin enlaces**: el aviso de consentimiento (`ConsentRequired`) no lleva URL; `res/` no contiene `http(s)://` ni
  `www.` fuera de los `xmlns`.
- **Reglas sobre fuentes** (los mensajes dan ruta y patrón, no contenido):
  - `WiringRulesTest.sessionIsNotExposed`: `private val session`; `session.logout(` solo en `AppContainer.kt`; `ui/` no
    nombra `SessionManager`, `AccountSecrets`, `SecureStore` ni `AppContainer`.
  - `UiRulesTest`: `secureWindowIsCentral`, `screenViewModelsUseRouteOwner`, `noSavedSecrets`, `viewModelsArePure`,
    `readUriCatchesProviderFailures` y `noBrowser` (sin `ACTION_VIEW`, `Intent.ACTION_`, `startActivity(`, `WebView`,
    `LocalUriHandler`, `openUri`, `CustomTabs`, `LinkAnnotation`, `parseUri`, `coerceToText` ni
    `takePersistableUriPermission`; sin `<queries>`).
  - Una lista literal de tres o más nombres alfanuméricos seguidos dispara `kia-fingerprint-triplet` de gitleaks:
    `WiringRulesTest` la parte con `listOf(a, b) + listOf(c, d)`.
- **Sin tests de UI de Compose** (ADR-0006, QT8-4): la UI se prueba en JVM por sus ViewModel (`FakeAppGateway`,
  `MainDispatcherRule` con `Dispatchers.setMain`) y las reglas anteriores; lo demás es prueba manual (CA18, CA19, Q-T1).
- **Verificado en dispositivo en Q-T1 (#8):** importar el perfil con «Abrir fichero…», el login, la lista de vehículos, elegir
  coche y reabrir sin indicador de carga. **No verificado en dispositivo**: `FLAG_SECURE` en login e importación y la miniatura de recientes, el
  borrado del portapapeles (API 28+ y aviso en 26-27), el selector SAF en otros móviles, el autocompletado, TalkBack y letra al
  200 %, y `viewModel(viewModelStoreOwner = …)` con un dueño sin factoría por defecto (H8-6).

#### Pantallas de datos (#9)

Decisión y alternativas: [ADR-0007](docs/adr/0007-pantallas-de-datos.md). Plan, desviaciones y procedimiento Q-T9:
`docs/superpowers/plans/2026-12-19-9-pantallas-datos.md`.

- **Secciones** dentro de la ruta `Home` (no son rutas): `HomeSection` = `OVERVIEW`, `STATUS`, `LOCATION`, `TRIPS`, `STATS`,
  `RAW`, `SETTINGS`, `LICENSES` (#10), `UNUSED_FIELDS` (#36) y `HISTORY` (#38), en `Screen.section`. Un `VehicleDataViewModel` por visita a `Home` (dueño de `RouteScopes`): lo leído
  sigue al cambiar de sección y muere al salir de `Home`, salvo lo que guarde el historial (#38). Pantallas en `ui/home/`; formateadores puros (`StatusFormat`,
  `TripsFormat`, `BudgetFormat`, `ForcePreview`, `GeoUri`) con literales en español.
- **Peticiones solo por gesto**: llegar a `Home` no pide nada. La primera apertura de «Estado», «Ubicación», «Viajes» (mes en
  curso) y «Estadísticas» (30 días) hace **una** petición; volver no la repite («Actualizar» sí); un día, otro mes,
  «Desde siempre» o «Comparar con el mes anterior» (#37) se piden al tocarlos. «Datos en crudo», «Ajustes», «Acerca de y licencias», «Campos sin interpretar» y «Evolución» no piden nada a Kia. Un error no se reintenta solo.
- **Lectura forzada**: solo con el estado ya leído y CCS2; `ForceRefreshDialog` muestra coste, cupo y la 12 V con su
  antigüedad. `VehicleReader` decide de verdad. Tras doble toque solo se lanza una (`confirmForceRefresh()`).
- **Vista en crudo**: siempre redactada, **sin interruptor «Mostrar sin redactar»** (QT9-2). El único camino del JSON a la UI
  es `RawJsonRedactor`, en `VehicleDataViewModel.rawEntries`; no es seleccionable y no hay copiar. Residual conocido: las
  claves del JSON no se redactan, y un par de coordenadas con espacio o con menos de 4 decimales pasa.
- **«Abrir en mapas»**: `ui/home/MapsLauncher.kt` es el único fichero que abre algo fuera de la app: una vista
  `geo:<lat>,<lon>?q=<lat>,<lon>` que construye `GeoUri.of` con números (sin etiqueta, extras ni selector forzado, sin
  `<queries>`). Si no hay app de mapas, se avisa. Es la excepción única, revisada, a `noBrowser`.
- **Reglas sobre fuentes nuevas** (`UiRulesTest`, `WiringRulesTest`): `noBrowser` con lista blanca para `MapsLauncher.kt`,
  `mapsLauncherOnlyGeo` (exactamente un `startActivity(`, un `Intent(ACTION_VIEW, Uri.parse(`, un `catch` de
  `ActivityNotFoundException` sin usar la excepción, firma de `openInMaps` sin `String` y `LocationScreen.kt` único
  llamador), `rawOnlyThroughRedactor` (`\braw\b` en `ui/` solo en `VehicleDataViewModel.kt` y en líneas con
  `RawJsonRedactor.`; `RawEntry(` solo allí; `Json {` solo en `core/`), `noSavedSecrets` y `viewModelsArePure` ampliadas a
  `home/`, y `WiringRulesTest.coreIsNotExposed` (`budget` y `reader` solo `private`, sin `fun` ni `get()` que los devuelva).
  Huecos conocidos (menores): `rawOnlyThroughRedactor` se salta con una desestructuración de un modelo con `raw`, y
  `coreIsNotExposed` no ve un alias público con otro nombre.
- **Cerrados de #8 en #9**: aviso `SELECTION_NOT_FORGOTTEN` si «Cambiar de vehículo» no consigue borrar la selección (M1), y el
  texto de `unreadable_body` ya no atribuye todo al bloqueo del móvil (M3).
- **Confirmado en Q-T9**: ubicación, viajes, estadísticas y vista en crudo se leen contra Kia, y las capturas solo salieron de «Estado». **No verificado**:
  `FLAG_SECURE` al cambiar de sección en la misma Activity y la miniatura de recientes; `geo:` con una app de mapas real y el aviso sin ninguna; el
  `Slider` del tope; TalkBack y letra al 200 %; Atrás entre secciones; las unidades, la cuota y la hora de reinicio.
- `home/` recibe el vehículo mínimo de `AppRoute.Home` (sin VIN ni `raw`); ninguna sección necesita el VIN.

#### Cobertura de «Estado» según el coche (#20)

Plan, desviaciones y procedimiento Q-T20: `docs/superpowers/plans/2026-12-20-20-cobertura-estado.md`. Sin ADR (es
presentación, sin peticiones nuevas ni nada en disco).

- **Qué resuelve**: hay coches que no mandan todas las claves del estado, que se pide siempre por `…/ccs2/carstatus/latest` (no hay mapper
  del formato antiguo para el estado en caché). `StatusFormat.blocks(status, engine)` saca de su bloque lo que
  `notReported` dice que no llega y lo pone en un último bloque «No disponible en este coche» (solo si tiene filas), con
  `NOT_SENT` («No lo envía este coche»), `NOT_APPLICABLE` («No aplica a este motor») o `NO_WHEEL_SENSOR`. «sin lectura» queda
  solo para lo que llega sin dato.
- **Reglas de presentación**: autonomía eléctrica y de combustión según `EngineType` (EV: la eléctrica es la total; HEV e ICE:
  ninguna de las dos, `NOT_APPLICABLE`; PHEV y desconocido: según `notReported`). Presiones: sin unidad válida o sin ninguna presión
  recibida, cada rueda muestra solo su aviso y «Presión de cada rueda» va a «No disponible», con `NO_WHEEL_SENSOR` si hay
  `pressureUnitCode` sin unidad válida y con `NOT_SENT` en otro caso (también si solo falta la clave de la unidad). Asientos
  con texto («Apagado», «Calefacción baja»…; un código fuera de tabla sigue como «código N»). Consumos con su unidad
  (`L/100 km`…; unidad desconocida → «(unidad desconocida)»).
- **«En esta visita»**: `VehicleDataViewModel.visitUsed` (en memoria, calculado dentro de `readBudget()`, sin llamadas nuevas)
  es lo gastado desde el primer contador de la visita; con otro día, vuelve a empezar. `BudgetFormat.visitLine` lo pinta en
  «Ajustes» junto a `settings_costs` (qué cuesta cada gesto). No hay desglose por tipo de petición: exigiría cambiar
  `RequestGate`/`RequestBudget`.
- **Sin cambios** en `core/budget`, `core/read`, `core/auth`, `data/`, `UiRulesTest` ni `WiringRulesTest`.
- **No verificado** (Q-T20 salió bien en general pero no anotó esto; ni contra Kia ni en dispositivo): H20-1 qué claves manda de verdad el coche (Q20-1 y
  Q20-2 sin respuesta; la fixture `carstatus_latest_no_ccs2.json` sigue la hipótesis); H20-2 la tabla de asientos en Europa;
  H20-3 que la unidad del consumo coincide con la del cuadro del coche; H20-4 que una unidad de presión fuera de 0..2 es «sin
  sensor en cada rueda»; H20-5 que la base de «En esta visita» se toma antes de la primera lectura.

#### Interfaz nueva (#21)

Decisión y alternativas: [ADR-0008](docs/adr/0008-interfaz-tema-iconos-navegacion-graficas.md) (enmienda a
[ADR-0007](docs/adr/0007-pantallas-de-datos.md)). Plan, desviaciones y procedimiento Q-T21:
`docs/superpowers/plans/2026-12-21-21-interfaz.md`. Diseño propio: nada de la app oficial ni de la marca Kia. Se hizo en dos
PR: el A (`feat/21-interfaz`, `Refs #21`) y el B (`feat/21-graficas`, `Closes #21`).

- **Tema** (`ui/theme/AppColors.kt`, `Theme.kt`): paleta fija oscura o clara según `isSystemInDarkTheme()` (QT21-2), sin colores
  dinámicos ni preferencia guardada; `res/values-night/themes.xml` evita el destello blanco. `StatusLevel` (`OK`, `WARNING`,
  `PROBLEM`, `INFO`, `UNKNOWN`) lleva siempre texto e icono además del color; `AppColorsTest` mide el contraste WCAG.
- **Inicio** (`DashboardScreen.kt`; formateadores puros `DashboardFormat` y `CarDiagram`; Compose en `Cards.kt` y
  `CarDiagramView.kt`): tres cifras (desde #27, dos anillos y el odómetro; desde #29, también la autonomía como cifra), silueta cenital de 15 piezas en `Canvas` (desde #27, la
  alternativa 2D del coche en 3D) y seis tarjetas (cierres, luces, neumáticos, 12 V,
  clima, avisos) que abren «Estado». **Con coche elegido, abrir la app o Inicio no pide nada**; «Leer estado» hace la misma petición que abrir
  «Estado» (QT21-1; dos toques seguidos, una). Sin estado leído, todo en `UNKNOWN`. La 12 V solo marca «Problema» con los avisos
  del coche (QT21-3). Lo que está en `notReported` no cuenta (ni el techo).
- **Barra inferior** (`HomeNavigationBar.kt`, `AppViewModel.HomeTab`): Inicio (`OVERVIEW`, con `STATUS` y `HISTORY` de detalle), Ubicación,
  Viajes (con `STATS` como segmento «Viajes | Estadísticas») y Ajustes (con `RAW` como «Datos en crudo», `UNUSED_FIELDS`, `LICENSES` y la cuenta). Sin
  Navigation Compose ni rutas nuevas. `back()`: `RAW`, `LICENSES` y `UNUSED_FIELDS` → `SETTINGS`; cualquier otra distinta de `OVERVIEW` → `OVERVIEW`.
  #21 no cambió `SECURE_SECTIONS`.
- **Iconos**: 24 vectores (25 hasta #27, que quitó `ic_range`) de Material Symbols (Apache-2.0) en `res/drawable/ic_*.xml`, sin `android:tint` y con comentario de
  origen; licencia y tabla en `THIRD_PARTY_NOTICES.md`. Sin dependencias nuevas.
- **Reglas sobre fuentes nuevas** (`UiRulesTest`, mensajes con ruta y patrón):
  - `iconsAreLocalVectors`: cada `res/drawable/ic_*.xml` (salvo el lanzador) lleva el comentario de origen («Material Symbols»,
    «Apache-2.0»), solo los elementos `vector` y `path` y ningún `android:tint`. No busca URL (lo cubre `noBrowser` sobre todo `res/`).
    **Ajuste**: busca `android:tint` en el marcado sin los comentarios, porque el comentario de origen dice «sin android:tint».
  - `overviewShowsOnlyStatus`: los seis ficheros de Inicio (`DashboardScreen.kt`, `Cards.kt`, `CarDiagramView.kt`,
    `DashboardFormat.kt`, `CarDiagram.kt`, `HomeNavigationBar.kt`) no nombran ubicación, viajes, historial, crudo ni `.raw`.
  - `noAnimatedSectionTransitions`: sin `Crossfade`, `AnimatedContent`, `AnimatedVisibility` ni `animateContentSize` en todo
    `ui/`: la marca de ventana segura se quitaría antes de que dejara de verse el contenido protegido. No cubre `HorizontalPager`,
    `NavHost`, `updateTransition` ni `SharedTransitionLayout` (menor).
  - `viewModelsArePure` incluye `AppColors.kt`, `DashboardFormat.kt`, `CarDiagram.kt` y `ChartFormat.kt`. Ningún `FLAG_SECURE` en comentarios
    fuera de `SecureWindowEffect.kt`: los KDoc dicen «ventana segura».
- **`toString` sin valores** (S6): `Headline(label=…, level=…)`, `DashboardCard(kind=…, level=…)`, `PartState(level=…)` e
  `InfoBlock(title=…, kind=…, rows=N)`.
- **Miniatura de recientes de Inicio (S5, consecuencia aceptada)**: tras «Leer estado», la miniatura y las capturas de Inicio
  muestran el estado (combustible, odómetro, cierres abiertos). Es el mismo dato que «Estado» ya mostraba sin protección
  (QT9-1, #9), y antes de leer Inicio no enseña ningún valor: solo, desde #38, de hace cuánto es el dato guardado. Ubicación, Viajes, Estadísticas y Crudo siguen con `FLAG_SECURE`.
- **No verificado en dispositivo** (Q-T21 solo anotó que la interfaz se ve): aspecto de los dos temas y destello al arrancar, la silueta en
  `Canvas`, la barra con los gestos del sistema (H21-3), TalkBack sobre silueta y tarjetas, letra al 200 %, `FLAG_SECURE` al
  cambiar de pestaña, las miniaturas de recientes (en Ubicación y Crudo en negro; en Inicio, el estado) y el segmento Viajes |
  Estadísticas. Lint: 0 errores y 8 avisos; dos nuevos (`ConfigurationScreenWidthHeight` en `DashboardScreen.kt` y
  `UnusedResources` de `ic_map`, que el PR B resolvió: ahora son 7 avisos y 0 errores).
- **Gráficas (PR B de #21, `Closes #21`)**: `ui/home/ChartFormat.kt` (puro: `tripsPerDay`, `distancePerTrip`, `consumptionPerDay`,
  `distancePerDay`, `niceMax`, `MAX_BARS = 31`; devuelve `BarChartData` con `summary` textual, o `null` si no hay ninguna barra
  mayor que 0) y `ui/home/BarChart.kt` (Compose: tarjeta con título, unidad, `Canvas` de 160 dp con ejes 0 y `axisMax`, barras
  `null` en discontinuo, y el resumen visible y como `contentDescription`). Viajes muestra viajes por día y distancia por viaje;
  Estadísticas, consumo y distancia por día o, en «Desde siempre», por mes (#37: `consumptionPerMonth`, `distancePerMonth`); sin datos sale «Sin datos para la gráfica». **Sin peticiones nuevas**: solo leen lo
  ya cargado en la pantalla (`VehicleDataViewModelTest` sin cambios). Sus `toString` no llevan valores: `Bar(<redactado>)` y
  `BarChartData(title=…, bars=N)` (S6). Las tarjetas de resumen se titulan «Resumen del mes» y «Resumen del día». El marcador de
  la silueta usa `AppColors.marker` (= fondo, ≥ 3:1 sobre aviso y problema; `AppColorsTest.markerMeetsGraphicContrast`).
  Ubicación es una tarjeta con `ic_map` y «Abrir en mapas» (`GeoUri`, `noBrowser` sin cambios). Desviaciones: «Desviaciones del PR B»
  del plan.
- **No verificado de las gráficas** (Q-T21 no lo anotó): el dibujo real en los dos temas, el solape de etiquetas con 31 barras en
  pantallas estrechas, letra al 200 %, TalkBack sobre el `Canvas`, el contraste visual del marcador y la tarjeta de Ubicación.
  H21-1: con el consumo a 0 en ICE o HEV saldría «Sin datos para la gráfica».
- **Pendientes nuevos**: órdenes remotas (abrir/cerrar, clima, cargar): #23. Lectura forzada de coches sin CCS2: #24.

#### Rediseño v2 (#27)

Decisión y alternativas: [ADR-0009](docs/adr/0009-diseno-v2-motor-3d-filament.md) (enmienda a ADR-0008). Plan, desviaciones y
procedimiento Q-T27: `docs/superpowers/plans/2026-12-21-27-diseno-v2.md`. Un solo PR (`feat/27-diseno-v2`, `Closes #27`).
Sin peticiones nuevas: el coche, los anillos y el giro usan el estado ya leído.

- **Escala** (`ui/theme/AppLayout.kt`, puro): clase de ancho (`COMPACT` < 600, `MEDIUM` < 840, `EXPANDED`), márgenes y columnas
  continuas según el **ancho disponible real** (`BoxWithConstraints` en `KiaConnectRoot`) y `fontScale`; la cifra de un anillo no
  escala más de 1,3 (`heroScale`). `Typography` propia en `Theme.kt` (nada bajo 12 sp; Outfit en títulos y cifras, fuente del
  sistema en el cuerpo). `SecureWindowEffect` sigue en la composición padre, fuera de `BoxWithConstraints`.
- **Estilo** (`ui/theme/Surfaces.kt`, `AppColors.kt`): fondo en degradado por tema y `GlassCard` (translúcida, sin desenfoque,
  borde en degradado, franja de nivel). Anillos de combustible (con la autonomía hasta #29) y 12 V en `ui/home/Gauges.kt`
  (`DashboardFormat.gauges`, `gaugeValueAt`, `gaugeDescription`; el valor final siempre se lee por TalkBack). Fuente Outfit
  variable local, `res/font/outfit_variable.ttf` (OFL-1.1, SHA-256 fijado). Animaciones (cifras, arcos, entrada del coche) **solo
  en Inicio**, nada infinito, y apagadas con «Quitar animaciones» (`rememberMotionEnabled`).
- **Coche en 3D**: `ui/home/CarView.kt` (marcadores de Compose anclados a cada pieza, giro de entrada solo con una lectura nueva (`CarSceneModel.shouldSpin`; entrar en Inicio o volver a la pestaña no gira), giro por arrastre, doble toque a la vista
  inicial, acciones de TalkBack «Girar a la izquierda/derecha» y «Vista inicial») sobre `CarScene.kt`, **único fichero que usa
  Filament** (`filament-android` y `gltfio-android` 1.82.0, `TextureView`, render bajo demanda, motor creado y destruido con
  Inicio). `CarSceneModel.kt` (cámara orbital, proyección, aspecto por pieza, giro inicial) y `CarSceneSupport.kt` (`CarViewMode`,
  `RenderScheduler`) son puros y se prueban en JVM.
- **Modelo**: `res/raw/car_v1.glb` (rehecho en #30: tamaño y límites en «Coche 3D nuevo (#30)»), un nodo y un material por pieza, sin imágenes ni `uri`. Lo genera
  `tools/car-model/generate_car_glb.py`; la CI ejecuta `python3 -I … --check` y exige los mismos bytes. Obra original, MIT.
- **Alternativa 2D y marca de arranque**: `CarSceneSupport.mode` da `DIAGRAM_2D` (la silueta de #21) si no hay GLES 3.0, el móvil
  es de poca RAM, falla el arranque del motor o la marca existe. La marca es un fichero **vacío** `car3d_pending` en
  `noBackupFilesDir` (`CarSceneGuard`): se crea antes de `Filament.init()` y se borra solo **después de `engine.flushAndWait()` en el primer frame con el modelo** o
  **después de `engine.destroy()`** en un cierre sin fallos, y desde Ajustes («Volver a probar el coche en 3D», solo visible si
  existe). Garantiza que un cierre nativo al arrancar, cargar el modelo o ejecutar el primer frame deja la marca puesta (un cierre
  y luego la silueta). **Riesgo residual:** un fallo en un frame posterior o dentro de `destroy()` ocurre con la marca ya borrada
  y se repetiría en cada entrada a Inicio. Un fallo nativo no se captura; sin la marca, la app se cerraría en cada apertura de Inicio.
- **Solo `arm64-v8a`** (`abiFilters`, P4) y nativas comprimidas (`useLegacyPackaging = true`): la app no se instala en móviles de
  32 bits (lint: `ChromeOsAbiSupport`, aceptado). APK release de prueba 13,9 MB en #27 (antes 10,83 MB); desde #30, 14,16 MB.
- **Cadena de suministro**: `.github/scripts/verify-filament-aars.sh` (cada AAR una sola vez en la caché de Gradle y con su SHA-256
  fijado) y `verify-native-libs.sh` (lista cerrada de ABI y de `.so`) antes de subir cualquier APK, en `android.yml` y en
  `release-apk.yml`. Código C de terceros dentro de las nativas (stb_image 2.20, cgltf 1.15, Draco 1.5.7, meshoptimizer 0.18…):
  tabla en `THIRD_PARTY_NOTICES.md`; OSV no lo cubre (riesgo residual en ADR-0009).
- **Reglas sobre fuentes nuevas** (`UiRulesTest`, `CarModelScriptRulesTest`, `CarModelGlbTest`; mensajes con ruta y patrón):
  - `noScreenConfigurationSizes` (sin `screenWidthDp`, `screenHeightDp` ni `LocalConfiguration` en `ui/`) y
    `typographyOnlyInTheme` (fuera de `ui/theme/`, ni literales numéricos con `.sp` como `12.sp` ni `fontSize =`, salvo `fontSize = heroTextSize()` en `Gauges.kt`; no detecta un tamaño que llegue por otra vía, como una variable o `TextUnit(`).
  - `animationsOnlyInOverview`: la animación solo en `DashboardScreen.kt`, `Gauges.kt` y `CarView.kt`; nada infinito;
    `GaugeRing(` y `CarView(` solo desde `DashboardScreen.kt` y `CarScene(` solo desde `CarView.kt`. `noAnimatedSectionTransitions`
    sigue igual.
  - `filamentOnlyInCarScene`: `com.google.android.filament` solo en `CarScene.kt`; sin `SurfaceView`, `GLSurfaceView`,
    `addResourceData`, `ModelViewer` ni `KTX1Loader`; `TextureView`, `DisposableEffect` y `engine.destroy()`; **una sola** llamada
    a `createAsset(`, `openRawResource(` solo con `R.raw.car_v1` y en `CarScene.kt` ni `createInstancedAsset`, `FileInputStream`,
    `assets.open` ni `Uri`. Su único `File(` (con límite de palabra) es el de la marca.
  - `carSceneMarkClearedAfterDriver`: en `CarScene.kt` exactamente dos `CarSceneGuard.clear(`, cada uno justo tras `engine.flushAndWait()` y
    `engine.destroy()` (los comentarios no cuentan); en `ui/` solo `CarScene.kt` y `SettingsScreen.kt` lo llaman.
  - `carSceneGuardOnlyMarks`: `CarSceneGuard` solo usa `createNewFile`, `exists` y `delete`; el resto de `ui/` no escribe ficheros.
    `carSceneCatchesInitFailures`: los `catch` de `CarScene.kt` son de `UnsatisfiedLinkError`, `IllegalStateException`, `RuntimeException` o, **solo dentro
    de `CarSceneGuard`**, `IOException`, y no usan la excepción.
  - `resDirsAreClosed` (`res/` solo con `drawable`, `mipmap-anydpi`, `values`, `values-night`, `xml`, `font` y `raw`; `raw/` solo
    `car_v1.glb`; `font/` solo `outfit_variable.ttf`), `fontIsPinnedLocal` (SHA-256 de la fuente, sin fuentes descargables) y
    `onlyPinnedNativeDependencies` (en el catálogo, el grupo Filament solo con los dos artefactos en 1.82.0; sin SceneView, fuel,
    `filament-utils` ni `-lite`).
  - `CarModelScriptRulesTest`: el script solo importa `struct`, `json`, `math`, `hashlib`, `argparse` y `sys`; sin red, procesos ni
    reflexión (`sys.modules`, `getattr(`, `compile(`…); cada `open(` con modo literal `"rb"` o `"wb"`. `CarModelGlbTest`: sin `uri`,
    imágenes ni `extras`; `extensions` solo en materiales y solo clearcoat o unlit; un solo `BIN`; nodos exactamente los del
    contrato; ≤ 1 MiB, ≤ 40 000 triángulos y ≤ 30 nodos (#30; antes 400 KB y 20 000); geometría y accesores válidos (#30); un material por pieza; anclajes dentro de su pieza.
  - Ampliadas: `viewModelsArePure` (`AppLayout.kt`, `CarSceneModel.kt`, `CarSceneSupport.kt`), `overviewShowsOnlyStatus` (los
    ficheros de Inicio incluyen ahora `Gauges.kt`, `CarView.kt`, `CarScene.kt`, `CarSceneModel.kt` y `CarSceneSupport.kt`; el
    literal `R.raw.car_v1` no cuenta como `.raw`, tampoco en `rawOnlyThroughRedactor`) e `iconsAreLocalVectors` (al menos 24 iconos).
- **`FLAG_SECURE` y capturas**: el coche solo está en Inicio (`OVERVIEW`, sin protección, S5 de ADR-0008) y el `TextureView` se
  compone dentro de la ventana; Ubicación, Viajes, Estadísticas y Crudo siguen protegidas. Que la miniatura de recientes no
  enseñe el `TextureView` al pasar de Inicio a Crudo está razonado, **no verificado** (H4).
- **Visto en Q-T27**: el coche en 3D se ve y se puede girar, y se ven los anillos y las tarjetas; el texto negro en modo oscuro lo
  corrige #29. **No verificado en dispositivo** (Q-T27 no lo anotó): regresiones de Filament 1.82.0 más allá de eso (H6); el aspecto de los dos temas (rehecho en #30, que quita el modo «fantasma») y que los marcadores sigan a su pieza; el arrastre
  horizontal frente al desplazamiento vertical (H2); `FontVariation` de Outfit en API 26-27 (H1); que «100 %» quepa en un anillo de
  132 dp con letra grande (H3); `FLAG_SECURE` con `TextureView` en la miniatura (H4); fugas al entrar y salir de Inicio muchas veces
  (H5); calor y consumo con Inicio quieto; TalkBack y sus acciones; y la marca de arranque ante un cierre nativo real.
  **No verificado fuera del dispositivo**: que la tabla de componentes de las nativas esté completa (H7; rehecha en #10 por patrones y marcas en las
  `.so`, sin comparar línea a línea; la suficiencia legal la valida una persona). El paso «Huellas de Filament y
  librerías nativas» de `release-apk.yml` pasó en `main` (run 50896831942).
- **Medido en CI** (run 50887788673): 540 tests, 0 fallos; lint 0 errores y 7 avisos (sin `ConfigurationScreenWidthHeight`; con
  `ChromeOsAbiSupport`); permisos y componentes del manifiesto iguales a `main`; el grafo `releaseRuntimeClasspath` solo ganó
  `filament-android` y `gltfio-android` 1.82.0.

#### Mejoras v3 (#29)

Decisión: enmienda (#29) de [ADR-0008](docs/adr/0008-interfaz-tema-iconos-navegacion-graficas.md). Plan, desviaciones, contrastes
medidos y procedimiento Q-T29: `docs/superpowers/plans/2026-12-21-29-mejoras-v3.md`. Un solo PR (`feat/29-mejoras-v3`,
`Closes #29`). Sin peticiones, dependencias, permisos, iconos ni ficheros en disco nuevos.

- **Color de contenido**: una superficie con fondo transparente o translúcido **declara siempre su `contentColor`**; sin él, el texto
  heredaba el negro por defecto de Compose (causa del fallo de Q-T27, confirmada por el código; en Q-T29 el texto ya se lee). Además `KiaConnectTheme` fija `LocalContentColor` en
  `onSurface`. Los colores salen de la paleta (`AppColors`), nunca literales fuera de `ui/theme/`.
- **Escalones** (`LevelBand` en `AppColors.kt`; umbrales y textos en `ui/home/LevelBands.kt`, puro; `bandColor`; `BandBadge` en
  `Cards.kt`): `CRITICAL` rojo, `LOW` naranja (`caution`), `MEDIUM` ámbar y `HIGH` verde, siempre con texto e icono. Límites
  «por debajo de»: combustible 30/50/75 %, autonomía 100/200/300 km (las millas se convierten), 12 V 60/70/80 %. **Los eligió Tomás
  el 2026-12-22 (#33): son una preferencia suya, no datos del coche**; no se cambian sin preguntarle. El anillo de combustible lleva el peor entre depósito y autonomía; con `lowWarning`, `LOW` como mínimo.
- **Insignia del anillo** (`DashboardFormat.gaugeBadge`): con `PROBLEM`, la del nivel; con escalón, la del escalón, **también con el
  aviso del coche** (`WARNING`: «Depósito muy bajo» o «Depósito bajo», no «Aviso»; el aviso ya lo dice su tarjeta); con `WARNING` sin escalón, la
  del nivel. La columna del anillo mide lo que su diámetro: una insignia larga parte línea y no lo deforma.
- **12 V orientativa**: el escalón no cambia `StatusLevel` (QT21-3), desaparece con cualquier aviso del coche y **no decide si se
  puede forzar una lectura**. `BATTERY_LOW_BELOW` = `Battery12VPolicy.MIN_PERCENT`: si cambia la política, cambia el escalón.
- **Inicio**: nombre y tipo de motor; tarjeta «Dato del coche» con la antigüedad (`DashboardFormat.freshness`); aviso de
  combustible (`fuelAlert`: aviso del coche, o depósito o autonomía en `CRITICAL`, así que desde #33 sale antes), titulado «Autonomía baja» si solo falla la
  autonomía y «Combustible bajo» en los demás casos (`FuelAlert.title`), con el texto «Depósito: N % · autonomía: N km»; y `FigureCard` con autonomía y odómetro (`figures`).
- **Resto**: `EmptyState` y `LoadFailure` en tarjeta; Ajustes en tarjetas, con una barra de peticiones restantes por escalón
  (`BudgetFormat.remainingFraction`, `remainingBand`: 1/2, 1/4 y 1/10); textos secundarios con `SecondaryText`.
- **`toString` sin valores** (S6): `Gauge`, `Headline` y `DashboardCard` tampoco imprimen el escalón; `FuelAlert(level=…)` y
  `Freshness(<redactado>)`.
- **Reglas sobre fuentes nuevas** (`UiRulesTest`, mensajes con ruta y patrón):
  - `surfacesDeclareContentColor`: en `ui/`, `Scaffold(`, `Card(`, `OutlinedCard(`, `ElevatedCard(`, `Surface(` y `NavigationBar(` con
    `containerColor` llevan `contentColor`. **Huecos**: no ve `Surface(color = …)` (S4), unos `colors` definidos fuera de la
    llamada, ni `AlertDialog`, `ModalBottomSheet`, `TopAppBar` o `BottomAppBar`; tampoco un `Modifier.background(…)`; un `contentColor` en un comentario o en una lambda
    pasada como argumento la da por buena. La lista no es exhaustiva. En la práctica lo cubre `LocalContentColor`.
  - `themeProvidesContentColor`: `Theme.kt` contiene `LocalContentColor provides` (también valdría en un comentario).
  - `noHardcodedColorsOutsideTheme`: fuera de `ui/theme/`, ni `Color(0x` ni `Color.Black`, `White`, `Gray`, `DarkGray` o `LightGray`.
    **Huecos**: otros nombres (`Color.Red`), `Color(255, …)` y `Color.hsl(`.
  - Ampliadas con `LevelBands.kt`: `viewModelsArePure` y `overviewShowsOnlyStatus`.
- **Limitación**: `fuelAlert` y el escalón de combustible no miran el tipo de motor; un eléctrico con poca autonomía recibiría
  también este aviso, con el icono de combustible.
- **Visto en Q-T29** (respuesta global, sin anotar cada paso): los textos en modo oscuro y los colores en los dos temas. **Los límites de #33, vistos el
  2026-12-22**, bien, también con respuesta global ([resultado](https://github.com/techtsantana/kia-connect-android/issues/33#issuecomment-7958580263)). **No verificado en
  dispositivo**: que los dos anillos queden redondos e iguales con una insignia larga, la barra de peticiones de Ajustes, TalkBack sobre anillos y cifras, y
  la letra al 200 %.

#### Coche 3D nuevo (#30)

Decisión y alternativas: [ADR-0010](docs/adr/0010-acabado-del-coche-3d.md) (enmienda a ADR-0009). Plan, contrastes, desviaciones, defectos
que quedan y procedimiento Q-T30: `docs/superpowers/plans/2026-12-22-30-coche-3d.md`. Un solo PR (`feat/30-coche-3d`, `Closes #30`).
Sin peticiones, dependencias, permisos ni ficheros en disco nuevos.

- **Modelo** (`car_v1.glb`, generador `car-model v2`): SUV compacto genérico, no representa ningún modelo real; 1 025 860 B, 36 736
  triángulos y 30 nodos (15 `CarPart` y 15 decorativos). **Límites: 1 048 576 B, 40 000 triángulos y 30 nodos: no cabe ningún nodo más.**
  Cotas, reparto de piezas y **rasgos de marca prohibidos**: `tools/car-model/README.md`. Al cambiarlo, no se nombra ni se imita ningún coche real.
- **Luz** (`ui/home/CarEnvironment.kt`, puro): estudio calculado, cubemap de 64 px y 7 niveles más armónicos. Se calcula
  una vez por tema y proceso (una sola cara lateral, porque las cuatro son iguales) y `faces` y `radianceSh` devuelven copias. `toEngineBasis` cambia el
  signo de los armónicos de m impar, que es lo que espera Filament; sin él, la luz vendría de abajo. En `CarScene.kt`: `PBRNeutral`,
  exposición fija, MSAA 4×, sin sombras dinámicas (la sombra y la oclusión van en el modelo), todo creado una vez en `build(`. Las
  intensidades son un cálculo, no una medida.
- **`nativeOwners`** (`CarRenderer`): retiene el `ToneMapper` y los `Builder` de Filament mientras vive el motor. Sin otra referencia, el
  recolector podría finalizarlos durante un `build()` y el motor leería memoria liberada. Un `Builder` nuevo de Filament se añade ahí;
  lo vigila `UiRulesTest.nativeOwnersRetained` (#10).
- **Aspecto** (`CarSceneModel.looks`): pintura blanca en los dos temas. Aviso o problema: tinte (`carStatusTint`), brillo y marcador. Pieza
  sin dato **con lectura**: gris opaco (`PRIMER`), ya no translúcida. **Sin lectura**, color normal y sin marcadores; un aviso nunca se
  tapa. `applyLooks` fija siempre todos los parámetros, porque un material conserva el último valor.
- **Rótulo sin lectura** (`DashboardFormat.carNotice`): riesgo aceptado por Tomás, un coche blanco sin datos puede parecer en buen
  estado; lo que avisa es el texto encima del coche (3D o silueta) en todo estado que no sea `Loaded`, también mientras se actualiza. Solo
  nombra «Leer estado» en `Idle`, que es cuando está el botón. **No quitarlo sin revisar ADR-0010.**
- **Cámara y suelo**: inclinación 15°, distancia 8,0 y campo de visión 26°. `CarView.kt` pinta bajo el coche un óvalo algo más claro que
  el fondo, solo en el tema oscuro (`carFloor`, `floorEllipse`), para que se vea la sombra.
- **Reglas sobre fuentes nuevas** (`UiRulesTest`):
  - `carSceneEnvironmentIsProcedural`: en `CarScene.kt`, un solo `Texture.Builder()`, `.setImage(` y `.reflections(`, dentro de `build(` y
    con datos de `CarEnvironment.faces(`; sin `Skybox`, `KTX`, `Bitmap`, `Stream(`, `setExternalImage` ni `importTexture`.
    `CarEnvironment.kt` solo importa `kotlin.math`.
  - `unreadCarHasNotice`: el rótulo, justo antes de `CarView(` en `DashboardScreen.kt`, y `hasReading = readingKey != null` en `CarView.kt`.
  - Ampliadas con `CarEnvironment.kt`: `viewModelsArePure` y `overviewShowsOnlyStatus`.
- **Restos conocidos**: `CarEnvironment.SUN_RELATIVE` no se usa en código; `Texture.PixelBufferDescriptor` da un aviso de compilación por
  obsoleta, pero `setImage` de Filament 1.82.0 la exige.
- **Pedido en Q-T30** (respuesta global «todo bien», sin anotar cada paso): coche blanco y rótulo antes de leer, giro, luz, cambio de pestaña, «Leer
  estado», piezas sin dato o con aviso, si las había, y los dos temas. **No verificado en dispositivo**: calor con Inicio quieto, letra al 200 %,
  TalkBack y miniaturas de recientes. Tampoco consta nada en concreto sobre un parón al abrir Inicio, los bordes ni la sombra sobre el óvalo.
- **Medido en CI** ([run 51063600183](https://github.com/techtsantana/kia-connect-android/actions/runs/51063600183)): 608 tests, 0 fallos; lint 0 errores y 7 avisos; APK release de prueba 14 156 183 B
  (13 873 559 en `main`, mismo tipo de APK); permisos y componentes sin cambios.

#### Licencias y versión (#10)

Decisión y alternativas: [ADR-0011](docs/adr/0011-version-publicacion-y-licencias.md). Plan, inventario de Filament, desviaciones y Q-T10:
`docs/superpowers/plans/2026-12-22-10-v0.1.0.md`. Sin peticiones, permisos ni dependencias nuevas.

- **Pantalla «Acerca de y licencias»** (`HomeSection.LICENSES`, `ui/home/LicensesScreen.kt`): versión, aviso de no afiliación y los textos, uno abierto a la vez. Se
  abre desde Ajustes, Atrás vuelve a Ajustes, admite capturas (no enseña datos del coche) y no pide nada.
- **Textos** en `app/src/main/assets/licenses/` (llevan URL, no caben en `res/`). `THIRD_PARTY_NOTICES.md` es la fuente que se edita; `LicenseCatalogTest` la ata a los
  ficheros y a `LicenseCatalog.kt` (puro) y fija el SHA-256 de cada texto. **En ese fichero, todo bloque cercado tiene que ser un texto de licencia.**
- **Versión**: `versionCode` = MAYOR × 10000 + MENOR × 100 + PARCHE (`AppVersionTest`); se sube con `versionName` en el PR de cada versión.
- **Al añadir, quitar o subir una dependencia**: `.github/release-modules.txt` (módulo, tabulador y componente; la CI falla si no cuadra), la tabla y el texto en
  `THIRD_PARTY_NOTICES.md`, el fichero de `assets/licenses/`, su huella (en los avisos y en `LicenseCatalogTest`) y `LicenseCatalog.kt`. El texto se copia de la fuente
  original, no de la copia. La lista va sin versiones: **un cambio de licencia al subir de versión se mira a mano**.
- **Al subir Filament**, repetir el barrido del plan («Inventario de Filament») sobre `filament/`, `shaders/`, `libs/` y `third_party/` del tag nuevo y sobre las `.so`:
  `verify-release-modules.sh` no ve lo que hay dentro de una nativa. **Al subir OkHttp o Kotlin**, mirar sus avisos y sus datos de Unicode.
- **Documentos públicos** (`PublicDocsTest`): el README, los documentos de #10, las notas de versión, `strings.xml` y los assets no nombran campos del perfil de firma; y
  ningún documento lleva los hosts de Kia. El README y las notas tampoco dicen dónde conseguir un perfil, ni nada del coche o la cuenta del propietario.
- **Regla: ningún agente publica una release sin el sí expreso de Tomás a ese borrador.** Los agentes usan su credencial: es una regla, no una barrera técnica.
  Procedimiento: [`docs/publicar-version.md`](docs/publicar-version.md).
- **Huecos conocidos (menores)**:
  - `UiRulesTest.nativeOwnersRetained` no ve un `ToneMapper` creado con argumentos ni un `Builder(` importado sin su clase.
  - `UiRulesTest.assetsAreClosed` no ve un alias de `context.assets`, un salto de línea antes de `.open(` ni `getResourceAsStream`.
  - `LicensesScreen` no captura un fallo al leer un texto: cerraría la app. Muy improbable, el fichero va dentro del APK.
- **Q-T10** (2026-12-22, APK firmado de `db0552b`): [«bien»](https://github.com/techtsantana/kia-connect-android/issues/10#issuecomment-7971177274), respuesta global. No consta anotado ningún paso concreto, tampoco la pantalla de licencias ni que
  la sesión se conservara al instalar encima.

#### Estado completo (#36)

Decisión y alternativas: [ADR-0012](docs/adr/0012-rutas-del-estado-y-ficha-del-coche.md) (enmiendas en ADR-0003, 0006 y 0007). Plan, fuentes y desviaciones:
`docs/superpowers/plans/2026-12-22-36-estado-completo.md`. Un solo PR (`feat/36-estado-completo`, `Closes #36`), **que no se mergea hasta publicar v0.1.0**. Sin
peticiones, permisos, dependencias ni subida de versión.

- **Rutas**: `StatusPath` (89) es la única lista. **Para leer un campo nuevo del estado se añade ahí**; los accesores del mapper no aceptan otra cosa. Si puede no llegar,
  también a `StatusField` y `FIELD_PATHS`. Al añadirla, deja de salir en «Campos sin interpretar».
- **«Marcha y alimentación»** (`BlockKind.DRIVING`, en «Estado», nunca en Inicio): solo sale si tiene filas, siempre con `DRIVING_NOTE` (`InfoBlock.note`) y sin avisos. Marcha y
  posición de la transmisión son «código N»: no hay tabla. **`ParkingPosition` es de la transmisión, no el freno de estacionamiento**: la librería de referencia no lee
  ese dato. **`Ignition3` no equivale a «contacto dado»**: el rótulo es «Alimentación IGN3». No renombrarlos sin una fuente.
- **Clima y ventanillas**: parabrisas térmico, indicador del purificador (no prueba que funcione) y nivel del volante en el clima remoto. Una ventanilla con `OpenLevel` mayor que 0 y sin
  `Open` es «Abierta o entreabierta (nivel N)»: no hay tabla de niveles para Europa.
- **«Campos sin interpretar»** (`HomeSection.UNUSED_FIELDS`, botón en Ajustes): `UnusedFields.of` recorre el estado al mapear y guarda **nombres, nunca valores**, en tres grupos
  (`UNKNOWN`, `ELECTRIC` para `Green` y `LOCATION`). Un nombre sale solo si todas sus palabras están en `FieldVocabulary` (231, lista cerrada); el resto solo suma en `hidden`. Límites: 12
  niveles y 400 nombres o 400 ocultos (`truncated`). Sin lista, `noListLine` dice si falta leer, se está leyendo o falló (al actualizar «Estado», la lista anterior no se conserva). Ventana segura, sin peticiones y sin copiar. **Los nombres recibidos no van a issues, PR, commits ni documentos.**
- **«Ficha del coche»** (`VehicleDetails`, tarjeta de Ajustes con `VehicleDetailsFormat`): año del modelo y fecha de alta sin hora, saneados. Decisión de Tomás del 2026-12-22: van cifrados en
  `SELECTED_VEHICLE` v2 y **el color no se lee, ni se guarda, ni se enseña**. `details` es `null` solo en una ficha v1: la tarjeta pide elegir el coche otra vez (1 petición). **Añadir una
  clave a la ficha exige subir la versión** y seguir leyendo las anteriores, porque `decode` rechaza lo que no conoce.
- **`toString` sin valores**: `DrivingState`, `Windows`, `Climate` y `VehicleDetails` dan `<Clase>(<redactado>)`; `UnusedFields` y `NameSection`, cantidades.
- **Reglas sobre fuentes nuevas**:
  - `StatusPathTest`: `mapperOnlyReadsListedPaths` (en el mapper, una sola `JsonPaths.path(`, ningún texto literal salvo la zona horaria, y sin índices, `.get(`, `.getValue(` ni
    `valueOf(`) y `everyPathIsUsedOnce` (toda ruta se lee, sin repetidas ni una que sea prefijo de otra).
  - `UiRulesTest.unusedFieldsOnlyInTheirScreen`: en `ui/`, `unusedFields` solo en `UnusedFieldsScreen.kt`, y el tipo solo ahí y en `UnusedFieldsFormat.kt`.
  - `UiRulesTest.fieldNamesCannotLeave`: esa pantalla y la vista en crudo, sin `SelectionContainer`, `Clipboard`, `ClipData` ni `TextField`.
  - Ampliada con los dos formateadores nuevos: `viewModelsArePure`.
- **Huecos conocidos (menores)**:
  - `StatusPathTest` no ve un recorrido del objeto con `state.values` o `state.entries`, ni una clave que llegue por esa vía. Hoy el mapper no lo hace.
  - `unusedFieldsOnlyInTheirScreen` solo mira `ui/` y no ve una desestructuración de `VehicleStatus`.
  - El modo de conducción es texto del coche limitado por su forma (`DrivingState.cleanMode`: 16 caracteres como mucho, o un código de tres cifras), no por una lista, y
    «Estado» admite capturas: un texto inesperado con esa forma se vería.
  - `FieldVocabulary` deja pasar claves hechas solo con palabras conocidas y una cifra como mucho (`FieldVocabularyTest.knownGap`; ver ADR-0012).
- **No verificado** (Q-T36, pendiente). En dispositivo: el aspecto en los dos temas, la ventana segura y la miniatura de recientes de la sección nueva, la instalación encima y el paso
  real de ficha v1 a v2. Contra Kia: qué campos llegan, si la lista trae año y fecha, y qué significan los códigos y los niveles de ventanilla en Europa.
- **Medido en CI** ([run 51190031102](https://github.com/techtsantana/kia-connect-android/actions/runs/51190031102)): 654 tests, 0 fallos; lint 0 errores y 7 avisos; permisos, componentes y
  módulos sin cambios.

#### Viajes y consumo (#37)

Decisión: enmienda (#37) de [ADR-0007](docs/adr/0007-pantallas-de-datos.md). Plan, fuentes, contrato completo y desviaciones:
`docs/superpowers/plans/2026-12-22-37-viajes-consumo.md`. Rama `feat/37-viajes-consumo`, apilada sobre la de #36: **se mergea después, y nunca con la rama de #36 como base**. Sin
permisos, dependencias, disco ni subida de versión.

- **Ficheros** (`ui/home/`): `TripsSummaryFormat.kt` (medias, viaje más largo y comparación) y `ConsumptionFormat.kt` (reparto), puros; `SummaryCards.kt` (Compose, fuera de `Cards.kt`
  porque ese es de Inicio). Ampliados `TripsScreen.kt`, `StatsScreen.kt`, `TripsFormat.kt`, `ChartFormat.kt`, `StatusFormat.kt` (`economy`) y `VehicleDataViewModel.kt`.
- **Una sola petición nueva, y por gesto**: «Comparar con el mes anterior» (`compareWithPreviousMonth`) cuesta 1, o 0 si ese mes ya está leído en la visita. El mes leído queda en la misma
  caché: ir a él con «‹» no cuesta. Mientras compara, no se cambia de mes, no se abre un día ni se actualiza el mes. Lo demás sale de lo ya leído.
- **Medias del mes** (`averages`): distancia ÷ viajes; distancia ÷ días con viajes; ralentí ÷ tiempo de conducción, como proporción («equivale al N %»): no se sabe si uno incluye al otro.
- **Viaje más largo** (`longestTrip`): la mayor distancia **de los días abiertos en la visita**; Kia no lo da en el resumen del mes. «K de N»: K, días abiertos con viajes cuyo número cuadra
  con el del mes; N, días con viajes del mes. Solo dice «de todos los viajes» si están todos y cuadran. **No hay botón para leer el mes entero (de 1 a 31 peticiones): lo descartó
  Tomás el 2026-12-23 por el riesgo para la cuenta.** No añadirlo sin plan nuevo.
- **Comparación** (`compare`): (media por día natural de este mes − la del anterior) ÷ la del anterior; la velocidad media se compara directa. Los días son los que cubre la lectura
  (`coveredDays`, hora de Madrid, según cuándo se leyó). Con menos de 7 en alguno (`MIN_DAYS`), «pocos días para comparar». Los totales se enseñan, pero no se comparan.
- **«En qué se va la energía»** (`ConsumptionFormat.share`): cada parte (motor, clima, electrónica, cuidado de la batería) ÷ la suma de las cuatro; si suman menos del 98 % del total de Kia,
  ÷ el total, con una quinta parte «Sin repartir por Kia». Sale solo de la entrada con `drivingPeriod` 0. Si falta una parte o suman más del 102 %, no hay porcentajes y se dice por qué. Los
  enteros suman 100. La regenerada va aparte.
- **Consumo medio de combustible** en Estadísticas: las filas de `StatusFormat.economy`, solo con «Estado» ya leído; si no, un texto por caso (`fuelPending`). No sale en un eléctrico.
- **`drivingPeriod`**: 0 «total»; 1 «media por día con datos (sin verificar)»; el resto, también el 2, «código N»: no se sabe qué es. **No se suman entradas entre sí.**
- **«Desde siempre» llega por meses**: `drivingDate` de 6 cifras (`yyyyMM`, años 2000 a 2099) va a `DailyDrivingStats.month`; de 8, a `date`. Antes cada mes salía como «Día», sin fecha ni
  gráfica. Ahora hay gráfica de consumo y de distancia por mes, con los 31 meses más recientes como mucho; si recorta, el resumen lo dice.
- **Reglas**: ningún cero, negativo, NaN o infinito entra en una media ni en un porcentaje, y nada se redondea sin comprobar que es finito (`roundToInt` con NaN cerraría la app). Sin verde ni rojo en
  la comparación. `toString` sin valores ni fechas (`OpenedDays`, `MonthComparison`, `ComparisonRow`, `ConsumptionShare`, `SharePart`). `TRIPS` y `STATS` siguen con ventana segura.
  `UiRulesTest`: `viewModelsArePure` incluye los dos formateadores, y `overviewShowsOnlyStatus` prohíbe en Inicio `.previousMonth`, `.openedDays` y esos formateadores.
- **Huecos conocidos (menores)**:
  - Un día abierto no se vuelve a leer en la visita. Si después se conduce y se actualiza el mes, ese día deja de contar en K y la nota dice que puede faltar algún viaje.
  - La comparación no relee el mes anterior: «Actualizar» solo pide el mes visible. Para releerlo hay que ir a él con «‹» y tocar «Actualizar» (1 petición).
  - Los textos fijos de las tarjetas (el aviso de que el reparto solo se ha comprobado con eléctricos, y el del 0) no tienen prueba.
  - En el historial, `49400ee` y `a3a4f0c` están en rojo a propósito, y el segundo lleva código sin salvaguardas: saltarlos en un `git bisect`.
- **No verificado** (Q-T37, pendiente). En un móvil, nada: aspecto en los dos temas, TalkBack, letra grande y longitud de las pantallas. Contra Kia: las unidades, qué son los periodos 1 y 2,
  y qué llega en gasolina, diésel e híbridos. Lo que se sabe del reparto, de los periodos y de los meses sale de muestras públicas de coches eléctricos.
- **Medido en CI** ([run 51199335706](https://github.com/techtsantana/kia-connect-android/actions/runs/51199335706)): 681 tests, 0 fallos; lint 0 errores y 7 avisos; dependencias sin cambios.

#### Historial de lecturas (#38)

Decisión, opciones y riesgos aceptados: [ADR-0013](docs/adr/0013-historial-cifrado-de-lecturas.md) (enmiendas en ADR-0003, 0005, 0006, 0007 y 0008). Contrato, tablas de fallos y desviaciones:
`docs/superpowers/plans/2026-12-23-38-historial.md`. Rama `feat/38-historial`, apilada sobre la de #37: **se mergea después, y nunca con otra base que `main`**. Sin peticiones, permisos,
dependencias ni subida de versión. **No instalar un APK de la rama**: el formato en disco no es definitivo hasta el merge.

- **Qué hay en disco**: `READING_HISTORY` (`ReadingHistoryCodec`, JSON v1 estricto, 16 384 caracteres como mucho): combustible, autonomía, kilómetros y 12 V de la última lectura de cada día, el día
  y la hora solo de la más reciente. **Añadir un dato exige subir la versión, seguir leyendo la v1 y un sí de Tomás.** Otra versión o un texto que no se entiende: «No se puede leer», y no se sobrescribe.
- **`ReadingRules`** (puro, no lanza): `of` usa la hora del dato del coche, nunca la de la lectura, y descarta valores fuera de rango; `add` sustituye la fila entera del día; `expire` borra en dos
  tiempos lo de más de 365 días, al abrir (también apagado) y al guardar.
- **Solo guarda `ReadingRecorder`**, que envuelve `cachedStatus` y `forceRefresh` y nunca cambia su resultado. **El ticket (`historyTicket`) se pide antes de la petición** y se comprueba bajo el `Mutex`:
  activar, apagar, borrar, cambiar de coche o de usuario y cerrar sesión suben `historyEpoch`, y esa lectura ya no se guarda. No pedirlo más tarde.
- **De quién es**: `SessionManager` calcula una marca de usuario y coche. Si no casa, cuenta como ausente y se borra; si no se puede borrar, `HistoryView.NotErased` («Reintentar el borrado»).
  Usuario o entrada que no se pueden leer: la app ni escribe ni borra por su cuenta («Borrar historial» sí borra una ilegible, y una dañada la quita el almacén); si es el usuario, además, el login da `StorageUnavailable`. `storedEntries()` se consulta siempre **después** de `get`.
- **Un dato guardado nunca es un estado leído**: no entra en `_status`, ni en anillos, coche, avisos o «Forzar lectura». Inicio solo recibe `savingMode` y `lastSavedAt`; los valores, solo «Evolución»
  (`HomeSection.HISTORY`, ventana segura, Atrás a Inicio). Ajustes enseña el número de días.
- **Tras borrar la entrada** (cambiar de coche, otro usuario, cerrar sesión), Inicio vuelve a preguntar. «Borrar historial» conserva el interruptor como estaba.
- **`HistoryFormat`** (puro): una barra por día o mes, haya o no lectura; distingue «sin lectura» de «la lectura no trae este dato». Sin medias ni tendencias. Si el cuentakilómetros baja en el
  periodo, ni total ni gráfica. **Hueco**: una lectura mala que no provoque una bajada (primera y baja, o última y alta) da un total falso; no se detecta, y el resumen solo advierte de que puede pasar.
- **Reglas sobre fuentes**: `WiringRulesTest.historyHasOneWriter` (quién lee y quién escribe) y `savedReadingIsNotStatus` (`VehicleStatus(` y `BatterySnapshot(` solo se construyen en su sitio);
  `overviewShowsOnlyStatus` vigila también `HistoryCards.kt` y prohíbe la serie y sus tipos. **En los ficheros de Inicio no puede aparecer `.history`**, ni en un import o un `R.string`: de ahí
  el paquete `readings` y los textos `saved_…`. Ampliadas: `coreIsNotExposed`, `sessionIsNotExposed`, `viewModelsArePure` y `fieldNamesCannotLeave`.
- **`toString` sin valores, fechas ni marca** en todos los tipos nuevos.
- **No verificado** (Q-T38, pendiente): en un móvil, nada. Aspecto en los dos temas, ventana segura y miniatura de «Evolución», TalkBack, letra al 200 %, longitud de la tarjeta de Inicio y tiempo de cifrado.
- **Medido en CI** ([run 51431171800](https://github.com/techtsantana/kia-connect-android/actions/runs/51431171800)): 738 tests, 0 fallos; lint 0 errores y 7 avisos.

### Pruebas reales

Qué confirmó cada una (Q-T1, Q-T9, Q-T20, Q-T21, Q-T27, Q-T29, Q-T30 y Q-T10), con su procedimiento, y lo que sigue sin verificar: tabla de
[`docs/desarrollo.md`](docs/desarrollo.md#pruebas-en-un-móvil-real). **Pendientes: Q-T36 (#36), Q-T37 (#37) y Q-T38 (#38).** Al terminar una, se actualizan esa tabla, el ADR y la sección de aquí.

Reglas de toda prueba en el móvil:

- Es de Tomás, con el APK release de `main` (nunca el debug), instalado **encima**, sin desinstalar, sin borrar datos y sin «Forzar lectura».
- No reinstalar para «resetear»: borra la sesión y el historial, y pone a cero el contador de ADR-0005. Un paso cada vez, y parar ante un código de límite.
- **Un solo intento de login** si sale esa pantalla. El perfil, solo por «Abrir fichero…», y el fichero nunca en el repo, un worktree ni el scratchpad.
- En la issue, solo «bien / mal», el paso y la pantalla: ni capturas, ni valores del coche, ni coordenadas; de los campos sin interpretar (#36), solo si hay y cuántos, nunca sus nombres; de viajes y consumo (#37), ni cifras ni qué datos llegan; del historial (#38), tampoco fechas. Antes de probar capturas, pausar la copia de fotos en la nube.
- Si la app **se cierra al abrir Inicio**: reabrir **una sola vez** (debe salir la silueta 2D por la marca de arranque), anotar «cierre» y no usar «Volver a probar el
  coche en 3D» hasta la revisión.
- Al terminar, dejar la letra al 100 %, TalkBack apagado y las animaciones activadas.

### Reglas de gitleaks (`.gitleaks.toml`)

Extiende las reglas por defecto y añade cinco por forma, para los valores del perfil de firma:
`kia-signing-profile-field`, `kia-fingerprint-triplet`, `kia-stamp-key-base64`, `kia-uuid-literal` y
`kia-signing-profile-text-field`. Las listas blancas solo admiten prefijos sintéticos (`TEST`/`test`, `VEVTV`,
`https://test.invalid/`), el UUID ficticio y el triplete con los tres elementos `TEST…`; ni exclusiones en línea ni
fichero de huellas ignoradas. Si una regla marca un valor de un test, se cambia el valor, no la regla. No cubren
`cciClientVersion`, `cciClientOsCode`, `cciClientOsVersion`, `cciDeviceModel` ni `cciNotificationProvider`: dependen de
la revisión. `.github/scripts/gitleaks-canary.sh` (paso «Reglas propias de gitleaks (canario)» del job `secrets-scan`)
genera muestras y exige que cada regla las detecte y que un fichero negativo no dé hallazgos; solo se ha ejecutado en CI.

Formas que cubren las reglas con nombre de campo: `nombre = "…"`, `nombre: Tipo = "…"` y `"nombre": "…"`. **No cubren**
`"campo" to "…"`, textos `"""…"""`, `X: Final[str] = …` ni YAML sin comillas. Las reglas de UUID (`kia-uuid-literal`) y del
triplete (`kia-fingerprint-triplet`) **no dependen del nombre del campo**.

### Tests

- #4: `AesGcmCipherTest`, `DataStoreSecureStoreTest`, `AccountSecretsTest`, `NoLoggingInMainSourcesTest` (falla ante
  `android.util.Log`, `println`, `print(`, `System.out|err`, `printStackTrace`, `Timber` en `src/main`) y
  `BackupRulesTest` (manifiesto y reglas de backup; el único permiso es `INTERNET`); usan la propiedad `kia.mainDir`,
  fijada en `app/build.gradle.kts` junto a `kia.fixturesDir`.
- #6, `core/`: `NetworkSecurityConfigTest`, `NoInsecureNetworkInMainSourcesTest`, `SingleSecureStoreTest`.
- #6, `core/auth/`: `SigningProfileParserTest`, `CciFingerprintTest`, `CcapiStampTest`, `PasswordCipherTest`,
  `CciResponseParserTest`, `SignInRedirectTest`, `TokenSetCodecTest`, `AuthErrorTest`, `LoginThrottleTest`,
  `SessionManagerTest` (con `FakeAuthApi`).
- #6, `data/net/`: `KiaAuthApiTest`, `KiaHttpClientFactoryTest`, `InMemoryCookieJarTest` y `LoginFlowTest` (de extremo a
  extremo con `KiaMockServers`, tres MockWebServer).
- #7, `core/budget/`: `BudgetCalendarTest`, `RequestBudgetTest`, `ForceRefreshGuardTest` (con `InMemoryLimitsStore`).
  `core/read/`: `VehicleReaderTest` (con `FakeReadApi`). `core/api/`: `TripStatsMapperTest` y ampliaciones de
  `KiaResponseParserTest`. `core/`: `WiringRulesTest` (cableado del presupuesto, sin segundo plano).
  `data/budget/`: `DataStoreLimitsStoreTest`. `data/net/`: `KiaReadApiTest` y `ReadFlowTest` (de extremo a extremo).
- #8, `ui/`: `FakeAppGateway`, `MainDispatcherRule`, `RouteScopesTest`, `AppViewModelTest`; `ui/login/`:
  `LoginViewModelTest`; `ui/profile/`: `ProfileImportViewModelTest`, `BoundedTextReaderTest`; `ui/vehicles/`:
  `VehiclesViewModelTest`. `core/read/`: `SelectedVehicleCodecTest`. `core/`: `UiRulesTest` y ampliación de `WiringRulesTest`.
  Ampliados: `SessionManagerTest`, `KiaAuthApiTest`, `KiaResponseParserTest`, `DataStoreSecureStoreTest`
  (`entriesAreTheClosedSet`) y `AccountSecretsTest`. Último run verde de #8 (373 tests, 0 fallos):
  https://github.com/techtsantana/kia-connect-android/actions/runs/50479310206
- #9: `core/RawJsonRedactorTest`; `ui/home/`: `StatusFormatTest`, `TripsFormatTest`, `BudgetFormatTest`, `ForcePreviewTest`,
  `GeoUriTest` y `VehicleDataViewModelTest`. Ampliados: `FakeAppGateway`, `AppViewModelTest` (`FLAG_SECURE` por sección, M1),
  `UiRulesTest` y `WiringRulesTest`. Último run verde (418 tests, 0 fallos; lint sin errores; permisos y componentes del
  manifiesto sin cambios) sobre el código de `7e1df43`:
  https://github.com/techtsantana/kia-connect-android/actions/runs/50529017837
- #20: `core/api/StatusCodesTest` (nuevo) y fixture `carstatus_latest_no_ccs2.json`; ampliados `Ccs2StatusMapperTest`,
  `ui/home/StatusFormatTest`, `BudgetFormatTest` (`visitLine`) y `VehicleDataViewModelTest` (`visitUsed`). Último run verde
  (433 tests, 0 fallos; lint sin errores) sobre el código de `4bd5d4d`:
  https://github.com/techtsantana/kia-connect-android/actions/runs/50644485081
- #21 (PR A), `ui/`: `AppViewModelTest` (ampliado: `HomeTab`, Atrás a la sección padre), `ui/home/DashboardFormatTest` y
  `CarDiagramTest` (nuevos), `ui/theme/AppColorsTest` (nuevo); ampliados `StatusFormatTest` (`blocksHaveKinds`) y
  `VehicleDataViewModelTest` (`overviewMakesNoReadRequests`, `readStatusFromOverviewLoadsOnce`); `core/UiRulesTest` con las tres
  reglas nuevas. Último run verde (469 tests, 0 fallos; lint sin errores; permisos y componentes del manifiesto sin cambios)
  sobre el código de `4ccfe27`: https://github.com/techtsantana/kia-connect-android/actions/runs/50775783634
- #27, `ui/theme/`: `AppLayoutTest` (nuevo), `AppColorsTest` (ampliado); `ui/home/`: `CarSceneModelTest`, `CarSceneSupportTest` y
  `CarModelGlbTest` (nuevos), `DashboardFormatTest` y `CarDiagramTest` ampliados; `core/`: `CarModelScriptRulesTest` (nuevo) y las
  reglas de «Rediseño v2 (#27)» en `UiRulesTest`. Último run verde (540 tests, 0 fallos; lint 0 errores y 7 avisos; permisos y
  componentes del manifiesto sin cambios) sobre el código de `12a074a`:
  https://github.com/techtsantana/kia-connect-android/actions/runs/50887788673
- #29: `ui/home/LevelBandsTest` (nuevo); ampliados `DashboardFormatTest`, `BudgetFormatTest` (`remainingFractionAndBand`),
  `ui/theme/AppColorsTest` (contraste sobre los 9 fondos reales y de los arcos) y `core/UiRulesTest` (tres reglas nuevas; dos de ellas
  fallan sobre el código de la base, run 50913899838). Último run verde (566 tests, 0 fallos; lint 0 errores y 7 avisos) sobre el
  código de `5de17f0`: https://github.com/techtsantana/kia-connect-android/actions/runs/50920035711
- #33: `LevelBandsTest` y `DashboardFormatTest` con los límites nuevos, cada frontera por los dos lados (también en millas y en `fuelAlert`).
  Último run verde (608 tests, 0 fallos; lint 0 errores y 7 avisos) sobre el código de `6e98db5`: https://github.com/techtsantana/kia-connect-android/actions/runs/51101251062
- #30: `ui/home/CarEnvironmentTest` (nuevo, 14 casos); ampliados `CarModelGlbTest` (geometría, límites, accesores y cajas), `CarSceneModelTest`
  (encuadre, óvalo, tintes y aspecto con lectura y sin ella), `DashboardFormatTest` (`carNoticeOnlyWithoutReading`),
  `ui/theme/AppColorsTest` y `core/UiRulesTest` (dos reglas nuevas). Último run verde (608 tests, 0 fallos; lint 0 errores y 7 avisos)
  sobre el código de `cdf7503`: https://github.com/techtsantana/kia-connect-android/actions/runs/51063600183
- #10: `ui/home/LicenseCatalogTest` (7 casos), `core/AppVersionTest` y `core/PublicDocsTest` (nuevos); ampliados `core/UiRulesTest` (`assetsAreClosed`,
  `nativeOwnersRetained`), `ui/AppViewModelTest` (`backFromLicensesGoesToSettings`) y `ui/home/VehicleDataViewModelTest` (`licensesMakesNoRequests`). Último run verde
  (622 tests, 0 fallos; lint 0 errores y 7 avisos) sobre el código de `c057a5d`: https://github.com/techtsantana/kia-connect-android/actions/runs/51117495306
- #36: `core/api/StatusPathTest`, `FieldVocabularyTest` y `UnusedFieldsTest`, `ui/home/UnusedFieldsFormatTest` y `VehicleDetailsFormatTest` (nuevos); ampliados `Ccs2StatusMapperTest`,
  `KiaResponseParserTest` (`vehicleDetailsAreNormalized`), `SelectedVehicleCodecTest` (v1, v2 y peor caso), `StatusFormatTest`, `AppViewModelTest`, `VehicleDataViewModelTest`
  (`unusedFieldsMakesNoRequests`) y `core/UiRulesTest`. Último run verde (654 tests, 0 fallos; lint 0 errores y 7 avisos) sobre el código de `761d6ad`:
  https://github.com/techtsantana/kia-connect-android/actions/runs/51190031102
- #37: `ui/home/TripsSummaryFormatTest` y `ConsumptionFormatTest` (nuevos), y las fixtures sintéticas `drvhistory_30d_periods.json` y `drvhistory_alltime_months.json`; ampliados
  `TripStatsMapperTest` (`monthlyDetail`), `TripsFormatTest` (`monthlyBlocks`), `ChartFormatTest` (`perMonthCharts`), `StatusFormatTest` (`economyRows`), `VehicleDataViewModelTest`
  (los `compare…` y `openedDaysFollowVisibleMonth`), `FakeAppGateway` y `core/UiRulesTest`. Último run verde (681 tests, 0 fallos; lint 0 errores y 7 avisos) sobre el código de `f3e95a0`:
  https://github.com/techtsantana/kia-connect-android/actions/runs/51199335706
- #38: `core/readings/ReadingRulesTest`, `ReadingHistoryCodecTest` y `ReadingRecorderTest`, y `ui/home/HistoryFormatTest` (nuevos); ampliados `SessionManagerTest`, `AccountSecretsTest`,
  `DataStoreSecureStoreTest` (`entriesAreTheClosedSet`), `AppViewModelTest`, `VehicleDataViewModelTest`, `DashboardFormatTest`, `FakeAppGateway`, `core/UiRulesTest` y `core/WiringRulesTest`.
  Último run verde (738 tests, 0 fallos; lint 0 errores y 7 avisos) sobre el código de `ac672d3`: https://github.com/techtsantana/kia-connect-android/actions/runs/51431171800
- #21 (PR B), `ui/`: `ui/home/ChartFormatTest` (12 casos) y `ui/theme/AppColorsTest` (`markerMeetsGraphicContrast`); `core/UiRulesTest`
  con `ChartFormat.kt` en `viewModelsArePure`. Último run verde (482 tests, 0 fallos; lint sin errores; permisos y
  componentes del manifiesto sin cambios) sobre el código de `6547dad`:
  https://github.com/techtsantana/kia-connect-android/actions/runs/50822840856

## Verificación

**En local no hay JDK 17 ni Android SDK: nada de Gradle se ejecuta en este equipo.** La verificación es el
workflow `APK Android` (`.github/workflows/android.yml`), que ejecuta `./gradlew testDebugUnitTest lintDebug
assembleDebug --stacktrace` y, en paralelo, un escaneo de secretos con gitleaks. Evidencia = URL del run:

```
gh run list -R techtsantana/kia-connect-android --workflow android.yml
gh pr checks <pr>
gh run list -R techtsantana/kia-connect-android --workflow release-apk.yml
```

Cualquier cambio de código Android se da por verificado solo con un run en verde; sin él, "no verificado".
Lo que sí se puede hacer en local: comprobaciones de git (`git ls-files --eol gradlew gradlew.bat`,
`git ls-files -s gradlew` debe dar `100755`) y `gitleaks git --redact --no-banner .`.

Con JDK 17 y Android SDK (p. ej. en otro equipo): `./gradlew testDebugUnitTest lintDebug assembleDebug`;
el APK sale en `app/build/outputs/apk/debug/app-debug.apk`. No verificado en este repo fuera de CI.

### Versiones (fuente: `app/build.gradle.kts`, `gradle/libs.versions.toml`)

| Qué | Valor | Nota |
|---|---|---|
| `compileSdk` | 37.1 (`release(37) { minorApiLevel = 1 }`) | Compose 1.13.1 (BOM 2026.12.00) exige compilar contra 37.1 o superior; `core-ktx` 1.20.0 pide al menos 37. La plataforma `android-37.1` ya viene en `ubuntu-latest`: no hay paso `sdkmanager` |
| `targetSdk` | 36 | Subir `compileSdk` no sube el `targetSdk` |
| `minSdk` | 26 | Android 8.0 |
| AGP / Kotlin | 9.5.3 / 2.4.21 | Kotlin integrado de AGP 9: no se usa `org.jetbrains.kotlin.android` |
| Gradle | 9.9.4 (wrapper con `distributionSha256Sum`) | Java 17 |
| Compose BOM | 2026.12.00 | |
| kotlinx-serialization-json | 1.13.0 | `implementation`, sin el plugin de compilador: solo el árbol `JsonElement`, no clases `@Serializable` |
| datastore-preferences | 1.3.0 | `implementation` (#4). Su `minCompileSdk` es 34. Trae `kotlinx-coroutines`, `okio`, `atomicfu` y un protobuf-lite reempaquetado (OSV no lo ve por coordenadas) |
| okhttp | 5.5.1 | `implementation` (#6). Resuelve a `okhttp-android`; sube `okio` a 3.18.1. Sin `logging-interceptor`. Test: `mockwebserver3` 5.5.1 |
| kotlinx-coroutines-core | 1.11.0 | `implementation` (#6), declarada explícita: sube la 1.9.0 que traía DataStore |
| lifecycle-viewmodel-compose, lifecycle-runtime-compose | 2.11.1 | `implementation` (#8), ambas con `lifecycleRuntimeKtx`. `minCompileSdk` 37, AGP mínimo 9.1.0. `ViewModel`, `viewModelScope` y `ViewModelStore` propio funcionan en tests JVM con `Dispatchers.setMain` (sin Robolectric) |
| kotlinx-coroutines-test | 1.11.0 | `testImplementation` (#8), misma versión que coroutines-core |
| `filament-android`, `gltfio-android` | 1.82.0 (Apache-2.0) | `implementation` (#27, ADR-0009). Primeras dependencias nativas propias; arrastran `androidx.annotation` 1.10.0 y `kotlin-stdlib`, sin permisos ni componentes. Huellas SHA-256 de los AAR fijadas en `verify-filament-aars.sh` y en `THIRD_PARTY_NOTICES.md`. Sin `filament-utils` ni SceneView |
| ABI y empaquetado | solo `arm64-v8a`, `useLegacyPackaging = true` | `app/build.gradle.kts` (#27, P4): nativas comprimidas, sin instalación en móviles de 32 bits |

Las versiones están fijadas en el catálogo y se actualizan a mano (no hay Dependabot todavía).

### Qué hace la CI (`.github/workflows/android.yml`)

Disparadores: push a `main`, `pull_request`, `workflow_dispatch`. `permissions: contents: read`, sin
secretos, acciones fijadas por SHA de commit, `persist-credentials: false` en ambos `checkout`.

- Job `build`: `wrapper-validation`, JDK 17 Temurin, `setup-gradle` (caché; escribe solo desde `main`),
  tests JVM + lint + APK debug, y un paso «Permisos del APK debug» que falla si el APK pide algo distinto de `INTERNET` y del
  permiso propio de `androidx.core`. Sube el APK como artefacto `kia-connect-debug-apk` (14 días) y, siempre,
  los informes de `app/build/reports/` como `informes` (7 días). La subida del APK se omite en PR de forks.
  Además, un paso «APK release de prueba (keystore efímero), firma y comprobación» (#5): `assembleRelease` sin
  firmar, keystore de usar y tirar creado en el runner, `sign-release-apk.sh` y `verify-release-apk.sh`, y el
  autotest en negativo (rechaza el APK sin firmar y el debug). No sube nada.
  Antes, un paso «Componentes del manifiesto del APK debug» (#8, S4): con `aapt2` de Build-tools 37.0.0 imprime
  `Componente: <elemento> <nombre>` de cada `activity`, `activity-alias`, `service`, `receiver` y `provider` del manifiesto
  fusionado; no falla por el contenido, solo si no puede leerlo. Lista actual (igual antes y después de las dependencias de
  #8): `PreviewActivity` (de `ui-tooling`, solo debug), `MainActivity`, `InitializationProvider` y `ProfileInstallReceiver`.
  Un componente nuevo en esa lista es una señal para revisar.
  Desde #27, además: «Modelo del coche reproducible» (`python3 -I tools/car-model/generate_car_glb.py --check …`, antes de
  Gradle), «Grafo de dependencias release» (escribe `app/build/reports/dependencies-release.txt`, que sube con `informes`),
  «Módulos del APK release declarados» (#10: `verify-release-modules.sh` compara ese grafo con `.github/release-modules.txt`, con autotest en negativo),
  «Librerías nativas del APK debug» (y la misma comprobación sobre el APK release de prueba) con
  `.github/scripts/verify-native-libs.sh <apk> arm64-v8a` (falla ante otro ABI o un `.so` fuera de la lista cerrada de cuatro;
  `libfilament-jni.so` y `libgltfio-jni.so` son obligatorias) y «Huellas de Filament»
  (`.github/scripts/verify-filament-aars.sh`), **antes de «Subir APK debug»**.
- Job `secrets-scan`: gitleaks 8.30.1 (binario verificado por SHA-256) sobre todo el historial con
  `--config .gitleaks.toml`, y el canario de esas reglas; falla si encuentra algo.
- Lint: `abortOnError = true`. No hay tests instrumentados ni emulador en CI.

### Release firmado (`.github/workflows/release-apk.yml`, `APK release firmado`)

Decisión y consecuencias: [`docs/adr/0004-firma-del-apk-release.md`](docs/adr/0004-firma-del-apk-release.md).

- Solo `push` a `main` y `workflow_dispatch`; nunca `pull_request`. Los dos jobs llevan `if: github.ref ==
  'refs/heads/main'`. Misma política de acciones fijadas por SHA; añade `actions/download-artifact` v8.0.2.
- Job `build-unsigned`: sin secretos, `./gradlew assembleRelease`, artefacto intermedio `kia-connect-release-unsigned`
  (1 día) y su SHA-256 como salida. Desde #27, el paso «Huellas de Filament y librerías nativas» (los dos scripts de arriba,
  sobre el APK sin firmar) va **antes de «Subir APK sin firmar (intermedio)»**: si falla, no hay artefacto que firmar. Pasó en
  `main` en el [run 51085987094](https://github.com/techtsantana/kia-connect-android/actions/runs/51085987094) (`639e325`).
- Job `sign`: **sin Gradle**; `environment: release` (rama `main` + revisor obligatorio: Tomás). Falla con «Faltan
  secretos de firma» si no existen `KIA_RELEASE_KEYSTORE_BASE64` y `KIA_RELEASE_STORE_PASSWORD` (secretos del
  environment, nunca valores aquí). Comprueba el SHA-256, `zipalign`, `apksigner sign`, comprobación con `apksigner`,
  `aapt2` y `zipalign` de Build-tools 37.0.0, y sube `kia-connect-release-apk` (30 días). Borra el keystore con
  `if: always()`.
- `build.gradle.kts`: `release` con `isDebuggable = false`, sin firma y con R8 apagado (`isMinifyEnabled` y
  `isShrinkResources` en `false`); Gradle no lee secretos ni variables `KIA_RELEASE_*`.
- **Regla: ningún agente aprueba un despliegue del environment `release`**, ni por la web ni por la API
  (`pending_deployments`). Solo Tomás, y solo de commits que reconozca.
- La clave es de Tomás y su copia de seguridad también; perderla obliga a desinstalar la app. Creación del
  environment, keystore y secretos: plan de #5, apartado «Lo que hace Tomás».
- Desde #10, `verify-release-apk.sh` imprime también la versión (`Versión: 0.1.0 (100)`), sin que sea motivo de fallo. Visto en `main` en el [run 51172949786](https://github.com/techtsantana/kia-connect-android/actions/runs/51172949786) (`db0552b`).
- **Verificado en `main`** ([run 51107114338](https://github.com/techtsantana/kia-connect-android/actions/runs/51107114338), `bd72efd`): el job `sign`
  terminó en verde con el keystore del environment, con la firma, la alineación y el «no depurable» comprobados y la huella del
  certificado del APK igual a la del keystore. Antes de un merge solo se prueba el mismo camino con keystore efímero en `APK Android`.

## Distribución del APK (reglas)

1. **Solo se instalan APK de runs sobre `main` o ramas propias, nunca de PR de forks.** Los artefactos de un
   repo público los puede descargar cualquiera con sesión en GitHub, y un fork puede editar el workflow.
2. **Con la cuenta real de Kia solo se usa un APK no depurable** (#5, decisión P9 = a): el artefacto
   `kia-connect-release-apk` de un run de `APK release firmado` sobre `main`, con el SHA-256 del fichero igual al
   `SHA-256 del APK` del resumen del run y la huella del certificado igual a la del keystore de Tomás. El APK debug
   es `debuggable`: con acceso ADB se puede ejecutar código en el proceso y usar la clave del Keystore.
3. Desinstalar el debug antes de la primera instalación del release (firma distinta) y nunca instalar el debug
   encima. El release se instala siempre encima del anterior, y **no se vuelve a un APK con `versionCode` menor**: obliga a desinstalar.
4. **La release de GitHub no lleva APK** (ADR-0011) y los artefactos de Actions no se ofrecen como descarga: son para las pruebas de Tomás. Cómo se
   publica y la huella esperada del certificado: [`docs/publicar-version.md`](docs/publicar-version.md).

## Datos sensibles (reglas para el código que llegue)

- **Logs**: nunca VIN completo, coordenadas, tokens, contraseña, device id, ids de vehículo/usuario, email,
  `code` OAuth ni cuerpos de respuesta. Todo pasa por `core/Redactor` (`vin`, `coordinates`, `secret`, `id`,
  `email`). Sin interceptor de log HTTP en v1.
- **Pantallas** (#8, ver «Interfaz (`ui/`)»): la contraseña y el texto del perfil no entran en estado restaurable ni en
  estados de ViewModel; `FLAG_SECURE` en login, importación y las secciones de ubicación, viajes, estadísticas y vista en crudo (#9), campos sin interpretar (#36, solo nombres filtrados) y «Evolución» (#38); la vista en crudo siempre redactada; el portapapeles se borra tras leerlo; el vehículo
  elegido se guarda cifrado y sin VIN; ningún enlace ni navegador.
- **Almacenamiento** (implementado en #4, ver «Almacén de secretos»): secretos cifrados con AES-256-GCM, clave en
  `AndroidKeyStore`, ciphertext en DataStore. No `EncryptedSharedPreferences`. Sin `android.util.Log`, `println` ni
  `printStackTrace` en `src/main`, en debug ni en release (lo vigila `NoLoggingInMainSourcesTest`). Del coche solo van a disco, cifrados, la ficha mínima del vehículo elegido (`SELECTED_VEHICLE`, sin VIN; desde #36, con el año del modelo y la fecha de alta) y, si se acepta, el historial de lecturas (`READING_HISTORY`, #38). Backup desactivado
  (`allowBackup="false"` + reglas de extracción en `app/src/main/res/xml/`).
- **Fixtures**: sintéticas o anonimizadas (VIN ficticio tipo `TESTVIN0000001234`, UUID inventados,
  coordenadas `0.0`). Una captura real sin anonimizar nunca entra en un worktree ni en un commit.
- **Valores que identifican a la app oficial de Kia** (claves, piezas de firma, identificadores de app): no van
  al repo, ni a issues, PR, ADR o este fichero, ni siquiera truncados con más detalle del necesario.
  P1 = A (decidido el 2026-12-16, #1): el usuario importa un perfil de firma en la app y se guarda cifrado en
  `SecureStore` (`SIGNING_PROFILE`); nunca en el repo ni en el APK. La validación del perfil la hace
  `SigningProfileParser` (#6); la pantalla de importación es de #8 (`ui/profile/`).
- **`request_limits`** (#7) y la marca de arranque `car3d_pending` (#27, fichero vacío en `noBackupFilesDir`): los **dos únicos** ficheros que **no** van cifrados, a propósito (`request_limits`: contadores y marcas de tiempo, sin datos del
  coche ni de la cuenta, ADR-0005; la marca: vacía, ADR-0009). Fuera del backup. No añadir ahí nada que sea secreto o dato personal.
- **Datos del coche** (estado, ubicación, viajes, estadísticas): solo en memoria del llamante, salvo los cuatro del historial (#38, ADR-0013); en el lector solo un
  `BatterySnapshot` (nivel, avisos y hora). Los `toString` de esos modelos van redactados (S11) y `ParkLocation.raw` solo
  lleva el objeto de ubicación (S10).
- **Errores**: ninguna excepción propia incluye cuerpo de respuesta ni cabeceras en `message`/`toString()`
  (los informes de CI son públicos).
- **Red** (#6): solo HTTPS con las anclas del sistema, sin interceptor de log, sin `TrustManager` ni `HostnameVerifier`
  propios (lo vigilan `NetworkSecurityConfigTest` y `NoInsecureNetworkInMainSourcesTest`). Ningún error ni mensaje lleva
  cuerpo, cabeceras, tokens ni el valor de un campo del perfil (`AuthErrorTest`, `SigningProfileParserTest`).
- Sin analítica, sin crash reporting. Único permiso: `INTERNET` (`BackupRulesTest.onlyInternetPermission`).

Las reglas de este apartado resumen la sección C del plan de la v1 (#1). Con código y tests JVM hoy:
`Redactor`, `allowBackup` y reglas de backup (`BackupRulesTest`), en `core/api/` los errores sin cuerpo y las
fixtures sintéticas (#3), el almacén cifrado, la política de contraseña «solo si recordar» y la ausencia de logs
en `src/main` (#4), la red segura, la validación del perfil, los vectores de firma y Stamp, y los errores sin datos (#6), y el presupuesto, el cupo de forzadas y los `toString` sin datos de conducción (#7), y la lógica de las pantallas, la ficha del vehículo y las reglas sobre fuentes de la UI (#8), y el redactor del JSON en crudo, las secciones de datos y las reglas de `geo:` (#9), y el contraste del tema, los formateadores de Inicio y las reglas sobre iconos y transiciones (#21). **Confirmado en dispositivo en Q-T1 (#8)**: `AndroidKeystoreKeyProvider` y `SecureStoreFactory` (reapertura sin carga) y el login de la región 1. **No verificado en dispositivo**: el comportamiento de `setUnlockedDeviceRequired` con el móvil bloqueado y lo que las pruebas manuales no anotaron (no hay emulador ni tests instrumentados en CI; ver «Pruebas reales»). **Contra Kia**: las lecturas responden (Q-T9, Q-T20); **sin verificar**, la lectura forzada, las unidades, la cuota, la hora de reinicio, la renovación de la sesión y cuánto dura el refresh token CCI.

## Marcha atrás

No se despliega nada. Revertir = un PR con `git revert -m 1 <merge-commit>` sobre `main` (nunca push directo), **con un `versionCode` mayor que el
instalado**. Retirar una release: «Marcha atrás» de [`docs/publicar-version.md`](docs/publicar-version.md).
Señal de problema: el workflow `APK Android` en rojo en `main`, o un APK que no instala o no abre.

## Todavía no existe

Copiar la vista en crudo, mapa embebido (descartado en #21), órdenes remotas (#23), interruptor de tema en la app, lectura forzada de vehículos sin CCS2 (`GET …/status` en formato antiguo, con su mapper; fuera de alcance de #7 y #20, #24) y `GET …/location` (fuera de alcance de #7), caché en disco del resto de datos del coche (ubicación, viajes, estado completo), exportar el historial o tenerlo de varios coches, trabajo en segundo plano, desglose del contador por tipo de petición, lectura de todos los días de un mes de una vez (descartada en #37), consumo por distancia, escalones de presión de neumáticos y de consumo (falta una referencia del coche), instalación en móviles de 32 bits (solo `arm64-v8a`), emulador o tests instrumentados para el motor 3D, carrocería según el coche (desde #30 es siempre un SUV genérico), color del coche elegible, color en la ficha del coche (hasta donde se sabe, solo llega un código sin tabla), datos de la batería de tracción y la carga (#39), puertas que se abren animadas, tests de UI de Compose (ADR-0006) e instrumentados, *certificate pinning*, APK en las releases y workflow de publicación (descartados en ADR-0011), licencias accesibles antes de iniciar sesión, aviso privado de vulnerabilidades, R8 en release, Dependabot,
`gradle/verification-metadata.xml` (incluidas kotlinx-serialization y Filament: de Filament solo hay huellas por CI). El secret scanning y la push protection de GitHub sí están activados.
