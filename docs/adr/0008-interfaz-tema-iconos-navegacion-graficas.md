# ADR-0008 — Interfaz: tema propio, iconos locales, barra inferior, Inicio con botón y gráficas en `Canvas`

- **Estado:** Aceptada
- **Fecha:** 2026-12-21
- **Tarea:** #21. Dos PR: el A (`feat/21-interfaz`, `Refs #21`) cubre tema, iconos, Inicio y barra inferior; el B
  (`feat/21-graficas`, `Closes #21`) añade las gráficas (hecho; sus desviaciones están en el plan).
- **Decide:** Tomás (diseño propio, sin mapa, «Leer estado», tema del sistema, 12 V sin umbral propio, dos PR)

## Contexto
Q-T9 acabó con «falta una interfaz gráfica más cuidada». El repo es público, no hay tests de UI de Compose (ADR-0006),
R8 está apagado, cada petición cuenta contra el presupuesto ([ADR-0005](0005-presupuesto-de-peticiones.md)) y Tomás no
quiere nada de la app oficial ni de la marca Kia. Inicio admite capturas (QT9-1, [ADR-0007](0007-pantallas-de-datos.md)).

## Decisión
- **Tema propio fijo, según el ajuste del sistema** (`ui/theme/AppColors.kt`, `Theme.kt`): oscuro o claro con
  `isSystemInDarkTheme()`, sin colores dinámicos ni preferencia guardada. Los niveles de estado (`StatusLevel`: `OK`,
  `WARNING`, `PROBLEM`, `INFO`, `UNKNOWN`) llevan siempre texto e icono además del color. `AppColorsTest` mide el contraste
  WCAG: texto ≥ 4,5:1 en las dos paletas.
