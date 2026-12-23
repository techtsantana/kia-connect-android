# Desarrollo

Actualizado: 2026-12-23

Para quien quiera compilar, cambiar o probar la app. Cómo se usa está en el [`README`](../README.md). Las capas, las reglas del código, las
versiones y lo que hace la CI están en [`AGENTS.md`](../AGENTS.md); el porqué de cada decisión, en [`docs/adr/`](adr/).

## Compilar y firmar tu propia versión

El proyecto no publica ningún APK ([ADR-0011](adr/0011-version-publicacion-y-licencias.md)): cada persona compila el suyo y lo firma con su clave.

**Qué está probado y qué no.** GitHub Actions compila y firma así en cada cambio, en Linux y con una clave de usar y tirar. **La secuencia de
abajo no se ha probado entera en un ordenador propio.** Los dos scripts piden `bash` y las herramientas de Android con nombre de Linux o macOS; en
Windows no se han probado, y lo prudente es usar WSL con el SDK de Linux.

Hace falta:

- JDK 17, `bash` y `sha256sum`.
- Android SDK con la plataforma `android-37.1` y las Build-tools 37.0.0, y `ANDROID_HOME` apuntando a él.

Son órdenes de `bash`. **Pega cada bloque por separado** y espera a que termine: los dos últimos piden la contraseña.

```bash
git clone https://github.com/techtsantana/kia-connect-android.git
cd kia-connect-android
git checkout <etiqueta>    # una de las que salen en Releases

# 1. Pruebas y APK sin firmar
./gradlew testDebugUnitTest assembleRelease
sin_firmar=$(ls app/build/outputs/apk/release/*.apk)
```

```bash
# 2. Tu clave, una sola vez y fuera del repo. keytool pide la contraseña
keytool -genkeypair -storetype PKCS12 -keystore ~/lector-kc.p12 -alias lector-kc \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Lector KC propio"
```

```bash
# 3. Firmar, comprobar e instalar encima por ADB, solo si todo ha ido bien. Las llaves hacen que el bloque se lea entero antes de pedir la contraseña,
#    que entra por una variable y nunca en la orden
{
printf 'Contraseña de la clave (no se ve al escribir): '
read -rs KIA_RELEASE_STORE_PASSWORD && export KIA_RELEASE_STORE_PASSWORD
echo
comprobado=no
bash .github/scripts/sign-release-apk.sh "$sin_firmar" ~/lector-kc.apk ~/lector-kc.p12 lector-kc \
  && bash .github/scripts/verify-release-apk.sh ~/lector-kc.apk ~/lector-kc.p12 lector-kc \
  && comprobado=si
unset KIA_RELEASE_STORE_PASSWORD
if [ "$comprobado" = si ]; then adb install -r ~/lector-kc.apk; else echo "No lo instales: la firma o la comprobación han fallado"; fi
}
```

- **Guarda la clave y su contraseña en un sitio seguro y con copia.** Sin ella no podrás actualizar: habrá que desinstalar, y se pierden la sesión y el perfil.
- **Con tu cuenta de Kia usa solo este APK, nunca el debug** (`assembleDebug`). El debug se puede depurar por ADB, y quien tenga acceso al móvil por
  esa vía podría usar la clave que cifra tus datos ([ADR-0003](adr/0003-almacen-de-secretos.md), [ADR-0004](adr/0004-firma-del-apk-release.md)).
- El debug y el release llevan firmas distintas: para pasar de uno a otro hay que desinstalar.

## Pruebas

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Es lo mismo que ejecuta el workflow `APK Android` en cada PR y en cada push a `main`, junto con más comprobaciones (permisos, componentes, módulos y sus
licencias, librerías nativas, firma de prueba y búsqueda de secretos). Un cambio de código se da por verificado con ese run en verde. No hay
emulador ni pruebas de interfaz: lo visual se mira en un móvil.

El modelo del coche en 3D sale de un script de Python sin dependencias. La CI exige que el fichero del repo sea idéntico al que genera
(detalle en [`tools/car-model/README.md`](../tools/car-model/README.md)):

```bash
python -I tools/car-model/generate_car_glb.py --check app/src/main/res/raw/car_v1.glb
```

## Cómo se cambia algo

- Todo va por Pull Request, también la documentación.
- **Nada de datos reales** en código, pruebas, issues ni capturas: ni valores del perfil de firma, ni cuentas, ni número de bastidor, ni posiciones. Las
  respuestas de ejemplo son inventadas.
