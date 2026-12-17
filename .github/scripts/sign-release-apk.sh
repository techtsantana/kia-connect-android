#!/usr/bin/env bash
# Alinea con zipalign y firma con apksigner un APK release sin firmar (#5, ADR-0004).
#
# Uso:    bash .github/scripts/sign-release-apk.sh <apk-sin-firmar> <apk-salida> <keystore.p12> <alias>
# Salida: 0 si firma; distinto de 0 si falla (2 si falta una herramienta, un argumento o la variable).
#
# La contraseña del keystore (que es también la de la clave) solo entra por la variable
# KIA_RELEASE_STORE_PASSWORD y se pasa a apksigner como env:, nunca como valor.
# No imprime variables ni activa la traza de la shell. La comprobación del resultado es de verify-release-apk.sh.
set -euo pipefail

if [ "$#" -ne 4 ]; then
  echo "::error::Uso: sign-release-apk.sh <apk-sin-firmar> <apk-salida> <keystore.p12> <alias>"
  exit 2
fi
unsigned_apk="$1"
out_apk="$2"
keystore="$3"
key_alias="$4"

if [ -z "${KIA_RELEASE_STORE_PASSWORD:-}" ]; then
  echo "::error::Falta la variable KIA_RELEASE_STORE_PASSWORD"
  exit 2
fi

build_tools_version="${BUILD_TOOLS_VERSION:-37.0.0}"
if [ -z "${ANDROID_HOME:-}" ]; then
  echo "::error::ANDROID_HOME no está definido: no se encuentran las Build-tools $build_tools_version"
  exit 2
fi
build_tools="$ANDROID_HOME/build-tools/$build_tools_version"
for tool in zipalign apksigner; do
  if [ ! -x "$build_tools/$tool" ]; then
    echo "::error::No se encuentra $tool de Build-tools $build_tools_version"
    exit 2
  fi
done
if ! command -v java > /dev/null 2>&1; then
  echo "::error::No se encuentra java en el PATH (lo necesita apksigner de Build-tools $build_tools_version)"
  exit 2
fi

if [ ! -f "$unsigned_apk" ]; then
  echo "::error::No existe el APK sin firmar"
  exit 2
fi
if [ ! -f "$keystore" ]; then
  echo "::error::No existe el keystore"
  exit 2
fi

tmp_dir="${RUNNER_TEMP:-${TMPDIR:-/tmp}}"
aligned_apk="$(mktemp "$tmp_dir/alineado-XXXXXX")"
trap 'rm -f "$aligned_apk"' EXIT

# Informativo: no se sabe si AGP entrega la salida sin firmar ya alineada (plan de #5).
if "$build_tools/zipalign" -c -P 16 4 "$unsigned_apk" > /dev/null 2>&1; then
  echo "Alineación de la salida de AGP: sí"
else
  echo "Alineación de la salida de AGP: no"
fi

# zipalign siempre antes de firmar con apksigner; -f porque mktemp ya creó el fichero.
"$build_tools/zipalign" -P 16 -f 4 "$unsigned_apk" "$aligned_apk"

# Sin -v y sin --min-sdk-version: los esquemas salen del minSdk del manifiesto.
"$build_tools/apksigner" sign \
  --ks "$keystore" \
  --ks-type PKCS12 \
  --ks-key-alias "$key_alias" \
  --ks-pass env:KIA_RELEASE_STORE_PASSWORD \
  --key-pass env:KIA_RELEASE_STORE_PASSWORD \
  --out "$out_apk" \
  "$aligned_apk"
