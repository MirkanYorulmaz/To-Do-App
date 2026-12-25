#!/usr/bin/env bash
# Signiert eine APK mit dem Schlüssel aus SIGNING_KEY ("Passwort:Base64 des PKCS12-Schlüssels").
# Aufruf: sign.sh <unsigniert.apk> <signiert.apk> <signing-lineage>
set -euo pipefail
umask 077
TOOLS=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

KEY=$(printf '%s' "$SIGNING_KEY" | tr -d '[:space:]')
printf '%s' "${KEY%%:*}" > "$TMP/password"
printf '%s' "${KEY#*:}" | base64 -d > "$TMP/key.p12"

"$TOOLS/zipalign" -f -p 4 "$1" "$TMP/aligned.apk"
# Nur Schema v3: ältere Schemata müssten noch mit dem alten Schlüssel signieren.
"$TOOLS/apksigner" sign \
  --ks "$TMP/key.p12" --ks-pass "file:$TMP/password" \
  --lineage "$3" --rotation-min-sdk-version 28 \
  --v1-signing-enabled false --v2-signing-enabled false --v4-signing-enabled false \
  --out "$2" "$TMP/aligned.apk"
"$TOOLS/apksigner" verify --verbose --print-certs "$2"
