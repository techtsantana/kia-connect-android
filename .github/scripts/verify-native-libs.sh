#!/usr/bin/env bash
# Comprueba las librerías nativas de un APK (#27, ADR-0009): solo las ABI pedidas y solo la lista cerrada de .so.
#
# Uso:    bash .github/scripts/verify-native-libs.sh <apk> <abi>[,<abi>…]
# Salida: 0 si cada .so está en una ABI pedida y en la lista cerrada, y cada ABI pedida tiene la lista entera; 1 si no
#         (una línea "FALLO …" por cada problema; las dos de Filament son obligatorias); 2 si falta un argumento o el fichero. Imprime la lista y el tamaño.
set -euo pipefail

if [ "$#" -ne 2 ]; then
  echo "::error::Uso: verify-native-libs.sh <apk> <abi>[,<abi>…]"
  exit 2
fi
apk="$1"
IFS=',' read -r -a abis <<< "$2"
if [ ! -f "$apk" ]; then
  echo "::error::No existe el APK"
  exit 2
fi

allowed=(
  libfilament-jni.so
  libgltfio-jni.so
  libandroidx.graphics.path.so
  libdatastore_shared_counter.so
)

mapfile -t libs < <(unzip -Z1 "$apk" | grep '^lib/' | grep -v '/$' | sort)
status=0
for entry in "${libs[@]}"; do
  echo "Nativa: $entry"
  abi="$(echo "$entry" | cut -d/ -f2)"
  name="$(basename "$entry")"
  ok_abi=0
  for a in "${abis[@]}"; do [ "$abi" = "$a" ] && ok_abi=1; done
  ok_name=0
  for n in "${allowed[@]}"; do [ "$name" = "$n" ] && ok_name=1; done
  if [ "$ok_abi" -ne 1 ]; then
    echo "FALLO ABI no permitida: $entry"
    status=1
  fi
  if [ "$ok_name" -ne 1 ]; then
    echo "FALLO librería fuera de la lista: $entry"
    status=1
  fi
done
# Las dos de Filament son obligatorias en cada ABI pedida; las otras dos, si están, solo en la lista.
required=(libfilament-jni.so libgltfio-jni.so)
for a in "${abis[@]}"; do
  for n in "${required[@]}"; do
    if ! printf '%s\n' "${libs[@]}" | grep -qx "lib/$a/$n"; then
      echo "FALLO falta lib/$a/$n"
      status=1
    fi
  done
done
echo "Tamaño del APK: $(stat -c %s "$apk") bytes"
exit "$status"
