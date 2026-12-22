# ADR-0009 — Diseño v2: motor 3D Filament con modelo propio, solo `arm64-v8a` y marca de arranque

- **Estado:** Aceptada (enmendada por [ADR-0010](0010-acabado-del-coche-3d.md), #30: ver el final)
- **Fecha:** 2026-12-21
- **Tarea:** #27 · un solo PR (`feat/27-diseno-v2`, `Closes #27`)
- **Decide:** Tomás (P1 motor 3D real, P2 estilo completo, P3 un PR, P4 solo `arm64-v8a`, P5 modelo propio, P6 MIT, P7 marca de arranque)

## Contexto
Tras Q-T21 el diseño de [ADR-0008](0008-interfaz-tema-iconos-navegacion-graficas.md) «funciona» pero a Tomás le parece muy
básico: quiere un coche en 3D, algo moderno y una escala coherente (cifras enormes junto a textos diminutos). Restricciones:
sin tests de UI ni emulador en CI ([ADR-0006](0006-ui-viewmodel-y-vehiculo-elegido.md)), `INTERNET` como único permiso y
solo para OkHttp, R8 apagado, el APK lo firma un solo job ([ADR-0004](0004-firma-del-apk-release.md)), Inicio admite capturas
(S5 de ADR-0008) y cada petición cuenta ([ADR-0005](0005-presupuesto-de-peticiones.md)): el rediseño no añade ninguna.

## Decisión
- **Motor 3D**: `com.google.android.filament:filament-android` y `gltfio-android`, **1.82.0** (Apache-2.0), fijados en
  `gradle/libs.versions.toml`, solo OpenGL ES 3.0. Todo el código de Filament vive en **un fichero**, `ui/home/CarScene.kt`,
  dentro de un `TextureView` (queda en la ventana, lo que debería dejarlo bajo `FLAG_SECURE`; **no verificado en el móvil hasta Q-T27**, H4), con render bajo demanda y el motor creado y destruido
  con Inicio. Sin `filament-utils`, sin SceneView.
- **Modelo propio**: `app/src/main/res/raw/car_v1.glb`, generado por `tools/car-model/generate_car_glb.py` (Python con solo
  biblioteca estándar, determinista; la CI lo regenera y compara byte a byte). Un nodo y un material por pieza (las 15 de
  `CarPart` y las decorativas), sin imágenes, texturas ni `uri`. Obra original, MIT, cotas inventadas, sin rasgos de marca.
- **Solo `arm64-v8a`** (`abiFilters`) y nativas comprimidas (`useLegacyPackaging = true`): APK release de prueba de
  13,9 MB (hoy 10,83 MB). Los móviles de 32 bits no pueden instalarla.
- **Alternativa 2D y marca de arranque**: la silueta 2D de ADR-0008 (`CarDiagramView`) pasa a ser la alternativa cuando no hay
  GLES 3.0, el móvil es de poca RAM, el arranque del motor falla o el arranque anterior no terminó. Esto último se sabe por un
  fichero vacío, `car3d_pending`, en `Context.noBackupFilesDir`: se crea antes de arrancar el motor, se borra después de
  `engine.flushAndWait()` en el primer frame con el modelo, o después de `engine.destroy()` si el motor se cierra sin fallos, y desde Ajustes («Volver a probar el coche en 3D»). Un fallo nativo no se puede capturar; sin la
  marca, la app se cerraría cada vez que se abre Inicio hasta reinstalar.
- **Estilo y escala** (sin cambio de arquitectura): `AppLayout` (clase de ancho y columnas continuas según el ancho disponible
  real), `Typography` propia con la fuente Outfit local, fondo en degradado y tarjetas de cristal sin desenfoque, anillos de
  combustible y 12 V, y animaciones solo en Inicio, nada infinito, respetando «Quitar animaciones».
- **Fuente**: `res/font/outfit_variable.ttf` (OFL-1.1, SHA-256 fijado en `UiRulesTest.fontIsPinnedLocal`), sin fuentes
  descargables. Su tabla `name` contiene en UTF-16BE tres `https://` y dos `www.`: `noBrowser` solo lee `res/` como UTF-8 y no
  las ve, pero están en el APK; no son enlaces que la app abra.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Filament directo + modelo propio** | Motor PBR real, sombras y reflejos; sin cliente de red; versión actual; una pieza = un material, así el estado se pinta cambiando el material | Código nativo de terceros que no se puede probar en CI; aspecto de maqueta pulida, no de render de catálogo; un activo generado que mantener |
| Silueta 3D dibujada en `Canvas` (revisión 1 del plan) | Sin dependencias ni nativas; todo probable en JVM | Tomás eligió un motor 3D real (P1) — descartada |
| SceneView 2.3.0 | Envoltorio Compose del motor | Trae Filament 1.56.0, `fuel`/`fuel-android` (cliente HTTP, contrario a «sin red fuera de OkHttp»), Compose 1.7.8 y `fragment-ktx` — descartada |
| `filament-utils-android` | `ModelViewer`, cargadores KTX | +0,96 MB y `kotlinx-coroutines-android`; la cámara orbital y la luz caben en ~100 líneas probadas en JVM — descartada |
| `SurfaceView` | Mejor rendimiento de composición | Capa aparte: exigiría `SurfaceView.setSecure`, y se dibuja por encima de Compose, mal dentro de un `verticalScroll` — descartada |
| Khronos `ToyCar` (CC0) | Más detalle y texturas | 5,4 MB, 108 936 triángulos, una sola malla (sin piezas que se iluminen) y aspecto de juguete — descartada (P5) |
| Kenney «Car Kit», Poly Haven | Licencia CC0 | Sin descarga fijable (formulario) o sin turismo — descartadas |
| Editar con script un glTF de terceros | Aprovecha un modelo existente | Los CC0 encontrados no tienen las piezas separables; cortar la malla es frágil y no se puede revisar sin Blender — descartada |
| Dos ABI (`arm64-v8a` + `armeabi-v7a`) | Instala en móviles de 32 bits | ≈ 16,5-17 MB y el doble de código nativo de terceros; Tomás eligió solo 64 bits (P4); que su móvil lo sea se comprueba en el paso 0 de Q-T27 — descartada |
| *Splits* por ABI o App Bundle | APK más pequeño por dispositivo | El workflow de firma espera un solo APK (ADR-0004) — descartada |
| Sin marca de arranque | Ningún fichero nuevo | Un fallo nativo cerraría la app cada vez que se abre Inicio hasta reinstalar — descartada (P7) |

## Consecuencias
- **Código nativo que solo se prueba en dispositivo (Q-T27).** Sin emulador ni tests instrumentados en CI, que Filament
  arranque y pinte, el aspecto, el giro, `FLAG_SECURE` con `TextureView` en la miniatura de recientes (H4), el ciclo de vida del
  motor (H5) y las regresiones de una release de hace una semana (H6) no están verificados. La marca de arranque limita el daño
  de un fallo nativo durante el arranque a «una vez, y luego la silueta 2D».
- **Qué garantiza exactamente la marca.** Se crea antes de `Filament.init()` (si no se puede crear, el motor no arranca) y solo se
  borra en dos sitios, ambos **después de que el hilo del driver haya ejecutado lo enviado**: tras `engine.flushAndWait()` en el
  primer frame con el modelo, o tras `engine.destroy()` en un cierre sin fallos (la marca se quita aunque no llegara a pintarse
  ningún frame, para no apagar el 3D sin motivo); más el gesto «Volver a probar» de Ajustes. Un cierre nativo al arrancar el
  motor, cargar el modelo o ejecutar el primer frame deja la marca puesta. **Riesgo residual:** un fallo en un frame posterior
  (al girar, al cambiar de tema) o dentro de `destroy()` tras haber borrado la marca en el primer frame pasa con la marca ya
  borrada y se repetiría en cada entrada a Inicio. Lo vigila `UiRulesTest.carSceneMarkClearedAfterDriver`: solo dos
  `CarSceneGuard.clear(` en `CarScene.kt`, cada uno justo tras `engine.flushAndWait()` y `engine.destroy()`, y fuera solo
  `SettingsScreen.kt`.
- **Segundo fichero sin cifrar de la app**, tras `request_limits` ([ADR-0005](0005-presupuesto-de-peticiones.md)): `car3d_pending`,
  vacío, en `noBackupFilesDir` (fuera del backup, que además está desactivado). No lleva datos del coche ni de la cuenta, solo
  se crea, consulta y borra (`UiRulesTest.carSceneGuardOnlyMarks`), y no hace falta borrarlo en `logout()`. Además, el
  controlador gráfico puede guardar su caché de *shaders* en el directorio privado de la app: sin datos del coche ni de la
  cuenta, y fuera del backup.
- **Cadena de suministro**: las huellas SHA-256 de los dos AAR se comprueban en `android.yml` y en `release-apk.yml` **antes de
  subir cualquier APK** (`.github/scripts/verify-filament-aars.sh`); las nativas del APK, contra una lista cerrada de ABI y
  cuatro `.so` (`verify-native-libs.sh`); el grafo `releaseRuntimeClasspath` se sube a los informes y solo ganó los dos AAR. No
  hay `verification-metadata.xml` (sigue en «Todavía no existe»).
- **Riesgo residual aceptado: bibliotecas C empaquetadas dentro de `libfilament-jni.so` y `libgltfio-jni.so`**, sin versión
  Maven propia, que **OSV no cubre** por coordenadas (OSV da `{}` para los dos AAR 1.82.0, pero eso no mira su interior):
  `stb_image` **2.20** (versión antigua; con fallos de memoria públicos en versiones posteriores a esa), cgltf **1.15**, Draco
  **1.5.7** y meshoptimizer **0.18**, además de basisu y libwebp. La superficie está acotada: el parser solo recibe
  `R.raw.car_v1` (una sola llamada a `createAsset(`, `openRawResource(` solo con ese recurso), el modelo no tiene imágenes,
  texturas ni `uri` (`CarModelGlbTest`), así que `stb_image` no se alcanza. Tabla completa, con versión y commit, en
  `THIRD_PARTY_NOTICES.md`; la suficiencia legal la valida una persona (H7).
- **Más fácil**: una escala coherente (nada por debajo de 12 sp, columnas según el ancho real), un coche que se gira y señala las
  piezas con aviso, y un modelo reproducible desde un script de pocas dependencias.
- **Más difícil o atado**: +≈ 3 MB de APK y 20-40 MB nativos con Inicio abierto (estimado, no medido); mantener el script del
  modelo; no instalable en 32 bits; la lint avisa de `ChromeOsAbiSupport` (aceptado).
- **Enmiendas**: a ADR-0008 (la silueta de `CarDiagramView` pasa de pieza principal a alternativa; el resto, sin cambios) y a
  ADR-0001 (primeras dependencias nativas propias).
- **Revisar si**: Q-T27 muestra un cierre al abrir Inicio, calor con Inicio quieto o `FLAG_SECURE` roto en la miniatura; si
  Filament 1.82.0 resulta tener regresiones en OpenGL ES (se fijaría 1.81.2 en otro PR); o si Tomás cambia a un móvil de 32 bits.

## Enmienda (#30, 2026-12-22)
[ADR-0010](0010-acabado-del-coche-3d.md) cambia el acabado del coche: modelo nuevo (con otros límites de tamaño), luz de estudio calculada
por código, sin sombras dinámicas, y pieza sin dato en gris opaco en vez de translúcida. Siguen en pie el motor, `CarScene.kt` como único
fichero con Filament, el modelo propio sin imágenes ni `uri`, solo `arm64-v8a`, la marca de arranque con su riesgo residual y las
comprobaciones de la cadena de suministro. El APK release de prueba pasa a 14 156 183 B.

## Actualización (#10, 2026-12-22)
- **Confirmado en un móvil real:** Filament arranca, pinta el coche y se puede girar (Q-T27), y el aspecto nuevo se dio por bueno, con respuesta global (Q-T30).
- **Sin verificar:** el calor con Inicio quieto, las fugas al entrar y salir de Inicio (H5) y la miniatura de recientes (H4).
- **Componentes de las nativas (H7):** el inventario se rehízo en #10 y se amplió con código que faltaba; está en `THIRD_PARTY_NOTICES.md`. Hay que repetirlo al subir
  Filament ([ADR-0011](0011-version-publicacion-y-licencias.md)).
