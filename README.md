# Lector KC

App Android de **solo lectura** para ver en el móvil los datos de tu Kia que guarda Kia Connect Europa. Es un proyecto personal
**sin afiliación con Kia**: Kia no lo ha creado, aprobado ni patrocinado. Usa una API no oficial, que puede dejar de funcionar en
cualquier momento. Las marcas citadas son de sus dueños.

## Qué hace y qué no

Muestra:

- El estado del coche: combustible, autonomía, cuentakilómetros, puertas, ventanillas, luces, neumáticos, batería de 12 V, clima y avisos.
- Dónde está aparcado, con un botón para abrir la posición en tu app de mapas.
- Los viajes y las estadísticas de conducción, con gráficas.
- Los datos en crudo que devuelve Kia, con los datos sensibles tapados.

**Añadido después de la versión 0.1.0, que no lo trae**, y sin probar todavía con un coche real:

- En «Estado»: marcha y posición de la transmisión, modo de conducción, alimentación, modo de reposo, parabrisas térmico, indicador del purificador de aire, nivel
  del volante en el clima remoto y ventanillas abiertas o entreabiertas. Algunos salen como «código N», porque no se conoce qué significa cada número. **La app no
  enseña el freno de estacionamiento**: no tiene ese dato.
- En Ajustes, la «Ficha del coche»: año del modelo y fecha de alta, si Kia los da. La fecha puede ser la del alta en el servicio, no la de matriculación. Si
  elegiste el coche con una versión anterior, pulsa «Cambiar de vehículo» y elígelo otra vez para verla (1 petición).
- En Ajustes, «Campos sin interpretar»: los nombres de los campos que manda el coche y la app no usa, sin sus valores.
- En «Viajes»:
  - Medias del mes: distancia por viaje y por día con viajes, y proporción de ralentí.
  - Comparación con el mes anterior, por media diaria. Solo se pide al tocar el botón y **cuesta 1 petición** (3 si hay que renovar la sesión), o ninguna si ya habías abierto ese mes. Si alguno de los dos
    meses tiene menos de 7 días contados, no da diferencia.
  - El viaje más largo **de los días que hayas abierto**, no de todo el mes: Kia no lo da en el resumen. Abrir cada día cuesta 1 petición.
- En «Estadísticas»: en qué se va la energía (motor, clima, electrónica y cuidado de la batería), si Kia da todas las partes; el consumo medio de combustible, si ya has leído «Estado»; y «Desde
  siempre», ahora por meses y con gráfica. El reparto de la energía solo se ha comprobado con muestras de coches eléctricos: en gasolina, diésel e híbridos puede no ser correcto.
