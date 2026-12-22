# ADR-0004 — APK release no depurable, firmado fuera de Gradle en un job con aprobación manual

- **Estado:** Aceptada (enmendada por [ADR-0011](0011-version-publicacion-y-licencias.md), #10: ver el final)
- **Fecha:** 2026-12-17
- **Tarea:** #5 (parte de #1)
- **Decide:** Tomás

## Contexto
Con la cuenta real de Kia solo se usa un APK no depurable (P9 = a, decidida en #1): el APK debug es `debuggable` y con
acceso ADB se puede ejecutar código en el proceso y usar la clave del Keystore (ADR-0003). El repo es público, `main`
no está protegida y la credencial de `gh`/git que la escribe es la misma que usan los agentes. No hay emulador ni local
con JDK 17 o Android SDK: todo se compila y se comprueba en Actions. La clave de firma es irrecuperable: sin ella no se
puede actualizar la app instalada.

## Decisión
- `buildTypes.release` lleva `isDebuggable = false` y **sale sin firmar**: Gradle no sabe nada de la firma
  (sin `signingConfigs` ni variables `KIA_RELEASE_*`).
- Workflow aparte `APK release firmado` (`.github/workflows/release-apk.yml`), solo en `push` a `main` y
  `workflow_dispatch`, nunca en `pull_request`, con dos jobs:
  - `build-unsigned`: sin secretos, `./gradlew assembleRelease`, sube el artefacto intermedio
    `kia-connect-release-unsigned` (1 día) y publica su SHA-256 como salida del job.
  - `sign`: sin Gradle. Con `environment: release` (política de rama `main` y **revisor obligatorio: Tomás**, S1 = a).
    Comprueba el SHA-256 del APK descargado, lo alinea con `zipalign`, lo firma con `apksigner sign` (contraseña solo
    por `env:`), lo comprueba con `verify-release-apk.sh` y sube `kia-connect-release-apk` (30 días).
- Scripts en `.github/scripts/`: `sign-release-apk.sh` y `verify-release-apk.sh`. La comprobación exige firma v2 o v3
  válida, un único firmante, certificado igual al del keystore, ausencia de `application-debuggable` (`aapt2`) y
  alineación. Imprime el SHA-256 del certificado y del APK en el log y en el resumen del run.
- El job `build` de `android.yml` recorre el mismo camino en cada PR con un keystore efímero creado en el runner
  (RSA 2048, 1 día, borrado al terminar), sin subir nada, y comprueba en negativo que la comprobación rechaza un APK sin
  firmar y el APK debug.
- Keystore PKCS12, RSA 4096, `SHA256withRSA`, 10.000 días, alias `kiaconnect-release`, una contraseña, subject
  `CN=Lector KC`. Dos secretos **del environment** `release`: `KIA_RELEASE_KEYSTORE_BASE64` y
  `KIA_RELEASE_STORE_PASSWORD`. Los crea Tomás; ningún agente.
- **R8 apagado** en release (`isMinifyEnabled = false`, `isShrinkResources = false`).
- **Ningún agente aprueba un despliegue del environment `release`**, ni por la web ni por la API. Comparten la
  credencial de Tomás, así que es una regla y no una barrera técnica; cada aprobación queda registrada en GitHub.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Firmar con `apksigner` en un job aparte, sin Gradle, con environment y revisor** | La clave solo la ven código de la imagen del runner y dos scripts del repo; no la ve AGP, ni plugins ni dependencias (sin `verification-metadata.xml`) ni la caché de Gradle; un push directo a `main` no llega al secreto sin un clic de Tomás | Un clic de aprobación por cada run en `main`; el job `sign` solo se ve en verde tras el merge |
| Firmar dentro de Gradle con `signingConfigs` y variables de entorno | Menos piezas | Todo el build ve el secreto. El motivo que se dio para descartar `apksigner` (contraseña en argumentos) era falso: acepta `--ks-pass env:` — descartada |
| Un job más en `android.yml` | Un solo workflow | Comparte disparadores con los PR; si faltan secretos pone en rojo el workflow de referencia — descartada |
| Secretos de repositorio | Más simples | Llegan a cualquier rama con un workflow modificado — descartada |
| Environment solo con política de rama (S1 = b) | Sin clics | `main` sin proteger: un push directo cambiaría el workflow y llegaría al secreto — descartada por Tomás |
| Activar R8 ahora | APK más pequeño y rápido | Sin emulador un fallo de R8 solo aparece en el móvil, y los tests JVM corren sobre `debug`; #6 traerá la red, donde más reglas *keep* hacen falta; con el código público la ofuscación no aporta — descartada |
| `applicationIdSuffix = ".debug"` | Separa debug y release | Haría fácil usar el debug con la cuenta real; con el mismo `applicationId` la firma distinta impide instalar el debug encima del release — descartada |

## Consecuencias
- La clave es de Tomás. **Perderla (o su contraseña) obliga a desinstalar** la app (se pierden sesión y datos locales) e
  instalar con una clave nueva. GitHub no sirve de copia: un secreto no se puede volver a leer. La copia de seguridad la
  hace Tomás (pasos en el plan, apartado D).
- Cada push a `main` deja `sign` en espera; el siguiente push cancela el pendiente (`concurrency`). Se aprueba en la
  página del run: **Review deployments** → `release` → **Approve and deploy**. Solo se aprueban runs de commits
  reconocidos.
- Riesgo que queda: un `build-unsigned` comprometido produciría un APK malicioso que `sign` firmaría. La clave no se
  expone y un compromiso así tendría el mismo efecto en cualquier diseño.
- `verify-release-apk.sh` comprueba contra el keystore que recibe, no contra una huella fija (hallazgo M1 de la pasada
  de seguridad `impl`, menor): si alguien cambiase los secretos del environment, el run saldría en verde con otro
  certificado. Mitigación: la huella se imprime y Tomás la contrasta con la de su keystore antes de instalar; fijar la
  huella pública esperada queda como endurecimiento posible.
- Sin R8, se pierden tamaño y rendimiento de Compose; es aceptable para una app personal. Activarlo es una issue aparte
  con prueba en dispositivo.
- Hasta #10, `versionCode = 1`. Que Android acepta reinstalar encima un APK con el mismo `versionCode` y la misma firma quedó confirmado en
  Q-T9, Q-T20 y Q-T30.
- Revisar la decisión si `main` pasa a estar protegida (el revisor podría relajarse), si hay más de una persona que
  mergee, o si se publican Releases (#10).

## Qué está verificado y qué no
- **Verificado en CI** (run de `APK Android` sobre la rama, con keystore efímero): `assembleRelease` sin firmar; firma con
  `apksigner` verificada con v2 y v3, un firmante y certificado igual al del keystore; `aapt2` sin `application-debuggable`;
  alineación; rechazo de un APK sin firmar (`FALLO firma`) y del APK debug (`FALLO debuggable`, `FALLO certificado`); sin
  artefactos `kia-connect-release-*` en el run de la rama. La salida de AGP 9.5.3 ya viene alineada; `zipalign` previo se
  mantiene por contrato.
- **No verificado antes del merge**: el job `sign` con la clave real y el environment (el workflow no está en `main`, así
  que `workflow_dispatch` no puede lanzarlo; revisado con actionlint y shellcheck, no ejecutado); que `apksigner` lea el
  PKCS12 que cree el JRE 8 de Tomás; la instalación y apertura en el móvil. Se verifican después del merge (plan, apartado
  E) y #5 se cierra a mano al sacar el primer run con la clave real y huella coincidente.

Detalle operativo (creación del environment, keystore, secretos, copia y verificación posterior):
[`docs/superpowers/plans/2026-12-17-5-apk-release-firmado.md`](../superpowers/plans/2026-12-17-5-apk-release-firmado.md),
apartado «Lo que hace Tomás».

## Enmienda (#10, 2026-12-22; ver [ADR-0011](0011-version-publicacion-y-licencias.md))
- **Verificado después del merge:** el job `sign` firma en `main` con la clave real, y la huella del certificado del APK es la del keystore (último
  comprobado: [run 51107114338](https://github.com/techtsantana/kia-connect-android/actions/runs/51107114338), sobre `bd72efd`). El APK se instala y se abre en un móvil (Q-T1).
- **Desde 0.1.0 el `versionCode` sigue la fórmula de ADR-0011.** Ya no se puede volver a un APK anterior sin desinstalar.
- **La revisión que se pedía «si se publican Releases» está hecha:** la firma no cambia, la release no lleva APK y la huella esperada queda escrita en
  [`publicar-version.md`](../publicar-version.md) (hueco M1).
