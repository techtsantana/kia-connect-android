# Plan — #1 · Crear la v1 de solo lectura con todos los datos de Kia Connect Europa

> Copia en el repo del plan aprobado (revisión 3, 2026-12-16). Las rutas `<scratchpad>` eran ficheros de trabajo de la sesión y no están en el repo.


Repo: `techtsantana/kia-connect-android` (público, `main` sin protección, un solo commit `0e72bb0 Initial commit`
con `README.md`, `LICENSE` MIT y `.gitignore` de Android). Checkout en `~\kia-connect-android`.
Issue #1: `enhancement`, `en-curso`, `prioridad:alta` (leída con `gh issue view 1 --json ...`, sin comentarios).
Fecha del plan: 2026-12-16. Autor: planner. Estado: **pendiente del OK de Tomás**.
Revisión 2 (2026-12-16): incorpora los hallazgos de la pasada 🛡plan
(`security-1-v1-plan.md`, CHANGES_REQUESTED: S1-S4 importantes, M1-M11 menores). Ver «Respuesta a 🛡plan» al final.
Revisión 3 (2026-12-16, acotada a T1 = #2): **`compileSdk` pasa de 37 a 37.1** (versión menor) por el fallo de CI en
`:app:checkDebugAarMetadata`; decisión de Tomás, opción (a): subir compileSdk y mantener el BOM 2026.12.00. Ver
«Revisión 3 — compileSdk 37.1» al final. Cambian: tabla de versiones, Contrato, paso 4, paso 7 (nota de `sdkmanager`),
CA1b nuevo y Verificación.

> Este plan hace dos cosas: (A) trocea #1 en issues pequeñas, una por PR, y (B) planifica en detalle **solo la
> primera** (T1, esqueleto Gradle + CI). El resto queda en esbozo y se replanifica cuando le toque.
> Ninguna de las issues T1..T8 está creada: las crea el orquestador tras el OK.

---

## Contexto

**Qué se pide (resumen propio).** Una app Android nativa (Kotlin + Jetpack Compose), solo lectura, que inicia sesión
en Kia Connect Europa (cuenta española, coche de combustión/HEV), lista los vehículos, deja elegir uno y muestra todo
lo que devuelve la API (estado, ubicación, odómetro, avisos, viajes, estadísticas y una vista JSON en crudo). Lectura
cacheada por defecto; lectura forzada solo bajo petición y con aviso; respeta el límite diario. APK debug compilado en
GitHub Actions con tests JVM del parseo sobre fixtures anonimizadas. Coincide con el cuerpo de #1; sin discrepancias.

**Comprobado en el repo y en el entorno:**

- El repo no tiene código, ni `AGENTS.md`/`CLAUDE.md`, ni `.claude/agents/`, ni workflows (`Get-ChildItem -Force`).
  No hay agentes de revisión propios: **pendiente** (nadie los crea sobre la marcha).
- `.gitignore` ya excluye `.gradle/`, `build/`, `.kotlin/`, `local.properties`, `*.apk`, `*.aab`, `*.jks`, `*.keystore`,
  `.idea/`, `google-services.json`. No hay `.gitattributes`.
- `git config core.autocrlf` = `true` en ese checkout → sin `.gitattributes`, `gradlew` saldría con CRLF y fallaría en
  el runner Linux (`/usr/bin/env: 'sh\r'`). Lo cubre el paso 1 de T1.
- Local: solo `java` 8 (del sistema), sin Gradle, sin Kotlin,
  sin Android SDK. **Nada de Android compila en local**: el build y los tests son de GitHub Actions (como en
  `calculadora-puntos`, `.github/workflows/android.yml`).
- Etiquetas del repo: ya existen `en-curso`, `listo-para-merge`, `prioridad:alta`, `enhancement`, `bug`.

**Versiones leídas hoy de la fuente oficial (no inventadas):**

| Pieza | Versión | Fuente |
|---|---|---|
| Gradle | 9.9.4 (actual) | `https://services.gradle.org/versions/current` (`wrapperChecksum` `621008af…cdaf8`) |
| `gradle-wrapper.jar` de 9.9.4 | SHA-256 `621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8` | descargado de `raw.githubusercontent.com/gradle/gradle/v9.9.4/gradle/wrapper/gradle-wrapper.jar` y hasheado: **coincide** |
| AGP | 9.5.3 (última estable; 9.6.0 está en rc) | `dl.google.com/.../com/android/tools/build/gradle/maven-metadata.xml` |
| AGP 9.5 → requisitos | Gradle mín. **9.6.0**, JDK **17**, Build Tools 36.0.0 | `developer.android.com/build/releases/agp-9-5-0-release-notes` (tabla de compatibilidad) |
| AGP 9 → Kotlin integrado | AGP 9.0 activa «built-in Kotlin»: **no** se aplica `org.jetbrains.kotlin.android` | `agp-9-0-0-release-notes` §«Built-in Kotlin» |
| Kotlin (plugin `org.jetbrains.kotlin.plugin.compose`) | 2.4.21 (2.5.0 existe, se elige la última patch de la línea anterior) | Maven Central `kotlin-gradle-plugin/maven-metadata.xml` |
| Compose BOM | 2026.12.00 → `ui`/`ui-tooling`/`ui-tooling-preview`/`foundation`/`foundation-layout`/`animation`/`runtime` 1.13.1, `material3` 1.5.0 | `dl.google.com/.../androidx/compose/compose-bom/maven-metadata.xml` + `compose-bom-2026.12.00.pom` (rev. 3) |
| Compose 1.13.1 `ui`, `ui-tooling`, `ui-tooling-data`, `foundation`, `foundation-layout`, `animation` (`*-android`) | **`minCompileSdk=37` + `minCompileMinorSdk=1`** (= 37.1), `minCompileSdkExtension=0`, `minAndroidGradlePluginVersion=9.1.0` | `aar-metadata.properties` de cada AAR en `dl.google.com/android/maven2` (rev. 3; **la tabla original no los miró**) |
| Compose 1.13.1 `animation-core` · `material3` 1.5.0 | `minCompileSdk=37`, `minCompileMinorSdk=0`, AGP mín. 9.1.0 | ídem (rev. 3) |
| Compose 1.13.1 `runtime`, `ui-tooling-preview` | `minCompileSdk=34`, AGP mín. 8.1.1 | ídem (rev. 3) |
| `androidx.activity:activity-compose` (y `activity`) | 1.13.0 (`minCompileSdk=36`, AGP mín. 8.9.1) | maven-metadata + `aar-metadata.properties` del AAR |
| `androidx.core:core-ktx` | 1.20.0 (**`minCompileSdk=37`**, `minCompileMinorSdk=0`, `minAndroidGradlePluginVersion=9.1.0`) | `aar-metadata.properties` de `core-1.20.0.aar` |
| `androidx.lifecycle:lifecycle-runtime-ktx` | 2.11.1 (`lifecycle-runtime-android`: `minCompileSdk=34`) | ídem |
| `junit:junit` | 4.13.2 | Maven Central |
| Actions | `actions/checkout` v7.0.1 · `actions/setup-java` v6.3.0 · `gradle/actions` v6.5.0 (incluye `setup-gradle` y `wrapper-validation`) · `actions/upload-artifact` v7.0.2 | `gh api repos/<owner>/<repo>/releases/latest` |
| `androidx.security:security-crypto` | 1.1.0 — **«Deprecated all APIs in favour of existing platform APIs and direct use of Android Keystore»** | `developer.android.com/jetpack/androidx/releases/security` |

Consecuencia (rev. 3): **`compileSdk` = 37.1** — `release(37) { minorApiLevel = 1 }` —, lo imponen las seis librerías
de Compose 1.13.1 de arriba (`core-ktx` 1.20.0 y `material3` 1.5.0 se quedan en 37.0). El máximo de **todo** el
classpath es 37.1, con extensión 0: lo confirma el propio AGP en el run 49869285218, cuyo `checkDebugAarMetadata` lista
el cierre transitivo completo y solo da esas seis dependencias, todas con «37.1 or later» (12 mensajes = 6 × 2 en el
log). El AGP mínimo que piden las AAR es 9.1.0 (< 9.5.3). La plataforma `android-37.1 (rev 1)` viene preinstalada en
`ubuntu-latest` = Ubuntu 26.04, imagen `20261129.15.1` (la misma del run), según
`actions/runner-images/images/ubuntu/Ubuntu2604-Readme.md` («Android SDK Platforms»); también build-tools 36.0.0 y
37.0.0. **No hace falta `sdkmanager` ni tocar el workflow.**

---

## Contraste de la investigación

Informe: `<scratchpad>\research-kia-eu-api-claude.md`
(un solo explorador). Contrastado contra las copias de `hyundai_kia_connect_api` en `...\scratchpad\kia_src\` y contra
GitHub/Google/Gradle en lectura.

| Punto | Qué dice el explorador | Fuente primaria | Conclusión |
|---|---|---|---|
| Licencia de la librería | MIT, © 2021 Fuat Akgun | `gh api repos/Hyundai-Kia-Connect/hyundai_kia_connect_api/contents/LICENSE` → «MIT License / Copyright (c) 2021, Fuat Akgun» | **verificado** |
| X-Fingerprint HMAC con piezas por marca extraídas del APK 1.4.0, que rotan | sí | `kia_src/cci_fingerprint.py:1-10` (docstring «recovered from the app's Android 1.4.0 build»), `:22-31` (tabla `_FINGERPRINT_KEYS`, comentario «The pieces rotate with app releases»), `:33-40` (`CLIENT_VERSION="1.4.0"` y resto de identidad) | **verificado**. Los valores no se copian en este plan |
| Host región 1 Kia y service-id | `prd.eu-ccapi.kia.com`, `fdc85c00-…` | `kia_src/KiaUvoApiEU.py:105,107` | **verificado** |
| CCI API Kia | `https://cci-api-eu.kia.com` | `KiaUvoApiEU.py:166` | **verificado** |
| Detección del bloqueo WAF («abusing») | sí | `KiaUvoApiEU.py:266-268` | **verificado** |
| Refresh por `/auth/v2/token-refresh` | sí | `KiaUvoApiEU.py:417` | **verificado** |
| Estado cacheado `ccs2/carstatus/latest` y forzado `ccs2/carstatus` | sí | `KiaUvoApiEU.py:492` y `:587` | **verificado** |
| Stamp, device id, cabeceras, `okhttp/3.12.0` | sí | `ApiImplType1.py:87` (UA), `:262` (`_get_authenticated_headers`), `:2254` (`_get_stamp`), `:2259` (`_get_device_id`) | **verificado** (existencia y ubicación; el detalle byte a byte se revisa en T4) |
| `tripinfo` y `drvhistory` | sí | `ApiImplType1.py:2351-2358`, `:2484` | **verificado** (existencia). Que respondan algo útil en ICE/HEV: **no verificado** (lo dice el propio informe) |
| Login headless sin captcha | sí | Solo código y README de la lib; nadie lo ha ejecutado contra Kia desde aquí | **no verificado** — se comprueba en T4 con la cuenta de Tomás |
| Cuota EU 200/día | wiki comunitaria antigua | No hay fuente oficial | **no verificado** → la app usa un tope local conservador y reacciona a los códigos de límite |
| Recomendar EncryptedSharedPreferences | «guardar en EncryptedSharedPreferences/Keystore» | Notas de versión de `security-crypto` 1.1.0: todas las APIs deprecadas a favor de Keystore directo | **corregido**: se usará Android Keystore (AES-GCM) + DataStore, no EncryptedSharedPreferences (afecta a T3) |
| Elegir región 1 (CCAPI + Stamp XOR) frente a región 9 (GSPA, X-Stamp white-box) | región 1 más barata y con `tripinfo` | `KiaUvoApiEU.py` (región 1) vs `KiaCciApiEU.py`/`GspaApiEU.py` (región 9) | **verificado** como diseño de la lib; la estabilidad futura de la región 1 es **no verificada**. Decisión para T4 (ADR-0002) |

Nada de lo anterior sostiene decisiones de T1 salvo la licencia y la versión de las herramientas (verificadas).

---

## A. Troceado de #1 (una issue por PR, en orden)

Dependencias: T1 → T2 → T3 → T3b → T4 → T5 → T6 → T7 → T8. T4 **no puede empezar** hasta que Tomás resuelva P1
(secretos) y P9 (build no depurable), y hasta que T3b esté mergeada salvo que P9 acepte el riesgo.
Todas con etiqueta `enhancement`; T1-T5 `prioridad:alta`. Cada una con `Parte de #1` en el cuerpo; #1 se queda como
issue paraguas y se cierra con el PR de T8 (o a mano tras él).

| # | Título (imperativo) | Criterios de aceptación (resumen) |
|---|---|---|
| **T1** | Crear el esqueleto Gradle con CI que compile el APK debug y pase los tests JVM | Ver detalle en §B |
| T2 | Parsear la lista de vehículos y el estado CCS2 a modelos Kotlin con fixtures anonimizadas | Dado `fixtures/vehicles.json` → lista con `vehicleId`, `nickname`, `type` (`GN`/`HV`…) y `ccuCCS2ProtocolSupport`; dado `fixtures/carstatus_latest_hev.json` → `VehicleStatus` con combustible, autonomía (`DTE.Total`), odómetro, puertas/bloqueo, ventanillas, capó, maletero, luces, neumáticos (aviso + presión, `255` = sin lectura), 12 V (+ `AutoCut.BatteryPreWarning`), clima, timestamp; campo ausente → `null`, nunca excepción; JSON desconocido se conserva entero para la vista cruda; envoltorio `{retCode,resCode,resMsg}` con error → `ApiError` tipado. Fixtures **sintéticas** (no hay fixtures Kia ICE/HEV upstream) con VIN ficticio de la lista blanca y coordenadas 0,0; `FixturePrivacyTest` que recorre `fixtures/` y falla según §C.4 (detección **por forma**, no por dígito de control, con lista blanca de VIN ficticios). `ApiError` lleva `resCode`/`retCode`/HTTP y un mensaje propio: **nunca** el cuerpo de la respuesta en `message` ni en `toString()` (los stack traces van a logcat y a los informes de test que CI publica). `THIRD_PARTY_NOTICES.md` con la MIT de `hyundai_kia_connect_api` (el mapeo de rutas CCS2 se porta de `ApiImplType1._update_vehicle_properties_ccs2`). Sin red. |
| T3 | Guardar credenciales y tokens cifrados con Android Keystore | Interfaz `SecureStore` (get/put/clear) con implementación AES-256-GCM, clave no exportable en `AndroidKeyStore`, ciphertext en DataStore; contraseña opcional («recordar») con borrado desde Ajustes; «Cerrar sesión» borra todo; `android:allowBackup="false"` y reglas `dataExtractionRules` que excluyen el almacén; `Redactor` aplicado a todo log (VIN → `***` + últimos 4, coordenadas → `<redactado>`, tokens/contraseña/deviceId/ids/email → `<redactado>`, ya en `Redactor` desde T1); sin `Log.*` en release (regla lint o comprobación). Clave con `setUnlockedDeviceRequired(true)` en API 28+ (en 26-27 se omite sin fallar); IV aleatorio por cifrado (el que genera `Cipher` en `ENCRYPT_MODE`, guardado junto al ciphertext, nunca reutilizado); `deviceId` = `UUID.randomUUID()`, nunca derivado de identificadores del hardware; **los datos del coche no se cachean en disco en v1** (solo memoria del proceso). Tests JVM del cifrado con proveedor falso + test del `Redactor`. |
| T3b | Generar en CI una build no depurable firmada para el uso con la cuenta real | Requisito de T4 (S2 de 🛡plan), salvo que P9 acepte el riesgo. Build type `release` con `isDebuggable = false`, `isMinifyEnabled` según se decida en la propia tarea, firmado con un keystore propio guardado como secreto de Actions (keystore en base64 + contraseñas; **es un secreto legítimo de Tomás, no un valor de Kia**); el job que firma corre **solo** en `push` a `main` y `workflow_dispatch` (nunca en `pull_request`, así un PR no ve el secreto); artefacto `kia-connect-release-apk`; ningún `echo` del secreto ni del keystore. Comprobación: `aapt dump badging`/`apksigner verify --print-certs` en CI muestra el certificado propio y el manifiesto sin `debuggable`. |
| T4 | Iniciar sesión en Kia Connect Europa (CCI → CCS) y renovar el token | Bloqueada por **P1**. Login usuario/contraseña con RSA (JWK de `/auth/api/v1/accounts/certs`), canje code→CCI con X-Fingerprint, canje CCI→CCS, registro de device id, `Stamp`, renovación con margen de 360 s, reintento con contraseña guardada si falla el refresh; errores mapeados a mensajes (`9035/9036/9037` → «la firma de la app ha cambiado, actualiza el perfil», consentimiento pendiente, WAF «abusing», credenciales); tests con MockWebServer sobre respuestas grabadas y anonimizadas; contraseña truncada a 20 caracteres solo como reintento explícito (lib #1979). **ADR-0002**: región 1 vs 9 y tratamiento de secretos, **sin copiar** los identificadores completos de Kia (se citan truncados y por fichero:línea upstream). Red: `INTERNET`; `network_security_config` con `cleartextTrafficPermitted="false"` y solo anclas `system` (sin certificados de usuario); ningún `TrustManager` ni `HostnameVerifier` permisivo (el revisor lo busca por grep). Sin interceptor de log HTTP (§C.3). Reglas gitleaks propias **solo por forma** (§P1). Comprobación manual con la cuenta de Tomás **con el APK no depurable de T3b** (login OK, lista de vehículos). Atribución MIT ampliada. |
| T5 | Leer estado, ubicación, viajes y estadísticas con presupuesto diario de peticiones | Cliente de lectura (`vehicles`, `ccs2/carstatus/latest`, `location/park`, `tripinfo` mes/día, `drvhistory`), `RequestBudget` persistido (ver §Seguridad), lectura forzada solo vía `forceRefresh()` con las guardas de §Seguridad, sin trabajos en segundo plano. Reglas de conteo de §C.6 (contar antes de enviar, sin reintentos ocultos de OkHttp, un solo ciclo 401→refresh→relogin por operación, *single-flight*, persistencia atómica). Tests JVM del presupuesto (día nuevo, tope, bloqueo por `4292`/`429-004`/`BK02`/`BK03`, doble toque = una petición, fallo de red cuenta) y de las guardas. |
| T6 | Crear las pantallas de login y de selección de vehículo | Compose + ViewModel; estados cargando/error/vacío; aviso de consentimiento pendiente con enlace a la web de Kia; vehículo elegido persistido. Tests de ViewModel en JVM. |
| T7 | Mostrar el estado, la ubicación, los viajes y el JSON en crudo | Pantallas por bloque (combustible/autonomía/odómetro, cierres y aperturas, luces y neumáticos, 12 V, clima, avisos), ubicación con coordenadas + «Abrir en mapas» (intent `geo:`; **sin** geocodificación de terceros), viajes del mes/día, estadísticas si llegan, vista JSON en crudo (con VIN/coords/ids redactados por defecto y conmutador para verlos; `FLAG_SECURE` en la vista cruda y en el login; copiar al portapapeles marca el contenido con `ClipDescription.EXTRA_IS_SENSITIVE` en API 33+), hora del dato y «fuente: caché del servidor» visibles; botón «Forzar lectura» con diálogo de aviso. Tests de los formateadores (unidades, `255` → «sin lectura»). |
| T8 | Documentar uso, límites y avisos legales; preparar la release v0.1.0 | README de usuario (cómo instalar el APK, qué hace, qué **no** hace, aviso de no afiliación con Kia), pantalla «Licencias» con `THIRD_PARTY_NOTICES`, etiqueta `v0.1.0` → Release con el APK no depurable de T3b (la firma ya existe desde T3b). Si P1 acaba en C (valores de Kia dentro del APK), el APK **no** se publica como Release pública. Cierra #1. |

Mantenimiento («próxima revisión») queda **fuera**: no hay endpoint EU conocido (informe §2, verificado por grep del
explorador; no hay parser que lo rellene). Si aparece, issue nueva.

---

## B. T1 en detalle — Crear el esqueleto Gradle con CI que compile el APK debug y pase los tests JVM

Rama: `feat/<n>-esqueleto-gradle-ci` (con `<n>` = número real de la issue T1 cuando el orquestador la cree).
Tramo: estándar (planner → security plan → OK Tomás → implementer → documenter → reviewer ∥ security → final).

### Decisión

Proyecto Gradle de **un solo módulo `:app`**, Kotlin DSL + catálogo de versiones (`gradle/libs.versions.toml`), AGP
9.5.3 con Kotlin integrado, Gradle wrapper 9.9.4 commiteado y validado, Compose BOM 2026.12.00, una pantalla
«placeholder» y una utilidad pura (`Redactor`) con su test para que el pipeline de tests JVM tenga algo real que ejecutar
y para fijar desde el día 1 la regla «nada de VIN/ubicación/tokens en logs». Workflow `android.yml` que en PR y push a
`main` ejecuta `testDebugUnitTest lintDebug assembleDebug` y sube el APK debug como artefacto.

Alternativas descartadas:

- **Multi-módulo (`:core`, `:data`, `:app`) desde ya**: más ficheros y configuración sin código que lo justifique;
  se puede extraer un módulo JVM puro cuando T2/T4 lo pidan (ADR-0001 lo deja abierto).
- **Sin wrapper, Gradle instalado en CI** (`setup-gradle` con `gradle-version`): rompe la apertura en Android Studio y
  el estándar de Android. Se commitea el wrapper con checksum verificado.
- **Generar el wrapper con `gradle wrapper` en local**: imposible (no hay Gradle y Java local es 8; Gradle 9 necesita
  17). Se descarga de la etiqueta oficial `v9.9.4` de `gradle/gradle` y se verifica el SHA-256 contra
  `services.gradle.org`.
- **Plantilla de Android Studio**: no hay Android Studio local; además trae versiones que habría que revisar igual.
- **Publicar Release en etiquetas `v*`** (como `calculadora-puntos`): no hace falta en T1 → `permissions: contents: read`.
  Entra en T8.

**ADR: sí** — `docs/adr/0001-stack-y-build.md`. Contexto: app personal, repo público, sin SDK local. Opciones:
(a) Kotlin + Compose nativo, build solo en Actions; (b) multiplataforma/Capacitor como `calculadora-puntos`;
(c) Flutter. Decidido por Tomás (a). Consecuencias: toda verificación Android depende de CI (cada cambio exige una
ejecución de Actions y su enlace como evidencia); versiones fijadas en el catálogo y actualizadas a mano; un módulo
hasta que haga falta separar lógica pura. Lo redacta el `documenter`.

### Contrato

No hay API pública todavía. Lo que el implementer **no** decide:

- `rootProject.name = "kia-connect-android"`; módulo único `:app`.
- `namespace` y `applicationId` = `io.github.techtsantana.kiaconnect` (asunción, P4).
- **`compileSdk` 37.1** (rev. 3), escrito literalmente con el DSL de AGP 9.5 (`CompileSdkSpec` / `CompileSdkReleaseSpec`,
  ambos «Added in 8.13.0»):
  ```kotlin
  compileSdk {
      version = release(37) { minorApiLevel = 1 }
  }
  ```
  sustituye a `compileSdk = 37`; sin `sdkExtension`. **No** `minorApiLevel = 2` (37.2 no lo pide nadie; subir más es
  otra decisión). `targetSdk = 36`, `minSdk = 26` sin cambios; `jvmToolchain`/`compileOptions` Java 17.
- `versionCode = 1`, `versionName = "0.1.0-dev"` en `build.gradle.kts`; CI sobrescribe con
  `-PversionCode=${{ github.run_number }}` solo si es trivial; si no, se queda fijo (las versiones reales son de T8).
- Nombre visible `app_name` = `"Lector KC"` (asunción, P5: evitar la marca «Kia» como nombre de la app).
- Permisos en el manifiesto: **ninguno** en T1 (`INTERNET` llega en T4). `android:allowBackup="false"`.
- Paquete Kotlin `io.github.techtsantana.kiaconnect`:
  - `MainActivity : ComponentActivity` → `setContent { KiaConnectTheme { PlaceholderScreen() } }`.
  - `ui/theme/Theme.kt`: `@Composable fun KiaConnectTheme(content: @Composable () -> Unit)` con Material 3
    (`dynamicColor` en API 31+, esquema claro/oscuro por defecto si no).
  - `ui/PlaceholderScreen.kt`: `@Composable fun PlaceholderScreen()` con el texto de `R.string.placeholder`
    («Aún sin conectar. Esta versión no lee datos del coche.»).
  - `core/Redactor.kt`:
    ```kotlin
    object Redactor {
        /** "TESTVIN0000001234" -> "***1234"; longitud < 4 o en blanco -> "***". */
        fun vin(vin: String?): String
        /** Siempre "<redactado>" (lat/lon no se muestran nunca en logs). */
        fun coordinates(lat: Double?, lon: Double?): String
        /** Cualquier secreto (token, contraseña, deviceId, code OAuth) -> "<redactado>"; null -> "<vacío>". */
        fun secret(value: String?): String
        /** Identificadores (vehicleId, uid, msgId...) -> "id:" + últimos 4; longitud < 8 o en blanco -> "id:***". */
        fun id(value: String?): String
        /** "ana@example.com" -> "a***@***"; sin "@" o en blanco -> "<redactado>". */
        fun email(value: String?): String
    }
    ```
    Sin dependencias de Android (testeable en JVM puro).
- Workflow `.github/workflows/android.yml`, nombre `APK Android`, job `build`, artefacto `kia-connect-debug-apk`
  con `app/build/outputs/apk/debug/app-debug.apk`, retención 14 días. La subida del APK lleva
  `if: github.event_name != 'pull_request' || github.event.pull_request.head.repo.full_name == github.repository`
  (los PR de forks compilan y testean, pero **no** publican APK; S2b). La condición va en `if:`, nunca interpolada en
  `run:` (M2).
- Job `secrets-scan` (paralelo a `build`): gitleaks **v8.30.1** descargado como binario
  (`https://github.com/gitleaks/gitleaks/releases/download/v8.30.1/gitleaks_8.30.1_linux_x64.tar.gz`), verificado con
  `sha256sum -c` contra `551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb` (leído de
  `gitleaks_8.30.1_checksums.txt` de esa release) y ejecutado como `gitleaks git --redact --no-banner .` sobre el
  historial completo (`checkout` con `fetch-depth: 0`). Reglas por defecto en T1; reglas propias por forma en T4 (S4).
  No se usa `gitleaks-action` (evita licencia/token). Falla el job si hay hallazgos (M3).

### Ficheros

Lista cerrada. Fuera de ella el implementer para y avisa.

- Nuevos (implementer):
  - `.gitattributes`
  - `settings.gradle.kts`
  - `build.gradle.kts`
  - `gradle.properties`
  - `gradle/libs.versions.toml`
  - `gradle/wrapper/gradle-wrapper.properties`
  - `gradle/wrapper/gradle-wrapper.jar`
  - `gradlew`
  - `gradlew.bat`
  - `app/build.gradle.kts`
  - `app/proguard-rules.pro` (vacío con comentario; minify desactivado en debug)
  - `app/src/main/AndroidManifest.xml`
  - `app/src/main/java/io/github/techtsantana/kiaconnect/MainActivity.kt`
  - `app/src/main/java/io/github/techtsantana/kiaconnect/ui/theme/Theme.kt`
  - `app/src/main/java/io/github/techtsantana/kiaconnect/ui/PlaceholderScreen.kt`
  - `app/src/main/java/io/github/techtsantana/kiaconnect/core/Redactor.kt`
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/res/values/themes.xml` (tema base `android:Theme.Material.Light.NoActionBar` para la Activity)
  - `app/src/main/res/xml/data_extraction_rules.xml` y `app/src/main/res/xml/backup_rules.xml` (excluir todo)
  - `app/src/main/res/mipmap-anydpi/ic_launcher.xml` + `app/src/main/res/drawable/ic_launcher_foreground.xml`
    + `app/src/main/res/values/ic_launcher_background.xml` (icono adaptativo vectorial simple; sin PNG)
  - `.github/workflows/android.yml`
- Tests (implementer):
  - `app/src/test/java/io/github/techtsantana/kiaconnect/core/RedactorTest.kt`
- Documentación (documenter, mismo PR):
  - `AGENTS.md` (nuevo: estructura, capas, comandos de verificación, reglas de datos sensibles, cómo se revierte)
  - `README.md` (modificado: estado del proyecto, cómo descargar el APK del artefacto, aviso de no afiliación)
  - `docs/adr/0001-stack-y-build.md` (nuevo)

### Pasos

1. `.gitattributes` — `* text=auto`, `gradlew text eol=lf`, `*.sh text eol=lf`, `*.bat text eol=crlf`,
   `*.jar binary`. Se commitea **antes** que `gradlew`. · patrón: sin precedente en el repo (ni en
   `calculadora-puntos`) · validación: en CI el paso `./gradlew` no falla por `\r`; además `git ls-files --eol gradlew`
   muestra `i/lf`.
2. Wrapper — descargar `gradle-wrapper.jar`, `gradlew` y `gradlew.bat` de
   `https://raw.githubusercontent.com/gradle/gradle/v9.9.4/...` (`gradle/wrapper/gradle-wrapper.jar`, `gradlew`,
   `gradlew.bat`), comprobar `Get-FileHash -Algorithm SHA256` del jar = `621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8`
   y escribir `gradle-wrapper.properties` con
   `distributionUrl=https\://services.gradle.org/distributions/gradle-9.9.4-bin.zip` y
   `distributionSha256Sum=b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b`
   (checksum leído de `services.gradle.org/versions/current`). Marcar ejecutable en el índice:
   `git update-index --chmod=+x gradlew` (Windows no conserva el bit). Las descargas van primero a un directorio vacío
   del scratchpad y solo se copian al repo tras verificar el hash. · patrón: sin precedente; `calculadora-puntos` genera
   el proyecto Android en CI y hace `chmod +x gradlew` (`android.yml:56-60`) · validación: paso
   `gradle/actions/wrapper-validation` en CI en verde.
3. `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml` — `pluginManagement`
   con `google()`, `mavenCentral()`, `gradlePluginPortal()`; `dependencyResolutionManagement` con
   `RepositoriesMode.FAIL_ON_PROJECT_REPOS`; `gradlePluginPortal()` solo en `pluginManagement` y `google()` con
   filtro de contenido (`includeGroupByRegex("com\\.android.*|com\\.google.*|androidx.*")`) (M9, filtrado barato;
   `verification-metadata.xml` queda fuera, ver «Fuera de alcance»); plugins por alias del catálogo: `com.android.application` 9.5.3 y
   `org.jetbrains.kotlin.plugin.compose` 2.4.21 (**no** `org.jetbrains.kotlin.android`: Kotlin integrado de AGP 9);
   librerías: `androidx.core:core-ktx:1.20.0`, `androidx.activity:activity-compose:1.13.0`,
   `androidx.lifecycle:lifecycle-runtime-ktx:2.11.1`, `androidx.compose:compose-bom:2026.12.00` (platform) con
   `ui`, `ui-tooling-preview`, `material3` (sin versión), `ui-tooling` solo `debugImplementation`, `junit:junit:4.13.2`
   en `testImplementation`. `gradle.properties`: `org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8`,
   `android.useAndroidX=true`, `org.gradle.configuration-cache=true`, `kotlin.code.style=official`. **Ninguna
   dependencia más** (ni red, ni serialización, ni DI: llegan con su tarea). · patrón: sin precedente en el repo; guía
   oficial `developer.android.com/build/migrate-to-built-in-kotlin` · validación: `./gradlew help` en CI.
4. `app/build.gradle.kts` + manifiesto + recursos — según el Contrato. `buildFeatures { compose = true }`,
   `buildConfig = false`, `lint { abortOnError = true; warningsAsErrors = false; checkReleaseBuilds = false }`,
   release con `isMinifyEnabled = false` (firma y minify: T3b, o T8 si P9 = aceptar el riesgo).
   **Rev. 3**: en `app/build.gradle.kts` se sustituye `compileSdk = 37` (hoy l. 9) por el bloque
   `compileSdk { version = release(37) { minorApiLevel = 1 } }` del Contrato, y el comentario de la l. 8 pasa a decir
   que 37.1 lo exigen Compose 1.13.1 (`ui`, `foundation`, `animation`, `ui-tooling`: `minCompileSdk=37`,
   `minCompileMinorSdk=1`) y 37 `core-ktx` 1.20.0. **No se toca** `libs.versions.toml` (BOM 2026.12.00 se mantiene),
   ni `targetSdk`/`minSdk`, ni **el workflow**: la plataforma `android-37.1` ya está en `ubuntu-latest` y no se añade
   ningún paso `sdkmanager`. Si aun así el run falla por plataforma ausente o por otra causa de SDK, el implementer
   **para y lo reporta** (con el log): no añade `sdkmanager`, ni `android.suppressUnsupportedCompileSdk`, ni cambia
   versiones por su cuenta. Si AGP 9.5.3 emite solo un *warning* sobre la versión de compileSdk (sus notas dicen
   «maximum API level … 37», sin hablar de menores; no verificado para 37.1), se anota en el informe y no se suprime.
   · patrón: ejemplo de `CompileSdkSpec` en
   `developer.android.com/reference/tools/gradle-api/9.5/com/android/build/api/dsl/CompileSdkSpec` (sin precedente en
   el repo) · validación: `checkDebugAarMetadata`, `assembleDebug` y `lintDebug` en CI (CA1, CA1b).
5. `MainActivity.kt`, `ui/theme/Theme.kt`, `ui/PlaceholderScreen.kt` — según el Contrato; `enableEdgeToEdge()`;
   `@Preview` en el placeholder. · patrón: sin precedente · validación: `assembleDebug`; comprobación manual de que el
   APK instala y abre (P6).
6. `core/Redactor.kt` + `RedactorTest.kt` — implementar según el Contrato; casos: VIN de 17 → `***` + 4 últimos;
   VIN `null`/vacío/3 caracteres → `***`; coordenadas cualesquiera (incl. `null`) → `<redactado>`; `secret("abc")` →
   `<redactado>`, `secret(null)` → `<vacío>`; el resultado de `vin()` **no contiene** los 13 primeros caracteres.
   Escribir el test primero y verlo fallar en CI no es necesario (no es bug), pero sí que el informe muestre los 4+
   casos ejecutados en el resumen de `testDebugUnitTest`. · patrón: sin precedente · validación: `testDebugUnitTest`.
7. `.github/workflows/android.yml` — `on: push (main), pull_request, workflow_dispatch`;
   `permissions: contents: read`; `concurrency: { group: android-${{ github.ref }}, cancel-in-progress: true }`;
   job `build` en `ubuntu-latest`, `timeout-minutes: 30`; pasos: `actions/checkout` con `persist-credentials: false`
   (M1),
   `gradle/actions/wrapper-validation`, `actions/setup-java` (`distribution: temurin`, `java-version: 17`),
   `gradle/actions/setup-gradle` (caché; `cache-read-only` salvo en `main`), `chmod +x gradlew`,
   `./gradlew testDebugUnitTest lintDebug assembleDebug --stacktrace`, `actions/upload-artifact` del APK y, con
   `if: always()`, de `app/build/reports/` (informes de test y lint, retención 7 días; los informes son públicos: por
   eso §C.5 prohíbe cuerpos de respuesta en excepciones). `setup-gradle` sin `build-scan-publish` ni Develocity
   (valores por defecto: apagados, M2). Ningún `${{ github.event.* }}` dentro de `run:`; `github.run_number` sí se
   permite (entero). Job `secrets-scan` según el Contrato. **Acciones fijadas por SHA de
   commit** con comentario de versión (`uses: actions/checkout@<sha> # v7.0.1`); el SHA se obtiene con
   `gh api repos/actions/checkout/git/ref/tags/v7.0.1 --jq .object.sha` (si es tag anotado, resolver
   `.../git/tags/<sha>`). Versiones: checkout v7.0.1, setup-java v6.3.0, gradle/actions v6.5.0 (subacciones
   `wrapper-validation` y `setup-gradle`), upload-artifact v7.0.2. Ningún secreto en el workflow. **Rev. 3: sin
   `sdkmanager`** (la plataforma 37.1 viene en la imagen); el workflow no cambia por la subida de compileSdk.
   · patrón: `~\calculadora-puntos\.github\workflows\android.yml:1-60` (estilo: comentarios en español
   arriba, `setup-java` temurin 17, `assembleDebug --no-daemon`, `upload-artifact`) y `ci.yml:1-20` (triggers
   `pull_request` + `concurrency`) · validación: el run del PR en verde, artefacto descargable.
8. Push de la rama y PR (orquestador): el run de Actions es **la** verificación. El implementer empuja su rama y espera
   el run (`gh run watch`), porque sin él no hay evidencia; si falla, corrige en su rama.
9. Documenter — `AGENTS.md` del repo con: estructura y capas, verificación (texto de la fila de abajo, **sin rutas
   locales ni datos del entorno de Tomás**), las reglas de §C (ya corregidas tras 🛡plan) y dos reglas de
   distribución: «solo se instalan APK de runs sobre `main` o ramas propias, nunca de PR de forks» y «con la cuenta
   real solo se usa el APK no depurable (desde T3b)». `README.md`, `docs/adr/0001-stack-y-build.md` (sin rutas
   locales, M11). Las filas de §2/§6 van a `~/AGENTS.md` (las pone el orquestador), **no** al repo.

### Impacto

- **Capas**: se crea la estructura; regla para `AGENTS.md`: `core/` = Kotlin puro sin `android.*` (testeable en JVM),
  `ui/` = Compose; `data/` (red, almacenamiento) llega en T3/T4.
- **Agentes del repo**: ninguno (`.claude/agents/` no existe) → **pendiente**; aplica la cadena global. El
  `security-auditor` debe mirar especialmente el workflow (permisos, acciones fijadas por SHA, sin secretos) y el
  wrapper (checksum).
- **Otros sistemas**: GitHub Actions (minutos gratuitos en repo público), Maven Google/Central, services.gradle.org.
  Ningún sistema de Kia: T1 no hace peticiones de red.
- **Datos y producción**: ninguno. No hay despliegue ni distribución (el APK es un artefacto de CI, no una Release).
  Nota: en un repo público los artefactos de Actions los puede descargar cualquier usuario con sesión en GitHub
  (según la documentación de GitHub; **no verificado** aquí con una cuenta ajena). Relevante para P1 y S2.
- **§6 de `~/AGENTS.md`**: tras el merge, el orquestador añade a §2 y §6 la fila del repo (abajo).

### Marcha atrás

- **Cómo se revierte**: el repo no documenta procedimiento (hueco declarado; lo cubrirá `AGENTS.md` de T1). Como no se
  despliega nada, revertir es un PR con `git revert <merge-commit>` sobre `main` (nunca push directo, §5).
- **Señal**: el workflow `APK Android` en rojo en `main`, o un APK que no instala/no abre. La vigila Tomás al mergear
  (y el `pr-watcher` si se usa).
- **Datos/migraciones**: ninguna. Nada irreversible.

### Verificación

Local no hay JDK 17 ni Android SDK: **nada de Gradle se ejecuta en local**, y así debe constar en los informes como
«no verificado en local, falta JDK 17 + Android SDK; verificado en Actions run <URL>».

- CI (obligatorio, con enlace al run): `./gradlew testDebugUnitTest lintDebug assembleDebug` + `wrapper-validation`.
- CI: job `secrets-scan` (gitleaks sobre el historial) en verde.
- CI (rev. 3): el run nuevo tras el cambio de compileSdk es el primero que ejercita compilación Kotlin, tests JVM, lint
  y `assembleDebug` (el 49869285218 cortó en `checkDebugAarMetadata`): cualquier fallo posterior es nuevo y se reporta.
- Local (sí se puede): `git ls-files --eol gradlew gradlew.bat` (LF / CRLF), `git ls-files -s gradlew` (modo `100755`),
  `Get-FileHash` del jar, `gitleaks git --redact --no-banner <worktree>` en verde, y
  `Select-String -Path <worktree>\* -Pattern 'C:\\Users' -Recurse` sin resultados en docs (M11).
- Manual (P6): instalar el APK del artefacto en el móvil de Tomás y ver la pantalla placeholder.

**Fila propuesta para §6 de `~/AGENTS.md`** (y §2):

| Repo | Comandos |
|---|---|
| `kia-connect-android` | Solo en Actions: workflow `APK Android` (`.github/workflows/android.yml`) = `./gradlew testDebugUnitTest lintDebug assembleDebug`; evidencia = URL del run (`gh run list -R techtsantana/kia-connect-android --workflow android.yml`, `gh pr checks <pr>`). APK debug en el artefacto `kia-connect-debug-apk`. En local no hay JDK 17 ni Android SDK: solo `gitleaks detect` y comprobaciones de git |

Fila §2: `~\kia-connect-android` · `techtsantana/kia-connect-android` (público) · App Android Kotlin +
Compose de solo lectura para Kia Connect Europa; APK compilado en Actions · `README.md`, `AGENTS.md`; código en
`app/src/main/java/io/github/techtsantana/kiaconnect/`.

### Criterios de aceptación (T1)

- CA1 — Dado un PR a `main`, el workflow `APK Android` se ejecuta y termina en verde ejecutando `testDebugUnitTest`,
  `lintDebug` y `assembleDebug` · comprobación: URL del run en el PR (`gh pr checks`), log con las tres tareas.
- CA1b (rev. 3) — Dado `app/build.gradle.kts` con `compileSdk { version = release(37) { minorApiLevel = 1 } }` y el BOM
  2026.12.00, la tarea `:app:checkDebugAarMetadata` pasa sin errores de `minCompileSdk` y el run llega a ejecutar
  `testDebugUnitTest`, `lintDebug` y `assembleDebug` · comprobación: log del run (tarea `checkDebugAarMetadata` sin
  «requires libraries and applications that depend on it to compile against version 37.1»), y diff del PR con
  `targetSdk = 36`, `minSdk = 26`, `composeBom = "2026.12.00"` sin cambios y `android.yml` sin paso `sdkmanager`.
- CA2 — Dado el run verde, existe el artefacto `kia-connect-debug-apk` con un `app-debug.apk` · comprobación:
  `gh run view <id> --json artifacts` / `gh run download`.
- CA3 — Dado el wrapper commiteado, `wrapper-validation` pasa y el jar tiene SHA-256 `621008af…cdaf8` · comprobación:
  paso de CI + `Get-FileHash`.
- CA4 — Dado `Redactor.vin("TESTVIN0000001234")` → `"***1234"` (VIN de prueba obviamente ficticio, nunca uno con forma real); `vin(null)`/`vin("")`/`vin("abc")` → `"***"`;
  `coordinates(40.4, -3.7)` → `"<redactado>"`; `secret("t")` → `"<redactado>"`; `secret(null)` → `"<vacío>"`;
  `id("00000000-0000-0000-0000-00000000abcd")` → `"id:abcd"`; `id("abc")` → `"id:***"`;
  `email("ana@example.com")` → `"a***@***"`; `email("x")` → `"<redactado>"` ·
  test: `app/src/test/java/io/github/techtsantana/kiaconnect/core/RedactorTest.kt` (un caso por línea).
- CA5 — Dado el checkout en Windows con `core.autocrlf=true`, `gradlew` está en el índice con LF y modo `100755` ·
  comprobación: `git ls-files --eol gradlew` (`i/lf`) y `git ls-files -s gradlew` (`100755`).
- CA6 — Dado el workflow, tiene `permissions: contents: read`, todas las acciones fijadas por SHA, `checkout` con
  `persist-credentials: false`, ningún `secrets.*`, ningún `${{ github.event.* }}` en `run:`, y la subida del APK
  condicionada a no ser PR de fork · comprobación: revisión del `reviewer`/`security-auditor` sobre el YAML.
- CA6b — Dado un push a la rama, el job `secrets-scan` descarga gitleaks 8.30.1, verifica su SHA-256 y termina en
  verde sobre todo el historial · comprobación: log del job en el run.
- CA7 — Dado el APK instalado en un móvil Android ≥ 8, abre y muestra el texto placeholder sin pedir permisos ·
  manual: Tomás instala el APK del artefacto — no hay emulador en CI en T1 (añadirlo cuesta minutos y no aporta aún).
- CA8 — Dado el PR, existen `AGENTS.md` (con la sección de verificación, la de datos sensibles de §C y las dos reglas
  de distribución del paso 9) y `docs/adr/0001-stack-y-build.md`, ninguno con rutas locales ni identificadores de Kia
  · comprobación: revisión del `reviewer` + búsqueda de `C:\Users` en el diff.

### Fuera de alcance (T1)

Red, autenticación, almacenamiento, modelos (T2-T5); firma de release (T3b) y Releases (T8); tests instrumentados/emulador
(issue nueva si se quiere: «Añadir tests instrumentados en emulador en CI»); Dependabot/Renovate para versiones
(issue nueva: «Configurar Dependabot para Gradle y Actions»); verificación de dependencias de Gradle
(`gradle/verification-metadata.xml`, M9; issue nueva: «Activar la verificación de dependencias de Gradle»). El escaneo
de secretos **entra** en T1 (M3). Activar *secret scanning* y *push protection* de GitHub es configuración del repo:
P10, la decide Tomás.

---

## C. Seguridad de datos (reglas para T2-T7; el documenter las copia a `AGENTS.md` en T1)

1. **Almacenamiento**: contraseña (si el usuario marca «recordar»), refresh/access tokens CCI y CCS, device id y, según
   P1, el perfil de firma, cifrados con **AES-256-GCM con clave en `AndroidKeyStore`** (no exportable,
   `setUserAuthenticationRequired(false)` en v1 — asunción; `setUnlockedDeviceRequired(true)` en API 28+; IV aleatorio
   por cifrado, nunca reutilizado) y guardados como ciphertext en DataStore. `deviceId` = `UUID.randomUUID()`.
   **Los datos del coche** (estado, ubicación, viajes) **no se guardan en disco en v1**: viven en memoria y se pierden
   al cerrar la app; si una tarea futura quiere caché, va cifrada como lo anterior, se borra en «Cerrar sesión» y queda
   fuera del backup. La «clave no exportable» **no protege frente a código que corra dentro del proceso** (p. ej. un
   depurador en un APK `debuggable`): de ahí T3b/P9. **No** se usa
   `EncryptedSharedPreferences` (deprecada en `security-crypto` 1.1.0, ver Contraste). Backup desactivado
   (`allowBackup=false` + reglas de extracción que excluyen todo).
2. **Guardar la contraseña es necesario** para el reintento cuando falla el refresh (`KiaUvoApiEU.py:385-392` según el
   informe); por defecto **no** se guarda, y la app pide la contraseña cuando haga falta (asunción, P7).
3. **Logs**: nunca VIN completo, coordenadas, tokens, contraseña, device id, `vehicleId`, `uid` del JWT, email, el
   `code` OAuth ni cuerpos de respuesta enteros. Todo pasa por `Redactor`. **En v1 no hay interceptor de log HTTP**
   (ni `HttpLoggingInterceptor` ni equivalente), tampoco en debug: hasta T3b el APK debug es el que se usa de verdad.
   Si una tarea futura necesita uno, va detrás de un conmutador de desarrollo **apagado por defecto**, a nivel
   `BASIC` como máximo, con un logger propio que imprima la URL pasada por `Redactor` (sin query string y con los ids
   de ruta redactados) y que, si muestra cabeceras, lo haga por **lista blanca** (`Content-Type`, `Content-Length`,
   `Date`), nunca por lista negra: por cabeceras y URL viajan `Authorization`, `Authentication`, `exchangeable-token`,
   `non-ccs-token`, `Set-Cookie` (`t=` trae un exchangeable token), `client-device-id`, `App-Request-Id`,
   `X-Userdevice-Id`, `ccsp-device-id`, `Stamp`, `X-Fingerprint`, `…/token?code=<code>` y `vehicles/{vehicleId}/…`.
   **Nunca** `BODY`.
4. **Fixtures**: sintéticas o capturas reales anonimizadas: VIN ficticio, `vehicleId`/`deviceId` sustituidos por UUID
   inventados (`00000000-0000-0000-0000-0000000000NN`), coordenadas `0.0`, nickname «Coche de prueba», fechas
   desplazadas. `FixturePrivacyTest` (T2) recorre `fixtures/` y falla si encuentra, en cualquier valor:
   - una cadena con **forma** de VIN (`[A-HJ-NPR-Z0-9]{17}`; en Europa el dígito de control no es obligatorio, así que
     **no** se usa el checksum) que no esté en la **lista blanca** de VIN ficticios del propio test (p. ej.
     `TESTVIN0000001234`, que además lleva `I` y no es un VIN válido); los WMI de Kia (`KNA`, `KNE`, `U5Y`, `U6Y`) se
     comprueban también dentro de cadenas más largas;
   - una matrícula española (`\d{4}[BCDFGHJKLMNPRSTVWXYZ]{3}`, con o sin espacio/guion);
   - un email, un JWT (`eyJ`) o un UUID que no sea de la forma ficticia anterior;
   - un número ≠ 0 en cualquier clave `lat`, `lon`, `latitude`, `longitude`, `Latitude`, `Longitude`.
   **Capturas reales** (P3): la captura sin anonimizar vive **solo en el scratchpad**, fuera de cualquier worktree; se
   anonimiza allí, se pasa el test en local y solo entonces se copia; el original se borra tras anonimizar. Si se cuela
   en un commit, borrarlo después no basta: en un repo público el historial ya la ha publicado (habría que tratarlo
   como incidente: reescribir historial y avisar a Tomás).
5. **Vista «JSON en crudo»**: VIN/coords/ids redactados por defecto; mostrar en claro exige un toque explícito; copiar
   al portapapeles avisa y marca el clip con `ClipDescription.EXTRA_IS_SENSITIVE` (API 33+); `FLAG_SECURE` en la
   vista cruda y en el login. **Errores**: `ApiError` y cualquier excepción propia no incluyen el cuerpo de respuesta
   ni cabeceras en `message`/`toString()`. Nada se comparte con terceros (sin analítica, sin crash reporting, sin
   geocodificación: la ubicación se abre con intent `geo:` en la app de mapas del usuario).
6. **Presupuesto de peticiones** (`RequestBudget`, T5): contador persistido por día natural en `Europe/Madrid`; tope
   local **100/día** (la mitad del 200 comunitario no verificado; configurable en Ajustes hasta 150); cada llamada HTTP
   a Kia (incluido login/refresh) cuenta; al llegar al tope o al recibir `4292`, `429-004`, `BK02` o `BK03`
   (`EU_ERROR_CODE_TABLE.md:78-82,106-135` según el informe) la app **deja de llamar hasta el día siguiente** y lo
   dice. Login: como mucho 3 intentos fallidos seguidos y luego espera de 15 min (evitar `9035` por actividad inusual).
   Sin sondeo en segundo plano en v1 (ni WorkManager ni servicio): solo lecturas que pide el usuario. Reglas de conteo:
   la petición se cuenta **antes** de enviarla (un fallo de red también cuenta); `retryOnConnectionFailure(false)` en
   OkHttp (sin reintentos ocultos); como mucho **un** ciclo 401 → refresh → relogin por operación de usuario;
   *single-flight* por operación (un doble toque no duplica llamadas); el contador se persiste de forma atómica
   (`DataStore.updateData`).
7. **Lectura forzada** (despierta la telemática y gasta 12 V): solo con botón y diálogo que lo explica; máximo **2 al
   día** y **1 cada 30 min**; bloqueada si la última lectura cacheada trae `Electronics.AutoCut.BatteryPreWarning`
   activo o 12 V < 70 % (umbral asumido, P8); tras disparar, espera de 25 s y relectura de `/latest` como la lib
   (`KiaUvoApiEU.py:572-598`). Cuenta en el presupuesto.

---

## Preguntas abiertas

**P1 (obligatoria, bloquea T4; la decide Tomás, no el planner) — ¿Cómo se tratan los valores extraídos del APK
oficial de Kia en un repo público?** Afecta a: las 3 piezas HMAC del X-Fingerprint (`cci_fingerprint.py:24-31`), la
clave XOR `CFB` del Stamp (`KiaUvoApiEU.py:109-111`), y en menor medida los identificadores de app (OneApp
`client_id`, `ccsp-service-id`, `ccsp-application-id`, `client-version` 1.4.0), que no son secretos criptográficos pero
también salen del APK y cambian con sus versiones.

Marco común a todas las opciones (no es asesoría legal; nadie ha leído aún los Términos de Kia Connect EU vigentes):
usar la API suplantando la app oficial probablemente contraviene esos términos sea cual sea la opción, y Kia puede
bloquear la cuenta; la Directiva 2009/24/CE art. 6 (interoperabilidad) es estrecha y el Data Act (Reglamento (UE)
2023/2854) da derecho a los datos del vehículo pero no ampara por sí mismo la ingeniería inversa. Los valores **ya son
públicos** en `hyundai_kia_connect_api` (MIT), pero la MIT cubre el código de ese repo, **no** concede derechos sobre
constantes de Kia. Lo que cambia entre opciones es **quién redistribuye** esos valores y **cuánto cuesta cada rotación**.

| Opción | Riesgo legal/ToS | Riesgo de seguridad | Mantenimiento ante rotación |
|---|---|---|---|
| **A. Nunca en el repo ni en el APK; el usuario los introduce en la app** (pantalla «Perfil de firma»: pegar un JSON o abrir un fichero con el selector del sistema (SAF) con los valores y la `client-version`; **sin QR**, que añadiría el permiso `CAMERA`; guardado cifrado como en §C.1) | El más bajo: el repo y el APK no redistribuyen nada de Kia; el código solo implementa el algoritmo (que ya es público) | Bajo; el escáner de secretos en CI (gitleaks con regla propia para los formatos) impide colarlos | Rotación = pegar valores nuevos; **sin recompilar**. Hay que conseguirlos (p. ej. de la lib upstream) cada vez: fricción para Tomás, nula para el código |
| **B. Secreto de Actions inyectado en `BuildConfig` al compilar** | Igual que embebidos: **el APK los redistribuye**, y en repo público el artefacto de Actions lo descarga cualquier usuario con sesión en GitHub (y una Release, cualquiera). «Secreto» solo de nombre: se extraen del APK con `apktool` | Falsa sensación de secreto; riesgo de filtrarlos en logs de CI | Rotación = actualizar secreto + recompilar + reinstalar. PRs de forks compilan sin ellos (fallarían los tests que dependan) |
| **C. Repo privado** (valores en un fichero **no versionado** o en secreto de Actions) | Reduce exposición del código, pero el APK sigue llevándolos: no puede ir a Releases públicas; si es para uso propio, el riesgo práctico baja mucho | Bajo con fichero no versionado. La variante «valores en el código» **incumple §5.6 de `~/AGENTS.md` aunque el repo sea privado** (gitleaks lo marcaría y un paso futuro a público los filtra con el historial): descartada | Como B. Coste: se pierde lo público (decisión ya tomada por Tomás), minutos de Actions limitados (2.000/mes gratis) |
| **D. Descargar los valores en tiempo de ejecución de una URL propia** (gist privado, fichero en otro repo privado) | Redistribución acotada a quien tenga la URL; si la URL es pública, equivale a B | Medio-alto: quien controle la URL controla la firma y puede espiar los logins; obliga a verificar integridad (hash o firma con clave pública embebida en la app). Si la URL es privada, la app necesita un token para leerla: **otro secreto en el APK**. Una URL «secreta pero pública» es oscuridad, no control | Rotación sin recompilar ni tocar el móvil; más piezas (red, caché, verificación) |
| **E. Leerlos en tiempo de ejecución del repo upstream** (`cci_fingerprint.py` en GitHub) | Igual que D público | Alto: dependencia de un tercero y parseo de Python frágil; un cambio upstream rompe o envenena la app | Automático mientras upstream mantenga el formato. **Descartada** |

**Lectura del `security-auditor` (🛡plan)**: orden por riesgo de seguridad **A < C (fichero no versionado) < D (con
integridad) < B < E**; la parte legal/ToS queda **pendiente de una persona**. B: además del APK descargable, cualquier
`echo` o stack trace del build podría volcar el valor en logs públicos de CI.

**Recomendación del planner: A** (coincide con el auditor), con estos complementos: (1) los identificadores de app
(`client_id`, service/app id, `client-version`, `CFB`) viajan **en el mismo perfil** que las piezas HMAC, porque rotan
juntos y así el código no lleva nada de Kia; (2) el perfil se valida al importar (formato, longitudes) y la app traduce
`9035/9036/9037` a «el perfil de firma ha caducado»; (3) el escaneo de secretos en CI ya existe desde T1 (gitleaks), y
T4 añade reglas propias **solo por forma, nunca con valores ni prefijos largos** (longitud y alfabeto de las piezas
HMAC, base64 de la longitud de `CFB`, UUID literales en código bajo el paquete de red/auth o junto a cabeceras
`ccsp-*`/`client_id`); `FixturePrivacyTest` sigue la misma regla. Escribir un valor de Kia en `.gitleaks.toml` o en un
test lo republicaría en el repo público. (4) **Ni las issues T1-T8, ni el ADR-0002, ni el PR, ni `AGENTS.md`** copian
los identificadores completos que trae la investigación (`research-kia-eu-api-claude.md:45-55`): se citan truncados
(`fdc85c00-…`) o por fichero:línea upstream. (5) `kia_src\` del scratchpad (contiene las piezas HMAC y `CFB` en claro)
**no se copia a ningún worktree**; el implementer de T4 lee la lógica de upstream por URL o desde el scratchpad, nunca
copiándola al repo. Si Tomás prefiere comodidad sobre exposición, la segunda mejor es **C con fichero no versionado**,
asumiendo que el APK los contiene y no se publica. **B no se recomienda** en repo público.

**P2 — Región 1 (CCAPI + Stamp XOR) para la lectura.** Asumido por el informe y verificado como diseño de la lib; el
riesgo es que Kia retire la región 1. Se formaliza en ADR-0002 con T4. Lo confirma Tomás.

**P3 — Lectura real en ICE/HEV.** No hay fixtures upstream de Kia ICE/HEV, y `tripinfo`/`drvhistory` en ICE/HEV no
están verificados. T2 parte de fixtures sintéticas; en T4/T5 hará falta **una captura real anonimizada** del coche de
Tomás (con su permiso y el procedimiento de §C.4: el original solo en el scratchpad, anonimizado, test en local y
borrado). Lo resuelve Tomás cuando llegue T4.

**P4 — `applicationId`** = `io.github.techtsantana.kiaconnect` (asumido; cambiarlo después obliga a desinstalar).
Lo confirma Tomás antes de T1.

**P5 — Nombre visible** «Lector KC» (asumido, para no usar la marca «Kia» como nombre de app). Lo confirma Tomás.

**P6 — Versión de Android del móvil de Tomás** (para `minSdk = 26` y la comprobación manual CA7). Asumido ≥ 8.

**P7 — ¿Guardar la contraseña?** Por defecto no (se pide cuando falle el refresh). Vida del refresh token CCI no
verificada; si resulta corta, la app pedirá la contraseña a menudo. Lo decide Tomás en T3.

**P8 — Umbrales de lectura forzada y presupuesto** (100/día, 2 forzadas/día, 12 V < 70 %): asumidos, sin dato oficial.
Ajustables en T5.

**P9 (nueva tras 🛡plan, bloquea T4; la decide Tomás) — ¿Build no depurable antes de usar la cuenta real?** Con
`debuggable=true`, cualquiera con acceso ADB al móvil desbloqueado puede usar `run-as` o adjuntar un depurador y
ejecutar código en el proceso, que sí puede usar la clave del Keystore. Opciones: (a) **T3b** antes de T4: build
`release` no depurable firmada con un keystore propio como secreto de Actions, solo en `main`/`workflow_dispatch`
(recomendada por planner y auditor); (b) aceptar el riesgo por escrito (móvil personal, depuración USB desactivada,
bloqueo de pantalla) y seguir con el APK debug hasta T8. Si (b), T3b desaparece y la firma vuelve a T8.

**P10 (nueva, configuración del repo; la decide Tomás)** — Activar *secret scanning* y *push protection* de GitHub
(gratis en repos públicos). Complementa al gitleaks de CI: bloquea el push antes de que el secreto llegue al historial
público. No lo activa ningún agente.

**Atribución MIT**: en el PR en que se **porte** lógica de `hyundai_kia_connect_api` (primero T2 con el mapeo CCS2,
luego T4 con auth/Stamp/fingerprint) se añade `THIRD_PARTY_NOTICES.md` con el texto completo de su licencia («MIT
License, Copyright (c) 2021, Fuat Akgun») y la mención «partes derivadas de hyundai_kia_connect_api», y en T8 se muestra
en la pantalla «Licencias». Cada fichero portado lleva una cabecera `// Derivado de hyundai_kia_connect_api (MIT),
<fichero.py>` con el fichero de origen. T1 no porta nada: no necesita aviso.

---

## Respuesta a 🛡plan

Informe: `<scratchpad>\security-1-v1-plan.md`
(CHANGES_REQUESTED). Todos los hallazgos se corrigen en esta revisión; ninguno se rechaza.

| Hallazgo | Cómo queda resuelto | Dónde |
|---|---|---|
| **S1** [IMP] Logs HTTP con tokens, ids y `code` en logcat | Fuera todo interceptor de log HTTP en v1, también en debug. Si vuelve: conmutador apagado, `BASIC`, URL redactada sin query, cabeceras por lista blanca, nunca `BODY`. Lista explícita de cabeceras/URL sensibles | §C.3; fila T4 |
| **S2** [IMP] APK debuggable con credenciales reales; artefactos de PR de forks | (a) Nueva **T3b** (build `release` no depurable firmada, solo `main`/`workflow_dispatch`) como requisito de T4; alternativa de aceptar el riesgo como **P9** para Tomás. (b) El APK de PR de fork no se sube (condición `if:` en el workflow) y `AGENTS.md` lleva las reglas «solo APK de `main` o ramas propias» y «cuenta real solo con APK no depurable» | Troceado (T3b, T4, T8); Contrato T1 workflow; paso 9; CA6, CA8; P9; §C.1 |
| **S3** [IMP] Detector de VIN por checksum | Detección por forma `[A-HJ-NPR-Z0-9]{17}` + WMI Kia + lista blanca de VIN ficticios; añade matrícula española, email, JWT, UUID no ficticio y coordenadas ≠ 0 en cualquier clave lat/lon. Contradicción T2/§C.4 eliminada (T2 remite a §C.4) | §C.4; fila T2 |
| **S4** [IMP] Reglas gitleaks/tests no pueden contener valores de Kia | Reglas solo por forma, nunca valores ni prefijos; issues, ADR-0002, PR y `AGENTS.md` sin identificadores completos; `kia_src\` nunca a un worktree | P1 complemento (3)-(5); fila T4 |
| M1 `persist-credentials` | `actions/checkout` con `persist-credentials: false` | Paso 7; CA6 |
| M2 Build Scans / interpolación | Sin `build-scan-publish` ni Develocity; ningún `${{ github.event.* }}` en `run:` (condiciones solo en `if:`) | Paso 7; Contrato workflow; CA6 |
| M3 Escaneo de secretos en CI | Entra en T1: job `secrets-scan` con gitleaks 8.30.1 binario verificado por SHA-256 sobre el historial completo. *Secret scanning*/*push protection* de GitHub → P10 | Contrato workflow; paso 7; CA6b; Verificación; P10 |
| M4 `Redactor` sin ids/email | `Redactor.id()` y `Redactor.email()` en T1, con casos en CA4 | Contrato T1; CA4; fila T3 |
| M5 TLS en T4 | `cleartextTrafficPermitted=false`, solo anclas `system`, sin `TrustManager`/`HostnameVerifier` permisivos | Fila T4 |
| M6 `RequestBudget` | Contar antes de enviar, `retryOnConnectionFailure(false)`, un ciclo 401→refresh→relogin, *single-flight*, persistencia atómica; tests nuevos | §C.6; fila T5 |
| M7 Keystore y caché | `setUnlockedDeviceRequired(true)` API 28+, IV aleatorio, `deviceId` = `UUID.randomUUID()`; datos del coche **no** se cachean en disco en v1 | §C.1; fila T3 |
| M8 Portapapeles, `FLAG_SECURE`, `ApiError` | `EXTRA_IS_SENSITIVE`, `FLAG_SECURE` en vista cruda y login, `ApiError` sin cuerpo en `message`/`toString()` | §C.5; filas T2 y T7 |
| M9 Cadena de suministro | Filtrado de contenido por repositorio en T1; `verification-metadata.xml` a issue nueva | Paso 3; Fuera de alcance |
| M10 Captura real | Original solo en el scratchpad, anonimizado, test local, borrado; si se cuela en un commit = incidente | §C.4; P3 |
| M11 Docs públicas sin rutas locales | `AGENTS.md`/ADR sin rutas ni datos del entorno; filas §2/§6 a `~/AGENTS.md`; comprobación por búsqueda en el diff | Paso 9; CA8; Verificación |
| No verificado: descarga de artefactos solo con sesión | Marcado como «según la documentación de GitHub, no verificado aquí» | Impacto |
| No verificado: `sdkmanager` | Si se usa, sin aceptar licencias automáticamente ni canales no estables | Paso 7 |

Lo que **sigue sin resolver y no resuelve el planner**: P1 (secretos del APK, ahora con la lectura del auditor), P9
(build no depurable o riesgo aceptado), P10 (configuración de GitHub) y la valoración legal/ToS, que es de una persona.

---

## Revisión 3 — compileSdk 37.1 (2026-12-16)

**Qué pasó.** El run https://github.com/techtsantana/kia-connect-android/actions/runs/49869285218 (rama
`feat/2-esqueleto-gradle-ci` @ `b63352a`, imagen `ubuntu-26.04` `20261129.15.1`) falla en `:app:checkDebugAarMetadata`:
seis AAR de Compose 1.13.1 (BOM 2026.12.00) exigen compilar contra 37.1 o superior y el Contrato fijaba
`compileSdk = 37` (= 37.0). La tabla de versiones de la rev. 2 solo leyó el `aar-metadata.properties` de `core`,
`activity-compose` y `lifecycle-runtime`, no el de las librerías del BOM: **error del planner**.

**Decisión (Tomás, 2026-12-16): opción (a)**, subir `compileSdk` a 37.1 y mantener el BOM. Descartada (b), bajar el
BOM a uno con Compose < 1.13 (no investigada; Tomás eligió (a)).

**Contraste con la fuente primaria** (informe del implementer: `impl-feat-2-ci.md` del scratchpad):

| Punto | Implementer | Fuente primaria | Conclusión |
|---|---|---|---|
| Qué AAR fallan y con qué mínimo | ui, foundation, animation, ui-tooling 1.13.1 → 37.1 | Log del run (`--log-failed`): `animation-android`, `foundation-layout-android`, `foundation-android`, `ui-tooling-data-android`, `ui-tooling-android`, `ui-android` 1.13.1, todas «version 37.1 or later»; ninguna pide más | **verificado** (y completado: también `foundation-layout` y `ui-tooling-data`) |
| `minCompileSdk` real de las AAR | no lo leyó | `aar-metadata.properties` descargados de `dl.google.com/android/maven2`: 37.1 en las seis anteriores; 37.0 en `animation-core`, `material3` 1.5.0, `core` 1.20.0; 36 en `activity`/`activity-compose` 1.13.0; 34 en `runtime`, `ui-tooling-preview`, `lifecycle-runtime-android`. `minCompileSdkExtension=0` en todas; AGP mínimo 9.1.0 como mucho | **verificado**; no aparecerá otro mínimo en este classpath (el cierre transitivo completo lo comprobó AGP en el run) |
| DSL de AGP 9.5 | `compileSdk { version = release(37) { minorApiLevel = 1 } }` | `CompileSdkSpec` 9.5: ejemplo `version = release(33) { minorApiLevel = 1; sdkExtension = 18 }`; `CompileSdkReleaseSpec`: `var minorApiLevel: Int?` (Added in 8.13.0) | **verificado** (doc; no ejecutado) |
| Plataforma en el runner | android-37.1 (rev 1) en Ubuntu 26.04 `20261129.15.1`; `ubuntu-latest` = 26.04 | `actions/runner-images` `README.md` («`ubuntu-latest` or `ubuntu-26.04`») y `images/ubuntu/Ubuntu2604-Readme.md` (Image Version `20261129.15.1`, «Android SDK Platforms»: … android-37.2 (rev 2), android-37.1 (rev 1), android-37.0 (rev 2) …) | **verificado** → **sin `sdkmanager`, workflow sin cambios** |
| AGP 9.5 y 37.1 | — | Notas de AGP 9.5: «maximum API level … is API level 37» (no menciona menores). Las AAR que piden 37.1 declaran AGP mín. 9.1.0 | **no verificado** que 9.5.3 no emita un *warning*; no bloquea (ver paso 4) |

**Qué cambia en el plan.** Tabla de versiones y su «Consecuencia»; Contrato (compileSdk 37.1 con el DSL literal);
paso 4 (sustitución en `app/build.gradle.kts`, fuera el `sdkmanager` condicional, qué hacer si falla); paso 7 (sin
`sdkmanager`); CA1b nuevo; Verificación. **Ficheros**: sin cambios en la lista; el arreglo toca solo
`app/build.gradle.kts` (ya en la lista). **El workflow no se toca.** Documenter: el ADR-0001 y `AGENTS.md` que citen
versiones deben decir compileSdk 37.1 (no 37).

**Seguridad.** Ninguna superficie nueva: sin pasos nuevos en el workflow, sin dependencias nuevas, sin descargas.

