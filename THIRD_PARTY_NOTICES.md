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
| `ic_range.xml` | `route` |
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

El repositorio no tiene fichero `NOTICE`. Licencia de google/material-design-icons, copiada literal de su fichero
`LICENSE` en el commit `10ecc14…`:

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
mano (H7): las nativas no llevan símbolos y una parte se deduce del grafo de enlace.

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

La app usa el backend OpenGL; el de Vulkan va dentro de `libfilament-jni.so` aunque no se use.

Avisos MIT (texto de permiso idéntico en cada `LICENSE` del tag):

```
Copyright (c) 2018-2021 Johannes Kuhlmann                                  (cgltf)
Copyright (c) 2016-2022 Arseny Kapoulkine                                  (meshoptimizer)
Copyright (c) 2017 Thibaut Goetghebuer-Planchon                            (robin-map)
Copyright (c) 2017-2026 Advanced Micro Devices, Inc. All rights reserved.  (Vulkan Memory Allocator)
Copyright (c) 2016-2018 Aras Pranckevicius                                 (SMOL-V)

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

libwebp (`third_party/libwebp/COPYING`):

```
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

stb (`third_party/stb/LICENSE`): dominio público; donde no se reconozca, se concede licencia perpetua e irrevocable para copiar,
distribuir y modificar. Draco y Basis Universal: Apache-2.0, mismo texto que arriba.

El modelo del coche (`res/raw/car_v1.glb`) **no** es de terceros: es obra propia del repo, MIT; su origen está en
`tools/car-model/README.md`.