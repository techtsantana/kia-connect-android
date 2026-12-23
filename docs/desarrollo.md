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

- **Guarda la clave y su contraseña en un sitio seguro y con copia.** Sin ella no podrás actualizar: habrá que desinstalar, y se pierden la sesión, el perfil y el historial de lecturas.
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
| **Q-T36 (#36)** | **Pendiente** | «Marcha y alimentación», «Ficha del coche» y «Campos sin interpretar», instalando encima | [abajo](#q-t36-estado-completo-36) |
| **Q-T37 (#37)** | **Pendiente** | Medias, comparación entre meses, viaje más largo, reparto de la energía y «Desde siempre» por meses | [abajo](#q-t37-viajes-y-consumo-37) |
| **Q-T38 (#38)** | **Pendiente** | Historial de lecturas: pregunta, aviso en Inicio, «Evolución», apagar y borrar | [abajo](#q-t38-historial-de-lecturas-38) |

**Sin verificar en un móvil:** la lectura forzada, la renovación de la sesión, el móvil bloqueado, el borrado del portapapeles, TalkBack, la letra al
200 %, las miniaturas de apps recientes y el calor con Inicio abierto.

### Q-T36: estado completo (#36)

**Pendiente, sin resultados.** Cuesta 2 peticiones; normalmente 4 si hay que renovar la sesión, y más si Kia rechaza el token. Con el APK release de `main`, instalado encima y sin «Forzar lectura». Valen
las reglas de «Pruebas reales» de [`AGENTS.md`](../AGENTS.md): un paso cada vez, y parar ante un código de límite.

| Paso | Qué se hace y qué tiene que salir | Peticiones |
|---|---|---|
| 1 | Abrir la app: sigue en el mismo coche, sin pedir la lista | 0 |
| 2 | Ajustes → «Ficha del coche»: dice que todavía no está guardada | 0 |
| 3 | «Cambiar de vehículo» y elegir el mismo: la tarjeta ya tiene filas | 1 |
| 4 | «Estado»: «Marcha y alimentación» con su nota, y las filas nuevas de Clima. Lo que el coche no manda sale en «No disponible en este coche» | 1 |
| 5 | Ajustes → «Campos sin interpretar»: solo nombres, ningún valor. Contar cuántos hay y, aparte, los ocultos. Atrás vuelve a Ajustes | 0 |
| 6 | Cambiar el tema del móvil y volver a mirar los pasos 4 y 5 | 0 |

**En la issue solo se anota** «bien» o «mal», el paso y la pantalla, y si hay campos sin interpretar y cuántos. **Nunca sus nombres**, ni valores, ni códigos.

Aunque salga bien, quedará sin verificar qué significan los códigos, si los niveles de ventanilla son iguales en Europa y la miniatura de apps recientes de la pantalla nueva.

### Q-T37: viajes y consumo (#37)

**Pendiente, sin resultados.** Cuesta 5 peticiones; normalmente 7 si hay que renovar la sesión, y más si Kia rechaza el token. Con el APK release de `main`, instalado encima y sin «Forzar lectura». Valen
las reglas de «Pruebas reales» de [`AGENTS.md`](../AGENTS.md): un paso cada vez, y parar ante un código de límite.

Se puede hacer justo después de Q-T36, sin cerrar la app: «Estado» ya estará leído y el paso 4 no cuesta nada. Al revés sale más caro: Q-T36 cambia de vehículo, y eso olvida lo leído. Hace falta que el mes
en curso tenga viajes; si no, las tarjetas de los pasos 1 a 3 no salen.

| Paso | Qué se hace y qué tiene que salir | Peticiones |
|---|---|---|
| 1 | «Viajes»: «Medias de lo que va de mes», y la tarjeta «Viaje más largo» sin datos, que pide abrir un día | 1 |
| 2 | «Comparar con el mes anterior»: dice por qué día va el mes y compara medias por día. En los seis primeros días del mes sale «pocos días para comparar». Si el mes anterior no tiene viajes, lo dice | 1 |
| 3 | Con «‹», ir al mes anterior y volver: no se pide nada. La comparación se cierra y su botón dice que no gasta peticiones; tocarlo otra vez | 0 |
| 4 | Inicio → «Leer estado» | 1 |
| 5 | «Viajes» y abrir un día con viajes: el viaje más largo dice «1 de N», o solo «de todos los viajes» si era el único | 1 |
| 6 | «Estadísticas»: el consumo medio de combustible (en un eléctrico no sale), y el reparto o el texto que explica por qué no se calcula | 1 |
| 7 | Cambiar el tema del móvil y volver a mirar los pasos 3, 5 y 6. En Ajustes, «En esta visita» cuadra con lo gastado | 0 |

Opcional, 1 petición más: «Desde siempre» tiene que salir por meses.

**En la issue solo se anota** «bien» o «mal», el paso y la pantalla. **Ni cifras, ni qué datos manda el coche.**

Aunque salga bien, quedará sin verificar en qué unidades llegan los datos, qué son los periodos 1 y 2 y si el reparto es correcto en otros tipos de motor.

### Q-T38: historial de lecturas (#38)

**Pendiente, sin resultados.** Cuesta 2 peticiones; normalmente 4 si hay que renovar la sesión, y más si Kia rechaza el token. Con el APK release de `main`, instalado encima y sin «Forzar lectura». Valen
las reglas de «Pruebas reales» de [`AGENTS.md`](../AGENTS.md): un paso cada vez, y parar ante un código de límite. Antes del paso 4, pausar la copia de fotos en la nube.

Hacerla después de Q-T36, que cambia de vehículo y borraría el historial. Si la pregunta de Inicio sale durante otra prueba, dejarla sin contestar. Empezar con la app cerrada del todo.

| Paso | Qué se hace y qué tiene que salir | Peticiones |
|---|---|---|
| 1 | Abrir la app: sigue la sesión y sale «¿Guardar un historial en este móvil?». Tocar «Guardar historial»: la pregunta desaparece | 0 |
| 2 | «Leer estado» y luego «Actualizar». En Ajustes, «1 día guardado» (2 si el dato del coche cambia de día entre las dos; 0 si el coche no manda la hora del dato). Con «0 días guardados», parar aquí y anotar «paso 2, sin días guardados»: no repetir la lectura | 2 |
| 3 | Cerrar la app del todo, poner el modo avión y abrirla: Inicio dice que hay un dato guardado y de hace cuánto, sin ningún valor; anillos y coche, sin lectura. No tocar «Leer estado» | 0 |
| 4 | «Ver evolución»: el último dato, las gráficas de «31 días» y «12 meses» con sus huecos, y, si solo hay un día guardado, el aviso de que para los kilómetros hace falta más de una lectura. Mirarlo en los dos temas. Probar una captura: no debe dejar; si sale, borrarla y anotar «mal» | 0 |
| 5 | Ajustes → apagar el interruptor → «Apagar»: Inicio ya no dice nada del dato guardado. Volver a activarlo y «Borrar historial»: «0 días guardados». Quitar el modo avión | 0 |

Al terminar, el historial queda activado y vacío.

**En la issue solo se anota** «bien» o «mal», el paso y la pantalla. **Ni cifras, ni fechas, ni qué datos manda el coche.**

Aunque salga bien, quedará sin verificar en un móvil: el borrado al cerrar sesión o entrar con otro usuario (obliga a importar el perfil y gasta unas 15 peticiones), la caducidad y el reloj mal
puesto (habría que cambiar la fecha), y las gráficas con muchas lecturas. Su lógica solo tiene pruebas automáticas.
