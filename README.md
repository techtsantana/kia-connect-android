# kia-connect-android
App Android (Kotlin) de solo lectura para ver todos los datos de un Kia a través de la API de Kia Connect (Europa)

**Estado: pantallas de datos; la lectura funciona en parte.** La app permite importar el [perfil de firma](docs/perfil-de-firma.md) (desde un fichero o el portapapeles), iniciar sesión, elegir el vehículo y, con él elegido, ver el estado, la ubicación (con «Abrir en mapas»), los viajes, las estadísticas, una vista en crudo siempre redactada, «Forzar lectura» y el tope diario de peticiones. Desde #21 (PR A) la interfaz es propia, con tema oscuro o claro según el del móvil, una pantalla de Inicio con la silueta del coche y tarjetas por bloque, y una barra inferior (Inicio, Ubicación, Viajes, Ajustes); en Inicio, «Leer estado» hace la misma petición que abrir «Estado», y Viajes y Estadísticas muestran gráficas de barras propias (PR B; [ADR-0008](docs/adr/0008-interfaz-tema-iconos-navegacion-graficas.md)). Los iconos son de Material Symbols (Apache-2.0, ver `THIRD_PARTY_NOTICES.md`). Desde #27 la interfaz se rediseña (escala por ancho disponible, fuente Outfit, tarjetas de cristal, anillos de combustible y 12 V) y Inicio muestra el **coche en 3D** con el motor Filament y un modelo propio, con la silueta plana como alternativa ([ADR-0009](docs/adr/0009-diseno-v2-motor-3d-filament.md)); por el motor, el APK solo lleva `arm64-v8a` y **no se instala en móviles de 32 bits**. Desde #29, combustible, autonomía y batería de 12 V llevan un color por escalones, de rojo a verde y siempre con su texto, con límites elegidos por el propietario (#33) (el de la 12 V es orientativo; bajo el anillo sale el escalón también cuando el coche avisa de combustible bajo, y con un problema, «Problema»), y se corrige el texto negro del modo oscuro. Desde #30, el coche en 3D es un SUV compacto genérico, blanco, con reflejos de estudio; no representa ningún modelo real, y mientras no se lee el estado un rótulo avisa de que el dibujo no lleva datos ([ADR-0010](docs/adr/0010-acabado-del-coche-3d.md)). **Visto en un móvil real (Q-T21 y Q-T27, 2026-12-21):** la interfaz nueva, los anillos y el coche en 3D, que se puede girar; **Q-T29 y Q-T30 (2026-12-22)** dieron por bueno lo de #29 y #30, sin comprobar letra al 200 %, TalkBack ni calor. Su único permiso es `INTERNET`. Arrancar la app no hace peticiones: solo las hacen el login, la lista de vehículos y cada sección de datos cuando el usuario la abre ([ADR-0006](docs/adr/0006-ui-viewmodel-y-vehiculo-elegido.md), [ADR-0007](docs/adr/0007-pantallas-de-datos.md)). La ubicación, los viajes, las estadísticas y la vista en crudo están protegidas contra capturas de pantalla (Q-T9 confirmó que las capturas solo salieron de «Estado»). **Probado en un móvil real (Q-T1, 2026-12-19):** importar el perfil, el login, la lista de vehículos y reabrir la app sin carga. **Probado con el coche real (Q-T9, 2026-12-20):** la lectura de «Estado» (combustible, autonomía total, odómetro, cierres, luces, 12 V, clima y avisos); lo que el coche no envía se muestra en «No disponible en este coche» (#20, comprobado en Q-T20). Ubicación, viajes, estadísticas y vista en crudo salieron bien, y las capturas de pantalla solo salieron de «Estado», como se esperaba ([resultado de Q-T9](https://github.com/techtsantana/kia-connect-android/issues/9#issuecomment-7888755140)). La lectura forzada no la admite este coche. Detrás están el login en Kia Connect Europa con renovación del token ([ADR-0002](docs/adr/0002-region-y-secretos-de-kia.md); login confirmado en Q-T1, renovación sin probar), el código que interpreta las respuestas de la API (lista de vehículos y estado CCS2), probado con fixtures sintéticas, la lectura de estado, ubicación, viajes y estadísticas con un presupuesto local de peticiones al día (100 por defecto, de 50 a 150; [ADR-0005](docs/adr/0005-presupuesto-de-peticiones.md); las lecturas, solo en parte contra Kia), y el almacén cifrado para credenciales y tokens (AES-256-GCM, clave en Android Keystore; [ADR-0003](docs/adr/0003-almacen-de-secretos.md)), confirmado en dispositivo en Q-T1. Proyecto personal, **sin afiliación con Kia**; usa una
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
clave obliga a desinstalar la app.** La compilación, la firma con esa clave y las comprobaciones del APK pasaron
en `main` en el [run 51085987094](https://github.com/techtsantana/kia-connect-android/actions/runs/51085987094).

El modelo del coche (`app/src/main/res/raw/car_v1.glb`) se regenera con `python tools/car-model/generate_car_glb.py --out <ruta>` (ver `tools/car-model/README.md`); la CI comprueba que el fichero del repo coincide byte a byte.

Para compilar en un equipo propio: JDK 17 y Android SDK con la plataforma `android-37.1` (`compileSdk` 37.1;
`targetSdk` 36, `minSdk` 26, es decir Android 8.0 o superior). Detalle de versiones, CI y reglas del
proyecto en [`AGENTS.md`](AGENTS.md); por qué este stack, en
[`docs/adr/0001-stack-y-build.md`](docs/adr/0001-stack-y-build.md).

## Pruebas con la cuenta real

- **Q-T1 (login y lista de vehículos): hecha el 2026-12-19 y superada**, con el APK release de `main`. Procedimiento en el
  [plan de #8](docs/superpowers/plans/2026-12-19-8-pantallas-login.md). El perfil de firma se importa con «Abrir fichero…»
  y el fichero no debe estar nunca en el repo.
- **Q-T9 (primera lectura de datos): hecha el 2026-12-20.** Se leyó la mayor parte de «Estado»; lo que este coche no manda se trata en #20. La hizo el propietario tras el merge de #9, con el APK release (nunca el
  debug) instalado encima del anterior, sin desinstalar. Procedimiento, coste por paso y mensajes de error en la sección
  «Prueba real de #9 (Q-T9)» del [plan de #9](docs/superpowers/plans/2026-12-19-9-pantallas-datos.md).
- **Q-T20 (cobertura de «Estado» según el coche): hecha el 2026-12-21**, todo correcto ([resultado en #20](https://github.com/techtsantana/kia-connect-android/issues/20#issuecomment-7907310570)); las claves que manda el coche no se anotaron y siguen sin verificar. Con el APK release de `main` tras el merge de #20, instalado encima.
  Un solo intento de login, sin «Forzar lectura» y sin subir capturas a la issue. Procedimiento en el
  [plan de #20](docs/superpowers/plans/2026-12-20-20-cobertura-estado.md).
- **Q-T21 (interfaz nueva): hecha el 2026-12-21** ([resultado en #21](https://github.com/techtsantana/kia-connect-android/issues/21#issuecomment-7917071445)): instalada y se ve; el resto de pasos no se anotó.
  Procedimiento en el [plan de #21](docs/superpowers/plans/2026-12-21-21-interfaz.md).
- **Q-T27 (rediseño v2 y coche en 3D): hecha el 2026-12-21** ([resultado en #27](https://github.com/techtsantana/kia-connect-android/issues/27#issuecomment-7926896265)): el coche en 3D, los anillos y las tarjetas
  se ven y el coche se puede girar; en modo oscuro había textos en negro, que corrige #29. El resto no se anotó. Procedimiento en
  el [plan de #27](docs/superpowers/plans/2026-12-21-27-diseno-v2.md).
- **Q-T29 (contraste y escalones de color): hecha el 2026-12-22**, todo bien en conjunto ([resultado en #29](https://github.com/techtsantana/kia-connect-android/issues/29#issuecomment-7957381120)); letra al 200 %, TalkBack y la
  barra de peticiones siguen sin comprobar. Dio lugar a los límites de #33. Procedimiento en el [plan de #29](docs/superpowers/plans/2026-12-21-29-mejoras-v3.md).
- **Q-T30 (coche en 3D nuevo): hecha el 2026-12-22**, todo bien en conjunto ([resultado en #30](https://github.com/techtsantana/kia-connect-android/issues/30#issuecomment-7957380598)); letra al 200 %, TalkBack, miniaturas de
  recientes y calor siguen sin comprobar. Procedimiento en el [plan de #30](docs/superpowers/plans/2026-12-22-30-coche-3d.md).

## Licencia

MIT, ver `LICENSE`. Componentes de terceros (Filament, Outfit, Material Symbols, hyundai_kia_connect_api) en `THIRD_PARTY_NOTICES.md`.
