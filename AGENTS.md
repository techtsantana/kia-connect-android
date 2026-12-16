# AGENTS.md — kia-connect-android

Actualizado: 2026-12-17

App Android nativa (Kotlin + Jetpack Compose) de **solo lectura** para ver datos de un Kia vía la API no
oficial de Kia Connect Europa. Repo público. Estado: esqueleto (#2) más el parseo de respuestas (#3): una pantalla placeholder, sin red, sin
permisos; el parser de la API existe pero aún no lo llama nadie. Decisión de stack y build: [`docs/adr/0001-stack-y-build.md`](docs/adr/0001-stack-y-build.md).

## Estructura y capas

Módulo único `:app`, paquete `io.github.techtsantana.kiaconnect` (`app/src/main/java/...`).

| Paquete | Qué es | Regla |
|---|---|---|
| `core/` | Kotlin puro (`Redactor`) | Sin `android.*`: debe poder testearse en JVM |
| `core/api/` | Parseo de respuestas de Kia (#3): `KiaResponseParser` (`parseVehicles`, `parseCarStatus`), modelos `Vehicle` y `VehicleStatus`, `ApiResult`/`ApiError`, y los internos `Ccs2StatusMapper` y `JsonPaths` | Kotlin puro, sin red. Ver «Parseo de la API» |
| `ui/` | Compose (`PlaceholderScreen`, `ui/theme/Theme.kt`) | |
| `MainActivity.kt` | Punto de entrada | |

`data/` (red, almacenamiento) no existe todavía. Tests JVM en `app/src/test/`; fixtures en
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
- `VehicleStatus` conserva el JSON entero en `raw`; un dato que no se entiende queda en `null`.
- Cuatro ficheros llevan cabecera de atribución MIT y están en `THIRD_PARTY_NOTICES.md` (derivan de
  hyundai_kia_connect_api). Un fichero nuevo derivado de ahí debe añadirse a esa tabla.
- `FixturePrivacyTest` recorre todos los ficheros bajo `fixtures/` y falla ante VIN (también por prefijo WMI
  de Kia), matrícula, email, JWT, UUID que no sea `00000000-0000-0000-0000-0000000000NN` o coordenadas
  distintas de `0`. Sus mensajes dan fichero, detector y posición, nunca el valor. Los tests de
  `core/api/` no usan `println`. Las fixtures solo pueden ser sintéticas (regla de «Datos sensibles»).
- Los tests localizan las fixtures con la propiedad de sistema `kia.fixturesDir`, fijada en
  `app/build.gradle.kts` (`Fixtures.kt`).

## Verificación

**En local no hay JDK 17 ni Android SDK: nada de Gradle se ejecuta en este equipo.** La verificación es el
workflow `APK Android` (`.github/workflows/android.yml`), que ejecuta `./gradlew testDebugUnitTest lintDebug
assembleDebug --stacktrace` y, en paralelo, un escaneo de secretos con gitleaks. Evidencia = URL del run:

```
gh run list -R techtsantana/kia-connect-android --workflow android.yml
gh pr checks <pr>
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

Las versiones están fijadas en el catálogo y se actualizan a mano (no hay Dependabot todavía).

### Qué hace la CI (`.github/workflows/android.yml`)

Disparadores: push a `main`, `pull_request`, `workflow_dispatch`. `permissions: contents: read`, sin
secretos, acciones fijadas por SHA de commit, `persist-credentials: false` en ambos `checkout`.

- Job `build`: `wrapper-validation`, JDK 17 Temurin, `setup-gradle` (caché; escribe solo desde `main`),
  tests JVM + lint + APK debug. Sube el APK como artefacto `kia-connect-debug-apk` (14 días) y, siempre,
  los informes de `app/build/reports/` como `informes` (7 días). La subida del APK se omite en PR de forks.
- Job `secrets-scan`: gitleaks 8.30.1 (binario verificado por SHA-256) sobre todo el historial; falla si
  encuentra algo.
- Lint: `abortOnError = true`. No hay tests instrumentados ni emulador en CI.

## Distribución del APK (reglas)

1. **Solo se instalan APK de runs sobre `main` o ramas propias, nunca de PR de forks.** Los artefactos de un
   repo público los puede descargar cualquiera con sesión en GitHub, y un fork puede editar el workflow.
2. **Con la cuenta real de Kia solo se usa un APK no depurable** (a partir de la tarea T3b). El APK debug
   es `debuggable`: con acceso ADB se puede ejecutar código en el proceso y usar la clave del Keystore.

## Datos sensibles (reglas para el código que llegue)

- **Logs**: nunca VIN completo, coordenadas, tokens, contraseña, device id, ids de vehículo/usuario, email,
  `code` OAuth ni cuerpos de respuesta. Todo pasa por `core/Redactor` (`vin`, `coordinates`, `secret`, `id`,
  `email`). Sin interceptor de log HTTP en v1.
- **Almacenamiento**: secretos cifrados con AES-256-GCM, clave en `AndroidKeyStore`, ciphertext en DataStore.
  No `EncryptedSharedPreferences`. Los datos del coche no se guardan en disco en v1. Backup desactivado
  (`allowBackup="false"` + reglas de extracción en `app/src/main/res/xml/`).
- **Fixtures**: sintéticas o anonimizadas (VIN ficticio tipo `TESTVIN0000001234`, UUID inventados,
  coordenadas `0.0`). Una captura real sin anonimizar nunca entra en un worktree ni en un commit.
- **Valores extraídos de la app oficial de Kia** (claves, piezas de firma, identificadores de app): no van
  al repo, ni a issues, PR, ADR o este fichero, ni siquiera truncados con más detalle del necesario.
  Qué se hace con ellos está pendiente de decisión de Tomás (P1 del plan) y bloquea T4.
- **Errores**: ninguna excepción propia incluye cuerpo de respuesta ni cabeceras en `message`/`toString()`
  (los informes de CI son públicos).
- Sin analítica, sin crash reporting, sin permisos (hoy el manifiesto no declara ninguno).

Las reglas de este apartado resumen la sección C del plan de la v1 (#1). Con código y tests hoy solo:
`Redactor`, `allowBackup`, y en `core/api/` los errores sin cuerpo y las fixtures sintéticas (#3). El resto
(almacenamiento cifrado, logs) no está implementado todavía y no se ha verificado.

## Marcha atrás

No se despliega nada. Revertir = un PR con `git revert <merge-commit>` sobre `main` (nunca push directo).
Señal de problema: el workflow `APK Android` en rojo en `main`, o un APK que no instala o no abre.

## Todavía no existe

Red y autenticación (el parser no hace peticiones), almacenamiento, firma de release y Releases, tests instrumentados, Dependabot,
`gradle/verification-metadata.xml` (incluida la dependencia kotlinx-serialization), secret scanning/push protection de GitHub (configuración del repo).
