# Plan — #5 · Generar en CI una build no depurable firmada para el uso con la cuenta real

Issue #5 (`enhancement`, `en-curso`, `prioridad:alta`; «Parte de #1», sin comentarios). Es la T3b del plan de la v1
(`docs/superpowers/plans/2026-12-16-1-v1-solo-lectura.md`, §A fila T3b, P9 y §C.1). Base: `main` @ `5af8e3d`.
Fecha: 2026-12-17. Autor: planner. Rama propuesta: `feat/5-apk-release-firmado`.

**Estado: revisión 2**, que incorpora la pasada 🛡plan (CHANGES_REQUESTED, S1-S6) y las decisiones de Tomás:

- S1 = (a), un revisor obligatorio en el environment.
- S2: se adopta la separación propuesta por el auditor.
- P-a confirmada.
- P-b decidida.

Ver «Respuesta a 🛡plan» al final.

**Tramo: Compleja.** Siete ficheros que no son documentación (Gradle, dos workflows, dos scripts de CI, `.gitignore`,
reglas de R8) y tres documentos. Entran un secreto real de Tomás, configuración de GitHub (un *environment* con
política de rama y revisor obligatorio) y un job que **no se puede ver en verde antes del merge**. El riesgo está en
tres sitios:

1. Que el keystore o su contraseña acaben en un log, en un artefacto, al alcance de un PR o al alcance de código de
   terceros.
2. Que el APK que se instala con la cuenta real sea de verdad no depurable y esté firmado con la clave de Tomás.
3. Que la clave se pierda: sin ella no se puede actualizar la app instalada.

---

## Contexto

**Qué se pide (resumen propio).** Una build `release` con `isDebuggable = false`, firmada con un keystore propio de
Tomás que vive como secreto de Actions. La firma solo ocurre en `push` a `main` y en `workflow_dispatch`, nunca en
`pull_request`. El job no hace `echo` del secreto y borra el keystore descodificado al terminar. En CI, `apksigner` y
`aapt2` comprueban que el certificado es el propio y que el manifiesto no es `debuggable`. Sale como artefacto
`kia-connect-release-apk`. Es el requisito de #6 (login): con la cuenta real solo se usa este APK (P9 = a, decidida por
Tomás el 2026-12-16 en #1). El resumen coincide con el cuerpo de la issue.

**Comprobado en el repo (`main` @ `5af8e3d`):**

- `app/build.gradle.kts:23-32`: `buildTypes { release { isMinifyEnabled = false; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }`,
  con el comentario «Firma y minify llegan con la build no depurable (T3b)». No hay `signingConfigs`. `isDebuggable`
  no se fija (en `release` vale `false` por defecto).
- `app/build.gradle.kts:44-48`: `lint { abortOnError = true; checkReleaseBuilds = false }`. Con `checkReleaseBuilds =
  false`, `assembleRelease` no ejecuta `lintVitalRelease`.
- `app/proguard-rules.pro`: vacío, con el comentario «minify está desactivado hasta la build no depurable (T3b)».
- `AndroidManifest.xml`: sin `android:debuggable` y sin permisos.
- `gradle.properties`: `org.gradle.configuration-cache=true`.
- `.github/workflows/android.yml`:
  - disparadores `push` a `main`, `pull_request` y `workflow_dispatch`; `permissions: contents: read`;
    `concurrency` por `github.ref`;
  - job `build`: `checkout` v7.0.1 con `persist-credentials: false`, `wrapper-validation` y `setup-gradle` v6.5.0,
    `setup-java` v6.3.0 con Temurin 17, `./gradlew testDebugUnitTest lintDebug assembleDebug --stacktrace`, y los
    artefactos `kia-connect-debug-apk` (14 días, no en PR de forks) e `informes` (7 días);
  - job `secrets-scan`: gitleaks 8.30.1 verificado por SHA-256;
  - todas las acciones están fijadas por SHA; no hay secretos.
- `.gitignore`: ya ignora `*.jks`, `*.keystore` y `*.apk`. **No** ignora `*.p12` ni `*.pfx`.
- No hay `.claude/agents/` en el repo.

**Comprobado en GitHub (solo lectura, 2026-12-17):**

- El repo es público y la rama por defecto es `main`, **sin protección de rama** (`GET .../branches/main/protection` →
  404 «Branch not protected»).
- `GET .../environments` → `total_count: 0`. `gh secret list` y `gh variable list` están vacíos.
- Según la pasada 🛡plan: un solo colaborador (admin), y los permisos por defecto de los workflows son `read`.

**Comprobado en este equipo:**

