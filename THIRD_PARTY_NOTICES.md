# Avisos de terceros

## hyundai_kia_connect_api

Partes de `core/api/`, `core/auth/`, `core/read/` y `data/net/` derivan de hyundai_kia_connect_api
(https://github.com/Hyundai-Kia-Connect/hyundai_kia_connect_api). Cada fichero indica el commit de upstream del que
deriva.

Ficheros derivados (rutas bajo `app/src/main/java/io/github/techtsantana/kiaconnect/`) y su origen:

| Fichero | Origen upstream | Commit |
|---|---|---|
| `core/api/Ccs2StatusMapper.kt` | `hyundai_kia_connect_api/ApiImplType1.py` y `hyundai_kia_connect_api/utils.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/api/StatusCodes.kt` | `hyundai_kia_connect_api/const.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/api/KiaResponseParser.kt` | `hyundai_kia_connect_api/ApiImplType1.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/api/JsonPaths.kt` | `hyundai_kia_connect_api/utils.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/api/ApiError.kt` | `hyundai_kia_connect_api/ApiImplType1.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/auth/CciFingerprint.kt` | `hyundai_kia_connect_api/cci_fingerprint.py` | `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` |
| `core/auth/CcapiStamp.kt` | `hyundai_kia_connect_api/ApiImplType1.py` | `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` |
| `core/auth/PasswordCipher.kt` | `hyundai_kia_connect_api/KiaUvoApiEU.py` | `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` |
| `core/auth/CciResponseParser.kt` | `hyundai_kia_connect_api/cci_auth.py` y `hyundai_kia_connect_api/cci_fingerprint.py` | `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` |
| `core/auth/SignInRedirect.kt` | `hyundai_kia_connect_api/KiaUvoApiEU.py` | `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` |
| `core/auth/SessionManager.kt` | `hyundai_kia_connect_api/KiaUvoApiEU.py` y `hyundai_kia_connect_api/VehicleManager.py` | `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` |
| `data/net/KiaAuthApi.kt` | `hyundai_kia_connect_api/KiaUvoApiEU.py`, `hyundai_kia_connect_api/cci_auth.py` y `hyundai_kia_connect_api/ApiImplType1.py` | `e1b02afe850dac878ad9cf09fe060a801cb4a6f1` |
| `core/api/TripStatsMapper.kt` | `hyundai_kia_connect_api/ApiImplType1.py` y `hyundai_kia_connect_api/KiaUvoApiEU.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/read/VehicleReader.kt` | `hyundai_kia_connect_api/KiaUvoApiEU.py` y `hyundai_kia_connect_api/ApiImplType1.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `data/net/KiaReadApi.kt` | `hyundai_kia_connect_api/KiaUvoApiEU.py` y `hyundai_kia_connect_api/ApiImplType1.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |

Los ficheros derivados no copian ningún valor de upstream que identifique a la app oficial (claves, piezas de firma,
identificadores): esos valores llegan en el perfil de firma que importa el usuario.

Licencia de hyundai_kia_connect_api, copiada literal de su fichero `LICENSE` en el commit `125bf82…` (no cambia en
`e1b02afe…`):

```
MIT License

Copyright (c) 2021, Fuat Akgun

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
