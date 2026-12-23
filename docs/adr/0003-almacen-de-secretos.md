# ADR-0003 — Secretos cifrados con AES-256-GCM, clave de AndroidKeyStore y ciphertext en DataStore

- **Estado:** Aceptada
- **Fecha:** 2026-12-17
- **Tarea:** #4 (parte de #1)
- **Decide:** Tomás

## Contexto
La app guardará en el móvil secretos de la cuenta (usuario, contraseña si el usuario marca «recordar», tokens,
`deviceId`) y el «perfil de firma» que el usuario importa (P1 = A, decidido en #1: los valores de la app oficial de
Kia no van ni al repo ni al APK). El repo es público, hasta #5 el APK que se usa es el debug (`debuggable`) y en CI no
hay emulador ni tests instrumentados, así que nada que use `AndroidKeyStore` se ejecuta allí.

## Decisión
AES-256-GCM directo con `javax.crypto`, con una clave no exportable de `AndroidKeyStore` detrás de la interfaz
`KeyProvider`. Cada secreto es una entrada de Preferences DataStore 1.3.0 con su blob cifrado. Formato
`[0x01][IV 12 B][ciphertext ‖ tag 16 B]`; el IV lo genera el `Cipher` (nunca el llamante) y el AAD es el byte de
versión más `"kia.securestore:" + storageKey`, de modo que un blob copiado a otra entrada no se descifra. Los fallos son
valores (`DecryptResult`: `Ok` / `Corrupt` / `KeyUnavailable`), no excepciones. Solo `AEADBadTagException` y un formato
inválido cuentan como `Corrupt` y borran **esa** entrada; cualquier otro fallo es `KeyUnavailable` y no borra nada.
«Cerrar sesión» (`AccountSecrets.logout` → `SecureStore.clear`) borra todas las entradas y después la clave, siempre.
Código en `core/secure/` y `data/secure/` (ver `AGENTS.md`).

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Keystore directo + una entrada de DataStore por secreto** | Sin piezas de más; fallos aislados por entrada; el cifrado se prueba en JVM con AES-GCM real y una clave de software | Formato propio que hay que mantener |
| `EncryptedSharedPreferences` (`security-crypto`) | Hecho | Deprecada en `security-crypto` 1.1.0 — descartada |
| `datastore-tink` (nuevo en 1.3.0) | Cifra el fichero entero | Añade Tink al APK y un keyset que a su vez hay que envolver con una clave de Keystore; su API no se investigó a fondo — descartada |
| Un solo blob cifrado con todo el estado | Un único cifrado | Cada escritura reescribe todo, un fallo lo pierde todo y quitar solo la contraseña obliga a recifrar el resto — descartada |
| Borrar todo ante cualquier fallo de descifrado | Simple | Con el móvil bloqueado el descifrado falla de forma transitoria: obligaría a iniciar sesión sin motivo — descartada |

## Consecuencias
- El formato con byte de versión lo heredan #6 y siguientes. Cambiar `storageKey`, `KEY_ALIAS`, `FILE_NAME` o el formato
  deja ilegible lo guardado: exige migrar o borrar las entradas.
- El almacén **no protege** frente a código que corra dentro del proceso de un APK `debuggable`; por eso la
  build no depurable de #5 (P9 = a) va antes de usar la cuenta real. Tampoco frente a código de la propia app con el
  móvil desbloqueado (`setUserAuthenticationRequired(false)`, asunción de la v1).
- Con el móvil bloqueado (API 28+, `setUnlockedDeviceRequired(true)`) no se puede descifrar.
- Perder la clave (reinstalar, borrar datos) o un fichero de DataStore corrupto obliga a volver a iniciar sesión.
- **Fallo permanente del Keystore** (S3 de la pasada de seguridad del plan): un blob de clave inválido tras una
  actualización del sistema, o `KeyStoreException`/`ProviderException` repetidos, se ve como `KeyUnavailable`: `get`
  devuelve null para siempre y no se borra nada. La salida es «Cerrar sesión». #6 lo resolvió en el modelo
  (`SessionManager.state()` da `Unreadable` si hay entradas y no se pueden leer); la pantalla que la ofrece (`UnreadableScreen`) llegó en #8.
