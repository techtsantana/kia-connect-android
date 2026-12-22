#!/usr/bin/env bash
# Comprueba un APK release: firma, firmante único, certificado del keystore, no depurable y alineado (#5, ADR-0004).
#
# Uso:    bash .github/scripts/verify-release-apk.sh <apk> <keystore.p12> <alias>
# Salida: 0 si pasan todas las comprobaciones; 1 si falla alguna (una línea "FALLO <motivo>: …" por cada una);
#         2 si falta una herramienta, un argumento o la variable.
#
# Ejecuta todas las comprobaciones aunque falle una. La contraseña del keystore solo entra por la variable
# KIA_RELEASE_STORE_PASSWORD y se pasa a keytool como :env, nunca como valor. No imprime variables ni la
# salida de keytool, ni activa la traza de la shell.
set -euo pipefail

if [ "$#" -ne 3 ]; then
  echo "::error::Uso: verify-release-apk.sh <apk> <keystore.p12> <alias>"
  exit 2
fi
apk="$1"
keystore="$2"
key_alias="$3"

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
for tool in apksigner zipalign aapt2; do
  if [ ! -x "$build_tools/$tool" ]; then
    echo "::error::No se encuentra $tool de Build-tools $build_tools_version"
    exit 2
  fi
done
for tool in java keytool sha256sum; do
  if ! command -v "$tool" > /dev/null 2>&1; then
    echo "::error::No se encuentra $tool en el PATH"
    exit 2
  fi
done

if [ ! -f "$apk" ]; then
  echo "::error::No existe el APK"
  exit 2
fi
if [ ! -f "$keystore" ]; then
  echo "::error::No existe el keystore"
  exit 2
fi

failures=0
fail() {
  echo "FALLO $1: $2"
  failures=$((failures + 1))
}

# 1-3. apksigner: firma, número de firmantes y certificado. Solo se imprimen las líneas contratadas.
signer_rc=0
signer_out="$("$build_tools/apksigner" verify --verbose --print-certs --min-sdk-version 26 "$apk" 2>&1)" || signer_rc=$?
grep -E '^(Verifies|Verified using v2|Verified using v3|Number of signers)|certificate DN:|certificate SHA-256 digest:' \
  <<< "$signer_out" || true

if [ "$signer_rc" -ne 0 ]; then
  fail firma "apksigner verify salió con código $signer_rc"
elif ! grep -qxF 'Verified using v2 scheme (APK Signature Scheme v2): true' <<< "$signer_out" \
  && ! grep -qxF 'Verified using v3 scheme (APK Signature Scheme v3): true' <<< "$signer_out"; then
  fail firma "no está verificado con el esquema v2 ni con el v3"
fi

if ! grep -qxF 'Number of signers: 1' <<< "$signer_out"; then
  fail firmantes "no hay exactamente un firmante"
fi

apk_cert_digests="$(grep -oE 'certificate SHA-256 digest: [0-9a-f]+' <<< "$signer_out" | sed 's/.*: //' | sort -u || true)"
apk_cert_count=0
if [ -n "$apk_cert_digests" ]; then
  apk_cert_count="$(wc -l <<< "$apk_cert_digests")"
fi

keystore_digest=""
if keystore_der_sum="$(keytool -exportcert -keystore "$keystore" -storetype PKCS12 -alias "$key_alias" \
  -storepass:env KIA_RELEASE_STORE_PASSWORD 2> /dev/null | sha256sum)"; then
  keystore_digest="${keystore_der_sum%% *}"
else
  fail certificado "no se pudo exportar el certificado del keystore"
fi

if [ "$apk_cert_count" -ne 1 ]; then
  fail certificado "el APK tiene $apk_cert_count certificados distintos y se esperaba 1"
elif [ -n "$keystore_digest" ] && [ "$apk_cert_digests" != "$keystore_digest" ]; then
  fail certificado "el certificado del APK no es el del keystore"
fi
if grep -qE 'certificate DN:.*CN=Android Debug' <<< "$signer_out"; then
  fail certificado "firmado con el certificado de debug"
fi

# 4. No depurable: aapt2 solo imprime application-debuggable si debuggable no es 0.
badging_rc=0
badging_out="$("$build_tools/aapt2" dump badging "$apk" 2> /dev/null)" || badging_rc=$?
xmltree_rc=0
xmltree_out="$("$build_tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk" 2> /dev/null)" || xmltree_rc=$?
if [ "$badging_rc" -ne 0 ] || [ "$xmltree_rc" -ne 0 ]; then
  fail debuggable "aapt2 no pudo leer el APK"
elif grep -q '^application-debuggable' <<< "$badging_out"; then
  fail debuggable "aapt2 dump badging muestra application-debuggable"
elif grep -qE 'debuggable\([^)]*\)=(true|0x[fF]+|-1)' <<< "$xmltree_out"; then
  fail debuggable "el manifiesto declara android:debuggable"
fi

# Versión, solo para mostrarla: no es un motivo de fallo (#10). En badging: package: … versionCode='…' versionName='…'.
version_name="$(sed -nE "s/^package:.* versionName='([^']*)'.*/\1/p" <<< "$badging_out")"
version_code="$(sed -nE "s/^package:.* versionCode='([^']*)'.*/\1/p" <<< "$badging_out")"
version="${version_name:-no disponible} (${version_code:-no disponible})"

# 5. Alineación del APK final.
if ! "$build_tools/zipalign" -c -P 16 4 "$apk" > /dev/null 2>&1; then
  fail alineacion "zipalign -c -P 16 4 no da el APK por alineado"
fi

# Las dos huellas son públicas: el certificado va dentro de cada APK.
apk_digest="$(sha256sum "$apk" | cut -d' ' -f1)"
echo "Versión: $version"
echo "SHA-256 del certificado del keystore: ${keystore_digest:-no disponible}"
echo "SHA-256 del APK: $apk_digest"

if [ "$failures" -eq 0 ]; then
  result="todas las comprobaciones en verde"
else
  result="$failures comprobaciones fallidas"
fi
echo "Resultado: $result"

if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### Comprobación del APK release"
    echo ""
    echo "- Versión: \`$version\`"
    echo "- SHA-256 del certificado del keystore: \`${keystore_digest:-no disponible}\`"
    echo "- SHA-256 del APK: \`$apk_digest\`"
    echo "- Resultado: $result"
  } >> "$GITHUB_STEP_SUMMARY"
fi

if [ "$failures" -ne 0 ]; then
  exit 1
fi