- **Historial de lecturas, solo si lo aceptas** (Inicio lo pregunta). Al leer el estado, guarda en el móvil el combustible, la autonomía, los kilómetros y la batería de 12 V. «Evolución» enseña el
  último dato guardado y gráficas de 31 días o 12 meses, sin gastar peticiones; Inicio solo dice que hay un dato guardado y de hace cuánto. Qué se guarda y cómo se borra: [Privacidad](#privacidad).
  - Los kilómetros salen del cuentakilómetros. Si baja dentro del periodo, no hay total ni gráfica. Una lectura mala que no provoque una bajada no se detecta, y el total puede salir mal: la gráfica lo advierte.
- **Las unidades de los viajes y del consumo de energía están sin verificar.** La app lo avisa.

**No da órdenes de control**: no abre, no cierra, no arranca y no programa nada. La única acción que llega al coche es «Forzar lectura», que lo
despierta para pedirle datos nuevos.

No todos los coches envían todos los datos: lo que falta aparece en «No disponible en este coche». «Forzar lectura» solo existe en
algunos coches; en los demás se ve lo último que el coche envió a Kia.

Con un coche ya elegido, abrir la app no pide nada a Kia: los datos se piden cuando tocas «Leer estado» o abres una sección. Si has iniciado
sesión y todavía no hay coche elegido, al abrirla pide la lista de vehículos.

## Requisitos

- Android 8.0 o superior, en un móvil de 64 bits (`arm64-v8a`). En uno de 32 bits no se instala.
- Una cuenta de Kia Connect en Europa, con el coche ya dado de alta.
- Un **perfil de firma** propio. Este proyecto no lo da: lee [su apartado](#el-perfil-de-firma) antes de seguir.

## Instalar y actualizar

**Este proyecto no publica ningún APK.** Las [versiones](https://github.com/techtsantana/kia-connect-android/releases) llevan solo el
código y las notas. Para usar la app tienes que compilarla tú y firmarla con tu propia clave: los pasos están en
[Compilar y firmar tu propia versión](docs/desarrollo.md#compilar-y-firmar-tu-propia-versión). Hacen falta conocimientos de
desarrollo en Android.

- **No instales un APK de Lector KC que te pase otra persona.** En la app vas a escribir tu contraseña de Kia. Los ficheros que genera GitHub
  Actions son solo para las pruebas del proyecto: tampoco los uses.
- Si las notas de una versión dan un SHA-256, es el del APK del propietario, que no se publica. El tuyo será distinto, porque lo firmas tú.
- Para instalar el APK desde el móvil, Android te pedirá que permitas instalar apps desde esa fuente (el navegador o el gestor de ficheros).
  Quita el permiso al terminar.
- **Para actualizar, instala la versión nueva encima, sin desinstalar**, y firmada con la misma clave. Si desinstalas, se borran la sesión, el perfil y el historial de lecturas.
- **No se puede volver a una versión anterior sin desinstalar.** Si pierdes tu clave, tampoco puedes actualizar sin desinstalar.
- Android va a cambiar cómo se instalan las apps de desarrolladores sin verificar. Google prevé extenderlo a todo el mundo a partir de
  2027: harán falta más pasos en el móvil, y la instalación por ADB seguirá igual
  ([información de Google](https://developer.android.com/developer-verification/guides)).

## El perfil de firma

Es un fichero con valores técnicos que identifican a la app oficial. La app no lo incluye, este proyecto no lo da ni explica cómo
conseguirlo, y no se atienden peticiones sobre ello. **No lo pegues en una issue.** Sin él no se puede iniciar sesión.

Para importarlo:

1. Copia el fichero al móvil y abre la app.
2. Pulsa «Abrir fichero…» y elígelo. También puedes usar «Pegar del portapapeles», pero el teclado puede guardar una copia que la app no puede borrar.
3. Cuando salga «Perfil importado», **borra el fichero** del móvil y del ordenador.

Queda guardado y cifrado en el móvil. Si Kia cambia la firma, hará falta uno nuevo: Ajustes → «Actualizar perfil de firma».

## Límites y riesgos

- **Peticiones.** La app se detiene al llegar a 100 peticiones al día. Puedes cambiar ese tope en Ajustes, de 50 a 150. Es un límite propio: Kia
  no publica el suyo. Iniciar sesión gasta unas 15.
- **Bloqueos y cambios.** Kia puede bloquear tu cuenta o cambiar la API sin avisar.
- **Condiciones de uso.** Usar una app no oficial puede incumplir las condiciones de Kia. **Este proyecto no las ha analizado**: la decisión es tuya.
- **Batería de 12 V.** «Forzar lectura» despierta el coche y gasta batería. La app permite 2 al día, con 30 minutos entre ellas, y no lo hace si la
  batería está baja. Esta función no se ha probado todavía con un coche real.
- **Seguridad.** Los datos pueden ser antiguos o incorrectos. No los uses para decidir si el coche está cerrado, frenado o apagado, ni si es seguro conducir.
- **Sin garantía**, como dice la licencia MIT.

## Privacidad

| Qué | Dónde se guarda | Cómo se borra |
|---|---|---|
| Usuario, sesión, identificador del dispositivo y perfil de firma | En el móvil, cifrado | «Cerrar sesión» o desinstalar |
| Coche elegido: su identificador en Kia, el nombre que le pusiste, el del modelo, el tipo de motor, si admite el formato de datos nuevo de Kia y, después de la 0.1.0, el **año del modelo y la fecha de alta** (sin hora). Ni el número de bastidor ni el color | En el móvil, cifrado | «Cambiar de vehículo», «Cerrar sesión», entrar con otro usuario o desinstalar |
| Después de la 0.1.0 y **solo si aceptas el historial**: combustible, autonomía, kilómetros y batería de 12 V de la última lectura de cada día, con su fecha | En el móvil, cifrado | Ajustes → «Borrar historial» o «Apagar y borrar», «Cambiar de vehículo», «Cerrar sesión», entrar con otro usuario o desinstalar |
| Contraseña, **solo si marcas «Recordar contraseña»** | En el móvil, cifrada | «Olvidar contraseña», «Cerrar sesión» o desinstalar |
| Contadores de peticiones y de intentos de acceso, con sus horas, y una marca del coche en 3D | En el móvil, sin cifrar y sin datos de la cuenta ni del coche | Desinstalar |
| El resto del estado, la ubicación, los viajes y las estadísticas. Sin historial, todo el estado | Solo en memoria | Al cerrar la app, cambiar de coche o cerrar sesión |
| De cada coche leído, el último dato de la batería de 12 V para «Forzar lectura»: nivel, avisos y hora. Es aparte del historial | Solo en memoria | «Cerrar sesión», o cuando la app se cierra del todo. Cambiar de coche no lo borra |

- **Historial de lecturas:**
  - Queda **una lectura por día, la última, que sustituye entera a la anterior**: si no trae un dato que la anterior sí traía, ese dato se pierde. La hora solo se guarda en la más reciente.
  - Lo de hace más de un año **deja de verse al abrir la app y se borra al abrirla otro día posterior. Si no la abres, sigue guardado.**
  - Si la fecha del móvil va adelantada en dos días de uso, puede borrar lecturas buenas.
  - **Escribe tu usuario siempre igual.** Si inicias sesión con otra mayúscula o un espacio de más y Kia lo acepta, la app te toma por otra persona y borra el historial y el coche elegido, sin avisar.
  - Quien tenga tu móvil desbloqueado puede verlo en «Evolución».
- **«Cerrar sesión» solo borra lo que hay en el móvil.** No cierra la sesión en Kia ni anula los permisos que le hayas dado.
- **Qué recibe Kia:** tu usuario, tu contraseña, un identificador del dispositivo y las consultas que haces. También recibe datos de tu
  perfil de firma: la app los usa para identificarse ante Kia, unos tal cual y otros solo para calcular una firma. El identificador del dispositivo
  lo asigna Kia o, si no lo da, lo crea la app al azar; no sale de los datos de tu móvil.
- **Con quién habla la app:** solo con Kia. No tiene analítica ni avisos automáticos de fallos, y no entra en las copias de seguridad de Android.
- **«Abrir en mapas»** entrega la posición del coche a la app de mapas, que puede enviarla a su servicio.
- **Capturas de pantalla.** La lista de vehículos, Inicio, «Estado» y Ajustes se pueden capturar y salen en la miniatura de apps recientes. Inicio y
  «Estado» enseñan datos del coche, e Inicio, también de hace cuánto es el dato guardado; Ajustes, el año del modelo, la fecha de alta y cuántos días hay guardados; la lista, su nombre y los cuatro últimos caracteres del número de bastidor (VIN). Las pantallas de acceso, del
  perfil, Ubicación, Viajes, Estadísticas, los datos en crudo, «Campos sin interpretar» y «Evolución» están protegidas contra capturas.
- **Fuera del control de la app:** el teclado puede guardar en su historial un perfil copiado, y el controlador gráfico del móvil puede guardar
  una caché de dibujo, sin datos del coche ni de la cuenta.

## Problemas frecuentes

**No repitas una y otra vez algo que falla, y no reinstales para arreglarlo**: gastas peticiones, Kia puede bloquear la cuenta y pierdes la
sesión, el perfil y el historial.

| Mensaje | Qué hacer |
|---|---|
| «La firma de la app oficial ha cambiado: actualiza el perfil de firma.» | Hace falta un perfil nuevo. Hasta entonces la app no puede entrar |
| «Kia rechaza la firma por la hora: revisa la fecha y hora del móvil o actualiza el perfil de firma.» | Activa la fecha y hora automáticas y prueba una vez más |
| «Kia ha rechazado la petición por exceso de uso. La app no volverá a llamar hasta mañana.» | Espera a mañana |
| «Kia ha bloqueado el acceso…» | Espera a mañana. Si sigue, revisa la cuenta en la web o la app de Kia |
| «Se ha alcanzado el límite diario de peticiones a Kia» | Espera a mañana, o sube el tope en Ajustes sabiendo que Kia puede tener el suyo |
| «Kia pide aceptar sus condiciones…» | Entra una vez en la web o la app oficial de Kia, acéptalas si estás de acuerdo y vuelve a intentarlo |
| «Usuario o contraseña incorrectos.» | Compruébalos en la web de Kia antes de repetir. Tras varios fallos, la app espera 15 minutos |
| «La sesión ha caducado: vuelve a escribir la contraseña.» | Escríbela. Es normal si no la recuerdas en la app |
| «No se pueden leer los datos guardados» | Desbloquea el móvil y pulsa «Reintentar». Si sigue, «Cerrar sesión» borra los datos y empiezas de cero |
| Sale una silueta plana en vez del coche en 3D | El móvil no puede con el 3D o el motor no llegó a arrancar. No se pierde ningún dato. Si Ajustes ofrece «Volver a probar el coche en 3D», puedes intentarlo |

Si abres una issue, no pongas el perfil, contraseñas, el número de bastidor, posiciones ni capturas con datos.

## Licencias y desarrollo

- Licencia de la app: MIT, en [`LICENSE`](LICENSE).
- Componentes de terceros: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). Los textos están también en la app, en Ajustes → «Acerca de y licencias».
- Compilar, probar y colaborar: [`docs/desarrollo.md`](docs/desarrollo.md).
