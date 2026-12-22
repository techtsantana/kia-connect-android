# Perfil de firma de Kia

Actualizado: 2026-12-22

El login en Kia Connect Europa ([ADR-0002](adr/0002-region-y-secretos-de-kia.md)) necesita valores que identifican a la
app oficial de Kia: identificadores de cliente, piezas de la firma HMAC, la clave del Stamp y los agentes de usuario.
**No van en el repo ni en el APK** (P1 = A). El usuario los importa en un **perfil de firma**, que se valida y se guarda
cifrado (`SecureEntry.SIGNING_PROFILE`). Este documento describe solo la **forma**; no contiene ningún valor y los
valores no deben pegarse en issues, PR ni documentos.

Quién lo valida: `SigningProfileParser.parse` (`core/auth/SigningProfile.kt`). La pantalla de importación (`ui/profile/`, #8) llama a
`SessionManager.importSigningProfile(json)` a través de `AppGateway`; esa función valida y guarda bajo el `Mutex` de la
sesión.

## Cómo se importa en la app

- **«Abrir fichero…» (vía recomendada)**: selector de documentos del sistema. Después, borra el fichero del móvil y del
  ordenador. El fichero nunca debe estar en el repo, en un worktree ni en el scratchpad de una sesión de agentes.
- **«Pegar del portapapeles»**: la app lee el portapapeles solo al pulsar el botón y lo borra después (con
  `clearPrimaryClip()` en Android 9 o superior; en Android 8 la pantalla te pide que lo borres). **No borra el historial
  del portapapeles del teclado**, que puede conservar el perfil: por eso se recomienda el fichero. No verificado en
  dispositivo.
- Un texto de más de 8192 caracteres se rechaza sin procesarlo, tanto desde el fichero como desde el portapapeles.

## Formato v1

Un JSON de hasta 8192 caracteres, con **todos** los campos de la tabla y ninguno más (un campo desconocido es
`UNKNOWN_FIELD` y no se nombra). Las cadenas son JSON *string*; `version` es un número. Los errores nombran el campo,
nunca el valor.

| Campo | Forma que se exige | Para qué |
|---|---|---|
| `format` | el texto `kia-eu-signing-profile` | Marca del formato |
| `version` | el entero 1 | Versión del formato |
| `oneAppClientId` | UUID | Identidad OAuth de *authorize* y *signin* |
| `oneAppRedirectUri` | URL `https://`, ASCII imprimible, hasta 200 | `redirect_uri` OAuth |
| `cciPackageId` | nombre de paquete (minúsculas, dígitos, `_` y puntos), hasta 100 | Identidad CCI |
| `cciClientName` | 2 a 32 letras | Identidad CCI |
| `cciClientVersion` | 2 a 4 números separados por punto | Identidad CCI |
| `cciClientOsCode` | 2 a 16 minúsculas | Identidad CCI |
| `cciClientOsVersion` | dígitos y puntos, hasta 10, empieza por dígito | Identidad CCI |
| `cciDeviceModel` | hasta 40 caracteres de `A-Za-z0-9 ._-` | Identidad CCI |
| `cciNotificationProvider` | mayúsculas y `_`, 2 a 32 | Identidad CCI |
| `cciUserAgent`, `idpUserAgent`, `ccapiUserAgent` | ASCII imprimible, 1 a 200 | `User-Agent` de cada familia de llamadas |
| `fingerprintSecret`, `fingerprintPiece`, `fingerprintSuffix` | 8 a 32 alfanuméricos cada uno | Clave HMAC de la firma (en ese orden) |
| `ccspServiceId`, `ccspApplicationId` | UUID | Cabeceras `ccsp-*` y Stamp |
| `stampKeyBase64` | base64 estándar con relleno que decodifica a 32-128 bytes | Clave XOR del Stamp |
| `pushType` | 2 a 16 mayúsculas | Registro del dispositivo |

Los hosts **no** van en el perfil: están en `KiaEuEndpoints.PRODUCTION`, para que un perfil importado no pueda desviar
la contraseña ni los tokens.

## De dónde salen los valores

Identifican a la app oficial. La app no los incluye, este proyecto no los da ni explica cómo conseguirlos, y no se atienden
peticiones sobre ello. Ningún valor se copia a este repo ni se pega en una issue. Las condiciones de uso de Kia no se han
analizado: usarlos con la cuenta propia es decisión y responsabilidad de cada persona.

## Cuándo hay que importar uno nuevo

Cuando Kia rota la firma con una versión nueva de su app. La señal es `AuthError.SigningProfileOutdated`
(códigos 9035, 9036 o 9037 de la puerta de firma): el mensaje pide actualizar el perfil. El 9037 también aparece si la
hora del móvil está mal, y el mensaje lo dice; revísala antes de buscar un perfil nuevo.

## Qué detecta gitleaks y qué no

`.gitleaks.toml` tiene cinco reglas por forma que marcan estos valores si alguien los pega junto a su nombre de campo
(piezas HMAC, clave del Stamp, UUID, y los campos de texto: paquete, URI, agentes de usuario, nombre de cliente y
`pushType`), en las formas `nombre = "…"`, `nombre: Tipo = "…"` y `"nombre": "…"`. No cubren las formas
`"campo" to "…"`, textos `"""…"""`, `X: Final[str] = …` ni YAML sin comillas. Las reglas de UUID y del triplete no
dependen del nombre del campo. Tampoco cubren `cciClientVersion`, `cciClientOsCode`, `cciClientOsVersion`, `cciDeviceModel` ni
`cciNotificationProvider`: son demasiado cortos o genéricos y dependen de la revisión. Los valores sintéticos de tests
empiezan por `TEST`/`test` (o `VEVTV`, el base64 de «TEST»); si una regla marca uno, se cambia el valor, no la regla.