- El único Java es un **JRE 8 de Oracle (actualización 441, 64 bits)**. Su `keytool` está en el `bin\` del JRE y
  **no está en el PATH**.
- Su `lib/security/java.security` fija `keystore.type=jks`, así que por defecto crea JKS. También documenta que, si no
  se configuran, los PKCS12 nuevos se cifran con `PBEWithHmacSHA256AndAES_256` (certificado y clave), con MAC
  `HmacPBESHA256` y 10.000 iteraciones. Es decir: **ese `keytool` sirve para un PKCS12 moderno siempre que se pida
  `-storetype PKCS12`**.
- No se ha generado ningún keystore de prueba: un guardarraíl de la sesión bloquea leer claves privadas.

**Herramientas y valores leídos hoy de la fuente oficial:**

| Pieza | Valor | Fuente |
|---|---|---|
| Imagen `ubuntu-latest` | Ubuntu 26.04 (imagen `20261129.15.1`). Build-tools `37.0.0`, `36.1.0`, `36.0.0`, `35.0.1`, `35.0.0` y `34.0.0`; `ANDROID_HOME=/usr/local/lib/android/sdk`; Java 17 en `JAVA_HOME_17_X64` (el Java por defecto es el 25); OpenSSL 3.5.5. La 24.04 trae las mismas Build-tools y `JAVA_HOME_17_X64` | `actions/runner-images`: `README.md` (`ubuntu-latest` = 26.04), `images/ubuntu/Ubuntu2604-Readme.md` y `Ubuntu2404-Readme.md` |
| `apksigner sign` | `--ks <fichero>`, `--ks-type <tipo>` (por defecto, el `keystore.type` del JRE), `--ks-key-alias <alias>`, `--ks-pass` y `--key-pass` con formato `env:<nombre>` (también `file:`, `stdin`, `pass:`). `--key-pass` usa `stdin` por defecto, así que hay que darlo explícito. `--out <apk>`. Los esquemas v1/v2/v3 se eligen según `--min-sdk-version`, que por defecto se lee del manifiesto. «Si usas `zipalign`, úsalo antes de firmar» | `developer.android.com/tools/apksigner` |
| `apksigner verify --verbose --print-certs` | Si verifica, imprime `Verifies`, `Verified using v2 scheme (APK Signature Scheme v2): <bool>` (lo mismo para v1, v3, v3.1 y v4) y `Number of signers: <n>`. Por cada firmante, `<nombre> certificate DN: …` y `<nombre> certificate SHA-256 digest: <hex>`, que es el SHA-256 del certificado en DER. Si no verifica, escribe `DOES NOT VERIFY` en stderr y **sale con 1** | `platform/tools/apksig`, `src/apksigner/java/com/android/apksigner/ApkSignerTool.java:622-688,762-765,1171-1174` (rama `main`) |
| `zipalign` | Si se firma con `apksigner`, `zipalign` va antes de firmar. Alinear: `zipalign -P 16 -f -v 4 in.apk out.apk`. Comprobar: `zipalign -c -P 16 -v 4 apk`. «Con AGP se hace automáticamente; aun así conviene comprobarlo con `zipalign`». **No dice** si la salida sin firmar de AGP ya está alineada | `developer.android.com/tools/zipalign` |
| `aapt2 dump badging` | Imprime la línea `application-debuggable` **solo** si `debuggable` es distinto de 0 | `platform/frameworks/base`, `tools/aapt2/dump/DumpManifest.cpp:711,773-774` |
| DSL de AGP 9.5 | `ApplicationBuildType`: `isDebuggable: Boolean`, `signingConfig: ApkSigningConfig?`, `isMinifyEnabled`, `isShrinkResources` | `developer.android.com/reference/tools/gradle-api/9.5/com/android/build/api/dsl/ApplicationBuildType` |
| `setup-gradle` v6.5.0 (SHA `e8fca55…`) | `cache-read-only`: restaura y no guarda. Sin `cache-encryption-key` no guarda ni restaura el *configuration cache*. Valida los wrappers por defecto | `gradle/actions`, `setup-gradle/action.yml` en ese SHA |
| `actions/download-artifact` | Última versión: `v8.0.2` (2026-10-07), commit `9000827ccba6bdab643e8b6fd33ac0654aef8333`. `digest-mismatch` vale `error` por defecto | `gh release list -R actions/download-artifact`; `git/ref/tags/v8.0.2`; `action.yml` en ese tag |
| `actions/upload-artifact` | `v7.0.2` = `cf430e030ddbb5b0abf93d22962f4752f3646cd9`, el mismo SHA que ya fija `android.yml` | `git/ref/tags/v7.0.2` |
| Environments: ramas | La política «Selected branches and tags» se compara con `GITHUB_REF`. **Si un workflow referencia un environment que no existe, GitHub lo crea sin reglas ni secretos.** Solo un administrador puede configurarlo | `docs.github.com`: «Deployments and environments», «Managing environments for deployment» |
| Environments: revisores | «Required reviewers»: hasta 6 usuarios o equipos, y basta con que apruebe uno. Disponible en repos públicos con GitHub Free. `prevent_self_review: true` impide que quien inicia el run lo apruebe. Hasta aprobar, el job no ve los secretos. Se aprueba en la página del run: **Review deployments** → marcar el environment → **Approve and deploy** (o **Reject**, y el workflow falla). Un administrador puede saltarse las reglas con **Start all waiting jobs**, salvo que se desmarque «Allow administrators to bypass configured protection rules» | `docs.github.com`: «Deployments and environments», «Reviewing deployments», «Managing environments for deployment» |
| API de environments | `PUT /repos/{owner}/{repo}/environments/{name}` con `prevent_self_review`, `reviewers: [{type: "User", id: <int>}]` y `deployment_branch_policy: {protected_branches: false, custom_branch_policies: true}`. `GET` devuelve `protection_rules[]` con `type`, `prevent_self_review` y `reviewers[].reviewer.login`. `POST …/deployment-branch-policies` con `{"name": "main", "type": "branch"}` | `docs.github.com/en/rest/deployments/environments` y `…/branch-policies` |
| Secretos | Hasta 48 KB cada uno. `gh secret set NAME --env <env>` lee de stdin si no se pasa `--body`. Los secretos de repositorio pueden llegar también a «Agents sessions»; los de environment, solo a runs de Actions de ese environment | `docs.github.com/en/actions/reference/security/secrets`; `gh secret set --help` (local) |
| `gh api --input -` | Lee el cuerpo JSON de stdin | `gh api --help` (local) |
| `keytool` de JDK 8 | `-storepass:env <VAR>` y `-storepass:file <fichero>` | `docs.oracle.com/javase/8/docs/technotes/tools/windows/keytool.html` |
| Validez de la clave | «Your key should be valid for at least 25 years». Sin Play App Signing, perder la clave es perder la posibilidad de actualizar | `developer.android.com/studio/publish/app-signing` |
| R8 y Compose | La guía de rendimiento de Compose recomienda probar en release con R8 | `developer.android.com/develop/ui/compose/performance` |

---

## Contraste de la investigación

No hay informe de exploración para esta tarea. Se contrastan el **plan v1** (fila T3b), la **issue** y la revisión 1
de este plan con la fuente primaria:

| Punto | Qué decía | Fuente primaria | Conclusión |
|---|---|---|---|
| «keystore en base64 + contraseñas» (plural) | Varias contraseñas | En PKCS12, `keytool` protege la clave con la contraseña del almacén | **corregido**: una contraseña, que se pasa a `--ks-pass` y a `--key-pass`. Quedan dos secretos |
| «`aapt dump badging`» | `aapt` | `aapt2 dump badging` imprime `application-debuggable` (`DumpManifest.cpp:773-774`). No se ha comprobado si `aapt` (v1) sigue en Build-tools 37.0.0 | **corregido**: se usa `aapt2` |
| `apksigner verify --print-certs` muestra el certificado | sí | `ApkSignerTool.java:1171-1174` | **verificado**; además sale con 1 si no verifica |
| Basta con los disparadores para aislar el secreto | Solo `push`/`workflow_dispatch` | Un workflow modificado en otra rama ve los secretos de **repositorio** | **ampliado**: secretos de environment, política de rama `main` y revisor obligatorio (S1) |
| Revisión 1: «`apksigner sign` deja la contraseña en los argumentos o en un fichero» | Motivo para firmar dentro de Gradle | `--ks-pass env:<nombre>` y `--key-pass env:<nombre>` (doc de `apksigner`) | **corregido** (S2): la razón era falsa. Ahora se firma con `apksigner` fuera de Gradle |
| La salida sin firmar de AGP 9.5.3 ya está alineada | Supuesto en la propuesta del auditor | La doc de `zipalign` dice que AGP alinea, pero no habla de la salida sin firmar | **no verificado**: se alinea siempre con `zipalign` antes de firmar (es idempotente). El log del PR dirá si ya lo estaba |
| `isMinifyEnabled` «según se decida en la propia tarea» | Abierto | Ver Decisión | **decidido**: `false` |

---

## Decisión

**El workflow nuevo `APK release firmado` (`.github/workflows/release-apk.yml`) solo corre en `push` a `main` y en
`workflow_dispatch` sobre `main`, y tiene dos jobs.**

- **`build-unsigned`**, sin environment ni secretos: `./gradlew assembleRelease` genera el APK sin firmar y no
  depurable, y lo sube como artefacto intermedio con 1 día de retención.
- **`sign`**, con `environment: release` (política de rama `main` y revisor obligatorio, Tomás) y **sin ejecutar
  Gradle**:
  1. descarga el artefacto y comprueba su SHA-256;
  2. lo alinea con `zipalign`;
  3. lo firma con `apksigner sign --ks-pass env:…`, usando las Build-tools de la imagen;
  4. lo comprueba con `verify-release-apk.sh`;
  5. sube `kia-connect-release-apk`.

Así la clave solo la ve código de la imagen del runner y dos scripts del propio repo. Ni AGP, ni los plugins, ni sus
dependencias (sin `verification-metadata.xml`), ni la caché de Gradle.

En los PR, el job `build` de `android.yml` recorre **el mismo camino** con un keystore de usar y tirar creado en el
runner, y no sube nada. El camino es: `assembleRelease` sin firmar → `sign-release-apk.sh` → `verify-release-apk.sh`,
más el autotest en negativo contra el APK debug.

Decisiones parciales:

1. **Si faltan los secretos, el job `sign` falla con un error claro, no se omite.**
   - Es un workflow aparte, sin `pull_request`, así que el fallo nunca rompe el job `build` de los PR ni pone en rojo
     `APK Android`.
   - Omitirlo en silencio dejaría a Tomás sin APK release y sin aviso.
   - Un `workflow_dispatch` es una petición explícita de ese APK.
   - El paso comprueba si existen con `secrets.X != ''`, sin cargar los valores, y el error nombra los secretos y el
     environment.
2. **Secretos de environment (`release`), con política de rama `main` y revisor obligatorio (S1 = a, decidido por
   Tomás).**
   - La política de rama impide que una rama con un workflow modificado entre en el environment.
   - Pero `main` **no está protegida**, y la escribe la misma credencial de `gh`/git que usan los agentes. Un push
     directo a `main`, por error o con un token comprometido, podría cambiar el workflow y llegar al secreto.
   - El revisor obligatorio pone una persona delante: el job `sign` espera hasta que Tomás pulse **Approve and deploy**
     en la página del run.
   - `prevent_self_review: false`, porque Tomás es la única persona y es él quien mergea.
   - **Coste**: un clic de aprobación por cada run en `main`. Mientras no se apruebe, el job queda en espera. Si llega
     otro push, la `concurrency` cancela el run que espera.
   - **Regla**: ningún agente aprueba un despliegue, ni por la web ni por la API (`POST …/pending_deployments`).
     Comparten la credencial de Tomás, así que es una regla y no una barrera técnica. Queda escrita en `AGENTS.md` y en
     ADR-0004, y cada aprobación queda registrada en GitHub.
   - El `if:` de rama en los dos jobs es defensa en profundidad.
3. **Firma fuera de Gradle (S2).** El job que firma no ejecuta Gradle, así que no hace falta caché de Gradle ni
   `--no-daemon` en él (S3 queda resuelto). En el job `build-unsigned` sí se usa caché, en solo lectura, pero allí no
   hay secretos.
   - **Riesgo que queda**: si el código de `build-unsigned` estuviera comprometido, saldría un APK malicioso, y `sign`
     lo firmaría. La clave no se expone, y un compromiso así tendría el mismo efecto en cualquier diseño.
   - `sign` comprueba que el APK descargado es el mismo que salió de `build-unsigned`: compara el SHA-256 con la salida
     del job.
4. **`zipalign -P 16 -f 4` siempre antes de firmar**, y `zipalign -c -P 16 4` sobre el APK firmado dentro de la
   comprobación. No se sabe si la salida sin firmar de AGP ya está alineada. Alinear de nuevo un APK ya alineado no
   cambia nada, y la comprobación final lo cubre en cualquier caso.
5. **Keystore PKCS12, RSA 4096, `SHA256withRSA`, 10.000 días (unos 27 años), alias `kiaconnect-release`, una sola
   contraseña.**
   - El JRE 8 local cifra PKCS12 con AES-256.
   - Los 25 años o más son la recomendación de Android.
   - `-dname "CN=Lector KC"` (P-a, confirmado por Tomás). El certificado es público y no lleva datos personales.
6. **`isMinifyEnabled = false` (sin R8) y `isShrinkResources = false`.**
   - Sin emulador, un fallo de R8 solo aparece en el móvil, y los tests JVM se ejecutan sobre `debug`.
   - #6 traerá la red, que es donde más reglas *keep* hacen falta.
   - Se pierden tamaño y rendimiento de Compose; es aceptable para una app personal.
   - La ofuscación no aporta nada con el código público.
   - Queda una issue nueva (Fuera de alcance).
7. **Gradle no sabe nada de la firma**: no hay `signingConfigs` ni variables `KIA_RELEASE_*` en Gradle.
   `assembleRelease` sale siempre sin firmar.
8. **Integridad para Tomás (S4)**: la comprobación imprime el SHA-256 del APK firmado en el log y en el resumen del
   run. Tomás lo compara con el fichero que descarga antes de instalarlo.

Alternativas descartadas:

- **Firmar en Gradle con `signingConfigs` y variables de entorno** (revisión 1): el secreto queda al alcance de todo el
  build de Gradle (S2). La razón que daba la revisión 1 para descartar `apksigner` era falsa.
- **Un job más en `android.yml`**: comparte disparadores con los PR, y si faltan secretos pone en rojo el workflow de
  referencia (`AGENTS.md` §«Marcha atrás»).
- **Omitir el job si faltan secretos**: ver el punto 1.
- **Secretos de repositorio**: llegan a cualquier rama con un workflow modificado y, según la doc de `gh`, también a
  «Agents sessions».
- **Aceptar el riesgo de `main` sin proteger (S1 = b)**: Tomás eligió (a).
- **Fijar en el workflow la huella esperada del certificado**: no se conoce antes de crear el keystore. En su lugar,
  el script compara con el keystore usado y la imprime, y Tomás la contrasta.
- **R8 activado ahora**: ver el punto 6.
- **`applicationIdSuffix = ".debug"`**: haría fácil usar el debug con la cuenta real. Con el mismo `applicationId`, la
  firma distinta impide instalar el debug encima del release.

**ADR: sí** — `docs/adr/0004-firma-del-apk-release.md`.

- Contexto: P9 = a; repo público; sin emulador; `main` sin proteger.
- Opciones: las de arriba, incluidas S1 (a)/(b) y la firma dentro o fuera de Gradle.
- Consecuencias:
  - La clave es de Tomás, y perderla obliga a desinstalar.
  - El job `sign` solo se ve en verde después del merge.
  - Un clic de aprobación por run, y ningún agente aprueba.
  - Sin R8 hasta una issue propia.
  - El environment se crea antes del merge.
  - Riesgo que queda: un `build-unsigned` comprometido produciría un APK malicioso firmado (la clave no se expone).

---

## Contrato

Lo que el implementer **no** decide.

### Nombres fijos

| Qué | Valor literal |
|---|---|
| Environment de GitHub | `release` (política: solo `main`; revisor obligatorio: Tomás; `prevent_self_review: false`) |
| Secreto: keystore en base64, una línea | `KIA_RELEASE_KEYSTORE_BASE64` |
| Secreto: contraseña del keystore (y de la clave) | `KIA_RELEASE_STORE_PASSWORD` |
| Alias de la clave (no es secreto) | `kiaconnect-release` |
| Variable de entorno de los scripts con la contraseña | `KIA_RELEASE_STORE_PASSWORD` |
| Keystore descodificado en el runner | `$RUNNER_TEMP/kia-release.p12` |
| Workflow nuevo | `.github/workflows/release-apk.yml`, `name: APK release firmado`, jobs `build-unsigned` y `sign` |
| Artefacto intermedio | `kia-connect-release-unsigned`, fichero `app-release-unsigned.apk`, `retention-days: 1` |
| Artefacto final | `kia-connect-release-apk`, fichero `app-release.apk`, `retention-days: 30`, `if-no-files-found: error` |
| Scripts | `.github/scripts/sign-release-apk.sh`, `.github/scripts/verify-release-apk.sh` |
| Build-tools | `37.0.0` (variable `BUILD_TOOLS_VERSION`) |
| Alias del keystore efímero (PR) | `kiaconnect-ci-efimera` |
| `actions/download-artifact` | `9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8.0.2` |

### `app/build.gradle.kts`

`buildTypes.release` queda así. Se conserva `proguardFiles` tal cual y no se añade nada más:

```kotlin
release {
    // No depurable: con la cuenta real solo se usa este APK (P9 = a, #5).
    // Sale sin firmar: lo firma CI con apksigner, fuera de Gradle (ADR-0004).
    isDebuggable = false
    // Sin R8 hasta tener una prueba en dispositivo (ADR-0004).
    isMinifyEnabled = false
    isShrinkResources = false
    proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro",
    )
}
```

No se añaden `signingConfigs`, `signingConfig` ni lecturas de variables de entorno. No se tocan `defaultConfig`,
`lint`, `testOptions` ni `dependencies`.

### Reglas comunes a los dos scripts

- `#!/usr/bin/env bash` y `set -euo pipefail`. **Nunca `set -x`.** Se invocan siempre con `bash <script>`.
- Herramientas en `$ANDROID_HOME/build-tools/${BUILD_TOOLS_VERSION:-37.0.0}/` (`apksigner`, `zipalign`, `aapt2`), y
  `keytool`/`java` del PATH. Si falta una → `::error::` con el nombre de la herramienta y la versión, y `exit 2`.
