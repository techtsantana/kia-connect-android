# Plan — #6 · Iniciar sesión en Kia Connect Europa y renovar el token

Issue #6 (`enhancement`, `en-curso`, `prioridad:alta`; «Parte de #1. Requiere la build no depurable firmada», sin
comentarios). Es la T4 del plan de la v1 (`docs/superpowers/plans/2026-12-16-1-v1-solo-lectura.md`, §A fila T4, §C,
P1, P2, P7) y recoge los pendientes que #4 dejó para esta tarea (ADR-0003, «Consecuencias»). Base: `main` @ `3b939ee`.
Fecha: 2026-12-17. Autor: planner. Rama propuesta: `feat/6-login-kia-europa`. Estado: **revisión 3, listo para
implementar**. Tomás dio OK previo a los planes de #3 a #10 y ha resuelto Q-T1 y Q-T2 (ver «Preguntas abiertas»).

**Revisión 3 (2026-12-18).** Tomás responde a las dos preguntas abiertas:

- **Q-T1 = (a).** La primera prueba con la cuenta real se hace en #8, con el APK release de #5, y se mantiene el orden
  #6 → #7 → #8. El documenter corrige ADR-0003 y AGENTS.md, que hoy dicen que la primera prueba real es la de #6.
- **Q-T2.** Los hosts de Kia **no** son valores de P1 y van en el código (`KiaEuEndpoints.PRODUCTION`). Aun así, no se
  escriben en este plan, ni en el ADR-0002 ni en AGENTS.md, salvo lo que ya está versionado en el plan de la v1.

Cambian: el estado, la Decisión (punto 2 y alternativas), el ADR-0002 redactado, los pasos 10 y 17, Verificación,
CA29 y «Preguntas abiertas», donde las dos quedan cerradas.

**Revisión 2 (2026-12-17).** Incorpora la pasada 🛡plan (`security-feat-6-login-kia-europa-plan.md` del scratchpad,
CHANGES_REQUESTED: S1 y S2 importantes, S3-S9 menores). Todos corregidos; ninguno rechazado. Cambian: los vectores del
Stamp (S1); las reglas de URL y de excepciones de OkHttp (S2); el reintento con contraseña recordada (S3); las
redirecciones por origen (S4); una quinta regla de gitleaks y la lista blanca del triplete (S5, S6); la época al empezar,
`AppContainer` y dos métodos nuevos de `SessionManager` (S7); CA5 y CA11, y lo verificado de OkHttp en logcat (S8);
el dato de Q-T2 (S9). Q-T1 y Q-T2 quedaron abiertas con la opinión del auditor; las cerró la revisión 3. Detalle en «Respuesta a
🛡plan», al final.

**Regla de este documento (P1 = A).** Aquí no aparece ningún valor sacado de la app oficial de Kia: ni identificadores
de cliente, ni ids de servicio o aplicación, ni piezas de firma, ni la clave del Stamp, ni versiones o nombres de
paquete de la app, ni agentes de usuario. Tampoco los hosts: no son valores de P1 y van en el código, pero por
decisión de Tomás (Q-T2) no se escriben aquí. Se describe la **forma** (nombres de
campo, pasos, códigos) y se cita el origen por `fichero:línea` de upstream. Los valores de ejemplo son **sintéticos**:
empiezan por `TEST`, o por `VEVTV` (el base64 de «TEST»), o son UUID `00000000-0000-0000-0000-0000000000NN`.

**Tramo: Compleja.** Unos 45 ficheros entre código, tests, CI y docs. Entran dos dependencias nuevas (OkHttp 5.5.1 y
`kotlinx-coroutines-core` 1.11.0, más MockWebServer en test), el primer permiso (`INTERNET`), criptografía (HMAC, RSA,
XOR), un protocolo de terceros sin documentación oficial y los primeros secretos reales que viajan por la red. El
riesgo está en cuatro sitios:

1. Que un token, la contraseña, la cookie de sesión o un valor del perfil acabe en un log, en el `message` de una
   excepción, en un informe público de CI o en el repo.
2. Que el protocolo portado no sea byte a byte el de upstream: la firma o el Stamp fallarían, y solo se notaría con la
   cuenta real.
