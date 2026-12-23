# ADR-0005 — Presupuesto diario de peticiones en `request_limits`, sin cifrar, con bloqueo ante los códigos de límite

- **Estado:** Aceptada
- **Fecha:** 2026-12-18
- **Tarea:** #7 (parte de #1)
- **Decide:** Tomás

## Contexto
La API de Kia Connect Europa no es oficial y no publica su cuota (la cifra comunitaria de 200 peticiones al día no
tiene fuente). Kia bloquea cuentas por abuso (`BK02`, el bloqueo del WAF). El repo es público y la primera prueba real
contra Kia es la de #8, así que todo lo que sigue se probó con MockWebServer. Los datos del coche no iban entonces a disco
(desde #38, cuatro de ellos sí, cifrados y solo si se acepta: [ADR-0013](0013-historial-cifrado-de-lecturas.md)). Hace falta un tope local que sobreviva a matar el proceso y a «Cerrar sesión».

## Decisión
- **Presupuesto único por instalación.** `RequestBudget` (`core/budget/`) implementa `RequestGate` y es la única
  instancia que usan `KiaAuthApi` y `KiaReadApi` (`AppContainer`). `tryAcquire()` cuenta **antes** de enviar, en una
  sola transacción: día nuevo → contador a 0; bloqueo vigente o contador al tope → no; si no, `+1`. Un fallo de E/S o un
  fichero ilegible cierra (`false`), no abre. Sin reintentos ocultos: los únicos reenvíos son un ciclo 401/AUTH y un
  4002 por operación, y cada uno cuenta.
- **Tope 50..150, por defecto 100** (`RequestBudget.MIN_DAILY_LIMIT`, `MAX_DAILY_LIMIT`, `DEFAULT_DAILY_LIMIT`;
  `setDailyLimit`). El mínimo 50 lo eligió Tomás (Q7-3).
- **Día natural de `Europe/Madrid`** para el contador y para las lecturas forzadas (`BudgetCalendar`). Atrasar el
  reloj no reinicia: si el día actual es anterior al guardado se conserva el contador.
- **Bloqueo ante un código de límite hasta la más tardía** de las 00:00 del día siguiente en Madrid y las 00:00 del
  día siguiente en UTC (en la práctica, 01:00 o 02:00 de España; si el código llega entre las 00:00 de Madrid y las
  00:00 UTC, hasta la medianoche siguiente de Madrid). Kia no dice a qué hora reinicia; cubrir las dos zonas cuesta como
  mucho dos horas de espera (Q7-1).
- **Qué cuenta como límite o bloqueo** (`ServerErrorKind.fromResCode`, también en el registro del dispositivo): con
  `retCode "F"`, `resCode` en `{4292, 5091, BK02, BK03, E200}` o `429-NNN` → `RATE_LIMIT`; `BK01` →
  `ACCOUNT_BLOCKED`; cualquier HTTP 429; y, en el login, el bloqueo del WAF (`AuthError.Blocked`). `BK03` es un aviso y
  el WAF y `BK01` otra cosa, pero los tres se tratan como bloqueo (Q7-4, S6). En el registro del dispositivo no hay
  plan B (UUID aleatorio) con estos errores: el login se corta (S1, `AuthError.RateLimited`).
- **`request_limits` sin cifrar** (Preferences DataStore, `files/datastore/`, `DataStoreLimitsStore`). Lleva solo
  contadores y marcas de tiempo: día y contador del presupuesto, tope, fin del bloqueo, día/número/hora de la última
  lectura forzada, y fallos y fin de bloqueo del login (`LoginThrottle`, ahora persistido). Formato v1 (`v = 1`).
  Fuera del backup (reglas de `res/xml` y `allowBackup="false"`).
  Desde #27 no es el único fichero sin cifrar: la marca de arranque `car3d_pending` (vacía, sin datos) está en
  [ADR-0009](0009-diseno-v2-motor-3d-filament.md).
- **Lectura forzada** (`VehicleReader.forceRefresh`), solo bajo petición y solo en vehículos CCS2. Guardas en este
  orden y sin enviar nada si fallan: 12 V conocida y ≥ 70 % (`ForceRefreshGuard.MIN_PERCENT`), sin avisos
  (`autoCutPreWarning`, `failWarning`) y con un dato de menos de 24 h (`MAX_AGE_MILLIS`); como mucho 2 al día y 1 cada
  30 min; y 2 peticiones libres. El dato de 12 V es el último `BatterySnapshot` leído en este proceso (en memoria solo
  nivel, avisos y hora, nunca el estado).
- **Reserva y permisos prepagados.** `ForceRefreshGuard.tryStart` reserva `used + 2` en la misma transacción que el
  cupo de forzadas y entrega dos `PrepaidPermit` de un solo uso, que eximen de contar. **Un permiso no exime de un
  bloqueo** (S8): `KiaReadApi` consulta `RequestGate.isBlocked()` (sin sumar) y, si Kia fijó un bloqueo durante la
  espera de 25 s, no envía el `/latest` y `VehicleReader` devuelve `RateLimited`.
- **Lo apartado no se devuelve.** Las 2 peticiones reservadas y el intento cuentan aunque el despertar o la relectura
  fallen.
- **Sin segundo plano**: ni WorkManager, ni `Service`, ni receptores, ni alarmas (`WiringRulesTest.noBackgroundWork`).

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **`request_limits` aparte, sin cifrar** | Sobrevive a «Cerrar sesión» y no depende de Keystore; no es secreto | Borrar los datos de la app lo reinicia; no protege de manipulación local |
| Contador en `SecureStore` (nueva `SecureEntry`) | Cifrado | `logout()` borra entradas y clave: cerrar e iniciar sesión pondría el contador a 0; con la clave `KeyUnavailable` habría que no contar o no llamar nunca |
| `datastore-tink` u otro cifrado | Cifra | Dependencia nueva para datos que no son secretos |
| Solo en memoria | Sin disco | Se reinicia al matar el proceso; contradice #7 |
| Interceptor de OkHttp que cuente | Centralizado | Es síncrono: no puede consultar DataStore sin bloquear; #6 ya decidió el `RequestGate` `suspend` |
| Desbloqueo a medianoche de Madrid | Más simple | Si Kia reinicia en UTC, la primera hora vuelve a chocar (`BK02` es «bloqueado») |
| Bloqueo de 24 h desde el código | Simple | Más largo sin motivo |
| Contar operaciones, no peticiones | Más simple | Renovaciones y reenvíos quedarían sin contar |
| Presupuesto por cuenta o por vehículo | Más fino | No se sabe cómo cuenta Kia; uno global es lo conservador |

## Consecuencias
- Toda petición a Kia pasa por una sola instancia de `RequestBudget`; `UNLIMITED` solo existe en `RequestGate.kt`.
- El formato v1 de `request_limits` queda fijado: cambiarlo exige subir `v`. Un fichero ilegible o con valores
  imposibles se trata como presupuesto agotado hasta el día siguiente.
- Borrar los datos de la app o reinstalarla pone el contador a cero; adelantar el reloj adelanta el día.
- Una lectura forzada exige haber leído antes el estado en este proceso (`cachedStatus`); sin él, `BATTERY_UNKNOWN`.
- **Asunción H7, no verificada:** un 401 sobre el despertar no despierta el coche, por eso se permite un reenvío, y solo
  tras AUTH. Un 4002 no se reenvía; la siguiente lectura normal hará el nuevo registro.
- **Hipótesis sin verificar hasta #8:** la cuota real de Kia y su hora de reinicio; que el registro del dispositivo
  use los `resCode` de límite (H8); formato `yyyyMM`/`yyyyMMdd` de viajes (H1), unidades de viajes y consumos (H2),
  que `tripinfo`/`drvhistory` respondan en ICE/HEV (H3); `Ccuccs2protocolsupport: 0` en `location/park` (H5); el
  límite de 24 h para el dato de 12 V es una cifra prudente sin fuente (H9); el `wakeDelayMillis` de 25 s. El presupuesto
  es por instalación, no por cuenta (H4). `LimitsStoreFactory` y el fichero real no se probaron en dispositivo.
- Por diseño, en un vehículo sin CCS2 `forceRefresh` responde «Este coche no admite la lectura forzada.» y no envía nada.
- Revisar si Kia publica su cuota, o si el uso real muestra que 100 se queda corto o que bloquear por un `BK03` o un
  429 aislado cierra el día de más.
- **Q-T1 (2026-12-19, #8):** el login y la lista de vehículos pasaron por el mismo presupuesto en un móvil real y
  funcionaron, y la reapertura de la app volvió al coche sin carga (arrancar no hace peticiones por diseño). **Sigue sin verificar** la cuota real de Kia, su hora de
  reinicio, el fichero `request_limits` en dispositivo y todas las hipótesis de lectura (H1-H9): la primera lectura de
  datos es Q-T9 (#9, [ADR-0007](0007-pantallas-de-datos.md)).
- **Q-T9 (2026-12-20, #9):** ubicación, viajes y estadísticas respondieron, y el contador funcionó en un móvil real; no hay anotado ningún código de
  límite.
  **Siguen sin verificar:** la cuota de Kia, su hora de reinicio, las unidades, el despertar del coche (H7) y la renovación del token.
