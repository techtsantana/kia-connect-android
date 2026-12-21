#!/usr/bin/env bash
# Comprueba la huella SHA-256 de los dos AAR de Filament 1.82.0 que Gradle ha descargado (#27, ADR-0009).
#
# Uso:    bash .github/scripts/verify-filament-aars.sh
# Salida: 0 si cada artefacto tiene exactamente un AAR y su huella es la fijada; 1 si no (una línea "FALLO …" por cada
#         uno). Las huellas se calcularon sobre los AAR publicados en Maven Central para la v1.82.0.
set -euo pipefail

version="1.82.0"
base="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/com.google.android.filament"
declare -A expected=(
  [filament-android]="37b95538688122a396d3130d21d968ddc28131b5082752c35304ba6e7972641a"
  [gltfio-android]="1ca92fce03f43b25def181c3718be194d2270fb495118222c21fbba01203b58f"
)

status=0
for artifact in filament-android gltfio-android; do
  dir="$base/$artifact/$version"
  mapfile -t aars < <(find "$dir" -type f -name "$artifact-$version.aar" 2>/dev/null | sort)
  if [ "${#aars[@]}" -ne 1 ]; then
    echo "FALLO $artifact: se esperaba un AAR en la caché de Gradle y hay ${#aars[@]}"
    status=1
    continue
  fi
  actual="$(sha256sum "${aars[0]}" | cut -d' ' -f1)"
  if [ "$actual" != "${expected[$artifact]}" ]; then
    echo "FALLO $artifact: huella distinta (obtenida $actual)"
    status=1
  else
    echo "OK $artifact $version $actual"
  fi
done
exit "$status"
