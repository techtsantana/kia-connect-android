# Plan — #7 · Leer estado, ubicación, viajes y estadísticas con presupuesto diario de peticiones

Issue #7 (`enhancement`, `en-curso`, `prioridad:alta`, sin comentarios): «Parte de #1. Lectura de estado cacheado,
ubicación, viajes (mes/día) y estadísticas de conducción. Presupuesto local de 100 peticiones/día (configurable hasta
150), contado antes de enviar, sin reintentos ocultos, bloqueo hasta el día siguiente ante códigos de límite. Lectura
forzada solo bajo petición: máx. 2/día y 1 cada 30 min, bloqueada con batería 12 V baja. Sin sondeo en segundo plano.
Tests JVM». Es la T5 del plan de la v1 (`docs/superpowers/plans/2026-12-16-1-v1-solo-lectura.md`, §A fila T5, §C.6,
§C.7, P8) y recoge los tres pendientes que #6 dejó para esta tarea (`AGENTS.md`, «Pendiente para #7»).

Base: `main` @ `5cfbc8c` (merge de #16, #6). Fecha: 2026-12-18. Autor: planner. Rama propuesta:
`feat/7-lectura-con-presupuesto`. Copia en el repo (la hace el implementer en el paso 1):
`docs/superpowers/plans/2026-12-18-7-lectura-con-presupuesto.md`. Tomás dio OK previo a los planes de #3 a #10.
Estado: **revisión 2, listo para implementar**; las cuatro preguntas para Tomás están cerradas.

**Revisión 2 (2026-12-18).** Incorpora la pasada 🛡plan (`security-feat-7-lectura-con-presupuesto-plan.md` del
scratchpad, CHANGES_REQUESTED: S1 importante, S2-S7 menores) y las respuestas de Tomás a Q7-1..Q7-4. Ninguno se
rechaza. Cambian:

- **S1**: un código de límite o de bloqueo en el registro del dispositivo cierra el presupuesto y corta el login, sin
  plan B. Hay un `AuthError.RateLimited` nuevo, y cambian `KiaAuthApi.registerDevice`, `fullLogin`, `allowsRelogin`,
  `onDeviceRejected` y el mapeo de `VehicleReader`. CA nuevos: CA16b y CA16c.
- **S2**: un estado de 12 V de más de 24 h no vale para forzar (`BATTERY_STALE`).
- **S3**: en memoria solo se guarda `BatterySnapshot` (nivel, avisos y hora), no el `VehicleStatus`. El
  *single-flight* quita la entrada al terminar. CA nuevo: CA21b.
- **S4**: el despertar se reenvía como mucho una vez, y solo tras AUTH. Lo que se asume va al ADR. CA nuevo: CA26b.
- **S5**: las 2 peticiones de la lectura forzada se **reservan** en la misma transacción que el cupo de forzadas, con
  dos `PrepaidPermit` de un solo uso.
- **S6**: `BK01` es `ACCOUNT_BLOCKED` y también bloquea hasta mañana, con otro mensaje.
- **S7**: queda como pendiente de #8.
- **Q7-3**: el tope configurable queda en 50..150.
- Cambia también el mensaje de `AuthError.Blocked`, que decía «Espera un rato».

Afectan a la Decisión (puntos 1-6 y 9), al Contrato, a «Ficheros», a los pasos 4, 6-8 y 10, a Impacto, a los CA 7,
8, 10, 11, 17, 24, 26 y 31 (y a los nuevos CA16b, CA16c, CA21b y CA26b), y a «Preguntas abiertas». Detalle en
«Respuesta a 🛡plan», al final.

**Regla de este documento (P1 = A, Q-T2).** No aparece ningún valor que identifique a la app oficial de Kia (identificadores,
piezas de firma, clave del Stamp, versiones o nombres de paquete de la app, agentes de usuario) ni ningún host. Las
rutas se escriben **relativas** a la base `{ccapi}` de `KiaEuEndpoints` y los orígenes se citan por `fichero:línea` de
upstream. Los valores de ejemplo son sintéticos (UUID `00000000-0000-0000-0000-0000000000NN`, coordenadas `0` en
fixtures, perfil `TestProfiles`).

**Tramo: Compleja.** Unos 45 ficheros entre código, tests, fixtures y docs; ninguna dependencia nueva; un segundo
fichero persistente en el móvil (el primero que **no** va cifrado, con su justificación y un ADR); cambia la firma de
`AccessGrant`, `LoginThrottle` y `SessionManager`; ninguna petición real a Kia (Q-T1: la primera es la de #8).

---

## Contexto

**Qué se pide (resumen propio).** Un lector de solo lectura sobre la API `ccapi` de la región 1, que reutiliza la
sesión de #6 y el parser de #3, para: lista de vehículos, estado cacheado (`ccs2/carstatus/latest`), ubicación de
aparcamiento (`location/park`), viajes de un mes y de un día (`tripinfo`), estadísticas de conducción (`drvhistory`) y
lectura forzada (despertar + releer). Todo pasa por un presupuesto local persistido que cuenta **cada** petición HTTP a
Kia (también login y renovación), antes de enviarla, y que se bloquea hasta el día siguiente ante un código de límite.
La lectura forzada lleva sus propias guardas. Nada corre en segundo plano y nada del coche va a disco. Sin pantallas
(son de #8 y #9). Coincide con el cuerpo de #7; sin discrepancias.

**Comprobado en el repo (`main` @ `5cfbc8c`):**

- `core/auth/RequestGate.kt:4-11`: `fun interface RequestGate { suspend fun tryAcquire(): Boolean }` con `UNLIMITED`.
  `AppContainer.kt:24` cablea `KiaAuthApi(httpClient, KiaEuEndpoints.PRODUCTION, RequestGate.UNLIMITED)`.
- `data/net/KiaAuthApi.kt:269-279` (`send`): `gate.tryAcquire()` antes de cada `newCall`, solo captura
  `IOException` → `Network`, `peekBody(256 KiB)`. Es el patrón del cliente de lectura.
- `data/net/KiaHttpClientFactory.kt:13-22`: `retryOnConnectionFailure(false)`, `followRedirects(false)`, sin
  interceptores, timeouts 5/30/30/40 s. Lo vigila `KiaHttpClientFactoryTest`. **No hay reintentos de transporte.**
- `core/auth/SessionManager.kt:73-78`: `accessGrant()` y `onAccessRejected(rejected)` ya existen y van bajo `Mutex`
  (*single-flight* de la renovación). `:159` y `:188` usan `LoginThrottle` en memoria; `:42-47` lo crea por defecto.
- `core/auth/Tokens.kt:69-71`: `AccessGrant(ccsAccessToken, deviceId)`. **No lleva el perfil**, y las cabeceras de
  `ccapi` lo necesitan (`ccspServiceId`, `ccspApplicationId`, clave del Stamp, `ccapiUserAgent`, ver
  `docs/perfil-de-firma.md:33-37`). El token CCS se guarda sin «Bearer » (`CciResponseParser.kt:76-82`).
- `core/auth/LoginThrottle.kt`: en memoria, `@Synchronized`, no `suspend`. Pendiente de #6: persistirlo.
- `core/api/KiaResponseParser.kt`: `parseVehicles`, `parseCarStatus`, `parseDeviceRegistration` y el envoltorio común
  `parse()` (`:56-101`); `ApiError.kt:93-109`: `ServerErrorKind.fromResCode` mapea `5091` → `RATE_LIMIT`, `7501` →
  `AUTH`, `4002` → `DEVICE_ID`. Ningún otro código de límite.
- `core/api/Ccs2StatusMapper.kt:21` (`EU_DATA_ZONE` = `Europe/Berlin`) y `:225-239`: `Battery12V(percent,
  autoCutPreWarning, failWarning)` desde `Electronics.Battery.Level`, `Electronics.AutoCut.BatteryPreWarning` y
  `Electronics.Battery.Auxiliary.FailWarning`. La fixture HEV trae nivel 90 (`carstatus_latest_hev.json:86-87`).
- `data/secure/SecureStoreFactory.kt`: patrón `preferencesDataStore` con `ReplaceFileCorruptionHandler`; la clase con
  DataStore no usa `android.*` y se prueba con `InMemoryPreferencesDataStore` (test).
- `res/xml/backup_rules.xml` y `data_extraction_rules.xml` excluyen `root` `.` entero; `allowBackup="false"`
  (`BackupRulesTest`). Un fichero nuevo de DataStore queda fuera del backup sin tocar nada.
- Tests: `runBlocking`, JUnit 4, `mockwebserver3` 5.5.1 (`KiaMockServers`: tres servidores con `Dispatcher` por ruta
  exacta), red caída simulada con un servidor cerrado (`KiaAuthApiTest.kt:367-376`). No hay `kotlinx-coroutines-test`
  ni hace falta: el retardo de la lectura forzada se inyecta.
- El repo **no tiene agentes propios** (`.claude/` del checkout solo contiene `worktrees/`, sin `agents/`): pendiente,
  nadie los crea sobre la marcha.

**Comprobado en upstream (copias del scratchpad `upstream-125bf82`, commit `125bf82…`; solo forma):**

| Qué | Dónde | Forma |
|---|---|---|
| Base de lectura | `KiaUvoApiEU.py:137` | `{ccapi}/api/v1/spa/` |
| Cabeceras autenticadas | `ApiImplType1.py:262-276` | `Authorization` = token de acceso (con «Bearer », `KiaUvoApiEU.py:365,476`), `ccsp-service-id`, `ccsp-application-id`, `Stamp`, `ccsp-device-id`, `Ccuccs2protocolsupport` = `str(ccs2 or 0)`, `User-Agent`. `Host`, `Connection` y `Accept-Encoding` los pone OkHttp |
| Cabeceras por vehículo | `ApiImplType1.py:288-293` | las anteriores con el `ccuCCS2ProtocolSupport` del vehículo |
| Lista de vehículos | `ApiImplType1.py:207-218` | `GET vehicles` (cabeceras sin ccs2 → `0`), `resMsg.vehicles` |
| Estado cacheado | `KiaUvoApiEU.py:490-513` | `GET vehicles/{id}/ccs2/carstatus/latest` (cabeceras por vehículo) y **después** `location/park` (upstream lo llama siempre) |
| Ubicación | `KiaUvoApiEU.py:1095-1119` | `GET vehicles/{id}/location/park` con cabeceras **sin** ccs2 (→ `0`); `resMsg.gpsDetail` o `resMsg`; `coord.lat`, `coord.lon`, `time` compacto `yyyyMMddHHmmss` en hora local EU (`Europe/Berlin`); `coord.lat` falsy = sin posición |
| Lectura forzada CCS2 | `KiaUvoApiEU.py:572-598` | `GET vehicles/{id}/ccs2/carstatus` (despierta; responde un sobre de comando `{retCode,resCode,msgId}`, no estado; sus errores se propagan), `sleep(25)`, `GET …/ccs2/carstatus/latest`, luego `location/park` |
| Forzada sin CCS2 | `KiaUvoApiEU.py:537-549`, `ApiImplType1.py:2303-2314` | otra ruta (`vehicles/{id}/status`) y otro formato: **fuera de alcance** |
| Viajes | `ApiImplType1.py:2351-2373` | `POST vehicles/{id}/tripinfo`, JSON `{"tripPeriodType":0,"setTripMonth":"<yyyyMM>"}` o `{"tripPeriodType":1,"setTripDay":"<yyyyMMdd>"}`, cabeceras por vehículo |
| Viajes del mes | `ApiImplType1.py:2375-2417` | `resMsg.monthTripDayCnt`, `tripDrvTime`, `tripIdleTime`, `tripDist`, `tripAvgSpeed`, `tripMaxSpeed`, `tripDayList[].tripDayInMonth`, `tripDayList[].tripCntDay` |
| Viajes del día | `ApiImplType1.py:2436-2479` | `resMsg.dayTripList[0]` con los cinco totales y `tripList[]` (`tripTime`, `tripDrvTime`, `tripIdleTime`, `tripDist`, `tripAvgSpeed`, `tripMaxSpeed`) |
| Estadísticas | `ApiImplType1.py:2481-2551` | `POST vehicles/{id}/drvhistory`, **dos** peticiones: `{"periodTarget":1}` (histórico, `resMsg.drivingInfo[0]`) y `{"periodTarget":0}` (30 días, `resMsg.drivingInfoDetail[]` con `drivingDate` `yyyyMMdd`, `totalPwrCsp`, `motorPwrCsp`, `climatePwrCsp`, `eDPwrCsp`, `batteryMgPwrCsp`, `regenPwr`, `calculativeOdo`; y `resMsg.drivingInfo[]` con `drivingPeriod`). Upstream solo la llama en EV/PHEV (`KiaUvoApiEU.py:515-534`) |
| 4002 | `ApiImplType1.py:92-112` | `DeviceIDError` → vuelve a registrar el dispositivo **una vez** y reintenta; sin plan B si el registro falla (`:2259-2287`) |
| Envoltorio de error | `ApiImplType1.py:115-175` | ya portado en #3 |

**Códigos de límite** — `EU_ERROR_CODE_TABLE.md` de upstream (no está en `125bf82`; leído de `main` con
`gh api repos/Hyundai-Kia-Connect/hyundai_kia_connect_api/contents/EU_ERROR_CODE_TABLE.md`, último commit que lo toca
`02934d9`; copia en el scratchpad `up-errtable/`). Tabla B (respuestas SPA, las de la región 1): `4292`
MaximumRequestsReached (`:118`), `5091` ControlRequestExceeded (`:120`), `BK02` BlockedByRateLimit (`:134`), `BK03`
WarnedByRateLimit (`:135`), `E200` ControlRequestExceededPerDay (`:152`). Tabla A (GSPA, región 9): `429-000` a
`429-004` (`:78-82`). `BK01` BlockedByCenter (`:133`) **no** es de límite.

---

## Contraste de la investigación

No hubo informe de exploración para esta tarea. Se contrasta lo que dan por hecho el plan de la v1 (§A T5, §C.6, §C.7) y
el de #6 con la fuente primaria.

| Punto | Qué dicen los planes previos | Fuente primaria | Conclusión |
|---|---|---|---|
| Códigos de límite | `4292`, `429-004`, `BK02`, `BK03` (§C.6, citando la tabla de errores) | `EU_ERROR_CODE_TABLE.md:78-82,118,120,134-135,152` @ `02934d9` | **corregido y completado**: además `5091` (ya en `ApiError`) y `E200`; `429-004` es de la región 9 (se acepta igual, toda la familia `429-xxx`) |
| Estado cacheado y forzado | `ccs2/carstatus/latest` y `ccs2/carstatus` | `KiaUvoApiEU.py:492,587` | **verificado** |
| Espera tras despertar | 25 s y relectura de `/latest` | `KiaUvoApiEU.py:589-591` | **verificado** |
| Ubicación | `location/park` | `KiaUvoApiEU.py:1096` | **verificado**; con cabeceras sin ccs2 (detalle nuevo) |
| `tripinfo` mes/día | existe | `ApiImplType1.py:2351-2479` | **verificado** (forma). Que responda algo útil en ICE/HEV: **no verificado** |
| `drvhistory` | «estadísticas», una llamada (§A T5) | `ApiImplType1.py:2481-2551` | **corregido**: son dos peticiones (`periodTarget` 1 y 0). Aquí se exponen por separado (una petición cada una). En ICE/HEV **no verificado**: upstream no la llama |
| 12 V | `Electronics.AutoCut.BatteryPreWarning` o < 70 % (P8, asumido) | `Ccs2StatusMapper.kt:225-239` | **verificado** que el dato existe; el umbral del 70 % lo decide Tomás (Q7-2, revisión 2) |
| Día del contador | día natural en `Europe/Madrid` (§C.6) | sin fuente: Kia no publica cuándo reinicia su cuota | **asumido**; el bloqueo por código de límite usa un criterio más conservador (Decisión 4) |
| Cuota real de Kia | 200/día, wiki comunitaria | sin fuente oficial | **no verificado**; por eso el tope local es la mitad |
| Re-registro ante 4002 | pendiente de #6 | `ApiImplType1.py:92-112` | **verificado**: una vez, y reintento de la llamada |
| `Authorization` de `ccapi` | — | `KiaUvoApiEU.py:365,476` (`"Bearer " + ccs_token`) y `CciResponseParser.kt:76-82` (se guarda sin prefijo) | **verificado**: el lector antepone «Bearer » al token guardado (quitando uno previo si lo trajera, como `KiaAuthApi.bare`) |

---

## Decisión

**Un lector en dos capas, como #6.** En `core/` (Kotlin puro): el presupuesto (`core/budget/`), el orquestador de
lecturas `VehicleReader` y los modelos y parsers nuevos (`core/read/`, `core/api/`). En `data/`: el cliente OkHttp
`KiaReadApi` (`data/net/`, sin `android.*`) y el almacén del presupuesto en Preferences DataStore **sin cifrar**
(`data/budget/`). Una sola instancia de `RequestBudget` hace de `RequestGate` para `KiaAuthApi` y para `KiaReadApi`.

Piezas y por qué:

1. **`RequestBudget` implementa `RequestGate`.** `tryAcquire()` comprueba y suma en **una** transacción de DataStore
   (`edit`): día nuevo → contador a 0; bloqueo vigente o contador ≥ tope → `false`; si no, `+1` y `true`. Cuenta
   **antes** de enviar: una petición que luego falla por red ya ha contado. Un fallo de E/S del almacén → `false`
   (cerrado ante el fallo). Tope por defecto 100, configurable de 50 a 150 (`setDailyLimit`; Q7-3, decisión de Tomás).
2. **Sin reintentos ocultos.** OkHttp ya no reintenta (`retryOnConnectionFailure(false)`, sin redirecciones ni
   `Authenticator`). Los únicos reenvíos son los **explícitos y acotados** de §C.6, y cada uno pasa por el presupuesto:
   como mucho **un** ciclo 401/AUTH → `SessionManager.onAccessRejected` → reintento, y como mucho **un** 4002 →
   `SessionManager.onDeviceRejected` → reintento, por operación. Una operación envía su petición de datos 3 veces como
   máximo. Ni red caída, ni 5xx, ni código de límite se reintentan. **Excepción, el despertar de la lectura forzada**
   (S4): como mucho **un** reenvío, y solo tras AUTH. Con un 4002 no se reenvía: se devuelve el error y la siguiente
   lectura normal hará el nuevo registro.
3. **Single-flight por operación.** `VehicleReader` guarda un `Deferred` por clave (operación, vehículo, parámetro): un
   doble toque devuelve el mismo resultado con **una** petición. La entrada se quita del mapa en un `finally` al
   terminar, así que no queda una caché oculta (S3). La renovación ya es *single-flight* en `SessionManager`.
4. **Día y bloqueo.** El contador y las lecturas forzadas usan el **día natural de `Europe/Madrid`** (§C.6). Ante un
   código de límite de Kia, el bloqueo dura hasta la **más tardía** de dos horas: las 00:00 del día siguiente en
   `Europe/Madrid` y las 00:00 del día siguiente en UTC. En la práctica, hasta la 01:00 (invierno) o las 02:00 (verano)
   de España; si el código llega entre las 00:00 de Madrid y las 00:00 UTC, hasta la medianoche siguiente de Madrid.
   Motivo: Kia no publica a qué hora reinicia su cuota; si la reinicia en UTC y la app desbloquea a medianoche de Madrid,
   la primera hora del día volvería a chocar con el límite (y `BK02` es «bloqueado»). Cubrir las dos cuesta como
   mucho dos horas de espera (Q7-1: decisión de Tomás, con el acuerdo del auditor).
5. **Qué es «código de límite» o «de bloqueo».** En `ccapi`, también en el registro del dispositivo (S1):
   - `retCode "F"` con `resCode` en `{4292, 5091, BK02, BK03, E200}` o de la forma `429-NNN` → `ServerErrorKind.RATE_LIMIT`;
   - `BK01` (BlockedByCenter) → `ServerErrorKind.ACCOUNT_BLOCKED` (S6);
   - HTTP 429 con cualquier cuerpo.

   En el login: HTTP 429 en cualquier paso, y el bloqueo del WAF («abusing», `AuthError.Blocked`). `BK03` es un aviso,
   pero se trata como bloqueo, y lo mismo el WAF y `BK01` (Q7-4: decisión de Tomás; el auditor extiende el criterio de
   prudencia a `BK01`). Al detectarlo, `RequestGate.reportRateLimited()` fija el bloqueo hasta mañana (Decisión 4) y la
   operación en curso termina sin más peticiones. **En el registro del dispositivo no hay plan B** (UUID aleatorio) con
   estos errores: el login se corta ahí (S1).
6. **Lectura forzada** (`VehicleReader.forceRefresh`), solo por llamada explícita y solo en vehículos CCS2
   (`ccs2ProtocolSupport` distinto de `null` y de `0`; si no, `Unsupported` sin peticiones). Guardas, en este orden y
   sin enviar nada si fallan:
   - **Batería 12 V** del último `BatterySnapshot` leído **en este proceso** (Q7-2, decisión de Tomás). Exige nivel
     conocido y ≥ 70 %, sin `autoCutPreWarning` ni `failWarning`. Sin instantánea o sin nivel → `BATTERY_UNKNOWN`.
     Dato con `updatedAt` null o de más de 24 h → `BATTERY_STALE` (S2): un coche aparcado días es justo el caso en que
     despertarlo vacía la 12 V.
   - **Grant**.
   - **`ForceRefreshGuard.tryStart`**, en **una** transacción. Comprueba el cupo de forzadas (como mucho 2 por día de
     Madrid y 1 cada 30 min desde la anterior) y el presupuesto (no bloqueado y con al menos 2 peticiones libres). Si
     todo cabe, apunta el intento y **reserva** las 2 peticiones: `used + 2` y dos `PrepaidPermit` de un solo uso
     (S5). Así una operación concurrente no puede gastar el hueco entre despertar y releer.

   Después: despertar (`GET …/ccs2/carstatus`, sobre de comando; consume el primer permiso), `delay(25 s)` y
   `GET …/ccs2/carstatus/latest` (consume el segundo). El intento y las 2 peticiones reservadas cuentan aunque falle
   algo después: no se devuelven. No llama a `location/park` (lo pide la UI si quiere: una petición más).
7. **Primitivas de una petición.** Cada método público de `VehicleReader` hace **una** petición de datos (salvo
   `forceRefresh`, dos). A diferencia de upstream, `cachedStatus` no encadena `location/park` ni `drvhistory`: la UI de
   #9 decide qué pide y el coste de cada pantalla es visible. `drivingHistory` recibe el periodo (`ALL_TIME` = 1,
   `LAST_30_DAYS` = 0).
8. **El perfil viaja en el `AccessGrant`.** `AccessGrant(ccsAccessToken, deviceId, profile)`: token, `deviceId` y
   perfil salen juntos, de la misma lectura bajo el `Mutex`, y el lector no toca el almacén. `toString` sigue redactado.
9. **4002 → `SessionManager.onDeviceRejected(rejected)`.** Si el `deviceId` guardado sigue siendo el del grant
   rechazado, llama a `registerDevice` (una petición), guarda el nuevo y devuelve el grant con él; si ya cambió, devuelve
   el grant actual. Si el registro falla, devuelve el error (upstream no tiene plan B aquí). Si el fallo es de límite o
   de bloqueo, es `AuthError.RateLimited` o `Blocked`, y el presupuesto ya ha quedado cerrado (S1).
10. **`LoginThrottle` persistido** en el mismo almacén que el presupuesto: 3 `InvalidCredentials` seguidos → 15 min,
    también entre arranques. Sus métodos pasan a `suspend`. Un fallo de E/S no lo bloquea (el presupuesto ya cierra
    toda petición en ese caso).
11. **Sin segundo plano.** Ni WorkManager, ni `Service`, ni `BroadcastReceiver`, ni `AlarmManager`, ni bucles
    periódicos: lo vigila un test de fuentes y del manifiesto.

### Qué se guarda en disco y por qué sin cifrar

Se guarda un fichero nuevo, `request_limits` (Preferences DataStore, en `files/datastore/`), con **solo**: el día y el
contador del presupuesto, el tope elegido, la hora hasta la que dura un bloqueo de Kia, el día, el número y la hora de
la última lectura forzada, y el contador y la hora de fin del bloqueo de login (claves exactas en el Contrato). **Ningún
dato del coche** (ni estado, ni ubicación, ni viajes, ni `vehicleId`, ni VIN), ni de la cuenta, ni historial de
peticiones: los datos del coche siguen solo en memoria (§C.1). En memoria, `VehicleReader` guarda de cada vehículo
**solo** un `BatterySnapshot` (nivel, dos avisos y hora del dato) para la guarda de 12 V, nunca el `VehicleStatus` ni
su `raw`, que puede llevar la posición (S3).

**Sin cifrar**, por estas razones:

- **No es secreto ni dato personal**: son contadores y tres marcas de tiempo. Lo más sensible es la hora de la última
  lectura forzada, un metadato de uso que no sale del sandbox de la app y queda fuera del backup (reglas que excluyen
  `root` entero y `allowBackup="false"`).
- **Debe sobrevivir a «Cerrar sesión».** `AccountSecrets.logout()` borra todas las entradas de `SecureStore` **y la
  clave** (ADR-0003). Si el contador viviera ahí, cerrar e iniciar sesión lo pondría a cero y el tope no serviría (y Kia
  sí recuerda lo gastado). Un fichero aparte y sin la clave de Keystore no depende del ciclo de la sesión.
- **Debe poder leerse siempre.** La clave de `SecureStore` exige el móvil desbloqueado (API 28+) y puede quedar
  `KeyUnavailable` para siempre (ADR-0003). Con el contador cifrado, en esos casos habría que elegir entre no contar
  (abierto) o no llamar nunca (cerrado sin salida).
- **Cifrar no añade integridad útil**: el riesgo que se cubre es que la app gaste la cuota de la cuenta del propio
  usuario, no un atacante. Quien puede borrar los datos de la app borra igual un fichero cifrado. `SecureEntry` es un
  conjunto cerrado para secretos de la cuenta, y esto no lo es.

Lo que no protege, y se acepta (va al ADR): borrar los datos de la app o reinstalarla pone el contador a cero; adelantar
el reloj del móvil adelanta el día. **Atrasarlo no lo reinicia**: si el día actual es anterior al guardado, se conserva
el contador. Un fichero ilegible o con valores imposibles se trata como presupuesto agotado hasta el día siguiente
(cerrado, con salida).

### Alternativas descartadas

- **Contador en `SecureStore`** (nueva `SecureEntry`): se borraría con `logout()` y dependería de la clave de Keystore
  (ver arriba). Descartada.
- **`datastore-tink` u otro cifrado aparte**: dependencia nueva para datos que no son secretos. Descartada.
- **Contador solo en memoria**: se reinicia al matar el proceso. Contradice #7 («persistido»). Descartada.
- **Un interceptor de OkHttp que cuente**: es síncrono y no puede consultar DataStore sin bloquear; además #6 ya
  decidió que cada petición pasa por `RequestGate` en código `suspend`. Descartada.
- **Desbloqueo a medianoche de Madrid tras un código de límite**: si Kia reinicia en UTC, vuelve a chocar. Descartada a
  favor de la Decisión 4. **Bloqueo de 24 h desde el código**: más largo sin motivo. Descartada.
- **Contar «operaciones» y no peticiones**: una renovación o un reintento quedarían sin contar. Descartada (§C.6).
- **`cachedStatus` que encadene ubicación y estadísticas, como upstream**: 2-4 peticiones por toque, sin control desde
  la UI. Descartada (Decisión 7).
- **Presupuesto por cuenta o por vehículo**: no se sabe cómo cuenta Kia. Uno global por instalación es lo conservador.
- **`kotlinx-coroutines-test`**: no hace falta; el retardo de 25 s y el reloj se inyectan. Sin dependencias nuevas.

**ADR: sí** — `docs/adr/0005-presupuesto-de-peticiones.md`. Elige entre alternativas reales (dónde y cómo persistir,
cifrado o no, zona del día) con consecuencias que duran: el formato del fichero y la política los heredan #8 a #10. Lo
redacta el `documenter` con:

- **Contexto**: API no oficial con cuota diaria desconocida (comunitaria 200, sin fuente); bloqueos de cuenta por
  abuso (`BK02`, WAF); repo público; la primera prueba real es #8; los datos del coche no van a disco (§C.1).
- **Decisión**: puntos 1, 2, 4, 5, 6, 10 y 11, y «Qué se guarda en disco y por qué sin cifrar».
- **Opciones**: tabla con las alternativas descartadas de arriba (contador en `SecureStore`, Tink, memoria,
  interceptor, desbloqueo a medianoche de Madrid, 24 h, por cuenta/vehículo).
- **Consecuencias**: el formato v1 de `request_limits` queda fijado (cambiarlo exige subir `v`); borrar datos o
  reinstalar reinicia el contador; adelantar el reloj adelanta el día; la cuota real, la hora de reinicio de Kia y que
  `tripinfo`/`drvhistory` respondan en ICE/HEV siguen **no verificados** hasta #8; revisar si Kia publica su cuota o si
  el uso real muestra que 100 se queda corto.
  - Se asume que un 401 sobre el despertar no despierta el coche, y por eso se permite un reenvío tras AUTH. Un 4002
    no se reenvía (S4). **No verificado.**
  - Las 2 peticiones reservadas para una lectura forzada no se devuelven si el despertar falla (S5).
  - Una lectura forzada exige un dato de 12 V de menos de 24 h (S2).
  - `BK01`, `BK03` y el WAF bloquean hasta mañana, como un código de límite (Q7-4 y S6).

---

## Contrato

### Dependencias

Ninguna nueva. Se usan las de #4 y #6: `datastore-preferences` 1.3.0, `okhttp` 5.5.1, `kotlinx-coroutines-core`
1.11.0, `kotlinx-serialization-json` 1.13.0 y, en test, `mockwebserver3` 5.5.1 y `junit` 4.13.2.
`gradle/libs.versions.toml` y `app/build.gradle.kts` **no cambian**.

### `core/auth/` — cambios

```kotlin
// AuthResult.kt (S1, S6, Q7-4)
/** Código de límite de ccapi (RATE_LIMIT) en un paso de auth; el gate ya está cerrado hasta mañana. */
data object RateLimited : AuthError()
//   userMessage: «Kia ha rechazado la petición por exceso de uso. La app no volverá a llamar hasta mañana.»
// Blocked (WAF y, desde #7, ACCOUNT_BLOCKED en el registro) cambia su userMessage a:
//   «Kia ha bloqueado el acceso. La app no volverá a llamar hasta mañana; si sigue pasando, revisa la cuenta en la
//   web o la app de Kia.»

// RequestGate.kt
fun interface RequestGate {
    /** Se llama antes de CADA petición HTTP (también cada salto de redirección). false = no enviar. */
    suspend fun tryAcquire(): Boolean

    /** Kia ha respondido un código de límite (HTTP 429, resCode de límite o bloqueo del WAF). Por defecto, nada. */
    suspend fun reportRateLimited() {}

    companion object { val UNLIMITED: RequestGate = RequestGate { true } }   // solo tests (WiringRulesTest)
}

// Tokens.kt — el perfil viaja con el token (Decisión 8). toString sigue "AccessGrant(<redactado>)".
class AccessGrant(val ccsAccessToken: String, val deviceId: String, val profile: SigningProfile)

// LoginThrottle.kt — persistido (Decisión 10). Sin @Synchronized: la atomicidad la da LimitsStore.update.
class LoginThrottle(
    private val store: LimitsStore,
    private val clock: () -> Long,
    val maxFailures: Int = 3,
    val lockMillis: Long = 15 * 60_000L,
) {
    /** null si no está bloqueado, si el estado es `corrupt` o si falla la E/S. Al vencer, pone fallos y fin a cero. */
    suspend fun blockedUntil(): Long?
    /** fallos+1; al llegar a maxFailures, loginLockedUntil = clock() + lockMillis. E/S fallida: se ignora. */
    suspend fun recordInvalidCredentials()
    /** fallos = 0 y sin bloqueo. */
    suspend fun reset()
}

// SessionManager.kt
class SessionManager(
    private val account: AccountSecrets,
    private val api: AuthApi,
    private val clock: () -> Long,          // ya sin valor por defecto
    private val throttle: LoginThrottle,    // obligatorio: nada de throttle en memoria en src/main
) {
    // login, accessGrant, onAccessRejected, logout, importSigningProfile, forgetPassword, state: sin cambios de firma.
    // accessGrant/onAccessRejected devuelven AccessGrant con el perfil (loadProfile() también en el camino rápido;
    // sin perfil → SigningProfileMissing, perfil inválido → SigningProfileInvalid, sin peticiones).

    /**
     * #7, ante un 4002 de ccapi con ese grant, bajo el Mutex y con la época (como onAccessRejected):
     * - si el DEVICE_ID guardado ya no es rejected.deviceId → devuelve accessGrant() actual;
     * - si sigue siéndolo → api.registerDevice(perfil) (una petición): Success → comprobar época, saveDeviceId,
     *   AccessGrant(token actual, nuevo deviceId, perfil); Failure → ese AuthError (sin plan B aleatorio; con
     *   RateLimited o Blocked el gate ya está cerrado, S1); saveDeviceId false → StorageUnavailable.
     */
    suspend fun onDeviceRejected(rejected: AccessGrant): AuthResult<AccessGrant>
}
// fullLogin (S1): registerDevice con Network, BudgetExhausted, RateLimited o Blocked → se devuelve ese error SIN plan B
// y sin más pasos. allowsRelogin(RateLimited) y allowsRelogin(Blocked) = false.
```

### `core/budget/` — Kotlin puro (nuevo)

```kotlin
// LimitsState.kt
/** Todo lo persistido en request_limits. corrupt = el fichero o algún valor no se pudo interpretar. */
data class LimitsState(
    val budgetDay: LocalDate?,              // día de Madrid del contador; null = nunca se ha contado
    val used: Int,
    val dailyLimit: Int,
    val serverBlockedUntilEpochMillis: Long?,
    val forcedDay: LocalDate?,
    val forcedCount: Int,
    val lastForcedAtEpochMillis: Long?,
    val loginFailures: Int,
    val loginLockedUntilEpochMillis: Long?,
    val corrupt: Boolean = false,
) {
    companion object {
        val DEFAULT = LimitsState(null, 0, RequestBudget.DEFAULT_DAILY_LIMIT, null, null, 0, null, 0, null)
    }
}

interface LimitsStore {
    /** Estado actual; null si falla la lectura (IOException). Nunca lanza (salvo CancellationException). */
    suspend fun read(): LimitsState?
    /**
     * Transacción atómica: [transform] recibe el estado actual y devuelve (nuevo estado, resultado). Escribe el nuevo
     * estado si es distinto. null si falla la E/S (no se escribe nada). [transform] no debe tener efectos.
     */
    suspend fun <T : Any> update(transform: (LimitsState) -> Pair<LimitsState, T>): T?
}

// BudgetCalendar.kt
object BudgetCalendar {
    val ZONE: ZoneId = ZoneId.of("Europe/Madrid")
    fun dayOf(epochMillis: Long): LocalDate
    /** Inicio del día siguiente en ZONE, en epoch ms. */
    fun startOfNextDay(epochMillis: Long): Long
    /** Fin de un bloqueo por código de límite: max(00:00 del día siguiente en ZONE, 00:00 del día siguiente en UTC). */
    fun serverUnlockAt(epochMillis: Long): Long
}

// RequestBudget.kt
data class BudgetStatus(
    val day: LocalDate,
    val used: Int,
    val dailyLimit: Int,
    val serverBlockedUntilEpochMillis: Long?,
    val forcedToday: Int,
    val nextForcedAllowedAtEpochMillis: Long?,   // null = permitida ya (por cupo e intervalo; la batería aparte)
) {
    val remaining: Int get() = if (serverBlockedUntilEpochMillis != null) 0 else maxOf(0, dailyLimit - used)
}

class RequestBudget(private val store: LimitsStore, private val clock: () -> Long) : RequestGate {
    /** Ver Decisión 1 y «Reglas del presupuesto». */
    override suspend fun tryAcquire(): Boolean
    /** serverBlockedUntil = max(actual, BudgetCalendar.serverUnlockAt(now)). E/S fallida: se ignora (el gate ya cierra). */
    override suspend fun reportRateLimited()
    /** Lectura sin escribir, con el cambio de día aplicado en memoria. null si falla la E/S o el estado es corrupt. */
    suspend fun status(): BudgetStatus?
    /** true si [limit] ∈ MIN..MAX y se guardó. No toca used ni el bloqueo. */
    suspend fun setDailyLimit(limit: Int): Boolean

    companion object {
        const val DEFAULT_DAILY_LIMIT = 100
        const val MIN_DAILY_LIMIT = 50   // Q7-3, decisión de Tomás
        const val MAX_DAILY_LIMIT = 150
    }
}

// LimitsRules.kt (internal) — reglas comunes a RequestBudget, ForceRefreshGuard y status() (S5).
internal object LimitsRules {
    /** Pasos 2 y 3 de «Reglas del presupuesto» y cambio de día de las forzadas; pura, sin E/S. */
    fun rollover(state: LimitsState, nowMillis: Long): LimitsState
}

// ForceRefreshGuard.kt
enum class ForceDenial { DAILY_LIMIT, TOO_SOON, BATTERY_LOW, BATTERY_UNKNOWN, BATTERY_STALE, BUDGET, STORAGE }

/** Una petición ya contada (S5). consume() da true UNA sola vez. Solo la construye ForceRefreshGuard (WiringRulesTest). */
class PrepaidPermit internal constructor() {
    fun consume(): Boolean          // AtomicBoolean.compareAndSet(false, true)
    override fun toString(): String = "PrepaidPermit"
}

sealed interface ForceDecision {
    class Allowed(val wake: PrepaidPermit, val latest: PrepaidPermit) : ForceDecision
    data class Denied(val reason: ForceDenial, val retryAtEpochMillis: Long?) : ForceDecision
}

/** Lo único que VehicleReader guarda en memoria de cada vehículo (S3). */
data class BatterySnapshot(val battery: Battery12V, val updatedAt: Instant?) {
    companion object { fun of(status: VehicleStatus) = BatterySnapshot(status.battery12v, status.updatedAt) }
}

object Battery12VPolicy {
    const val MIN_PERCENT = 70                           // Q7-2, decisión de Tomás
    const val MAX_AGE_MILLIS = 24 * 60 * 60_000L         // S2
    /**
     * null = apta. Sin instantánea o sin percent → BATTERY_UNKNOWN; percent < 70, autoCutPreWarning o failWarning
     * true → BATTERY_LOW; updatedAt null o nowMillis - updatedAt > MAX_AGE_MILLIS → BATTERY_STALE (en ese orden:
     * UNKNOWN, LOW, STALE). Un updatedAt en el futuro cuenta como edad 0.
     */
    fun evaluate(snapshot: BatterySnapshot?, nowMillis: Long): ForceDenial?
}

class ForceRefreshGuard(private val store: LimitsStore, private val clock: () -> Long) {
    /**
     * UNA transacción (S5): LimitsRules.rollover; después, por orden:
     * - corrupt o E/S → STORAGE.
     * - serverBlockedUntil vigente → BUDGET (retryAt = serverBlockedUntil); used + 2 > dailyLimit → BUDGET
     *   (retryAt = startOfNextDay).
     * - forcedCount ≥ 2 → DAILY_LIMIT (retryAt = startOfNextDay).
     * - lastForcedAt > now (reloj atrasado) → TOO_SOON, retryAt = now + 30 min, y se escribe lastForcedAt = now.
     * - now < lastForcedAt + 30 min → TOO_SOON (retryAt = lastForcedAt + 30 min).
     * - Si no: used += 2, forcedCount += 1, lastForcedAt = now → Allowed(dos PrepaidPermit nuevos).
     */
    suspend fun tryStart(): ForceDecision

    companion object {
        const val MAX_PER_DAY = 2
        const val MIN_INTERVAL_MILLIS = 30 * 60_000L
    }
}
```

**Reglas del presupuesto (`tryAcquire`, una sola transacción):**

1. `corrupt` → escribe el estado cerrado: `budgetDay = hoy`, `used = dailyLimit = 100`, `serverBlockedUntil =
   serverUnlockAt(now)`, `forcedDay = hoy`, `forcedCount = 2`, `lastForcedAt = now`, sin bloqueo de login,
   `corrupt = false`; devuelve `false`.
2. (`LimitsRules.rollover`) `hoy = dayOf(now)`. `budgetDay == null` o `hoy > budgetDay` → `used = 0`, `budgetDay =
   hoy`. `hoy < budgetDay` (reloj atrasado) → `budgetDay = hoy`, `used` **se conserva**. Igual con `forcedDay` y
   `forcedCount`.
3. `serverBlockedUntil != null`: si `now < serverBlockedUntil` → `false`; si no, se borra.
4. `used ≥ dailyLimit` → `false`.
5. `used + 1`, `true`.
6. `update` devuelve null (E/S) → `false`.

### `data/budget/` — almacén (nuevo)

```kotlin
// DataStoreLimitsStore.kt — sin android.*; se prueba con InMemoryPreferencesDataStore. Solo captura IOException.
class DataStoreLimitsStore(private val dataStore: DataStore<Preferences>) : LimitsStore

// LimitsStoreFactory.kt — android.*; SOLO la llama AppContainer.
object LimitsStoreFactory {
    const val FILE_NAME = "request_limits"
    fun create(context: Context): LimitsStore
}
// private val Context.limitsDataStore by preferencesDataStore(name = FILE_NAME,
//     corruptionHandler = ReplaceFileCorruptionHandler { preferencesOf(LimitsCodec.CORRUPT to true) })
```

**Formato v1 del fichero `request_limits`** (claves de Preferences, nombres literales):

| Clave | Tipo | Valor |
|---|---|---|
| `v` | int | `1` |
| `budget_day` | string | ISO `yyyy-MM-dd` (día de Madrid) |
| `budget_used` | int | ≥ 0 |
| `budget_limit` | int | 50..150 (ausente = 100) |
| `server_blocked_until` | long | epoch ms (ausente = sin bloqueo) |
| `forced_day` | string | ISO `yyyy-MM-dd` |
| `forced_count` | int | ≥ 0 |
| `last_forced_at` | long | epoch ms |
| `login_failures` | int | ≥ 0 |
| `login_locked_until` | long | epoch ms |
| `corrupt` | boolean | solo lo escribe el `corruptionHandler` |

Decodificación: fichero vacío → `LimitsState.DEFAULT` (primera instalación, **no** corrupto). Es `corrupt = true` si:
`corrupt` es `true`; `v` presente y distinto de 1, o ausente con alguna otra clave presente; un día que no se parsea;
`budget_used` presente sin `budget_day`; un entero negativo; `budget_limit` fuera de 50..150. La codificación escribe
siempre `v = 1` y elimina las claves cuyo valor es null.

### `core/api/` — modelos y parsers nuevos

```kotlin
// TripModels.kt
/** location/park. Coordenadas 0/0 o ausentes → null (como upstream). toString: posición "<redactado>", sin raw. */
data class ParkLocation(val latitude: Double?, val longitude: Double?, val time: Instant?, val raw: JsonObject)

/** Unidades no verificadas: se exponen tal cual llegan. */
data class TripSummary(val driveTime: Double?, val idleTime: Double?, val distance: Double?,
                       val averageSpeed: Double?, val maxSpeed: Double?)
data class DayTripCount(val day: String?, val tripCount: Int?)            // tripDayInMonth tal cual
data class MonthTrips(val month: YearMonth, val summary: TripSummary?, val days: List<DayTripCount>, val raw: JsonObject)
data class Trip(val time: String?, val summary: TripSummary)              // tripTime tal cual
data class DayTrips(val day: LocalDate, val summary: TripSummary?, val trips: List<Trip>, val raw: JsonObject)

enum class DrivingPeriod(val periodTarget: Int) { LAST_30_DAYS(0), ALL_TIME(1) }
data class DrivingPeriodStats(val drivingPeriod: Int?, val totalConsumed: Double?, val regenerated: Double?,
                              val distance: Double?)
data class DailyDrivingStats(val date: LocalDate?, val totalConsumed: Double?, val engineConsumption: Double?,
                             val climateConsumption: Double?, val electronicsConsumption: Double?,
                             val batteryCareConsumption: Double?, val regenerated: Double?, val distance: Double?)
data class DrivingHistory(val period: DrivingPeriod, val periods: List<DrivingPeriodStats>,
                          val daily: List<DailyDrivingStats>, val raw: JsonObject)
// Todas las clases con raw: toString sin raw (como VehicleStatus).

// KiaResponseParser.kt — añadidos, mismo envoltorio parse() y misma regla de accesores
fun parseParkLocation(body: String, httpStatus: Int? = null): ApiResult<ParkLocation>       // resMsg.gpsDetail ?: resMsg
fun parseMonthTrips(body: String, month: YearMonth, httpStatus: Int? = null): ApiResult<MonthTrips>
fun parseDayTrips(body: String, day: LocalDate, httpStatus: Int? = null): ApiResult<DayTrips>
fun parseDrivingHistory(body: String, period: DrivingPeriod, httpStatus: Int? = null): ApiResult<DrivingHistory>
/** Sobre de comando (despertar): éxito si el envoltorio no es de error; no exige resMsg. */
fun parseAck(body: String, httpStatus: Int? = null): ApiResult<Unit>

// TripStatsMapper.kt (internal, derivado de ApiImplType1.py) — el mapeo de los cuatro anteriores.
```

Reglas de mapeo (todo tolerante, lo que no se entiende es null, nunca lanza):

- `ParkLocation`: `coord.lat`/`coord.lon` con `JsonPaths.double`; si faltan o ambas son `0.0` → las dos null. `time`
  compacto de 14 dígitos en `Ccs2StatusMapper.EU_DATA_ZONE`; otro formato → null.
- `MonthTrips`: si `monthTripDayCnt > 0` o `tripDayList` no vacío → `summary` con `tripDrvTime`, `tripIdleTime`,
  `tripDist`, `tripAvgSpeed`, `tripMaxSpeed` y `days` de `tripDayList`; si no, `summary = null` y `days` vacío.
  `resMsg` presente sin esos campos → éxito vacío (no `MISSING_PAYLOAD`).
- `DayTrips`: `dayTripList[0]` (si existe) da el `summary` y `tripList` los `Trip`; sin `dayTripList` → éxito vacío.
- `DrivingHistory`: `resMsg.drivingInfo[]` → `periods` (`drivingPeriod`, `totalPwrCsp`, `regenPwr`, `calculativeOdo`,
  también `calculativeodo`), `resMsg.drivingInfoDetail[]` → `daily` (`drivingDate` `yyyyMMdd`, `totalPwrCsp`,
  `motorPwrCsp`, `climatePwrCsp`, `eDPwrCsp`, `batteryMgPwrCsp`, `regenPwr`, `calculativeOdo`).
- `parseAck`: pasos 1-7 del envoltorio actual; en el 8 devuelve `Success(Unit)` sin mirar `resMsg`.

`ApiError.kt` — `ServerErrorKind.fromResCode`: `RATE_LIMIT` para `"5091"`, `"4292"`, `"BK02"`, `"BK03"`, `"E200"` y
cualquier código que case `^429-\d{3}$`; valor nuevo **`ACCOUNT_BLOCKED`** para `"BK01"` (S6). El resto, igual.

### `core/read/` — lector (nuevo)

```kotlin
// ReadApi.kt — lo implementa KiaReadApi; los tests, FakeReadApi.
sealed interface CallOutcome<out T> {
    /** Hubo respuesta. result = lo que dio el parser con ese cuerpo y ese código. */
    data class Answered<T>(val httpStatus: Int, val result: ApiResult<T>) : CallOutcome<T>
    /** El RequestGate dijo que no: no se envió nada. */
    data object NotSent : CallOutcome<Nothing>
    /** IOException (incluye timeouts). */
    data object NetworkFailure : CallOutcome<Nothing>
}

interface ReadApi {
    suspend fun vehicles(grant: AccessGrant): CallOutcome<List<Vehicle>>
    /** permit != null y consume() true → no se consulta el gate (petición ya contada, S5). */
    suspend fun cachedStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit? = null): CallOutcome<VehicleStatus>
    suspend fun parkLocation(grant: AccessGrant, vehicle: Vehicle): CallOutcome<ParkLocation>
    suspend fun monthTrips(grant: AccessGrant, vehicle: Vehicle, month: YearMonth): CallOutcome<MonthTrips>
    suspend fun dayTrips(grant: AccessGrant, vehicle: Vehicle, day: LocalDate): CallOutcome<DayTrips>
    suspend fun drivingHistory(grant: AccessGrant, vehicle: Vehicle, period: DrivingPeriod): CallOutcome<DrivingHistory>
    /** Despertar CCS2. Mismo uso de [permit] que cachedStatus. */
    suspend fun wakeForStatus(grant: AccessGrant, vehicle: Vehicle, permit: PrepaidPermit?): CallOutcome<Unit>
}

// ReadResult.kt
sealed interface ReadResult<out T> {
    class Success<T>(val value: T) : ReadResult<T> { override fun toString() = "Success(<redactado>)" }
    data class Failure(val error: ReadError) : ReadResult<Nothing>
}

/** Ningún campo lleva texto de la respuesta; userMessage propio y en español. */
sealed class ReadError {
    abstract val userMessage: String
    data class Auth(val error: AuthError) : ReadError()                 // userMessage = error.userMessage
    /** Presupuesto local agotado o bloqueo vigente; los números salen de BudgetStatus (null si ilegible). */
    data class BudgetExhausted(val used: Int?, val dailyLimit: Int?, val blockedUntilEpochMillis: Long?) : ReadError()
    /** Kia acaba de responder un código de límite; ya se ha fijado el bloqueo. */
    data class RateLimited(val blockedUntilEpochMillis: Long?) : ReadError()
    /** BK01 o bloqueo del WAF (S6); también fija el bloqueo hasta mañana. */
    data class AccountBlocked(val blockedUntilEpochMillis: Long?) : ReadError()
    data class ForceDenied(val reason: ForceDenial, val retryAtEpochMillis: Long?) : ReadError()
    data object Network : ReadError()
    data class ServerUnavailable(val httpStatus: Int) : ReadError()
    data class Api(val error: ApiError) : ReadError()                   // userMessage = error.userMessage
    data object Unsupported : ReadError()          // lectura forzada en un vehículo sin CCS2
    data object InvalidVehicle : ReadError()       // vehicleId que no casa ^[A-Za-z0-9-]{1,64}$: no se envía
    data object StorageUnavailable : ReadError()   // presupuesto ilegible
    data object Cancelled : ReadError()
}
```

Mensajes (literales, el implementer no los decide):

| Error | `userMessage` |
|---|---|
| `BudgetExhausted` con bloqueo | «Kia ha pedido parar las peticiones. La app no volverá a llamar hasta mañana.» |
| `BudgetExhausted` sin bloqueo | «Se ha alcanzado el límite diario de peticiones a Kia (N de M).» (con `used`/`dailyLimit`; si son null, sin el paréntesis) |
| `RateLimited` | «Kia ha rechazado la petición por exceso de uso. La app no volverá a llamar hasta mañana.» |
| `ForceDenied(DAILY_LIMIT)` | «Ya se han hecho las 2 lecturas forzadas de hoy.» |
| `ForceDenied(TOO_SOON)` | «Espera 30 minutos entre lecturas forzadas.» |
| `ForceDenied(BATTERY_LOW)` | «La batería de 12 V está baja: no se despierta el coche.» |
| `AccountBlocked` | «Kia ha bloqueado el acceso de esta cuenta. La app no volverá a llamar hasta mañana; si sigue pasando, revisa la cuenta en la web o la app de Kia.» |
| `ForceDenied(BATTERY_UNKNOWN)` | «No se conoce el estado de la batería de 12 V: lee antes el estado guardado.» |
| `ForceDenied(BATTERY_STALE)` | «El dato de la batería de 12 V tiene más de 24 horas: no se despierta el coche.» |
| `ForceDenied(BUDGET)` | «No quedan peticiones suficientes hoy para una lectura forzada.» |
| `ForceDenied(STORAGE)` / `StorageUnavailable` | «No se puede leer el contador de peticiones.» |
| `Network` | «No se ha podido conectar con Kia.» |
| `ServerUnavailable` | «El servidor de Kia no responde (HTTP N). Prueba más tarde.» |
| `Unsupported` | «Este coche no admite la lectura forzada.» |
| `InvalidVehicle` | «Identificador de vehículo no válido.» |
| `Cancelled` | «Operación cancelada.» |

```kotlin
// VehicleReader.kt — derivado de KiaUvoApiEU.py y ApiImplType1.py (cabecera MIT).
class VehicleReader(
    private val session: SessionManager,
    private val api: ReadApi,
    private val budget: RequestBudget,
    private val forceGuard: ForceRefreshGuard,
    private val clock: () -> Long,                 // edad del dato de 12 V (S2)
    private val wakeDelayMillis: Long = 25_000L,
) {
    suspend fun vehicles(): ReadResult<List<Vehicle>>
    suspend fun cachedStatus(vehicle: Vehicle): ReadResult<VehicleStatus>     // éxito → guarda BatterySnapshot.of(estado)
    suspend fun parkLocation(vehicle: Vehicle): ReadResult<ParkLocation>
    suspend fun monthTrips(vehicle: Vehicle, month: YearMonth): ReadResult<MonthTrips>
    suspend fun dayTrips(vehicle: Vehicle, day: LocalDate): ReadResult<DayTrips>
    suspend fun drivingHistory(vehicle: Vehicle, period: DrivingPeriod): ReadResult<DrivingHistory>
    /** Solo por petición del usuario. Ver Decisión 6. Éxito → guarda BatterySnapshot.of(estado). */
    suspend fun forceRefresh(vehicle: Vehicle): ReadResult<VehicleStatus>
    /** Cancela lo que esté en marcha, espera y olvida las instantáneas de 12 V. */
    suspend fun cancelAllAndForget()
}
```

**Comportamiento de cada operación (cerrado):**

1. `vehicleId` que no casa `^[A-Za-z0-9-]{1,64}$` → `InvalidVehicle`, sin peticiones.
2. *Single-flight*: clave `(operación, vehicleId, parámetro)`. Con una igual en marcha, se espera a su `Deferred`. Corre
   en un `CoroutineScope(SupervisorJob())` propio: cancelar a un llamante no cancela a los demás. La entrada se quita
   del mapa en un `finally` al terminar (éxito, fallo o cancelación); una llamada posterior hace su propia petición (S3).
3. `session.accessGrant()` (y los fallos de `onAccessRejected`/`onDeviceRejected`): `Failure(BudgetExhausted)` →
   `BudgetExhausted` con `budget.status()`; `Network` → `Network`; `Cancelled` → `Cancelled`; `RateLimited` →
   `RateLimited(status?.serverBlockedUntil)`; `Blocked` → `AccountBlocked(status?.serverBlockedUntil)` (S1, S6); otro →
   `Auth(e)`.
4. Llamada a `api.*`, y clasificación del `CallOutcome`:
   - `NotSent` → `BudgetExhausted` (con `budget.status()`).
   - `NetworkFailure` → `Network`.
   - `Answered(_, Success)` → `Success`.
   - `Answered(code, Failure(e))`, por este orden:
     - **límite**: `code == 429` o `e` es `Server` con `kind == RATE_LIMIT` → `budget.reportRateLimited()` y
       `RateLimited(status?.serverBlockedUntil)`.
     - **bloqueo**: `kind == ACCOUNT_BLOCKED` → `budget.reportRateLimited()` y `AccountBlocked(status?.serverBlockedUntil)`.
     - **auth**: `code == 401` o `e` es `Server` con `kind == AUTH`, y no se ha usado el ciclo → `onAccessRejected(grant)`
       (fallo → paso 3) y se repite la llamada **una** vez con el grant nuevo.
     - **4002**: `kind == DEVICE_ID` y no se ha usado → `onDeviceRejected(grant)` (fallo → paso 3) y se repite **una**
       vez.
     - `code` en 500..599 → `ServerUnavailable(code)`.
     - otro → `Api(e)`.
5. `forceRefresh`: orden de la Decisión 6. `tryStart`: `Denied(STORAGE)` → `StorageUnavailable`; `Denied(BUDGET)` →
   `BudgetExhausted` con `budget.status()`; otras → `ForceDenied`.

   El despertar va con `allowed.wake` y la clasificación del punto 4, con una diferencia (S4): solo se permite el
   reenvío tras AUTH (sin permiso, por el gate). `DEVICE_ID` → `Api(e)`, sin `onDeviceRejected` ni reenvío. Si el
   despertar falla, se devuelve ese error y no se lee `/latest`.

   Después, `delay(wakeDelayMillis)` y `/latest` con `allowed.latest` y la clasificación completa del punto 4 (sus
   reenvíos van por el gate).
6. Código `suspend`: no se captura `Exception` ni `Throwable`; solo la `CancellationException` del *scope* propio, con
   la regla de `SessionManager.runExclusive` (si el cancelado es el llamante, se relanza).

### `data/net/KiaReadApi.kt` (nuevo, derivado)

```kotlin
// Derivado de hyundai_kia_connect_api (MIT), KiaUvoApiEU.py y ApiImplType1.py.
class KiaReadApi(
    private val client: OkHttpClient,
    private val endpoints: KiaEuEndpoints,
    private val gate: RequestGate,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReadApi
```

| Método | Petición (relativa a `{ccapi}`) | `Ccuccs2protocolsupport` | Parser |
|---|---|---|---|
| `vehicles` | `GET api/v1/spa/vehicles` | `0` | `parseVehicles` |
| `cachedStatus` | `GET api/v1/spa/vehicles/{id}/ccs2/carstatus/latest` | `vehicle.ccs2ProtocolSupport ?: 0` | `parseCarStatus` |
| `parkLocation` | `GET api/v1/spa/vehicles/{id}/location/park` | `0` | `parseParkLocation` |
| `monthTrips` | `POST api/v1/spa/vehicles/{id}/tripinfo`, JSON `{"tripPeriodType":0,"setTripMonth":"<yyyyMM>"}` | del vehículo | `parseMonthTrips` |
| `dayTrips` | `POST …/tripinfo`, JSON `{"tripPeriodType":1,"setTripDay":"<yyyyMMdd>"}` | del vehículo | `parseDayTrips` |
| `drivingHistory` | `POST api/v1/spa/vehicles/{id}/drvhistory`, JSON `{"periodTarget":<0\|1>}` | del vehículo | `parseDrivingHistory` |
| `wakeForStatus` | `GET api/v1/spa/vehicles/{id}/ccs2/carstatus` | del vehículo | `parseAck` |

Cabeceras de todas: `Authorization: Bearer <token sin «Bearer » previo>`, `ccsp-service-id` = `profile.ccspServiceId`,
`ccsp-application-id` = `profile.ccspApplicationId`, `Stamp` = `CcapiStamp.compute(profile, clock() / 1000)`,
`ccsp-device-id` = `grant.deviceId`, `Ccuccs2protocolsupport` según la tabla, `User-Agent` = `profile.ccapiUserAgent`.
JSON con `application/json` (literal). **No** se ponen `Host`, `Connection` ni `Accept-Encoding` (OkHttp los gestiona;
poner `Accept-Encoding` a mano desactiva su gzip transparente).

Reglas: las de `KiaAuthApi` (`gate.tryAcquire()` antes de cada `newCall` → `NotSent` si dice que no, **salvo** que
llegue un `PrepaidPermit` y su `consume()` dé `true`: entonces la petición ya está contada y no se consulta el gate; solo `IOException`
→ `NetworkFailure`; `use`; URL solo con `HttpUrl.Builder.addPathSegment(s)` sobre `endpoints.ccapiBase`; el
`vehicleId` con `addPathSegment`, nunca concatenado). Antes de construir la petición se validan `grant.deviceId` con
`HeaderValues.DEVICE_ID`, el token con `HeaderValues.TOKEN` y el `vehicleId` con el patrón del punto 1; si falla →
`Answered(0, Failure(Malformed(UNEXPECTED_SHAPE, null)))` **sin** pasar por el gate. Cuerpo con `peekBody(1 MiB)`.
Con HTTP 429, `gate.reportRateLimited()` antes de devolver (además de lo que haga `VehicleReader`; es idempotente).

### `data/net/KiaAuthApi.kt` — cambios

- En `send`, si `response.code == 429` → `gate.reportRateLimited()` (antes de devolver `Received`).
- En `signIn`, antes de devolver `AuthError.Blocked` → `gate.reportRateLimited()`.
- En `registerDevice` (S1, S6), si el parser da `ApiError.Server` con `kind == RATE_LIMIT` →
  `gate.reportRateLimited()` y `AuthError.RateLimited`; con `kind == ACCOUNT_BLOCKED` → `gate.reportRateLimited()` y
  `AuthError.Blocked`. El resto sigue siendo `Unexpected(REGISTER_DEVICE, …)`.

Nada más cambia (ni rutas ni cabeceras).

### App — `AppContainer.kt`

```kotlin
class AppContainer(context: Context) {
    private val clock: () -> Long = System::currentTimeMillis
    private val secureStore: SecureStore = SecureStoreFactory.create(context)
    private val account = AccountSecrets(secureStore)
    private val limitsStore: LimitsStore = LimitsStoreFactory.create(context)    // ÚNICA llamada en src/main
    private val httpClient: OkHttpClient = KiaHttpClientFactory.create()
    /** Para Ajustes (#8/#9): status() y setDailyLimit(). */
    val budget = RequestBudget(limitsStore, clock)
    private val authApi: AuthApi = KiaAuthApi(httpClient, KiaEuEndpoints.PRODUCTION, budget, clock)
    val session = SessionManager(account, authApi, clock, LoginThrottle(limitsStore, clock))
    val reader = VehicleReader(session, KiaReadApi(httpClient, KiaEuEndpoints.PRODUCTION, budget, clock), budget,
                               ForceRefreshGuard(limitsStore, clock), clock)
    /** «Cerrar sesión» de la UI (#8): primero el lector, después la sesión. */
    suspend fun logout(): Boolean { reader.cancelAllAndForget(); return session.logout() }
}
```

Manifiesto: **sin cambios** (ni permisos, ni `<service>`, ni `<receiver>`).

### Formato de error

Sin excepciones propias. `ReadError` y `AuthError` son valores; ninguno lleva cuerpo, cabeceras, tokens, coordenadas,
`vehicleId` ni VIN. Los `toString` de `ReadResult.Success`, `AccessGrant`, `ParkLocation` y de los modelos con `raw` no
imprimen valores sensibles.

---

## Ficheros

Lista cerrada (rutas de código bajo `app/src/main/java/io/github/techtsantana/kiaconnect/`, tests bajo
`app/src/test/java/io/github/techtsantana/kiaconnect/`). Fuera de ella, el implementer para y avisa.

- **Nuevos (main):**
  - `core/budget/LimitsState.kt` (`LimitsState`, `LimitsStore`)
  - `core/budget/BudgetCalendar.kt`
  - `core/budget/LimitsRules.kt`
  - `core/budget/RequestBudget.kt` (`RequestBudget`, `BudgetStatus`)
  - `core/budget/ForceRefreshGuard.kt` (`ForceRefreshGuard`, `ForceDecision`, `ForceDenial`, `PrepaidPermit`,
    `BatterySnapshot`, `Battery12VPolicy`)
  - `core/read/ReadApi.kt` (`ReadApi`, `CallOutcome`)
  - `core/read/ReadResult.kt` (`ReadResult`, `ReadError`)
  - `core/read/VehicleReader.kt`
  - `core/api/TripModels.kt`
  - `core/api/TripStatsMapper.kt`
  - `data/net/KiaReadApi.kt`
  - `data/budget/DataStoreLimitsStore.kt` (con `LimitsCodec` interno)
  - `data/budget/LimitsStoreFactory.kt`
- **Modificados (main):**
  - `core/api/ApiError.kt`, `core/api/KiaResponseParser.kt`
  - `core/auth/RequestGate.kt`, `core/auth/Tokens.kt`, `core/auth/LoginThrottle.kt`, `core/auth/SessionManager.kt`,
    `core/auth/AuthResult.kt`
  - `data/net/KiaAuthApi.kt`
  - `AppContainer.kt`
- **Tests nuevos:**
  - `core/budget/InMemoryLimitsStore.kt` (ayuda de test), `core/budget/BudgetCalendarTest.kt`,
    `core/budget/RequestBudgetTest.kt`, `core/budget/ForceRefreshGuardTest.kt`
  - `core/read/FakeReadApi.kt` (ayuda de test), `core/read/VehicleReaderTest.kt`
  - `core/api/TripStatsMapperTest.kt`
  - `data/budget/DataStoreLimitsStoreTest.kt`
  - `data/net/KiaReadApiTest.kt`, `data/net/ReadFlowTest.kt`
  - `core/WiringRulesTest.kt`
- **Tests modificados:**
  - `core/api/ApiErrorTest.kt`, `core/api/KiaResponseParserTest.kt`
  - `core/auth/LoginThrottleTest.kt`, `core/auth/SessionManagerTest.kt`, `core/auth/AuthErrorTest.kt`
  - `data/net/KiaAuthApiTest.kt`, `data/net/LoginFlowTest.kt`, `data/net/KiaMockServers.kt`
- **Fixtures nuevas** (`app/src/test/resources/fixtures/`, sintéticas, `vehicleId`
  `00000000-0000-0000-0000-000000000001`, coordenadas 0):
  - `location_park.json` (plano), `location_park_gpsdetail.json` (anidado en `gpsDetail`)
  - `tripinfo_month.json`, `tripinfo_month_empty.json`, `tripinfo_day.json`
  - `drvhistory_alltime.json`, `drvhistory_30d.json`
  - `ccs2_wake_ack.json`
  - `error_rate_limit_bk02.json` (`retCode "F"`, `resCode "BK02"`, `msgId` ficticio; S1)
- **Documentación** (la hace el `documenter`):
  - `docs/superpowers/plans/2026-12-18-7-lectura-con-presupuesto.md` (copia de este plan; la deja el implementer en el
    paso 1)
  - `docs/adr/0005-presupuesto-de-peticiones.md` (nuevo)
  - `AGENTS.md`, `README.md`, `THIRD_PARTY_NOTICES.md`

---

## Pasos

Cada paso: test primero (rojo en la base, verde con el cambio), un commit por paso o por pareja de pasos.

1. **Copia del plan** → `docs/superpowers/plans/2026-12-18-7-lectura-con-presupuesto.md` · patrón: los planes de #3-#6
   en esa carpeta · sin test.
2. **`core/budget/LimitsState.kt`, `BudgetCalendar.kt`** + `InMemoryLimitsStore.kt` (test; `Mutex` como
   `InMemoryPreferencesDataStore`, con `failWithIOException`) · patrón: `data/secure/InMemoryPreferencesDataStore.kt` ·
   test: `BudgetCalendarTest` (CA1).
3. **`core/budget/RequestBudget.kt`** · patrón de transacción: `DataStoreSecureStore.getOrPut`
   (`data/secure/DataStoreSecureStore.kt:63-90`) · **sin precedente** para la política de días: el reviewer mira más ·
   test: `RequestBudgetTest` (CA2-CA7).
4. **`core/budget/LimitsRules.kt` y `core/budget/ForceRefreshGuard.kt`** (reserva de 2 y `PrepaidPermit`, S5;
   `BATTERY_STALE`, S2) · patrón: `core/auth/LoginThrottle.kt` · test: `ForceRefreshGuardTest` (CA8-CA10).
5. **`data/budget/DataStoreLimitsStore.kt`, `LimitsStoreFactory.kt`** · patrón: `data/secure/DataStoreSecureStore.kt`
   y `data/secure/SecureStoreFactory.kt:13-24` · test: `DataStoreLimitsStoreTest` (CA11-CA12).
6. **`core/auth/LoginThrottle.kt` persistido** (+ `LoginThrottleTest`) y **`SessionManager.kt`**: `throttle` y `clock`
   obligatorios, `AccessGrant` con perfil, `onDeviceRejected`, `fullLogin` sin plan B ante `RateLimited`/`Blocked`
   (S1), y **`AuthResult.kt`** (`RateLimited`, mensaje de `Blocked`) · patrón: `SessionManager.onAccessRejected`
   (`SessionManager.kt:76-78`, `:198-211`) · tests: `LoginThrottleTest` (CA13), `SessionManagerTest` (CA14-CA15),
   `AuthErrorTest` (los dos `AccessGrant` con `TestProfiles.synthetic`, `RateLimited` y el texto nuevo de `Blocked`),
   `LoginFlowTest` (constructor).
7. **`core/auth/RequestGate.kt`** (`reportRateLimited`) y **`data/net/KiaAuthApi.kt`** (429, `Blocked` y límite en
   `registerDevice`, S1) · patrón: `KiaAuthApi.send` (`:269-279`) · test: `KiaAuthApiTest` (CA16, CA16b),
   `SessionManagerTest` y `LoginFlowTest` (CA16c).
8. **`core/api/ApiError.kt`** (códigos de límite y `ACCOUNT_BLOCKED`) · patrón: `ServerErrorKind.fromResCode` (`ApiError.kt:93-109`) ·
   test: `ApiErrorTest` (CA17).
9. **`core/api/TripModels.kt`, `TripStatsMapper.kt`, `KiaResponseParser.kt`** (cinco parsers) + fixtures · patrón:
   `Ccs2StatusMapper.kt` y `KiaResponseParser.parseCarStatus` · tests: `TripStatsMapperTest`, `KiaResponseParserTest`
   (CA18-CA20), `FixturePrivacyTest` (sin cambios, recorre las fixtures nuevas).
10. **`core/read/ReadApi.kt`, `ReadResult.kt`, `VehicleReader.kt`** + `FakeReadApi.kt` · patrón: `SessionManager`
    (scope propio, `runExclusive`, `:116-130`) · **sin precedente** para la clasificación de reintentos: el reviewer
    mira más · test: `VehicleReaderTest` (CA21-CA27, CA21b, CA26b).
11. **`data/net/KiaReadApi.kt`** + rutas en `KiaMockServers.kt` · patrón: `KiaAuthApi.kt` (`send`, `signed`) · test:
    `KiaReadApiTest` (CA28-CA30).
12. **`AppContainer.kt`** · patrón: el propio fichero · test: `WiringRulesTest` (CA31-CA32).
13. **De extremo a extremo** · patrón: `LoginFlowTest.kt` · test: `ReadFlowTest` (CA33).
14. **Documentación** (`documenter`): ADR-0005; `AGENTS.md` (tabla de paquetes con `core/budget/`, `core/read/`,
    `data/budget/`; sección «Presupuesto y lectura»; quitar «Pendiente para #7»; añadir pendientes para #8/#9 de
    «Impacto»; «Datos sensibles» con `request_limits` sin cifrar; «Tests»; «Todavía no existe»); `README.md` (estado);
    `THIRD_PARTY_NOTICES.md` (filas de `core/read/VehicleReader.kt`, `core/api/TripStatsMapper.kt`,
    `data/net/KiaReadApi.kt` con commit `125bf82d93e5b7b8fd3f683acab15b11070a4ede`, y la frase de cabecera ampliada a
    `core/read/`); «Desviaciones» en la copia del plan. Sin hosts, sin valores de P1, sin rutas locales.

---

## Impacto

- **Capas**: `core/budget/` y `core/read/` son Kotlin puro (sin `android.*`, sin OkHttp: `core/read` solo usa tipos de
  `core/api`, `core/auth` y `core/budget`). `data/net/KiaReadApi` usa OkHttp sin `android.*`. `android.*` solo en
  `LimitsStoreFactory` y `AppContainer`. Respeta la tabla de capas de `AGENTS.md`.
- **Cambios de firma internos**: `AccessGrant` (3 parámetros), `LoginThrottle` (`store` y métodos `suspend`),
  `SessionManager` (`clock` y `throttle` obligatorios). No hay más llamantes que los listados.
- **Agentes del repo**: ninguno (no hay `.claude/agents/`). Pendiente, nadie los crea. Globales: `security-auditor`
  en todas sus pasadas; aquí importan la persistencia sin cifrar, los mensajes sin datos y que nada imprima coordenadas.
- **Otros sistemas**: la API de Kia (lectura). **En #7 no se llama a Kia de verdad** (Q-T1): todo contra MockWebServer.
- **Datos y producción**: nada se despliega. En el móvil aparece `files/datastore/request_limits.preferences_pb`
  (fuera del backup). No toca `secure_store` ni su formato, ni `SESSION_TOKENS`. Sin migraciones.
- **Gitleaks**: sin reglas nuevas. Las fixtures y tests usan UUID ficticios y `TestProfiles`; las cinco reglas de #6
  deben seguir sin hallazgos (si una marca un valor de test, se cambia el valor, no la regla).
- **Pendientes que deja para #8/#9** (van a `AGENTS.md`):
  - «Cerrar sesión» con `AppContainer.logout()`, no con `session.logout()` (olvida los estados en memoria).
  - **S7 (de la pasada 🛡plan de #7):** `AppContainer.session` es público, y la UI podría llamar a `session.logout()`
    sin `reader.cancelAllAndForget()`. En #8 hay que hacer una de dos cosas: que `session` deje de exponer `logout` a la
    UI, o que `WiringRulesTest` falle ante `session.logout(` fuera de `AppContainer.kt`.
  - Pedir `cachedStatus` antes de ofrecer «Forzar lectura» (sin él, `BATTERY_UNKNOWN`; con un dato de más de 24 h,
    `BATTERY_STALE`). El diálogo de aviso muestra la antigüedad del dato de 12 V (S2).
  - Ajustes: `budget.status()` y `setDailyLimit(50..150)`.
  - Mostrar «quedan N peticiones hoy» y el bloqueo hasta mañana.
  - Persistir el vehículo elegido es de #8; el lector recibe un `Vehicle` (si #8 solo guarda el id, habrá que listar
    vehículos al arrancar: una petición).
- **Riesgo principal**: que la política cierre de más (la app deja de leer un día entero por un `BK03` o por un 429
  aislado) o de menos (cuota real de Kia por debajo de 100). Ninguno se puede medir hasta #8.

## Marcha atrás

- Procedimiento del repo (`AGENTS.md`, «Marcha atrás»): un PR con `git revert <merge-commit>` sobre `main`, nunca push
  directo.
- Datos: el fichero `request_limits` que hubiera creado un APK con #7 queda huérfano tras el revert; ninguna versión
  anterior lo lee y no contiene secretos. No hay migración que deshacer ni copia previa que hacer. `secure_store` no
  cambia.
- Señal que dispara la marcha atrás: el workflow `APK Android` en rojo en `main`; o, en la prueba manual de #8, que la
  app se quede bloqueada sin haber recibido un código de límite, o que el contador no cuente una petición. La vigila
  Tomás en #8 (no hay telemetría).

## Verificación

- **CI** (única verificación de Gradle; en local no hay JDK 17 ni SDK): workflow `APK Android`
  (`./gradlew testDebugUnitTest lintDebug assembleDebug --stacktrace`, APK release de prueba, permisos del APK,
  `secrets-scan` con gitleaks y canario) en verde sobre el SHA final. Evidencia:
  `gh pr checks <pr>` y `gh run list -R techtsantana/kia-connect-android --workflow android.yml`.
- **Regresión**: los 213 tests de #6 siguen en verde (con los cambios de constructor de los pasos 6-7).
- **Local**: `gitleaks git --redact --no-banner .`; `git ls-files -s gradlew` → `100755`.
- **Revisión por búsqueda en el diff** (la hace el reviewer): ningún host de Kia fuera de `KiaEuEndpoints.kt`; ningún
  valor de perfil fuera de `TestProfiles`; ningún `RequestGate.UNLIMITED` en `src/main` salvo su definición; ningún
  `catch (Exception|Throwable)` ni `runCatching` en `core/budget/`, `core/read/`, `data/budget/`, `data/net/KiaReadApi.kt`;
  ningún `Log`/`println`; ningún `toHttpUrl()` ni `url(String)` con datos.
- **No verificado** (y así se dirá): nada contra Kia; la cuota real; la hora de reinicio; respuestas de `tripinfo` y
  `drvhistory` en ICE/HEV; el comportamiento real del despertar y los 25 s.

## Criterios de aceptación

Todos con test JVM; los ejecuta la CI.

- **CA1** — dado `2026-12-18T14:00Z`, `serverUnlockAt` = `2026-12-19T00:00Z`; dado `2026-07-01T12:00Z`, =
  `2026-07-02T00:00Z`; dado `2026-12-18T23:30Z` (00:30 del 19 en Madrid), = `2026-12-19T23:00Z`; `dayOf` usa
  `Europe/Madrid` en los dos cambios de hora · test: `BudgetCalendarTest` › `unlockIsLaterOfMadridAndUtcMidnight`,
  `dayChangesAtMadridMidnight`.
- **CA2** — dado un presupuesto de 100 con 99 usadas, `tryAcquire` da `true` una vez y `false` después, y `used` queda
  en 100 · test: `RequestBudgetTest` › `stopsAtLimit`.
- **CA3** — dado `used = 100` del día D, al pasar a D+1 (Madrid) `tryAcquire` da `true` y `used` = 1; dado el reloj
  atrasado a D-1, `used` se conserva · test: `RequestBudgetTest` › `newDayResets`, `clockBackwardsKeepsCount`.
- **CA4** — dado `reportRateLimited()` a las 15:00 de Madrid, `tryAcquire` da `false` hasta `serverUnlockAt` y `true`
  después; subir el tope no lo desbloquea · test: `RequestBudgetTest` › `rateLimitBlocksUntilUnlock`.
- **CA5** — dado el almacén con `failWithIOException`, `tryAcquire` da `false` y `status()` da null · test:
  `RequestBudgetTest` › `ioFailureClosesTheGate`.
- **CA6** — dado un estado `corrupt`, `tryAcquire` da `false`, deja escrito el estado cerrado y al día siguiente
  (pasado `serverUnlockAt`) vuelve a dar `true` · test: `RequestBudgetTest` › `corruptStateFailsClosedUntilTomorrow`.
- **CA7** — `setDailyLimit(49)` y `(151)` dan `false` y no cambian nada; `(150)` y `(50)` dan `true`; el valor por
  defecto es 100; una instancia nueva sobre el mismo almacén ve el contador y el tope · test: `RequestBudgetTest` ›
  `limitRangeAndDefault`, `persistsAcrossInstances`.
- **CA8** — dadas 2 forzadas hoy, `tryStart` da `Denied(DAILY_LIMIT, startOfNextDay)`; al día siguiente, `Allowed` ·
  test: `ForceRefreshGuardTest` › `twoPerDay`. Con `used = dailyLimit - 1`, `Denied(BUDGET)` sin apuntar el intento;
  con hueco, `Allowed` deja `used + 2` y `forcedCount + 1` en la misma escritura, y cada `PrepaidPermit` da `consume()`
  `true` una sola vez · test: `ForceRefreshGuardTest` › `reservesTwoRequestsAtomically`, `permitIsSingleUse`.
- **CA9** — dada una forzada hace 29 min, `Denied(TOO_SOON, last + 30 min)`; a los 30 min, `Allowed`; con
  `lastForcedAt` en el futuro, `TOO_SOON` y `lastForcedAt = now` · test: `ForceRefreshGuardTest` › `thirtyMinutes`,
  `clockBackwards`.
- **CA10** — `Battery12VPolicy`: null o `percent` null → `BATTERY_UNKNOWN`; 69 → `BATTERY_LOW`; 70 sin avisos y de hace
  1 h → apta; 90 con `autoCutPreWarning` o `failWarning` → `BATTERY_LOW`; 90 con `updatedAt` null o de hace 24 h + 1 s →
  `BATTERY_STALE`; de hace exactamente 24 h → apta · test: `ForceRefreshGuardTest` › `batteryPolicy`, `batteryAge`.
- **CA11** — `DataStoreLimitsStore` guarda y lee las 10 claves con los nombres del Contrato; fichero vacío →
  `DEFAULT` sin `corrupt`; `v = 2`, `budget_limit = 151` o `49`, día ilegible, `budget_used` sin `budget_day` o `corrupt = true`
  → `corrupt` · test: `DataStoreLimitsStoreTest` › `roundTripUsesContractKeys`, `emptyIsDefault`, `invalidIsCorrupt`.
- **CA12** — con `IOException`, `read()` y `update()` dan null y no lanzan; dos `update` concurrentes suman 2 · test:
  `DataStoreLimitsStoreTest` › `ioFailureIsNull`, `concurrentUpdatesAreAtomic`.
- **CA13** — tras 3 `recordInvalidCredentials`, `blockedUntil` = `now + 15 min` también en una instancia nueva sobre el
  mismo almacén; a los 15 min, null y fallos a 0 · test: `LoginThrottleTest` › `locksAfterThreeAndSurvivesRestart`
  (más los dos casos que ya existen, adaptados).
- **CA14** — `accessGrant()` devuelve un `AccessGrant` con el perfil importado; sin perfil → `SigningProfileMissing`
  sin llamadas · test: `SessionManagerTest` › `grantCarriesProfile`.
- **CA15** — `onDeviceRejected(g)` con el `deviceId` vigente llama una vez a `registerDevice`, guarda el nuevo y lo
  devuelve; con un grant cuyo `deviceId` ya cambió, cero llamadas; registro fallido → ese error y el `deviceId` no
  cambia; dos llamadas concurrentes → un registro · test: `SessionManagerTest` › `deviceRejectedReRegistersOnce`,
  `deviceRejectedStaleGrant`, `deviceRejectedFailure`.
- **CA16** — `KiaAuthApi` llama a `gate.reportRateLimited()` con un HTTP 429 en cualquier paso y con `Blocked`, y no lo
  llama en el camino feliz · test: `KiaAuthApiTest` › `rateLimitIsReported`.
- **CA16b** — `registerDevice` con `error_rate_limit_bk02.json` (HTTP 200) llama a `reportRateLimited()` y da
  `Failure(RateLimited)`; con `BK01`, `reportRateLimited()` y `Failure(Blocked)` · test: `KiaAuthApiTest` ›
  `registerRateLimitClosesGate`.
- **CA16c** — login con `KiaMockServers` cuyo registro responde `BK02`: devuelve `RateLimited`, el presupuesto queda
  bloqueado y los servidores no reciben *authorize* ni nada más (una sola petición). En `SessionManagerTest`,
  `registerResult = Failure(RateLimited)` → `login` sin `signIn` y sin plan B (el `DEVICE_ID` no cambia), y
  `onDeviceRejected` devuelve `RateLimited` · test: `LoginFlowTest` › `registerRateLimitStopsLogin`,
  `SessionManagerTest` › `rateLimitOnRegisterNoPlanB`, `deviceRejectedRateLimited`.
- **CA17** — `fromResCode` da `RATE_LIMIT` para `5091`, `4292`, `BK02`, `BK03`, `E200`, `429-000` y `429-004`, y
  `ACCOUNT_BLOCKED` para `BK01`, y `UNKNOWN` para `429-04` · test: `ApiErrorTest` (tabla ampliada).
- **CA18** — `location_park.json` y `location_park_gpsdetail.json` dan `ParkLocation` con `latitude`/`longitude` null
  (0/0) y `time` correcto en `Europe/Berlin`; un JSON en línea con `1.25`/`2.5` da esas coordenadas; `toString` no
  contiene `1.25` · test: `KiaResponseParserTest` › `parkLocationShapes`, `parkLocationToStringRedacts`.
- **CA19** — `tripinfo_month.json` da `summary` y `days`; `tripinfo_month_empty.json` da `summary` null sin error;
  `tripinfo_day.json` da `summary` y `trips`; `drvhistory_alltime.json` y `drvhistory_30d.json` dan `periods` y `daily`;
  tipos raros (cadena, objeto, null) → null sin lanzar · test: `TripStatsMapperTest` › `month`, `monthEmpty`, `day`,
  `drivingHistory`, `weirdTypesNeverThrow`.
- **CA20** — `parseAck(ccs2_wake_ack.json)` → `Success(Unit)`; con `retCode "F"` → `Failure(Server)` · test:
  `KiaResponseParserTest` › `ackEnvelope`.
- **CA21** — dos `cachedStatus` concurrentes del mismo vehículo → una llamada a `ReadApi` y el mismo resultado · test:
  `VehicleReaderTest` › `doubleTapIsOneRequest`.
- **CA21b** — terminada una operación, otra llamada igual hace otra petición: el mapa del *single-flight* queda vacío,
  también tras un fallo y tras una cancelación. Tras `cachedStatus`, el lector solo retiene un `BatterySnapshot`; el
  test lo comprueba con `batterySnapshotOf(vehicleId)`, `internal` y solo para tests · test: `VehicleReaderTest` ›
  `singleFlightEntryIsRemoved`, `onlyBatterySnapshotIsKept`.
- **CA22** — respuesta AUTH → un `onAccessRejected` y un reintento; si el reintento vuelve a dar AUTH, `Api(AUTH)` sin
  más llamadas (2 en total) · test: `VehicleReaderTest` › `oneAuthCyclePerOperation`.
- **CA23** — respuesta `DEVICE_ID` → un `onDeviceRejected` y un reintento; un segundo `DEVICE_ID` → `Api` sin más ·
  test: `VehicleReaderTest` › `oneDeviceCyclePerOperation`.
- **CA24** — respuesta `BK02` (o HTTP 429) → `RateLimited`; `BK01` → `AccountBlocked`. En ambos casos el presupuesto
  queda bloqueado y la llamada siguiente da `BudgetExhausted` sin llamar a `ReadApi`. Un grant que falla con
  `AuthError.RateLimited` → `RateLimited` · test: `VehicleReaderTest` › `rateLimitLocksUntilTomorrow`,
  `accountBlockedLocksUntilTomorrow`.
- **CA25** — `NetworkFailure` y 5xx no se reintentan (una llamada) · test: `VehicleReaderTest` › `noHiddenRetries`.
- **CA26** — `forceRefresh`:
  - sin `cachedStatus` previo → `ForceDenied(BATTERY_UNKNOWN)` con cero llamadas;
  - con el estado HEV de la fixture y `updatedAt` reciente → despertar y `/latest` con los dos `PrepaidPermit`, sin
    consultar el gate (retardo 0 en test);
  - con el mismo estado y `updatedAt` de hace 25 h → `BATTERY_STALE` sin llamadas;
  - vehículo con `ccs2ProtocolSupport` 0 → `Unsupported`;
  - tercer intento del día → `DAILY_LIMIT`;
  - con `remaining = 1` → `BudgetExhausted` sin despertar;
  - despertar fallido → su error y sin `/latest`; el intento y las 2 reservadas cuentan.

  Test: `VehicleReaderTest` › `forceGuards`, `forceSequence`, `forceStaleBattery`, `forceWakeFailure`.
- **CA26b** — el despertar con AUTH se reenvía una vez (ese reenvío pasa por el gate); con `DEVICE_ID`, cero reenvíos y
  cero `onDeviceRejected`; con AUTH y luego `DEVICE_ID`, 2 envíos en total (S4) · test: `VehicleReaderTest` ›
  `wakeResendOnlyAfterAuth`.
- **CA27** — `cancelAllAndForget()` cancela una operación en marcha (`Cancelled`) y después `forceRefresh` vuelve a dar
  `BATTERY_UNKNOWN` · test: `VehicleReaderTest` › `forgetClearsMemory`.
- **CA28** — `KiaReadApi`: ruta, método, cuerpo JSON y cabeceras de las 7 llamadas según la tabla
  (`Authorization: Bearer …` sin doble prefijo, `Ccuccs2protocolsupport` `0` en `vehicles` y `location/park`, del
  vehículo en el resto; sin `Accept-Encoding` puesto a mano) · test: `KiaReadApiTest` › `requestShapes`.
- **CA29** — gate que deniega → `NotSent` y 0 peticiones en MockWebServer; servidor cerrado → `NetworkFailure`;
  `vehicleId` con `/` o `deviceId` inválido → `Answered(0, Malformed)` sin consultar el gate · test: `KiaReadApiTest` ›
  `gateDenied`, `networkFailure`, `invalidInputsAreNotSent`.
- **CA30** — HTTP 429 → `reportRateLimited()` llamado · test: `KiaReadApiTest` › `http429Reported`.
- **CA31** — en `src/main`: `RequestGate.UNLIMITED` solo en `RequestGate.kt`; `LimitsStoreFactory.create` solo en
  `AppContainer.kt`; `PrepaidPermit(` solo en `ForceRefreshGuard.kt`; `AppContainer.kt` pasa `budget` a `KiaAuthApi(`
  y a `KiaReadApi(` · test: `WiringRulesTest` ›
  `budgetIsWired`.
- **CA32** — sin segundo plano: `src/main` no contiene `androidx.work`, `WorkManager`, `AlarmManager`, `JobScheduler`,
  `JobService`, `: Service(`, `BroadcastReceiver`, `scheduleAtFixedRate`, `ScheduledExecutorService` ni `Timer(`; el
  manifiesto no tiene `<service>` ni `<receiver>` · test: `WiringRulesTest` › `noBackgroundWork`.
- **CA33** — de extremo a extremo con `KiaMockServers`, `SessionManager`, `KiaAuthApi`, `KiaReadApi` y `RequestBudget`
  reales sobre `DataStoreLimitsStore` en memoria: login (N peticiones) + `vehicles` + `cachedStatus` → `used` = número
  exacto de peticiones recibidas por los tres servidores; con tope = `used`, la siguiente lectura da `BudgetExhausted`
  y los servidores no reciben nada; un token caducado renueva y la renovación también cuenta · test: `ReadFlowTest` ›
  `everyRequestIsCounted`, `exhaustedSendsNothing`, `renewalCounts`.
- **CA34** — documentación: ADR-0005 existe con Contexto, Decisión, Opciones y Consecuencias; `AGENTS.md` sin
  «Pendiente para #7» y con los pendientes de #8/#9; ningún host ni valor de P1 en `docs/`, `AGENTS.md` ni `README.md`
  · manual: búsqueda en el diff por el reviewer — es documentación, no admite test JVM.

## Fuera de alcance

- Pantallas, diálogo de lectura forzada, Ajustes del tope y «Cerrar sesión» → **#8** y **#9**.
- Lectura forzada de vehículos sin CCS2 (`vehicles/{id}/status`, otro formato) y `GET …/location` (UTC) → issue nueva
  si el coche de Tomás no es CCS2: «Leer el estado forzado de vehículos sin CCS2».
- Caché en disco de los datos del coche (§C.1 lo prohíbe en v1).
- Notificaciones, sondeo, widgets, cualquier trabajo en segundo plano.
- Presupuesto por cuenta o por vehículo; sincronizar con la cuota real de Kia.
- `tripinfo/detail` (solo región IN en upstream).
- Reglas de gitleaks nuevas, *certificate pinning*, R8, Dependabot, `verification-metadata.xml` (issues ya señaladas).

## Preguntas abiertas

### Preguntas para Tomás (cerradas en la revisión 2)

- **Q7-1 — Cerrada: hasta la más tardía entre la medianoche de Madrid y la medianoche UTC** (01:00 o 02:00 de
  España), como asumía el plan. El contador normal se reinicia a medianoche de Madrid.
  Opinión del `security-auditor`: de acuerdo; ante un `BK02` es mejor esperar de más que volver a chocar.
- **Q7-2 — Cerrada: forzada solo con 12 V al 70 % o más y sin avisos**, como asumía el plan. Sin nivel, o sin lectura
  cacheada previa, no se fuerza.
  Opinión del `security-auditor`: de acuerdo, y un nivel desconocido debe bloquear. Añade S2, que este plan incorpora:
  un dato de más de 24 h cuenta como no apto (`BATTERY_STALE`) y el diálogo de #9 muestra la antigüedad. Si el coche
  de Tomás no informa del nivel, la salida es una decisión explícita de Tomás en #8, no rebajar la guarda por defecto.
- **Q7-3 — Cerrada: el tope mínimo configurable es 50** (no 20). El rango queda en 50..150 y el valor por defecto en
  100. Cambian el Contrato (`MIN_DAILY_LIMIT`, formato de `budget_limit`), CA7, CA11 y los pendientes de #8.
  Opinión del `security-auditor` (sobre el 20 original): sin objeción, porque un tope más bajo solo restringe más; el
  que importa es el máximo de 150. Vale igual para 50.
- **Q7-4 — Cerrada: sí, `BK03` y el bloqueo del WAF también bloquean hasta mañana.** Con el mismo criterio, también
  `BK01` (S6). El mensaje de `AuthError.Blocked` deja de decir «Espera un rato».
  Opinión del `security-auditor`: de acuerdo, es lo prudente con una cuenta que Kia ya está marcando. Propone incluir
  `BK01` (aplicado) y corregir el texto de `Blocked` (aplicado).

### Hipótesis y asunciones (las confirma #8 o el run)

- **H1 (no verificado)** — Formato de `setTripMonth` (`yyyyMM`) y `setTripDay` (`yyyyMMdd`): deducido del nombre de los
  parámetros upstream (`yyyymm_string`, `yyyymmdd_string`), sin respuesta real.
- **H2 (no verificado)** — Unidades de `tripDrvTime`, `tripDist`, velocidades y consumos: se exponen tal cual.
- **H3 (no verificado)** — `drvhistory` y `tripinfo` en ICE/HEV: upstream no llama a `drvhistory` salvo en EV/PHEV.
  Si responden error, la UI de #9 lo mostrará como «sin datos».
- **H4 (asunción)** — El presupuesto es uno por instalación, no por cuenta: cambiar de cuenta no lo reinicia.
- **H5 (asunción)** — `/location/park` con `Ccuccs2protocolsupport: 0`, como upstream (no se sabe si importa).
- **H6 (heredada)** — La cuota de Kia y su hora de reinicio son desconocidas (comunitario: 200/día).
- **H7 (no verificado, S4)** — Un 401 sobre el despertar no despierta el coche; por eso se permite un reenvío tras AUTH.
- **H8 (no verificado, S1)** — El sobre de error de `notifications/register` usa los `resCode` de la tabla B. Es
  plausible, porque es la misma API SPA; se trata por prudencia.
- **H9 (asunción, S2)** — El límite de 24 h para el dato de 12 V es una cifra prudente, sin fuente. Se revisa en #8 con
  el coche de Tomás.

---

## Respuesta a 🛡plan

Informe: `security-feat-7-lectura-con-presupuesto-plan.md` del scratchpad de la sesión. Veredicto: **CHANGES_REQUESTED**
(S1 importante, S2-S7 menores). Se incorporan todos y ninguno se rechaza; S7 queda como pendiente de #8, como pide el
orquestador.

| Hallazgo | Cómo queda resuelto | Dónde |
|---|---|---|
| **S1** [IMP] Un código de límite en `notifications/register` no cierra el presupuesto y el login sigue por el plan B | En `registerDevice`, `RATE_LIMIT` → `reportRateLimited()` + `AuthError.RateLimited` (nuevo) y `ACCOUNT_BLOCKED` → `reportRateLimited()` + `Blocked`. `fullLogin` devuelve ese error **sin plan B** y sin más pasos; `allowsRelogin` da false para los dos; `onDeviceRejected` lo devuelve tal cual; `VehicleReader` lo mapea a `RateLimited`/`AccountBlocked` | Decisión 5 y 9; Contrato (`AuthResult.kt`, `SessionManager`, `KiaAuthApi`, comportamiento 3); pasos 6-7; CA16b, CA16c, CA24; H8 |
| **S2** Guarda de 12 V con un estado viejo | `BatterySnapshot` con `updatedAt`; `Battery12VPolicy.evaluate(snapshot, now)` da `BATTERY_STALE` con `updatedAt` null o de más de 24 h; el diálogo de #9 muestra la antigüedad | Decisión 6; Contrato (`ForceRefreshGuard.kt`, mensajes); CA10, CA26; pendientes de #8; H9 |
| **S3** Minimización en memoria y entradas del *single-flight* | En memoria solo `BatterySnapshot` (sin `raw`); la entrada del mapa de `Deferred` se quita en un `finally` | Decisión 3; «Qué se guarda»; Contrato (`VehicleReader`, comportamiento 2); CA21b |
| **S4** El despertar se podía reenviar hasta 3 veces | Como mucho un reenvío, y solo tras AUTH; con 4002, ninguno; la asunción va al ADR | Decisión 2; Contrato (comportamiento 5); ADR (Consecuencias); CA26b; H7 |
| **S5** Hueco entre comprobar el presupuesto y despertar | `ForceRefreshGuard.tryStart` reserva `used + 2` en la misma transacción que el cupo de forzadas y devuelve dos `PrepaidPermit` de un solo uso, que `KiaReadApi` usa en lugar del gate. `LimitsRules` comparte el cambio de día. Lo reservado no se devuelve (va al ADR) | Decisión 6; Contrato (`LimitsRules`, `ForceRefreshGuard`, `ReadApi`, `KiaReadApi`); CA8, CA26, CA31 |
| **S6** `BK01` acababa en `UNKNOWN` | `ServerErrorKind.ACCOUNT_BLOCKED`; bloquea hasta mañana con el mensaje de `AccountBlocked` | Decisión 5; Contrato (`ApiError.kt`, `ReadError`); CA16b, CA17, CA24; Q7-4 |
| **S7** `session.logout()` sin olvidar el lector | Pendiente de #8: quitar `logout` de lo que ve la UI, o que `WiringRulesTest` falle ante `session.logout(` fuera de `AppContainer.kt` | Impacto (pendientes de #8) |

**Ficheros**: entran `core/budget/LimitsRules.kt`, `core/auth/AuthResult.kt` (modificado) y la fixture
`error_rate_limit_bk02.json`. No sale ninguno.

---

## Desviaciones

Registradas el 2026-12-18 a partir del informe del implementer y de la pasada de seguridad `impl`. Manda el diff.

1. **HTTP 429 en el registro del dispositivo → `AuthError.RateLimited`** (`KiaAuthApi.registerDevice`), además de los
   `resCode` de límite. Adición al contrato; más restrictiva.
2. **`ParkLocation.raw`.** La implementación inicial guardaba el `resMsg` entero; la pasada `impl` (S10) lo corrigió y
   ahora es el objeto del que se leen las coordenadas (`gpsDetail` si es un objeto no vacío, si no `resMsg`).
3. **`ForceRefreshGuard.tryStart` con el almacén corrupto** solo devuelve `Denied(STORAGE)` y no escribe el estado
   cerrado; sí lo escriben `RequestBudget.tryAcquire` y `reportRateLimited`.
4. **Single-flight de `VehicleReader`:** la entrada se quita en el `finally` del propio `async` (S3) y además hay un
   `invokeOnCompletion` para la cancelación antes de arrancar. Las dos limpiezas comparan identidad.
5. **Tests y helpers extra:** `everyOperationIsOneRequest`, `invalidVehicleIsNotSent`, `http429LocksUntilTomorrow`,
   `grantRateLimitedIsRateLimited`, `messagesAreLiteral` (`VehicleReaderTest`); `permitSkipsTheGateOnce`
   (`KiaReadApiTest`); `internal fun inFlightCount()` y `batterySnapshotOf()` en `VehicleReader`.
6. **`exhaustedSendsNothing`** llena el contador directamente (`used = dailyLimit`), porque `setDailyLimit` no baja de 50.
7. **S8 (pasada `impl`):** `RequestGate` gana `suspend fun isBlocked(): Boolean = false` (sin sumar). Con un
   `PrepaidPermit`, `KiaReadApi.send` envía solo si `!gate.isBlocked()`; si no, `NotSent`. `VehicleReader.forceRefresh`
   convierte un `BudgetExhausted` con `blockedUntil` en `RateLimited` (`blockedAfterReservation`). Lo reservado no se
   devuelve. Tests: `isBlockedDoesNotCount`, `permitRespectsBlock`, `forceBlockedAfterReservation`,
   `blockDuringWakeWaitStopsLatest`.
8. **S11 (pasada `impl`):** los `toString` de `TripSummary`, `DayTripCount`, `Trip`, `DrivingPeriodStats` y
   `DailyDrivingStats` dan `<Clase>(<redactado>)`, y los de `MonthTrips`, `DayTrips` y `DrivingHistory` solo tamaños
   (`TripStatsMapperTest.toStringHidesDrivingData`).
9. **Valores de tests cambiados para no disparar `kia-fingerprint-triplet`** de gitleaks (se cambió el valor, no la
   regla) en `VehicleReaderTest` y `WiringRulesTest`. Dos tests se corrigieron tras la CI: `WiringRulesTest.budgetIsWired`
   busca `UNLIMITED` y `KiaResponseParserTest.ackEnvelope` usa una entrada que no es JSON; `ReadFlowTest.renewalCounts`
   arranca a las 08:00Z para no cruzar la medianoche de Madrid.
10. **S7** queda como pendiente de #8 (`AGENTS.md`). Ningún agente del repo afectado (no hay `.claude/agents/`).

**Verificación del implementer:** CI en verde sobre `d0de24b` (run 50335805720; jobs `build` y `secrets-scan`). Sin
ninguna petición a Kia. No verificado: `LimitsStoreFactory` y el fichero real en Android, el comportamiento contra Kia
y el `wakeDelayMillis` de 25 s.