- La contraseña solo entra por la variable `KIA_RELEASE_STORE_PASSWORD`. Se pasa siempre como `env:` o `:env`, nunca
  como valor. Si falta → `::error::`, `exit 2`.
- No imprimen variables ni la salida de `keytool`.

### `.github/scripts/sign-release-apk.sh`

```
Uso:     bash .github/scripts/sign-release-apk.sh <apk-sin-firmar> <apk-salida> <keystore.p12> <alias>
Salida:  0 si firma; distinto de 0 si falla (2 si falta herramienta, argumento o variable).
```

1. Informativo: `zipalign -c -P 16 4 <apk-sin-firmar>` → imprime `Alineación de la salida de AGP: sí` o `no`. No
   falla.
2. `zipalign -P 16 -f 4 <apk-sin-firmar> <temporal>`, con el temporal en `mktemp` bajo `$RUNNER_TEMP` (o `$TMPDIR`) y
   borrado con `trap`.
3. `apksigner sign --ks <keystore.p12> --ks-type PKCS12 --ks-key-alias <alias> --ks-pass env:KIA_RELEASE_STORE_PASSWORD --key-pass env:KIA_RELEASE_STORE_PASSWORD --out <apk-salida> <temporal>`.
   Sin `-v` y sin `--min-sdk-version`: se usa el `minSdk` del manifiesto.
4. Nada más. La comprobación es del otro script.

### `.github/scripts/verify-release-apk.sh`

```
Uso:     bash .github/scripts/verify-release-apk.sh <apk> <keystore.p12> <alias>
Salida:  0 si pasan todas las comprobaciones; 1 si falla alguna (una línea "FALLO <motivo>: …" por cada una);
         2 si falta una herramienta, un argumento o la variable.
```

Se ejecutan **todas** las comprobaciones, aunque falle una:

1. **`FALLO firma`**: `apksigner verify --verbose --print-certs --min-sdk-version 26 <apk>` sale con código distinto
   de 0, o no aparece como línea exacta ninguna de estas dos:
   `Verified using v2 scheme (APK Signature Scheme v2): true` o
   `Verified using v3 scheme (APK Signature Scheme v3): true`.
2. **`FALLO firmantes`**: no aparece la línea exacta `Number of signers: 1`.
3. **`FALLO certificado`**: hay más o menos de un valor único de `certificate SHA-256 digest: <hex>` (en minúsculas),
   o ese valor no es igual a
   `keytool -exportcert -keystore <keystore> -storetype PKCS12 -alias <alias> -storepass:env KIA_RELEASE_STORE_PASSWORD | sha256sum`.
   También falla si alguna línea `certificate DN:` contiene `CN=Android Debug`.
