# Plan — #8 · Crear las pantallas de login y de selección de vehículo

Repo: `techtsantana/kia-connect-android` (público). Checkout `~\kia-connect-android`, `main` en `78cbe06` (#6 y #7
mergeadas). Issue #8: `enhancement`, `en-curso`, `prioridad:media`, «Parte de #1», sin comentarios. Rama propuesta:
`feat/8-pantallas-login`. Autor: planner. Estado: **implementado** (revisión 2 del plan, con las desviaciones del final).
Copia del documenter en `docs/superpowers/plans/2026-12-19-8-pantallas-login.md` (como en #6 y #7).

> **Revisión 2 (2026-12-19).** Incorpora la pasada 🛡plan (`security-feat-8-pantallas-login-plan.md` del scratchpad,
> CHANGES_REQUESTED: S1 importante, S2-S8 menores) y las decisiones de Tomás sobre QT8-1, QT8-2, QT8-3 y QT8-5.
> - S1: cada ruta tiene su `ViewModelStore`, y se vacía al cambiar de ruta y al cerrar sesión.
> - S2: el portapapeles se borra siempre que se ha leído.
> - S3: un login con otro usuario olvida el vehículo elegido.
> - S4: nuevo paso de CI que lista los componentes del manifiesto fusionado.
> - S5: la regla `noBrowser` se amplía y cubre también `res/`.
> - S6: `FLAG_SECURE` se decide en `AppViewModel` y se aplica en un solo efecto.
> - S7: tres precisiones en el procedimiento Q-T1.
> - S8: comprobado en las fuentes y **no aplicable**: Compose 1.13.1 no expone esa opción.
>
> El detalle está en «Respuesta a 🛡plan», al final.
>
> **Cambian**:
> - Decisiones 1, 4, 5, 7, 8 y 11;
> - Contrato: `SessionManager`, `AppViewModel` y `RouteScopes`, importación, pantallas, reglas y CI;
> - Ficheros: entran `.github/workflows/android.yml` y `main/ui/RouteScopes.kt`;
> - Pasos: el 1 es nuevo y el resto se renumeran, de 2 a 17;
> - CA10, CA16 y CA18, y CA21-CA24 son nuevos;
> - el procedimiento Q-T1;
> - las preguntas: QT8-1, QT8-2, QT8-3 y QT8-5 se cierran, y QT8-4 queda como recomendación.

> P1 = A: este plan no contiene ningún valor de la app oficial de Kia ni ningún host. Los hosts siguen solo en
> `KiaEuEndpoints.PRODUCTION`.

---

## Contexto

**Qué se pide (resumen propio).** Las primeras pantallas reales de la app, en Compose con ViewModel:

1. importar el perfil de firma (pegarlo o abrir un fichero);
2. login, con estados de carga y error y el aviso de consentimiento pendiente;
3. lista de vehículos con sus estados de carga, error y lista vacía, y el vehículo elegido guardado;
4. «Cerrar sesión» cuando el almacén no se puede leer.

Tests de ViewModel en JVM. Este PR también cierra los pendientes que #6 y #7 dejaron para #8, y describe la primera
prueba con la cuenta real (Q-T1). Coincide con el cuerpo de #8 y con la fila T6 del plan de la v1
(`docs/superpowers/plans/2026-12-16-1-v1-solo-lectura.md:117`). Hay una discrepancia, y se resuelve a favor de las
reglas posteriores: la fila T6 dice «enlace a la web de Kia», pero `AGENTS.md:158` prohíbe abrir un `Location` o una
redirección en un navegador, y P1/Q-T2 prohíben hosts fuera de `KiaEuEndpoints`. Decisión 6.

**El PR lleva `Refs #8`, no `Closes #8`** (QT8-5 = a). Tomás cierra #8 a mano cuando anota el resultado de la prueba
real, porque esa prueba solo es posible después del merge.

**Comprobado en el repo (lectura de código, no ejecutado):**

- La UI de hoy: `MainActivity.kt:11-20` pinta `PlaceholderScreen()`; `KiaConnectApp.kt` expone `container` (lazy).
  En `ui/` solo están `PlaceholderScreen.kt` y `theme/Theme.kt`. No hay ViewModel, navegación ni tests de UI.
- `AppContainer.kt`: `val session` (público), `val budget`, `val reader`, y `suspend fun logout()`, que primero llama a
  `reader.cancelAllAndForget()` y después a `session.logout()`. **S7 de #7**: hoy la UI podría llamar a
  `session.logout()` y saltarse el lector.
- `SessionManager` (`core/auth/SessionManager.kt`):
  - `state()` (`:55-60`) devuelve `SignedOut` / `SignedIn` / `Unreadable`.
  - `login(...)` (`:62-72`).
  - `importSigningProfile(json)` y `forgetPassword()` (`:108-130`), los dos bajo el Mutex.
  - `logout()` (`:95-106`) corre en `NonCancellable`.
  - `runExclusive` (`:138-151`) lanza la operación en el *scope* propio. Por eso cancelar al llamante **no** cancela el
    login (**S12**).
  - `fullLogin` (`:157-210`) guarda el usuario con `saveLogin` sin mirar si es otro (de ahí **S3**).
  - `loadProfile()` (`:300-306`): si `signingProfile()` es null da `SigningProfileMissing`, también cuando hay blob y no
    se puede descifrar (**M5**).
  - `grant()` (`:216-222`): con `SESSION_TOKENS` y sin `DEVICE_ID` da `StorageUnavailable`, mientras `state()` dice
    `SignedIn`.
- `AuthError` (`core/auth/AuthResult.kt:18-121`): cada error trae su `userMessage` en español y sin datos.
  `ConsentRequired` ya dice «entra una vez en su web o en su app».
- `KiaAuthApi.send()` (`data/net/KiaAuthApi.kt:279-291`) llama a `reportRateLimited()` ante un 429, pero devuelve
  `Sent.Received`. Solo el registro lo convierte en `RateLimited` (`:85`); los demás pasos acaban en
  `Unexpected(step, 429, …)` (lo confirma `KiaAuthApiTest.kt:374-383`).
- `ParkLocation.toString` (`core/api/TripModels.kt:12-15`) imprime `time=$time`.
- `VehicleReader.vehicles()` (`core/read/VehicleReader.kt:86-87`) hace una petición, con *single-flight*. El resto de
  métodos piden un `Vehicle` entero: `cachedStatus` usa `vehicleId`; `forceRefresh` usa `ccs2ProtocolSupport`.
- `Vehicle` (`core/api/Vehicle.kt:23-43`): `raw` es la entrada completa, VIN incluido. Su `toString` va redactado.
  `EngineType.fromTypeCode` es `internal`, así que se puede usar desde el mismo módulo.
- `SecureEntry` (`core/secure/SecureStore.kt:8-15`) es un conjunto cerrado de cinco entradas, vigilado por
  `DataStoreSecureStoreTest.entriesAreTheClosedSet` (`:163-174`). `DataStoreSecureStore.storedEntries` (`:107-116`)
  ignora las claves que no conoce y `clear()` (`:95-105`) las borra todas.
- `SigningProfileParser.MAX_CHARS = 8192` (`core/auth/SigningProfile.kt:90`).
- Tests: JUnit 4 con `runBlocking`; **no hay `kotlinx-coroutines-test`**. Los fakes bloquean con
  `CompletableDeferred` (`FakeAuthApi.kt:34-38`). La clave que falla se simula con `SoftwareKeyProvider.failing`
  (`SessionManagerTest.kt:361-372`). Las reglas sobre fuentes recorren `src/main` con `kia.mainDir`
  (`WiringRulesTest.kt:33-54`).
- CI: el paso «Permisos del APK debug» (`.github/workflows/android.yml:48-67`) solo lee `uses-permission` con `aapt2`
  de Build-tools 37.0.0. `noBackgroundWork` (`WiringRulesTest.kt:51-53`) lee el manifiesto **fuente**. Ninguno de los
  dos ve los componentes que las librerías añaden al manifiesto fusionado (S4).
- En `res/` solo aparece `http://` en las declaraciones `xmlns:android="http://schemas.android.com/apk/res/android"`
  de `drawable/ic_launcher_foreground.xml:3` y `mipmap-anydpi/ic_launcher.xml:2` (`grep -rn "http\|www\."`).
- El repo no tiene agentes propios: `.claude/` solo contiene `worktrees/`.

**Versiones y APIs leídas hoy de la fuente oficial** (descargadas al scratchpad, no al repo):

| Pieza | Versión | Fuente y dato |
|---|---|---|
| `androidx.lifecycle:lifecycle-viewmodel-compose` | **2.11.1** (última estable; 2.12.0 está en rc01) | `maven-metadata.xml` en dl.google.com. AAR `-android` 2.11.1: `minCompileSdk=37`, `minCompileMinorSdk=0`, AGP mínimo 9.1.0. Variante de *runtime*: `lifecycle-viewmodel` 2.11.1, `lifecycle-viewmodel-savedstate` 2.11.1, `lifecycle-runtime-compose` 2.11.1, compose `runtime`/`runtime-saveable`/`ui` 1.11.0 (el BOM los sube a 1.13.1) y `kotlinx-serialization-core` 1.7.3 (se resuelve a 1.13.0) |
| `androidx.lifecycle:lifecycle-runtime-compose` | **2.11.1** | El mismo `aar-metadata`, con `minCompileSdk=37`. Dependencias: `lifecycle-runtime` y `lifecycle-runtime-ktx` 2.11.1 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | **1.11.0** (1.12.0 está en rc01) | Maven Central, POM de `-jvm` 1.11.0: depende de `kotlinx-coroutines-core-jvm` 1.11.0 |
| `ViewModelStore` / `ViewModelProvider` | lifecycle-viewmodel 2.11.1 | Fuentes de `lifecycle-viewmodel-android-2.11.1`:<br>- `ViewModelProviderImpl.kt:48-49`: con la misma clave **devuelve la instancia existente**. Confirma S1.<br>- `ViewModelStore.kt:85-89`: `clear()` llama a `clear()` de cada ViewModel, que dispara `onCleared` y cancela `viewModelScope` |
| `OutlinedSecureTextField(state: TextFieldState, …)` | material3 1.5.0 | `SecureTextField.kt:296`. Teclado por defecto `KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)` (`:387-388`) |
| `BasicSecureTextField` | foundation 1.13.1 | `BasicSecureTextField.kt:185-202`: pone `contentType = ContentType.Password` y desactiva copiar y cortar |
| `rememberTextFieldState` | foundation 1.13.1 | `TextFieldState.kt:726-730`: usa **`rememberSaveable`**. Prohibido para la contraseña y el perfil |
| Opciones de IME (S8) | foundation y ui-text 1.13.1 | `EditorInfo.android.kt:40-182` solo añade `IME_FLAG_FORCE_ASCII`, `IME_FLAG_NO_ENTER_ACTION` e `IME_FLAG_NO_FULLSCREEN`. `PlatformImeOptions.android.kt:28` solo tiene `privateImeOptions: String?`. **No se puede pedir `IME_FLAG_NO_PERSONALIZED_LEARNING`** sin salir de Compose |
| `ContentType.Username`, `.Password`; `SemanticsPropertyReceiver.contentType` | ui 1.13.1 | `autofill/ContentType.kt:29-35`, `SemanticsProperties.kt:1195` |
| `LocalActivity`, `BackHandler`, `rememberLauncherForActivityResult` | activity-compose 1.13.0 | Ficheros en el jar de fuentes |

---

## Decisión

1. **Arquitectura de UI: Activity única, ViewModel por pantalla y un `AppViewModel` raíz que elige la pantalla
   (`AppRoute`). Sin librería de navegación.**
   - Son cinco pantallas: perfil, login, vehículos, la de inicio provisional y «no se puede leer».
   - Navigation Compose 2.8+ con rutas tipadas necesita el *plugin* de compilador de kotlinx-serialization, que el
     repo evita a propósito (`AGENTS.md:221`).
   - **Cada pantalla tiene su `ViewModelStore` (S1)**:
     - `AppViewModel` lleva un `RouteScopes` en Kotlin puro, que da un `ViewModelStoreOwner` nuevo cada vez que la ruta
       cambia y vacía (`ViewModelStore.clear()`) el de la ruta anterior;
     - `logout()` pasa siempre por `Loading`, así que vacía la pantalla en la que se pulsó;
     - `AppViewModel.onCleared()` vacía el actual;
     - los ViewModel de pantalla se crean con `viewModel(viewModelStoreOwner = screen.owner, …)`, nunca en el store de
       la Activity.

     Como `AppViewModel` sobrevive al giro del móvil, también sobrevive el store de la ruta: girar no repite la
     petición. Salir de la ruta sí borra la lista de vehículos y el estado del login.
2. **La UI solo ve una interfaz, `ui/AppGateway`**, que implementa `AppContainer`. **`AppContainer.session` pasa a ser
   `private`** (S7 de #7), y `WiringRulesTest` lo vigila. Los ViewModel se prueban con un `FakeAppGateway`.
3. **La contraseña no entra en el estado restaurable.**
   - Usuario y contraseña viven en `remember { TextFieldState() }` del *composable*, nunca en `rememberSaveable`,
     `rememberTextFieldState` ni `SavedStateHandle`. El ViewModel los recibe como argumentos de `submit()` y no los
     guarda en su estado.
   - Campo de contraseña: `OutlinedSecureTextField`.
   - Al salir de la pantalla, `clearText()` en los dos campos.
   - Coste aceptado: al girar el móvil se pierde lo escrito.
4. **`FLAG_SECURE` solo en las rutas `Login` e `ImportProfile`** (QT8-2, decidido por Tomás).
   - La decisión es un valor derivado de la ruta, `Screen.secureWindow` en `AppViewModel`, que se prueba en JVM (S6).
   - Se aplica en un **único** efecto, `SecureWindowEffect(enabled)` en `KiaConnectRoot`, que pone o quita la marca
     según el valor. No hay un efecto por pantalla, así que no depende del orden de los `DisposableEffect`.
   - El resto de la app sí admite capturas. #9 decidirá para la vista en crudo, la ubicación y los viajes; el auditor
     propone como mínimo esas tres.
5. **Autocompletado permitido.**
   - El campo de usuario lleva `ContentType.Username` y teclado de email sin autocorrección. El de contraseña,
     `ContentType.Password` (lo pone el campo seguro).
   - No se llama a `commit()` del autocompletado.
   - **S8, no aplicable**: Compose 1.13.1 no permite pedir al teclado que no aprenda el correo (ver la tabla de
     versiones). Queda como límite conocido; el usuario puede usar su gestor de contraseñas.
6. **Consentimiento pendiente sin enlace.** `AuthError.ConsentRequired` se muestra como un aviso propio, con el texto
   que ya trae, sin URL ni botón que abra nada. Una URL de la web de Kia sería un host fuera de `KiaEuEndpoints`
   (P1/Q-T2), y `AGENTS.md:158` prohíbe abrir URLs. `UiRulesTest.noBrowser`, ampliada con S5, lo vigila en el código y
   en `res/`.
7. **Importar el perfil, con dos fuentes y sin permisos nuevos**:
   - **«Abrir fichero…» (la vía recomendada)**: SAF con `ActivityResultContracts.OpenDocument`. MIME
     `application/json`, `text/plain` y `application/octet-stream`. Sin `takePersistableUriPermission`. Se leen como
     mucho `4 × MAX_CHARS` bytes en UTF-8 estricto y se quita el BOM.
   - **«Pegar del portapapeles»**:
     - el portapapeles **solo se lee al pulsar el botón**, nunca al volver a la pantalla, en `onResume` ni al componer;
     - se usa `ClipData.Item.text`, **nunca `coerceToText`**;
     - antes de `toString()` se compara la longitud del `CharSequence` con `MAX_CHARS`; si es mayor, da `TOO_LARGE`
       sin convertir el texto;
     - no hay campo de texto, así que el teclado no ve el JSON.
   - **Borrado del portapapeles (QT8-3 = sí, combinado con S2)**: se borra **siempre que se haya leído texto del clip**,
     salga bien o mal la importación (un perfil con un campo mal sigue llevando secretos). En API 28+ se usa
     `clearPrimaryClip()`; en 26-27 la pantalla pide al usuario que lo borre. En los dos casos hay un aviso en pantalla.
     **El historial del portapapeles del teclado no se borra**: la pantalla y `docs/perfil-de-firma.md` lo dicen y
     recomiendan «Abrir fichero…».
   - La validación es la de siempre: `AppGateway.importSigningProfile` → `SessionManager.importSigningProfile`.
8. **Vehículo elegido (QT8-1 = a, decidido por Tomás): una ficha mínima cifrada en `SecureEntry.SELECTED_VEHICLE`**
   (entrada nueva, `storageKey` `"selected_vehicle"`).
   - Contenido: JSON v1 con `vehicleId`, `nickname`, `vehicleName`, `typeCode` y `ccs2ProtocolSupport`. **Sin VIN, sin
     `raw`, sin `year` ni `regDate`.**
   - Escritura bajo el Mutex de `SessionManager` y con época. Se borra con «Cerrar sesión».
   - Al arrancar se reconstruye el `Vehicle` con `vin = null` y `raw` vacío. **Arrancar no hace ninguna petición.**
   - **`AppRoute.Home` solo guarda la versión mínima** (`SelectedVehicleCodec.minimal`), también justo después de
     elegir: el `Vehicle` completo de la lista (VIN y `raw`) no pasa al `AppViewModel` (S1).
   - **S3**: en `fullLogin`, bajo el Mutex, si el usuario guardado no es el que entra (comparación exacta, o guardado
     ilegible), se borra `SELECTED_VEHICLE` antes de guardar el nuevo usuario. Si es el mismo usuario (por ejemplo, tras
     `NEEDS_PASSWORD`), la selección se mantiene.
   - Motivo de la ficha mínima: `vehicleId` es un identificador sensible (§C.3) y no puede ir sin cifrar
     (`request_limits` está descartado por ADR-0005). Guardar solo el id costaría una petición en cada arranque en frío.
   - Opinión del auditor: (a), con S1 y S3 resueltos.
9. **«Cerrar sesión» es la salida de todo estado que no se puede leer**:
   - `SessionState.Unreadable` y `ProfileStatus.UNREADABLE` llevan a la pantalla `Unreadable`, con «Reintentar» y
     «Cerrar sesión».
   - Mientras el login está en marcha, la pantalla de login ofrece «Cerrar sesión» y **no** «Cancelar» (S12). Atrás
     muestra un diálogo que explica que el login sigue en marcha y que solo «Cerrar sesión» lo deshace, y que eso borra
     también el perfil de firma.
10. **Pendientes de núcleo que se cierran aquí** (cambios pequeños, cada uno con su test):
    - **M5**: `loadProfile` da `StorageUnavailable` si `SIGNING_PROFILE` está en `storedEntries()` y no se puede leer,
      o si `storedEntries()` es null. `state()` da `Unreadable` con `SESSION_TOKENS` y sin `DEVICE_ID`.
    - **429**: `KiaAuthApi.send()` convierte cualquier 429 en `Sent.Failed(AuthError.RateLimited)` después de
      `reportRateLimited()`. Según el auditor, además impide que un 429 en el refresh abra un re-login
      (`allowsRelogin(RateLimited) = false`).
    - **`ParkLocation.toString`**: `time=<redactado>` (`null` si es null).
11. **Tests**:
    - ViewModel en JVM con `kotlinx-coroutines-test` (`Dispatchers.setMain`).
    - **Sin Robolectric ni tests de UI de Compose**. Es la recomendación del planner, y el auditor la ve aceptable: no
      cubrirían lo que importa aquí, que es el Keystore real y el `FLAG_SECURE` real. QT8-4 no se le preguntó a Tomás.
    - Lo que no se ve en un ViewModel lo vigilan reglas sobre las fuentes (`UiRulesTest`), un paso de CI que lista los
      componentes del manifiesto fusionado (S4) y la prueba manual. Si se abre una issue para valorar tests de UI, lo
      decide el orquestador.

**Alternativas descartadas**

| Alternativa | Por qué no |
|---|---|
| Navigation Compose 2.x con rutas tipadas | Exige el *plugin* de serialización (evitado en el repo); con rutas `String` se pierde el tipado; para cinco pantallas sobra |
| `viewModel(key = "<ruta>")` en el store de la Activity (revisión 1) | El store solo se vacía al terminar la Activity, y la misma clave devuelve la misma instancia (`ViewModelProviderImpl.kt:48-49`). Los datos de la cuenta sobreviven a «Cerrar sesión» (S1) |
| `ViewModelStoreOwner` en `remember` del *composable* y `clear()` en `onDispose` | Al girar el móvil también se destruye: la lista de vehículos se volvería a pedir. `RouteScopes` vive en `AppViewModel` y no tiene ese problema |
| Clave con generación sin vaciar las anteriores | Acumula instancias viejas con sus datos (lo señala el auditor) |
| Un único ViewModel para toda la app | Tests más grandes y estado mezclado (credenciales junto a la lista de vehículos) |
| Seguir exponiendo `session` y vigilar solo con `WiringRulesTest` | Deja `logout()` de `SessionManager` a un *import* de distancia |
| Contraseña en el ViewModel o en `SavedStateHandle` | `SavedStateHandle` va al `Bundle` restaurable; el ViewModel la retendría en memoria más tiempo |
| `FLAG_SECURE` en toda la app | Impide al usuario capturar sus propios datos; Tomás eligió login e importación (QT8-2) |
| Un efecto `FLAG_SECURE` por pantalla (revisión 1) | Depende del orden de los `DisposableEffect` al pasar de una pantalla segura a otra (S6) |
| Campo de texto para pegar el JSON | El teclado ve el contenido |
| Leer el portapapeles con `coerceToText` | Si el clip es un URI, abre y lee un *stream* sin límite |
| Borrar el portapapeles solo si la importación sale bien (revisión 1) | Un perfil inválido también lleva secretos (S2) |
| Guardar solo `vehicleId` (QT8-1 b) | Una petición en cada arranque en frío; Tomás eligió (a) |
| Guardar el `Vehicle` entero (con `raw`) | `raw` lleva el VIN: no se minimiza |
| Vehículo en `request_limits` o en un DataStore sin cifrar | ADR-0005: ese fichero no admite identificadores ni datos personales |
| Enlace a la web de Kia en el aviso de consentimiento | Host nuevo fuera de `KiaEuEndpoints` y apertura de URL prohibida (Decisión 6) |
| Robolectric + `ui-test-junit4` | Descarga en cada run los jars `android-all` (no medido aquí), añade minutos y superficie de cadena de suministro, y `ui-test-manifest` añade una Activity al manifiesto debug. Su soporte de `targetSdk 36` y `compileSdk 37.1` **no está verificado** |
| `EditorInfo` propio para `IME_FLAG_NO_PERSONALIZED_LEARNING` (S8) | Exige un `View` de texto propio fuera de Compose (`AndroidView`): más código y superficie para una mejora opcional |

**ADR: sí** — `docs/adr/0006-ui-viewmodel-y-vehiculo-elegido.md` (lo redacta el documenter).
- **Contexto**: primeras pantallas; #9 seguirá el mismo patrón; sin emulador en CI.
- **Opciones**: las de la tabla anterior para la navegación, el alcance de los ViewModel, la frontera UI-núcleo y la
  persistencia del vehículo.
- **Consecuencias**:
  - la UI solo habla con `AppGateway`;
  - un `ViewModelStore` por ruta, que se vacía al salir de ella;
  - sin librería de navegación;
  - `SELECTED_VEHICLE` entra en el conjunto cerrado de ADR-0003 (enmienda);
  - `FLAG_SECURE` decidido por ruta en `AppViewModel`;
  - ningún enlace ni navegador, tampoco en `res/`;
  - pruebas de UI solo manuales.

---

## Contrato

### Dependencias (`gradle/libs.versions.toml`, `app/build.gradle.kts`)

Sin versiones nuevas en `[versions]`: se reutilizan `lifecycleRuntimeKtx = "2.11.1"` y `kotlinxCoroutines = "1.11.0"`.

```toml
[libraries]
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycleRuntimeKtx" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycleRuntimeKtx" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "kotlinxCoroutines" }
```

```kotlin
implementation(libs.androidx.lifecycle.viewmodel.compose)
implementation(libs.androidx.lifecycle.runtime.compose)
testImplementation(libs.kotlinx.coroutines.test)
```

Ninguna más: ni `navigation-*`, ni `material-icons-*` (los botones son de texto), ni Robolectric, ni `ui-test-*`.

### CI — `.github/workflows/android.yml` (S4)

Paso nuevo, **detrás** de «Permisos del APK debug» y con el mismo `BUILD_TOOLS_VERSION: 37.0.0` y el mismo `aapt2`:

- **Nombre**: «Componentes del manifiesto del APK debug».
- **Qué hace**:
  - `set -euo pipefail`;
  - `"$aapt2" dump xmltree --file AndroidManifest.xml app/build/outputs/apk/debug/app-debug.apk`;
  - extrae los nombres (`A: android:name`) de los elementos `activity`, `activity-alias`, `service`, `receiver` y
    `provider`, y los imprime ordenados, uno por línea, con el prefijo `Componente: <elemento> <nombre>`.
- **No falla** por el contenido en este PR; solo falla si no puede leer el manifiesto. Los nombres de clase no son
  secretos.
- **Sin** `secrets.*` ni `${{ github.event.* }}` en `run:`. Ninguna acción nueva.

Para el «antes y después» de S4, el implementer empuja primero un commit **solo con este paso**, sin dependencias
nuevas, y después las dependencias. En su informe deja las dos listas y su diferencia. Si las librerías añaden algún
componente, **para y lo reporta**; no lo quita con `tools:node="remove"` por su cuenta. Convertir el paso en una puerta
con lista blanca queda fuera de alcance.

### Almacén — `core/secure/`

```kotlin
// SecureStore.kt: entrada nueva al final (el orden importa al test del conjunto cerrado)
enum class SecureEntry(val storageKey: String) {
    USERNAME("username"), PASSWORD("password"), SESSION_TOKENS("session_tokens"),
    DEVICE_ID("device_id"), SIGNING_PROFILE("signing_profile"),
    /** Ficha mínima del vehículo elegido (#8, SelectedVehicleCodec): sin VIN ni `raw`. No es estado del coche. */
    SELECTED_VEHICLE("selected_vehicle"),
}
```

El KDoc de la enum pasa a decir: «los datos del coche (estado, ubicación, viajes) no entran nunca en la v1; la ficha del
vehículo elegido sí, sin VIN».

```kotlin
// AccountSecrets.kt: tres métodos nuevos
suspend fun selectedVehicle(): String? = store.get(SecureEntry.SELECTED_VEHICLE)
suspend fun saveSelectedVehicle(encoded: String): Boolean = store.put(SecureEntry.SELECTED_VEHICLE, encoded)
suspend fun forgetSelectedVehicle(): Boolean = store.remove(SecureEntry.SELECTED_VEHICLE)
```

### Ficha del vehículo — `core/read/SelectedVehicleCodec.kt` (nuevo, Kotlin puro)

```kotlin
/** Formato v1 de SELECTED_VEHICLE. Nunca lanza; decode inválido → null. Solo accesores `as?` y `*OrNull`. */
object SelectedVehicleCodec {
    const val VERSION = 1
    /** {"v":1,"vehicleId":"…","nickname":…|null,"vehicleName":…|null,"typeCode":…|null,"ccs2":<int>|null} */
    fun encode(vehicle: Vehicle): String
    /** Vehicle(vehicleId, nickname, vehicleName, vin = null, typeCode, EngineType.fromTypeCode(typeCode),
     *  year = null, registrationDate = null, ccs2ProtocolSupport, raw = JsonObject(emptyMap())) o null. */
    fun decode(json: String): Vehicle?
    /** Lo mismo que guardaría y recuperaría encode/decode, sin pasar por texto: nombres recortados a 100, sin VIN ni raw.
     *  Si vehicleId no casa la regla, la devuelve igualmente (el lector la rechazará como InvalidVehicle). */
    fun minimal(vehicle: Vehicle): Vehicle
}
```

Validación de `decode`, en la que cualquier fallo da `null`:
- `v` es el entero 1;
- `vehicleId` casa `^[A-Za-z0-9-]{1,64}$`;
- `nickname` y `vehicleName` son *string* de 1 a 100 caracteres, o `null`;
- `typeCode` casa `^[A-Z]{1,8}$` o es `null`;
- `ccs2` es un entero de 0 a 99, o `null`;
- no hay claves desconocidas;
- la entrada tiene como mucho 1024 caracteres.

`encode` recorta los nombres a 100 caracteres. No escribe nunca `vin`, `year`, `regDate` ni `raw`.

### Sesión — `core/auth/SessionManager.kt`

```kotlin
enum class ProfileStatus { MISSING, VALID, INVALID, UNREADABLE }

class SessionManager(…) {
    // Cambia (caso límite): SESSION_TOKENS presente y DEVICE_ID ausente → Unreadable.
    suspend fun state(): SessionState

    /** Sin Mutex, como state(). storedEntries() null → UNREADABLE; sin SIGNING_PROFILE → MISSING;
     *  get() null → UNREADABLE; parse Invalid → INVALID; Valid → VALID. No hace peticiones. */
    suspend fun profileStatus(): ProfileStatus

    /** SELECTED_VEHICLE en claro, o null (ausente o ilegible). Sin Mutex. */
    suspend fun selectedVehicle(): String?

    /** Bajo el Mutex y con época (patrón de importSigningProfile). Stale → Cancelled; put false → StorageUnavailable. */
    suspend fun saveSelectedVehicle(encoded: String): AuthResult<Unit>

    /** «Cambiar de vehículo»: bajo el Mutex. true si ya no está. */
    suspend fun forgetSelectedVehicle(): Boolean
}
```

`loadProfile()` (privado) pasa a ser:

```kotlin
val json = account.signingProfile()
if (json == null) {
    val entries = account.storedEntries() ?: return fail(AuthError.StorageUnavailable)
    return fail(if (SecureEntry.SIGNING_PROFILE in entries) AuthError.StorageUnavailable else AuthError.SigningProfileMissing)
}
```

**`fullLogin` (S3).** Después de obtener los tokens y comprobar la época, y antes de `account.saveLogin(...)`:

```kotlin
if (account.username() != username && !account.forgetSelectedVehicle()) return fail(AuthError.StorageUnavailable)
```

La comparación es exacta: un usuario guardado ilegible (`null`) también cuenta como distinto. Así el re-login interno
de `renew()` (mismo usuario) no borra la selección, y un login con otra cuenta sí. `login`, `logout`,
`importSigningProfile` y `forgetPassword` no cambian de firma.

### Red — `data/net/KiaAuthApi.kt`

`send()` queda así:

```kotlin
if (sent is Sent.Received && sent.code == HTTP_TOO_MANY_REQUESTS) {
    gate.reportRateLimited()
    return Sent.Failed(AuthError.RateLimited)
}
```

- Se borra la línea `:85`, que ya no hace falta.
- Ningún paso devuelve `Unexpected(_, 429, _)`.
- Una redirección de *authorize* que responda 429 corta el bucle con `RateLimited`.

### Modelos — `core/api/TripModels.kt`

```kotlin
override fun toString(): String =
    "ParkLocation(position=${if (latitude == null) "null" else "<redactado>"}, " +
        "time=${if (time == null) "null" else "<redactado>"}, raw=<omitido>)"
```

### Frontera UI — `ui/AppGateway.kt` (nuevo)

```kotlin
package io.github.techtsantana.kiaconnect.ui

/** Lo único que la UI puede pedir a la app (#8). Lo implementa AppContainer. No expone SessionManager ni su logout (S7 de #7). */
interface AppGateway {
    suspend fun sessionState(): SessionState
    suspend fun profileStatus(): ProfileStatus
    suspend fun importSigningProfile(json: String): AuthResult<Unit>
    suspend fun login(username: String, password: String, rememberPassword: Boolean, truncatePasswordTo20: Boolean): AuthResult<Unit>
    suspend fun forgetPassword(): Boolean
    /** AppContainer.logout(): primero el lector, después la sesión. */
    suspend fun logout(): Boolean
    suspend fun vehicles(): ReadResult<List<Vehicle>>
    /** Decodificado con SelectedVehicleCodec; null si no hay o no se puede leer. */
    suspend fun selectedVehicle(): Vehicle?
    suspend fun selectVehicle(vehicle: Vehicle): Boolean
    suspend fun forgetSelectedVehicle(): Boolean
}
```

`AppContainer : AppGateway`:
- `private val session`. Cada método del gateway delega en `session`, `reader.vehicles()` o `SelectedVehicleCodec`.
- `selectVehicle(v)` devuelve `session.saveSelectedVehicle(SelectedVehicleCodec.encode(v)) is AuthResult.Success`.
- El `logout()` de hoy se queda como está, ahora con `override`.
- `budget` y `reader` siguen públicos para #9.

### Alcance de los ViewModel — `ui/RouteScopes.kt` (nuevo, sin `android.*`; S1)

```kotlin
/** Dueño del ViewModelStore de UNA visita a una ruta. */
class RouteStoreOwner internal constructor(val generation: Long) : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

/** Un store por visita: cambiar de ruta vacía el anterior (onCleared de sus ViewModel, viewModelScope cancelado). */
class RouteScopes {
    /** Devuelve el dueño de [route]. Si [route] es igual (==) a la última, el mismo dueño; si no, vacía el anterior y crea otro. */
    fun ownerFor(route: AppRoute): RouteStoreOwner
    /** Vacía el actual y no deja ninguno (AppViewModel.onCleared). */
    fun clearAll()
}
```

### Rutas y ViewModels — `ui/` (nuevos)

Ningún ViewModel importa `android.*`. Todos los estados son `data class` o `data object` **sin** contraseña, usuario ni
texto del perfil. Los mensajes de error son el `userMessage` de `AuthError`/`ReadError` o literales de `strings.xml`.

```kotlin
// ui/AppViewModel.kt
sealed interface AppRoute {
    data object Loading : AppRoute
    data object Unreadable : AppRoute
    data class ImportProfile(val reason: ImportReason) : AppRoute
    data class Login(val reason: LoginReason) : AppRoute
    data object SelectVehicle : AppRoute
    /** Siempre la versión mínima (SelectedVehicleCodec.minimal): sin VIN ni raw. */
    data class Home(val vehicle: Vehicle) : AppRoute
}
enum class ImportReason { FIRST_RUN, INVALID, UPDATE }
enum class LoginReason { SIGN_IN, NEEDS_PASSWORD }

/** Lo que pinta KiaConnectRoot: la ruta, el dueño de los ViewModel de esa visita y si la ventana va con FLAG_SECURE. */
class Screen(val route: AppRoute, val owner: RouteStoreOwner, val secureWindow: Boolean)

class AppViewModel(private val gateway: AppGateway) : ViewModel() {
    val screen: StateFlow<Screen>           // empieza en Loading; init { refresh() }
    val busy: StateFlow<Boolean>
    val notice: StateFlow<AppNotice?>
    fun refresh()                           // resuelve la ruta SIN peticiones (tabla abajo)
    fun openProfileImport()                 // → ImportProfile(UPDATE)
    fun onProfileImported()                 // → refresh()
    fun onLoggedIn()                        // → refresh()
    fun onNeedsLogin(reason: LoginReason)   // → Login(reason)
    fun onVehicleChosen(vehicle: Vehicle)   // → Home(SelectedVehicleCodec.minimal(vehicle))
    fun changeVehicle()                     // forgetSelectedVehicle() → SelectVehicle
    fun forgetPassword()                    // gateway.forgetPassword() → notice
    fun logout()                            // → Loading (vacía el store de la ruta) → gateway.logout() → refresh();
                                            //   false → notice LOGOUT_FAILED + Unreadable
    fun back(): Boolean                     // ImportProfile(UPDATE) → refresh(); en el resto, false (la Activity sale)
    override fun onCleared()                // routeScopes.clearAll()
}
enum class AppNotice { PASSWORD_FORGOTTEN, PASSWORD_FORGET_FAILED, LOGOUT_FAILED, SELECTION_NOT_SAVED }
```

Reglas de `screen`:
- todo cambio de ruta pasa por `RouteScopes.ownerFor(route)`;
- `secureWindow = route is AppRoute.Login || route is AppRoute.ImportProfile`.

Resolución de `refresh()`. Solo llama a `sessionState`, `profileStatus` y `selectedVehicle`, **nunca** a `vehicles()`.
Un `refresh()` que da la misma ruta conserva el dueño:

| `sessionState()` | Siguiente consulta | Ruta |
|---|---|---|
| `Unreadable` | — | `Unreadable` |
| `SignedOut` | `profileStatus()` = `VALID` / `MISSING` / `INVALID` / `UNREADABLE` | `Login(SIGN_IN)` / `ImportProfile(FIRST_RUN)` / `ImportProfile(INVALID)` / `Unreadable` |
| `SignedIn` | `selectedVehicle()` ≠ null / null | `Home(v)` / `SelectVehicle` |

```kotlin
// ui/login/LoginViewModel.kt
data class LoginUiState(val rememberPassword: Boolean = false, val phase: LoginPhase = LoginPhase.Idle)
sealed interface LoginPhase {
    data object Idle : LoginPhase
    data object Submitting : LoginPhase
    data object ConsentRequired : LoginPhase
    data class Failed(val message: String, val action: LoginAction, val offerTruncate: Boolean) : LoginPhase
    data object Done : LoginPhase
}
enum class LoginAction { NONE, IMPORT_PROFILE, LOGOUT }

class LoginViewModel(private val gateway: AppGateway) : ViewModel() {
    val state: StateFlow<LoginUiState>
    fun setRememberPassword(value: Boolean)
    /** Ignorado si ya está en Submitting. Usuario o contraseña en blanco → no llama. */
    fun submit(username: String, password: String, truncateTo20: Boolean = false)
    fun dismissError()
}
```

Correspondencia del resultado de `gateway.login`:

| Resultado | Fase |
|---|---|
| `Success` | `Done` |
| `ConsentRequired` | `ConsentRequired` |
| `InvalidCredentials(p)` | `Failed(msg, NONE, offerTruncate = p)` |
| `SigningProfileMissing`, `SigningProfileInvalid`, `SigningProfileOutdated` | `Failed(msg, IMPORT_PROFILE, false)` |
| `StorageUnavailable` | `Failed(msg, LOGOUT, false)` |
| `Cancelled` | `Idle`, sin mensaje |
| Cualquier otro | `Failed(msg, NONE, false)` |

`msg` es siempre `error.userMessage`. La pantalla reacciona a `Done` con un `LaunchedEffect(phase)` que llama una vez a
`onLoggedIn()`. Como el store muere al salir de la ruta (S1), un `Done` no puede reaparecer en otra visita.

```kotlin
// ui/profile/ProfileImportViewModel.kt
enum class ClipboardNotice { CLEARED, CLEAR_IT_YOURSELF }
sealed interface ImportPhase {
    data object Idle : ImportPhase
    data object Importing : ImportPhase
    data class Failed(val message: String) : ImportPhase
    data object Done : ImportPhase
}
enum class SourceProblem { TOO_LARGE, NOT_TEXT, UNREADABLE, EMPTY }

class ProfileImportViewModel(private val gateway: AppGateway) : ViewModel() {
    val phase: StateFlow<ImportPhase>
    /** true cuando la pantalla debe borrar el portapapeles: se ha leído texto del clip (S2), salga bien o mal. */
    val clipboardClearRequested: StateFlow<Boolean>
    val clipboardNotice: StateFlow<ClipboardNotice?>
    /** Fichero ya leído con BoundedTextReader. Ignorado si Importing. No guarda el texto. */
    fun importFromFile(json: String)
    /** Pulsación de «Pegar»: null o vacío → EMPTY (no pide borrar); length > MAX_CHARS → TOO_LARGE sin toString() y
     *  pide borrar; si no, importa y pide borrar. Ignorado si Importing. */
    fun importFromClipboard(text: CharSequence?)
    /** La pantalla informa del borrado: true → CLEARED; false (API 26-27 o fallo) → CLEAR_IT_YOURSELF. */
    fun onClipboardCleared(cleared: Boolean)
    fun onSourceProblem(problem: SourceProblem)
}
```

```kotlin
// ui/profile/BoundedTextReader.kt (Kotlin puro, sin android.*)
sealed interface TextRead {
    data class Ok(val text: String) : TextRead { override fun toString() = "Ok(<redactado>)" }
    data object TooLarge : TextRead
    data object NotText : TextRead
}
object BoundedTextReader {
    /** Lee como mucho maxBytes + 1; más → TooLarge. UTF-8 estricto (CodingErrorAction.REPORT) → NotText.
     *  Quita un BOM inicial. No cierra el stream. */
    fun read(input: java.io.InputStream, maxBytes: Int): TextRead
}
```

`ui/profile/ProfileSources.kt` lleva `android.*` y no tiene test JVM:
- `fun readUri(resolver: ContentResolver, uri: Uri): TextRead?`: no es `suspend`, la llama la pantalla con
  `withContext(Dispatchers.IO)`. Solo captura `IOException` y `SecurityException`, no guarda la excepción y devuelve
  `null` (`UNREADABLE`).
- `fun clipboardText(context: Context): CharSequence?`: `primaryClip?.getItemAt(0)?.text`, nunca `coerceToText`. **Solo
  se llama desde el `onClick` de «Pegar del portapapeles»** (S2).
- `fun clearClipboard(context: Context): Boolean`: `clearPrimaryClip()` en API ≥ 28; en 26-27 devuelve `false`.

```kotlin
// ui/vehicles/VehiclesViewModel.kt
data class VehicleItem(val vehicle: Vehicle, val title: String?, val engineType: EngineType, val vinTail: String)
sealed interface VehiclesPhase {
    data object Loading : VehiclesPhase
    data class Loaded(val items: List<VehicleItem>) : VehiclesPhase
    data object Empty : VehiclesPhase
    data class Failed(val message: String, val action: VehiclesAction) : VehiclesPhase
    data class Chosen(val vehicle: Vehicle, val saved: Boolean) : VehiclesPhase
}
enum class VehiclesAction { RETRY, LOGIN, IMPORT_PROFILE, LOGOUT, NONE }

class VehiclesViewModel(private val gateway: AppGateway) : ViewModel() {
    val phase: StateFlow<VehiclesPhase>
    /** Solo la primera vez por instancia; la instancia vive lo que dure la visita a SelectVehicle (S1). */
    fun start()
    fun retry()
    fun select(vehicle: Vehicle)
}
```

Correspondencia del `ReadError` de `vehicles()`:

| Error | Acción |
|---|---|
| `Auth(NeedsPassword)`, `Auth(NotSignedIn)` | `LOGIN` |
| `Auth(SigningProfileMissing)`, `Auth(SigningProfileInvalid)`, `Auth(SigningProfileOutdated)` | `IMPORT_PROFILE` |
| `Auth(StorageUnavailable)`, `StorageUnavailable` | `LOGOUT` |
| `BudgetExhausted`, `RateLimited`, `AccountBlocked` | `NONE` |
| `Network`, `ServerUnavailable`, `Api`, `Auth(otro)` | `RETRY` |
| `Cancelled` | `Loading` sin acción |

### Pantallas — `ui/` (nuevas; no se prueban en JVM)

| Fichero | Contenido |
|---|---|
| `ui/KiaConnectRoot.kt` | `@Composable fun KiaConnectRoot(gateway: AppGateway)`. Crea `AppViewModel` en el store de la Activity con `viewModel(factory = viewModelFactory { initializer { AppViewModel(gateway) } })` (el **único** `viewModel(` sin dueño explícito). Recoge `screen` con `collectAsStateWithLifecycle()`, aplica `SecureWindowEffect(enabled = screen.secureWindow)` y pinta la pantalla de la ruta. Cada ViewModel de pantalla se crea con `viewModel(viewModelStoreOwner = screen.owner, factory = …)`. `BackHandler` llama a `appViewModel.back()` |
| `ui/SecureWindowEffect.kt` | `@Composable fun SecureWindowEffect(enabled: Boolean)`: con `LocalActivity.current`, en un `LaunchedEffect(enabled)` hace `addFlags(FLAG_SECURE)` si `enabled` y `clearFlags(FLAG_SECURE)` si no. Es el único fichero de `src/main` que nombra `FLAG_SECURE` |
| `ui/profile/ProfileImportScreen.kt` | Texto explicativo sin valores, que recomienda «Abrir fichero…» y avisa de que el historial del portapapeles del teclado no se borra. Botones «Abrir fichero…» (SAF) y «Pegar del portapapeles», que lee el clip solo en su `onClick`. Si `clipboardClearRequested`, llama a `clearClipboard` y a `onClipboardCleared`, y muestra el aviso. Con `FIRST_RUN` no hay «Volver» |
| `ui/login/LoginScreen.kt` | Usuario: `OutlinedTextField(state = remember { TextFieldState() })`, `KeyboardType.Email`, `autoCorrectEnabled = false`, `contentType = ContentType.Username`. Contraseña: `OutlinedSecureTextField(state = remember { TextFieldState() })`. Casilla «Recordar contraseña», sin marcar por defecto. «Iniciar sesión»; en `Submitting`, progreso y «Cerrar sesión» con confirmación. `BackHandler(enabled = submitting)` abre el diálogo de S12. Consentimiento sin enlace. `offerTruncate` → «Probar con los 20 primeros caracteres». `DisposableEffect` limpia los campos al salir |
| `ui/vehicles/VehicleSelectionScreen.kt` | `LaunchedEffect(Unit) { vm.start() }`. Lista con `Modifier.selectable(role = Role.RadioButton)`: título, tipo de motor y «VIN ***1234». Estados de carga, vacío y error con su acción |
| `ui/home/VehicleHomeScreen.kt` | Provisional hasta #9. Muestra el vehículo (versión mínima) y «Todavía no se leen datos del coche.», sin peticiones. «Cambiar de vehículo», «Actualizar perfil de firma», «Olvidar contraseña» y «Cerrar sesión» (con confirmación que dice que borra también el perfil) |
| `ui/UnreadableScreen.kt` | Explica que hay que desbloquear el móvil. «Reintentar» (`refresh()`) y «Cerrar sesión» (con confirmación) |

`MainActivity`: `setContent { KiaConnectTheme { KiaConnectRoot((application as KiaConnectApp).container) } }`. Se
borran `ui/PlaceholderScreen.kt` y la cadena `placeholder`.

**Accesibilidad básica** (la comprueba el reviewer en el diff y Tomás a mano con TalkBack):
- etiquetas visibles en todos los campos;
- `semantics { heading() }` en el título de cada pantalla;
- errores y estados con `liveRegion = LiveRegionMode.Polite`, y el error marcado con texto e `isError`, no solo con
  color;
- indicador de progreso con `contentDescription`;
- filas de vehículo con semántica fusionada y `Role.RadioButton`;
- objetivos táctiles de 48 dp;
- formularios con `verticalScroll` e `imePadding`;
- todos los textos en `strings.xml`.

### Reglas nuevas sobre fuentes (tests)

- `WiringRulesTest.sessionIsNotExposed`:
  - `AppContainer.kt` contiene `private val session` y no casa `(?m)^\s*val session\b`;
  - `session.logout(` solo aparece en `AppContainer.kt`;
  - ningún fichero bajo `ui/` contiene `SessionManager`, `AccountSecrets`, `SecureStore` ni `AppContainer`.
- `UiRulesTest`, nuevo en `core/`, con el patrón de `WiringRulesTest`. Los mensajes dan ruta y patrón, nunca el
  contenido:
  - `secureWindowIsCentral` (S6): `FLAG_SECURE` solo aparece en `ui/SecureWindowEffect.kt`, y
    `SecureWindowEffect(` solo en `ui/KiaConnectRoot.kt`.
  - `screenViewModelsUseRouteOwner` (S1): en `ui/KiaConnectRoot.kt`, toda llamada `viewModel(` salvo la de
    `AppViewModel` lleva `viewModelStoreOwner =`, y ningún otro fichero de `ui/` llama a `viewModel(`.
  - `noSavedSecrets`: ningún fichero bajo `ui/` contiene `rememberTextFieldState` ni `SavedStateHandle`, y ninguno de
    `ui/login/` y `ui/profile/` contiene `rememberSaveable`.
  - `viewModelsArePure`: los `*ViewModel.kt`, `RouteScopes.kt` y `BoundedTextReader.kt` no importan `android.`.
  - `noBrowser` (ampliada con S5):
    - ningún fichero de `src/main/java` contiene `ACTION_VIEW`, `Intent.ACTION_`, `startActivity(`, `WebView`,
      `LocalUriHandler`, `openUri`, `CustomTabs`, `LinkAnnotation`, `parseUri`, `coerceToText` ni
      `takePersistableUriPermission`;
    - el manifiesto no tiene `<queries>`;
    - en `src/main/res/`, una vez quitadas las declaraciones `xmlns:<prefijo>="http://schemas.android.com/…"`, ningún
      fichero contiene `http://`, `https://` ni `www.`.
  - **Aviso al implementer**, como en `WiringRulesTest.kt:36`: nunca tres nombres alfanuméricos seguidos en una lista
    literal, porque `kia-fingerprint-triplet` de gitleaks los marcaría.

### Formato de error

Sin cambios: errores como valores (`AuthError`, `ReadError`) con `userMessage` propio. La UI muestra solo esos
mensajes o textos fijos de `strings.xml`. Ningún `catch` de la UI guarda ni muestra la excepción.

---

## Ficheros

Lista cerrada. Fuera de ella el implementer para y avisa. `main/` =
`app/src/main/java/io/github/techtsantana/kiaconnect/`; `test/` = `app/src/test/java/io/github/techtsantana/kiaconnect/`.

- **Nuevos (main)**: `main/ui/AppGateway.kt`, `main/ui/AppViewModel.kt`, `main/ui/RouteScopes.kt`,
  `main/ui/KiaConnectRoot.kt`, `main/ui/SecureWindowEffect.kt`, `main/ui/UnreadableScreen.kt`,
  `main/ui/login/LoginViewModel.kt`, `main/ui/login/LoginScreen.kt`, `main/ui/profile/ProfileImportViewModel.kt`,
  `main/ui/profile/ProfileImportScreen.kt`, `main/ui/profile/BoundedTextReader.kt`,
  `main/ui/profile/ProfileSources.kt`, `main/ui/vehicles/VehiclesViewModel.kt`,
  `main/ui/vehicles/VehicleSelectionScreen.kt`, `main/ui/home/VehicleHomeScreen.kt`,
  `main/core/read/SelectedVehicleCodec.kt`.
- **Modificados (main)**: `main/AppContainer.kt`, `main/MainActivity.kt`, `main/core/auth/SessionManager.kt`,
  `main/core/secure/SecureStore.kt`, `main/core/secure/AccountSecrets.kt`, `main/core/api/TripModels.kt`,
  `main/data/net/KiaAuthApi.kt`, `app/src/main/res/values/strings.xml`, `gradle/libs.versions.toml`,
  `app/build.gradle.kts`, `.github/workflows/android.yml` (solo el paso de S4).
- **Borrados**: `main/ui/PlaceholderScreen.kt`.
- **Tests nuevos**: `test/ui/FakeAppGateway.kt`, `test/ui/MainDispatcherRule.kt`, `test/ui/RouteScopesTest.kt`,
  `test/ui/AppViewModelTest.kt`, `test/ui/login/LoginViewModelTest.kt`,
  `test/ui/profile/ProfileImportViewModelTest.kt`, `test/ui/profile/BoundedTextReaderTest.kt`,
  `test/ui/vehicles/VehiclesViewModelTest.kt`, `test/core/read/SelectedVehicleCodecTest.kt`,
  `test/core/UiRulesTest.kt`.
- **Tests modificados**: `test/core/auth/SessionManagerTest.kt`, `test/data/secure/DataStoreSecureStoreTest.kt`,
  `test/data/net/KiaAuthApiTest.kt`, `test/core/api/KiaResponseParserTest.kt`, `test/core/WiringRulesTest.kt`.
- **Documentación (documenter, mismo PR)**: `AGENTS.md`, `README.md`, `docs/perfil-de-firma.md`,
  `docs/adr/0003-almacen-de-secretos.md` (enmienda), `docs/adr/0006-ui-viewmodel-y-vehiculo-elegido.md` (nuevo) y
  `docs/superpowers/plans/2026-12-18-8-pantallas-login.md` (copia de este plan).

---

## Pasos

Cada paso es un commit lógico. La CI es la única verificación. El implementer empuja la rama y espera el run.

1. **Componentes del manifiesto (S4)** — `.github/workflows/android.yml`, el paso del Contrato. **Se empuja solo**,
   antes del paso 2, y su run da la lista «antes».
   - Patrón: «Permisos del APK debug» (`android.yml:48-67`).
   - Valida: el paso imprime al menos `Componente: activity io.github.techtsantana.kiaconnect.MainActivity`.
2. **Dependencias** — `gradle/libs.versions.toml` y `app/build.gradle.kts`.
   - Patrón: `libs.versions.toml:16-29` y `app/build.gradle.kts:74-90`.
   - Valida: `assembleDebug` y `checkDebugAarMetadata` en CI, más la lista «después» del paso 1, que debe ser igual a
     la de «antes». Si difiere o la resolución falla, el implementer **para y lo reporta**.
3. **429 en todos los pasos del login** — `data/net/KiaAuthApi.kt`.
   - Patrón: `send()` (`:279-291`).
   - Test: en `KiaAuthApiTest.rateLimitIsReported`, CERTS y CODE_EXCHANGE pasan a esperar `RateLimited`. Caso nuevo
     `http429IsRateLimitedInEveryStep`: 429 en *authorize*, en un salto de redirección, en certs, signin, canje de
     código, canje CCS y refresh. Cada uno da `RateLimited`, sube `reported` y no hace la petición siguiente.
4. **`ParkLocation.toString`** — `core/api/TripModels.kt:13-14`.
   - Patrón: `TripModels.kt:30`.
   - Test: `KiaResponseParserTest.parkLocationToStringHidesTime`.
5. **Entrada `SELECTED_VEHICLE`** — `core/secure/SecureStore.kt` y `core/secure/AccountSecrets.kt`.
   - Patrón: `AccountSecrets.kt:47-50`.
   - Test: `entriesAreTheClosedSet` añade `"selected_vehicle"` al final.
6. **`SelectedVehicleCodec`** — `core/read/SelectedVehicleCodec.kt`.
   - Patrón: `TokenSetCodec` (`core/auth/Tokens.kt:80-112`).
   - Test: `SelectedVehicleCodecTest`, con `vehicleId` `00000000-0000-0000-0000-000000000001` y VIN
     `TESTVIN0000001234`:
     - `roundTrip` y `encodedHasNoVin`;
     - `rejectsBadId`, `rejectsUnknownVersion`, `rejectsUnknownKey`, `rejectsTooLong` y `rejectsNotJson`;
     - `trimsLongNames` y `decodedVehicleHasNoVinAndEmptyRaw`;
     - `minimalEqualsRoundTrip`: `minimal(v) == decode(encode(v))` y `minimal(v).vin == null`.
7. **`SessionManager`** — `core/auth/SessionManager.kt`: M5, el caso límite de `state()`, `profileStatus()`, los tres
   métodos de selección y S3 en `fullLogin`.
   - Patrón: `importSigningProfile`/`forgetPassword` (`:108-130`) y `state()` (`:55-60`).
   - Tests en `SessionManagerTest`:
     - `unreadableProfileIsStorageUnavailable` (M5);
     - `missingProfileMakesNoCalls` sigue en verde;
     - `tokensWithoutDeviceIdAreUnreadable`;
     - `profileStatusCases`;
     - `selectedVehicleRoundTripAndLogout`;
     - `selectionDuringLogoutIsNotKept`;
     - `loginWithOtherUserForgetsSelectedVehicle` (S3): sesión con usuario A y vehículo elegido; `login(B, …)` con
       éxito → `selectedVehicle() == null`;
     - `reloginSameUserKeepsSelection` (S3): refresh fallido con la contraseña recordada de A → re-login interno → la
       selección sigue;
     - `failedLoginWithOtherUserKeepsSelection`: `login(B, …)` que falla en `signIn` no toca la selección, porque el
       borrado va después de los tokens.
8. **`AppGateway` y `AppContainer`** — `ui/AppGateway.kt` y `AppContainer.kt`.
   - Patrón: `AppContainer.logout()` (`:51-54`).
   - Test: `WiringRulesTest.sessionIsNotExposed`; `budgetIsWired` sigue en verde.
9. **Infraestructura de test** — `test/ui/MainDispatcherRule.kt` y `test/ui/FakeAppGateway.kt` (contadores por
   método, `loginGate` y `vehiclesGate`; `logout()` completa el `loginGate` con `Cancelled`).
   - Patrón: `FakeAuthApi.kt:18-78` y `FakeReadApi.kt:30-96`. **Sin precedente** de `setMain` en el repo.
10. **`RouteScopes`** — `ui/RouteScopes.kt`. **Sin precedente** en el repo: el reviewer mira más aquí.
    - Test `RouteScopesTest`, con un `ProbeViewModel` de test que cuenta `onCleared`:
      - `sameRouteSameOwner`;
      - `newRouteClearsPrevious`: la sonda del dueño anterior queda limpiada y el dueño nuevo es otro;
      - `clearAllClearsCurrent`;
      - `generationGrows`.
11. **`AppViewModel` + `KiaConnectRoot` + `UnreadableScreen` + `SecureWindowEffect` + `MainActivity`**. **Sin
    precedente**. Test `AppViewModelTest`:
    - `routesWithoutNetwork`;
    - `unreadableOffersLogout`, `logoutFailureStaysUnreadable`;
    - `logoutClearsScreenStore` (S1): una sonda en `screen.owner` de `SelectVehicle`; `logout()` → sonda limpiada y
      dueño nuevo;
    - `changeVehicleClearsScreenStore` (S1);
    - `refreshSameRouteKeepsStore`, para que girar el móvil no repita la petición;
    - `homeHoldsMinimalVehicle` (S1): `onVehicleChosen(vehículo con VIN y raw)` → `Home.vehicle.vin == null` y `raw`
      vacío;
    - `secureWindowOnlyOnLoginAndImport` (S6): `true` exactamente en `Login(*)` e `ImportProfile(*)`;
    - `changeVehicleForgetsSelection`, `forgetPasswordNotice`, `backFromUpdateImport`.
12. **Login** — `ui/login/*`. Test `LoginViewModelTest`:
    - `rememberIsOffByDefault`, `successIsDone`, `doubleSubmitIsOneLogin`, `blankFieldsDoNotCall`;
    - `invalidCredentialsOffersTruncateOnlyWhenLong`, `truncateRetryPassesFlag`;
    - `consentRequiredHasNoLink`;
    - `profileErrorsOfferImport`, `storageOffersLogout`;
    - `cancelledByLogoutIsIdle` (S12);
    - `stateNeverHoldsCredentials`.
13. **Importación del perfil** — `ui/profile/*`.
    - Patrón: lectura acotada como `KiaAuthApi.MAX_BODY_BYTES` (`:368`).
    - Test `BoundedTextReaderTest`: `readsAscii`, `stripsBom`, `exactlyMaxIsOk`, `overMaxIsTooLarge` (con un
      `InputStream` que cuenta), `malformedUtf8IsNotText` y `emptyIsOkEmpty`.
    - Test `ProfileImportViewModelTest`:
      - `validIsDone`;
      - `invalidMessageNamesFieldNotValue`;
      - `storageFailure`, `doubleImportIsOne`, `sourceProblemsHaveFixedMessages`, `phaseNeverHoldsJson`;
      - `clipboardIsClearedOnEveryRead` (S2, QT8-3): perfil válido, perfil inválido y texto demasiado largo → pide
        borrar; `null` y vacío → no lo pide;
      - `tooLongClipboardIsNotConverted` (S2): un `CharSequence` de prueba cuyo `toString()` falla el test; con
        longitud `MAX_CHARS + 1` da `TOO_LARGE` sin llamarlo;
      - `clipboardNotice`: `onClipboardCleared(true)` → `CLEARED`; `false` → `CLEAR_IT_YOURSELF`.
14. **Vehículos y pantalla de inicio** — `ui/vehicles/*` y `ui/home/VehicleHomeScreen.kt`; se borra
    `PlaceholderScreen.kt`.
    - Patrón: `VehicleReader.authFailure` (`:289-298`).
    - Test `VehiclesViewModelTest`:
      - `startLoadsOnce`, `emptyList`, `errorsMapToActions`, `retryOnlyFromRetry`, `budgetErrorsDoNotOfferRetry`;
      - `selectSavesAndChooses`, `selectionSaveFailureStillChooses`;
      - `itemsShowOnlyVinTail`.
15. **Reglas de UI** — `test/core/UiRulesTest.kt`, con las cinco reglas del Contrato.
    - Patrón: `WiringRulesTest.kt:33-75`.
16. **Textos** — `res/values/strings.xml`: cadenas nuevas, sin URL (S5), y se quita `placeholder`.
    - Valida: `lintDebug` sin errores y `UiRulesTest.noBrowser`.
17. **Documenter**:
    - `AGENTS.md`:
      - estructura (`ui/`, `AppGateway`, `RouteScopes` y las reglas de `UiRulesTest`);
      - quitar de «Pendiente para #8» lo que se cierra aquí;
      - versiones;
      - CI: el paso de componentes;
      - «Datos sensibles»: `SELECTED_VEHICLE`, `FLAG_SECURE`, el portapapeles y que no hay navegador;
      - «Todavía no existe»;
      - nota para #9: `FLAG_SECURE` en la vista en crudo, la ubicación y los viajes, como propone el auditor.
    - `README.md`: estado.
    - `docs/perfil-de-firma.md`:
      - la vía preferente es «Abrir fichero…» y después borrar el fichero, del móvil y del ordenador;
      - pegar borra el portapapeles, pero no el historial del teclado (S2, S7a).
    - ADR-0003: enmienda.
    - ADR-0006: nuevo.
    - Copia del plan con su sección «Desviaciones».
    - Ningún host, ningún valor del perfil y ninguna ruta local.

---

## Impacto

- **Capas**:
  - `ui/` solo depende de `AppGateway`, de `RouteScopes` y de los tipos de valor de `core/`;
  - `core/` sigue sin `android.*`;
  - `data/net` solo cambia en `send()`;
  - el workflow gana un paso de lectura que no usa secretos.
- **Agentes del repo**: ninguno (no hay `.claude/agents/`), así que es **pendiente** y aplica la cadena global. Lo que
  debe mirar el `security-auditor`:
  - `RouteScopes` y el olvido tras «Cerrar sesión» (S1);
  - `SecureWindowEffect`;
  - el estado restaurable;
  - el portapapeles y SAF;
  - `SELECTED_VEHICLE` y S3;
  - S7 de #7;
  - el navegador, en el código y en `res/`;
  - el paso nuevo de CI.
- **Otros sistemas**: Kia, solo cuando el usuario actúa. Arrancar no hace peticiones; el login, unas 6 más las
  redirecciones (hasta 10); la lista de vehículos, 1.
- **Datos y producción**: sin despliegue. Entrada cifrada nueva `selected_vehicle`, compatible hacia atrás (una
  versión anterior la ignora y `clear()` la borra). Sin migraciones.
- **Permisos y manifiesto**: sin cambios previstos. Los componentes los lista el paso de S4.
- **#9**:
  - hereda `AppGateway`, `RouteScopes`, `Screen.secureWindow` y `AppRoute.Home` con el vehículo mínimo, sin `raw` ni
    VIN;
  - la vista en crudo de #9 no tendrá la entrada del vehículo salvo que liste de nuevo;
  - tendrá que relajar `noBrowser` si añade `geo:`, con una excepción explícita y revisada.

## Marcha atrás

- **Cómo se revierte**: un PR con `git revert <merge-commit>` sobre `main`, nunca un push directo. En el móvil, se
  instala el APK release de un run anterior sobre `main`. Que Android reinstale encima con el mismo `versionCode` **no
  está verificado** (`AGENTS.md:276`); si no deja, hay que desinstalar, lo que borra el almacén.
- **Señales que la disparan**:
  - el workflow `APK Android` en rojo en `main`;
  - el APK no instala o no abre;
  - un error de login que se repite en la prueba real;
  - un componente inesperado en el manifiesto (S4);
  - cualquier indicio de peticiones sin acción del usuario.
- **Quién vigila**: Tomás en la prueba manual; el orquestador, en el run de `main`.
- **Datos**: la entrada nueva es reversible. No hace falta copia previa.

## Verificación

Nada de Gradle en local. Evidencia = URL del run.

- CI `APK Android` en verde sobre el SHA final:
  - `./gradlew testDebugUnitTest lintDebug assembleDebug --stacktrace`;
  - «Permisos del APK debug»;
  - **«Componentes del manifiesto del APK debug»**, con su lista;
  - el APK release de prueba;
  - el job `secrets-scan` con su canario.
  - Comandos: `gh pr checks <pr>` y `gh run list -R techtsantana/kia-connect-android --workflow android.yml`.
- **S4**: el informe del implementer da las dos listas de componentes y su diferencia (vacía), con las URL de los dos
  runs.
- **Regresión**: los tests de #3, #4, #6 y #7 siguen en verde. Cambian a propósito `KiaAuthApiTest.rateLimitIsReported`
  y `DataStoreSecureStoreTest.entriesAreTheClosedSet`.
- **En local**:
  - `gitleaks git --redact --no-banner .`;
  - `git grep -n -E "rememberTextFieldState|coerceToText|ACTION_VIEW|LocalUriHandler|WebView" -- app/src/main` sin
    resultados;
  - `git grep -n -E "https://|www\." -- app/src/main/res` sin resultados;
  - `git grep -n "C:\\\\Users" -- docs AGENTS.md README.md` sin resultados.
- **PR**: `Refs #8` en el cuerpo, **no** `Closes` (QT8-5 = a).
- **Manual** (Tomás, tras el merge): procedimiento Q-T1 y CA manuales.

## Criterios de aceptación

- **CA1** — Dado el PR, el run de `APK Android` termina en verde con tests, lint, APK, permisos, componentes, release de
  prueba y `secrets-scan`. Comprobación: URL del run en el PR.
- **CA2** — Dados los estados de sesión y de perfil, `refresh()` elige la ruta de la tabla **sin llamar a
  `vehicles()`**. Test: `AppViewModelTest` › `routesWithoutNetwork`.
- **CA3** — Dado `SessionState.Unreadable`, la ruta es `Unreadable`, y «Cerrar sesión» llama una vez a `logout()` y
  lleva a `ImportProfile(FIRST_RUN)`. Tests: `AppViewModelTest` › `unreadableOffersLogout` y
  `logoutFailureStaysUnreadable`.
- **CA4** — Dado un login en curso, «Cerrar sesión» lo deshace (S12): el ViewModel vuelve a `Idle` sin error. Test:
  `LoginViewModelTest` › `cancelledByLogoutIsIdle`, y la regresión de `SessionManagerTest` sobre el logout.
- **CA5** — Dado un perfil guardado ilegible, `login` da `StorageUnavailable` sin peticiones; sin perfil,
  `SigningProfileMissing` (M5). Tests: `SessionManagerTest` › `unreadableProfileIsStorageUnavailable` y
  `missingProfileMakesNoCalls`.
- **CA6** — Dados `SESSION_TOKENS` sin `DEVICE_ID`, `state()` da `Unreadable`. Test: `SessionManagerTest` ›
  `tokensWithoutDeviceIdAreUnreadable`.
- **CA7** — Dado un 429 en cualquier paso del login o del refresh, el resultado es `RateLimited`, se llama a
  `reportRateLimited()` y no se envía el paso siguiente. Tests: `KiaAuthApiTest` › `http429IsRateLimitedInEveryStep` y
  `rateLimitIsReported`.
- **CA8** — Dado un `ParkLocation` con hora, su `toString()` no la contiene. Test: `KiaResponseParserTest` ›
  `parkLocationToStringHidesTime`.
- **CA9** — Dado `AppContainer.kt`, `session` es `private`, `session.logout(` solo aparece ahí y `ui/` no nombra el
  núcleo de la sesión. Test: `WiringRulesTest` › `sessionIsNotExposed`.
- **CA10** — Dado el código:
  - `FLAG_SECURE` solo está en `SecureWindowEffect.kt`, y ese efecto solo se usa en `KiaConnectRoot`;
  - los ViewModel de pantalla usan el dueño de la ruta;
  - ningún fichero usa `rememberTextFieldState` ni `SavedStateHandle`, ni `rememberSaveable` en login o perfil;
  - los ViewModel no importan `android.`;
  - en `src/main/java` no hay ninguna vía de navegador, `startActivity(`, `Intent.ACTION_`, `WebView` ni
    `coerceToText`;
  - en `res/` no hay URL fuera de los `xmlns`.

  Tests: `UiRulesTest` › `secureWindowIsCentral`, `screenViewModelsUseRouteOwner`, `noSavedSecrets`,
  `viewModelsArePure` y `noBrowser`.
- **CA11** — Dado cualquier estado de `LoginViewModel` o `ProfileImportViewModel`, su `toString()` no contiene el
  usuario, la contraseña ni el texto del perfil. Tests: `stateNeverHoldsCredentials`, `phaseNeverHoldsJson` e
  `invalidMessageNamesFieldNotValue`.
- **CA12** — Un solo login a la vez, y «Recordar» empieza desmarcado. Tests: `doubleSubmitIsOneLogin` y
  `rememberIsOffByDefault`.
- **CA13** — `ConsentRequired` no lleva URL, y solo se ofrece truncar si la contraseña es larga. Tests:
  `consentRequiredHasNoLink` e `invalidCredentialsOffersTruncateOnlyWhenLong`.
- **CA14** — `BoundedTextReader`: un *stream* de más de `maxBytes` da `TooLarge` sin leer más de `maxBytes + 1`; UTF-8
  inválido da `NotText`; quita el BOM. Test: `BoundedTextReaderTest` (seis casos).
- **CA15** — La lista se pide una vez por visita. La lista vacía da `Empty`, los errores de presupuesto no ofrecen
  reintentar y las filas solo llevan `***` y cuatro caracteres del VIN. Tests: `VehiclesViewModelTest` ›
  `startLoadsOnce`, `emptyList`, `budgetErrorsDoNotOfferRetry`, `itemsShowOnlyVinTail` y `errorsMapToActions`.
- **CA16** — Dado un vehículo elegido, se guarda cifrado sin VIN ni `raw` y se recupera sin peticiones. Desaparece con
  `logout()`, también si se guardaba en ese momento, y con un login con otro usuario (S3), pero no con el re-login del
  mismo. Tests:
  - `SelectedVehicleCodecTest` › `encodedHasNoVin`, `roundTrip` y `minimalEqualsRoundTrip`;
  - `SessionManagerTest` › `selectedVehicleRoundTripAndLogout`, `selectionDuringLogoutIsNotKept`,
    `loginWithOtherUserForgetsSelectedVehicle`, `reloginSameUserKeepsSelection` y
    `failedLoginWithOtherUserKeepsSelection`;
  - `DataStoreSecureStoreTest` › `entriesAreTheClosedSet`.
- **CA17** — El manifiesto sigue pidiendo solo `INTERNET`. Test: `BackupRulesTest` › `onlyInternetPermission`, y el
  paso de permisos de CI.
- **CA18 (manual)** — Con el APK release de `main` en el móvil de Tomás:
  - importar el perfil desde un fichero y, en una segunda prueba aparte (no en Q-T1, S7a), desde el portapapeles;
  - tras pegar, el portapapeles queda vacío en API 28+ y sale el aviso, también si el perfil era inválido;
  - en login e importación, una captura da pantalla negra o se bloquea, y la miniatura de recientes sale en blanco;
  - en la pantalla de inicio, la captura funciona;
  - el campo de contraseña no deja copiar;
  - **cerrar sesión y volver a entrar hace que la lista de vehículos se pida de nuevo**, sin la lista anterior (S1).

  Manual porque no hay emulador en CI.
- **CA19 (manual)** — TalkBack y letra al 200 %, como en la revisión 1.
- **CA20 (manual, Q-T1)** — Procedimiento de la sección siguiente. El resultado se anota en #8, y Tomás la cierra a mano
  (QT8-5 = a).
- **CA21** — Dado un cambio de ruta o un `logout()`, los ViewModel de la ruta anterior reciben `onCleared` y la ruta
  nueva tiene otro `ViewModelStoreOwner`. Con la misma ruta (refresh, giro), el dueño no cambia (S1). Tests:
  `RouteScopesTest` (cuatro casos); `AppViewModelTest` › `logoutClearsScreenStore`, `changeVehicleClearsScreenStore`,
  `refreshSameRouteKeepsStore` y `homeHoldsMinimalVehicle`.
- **CA22** — Dado un texto leído del portapapeles, se pide borrarlo salga bien o mal la importación, y un texto de más
  de `MAX_CHARS` no se convierte a `String` (S2, QT8-3). Tests: `ProfileImportViewModelTest` ›
  `clipboardIsClearedOnEveryRead`, `tooLongClipboardIsNotConverted` y `clipboardNotice`.
- **CA23** — Dado el PR, la lista de componentes del manifiesto fusionado tras añadir las dependencias es igual a la de
  antes (S4). Comprobación: los logs del paso «Componentes del manifiesto del APK debug» en los runs de los pasos 1 y 2,
  y el informe del implementer.
- **CA24** — Dada cualquier ruta, `secureWindow` es `true` exactamente en `Login` e `ImportProfile` (S6, QT8-2). Test:
  `AppViewModelTest` › `secureWindowOnlyOnLoginAndImport`.

---

## Primera prueba con la cuenta real (Q-T1) — procedimiento para Tomás

**Objetivo.** Confirmar en el dispositivo, con un solo intento, cuatro cosas: el login contra Kia (ADR-0002), la lista
de vehículos (ADR-0005), el almacén con `AndroidKeyStore` (ADR-0003) y que arrancar no muestra carga. **Coste
previsto**: como mucho unas 16 peticiones (los pasos del login, *authorize* con hasta 10 redirecciones, y 1 de la
lista), de un tope de 100 al día.

**Antes (sin tocar la cuenta):**

1. El PR de #8 (con `Refs #8`) está mergeado y hay un run de `APK release firmado` sobre `main` que solo Tomás aprueba.
   Se descarga `kia-connect-release-apk` y se comprueban el SHA-256 y la huella del certificado frente al resumen del
   run (README, «APK release», pasos 1-2). Si no coinciden, no se instala.
2. Se desinstala el APK debug si estaba, y se instala el release. **Nunca el debug con la cuenta real.**
3. En el móvil: fecha y hora automáticas, bloqueo de pantalla activo, depuración USB desactivada y conexión estable.
4. **Antes de nada, comprobar que la cuenta funciona en la web o en la app oficial de Kia**, y aceptar ahí cualquier
   condición pendiente.
5. **El fichero del perfil de firma (S7a)**:
   - **nunca** dentro del repo, de un worktree ni del scratchpad de una sesión de agentes;
   - se copia al móvil (por ejemplo a Descargas) por un medio propio, sin nubes de terceros ni mensajería;
   - en esta prueba se usa **solo «Abrir fichero…»**, no «Pegar»: pegar deja el perfil en el historial del
     portapapeles del teclado, que la app no puede borrar;
   - que nadie grabe la pantalla ni capture `logcat`.

**La prueba (un solo intento vigilado):**

6. Abrir la app: tiene que salir «Importar perfil de firma».
   - «Abrir fichero…» y elegir el fichero. Tiene que salir «Perfil importado».
   - **Borrar el fichero del móvil** en ese momento, y **también del ordenador** cuando termine la prueba.
7. Login: usuario y contraseña, con **«Recordar contraseña» desmarcado**. Pulsar «Iniciar sesión» **una sola vez**.
   - No pulsar de nuevo ni salir de la app mientras está el indicador.
   - Puede tardar hasta un par de minutos: cada llamada tiene un límite de 40 s.
8. Si entra, la lista de vehículos se carga sola (1 petición). Elegir el coche: sale la pantalla de inicio con su
   nombre.
9. Cerrar la app (también desde recientes) y abrirla otra vez. Tiene que volver a la pantalla de inicio **sin indicador
   de carga** (S7b). Eso prueba que el almacén descifra en el dispositivo. Que no hay peticiones no se puede ver a mano
   hasta el contador de #9; lo garantiza el test `routesWithoutNetwork`.
10. Bloquear el móvil, desbloquearlo y abrir la app: sigue en la pantalla de inicio.
11. No cerrar sesión: #9 parte de esta sesión. Sin «recordar», cuando caduque el refresh token la app pedirá la
    contraseña. Eso también es un dato útil (H6 de #6).

**Si algo parece raro (S7c).** Si en algún momento parece que la app hace algo que no debe (pide cosas inesperadas,
muestra otra cuenta, hace algo sin que se pulse nada):
- pulsar **«Cerrar sesión»**;
- por prudencia, **cambiar la contraseña en la web de Kia**;
- **no reinstalar**;
- anotarlo en la issue.

**No está verificado** si Kia limita el número de dispositivos registrados por cuenta, ni si avisa por correo de un
acceso nuevo. Si llega un aviso así, es esperable y no es un incidente.

**Si falla, qué hacer.** Regla general: **anotar el mensaje exacto de la pantalla y parar**. Las capturas de login no
funcionan por `FLAG_SECURE`. No reintentar salvo donde se indica. **Nunca borrar los datos de la app ni reinstalar para
«resetear»**: pone a cero el contador de peticiones (ADR-0005) y esconde el problema.

| Mensaje (resumen) | Qué hacer |
|---|---|
| «Usuario o contraseña incorrectos» | Comprobar la contraseña en la web de Kia. Como mucho **un** intento más, otro día u hora. «20 primeros caracteres» solo si la contraseña tiene más de 20. Tres fallos seguidos bloquean el login 15 min |
| «Kia pide aceptar sus condiciones…» | Entrar una vez en la web o la app oficial, aceptar y repetir el paso 7 una vez |
| «La firma de la app oficial ha cambiado…» (9035/9036) | No reintentar. Hace falta un perfil nuevo |
| «Kia rechaza la firma por la hora…» (9037) | Revisar fecha y hora; un intento más |
| «Kia ha bloqueado el acceso…» o «…por exceso de uso…» | **Parar** hasta mañana. No reintentar ni reinstalar. Anotarlo en la issue |
| «Se ha alcanzado el límite diario…» | Parar hasta mañana |
| «Respuesta inesperada de Kia (PASO, HTTP n)» | Parar. Anotar `PASO` y `n` en la issue, sin datos. Es el síntoma esperado de un captcha o de una redirección fuera del IDP (H5 de #6). El orquestador decide la issue de seguimiento |
| «El servidor de Kia no responde…» / «No se ha podido conectar…» | Comprobar la red; un intento más pasados unos minutos |
| «No se pueden leer los datos guardados…» | Anotarlo, «Cerrar sesión» y parar: es un hallazgo de ADR-0003 |
| Error en la lista de vehículos | Un solo «Reintentar» si se ofrece. Si no, anotar y parar |

**Qué anotar en #8.** Sin usuario, VIN, ids ni capturas con datos:
- hasta qué paso llegó;
- el mensaje exacto si falló;
- si hubo que repetir algún paso;
- si los pasos 9 y 10 se comportaron como se espera.

Después Tomás cierra #8 (QT8-5 = a). El documenter de #9, o un PR de documentación, actualiza ADR-0002, ADR-0003 y
ADR-0005 con lo confirmado.

---

## Fuera de alcance

- Pantallas de datos, lectura forzada, «quedan N peticiones hoy» y Ajustes del tope → **#9**.
- `FLAG_SECURE` en la vista en crudo, la ubicación y los viajes → lo decide **#9** (propuesta del auditor).
- Tests de UI de Compose (Robolectric o emulador). Si se abre una issue para valorarlos, **lo decide el orquestador**;
  el planner no la crea.
- Convertir el paso de componentes del manifiesto en una puerta con lista blanca.
- Desactivar el aprendizaje del teclado en el campo de usuario (S8): Compose 1.13.1 no lo permite.
- Pantalla «Licencias», README de usuario y v0.1.0 → **#10**.
- Prellenar el usuario recordado, biometría o PIN.
- Ninguna mejora del lector ni del presupuesto aparte de las tres de la Decisión 10.

## Preguntas abiertas

### Decisiones de Tomás (cerradas en la revisión 2)

- **QT8-1 — Cerrada: (a).** Ficha mínima cifrada en `SELECTED_VEHICLE`, sin VIN, `raw`, año ni matrícula.
  - Opinión del auditor: (a). Minimiza bien y ahorra una petición por arranque, con S1 y S3 resueltos.
- **QT8-2 — Cerrada: `FLAG_SECURE` solo en login e importación.**
  - Opinión del auditor: de acuerdo para #8. Para #9 propone como mínimo la vista en crudo, la ubicación y los viajes
    (anotado para #9).
- **QT8-3 — Cerrada: sí, se borra el portapapeles tras importar** (API 28+), con aviso, y combinado con S2: también si
  la importación falla.
  - Opinión del auditor: sí, también ante un fallo. Además, documentar que el historial del teclado no se borra y que
    la vía preferente es el fichero (pasos 13 y 17, Q-T1 paso 5).
- **QT8-5 — Cerrada: (a).** El PR lleva `Refs #8` y Tomás cierra #8 a mano tras la prueba real.
  - Opinión del auditor: (a). Varios controles solo se verifican en el dispositivo; cerrar antes dejaría «no
    verificado» sin seguimiento.

### Recomendación sin pregunta a Tomás

- **QT8-4 — Sin tests de UI de Compose en CI**, con comprobación manual (CA18, CA19) y reglas sobre fuentes.
  - Opinión del auditor: aceptable. Robolectric añadiría superficie sin cubrir el Keystore ni el `FLAG_SECURE` reales;
    S6 lleva la decisión de `FLAG_SECURE` a JVM.
  - Si se abre una issue para valorarlos, lo decide el orquestador.

### Hipótesis y asunciones (no bloquean; las confirma el run o la prueba real)

- **H8-1 (leído, no ejecutado):** `ViewModel`, `viewModelScope` y un `ViewModelStore` propio funcionan en los tests
  JVM con `Dispatchers.setMain`. Si el run falla por el *dispatcher* principal, el implementer para y lo reporta; no
  añade Robolectric.
- **H8-2 (ahora vigilada, S4):** las librerías de lifecycle no añaden componentes al manifiesto fusionado. Lo comprueba
  CA23.
- **H8-3 (asunción):** `ContentType.Username` basta para el gestor de contraseñas de Tomás.
- **H8-4 (asunción):** un `FLAG_SECURE` aplicado mientras la ruta es segura cubre también la miniatura de recientes.
  Lo confirma CA18.
- **H8-5 (no verificado):** que `OpenDocument` deje elegir un `.json` en el gestor de ficheros de Tomás. Si no, se
  importa por el portapapeles en otro momento, no en Q-T1.
- **H8-6 (leído, no ejecutado):** `viewModel(viewModelStoreOwner = owner, factory = …)` con un dueño que no es
  `HasDefaultViewModelProviderFactory` usa `CreationExtras.Empty`, y la factoría `initializer { }` no las necesita.
- **Legal/ToS:** sigue pendiente de una persona.

---

## Respuesta a 🛡plan

Informe: `security-feat-8-pantallas-login-plan.md` del scratchpad de la sesión. Veredicto: **CHANGES_REQUESTED** (S1
importante, S2-S8 menores). Se incorporan S1-S7. S8 se comprobó en las fuentes y no se aplica, porque Compose 1.13.1 no
ofrece esa opción. Ninguno se rechaza por criterio.

| Hallazgo | Cómo queda resuelto | Dónde |
|---|---|---|
| **S1** [IMP] Los ViewModel de pantalla sobreviven a «Cerrar sesión» y se reutilizan | Confirmado en las fuentes de lifecycle 2.11.1: `ViewModelProviderImpl.kt:48-49` devuelve la instancia existente con la misma clave, y `ViewModelStore.kt:85-89` limpia al vaciar. `RouteScopes`, en Kotlin puro y dentro de `AppViewModel`, da un `ViewModelStoreOwner` por visita y vacía el anterior en cada cambio de ruta. `logout()` pasa por `Loading`; `onCleared` lo vacía todo. Girar el móvil conserva el dueño. `AppRoute.Home` solo lleva el vehículo mínimo. Regla `screenViewModelsUseRouteOwner` | Decisión 1 y 8; Contrato (`RouteScopes`, `AppViewModel`, `KiaConnectRoot`, reglas); pasos 10, 11 y 15; CA21, CA10 y CA18 |
| **S2** El portapapeles solo se borraba si la importación salía bien | Se pide borrarlo siempre que se ha leído texto, salga bien o mal. Se lee solo en el `onClick`. Se compara la longitud antes de `toString()`. Aviso en pantalla; el historial del teclado se documenta | Decisión 7; Contrato (`ProfileImportViewModel`, `ProfileSources`, pantalla); paso 13; CA22 y CA18; QT8-3 |
| **S3** `SELECTED_VEHICLE` podía sobrevivir a un login con otra cuenta | En `fullLogin`, bajo el Mutex y después de los tokens, si el usuario guardado no coincide exactamente (o es ilegible), se borra la selección. El re-login del mismo usuario la conserva | Decisión 8; Contrato (Sesión); paso 7; CA16 |
| **S4** H8-2 no estaba vigilada | Paso de CI nuevo que lista `activity`, `service`, `receiver` y `provider` del manifiesto fusionado con `aapt2`. Un run antes y otro después de las dependencias; diferencia vacía o el implementer para | Contrato (CI); Ficheros; pasos 1 y 2; CA23; H8-2 |
| **S5** Huecos en `noBrowser` | Se añaden `WebView`, `startActivity(` e `Intent.ACTION_`. `res/` sin `http://`, `https://` ni `www.` fuera de los `xmlns` (comprobado: hoy solo los dos `xmlns:android` de los iconos) | Contrato (reglas); paso 16; CA10; Verificación |
| **S6** `FLAG_SECURE` dependía del orden de los `DisposableEffect` | `Screen.secureWindow` derivado de la ruta en `AppViewModel` (test JVM) y un único `SecureWindowEffect(enabled)` en `KiaConnectRoot`. Regla `secureWindowIsCentral` | Decisión 4; Contrato; paso 11; CA24 y CA10 |
| **S7** Precisiones en Q-T1 | (a) El fichero nunca en el repo, un worktree ni el scratchpad; se borra también del ordenador; en Q-T1 solo «Abrir fichero…». (b) El paso 9 dice «sin indicador de carga»; la ausencia de peticiones la prueba `routesWithoutNetwork`. (c) Aviso: «Cerrar sesión», cambiar la contraseña en la web de Kia y no reinstalar; los avisos de Kia o un límite de dispositivos no están verificados y son esperables | Procedimiento Q-T1 (pasos 5, 6 y 9, y «Si algo parece raro»); CA18 |
| **S8** (opcional) Aprendizaje del teclado en el campo de usuario | **No aplicable**. En Compose 1.13.1, `EditorInfo.android.kt:40-182` no pone `IME_FLAG_NO_PERSONALIZED_LEARNING` y `PlatformImeOptions` solo admite `privateImeOptions`. Un `EditText` propio en `AndroidView` cuesta más de lo que aporta. Queda como límite conocido | Decisión 5; tabla de versiones; Fuera de alcance |

**Ficheros**: entran `.github/workflows/android.yml` (paso de S4), `main/ui/RouteScopes.kt` y
`test/ui/RouteScopesTest.kt`. No sale ninguno.

---

## Desviaciones

Lo que el código hace distinto de este plan (fuente: informe del implementer y diff `78cbe06...feat/8-pantallas-login`).
Lo anterior se conserva como se aprobó.

1. **`AccountSecretsTest` entra en «Tests modificados»** (autorizado). `logoutClearsEverything` guarda también
   `SELECTED_VEHICLE` antes de la aserción `storedEntries() == SecureEntry.entries.toSet()`; no se debilita.
2. **KDoc de `AppGateway`** reescrito sin nombrar el núcleo de la sesión ni `AppContainer` (autorizado), porque
   `sessionIsNotExposed` prohíbe esas palabras en `ui/`. El plan decía «Lo implementa AppContainer».
3. **`WiringRulesTest`**: la lista de palabras prohibidas es `listOf(a, b) + listOf(c, d)`, para no disparar
   `kia-fingerprint-triplet` de gitleaks. Efecto colateral: el borrado de `PlaceholderScreen.kt` quedó en el commit del
   paso 8 (`e39e87a`), de modo que los commits intermedios 8 a 10 no compilan por separado; el SHA final sí.
4. **`SecureWindowEffect` usa `SideEffect`**, no `LaunchedEffect(enabled)`: la marca se pone al aplicar la composición,
   antes de dibujar el primer fotograma seguro. Solo toca la ventana si cambia el estado. Sigue siendo un único efecto.
5. **Contrato de `AppViewModel` ampliado**: `onVehicleChosen(vehicle, saved: Boolean = true)` (para
   `SELECTION_NOT_SAVED`) y `dismissNotice()` (para el *snackbar*).
6. **Mensajes de `SourceProblem`** como constantes de `ProfileImportViewModel` (`MESSAGE_*`), no de `strings.xml`: el
   ViewModel no usa recursos de Android.
7. **`SelectedVehicleCodec` más estricto**: quita caracteres de control de los nombres (la ficha no pasa de 1024
   caracteres) y guarda como `null` un `typeCode` o `ccs2` fuera de forma. Así `minimal(v) == decode(encode(v))`.
8. **`ProfileImportScreen`**: con `Done` muestra «Perfil importado» y «Continuar», en lugar de navegar en el acto, para
   que se lea el aviso del portapapeles.
9. **Ayudantes compartidos** (`ScreenColumn`, `ScreenTitle`, `StatusText`, `BusyIndicator`, `LogoutConfirmDialog`)
   `internal` en `ui/UnreadableScreen.kt`, porque la lista de ficheros es cerrada.
10. **`KiaConnectRoot`**: `Scaffold` con *snackbar*; `key(screen.owner.generation)` para que cada visita sea una
    composición nueva; `BackHandler` activo solo en `ImportProfile(UPDATE)`.
11. **`VehiclesViewModel`**: los `ReadError` fuera de la tabla (`ForceDenied`, `Unsupported`, `InvalidVehicle`) dan
    `NONE`; la acción `LOGIN` lleva a `Login(NEEDS_PASSWORD)`.
12. **Tests y ayudantes extra**: `SelectedVehicleCodecTest.rejectsBadOptionalFields`,
    `SessionManagerTest.loginWithSameUserKeepsSelection`, `FakeAppGateway.sessionGate`, `logoutGate` y
    `forgetSelectedGate`.
13. **Corrección del BOM**: `BoundedTextReader` compara el BOM por código (`0xFEFF`) porque un BOM literal en la fuente
    daba un error de lint `ByteOrderMark`.
14. **Pasos agrupados**: los pasos 2 a 4 se verificaron juntos en un run; las cadenas nuevas entraron con el paso 11.
15. **Correcciones de la pasada `impl` del `security-auditor`** (ambas menores):
    - S-i1: mientras `loggingOut`, `AppViewModel.go()` solo admite `Loading` y `Unreadable`
      (`AppViewModelTest.changeVehicleDuringLogoutDoesNotNavigate`).
    - S-i2: `readUri` captura `IOException` y `RuntimeException` (el plan decía `SecurityException`), sin guardar la
      excepción; como no se puede probar en JVM, la vigila `UiRulesTest.readUriCatchesProviderFailures`.
16. **Evidencia**: run verde sobre el SHA del código, https://github.com/techtsantana/kia-connect-android/actions/runs/50479310206
    (373 tests, 0 fallos; lint 0 errores). Lista de componentes del manifiesto igual antes y después de las
    dependencias (CA23). `docs/perfil-de-firma.md` y el ADR-0003 se actualizaron como pedía el paso 17.
17. **Sin verificar** (falta dispositivo o Q-T1): CA18, CA19 y CA20; ver «Interfaz (`ui/`)» en `AGENTS.md`.