- Dos riesgos menores señalados por la pasada `impl`, para #6 (resueltos en #6: instancia única en `AppContainer` y
  `logout()` que cancela y espera lo que esté en marcha bajo el `Mutex` de `SessionManager`):
  `SecureStoreFactory.create()` crea un proveedor nuevo en cada llamada y `@Synchronized` es por instancia, así que
  conviene una sola instancia de `SecureStore` por proceso; y un `put` concurrente con `logout` puede dejar un secreto
  guardado tras cerrar sesión, así que hay que cancelar o serializar las escrituras de tokens antes de `logout()`.
- Lo que depende de `AndroidKeyStore` (`AndroidKeystoreKeyProvider`, `SecureStoreFactory`) **no se verifica en CI ni
  se ha probado en dispositivo**: la primera comprobación real es la manual Q-T1 de #8 con el APK de #5.
- **Actualizado en #6** ([ADR-0002](0002-region-y-secretos-de-kia.md)): `SecureEntry` ya no tiene las cuatro entradas
  `CCI_*`/`CCS_*`; los tokens van juntos en `SESSION_TOKENS`. Nadie las había escrito: no hay migración.
- Entran DataStore 1.3.0 y sus transitivas, entre ellas `datastore-preferences-external-protobuf` (protobuf-lite
  reempaquetado, que OSV no ve por coordenadas). El crecimiento del APK no se ha medido.
- Revisar la decisión si se pide biometría o PIN por uso, StrongBox, o si el Keystore real se comporta distinto de lo
  asumido (p. ej. otra excepción al descifrar con el móvil bloqueado).
- **Enmienda de #8** ([ADR-0006](0006-ui-viewmodel-y-vehiculo-elegido.md)): `SecureEntry` gana `SELECTED_VEHICLE`
  (`storageKey` `selected_vehicle`), la ficha mínima del vehículo elegido (`SelectedVehicleCodec`, JSON v1 (v2 desde #36, ver la enmienda), sin VIN, `raw`,
  año ni fecha de registro). Es compatible hacia atrás: una versión anterior ignora la clave desconocida y `clear()` la
  borra. Se escribe bajo el `Mutex` de `SessionManager`; se borra con «Cerrar sesión» y al entrar con otro usuario. Los
  datos del coche (estado, ubicación, viajes) siguen sin entrar (hasta #38, ver la enmienda). `entriesAreTheClosedSet` incluye la entrada nueva.
- **Confirmado en dispositivo en Q-T1 (2026-12-19, #8):** `AndroidKeystoreKeyProvider`, `SecureStoreFactory` y
  `DataStoreSecureStore` funcionan en un móvil real. Tras guardar la sesión y el vehículo elegido, cerrar la app desde
  recientes y reabrirla, la app vuelve al coche **sin indicador de carga** (arrancar no hace peticiones por diseño): el almacén descifró lo
  guardado. **Sigue sin verificar:** `setUnlockedDeviceRequired` con el móvil bloqueado, el efecto de reinstalar o de
  restaurar en otro móvil, y el tamaño real del APK con DataStore.
- **Actualizaciones posteriores (Q-T9, Q-T20 y Q-T30):** fueron instalando encima. No consta anotado que la sesión se conservara. Q-T10 (#10,
  2026-12-22) lo incluía y dio [«bien»](https://github.com/techtsantana/kia-connect-android/issues/10#issuecomment-7971177274) en global, sin anotar ese paso. El móvil bloqueado sigue sin verificar.
- **Enmienda de #36** ([ADR-0012](0012-rutas-del-estado-y-ficha-del-coche.md)): `SELECTED_VEHICLE` pasa al formato v2 y suma el año del modelo y la fecha de alta sin
  hora. No cambian `storageKey`, la clave, el cifrado ni el borrado. La v1 se sigue leyendo; una versión anterior no lee la v2 y pide elegir el coche.
- **Enmienda de #38** ([ADR-0013](0013-historial-cifrado-de-lecturas.md)): `SecureEntry` gana `READING_HISTORY` (`storageKey` `reading_history`), y con ella
  entran cuatro datos del coche por día, solo si el usuario lo acepta. Ubicación, viajes, VIN y JSON siguen fuera. No cambian la clave ni el cifrado; una versión anterior ignora la
  entrada y `clear()` la borra.