4. **`FALLO debuggable`**: `aapt2 dump badging <apk>` tiene una línea que empieza por `application-debuggable`, o
   `aapt2 dump xmltree --file AndroidManifest.xml <apk>` tiene una línea que casa con
   `debuggable\([^)]*\)=(true|0x[fF]+|-1)`.
5. **`FALLO alineacion`**: `zipalign -c -P 16 4 <apk>` sale con código distinto de 0.

Qué imprime:

- de `apksigner`, solo las líneas que empiezan por `Verifies`, `Verified using v2`, `Verified using v3` y
  `Number of signers`, y las que contienen `certificate DN:` o `certificate SHA-256 digest:`;
- las líneas `FALLO …`;
- al final, `SHA-256 del certificado del keystore: <hex>` y `SHA-256 del APK: <hex>` (`sha256sum <apk>`). Las dos son
  públicas.

Si existe `$GITHUB_STEP_SUMMARY`, añade allí esas dos líneas y el resultado (S4).

### `.github/workflows/android.yml` (job `build`)

Un paso nuevo justo después de «Tests, lint y APK debug» y antes de «Subir APK debug»:

```yaml
      # Prueba el mismo camino que release-apk.yml sin secretos: APK release sin firmar, keystore de usar y tirar
      # creado aquí, firma con apksigner y comprobación. No se sube nada.
      - name: APK release de prueba (keystore efímero), firma y comprobación
        env:
          BUILD_TOOLS_VERSION: 37.0.0
        run: |
          set -euo pipefail
          umask 077
          ks="$RUNNER_TEMP/efimero.p12"
          firmado="$RUNNER_TEMP/app-release-prueba.apk"
          trap 'rm -f "$ks" "$firmado"' EXIT
          ./gradlew assembleRelease --stacktrace
          mapfile -t apks < <(find app/build/outputs/apk/release -maxdepth 1 -name '*.apk')
          [ "${#apks[@]}" -eq 1 ] || { echo "::error::Se esperaba un APK release y hay ${#apks[@]}"; exit 1; }
          KIA_RELEASE_STORE_PASSWORD="$(openssl rand -hex 32)"
          export KIA_RELEASE_STORE_PASSWORD
          keytool -genkeypair -storetype PKCS12 -keystore "$ks" -storepass:env KIA_RELEASE_STORE_PASSWORD \
            -alias kiaconnect-ci-efimera -keyalg RSA -keysize 2048 -validity 1 -dname "CN=CI efimera" -noprompt
          # Sin firmar, la comprobación tiene que suspender por la firma.
          if bash .github/scripts/verify-release-apk.sh "${apks[0]}" "$ks" kiaconnect-ci-efimera > "$RUNNER_TEMP/sinfirma.log" 2>&1; then
            echo "::error::La comprobación dio por bueno un APK sin firmar"; exit 1
          fi
          grep -q "FALLO firma" "$RUNNER_TEMP/sinfirma.log"
          bash .github/scripts/sign-release-apk.sh "${apks[0]}" "$firmado" "$ks" kiaconnect-ci-efimera
          bash .github/scripts/verify-release-apk.sh "$firmado" "$ks" kiaconnect-ci-efimera
          # Autotest: el APK debug tiene que suspender (depurable y con el certificado de debug).
          if bash .github/scripts/verify-release-apk.sh app/build/outputs/apk/debug/app-debug.apk "$ks" kiaconnect-ci-efimera > "$RUNNER_TEMP/autotest.log" 2>&1; then
            echo "::error::La comprobación dio por bueno el APK debug"; exit 1
          fi
          grep -q "FALLO debuggable" "$RUNNER_TEMP/autotest.log"
          grep -q "FALLO certificado" "$RUNNER_TEMP/autotest.log"
```

La forma del literal es orientativa; las **reglas** no:

- sin secretos ni `${{ … }}` dentro de `run:`;
- keystore y APK firmado borrados con `trap`;
- nada nuevo se sube: los artefactos siguen siendo `kia-connect-debug-apk` e `informes`, y el APK firmado de prueba
  está fuera de `app/build/`;
- el autotest exige los motivos `firma`, `debuggable` y `certificado`.

El resto de `android.yml` no cambia.

### `.github/workflows/release-apk.yml` (nuevo)

```yaml
name: APK release firmado

# APK release no depurable firmado con la clave de Tomás (#5, ADR-0004).
# Solo en push a main y en ejecución manual sobre main; nunca en pull_request.
# build-unsigned compila sin secretos. sign no ejecuta Gradle: firma con apksigner y necesita
# la aprobación de Tomás (environment "release": rama main y revisor obligatorio).
on:
  push:
    branches: [main]
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: release-apk-${{ github.ref }}
  cancel-in-progress: true

jobs:
  build-unsigned:
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    timeout-minutes: 30
    outputs:
      unsigned_sha256: ${{ steps.hash.outputs.sha256 }}
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          persist-credentials: false

      - name: Validar el Gradle wrapper
        uses: gradle/actions/wrapper-validation@e8fca55a592a1b6a1217db26eec54c8faaf5aceb # v6.5.0

      - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
        with:
          distribution: temurin
          java-version: 17

      # Sin secretos en este job; aun así no escribe caché.
      - uses: gradle/actions/setup-gradle@e8fca55a592a1b6a1217db26eec54c8faaf5aceb # v6.5.0
        with:
          cache-read-only: true

      - name: APK release sin firmar
        run: |
          chmod +x gradlew
          ./gradlew assembleRelease --stacktrace

      - name: Localizar el APK y calcular su SHA-256
        id: hash
        run: |
          set -euo pipefail
          mapfile -t apks < <(find app/build/outputs/apk/release -maxdepth 1 -name '*.apk')
          [ "${#apks[@]}" -eq 1 ] || { echo "::error::Se esperaba un APK release y hay ${#apks[@]}"; exit 1; }
          mkdir -p "$RUNNER_TEMP/unsigned"
          cp "${apks[0]}" "$RUNNER_TEMP/unsigned/app-release-unsigned.apk"
          echo "sha256=$(sha256sum "$RUNNER_TEMP/unsigned/app-release-unsigned.apk" | cut -d' ' -f1)" >> "$GITHUB_OUTPUT"

      - name: Subir APK sin firmar (intermedio)
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: kia-connect-release-unsigned
          path: ${{ runner.temp }}/unsigned/app-release-unsigned.apk
          if-no-files-found: error
          retention-days: 1

  sign:
    needs: build-unsigned
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    timeout-minutes: 15
    environment: release
    env:
      KIA_RELEASE_KEY_ALIAS: kiaconnect-release
      BUILD_TOOLS_VERSION: 37.0.0
    steps:
      - name: Comprobar que existen los secretos de firma
        env:
          HAS_KEYSTORE: ${{ secrets.KIA_RELEASE_KEYSTORE_BASE64 != '' }}
          HAS_PASSWORD: ${{ secrets.KIA_RELEASE_STORE_PASSWORD != '' }}
        run: |
          faltan=""
          [ "$HAS_KEYSTORE" = "true" ] || faltan="$faltan KIA_RELEASE_KEYSTORE_BASE64"
          [ "$HAS_PASSWORD" = "true" ] || faltan="$faltan KIA_RELEASE_STORE_PASSWORD"
          if [ -n "$faltan" ]; then
            echo "::error title=Faltan secretos de firma::Crea en el environment 'release' los secretos:$faltan (docs/adr/0004-firma-del-apk-release.md)"
            exit 1
          fi

      # Solo para los dos scripts del repo; nada de Gradle en este job.
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          persist-credentials: false

      - name: Java 17 de la imagen
        run: |
          [ -n "${JAVA_HOME_17_X64:-}" ] || { echo "::error::La imagen no trae JAVA_HOME_17_X64"; exit 2; }
          echo "$JAVA_HOME_17_X64/bin" >> "$GITHUB_PATH"

      - name: Descargar el APK sin firmar
        uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8.0.2
        with:
          name: kia-connect-release-unsigned
          path: ${{ runner.temp }}/unsigned

      - name: Comprobar que es el APK de build-unsigned
        env:
          EXPECTED_SHA256: ${{ needs.build-unsigned.outputs.unsigned_sha256 }}
        run: |
          set -euo pipefail
          actual="$(sha256sum "$RUNNER_TEMP/unsigned/app-release-unsigned.apk" | cut -d' ' -f1)"
          [ "$actual" = "$EXPECTED_SHA256" ] || { echo "::error::El APK descargado no coincide con el de build-unsigned"; exit 1; }

      - name: Descodificar el keystore
        env:
          KEYSTORE_BASE64: ${{ secrets.KIA_RELEASE_KEYSTORE_BASE64 }}
        run: |
          set -euo pipefail
          umask 077
          printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$RUNNER_TEMP/kia-release.p12"

      - name: Alinear y firmar con apksigner
        env:
          KIA_RELEASE_STORE_PASSWORD: ${{ secrets.KIA_RELEASE_STORE_PASSWORD }}
        run: |
          mkdir -p "$RUNNER_TEMP/signed"
          bash .github/scripts/sign-release-apk.sh "$RUNNER_TEMP/unsigned/app-release-unsigned.apk" "$RUNNER_TEMP/signed/app-release.apk" "$RUNNER_TEMP/kia-release.p12" "$KIA_RELEASE_KEY_ALIAS"

      - name: Comprobar firma, certificado, alineación y que no sea depurable
        env:
          KIA_RELEASE_STORE_PASSWORD: ${{ secrets.KIA_RELEASE_STORE_PASSWORD }}
        run: bash .github/scripts/verify-release-apk.sh "$RUNNER_TEMP/signed/app-release.apk" "$RUNNER_TEMP/kia-release.p12" "$KIA_RELEASE_KEY_ALIAS"

      - name: Subir APK release
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: kia-connect-release-apk
          path: ${{ runner.temp }}/signed/app-release.apk
          if-no-files-found: error
          retention-days: 30

      - name: Borrar el keystore
        if: always()
        run: rm -f "$RUNNER_TEMP/kia-release.p12"
```

