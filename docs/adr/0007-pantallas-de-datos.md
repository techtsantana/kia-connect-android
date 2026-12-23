# ADR-0007 — Pantallas de datos: secciones de `Home`, peticiones por gesto, vista en crudo redactada y excepción `geo:`

- **Estado:** Aceptada
- **Fecha:** 2026-12-19
- **Tarea:** #9 (parte de #1). El PR lleva `Refs #9`; Tomás cierra la issue tras la prueba real (Q-T9).
- **Decide:** Tomás (`FLAG_SECURE` por sección, vista en crudo sin interruptor, cierre de la issue)

## Contexto
Primera lectura de datos del coche (estado, ubicación, viajes, estadísticas, lectura forzada). Son datos personales
(posición, hábitos de conducción, VIN) en un repo público, sin tests de UI de Compose ni emulador (ADR-0006), y cada
petición cuenta contra el presupuesto de [ADR-0005](0005-presupuesto-de-peticiones.md).

## Decisión
- **Secciones dentro de la ruta `Home`**, no rutas nuevas: `HomeSection` (`OVERVIEW`, `STATUS`, `LOCATION`, `TRIPS`,
  `STATS`, `RAW`, `SETTINGS`) viaja en `Screen.section`. Un solo `VehicleDataViewModel` por visita a `Home` (dueño de
  `RouteScopes`): lo leído sigue ahí al cambiar de sección y muere al salir de `Home`.
- **Peticiones solo por gesto**: arrancar o llegar a `Home` no pide nada. Abrir una sección por primera vez en la visita
  hace **una** petición (Estado, Ubicación, mes en curso de Viajes, 30 días de Estadísticas); volver no la repite
  (para eso, «Actualizar»); un día, otro mes o «Desde siempre» se piden al tocarlos. «Datos en crudo» y «Ajustes» no piden
  nada a Kia. Un error no se reintenta solo.
- **Lectura forzada** solo con el estado ya leído en la visita y CCS2. El diálogo (`ForceRefreshDialog`, comprobación
  previa pura `ForcePreview`) muestra el coste, el cupo de forzadas y la 12 V con su antigüedad; `VehicleReader` sigue
  decidiendo de verdad. Cierra el pendiente de #7.
- **Vista en crudo siempre redactada, sin interruptor «Mostrar sin redactar»** (QT9-2). `core/RawJsonRedactor` (Kotlin
  puro) redacta subárboles de ubicación y dirección, valores por palabra de la clave y por forma del valor (también
  dentro de un texto). Solo el texto ya redactado llega al estado de la UI (`VehicleDataViewModel.rawEntries`); lo
  vigila `UiRulesTest.rawOnlyThroughRedactor`. No es seleccionable y no hay botón de copiar.
- **`FLAG_SECURE` en `RAW`, `LOCATION`, `TRIPS` y `STATS`** (QT9-1 = (a)): amplía QT8-2 de ADR-0006. `OVERVIEW`,
  `STATUS` y `SETTINGS` admiten capturas.
- **Excepción `geo:`**: «Abrir en mapas» (`ui/home/MapsLauncher.kt`, el único fichero con `startActivity(`, `Intent(` y
  `Uri.parse(`) abre `geo:<lat>,<lon>?q=<lat>,<lon>` construido por `GeoUri.of` con números, sin etiqueta, destinatario,
  extras ni selector forzado, y sin `<queries>`. Si no hay app de mapas, se avisa. Lo fija `UiRulesTest.mapsLauncherOnlyGeo`.
- **La UI deja de ver `reader` y `budget`**: `AppGateway` gana ocho métodos (`cachedStatus`, `forceRefresh`,
  `parkLocation`, `monthTrips`, `dayTrips`, `drivingHistory`, `budgetStatus`, `setDailyLimit`) y ambos pasan a `private`
  en `AppContainer` (`WiringRulesTest.coreIsNotExposed`).
