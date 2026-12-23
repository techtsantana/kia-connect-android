# ADR-0006 — UI con ViewModel por ruta, frontera `AppGateway` y vehículo elegido cifrado

- **Estado:** Aceptada
- **Fecha:** 2026-12-19
- **Tarea:** #8 (parte de #1). El PR lleva `Refs #8`; Tomás cierra la issue tras la prueba real (Q-T1).
- **Decide:** Tomás (vehículo elegido, `FLAG_SECURE`, borrado del portapapeles, cierre de la issue)

## Contexto
Primeras pantallas reales: importar el perfil de firma, login y selección de vehículo. #9 seguirá el mismo patrón. La UI
maneja contraseña, texto del perfil y el VIN, en un repo público y sin emulador ni tests de UI en CI. Había que
decidir cómo se separa la UI del núcleo, cuánto vive en memoria cada pantalla y qué se guarda en disco.

## Decisión
- **Activity única, un ViewModel por pantalla y un `AppViewModel` raíz** que elige la ruta (`AppRoute`). Sin librería de
  navegación.
- **La UI solo ve `ui/AppGateway`**, que implementa `AppContainer`. `AppContainer.session` es `private`, así que la UI no
  alcanza `SessionManager.logout()` y se salta el lector (S7 de #7).
- **Un `ViewModelStore` por visita a cada ruta** (`ui/RouteScopes.kt`, Kotlin puro). Cambiar de ruta o cerrar sesión
  vacía el anterior (`onCleared`, `viewModelScope` cancelado). Girar el móvil conserva el dueño, así que no repite la
  petición. Los ViewModel de pantalla se crean con `viewModel(viewModelStoreOwner = screen.owner, …)`.
- **`FLAG_SECURE` solo en `Login` e `ImportProfile`** (ampliado en #9, ver «Enmienda de #9»). `Screen.secureWindow` se deriva de la ruta en `AppViewModel` (se
  prueba en JVM) y un único `SecureWindowEffect` en `KiaConnectRoot` lo aplica con `SideEffect`.
- **La contraseña, fuera del estado restaurable.** Usuario y contraseña viven en `remember { TextFieldState() }` del
  composable; el ViewModel los recibe en `submit()` y no los guarda. Se limpian al salir. Al girar se pierde lo escrito.
- **Importación del perfil sin permisos nuevos:** «Abrir fichero…» (SAF, sin permiso persistente, lectura acotada a
  `4 × MAX_CHARS` bytes en UTF-8 estricto) y «Pegar del portapapeles». El portapapeles se lee solo al pulsar el botón,
  con `ClipData.Item.text` (nunca `coerceToText`), y un texto de más de `MAX_CHARS` no se convierte a `String`. Se
  borra siempre que se haya leído texto, salga bien o mal la importación: `clearPrimaryClip()` en API 28+; en 26-27 la
  pantalla pide al usuario que lo borre. El historial del portapapeles del teclado no se puede borrar.
- **`SELECTED_VEHICLE`**: ficha mínima cifrada (`SelectedVehicleCodec`, JSON v1 (v2 desde #36, ver la enmienda): `vehicleId`, `nickname`,
  `vehicleName`, `typeCode`, `ccs2`), **sin VIN, `raw`, año ni fecha de registro**. Se guarda bajo el `Mutex` de
  `SessionManager`, se borra con «Cerrar sesión» y al entrar con otro usuario (S3). Arrancar la app no hace peticiones.
  `AppRoute.Home` solo lleva la versión mínima (`SelectedVehicleCodec.minimal`).
- **Sin navegador ni enlaces**: ni código ni `res/` abren o contienen URL (`UiRulesTest.noBrowser`). El aviso de
  consentimiento pendiente no lleva enlace.
- **Sin tests de UI de Compose** (ni Robolectric): ver consecuencias.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **`AppViewModel` + `RouteScopes` + `AppGateway`** | Probable en JVM con `FakeAppGateway`; los datos de una ruta mueren al salir; la UI no ve el núcleo | `RouteScopes` es código propio sin precedente en el repo |
| Navigation Compose con rutas tipadas | Estándar | Exige el plugin de compilador de kotlinx-serialization, que el repo evita; para cinco pantallas sobra — descartada |
| `viewModel(key = "<ruta>")` en el store de la Activity | Poco código | La misma clave devuelve la misma instancia y el store solo se vacía al terminar la Activity: los datos de la cuenta sobreviven a «Cerrar sesión» — descartada |
| `ViewModelStoreOwner` en `remember` con `clear()` en `onDispose` | Sencillo | Girar el móvil también lo destruye y se repetiría la petición — descartada |
| Contraseña en el ViewModel o en `SavedStateHandle` | Sobrevive al giro | `SavedStateHandle` va al `Bundle` restaurable; el ViewModel la retendría más tiempo — descartada |
| `FLAG_SECURE` en toda la app | Máxima protección | Impide al usuario capturar sus propios datos — descartada por Tomás |
| Guardar solo `vehicleId` | Mínimo | Una petición en cada arranque en frío; el id es sensible y no puede ir sin cifrar — descartada por Tomás |
| Guardar el `Vehicle` entero | Sin conversión | `raw` lleva el VIN — descartada |
| Vehículo en `request_limits` | Ya existe | ADR-0005: ese fichero no admite identificadores — descartada |
| Robolectric + `ui-test-junit4` | Cubre composables | Descarga `android-all` en cada run, más tiempo y cadena de suministro, `ui-test-manifest` añade una Activity al manifiesto debug y su soporte de `targetSdk` 36 / `compileSdk` 37.1 no está verificado; tampoco cubriría el Keystore ni el `FLAG_SECURE` reales (QT8-4) — descartada |

## Consecuencias
- La UI solo habla con `AppGateway`. `WiringRulesTest.sessionIsNotExposed` falla si `ui/` nombra `SessionManager`,
  `AccountSecrets`, `SecureStore` o `AppContainer`, o si `session` deja de ser `private`.
- #9 hereda `AppGateway`, `RouteScopes`, `Screen.secureWindow` y `Home` con el vehículo mínimo. `budget` y `reader`
  siguen públicos en `AppContainer` para #9.
- `SELECTED_VEHICLE` entra en el conjunto cerrado de [ADR-0003](0003-almacen-de-secretos.md) (enmienda ahí).
- **Lo que no se ve en JVM se vigila por otras vías:** `UiRulesTest` sobre las fuentes, el paso de CI «Componentes del
  manifiesto del APK debug» y la prueba manual (Q-T1, CA18, CA19). Quedan **sin verificar en dispositivo**:
  `FLAG_SECURE` real y la miniatura de recientes, el borrado del portapapeles en API 28+ y el aviso en 26-27, el selector
  SAF, el autocompletado y `viewModel(viewModelStoreOwner = …)` con un dueño sin factoría por defecto (H8-6).
- El campo de usuario puede alimentar el aprendizaje del teclado: Compose 1.13.1 no permite pedir
  `IME_FLAG_NO_PERSONALIZED_LEARNING`. Límite conocido.
- Revisar la decisión de no tener tests de UI si la UI de #9 crece, o si aparece un fallo de composición que solo se vea
  en dispositivo; lo decide el orquestador, que valora si abrir una issue.

## Enmienda de #9 ([ADR-0007](0007-pantallas-de-datos.md))
- **`FLAG_SECURE` se amplía** (QT9-1 = (a), decide Tomás; cambia la decisión QT8-2): además de `Login` e `ImportProfile`,
  son seguras las secciones `RAW`, `LOCATION`, `TRIPS` y `STATS` de `Home` (`AppViewModel.SECURE_SECTIONS`). `OVERVIEW`,
  `STATUS` y `SETTINGS` admiten capturas. Sigue decidiéndolo `AppViewModel` y aplicándolo el único `SecureWindowEffect`.
- `AppContainer.budget` y `reader`, que esta decisión dejaba públicos para #9, pasan a `private`: la UI los alcanza solo
  por `AppGateway` (`WiringRulesTest.coreIsNotExposed`).
- `noBrowser` gana una excepción con nombre, `geo:` en `ui/home/MapsLauncher.kt` (ADR-0007).
- Sigue sin haber tests de UI de Compose; lo no verificado en dispositivo de #9 está en ADR-0007.
- **Actualizado en #10:** el selector de ficheros quedó confirmado en Q-T1 (#8), y las capturas por sección, en Q-T9 (ADR-0007). Siguen sin verificar el
  borrado del portapapeles y el autocompletado.

## Enmienda de #36 ([ADR-0012](0012-rutas-del-estado-y-ficha-del-coche.md))
- **La ficha de `SELECTED_VEHICLE` sí guarda ahora el año del modelo y la fecha de alta** (sin hora), cifrados; lo decidió Tomás el 2026-12-22 y cambia la
  exclusión de arriba. Siguen fuera el VIN y `raw`; el color tampoco entra, porque, hasta donde se sabe, solo llega un código sin tabla (ADR-0012).
- Formato v2, con esos dos datos en `details`. La v1 se sigue leyendo. Ajustes los enseña y admite capturas.
- Arrancar con el coche elegido sigue sin hacer peticiones.

## Enmienda de #38 ([ADR-0013](0013-historial-cifrado-de-lecturas.md))
- **Olvidar el coche olvida también su historial de lecturas.** «Cambiar de vehículo» borra primero el historial y después la ficha, y pide confirmación si hay lecturas o no se
  puede saber. Entrar con otro usuario borra los dos; la comparación sigue siendo exacta.
- **Un usuario guardado que no se puede leer ya no cuenta como otro**: el login falla con `StorageUnavailable`, antes de gastar peticiones y sin borrar nada.
- `HISTORY` («Evolución») se suma a las secciones con `FLAG_SECURE`.