Reglas que el `reviewer` y el `security-auditor` comprueban línea a línea:

- **Disparadores**: solo `push: branches: [main]` y `workflow_dispatch`, sin `inputs`. Ni `pull_request`, ni
  `pull_request_target`, ni `workflow_run`.
- **Jobs**:
  - los dos llevan `if: github.ref == 'refs/heads/main'`;
  - solo `sign` lleva `environment: release`;
  - `build-unsigned` no recibe ningún secreto;
  - `sign` no ejecuta `gradlew` ni usa `setup-gradle` ni `setup-java`;
  - `permissions: contents: read` y nada más.
- **Acciones**: las mismas y con el mismo SHA que en `android.yml`, más `download-artifact` en el SHA del Contrato.
  `persist-credentials: false`.
- **Secretos**:
  - solo llegan por `env:` del paso que los necesita;
  - ningún `${{ secrets.* }}`, `${{ github.event.* }}` ni `${{ needs.* }}` dentro de `run:`;
  - ni `echo` de valores, ni `set -x`, ni `env`/`printenv`.
- El borrado del keystore lleva `if: always()`.
- No se suben informes en este workflow.

### Formato de error

- **Workflow**: `::error title=Faltan secretos de firma::…` con los **nombres** que faltan. Para el resto,
  `::error::<texto fijo>`.
- **Scripts**: líneas `FALLO <motivo>: <explicación sin valores secretos>` y `exit 1`. Si falta una herramienta, un
  argumento o la variable, `::error::` y `exit 2`.

---

## Ficheros

Lista cerrada. Si hace falta un fichero que no esté aquí, el implementer para y avisa.

- **Nuevos**:
  - `.github/workflows/release-apk.yml`
  - `.github/scripts/sign-release-apk.sh`
  - `.github/scripts/verify-release-apk.sh`