3. Que un `logout` concurrente con una renovación deje un token guardado (pendiente de #4).
4. Que **nada de esto se pueda probar contra Kia en esta tarea**: no hay pantalla y el APK debug no se usa con la
   cuenta real (ver Q-T1).

---

## Contexto

**Qué se pide (resumen propio).** Implementar, sin interfaz, el inicio de sesión en Kia Connect Europa con usuario y
contraseña por el flujo actual de la API: registro del dispositivo, *authorize*, clave RSA, *signin*, canje del código
por tokens CCI y canje CCI → CCS. Además, la renovación del token con el margen de upstream y el reintento con la
contraseña recordada. Los valores de la app oficial salen del **perfil de firma** que el usuario importa (P1 = A): esta
tarea lo **lee y lo valida**, y no tiene pantalla para importarlo. Los errores llegan como valores, con mensajes
propios. La firma caducada se traduce a «actualiza el perfil». Red solo HTTPS con las anclas del sistema y sin
interceptor de log. Reglas de `gitleaks` por forma. ADR-0002. Tests con MockWebServer. El resumen coincide con el cuerpo
de #6. Hay una sola ampliación, que sale de ADR-0003: la instancia única de `SecureStore`, cancelar las escrituras antes
de `logout` y el estado que permite ofrecer «Cerrar sesión».

**Alcance frente a la v1 (decisión del planner, justificada):**

- **La pantalla de importación del perfil y la de login no entran.** El troceado de #1 pone «pantallas de login» en
  #8, y AGENTS.md («Datos sensibles», P1) dice que la pantalla de importación y la validación del perfil son de otra
  tarea. Aun así, esta tarea **sí valida** el perfil (`SigningProfileParser`), porque el login no puede usar un perfil
  sin validar. #8 solo tendrá que llamar a `SigningProfileParser.parse` antes de `AccountSecrets.saveSigningProfile`.
- **La lista de vehículos no entra.** Es la primera lectura de `ccapi` y va con el cliente de lectura y el presupuesto
  de #7. Esta tarea entrega el `AccessGrant` (token CCS + `deviceId`) que #7 usará.
- **La comprobación manual con la cuenta real** (fila T4 del plan v1: «login OK, lista de vehículos») **no se puede
  hacer aquí**: no hay pantalla, ni lista de vehículos, y con el APK debug no se usa la cuenta real (AGENTS.md,
  «Distribución del APK», regla 2). Ver Q-T1.

**Comprobado en el repo (`main` @ `3b939ee`):**

- `core/secure/SecureStore.kt`: `SecureEntry` = `USERNAME`, `PASSWORD`, `CCI_ACCESS_TOKEN`, `CCI_REFRESH_TOKEN`,
  `CCS_ACCESS_TOKEN`, `CCS_REFRESH_TOKEN`, `DEVICE_ID` y `SIGNING_PROFILE`. Nadie escribe todavía las entradas de
  token: `SecureStoreFactory.create` no tiene llamadas (`git grep -n "SecureStoreFactory.create" -- app/src/main` solo
  da su definición). La Q4 del plan de #4 dejaba renombrarlas «sin migración».
- `core/secure/AccountSecrets.kt`: `saveLogin`, `username`, `rememberedPassword`, `forgetPassword`, `deviceId()` (que
  hace `getOrPut` de un UUID aleatorio), `saveSigningProfile`, `signingProfile` y `logout()` (= `store.clear()`). No
  hay forma de saber si una entrada existe sin descifrarla: `get` devuelve `null` tanto si no existe como si no se puede
  descifrar.
- `data/secure/SecureStoreFactory.kt`: `create(context)` crea un `AndroidKeystoreKeyProvider` nuevo en cada llamada
  (pendiente S10 de #4).
- `core/api/KiaResponseParser.kt:23` (`Json { exceptionsWithDebugInfo = false }`) y `:48-62` (excepción descartada sin
  guardarla) son el patrón de parseo. `:63-101` es el envoltorio `retCode`/`resCode`/`resMsg`, que también usa el
  registro del dispositivo.
- `AndroidManifest.xml`: sin permisos, sin `android:name` de `Application` y sin `networkSecurityConfig`.
  `BackupRulesTest.noPermissions` (`core/BackupRulesTest.kt:41-48`) **falla** en cuanto se añada `INTERNET`: hay que
  cambiarlo en este PR.
- `NoLoggingInMainSourcesTest` busca `android.util.Log`, `Log.x(`, `println(`, `print(`, `System.out|err`,
  `printStackTrace(` y `Timber` en `src/main`. `FixturePrivacyTest` recorre todo `fixtures/` y falla ante JWT (`eyJ`),
  emails y UUID no ficticios, entre otras formas. Las fixtures nuevas tienen que pasarlo.
- `.github/workflows/android.yml`: el job `secrets-scan` ejecuta `gitleaks git --redact --no-banner .` con las reglas
  por defecto. **No existe `.gitleaks.toml`.** Gitleaks 8.30.1 carga `(target path)/.gitleaks.toml` si existe
  (README de gitleaks en `v8.30.1`, «order of precedence», punto 4), y `[extend] useDefault = true` mantiene las reglas
  por defecto.
- Historial del repo (`git log --all -p`, comprobado hoy en local sin imprimir valores). Los únicos UUID son los
  ficticios `0000…00NN` y `0000…abcd`. No hay ninguna cadena entre comillas con forma base64 con relleno de 40-120
  caracteres, ni ningún triplete de cadenas alfanuméricas de 8-32, ni ningún `gitleaks:allow`. Las reglas nuevas no
  deberían dar falsos positivos en el historial actual (lo confirma el run).
- `.claude/agents/` no existe en el repo: **no hay agentes propios** (pendiente; aplica la cadena global).
- Local: sin JDK 17 ni Android SDK. **Ningún Gradle en local**; la verificación es el run de `APK Android`.

**Fuente primaria del protocolo.** `hyundai_kia_connect_api` descargada hoy por `gh api …/contents/…?ref=<sha>` a un
directorio vacío del scratchpad, leída y no ejecutada:

- Commit fijado en `THIRD_PARTY_NOTICES.md`: `125bf82d93e5b7b8fd3f683acab15b11070a4ede`. Los números de línea de este
  plan son de ese commit.
- HEAD de upstream hoy: `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` (2026-12-17). Le saca 3 commits a `125bf82`
  (`gh api …/compare/125bf82…e1b02af`), y solo uno toca la autenticación: `0ebd1d33`, «treat HTTP 5xx on CCI auth as a
  server error, not a credential failure» (#1659). Añade `_raise_for_server_error` tras *authorize*, *certs*,
  *signin*, canje de código, canje CCS y *refresh*, y hace que un 5xx en *refresh* **no** caiga al login completo.
  `cci_fingerprint.py`, `ApiImplType1.py` y `const.py` no cambian entre los dos commits. **Esta tarea porta el
  comportamiento de `e1b02afe`**, y los ficheros nuevos derivados se registran con ese commit (paso 15).

**Versiones leídas hoy de la fuente oficial:**

| Pieza | Valor | Fuente |
|---|---|---|
| `com.squareup.okhttp3:okhttp` | **5.5.1** (última; `lastUpdated` 2026-10-22). Módulo KMP: en Android se resuelve a `okhttp-android` 5.5.1 y en JVM a `okhttp-jvm` | `repo1.maven.org/.../okhttp/maven-metadata.xml`, `okhttp-5.5.1.module` |
| `okhttp-android` 5.5.1 (AAR) | `minCompileSdk=37`, `minAndroidGradlePluginVersion=1.0.0`. Dependencias: `okio` 3.18.1, `kotlin-stdlib` 2.2.21, `androidx.annotation` 1.10.0 y `androidx.startup:startup-runtime` 1.2.0 (`minCompileSdk=34`). Su manifiesto declara `INTERNET` y un `androidx.startup.InitializationProvider` con `exported="false"` (inicializador `okhttp3.internal.platform.PlatformInitializer`). Trae `proguard.txt` | `aar-metadata.properties` y `AndroidManifest.xml` de los AAR de Maven Central y `dl.google.com` |
| `com.squareup.okhttp3:mockwebserver3` | **5.5.1**. Su `.module` depende de `com.squareup.okhttp3:okhttp:5.5.1` (no de `okhttp-jvm`), así que en el classpath de test **no duplica** OkHttp | `mockwebserver3-5.5.1.module` |
| API de `mockwebserver3` 5.5.1 | `MockWebServer` (`Closeable`), `Dispatcher`, `MockResponse.Builder().code().addHeader().setHeader().body(String).build()`, `RecordedRequest.method/url/target/headers/body: ByteString?` | `mockwebserver/src/main/kotlin/mockwebserver3/{MockResponse,RecordedRequest}.kt` en la etiqueta `parent-5.5.1` |
| OkHttp Android en un test JVM sin Robolectric | `PlatformRegistry.findPlatform()`: si `Build.VERSION.SDK_INT == 0` (el `android.jar` simulado de AGP), usa la plataforma JVM. `AndroidLog.enable()` captura la `RuntimeException` de los *stubs* e imprime un aviso en stderr | `okhttp/src/androidMain/kotlin/okhttp3/internal/platform/PlatformRegistry.kt` y `.../android/AndroidLog.kt` en `parent-5.5.1` (**leído, no ejecutado**) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | **1.11.0** (última estable). Hoy llega 1.9.0 de forma transitiva por DataStore 1.3.0; con la declaración explícita, Gradle la sube a 1.11.0. Pide `kotlin-stdlib` 2.2.20 (el proyecto usa 2.4.21) | `maven-metadata.xml`; POM de `kotlinx-coroutines-core-jvm` 1.11.0; POM de `datastore-core-android` 1.3.0 |
| `okio` | DataStore pide 3.17.0 y OkHttp 3.18.1: Gradle resuelve **3.18.1** | POM de `datastore-preferences-core-android` 1.3.0 y `okhttp-5.5.1.module` |
| OSV | Sin avisos para `okhttp` 5.5.1, `okhttp-android` 5.5.1, `mockwebserver3` 5.5.1, `okio` 3.18.1, `startup-runtime` 1.2.0 ni `kotlinx-coroutines-core` 1.9.0/1.11.0 | `POST https://api.osv.dev/v1/query` (respuesta `{}` para cada uno) |
| Gitleaks 8.30.1 | `[extend] useDefault = true`, `[[rules]]` con `id`, `regex`, `secretGroup`, `entropy`, `keywords`, `path`, y `[[rules.allowlists]]` con `regexTarget`/`regexes`. Comandos `git`, `dir` y `stdin`. Formatos de informe `json` y `csv` | README de `gitleaks/gitleaks` en `v8.30.1`, sección «Configuration» |

---

## Contraste de la investigación

No hay informe de exploración propio de #6. Se contrastan las afirmaciones del **plan v1** (fila T4, §C y la tabla de
contraste de su investigación) contra upstream en `125bf82` (y `e1b02afe` cuando cambia):

| Punto | Qué decía el plan v1 / su informe | Fuente primaria | Conclusión |
|---|---|---|---|
| Contraseña cifrada con RSA a partir de la JWK de `/auth/api/v1/accounts/certs` | sí | `KiaUvoApiEU.py:272-286`: `retValue.{kid,n,e}`, n y e en base64url, PKCS#1 v1.5 y salida en hex | **verificado** |
| Canje código → CCI con X-Fingerprint | sí | `cci_auth.py:127-175`: `POST {cci}/auth/v1/token?code=…` firmado. Si la puerta lo rechaza, vuelve a una ruta *legacy* (`domain/api`) sin firmar, con otra identidad de cliente | **verificado**. La ruta *legacy* **no se porta** (Decisión) |
| Canje CCI → CCS | sí | `cci_auth.py:177-252`: `POST {cci}/auth/v1/token-exchange?serviceType=CCS` firmado, con las cabeceras de token; `accessToken` o `ccsAccessToken`; `expiresTime` = duración en segundos | **verificado** |
| Registro del `deviceId` | sí | `ApiImplType1.py:2259-2285`: `POST {ccapi}/api/v1/spa/notifications/register` con Stamp, responde `resMsg.deviceId`. `KiaUvoApiEU.py:191-203`: si falla, usa un UUID aleatorio | **verificado**. Matiz: el `deviceId` de la región 1 lo **asigna el servidor**; el UUID aleatorio es el plan B. Ninguno sale del hardware (§C.1 se cumple) |
| Stamp | sí | `ApiImplType1.py:2254-2257`: base64(XOR(clave, `"<ccsp-application-id>:<epoch en segundos>"`)), hasta la longitud más corta | **verificado** |
| Renovación con margen de 360 s | sí | `const.py:46-49` (360 s de margen, 300 s de suelo); `cci_auth.py:240-251`: el margen se resta a la duración del **token CCS** | **verificado**. Matiz: la caducidad que manda es la del CCS |
| Si falla el refresh, reintento con la contraseña guardada | sí (`KiaUvoApiEU.py:385-392`) | `KiaUvoApiEU.py:377-392` en `125bf82`; en `e1b02afe` (`0ebd1d33`) un 5xx **no** cae al login | **verificado**, con el cambio de upstream incorporado |
| `9035/9036/9037` → «la firma ha cambiado» | sí | `cci_fingerprint.py:70-89`: solo con HTTP 4xx y JSON con `code` en {9035, 9036, 9037}. 9035 = falta la cabecera, 9036 = firma incorrecta, 9037 = hora fuera de ventana | **verificado**. Matiz: 9037 también puede ser la hora del móvil (mensaje propio) |
| Consentimiento pendiente | sí | `KiaUvoApiEU.py:326-330`: `Location` sin `code` que contiene `/web/v1/user/authorization` | **verificado** |
| Bloqueo WAF «abusing» | sí | `KiaUvoApiEU.py:265-270`: `abusing` en el cuerpo o `/error?status=400` en la URL final de *authorize* | **verificado** |
| Contraseña truncada a 20 caracteres | «solo como reintento explícito» | `KiaUvoApiEU.py:331-342`: upstream solo lo **sugiere** en el mensaje; no trunca | **verificado**; el truncado lo pide el usuario (`truncatePasswordTo20`) |
| Refresh por `/auth/v2/token-refresh` | sí | `KiaUvoApiEU.py:394-487`: cuerpo JSON con 7 campos, firmado **sobre el cuerpo**; la respuesta conserva los valores previos si falta un campo; la cookie `t=` de `Set-Cookie` puede traer un *exchangeable token* nuevo; después, nuevo canje CCS | **verificado** |
| §C.1: tokens «CCI y CCS, access y refresh» | 4 entradas | `Token.py` y `KiaUvoApiEU.py:364-375`: **no hay refresh CCS**. El conjunto CCI tiene 7 campos (`accessToken`, `refreshToken`, `exchangeableAccessToken`, `exchangeableRefreshToken`, `nonCcsToken`, `nonCcsRefreshToken`, `idToken`) más el token CCS y su caducidad | **corregido**: una sola entrada `SESSION_TOKENS` (Decisión) |
| Cookies e idioma antes del login | — (no lo mencionaba) | `KiaUvoApiEU.py:204-205` llama a `_get_cookies` (`:1191-1206`, *authorize* antiguo en `ccapi`) y a `_set_session_language` (`ApiImplType1.py:2247-2252`). El flujo CCI no usa su resultado: va por su propia sesión (`:256`) | **no verificado** que sobren. Se omiten (H1 en «Preguntas abiertas») |
| Login sin captcha | sí | Solo el código de upstream | **no verificado** (como en el plan v1); depende de Q-T1 |
| Cuota EU | 200/día, wiki | sin fuente | **no verificado**. El presupuesto es de #7; aquí solo el gancho `RequestGate` |

---

## Decisión

**Flujo CCI + CCS de la región 1 portado de upstream (`e1b02afe`) sin las rutas *legacy*.** Va en dos capas. En
`core/auth/` (Kotlin puro), el perfil, la firma, el Stamp, el cifrado de la contraseña, los errores, los tokens y un
`SessionManager` con *single-flight*. En `data/net/` (OkHttp, sin `android.*`, probado en JVM con MockWebServer), el
cliente HTTP y las llamadas. Los hosts van en el código; todo lo que identifica a la app oficial va en el perfil.

Piezas y por qué:

1. **Perfil de firma v1 con formato cerrado.** Un JSON propio (`format`, `version`, 20 campos con nombre fijo) que
   lleva **todos** los valores de la app oficial: identidad OAuth, identidad CCI, piezas HMAC, ids `ccsp-*`, clave del
   Stamp, `pushType` y los agentes de usuario. Se rechazan los campos desconocidos, y la forma de cada campo se valida
   con su patrón. Los mensajes de error nombran el **campo**, nunca el valor.
2. **Hosts y rutas en el código, no en el perfil.** Así un perfil importado (un fichero de terceros, en el fondo) no
   puede mandar la contraseña ni los tokens a otro servidor. Las rutas, los nombres de cabecera, `X-Brand`/`X-Region`,
   el idioma `en`, la zona `Europe/Berlin` y los parámetros `lang`/`state`/`country` son forma del protocolo. Tomás lo
   confirma (Q-T2, revisión 3): los hosts no son valores de P1. Solo se escriben en `KiaEuEndpoints.PRODUCTION`.
3. **Sin rutas *legacy*.** Ante un rechazo de la puerta de firma (9035/9036/9037), upstream reintenta por
   `domain/api` sin firmar y con otra identidad de cliente (`cci_auth.py:84-125`, «transitional - report this log so
   the fallback can be removed»). Portarla supone más valores de la app en el perfil y más superficie a cambio de una
   ruta que upstream quiere quitar. Aquí ese rechazo es `SigningProfileOutdated`: el mensaje pide actualizar el perfil.
4. **Los tokens, en una sola entrada `SESSION_TOKENS`** (JSON propio con versión), en lugar de las 4 entradas
   provisionales de #4. Los 8 valores se renuevan siempre juntos, así que escribirlos de una vez evita estados a medias
   (CCI nuevo con CCS viejo). Los motivos con que ADR-0003 descartó «un solo blob» (quitar solo la contraseña, perderlo
   todo) no aplican a un conjunto que siempre cambia entero. Nadie ha escrito nunca las entradas viejas: no hay
   migración.
5. **`deviceId` asignado por el servidor**, con el UUID aleatorio de `AccountSecrets.deviceId()` como plan B (como
   upstream). El registro se repite en cada login completo, como upstream; en una renovación no.
6. **Errores como valores** (`AuthResult`/`AuthError`), sin cuerpo, cabeceras ni excepción guardada. Upstream mete
   `resp.text[:200]` en sus excepciones (`cci_auth.py:147-150`); eso **no se porta**.
7. **`SessionManager` con un `Mutex` y una época.** Todas las operaciones se serializan: dos llamadas concurrentes
   provocan una sola renovación. `logout()` sube la época, cancela lo que esté en marcha, espera a que termine y borra
   bajo el mismo `Mutex`. Cada operación comprueba la época **al empezar** (con un `logout` en curso no arranca) y otra
   vez antes de escribir; si cambió, no escribe. Las escrituras de la cuenta que hará la UI de #8 (importar el perfil,
   olvidar la contraseña) también pasan por `SessionManager`; `AppContainer` no expone `AccountSecrets`.
8. **Red**: OkHttp con `retryOnConnectionFailure(false)` y `followRedirects(false)`; las redirecciones de *authorize*
   las sigue el código, una a una, solo si el destino tiene el **mismo origen** (esquema, host y puerto) que la base IDP,
   para que cada salto pase por el `RequestGate`. Sin interceptores. Tiempos de espera:
   5 s de conexión, 30 s de lectura y escritura, 40 s por llamada. `network_security_config` sin texto plano y con
   solo las anclas `system`. Cookies en un `CookieJar` en memoria **por intento de login**, solo para los pasos IDP.
9. **`RequestGate`**: interfaz `suspend` que se consulta **antes de cada petición HTTP**, saltos de redirección
   incluidos (§C.6: «contar antes de enviar»). En esta tarea la implementación es `UNLIMITED`; #7 conecta
   `RequestBudget`.
10. **Límite de intentos de login en memoria**: tras 3 `InvalidCredentials` seguidos, 15 min sin peticiones (§C.6). La
    persistencia llega con el presupuesto de #7.

Alternativas descartadas:

- **`HttpURLConnection` sin dependencia nueva**: se probaría igual con MockWebServer, pero obliga a reescribir a mano
  las cookies, la cancelación y los tiempos de espera. El plan v1 (§C.6) ya da por hecho OkHttp
  (`retryOnConnectionFailure`) y #7 lo necesitará. Descartada.
- **Ktor / Retrofit**: más dependencias para 7 llamadas. Descartadas.
- **Región 9 (GSPA)**: mismo login CCI, pero las lecturas necesitan X-Stamp de caja blanca, con más valores de la app
  en el perfil; la región 1 ya la decidió Tomás (comentario de #1, P2). Va al ADR.
- **Hosts en el perfil**: descartada por Tomás (Q-T2, revisión 3; punto 2).
- **Mantener las 4 entradas `CCI_*`/`CCS_*` y añadir 5 más**: 9 escrituras no atómicas por renovación. Descartada.
- **Seguir las redirecciones con OkHttp** (`followRedirects(true)`): los saltos no pasarían por `RequestGate` en
  código `suspend`, y un interceptor de red síncrono no puede consultar un presupuesto guardado en DataStore. Descartada.
- **Pantalla mínima de prueba en esta tarea**: invade #8 y usaría la cuenta real sin el presupuesto de #7. Descartada
  por Tomás (Q-T1 = a).

**ADR: sí** — `docs/adr/0002-region-y-secretos-de-kia.md` (el número 0002 está reservado desde el plan v1). Lo redacta
el `documenter` con este contenido:

- **Contexto**: repo público, API no oficial. P1 = A (los valores de la app oficial no van al repo ni al APK). La región
  1 la decidió Tomás (P2). Los valores rotan con las versiones de la app oficial (`cci_fingerprint.py:22-23`). Sin
  emulador, y sin prueba real en esta tarea: la primera es la de #8 (Q-T1 = a).
- **Decisión**:
  - Región 1: login CCI, canje a CCS, Stamp y `deviceId` registrado.
  - Perfil de firma v1 importado por el usuario y guardado cifrado (`SIGNING_PROFILE`).
  - Hosts en el código, solo en `KiaEuEndpoints.PRODUCTION`: Tomás decide (Q-T2) que no son valores de P1. El ADR
    no los escribe.
  - Sin rutas *legacy*.
  - Tokens en `SESSION_TOKENS`.
  - Reglas de gitleaks por forma.
- **Opciones**:

  | Opción | A favor | En contra |
  |---|---|---|
  | Región 1 (CCAPI) | Ya decidida; tiene `tripinfo` | Kia puede retirarla |
  | Región 9 (GSPA) | La misma autenticación | Más secretos (X-Stamp) |
  | Valores: A (perfil) | Ni el repo ni el APK redistribuyen nada | El usuario tiene que conseguir los valores |
  | Valores: B/C/D/E (§P1 del plan v1) | — | Descartadas por Tomás |
  | **Hosts en el código (elegida, Q-T2)** | Un perfil importado (un fichero de terceros) no puede elegir adónde van la contraseña y los tokens | Los hosts están en el repo (nombres DNS públicos) |
  | Hosts en el perfil | Ningún nombre de Kia en el código | Un perfil malicioso desviaría las credenciales; compensarlo exige una lista blanca de dominios en el código |
  | Portar las rutas *legacy* | Resiste una vuelta atrás de la puerta de firma | Más valores y más superficie |
- **Consecuencias**:
  - Cada rotación de la app oficial = importar un perfil nuevo; el error 9035/9036/9037 avisa.
  - El formato v1 del perfil y el de `SESSION_TOKENS` quedan fijados: cambiarlos exige subir `version`.
  - Cambia la lista de entradas de ADR-0003.
  - Ningún identificador completo se copia al ADR: se cita `fichero:línea` de upstream.
  - Hasta la primera prueba real, que es la de #8 con el APK release de #5 y con el presupuesto de #7 ya en marcha
    (Q-T1 = a), el flujo solo está verificado contra MockWebServer y vectores sintéticos.
  - Los hosts solo aparecen en `KiaEuEndpoints.PRODUCTION`. No se copian al ADR, a AGENTS.md ni a
    otros documentos; el plan de la v1 ya versionado es la única excepción (Q-T2).
  - Gitleaks detecta por forma las piezas HMAC, la clave del Stamp, los UUID y los campos de texto del perfil
    cuando aparecen con su nombre. `cciClientVersion`, `cciClientOsCode`, `cciClientOsVersion`, `cciDeviceModel` y
    `cciNotificationProvider` son demasiado cortos o genéricos para una regla sin falsos positivos: **dependen de la
    revisión** (S5).

---

## Contrato

Nombres literales. Paquete raíz `io.github.techtsantana.kiaconnect`. Ningún tipo de este contrato es `data class` si
lleva un secreto: su `toString()` devuelve `"<Tipo>(<redactado>)"`, y no tienen `equals` por contenido.

### Dependencias (`gradle/libs.versions.toml`, `app/build.gradle.kts`)

```toml
[versions]
okhttp = "5.5.1"
kotlinxCoroutines = "1.11.0"

[libraries]
okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }
okhttp-mockwebserver3 = { group = "com.squareup.okhttp3", name = "mockwebserver3", version.ref = "okhttp" }
kotlinx-coroutines-core = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-core", version.ref = "kotlinxCoroutines" }
```

`implementation(libs.okhttp)`, `implementation(libs.kotlinx.coroutines.core)` y
`testImplementation(libs.okhttp.mockwebserver3)`. **No** se añade `logging-interceptor`, ni `mockwebserver3-junit4`,
ni `kotlinx-coroutines-test`: los tests usan `runBlocking`, como en #4, y un reloj inyectado. `settings.gradle.kts` no
cambia: `com.squareup.*` y `org.jetbrains.kotlinx` salen de `mavenCentral()` y `androidx.startup` de `google()`
(filtro `androidx.*`).

### Perfil de firma — `core/auth/SigningProfile.kt`

Formato JSON v1. Todos los campos son obligatorios y no se admite ninguno más. Como máximo 8192 caracteres. Las
cadenas son siempre JSON *string*; `version` es un número.

| Clave JSON | Forma (regex o regla) | Uso |
|---|---|---|
| `format` | igual a `"kia-eu-signing-profile"` | Marca del formato |
| `version` | entero `1` | Versión del formato |
| `oneAppClientId` | UUID `^[0-9a-fA-F]{8}-([0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}$` | `client_id` de *authorize* y *signin* |
| `oneAppRedirectUri` | URL `https://`, ≤ 200, ASCII imprimible | `redirect_uri` |
| `cciPackageId` | `^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$`, ≤ 100 | `client-id` |
| `cciClientName` | `^[A-Za-z]{2,32}$` | `client-name` |
| `cciClientVersion` | `^\d{1,3}(\.\d{1,3}){1,3}$` | `client-version` |
| `cciClientOsCode` | `^[a-z]{2,16}$` | `client-os-code` |
| `cciClientOsVersion` | `^[0-9][0-9.]{0,9}$` | `client-os-version` |
| `cciDeviceModel` | `^[A-Za-z0-9 ._-]{1,40}$` | `client-device-model` |
| `cciNotificationProvider` | `^[A-Z_]{2,32}$` | `client-notification-provider-type` |
| `cciUserAgent` | ASCII 0x20-0x7E, de 1 a 200 | `User-Agent` de las llamadas CCI |
| `idpUserAgent` | ídem | `User-Agent` de *authorize*, *certs* y *signin* |
| `ccapiUserAgent` | ídem | `User-Agent` del registro (y de las lecturas de #7) |
| `fingerprintSecret`, `fingerprintPiece`, `fingerprintSuffix` | `^[A-Za-z0-9]{8,32}$` cada uno | Clave HMAC (en este orden) |
| `ccspServiceId` | UUID | `ccsp-service-id` |
| `ccspApplicationId` | UUID | `ccsp-application-id` y Stamp |
| `stampKeyBase64` | base64 estándar con relleno que decodifica a 32..128 bytes | Clave XOR del Stamp |
| `pushType` | `^[A-Z]{2,16}$` | `pushType` del registro |

```kotlin
package io.github.techtsantana.kiaconnect.core.auth

class SigningProfile internal constructor(/* un val por campo de la tabla, con su nombre; stampKey: ByteArray */) {
    override fun toString(): String = "SigningProfile(<redactado>)"
}

enum class ProfileField { FORMAT, VERSION, ONE_APP_CLIENT_ID, ONE_APP_REDIRECT_URI, CCI_PACKAGE_ID, CCI_CLIENT_NAME,
    CCI_CLIENT_VERSION, CCI_CLIENT_OS_CODE, CCI_CLIENT_OS_VERSION, CCI_DEVICE_MODEL, CCI_NOTIFICATION_PROVIDER,
    CCI_USER_AGENT, IDP_USER_AGENT, CCAPI_USER_AGENT, FINGERPRINT_SECRET, FINGERPRINT_PIECE, FINGERPRINT_SUFFIX,
    CCSP_SERVICE_ID, CCSP_APPLICATION_ID, STAMP_KEY_BASE64, PUSH_TYPE }

sealed interface ProfileParseResult {
    class Valid(val profile: SigningProfile) : ProfileParseResult { override fun toString() = "Valid(<redactado>)" }
    /** field = null si el fallo no es de un campo concreto (no es JSON, demasiado grande, campo desconocido). */
    data class Invalid(val reason: ProfileInvalidReason, val field: ProfileField?) : ProfileParseResult
}
enum class ProfileInvalidReason { NOT_JSON, TOO_LARGE, NOT_AN_OBJECT, UNKNOWN_FIELD, MISSING_FIELD, BAD_FORMAT }

object SigningProfileParser {
    const val MAX_CHARS = 8192
    fun parse(json: String): ProfileParseResult   // nunca lanza
}
```

`UNKNOWN_FIELD` no dice qué campo: el nombre lo ha escrito el usuario y podría ser un valor pegado donde no tocaba.

### Firma, Stamp y contraseña — Kotlin puro

```kotlin
// core/auth/CciFingerprint.kt — Derivado de hyundai_kia_connect_api (MIT), cci_fingerprint.py.
object CciFingerprint {
    /**
     * identidad = cciPackageId + cciClientName + cciClientVersion + cciClientOsCode
     * clave     = identidad + fingerprintSecret + fingerprintPiece + fingerprintSuffix
     * mensaje   = identidad + cciClientOsVersion + timestampMillis + body sin [ \t\n\u000B\f\r]
     * Devuelve HMAC-SHA256(clave, mensaje) en hex minúsculas. Todo en UTF-8.
     */
    fun compute(profile: SigningProfile, timestampMillis: String, body: String): String
}

// core/auth/CcapiStamp.kt — Derivado de hyundai_kia_connect_api (MIT), ApiImplType1.py.
object CcapiStamp {
    /** base64(XOR(stampKey, UTF-8("$ccspApplicationId:$epochSeconds"))), con la longitud de la más corta. */
    fun compute(profile: SigningProfile, epochSeconds: Long): String
}

// core/auth/PasswordCipher.kt — Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py.
object PasswordCipher {
    /** RSA/ECB/PKCS1Padding con la clave (n, e en base64url sin relleno) → hex minúsculas. null si algo falla
     *  o si el módulo tiene menos de 2048 bits (S8b). */
    fun encrypt(password: String, modulusB64Url: String, exponentB64Url: String): String?
}
```

`PasswordCipher` captura `GeneralSecurityException` e `IllegalArgumentException` y devuelve `null`: no es código
`suspend` y no guarda la excepción.

**Vectores de prueba sintéticos** (calculados hoy con una reimplementación en Python de `compute_x_fingerprint` y
`_get_stamp` de upstream; ningún dato real). Perfil de test: `cciPackageId = "test.package.eu"`,
`cciClientName = "TestEU"`, `cciClientVersion = "9.9.9"`, `cciClientOsCode = "android"`, `cciClientOsVersion = "99"`,
`fingerprintSecret = "TESTsecret01"`, `fingerprintPiece = "TESTpiece002"`, `fingerprintSuffix = "TESTsuffix3"`,
`ccspApplicationId = "00000000-0000-0000-0000-000000000002"`,
`stampKeyBase64 = "VEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVA=="` (52 bytes: «TEST» × 13).

Revisión 2 (S1): la clave anterior era de entropía alta y la regla por defecto `generic-api-key` de gitleaks la marcaba
en este mismo plan. La nueva, de baja entropía, no la dispara (`gitleaks dir` 8.30.1 con las reglas por defecto, sin
hallazgos). Los dos HMAC no cambian; el Stamp esperado sí. Regla para las fixtures y tests: **todo valor sintético de
alta entropía se construye con patrones repetidos** (`TEST…`), nunca con bytes aleatorios escritos en el repo.

| Caso | Entrada | Salida esperada |
|---|---|---|
| Firma sin cuerpo | `timestampMillis = "1700000000000"`, `body = ""` | `711d257eef5ead99d42d77fb85d2a6cf2eaf23c599b7e573d97399f51eadaa71` |
| Firma con cuerpo y espacios | ídem, `body = "{\"accessToken\": \"a\",\n \"refreshToken\": \"b\"}"` | `8f837fa0c0007d8e4fba6ef3312085e05b7e836a8ec7e539741ca8035ea3a5a9` |
| Stamp | `epochSeconds = 1700000000` (mensaje de 47 bytes, clave de 52: la salida tiene 47) | `ZHVjZGR1Y2R5dWNkZGhjZGR1fmRkdWN5ZHVjZGR1Y2RkdWNmbnRkZGR1Y2RkdWM=` |

En los tests, el valor esperado del Stamp va en una constante `EXPECTED_STAMP`, en su propia línea (la regla
`kia-stamp-key-base64` busca la palabra `stampkey`, `cfb` o `b64decode` delante del valor).

### Resultado, errores y tokens — `core/auth/`

```kotlin
sealed interface AuthResult<out T> {
    class Success<T>(val value: T) : AuthResult<T> { override fun toString() = "Success(<redactado>)" }
    data class Failure(val error: AuthError) : AuthResult<Nothing>
}

enum class AuthStep { REGISTER_DEVICE, AUTHORIZE, CERTS, SIGN_IN, CODE_EXCHANGE, CCS_EXCHANGE, REFRESH }

/** Ningún campo lleva texto de la respuesta; userMessage es propio y en español. */
sealed class AuthError {
    abstract val userMessage: String
    data class InvalidCredentials(val passwordLongerThan20: Boolean) : AuthError()
    data object ConsentRequired : AuthError()
    data object Blocked : AuthError()                                   // WAF «abusing»
    data object SigningProfileMissing : AuthError()
    data class SigningProfileInvalid(val reason: ProfileInvalidReason, val field: ProfileField?) : AuthError()
    data class SigningProfileOutdated(val code: Int) : AuthError()      // code ∈ {9035, 9036, 9037}
    data class ServerUnavailable(val step: AuthStep, val httpStatus: Int) : AuthError()   // 5xx
    data object Network : AuthError()                                   // IOException, tiempo de espera
    data object BudgetExhausted : AuthError()                           // RequestGate denegó
    data object NeedsPassword : AuthError()                             // refresh fallido y sin contraseña recordada
    data object NotSignedIn : AuthError()
    data object StorageUnavailable : AuthError()                        // put/get del almacén fallido o ilegible
    data class Throttled(val retryAtEpochMillis: Long) : AuthError()
    data class Unexpected(val step: AuthStep, val httpStatus: Int?, val serverCode: Int?) : AuthError()
    data object Cancelled : AuthError()                                 // logout durante la operación
}
```

`serverCode` solo es el `code` numérico de un JSON CCI si está en `0..99999`; si no, `null`.

`userMessage` (literal):

| Error | Texto |
|---|---|
| `InvalidCredentials(false)` | «Usuario o contraseña incorrectos.» |
| `InvalidCredentials(true)` | El texto anterior + « Si tu contraseña tiene más de 20 caracteres, prueba con los 20 primeros.» |
| `ConsentRequired` | «Kia pide aceptar sus condiciones: entra una vez en su web o en su app y vuelve a intentarlo.» |
| `Blocked` | «Kia ha bloqueado el acceso por demasiadas peticiones. Espera un rato antes de reintentar.» |
| `SigningProfileMissing` | «Falta el perfil de firma. Impórtalo antes de iniciar sesión.» |
| `SigningProfileInvalid` | «El perfil de firma no es válido (${field ?: reason}).» |
| `SigningProfileOutdated(9037)` | «Kia rechaza la firma por la hora: revisa la fecha y hora del móvil o actualiza el perfil de firma.» |
| `SigningProfileOutdated(otro)` | «La firma de la app oficial ha cambiado: actualiza el perfil de firma.» |
| `ServerUnavailable` | «El servidor de Kia no responde (HTTP $httpStatus). Prueba más tarde.» |
| `Network` | «No se ha podido conectar con Kia.» |
| `BudgetExhausted` | «Se ha alcanzado el límite diario de peticiones a Kia.» |
| `NeedsPassword` | «La sesión ha caducado: vuelve a escribir la contraseña.» |
| `NotSignedIn` | «No has iniciado sesión.» |
| `StorageUnavailable` | «No se pueden leer los datos guardados. Desbloquea el móvil o cierra sesión.» |
| `Throttled` | «Demasiados intentos fallidos. Espera 15 minutos.» |
| `Unexpected` | «Respuesta inesperada de Kia (${step.name}${httpStatus?.let { ", HTTP $it" } ?: ""}).» |
| `Cancelled` | «Operación cancelada.» |

```kotlin
/** Respuesta del canje de código o del refresh. Campos opcionales = "" (como upstream). */
class CciTokens(
    val accessToken: String, val refreshToken: String,
    val exchangeableAccessToken: String, val exchangeableRefreshToken: String,
    val nonCcsToken: String, val nonCcsRefreshToken: String, val idToken: String,
)  // toString redactado

class CcsToken(val accessToken: String, val expiresInSeconds: Int?)            // toString redactado
class AuthCode(val value: String)                                               // toString redactado

/** Lo que se guarda en SESSION_TOKENS. */
class TokenSet(val cci: CciTokens, val ccsAccessToken: String, val ccsValidUntilEpochMillis: Long) {
    fun isValidAt(nowMillis: Long): Boolean = nowMillis + GRACE_MILLIS < ccsValidUntilEpochMillis
    companion object {
        const val GRACE_MILLIS = 10_000L          // VehicleManager.py:232
        const val REFRESH_MARGIN_SECONDS = 360    // const.py:46
        const val ROTATION_FLOOR_SECONDS = 300    // const.py:49
        const val DEFAULT_TTL_SECONDS = 3600      // cci_auth.py:248
        /** now + max((ttl ?: 3600) - 360, 300) s */
        fun validUntil(nowMillis: Long, ttlSeconds: Int?): Long
    }
}

/** Para #7: el token CCS y el deviceId con que se firmó. */
class AccessGrant(val ccsAccessToken: String, val deviceId: String)              // toString redactado

object TokenSetCodec {
    fun encode(tokens: TokenSet): String          // JSON compacto, claves de abajo
    fun decode(json: String): TokenSet?           // null si no es la versión 1 o falta un obligatorio; nunca lanza
}
```

Claves de `SESSION_TOKENS` (v1): `v` (= 1), `cciAccessToken`, `cciRefreshToken`, `exchangeableAccessToken`,
`exchangeableRefreshToken`, `nonCcsToken`, `nonCcsRefreshToken`, `idToken`, `ccsAccessToken` y
`ccsValidUntilEpochMillis` (número). Obligatorios no vacíos: `cciAccessToken`, `cciRefreshToken` y `ccsAccessToken`.

**Validación de lo que entra en cabeceras.** OkHttp rechaza los caracteres no válidos en una cabecera con una
`IllegalArgumentException` cuyo mensaje **incluye el valor**. Por eso todo valor del servidor que vaya a una cabecera
se valida al parsearlo: tokens `^[\x21-\x7E]{1,8192}$`, `deviceId` `^[A-Za-z0-9-]{8,64}$` y código OAuth
`^[A-Za-z0-9._~-]{1,2048}$`. Un valor que no cumple su patrón da `Unexpected(step, …)`. Los valores del perfil ya
llegan validados por su tabla.

**URL y tipos de contenido (revisión 2, S2).** OkHttp también lanza `IllegalArgumentException` **con el valor en el
mensaje** en `String.toHttpUrl()`, `String.toMediaType()` y `Request.Builder.url(String)`. Si se escapa, tumba el
proceso y `AndroidRuntime` escribe el mensaje en logcat, con el código OAuth si venía en un `Location`. Reglas en
`core/auth/` y `data/net/`:

- (a) Una URL que viene de fuera (`Location` de *authorize* y de *signin*) solo se interpreta con
  `HttpUrl.resolve(String)` sobre la URL de la petición o con `toHttpUrlOrNull()`. Si da `null` → `Unexpected(step, …)`.
  `SignInRedirect.classify` recibe la `HttpUrl?` ya resuelta, no el texto.
- (b) Las URL de petición se construyen solo con `HttpUrl.Builder`/`newBuilder()` sobre las bases de
  `KiaEuEndpoints`. Nada de `Request.Builder.url(String)` ni `toHttpUrl()` con entrada dinámica.
- (c) Los tipos de contenido son constantes `toMediaTypeOrNull()`/`toMediaType()` de literales del código, nunca de
  datos.
- (d) El `Callback` de `Call.await()` solo reanuda la corrutina: no lee el cuerpo ni lanza. OkHttp registra en
  logcat una excepción de `onResponse` (`RealCall.kt:584-588` en `parent-5.5.1`).

### Parseo — `core/auth/CciResponseParser.kt` y `core/auth/SignInRedirect.kt`

```kotlin
// Derivado de hyundai_kia_connect_api (MIT), cci_auth.py y cci_fingerprint.py.
object CciResponseParser {
    fun parseJwk(body: String): Jwk?                       // retValue.{kid, n, e}; kid puede faltar → ""
    fun parseCciTokens(body: String): CciTokens?          // falta accessToken o refreshToken → null
    fun parseRefresh(body: String, previous: CciTokens): CciTokens?   // cada campo ausente conserva el previo
    fun parseCcsToken(body: String): CcsToken?            // accessToken ?: ccsAccessToken; expiresTime (int) opcional
    fun gateRejectionCode(httpStatus: Int, body: String): Int?   // 4xx y code ∈ {9035,9036,9037}; si no, null
    fun serverCode(body: String): Int?                    // "code" numérico en 0..99999
}
class Jwk(val kid: String, val n: String, val e: String)

// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py.
sealed interface SignInOutcome {
    class Code(val code: AuthCode) : SignInOutcome
    data object InvalidCredentials : SignInOutcome        // error + error_description «invalid credentials» (trim, sin mayúsculas)
    data object Rejected : SignInOutcome                  // error con otra descripción (no se guarda)
    data object ConsentRequired : SignInOutcome           // contiene /web/v1/user/authorization
    data object BackToLogin : SignInOutcome               // contiene "authorize"
    data object Unknown : SignInOutcome
}
object SignInRedirect { fun classify(location: HttpUrl?): SignInOutcome }   // nunca lanza; null → Unknown (S2)
```

Mismas reglas que `core/api/`: solo `as?` y `*OrNull`, `Json { exceptionsWithDebugInfo = false }`, y ninguna
excepción guardada (patrón `KiaResponseParser.kt:23,48-62`).

`KiaResponseParser` gana `fun parseDeviceRegistration(body: String, httpStatus: Int? = null): ApiResult<String>`,
con el envoltorio de `parse()` y `resMsg.deviceId` validado con el patrón de `deviceId`.

### Almacén — cambios en `core/secure/` y `data/secure/`

```kotlin
enum class SecureEntry(val storageKey: String) {
    USERNAME("username"),
    PASSWORD("password"),
    SESSION_TOKENS("session_tokens"),
    DEVICE_ID("device_id"),
    SIGNING_PROFILE("signing_profile"),
}

interface SecureStore {
    // … get, put, remove, getOrPut, clear sin cambios …
    /** Entradas con blob guardado, sin descifrar. null si falla la lectura (IOException). Nunca lanza. */
    suspend fun storedEntries(): Set<SecureEntry>?
}

class AccountSecrets(private val store: SecureStore) {
    // … lo de hoy, más:
    suspend fun saveDeviceId(id: String): Boolean = store.put(SecureEntry.DEVICE_ID, id)
    suspend fun sessionTokens(): String? = store.get(SecureEntry.SESSION_TOKENS)
    suspend fun saveSessionTokens(encoded: String): Boolean = store.put(SecureEntry.SESSION_TOKENS, encoded)
    suspend fun storedEntries(): Set<SecureEntry>? = store.storedEntries()
}
```

`DataStoreSecureStore.storedEntries()` lee `dataStore.data.first()`, cruza las claves con `SecureEntry.entries` por
`storageKey` y captura solo `IOException`. Las claves de DataStore que no son de una `SecureEntry` se ignoran.

### Red — `data/net/` (sin `android.*`)

```kotlin
/** Bases de los tres hosts. PRODUCTION: valores de KiaUvoApiEU.py:105-106,112,166 @125bf82 (https). */
class KiaEuEndpoints(val idpBase: HttpUrl, val cciBase: HttpUrl, val ccapiBase: HttpUrl) {
    companion object { val PRODUCTION: KiaEuEndpoints }
}

object KiaHttpClientFactory {
    /** Sin interceptores; retryOnConnectionFailure(false); followRedirects(false); followSslRedirects(false);
     *  connect 5 s, read/write 30 s, call 40 s; sin cache (cache == null) y cookieJar == CookieJar.NO_COOKIES (S8a). */
    fun create(): OkHttpClient
}

/** Cookies en memoria para un único intento de login; Cookie.matches(url). Nunca se persiste ni se imprime. */
internal class InMemoryCookieJar : CookieJar

/** enqueue + suspendCancellableCoroutine; la cancelación llama a call.cancel(). Lanza IOException. */
internal suspend fun Call.await(): Response

// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py, cci_auth.py y ApiImplType1.py.
class KiaAuthApi(
    private val client: OkHttpClient,
    private val endpoints: KiaEuEndpoints,
    private val gate: RequestGate,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
) : AuthApi
```

```kotlin
// core/auth/AuthApi.kt
interface AuthApi {
    suspend fun registerDevice(profile: SigningProfile): AuthResult<String>
    suspend fun signIn(profile: SigningProfile, username: String, password: String): AuthResult<AuthCode>
    suspend fun exchangeCode(profile: SigningProfile, deviceId: String, code: AuthCode): AuthResult<CciTokens>
    suspend fun exchangeCcs(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CcsToken>
    suspend fun refreshCci(profile: SigningProfile, deviceId: String, tokens: CciTokens): AuthResult<CciTokens>
}

// core/auth/RequestGate.kt — lo implementará RequestBudget (#7).
fun interface RequestGate {
    /** Se llama antes de CADA petición HTTP (también cada salto de redirección). false = no enviar. */
    suspend fun tryAcquire(): Boolean
    companion object { val UNLIMITED: RequestGate = RequestGate { true } }
}
```

**Peticiones exactas** (`{idp}`, `{cci}`, `{ccapi}` = bases de `KiaEuEndpoints`; «perfil.x» = campo del perfil; ningún
valor literal de la app):

| Paso | Petición | Cabeceras | Éxito | Fallos |
|---|---|---|---|---|
| `REGISTER_DEVICE` (`ApiImplType1.py:2259-2285`) | `POST {ccapi}/api/v1/spa/notifications/register`, JSON `{"pushRegId": <64 hex aleatorios>, "pushType": perfil.pushType, "uuid": <UUID aleatorio>}` | `ccsp-service-id`, `ccsp-application-id`, `Stamp` (`CcapiStamp` con `clock()/1000`), `Content-Type: application/json;charset=UTF-8`, `User-Agent: perfil.ccapiUserAgent` | `KiaResponseParser.parseDeviceRegistration` → `deviceId` | 5xx → `ServerUnavailable`; otro → `Unexpected` |
| `AUTHORIZE` (`KiaUvoApiEU.py:259-270`) | `GET {idp}/auth/api/v2/user/oauth2/authorize?response_type=code&client_id=perfil.oneAppClientId&redirect_uri=perfil.oneAppRedirectUri&lang=en&state=ccsp&country=de` (con `HttpUrl.Builder`) y **redirecciones a mano**: máximo 10, solo al **mismo origen** que `idpBase` (esquema, host y puerto iguales; si no, no se sigue y se evalúa la
respuesta actual), y cada salto pasa por `gate` | `User-Agent: perfil.idpUserAgent`; cookies con `InMemoryCookieJar` | — | 5xx → `ServerUnavailable`; `abusing` (sin mayúsculas) en el cuerpo (máx. 256 KiB) o `/error?status=400` en la URL final → `Blocked`; más de 10 saltos → `Unexpected` |
| `CERTS` (`:272-286`) | `GET {idp}/auth/api/v1/accounts/certs` | ídem, mismo jar | `parseJwk` → `PasswordCipher.encrypt` | 5xx → `ServerUnavailable`; ≠ 200, JWK o cifrado `null` → `Unexpected(CERTS)` |
| `SIGN_IN` (`:288-346`) | `POST {idp}/auth/account/signin`, formulario: `client_id`, `encryptedPassword=true`, `password=<hex>`, `redirect_uri`, `scope=`, `nonce=`, `state=ccsp`, `username`, `connector_session_key=`, `kid`, `_csrf=`. Sin seguir redirecciones | ídem, mismo jar | 302 con `Location` → `SignInRedirect.classify` = `Code` | 5xx → `ServerUnavailable`; ≠ 302 → `Unexpected(SIGN_IN)`; `InvalidCredentials`/`BackToLogin` → `InvalidCredentials(password.length > 20)`; `ConsentRequired` → `ConsentRequired`; `Rejected`/`Unknown` → `Unexpected(SIGN_IN)` |
| `CODE_EXCHANGE` (`cci_auth.py:166-175`) | `POST {cci}/auth/v1/token?code=<code>`, cuerpo vacío | Cabeceras de firma (abajo) con `body = ""` | 200 → `parseCciTokens` | 5xx → `ServerUnavailable`; `gateRejectionCode` → `SigningProfileOutdated(code)`; otro → `Unexpected(…, serverCode)` |
| `CCS_EXCHANGE` (`cci_auth.py:177-252`) | `POST {cci}/auth/v1/token-exchange?serviceType=CCS`, cuerpo vacío | Firma con `body = ""` + `authorization: Bearer <cci.accessToken sin "Bearer ">` + `Authentication: <nonCcsToken>` + (si `exchangeableAccessToken` no está vacío) `exchangeable-token` y `non-ccs-token` | 200 → `parseCcsToken` | Como en el canje de código; 200 sin token → `Unexpected(CCS_EXCHANGE)` |
| `REFRESH` (`KiaUvoApiEU.py:394-487`) | `POST {cci}/auth/v2/token-refresh`, JSON compacto con `accessToken` (sin «Bearer »), `refreshToken`, `exchangeableAccessToken`, `exchangeableRefreshToken`, `nonCcsToken`, `nonCcsRefreshToken` e `idToken` | Firma **sobre los bytes exactos del cuerpo** + `Content-Type: application/json` | 200 → `parseRefresh(previous)`. La cookie llamada exactamente `t` de `Set-Cookie` (`Cookie.parseAll`) sustituye a `exchangeableAccessToken` | Como en el canje de código |

**Cabeceras de firma** (`cci_fingerprint.py:97-124`, `cci_auth.py:63-82`):

- `client-id` = perfil.cciPackageId, `client-name`, `client-version`, `client-os-code` y `client-os-version` del
  perfil, y `client-device-id` = `deviceId`.
- `client-device-model` y `client-notification-provider-type` del perfil.
- `locale: EN`, `Accept-Language: en` y `timezone` = desfase de `Europe/Berlin` en ese instante (`ZoneOffset.id`,
  p. ej. `+01:00`).
- `App-Request-Id` = 24 hex aleatorios en mayúsculas + `_` + `deviceId` sin guiones + `_AOS`.
- `X-Brand: Kia`, `X-Region: eu`, `User-Agent` = perfil.cciUserAgent, `Accept: */*`.
- `X-Timestamp` = `clock()` en milisegundos (texto) y `X-Fingerprint` = `CciFingerprint.compute(perfil, X-Timestamp, body)`.

**Reglas comunes a todos los pasos:**

- `gate.tryAcquire()` antes de cada `newCall`. Si devuelve `false`, el resultado es `BudgetExhausted` y no se envía nada.
- `IOException` → `Network`; es la única excepción que se captura.
- Las respuestas se cierran siempre (`use`). El cuerpo se lee con `peekBody(256 KiB)`.
- Las cookies solo se usan en `AUTHORIZE`, `CERTS` y `SIGN_IN`, con un `InMemoryCookieJar` nuevo por llamada a
  `signIn`. Las llamadas CCI y CCAPI usan el cliente base, sin cookies.

### Sesión — `core/auth/SessionManager.kt` y `core/auth/LoginThrottle.kt`

```kotlin
sealed interface SessionState {
    data object SignedOut : SessionState     // no hay blob de SESSION_TOKENS
    data object SignedIn : SessionState      // SESSION_TOKENS legible
    data object Unreadable : SessionState    // hay blob pero get() da null, o storedEntries() da null → ofrecer «Cerrar sesión»
}

class LoginThrottle(private val clock: () -> Long, val maxFailures: Int = 3, val lockMillis: Long = 15 * 60_000L) {
    fun blockedUntil(): Long?            // null si no está bloqueado
    fun recordInvalidCredentials()
    fun reset()
}

// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py y VehicleManager.py.
class SessionManager(
    private val account: AccountSecrets,
    private val api: AuthApi,
    private val clock: () -> Long = System::currentTimeMillis,
    private val throttle: LoginThrottle = LoginThrottle(clock),
) {
    suspend fun state(): SessionState
    suspend fun login(username: String, password: String, rememberPassword: Boolean,
                      truncatePasswordTo20: Boolean = false): AuthResult<Unit>
    suspend fun accessGrant(): AuthResult<AccessGrant>
    /** #7 la llama una sola vez tras un 401/AUTH con ese grant: fuerza una renovación (o devuelve el token ya renovado). */
    suspend fun onAccessRejected(rejected: AccessGrant): AuthResult<AccessGrant>
    /** Sube la época, cancela lo que esté en marcha, espera y borra todo (AccountSecrets.logout) bajo el Mutex. */
    suspend fun logout(): Boolean
    /** Para #8 (S7): valida con SigningProfileParser y guarda bajo el Mutex. Invalid → SigningProfileInvalid. */
    suspend fun importSigningProfile(json: String): AuthResult<Unit>
    /** Para #8 (S7): «Olvidar contraseña» bajo el Mutex. */
    suspend fun forgetPassword(): Boolean
}
```

**Comportamiento (cerrado):**

1. **`login`**:
   - Si `throttle.blockedUntil()` no es null → `Throttled`, sin peticiones.
   - Perfil: `account.signingProfile()` null → `SigningProfileMissing`; `SigningProfileParser.parse` `Invalid` →
     `SigningProfileInvalid`. Las dos, sin peticiones.
   - `registerDevice`: con `Success`, `saveDeviceId`; con `Network` o `BudgetExhausted`, se devuelve ese error; con
     cualquier otro fallo, plan B `account.deviceId()`, y si es null → `StorageUnavailable`.
   - `signIn` con la contraseña, o con `password.take(20)` si `truncatePasswordTo20`.
   - `exchangeCode` y después `exchangeCcs`.
   - Comprueba la época y, **solo entonces**, escribe: `saveLogin(username, contraseña usada, rememberPassword)` y
     `saveSessionTokens(encode(TokenSet(cci, ccs.accessToken, validUntil(now, ccs.expiresInSeconds))))`. Si una
     escritura falla → `StorageUnavailable`.
   - `InvalidCredentials` → `throttle.recordInvalidCredentials()`; éxito → `throttle.reset()`.
2. **`accessGrant`**:
   - Sin `SESSION_TOKENS` en `storedEntries()` → `NotSignedIn`.
   - Si está pero `decode(get())` da null, o `storedEntries()` da null → `StorageUnavailable`.
   - `isValidAt(now)` → `Success(AccessGrant(ccs, deviceId))`, sin peticiones. Si el `deviceId` no se puede leer →
     `StorageUnavailable`.
   - Si no, **renueva** (punto 3).
3. **Renovación** (como mucho un ciclo por llamada):
   - `refreshCci` y después `exchangeCcs`; luego comprueba la época y guarda.
   - Con `SigningProfileOutdated`, `ServerUnavailable`, `Network`, `BudgetExhausted`, `SigningProfile*` o
     `StorageUnavailable`, se devuelve ese error **sin** login completo.
   - Con cualquier otro fallo: si hay contraseña recordada, se hace **un** `login` interno con ella y `rememberPassword
     = true` (respeta `throttle`); si no, `NeedsPassword`.
   - Revisión 2 (S3): si ese `login` interno da `InvalidCredentials`, se llama a `forgetPassword()` y se devuelve
     `NeedsPassword` (una contraseña cambiada en Kia no se reintenta en cada operación hasta el bloqueo). Si da `Blocked`
     o `ConsentRequired`, se devuelve ese error y la contraseña se conserva; ninguno de los dos se reintenta en esa
     llamada.
4. **`onAccessRejected(g)`**: si el token guardado sigue siendo `g.ccsAccessToken`, renueva sin mirar la caducidad; si
   ya cambió, devuelve el actual.
5. **Concurrencia**:
   - `login`, `accessGrant`, `onAccessRejected` y `logout` se ejecutan dentro de un `Mutex` y en un
     `CoroutineScope(SupervisorJob())` propio, y el llamante espera con `await()`.
   - `logout`: `epoch++`, cancelar los hijos del *scope* y esperar con `join`, y después
     `mutex.withLock { account.logout() }`.
   - Revisión 2 (S7): `logout` marca `closing = true` antes de cancelar y lo quita al terminar. Una operación que
     arranca con `closing` o con una época distinta de la de su inicio, ya dentro del `Mutex`, devuelve `Cancelled` sin
     llamar a la API ni al almacén.
   - Antes de cada escritura se compara la época capturada al empezar; si no coincide → `Cancelled`, sin escribir.
6. **`state()`**: `storedEntries()` null → `Unreadable`; sin `SESSION_TOKENS` → `SignedOut`; `decode(get())` null →
   `Unreadable`; si no → `SignedIn`.
7. Código `suspend`: solo se captura `IOException` y la `CancellationException` propia del *scope*; se relanza si
   la cancelación viene del llamante. Nunca `catch (Exception|Throwable)` ni `runCatching`.

### App — instancia única

```kotlin
// KiaConnectApp.kt
class KiaConnectApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

// AppContainer.kt — ÚNICO sitio de src/main que llama a SecureStoreFactory.create
class AppContainer(context: Context) {
    private val secureStore: SecureStore = SecureStoreFactory.create(context)
    private val account = AccountSecrets(secureStore)
    private val httpClient: OkHttpClient = KiaHttpClientFactory.create()
    private val authApi: AuthApi = KiaAuthApi(httpClient, KiaEuEndpoints.PRODUCTION, RequestGate.UNLIMITED)
    /** Lo único público (S7): toda escritura de la cuenta pasa por el Mutex de SessionManager. */
    val session = SessionManager(account, authApi)
}
```

Manifiesto: `<uses-permission android:name="android.permission.INTERNET" />`, `android:name=".KiaConnectApp"` y
`android:networkSecurityConfig="@xml/network_security_config"` en `<application>`. Sin `usesCleartextTraffic`.

`res/xml/network_security_config.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="false">
        <trust-anchors>
            <certificates src="system" />
        </trust-anchors>
    </base-config>
</network-security-config>
```

Sin `<debug-overrides>`, sin `<domain-config>` y sin `src="user"`.

### Gitleaks — `.gitleaks.toml` (solo formas)

```toml
title = "kia-connect-android"

[extend]
useDefault = true

[[rules]]
id = "kia-signing-profile-field"
description = "Valor de un campo secreto del perfil de firma"
regex = '''(?i)["']?(fingerprint_?(?:secret|piece|suffix)|stamp_?key(?:_?base64)?)["']?\s*[:=]\s*["']([A-Za-z0-9+/=]{8,})["']'''
secretGroup = 2
keywords = ["fingerprint", "stampkey", "stamp_key"]
  [[rules.allowlists]]
  regexTarget = "secret"
  regexes = ['''^TEST''', '''^VEVTV''']

[[rules]]
id = "kia-fingerprint-triplet"
description = "Tres cadenas alfanuméricas seguidas con forma de piezas HMAC"
regex = '''["']([A-Za-z0-9]{8,32})["']\s*,\s*["']([A-Za-z0-9]{8,32})["']\s*,\s*["']([A-Za-z0-9]{8,32})["']'''
secretGroup = 1
entropy = 3.0
  [[rules.allowlists]]
  # Revisión 2 (S6): solo si los TRES elementos son sintéticos.
  regexTarget = "match"
  regexes = ['''^["']TEST[A-Za-z0-9]*["']\s*,\s*["']TEST[A-Za-z0-9]*["']\s*,\s*["']TEST[A-Za-z0-9]*["']$''']

[[rules]]
id = "kia-stamp-key-base64"
description = "Clave XOR del Stamp en base64 junto a su contexto"
regex = '''(?i)(?:cfb|stamp_?key|b64decode)[\s(=:"']{0,40}["']([A-Za-z0-9+/]{40,120}={1,2})["']'''
secretGroup = 1
keywords = ["cfb", "stamp", "b64decode"]
  [[rules.allowlists]]
  regexes = ['''^VEVTV''']

[[rules]]
id = "kia-uuid-literal"
description = "UUID literal (forma de client id o de id ccsp)"
regex = '''\b([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\b'''
secretGroup = 1
  [[rules.allowlists]]
  regexes = ['''^0{8}-0{4}-0{4}-0{4}-0{8}[0-9a-fA-F]{4}$''']

[[rules]]
# Revisión 2 (S5): campos de texto del perfil citados por su nombre.
id = "kia-signing-profile-text-field"
description = "Valor de un campo de identidad del perfil de firma"
regex = '''(?i)["']?(cci_?package_?id|one_?app_?redirect_?uri|(?:cci|idp|ccapi)_?user_?agent|cci_?client_?name|push_?type)["']?\s*[:=]\s*["']([^"'\n]{2,200})["']'''
secretGroup = 2
keywords = ["packageid", "package_id", "redirecturi", "redirect_uri", "useragent", "user_agent", "clientname", "client_name", "pushtype", "push_type"]
  [[rules.allowlists]]
  regexTarget = "secret"
  regexes = ['''(?i)^test''', '''^https://test\.invalid/''']
```

Los valores sintéticos de los campos de texto del perfil empiezan por `test`/`TEST` (`cciPackageId =
"test.package.eu"`, `cciClientName = "TestEU"`, `pushType = "TEST"`, agentes `TEST-agent/1`), y
`oneAppRedirectUri = "https://test.invalid/redirect"`. Fuera de la regla quedan `cciClientVersion`, `cciClientOsCode`,
`cciClientOsVersion`, `cciDeviceModel` y `cciNotificationProvider`: son cortos y de forma genérica, así que dependen de
la revisión (CA29) y el ADR lo dice.

Reglas para el implementer:

- Ningún valor real, prefijo ni fragmento en este fichero ni en una lista blanca.
- Las listas blancas solo admiten el prefijo `TEST`/`test`, el prefijo `VEVTV`, `https://test.invalid/`, la forma de UUID
  ficticio, el triplete con los tres elementos `TEST…`, una ruta o un commit concreto. Nunca un valor.
- Prohibido `gitleaks:allow` y `.gitleaksignore`.
- Si una regla por defecto marca un valor sintético de test, se **cambia el valor sintético**, no la regla.

### CI — `.github/workflows/android.yml` y `.github/scripts/gitleaks-canary.sh`

- Job `secrets-scan`: el paso del historial pasa a `gitleaks git --config .gitleaks.toml --redact --no-banner .`, y se
  añade el paso «Reglas propias de gitleaks (canario)»: `bash .github/scripts/gitleaks-canary.sh .gitleaks.toml`.
- `gitleaks-canary.sh <config>`:
  1. Crea `$(mktemp -d)` y genera **en ejecución, con aleatoriedad del runner**: un JSON con `fingerprintSecret` (11
     alfanuméricos **distintos**) y `stampKeyBase64` (base64 de 50 bytes de `openssl rand`); un `.py` con un triplete
     `("<11>", "<11>", "<10>")` de caracteres distintos y un `CFB = base64.b64decode(\n    "<base64 de 50 bytes>"\n)`;
     un `.kt` con un UUID aleatorio (`/proc/sys/kernel/random/uuid`); un JSON con `"cciPackageId": "com.<8 letras
     aleatorias>.app"` (S5); y `mixto.py` con un triplete `("TESTpiece001", "<11 distintos>", "<10 distintos>")`, que
     **debe** detectarse (S6).
  2. Genera también `negativo.kt`, con los valores sintéticos `TEST…`/`VEVTV…`/`test…`/`https://test.invalid/…`, un
     triplete con los tres elementos `TEST…`, un UUID ficticio y `listOf("username", "password", "deviceid")`.
  3. Ejecuta `gitleaks dir --config "$1" --no-banner --redact --exit-code 0 --report-format csv --report-path
     "$tmp/r.csv" "$tmp"`.
  4. Falla si falta alguno de los 5 `RuleID` propios, si `mixto.py` no tiene un hallazgo `kia-fingerprint-triplet` o
     si alguna fila es de `negativo.kt`.
  5. No imprime el informe, ni los valores, ni activa `set -x`; `trap` borra el directorio.
  6. Patrón: `.github/scripts/verify-release-apk.sh:1-30`, con `set -euo pipefail` y salida 2 si falta una
     herramienta.
- Job `build`, paso nuevo tras «Tests, lint y APK debug»: «Permisos del APK debug». Ejecuta
  `"$ANDROID_HOME/build-tools/37.0.0/aapt2" dump permissions app/build/outputs/apk/debug/app-debug.apk`, toma las líneas
  `uses-permission` y falla si hay alguna que no sea `android.permission.INTERNET` o
  `io.github.techtsantana.kiaconnect.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (la que añade `androidx.core`). Imprime
  la lista: son nombres de permiso, no secretos. **No verificado** el formato exacto de la salida de `aapt2 dump
  permissions`: si difiere, el implementer adapta el análisis, nunca la lista permitida, y lo anota en el informe.

### Formato de error

Todo fallo es un `AuthResult.Failure(AuthError)` o un `ProfileParseResult.Invalid`. Ninguna excepción sale de
`core/auth/` ni de `KiaAuthApi`, salvo la `CancellationException`. Ningún `message`, `toString()` ni informe de test
lleva un token, la contraseña, una cookie, un código OAuth, un valor del perfil o un cuerpo de respuesta.

---

## Ficheros

Lista cerrada. Fuera de ella el implementer para y avisa. Raíz de código:
`app/src/main/java/io/github/techtsantana/kiaconnect/` (abajo `main:`); tests:
`app/src/test/java/io/github/techtsantana/kiaconnect/` (abajo `test:`).

- **Nuevos (implementer)**:
  - `main:core/auth/SigningProfile.kt` (incluye `ProfileField`, `ProfileParseResult`, `ProfileInvalidReason` y `SigningProfileParser`)
  - `main:core/auth/CciFingerprint.kt`
  - `main:core/auth/CcapiStamp.kt`
  - `main:core/auth/PasswordCipher.kt`
  - `main:core/auth/AuthResult.kt` (incluye `AuthStep` y `AuthError`)
  - `main:core/auth/Tokens.kt` (`CciTokens`, `CcsToken`, `AuthCode`, `TokenSet`, `AccessGrant` y `TokenSetCodec`)
  - `main:core/auth/CciResponseParser.kt` (incluye `Jwk`)
  - `main:core/auth/SignInRedirect.kt` (incluye `SignInOutcome`)
  - `main:core/auth/AuthApi.kt`
  - `main:core/auth/RequestGate.kt`
  - `main:core/auth/LoginThrottle.kt`
  - `main:core/auth/SessionManager.kt` (incluye `SessionState`)
  - `main:data/net/KiaEuEndpoints.kt`
  - `main:data/net/KiaHttpClientFactory.kt`
  - `main:data/net/InMemoryCookieJar.kt`
  - `main:data/net/CallAwait.kt`
  - `main:data/net/KiaAuthApi.kt`
  - `main:KiaConnectApp.kt`
  - `main:AppContainer.kt`
  - `app/src/main/res/xml/network_security_config.xml`
  - `.gitleaks.toml`
  - `.github/scripts/gitleaks-canary.sh`
- **Modificados (implementer)**:
  - `gradle/libs.versions.toml`
  - `app/build.gradle.kts` (solo `dependencies`)
  - `app/src/main/AndroidManifest.xml`
  - `main:core/secure/SecureStore.kt`
  - `main:core/secure/AccountSecrets.kt`
  - `main:data/secure/DataStoreSecureStore.kt`
  - `main:data/secure/SecureStoreFactory.kt` (solo el KDoc: «la llama solo `AppContainer`»)
  - `main:core/api/KiaResponseParser.kt` (`parseDeviceRegistration`)
  - `.github/workflows/android.yml`
  - `THIRD_PARTY_NOTICES.md`
- **Tests nuevos (implementer)**:
  - `test:core/auth/SigningProfileParserTest.kt`
  - `test:core/auth/CciFingerprintTest.kt`
  - `test:core/auth/CcapiStampTest.kt`
  - `test:core/auth/PasswordCipherTest.kt`
  - `test:core/auth/AuthErrorTest.kt`
  - `test:core/auth/CciResponseParserTest.kt`
  - `test:core/auth/SignInRedirectTest.kt`
  - `test:core/auth/TokenSetCodecTest.kt`
  - `test:core/auth/LoginThrottleTest.kt`
  - `test:core/auth/SessionManagerTest.kt`
  - `test:core/auth/FakeAuthApi.kt` (ayudante)
  - `test:core/auth/TestProfiles.kt` (perfil sintético en código, ayudante)
  - `test:data/net/KiaAuthApiTest.kt`
  - `test:data/net/LoginFlowTest.kt` (de extremo a extremo con MockWebServer)
  - `test:data/net/KiaHttpClientFactoryTest.kt`
  - `test:data/net/InMemoryCookieJarTest.kt`
  - `test:data/net/KiaMockServers.kt` (ayudante: tres `MockWebServer` y un `Dispatcher` por ruta)
  - `test:core/NetworkSecurityConfigTest.kt`
  - `test:core/NoInsecureNetworkInMainSourcesTest.kt`
  - `test:core/SingleSecureStoreTest.kt`
- **Tests modificados (implementer)**:
  - `test:core/BackupRulesTest.kt` (`noPermissions` → `onlyInternetPermission`)
  - `test:data/secure/DataStoreSecureStoreTest.kt` (`entriesAreTheClosedSet` y `storedEntries`)
  - `test:core/secure/AccountSecretsTest.kt` (`logoutClearsEverything` usa `SESSION_TOKENS`; casos nuevos)
  - `test:core/api/KiaResponseParserTest.kt` (`parseDeviceRegistration`)
- **Fixtures nuevas** (`app/src/test/resources/fixtures/`, todas sintéticas):
  - `signing_profile_synthetic.json`
  - `cci_certs_template.json` (el test sustituye `n`/`e` por los de una clave generada en el test)
  - `cci_token_response.json`
  - `cci_refresh_response_partial.json`
  - `cci_token_exchange_response.json`
  - `cci_gate_rejection_9036.json`
  - `cci_business_error.json`
  - `notifications_register.json` (`deviceId` = `00000000-0000-0000-0000-000000000010`)
  - Tokens con forma `token-de-prueba-<campo>`, nunca `eyJ…`.
- **Documentación (documenter, mismo PR)**:
  - `docs/adr/0002-region-y-secretos-de-kia.md` (nuevo)
  - `docs/perfil-de-firma.md` (nuevo: formato v1 con la tabla de campos y formas, qué hacer cuando la firma caduca, y
    que los valores salen de la app oficial, con upstream como fuente pública posible y **ningún valor**)
  - `AGENTS.md`
  - `README.md`
  - `docs/superpowers/plans/2026-12-17-6-login-kia-europa.md` (este plan: «Desviaciones» al final)

---

## Pasos

Orden pensado para que cada paso tenga su test. Ninguno se ejecuta en local: el implementer empuja la rama y mira el
run (paso 16).

1. **Dependencias** — `libs.versions.toml` y `app/build.gradle.kts` según el Contrato. · patrón:
   `gradle/libs.versions.toml:9-10,21-22` (entradas `kotlinxSerialization` y `datastore`) · test: compila en el run;
   `KiaHttpClientFactoryTest` usa OkHttp.
2. **Perfil** — `SigningProfile.kt` y `signing_profile_synthetic.json`; `TestProfiles.kt` construye el perfil de los
   vectores con `SigningProfileParser.parse` sobre un JSON en código. · patrón: `core/api/KiaResponseParser.kt:23,48-62`
   (JSON tolerante sin excepciones guardadas) y `core/api/ApiError.kt:51-71` (validación por regex en un único punto) ·
   test: `SigningProfileParserTest` (CA1, CA2).
3. **Firma** — `CciFingerprint.kt` con `javax.crypto.Mac` (`HmacSHA256`) y la regex ASCII de espacios del Contrato. ·
   patrón: `cci_fingerprint.py:45-67` @125bf82 (el algoritmo; los valores no se copian). Sin precedente en el repo ·
   test: `CciFingerprintTest` (CA3).
4. **Stamp** — `CcapiStamp.kt` con `java.util.Base64` (API 26). · patrón: `ApiImplType1.py:2254-2257` · test:
   `CcapiStampTest` (CA4).
5. **Contraseña** — `PasswordCipher.kt` con `KeyFactory.getInstance("RSA")`, `RSAPublicKeySpec(BigInteger(1, n),
   BigInteger(1, e))`, `Base64.getUrlDecoder()` y `Cipher.getInstance("RSA/ECB/PKCS1Padding")`. · patrón:
   `KiaUvoApiEU.py:279-286` y `core/secure/AesGcmCipher.kt:17-34` (no lanza, no guarda la excepción) · test:
   `PasswordCipherTest` (CA5).
6. **Resultado y errores** — `AuthResult.kt` con los textos literales. · patrón: `core/api/ApiError.kt:11-48` · test:
   `AuthErrorTest` (CA6).
7. **Parseo** — `CciResponseParser.kt`, `SignInRedirect.kt` y `KiaResponseParser.parseDeviceRegistration`, con las
   fixtures `cci_*.json` y `notifications_register.json`. · patrón: `KiaResponseParser.kt:34-45` (función pública
   sobre `parse`) · test: `CciResponseParserTest`, `SignInRedirectTest`, `KiaResponseParserTest` (CA7, CA8) y
   `FixturePrivacyTest` (sin tocarlo; pasa sobre las fixtures nuevas: CA22).
8. **Tokens** — `Tokens.kt` y `TokenSetCodec`. · patrón: `core/secure/AesGcmCipher.kt:72-77` (`toString` redactado,
   sin `data class`) · test: `TokenSetCodecTest` (CA9).
9. **Almacén** — cambia `SecureEntry` (fuera las 4 `CCI_*`/`CCS_*`, entra `SESSION_TOKENS`), añade `storedEntries()` a
   `SecureStore`/`DataStoreSecureStore` y los 4 métodos de `AccountSecrets`. Actualiza `entriesAreTheClosedSet` y
   `logoutClearsEverything`. · patrón: `data/secure/DataStoreSecureStore.kt:28-43` (`get` con solo `IOException`) ·
   test: `DataStoreSecureStoreTest.storedEntriesListsPresentBlobsWithoutDecrypting`,
   `…storedEntriesIoErrorIsNull` y `AccountSecretsTest.saveDeviceIdOverridesRandom` (CA10).
10. **Cliente HTTP** — `KiaEuEndpoints` (copiar los 3 hosts de las líneas citadas de upstream **sin escribirlos en
    ningún comentario, documento, commit ni informe** más allá de esa constante: Q-T2, revisión 3),
    `KiaHttpClientFactory`, `InMemoryCookieJar` y `CallAwait`. · patrón: sin precedente en el repo; la API de OkHttp
    5.5.1 · test: `KiaHttpClientFactoryTest` (CA11) e `InMemoryCookieJarTest`.
11. **`KiaAuthApi`** — los 7 pasos según la tabla de peticiones. `RequestGate` antes de cada `newCall`, y redirecciones
    de *authorize* a mano. · patrón: `KiaUvoApiEU.py:242-487` y `cci_auth.py:63-252` @125bf82, más los 5xx de
    `0ebd1d33`. Sin precedente de red en el repo: **el `reviewer` debe mirar aquí más** · test: `KiaAuthApiTest`
    (CA12-CA16).
12. **Sesión** — `LoginThrottle` y `SessionManager` según el comportamiento cerrado; `FakeAuthApi` con respuestas
    programables y puntos de espera (`CompletableDeferred`) para las carreras. · patrón: `VehicleManager.py:223-260`
    (decisión de renovar) y `core/secure/AccountSecrets.kt` (delegación en el almacén) · test: `LoginThrottleTest` y
    `SessionManagerTest` (CA17-CA20).
13. **De extremo a extremo** — `LoginFlowTest` con `KiaMockServers` (tres servidores), `KiaAuthApi` real,
    `SessionManager` real y `DataStoreSecureStore` sobre `InMemoryPreferencesDataStore` + `SoftwareKeyProvider`. ·
    patrón: `test:core/secure/AccountSecretsTest.kt:16-20` (almacén real en memoria) · test: CA21.
14. **App y manifiesto** — `KiaConnectApp`, `AppContainer`, el manifiesto y `network_security_config.xml`; cambia
    `BackupRulesTest`; añade `NetworkSecurityConfigTest`, `NoInsecureNetworkInMainSourcesTest` y
    `SingleSecureStoreTest`. · patrón: `test:core/BackupRulesTest.kt` (XML con `kia.mainDir`) y
    `test:core/NoLoggingInMainSourcesTest.kt` (búsqueda en fuentes, muestras construidas en ejecución, mensajes con
    ruta:línea y sin contenido) · test: CA23-CA25.
15. **Gitleaks y CI** — `.gitleaks.toml`, `gitleaks-canary.sh` y los dos cambios de `android.yml`. En
    `THIRD_PARTY_NOTICES.md`, una columna «Commit» en la tabla (las filas actuales siguen con `125bf82…`) y una fila
    por cada fichero nuevo derivado, con `e1b02afe…`: `CciFingerprint.kt` (`cci_fingerprint.py`), `CcapiStamp.kt`
    (`ApiImplType1.py`), `PasswordCipher.kt` (`KiaUvoApiEU.py`), `CciResponseParser.kt` (`cci_auth.py`,
    `cci_fingerprint.py`), `SignInRedirect.kt` (`KiaUvoApiEU.py`), `SessionManager.kt` (`KiaUvoApiEU.py`,
    `VehicleManager.py`) y `KiaAuthApi.kt` (`KiaUvoApiEU.py`, `cci_auth.py`, `ApiImplType1.py`). Cada uno lleva la
    cabecera `// Derivado de hyundai_kia_connect_api (MIT), <ficheros>.` La licencia de `e1b02afe` es la misma
    (`LICENSE` no está en el *compare*). · patrón: `.github/scripts/verify-release-apk.sh:1-30`,
    `android.yml:56-91` (paso con `set -euo pipefail` y `trap`) y `THIRD_PARTY_NOTICES.md:1-14` · test: CA26-CA28.
16. **Push y run** — el implementer empuja `feat/6-login-kia-europa` y espera el run (`gh run watch`). Si falla,
    corrige en su rama. Si falla por algo de la lista de «Preguntas abiertas» (H2, H3, P-dep), **para y reporta** con
    el log. Ya en local: `gitleaks git --redact --no-banner .` (que coge el `.gitleaks.toml`) y, si hay `bash` y
    `gitleaks`, `bash .github/scripts/gitleaks-canary.sh .gitleaks.toml` desde Git Bash.
17. **Documenter** — ADR-0002 (contenido en «Decisión»), `docs/perfil-de-firma.md`, y en `AGENTS.md`:
    - filas `core/auth/`, `data/net/` y `AppContainer` en «Estructura y capas»;
    - sección «Autenticación y red»: hosts en el código, sin interceptores, sin rutas *legacy*, `RequestGate`, reglas
      de cabeceras validadas y de `catch`;
    - sección de gitleaks con las 5 reglas, su política de listas blancas y los campos que solo cubre la revisión;
    - la entrada `SESSION_TOKENS`;
    - el estado: el login existe y no se ha probado contra Kia; la primera prueba real es la de #8 (Q-T1 = a). Se
      corrige también ADR-0003 («Consecuencias»: «la primera comprobación real es la manual de #6» → «de #8») y la frase
      equivalente de AGENTS.md («Datos sensibles»);
    - los hosts de Kia no se escriben en AGENTS.md ni en el ADR-0002 (Q-T2);
    - los pendientes para #7 (presupuesto en `RequestGate`, persistir `LoginThrottle`, el 4002 → volver a registrar)
      y para #8 (`state() == Unreadable` → «Cerrar sesión»; importar el perfil y olvidar la contraseña **solo** con
      `SessionManager.importSigningProfile`/`forgetPassword`, nunca con `AccountSecrets` directo (S7); `FLAG_SECURE` en
      login; no abrir nunca un `Location`/redirect en un navegador ni con un intent);
    - fuera de «Todavía no existe» lo que ya existe.

    En `README.md`, el estado. Y en este plan, «Desviaciones». Sin valores ni rutas locales.

---

## Impacto

- **Capas**:
  - `core/auth/` es Kotlin puro: usa `javax.crypto`, `java.security`, `java.time`, `kotlinx.serialization.json` y
    `kotlinx.coroutines`, y nada de `android.*` ni de OkHttp.
  - `data/net/` usa OkHttp y no usa `android.*`.
  - `KiaConnectApp` y `AppContainer` son las únicas piezas Android nuevas.
  - La regla de AGENTS.md («`core/` sin `android.*`») se mantiene.
- **Agentes del repo**: ninguno (`.claude/agents/` no existe) → pendiente; aplica la cadena global. El
  `security-auditor` debería mirar sobre todo:
  - `KiaAuthApi` (qué se manda a quién, cookies, redirecciones);
  - `SessionManager.logout` (carrera con la renovación);
  - las listas blancas de `.gitleaks.toml` y el canario;
  - `AppContainer` (instancia única);
  - el manifiesto fusionado (permiso y *provider* de `androidx.startup`).
- **Dependencias y su riesgo**:
  - **OkHttp 5.5.1** (`implementation`), a través de `okhttp-android`. Mete en el manifiesto fusionado `INTERNET` y
    un `androidx.startup.InitializationProvider` no exportado. Escribe en logcat sus propios avisos, por su puente de
    `java.util.logging` (`AndroidLog`), a nivel WARN; por ejemplo, una conexión que no se cerró. Mitigación: cerrar
    siempre las respuestas (`use`). Revisión 2 (S8c), **leído en `parent-5.5.1`, no ejecutado**: el aviso de conexión
    filtrada usa `connection.route().address.url`, que es esquema, host y puerto, sin ruta ni query
    (`RealConnectionPool.kt:307-312`). El fallo de un *callback* se registra con `redactedUrl()` = `HttpUrl.redact()`,
    que quita la query y cambia la ruta por `/...` (`RealCall.kt:526-529,584-588`; `HttpUrl.kt:706-716`), pero adjunta
    la excepción: por eso el `Callback` de `Call.await()` no lanza (Contrato, S2 d). Los marcos HTTP/2 solo se
    registran con `Log.isLoggable(DEBUG)`. El código OAuth no aparece en ninguno de esos avisos. Su `proguard.txt` no importa mientras R8 siga apagado (ADR-0004).
    En los tests JVM imprime en stderr un aviso «Possibly running android unit test without robolectric»: inofensivo,
    sin datos.
  - **`kotlinx-coroutines-core` 1.11.0** (`implementation`): sube la transitiva de DataStore de 1.9.0 a 1.11.0 (son
    compatibles hacia atrás según su política de versiones; lo confirman los tests de #4 en CI).
  - **`okio` 3.18.1**, sube desde 3.17.0. Ninguna tiene avisos en OSV.
  - **`mockwebserver3` 5.5.1** (`testImplementation`): no llega al APK.
  - **Tamaño del APK**: no medido (unos cientos de KB más sin R8).
  - **Sin `verification-metadata.xml`**: la cadena de suministro sigue como en #4 (issue pendiente). Las versiones
    van fijadas en el catálogo.
- **Otros sistemas**:
  - Ninguna petición a Kia en CI: los tests usan MockWebServer en `localhost`.
  - Upstream solo se lee.
  - GitHub Actions: dos pasos más (canario de gitleaks y permisos del APK), unos segundos.
- **Datos y producción**:
  - Se cambia el conjunto de entradas del almacén. Nadie las ha escrito nunca: no hace falta migrar, y el APK release
    que tenga Tomás instalado no guarda nada.
  - No se despliega nada.
  - Con este PR el APK puede hablar con Kia, pero **ningún código lo llama** (no hay pantalla). El riesgo de bloqueo de
    la cuenta aparece cuando una pantalla llame a `login` (#8).

---

## Marcha atrás

- **Cómo se revierte**: AGENTS.md, «Marcha atrás». Un PR con `git revert <merge-commit>` sobre `main`, nunca un push
  directo. No hay datos que migrar: tras revertir, `SecureEntry` vuelve a las 4 entradas viejas y nadie habrá guardado
  `SESSION_TOKENS` (no hay pantalla que llame a `login`).
- **Señal**:
  - el workflow `APK Android` en rojo en `main` (tests, lint, canario de gitleaks, permisos del APK o `secrets-scan`);
  - un APK que no instala o no abre;
  - un hallazgo de gitleaks en `main`. Si es un valor real, es un **incidente**: borrar el commit no basta en un repo
    público (§C.4 del plan v1); se avisa a Tomás y no se hace nada más sin él.

  Las vigila Tomás al mergear (y el `pr-watcher` si se usa).
- **Reversible**: sí, entero. Ninguna migración. El `.gitleaks.toml` se va con el revert.

---

## Verificación

**En local no hay JDK 17 ni Android SDK**: los informes dirán «no verificado en local; verificado en Actions run <URL>».

- CI (obligatorio, con enlace): `APK Android` en verde en el PR. Se comprueba en el log:
  - `./gradlew testDebugUnitTest lintDebug assembleDebug`, con los tests nuevos en el resumen de `testDebugUnitTest`;
  - el paso de `assembleRelease` con keystore efímero (sin cambios);
  - «Permisos del APK debug»;
  - en `secrets-scan`, el historial con `.gitleaks.toml` y el canario.
- Local:
  - `gitleaks git --redact --no-banner .` en verde, que ya usa las reglas nuevas;
  - `git grep -nE "logging-interceptor|HttpLoggingInterceptor|TrustManager|HostnameVerifier|hostnameVerifier\(|sslSocketFactory\(|gitleaks:allow" -- app .github .gitleaks.toml`
    sin resultados (salvo las muestras construidas en ejecución de `NoInsecureNetworkInMainSourcesTest`);
  - (S2) `git grep -nE "toHttpUrl\(\)|toMediaType\(\)|\.url\(\"|\.url\([a-z]" -- app/src/main`: sin `toHttpUrl()`, y
    `toMediaType()` solo sobre literales; ningún `Request.Builder.url(String)` (solo `.url(HttpUrl)`);
  - `git grep -n "SecureStoreFactory.create(" -- app/src/main`: solo `AppContainer.kt` y la definición;
  - `git grep -nE "catch \((e|_): (Exception|Throwable)\)|runCatching" -- app/src/main/java/io/github/techtsantana/kiaconnect/core/auth app/src/main/java/io/github/techtsantana/kiaconnect/data/net`:
    solo en parsers no `suspend` (`CciResponseParser`, `SigningProfileParser`, `TokenSetCodec`), como
    `KiaResponseParser`. `PasswordCipher` captura `GeneralSecurityException` e `IllegalArgumentException`;
  - búsqueda de `C:\\Users` en el diff, sin resultados.
- Revisión (`reviewer` y `security-auditor`): que el diff no tenga ningún valor de la app oficial. Los hosts solo
  pueden estar en `KiaEuEndpoints.PRODUCTION` (Q-T2), nunca en ADR-0002, AGENTS.md, README,
  `docs/perfil-de-firma.md` ni en este plan.
- Manual: **ninguna en esta tarea**. La primera prueba real es la de #8 (Q-T1 = a).

---

## Criterios de aceptación

Todos se comprueban en el run de CI salvo los que dicen «revisión».

- **CA1** — Dado `signing_profile_synthetic.json`, `SigningProfileParser.parse` devuelve `Valid` y cada campo tiene su
  valor · test: `SigningProfileParserTest` › `syntheticFixtureIsValid`.
- **CA2** — Dado el perfil sintético con un campo cambiado, el resultado es `Invalid` con el motivo y el campo
  esperados, y el `toString()` no contiene el valor original:
  - cada campo ausente → `MISSING_FIELD` y ese campo;
  - cada campo con un valor fuera de su forma → `BAD_FORMAT`;
  - un campo extra → `UNKNOWN_FIELD` con `field = null`;
  - más de 8192 caracteres → `TOO_LARGE`;
  - `"x"` → `NOT_JSON`;
  - `[]` → `NOT_AN_OBJECT`;
  - `version` 2 → `BAD_FORMAT`/`VERSION`.

  · test: `SigningProfileParserTest` › `missingFieldIsReported`, `badFormatIsReported`, `unknownFieldIsRejected`,
  `oversizedIsRejected`, `notJsonAndNotObject`, `wrongVersion`, `toStringIsRedacted`.
- **CA3** — Dados el perfil y los datos de la tabla de vectores, `CciFingerprint.compute` devuelve exactamente los dos
  hex esperados, y el cuerpo con espacios da lo mismo que su versión compacta · test: `CciFingerprintTest` ›
  `knownAnswerEmptyBody`, `knownAnswerBodyIgnoresWhitespace`.
- **CA4** — Dado el perfil sintético y `epochSeconds = 1700000000`, `CcapiStamp.compute` devuelve `EXPECTED_STAMP`. Con
  una clave más corta que el mensaje, la salida tiene la longitud de la clave · test: `CcapiStampTest` › `knownAnswer`,
  `truncatesToShorter`.
- **CA5** — Dada una clave RSA de 2048 generada en el test y publicada como n/e en base64url sin relleno,
  `PasswordCipher.encrypt("contraseña-de-prueba", n, e)` da un hex en minúsculas de 512 caracteres que la clave privada
  descifra a la contraseña. Con n/e inválidos, o con una clave de 1024 bits, devuelve `null` sin lanzar · test:
  `PasswordCipherTest` › `roundTripWithGeneratedKey`, `invalidJwkIsNull`, `shortModulusIsRejected`.
- **CA6** — Para cada variante de `AuthError`, `userMessage` es el literal de la tabla. Construidos en un test en el que
  hay tokens y contraseña con marcadores (`MARCADOR-SECRETO`), ni `toString()` ni `userMessage` de ningún `AuthError`,
  `AuthResult`, `CciTokens`, `CcsToken`, `TokenSet`, `AccessGrant`, `AuthCode` ni `SigningProfile` contiene el
  marcador · test: `AuthErrorTest` › `userMessagesAreLiteral`, `nothingLeaksMarkers`.
- **CA7** — En `CciResponseParser`:
  - `parseCciTokens(cci_token_response.json)` da los 7 campos;
  - sin `accessToken` da `null`;
  - `parseRefresh(cci_refresh_response_partial.json, previo)` conserva los campos que faltan;
  - `parseCcsToken` acepta `accessToken` o `ccsAccessToken` y lee `expiresTime`;
  - un token con un espacio o un carácter de control da `null`;
  - `gateRejectionCode(401, cci_gate_rejection_9036.json) == 9036`;
  - `gateRejectionCode(500, mismo cuerpo) == null`;
  - `gateRejectionCode(400, cci_business_error.json) == null`.

  · test: `CciResponseParserTest` › un caso por línea.
- **CA8** — `SignInRedirect.classify`:
  - `…/cb?code=abc` → `Code`;
  - `?error=x&error_description=%20Invalid%20Credentials%20` → `InvalidCredentials`;
  - `?error=x&error_description=otra` → `Rejected`;
  - ruta con `/web/v1/user/authorization` → `ConsentRequired`;
  - URL con `authorize` sin `code` → `BackToLogin`;
  - `null` → `Unknown`;
  - `?code=` con un carácter fuera de forma → `Unknown`.

  Además, `KiaResponseParser.parseDeviceRegistration(notifications_register.json)` → `Success` con el `deviceId`
  ficticio; con `retCode` `F` → `Failure(Server)`.

  · test: `SignInRedirectTest` › un caso por línea; `KiaResponseParserTest` › `deviceRegistration*`.
- **CA9** — `TokenSetCodec.decode(encode(t))` devuelve lo mismo campo a campo. `decode` de un JSON con `v = 2`, sin
  `ccsAccessToken` o que no es JSON da `null`. `TokenSet.validUntil(0, 3600) == 3_240_000`;
  `validUntil(0, null) == 3_240_000`; `validUntil(0, 100) == 300_000`. `isValidAt` es falso a 10 s del final · test:
  `TokenSetCodecTest` › `roundTrip`, `rejectsBadInput`, `validUntilMarginAndFloor`, `graceWindow`.
- **CA10** — El almacén:
  - `SecureEntry.entries.map { it.storageKey }` es exactamente `[username, password, session_tokens, device_id,
    signing_profile]`;
  - `storedEntries()` lista las entradas con blob aunque la clave no esté disponible, y da `null` con `IOException`;
  - `saveDeviceId` hace que `deviceId()` devuelva ese valor;
  - `logout()` deja `storedEntries()` vacío.

  · test: `DataStoreSecureStoreTest` › `entriesAreTheClosedSet`, `storedEntriesListsPresentBlobsWithoutDecrypting`,
  `storedEntriesIoErrorIsNull`; `AccountSecretsTest` › `saveDeviceIdOverridesRandom`, `logoutClearsEverything`.
- **CA11** — `KiaHttpClientFactory.create()`:
  - `interceptors` y `networkInterceptors` vacíos;
  - `retryOnConnectionFailure == false`, `followRedirects == false` y `followSslRedirects == false`;
  - tiempos de espera de 5/30/30/40 s;
  - `cache == null` y `cookieJar == CookieJar.NO_COOKIES` (S8a).

  Además, `KiaEuEndpoints.PRODUCTION` tiene los tres hosts con esquema `https`.

  · test: `KiaHttpClientFactoryTest` › `noInterceptorsNoRetriesNoRedirects`, `timeouts`, `noCacheNoCookies`, `productionIsHttps`.
- **CA12** — Dado MockWebServer, `signIn`:
  - hace `GET authorize` con `response_type`, `client_id`, `redirect_uri`, `lang`, `state` y `country`, y sigue un 302
    del mismo host;
  - hace `GET certs` y después `POST signin`;
  - el formulario tiene exactamente los 11 campos del Contrato;
  - el `password` del formulario descifra, con la clave privada del test, a la contraseña;
  - la cookie que puso *authorize* viaja en *signin*;
  - el `User-Agent` es `idpUserAgent`;
  - el 302 de *signin* no se sigue y devuelve `Success(AuthCode)`.

  · test: `KiaAuthApiTest` › `signInHappyPath`.
- **CA13** — Errores de `signIn`:
  - `abusing` en el cuerpo de *authorize*, o redirección a `/error?status=400` → `Blocked`;
  - 503 en *certs* → `ServerUnavailable(CERTS, 503)`;
  - 404 en *certs* → `Unexpected(CERTS, 404, null)`;
  - 200 en *signin* → `Unexpected(SIGN_IN, 200, null)`;
  - `Location` con *invalid credentials* y contraseña de 21 caracteres → `InvalidCredentials(true)`;
  - consentimiento → `ConsentRequired`;
  - 11 redirecciones → `Unexpected(AUTHORIZE, …)`;
  - una redirección a otro host no se sigue (el servidor de ese host recibe 0 peticiones);
  - (S4) una redirección a `http://` del mismo host, o al mismo host con otro puerto, no se sigue;
  - (S2) un `Location` malformado que contiene `MARCADOR-SECRETO` (en *authorize* y en *signin*) da
    `Unexpected(…)` sin lanzar, y ni el resultado ni su `toString()` contienen el marcador.

  · test: `KiaAuthApiTest` › un caso por línea.
- **CA14** — `exchangeCode`, `exchangeCcs` y `refreshCci`, contra MockWebServer, con un reloj fijo:
  - van al servidor `cci` con todas las cabeceras de firma del Contrato;
  - `X-Fingerprint` = `CciFingerprint.compute(perfil, X-Timestamp, cuerpo recibido)`;
  - `exchangeCode` lleva `code` en la query y cuerpo vacío;
  - `exchangeCcs` lleva `serviceType=CCS`, `authorization: Bearer …`, `Authentication` y, si hay *exchangeable token*,
    `exchangeable-token`/`non-ccs-token`;
  - `refreshCci` manda los 7 campos en JSON y toma la cookie `t` de `Set-Cookie` como `exchangeableAccessToken`; una
    cookie `at=` no cuenta.

  · test: `KiaAuthApiTest` › `codeExchangeSigned`, `ccsExchangeHeaders`, `refreshSignedOverBodyAndCookieT`,
  `refreshIgnoresOtherCookies`.
- **CA15** — En los tres pasos CCI:
  - 401 con `{"code": 9035|9036|9037}` → `SigningProfileOutdated(code)`;
  - 502 → `ServerUnavailable`;
  - 400 con `{"code": 9013}` → `Unexpected(…, 400, 9013)`.

  Además, `registerDevice` contra el servidor `ccapi`: `Stamp` = `CcapiStamp.compute(perfil, reloj/1000)`; cuerpo con
  `pushRegId` de 64 hex, `pushType` del perfil y `uuid` con forma de UUID; `Success(deviceId)`.

  · test: `KiaAuthApiTest` › `gateRejectionIsProfileOutdated`, `serverErrorIsUnavailable`, `businessErrorIsUnexpected`,
  `registerDeviceStampAndBody`.
- **CA16** — Dado un `RequestGate` que cuenta y deja pasar N peticiones:
  - en un login completo, las llamadas a `tryAcquire` son exactamente las peticiones que reciben los tres servidores,
    saltos de redirección incluidos;
  - con `tryAcquire` en `false` desde la tercera, el resultado es `BudgetExhausted` y los servidores reciben 2;
  - con el servidor cerrado (`IOException`), el resultado es `Network`.

  · test: `KiaAuthApiTest` › `gateCountsEveryHop`, `gateDenialStopsBeforeSending`, `ioErrorIsNetwork`.
- **CA17** — `SessionManager.login` con `FakeAuthApi`:
  - éxito → `SESSION_TOKENS` guardado, `DEVICE_ID` = el del registro, `USERNAME` guardado;
  - con `rememberPassword = false`, `PASSWORD` no existe;
  - si el registro falla con `Unexpected`, se usa el UUID de `deviceId()` y el login sigue;
  - sin perfil → `SigningProfileMissing` y 0 llamadas a la API;
  - perfil inválido → `SigningProfileInvalid` y 0 llamadas;
  - con `truncatePasswordTo20`, `signIn` recibe los 20 primeros caracteres.

  · test: `SessionManagerTest` › `loginPersistsSession`, `loginWithoutRememberStoresNoPassword`,
  `registerFailureFallsBackToRandomDeviceId`, `missingProfileMakesNoCalls`, `invalidProfileMakesNoCalls`,
  `truncatesWhenAsked`.
- **CA18** — `accessGrant`:
  - con un token válido → `Success` y 0 llamadas;
  - caducado → 1 `refreshCci` + 1 `exchangeCcs` y la sesión guardada se actualiza;
  - si el refresh falla con `Unexpected` y hay contraseña recordada → un `login` completo;
  - si no la hay → `NeedsPassword`;
  - si el refresh falla con `SigningProfileOutdated`, `ServerUnavailable` o `Network` → ese error y **ningún** `signIn`;
  - `onAccessRejected` con el token vigente → una renovación;
  - con un token ya sustituido → 0 llamadas y el nuevo;
  - (S3) si el refresh falla y el login interno con la contraseña recordada da `InvalidCredentials` → `NeedsPassword`,
    `PASSWORD` borrada y una sola llamada a `signIn`; si da `Blocked` → `Blocked`, `PASSWORD` conservada y una sola
    llamada a `signIn`.

  · test: `SessionManagerTest` › `validTokenNoCalls`, `expiredRefreshes`, `refreshFailureRelogsWithRememberedPassword`,
  `refreshFailureWithoutPasswordNeedsPassword`, `noReloginOnProfileOutdatedServerOrNetwork`,
  `onAccessRejectedRefreshesOnce`, `onAccessRejectedWithStaleGrantReturnsCurrent`,
  `reloginInvalidCredentialsForgetsPassword`, `reloginBlockedKeepsPasswordAndStops`.
- **CA19** — Concurrencia:
  - dos `accessGrant()` simultáneos con el token caducado → **una** sola renovación (`FakeAuthApi` cuenta 1) y los dos
    reciben el mismo grant;
  - `logout()` lanzado mientras `refreshCci` está suspendido → `logout` devuelve `true`, la renovación termina en
    `Cancelled` o `Network`, y `storedEntries()` queda vacío aunque el `FakeAuthApi` complete después la respuesta;
  - (S7) una operación que se lanza mientras `logout` espera el `join` devuelve `Cancelled` y hace 0 llamadas a la API
    y al almacén;
  - (S7) `importSigningProfile` con el perfil sintético → `Success` y `SIGNING_PROFILE` guardado; con uno inválido →
    `SigningProfileInvalid` y nada guardado; `forgetPassword()` borra solo `PASSWORD`.

  · test: `SessionManagerTest` › `concurrentGrantsSingleFlight`, `logoutDuringRefreshLeavesNothing` (pendientes 1 y 2
  de ADR-0003), `operationStartedDuringLogoutIsCancelled`, `importSigningProfileValidates`,
  `forgetPasswordGoesThroughSession`.
- **CA20** — `state()`:
  - sin sesión → `SignedOut`;
  - tras el login → `SignedIn`;
  - con `SESSION_TOKENS` guardado y el `SoftwareKeyProvider` en modo «falla» → `Unreadable`, y en ese estado
    `accessGrant()` → `StorageUnavailable`;
  - tras `logout()` → `SignedOut`.

  Límite de intentos: 3 `InvalidCredentials` seguidos → el cuarto `login` da `Throttled` y 0 llamadas; con el reloj 15
  min después, vuelve a llamar; un éxito pone el contador a cero.

  · test: `SessionManagerTest` › `stateTransitions`, `unreadableOffersLogout` (pendiente 3 de ADR-0003);
  `LoginThrottleTest` › `locksAfterThreeAndUnlocksAfter15Min`, `successResets`.
- **CA21** — De extremo a extremo, contra los tres MockWebServer, con perfil sintético y almacén cifrado en memoria:
  - `login` → `Success`; las peticiones llegan en el orden register → authorize (+ salto) → certs → signin → token →
    token-exchange, cada una a su host;
  - el blob de `SESSION_TOKENS` no contiene en claro ningún token sintético;
  - con el reloj pasado la caducidad, `accessGrant` hace token-refresh → token-exchange (2 peticiones) y devuelve el
    token CCS nuevo.

  · test: `LoginFlowTest` › `fullLoginThenRefresh`.
- **CA22** — Las fixtures nuevas pasan `FixturePrivacyTest` sin cambiarlo (sin `eyJ`, sin UUID no ficticios, sin
  emails) · test: `FixturePrivacyTest` › `fixturesContainNoPersonalData`.
- **CA23** — Manifiesto y `network_security_config.xml`:
  - en el manifiesto solo `android.permission.INTERNET`, y `<application>` con `android:name=".KiaConnectApp"`,
    `android:networkSecurityConfig="@xml/network_security_config"` y sin `usesCleartextTraffic="true"`;
  - en el XML, `base-config` con `cleartextTrafficPermitted="false"` y un único `certificates` con `src="system"`;
  - sin `debug-overrides` ni `domain-config`.

  El APK debug, además, solo pide `INTERNET` y el permiso `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` propio.

  · test: `BackupRulesTest` › `onlyInternetPermission`; `NetworkSecurityConfigTest` › `cleartextOffSystemAnchorsOnly`,
  `manifestReferencesConfig`; CI: paso «Permisos del APK debug» en verde.
- **CA24** — En `src/main`, ningún `TrustManager`, `X509TrustManager`, `HostnameVerifier`, `hostnameVerifier(`,
  `sslSocketFactory(`, `HttpLoggingInterceptor` ni `"http://"` en `.kt`; las muestras construidas en ejecución se
  detectan · test: `NoInsecureNetworkInMainSourcesTest` › `mainSourcesHaveNoInsecureNetwork`, `detectorsCatchSamples`.
- **CA25** — `SecureStoreFactory.create(` aparece en `src/main` solo en `AppContainer.kt`, fuera de su definición
  (pendiente 1 de ADR-0003) · test: `SingleSecureStoreTest` › `onlyAppContainerCreatesTheStore`.
- **CA26** — El canario de gitleaks: cada una de las 5 reglas propias detecta su muestra aleatoria generada en el
  runner, el triplete mixto (un elemento `TEST…` y dos aleatorios) **se detecta**, y el fichero negativo no produce
  ningún hallazgo · CI: paso «Reglas propias de gitleaks (canario)» en verde
  en `secrets-scan`.
- **CA27** — `gitleaks git --config .gitleaks.toml` sobre todo el historial, en verde · CI: paso «Buscar secretos en
  todo el historial».
- **CA28** — `THIRD_PARTY_NOTICES.md` tiene la columna «Commit» y las 7 filas nuevas con `e1b02afe…`, y cada fichero
  de esa tabla lleva la cabecera de derivación · revisión: `reviewer` (diff de `THIRD_PARTY_NOTICES.md` frente a
  `git grep -l "Derivado de hyundai_kia_connect_api"`).
- **CA29** — Ni el diff ni el PR, el ADR-0002, `docs/perfil-de-firma.md` o AGENTS.md contienen un valor de la app
  oficial de Kia. Los hosts solo pueden estar en `KiaEuEndpoints.PRODUCTION`; ni ADR-0002, ni AGENTS.md,
  ni `docs/perfil-de-firma.md`, ni README los escriben (Q-T2). ADR-0003 y AGENTS.md ya no dicen que la primera prueba
  real sea la de #6 (Q-T1) · revisión: `reviewer` y `security-auditor`
  sobre el diff completo, más CA26-CA27 como red automática.
- **CA30** — ADR-0002, `docs/perfil-de-firma.md`, AGENTS.md y README actualizados según el paso 17 · revisión:
  `reviewer`.

---

## Fuera de alcance

- Pantallas de importación del perfil, de login y «Cerrar sesión»; `FLAG_SECURE` → **#8**.
- Lista de vehículos, lecturas, `RequestBudget` real conectado a `RequestGate`, persistencia de `LoginThrottle` y el
  nuevo registro del dispositivo ante un 4002 → **#7**.
- Rutas *legacy* `domain/api`, región 9 (GSPA), PIN o token de control, OTP: no están en la v1 (si hicieran falta,
  issue nueva).
- *Certificate pinning* para los hosts de Kia: cualquier rotación de sus certificados rompería la app. Issue nueva si
  se quiere: «Valorar certificate pinning para los hosts de Kia».
- R8 y sus reglas para OkHttp (ADR-0004, issue aparte). `verification-metadata.xml` y Dependabot (issues ya
  señaladas).
- Activar *secret scanning* y *push protection* de GitHub (P10 del plan v1; configuración del repo, la decide Tomás).

---

## Preguntas abiertas

### Preguntas para Tomás (cerradas en la revisión 3)

- **Q-T1 — Cerrada: (a).** La primera prueba con la cuenta real es la de #8, con el APK release de #5, y se mantiene el
  orden #6 → #7 → #8: cuando la app llame de verdad a Kia ya existirá el presupuesto persistido de #7. El documenter
  corrige ADR-0003 y AGENTS.md, que hoy dicen que la primera prueba real es la de #6 (paso 17, CA29). Planteamiento
  original y opinión del auditor, abajo.
- **Q-T2 — Cerrada.** Los hosts de Kia **no** son valores de P1 y van en el código (`KiaEuEndpoints.PRODUCTION`). Aun
  así, no se escriben en este plan, ni en ADR-0002, ni en AGENTS.md; solo queda lo ya versionado en el plan de la v1.
  Coincide con la opinión del auditor.

<details><summary>Planteamiento original (revisión 2)</summary>

- **Q-T1 — ¿Cuándo es la primera prueba con la cuenta real?** Este PR no tiene pantalla, así que el login solo queda
  probado con MockWebServer y vectores sintéticos (la fila T4 del plan v1 pedía una prueba manual que aquí no cabe).
  - **(a) Recomendada.** La primera prueba es la de #8, con el APK release de #5, y se mantiene el orden #6 → #7 → #8.
    Así, cuando la app llame de verdad a Kia ya existe el presupuesto de peticiones de #7 (§C.6: «cada llamada cuenta»).
    El coste: si el login falla contra Kia, se descubre dos PR más tarde.
  - **(b)** Adelantar #8 a #7, con la lista de vehículos (una llamada; el parser ya existe) movida de #7 a #8. Da
    antes el primer contacto real, pero sin el presupuesto persistido. Solo los topes de este PR: 3 intentos y un ciclo
    de renovación por operación.

  ADR-0003 y AGENTS.md dicen hoy «la primera prueba real es la manual de #6»; el documenter lo corrige según la
  respuesta.

  **Opinión del `security-auditor` (pasada `plan`): (a).** `LoginThrottle` vive en memoria y se reinicia al matar el
  proceso; sin el presupuesto persistido de #7, nada limita los intentos entre arranques, y la cuenta queda expuesta a
  bloqueos (9035, WAF «abusing»). Si Tomás elige (b), condiciones mínimas del auditor:
  - solo el APK release de un run sobre `main`;
  - un único intento de login, vigilado;
  - la contraseña **sin** «recordar»;
  - S3 corregido antes (ya lo está en esta revisión).
- **Q-T2 — ¿Los hosts de Kia cuentan como «valores de la app oficial» (P1)?** El plan los deja **en el código**
  (`KiaEuEndpoints.PRODUCTION`): son nombres DNS públicos y tenerlos fijos impide que un perfil importado mande la
  contraseña a otro servidor. Dos de ellos ya están en el repo público: los cita el plan v1, que está versionado
  (`docs/superpowers/plans/2026-12-16-1-v1-solo-lectura.md:86-87`). **AGENTS.md, README y los ADR no citan ninguno**
  (revisión 2, S9: la versión anterior de esta pregunta decía, por error, que AGENTS.md también los citaba). Si Tomás lee
  P1 de forma estricta, pasan al perfil con una lista blanca de dominios de Kia en el código, y este plan cambia:
  Contrato del perfil, `KiaEuEndpoints` y CA11. Mientras tanto, el plan no los escribe.

  **Opinión del `security-auditor` (pasada `plan`): los hosts no son valores de P1 y en el código son más seguros.**
  - No son claves ni identificadores de la app: son nombres DNS visibles en cualquier captura de red, y dos ya están en
    el repo.
  - Fijarlos ata las credenciales a su destino. Llevarlos al perfil abre la desviación de credenciales por un perfil de
    terceros, y solo se compensa con una lista blanca de dominios en el código, que los vuelve a poner en el repo.
  - Recomienda dejarlos en `KiaEuEndpoints.PRODUCTION` y aceptar que aparezcan en ese fichero, por
    esquema y host. No hace falta ocultarlos en comentarios con más celo que el resto del protocolo, pero tampoco
    copiarlos a más sitios.

</details>


### Hipótesis y asunciones (no bloquean; el run o la primera prueba real las confirman)

- **H1 (no verificado)** — `_get_cookies` y `_set_session_language` (`KiaUvoApiEU.py:204-205`) se omiten: el flujo CCI
  no usa su resultado y cada uno es una petición más. Si en la primera prueba real el login o las lecturas de #7
  fallan por idioma o por sesión, se añaden en una issue nueva.
- **H2 (leído, no ejecutado)** — OkHttp Android funciona en los tests JVM sin Robolectric (`PlatformRegistry`, con
  `SDK_INT == 0`, usa la plataforma JVM). Si el run falla por eso, el implementer para y lo reporta; **no** activa
  `unitTests.isReturnDefaultValues` ni añade Robolectric por su cuenta.
- **H3 (no verificado)** — El formato de salida de `aapt2 dump permissions` (paso de CI) y el nombre exacto del permiso
  que añade `androidx.core`. El implementer adapta el análisis a lo que vea en el log, no la lista permitida.
- **H4 (asunción)** — `lang=en`, `country=de`, idioma `en` y zona `Europe/Berlin`, como upstream. El idioma de la
  respuesta no importa: la app nunca muestra `resMsg`.
- **H5 (asunción)** — Las redirecciones de *authorize* se quedan en el host IDP. Si en la prueba real salieran a otro
  host, el resultado sería `Unexpected(SIGN_IN)` o `InvalidCredentials`, y habría que ampliar la lista de hosts en el
  código.
- **H6 (heredada, P7)** — No se sabe cuánto dura el refresh token CCI. Si dura poco, la app pedirá la contraseña a
  menudo cuando no esté recordada.
- **P-dep (riesgo de dependencias)** — Subir `kotlinx-coroutines` a 1.11.0 y `okio` a 3.18.1 por debajo de DataStore
  1.3.0. Si algún test de #4 falla tras subirlas, el implementer para y lo reporta; no baja ni fija versiones por su
  cuenta.
- **Legal/ToS** — Sigue pendiente de una persona (marco de P1 en el plan v1); este plan no lo resuelve.

---

## Respuesta a 🛡plan

Informe: `security-feat-6-login-kia-europa-plan.md` del scratchpad de la sesión. Veredicto: **CHANGES_REQUESTED** (S1
y S2 importantes, S3-S9 menores). Todos se incorporan; ninguno se rechaza. En la revisión 2, Q-T1 y Q-T2 seguían abiertas para Tomás, con
la opinión del auditor recogida en cada una.

| Hallazgo | Cómo queda resuelto | Dónde |
|---|---|---|
| **S1** [IMP] La clave sintética del Stamp dispara `generic-api-key` | Clave sintética nueva de baja entropía («TEST» × 13, 52 B, empieza por `VEVTV`): `gitleaks dir` 8.30.1 con las reglas por defecto no la marca. `EXPECTED_STAMP` recalculado; los HMAC no cambian. Regla: los sintéticos de alta entropía se construyen con patrones repetidos | Contrato (vectores) |
| **S2** [IMP] `IllegalArgumentException` de OkHttp con el valor en el mensaje | Contrato «URL y tipos de contenido»: `Location` solo con `HttpUrl.resolve`/`toHttpUrlOrNull()` → `Unexpected` si es `null`; URL de petición solo con `HttpUrl.Builder`; `toMediaType` solo de literales; `Callback` que no lanza. `SignInRedirect.classify(HttpUrl?)` | Contrato; CA13 (`Location` malformado con marcador); Verificación (`git grep`) |
| **S3** Re-login con una contraseña recordada que ya no vale | Si el login interno da `InvalidCredentials` → `forgetPassword()` + `NeedsPassword`; con `Blocked`/`ConsentRequired` no se reintenta | Contrato (Renovación); CA18 |
| **S4** Redirecciones por host, no por origen | Mismo esquema, host y puerto que `idpBase` | Decisión 8; tabla de peticiones; CA13 |
| **S5** Huecos de gitleaks | Quinta regla `kia-signing-profile-text-field` (package id, redirect URI, agentes de usuario, client name y push type), con lista blanca `(?i)^test` y `https://test.invalid/`, y su muestra en el canario. Versión, os code/version, modelo y proveedor de notificaciones dependen de la revisión, y el ADR-0002 lo dice | Contrato (gitleaks, canario); ADR-0002; CA26 |
| **S6** Lista blanca del triplete sin anclar | Solo exime el triplete con los **tres** elementos `TEST…` (`regexTarget = "match"`, anclada); el canario añade un triplete mixto que debe detectarse | Contrato (gitleaks, canario); CA26 |
| **S7** Carrera al empezar durante `logout`; `account` público | `closing` + época comprobados **al empezar** (→ `Cancelled` sin llamadas); `AppContainer` solo expone `session`; `SessionManager.importSigningProfile` y `forgetPassword` para #8 | Decisión 7; Contrato (Sesión, App); CA19; paso 17 |
| **S8** Endurecimiento de red | (a) CA11 comprueba `cache == null` y `CookieJar.NO_COOKIES`; (b) `PasswordCipher` rechaza un módulo de menos de 2048 bits (CA5); (c) avisos de OkHttp en logcat leídos en `parent-5.5.1`: host sin ruta ni query, o URL redactada | Contrato; CA5; CA11; Impacto |
| **S9** Dato inexacto en Q-T2 | Corregido: los hosts solo los cita el plan v1 (`:86-87`); AGENTS.md, README y los ADR no citan ninguno | Q-T2 |

**Ficheros**: sin altas ni bajas (los cambios caen en ficheros que ya estaban en la lista).

---

## Desviaciones

Registradas el 2026-12-18 a partir del informe del implementer. Ninguna cambia un criterio de aceptación; el implementer no
tocó ningún fichero fuera de la lista del plan. Manda el diff.

1. **`core/auth/SignInRedirect.kt` importa `okhttp3.HttpUrl`.** El Contrato fija `classify(location: HttpUrl?)`, y choca
   con la nota de Impacto «core/auth sin OkHttp». Se mantuvo el Contrato: es el único import de OkHttp en `core/auth`.
2. **`onAccessRejected(grant)` con un grant que ya no es el vigente** se comporta como `accessGrant()`: devuelve el
   token actual si sigue válido y lo renueva si caducó; no fuerza una renovación por un token que ya no se usa.
3. **`SessionManager.logout()` corre en `withContext(NonCancellable)`**, no en el scope propio: sube la época, cancela y
   espera a los hijos del scope, y borra bajo el `Mutex`. No se puede cancelar a medias y ninguna escritura en vuelo
   sobrevive.
4. **`cci_refresh_response_partial.json` incluye `idToken`**, además de `accessToken` y `refreshToken`; los campos que
   faltan se conservan del `previous`, que es lo que prueba el test.
5. **El perfil sintético usa agentes de usuario distintos por servicio** (prefijo `TEST`) para que los tests comprueben
   qué cabecera va a cada host.
6. **`InMemoryCookieJar`** toma el reloj del sistema, no el `clock` inyectado: `Cookie.parse` de OkHttp calcula
   `Max-Age` con la hora real. Su test parte de `System.currentTimeMillis()`.
7. **Valores cambiados para no disparar las reglas nuevas de gitleaks** (se cambió el valor, no la regla): los siete
   campos del cuerpo de refresh en `KiaAuthApiTest` son una cadena separada por espacios, y en el canario el nombre
   `cciPackageId` de la muestra positiva se parte en dos literales de shell.
8. **Ajustes menores:** el comentario de `.gitleaks.toml` describe las exclusiones en línea sin escribir su nombre
   literal, y el paso «Permisos del APK debug» lee también `uses-permission-sdk-23`.
9. **`THIRD_PARTY_NOTICES.md`:** columna «Commit» (`125bf82…` en las 4 filas de #3, `e1b02afe…` en las 7 nuevas), texto
   que cubre `core/api/`, `core/auth/` y `data/net/`, y una frase: los derivados no copian valores de la app oficial.
10. **`AuthResult.kt`:** el mensaje de `SigningProfileInvalid` usa `this.field`, porque `field` a secas es una palabra
    clave dentro de un getter. El texto no cambia.
11. **S10 (pasada de seguridad `impl`):** `kia-signing-profile-field` y `kia-signing-profile-text-field` admiten una
    anotación de tipo opcional antes del `=` (`val x: String = …`); el canario gana dos muestras con tipo y el negativo
    tres declaraciones con tipo (commit `fe816c9`).
12. **Documentación:** el plan y el documenter dejaron `docs/perfil-de-firma.md` además del ADR-0002 (paso 17).
    S12 de la pasada `impl` queda como pendiente de #8 en `AGENTS.md`: «Cancelar» en la UI no deshace un login en
    marcha.

**Verificación del implementer:** CI en verde sobre `e0b1487` (run 50281901163; 213 tests, lint, APK release de
prueba, gitleaks y canario) y sobre `fe816c9` (run 50283529310). Sin ninguna petición a Kia: el login real no está
probado (prueba en #8).

Ficheros fuera de la lista «Ficheros» del plan: `docs/adr/0003-almacen-de-secretos.md` se modificó (primera prueba real
de #6 a #8, pendientes de #4 resueltos y `SESSION_TOKENS`), porque lo piden el paso 17 y CA29.
