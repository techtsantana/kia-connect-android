# kia-connect-android
App Android (Kotlin) de solo lectura para ver todos los datos de un Kia a través de la API de Kia Connect (Europa)

**Estado: esqueleto.** Hoy la app solo muestra una pantalla placeholder («Aún sin conectar»): no hace
peticiones de red, no guarda datos y no pide permisos. Ya existen, sin conectar a la interfaz, el código que interpreta las respuestas de la API (lista de vehículos y estado CCS2), probado con fixtures sintéticas, y el almacén cifrado para credenciales y tokens (AES-256-GCM, clave en Android Keystore; [ADR-0003](docs/adr/0003-almacen-de-secretos.md)), probado en JVM pero aún no en dispositivo. Proyecto personal, **sin afiliación con Kia**; usa una
API no oficial.

## Compilar y probar

No hace falta Android Studio ni el SDK en local: el APK se compila en GitHub Actions (workflow
`APK Android`, `.github/workflows/android.yml`) en cada PR y en cada push a `main`. Ejecuta
`./gradlew testDebugUnitTest lintDebug assembleDebug`.

Para descargar el APK debug: Actions → ejecución del workflow → *Artifacts* → `kia-connect-debug-apk`
(se conserva 14 días). **Instala solo APK de `main` o de ramas del propio repo, nunca de PR de forks.**

Para compilar en un equipo propio: JDK 17 y Android SDK con la plataforma `android-37.1` (`compileSdk` 37.1;
`targetSdk` 36, `minSdk` 26, es decir Android 8.0 o superior). Detalle de versiones, CI y reglas del
proyecto en [`AGENTS.md`](AGENTS.md); por qué este stack, en
[`docs/adr/0001-stack-y-build.md`](docs/adr/0001-stack-y-build.md).

## Licencia

MIT, ver `LICENSE`.
