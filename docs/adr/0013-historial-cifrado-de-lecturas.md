# ADR-0013 — Historial cifrado de lecturas en el móvil, solo si se acepta

- **Estado:** Aceptada
- **Fecha:** 2026-12-23
- **Tarea:** #38
- **Decide:** Tomás (que lo haya, preguntar antes de guardar y no enseñar valores en Inicio)

## Contexto
Hasta aquí, los datos del coche vivían solo en memoria: al cerrar la app no quedaba nada, y ver la evolución o el último dato sin conexión era imposible. Guardarlos cambia esa
regla de la v1. Los kilómetros de cada día revelan hábitos, no hay segundo plano, la hora del móvil puede estar mal y la clave del almacén puede fallar un momento.

## Decisión
- **Solo cuatro datos:** combustible, autonomía, kilómetros y 12 V, con su día. Nunca ubicación, viajes, bastidor ni JSON. Van en una entrada nueva de `SecureStore`,
  `READING_HISTORY` ([ADR-0003](0003-almacen-de-secretos.md)), y solo los guarda `ReadingRecorder`, al leer el estado.
- **Consentimiento primero:** Inicio pregunta y no se guarda nada hasta aceptar, tampoco una lectura ya pedida. Se apaga y se borra en Ajustes.
- **Una lectura por día, la última, que sustituye entera a la anterior.** Si no trae un dato que la anterior sí traía, ese dato se pierde. La hora solo se guarda en la más reciente.
- **Un año, en dos tiempos:** lo de más de 365 días deja de verse al abrir la app y se borra al abrirla **otro día posterior**.
- **Es de una cuenta y un coche.** Se borra con «Borrar historial», «Cambiar de vehículo», «Cerrar sesión», al entrar otro usuario o al desinstalar. Lleva una marca corta de ambos: si no
  casa, no se enseña y se borra.
- **«Evolución»**, con `FLAG_SECURE`, enseña el último dato y las gráficas. **Inicio solo dice que hay un dato guardado y de hace cuánto.** Un dato guardado nunca cuenta como leído:
  no pinta anillos ni coche y no permite «Forzar lectura».

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Entrada en `SecureStore`** | «Cerrar sesión» la borra con lo demás; cifrado y pruebas ya hechos | Renovar la sesión reescribe también unos 14 KB, como mucho |
| Fichero propio, una entrada por lectura, o Room con SQLCipher | Aísla o permite consultas | Borrados a medias, fechas a la vista o dependencia nativa nueva — descartadas |
| **Una por día, sin hora** | No forma una serie de horas y kilómetros parecida a los viajes | Se pierden las demás del día, como la de antes de repostar |
| Cada lectura con su hora | Más detalle | Ninguna pantalla lo usa — descartada |
| **Preguntar antes** | Nadie lo tiene sin saberlo | Un toque más |
| Activado desde el principio, con aviso | No se pierde ninguna lectura | Guarda antes de preguntar — descartada por Tomás |
| **Inicio solo con la antigüedad** | Mantiene S5 de [ADR-0008](0008-interfaz-tema-iconos-navegacion-graficas.md): ningún valor antes de leer | Un toque más |
| Inicio con los valores guardados | Se ven sin tocar nada | A la vista, en capturas y en la miniatura cada vez que se abre — descartada por Tomás |
| Borrar lo caducado en el acto | Más simple | Un reloj adelantado un momento borraría el historial — descartada |

## Consecuencias
- El conjunto cerrado del almacén admite estos cuatro datos y ninguno más. El formato (v1) hay que mantenerlo o migrarlo; otra versión no se lee ni se sobrescribe.
- Si en ese momento la clave no está disponible o el usuario guardado no se puede leer, la app no escribe ni borra nada por su cuenta; «Borrar historial» sí borra uno ilegible. Una entrada dañada, que no se
  puede descifrar, la quita el almacén al leerla, e Inicio vuelve a preguntar. Sin poder leer el usuario, el login tampoco sigue.
- Un APK anterior ignora la entrada: solo la borran «Cerrar sesión» o desinstalar, y no caduca.

**Riesgos conocidos, aceptados:**
- **Sin abrir la app no se borra nada**, tampoco lo de más de un año.
- **Reloj adelantado en dos días de uso:** puede borrar lecturas buenas. «Evolución» avisa antes; corregido el mismo día, no se pierde nada.
- **El mismo usuario escrito de otra forma** (una mayúscula, un espacio) cuenta como otra persona si Kia lo acepta: se borran el historial y el coche elegido, sin avisar. No se relaja la
  comparación porque no se sabe si Kia distingue mayúsculas.
- **Corte de corriente justo después de borrar:** DataStore no sincroniza el directorio, y el fichero anterior podría volver con las lecturas. Con «Cerrar sesión» no importa, porque
  también se borra la clave.
- **Kilómetros:** si el cuentakilómetros baja dentro del periodo, no hay total ni gráfica, porque no se sabe qué lectura es la mala. **Una lectura mala que no provoque una bajada no se
  detecta**: si es la primera del periodo y es baja, o la última y es alta, el total sale mal. El resumen de la gráfica advierte siempre de que puede pasar.
- **Quien tenga el móvil desbloqueado** puede abrir «Evolución».

**Sin verificar:** todo en un móvil (Q-T38, pendiente), también cuánto tarda en cifrar.

**Revisar si** se quiere exportar, tener varios coches o guardar más campos (#39).

Contrato, tabla de fallos y desviaciones: [plan de #38](../superpowers/plans/2026-12-23-38-historial.md). Reglas para el código: `AGENTS.md`, «Historial de lecturas (#38)».
