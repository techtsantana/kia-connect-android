# ADR-0011 — Versión numerada, releases a mano sin APK y licencias en `assets/`

- **Estado:** Aceptada
- **Fecha:** 2026-12-22
- **Tarea:** #10 (cierra la v1, #1). El PR lleva `Refs`: las issues se cierran al publicar.
- **Decide:** Tomás (release sin APK)

## Contexto
La v1 está terminada y falta publicarla. El repo es público, la API no es oficial y la app no sirve sin un perfil que el proyecto no da. Todos los APK
instalados hasta ahora llevan `versionCode` 1. Los avisos de terceros estaban incompletos: faltaban dependencias de Gradle, la lista de sufijos de OkHttp
(MPL-2.0), datos de Unicode y código con licencia propia dentro de las nativas de Filament. Y [ADR-0004](0004-firma-del-apk-release.md) pedía revisar la firma si se publicaban releases.

## Decisión
- **La release lleva etiqueta y notas, sin APK.** Quien quiera la app la compila y la firma con su clave ([`desarrollo.md`](../desarrollo.md)).
- **Se publica a mano con `gh`**, primero como borrador y solo tras el sí expreso de Tomás a ese borrador ([`publicar-version.md`](../publicar-version.md)).
- **`versionCode` = MAYOR × 10000 + MENOR × 100 + PARCHE**, con MENOR y PARCHE de 0 a 99: 0.1.0 es 100. Lo ata `AppVersionTest`.
- **Los textos de licencia van en `app/src/main/assets/licenses/`** y se ven en Ajustes → «Acerca de y licencias». `THIRD_PARTY_NOTICES.md` es la fuente que se
  edita; `LicenseCatalogTest` exige que coincida con los ficheros y el catálogo y fija el SHA-256 de cada texto. La CI compara el grafo de Gradle de la
  versión release con `.github/release-modules.txt`.

### Respuesta a ADR-0004
La firma **se mantiene igual**: la clave sigue solo en el environment, el job `sign` no gana permisos y publicar no pasa por la CI. Cambia el hueco M1 (el script
compara con el keystore que recibe, no con una huella fija): la huella esperada queda escrita en `publicar-version.md` y se compara antes de instalar.
Fijarla dentro del script sigue siendo un endurecimiento posible; hoy ese script comprueba también el APK de prueba, con una clave efímera.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Sin APK** | Menos exposición; se puede añadir más adelante | Hay que saber compilar; Tomás guarda su APK, porque el artefacto caduca a los 30 días |
| Con APK para cualquiera | Descarga estable y verificable | Más exposición ante Kia, otras personas escribirían su contraseña en un APK firmado por Tomás, obliga a mantenerlo y no se puede retirar lo descargado — descartada por Tomás |
| **Publicar a mano con `gh`** | La CI sigue en `contents: read`; se publica lo que se ha probado | Unos comandos cada vez |
| Job en `release-apk.yml` | Automático | `contents: write` en el workflow que toca la clave, y publicaría antes de probar — descartada |
| Workflow aparte, o al crear la etiqueta | Automático | Más permisos, u otra compilación distinta de la probada — descartadas; revisar si se publica a menudo |
| **`versionCode` por fórmula** | Se deduce de la versión y se puede probar | Máximo 99 menores y 99 parches |
| `versionCode` = número de run | Siempre crece | No se deduce de la versión y se reinicia si se recrea el workflow — descartada |
| **Textos en `assets/`** | No toca `noBrowser` ni `resDirsAreClosed` | Dos copias de cada texto, atadas por una prueba |
| Textos en `res/` | Una API más directa | Llevan URL: habría que abrir esas dos reglas de seguridad — descartada |
| Empaquetar `THIRD_PARTY_NOTICES.md` | Una sola copia | Tablas ilegibles en un móvil — descartada |
| Plugin de licencias | Lista automática | Dependencia nueva, y no ve lo que hay dentro de las nativas — descartada |

## Consecuencias
- **No se puede bajar de versión sin desinstalar**, y desinstalar borra la sesión y el perfil.
- Entre dos versiones, los APK de `main` llevan el número de la última; se distinguen por su SHA-256.
- El código y, durante 30 días, los artefactos de Actions siguen siendo públicos: no publicar el APK reduce la exposición, no la elimina.
- Una dependencia nueva sin declarar pone la CI en rojo. **No se detecta** un cambio de licencia al subir de versión, porque la lista va sin versiones, ni lo que hay
  dentro de una librería nativa: se mira a mano (`AGENTS.md`, «Licencias y versión (#10)»).
- La pantalla de licencias solo se alcanza con sesión y coche elegido; los mismos textos están en el repo.
- **Q-T10 (2026-12-22), sobre el APK firmado de `db0552b`:** [«bien»](https://github.com/techtsantana/kia-connect-android/issues/10#issuecomment-7971177274), respuesta global, sin anotar cada paso.
- **Sin verificar:** el procedimiento de publicación hasta el final; el 2026-12-23, v0.1.0 es un borrador sin publicar. La suficiencia legal de los avisos la valida una persona.
- **Revisar si** se decide publicar el APK (antes: aviso privado de vulnerabilidades, releases inmutables y qué pasa si se pierde la clave), si se publica a menudo, o cuando Android exija
  desarrolladores verificados.

Inventario, fuentes y desviaciones: [plan de #10](../superpowers/plans/2026-12-22-10-v0.1.0.md).
