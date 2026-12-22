# Avisos de terceros

Este fichero es la fuente que se edita. La app lleva los mismos textos en `app/src/main/assets/licenses/` y los enseña en
Ajustes → «Acerca de y licencias». `LicenseCatalogTest` comprueba que cada bloque de texto de aquí sea igual a un fichero (y al
revés), que la tabla «Componentes» sea igual al catálogo de la app y que cada texto conserve su huella.

## Componentes

| Componente | Licencia | Texto |
|---|---|---|
| Lector KC (esta app) | MIT | `app-mit.txt` |
| hyundai_kia_connect_api | MIT | `hyundai-kia-connect-api-mit.txt` |
| AndroidX y Jetpack Compose | Apache-2.0 | `apache-2.0.txt` |
| Protobuf (dentro de DataStore) | BSD-3-Clause | `protobuf-bsd.txt` |
| Kotlin y kotlinx | Apache-2.0 | `apache-2.0.txt` |
| Avisos de Kotlin y kotlinx | NOTICE | `kotlin-notices.txt` |
| ThreeTen BP (dentro de Kotlin) | BSD-3-Clause | `threetenbp-bsd.txt` |
| Boost (dentro de Kotlin) | BSL-1.0 | `boost-1.0.txt` |
| OkHttp y Okio | Apache-2.0 | `apache-2.0.txt` |
| Public Suffix List (dentro de OkHttp) | MPL-2.0 | `public-suffix-list-mpl-2.0.txt` |
| Datos de Unicode (dentro de OkHttp y Kotlin) | Unicode-3.0 | `unicode-3.0.txt` |
| JetBrains annotations, JSpecify y Guava | Apache-2.0 | `apache-2.0.txt` |
| Material Symbols | Apache-2.0 | `apache-2.0.txt` |
| Outfit | OFL-1.1 | `outfit-ofl-1.1.txt` |
| Filament | Apache-2.0 | `apache-2.0.txt` |
| Draco, Basis Universal y cabeceras de Vulkan (dentro de Filament) | Apache-2.0 | `apache-2.0.txt` |
| cgltf, jsmn, meshoptimizer, robin-map, Vulkan Memory Allocator y SMOL-V (dentro de Filament) | MIT | `filament-libs-mit.txt` |
| FSR 1, GT7, gamut clipping y AgX (dentro de Filament) | MIT | `filament-core-mit.txt` |
| Snapdragon GSR, FXAA, trazado de rayos en pantalla e Imath (dentro de Filament) | BSD | `filament-core-bsd.txt` |
| SPIRV-Headers (dentro de Filament) | MIT (Khronos) | `spirv-headers-mit.txt` |
| stb_image (dentro de Filament) | Dominio público | `stb.txt` |
| libwebp (dentro de Filament) | BSD-3-Clause | `libwebp-bsd.txt` |
| Zstandard (dentro de Filament) | BSD-3-Clause | `zstandard-bsd.txt` |
| MikkTSpace (dentro de Filament) | Zlib | `mikktspace-zlib.txt` |

Los módulos de Gradle de la versión release y el componente de cada uno están en `.github/release-modules.txt`; la CI falla si
entra una dependencia sin declarar.

## Origen y huella de los textos

Los ficheros son UTF-8 con LF y copia literal de su fuente. **Al cambiar un texto hay que volver a la fuente, no a la copia.** En
los compuestos, cada parte lleva `=== título ===`, una línea en blanco y el texto sin saltos al principio ni al final; las
partes van separadas por una línea en blanco. En los extractos de cabeceras se quita el prefijo del comentario.

| Fichero | SHA-256 del texto |
|---|---|
| `hyundai-kia-connect-api-mit.txt` | `e3d86673be79a3233029d67ed9ea62a2b8d2b510743df719475c39fcd5d93e0b` |
| `apache-2.0.txt` | `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30` |
| `protobuf-bsd.txt` | `79be5e7cc8614583cdb15e4f5230887325677439a4c26c57994e64cb05c62519` |
| `kotlin-notices.txt` | `3aac14e7811dcb218f7cf4cfe3406ef54a3181c58140536cb8e0dce9b3b44120` |
| `threetenbp-bsd.txt` | `d1bc53b493a3ab387b42717ed5c4b1976a5048996f81154278100bff86d39331` |
| `boost-1.0.txt` | `8d8291caf1cee26d23acf3eb67c9f9a2d58f1c681b16a4fbe8cbfb9e3c0b5a9b` |
| `public-suffix-list-mpl-2.0.txt` | `9c920e78b180aa46898b9f0b15dd01ffc65798d5bae6d7b219483f6d6502cfea` |
| `unicode-3.0.txt` | `b4c0ae8ef04f7059f96ce5bbe0467f9fe6f6d81bbe13517701dfeb961fb4d0b6` |
| `outfit-ofl-1.1.txt` | `c676351bf8576b9aba743cd5eaa8c0e7ee0d51f805d720447b4df4ddb6a2e416` |
| `filament-libs-mit.txt` | `abd4ebb492f2fbf914e9d4a3dad091f8908ad109bb691c37d30c38c6441d26e5` |
| `filament-core-mit.txt` | `efdd57392508c5ce84da8935229ef06001714338e6ea08de0f2e9f8e3b2699a9` |
| `filament-core-bsd.txt` | `b2ff53e7115b0cf7a8ba3506670443efaa3a478a7c4e2dfb92ee3eb10e506cec` |
| `spirv-headers-mit.txt` | `96edbe52ad48e33f07bf4a492a6a7a265a9ec89f044b8651d6115d4d1ff1a74b` |
| `stb.txt` | `296bf9398cd1c82620d19cd623db6b880e31a266df7183141d49e486fc30c8da` |
| `libwebp-bsd.txt` | `539a3056e91045310d356cd26b91c4b2dddc08bab15f79426b7e0c83eff5c1df` |
| `zstandard-bsd.txt` | `7055266497633c9025b777c78eb7235af13922117480ed5c674677adc381c9d8` |
| `mikktspace-zlib.txt` | `9ae731b25215baa2b2d6047bf537fb2312f2003a6a05d3d4552010455b1e9fb0` |
| `app-mit.txt` | `130beac601f9d6145ecbf8422234cd31e5f4edf02845b39b17f8f8ae43a8f1b6` |

