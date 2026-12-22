#!/usr/bin/env bash
# Compara los módulos del grafo release con la lista declarada en .github/release-modules.txt (#10, ADR-0011): una
# dependencia nueva obliga a mirar su licencia y a decir a qué componente de THIRD_PARTY_NOTICES.md pertenece.
#
# Uso:    bash .github/scripts/verify-release-modules.sh <dependencies-release.txt>
# Salida: 0 si son iguales; 1 si no (una línea "FALLO …" por módulo); 2 si falta el argumento o un fichero, o si el
#         informe no tiene ningún módulo.
#
# La lista va sin versiones y no ve lo que hay dentro de una librería nativa: un cambio de licencia al subir de versión
# se mira a mano.
set -euo pipefail

if [ "$#" -ne 1 ]; then
  echo "::error::Uso: verify-release-modules.sh <dependencies-release.txt>"
  exit 2
fi
report="$1"
declared="$(dirname "${BASH_SOURCE[0]}")/../release-modules.txt"
for file in "$report" "$declared"; do
  if [ ! -f "$file" ]; then
    echo "::error::No existe $file"
    exit 2
  fi
done

actual="$(sed -nE 's/.*--- ([A-Za-z0-9._-]+:[A-Za-z0-9._-]+).*/\1/p' "$report" | LC_ALL=C sort -u)"
if [ -z "$actual" ]; then
  echo "::error::No se ha encontrado ningún módulo en $report"
  exit 2
fi
expected="$(cut -f1 "$declared" | LC_ALL=C sort -u)"

undeclared="$(LC_ALL=C comm -23 <(echo "$actual") <(echo "$expected"))"
gone="$(LC_ALL=C comm -13 <(echo "$actual") <(echo "$expected"))"
status=0
if [ -n "$undeclared" ]; then
  sed 's/^/FALLO módulo sin declarar: /' <<< "$undeclared"
  status=1
fi
if [ -n "$gone" ]; then
  sed 's/^/FALLO módulo que ya no está: /' <<< "$gone"
  status=1
fi
echo "Módulos del grafo release: $(wc -l <<< "$actual")"
exit "$status"
