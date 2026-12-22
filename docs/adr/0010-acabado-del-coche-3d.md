# ADR-0010 — Acabado del coche en 3D: modelo propio de SUV genérico, estudio por código y pintura blanca

- **Estado:** Aceptada
- **Fecha:** 2026-12-22
- **Tarea:** #30 · un solo PR (`feat/30-coche-3d`, `Closes #30`). Enmienda a [ADR-0009](0009-diseno-v2-motor-3d-filament.md)
- **Decide:** Tomás (estilo «de estudio», forma, pintura blanca y aspecto antes de leer)

## Contexto
En Q-T27 el coche de ADR-0009 funcionó, pero parecía una maqueta: sin reflejos, translúcido hasta leer el estado, con forma de berlina
sencilla, sombras que nada recibía y tone mapping sin fijar. Siguen en pie las restricciones de ADR-0009: 15 piezas con estado, un
material por pieza, `.glb` sin imágenes ni `uri`, Filament solo en `CarScene.kt` y nada visual comprobable en CI.

## Decisión
- **Modelo propio nuevo**, del mismo script determinista: SUV compacto genérico; no representa ningún modelo real. Cotas redondas e
  inventadas, y una lista de rasgos de marca prohibidos en [`tools/car-model/README.md`](../../tools/car-model/README.md).
- **Estudio de luz calculado en Kotlin puro** (`CarEnvironment.kt`): cubemap de reflejos y armónicos. Se calcula una vez por
  tema y proceso; la textura y la luz se crean con cada motor. Tone mapping `PBRNeutral`, exposición fija y MSAA 4×. Oclusión y sombra de contacto van en el modelo; no hay sombras dinámicas.
- **Pintura blanca** en los dos temas. Una pieza con aviso lleva tinte, brillo y marcador, nunca solo color.
- **Sin dato, gris opaco** en vez de translúcido, y solo cuando ya hay una lectura.
- **Antes de leer, el coche se ve blanco y normal.** Riesgo aceptado por Tomás: puede parecer un coche en buen estado. La mitigación es
  un rótulo de texto justo encima, mientras no haya lectura (`DashboardFormat.carNotice`), sin marcadores ni verde.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Modelo propio y estudio por código** | Piezas separadas por construcción, licencia propia, todo revisable en el diff, sin dependencias | Un script largo que mantener; aspecto de estudio sencillo, no de catálogo |
| Modelo de terceros CC0 o CC-BY | Más detalle | Los encontrados en #27 no separan las piezas; texturas (y con ellas `stb_image` en uso), más peso y riesgo de parecerse a un coche real — descartada. No se buscaron otros nuevos |
| Entorno en KTX | Iluminación más rica | Pide `filament-utils` u otro fichero en `raw/`, y relajar reglas — descartada |
| Sombras dinámicas y SSAO | Sombra real | gltfio no trae un material que solo reciba sombra; coste en cada frame — descartada |
| Cristal con transmisión | Más realista | Refracción en pantalla, cara y dudosa con la vista translúcida — descartada |
| «Sin dato» translúcido, como en ADR-0009 | Ya estaba | El coche se veía hueco — descartada |
| Coche gris antes de leer | No sugiere ningún estado | Tomás eligió el blanco — descartada |
| Color elegible en Ajustes | Al gusto | Otra preferencia en disco sin cifrar — descartada |

## Consecuencias
- **Límites nuevos del modelo:** 1 MiB, 40 000 triángulos y 30 nodos (antes 400 KB y 20 000). El actual usa 1 025 860 B, 36 736 y 30: no
  cabe otro nodo y quedan 22 716 B.
- APK release de prueba de 14 156 183 B, 282 624 más que el mismo APK de `main` (13 873 559 B). Ninguna dependencia, permiso ni nativa nueva.
- Cambiar la luz es cambiar constantes con nombre, con pruebas en JVM. Pero la intensidad, la orientación, el quemado y el rendimiento
  **solo se validan en un móvil**. Q-T30 (2026-12-22) dio por bueno el aspecto, con una respuesta global; el calor con Inicio quieto, la
  letra al 200 % y TalkBack siguen sin verificar.
- **El rótulo es parte de la decisión:** quitarlo deja el riesgo sin cubrir. Lo vigilan `UiRulesTest.unreadCarHasNotice` y
  `DashboardFormatTest.carNoticeOnlyWithoutReading`.
- La marca de arranque y su riesgo residual siguen como en ADR-0009.
- Que el modelo no se parezca a ningún diseño registrado es una valoración legal que hace una persona.
- **Revisar si** aparece la luz invertida, el blanco quemado, calor, un parón al abrir Inicio o que el coche sin leer confunde a pesar del rótulo.

Detalle, medidas, desviaciones y Q-T30: [plan de #30](../superpowers/plans/2026-12-22-30-coche-3d.md).
