# ADR-0002 — Región 1 de Kia Connect Europa, perfil de firma importado y tokens en una sola entrada

- **Estado:** Aceptada
- **Fecha:** 2026-12-18
- **Tarea:** #6 (parte de #1)
- **Decide:** Tomás

## Contexto
Repo público y API no oficial. P1 = A (decidido en #1): los valores que identifican a la app oficial de Kia no van al
repo ni al APK. La región 1 la decidió Tomás en #1 (P2). Esos valores rotan con las versiones de la app oficial
(`cci_fingerprint.py:22-23` de hyundai_kia_connect_api). No hay emulador, y esta tarea no tiene pantalla: el login no
se ha probado contra Kia. La primera prueba real es la de #8 (Q-T1 = a), con el APK release de #5 y con el
presupuesto de peticiones de #7 ya en marcha.

## Decisión
- **Región 1:** login CCI, canje a CCS, Stamp y `deviceId` registrado, portado de hyundai_kia_connect_api (commit
  `e1b02afe`, ver `THIRD_PARTY_NOTICES.md`). Sin rutas *legacy*: un rechazo de la puerta de firma (9035, 9036 o 9037)
  es `SigningProfileOutdated` y el mensaje pide actualizar el perfil.
- **Perfil de firma v1** importado por el usuario y guardado cifrado (`SecureEntry.SIGNING_PROFILE`). Formato cerrado,
  validado por forma: [`docs/perfil-de-firma.md`](../perfil-de-firma.md).
- **Hosts en el código**, solo en `KiaEuEndpoints.PRODUCTION` (Q-T2: no son valores de P1). Un perfil importado, que
  es un fichero de terceros, no puede elegir adónde van la contraseña y los tokens. Este ADR no los escribe.
- **Tokens en una sola entrada** `SESSION_TOKENS` (JSON con versión, `TokenSetCodec`), en lugar de las cuatro
  entradas `CCI_*`/`CCS_*` de #4: se renuevan siempre juntos.
- **Reglas de gitleaks por forma** (`.gitleaks.toml`, cinco reglas) y un canario en CI que comprueba que detectan.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Región 1 (CCAPI)** | Ya decidida; tiene `tripinfo` | Kia puede retirarla |
| Región 9 (GSPA) | La misma autenticación | Más secretos (X-Stamp de caja blanca) |
| **Valores: A (perfil importado)** | Ni el repo ni el APK redistribuyen nada | El usuario tiene que conseguir los valores |
| Valores: B, C, D o E (§P1 del plan de la v1) | — | Descartadas por Tomás |
| **Hosts en el código** | Un perfil malicioso no desvía las credenciales | Los hosts están en el repo (nombres DNS públicos) |
| Hosts en el perfil | Ningún nombre de Kia en el código | Exige una lista blanca de dominios en el código para compensarlo |
| Portar las rutas *legacy* | Resiste una vuelta atrás de la puerta de firma | Más valores en el perfil y más superficie |
| **`SESSION_TOKENS` único** | Una escritura, sin estados a medias (CCI nuevo con CCS viejo) | Cambiar su formato exige subir `v` |
| Mantener 4 entradas y añadir más | Sin cambio en `SecureEntry` | Nueve escrituras no atómicas por renovación |

## Consecuencias
- Cada rotación de la app oficial exige importar un perfil nuevo; el error 9035/9036/9037 lo avisa (9037 también puede
  ser la hora del móvil: el mensaje lo dice).
- Quedan fijados el formato v1 del perfil y el de `SESSION_TOKENS`: cambiarlos exige subir `version` o `v`.
- Cambia la lista de entradas de ADR-0003: fuera `CCI_ACCESS_TOKEN`, `CCI_REFRESH_TOKEN`, `CCS_ACCESS_TOKEN` y
  `CCS_REFRESH_TOKEN`, dentro `SESSION_TOKENS`. Nadie las había escrito: no hay migración.
- Ningún identificador completo se copia a la documentación: se cita `fichero:línea` de upstream.
- Los hosts solo aparecen en `KiaEuEndpoints.PRODUCTION` (salvo lo ya versionado en el plan de la v1).
- Gitleaks detecta por forma las piezas HMAC, la clave del Stamp, los UUID y los campos de texto del perfil cuando
  aparecen con su nombre. `cciClientVersion`, `cciClientOsCode`, `cciClientOsVersion`, `cciDeviceModel` y
  `cciNotificationProvider` son demasiado cortos o genéricos para una regla sin falsos positivos: dependen de la
  revisión de código.
- **No verificado (antes de Q-T1):** el flujo solo estaba probado contra MockWebServer y vectores sintéticos. Q-T1
  (2026-12-19, abajo) confirmó el camino feliz; siguen sin confirmarse la duración del refresh token CCI y la renovación
  real (H4-H6 del plan).
- Revisar la decisión si Kia retira la región 1, si la puerta de firma deja de aceptar el perfil sin ruta *legacy*, o
  si el refresh token dura tan poco que la app pida la contraseña a menudo.
- **Confirmado en Q-T1 (2026-12-19, #8, APK release de `main`, un solo intento, «Recordar contraseña» desmarcado):**
  - El login de la región 1 funcionó a la primera: registro del dispositivo, *authorize*, *signin*, canje del código a
    CCI y canje CCI a CCS, sin repetir ningún paso y sin mensaje de error.
  - El **perfil v1 con un solo juego de identidad CCI fue aceptado** en todo el flujo. La librería de referencia usa dos
    juegos (uno para las peticiones firmadas y otro en algunas cabeceras); el perfil lleva solo el de la firma y Kia lo
    aceptó.
  - Se recibió la lista de vehículos y se pudo elegir coche.
  - **Sigue sin verificar:** la duración del refresh token CCI, la renovación con `refreshCci`, el re-login con
    contraseña recordada y el comportamiento tras un 4002. Las lecturas de datos se probaron después, en Q-T9 (ADR-0005 y ADR-0007).