- **Modificados**:
  - `app/build.gradle.kts`: solo `buildTypes.release`
  - `app/proguard-rules.pro`: solo el comentario («Vacío: R8 desactivado también en release, ver ADR-0004 (#5)»)
  - `.github/workflows/android.yml`: el paso nuevo del job `build`
  - `.gitignore`: `*.p12` y `*.pfx` en el bloque «# Keystore files»
- **Plan**: `docs/superpowers/plans/2026-12-17-5-apk-release-firmado.md` (este fichero; lo commitea el implementer en
  su rama)
- **Documentación (documenter, mismo PR)**:
  - `AGENTS.md`
  - `README.md`
  - `docs/adr/0004-firma-del-apk-release.md` (nuevo)

No se tocan `AndroidManifest.xml`, código de `src/`, tests JVM, `gradle/libs.versions.toml` ni
`THIRD_PARTY_NOTICES.md`.

---

## Pasos

**En local no se ejecuta Gradle.** Cada paso se valida con el run de Actions de la rama (`gh run watch`). El
implementer **no**:

- crea el environment, secretos ni keystores reales;
- lanza `release-apk.yml` (no puede: no está en `main`);
- aprueba ningún despliegue.

1. **`app/build.gradle.kts`**, según el Contrato.
   · Patrón: bloque `release` existente, `app/build.gradle.kts:23-32`.
   · Valida: CA1 (el APK sale sin firmar y no depurable) y CA3.
2. **`app/proguard-rules.pro`** (el comentario) y **`.gitignore`** (`*.p12`, `*.pfx`).
   · Patrón: `.gitignore`, bloque «# Keystore files».
   · Valida: CA9.
3. **`.github/scripts/sign-release-apk.sh`** y **`.github/scripts/verify-release-apk.sh`**, según el Contrato.
   · Patrón: el paso de gitleaks `android.yml:77-89` (`set -euo pipefail`, `$RUNNER_TEMP`, sin `set -x`). Son los
   primeros scripts de CI del repo: el `reviewer` mira más.
   · Valida: CA1 y CA2.
4. **`.github/workflows/android.yml`**: el paso nuevo del job `build`.
   · Patrón: `android.yml:44-47`.
   · Valida: CA1, CA2 y CA7.
5. **`.github/workflows/release-apk.yml`**, según el Contrato.
   · Patrón: `android.yml` entero. Paso de artefactos entre jobs: sin precedente en el repo; la referencia es el
   README de `download-artifact` v8.
   · Valida **antes del merge**: CA4, por revisión y con los `git grep` de Verificación. Lo que necesita los secretos
   (CA5, CA6) va **después**.
6. **Push y run.** El implementer empuja la rama y espera el run de `APK Android`. Si falla, corrige en su rama.
   **Para y reporta el log** si el fallo es:
   - que no se encuentra un único APK release;
   - que no existe `build-tools/37.0.0` en el runner;
   - un error de `zipalign` o de `apksigner sign`;
   - un formato de salida de `apksigner`/`aapt2` distinto del contratado;
   - un hallazgo de gitleaks.

   No cambia versiones ni comprobaciones por su cuenta. En el informe dice qué imprimió
   `Alineación de la salida de AGP:`.
7. **Documenter**:
   - `AGENTS.md`:
     - Estado: existe la build release no depurable firmada (#5).
     - «Qué hace la CI»:
       - el paso efímero de `build`;
       - el workflow `APK release firmado`: dos jobs; `sign` sin Gradle, en el environment `release` (rama `main` y
         aprobación de Tomás); artefacto `kia-connect-release-apk` de 30 días; comprobación con `apksigner`, `aapt2`
         y `zipalign` de Build-tools 37.0.0; falla si faltan secretos.
     - «Verificación»: `gh run list -R techtsantana/kia-connect-android --workflow release-apk.yml`.
     - «Distribución del APK»:
       - con la cuenta real, solo `kia-connect-release-apk` de un run en `main` cuyo commit tenga también
         `APK Android` en verde, y con el SHA-256 del fichero igual al del resumen del run;
       - desinstalar el debug antes de la primera instalación;
       - nunca instalar el debug encima.
     - Regla nueva: **ningún agente aprueba un despliegue del environment `release`**, ni por la web ni por la API.
     - «Todavía no existe»: se quita «firma de release»; quedan «Releases» y «R8».
     - La clave es de Tomás y su copia de seguridad es responsabilidad suya; perderla obliga a desinstalar.
   - `README.md`: cómo descargar el APK release. El debug es solo para pruebas sin la cuenta real.
   - `docs/adr/0004-firma-del-apk-release.md`, con el contenido de «ADR» de la Decisión. Incluye S1 = (a), su coste y
     cómo se aprueba, y la regla de que ningún agente aprueba.
   - Sin rutas locales, sin la huella del certificado y sin datos personales.

---

## Lo que hace Tomás

Ningún agente crea el keystore, ni el environment, ni los secretos, ni aprueba despliegues. Todo se hace en **Git
Bash**: las tuberías de PowerShell 5.1 hacia programas nativos cambian la codificación y añaden saltos de línea. Hace
falta `gh` con sesión de administrador del repo.

### A. Antes del merge: el environment `release`, con rama `main` y revisor obligatorio

```bash
R=techtsantana/kia-connect-android
TOMAS_ID="$(gh api user --jq .id)"
gh api -X PUT "repos/$R/environments/release" --input - <<EOF
{"prevent_self_review": false,
 "reviewers": [{"type": "User", "id": $TOMAS_ID}],
 "deployment_branch_policy": {"protected_branches": false, "custom_branch_policies": true}}
EOF
gh api -X POST "repos/$R/environments/release/deployment-branch-policies" -f name=main -f type=branch
```

Comprobación (A y, otra vez, al empezar C):

```bash
gh api "repos/$R/environments/release" \
  --jq '{rama: .deployment_branch_policy, reglas: [.protection_rules[] | {type, prevent_self_review, revisores: [.reviewers[]?.reviewer.login]}]}'
gh api "repos/$R/environments/release/deployment-branch-policies" --jq '[.branch_policies[].name]'
```

Lo que tiene que salir:

- `rama` = `{"custom_branch_policies":true,"protected_branches":false}`;
- en `reglas`, una de `type` `required_reviewers` con tu usuario en `revisores` y `prevent_self_review: false`;
- la lista de ramas = `["main"]`.

Opcional, en la web: *Settings → Environments → release*, desmarca **Allow administrators to bypass configured
protection rules**. Así ni siquiera un administrador se salta la aprobación con «Start all waiting jobs». No se ha
comprobado que haya API para esto.

Si el PR se mergea antes de este paso, el primer run crea `release` **sin reglas**. Los mismos comandos lo corrigen
(`PUT` actualiza). Hasta entonces no hay secretos que proteger, porque el job falla al no encontrarlos.

**Coste de la aprobación.** Cada push a `main` deja el job `sign` en espera. Para aprobarlo:

1. Abre el run (*Actions → APK release firmado*, o el enlace del correo o la notificación).
2. Pulsa **Review deployments**.
3. Marca `release` y pulsa **Approve and deploy**.

Si no quieres un APK de ese commit, pulsa **Reject** (el run queda en rojo) o déjalo: el siguiente push lo cancela.
Aprueba **solo** runs cuyo commit reconozcas como tuyo o como un PR que has mergeado.

### B. Generar el keystore en tu equipo

En este equipo solo hay un **JRE 8** (actualización 441), sin JDK 17. Su `keytool` **sirve**: con `-storetype PKCS12`
cifra con AES-256 y MAC HMAC-SHA256. Sin ese parámetro crea JKS, así que es obligatorio. `keytool` está en el `bin`
del JRE (bajo `Program Files\Java`) y no en el PATH.

1. **Primero la contraseña, en tu gestor de contraseñas.** Crea una entrada «Kia Connect – keystore de firma» con una
   contraseña generada de 32 caracteres o más. Usa un gestor con cifrado de extremo a extremo y segundo factor (ver
   D).
2. **El portapapeles**: al copiar la contraseña del gestor, el historial de Windows (Win+V) y su sincronización en la
   nube pueden guardarla. Usa el borrado automático del portapapeles del gestor, o vacía el historial al terminar
   (*Configuración → Sistema → Portapapeles → Borrar*).
3. **La carpeta**: créala bajo tu perfil de usuario, **fuera** de cualquier repo y **fuera** de Escritorio, Documentos
   e Imágenes, que suelen estar sincronizadas con OneDrive. En NTFS, `umask` de Git Bash no restringe nada: lo que
   protege el fichero son los permisos de la carpeta de tu perfil.

```bash
KEYTOOL="<carpeta del JRE 8>/bin/keytool.exe"   # el JRE 8 está bajo Program Files\Java
read -rs -p "Contraseña del keystore (pégala del gestor): " KIA_KS_PASS; echo
export KIA_KS_PASS
"$KEYTOOL" -genkeypair -v -storetype PKCS12 -keystore kia-release.p12 -storepass:env KIA_KS_PASS \
  -alias kiaconnect-release -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 10000 \
  -dname "CN=Lector KC"
"$KEYTOOL" -list -v -storetype PKCS12 -keystore kia-release.p12 -storepass:env KIA_KS_PASS -alias kiaconnect-release
```

- **No** pases `-keypass`: en PKCS12 la clave usa la contraseña del almacén. Si `keytool` pidiera una contraseña de
  clave aparte, pulsa **Intro** para usar la misma. Con otra distinta, la firma fallará.
- `-dname "CN=Lector KC"`: el certificado va dentro de cada APK y es público. No pongas nombre, email, ciudad ni
  organización.
- Del `-list -v`, apunta la línea `SHA256:` (huella del certificado, pública).

### C. Dar de alta los secretos (nunca con el valor en la línea de órdenes)

**Primero repite la comprobación de A** y no sigas si no sale exactamente lo esperado: rama `main` y tú como revisor
obligatorio. Lo que hace segura la decisión es el orden A → C.

```bash
base64 -w 0 kia-release.p12 | gh secret set KIA_RELEASE_KEYSTORE_BASE64 --env release -R "$R"
printf '%s' "$KIA_KS_PASS" | gh secret set KIA_RELEASE_STORE_PASSWORD --env release -R "$R"
gh secret list --env release -R "$R"            # deben salir los dos nombres
unset KIA_KS_PASS
```

`printf` es un *builtin* de bash: el valor no aparece en la lista de procesos ni en el historial.

### D. Copia de seguridad del keystore (obligatoria)

GitHub **no** sirve de copia: un secreto no se puede volver a leer. Si se pierden el `.p12` o su contraseña, ninguna
versión nueva podrá instalarse encima de la que tengas. Habrá que desinstalar (se pierden la sesión, la contraseña
recordada y el perfil de firma importado) e instalar con una clave nueva.

- **Copia 1**: adjunta `kia-release.p12` a la entrada del gestor donde está la contraseña. Es el **único sitio que
  reúne las dos piezas**. Solo es aceptable si el gestor cifra de extremo a extremo y la cuenta tiene segundo factor.
  Si no, guarda el fichero en otro sitio.
- **Copia 2, fuera de línea**: en un USB cifrado (BitLocker To Go o similar) guardado en casa, **sin** la contraseña
  (esa está en el gestor).
- Nunca en el repo, ni en un correo, ni en una carpeta sincronizada sin cifrar, ni en el scratchpad de una sesión.
- Comprueba que cada copia se lee: `"$KEYTOOL" -list -storetype PKCS12 -keystore <copia> -storepass:env KIA_KS_PASS`
  (exporta antes la variable como en B y haz `unset` al terminar). Después **borra la copia de trabajo** de la carpeta
  de B.

### E. Después del merge

1. El push a `main` lanza `APK release firmado`. Si no, ejecútalo a mano:
   `gh workflow run release-apk.yml -R "$R" --ref main`.
2. **Aprueba** el job `sign` como se explica en A.
3. `gh run list -R "$R" --workflow release-apk.yml`. En el resumen del run:
   - `SHA-256 del certificado del keystore: <hex>` debe coincidir con tu `SHA256:` de B, sin `:` y en minúsculas;
   - apunta `SHA-256 del APK: <hex>`.
4. Descarga con `gh run download <id> -R "$R" -n kia-connect-release-apk` y comprueba con `sha256sum app-release.apk`
   que el valor coincide con el del resumen.
5. En el móvil: **desinstala el APK debug** si lo tienes, instala `app-release.apk` y comprueba que abre la pantalla
   «Aún sin conectar».
6. Con 2-5 correctos, se cierra #5 a mano (P-b).

---

## Impacto

- **Capas**: nada de `src/`. Cambian el build (`app/build.gradle.kts`, solo el `buildType`) y la CI.
- **Dependencias**: ninguna nueva en la app.
  - En CI entra `actions/download-artifact` v8.0.2, una acción oficial de GitHub fijada por SHA.
  - Herramientas de la imagen: `apksigner`, `zipalign` y `aapt2` de Build-tools 37.0.0, Java 17 (`JAVA_HOME_17_X64`),
    `openssl` y `keytool`.
  - Si la imagen deja de traer alguna, los scripts fallan con `exit 2` y un mensaje claro.
- **Tiempo de CI**: el job `build` añade un `assembleRelease` sin R8 y la firma efímera (estimado en 1-2 min, **no
  medido**). En cada push a `main` corren además `build-unsigned` y `sign`; `sign` espera la aprobación.
- **Agentes del repo**: no hay `.claude/agents/`, así que queda **pendiente** (nadie los crea). Aplica la cadena
  global.
  - El `security-auditor` revisa:
    - las reglas de `release-apk.yml`: `sign` sin Gradle; secretos solo en `env:`; ningún `${{ }}` en `run:`; borrado
      con `always()`; la comprobación del SHA-256 entre jobs;
    - que los scripts pasen la contraseña solo como `env:`/`:env` y no impriman nada de `keytool`;
    - que el keystore efímero se borre y nada nuevo se suba en los PR;
    - que «Lo que hace Tomás» no ponga ningún valor en la línea de órdenes.
  - El `reviewer` contrasta los scripts con las opciones y cadenas oficiales citadas en Contexto.
- **Otros sistemas**: GitHub. Un environment nuevo con revisor y política de rama, dos secretos y un workflow.
  - El environment y los secretos los crea Tomás; el workflow lo crea el implementer.
  - Los artefactos de un repo público los descarga cualquiera con sesión en GitHub. Ni el APK sin firmar (1 día) ni
    el firmado llevan secretos (P1 = A).
- **Consumidores**:
  - #6 (login): su prueba con la cuenta real exige este APK.
  - #10 (v0.1.0): publicará un APK firmado con esta clave.
- **Datos y producción**: no hay despliegue.
  - En el móvil de Tomás, pasar de debug a release obliga a desinstalar. Hoy no hay datos que perder.
  - A partir de #6, la clave ata las actualizaciones.
- **Fuera del repo**: el orquestador actualiza la fila de `kia-connect-android` en §6 de `~/AGENTS.md`
  (`release-apk.yml`, el artefacto `kia-connect-release-apk` y la aprobación manual).

---

## Marcha atrás

- **Cómo**: el procedimiento de `AGENTS.md` §«Marcha atrás». Un PR con `git revert <merge-commit>` sobre `main`, nunca
  un push directo.
  - Revertir quita el workflow, los scripts y el cambio del `buildType`.
  - El environment y los secretos siguen en GitHub, sin uso. Si hay que retirarlos, lo hace Tomás:
    `gh secret delete <NOMBRE> --env release -R techtsantana/kia-connect-android`.
  - **No se borra el keystore ni sus copias.**
- **Señales**:
  - `APK Android` en rojo (paso efímero, scripts o `assembleRelease`);
  - `APK release firmado` en rojo en `main` con los secretos ya creados;
  - una huella del certificado o un SHA-256 del APK que no coinciden (paso E);
  - un APK release que no instala o no abre;
  - un run de `sign` pendiente de aprobación que Tomás no reconoce: **Reject**, y se revisa qué entró en `main`.

  Las vigila Tomás al aprobar, al mergear y al instalar.
- **Si la huella no coincide o se sospecha que la clave se ha filtrado**:
  1. No instalar.
  2. Tomás borra los dos secretos.
  3. Genera un keystore nuevo (B-D).
  4. Desinstala el APK que estuviera firmado con la clave filtrada.
- **Datos y migraciones**: no hay. Lo único irreversible es la clave, y su copia se hace en D.

---

## Verificación

**Antes del merge (sin secretos):**

- **CI (obligatorio, con la URL del run)**: `APK Android` en verde en la rama y en el PR.
  - El paso «APK release de prueba (keystore efímero), firma y comprobación» está en verde. Su log muestra:
    - `Alineación de la salida de AGP: …`;
    - `Verified using v2 scheme (APK Signature Scheme v2): true` (o la v3) y `Number of signers: 1`;
    - `SHA-256 del certificado del keystore: …` y `SHA-256 del APK: …`;
    - ningún `FALLO` en la comprobación positiva.
  - Regresión: `testDebugUnitTest`, `lintDebug` y `assembleDebug` como antes, con las mismas clases de test en
    `informes`. `kia-connect-debug-apk` se sigue subiendo.
- **CI**: `secrets-scan` en verde.
- **Local**:
  - `gitleaks git --redact --no-banner <worktree>` en verde.
  - `git ls-files -s gradlew` sigue en `100755`.
  - Sin rutas locales en el diff: `git diff main` filtrado por la cadena de ruta de usuario de Windows (unidad +
    `Users`), sin resultados.
  - `git grep -nE "signingConfig|KIA_RELEASE" -- app/` sin resultados (Gradle no firma).
  - `git grep -nE "pull_request|workflow_run" -- .github/workflows/release-apk.yml` sin resultados.
  - `git grep -nE "gradlew|setup-gradle|setup-java" -- .github/workflows/release-apk.yml`: solo líneas del job
    `build-unsigned`. El `reviewer` lo confirma a mano.
  - `git grep -nE "set -x|printenv|--info|--debug" -- .github/` sin resultados.
  - `git grep -nE "pass:|--ks-pass [^e]|--key-pass [^e]" -- .github/` sin resultados: la contraseña nunca se pasa
    con `pass:`.
  - Ningún `${{` dentro de un bloque `run:`: el `reviewer` lo comprueba a mano en los dos workflows.
  - `git grep -n "uses:" -- .github/workflows/release-apk.yml`: todas las líneas con SHA de 40 caracteres, los del
    Contrato.
  - Opcional: `semgrep --config p/github-actions .github/` sin hallazgos (usa el registro de reglas; si no hay red,
    se dice).

**Después del merge (con secretos y aprobación; `workflow_dispatch` exige que el workflow esté en `main`):**

- Run de `APK release firmado` en `main` en verde (URL), con los dos jobs y el artefacto `kia-connect-release-apk`.
- La huella y el SHA-256 coinciden (paso E.3-E.4).
- La prueba manual de Tomás: instala y abre (E.5).

**No verificado (debe constar así en el informe y en el PR):**

- En local, nada de Gradle (faltan JDK 17 y Android SDK).
- `release-apk.yml` no se ejecuta antes del merge. Su sintaxis solo se revisa. Su lógica de firma y comprobación es
  la de los scripts, que sí se ejecutan en el paso efímero.
- Que el JRE 8 local genere el PKCS12 tal como dice su `java.security`, y que no pida una contraseña de clave aparte.
- Si la salida sin firmar de AGP 9.5.3 ya viene alineada. Lo dirá el log del PR, y no cambia el diseño.
- El comportamiento en dispositivo del APK release.

---

## Criterios de aceptación

- **CA1 — APK release firmado y comprobado (PR).**
  - Dado el job `build`, `assembleRelease` genera **un** APK sin firmar.
  - `verify-release-apk.sh` lo rechaza con `FALLO firma`.
  - `sign-release-apk.sh` lo alinea y lo firma con el keystore efímero.
  - `verify-release-apk.sh` acepta el resultado con 0: verificado (v2 o v3), un firmante, certificado del keystore,
    sin `application-debuggable` y alineado.
  · Comprobación: log del paso en el run de `APK Android` del PR (URL).
- **CA2 — La comprobación detecta un APK malo.** Dado `app-debug.apk`, el script sale con un código distinto de 0 y su
  salida contiene `FALLO debuggable` y `FALLO certificado`.
  · Comprobación: el autotest del mismo paso.
- **CA3 — Gradle no firma ni lee secretos.** `app/build.gradle.kts` no tiene `signingConfig(s)` ni `KIA_RELEASE_*`, y
  el `buildType` `release` lleva `isDebuggable = false`.
  · Comprobación: el `git grep` de Verificación y el `FALLO firma` de CA1 sobre la salida de Gradle.
- **CA4 — El secreto no está al alcance de un PR ni de Gradle.**
  - `release-apk.yml` solo se dispara con `push` a `main` y `workflow_dispatch`.
  - Los dos jobs llevan `if` de `main`.
  - Solo `sign` lleva `environment: release`, y no ejecuta Gradle.
  - Los secretos solo aparecen en `env:`.
  - El APK descargado se comprueba por SHA-256.
  - El borrado del keystore lleva `if: always()`.
  · Comprobación: los `git grep` de Verificación y la pasada `revision` del `security-auditor`. Manual, porque el
  workflow no se ejecuta antes del merge.
- **CA5 — Sin secretos, error claro.** Dado un run sin alguno de los dos secretos, el job `sign` (tras la aprobación)
  falla en su primer paso con `Faltan secretos de firma` y los nombres que faltan.
  · Comprobación: revisión. Si el primer run en `main` ocurre antes de que existan los secretos, ese run es la
  evidencia.
- **CA6 — Firma real (después del merge).** Dados el environment de A y los secretos de C, el run en `main` espera la
  aprobación de Tomás. Tras aprobar, sale en verde, sube `kia-connect-release-apk` e imprime una huella igual a la
  `SHA256:` del keystore de Tomás, y un SHA-256 del APK igual al del fichero descargado.
  · Manual: pasos E.2-E.4. No se puede automatizar antes del merge: `workflow_dispatch` exige el workflow en `main`,
  los secretos solo los ve `main` y la aprobación es humana.
- **CA7 — Los PR no cambian para peor.** Dado un PR, `APK Android` hace lo de siempre más el paso efímero, y no aparece
  ningún artefacto `kia-connect-release-*`.
  · Comprobación: lista de artefactos del run del PR (`gh run view <id> --json artifacts` o la página del run).
- **CA8 — En el móvil.** El APK release se instala (tras desinstalar el debug) y abre la pantalla placeholder.
  · Manual (Tomás, E.5): no hay emulador en CI.
- **CA9 — Nada sensible en el repo.** El diff no contiene keystores, base64 de keystores, contraseñas, huellas, rutas
  locales ni datos personales. `.gitignore` ignora `*.p12` y `*.pfx`. gitleaks en verde.
  · Comprobación: `secrets-scan`, gitleaks local y el filtro de rutas.
- **CA10 — Documentación.** `AGENTS.md`, `README.md` y ADR-0004 recogen:
  - el workflow y sus dos jobs;
  - el environment, con su política y su revisor;
  - cómo se aprueba, y que ningún agente aprueba;
  - los nombres de los secretos (nunca valores);
  - la regla de instalación con el SHA-256;
  - la copia de seguridad de la clave.
  · Comprobación: revisión del `reviewer`.

**Cierre de #5 (P-b):** el PR lleva `Refs #5`, no `Closes`. #5 se cierra **a mano** cuando CA6 está en verde (primer
run con la clave real y huella coincidente). CA8 se anota en #5 en el mismo comentario si ya se ha probado.

---

## Fuera de alcance

- **Activar R8/minify en release.** Issue nueva: «Activar R8 en la build release con una prueba en dispositivo».
  Revisa las reglas de consumidor de DataStore (ya en su AAR), Compose y kotlinx-serialization (no verificado aquí), y
  las de la red de #6.
- **Releases de GitHub y `versionCode`/`versionName` de verdad**: #10 (T8). Hasta entonces, `versionCode = 1` (P-c).
- **Tests instrumentados o emulador en CI**: issue ya anotada en el plan v1.
- **Proteger la rama `main`, *secret scanning* y *push protection***: P10 del plan v1, lo decide Tomás. El revisor
  obligatorio del environment cubre el secreto mientras tanto.
- **`gradle/verification-metadata.xml`**: sigue pendiente desde #2. Ya no expone la clave (el job `sign` no ejecuta
  Gradle), pero sigue protegiendo frente a un APK malicioso.
- **Rotar la clave con `apksigner rotate`** (v3): no hace falta en la v1.
- **Play App Signing o AAB**: la app no va a Play.

---

## Preguntas abiertas

Ninguna bloquea al implementer. El **cierre** depende de los pasos A-E de «Lo que hace Tomás».

- **P-a — resuelta**: Tomás confirma `CN=Lector KC`. El alias es `kiaconnect-release`.
- **P-b — resuelta**: el PR lleva `Refs #5`. #5 se cierra a mano cuando el primer run con la clave real sale en verde
  y la huella coincide (CA6).
- **P-c (no verificado)**: si el instalador de Android acepta reinstalar un APK con el mismo `versionCode` (1) y la
  misma firma. Afecta a cada APK release nuevo hasta #10. Si no lo acepta, hay que desinstalar o subir `versionCode`.
- **P-d (no verificado)**: que `apksigner` de Build-tools 37.0.0 (Java 17) lea el PKCS12 del JRE 8 (PBES2/AES-256).
  JDK 17 lo soporta. Si fallara, el run de E lo dirá, y se regenera el keystore antes de instalar nada.
- **P-e (no medido)**: el tiempo que añaden el `assembleRelease` y la firma efímera al job `build`.
- **P-f (no verificado)**: cuánto espera GitHub un job pendiente de aprobación antes de cancelarlo. No afecta al
  diseño: el siguiente push lo cancela por `concurrency`.

---

## Respuesta a 🛡plan

Informe: `security-feat-5-release-plan.md` del scratchpad de la sesión. Veredicto: **CHANGES_REQUESTED** (S1 y S2
importantes, S3-S6 menores). Se incorporan todos; ninguno se rechaza.

| Hallazgo | Cómo queda resuelto | Dónde |
|---|---|---|
| **S1** [IMP] `main` sin proteger: la política de rama no basta para un secreto irreversible | Opción (a), elegida por Tomás: revisor obligatorio (Tomás) en `release`, `prevent_self_review: false`, con `PUT` y comprobación de `protection_rules`. El paso C repite la comprobación antes de `gh secret set`. Coste (un clic por run) y cómo aprobar. Regla: ningún agente aprueba. Opción de quitar el *bypass* de administradores | Decisión 2; Lo que hace Tomás A, C y E.2; Impacto; Marcha atrás; CA6; paso 7 (AGENTS.md, ADR-0004) |
| **S2** [IMP] El secreto quedaba al alcance de todo el build de Gradle, y el descarte de `apksigner` era falso | Separación en `build-unsigned` (Gradle, sin secretos, artefacto de 1 día) y `sign` (environment, sin Gradle: descarga, SHA-256, `zipalign`, `apksigner sign --ks-pass env: --key-pass env:`, comprobación, subida). Gradle ya no firma. El paso efímero del PR recorre el mismo camino con `sign-release-apk.sh`. Razón del descarte corregida. Alineación: no verificada en AGP 9.5.3, así que siempre `zipalign -P 16 -f 4` antes de firmar y `zipalign -c` en la comprobación | Contexto (tabla); Contraste; Decisión 3-4 y 7; Contrato (Gradle, scripts, los dos workflows); Ficheros; Pasos 1-6; CA1, CA3, CA4 |
| S3 Caché de Gradle en el job que firma | Resuelto con S2: `sign` no ejecuta Gradle. `build-unsigned` (sin secretos) mantiene `cache-read-only: true` | Decisión 3; Contrato `release-apk.yml` |
| S4 Integridad del APK descargado | `verify-release-apk.sh` imprime `SHA-256 del APK` en el log y en el resumen. Tomás lo contrasta con `sha256sum` antes de instalar. Entre jobs, el SHA-256 se compara con la salida de `build-unsigned` | Decisión 3 y 8; Contrato (script y `sign`); E.3-E.4; CA6 |
| S5 Endurecer los pasos en Windows | Portapapeles (Win+V y su sincronización), carpeta bajo el perfil y fuera de OneDrive, `umask` sin efecto en NTFS, copia 1 solo con gestor con cifrado de extremo a extremo y segundo factor; además, «Intro si `keytool` pide contraseña de clave» (no verificado del informe) | Lo que hace Tomás B y D |
| S6 `.gitignore` | Añade `*.pfx` junto a `*.p12` | Ficheros; paso 2; CA9 |
| No verificado: alineación de AGP 9.5.3 | Se alinea siempre; el log del PR lo dirá | Contraste; Verificación |
| No verificado: `release-apk.yml` solo tras el merge | Se mantiene declarado. CA6 queda tras el merge, y #5 se cierra a mano (P-b) | Verificación; CA6; Preguntas |

Decisiones de Tomás recogidas en esta revisión: **S1 = (a)**; **P-a** confirmada (`CN=Lector KC`); **P-b**: `Refs #5`
y cierre a mano tras CA6. P-c se queda como no verificada.

---

## Desviaciones de la implementación (documenter, 2026-12-17)

Mandó el diff. Lo que difiere del Contrato, todo menor, según el informe del implementer:

- Paso efímero de `android.yml`: las dos pruebas en negativo llevan `GITHUB_STEP_SUMMARY=''`; el `trap` borra también
  el `.idsig` que genera `apksigner`; si falta un motivo esperado se imprime el log de la prueba antes del `::error::`;
  el autotest comprueba los dos motivos en un `for`.
- `verify-release-apk.sh`: imprime una línea final `Resultado: …`; si `keytool -exportcert` falla cuenta como
  `FALLO certificado`; si `aapt2` no lee el APK cuenta como `FALLO debuggable`; comprueba también `java` en el PATH.
- `sign-release-apk.sh`: comprueba `java` y que existan el APK y el keystore (`exit 2`); el temporal de `mktemp` no
  lleva extensión `.apk`.
- Los scripts quedan en `100644` (se invocan con `bash <script>`).
- Resuelto el «no verificado» de la alineación: en el run de la rama, `Alineación de la salida de AGP: sí`.
- El patrón `pass:` de «Verificación» casa con `-storepass:env`, forma exigida por el propio Contrato; se comprobó con
  un patrón que excluye `:env`.
- La cabecera de comentarios de `android.yml` no se tocó; el paso nuevo se documenta en `AGENTS.md`.
- Pasada de seguridad `impl`: SECURE, con tres menores. M1: la comprobación compara con el keystore recibido, no con
  una huella fija (ver ADR-0004). M2: el resumen del run de un PR lleva el bloque «Comprobación del APK release» con
  datos del keystore efímero. M3: `release-apk.yml` solo se revisó (actionlint/shellcheck), no se ejecutó.
