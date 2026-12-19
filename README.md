# kia-connect-android
App Android (Kotlin) de solo lectura para ver todos los datos de un Kia a través de la API de Kia Connect (Europa)

**Estado: primeras pantallas.** La app permite importar el [perfil de firma](docs/perfil-de-firma.md) (desde un fichero o el portapapeles), iniciar sesión, elegir el vehículo y ver una pantalla de inicio provisional que **todavía no muestra datos del coche** (llegan en #9). Nada de esto se ha probado aún contra Kia ni en un dispositivo; su único permiso es `INTERNET`. Arrancar la app no hace peticiones: solo las hacen el login y la lista de vehículos, cuando el usuario actúa ([ADR-0006](docs/adr/0006-ui-viewmodel-y-vehiculo-elegido.md)). Detrás están el login en Kia Connect Europa con renovación del token ([ADR-0002](docs/adr/0002-region-y-secretos-de-kia.md); **aún no se ha probado contra Kia**), el código que interpreta las respuestas de la API (lista de vehículos y estado CCS2), probado con fixtures sintéticas, la lectura de estado, ubicación, viajes y estadísticas con un presupuesto local de peticiones al día (100 por defecto, de 50 a 150; [ADR-0005](docs/adr/0005-presupuesto-de-peticiones.md); **aún no se ha probado contra Kia**), y el almacén cifrado para credenciales y tokens (AES-256-GCM, clave en Android Keystore; [ADR-0003](docs/adr/0003-almacen-de-secretos.md)), probado en JVM pero aún no en dispositivo. Proyecto personal, **sin afiliación con Kia**; usa una
API no oficial.

## Compilar y probar

No hace falta Android Studio ni el SDK en local: el APK se compila en GitHub Actions (workflow
`APK Android`, `.github/workflows/android.yml`) en cada PR y en cada push a `main`. Ejecuta
`./gradlew testDebugUnitTest lintDebug assembleDebug`.

Para descargar el APK debug: Actions → ejecución del workflow → *Artifacts* → `kia-connect-debug-apk`
(se conserva 14 días). **Instala solo APK de `main` o de ramas del propio repo, nunca de PR de forks.** El debug es
solo para pruebas **sin la cuenta real de Kia**.

### APK release (para usar con la cuenta real)

El workflow `APK release firmado` (`.github/workflows/release-apk.yml`) genera un APK no depurable firmado con la clave
del propietario del repo, solo en `main`. El job de firma espera la aprobación del propietario, así que sin la clave y
esa aprobación nadie más obtiene este APK ([ADR-0004](docs/adr/0004-firma-del-apk-release.md)).

1. Descarga el artefacto `kia-connect-release-apk` (30 días) de un run de `APK release firmado` sobre `main`:
   `gh run download <id> -R techtsantana/kia-connect-android -n kia-connect-release-apk`.
2. Calcula `sha256sum app-release.apk` y compara con `SHA-256 del APK` del resumen del run. En el mismo resumen,
   `SHA-256 del certificado del keystore` debe ser la huella (sin `:`, en minúsculas) de tu keystore. Si no coinciden,
   no lo instales.
3. Desinstala antes el APK debug si lo tenías: la firma es distinta y Android no deja instalar uno sobre el otro.

Los pasos para crear la clave, el environment `release` y los secretos, y su copia de seguridad, están en el
[plan de #5](docs/superpowers/plans/2026-12-17-5-apk-release-firmado.md), apartado «Lo que hace Tomás». **Perder la
clave obliga a desinstalar la app.** Hasta el primer run con la clave real (verificación posterior al merge) este
camino no está probado de extremo a extremo.

Para compilar en un equipo propio: JDK 17 y Android SDK con la plataforma `android-37.1` (`compileSdk` 37.1;
`targetSdk` 36, `minSdk` 26, es decir Android 8.0 o superior). Detalle de versiones, CI y reglas del
proyecto en [`AGENTS.md`](AGENTS.md); por qué este stack, en
[`docs/adr/0001-stack-y-build.md`](docs/adr/0001-stack-y-build.md).

## Primera prueba con la cuenta real

Pendiente (la hace el propietario tras el merge, con el APK release y nunca con el debug). El procedimiento, los
mensajes de error y qué anotar están en la sección «Primera prueba con la cuenta real (Q-T1)» del
[plan de #8](docs/superpowers/plans/2026-12-19-8-pantallas-login.md). El perfil de firma se importa con «Abrir fichero…»
y el fichero no debe estar nunca en el repo.

## Licencia

MIT, ver `LICENSE`.