- Sin dependencias, permisos ni almacenamiento nuevos: los datos del coche siguen solo en memoria (cambia en #38, ver la enmienda).

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Secciones en `Home` + un ViewModel de datos por visita** | `FLAG_SECURE` por sección se decide en `AppViewModel` y se prueba en JVM; la vista en crudo ve lo leído sin repetir | Más estado en un ViewModel |
| Una ruta por sección | Simple | `RouteScopes` vaciaría el store en cada cambio y la vista en crudo se quedaría sin datos — descartada |
| Pestañas con el estado en el composable | Poco código | `FLAG_SECURE` no se decidiría en `AppViewModel` ni se probaría en JVM — descartada |
| Navigation Compose | Estándar | Descartada en ADR-0006 |
| Vista en crudo con interruptor «Mostrar sin redactar» | Útil para depurar | Un VIN o coordenadas a un toque, en un repo y unos informes públicos — descartada por Tomás |
| Mapa embebido o coordenadas solo en texto | Sin intent implícito | Dependencia y terceros, o sin botón útil — descartadas; se elige `geo:` |
| **`geo:` con excepción con nombre a `noBrowser`** | Respeta la app de mapas del usuario, sin geocodificación propia | La posición sale hacia esa app por gesto del usuario; la pantalla lo avisa |

## Consecuencias
- Los datos del coche viven lo que dura la visita a `Home`; cambiar de vehículo o cerrar sesión los borra. Desde #38,
  cuatro de ellos pueden quedar guardados (ver la enmienda).
- La regla `noBrowser` tiene una excepción única, revisada y con lista blanca (`MapsLauncher.kt`).
- Dos `catch` revisados fuera de la lista de `AGENTS.md`: `RuntimeException` en `RawJsonRedactor.toRedactedText` y
  `ActivityNotFoundException` en `MapsLauncher`; ninguno guarda ni imprime la excepción.
- **Límites conocidos del redactor** (pasada `impl` de seguridad, menores y abiertos): las claves del JSON no se redactan;
  un par de coordenadas con espacio o con menos de 4 decimales pasa; `EMAIL_SHAPE` sin límite de longitud; la redacción
  corre en el hilo principal. Lo cubren `FLAG_SECURE`, que no se pueda copiar y Q-T9.
- Reglas sobre fuentes menores abiertas: `rawOnlyThroughRedactor` se salta con una desestructuración, y
  `coreIsNotExposed` no ve un alias público con otro nombre.
- **No verificado en dispositivo:** `FLAG_SECURE` en las cuatro secciones (también al cambiar de sección en la misma
  Activity y la miniatura de recientes), `geo:` con una app real, el `Slider` del tope, TalkBack y letra al 200 %.
  **No verificado contra Kia:** toda lectura (formatos de viajes y estadísticas, unidades, `tripinfo`/`drvhistory` en
  ICE/HEV; H1-H3 de #7). Procedimiento: Q-T9 en el [plan de #9](../superpowers/plans/2026-12-19-9-pantallas-datos.md).
- Revisar si el uso real pide más caché en memoria, o si hay que copiar la vista en crudo (hoy fuera de alcance).

## Enmienda (#21, 2026-12-21; ver [ADR-0008](0008-interfaz-tema-iconos-navegacion-graficas.md))
La decisión sigue en pie; cambia la forma de moverse y el papel de `OVERVIEW`:
- **`OVERVIEW` pasa de menú a panel del coche** (cifras, silueta y tarjetas) con un botón «Leer estado». Sigue sin pedir nada
  al abrirse; el botón hace la misma petición que abrir «Estado». Inicio admite capturas y solo muestra el estado
  (`UiRulesTest.overviewShowsOnlyStatus`).
- **Las secciones se alcanzan con una barra inferior** (Inicio, Ubicación, Viajes, Ajustes), no con botones en Inicio.
  `STATUS` es el detalle de Inicio, `STATS` un segmento de Viajes y `RAW` un botón de Ajustes.
- **Atrás** vuelve a la sección padre (`RAW` → `SETTINGS`; las demás → `OVERVIEW`).
- `FLAG_SECURE` sin cambios (`RAW`, `LOCATION`, `TRIPS`, `STATS`). Consecuencia nueva y aceptada: la miniatura de recientes de
  Inicio muestra el estado tras leerlo.

## Enmienda (#10, 2026-12-22; ver [ADR-0011](0011-version-publicacion-y-licencias.md))
- **Sección nueva `LICENSES`** («Acerca de y licencias»), que se abre desde Ajustes. No hace peticiones, admite capturas porque no enseña datos del
  coche, y Atrás vuelve a `SETTINGS`.
- **Confirmado en Q-T9 (2026-12-20):** ubicación, viajes, estadísticas y vista en crudo se leen bien contra Kia, y las capturas solo salieron de «Estado».
- **Sin verificar:** las miniaturas de recientes, TalkBack, la letra al 200 % y las unidades de viajes y consumos.

## Enmienda (#36, 2026-12-22; ver [ADR-0012](0012-rutas-del-estado-y-ficha-del-coche.md))
- **Sección nueva `UNUSED_FIELDS`** («Campos sin interpretar»), que se abre desde Ajustes: nombres de campo filtrados, sin valores. No hace peticiones, Atrás vuelve a
  `SETTINGS` y **lleva `FLAG_SECURE`**, que ahora cubre cinco secciones.
- La vista en crudo no cambia: sigue sin redactar las claves. El filtro de nombres solo vale para la sección nueva.

## Enmienda (#37, 2026-12-23)
Decide Tomás. Las reglas de petición por gesto, caché de la visita y ventana segura siguen igual; se aplican a dos cosas nuevas de «Viajes»:
- **Comparar con el mes anterior es un gesto más**: un botón que dice su coste. Hace 1 petición, o ninguna si ese mes ya está leído en la visita; al abrir «Viajes» no se pide.
  Mientras compara no se puede cambiar de mes, abrir un día ni actualizar el mes. La diferencia sale de la media por día natural, no de los totales, que engañan con un mes a medias.
- **El viaje más largo sale solo de los días abiertos en la visita**, y la tarjeta dice cuántos son. Kia no lo da en el resumen del mes, y cada día cuesta 1 petición.

| Opción | A favor | En contra |
|---|---|---|
| **Solo los días abiertos** | Ninguna petición añadida | Casi nunca es el del mes entero; hay que decirlo |
| Botón que lea los días que faltan | Daría el del mes | De 1 a 31 peticiones seguidas, con la cuota de Kia sin verificar ([ADR-0005](0005-presupuesto-de-peticiones.md)): riesgo de límite o de bloqueo de la cuenta — descartada por Tomás |

- **Sin verificar:** todo en un móvil (Q-T37) y las unidades. Revisar la opción descartada solo si se llega a conocer la cuota de Kia, con plan nuevo.

Fórmulas y límites: «Viajes y consumo (#37)» de [`AGENTS.md`](../../AGENTS.md) y [plan de #37](../superpowers/plans/2026-12-22-37-viajes-consumo.md).

## Enmienda (#38, 2026-12-23; ver [ADR-0013](0013-historial-cifrado-de-lecturas.md))
- **Cambia «solo en memoria»:** si el usuario lo acepta, quedan cifrados en el móvil el combustible, la autonomía, los kilómetros y la 12 V de la última lectura de cada día. El resto
  del estado, la ubicación, los viajes y las estadísticas siguen solo en memoria.
- **Sección nueva `HISTORY`** («Evolución»), desde Inicio o Ajustes: no hace peticiones, Atrás vuelve a `OVERVIEW` y lleva `FLAG_SECURE`, que ahora cubre seis secciones.
- «Forzar lectura» sigue exigiendo el estado leído en la visita: un dato guardado no vale.