- Al añadir o subir una dependencia hay que revisar su licencia: «Licencias y versión (#10)» de [`AGENTS.md`](../AGENTS.md).
- El formato del perfil de firma, sin valores, está en [`perfil-de-firma.md`](perfil-de-firma.md).
- Sacar una versión: [`publicar-version.md`](publicar-version.md).

## Pruebas en un móvil real

Las hace el propietario con un APK release firmado con su clave. Cada una tiene su procedimiento en el plan y su resultado en la issue. «Global» quiere
decir que la respuesta fue «todo bien», sin anotar cada paso.

| Prueba | Fecha | Qué confirmó | Procedimiento |
|---|---|---|---|
| Q-T1 (#8) | 2026-12-19 | Importar el perfil desde un fichero, iniciar sesión, lista de vehículos y reabrir la app | [plan de #8](superpowers/plans/2026-12-19-8-pantallas-login.md) |
| Q-T9 (#9) | 2026-12-20 | Primera lectura de datos; las capturas solo salieron de «Estado» | [plan de #9](superpowers/plans/2026-12-19-9-pantallas-datos.md) |
| Q-T20 (#20) | 2026-12-21 | Cobertura de «Estado» y contador «En esta visita». Global | [plan de #20](superpowers/plans/2026-12-20-20-cobertura-estado.md) |
| Q-T21 (#21) | 2026-12-21 | La interfaz se instala y se ve; el resto no se anotó | [plan de #21](superpowers/plans/2026-12-21-21-interfaz.md) |
| Q-T27 (#27) | 2026-12-21 | El coche en 3D, los anillos y las tarjetas se ven, y el coche gira; el resto no se anotó | [plan de #27](superpowers/plans/2026-12-21-27-diseno-v2.md) |
| Q-T29 (#29) | 2026-12-22 | Textos en modo oscuro y colores en los dos temas. Global | [plan de #29](superpowers/plans/2026-12-21-29-mejoras-v3.md) |
| Q-T30 (#30) | 2026-12-22 | Aspecto del coche nuevo y rótulo antes de leer. Global | [plan de #30](superpowers/plans/2026-12-22-30-coche-3d.md) |
| Límites de color (#33) | 2026-12-22 | Los colores nuevos. Global | [resultado en #33](https://github.com/techtsantana/kia-connect-android/issues/33#issuecomment-7958580263) |
| Q-T10 (#10) | 2026-12-22 | [«Bien»](https://github.com/techtsantana/kia-connect-android/issues/10#issuecomment-7971177274), sobre el APK firmado de `db0552b`. Global: no consta qué pasos se miraron | [plan de #10](superpowers/plans/2026-12-22-10-v0.1.0.md) |
| **Q-T43 (#43)** | **Pendiente** | Instalar encima el APK nuevo de la 0.1.0, conservar la sesión, y que Inicio y «Estado» cuadren con el motor | [abajo](#q-t43-combustible-según-el-motor-43) |

**Sin verificar en un móvil:** la lectura forzada, la renovación de la sesión, el móvil bloqueado, el borrado del portapapeles, TalkBack, la letra al
200 %, las miniaturas de apps recientes y el calor con Inicio abierto.

### Q-T43: combustible según el motor (#43)

**Pendiente, sin resultados.** Vale para cualquier motor. Cuesta 1 petición, o 3 si hay que renovar la sesión, y más si Kia rechaza el token. Con el APK
release de `main`, comprobado antes en el ordenador ([paso 3 de `publicar-version.md`](publicar-version.md#pasos)) y sin «Forzar lectura». Valen las
reglas de «Pruebas reales» de [`AGENTS.md`](../AGENTS.md).

| Paso | Qué se hace y qué tiene que salir | Peticiones |
|---|---|---|
| 0 | Borrar del móvil el fichero del APK anterior, sin desinstalar la app. Comparar en el ordenador el SHA-256 del nuevo con el del resumen del run y pasarlo con otro nombre, por ejemplo con el principio de ese SHA-256: los dos APK dicen 0.1.0 (100) | 0 |
| 1 | Instalarlo encima, **sin desinstalar**, y abrir la app: siguen la sesión y el coche. En los ajustes de Android, la fecha de actualización de la app es la de ese momento; si el móvil no la enseña, se anota | 0 |
| 2 | Ajustes → «Acerca de y licencias»: pone 0.1.0 | 0 |
| 3 | Inicio → «Leer estado»: los anillos, las cifras y los avisos cuadran con el motor que pone bajo el nombre. Lo de combustible falta solo si pone «Eléctrico» | 1 o 3 |
| 4 | Abrir «Estado»: cuadra igual | 0 |

En la issue solo se anota «bien» o «mal» y el paso. **Ni valores, ni qué anillos salen, ni qué motor es.** Un «bien» solo vale para el motor probado.