| Fichero | Fuente anclada | SHA-256 del original |
|---|---|---|
| `app-mit.txt` | `LICENSE` del repo, con LF | la del texto |
| `hyundai-kia-connect-api-mit.txt` | [`LICENSE`](https://github.com/Hyundai-Kia-Connect/hyundai_kia_connect_api/blob/125bf82d93e5b7b8fd3f683acab15b11070a4ede/LICENSE); igual en `e1b02afe` | la del texto |
| `apache-2.0.txt` | [Texto oficial](https://www.apache.org/licenses/LICENSE-2.0.txt), igual al [`LICENSE.txt` de OkHttp](https://github.com/square/okhttp/blob/parent-5.5.1/LICENSE.txt) | la del texto |
| `protobuf-bsd.txt` | [`LICENSE` de protobuf v29.3](https://github.com/protocolbuffers/protobuf/blob/v29.3/LICENSE) (igual en otros cuatro tags mirados; el JAR no dice qué versión lleva) | `6e5e117324afd944dcf67f36cf329843bc1a92229a8cd9bb573d7a83130fea7d` |
| | `LICENSE.txt` dentro del [JAR de DataStore 1.3.0](https://dl.google.com/dl/android/maven2/androidx/datastore/datastore-preferences-external-protobuf/1.3.0/datastore-preferences-external-protobuf-1.3.0.jar). **No es el mismo texto** que el anterior: van los dos | `a01b712fbb30f80b86851468b6fa58e80eab68f69f325e88bbc7ddf47cf1b063` |
| `kotlin-notices.txt` | `license/NOTICE.txt` de [Kotlin v2.4.21](https://github.com/JetBrains/kotlin/blob/v2.4.21/license/NOTICE.txt) | `0b09a83d3ef7795c7dec65e815866597c066c53898f2852a76599b8f5552941a` |
| | [coroutines 1.11.0](https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/license/NOTICE.txt) | `1ab6de67ef738bffae63f9aa6a8798a35e87341c83ea28d09c8dc8ca6993232a` |
| | [serialization v1.13.0](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/license/NOTICE.txt) | `ec77bba5c852830abfdefcdefbf4a22577ff4df79ec323a898d5100ca1d6f8d6` |
| `threetenbp-bsd.txt`, `boost-1.0.txt` | [`license/third_party/`](https://github.com/JetBrains/kotlin/tree/v2.4.21/license/third_party) de Kotlin v2.4.21 | las de los textos |
| `public-suffix-list-mpl-2.0.txt` | [NOTICE de OkHttp](https://github.com/square/okhttp/blob/parent-5.5.1/okhttp/src/jvmTest/resources/okhttp3/internal/publicsuffix/NOTICE), que dice dónde está la fuente | `362ad8b05fc7042f86ac08a5747452052fe422d35cd19a36a28da3f42efffa01` |
| | [MPL 2.0](https://www.mozilla.org/media/MPL/2.0/index.txt); la URL no lleva tag, la fija la huella | `3f3d9e0024b1921b067d6f7f88deb4a60cbe7a78e76c64e3f1d7fc3b779b9d04` |
| `unicode-3.0.txt` | [`LICENSE` de CLDR release-48](https://github.com/unicode-org/cldr/blob/release-48/LICENSE). El texto web de Unicode solo cambia los años del copyright y se actualiza cada año | la del texto |
| `outfit-ofl-1.1.txt` | [`OFL.txt`](https://github.com/google/fonts/blob/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl/outfit/OFL.txt), el commit de la fuente | la del texto |
| `filament-libs-mit.txt` | `LICENSE` de `cgltf` | `f619925f80ef862497aaf8e8155ef218fa6a2190055129523ca3df9119a9ba95` |
| | `jsmn` | `4675b94a50d2afe811c52785463c854f1156056632cce17cc7133939eac8ed55` |
| | `meshoptimizer` | `063805e3b8e24ceab4c5dea358b03245ee41c31be87cf65c61d836636cb494bb` |
| | `robin-map` | `11f2c685ba565a31aef1219f63a7a8845602c97bff70016b9e3278dfe51a2ec5` |
| | `vkmemalloc` (`LICENSE.txt`) | `52df2c03d6cfc9ffec13c9d3626c530fc9ce0cbe41d5ea3d10cd46edeb1aeb38` |
| | `smol-v`, todos en [`third_party/`](https://github.com/google/filament/tree/v1.82.0/third_party) | `9cea538cc1ee6680f4d13e212bfef5b581cd5d873cbedf6dc07699dbe7e69651` |
| `filament-core-mit.txt` | [`fsr/license.txt`](https://github.com/google/filament/blob/v1.82.0/filament/src/materials/fsr/license.txt) | `db089274ce766da70f5b7d791029c3486f9f9e27c8c79c652689603d3192e802` |
| | [`fsr/ffx_a.h`](https://github.com/google/filament/blob/v1.82.0/filament/src/materials/fsr/ffx_a.h), líneas 25-40 | `b909a073d53eb5319a6a3b36256bf961849d608bfa7bf78549c89de4eb2775d8` |
| | [`fsr/ffx_fsr1_mobile.fs`](https://github.com/google/filament/blob/v1.82.0/filament/src/materials/fsr/ffx_fsr1_mobile.fs), líneas 2-5 | `1d5bcc39b7dc3f61d88266d9b7aacbc1b3da5f5ebf1f0fd5a54c49d06c0435cf` |
| | [`ToneMapper.cpp`](https://github.com/google/filament/blob/v1.82.0/filament/src/ToneMapper.cpp), líneas 506-529 | `1e3212b67f2954721a4336c68fef1904204873835896e25c9ba77f9030aa42cd` |
| | [`ColorSpaceUtils.cpp`](https://github.com/google/filament/blob/v1.82.0/filament/src/ColorSpaceUtils.cpp), líneas 24-45 | `30ce340920bea62d0897e490ce44b0d8c68885d4dc7142130dd77501d90e3e00` |
| | Aviso MIT del [artículo de AgX](https://web.archive.org/web/20250119093922id_/https://iolite-engine.com/blog_posts/minimal_agx_implementation), copia archivada: la web original no respondía el 2026-12-22 | `bb4a3c1e0a94328676df3a535f10b70c33f16ec4c5bb7c5a0fbb80e2432565da` (la página) |
| `filament-core-bsd.txt` | [`sgsr/LICENSE.txt`](https://github.com/google/filament/blob/v1.82.0/filament/src/materials/sgsr/LICENSE.txt) | `bc496633d3db8c6ca1362216ec382d361b69c7d5518acd6bbfd91503febfb3ef` |
| | [`fxaa.fs`](https://github.com/google/filament/blob/v1.82.0/filament/src/materials/antiAliasing/fxaa/fxaa.fs), líneas 28-33 y 39-54 | `8783fbba5dd0b6fc22368a6a8b8d407a2d99516afe0898ae93d4d990912da084` |
| | [`surface_light_reflections.fs`](https://github.com/google/filament/blob/v1.82.0/shaders/src/surface_light_reflections.fs), líneas 19-45 | `e8c6ffcba3c5f36e872124f6afcf90b55779f3e69d7893af1e3f6c3911c3c02e` |
| | [`LICENSE.md` de Imath v3.2.3](https://github.com/AcademySoftwareFoundation/Imath/blob/v3.2.3/LICENSE.md); Filament no dice de qué versión copió | `c20236d3b39fd20eba8e3d1fb3b892a5483df2e7d8d61bf43f165d3fac22f601` |
| `spirv-headers-mit.txt` | [`LICENSE`](https://github.com/google/filament/blob/v1.82.0/third_party/spirv-headers/LICENSE), líneas 1-26 | `ea43b1de38a6f90c488800d66dec1ed671e68cda530266bc96951fb5b6307613` |
| `stb.txt`, `zstandard-bsd.txt` | [`stb/LICENSE`](https://github.com/google/filament/blob/v1.82.0/third_party/stb/LICENSE) y [`zstd/LICENSE`](https://github.com/google/filament/blob/v1.82.0/third_party/zstd/LICENSE) | las de los textos |
| `libwebp-bsd.txt` | [`COPYING`](https://github.com/google/filament/blob/v1.82.0/third_party/libwebp/COPYING) | `5aec868f669e384a22372a4e8a1a6cd7d44c64cd451f960ca69cc170d1e13acf` |
| | [`PATENTS`](https://github.com/google/filament/blob/v1.82.0/third_party/libwebp/PATENTS) | `cc3273e0694ea5896145e0677699b53471b03ea43021ddc50e7923fbb9f5023c` |
| `mikktspace-zlib.txt` | [`mikktspace.h`](https://github.com/google/filament/blob/v1.82.0/third_party/mikktspace/include/mikktspace/mikktspace.h), líneas 5-21 | `17fc433894f24c73753d548086cc4d8c5c0379f4a6edfb98b5da243e4f0bc3d0` |

## hyundai_kia_connect_api

Partes de `core/api/`, `core/auth/`, `core/read/` y `data/net/` derivan de hyundai_kia_connect_api
(https://github.com/Hyundai-Kia-Connect/hyundai_kia_connect_api). Cada fichero indica el commit de upstream del que
deriva.

Ficheros derivados (rutas bajo `app/src/main/java/io/github/techtsantana/kiaconnect/`) y su origen:

| Fichero | Origen upstream | Commit |
|---|---|---|
| `core/api/Ccs2StatusMapper.kt` | `hyundai_kia_connect_api/ApiImplType1.py` y `hyundai_kia_connect_api/utils.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/api/StatusCodes.kt` | `hyundai_kia_connect_api/const.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/api/StatusPath.kt` | `hyundai_kia_connect_api/ApiImplType1.py` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
| `core/api/FieldVocabulary.kt` | Palabras de los nombres de campo de `hyundai_kia_connect_api/ApiImplType1.py` y `tests/fixtures/` | `125bf82d93e5b7b8fd3f683acab15b11070a4ede` |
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

Los ficheros derivados no contienen ningún valor que identifique a la app oficial (claves, piezas de firma,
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

## AndroidX, Jetpack Compose y Protobuf

AndroidX, Jetpack Compose y DataStore son Apache-2.0 (texto en la sección «Material Symbols»). DataStore Preferences lleva dentro
una copia reempaquetada de Protocol Buffers (`datastore-preferences-external-protobuf`), con licencia BSD-3-Clause. El JAR no dice
qué versión lleva y su texto no es igual al de Protocol Buffers, así que van los dos:

```
=== Protocol Buffers ===

Copyright 2008 Google Inc.  All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are
met:

    * Redistributions of source code must retain the above copyright
notice, this list of conditions and the following disclaimer.
    * Redistributions in binary form must reproduce the above
copyright notice, this list of conditions and the following disclaimer
in the documentation and/or other materials provided with the
distribution.
    * Neither the name of Google Inc. nor the names of its
contributors may be used to endorse or promote products derived from
this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

Code generated by the Protocol Buffer compiler is owned by the owner
of the input file used when generating it.  This code is not
standalone and requires a support library to be linked with it.  This
support library is itself covered by the above license.

=== datastore-preferences-external-protobuf 1.3.0 ===

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are
met:

    * Redistributions of source code must retain the above copyright
notice, this list of conditions and the following disclaimer.
    * Redistributions in binary form must reproduce the above
copyright notice, this list of conditions and the following disclaimer
in the documentation and/or other materials provided with the
distribution.
    * Neither the name of the copyright holder nor the names of its
contributors may be used to endorse or promote products derived from
this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## Kotlin y kotlinx

Kotlin, kotlinx.coroutines, kotlinx.serialization y atomicfu son Apache-2.0. Sus ficheros `NOTICE` no van dentro de los JAR; se
incluyen por prudencia:

```
=== Kotlin 2.4.21 ===

   =========================================================================
   ==  NOTICE file corresponding to the section 4 d of                    ==
   ==  the Apache License, Version 2.0,                                   ==
   ==  in this case for the Kotlin Compiler distribution.                 ==
   =========================================================================

   Kotlin Compiler
   Copyright 2010-2024 JetBrains s.r.o and respective authors and developers

=== kotlinx.coroutines 1.11.0 ===

=========================================================================
==  NOTICE file corresponding to the section 4 d of                    ==
==  the Apache License, Version 2.0,                                   ==
==  in this case for the kotlinx.coroutines library.                   ==
=========================================================================

kotlinx.coroutines library.
Copyright 2016-2025 JetBrains s.r.o and contributors

=== kotlinx.serialization 1.13.0 ===

   =========================================================================
   ==  NOTICE file corresponding to the section 4 d of                    ==
   ==  the Apache License, Version 2.0,                                   ==
   ==  in this case for the kotlix.serialization library.                 ==
   =========================================================================

   kotlinx.serialization library.
   Copyright 2017-2019 JetBrains s.r.o and respective authors and developers
```

`kotlin-stdlib` lleva código de otros proyectos. El de GWT y Guava es Apache-2.0. ThreeTen BP (BSD-3-Clause):

```
Copyright (c) 2007-present, Stephen Colebourne & Michael Nascimento Santos.

All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

* Redistributions of source code must retain the above copyright notice,
  this list of conditions and the following disclaimer.

* Redistributions in binary form must reproduce the above copyright notice,
  this list of conditions and the following disclaimer in the documentation
  and/or other materials provided with the distribution.

* Neither the name of JSR-310 nor the names of its contributors
  may be used to endorse or promote products derived from this software
  without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF
LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING
NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

Boost (BSL-1.0):

```
Boost Software License - Version 1.0 - August 17th, 2003

Permission is hereby granted, free of charge, to any person or organization
obtaining a copy of the software and accompanying documentation covered by
this license (the "Software") to use, reproduce, display, distribute,
execute, and transmit the Software, and to prepare derivative works of the
Software, and to permit third-parties to whom the Software is furnished to
do so, all subject to the following:

The copyright notices in the Software and this entire statement, including
the above license grant, this restriction and the following disclaimer,
must be included in all copies of the Software, in whole or in part, and
all derivative works of the Software, unless such copies or derivative
works are solely in the form of machine-executable object code generated by
a source language processor.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE, TITLE AND NON-INFRINGEMENT. IN NO EVENT
SHALL THE COPYRIGHT HOLDERS OR ANYONE DISTRIBUTING THE SOFTWARE BE LIABLE
FOR ANY DAMAGES OR OTHER LIABILITY, WHETHER IN CONTRACT, TORT OR OTHERWISE,
ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER
DEALINGS IN THE SOFTWARE.
```

## OkHttp y Okio

Apache-2.0. OkHttp lleva dentro del APK la Public Suffix List (`assets/PublicSuffixDatabase.list`), con licencia MPL-2.0. Su aviso
dice dónde se consigue la fuente:

```
=== Public Suffix List (OkHttp 5.5.1) ===

Note that public_suffix_list.dat is compiled from The Public Suffix List:
https://publicsuffix.org/list/public_suffix_list.dat

It is subject to the terms of the Mozilla Public License, v. 2.0:
https://mozilla.org/MPL/2.0/

=== Mozilla Public License 2.0 ===

Mozilla Public License Version 2.0
==================================

1. Definitions
--------------

1.1. "Contributor"
    means each individual or legal entity that creates, contributes to
    the creation of, or owns Covered Software.

1.2. "Contributor Version"
    means the combination of the Contributions of others (if any) used
    by a Contributor and that particular Contributor's Contribution.

1.3. "Contribution"
    means Covered Software of a particular Contributor.

1.4. "Covered Software"
    means Source Code Form to which the initial Contributor has attached
    the notice in Exhibit A, the Executable Form of such Source Code
    Form, and Modifications of such Source Code Form, in each case
    including portions thereof.

1.5. "Incompatible With Secondary Licenses"
    means

    (a) that the initial Contributor has attached the notice described
        in Exhibit B to the Covered Software; or

    (b) that the Covered Software was made available under the terms of
        version 1.1 or earlier of the License, but not also under the
        terms of a Secondary License.

1.6. "Executable Form"
    means any form of the work other than Source Code Form.

1.7. "Larger Work"
    means a work that combines Covered Software with other material, in
    a separate file or files, that is not Covered Software.

1.8. "License"
    means this document.

1.9. "Licensable"
    means having the right to grant, to the maximum extent possible,
    whether at the time of the initial grant or subsequently, any and
    all of the rights conveyed by this License.

1.10. "Modifications"
    means any of the following:

    (a) any file in Source Code Form that results from an addition to,
        deletion from, or modification of the contents of Covered
        Software; or

    (b) any new file in Source Code Form that contains any Covered
        Software.

1.11. "Patent Claims" of a Contributor
    means any patent claim(s), including without limitation, method,
    process, and apparatus claims, in any patent Licensable by such
    Contributor that would be infringed, but for the grant of the
    License, by the making, using, selling, offering for sale, having
    made, import, or transfer of either its Contributions or its
    Contributor Version.

1.12. "Secondary License"
    means either the GNU General Public License, Version 2.0, the GNU
    Lesser General Public License, Version 2.1, the GNU Affero General
    Public License, Version 3.0, or any later versions of those
    licenses.

1.13. "Source Code Form"
    means the form of the work preferred for making modifications.

1.14. "You" (or "Your")
    means an individual or a legal entity exercising rights under this
    License. For legal entities, "You" includes any entity that
    controls, is controlled by, or is under common control with You. For
    purposes of this definition, "control" means (a) the power, direct
    or indirect, to cause the direction or management of such entity,
    whether by contract or otherwise, or (b) ownership of more than
    fifty percent (50%) of the outstanding shares or beneficial
    ownership of such entity.

2. License Grants and Conditions
--------------------------------

2.1. Grants

Each Contributor hereby grants You a world-wide, royalty-free,
non-exclusive license:

(a) under intellectual property rights (other than patent or trademark)
    Licensable by such Contributor to use, reproduce, make available,
    modify, display, perform, distribute, and otherwise exploit its
    Contributions, either on an unmodified basis, with Modifications, or
    as part of a Larger Work; and

(b) under Patent Claims of such Contributor to make, use, sell, offer
    for sale, have made, import, and otherwise transfer either its
    Contributions or its Contributor Version.

2.2. Effective Date

The licenses granted in Section 2.1 with respect to any Contribution
become effective for each Contribution on the date the Contributor first
distributes such Contribution.

2.3. Limitations on Grant Scope

The licenses granted in this Section 2 are the only rights granted under
this License. No additional rights or licenses will be implied from the
distribution or licensing of Covered Software under this License.
Notwithstanding Section 2.1(b) above, no patent license is granted by a
Contributor:

(a) for any code that a Contributor has removed from Covered Software;
    or

(b) for infringements caused by: (i) Your and any other third party's
    modifications of Covered Software, or (ii) the combination of its
    Contributions with other software (except as part of its Contributor
    Version); or

(c) under Patent Claims infringed by Covered Software in the absence of
    its Contributions.

This License does not grant any rights in the trademarks, service marks,
or logos of any Contributor (except as may be necessary to comply with
the notice requirements in Section 3.4).

2.4. Subsequent Licenses

No Contributor makes additional grants as a result of Your choice to
distribute the Covered Software under a subsequent version of this
License (see Section 10.2) or under the terms of a Secondary License (if
permitted under the terms of Section 3.3).

2.5. Representation

Each Contributor represents that the Contributor believes its
Contributions are its original creation(s) or it has sufficient rights
to grant the rights to its Contributions conveyed by this License.

2.6. Fair Use

This License is not intended to limit any rights You have under
applicable copyright doctrines of fair use, fair dealing, or other
equivalents.

2.7. Conditions

Sections 3.1, 3.2, 3.3, and 3.4 are conditions of the licenses granted
in Section 2.1.

3. Responsibilities
-------------------

3.1. Distribution of Source Form

All distribution of Covered Software in Source Code Form, including any
Modifications that You create or to which You contribute, must be under
the terms of this License. You must inform recipients that the Source
Code Form of the Covered Software is governed by the terms of this
License, and how they can obtain a copy of this License. You may not
attempt to alter or restrict the recipients' rights in the Source Code
Form.

3.2. Distribution of Executable Form

If You distribute Covered Software in Executable Form then:

(a) such Covered Software must also be made available in Source Code
    Form, as described in Section 3.1, and You must inform recipients of
    the Executable Form how they can obtain a copy of such Source Code
    Form by reasonable means in a timely manner, at a charge no more
    than the cost of distribution to the recipient; and

(b) You may distribute such Executable Form under the terms of this
    License, or sublicense it under different terms, provided that the
    license for the Executable Form does not attempt to limit or alter
    the recipients' rights in the Source Code Form under this License.

3.3. Distribution of a Larger Work

You may create and distribute a Larger Work under terms of Your choice,
provided that You also comply with the requirements of this License for
the Covered Software. If the Larger Work is a combination of Covered
Software with a work governed by one or more Secondary Licenses, and the
Covered Software is not Incompatible With Secondary Licenses, this
License permits You to additionally distribute such Covered Software
under the terms of such Secondary License(s), so that the recipient of
the Larger Work may, at their option, further distribute the Covered
Software under the terms of either this License or such Secondary
License(s).

3.4. Notices

You may not remove or alter the substance of any license notices
(including copyright notices, patent notices, disclaimers of warranty,
or limitations of liability) contained within the Source Code Form of
the Covered Software, except that You may alter any license notices to
the extent required to remedy known factual inaccuracies.

3.5. Application of Additional Terms

You may choose to offer, and to charge a fee for, warranty, support,
indemnity or liability obligations to one or more recipients of Covered
Software. However, You may do so only on Your own behalf, and not on
behalf of any Contributor. You must make it absolutely clear that any
such warranty, support, indemnity, or liability obligation is offered by
You alone, and You hereby agree to indemnify every Contributor for any
liability incurred by such Contributor as a result of warranty, support,
indemnity or liability terms You offer. You may include additional
disclaimers of warranty and limitations of liability specific to any
jurisdiction.

4. Inability to Comply Due to Statute or Regulation
---------------------------------------------------

If it is impossible for You to comply with any of the terms of this
License with respect to some or all of the Covered Software due to
statute, judicial order, or regulation then You must: (a) comply with
the terms of this License to the maximum extent possible; and (b)
describe the limitations and the code they affect. Such description must
be placed in a text file included with all distributions of the Covered
Software under this License. Except to the extent prohibited by statute
or regulation, such description must be sufficiently detailed for a
recipient of ordinary skill to be able to understand it.

5. Termination
--------------

5.1. The rights granted under this License will terminate automatically
if You fail to comply with any of its terms. However, if You become
compliant, then the rights granted under this License from a particular
Contributor are reinstated (a) provisionally, unless and until such
Contributor explicitly and finally terminates Your grants, and (b) on an
ongoing basis, if such Contributor fails to notify You of the
non-compliance by some reasonable means prior to 60 days after You have
come back into compliance. Moreover, Your grants from a particular
Contributor are reinstated on an ongoing basis if such Contributor
notifies You of the non-compliance by some reasonable means, this is the
first time You have received notice of non-compliance with this License
from such Contributor, and You become compliant prior to 30 days after
Your receipt of the notice.

5.2. If You initiate litigation against any entity by asserting a patent
infringement claim (excluding declaratory judgment actions,
counter-claims, and cross-claims) alleging that a Contributor Version
directly or indirectly infringes any patent, then the rights granted to
You by any and all Contributors for the Covered Software under Section
2.1 of this License shall terminate.

5.3. In the event of termination under Sections 5.1 or 5.2 above, all
end user license agreements (excluding distributors and resellers) which
have been validly granted by You or Your distributors under this License
prior to termination shall survive termination.

************************************************************************
*                                                                      *
*  6. Disclaimer of Warranty                                           *
*  -------------------------                                           *
*                                                                      *
*  Covered Software is provided under this License on an "as is"       *
*  basis, without warranty of any kind, either expressed, implied, or  *
*  statutory, including, without limitation, warranties that the       *
*  Covered Software is free of defects, merchantable, fit for a        *
*  particular purpose or non-infringing. The entire risk as to the     *
*  quality and performance of the Covered Software is with You.        *
*  Should any Covered Software prove defective in any respect, You     *
*  (not any Contributor) assume the cost of any necessary servicing,   *
*  repair, or correction. This disclaimer of warranty constitutes an   *
*  essential part of this License. No use of any Covered Software is   *
*  authorized under this License except under this disclaimer.         *
*                                                                      *
************************************************************************

************************************************************************
*                                                                      *
*  7. Limitation of Liability                                          *
*  --------------------------                                          *
*                                                                      *
*  Under no circumstances and under no legal theory, whether tort      *
*  (including negligence), contract, or otherwise, shall any           *
*  Contributor, or anyone who distributes Covered Software as          *
*  permitted above, be liable to You for any direct, indirect,         *
*  special, incidental, or consequential damages of any character      *
*  including, without limitation, damages for lost profits, loss of    *
*  goodwill, work stoppage, computer failure or malfunction, or any    *
*  and all other commercial damages or losses, even if such party      *
*  shall have been informed of the possibility of such damages. This   *
*  limitation of liability shall not apply to liability for death or   *
*  personal injury resulting from such party's negligence to the       *
*  extent applicable law prohibits such limitation. Some               *
*  jurisdictions do not allow the exclusion or limitation of           *
*  incidental or consequential damages, so this exclusion and          *
*  limitation may not apply to You.                                    *
*                                                                      *
************************************************************************

8. Litigation
-------------

Any litigation relating to this License may be brought only in the
courts of a jurisdiction where the defendant maintains its principal
place of business and such litigation shall be governed by laws of that
jurisdiction, without reference to its conflict-of-law provisions.
Nothing in this Section shall prevent a party's ability to bring
cross-claims or counter-claims.

9. Miscellaneous
----------------

This License represents the complete agreement concerning the subject
matter hereof. If any provision of this License is held to be
unenforceable, such provision shall be reformed only to the extent
necessary to make it enforceable. Any law or regulation which provides
that the language of a contract shall be construed against the drafter
shall not be used to construe this License against a Contributor.

10. Versions of the License
---------------------------

10.1. New Versions

Mozilla Foundation is the license steward. Except as provided in Section
10.3, no one other than the license steward has the right to modify or
publish new versions of this License. Each version will be given a
distinguishing version number.

10.2. Effect of New Versions

You may distribute the Covered Software under the terms of the version
of the License under which You originally received the Covered Software,
or under the terms of any subsequent version published by the license
steward.

10.3. Modified Versions

If you create software not governed by this License, and you want to
create a new license for such software, you may create and use a
modified version of this License if you rename the license and remove
any references to the name of the license steward (except to note that
such modified license differs from this License).

10.4. Distributing Source Code Form that is Incompatible With Secondary
Licenses

If You choose to distribute Source Code Form that is Incompatible With
Secondary Licenses under the terms of this version of the License, the
notice described in Exhibit B of this License must be attached.

Exhibit A - Source Code Form License Notice
-------------------------------------------

  This Source Code Form is subject to the terms of the Mozilla Public
  License, v. 2.0. If a copy of the MPL was not distributed with this
  file, You can obtain one at https://mozilla.org/MPL/2.0/.

If it is not possible or desirable to put the notice in a particular
file, then You may include the notice in a location (such as a LICENSE
file in a relevant directory) where a recipient would be likely to look
for such a notice.

You may add additional accurate notices of copyright ownership.

Exhibit B - "Incompatible With Secondary Licenses" Notice
---------------------------------------------------------

  This Source Code Form is "Incompatible With Secondary Licenses", as
  defined by the Mozilla Public License, v. 2.0.
```

## Datos de Unicode

OkHttp (tabla IDNA, Unicode 15.1) y Kotlin (tablas de mayúsculas y minúsculas, Unicode 13) llevan tablas generadas a partir de
datos de Unicode. Que su licencia alcance a tablas derivadas es una lectura prudente:

```
UNICODE LICENSE V3

COPYRIGHT AND PERMISSION NOTICE

Copyright © 2004-2025 Unicode, Inc.

NOTICE TO USER: Carefully read the following legal agreement. BY
DOWNLOADING, INSTALLING, COPYING OR OTHERWISE USING DATA FILES, AND/OR
SOFTWARE, YOU UNEQUIVOCALLY ACCEPT, AND AGREE TO BE BOUND BY, ALL OF THE
TERMS AND CONDITIONS OF THIS AGREEMENT. IF YOU DO NOT AGREE, DO NOT
DOWNLOAD, INSTALL, COPY, DISTRIBUTE OR USE THE DATA FILES OR SOFTWARE.

Permission is hereby granted, free of charge, to any person obtaining a
copy of data files and any associated documentation (the "Data Files") or
software and any associated documentation (the "Software") to deal in the
Data Files or Software without restriction, including without limitation
the rights to use, copy, modify, merge, publish, distribute, and/or sell
copies of the Data Files or Software, and to permit persons to whom the
Data Files or Software are furnished to do so, provided that either (a)
this copyright and permission notice appear with all copies of the Data
Files or Software, or (b) this copyright and permission notice appear in
associated Documentation.

THE DATA FILES AND SOFTWARE ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY
KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF
THIRD PARTY RIGHTS.

IN NO EVENT SHALL THE COPYRIGHT HOLDER OR HOLDERS INCLUDED IN THIS NOTICE
BE LIABLE FOR ANY CLAIM, OR ANY SPECIAL INDIRECT OR CONSEQUENTIAL DAMAGES,
OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS,
WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,
ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THE DATA
FILES OR SOFTWARE.

Except as contained in this notice, the name of a copyright holder shall
not be used in advertising or otherwise to promote the sale, use or other
dealings in these Data Files or Software without prior written
authorization of the copyright holder.

SPDX-License-Identifier: Unicode-3.0
```

## JetBrains annotations, JSpecify y Guava

`org.jetbrains:annotations`, `org.jspecify:jspecify` y `com.google.guava:listenablefuture` son Apache-2.0, el mismo texto de la
sección siguiente.

## Material Symbols

Los iconos de `app/src/main/res/drawable/ic_*.xml` (salvo `ic_launcher_foreground.xml`) son *vector drawables* de
Material Symbols, estilo *outlined*, de google/material-design-icons (https://github.com/google/material-design-icons),
copiados del commit `10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7`, ruta
`symbols/android/<símbolo>/materialsymbolsoutlined/<símbolo>_24px.xml`.

Cambios en cada fichero: se quita el atributo `android:tint` (el color lo pone la app al pintarlo) y se añade un
comentario de origen en la primera línea. El `pathData` no cambia.

| Fichero | Símbolo |
|---|---|
| `ic_nav_home.xml` | `home` |
| `ic_nav_location.xml` | `location_on` |
| `ic_nav_trips.xml` | `route` |
| `ic_nav_settings.xml` | `settings` |
| `ic_car.xml` | `directions_car` |
| `ic_fuel.xml` | `local_gas_station` |
| `ic_odometer.xml` | `speed` |
| `ic_lock.xml` | `lock` |
| `ic_lock_open.xml` | `lock_open` |
| `ic_lights.xml` | `emoji_objects` |
| `ic_tire.xml` | `tire_repair` |
| `ic_battery.xml` | `battery_5_bar` |
| `ic_climate.xml` | `thermostat` |
| `ic_warning.xml` | `warning` |
| `ic_level_ok.xml` | `check_circle` |
| `ic_level_problem.xml` | `error` |
| `ic_level_unknown.xml` | `help` |
| `ic_level_info.xml` | `info` |
| `ic_refresh.xml` | `refresh` |
| `ic_chart.xml` | `bar_chart` |
| `ic_raw.xml` | `data_object` |
| `ic_map.xml` | `map` |
| `ic_swap.xml` | `swap_horiz` |
| `ic_logout.xml` | `logout` |

El repositorio no tiene fichero `NOTICE`. Licencia de google/material-design-icons: Apache License 2.0, el
mismo texto que su fichero `LICENSE` en el commit `10ecc14…`. Es también la de todos los componentes con Apache-2.0 de la
tabla «Componentes»:

```

                                 Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work
      (an example is provided in the Appendix below).

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner. For the purposes of this definition, "submitted"
      means any form of electronic, verbal, or written communication sent
      to the Licensor or its representatives, including but not limited to
      communication on electronic mailing lists, source code control systems,
      and issue tracking systems that are managed by, or on behalf of, the
      Licensor for the purpose of discussing and improving the Work, but
      excluding communication that is conspicuously marked or otherwise
      designated in writing by the copyright owner as "Not a Contribution."

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear. The contents
          of the NOTICE file are for informational purposes only and
          do not modify the License. You may add Your own attribution
          notices within Derivative Works that You distribute, alongside
          or as an addendum to the NOTICE text from the Work, provided
          that such additional attribution notices cannot be construed
          as modifying the License.

      You may add Your own copyright statement to Your modifications and
      may provide additional or different license terms and conditions
      for use, reproduction, or distribution of Your modifications, or
      for any such Derivative Works as a whole, provided Your use,
      reproduction, and distribution of the Work otherwise complies with
      the conditions stated in this License.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.
      Notwithstanding the above, nothing herein shall supersede or modify
      the terms of any separate license agreement you may have executed
      with Licensor regarding such Contributions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or consequential damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work (including but not limited to damages for loss of goodwill,
      work stoppage, computer failure or malfunction, or any and all
      other commercial damages or losses), even if such Contributor
      has been advised of the possibility of such damages.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License. However, in accepting such obligations, You may act only
      on Your own behalf and on Your sole responsibility, not on behalf
      of any other Contributor, and only if You agree to indemnify,
      defend, and hold each Contributor harmless for any liability
      incurred by, or claims asserted against, such Contributor by reason
      of your accepting any such warranty or additional liability.

   END OF TERMS AND CONDITIONS

   APPENDIX: How to apply the Apache License to your work.

      To apply the Apache License to your work, attach the following
      boilerplate notice, with the fields enclosed by brackets "[]"
      replaced with your own identifying information. (Don't include
      the brackets!)  The text should be enclosed in the appropriate
      comment syntax for the file format. We also recommend that a
      file or class name and description of purpose be included on the
      same "printed page" as the copyright notice for easier
      identification within third-party archives.

   Copyright [yyyy] [name of copyright owner]

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
```

## Outfit

La fuente de títulos y cifras (#27) es Outfit, fuente variable (eje `wght`), de google/fonts
(https://github.com/google/fonts), copiada sin cambios del commit `ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9`, ruta
`ofl/outfit/Outfit[wght].ttf`. Upstream: googlefonts/Outfit-Fonts, commit `902773808eb372f70fb34e8946dd1ffe604efc79`
(`fonts/variable/Outfit[wght].ttf`). Licencia: SIL Open Font License 1.1 (`OFL-1.1`), sin nombre reservado.

| Fichero | Tamaño | SHA-256 |
|---|---|---|
| `app/src/main/res/font/outfit_variable.ttf` | 110 884 B | `fc7287273e66929776e2ba54f144fe699080bec29f61bf649d70d871468aeade` |

Va dentro del APK; no se descarga nada en tiempo de ejecución (sin `GoogleFont` ni proveedores de fuentes). La tabla
`name` del fichero lleva en UTF-16 las direcciones web del proyecto y de la licencia: son datos de la fuente y la app
no las abre.

Licencia, copiada literal de `ofl/outfit/OFL.txt` en el mismo commit:

```
Copyright 2021 The Outfit Project Authors (https://github.com/Outfitio/Outfit-Fonts)

This Font Software is licensed under the SIL Open Font License, Version 1.1.
This license is copied below, and is also available with a FAQ at:
https://scripts.sil.org/OFL


-----------------------------------------------------------
SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007
-----------------------------------------------------------

PREAMBLE
The goals of the Open Font License (OFL) are to stimulate worldwide
development of collaborative font projects, to support the font creation
efforts of academic and linguistic communities, and to provide a free and
open framework in which fonts may be shared and improved in partnership
with others.

The OFL allows the licensed fonts to be used, studied, modified and
redistributed freely as long as they are not sold by themselves. The
fonts, including any derivative works, can be bundled, embedded, 
redistributed and/or sold with any software provided that any reserved
names are not used by derivative works. The fonts and derivatives,
however, cannot be released under any other type of license. The
requirement for fonts to remain under this license does not apply
to any document created using the fonts or their derivatives.

DEFINITIONS
"Font Software" refers to the set of files released by the Copyright
Holder(s) under this license and clearly marked as such. This may
include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the
copyright statement(s).

"Original Version" refers to the collection of Font Software components as
distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting,
or substituting -- in part or in whole -- any of the components of the
Original Version, by changing formats or by porting the Font Software to a
new environment.

"Author" refers to any designer, engineer, programmer, technical
writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS
Permission is hereby granted, free of charge, to any person obtaining
a copy of the Font Software, to use, study, copy, merge, embed, modify,
redistribute, and sell modified and unmodified copies of the Font
Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components,
in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled,
redistributed and/or sold with any software, provided that each copy
contains the above copyright notice and this license. These can be
included either as stand-alone text files, human-readable headers or
in the appropriate machine-readable metadata fields within text or
binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font
Name(s) unless explicit written permission is granted by the corresponding
Copyright Holder. This restriction only applies to the primary font name as
presented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font
Software shall not be used to promote, endorse or advertise any
Modified Version, except to acknowledge the contribution(s) of the
Copyright Holder(s) and the Author(s) or with their explicit written
permission.

5) The Font Software, modified or unmodified, in part or in whole,
must be distributed entirely under this license, and must not be
distributed under any other license. The requirement for fonts to
remain under this license does not apply to any document created
using the Font Software.

TERMINATION
This license becomes null and void if any of the above conditions are
not met.

DISCLAIMER
THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT
OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE
COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
INCLUDING ANY GENERAL, SPECIAL, INDIRECT, INCIDENTAL, OR CONSEQUENTIAL
DAMAGES, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
FROM, OUT OF THE USE OR INABILITY TO USE THE FONT SOFTWARE OR FROM
OTHER DEALINGS IN THE FONT SOFTWARE.
```

## Filament

El coche en 3D de Inicio (#27) usa Filament 1.82.0 de google/filament (https://github.com/google/filament), tag `v1.82.0`,
commit `7784a775b8ccc6ef5c88570c405384dd13924970`. Licencia: Apache License 2.0 (`Apache-2.0`; texto completo en la sección
«Material Symbols»). El repositorio no tiene fichero `NOTICE`. Se usan sin cambios dos artefactos de Maven Central, con su huella
comprobada en CI (`.github/scripts/verify-filament-aars.sh`):

| Artefacto | SHA-256 del AAR | Nativa (solo `arm64-v8a`) |
|---|---|---|
| `com.google.android.filament:filament-android:1.82.0` | `37b95538688122a396d3130d21d968ddc28131b5082752c35304ba6e7972641a` | `libfilament-jni.so` |
| `com.google.android.filament:gltfio-android:1.82.0` | `1ca92fce03f43b25def181c3718be194d2270fb495118222c21fbba01203b58f` | `libgltfio-jni.so` |

### Código de terceros dentro de las nativas

Componentes de `third_party/` que enlazan esas dos nativas según los `CMakeLists.txt` del tag
(`android/filament-android`, `android/gltfio-android`, `libs/gltfio`, `filament/backend`, `libs/geometry`). La versión
sale del propio componente en el tag; el commit es el último de google/filament que tocó su carpeta antes del tag. Lista revisada a
mano (H7): las nativas no llevan símbolos y una parte se deduce del grafo de enlace. **Al subir Filament hay que repetir la
revisión** sobre `filament/`, `shaders/`, `libs/` y `third_party/` del tag nuevo y sobre las `.so`.

| Componente | Versión en el tag | Último commit de la carpeta | Licencia | Nativa |
|---|---|---|---|---|
| cgltf | 1.15 (`cgltf.h`) | `f0b81f8be3261d771ddd2f3a582e2dffeb9d01ae` | MIT | `libgltfio-jni.so` |
| meshoptimizer | 0.18 (`MESHOPTIMIZER_VERSION 180`) | `609dc97c4abf218d90926f83b40aede65afc802a` | MIT | `libgltfio-jni.so` |
| Draco (decodificador) | 1.5.7 (`draco_version.h`) | `955b325a662c7deb075bceffabe5e4b684402ea5` | Apache-2.0 | `libgltfio-jni.so` |
| Basis Universal (transcodificador) | sin número en el tag | `1c0300435eeac5fe67fb3de64728440db9b588bf` | Apache-2.0 | `libgltfio-jni.so` |
| stb (`stb_image`) | 2.20 | `1e3ddd612e921da8413ae09e9de682ea7dc35094` | dominio público o MIT | `libgltfio-jni.so` |
| libwebp (decodificador) | 1.6.0 (`NEWS`) | `96b8015fb4de40f0184d8931631f064d727b8024` | BSD-3-Clause | `libgltfio-jni.so` |
| Zstandard | 1.5.7 (`zstd.h`) | `71d07230266d2f9946495cc7fea8029cf2463b3e` | BSD-3-Clause (doble con GPL-2.0; se usa la BSD) | las dos |
| robin-map | 1.4.1 (`CMakeLists.txt`) | `ad8c188f5824b6df1b7d6fb846664cbf1d850382` | MIT | las dos (solo cabeceras) |
| MikkTSpace | sin número | `984006ee2596a9c69642a721a1b308083e1bba30` | Zlib | `libfilament-jni.so` (`geometry`) |
| Vulkan Memory Allocator | 3.4.0 | `56443b6af2d6f720e902f9f14319d87ac9d8e72e` | MIT | `libfilament-jni.so` (backend Vulkan) |
| SMOL-V | changelog 2018-10-27 | `4162a5e49e87d884297735450761719bf51e2345` | MIT o dominio público | `libfilament-jni.so` (backend Vulkan) |
| jsmn | copiado dentro de `cgltf.h` | (el de cgltf) | MIT | `libgltfio-jni.so` (deducción por el enlace) |
| SPIRV-Headers | sin número | (carpeta `third_party/spirv-headers`) | MIT (Khronos) | `libfilament-jni.so` (backend Vulkan; deducción por el enlace) |
| Cabeceras de Vulkan | sin número | (carpeta `libs/bluevk/include`) | Apache-2.0 | `libfilament-jni.so` (backend Vulkan; deducción por el enlace) |

La app usa el backend OpenGL; el de Vulkan va dentro de `libfilament-jni.so` aunque no se use.

SMOL-V se ve en las `.so` del APK (su marca aparece 131 veces). De jsmn, SPIRV-Headers, robin-map, stb, MikkTSpace y Vulkan
Memory Allocator la presencia es una deducción por el enlace.

Las nativas llevan además libc++ de LLVM (Apache-2.0 con excepción de LLVM), cuya [excepción](https://llvm.org/LICENSE.txt)
exime de dar el aviso en código objeto: por eso no tiene fila en «Componentes».

### Código con licencia propia en `filament/`, `shaders/` y `libs/`

Buscado por cabeceras de licencia y frases de procedencia en el tag `v1.82.0`, y contrastado con las `.so` del APK. Es una
búsqueda por patrones: no es una comparación línea a línea ni ve código copiado sin citar.

| Código | Dónde está en el tag | Licencia | Evidencia en el APK |
|---|---|---|---|
| AMD FidelityFX FSR 1, con aviso de Michal Drobot y la variante móvil de atyuwen | `filament/src/materials/fsr/` | MIT | **Cadenas** `fsr_easu`, `fsr_easu_mobile`, `fsr_rcas`, `FsrEasuL` |
| Snapdragon GSR | `filament/src/materials/sgsr/` | BSD-3-Clause | **Cadena** `sgsr1` |
| FXAA 3.11 (G3D y NVIDIA) | `filament/src/materials/antiAliasing/fxaa/fxaa.fs` | «BSD», sin el texto, más aviso de NVIDIA | **Cadenas** `fxaaConsole…` |
| Tone mapper GT7 | `filament/src/ToneMapper.cpp:506-529` | MIT (Polyphony Digital) | **Símbolos** `GT7ToneMapper` |
| Gamut clipping | `filament/src/ColorSpaceUtils.cpp:24-45` | MIT (Björn Ottosson) | **Constantes** 4,0767416621 y −3,3077115913 en el código |
| AgX mínimo | `filament/src/ToneMapper.cpp:717` y `:732`, «adapted from» sin licencia en el tag | MIT (Missing Deadlines), según el artículo original | **Constantes** del polinomio en el código |
| Trazado de rayos en pantalla | `shaders/src/surface_light_reflections.fs:19-45` | BSD de 2 cláusulas (McGuire y Mara) | *Deducción*: los materiales de gltfio declaran `reflections : screenspace`. Los *shaders* van optimizados y sin nombres de función |
| Imath | `libs/math/include/math/TMatHelpers.h:627`, «taken from» | BSD-3-Clause | *Deducción*: cabecera que usan las dos nativas |

Avisos MIT de `third_party/` (cgltf, jsmn, meshoptimizer, robin-map, Vulkan Memory Allocator y SMOL-V):

```
=== cgltf ===

Copyright (c) 2018-2021 Johannes Kuhlmann

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

=== jsmn ===

Copyright (c) 2010 Serge A. Zaitsev

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.

=== meshoptimizer ===

MIT License

Copyright (c) 2016-2022 Arseny Kapoulkine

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

=== robin-map ===

MIT License

Copyright (c) 2017 Thibaut Goetghebuer-Planchon <tessil@gmx.com>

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

=== Vulkan Memory Allocator ===

Copyright (c) 2017-2026 Advanced Micro Devices, Inc. All rights reserved.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.  IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.

=== SMOL-V ===

------------------------------------------------------------------------------
This software is available under 2 licenses -- choose whichever you prefer.
------------------------------------------------------------------------------
ALTERNATIVE A - MIT License
Copyright (c) 2016-2018 Aras Pranckevicius
Permission is hereby granted, free of charge, to any person obtaining a copy of
this software and associated documentation files (the "Software"), to deal in
the Software without restriction, including without limitation the rights to
use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies
of the Software, and to permit persons to whom the Software is furnished to do
so, subject to the following conditions:
The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.
THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
------------------------------------------------------------------------------
ALTERNATIVE B - Public Domain (www.unlicense.org)
This is free and unencumbered software released into the public domain.
Anyone is free to copy, modify, publish, use, compile, sell, or distribute this
software, either in source code form or as a compiled binary, for any purpose,
commercial or non-commercial, and by any means.
In jurisdictions that recognize copyright laws, the author or authors of this
software dedicate any and all copyright interest in the software to the public
domain. We make this dedication for the benefit of the public at large and to
the detriment of our heirs and successors. We intend this dedication to be an
overt act of relinquishment in perpetuity of all present and future rights to
this software under copyright law.
THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN
ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION
WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
------------------------------------------------------------------------------
```

Avisos MIT de `filament/` (FSR 1, GT7, gamut clipping y AgX):

```
=== AMD FidelityFX Super Resolution 1 ===

Copyright (c) 2021 Advanced Micro Devices, Inc. All rights reserved.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.  IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.

=== Michal Drobot, en ffx_a.h ===

MIT LICENSE
===========
Copyright (c) 2014 Michal Drobot (for concepts used in "FLOAT APPROXIMATIONS").
-----------
Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation
files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy,
modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
Software is furnished to do so, subject to the following conditions:
-----------
The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
Software.
-----------
THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.  IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE,
ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

=== FSR para móviles (atyuwen), en ffx_fsr1_mobile.fs ===

An optimized AMD FSR's EASU implementation for Mobiles
Based on https://github.com/GPUOpen-Effects/FidelityFX-FSR/blob/master/ffx-fsr/ffx_fsr1.h
Details can be found: https://atyuwen.github.io/posts/optimizing-fsr/
Distributed under the MIT License.

=== GT7 tone mapper ===

The following implementation is based on code provided by Polyphony Digital,
under the following license:

MIT License

Copyright (c) 2025 Polyphony Digital Inc.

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

=== Gamut clipping ===

The section below is subject to the following license.
Source: https://bottosson.github.io/posts/gamutclipping/

Copyright (c) 2021 Björn Ottosson

Permission is hereby granted, free of charge, to any person obtaining a copy of
this software and associated documentation files (the "Software"), to deal in
the Software without restriction, including without limitation the rights to
use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies
of the Software, and to permit persons to whom the Software is furnished to do
so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

=== AgX minimal ===

MIT License

Copyright (c) 2024 Missing Deadlines (Benjamin Wrensch)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

Avisos BSD de `filament/`, `shaders/` y `libs/` (Snapdragon GSR, FXAA, trazado de rayos en pantalla e Imath):

```
=== Snapdragon Game Super Resolution ===

Copyright (c) 2023, Qualcomm Innovation Center, Inc. All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice,
   this list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

3. Neither the name of the copyright holder nor the names of its contributors
   may be used to endorse or promote products derived from this software
   without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
POSSIBILITY OF SUCH DAMAGE.

SPDX-License-Identifier: BSD-3-Clause

=== FXAA 3.11 (G3D) ===

  G3D version of FXAA. See copyright and warranty statement below.

  G3D Innovation Engine http://casual-effects.com/g3d
  Copyright 2000-2018, Morgan McGuire
  All rights reserved
  Available under the BSD License

                    NVIDIA FXAA 3.11 by TIMOTHY LOTTES
               (modified for G3D with bug fixes and PC GLSL preamble)

------------------------------------------------------------------------------
COPYRIGHT (C) 2010, 2011 NVIDIA CORPORATION. ALL RIGHTS RESERVED.
------------------------------------------------------------------------------
TO THE MAXIMUM EXTENT PERMITTED BY APPLICABLE LAW, THIS SOFTWARE IS PROVIDED
*AS IS* AND NVIDIA AND ITS SUPPLIERS DISCLAIM ALL WARRANTIES, EITHER EXPRESS
OR IMPLIED, INCLUDING, BUT NOT LIMITED TO, IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE. IN NO EVENT SHALL NVIDIA
OR ITS SUPPLIERS BE LIABLE FOR ANY SPECIAL, INCIDENTAL, INDIRECT, OR
CONSEQUENTIAL DAMAGES WHATSOEVER (INCLUDING, WITHOUT LIMITATION, DAMAGES FOR
LOSS OF BUSINESS PROFITS, BUSINESS INTERRUPTION, LOSS OF BUSINESS INFORMATION,
OR ANY OTHER PECUNIARY LOSS) ARISING OUT OF THE USE OF OR INABILITY TO USE
THIS SOFTWARE, EVEN IF NVIDIA HAS BEEN ADVISED OF THE POSSIBILITY OF SUCH
DAMAGES.

=== Screen-space ray tracing ===

Code adapted from McGuire and Mara, Efficient GPU Screen-Space Ray Tracing, Journal of Computer
Graphics Techniques, 2014

Copyright (c) 2014, Morgan McGuire and Michael Mara
All rights reserved.

This software is open source under the "BSD 2-clause license":

   Redistribution and use in source and binary forms, with or without modification, are permitted
   provided that the following conditions are met:

   1. Redistributions of source code must retain the above copyright notice, this list of
   conditions and the following disclaimer.

   2. Redistributions in binary form must reproduce the above copyright notice, this list of
   conditions and the following disclaimer in the documentation and/or other materials provided
   with the distribution.

   THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR
   IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY
   AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR
   CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
   CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
   SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
   THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR
   OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
   POSSIBILITY OF SUCH DAMAGE.

=== Imath ===

Copyright Contributors to the OpenEXR Project. All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution.

3. Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote products derived from this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

SPIRV-Headers (`third_party/spirv-headers/LICENSE`):

```
Files: All files except for those called out below.
Copyright (c) 2015-2024 The Khronos Group Inc.

Permission is hereby granted, free of charge, to any person obtaining a
copy of this software and/or associated documentation files (the
"Materials"), to deal in the Materials without restriction, including
without limitation the rights to use, copy, modify, merge, publish,
distribute, sublicense, and/or sell copies of the Materials, and to
permit persons to whom the Materials are furnished to do so, subject to
the following conditions:

The above copyright notice and this permission notice shall be included
in all copies or substantial portions of the Materials.

MODIFICATIONS TO THIS FILE MAY MEAN IT NO LONGER ACCURATELY REFLECTS
KHRONOS STANDARDS. THE UNMODIFIED, NORMATIVE VERSIONS OF KHRONOS
SPECIFICATIONS AND HEADER INFORMATION ARE LOCATED AT
   https://www.khronos.org/registry/

THE MATERIALS ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY
CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT,
TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE
MATERIALS OR THE USE OR OTHER DEALINGS IN THE MATERIALS.
```

stb (`third_party/stb/LICENSE`), dominio público:

```
This software is in the public domain. Where that dedication is not
recognized, you are granted a perpetual, irrevocable license to copy,
distribute, and modify this file as you see fit.
```

libwebp (`third_party/libwebp/COPYING` y `PATENTS`):

```
=== COPYING ===

Copyright (c) 2010, Google Inc. All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are
met:

  * Redistributions of source code must retain the above copyright
    notice, this list of conditions and the following disclaimer.

  * Redistributions in binary form must reproduce the above copyright
    notice, this list of conditions and the following disclaimer in
    the documentation and/or other materials provided with the
    distribution.

  * Neither the name of Google nor the names of its contributors may
    be used to endorse or promote products derived from this software
    without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

=== PATENTS ===

Additional IP Rights Grant (Patents)
------------------------------------

"These implementations" means the copyrightable works that implement the WebM
codecs distributed by Google as part of the WebM Project.

Google hereby grants to you a perpetual, worldwide, non-exclusive, no-charge,
royalty-free, irrevocable (except as stated in this section) patent license to
make, have made, use, offer to sell, sell, import, transfer, and otherwise
run, modify and propagate the contents of these implementations of WebM, where
such license applies only to those patent claims, both currently owned by
Google and acquired in the future, licensable by Google that are necessarily
infringed by these implementations of WebM. This grant does not include claims
that would be infringed only as a consequence of further modification of these
implementations. If you or your agent or exclusive licensee institute or order
or agree to the institution of patent litigation or any other patent
enforcement activity against any entity (including a cross-claim or
counterclaim in a lawsuit) alleging that any of these implementations of WebM
or any code incorporated within any of these implementations of WebM
constitute direct or contributory patent infringement, or inducement of
patent infringement, then any patent rights granted to you under this License
for these implementations of WebM shall terminate as of the date such
litigation is filed.
```

Zstandard (`third_party/zstd/LICENSE`):

```
BSD License

For Zstandard software

Copyright (c) Meta Platforms, Inc. and affiliates. All rights reserved.

Redistribution and use in source and binary forms, with or without modification,
are permitted provided that the following conditions are met:

 * Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

 * Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

 * Neither the name Facebook, nor Meta, nor the names of its contributors may
   be used to endorse or promote products derived from this software without
   specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR
ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

MikkTSpace (`third_party/mikktspace/include/mikktspace/mikktspace.h`), licencia Zlib:

```
Copyright (C) 2011 by Morten S. Mikkelsen

This software is provided 'as-is', without any express or implied
warranty.  In no event will the authors be held liable for any damages
arising from the use of this software.

Permission is granted to anyone to use this software for any purpose,
including commercial applications, and to alter it and redistribute it
freely, subject to the following restrictions:

1. The origin of this software must not be misrepresented; you must not
   claim that you wrote the original software. If you use this software
   in a product, an acknowledgment in the product documentation would be
   appreciated but is not required.
2. Altered source versions must be plainly marked as such, and must not be
   misrepresented as being the original software.
3. This notice may not be removed or altered from any source distribution.
```

Draco, Basis Universal y las cabeceras de Vulkan: Apache-2.0, el texto de la sección «Material Symbols».

El modelo del coche (`res/raw/car_v1.glb`) **no** es de terceros: es obra propia del repo, MIT; su origen está en
`tools/car-model/README.md`.
