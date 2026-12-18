#!/usr/bin/env bash
# Canario de las reglas propias de gitleaks (#6, ADR-0002): comprueba que cada regla de <config> detecta una
# muestra generada aquí con aleatoriedad del runner, que un triplete mixto (un elemento sintético y dos
# aleatorios) y las declaraciones con anotación de tipo también se detectan, y que un fichero solo con valores sintéticos no produce ningún hallazgo.
#
# Uso:    bash .github/scripts/gitleaks-canary.sh <config>
# Salida: 0 si todo cuadra; 1 si falla alguna comprobación (una línea "FALLO …" por cada una);
#         2 si falta una herramienta o el argumento.
#
# Las muestras solo existen en un directorio temporal que se borra al salir. No imprime el informe ni las
# muestras, ni activa la traza de la shell: solo nombres de regla y de fichero.
set -euo pipefail

if [ "$#" -ne 1 ]; then
  echo "::error::Uso: gitleaks-canary.sh <config>"
  exit 2
fi
config="$1"
if [ ! -f "$config" ]; then
  echo "::error::No existe la configuración de gitleaks indicada"
  exit 2
fi
for tool in gitleaks openssl shuf base64 awk; do
  if ! command -v "$tool" > /dev/null 2>&1; then
    echo "::error::No se encuentra $tool en el PATH"
    exit 2
  fi
done
if [ ! -r /proc/sys/kernel/random/uuid ]; then
  echo "::error::No se puede leer /proc/sys/kernel/random/uuid"
  exit 2
fi

umask 077
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

# N caracteres alfanuméricos DISTINTOS al azar (entropía por encima del umbral de la regla del triplete).
distinct() {
  printf '%s\n' {A..Z} {a..z} {0..9} | shuf -n "$1" | tr -d '\n'
}
# N letras minúsculas al azar.
letters() {
  printf '%s\n' {a..z} | shuf -r -n "$1" | tr -d '\n'
}
b64_50() {
  openssl rand 50 | base64 -w0
}

# Positivos: uno por regla propia.
printf '{\n  "fingerprintSecret": "%s",\n  "stampKeyBase64": "%s"\n}\n' "$(distinct 11)" "$(b64_50)" > "$tmp/perfil.json"
printf 'import base64\nPIECES = ("%s", "%s", "%s")\nCFB = base64.b64decode(\n    "%s"\n)\n' \
  "$(distinct 11)" "$(distinct 11)" "$(distinct 10)" "$(b64_50)" > "$tmp/constantes.py"
printf 'val id = "%s"\n' "$(cat /proc/sys/kernel/random/uuid)" > "$tmp/uuid.kt"
# El nombre del campo se parte aquí para que este script no case con la regla que prueba.
printf '{\n  "%s": "com.%s.app"\n}\n' "cciPackage""Id" "$(letters 8)" > "$tmp/identidad.json"
printf 'X = ("TESTpiece001", "%s", "%s")\n' "$(distinct 11)" "$(distinct 10)" > "$tmp/mixto.py"
# S10: declaraciones con anotación de tipo (Kotlin y Python). Nombres partidos por el mismo motivo que arriba.
printf 'val %s: String = "https://%s.example/cb"\n' "oneAppRedirect""Uri" "$(letters 8)" > "$tmp/tipado.kt"
printf '%s: str = "%s"\n' "FINGERPRINT""_SECRET" "$(distinct 11)" > "$tmp/tipado.py"

# Negativo: solo valores sintéticos; no debe dar ningún hallazgo.
cat > "$tmp/negativo.kt" << 'EOF'
val fingerprintSecret = "TESTsecret01"
val t = listOf("TESTsecret01", "TESTpiece002", "TESTsuffix3")
val stampKeyBase64 = "VEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVFRFU1RURVNUVEVTVA=="
val cciPackageId = "test.package.eu"
val oneAppRedirectUri = "https://test.invalid/redirect"
val idpUserAgent = "TEST-agent/1"
val pushType = "TEST"
val cciPackageId: String = "test.package.eu"
val oneAppRedirectUri: String = "https://test.invalid/redirect"
FINGERPRINT_SECRET: str = "TESTsecret01"
val u = "00000000-0000-0000-0000-000000000002"
val l = listOf("username", "password", "deviceid")
EOF

gitleaks dir --config "$config" --no-banner --redact --exit-code 0 \
  --report-format csv --report-path "$tmp/r.csv" "$tmp" > /dev/null 2>&1

# Columnas del CSV de gitleaks: RuleID es la 1.ª y File la 3.ª (ninguna de las tres primeras lleva comas aquí).
rules_found="$(awk -F, 'NR > 1 { print $1 }' "$tmp/r.csv" | sort -u)"
files_rules="$(awk -F, 'NR > 1 { n = split($3, p, /[\/\\]/); print p[n] " " $1 }' "$tmp/r.csv" | sort -u)"

status=0
for rule in kia-signing-profile-field kia-fingerprint-triplet kia-stamp-key-base64 kia-uuid-literal kia-signing-profile-text-field; do
  if printf '%s\n' "$rules_found" | grep -qx "$rule"; then
    echo "ok $rule"
  else
    echo "FALLO regla sin hallazgo en su muestra: $rule"
    status=1
  fi
done
if printf '%s\n' "$files_rules" | grep -qx "mixto.py kia-fingerprint-triplet"; then
  echo "ok triplete mixto detectado"
else
  echo "FALLO el triplete mixto (un elemento sintético) no se detecta"
  status=1
fi
for expected in "tipado.kt kia-signing-profile-text-field" "tipado.py kia-signing-profile-field"; do
  if printf '%s\n' "$files_rules" | grep -qx "$expected"; then
    echo "ok declaración con tipo: ${expected%% *}"
  else
    echo "FALLO declaración con tipo sin detectar: ${expected%% *}"
    status=1
  fi
done
if printf '%s\n' "$files_rules" | grep -q "^negativo.kt "; then
  echo "FALLO hallazgos en el fichero negativo:"
  printf '%s\n' "$files_rules" | grep "^negativo.kt " | awk '{ print "  " $2 }'
  status=1
else
  echo "ok negativo sin hallazgos"
fi
exit "$status"
