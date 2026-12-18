# AGENTS.md — kia-connect-android

Actualizado: 2026-12-18

App Android nativa (Kotlin + Jetpack Compose) de **solo lectura** para ver datos de un Kia vía la API no
oficial de Kia Connect Europa. Repo público. Estado: esqueleto (#2), parseo de respuestas (#3), almacén cifrado de secretos (#4), build release no depurable firmada en CI (#5) y login con renovación de token (#6) y lectura con presupuesto diario de peticiones (#7): una pantalla
placeholder y un único permiso (`INTERNET`). Existen parser, almacén, login (`AppContainer.session`) y lector (`AppContainer.reader`, `budget`), pero **ninguna pantalla los llama todavía** y ni el login ni las lecturas se han probado contra Kia (solo MockWebServer y vectores sintéticos): la primera prueba real es la de #8. Decisión de stack y build: [`docs/adr/0001-stack-y-build.md`](docs/adr/0001-stack-y-build.md).

## Estructura y capas

Módulo único `:app`, paquete `io.github.techtsantana.kiaconnect` (`app/src/main/java/...`).

| Paquete | Qué es | Regla |
|---|---|---|
| `core/` | Kotlin puro (`Redactor`) | Sin `android.*`: debe poder testearse en JVM |
| `core/api/` | Parseo de respuestas de Kia (#3, #7): `KiaResponseParser` (`parseVehicles`, `parseCarStatus`, ubicación, viajes de mes y día, estadísticas de conducción y sobre del despertar), modelos `Vehicle`, `VehicleStatus` y `TripModels.kt` (`ParkLocation`, `MonthTrips`, `DayTrips`, `DrivingHistory`…), `ApiResult`/`ApiError`, y los internos `Ccs2StatusMapper`, `TripStatsMapper` y `JsonPaths` | Kotlin puro, sin red. Ver «Parseo de la API» |
| `core/secure/` | Almacén cifrado (#4): `SecureStore`/`SecureEntry` (conjunto cerrado de entradas), `AesGcmCipher` + `DecryptResult`, `KeyProvider`, `AccountSecrets` (política de la cuenta) | Kotlin puro (`javax.crypto` sí, `android.*` no). Ver «Almacén de secretos» |
| `data/secure/` | `DataStoreSecureStore` (sin `android.*`, se prueba en JVM), `AndroidKeystoreKeyProvider` y `SecureStoreFactory` | `android.*` solo en el proveedor y la fábrica |
| `core/auth/` | Login y sesión (#6): `SessionManager` (`login`, `accessGrant`, `onAccessRejected`, `logout`, `importSigningProfile`, `forgetPassword`, `state`), `AuthApi`, `SigningProfile`/`SigningProfileParser`, `CciFingerprint`, `CcapiStamp`, `PasswordCipher`, `CciResponseParser`, `SignInRedirect`, `TokenSet`/`TokenSetCodec`, `AuthResult`/`AuthError`, `LoginThrottle`, `RequestGate` | Kotlin puro (`javax.crypto` sí, `android.*` no). Único import de OkHttp: `HttpUrl` en `SignInRedirect`. Ver «Autenticación y red» |
| `core/budget/` | Presupuesto (#7): `RequestBudget` (implementa `RequestGate`; `tryAcquire`, `reportRateLimited`, `isBlocked`, `status`, `setDailyLimit`), `ForceRefreshGuard` (cupo de lecturas forzadas, `Battery12VPolicy`, `PrepaidPermit`), `LimitsRules`, `LimitsState`/`LimitsStore`, `BudgetCalendar` | Kotlin puro, sin `android.*` ni OkHttp. Ver «Presupuesto y lectura» |
| `core/read/` | `VehicleReader` (`vehicles`, `cachedStatus`, `parkLocation`, `monthTrips`, `dayTrips`, `drivingHistory`, `forceRefresh`, `cancelAllAndForget`), `ReadApi`/`CallOutcome`, `ReadResult`/`ReadError` | Kotlin puro; solo usa tipos de `core/api`, `core/auth` y `core/budget` |
| `data/budget/` | `DataStoreLimitsStore` (sin `android.*`, se prueba en JVM) y `LimitsStoreFactory` | `android.*` solo en la fábrica, que solo llama `AppContainer` |
| `data/net/` | `KiaAuthApi` (implementa `AuthApi`), `KiaReadApi` (implementa `ReadApi`), `KiaEuEndpoints`, `KiaHttpClientFactory`, `InMemoryCookieJar`, `CallAwait` | OkHttp, sin `android.*`; se prueba en JVM con MockWebServer |
| `AppContainer.kt` / `KiaConnectApp.kt` | Instancia única de `SecureStore` y de `RequestBudget` por proceso y cableado; expone `session`, `budget`, `reader` y `logout()` | `SecureStoreFactory.create` solo se llama aquí (`SingleSecureStoreTest`) |
| `ui/` | Compose (`PlaceholderScreen`, `ui/theme/Theme.kt`) | |
| `MainActivity.kt` | Punto de entrada | |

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
- `SecureEntry` es un conjunto cerrado (`USERNAME`, `PASSWORD`, `SESSION_TOKENS`, `DEVICE_ID`, `SIGNING_PROFILE`): los
  tokens CCI y CCS van juntos en `SESSION_TOKENS` (JSON con `v`, `TokenSetCodec`), ver
  [ADR-0002](docs/adr/0002-region-y-secretos-de-kia.md). Los datos del coche no entran. Añadir una entrada exige actualizar
  `entriesAreTheClosedSet`.
- Código `suspend` (`DataStoreSecureStore`, `AccountSecrets`): solo se captura `IOException` y la excepción privada
  de aborto de `getOrPut`; nunca `catch (Exception|Throwable)` ni `runCatching` (tragarían la `CancellationException`).
  `catch (Exception)` solo en `AesGcmCipher` y `AndroidKeystoreKeyProvider`. Ningún `catch` guarda ni imprime la excepción.
- `AndroidKeystoreKeyProvider` genera la clave solo si el alias no existe; con alias presente y fallo, propaga y no
  regenera. Ninguna clave de software ni `SoftwareKeyProvider`/`InMemoryPreferencesDataStore` en `src/main` (son de test).
- `AccountSecrets`: la contraseña solo se guarda con «recordar» (`saveLogin(..., rememberPassword)`);
  `logout()` borra entradas y clave; `deviceId()` es un UUID aleatorio, no derivado del hardware.
- Pendientes de #4, resueltos en #6: una sola instancia de `SecureStore` por proceso (`AppContainer`,
  `SingleSecureStoreTest`) y `logout()` que sube una época, cancela y espera lo que haya en marcha y borra bajo el
  `Mutex` de `SessionManager` (`SessionManagerTest`). **Sigue pendiente de #8** ofrecer «Cerrar sesión» cuando
  `SessionManager.state()` sea `Unreadable`.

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
  claves en `DataStoreLimitsStore`), fuera del backup y fuera de `logout()`. Un fichero ilegible = agotado hasta mañana.
  Los datos del coche siguen solo en memoria.
- Sin trabajo en segundo plano (`WiringRulesTest.noBackgroundWork`). `LimitsStoreFactory.create` solo se llama en
  `AppContainer` (`WiringRulesTest`).
- Tres ficheros nuevos derivan de hyundai_kia_connect_api (`125bf82`): `VehicleReader.kt`, `KiaReadApi.kt` y
  `TripStatsMapper.kt`, en `THIRD_PARTY_NOTICES.md`.
- **No verificado**: contra Kia real (cuota, hora de reinicio, formatos de viajes, `tripinfo`/`drvhistory` en ICE/HEV, que
  un 401 sobre el despertar no despierte el coche, H7), ni `LimitsStoreFactory` en dispositivo.

**Pendiente para #9:** pedir `cachedStatus` antes de ofrecer «Forzar lectura» (sin él, `BATTERY_UNKNOWN`) y mostrar en el
diálogo la antigüedad del dato de 12 V (con más de 24 h, `BATTERY_STALE`); mostrar «quedan N peticiones hoy»
(`budget.status()`), el bloqueo hasta mañana y el tope en Ajustes (`setDailyLimit`, 50..150).

**Pendiente para #8:**
- Primera prueba real con la cuenta, con el APK release de #5 (Q-T1); confirma o corrige las hipótesis del ADR-0005.
- S7: `AppContainer.session` es público y expone `logout()`. La UI debe usar `AppContainer.logout()` (cancela el lector y
  olvida lo de memoria antes de cerrar la sesión). Quitar `logout` de lo que ve la UI, o que `WiringRulesTest` falle ante
  `session.logout(` fuera de `AppContainer.kt`.
- Persistir el vehículo elegido: el lector recibe un `Vehicle`; si #8 solo guarda el id, habrá que listar vehículos al
  arrancar (una petición). Si el coche no informa de la 12 V, la salida es una decisión explícita de Tomás, no rebajar la guarda.
- Ofrecer «Cerrar sesión» cuando `state()` sea `Unreadable`. Además (S12): cancelar al llamante, por ejemplo salir de
  la pantalla de login, **no** deshace un login en marcha (corre en el scope propio de `SessionManager` y, con
  «recordar», guarda contraseña y tokens): «Cancelar» no basta, la UI debe ofrecer «Cerrar sesión».
- Con `SIGNING_PROFILE` presente pero ilegible (clave no disponible), `SessionManager.loadProfile` da
  `SigningProfileMissing` («Falta el perfil de firma») en lugar de `StorageUnavailable`: distinguirlo con
  `storedEntries()` para no engañar al usuario. Caso límite parecido: sin `DEVICE_ID` pero con `SESSION_TOKENS`,
  `accessGrant` da `StorageUnavailable` mientras `state()` da `SignedIn`.
- Importar el perfil y olvidar la contraseña **solo** con `SessionManager.importSigningProfile`/`forgetPassword`, nunca
  con `AccountSecrets` directo (`AppContainer` no lo expone).
- `FLAG_SECURE` en la pantalla de login, y no abrir nunca un `Location` o redirect en un navegador ni con un intent.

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
- Job `secrets-scan`: gitleaks 8.30.1 (binario verificado por SHA-256) sobre todo el historial con
  `--config .gitleaks.toml`, y el canario de esas reglas; falla si encuentra algo.
- Lint: `abortOnError = true`. No hay tests instrumentados ni emulador en CI.

### Release firmado (`.github/workflows/release-apk.yml`, `APK release firmado`)

Decisión y consecuencias: [`docs/adr/0004-firma-del-apk-release.md`](docs/adr/0004-firma-del-apk-release.md).

- Solo `push` a `main` y `workflow_dispatch`; nunca `pull_request`. Los dos jobs llevan `if: github.ref ==
  'refs/heads/main'`. Misma política de acciones fijadas por SHA; añade `actions/download-artifact` v8.0.2.
- Job `build-unsigned`: sin secretos, `./gradlew assembleRelease`, artefacto intermedio `kia-connect-release-unsigned`
  (1 día) y su SHA-256 como salida.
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
- **No verificado**: el job `sign` con la clave real (el workflow no se puede lanzar antes de estar en `main`); se
  verifica tras el merge con el primer run aprobado y la huella coincidente. Antes del merge solo está probado el
  mismo camino con keystore efímero en `APK Android`.

## Distribución del APK (reglas)

1. **Solo se instalan APK de runs sobre `main` o ramas propias, nunca de PR de forks.** Los artefactos de un
   repo público los puede descargar cualquiera con sesión en GitHub, y un fork puede editar el workflow.
2. **Con la cuenta real de Kia solo se usa un APK no depurable** (#5, decisión P9 = a): el artefacto
   `kia-connect-release-apk` de un run de `APK release firmado` sobre `main`, con el SHA-256 del fichero igual al
   `SHA-256 del APK` del resumen del run y la huella del certificado igual a la del keystore de Tomás. El APK debug
   es `debuggable`: con acceso ADB se puede ejecutar código en el proceso y usar la clave del Keystore.
3. Desinstalar el debug antes de la primera instalación del release (firma distinta) y nunca instalar el debug
   encima. Hasta #10, `versionCode = 1`: no verificado que Android reinstale encima con el mismo código.

## Datos sensibles (reglas para el código que llegue)

- **Logs**: nunca VIN completo, coordenadas, tokens, contraseña, device id, ids de vehículo/usuario, email,
  `code` OAuth ni cuerpos de respuesta. Todo pasa por `core/Redactor` (`vin`, `coordinates`, `secret`, `id`,
  `email`). Sin interceptor de log HTTP en v1.
- **Almacenamiento** (implementado en #4, ver «Almacén de secretos»): secretos cifrados con AES-256-GCM, clave en
  `AndroidKeyStore`, ciphertext en DataStore. No `EncryptedSharedPreferences`. Sin `android.util.Log`, `println` ni
  `printStackTrace` en `src/main`, en debug ni en release (lo vigila `NoLoggingInMainSourcesTest`). Los datos del coche no se guardan en disco en v1. Backup desactivado
  (`allowBackup="false"` + reglas de extracción en `app/src/main/res/xml/`).
- **Fixtures**: sintéticas o anonimizadas (VIN ficticio tipo `TESTVIN0000001234`, UUID inventados,
  coordenadas `0.0`). Una captura real sin anonimizar nunca entra en un worktree ni en un commit.
- **Valores extraídos de la app oficial de Kia** (claves, piezas de firma, identificadores de app): no van
  al repo, ni a issues, PR, ADR o este fichero, ni siquiera truncados con más detalle del necesario.
  P1 = A (decidido el 2026-12-16, #1): el usuario importa un perfil de firma en la app y se guarda cifrado en
  `SecureStore` (`SIGNING_PROFILE`); nunca en el repo ni en el APK. La validación del perfil la hace
  `SigningProfileParser` (#6); la pantalla de importación es de #8.
- **`request_limits`** (#7): único fichero que **no** va cifrado, a propósito (contadores y marcas de tiempo, sin datos del
  coche ni de la cuenta; ver ADR-0005). Fuera del backup. No añadir ahí nada que sea secreto o dato personal.
- **Datos del coche** (estado, ubicación, viajes, estadísticas): solo en memoria del llamante; en el lector solo un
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
en `src/main` (#4), la red segura, la validación del perfil, los vectores de firma y Stamp, y los errores sin datos (#6), y el presupuesto, el cupo de forzadas y los `toString` sin datos de conducción (#7). **No verificado en dispositivo**: `AndroidKeystoreKeyProvider` y `SecureStoreFactory` (no hay
emulador ni tests instrumentados en CI; la primera prueba real es la manual de #8 con el APK de #5, decisión Q-T1 de #6), ni el
comportamiento de `setUnlockedDeviceRequired` con el móvil bloqueado. **No verificado contra Kia**: todo el login (#6) y todas las lecturas (#7);
se ignora si hay captcha, cuánto dura el refresh token CCI y si las redirecciones de *authorize* se quedan en el IDP.

## Marcha atrás

No se despliega nada. Revertir = un PR con `git revert <merge-commit>` sobre `main` (nunca push directo).
Señal de problema: el workflow `APK Android` en rojo en `main`, o un APK que no instala o no abre.

## Todavía no existe

Pantallas que usen el login, el almacén y el lector (login, Ajustes, importar el perfil de firma, «Cerrar sesión»; #8; diálogo de lectura forzada y Ajustes del tope; #9), lectura forzada de vehículos sin CCS2 y `GET …/location` (fuera de alcance de #7), caché en disco de los datos del coche, trabajo en segundo plano, prueba real contra Kia, *certificate pinning*, Releases de GitHub y `versionCode` real (#10), R8 en release, tests instrumentados, Dependabot,
`gradle/verification-metadata.xml` (incluida la dependencia kotlinx-serialization), secret scanning/push protection de GitHub (configuración del repo).
