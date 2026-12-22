# ADR-0012 — Lista única de rutas del estado, nombres sin interpretar filtrados y ficha del coche con año y fecha de alta

- **Estado:** Aceptada
- **Fecha:** 2026-12-22
- **Tarea:** #36
- **Decide:** Tomás (qué guarda la ficha)

## Contexto
La lectura de estado trae más de lo que la app enseñaba, y no había forma de saber qué campos manda un coche que la app no usa. Las rutas que leía el
mapper estaban escritas como texto en dos sitios. La lista de vehículos trae además año y fecha de alta (visto en una muestra pública de Hyundai Europa, sin verificar en Kia), que [ADR-0006](0006-ui-viewmodel-y-vehiculo-elegido.md)
dejó fuera de lo guardado; como con un coche elegido no se pide esa lista, sin guardarlos no se verían al reabrir la app. Límites: sin peticiones
nuevas, sin inventar significados y sin que un dato personal salga disfrazado de nombre de campo.

## Decisión
- **`StatusPath` es la única lista de rutas del estado** (89). Los accesores de `Ccs2StatusMapper` solo aceptan ese tipo, y `StatusPathTest` vigila los atajos.
- **«Campos sin interpretar» enseña nombres, nunca valores.** Se calculan en `core/` al leer el estado, y a la interfaz solo llegan los nombres, cuántos se ocultan y
  si la lista está cortada. Un nombre sale solo si todas sus palabras están en una lista cerrada de 231 (`FieldVocabulary`), con una cifra como mucho; el resto se cuenta.
- **Esa pantalla lleva `FLAG_SECURE`**, porque la lista describe el equipamiento del coche, y no deja seleccionar, copiar ni compartir.
- **La ficha guarda el año del modelo y la fecha de alta, sin hora**, dentro de `SELECTED_VEHICLE` (cifrado, formato v2). **El color queda fuera**: en esa muestra solo
  llega un código sin tabla. Se ve en Ajustes, que admite capturas.
- **Un código sin tabla se enseña como «código N»**, sin aviso ni color y fuera de Inicio, con una nota fija: no sirve para saber si el coche está frenado, inmovilizado o apagado.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Lista tipada (`enum`)** | Leer una ruta de fuera no compila | Una entrada más por cada campo nuevo |
| Registrar las rutas al leerlas | Automático | Depende de qué ramas se ejecuten y no impide un atajo — descartada |
| **Filtrar por palabras conocidas** | Lo desconocido se oculta por defecto | Un campo con una palabra nueva no enseña su nombre, solo suma |
| Filtrar por la forma del nombre | Enseña casi todo | Ninguna forma separa un nombre propio de uno de campo — descartada |
| Reutilizar `RawJsonRedactor` | Ya existe | Redacta valores, no claves — descartada |
| **Ficha con año y fecha** | Se ve sin peticiones | Algo más del coche en disco |
| Ficha también con el color | Un dato más | Hasta donde se sabe, es un código que no dice nada — descartada por Tomás |
| No guardar nada, o pedir la lista para rellenarla | Menos en disco | No se vería al reabrir, o costaría una petición automática — descartadas |

## Consecuencias
- Un campo nuevo se añade a `StatusPath` y desaparece solo de «Campos sin interpretar».
- **Riesgo residual del filtro, aceptado:** pasa una clave hecha solo con palabras conocidas y una cifra como mucho, como `SunMon` o `Mon7`. Una combinación así también puede
  coincidir con un nombre corto de modelo. No enseña valores, y la pantalla está protegida.
- Los nombres recibidos no se publican en issues, PR ni documentos: solo si hay y cuántos.
- Año y fecha no identifican el coche por sí solos, pero junto al nombre ya guardado acotan cuál es. Los borran «Cerrar sesión», «Cambiar de vehículo» y entrar con otro usuario.
- Una ficha v1 se sigue leyendo y sale como «no guardada» hasta volver a elegir el coche (1 petición). **Un APK anterior no lee la v2**: pide elegir el coche
  otra vez, sin perder la sesión.
- **Sin verificar:** todo en un móvil y contra Kia (Q-T36): qué campos llegan, si la lista trae año y fecha, qué significan los códigos y los niveles de ventanilla en
  Europa. Que la fecha sea la del alta en el servicio, y no la de matriculación, es una deducción.
- **Revisar si** aparece una tabla fiable de los códigos, o si se quiere guardar algo más del coche.

Detalle, fuentes y desviaciones: [plan de #36](../superpowers/plans/2026-12-22-36-estado-completo.md). Reglas y huecos de las pruebas: `AGENTS.md`, «Estado completo (#36)».