- **Iconos locales**: 25 vectores (24 desde #27, que quitó `ic_range`) de Material Symbols (Apache-2.0) en `res/drawable/ic_*.xml`, copiados de un commit fijado,
  sin `android:tint` y con comentario de origen. Licencia y tabla en `THIRD_PARTY_NOTICES.md`. Sin dependencia nueva.
  `UiRulesTest.iconsAreLocalVectors` exige comentario de origen, solo `<vector>` y `<path>` y ningún `android:tint`. No busca URL: eso lo cubre `noBrowser` sobre todo `res/`.
- **Barra inferior** con cuatro pestañas (Inicio, Ubicación, Viajes, Ajustes) sobre el `HomeSection` actual
  (`HomeNavigationBar.kt`, `AppViewModel.HomeTab`): sin Navigation Compose ni rutas nuevas. «Estado» es el detalle de
  Inicio; Estadísticas, un segmento «Viajes | Estadísticas»; «Datos en crudo», un botón de Ajustes. Atrás vuelve a la sección
  padre (Crudo → Ajustes; otra → Inicio). `SECURE_SECTIONS` no cambia, y **no hay transiciones animadas entre secciones**
  (`UiRulesTest.noAnimatedSectionTransitions`): con una, la marca de ventana segura se quitaría antes de que dejara de verse
  el contenido protegido.
- **Inicio como panel, con botón «Leer estado»** (QT21-1): cifras grandes, silueta cenital propia en `Canvas` (15 piezas,
  `CarDiagram`) y seis tarjetas (`DashboardFormat`). Abrir la app o Inicio no pide nada; «Leer estado» hace la misma
  petición que abrir «Estado» (1; 3 si hay que renovar la sesión) y dos toques seguidos hacen una. Sin estado leído, todo es
  `UNKNOWN`. Inicio solo lee el estado tipado, no ubicación, viajes ni crudo (`UiRulesTest.overviewShowsOnlyStatus`). La 12 V
  solo pasa a «Problema» con los avisos del propio coche (QT21-3).
- **Gráficas de barras propias en `Canvas`** *(PR B, hecho)*: viajes por día, distancia por viaje, y consumo y distancia por
  día en Estadísticas, con datos ya leídos en la visita (sin peticiones) y un formateador puro (`ChartFormat`) con resumen
  textual para TalkBack. Sus modelos no imprimen valores: `Bar.toString` = `Bar(<redactado>)`. Código: `ui/home/ChartFormat.kt`
  (puro) y `ui/home/BarChart.kt` (Compose). Ubicación pasa a una tarjeta con `ic_map`.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Tema fijo, según el sistema** | Identidad propia, contraste garantizado y medible; sin almacenamiento | Sin interruptor propio |
| Colores dinámicos (Material You) | Sin diseño de paleta | Depende del fondo de pantalla; no se puede garantizar el contraste de los estados — descartada |
| Interruptor claro/oscuro en Ajustes | Control del usuario | Exige un fichero nuevo (`request_limits` no admite más, ADR-0005) — descartada; issue aparte si se pide |
| **Material Symbols copiados** | 24 vectores de 1-3 KB (25 al decidir), sin dependencia | Licencia Apache-2.0 que atribuir; «Licencias» (#10) debe incluirlos |
| `material-icons-extended` | Catálogo completo | 35,7 MB de AAR sin R8, congelado en 1.7.8 — descartada |
| `material-icons-core` | Ligera | Le faltan los iconos del coche — descartada |
| Iconos dibujados a mano | Sin licencia | Más trabajo, peor calidad — descartada |
| **Barra sobre `HomeSection`** | Reutiliza `RouteScopes` y `secureWindow` por sección, probado en JVM | `HomeSection` y pestañas son dos conceptos a mantener alineados (`homeTabOfEverySection`) |
| Navigation Compose / rutas por pestaña | Estándar | `RouteScopes` vaciaría el ViewModel de la visita en cada cambio (ADR-0006, ADR-0007) — descartada |
| **Inicio con «Leer estado»** | Mantiene «peticiones solo por gesto»; menos riesgo de `RateLimited` | Un toque más |
| Inicio que carga solo | Panel con datos al abrir | 1 petición por apertura (3 con renovación) y cambia ADR-0007 — descartada por Tomás |
| **`Canvas` propio para gráficas** | Sin dependencias ni cadena de suministro | Código sin test de UI; solo se prueba a mano (Q-T21) |
| Librería de gráficas | Menos código | Dependencia por unas barras — descartada |
| Mapa en Inicio | Se ve dónde está el coche | Terceros y coordenadas en una sección que admite capturas — descartada por Tomás; sigue «Abrir en mapas» (`geo:`) |

## Consecuencias
- **Capturas de Inicio (S5, aceptada):** tras «Leer estado», la miniatura de recientes y las capturas de Inicio muestran el
  estado (combustible, odómetro, cierres abiertos). Es el mismo dato que «Estado» ya mostraba sin protección (QT9-1), pero
  Inicio es donde aterriza la app. Antes de leer no hay datos del coche en memoria ni en la miniatura. Ubicación, Viajes,
  Estadísticas y Crudo siguen protegidas.
- 25 ficheros Apache-2.0 en `res/`: la pantalla «Licencias» de #10 debe incluirlos.
- La silueta, las tarjetas, la barra y las gráficas no tienen test de UI: se prueban por sus formateadores puros y
  por reglas sobre fuentes, y lo visual queda para Q-T21.
- Lint: el aviso nuevo `ConfigurationScreenWidthHeight` (`DashboardScreen.kt`); el `UnusedResources` de `ic_map` desapareció con el PR B.
- Huecos menores de las reglas nuevas (pasada `impl`): `noAnimatedSectionTransitions` no cubre `HorizontalPager`, `NavHost`,
  `updateTransition` ni `SharedTransitionLayout`; `iconsAreLocalVectors` solo recorre `res/drawable/ic_*.xml` y no mira otros atributos que `android:tint`.
- Revisar si aparece el interruptor de tema (habría que guardar una preferencia, y eso es otra decisión) o si Q-T21 muestra
  fallos que solo se vean en dispositivo (entonces, tests de UI, ADR-0006).
- **No verificado en dispositivo** (Q-T21): aspecto de los dos temas y destello al arrancar, silueta, gráficas (dibujo, solape de
  etiquetas con 31 barras, letra al 200 %, TalkBack sobre el `Canvas`), tarjeta de Ubicación, barra con los gestos del
  sistema, TalkBack, letra al 200 %, `FLAG_SECURE` al cambiar de pestaña y miniaturas de recientes.
- Fuera de aquí: órdenes remotas (#23) y lectura forzada sin CCS2 (#24).

## Enmienda (#27, 2026-12-21; ver [ADR-0009](0009-diseno-v2-motor-3d-filament.md))
La decisión sigue en pie salvo el coche de Inicio: **la silueta cenital 2D en `Canvas` (`CarDiagramView`) pasa de pieza principal
a vista alternativa**, que se usa cuando no hay GLES 3.0, el móvil es de poca RAM, falla el motor o la marca de arranque indica
que el arranque anterior no terminó. La vista principal es el coche en 3D con Filament. El resto (tema fijo, iconos, barra
inferior, gráficas, `FLAG_SECURE` y S5) no cambia; el tema gana degradado, cristal y tipografía propia.
